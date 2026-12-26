package cc.siliconforge.aquaos.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cc.siliconforge.aquaos.data.model.AquaStateDto
import cc.siliconforge.aquaos.data.network.AquaApiService
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

data class LightCommand(val isMoon: Boolean, val channel: Int, val value: Int)

@OptIn(FlowPreview::class)
class AquaViewModel(private val api: AquaApiService) : ViewModel() {

    private val _uiState = MutableStateFlow(AquaStateDto())
    val uiState: StateFlow<AquaStateDto> = _uiState.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>()
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private var isUserDraggingLight = false
    private val lightCommandFlow = MutableSharedFlow<LightCommand>(extraBufferCapacity = 16)

    init {
        startStatusPolling()
        observeLightCommands()
    }

    private fun startStatusPolling() {
        viewModelScope.launch {
            var consecutiveFailures = 0
            while (isActive) {
                try {
                    val remoteState = api.getState()
                    consecutiveFailures = 0
                    _isConnected.value = true
                    _uiState.update { current ->
                        if (isUserDraggingLight) {
                            current.copy(
                                tempWater = remoteState.tempWater,
                                tempHeatsink = remoteState.tempHeatsink,
                                bmp280Temperature = remoteState.bmp280Temperature,
                                waterLevel = remoteState.waterLevel,
                                compactWaterLevel = remoteState.compactWaterLevel,
                                waterLevelDistanceMm = remoteState.waterLevelDistanceMm,
                                waterEvaporatedLiters = remoteState.waterEvaporatedLiters,
                                isWaterEvaporatedValid = remoteState.isWaterEvaporatedValid,
                                waterLevelPressureHpa = remoteState.waterLevelPressureHpa,
                                isWaterLevelPressureValid = remoteState.isWaterLevelPressureValid,
                                tankWidthCm = remoteState.tankWidthCm,
                                tankLengthCm = remoteState.tankLengthCm,
                                isWaterLevelTemperatureValid = remoteState.isWaterLevelTemperatureValid,
                                isWaterLevelValid = remoteState.isWaterLevelValid,
                                isWaterLevelFresh = remoteState.isWaterLevelFresh,
                                isWaterLevelCalibrationRequired = remoteState.isWaterLevelCalibrationRequired,
                                waterCalibrationPoint = remoteState.waterCalibrationPoint,
                                waterCalibrationResult = remoteState.waterCalibrationResult,
                                waterCalibrationFailureReason = remoteState.waterCalibrationFailureReason,
                                isFanOn = remoteState.isFanOn,
                                fanSpeedPercent = remoteState.fanSpeedPercent,
                                currentHour = remoteState.currentHour,
                                currentMinute = remoteState.currentMinute
                            )
                        } else {
                            remoteState
                        }
                    }
                } catch (e: Exception) {
                    consecutiveFailures++
                    if (consecutiveFailures >= 3) {
                        _isConnected.value = false
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun observeLightCommands() {
        viewModelScope.launch {
            lightCommandFlow
                .sample(120L)
                .collect { cmd ->
                    runCatching {
                        if (cmd.isMoon) api.setMoonLight(cmd.channel, cmd.value)
                        else api.setMainLight(cmd.channel, cmd.value)
                    }
                }
        }
    }

    fun onLightSliderChanged(isMoon: Boolean, channel: Int, newValue: Int) {
        isUserDraggingLight = true
        _uiState.update { state ->
            if (isMoon) {
                val updated = state.moonLight.toMutableList().apply { this[channel] = newValue }
                state.copy(moonLight = updated)
            } else {
                val updated = state.mainLight.toMutableList().apply { this[channel] = newValue }
                state.copy(mainLight = updated)
            }
        }
        lightCommandFlow.tryEmit(LightCommand(isMoon, channel, newValue))
    }

    fun onLightSliderFinished(isMoon: Boolean, channel: Int, finalValue: Int) {
        viewModelScope.launch {
            runCatching {
                if (isMoon) api.setMoonLight(channel, finalValue)
                else api.setMainLight(channel, finalValue)
            }.onFailure { _toastMessage.emit("Failed to save light brightness") }
            delay(300L)
            isUserDraggingLight = false
        }
    }

    fun saveLightTimers(
        onHour: Int,
        onMinute: Int,
        offHour: Int,
        offMinute: Int,
        fadeMinutes: Int,
        moonlightEnabled: Boolean,
        pauseStartHour: Int,
        pauseStartMinute: Int,
        pauseEndHour: Int,
        pauseEndMinute: Int
    ) {
        viewModelScope.launch {
            runCatching {
                api.setLightTimers(
                    onHour, onMinute, offHour, offMinute, fadeMinutes,
                    if (moonlightEnabled) 1 else 0,
                    pauseStartHour, pauseStartMinute, pauseEndHour, pauseEndMinute
                ).requireSuccessfulResponse()
                api.getState()
            }.onSuccess { freshState ->
                _uiState.value = freshState
                _toastMessage.emit("Lighting settings saved")
            }.onFailure {
                _toastMessage.emit("Failed to save lighting settings")
            }
        }
    }

    fun saveFanSettings(onTemp: Float, maxTemp: Float, startLevel: Int, hysteresis: Float) {
        viewModelScope.launch {
            runCatching {
                api.setFanSettings(onTemp, maxTemp, startLevel, hysteresis).requireSuccessfulResponse()
                api.getState()
            }.onSuccess { freshState ->
                _uiState.value = freshState
                _toastMessage.emit("Fan settings saved")
            }.onFailure {
                _toastMessage.emit("Failed to save fan settings")
            }
        }
    }

    fun calibrateWaterLevel(point: String) {
        viewModelScope.launch {
            runCatching {
                api.calibrateWaterLevel(point).requireSuccessfulResponse()
                api.getState()
            }.onSuccess { freshState ->
                _uiState.value = freshState
                _toastMessage.emit("Water level calibration started")
            }.onFailure {
                _toastMessage.emit("Failed to start water level calibration")
            }
        }
    }

    fun saveFeederSettings(
        feed1Hour: Int,
        feed1Minute: Int,
        feed2Hour: Int,
        feed2Minute: Int,
        durationSeconds: Float,
        filterPauseEnabled: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                api.setFeederSettings(
                    feed1Hour, feed1Minute, feed2Hour, feed2Minute,
                    (durationSeconds * 1000).toInt(),
                    if (filterPauseEnabled) 1 else 0
                ).requireSuccessfulResponse()
                api.getState()
            }.onSuccess { freshState ->
                _uiState.value = freshState
                _toastMessage.emit("Feeding settings saved")
            }.onFailure {
                _toastMessage.emit("Failed to save feeding settings")
            }
        }
    }

    fun saveSystemSettings(
        ssid: String,
        password: String,
        gmtOffsetHours: Int,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                api.setSystemSettings(ssid, password, gmtOffsetHours).requireSuccessfulResponse()
            }.onSuccess {
                _toastMessage.emit("Settings saved. Device is restarting")
                onSaved()
            }.onFailure {
                _toastMessage.emit("Failed to save system settings")
            }
        }
    }

    fun saveMqttSettings(
        enabled: Boolean,
        host: String,
        port: Int,
        username: String,
        password: String,
        useTls: Boolean,
        caCertificate: String
    ) {
        viewModelScope.launch {
            runCatching {
                api.setMqttSettings(
                    if (enabled) 1 else 0,
                    host,
                    port,
                    username,
                    password,
                    if (useTls) 1 else 0,
                    caCertificate
                ).requireSuccessfulResponse()
            }.onSuccess {
                _toastMessage.emit("MQTT settings saved")
            }.onFailure {
                _toastMessage.emit("MQTT settings saved on this phone, but the ESP32 could not be updated")
            }
        }
    }

    fun feedNow() {
        viewModelScope.launch {
            runCatching { api.triggerManualFeed().requireSuccessfulResponse() }
                .onSuccess { _toastMessage.emit("Feeder started!") }
                .onFailure { _toastMessage.emit("Failed to communicate with the aquarium") }
        }
    }

    fun syncSmartphoneTime() {
        viewModelScope.launch {
            val now = Calendar.getInstance()
            runCatching {
                api.syncTime(
                    hour = now.get(Calendar.HOUR_OF_DAY),
                    minute = now.get(Calendar.MINUTE),
                    second = now.get(Calendar.SECOND)
                ).requireSuccessfulResponse()
            }.onSuccess {
                _toastMessage.emit("Time synchronized with phone")
            }.onFailure {
                _toastMessage.emit("Failed to synchronize time")
            }
        }
    }

    private fun retrofit2.Response<*>.requireSuccessfulResponse() {
        check(isSuccessful) { "HTTP ${code()}" }
    }

    // Doser and relay schedule methods.
    // ==========================================

    // Save dosing pump settings.
    fun saveDoserSettings(channel: Int, name: String, hour: Int, minute: Int, runSeconds: Float, enabled: Boolean, days: List<Boolean>) {
        viewModelScope.launch {
            val daysMap = days.mapIndexed { idx, active -> "day$idx" to if (active) "1" else "0" }.toMap()
            runCatching {
                api.setDoser(
                    channel = channel,
                    name = name,
                    hour = hour,
                    minute = minute,
                    runSeconds = runSeconds,
                    enabled = if (enabled) 1 else 0,
                    days = daysMap
                ).requireSuccessfulResponse()
            }.onSuccess {
                _toastMessage.emit("Doser settings saved")
                runCatching { api.getState() }
                    .onSuccess { freshState -> _uiState.value = freshState }
                    .onFailure {
                        _toastMessage.emit("Failed to refresh settings after saving")
                    }
            }.onFailure {
                _toastMessage.emit("Failed to save doser settings")
            }
        }
    }

    // Load the relay's 48 schedule slots from ESP32.
    fun loadRelaySchedule(channel: Int, onLoaded: (List<Boolean>) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val responseList = api.getRelaySchedule(channel)
                val boolList = responseList.map { it == 1 }
                onLoaded(boolList)
            }.onFailure {
                _toastMessage.emit("Failed to load relay schedule")
            }
        }
    }

    // Save the relay's 24-hour schedule.
    fun saveRelaySchedule(
        channel: Int,
        slots: List<Boolean>,
        name: String,
        setPoint: Float,
        hysteresis: Float
    ) {
        viewModelScope.launch {
            val bitString = slots.map { if (it) '1' else '0' }.joinToString("")
            runCatching {
                api.setRelaySettings(channel, name, 1, setPoint, hysteresis).requireSuccessfulResponse()
                api.setRelaySchedule(channel, bitString).requireSuccessfulResponse()
                api.getState()
            }.onSuccess { freshState ->
                _uiState.value = freshState
                _toastMessage.emit("Relay schedule saved")
            }.onFailure {
                _toastMessage.emit("Failed to save relay schedule")
            }
        }
    }

    fun saveRelaySettings(channel: Int, name: String, mode: Int, setPoint: Float, hysteresis: Float) {
        viewModelScope.launch {
            runCatching {
                api.setRelaySettings(channel, name, mode, setPoint, hysteresis).requireSuccessfulResponse()
                api.getState()
            }.onSuccess { freshState ->
                _uiState.value = freshState
                _toastMessage.emit("Outlet settings saved")
            }.onFailure {
                _toastMessage.emit("Failed to save outlet settings")
            }
        }
    }
}
