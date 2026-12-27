package cc.siliconforge.aquaos.data.network

import android.content.Context
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import cc.siliconforge.aquaos.data.model.AquaStateDto
import cc.siliconforge.aquaos.data.model.CameraStateDto
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import retrofit2.Response
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import java.security.cert.CertificateFactory

data class MqttSettings(
    val enabled: Boolean = false,
    val host: String = "",
    val port: Int = 8883,
    val username: String = "",
    val password: String = "",
    val caCertificate: String = "",
    val useTls: Boolean = true,
    val deviceId: String = ""
)

data class MqttApiResponse(val status: Int, val contentType: String, val body: String)

class MqttTransport(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<MqttApiResponse>>()
    private val gson = Gson()
    private val prefs by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            "mqtt_settings",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _brokerConnected = MutableStateFlow(false)
    val brokerConnected: StateFlow<Boolean> = _brokerConnected.asStateFlow()
    private val _deviceOnline = MutableStateFlow(false)
    val deviceOnline: StateFlow<Boolean> = _deviceOnline.asStateFlow()
    private val _cameraState = MutableStateFlow(CameraStateDto())
    val cameraState: StateFlow<CameraStateDto> = _cameraState.asStateFlow()
    private val _cameraOnline = MutableStateFlow(false)
    val cameraOnline: StateFlow<Boolean> = _cameraOnline.asStateFlow()

    @Volatile private var settings = MqttSettings()
    @Volatile private var discoveredDeviceId = ""
    @Volatile private var client: MqttClient? = null
    @Volatile private var connectionJob: Job? = null
    @Volatile private var responseTopic = ""
    private val _activeDeviceId = MutableStateFlow("")
    val activeDeviceId: StateFlow<String> = _activeDeviceId.asStateFlow()

    fun start() {
        if (connectionJob?.isActive == true) return
        settings = readSettings()
        discoveredDeviceId = prefs.getString("discovered_device_id", "")
            ?: prefs.getString("device_id", "").orEmpty()
        updateActiveDeviceId()
        connectionJob = scope.launchConnectionLoop()
    }

    fun stop() {
        connectionJob?.cancel()
        connectionJob = null
        disconnect()
    }

    fun currentSettings(): MqttSettings = settings

    suspend fun ensureCameraMqttConnected() {
        start()
        val config = settings
        if (!config.enabled || config.host.isBlank()) {
            throw IOException("MQTT camera connection is not configured")
        }
        withTimeout(10_000L) {
            brokerConnected.first { it }
        }
    }

    fun saveSettings(value: MqttSettings) {
        require(value.port in 1..65535)
        settings = value
        prefs.edit()
            .putBoolean("enabled", value.enabled)
            .putString("host", value.host.trim())
            .putInt("port", value.port)
            .putString("username", value.username)
            .putString("password", value.password)
            .putString("ca", value.caCertificate)
            .putBoolean("tls", value.useTls)
            .putString("target_device_id", value.deviceId.trim())
            .apply()
        disconnect()
        updateActiveDeviceId()
    }

    fun updateDeviceId(value: String) {
        if (value.isBlank() || value == discoveredDeviceId) return
        val previousDeviceId = effectiveDeviceId()
        discoveredDeviceId = value
        prefs.edit().putString("discovered_device_id", value).apply()
        updateActiveDeviceId()
        if (previousDeviceId != effectiveDeviceId()) disconnect()
    }

    private fun effectiveDeviceId(): String =
        settings.deviceId.trim().ifBlank { discoveredDeviceId }

    private fun updateActiveDeviceId() {
        _activeDeviceId.value = effectiveDeviceId()
    }

    suspend fun request(method: String, path: String, args: Map<String, String> = emptyMap()): MqttApiResponse =
        withContext(Dispatchers.IO) {
            val activeClient = client?.takeIf { it.isConnected }
                ?: throw IOException("MQTT is not connected")
            val targetDevice = effectiveDeviceId().takeIf(String::isNotBlank)
                ?: throw IOException("AquaOS device ID is not known")
            val requestId = UUID.randomUUID().toString()
            val result = CompletableDeferred<MqttApiResponse>()
            pending[requestId] = result
            try {
                val request = JsonObject().apply {
                    addProperty("requestId", requestId)
                    addProperty("responseTopic", responseTopic)
                    addProperty("method", method)
                    addProperty("path", path)
                    add("args", JsonObject().apply {
                        args.forEach { (key, value) -> addProperty(key, value) }
                    })
                }
                val message = MqttMessage(gson.toJson(request).toByteArray(Charsets.UTF_8)).apply {
                    qos = 1
                    isRetained = false
                }
                activeClient.publish("aquaos/$targetDevice/request", message)
                withTimeout(10_000L) { result.await() }
            } finally {
                pending.remove(requestId)
            }
        }

    private fun readSettings() = MqttSettings(
        enabled = prefs.getBoolean("enabled", false),
        host = prefs.getString("host", "").orEmpty(),
        port = prefs.getInt("port", 8883),
        username = prefs.getString("username", "").orEmpty(),
        password = prefs.getString("password", "").orEmpty(),
        caCertificate = prefs.getString("ca", "").orEmpty(),
        useTls = prefs.getBoolean("tls", true),
        deviceId = prefs.getString("target_device_id", "").orEmpty()
    )

    private fun CoroutineScope.launchConnectionLoop() = launch {
        while (true) {
            try {
                val config = settings
                if (config.enabled && config.host.isNotBlank()) {
                    ensureConnected(config)
                } else {
                    disconnect()
                }
            } catch (error: Exception) {
                Log.e(TAG, "MQTT connection attempt failed", error)
                _brokerConnected.value = false
                _deviceOnline.value = false
                _cameraOnline.value = false
            }
            delay(10_000L)
        }
    }

    private fun ensureConnected(config: MqttSettings) {
        synchronized(lock) {
            val existingClient = client
            if (existingClient?.isConnected == true) return
            if (existingClient != null) return
            val stableClientId = prefs.getString("client_id", null)
                ?: "aquaos-app-${UUID.randomUUID()}".also {
                    prefs.edit().putString("client_id", it).apply()
                }
            val targetDeviceId = effectiveDeviceId()
            val uri = "${if (config.useTls) "ssl" else "tcp"}://${config.host.trim()}:${config.port}"
            val nextClient = MqttClient(uri, stableClientId, MemoryPersistence())
            responseTopic = if (targetDeviceId.isBlank()) {
                ""
            } else {
                "aquaos/$targetDeviceId/response/$stableClientId"
            }
            nextClient.setCallback(object : MqttCallbackExtended {
                override fun connectComplete(reconnect: Boolean, serverURI: String) {
                    try {
                        nextClient.subscribe("aquaos/cam/status", 1)
                        nextClient.subscribe("aquaos/cam/availability", 1)
                        if (targetDeviceId.isNotBlank()) {
                            nextClient.subscribe("aquaos/$targetDeviceId/availability", 1)
                            if (responseTopic.isNotBlank()) nextClient.subscribe(responseTopic, 1)
                        }
                        _brokerConnected.value = true
                    } catch (_: Exception) {
                        _brokerConnected.value = false
                        Log.e(TAG, "Could not subscribe to AquaOS MQTT topics")
                    }
                }

                override fun connectionLost(cause: Throwable?) {
                    _brokerConnected.value = false
                    _deviceOnline.value = false
                    _cameraOnline.value = false
                    if (cause != null) Log.e(TAG, "MQTT connection lost", cause)
                }

                override fun messageArrived(topic: String, message: MqttMessage) {
                    val payload = String(message.payload, Charsets.UTF_8)
                    if (topic == "aquaos/cam/status") {
                        try {
                            val parsed = gson.fromJson(payload, CameraStateDto::class.java)
                            if (parsed != null) _cameraState.value = parsed
                        } catch (error: Exception) {
                            Log.e(TAG, "Could not parse camera status", error)
                        }
                        return
                    }
                    if (topic == "aquaos/cam/availability") {
                        _cameraOnline.value = payload.trim() == "online"
                        return
                    }
                    if (topic == "aquaos/$targetDeviceId/availability") {
                        _deviceOnline.value = payload == "online"
                        return
                    }
                    if (responseTopic.isBlank() || topic != responseTopic) return
                    try {
                        val response = gson.fromJson(payload, JsonObject::class.java)
                        val requestId = response.get("requestId")?.asString ?: return
                        pending[requestId]?.complete(
                            MqttApiResponse(
                                response.get("status")?.asInt ?: 500,
                                response.get("contentType")?.asString ?: "text/plain",
                                response.get("body")?.asString ?: ""
                            )
                        )
                    } catch (error: Exception) {
                        Log.e(TAG, "Could not parse MQTT API response", error)
                    }
                }

                override fun deliveryComplete(token: IMqttDeliveryToken) = Unit
            })
            val options = MqttConnectOptions().apply {
                isCleanSession = true
                isAutomaticReconnect = true
                connectionTimeout = 10
                keepAliveInterval = 30
                if (config.useTls && config.caCertificate.isNotBlank()) {
                    socketFactory = createCaSocketFactory(config.caCertificate)
                }
                if (config.username.isNotBlank()) {
                    userName = config.username
                    password = config.password.toCharArray()
                }
            }
            try {
                nextClient.connect(options)
                client = nextClient
                _brokerConnected.value = nextClient.isConnected
            } catch (error: Exception) {
                runCatching { nextClient.close() }
                throw error
            }
        }
    }

    private fun disconnect() {
        synchronized(lock) {
            runCatching { client?.disconnect() }
            runCatching { client?.close() }
            client = null
            _brokerConnected.value = false
            _deviceOnline.value = false
            _cameraOnline.value = false
        }
    }

    fun requestCameraSync() {
        sendCameraCommand("sync", "1")
    }

    fun sendCameraCommand(param: String, value: String) {
        require(param.isNotBlank()) { "Camera command parameter must not be blank" }
        val activeClient = client?.takeIf { it.isConnected }
            ?: throw IOException("MQTT is not connected")
        val message = MqttMessage(value.toByteArray(Charsets.UTF_8)).apply {
            qos = 1
            isRetained = false
        }
        activeClient.publish("aquaos/cam/cmd/$param", message)
    }

    fun triggerCameraAutofocus() {
        sendCameraCommand("af_trigger", "true")
    }

    fun resetCameraImageSettings() {
        val args = JsonObject().apply {
            addProperty("ev", 0.0)
            addProperty("exposure", "normal")
            addProperty("brightness", 0.0)
            addProperty("contrast", 1.0)
            addProperty("saturation", 1.0)
            addProperty("sharpness", 1.0)
        }
        sendCameraCommand("raw", gson.toJson(args))
    }

    fun close() {
        stop()
        scope.cancel()
    }

    private companion object {
        const val TAG = "MqttTransport"
    }
}

