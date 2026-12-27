package cc.siliconforge.aquaos.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.siliconforge.aquaos.ui.viewmodel.AquaViewModel
import cc.siliconforge.aquaos.data.network.MqttSettings

private val BgDark = Color(0xFF121212)
private val CardDark = Color(0xFF1E1E1E)
private val CyanAccent = Color(0xFF00BCD4)
private val GreenSync = Color(0xFF4CAF50)

enum class SystemSettingsSection {
    System,
    Lighting,
    Fan,
    Mqtt,
    Camera,
    WaterLevel
}

@Composable
fun SystemScreen(
    viewModel: AquaViewModel,
    section: SystemSettingsSection,
    areDaySlidersLocked: Boolean,
    areMoonSlidersLocked: Boolean,
    onToggleDaySlidersLock: () -> Unit,
    onToggleMoonSlidersLock: () -> Unit,
    onSectionChange: (SystemSettingsSection) -> Unit,
    firmwareBaseUrl: String,
    onNetworkSettingsSaved: () -> Unit,
    mqttSettings: MqttSettings,
    mqttBrokerConnected: Boolean,
    mqttDeviceOnline: Boolean,
    mqttDeviceId: String,
    onSaveMqttSettings: (MqttSettings) -> Unit,
    isDemoMode: Boolean,
    onDemoModeChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        if (
            section == SystemSettingsSection.System ||
            section == SystemSettingsSection.Mqtt ||
            section == SystemSettingsSection.Camera
        ) {
            TabRow(
                selectedTabIndex = when (section) {
                    SystemSettingsSection.System -> 0
                    SystemSettingsSection.Mqtt -> 1
                    SystemSettingsSection.Camera -> 2
                    else -> 0
                },
                containerColor = CardDark,
                contentColor = CyanAccent
            ) {
                Tab(
                    selected = section == SystemSettingsSection.System,
                    onClick = { onSectionChange(SystemSettingsSection.System) },
                    text = { Text("System") }
                )
                Tab(
                    selected = section == SystemSettingsSection.Mqtt,
                    onClick = { onSectionChange(SystemSettingsSection.Mqtt) },
                    text = { Text("MQTT") }
                )
                Tab(
                    selected = section == SystemSettingsSection.Camera,
                    onClick = { onSectionChange(SystemSettingsSection.Camera) },
                    text = { Text("Camera") }
                )
            }
        }

        when (section) {
            SystemSettingsSection.System -> SystemSettings(
                viewModel,
                firmwareBaseUrl,
                onNetworkSettingsSaved,
                isDemoMode,
                onDemoModeChange
            )
            SystemSettingsSection.Lighting -> LightingSettings(
                viewModel = viewModel,
                areDaySlidersLocked = areDaySlidersLocked,
                areMoonSlidersLocked = areMoonSlidersLocked,
                onToggleDaySlidersLock = onToggleDaySlidersLock,
                onToggleMoonSlidersLock = onToggleMoonSlidersLock
            )
            SystemSettingsSection.Fan -> FanSettings(viewModel)
            SystemSettingsSection.Mqtt -> MqttSettingsScreen(
                settings = mqttSettings,
                brokerConnected = mqttBrokerConnected,
                deviceOnline = mqttDeviceOnline,
                discoveredDeviceId = mqttDeviceId,
                onSave = onSaveMqttSettings
            )
            SystemSettingsSection.Camera -> CameraSettings()
            SystemSettingsSection.WaterLevel -> WaterLevelSettings(viewModel)
        }
    }
}

