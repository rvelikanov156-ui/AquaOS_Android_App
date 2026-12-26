package cc.siliconforge.aquaos.data.network

import cc.siliconforge.aquaos.data.model.AquaStateDto
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response as RetrofitResponse
import java.util.Calendar
import kotlin.math.roundToInt

class DemoAquaApiService : AquaApiService {
    private val stateLock = Any()
    private var state = AquaStateDto(
        deviceId = "AQUAOS-DEMO",
        ssid = "AquaOS Demo Wi-Fi",
        tempWater = 25.4f,
        tempHeatsink = 31.2f,
        bmp280Temperature = 24.7f,
        waterLevel = 72f,
        waterLevelDistanceMm = 56,
        isWaterLevelTemperatureValid = true,
        isWaterLevelValid = true,
        isWaterLevelFresh = true,
        isFanOn = false,
        fanOnTemp = 35f,
        fanMaxTemp = 45f,
        fanStartSpeed = 30,
        fanHysteresis = 1.5f,
        fanSpeedPercent = 68,
        mainLight = listOf(70, 55, 85, 65, 50),
        moonLight = listOf(10, 15, 5, 0, 0),
        activeLight = listOf(70, 55, 85, 65, 50),
        lightState = "day",
        relayNames = listOf("Lighting", "Heater", "CO2", "Filter"),
        relayStates = listOf(true, true, false, true),
        relayModes = listOf(1, 0, 1, 1),
        relaySetPoints = listOf(25f, 25f, 24f, 25f),
        doserNames = listOf("Macro", "Micro", "Iron", "Potassium"),
        doserHours = listOf(9, 10, 11, 12),
        doserMinutes = listOf(0, 30, 0, 30),
        doserRunTenthsSec = listOf(15, 10, 8, 12),
        doserEnabled = listOf(true, true, false, true),
        doserDays = List(4) { List(7) { true } },
        feed1Hour = 9,
        feed2Hour = 18,
        feedDurationMs = 1200
    )
    private var relaySchedules = List(4) { channel ->
        List(48) { slot ->
            when (channel) {
                0 -> slot in 14..37
                1 -> slot in 0..47
                2 -> slot in 20..25
                else -> slot in 0..47
            }
        }
    }

    override suspend fun getState(): AquaStateDto = synchronized(stateLock) {
        val now = Calendar.getInstance()
        state.copy(
            currentHour = now.get(Calendar.HOUR_OF_DAY),
            currentMinute = now.get(Calendar.MINUTE)
        )
    }

    override suspend fun getRelaySchedule(channel: Int): List<Int> = synchronized(stateLock) {
        relaySchedules.getOrElse(channel) { List(48) { false } }.map { if (it) 1 else 0 }
    }

    override suspend fun setMainLight(channel: Int, brightness: Int): RetrofitResponse<ResponseBody> =
        synchronized(stateLock) {
            state = state.copy(
                mainLight = state.mainLight.updatedAt(channel, brightness.coerceIn(0, 100)),
                activeLight = state.activeLight.updatedAt(channel, brightness.coerceIn(0, 100))
            )
            success()
    }

    override suspend fun setMoonLight(channel: Int, brightness: Int): RetrofitResponse<ResponseBody> =
        synchronized(stateLock) {
            state = state.copy(moonLight = state.moonLight.updatedAt(channel, brightness.coerceIn(0, 100)))
            success()
    }

    override suspend fun triggerManualFeed(): RetrofitResponse<ResponseBody> = success()

    override suspend fun syncTime(hour: Int, minute: Int, second: Int): RetrofitResponse<ResponseBody> =
        synchronized(stateLock) {
            state = state.copy(currentHour = hour, currentMinute = minute)
            success()
    }

    override suspend fun setSystemSettings(
        ssid: String,
        password: String,
        gmtOffsetHours: Int
    ): RetrofitResponse<ResponseBody> = synchronized(stateLock) {
        state = state.copy(ssid = ssid, gmtOffsetHours = gmtOffsetHours)
        success()
    }

    override suspend fun setMqttSettings(
        enabled: Int,
        host: String,
        port: Int,
        username: String,
        password: String,
        tls: Int,
        caCertificate: String
    ): RetrofitResponse<ResponseBody> = success()