private fun createCaSocketFactory(pem: String): SSLSocketFactory {
    val certificate = CertificateFactory.getInstance("X.509")
        .generateCertificate(ByteArrayInputStream(pem.toByteArray(Charsets.US_ASCII)))
    val trustStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null)
        setCertificateEntry("aquaos-broker-ca", certificate)
    }
    val trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
        init(trustStore)
    }
    return SSLContext.getInstance("TLS").apply {
        init(null, trustManagers.trustManagers, null)
    }.socketFactory
}

class MqttAquaApiService(
    private val local: AquaApiService,
    private val transport: MqttTransport,
    private val shouldUseMqtt: () -> Boolean,
    private val isDemoMode: () -> Boolean = { false }
) : AquaApiService {
    private val gson = Gson()
    private val demo = DemoAquaApiService()

    private suspend fun call(method: String, path: String, args: Map<String, String> = emptyMap()) =
        transport.request(method, path, args)

    private fun <T> decode(response: MqttApiResponse, type: Class<T>): T {
        if (response.status !in 200..299) throw IOException("MQTT API returned ${response.status}: ${response.body}")
        return gson.fromJson(response.body, type)
    }

    private fun bodyResponse(response: MqttApiResponse): Response<okhttp3.ResponseBody> {
        val body = response.body.toResponseBody(response.contentType.toMediaType())
        return if (response.status in 200..299) Response.success(body)
        else Response.error(response.status, body)
    }

    override suspend fun getState(): AquaStateDto {
        if (isDemoMode()) return demo.getState()
        val state = if (shouldUseMqtt() && transport.deviceOnline.value) {
            decode(call("GET", "/api/state"), AquaStateDto::class.java)
        } else {
            local.getState()
        }
        transport.updateDeviceId(state.deviceId)
        return state
    }

    override suspend fun getRelaySchedule(channel: Int): List<Int> =
        if (isDemoMode()) demo.getRelaySchedule(channel)
        else if (shouldUseMqtt() && transport.deviceOnline.value) {
            decode(call("GET", "/api/get_schedule", mapOf("ch" to channel.toString())), Array<Int>::class.java).toList()
        } else local.getRelaySchedule(channel)

    override suspend fun setMainLight(channel: Int, brightness: Int): Response<okhttp3.ResponseBody> =
        if (isDemoMode()) demo.setMainLight(channel, brightness)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_light", mapOf("ch" to channel.toString(), "val" to brightness.toString())))
        else local.setMainLight(channel, brightness)

    override suspend fun setMoonLight(channel: Int, brightness: Int): Response<okhttp3.ResponseBody> =
        if (isDemoMode()) demo.setMoonLight(channel, brightness)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_moon", mapOf("ch" to channel.toString(), "val" to brightness.toString())))
        else local.setMoonLight(channel, brightness)

    override suspend fun triggerManualFeed(): Response<okhttp3.ResponseBody> =
        if (isDemoMode()) demo.triggerManualFeed()
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/manual_feed"))
        else local.triggerManualFeed()

    override suspend fun syncTime(hour: Int, minute: Int, second: Int): Response<okhttp3.ResponseBody> =
        if (isDemoMode()) demo.syncTime(hour, minute, second)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_time", mapOf("h" to hour.toString(), "m" to minute.toString(), "s" to second.toString())))
        else local.syncTime(hour, minute, second)

    override suspend fun setSystemSettings(ssid: String, password: String, gmtOffsetHours: Int): Response<okhttp3.ResponseBody> =
        if (isDemoMode()) demo.setSystemSettings(ssid, password, gmtOffsetHours)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_sys", mapOf("ssid" to ssid, "pass" to password, "gmt" to gmtOffsetHours.toString())))
        else local.setSystemSettings(ssid, password, gmtOffsetHours)

    override suspend fun setMqttSettings(enabled: Int, host: String, port: Int, username: String, password: String, tls: Int, caCertificate: String): Response<okhttp3.ResponseBody> =
        if (isDemoMode()) demo.setMqttSettings(enabled, host, port, username, password, tls, caCertificate)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_mqtt", mapOf("enabled" to enabled.toString(), "host" to host, "port" to port.toString(), "username" to username, "password" to password, "tls" to tls.toString(), "ca" to caCertificate)))
        else local.setMqttSettings(enabled, host, port, username, password, tls, caCertificate)

    override suspend fun setLightTimers(onHour: Int, onMinute: Int, offHour: Int, offMinute: Int, fadeMinutes: Int, moonlightEnabled: Int, pauseStartHour: Int, pauseStartMinute: Int, pauseEndHour: Int, pauseEndMinute: Int): Response<okhttp3.ResponseBody> {
        val args = mapOf("onH" to onHour.toString(), "onM" to onMinute.toString(), "offH" to offHour.toString(), "offM" to offMinute.toString(), "fade" to fadeMinutes.toString(), "mEn" to moonlightEnabled.toString(), "pStH" to pauseStartHour.toString(), "pStM" to pauseStartMinute.toString(), "pEnH" to pauseEndHour.toString(), "pEnM" to pauseEndMinute.toString())
        return if (isDemoMode()) demo.setLightTimers(onHour, onMinute, offHour, offMinute, fadeMinutes, moonlightEnabled, pauseStartHour, pauseStartMinute, pauseEndHour, pauseEndMinute)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_light_timers", args)) else local.setLightTimers(onHour, onMinute, offHour, offMinute, fadeMinutes, moonlightEnabled, pauseStartHour, pauseStartMinute, pauseEndHour, pauseEndMinute)
    }

    override suspend fun setFanSettings(fanOnTemp: Float, maxFanTemp: Float, fanStartLevel: Int, fanHysteresis: Float): Response<okhttp3.ResponseBody> {
        val args = mapOf("on" to fanOnTemp.toString(), "max" to maxFanTemp.toString(), "start" to fanStartLevel.toString(), "hys" to fanHysteresis.toString())
        return if (isDemoMode()) demo.setFanSettings(fanOnTemp, maxFanTemp, fanStartLevel, fanHysteresis)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_fan", args)) else local.setFanSettings(fanOnTemp, maxFanTemp, fanStartLevel, fanHysteresis)
    }

    override suspend fun calibrateWaterLevel(point: String): Response<okhttp3.ResponseBody> =
        if (isDemoMode()) demo.calibrateWaterLevel(point)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/water_level/calibrate", mapOf("point" to point)))
        else local.calibrateWaterLevel(point)

    override suspend fun setFeederSettings(feed1Hour: Int, feed1Minute: Int, feed2Hour: Int, feed2Minute: Int, durationMs: Int, filterPauseEnabled: Int): Response<okhttp3.ResponseBody> {
        val args = mapOf("f1H" to feed1Hour.toString(), "f1M" to feed1Minute.toString(), "f2H" to feed2Hour.toString(), "f2M" to feed2Minute.toString(), "dur" to durationMs.toString(), "filterPause" to filterPauseEnabled.toString())
        return if (isDemoMode()) demo.setFeederSettings(feed1Hour, feed1Minute, feed2Hour, feed2Minute, durationMs, filterPauseEnabled)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_feeder", args)) else local.setFeederSettings(feed1Hour, feed1Minute, feed2Hour, feed2Minute, durationMs, filterPauseEnabled)
    }

    override suspend fun setRelaySchedule(channel: Int, scheduleBitString48: String): Response<okhttp3.ResponseBody> {
        val args = mapOf("ch" to channel.toString(), "data" to scheduleBitString48)
        return if (isDemoMode()) demo.setRelaySchedule(channel, scheduleBitString48)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_schedule", args)) else local.setRelaySchedule(channel, scheduleBitString48)
    }

    override suspend fun setRelaySettings(channel: Int, name: String, mode: Int, setPoint: Float, hysteresis: Float): Response<okhttp3.ResponseBody> {
        val args = mapOf("ch" to channel.toString(), "name" to name, "mode" to mode.toString(), "sp" to setPoint.toString(), "hys" to hysteresis.toString())
        return if (isDemoMode()) demo.setRelaySettings(channel, name, mode, setPoint, hysteresis)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_relay", args)) else local.setRelaySettings(channel, name, mode, setPoint, hysteresis)
    }

    override suspend fun setDoser(channel: Int, name: String, hour: Int, minute: Int, runSeconds: Float, enabled: Int, days: Map<String, String>): Response<okhttp3.ResponseBody> {
        val args = mutableMapOf("ch" to channel.toString(), "name" to name, "h" to hour.toString(), "m" to minute.toString(), "run" to runSeconds.toString(), "enabled" to enabled.toString())
        args.putAll(days)
        return if (isDemoMode()) demo.setDoser(channel, name, hour, minute, runSeconds, enabled, days)
        else if (shouldUseMqtt() && transport.deviceOnline.value) bodyResponse(call("POST", "/api/set_doser", args)) else local.setDoser(channel, name, hour, minute, runSeconds, enabled, days)
    }
}
