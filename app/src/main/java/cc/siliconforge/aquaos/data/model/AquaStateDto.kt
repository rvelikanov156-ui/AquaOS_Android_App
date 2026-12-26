package cc.siliconforge.aquaos.data.model

import com.google.gson.annotations.SerializedName

data class AquaStateDto(
    @SerializedName("deviceId") val deviceId: String = "",
    @SerializedName("ssid") val ssid: String = "",
    @SerializedName("gmt") val gmtOffsetHours: Int = 1,
    @SerializedName("cH") val currentHour: Int = 0,
    @SerializedName("cM") val currentMinute: Int = 0,

    // Temperature and cooling.
    @SerializedName("tW") val tempWater: Float = 0f,
    @SerializedName("tH") val tempHeatsink: Float = 0f,
    @SerializedName(
        value = "waterLevelTemperatureC",
        alternate = ["bmp280Temperature", "tA", "tB"]
    ) val bmp280Temperature: Float = 0f,
    @SerializedName("waterLevel") val waterLevel: Float = 0f,
    @SerializedName("wL") val compactWaterLevel: Float = 0f,
    @SerializedName("waterLevelDistanceMm") val waterLevelDistanceMm: Int = 0,
    @SerializedName("waterEvaporatedLiters") val waterEvaporatedLiters: Float = 0f,
    @SerializedName("waterEvaporatedValid") val isWaterEvaporatedValid: Boolean = false,
    @SerializedName("waterLevelPressureHpa") val waterLevelPressureHpa: Float = 0f,
    @SerializedName("waterLevelPressureValid") val isWaterLevelPressureValid: Boolean = false,
    @SerializedName("tankW") val tankWidthCm: Float = 38f,
    @SerializedName("tankL") val tankLengthCm: Float = 98f,
    @SerializedName("waterLevelTemperatureValid") val isWaterLevelTemperatureValid: Boolean = false,
    @SerializedName("waterLevelValid") val isWaterLevelValid: Boolean = false,
    @SerializedName("waterLevelFresh") val isWaterLevelFresh: Boolean = false,
    @SerializedName("waterLevelCalibrationRequired") val isWaterLevelCalibrationRequired: Boolean = false,
    @SerializedName("waterCalibrationPoint") val waterCalibrationPoint: Int = 0,
    @SerializedName("waterCalibrationResult") val waterCalibrationResult: Int = 0,
    @SerializedName("waterCalibrationFailureReason") val waterCalibrationFailureReason: Int = 0,
    @SerializedName("fan") val isFanOn: Boolean = false,
    @SerializedName("fOn") val fanOnTemp: Float = 35f,
    @SerializedName("fMax") val fanMaxTemp: Float = 45f,
    @SerializedName("fStart") val fanStartSpeed: Int = 30,
    @SerializedName("fHys") val fanHysteresis: Float = 1.5f,
    @SerializedName(
        value = "fanSpeed",
        alternate = ["fSp", "fanLevel", "fanPwm"]
    ) val fanSpeedPercent: Int = -1,

    // Five light channels: [RED, BLUE, WHITE 1, WHITE 2, WHITE 3].
    @SerializedName("l") val mainLight: List<Int> = listOf(0, 0, 0, 0, 0),
    @SerializedName("m") val moonLight: List<Int> = listOf(0, 0, 0, 0, 0),
    @SerializedName("activeLight") val activeLight: List<Int> = listOf(0, 0, 0, 0, 0),
    @SerializedName("lightState") val lightState: String = "off",

    // Lighting timers and daytime pause.
    @SerializedName("lOnH") val lightOnHour: Int = 9,
    @SerializedName("lOnM") val lightOnMinute: Int = 0,
    @SerializedName("lOffH") val lightOffHour: Int = 21,
    @SerializedName("lOffM") val lightOffMinute: Int = 0,
    @SerializedName("fade") val sunriseFadeMinutes: Int = 30,
    @SerializedName("moonEn") val isMoonlightEnabled: Boolean = true,
    @SerializedName("pStH") val pauseStartHour: Int = 25, // 25 = disabled
    @SerializedName("pStM") val pauseStartMinute: Int = 0,
    @SerializedName("pEnH") val pauseEndHour: Int = 25,
    @SerializedName("pEnM") val pauseEndMinute: Int = 0,

    // Four relay channels.
    @SerializedName("rName") val relayNames: List<String> = listOf("Ch1", "Ch2", "Ch3", "Ch4"),
    @SerializedName("rState") val relayStates: List<Boolean> = listOf(false, false, false, false),
    @SerializedName("rCtrl") val relayModes: List<Int> = listOf(1, 1, 1, 1), // 0 = thermostat, 1 = timer
    @SerializedName("rSP") val relaySetPoints: List<Float> = listOf(25f, 25f, 25f, 25f),
    @SerializedName("rHys") val relayHysteresis: List<Float> = listOf(0.5f, 0.5f, 0.5f, 0.5f),

    // Four fertilizer dosing channels.
    @SerializedName("dName") val doserNames: List<String> = listOf("D1", "D2", "D3", "D4"),
    @SerializedName("dHr") val doserHours: List<Int> = listOf(9, 9, 9, 9),
    @SerializedName("dMin") val doserMinutes: List<Int> = listOf(0, 0, 0, 0),
    @SerializedName("dRun") val doserRunTenthsSec: List<Int> = listOf(10, 10, 10, 10), // Tenths of a second (1..300).
    @SerializedName("dEnabled") val doserEnabled: List<Boolean> = listOf(false, false, false, false),
    @SerializedName("dDays") val doserDays: List<List<Boolean>> = List(4) { List(7) { false } },

    // Automatic feeder.
    @SerializedName("fd1H") val feed1Hour: Int = 25, // 25 = disabled
    @SerializedName("fd1M") val feed1Minute: Int = 0,
    @SerializedName("fd2H") val feed2Hour: Int = 25,
    @SerializedName("fd2M") val feed2Minute: Int = 0,
    @SerializedName("fdDur") val feedDurationMs: Int = 1000,
    @SerializedName("fdPause") val feedFilterPauseEnabled: Boolean = true
) {
    val isFeed1Enabled: Boolean get() = feed1Hour != 25
    val isFeed2Enabled: Boolean get() = feed2Hour != 25
    val feedDurationSeconds: Float get() = feedDurationMs / 1000f
    val aquariumWaterLevel: Float get() =
        if (waterLevel > 0f) waterLevel else compactWaterLevel
    val aquariumWaterLevelCm: Float get() = waterLevelDistanceMm / 10f
    val isWaterOverflow: Boolean
        get() = isWaterLevelFresh && isWaterLevelValid && aquariumWaterLevel > 100f
    val actualFanSpeedPercent: Int
        get() {
            if (fanSpeedPercent >= 0) return fanSpeedPercent.coerceIn(0, 100)
            if (!isFanOn || tempHeatsink < fanOnTemp) return 0

            val startLevel = fanStartSpeed.coerceIn(0, 100)
            val tempRange = (fanMaxTemp - fanOnTemp).coerceAtLeast(0.5f)
            val progress = ((tempHeatsink - fanOnTemp) / tempRange).coerceIn(0f, 1f)
            val targetSpeed = startLevel + progress * progress * (100 - startLevel)
            return targetSpeed.toInt().coerceIn(0, 100)
        }
    val formattedDeviceTime: String get() = "%02d:%02d".format(currentHour, currentMinute)
    
    fun getDoserRunSeconds(channel: Int): Float =
        (doserRunTenthsSec.getOrElse(channel) { 10 }.coerceIn(1, 300)) / 10f
}