@Composable
private fun CameraSettings() {
    val context = LocalContext.current
    val appSettings = remember {
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
    }
    var localUrl by remember {
        mutableStateOf(appSettings.getString("camera_local_url", "").orEmpty())
    }
    var youtubeUrl by remember {
        mutableStateOf(appSettings.getString("camera_youtube_url", "").orEmpty())
    }

    SettingsColumn {
        Text("Camera Settings", color = CyanAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        SettingsCard {
            Text("Stream URLs", color = Color.White, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = localUrl,
                onValueChange = { localUrl = it },
                label = { Text("Local Stream URL (MediaMTX)") },
                placeholder = { Text("rtsp://192.168.0.220:8554/cam") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = youtubeUrl,
                onValueChange = { youtubeUrl = it },
                label = { Text("Remote Stream URL (YouTube)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(
                onClick = {
                    appSettings.edit()
                        .putString("camera_local_url", localUrl.trim())
                        .putString("camera_youtube_url", youtubeUrl.trim())
                        .apply()
                    Toast.makeText(context, "Camera settings saved", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Save", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun WaterLevelSettings(viewModel: AquaViewModel) {
    val state by viewModel.uiState.collectAsState()
    val isCalibrationPending = state.waterCalibrationResult == 1
    val levelCm = if (state.isWaterLevelFresh && state.isWaterLevelValid) {
        "%.1f cm".format(state.aquariumWaterLevelCm)
    } else {
        "-- cm"
    }
    val levelPercent = if (state.isWaterLevelFresh && state.isWaterLevelValid) {
        "${state.aquariumWaterLevel.coerceAtLeast(0f).toInt()}%"
    } else {
        "--%"
    }
    val ambientTemperature = if (
        state.isWaterLevelFresh && state.isWaterLevelTemperatureValid
    ) {
        "%.1f °C".format(state.bmp280Temperature)
    } else {
        "-- °C"
    }
    val atmosphericPressure = if (
        state.isWaterLevelFresh && state.isWaterLevelPressureValid
    ) {
        "%.1f hPa".format(state.waterLevelPressureHpa)
    } else {
        "-- hPa"
    }
    val evaporatedLiters = if (
        state.isWaterLevelFresh && state.isWaterEvaporatedValid
    ) {
        if (state.waterEvaporatedLiters < -0.05f) {
            "+%.1f L (overflow)".format(-state.waterEvaporatedLiters)
        } else {
            "%.1f L".format(state.waterEvaporatedLiters.coerceAtLeast(0f))
        }
    } else {
        "-- L"
    }

    SettingsColumn {
        Text(
            "Aquarium Water Level",
            color = CyanAccent,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Level:", color = Color.LightGray)
                Text(levelCm, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Level:", color = Color.LightGray)
                Text(levelPercent, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Evaporated:", color = Color.LightGray)
                Text(
                    evaporatedLiters,
                    color = if (state.isWaterOverflow) Color(0xFFFF5252) else Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Temp. Ambient:", color = Color.LightGray)
                Text(ambientTemperature, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Pressure:", color = Color.LightGray)
                Text(atmosphericPressure, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        SettingsCard {
            Text(
                "Sensor Calibration",
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                waterCalibrationStatus(state),
                color = Color.LightGray,
                fontSize = 13.sp
            )
            Button(
                onClick = { viewModel.calibrateWaterLevel("full") },
                enabled = !isCalibrationPending,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Calibrate 100% (full tank)", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { viewModel.calibrateWaterLevel("safe") },
                enabled = !isCalibrationPending,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800))
            ) {
                Text("Calibrate 0% (safe mark)", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun waterCalibrationStatus(state: cc.siliconforge.aquaos.data.model.AquaStateDto): String =
    when (state.waterCalibrationResult) {
        1 -> if (state.waterCalibrationPoint == 1) "Capturing full level..." else "Capturing safe level..."
        2 -> if (state.waterCalibrationPoint == 1) "100% saved" else "0% saved"
        3 -> when (state.waterCalibrationFailureReason) {
            2 -> "Sensor error; check echo"
            3 -> "Level unstable; retry"
            4 -> "Invalid full/safe pair"
            5 -> "EEPROM save failed"
            else -> "Calibration failed"
        }
        4 -> "Monitor did not respond"
        else -> if (state.isWaterLevelValid && state.isWaterLevelCalibrationRequired) {
            "Calibrate safe level"
        } else if (state.isWaterLevelValid) {
            "Both reference points ready"
        } else {
            "Calibrate full and safe levels"
        }
    }

@Composable
private fun MqttSettingsScreen(
    settings: MqttSettings,
    brokerConnected: Boolean,
    deviceOnline: Boolean,
    discoveredDeviceId: String,
    onSave: (MqttSettings) -> Unit
) {
    var enabled by remember(settings) { mutableStateOf(settings.enabled) }
    var host by remember(settings) { mutableStateOf(settings.host) }
    var port by remember(settings) { mutableStateOf(settings.port.toString()) }
    var username by remember(settings) { mutableStateOf(settings.username) }
    var password by remember(settings) { mutableStateOf(settings.password) }
    var caCertificate by remember(settings) { mutableStateOf(settings.caCertificate) }
    var useTls by remember(settings) { mutableStateOf(settings.useTls) }
    var deviceId by remember(settings) { mutableStateOf(settings.deviceId) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val topicDeviceId = deviceId.trim().ifBlank { discoveredDeviceId }

    SettingsColumn {
        Text("Remote access", color = CyanAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        SettingsCard {
            Text("Connection status", color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(
                "Broker: ${if (brokerConnected) "Connected" else "Not connected"}",
                color = if (brokerConnected) GreenSync else Color.LightGray
            )
            Text(
                "Aquarium: ${if (deviceOnline) "Online" else "Offline"}",
                color = if (deviceOnline) GreenSync else Color.LightGray
            )
        }

        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
                )
                Text("Enable MQTT remote access", color = Color.White)
            }
            Text(
                "Enter a broker reachable from both the phone and ESP32. Use a device-restricted broker account. TLS requires the broker's single root CA certificate in PEM format.",
                color = Color.LightGray,
                fontSize = 13.sp
            )
            OutlinedTextField(
                value = deviceId,
                onValueChange = { deviceId = it },
                label = { Text("Aquarium Device ID (optional)") },
                placeholder = { Text("Auto-detected from ESP32") },
                supportingText = {
                    Text("Enter the same ID configured on the ESP32, or leave blank to use the locally discovered ID.")
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = enabled
            )
            OutlinedTextField(
                value = if (topicDeviceId.isBlank()) "Not available" else "aquaos/$topicDeviceId/",
                onValueChange = {},
                label = { Text("MQTT topic prefix") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                readOnly = true,
                enabled = false
            )
            OutlinedTextField(
                value = host,
                onValueChange = { host = it.trim() },
                label = { Text("Broker host") },
                placeholder = { Text("mqtt.example.com") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = enabled
            )
            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter(Char::isDigit).take(5) },
                label = { Text("Port") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = enabled
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username (optional)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = enabled
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password (optional)") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = enabled
            )
            if (useTls) {
                OutlinedTextField(
                    value = caCertificate,
                    onValueChange = { caCertificate = it },
                    label = { Text("Broker CA certificate (PEM)") },
                    placeholder = { Text("-----BEGIN CERTIFICATE-----") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                    enabled = enabled
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = useTls,
                    onCheckedChange = { useTls = it },
                    enabled = enabled,
                    colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
                )
                Text("Use TLS encryption (recommended, port 8883)", color = Color.LightGray)
            }
            validationError?.let { Text(it, color = Color(0xFFF44336), fontSize = 13.sp) }
            Button(
                onClick = {
                    val parsedPort = port.toIntOrNull()
                    validationError = when {
                        enabled && host.isBlank() -> "Enter a broker host"
                        enabled && host.contains("://") -> "Enter only the broker host name, without a protocol"
                        deviceId.length > 32 -> "Device ID must be 32 characters or fewer"
                        deviceId.any { ch ->
                            !(ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '-' || ch == '_')
                        } -> "Device ID may contain only letters, digits, hyphens, and underscores"
                        parsedPort == null || parsedPort !in 1..65535 -> "Enter a valid broker port"
                        enabled && useTls && !caCertificate.startsWith("-----BEGIN CERTIFICATE-----") ->
                            "Enter the broker CA certificate in PEM format"
                        enabled && useTls && (!caCertificate.trimEnd().endsWith("-----END CERTIFICATE-----") || caCertificate.length > 3500) ->
                            "Enter one PEM certificate under 3500 characters"
                        else -> null
                    }
                    if (validationError == null) {
                        onSave(
                            MqttSettings(
                                enabled,
                                host.trim(),
                                parsedPort!!,
                                username,
                                password,
                                caCertificate,
                                useTls,
                                deviceId.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Save MQTT Settings", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SystemSettings(
    viewModel: AquaViewModel,
    firmwareBaseUrl: String,
    onNetworkSettingsSaved: () -> Unit,
    isDemoMode: Boolean,
    onDemoModeChange: (Boolean) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val isConnected by viewModel.isConnected.collectAsState()
    val context = LocalContext.current
    var wifiName by remember { mutableStateOf("") }
    var wifiPassword by remember { mutableStateOf("") }
    var gmtOffset by remember { mutableStateOf("1") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.ssid, state.gmtOffsetHours) {
        wifiName = state.ssid
        gmtOffset = state.gmtOffsetHours.toString()
    }

    SettingsColumn {
        Text("System and Network", color = CyanAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Demo Mode", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Explore the app with sample aquarium data. No device commands are sent.",
                        color = Color.LightGray,
                        fontSize = 13.sp
                    )
                }
                Switch(checked = isDemoMode, onCheckedChange = onDemoModeChange)
            }
        }

        SettingsCard {
            Text("Device Status", color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isDemoMode) "Demo data" else if (isConnected) "Connected" else "Not connected",
                color = if (isDemoMode) CyanAccent else if (isConnected) GreenSync else Color(0xFFF44336)
            )
            Text("Device time: ${state.formattedDeviceTime}", color = Color.LightGray)
            if (state.ssid.isNotBlank()) Text("Wi-Fi: ${state.ssid}", color = Color.LightGray)
        }

        SettingsCard {
            Text("Wi-Fi and Time Zone", color = Color.White, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = wifiName,
                onValueChange = { wifiName = it },
                label = { Text("Wi-Fi network name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = wifiPassword,
                onValueChange = { wifiPassword = it },
                label = { Text("New Wi-Fi password") },
                placeholder = { Text("Leave blank to keep unchanged") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = gmtOffset,
                onValueChange = { gmtOffset = it.filter { ch -> ch == '-' || ch.isDigit() }.take(3) },
                label = { Text("UTC time zone (−12…+14)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            validationError?.let { Text(it, color = Color(0xFFF44336), fontSize = 13.sp) }
            Button(
                onClick = {
                    val parsedGmt = gmtOffset.toIntOrNull()
                    validationError = when {
                        wifiName.isBlank() -> "Enter a Wi-Fi network name"
                        parsedGmt == null || parsedGmt !in -12..14 -> "Time zone must be between −12 and +14"
                        else -> null
                    }
                    if (validationError == null) {
                        viewModel.saveSystemSettings(
                            wifiName.trim(),
                            wifiPassword,
                            parsedGmt!!,
                            onNetworkSettingsSaved
                        )
                        wifiPassword = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Save and Restart", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        SettingsCard {
            Text("Time", color = Color.White, fontWeight = FontWeight.SemiBold)
            Text("Current ESP32 time: ${state.formattedDeviceTime}", color = Color.LightGray)
            Button(
                onClick = { viewModel.syncSmartphoneTime() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Sync with phone", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        SettingsCard {
            Text("Firmware Updates", color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(
                "Controller and display updates are available in the device web interface.",
                color = Color.LightGray,
                fontSize = 13.sp
            )
            Button(
                onClick = { openDevicePage(context, firmwareBaseUrl, "/update") },
                enabled = !isDemoMode,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Update ESP32", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { openDevicePage(context, firmwareBaseUrl, "/") },
                enabled = !isDemoMode,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A2BE2))
            ) {
                Text("Update display", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LightingSettings(
    viewModel: AquaViewModel,
    areDaySlidersLocked: Boolean,
    areMoonSlidersLocked: Boolean,
    onToggleDaySlidersLock: () -> Unit,
    onToggleMoonSlidersLock: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var onTime by remember { mutableStateOf("08:00") }
    var offTime by remember { mutableStateOf("20:00") }
    var fadeMinutes by remember { mutableStateOf("30") }
    var moonlightEnabled by remember { mutableStateOf(true) }
    var pauseEnabled by remember { mutableStateOf(false) }
    var pauseStart by remember { mutableStateOf("12:00") }
    var pauseEnd by remember { mutableStateOf("13:00") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        state.lightOnHour, state.lightOnMinute, state.lightOffHour, state.lightOffMinute,
        state.sunriseFadeMinutes, state.isMoonlightEnabled, state.pauseStartHour,
        state.pauseStartMinute, state.pauseEndHour, state.pauseEndMinute
    ) {
        onTime = formatTime(state.lightOnHour, state.lightOnMinute)
        offTime = formatTime(state.lightOffHour, state.lightOffMinute)
        fadeMinutes = state.sunriseFadeMinutes.toString()
        moonlightEnabled = state.isMoonlightEnabled
        pauseEnabled = state.pauseStartHour != 25 && state.pauseEndHour != 25
        pauseStart = formatTime(state.pauseStartHour, state.pauseStartMinute)
        pauseEnd = formatTime(state.pauseEndHour, state.pauseEndMinute)
    }

    SettingsColumn {
        Text("Lighting Settings", color = CyanAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Day Channel Brightness", color = Color.White, fontWeight = FontWeight.SemiBold)
                SliderLockButton(areDaySlidersLocked, onToggleDaySlidersLock)
            }
            for (channel in state.mainLight.indices) {
                BrightnessSlider(
                    label = lightChannelName(channel),
                    value = state.mainLight[channel],
                    onValueChange = { viewModel.onLightSliderChanged(false, channel, it) },
                    onValueChangeFinished = {
                        viewModel.onLightSliderFinished(false, channel, state.mainLight[channel])
                    },
                    enabled = !areDaySlidersLocked
                )
            }
        }

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Moon Channel Brightness", color = Color.White, fontWeight = FontWeight.SemiBold)
                SliderLockButton(areMoonSlidersLocked, onToggleMoonSlidersLock)
            }
            for (channel in state.moonLight.indices) {
                BrightnessSlider(
                    label = lightChannelName(channel),
                    value = state.moonLight[channel],
                    onValueChange = { viewModel.onLightSliderChanged(true, channel, it) },
                    onValueChangeFinished = {
                        viewModel.onLightSliderFinished(true, channel, state.moonLight[channel])
                    },
                    enabled = !areMoonSlidersLocked
                )
            }
        }

        SettingsCard {
            Text("Lighting Schedule", color = Color.White, fontWeight = FontWeight.SemiBold)
            TimeSettingField("Sunrise / turn on", onTime) { onTime = it }
            TimeSettingField("Sunset / turn off", offTime) { offTime = it }
            OutlinedTextField(
                value = fadeMinutes,
                onValueChange = { fadeMinutes = it.filter(Char::isDigit).take(4) },
                label = { Text("Sunrise and sunset duration (min)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = moonlightEnabled,
                    onCheckedChange = { moonlightEnabled = it },
                    colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
                )
                Text("Enable moonlight at night", color = Color.LightGray)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = pauseEnabled,
                    onCheckedChange = { pauseEnabled = it },
                    colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
                )
                Text("Daytime pause", color = Color.LightGray)
            }
            if (pauseEnabled) {
                TimeSettingField("Pause start", pauseStart) { pauseStart = it }
                TimeSettingField("Pause end", pauseEnd) { pauseEnd = it }
            }
            validationError?.let { Text(it, color = Color(0xFFF44336), fontSize = 13.sp) }
            Button(
                onClick = {
                    val start = parseTime(onTime)
                    val end = parseTime(offTime)
                    val pauseFrom = if (pauseEnabled) parseTime(pauseStart) else 25 to 0
                    val pauseUntil = if (pauseEnabled) parseTime(pauseEnd) else 25 to 0
                    val fade = fadeMinutes.toIntOrNull()
                    validationError = when {
                        start == null || end == null || pauseFrom == null || pauseUntil == null ->
                            "Enter time in HH:MM format"
                        fade == null || fade !in 0..1440 -> "Duration must be between 0 and 1440 minutes"
                        else -> null
                    }
                    if (validationError == null) {
                        viewModel.saveLightTimers(
                            start!!.first, start.second, end!!.first, end.second, fade!!,
                            moonlightEnabled, pauseFrom!!.first, pauseFrom.second,
                            pauseUntil!!.first, pauseUntil.second
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Save Schedule", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FanSettings(viewModel: AquaViewModel) {
    val state by viewModel.uiState.collectAsState()
    var turnOnTemperature by remember { mutableStateOf("30") }
    var maxTemperature by remember { mutableStateOf("40") }
    var startSpeed by remember { mutableStateOf("30") }
    var hysteresis by remember { mutableStateOf("5") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.fanOnTemp, state.fanMaxTemp, state.fanStartSpeed, state.fanHysteresis) {
        turnOnTemperature = state.fanOnTemp.toString()
        maxTemperature = state.fanMaxTemp.toString()
        startSpeed = state.fanStartSpeed.toString()
        hysteresis = state.fanHysteresis.toString()
    }

    SettingsColumn {
        Text("Fan Settings", color = CyanAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        SettingsCard {
            NumberSettingField("Turn on at heatsink temperature (°C)", turnOnTemperature) {
                turnOnTemperature = it
            }
            NumberSettingField("Maximum speed at heatsink temperature (°C)", maxTemperature) {
                maxTemperature = it
            }
            NumberSettingField("Starting speed (%)", startSpeed) {
                startSpeed = it
            }
            NumberSettingField("Hysteresis (°C)", hysteresis) {
                hysteresis = it
            }
            validationError?.let { Text(it, color = Color(0xFFF44336), fontSize = 13.sp) }
            Button(
                onClick = {
                    val on = turnOnTemperature.replace(',', '.').toFloatOrNull()
                    val max = maxTemperature.replace(',', '.').toFloatOrNull()
                    val start = startSpeed.toIntOrNull()
                    val hyst = hysteresis.replace(',', '.').toFloatOrNull()
                    validationError = when {
                        on == null || max == null || start == null || hyst == null ->
                            "Enter numeric values in all fields"
                        max <= on -> "Maximum temperature must be above the turn-on temperature"
                        start !in 0..100 -> "Starting speed must be between 0 and 100%"
                        hyst < 0f -> "Hysteresis cannot be negative"
                        else -> null
                    }
                    if (validationError == null) {
                        viewModel.saveFanSettings(on!!, max!!, start!!, hyst!!)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Save Settings", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SliderLockButton(isLocked: Boolean, onClick: () -> Unit) {
    val lockColor = if (isLocked) Color(0xFFE53935) else Color(0xFF4CAF50)

    IconButton(onClick = onClick) {
        Canvas(
            modifier = Modifier
                .size(24.dp)
                .semantics {
                    contentDescription = if (isLocked) {
                        "Unlock settings"
                    } else {
                        "Lock settings"
                    }
                }
        ) {
            val shackle = Path().apply {
                moveTo(size.width * 0.32f, size.height * 0.52f)
                lineTo(size.width * 0.32f, size.height * 0.36f)
                cubicTo(
                    size.width * 0.32f, size.height * 0.04f,
                    size.width * 0.68f, size.height * 0.04f,
                    size.width * 0.68f, size.height * 0.36f
                )
                if (isLocked) {
                    lineTo(size.width * 0.68f, size.height * 0.52f)
                }
            }
            drawPath(
                path = shackle,
                color = lockColor,
                style = Stroke(width = size.width * 0.09f, cap = StrokeCap.Round)
            )
            drawRoundRect(
                color = lockColor,
                topLeft = Offset(size.width * 0.2f, size.height * 0.44f),
                size = Size(size.width * 0.6f, size.height * 0.5f),
                cornerRadius = CornerRadius(size.width * 0.08f)
            )
        }
    }
}

@Composable
private fun BrightnessSlider(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: () -> Unit,
    enabled: Boolean
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = Color.LightGray, fontSize = 13.sp)
            Text("$value%", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt()) },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..100f,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = CyanAccent,
                activeTrackColor = CyanAccent,
                disabledThumbColor = Color.LightGray,
                disabledActiveTrackColor = CyanAccent.copy(alpha = 0.5f),
                disabledInactiveTrackColor = Color.DarkGray
            )
        )
    }
}

@Composable
private fun TimeSettingField(label: String, value: String, onValueChange: (String) -> Unit) {
    val timeParts = value.split(':', limit = 2)
    val hour = timeParts.getOrElse(0) { "" }
    val minute = timeParts.getOrElse(1) { "" }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Color.LightGray, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = hour,
                onValueChange = { onValueChange("${it.filter(Char::isDigit).take(2)}:$minute") },
                label = { Text("Hour") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = minute,
                onValueChange = { onValueChange("$hour:${it.filter(Char::isDigit).take(2)}") },
                label = { Text("Minute") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
    }
}

@Composable
private fun NumberSettingField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}

@Composable
private fun SettingsColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

private fun lightChannelName(channel: Int): String =
    listOf("RED (660nm)", "BLUE (450nm)", "WHITE 1", "WHITE 2", "WHITE 3").getOrElse(channel) {
        "Channel ${channel + 1}"
    }

private fun formatTime(hour: Int, minute: Int): String =
    if (hour == 25) "" else "%02d:%02d".format(hour, minute)

private fun parseTime(value: String): Pair<Int, Int>? {
    val parts = value.split(':')
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return hour to minute
}

private fun openDevicePage(context: android.content.Context, baseUrl: String, path: String) {
    val url = baseUrl.trimEnd('/') + path
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (error: ActivityNotFoundException) {
        Toast.makeText(context, "No app found to open this page", Toast.LENGTH_SHORT).show()
    }
}