    override suspend fun setLightTimers(
        onHour: Int,
        onMinute: Int,
        offHour: Int,
        offMinute: Int,
        fadeMinutes: Int,
        moonlightEnabled: Int,
        pauseStartHour: Int,
        pauseStartMinute: Int,
        pauseEndHour: Int,
        pauseEndMinute: Int
    ): RetrofitResponse<ResponseBody> = synchronized(stateLock) {
        state = state.copy(
            lightOnHour = onHour,
            lightOnMinute = onMinute,
            lightOffHour = offHour,
            lightOffMinute = offMinute,
            sunriseFadeMinutes = fadeMinutes,
            isMoonlightEnabled = moonlightEnabled != 0,
            pauseStartHour = pauseStartHour,
            pauseStartMinute = pauseStartMinute,
            pauseEndHour = pauseEndHour,
            pauseEndMinute = pauseEndMinute
        )
        success()
    }

    override suspend fun setFanSettings(
        fanOnTemp: Float,
        maxFanTemp: Float,
        fanStartLevel: Int,
        fanHysteresis: Float
    ): RetrofitResponse<ResponseBody> = synchronized(stateLock) {
        state = state.copy(
            fanOnTemp = fanOnTemp,
            fanMaxTemp = maxFanTemp,
            fanStartSpeed = fanStartLevel,
            fanHysteresis = fanHysteresis
        )
        success()
    }

    override suspend fun calibrateWaterLevel(point: String): RetrofitResponse<ResponseBody> =
        synchronized(stateLock) {
            state = state.copy(
                waterCalibrationPoint = if (point == "full") 1 else 0,
                waterCalibrationResult = 2
            )
            success()
        }

    override suspend fun setFeederSettings(
        feed1Hour: Int,
        feed1Minute: Int,
        feed2Hour: Int,
        feed2Minute: Int,
        durationMs: Int,
        filterPauseEnabled: Int
    ): RetrofitResponse<ResponseBody> = synchronized(stateLock) {
        state = state.copy(
            feed1Hour = feed1Hour,
            feed1Minute = feed1Minute,
            feed2Hour = feed2Hour,
            feed2Minute = feed2Minute,
            feedDurationMs = durationMs,
            feedFilterPauseEnabled = filterPauseEnabled != 0
        )
        success()
    }

    override suspend fun setRelaySchedule(
        channel: Int,
        scheduleBitString48: String
    ): RetrofitResponse<ResponseBody> = synchronized(stateLock) {
        if (channel in relaySchedules.indices && scheduleBitString48.length == 48) {
            relaySchedules = relaySchedules.updatedAt(
                channel,
                scheduleBitString48.map { it == '1' }
            )
        }
        success()
    }

    override suspend fun setRelaySettings(
        channel: Int,
        name: String,
        mode: Int,
        setPoint: Float,
        hysteresis: Float
    ): RetrofitResponse<ResponseBody> = synchronized(stateLock) {
        state = state.copy(
            relayNames = state.relayNames.updatedAt(channel, name),
            relayModes = state.relayModes.updatedAt(channel, mode),
            relaySetPoints = state.relaySetPoints.updatedAt(channel, setPoint),
            relayHysteresis = state.relayHysteresis.updatedAt(channel, hysteresis)
        )
        success()
    }

    override suspend fun setDoser(
        channel: Int,
        name: String,
        hour: Int,
        minute: Int,
        runSeconds: Float,
        enabled: Int,
        days: Map<String, String>
    ): RetrofitResponse<ResponseBody> = synchronized(stateLock) {
        state = state.copy(
            doserNames = state.doserNames.updatedAt(channel, name),
            doserHours = state.doserHours.updatedAt(channel, hour),
            doserMinutes = state.doserMinutes.updatedAt(channel, minute),
            doserRunTenthsSec = state.doserRunTenthsSec.updatedAt(
                channel,
                (runSeconds * 10).roundToInt()
            ),
            doserEnabled = state.doserEnabled.updatedAt(channel, enabled != 0),
            doserDays = state.doserDays.updatedAt(
                channel,
                List(7) { day -> days["day$day"] == "1" }
            )
        )
        success()
    }

    private fun success(): RetrofitResponse<ResponseBody> =
        RetrofitResponse.success("OK".toResponseBody("text/plain".toMediaType()))

    private fun <T> List<T>.updatedAt(index: Int, value: T): List<T> {
        if (index !in indices) return this
        return toMutableList().apply { this[index] = value }
    }
}
