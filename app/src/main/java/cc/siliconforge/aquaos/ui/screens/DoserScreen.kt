package cc.siliconforge.aquaos.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import cc.siliconforge.aquaos.ui.viewmodel.AquaViewModel
import java.util.Locale

private val BgDark = Color(0xFF121212)
private val CardDark = Color(0xFF1E1E1E)
private val CyanAccent = Color(0xFF00BCD4)

private val DayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@Composable
fun DoserScreen(viewModel: AquaViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val calibrationPreferences = remember(context) {
        context.getSharedPreferences("doser_calibration", Context.MODE_PRIVATE)
    }
    var selectedChannel by remember { mutableIntStateOf(0) }

    var name by remember { mutableStateOf("") }
    var hourText by remember { mutableStateOf("9") }
    var minuteText by remember { mutableStateOf("0") }
    var doseTimeSeconds by remember { mutableStateOf("3.0") }
    var flowRateMlSec by remember { mutableStateOf("1.5") }
    var isEnabled by remember { mutableStateOf(false) }
    var daysState by remember { mutableStateOf(List(7) { false }) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Refresh fields only when the channel changes or ESP32 settings actually change.
    LaunchedEffect(
        selectedChannel,
        state.doserNames,
        state.doserHours,
        state.doserMinutes,
        state.doserRunTenthsSec,
        state.doserEnabled,
        state.doserDays
    ) {
        name = state.doserNames.getOrElse(selectedChannel) { "D${selectedChannel + 1}" }
        hourText = state.doserHours.getOrElse(selectedChannel) { 9 }.toString()
        minuteText = state.doserMinutes.getOrElse(selectedChannel) { 0 }.toString()
        isEnabled = state.doserEnabled.getOrElse(selectedChannel) { false }
        daysState = state.doserDays.getOrElse(selectedChannel) { List(7) { false } }
        doseTimeSeconds = String.format(Locale.US, "%.1f", state.getDoserRunSeconds(selectedChannel))
        flowRateMlSec = calibrationPreferences.getString("flow_rate_$selectedChannel", "1.5") ?: "1.5"
        validationError = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Dosing Pumps (Fertilizers)",
            color = CyanAccent,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        TabRow(
            selectedTabIndex = selectedChannel,
            containerColor = CardDark,
            contentColor = CyanAccent
        ) {
            for (i in 0 until 4) {
                Tab(
                    selected = selectedChannel == i,
                    onClick = { selectedChannel = i },
                    text = {
                        Text(
                            text = state.doserNames.getOrElse(i) { "Pump ${i + 1}" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 15) name = it },
                    label = { Text("Pump name (max. 15 characters)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pump enabled", color = Color.White)
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { isEnabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = CyanAccent)
                    )
                }

                HorizontalDivider(color = Color(0xFF333333))

                Text("Dispensing time", color = Color.Gray, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Hour (0-23)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = minuteText,
                        onValueChange = { minuteText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Minute (0-59)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                HorizontalDivider(color = Color(0xFF333333))

                Text("Dose calculator", color = Color.Gray, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = doseTimeSeconds,
                        onValueChange = { doseTimeSeconds = filterTenthsInput(it) },
                        label = { Text("Dose time (sec)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = flowRateMlSec,
                        onValueChange = { flowRateMlSec = it },
                        label = { Text("Calibration (mL/s)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                val enteredRunSeconds = doseTimeSeconds.replace(',', '.').toFloatOrNull()
                val calibrationRate = flowRateMlSec.replace(',', '.').toFloatOrNull()
                val estimatedAmount = if (enteredRunSeconds != null && calibrationRate != null && calibrationRate > 0f) {
                    String.format(Locale.US, "%.1f", enteredRunSeconds * calibrationRate)
                } else {
                    "--"
                }

                Text(
                    text = "Estimated amount: $estimatedAmount mL",
                    color = CyanAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                validationError?.let { Text(it, color = Color(0xFFF44336), fontSize = 13.sp) }

                HorizontalDivider(color = Color(0xFF333333))

                Text("Days of the week", color = Color.Gray, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (day in 0 until 7) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(DayNames[day], color = Color.LightGray, fontSize = 12.sp)
                            Checkbox(
                                checked = daysState.getOrElse(day) { false },
                                onCheckedChange = { checked ->
                                    daysState = daysState.toMutableList().also { it[day] = checked }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        val safeHour = (hourText.toIntOrNull() ?: 0).coerceIn(0, 23)
                        val safeMin = (minuteText.toIntOrNull() ?: 0).coerceIn(0, 59)
                        val runSeconds = enteredRunSeconds
                        validationError = when {
                            runSeconds == null || runSeconds !in 0.1f..30f ->
                                "Dose time must be between 0.1 and 30.0 seconds"
                            calibrationRate == null || calibrationRate <= 0f ->
                                "Calibration must be greater than 0"
                            else -> null
                        }
                        if (validationError != null) return@Button

                        hourText = safeHour.toString()
                        minuteText = safeMin.toString()
                        val roundedRunSeconds = kotlin.math.round(runSeconds!! * 10f) / 10f
                        calibrationPreferences.edit()
                            .putString("flow_rate_$selectedChannel", flowRateMlSec)
                            .apply()

                        viewModel.saveDoserSettings(
                            channel = selectedChannel,
                            name = name,
                            hour = safeHour,
                            minute = safeMin,
                            runSeconds = roundedRunSeconds,
                            enabled = isEnabled,
                            days = daysState
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
                ) {
                    Text("Save pump settings", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }

        }
    }
}

private fun filterTenthsInput(value: String): String {
    val normalized = value.replace(',', '.')
    val decimalIndex = normalized.indexOf('.')
    if (decimalIndex < 0) return normalized.filter(Char::isDigit).take(2)

    val whole = normalized.substring(0, decimalIndex).filter(Char::isDigit).take(2)
    val fraction = normalized.substring(decimalIndex + 1).filter(Char::isDigit).take(1)
    return "$whole.$fraction"
}