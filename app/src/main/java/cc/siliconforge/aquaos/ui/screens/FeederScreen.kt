package cc.siliconforge.aquaos.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.siliconforge.aquaos.ui.viewmodel.AquaViewModel

private val BgDark = Color(0xFF121212)
private val CardDark = Color(0xFF1E1E1E)
private val CyanAccent = Color(0xFF00BCD4)

@Composable
fun FeederScreen(viewModel: AquaViewModel) {
    val state by viewModel.uiState.collectAsState()
    var feed1Enabled by remember { mutableStateOf(false) }
    var feed1Hour by remember { mutableStateOf("8") }
    var feed1Minute by remember { mutableStateOf("0") }
    var feed2Enabled by remember { mutableStateOf(false) }
    var feed2Hour by remember { mutableStateOf("18") }
    var feed2Minute by remember { mutableStateOf("0") }
    var duration by remember { mutableStateOf("5.0") }
    var filterPauseEnabled by remember { mutableStateOf(true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        state.feed1Hour,
        state.feed1Minute,
        state.feed2Hour,
        state.feed2Minute,
        state.feedDurationMs,
        state.feedFilterPauseEnabled
    ) {
        feed1Enabled = state.isFeed1Enabled
        feed1Hour = state.feed1Hour.takeIf { it in 0..23 }?.toString() ?: "8"
        feed1Minute = state.feed1Minute.toString()
        feed2Enabled = state.isFeed2Enabled
        feed2Hour = state.feed2Hour.takeIf { it in 0..23 }?.toString() ?: "18"
        feed2Minute = state.feed2Minute.toString()
        duration = "%.1f".format(state.feedDurationSeconds)
        filterPauseEnabled = state.feedFilterPauseEnabled
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Feeding Settings", color = CyanAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FeedingTimeRow(
                    label = "Feeding 1",
                    enabled = feed1Enabled,
                    hour = feed1Hour,
                    minute = feed1Minute,
                    onEnabledChange = { feed1Enabled = it },
                    onHourChange = { feed1Hour = it },
                    onMinuteChange = { feed1Minute = it }
                )
                FeedingTimeRow(
                    label = "Feeding 2",
                    enabled = feed2Enabled,
                    hour = feed2Hour,
                    minute = feed2Minute,
                    onEnabledChange = { feed2Enabled = it },
                    onHourChange = { feed2Hour = it },
                    onMinuteChange = { feed2Minute = it }
                )
                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it },
                    label = { Text("Feed duration (sec)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = filterPauseEnabled,
                        onCheckedChange = { filterPauseEnabled = it },
                        colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
                    )
                    Text(
                        "Pause Filter for 10 minutes during scheduled feeding",
                        color = Color.White
                    )
                }
                validationError?.let { Text(it, color = Color(0xFFF44336), fontSize = 13.sp) }
                Button(
                    onClick = {
                        val first = parseFeedingTime(feed1Enabled, feed1Hour, feed1Minute)
                        val second = parseFeedingTime(feed2Enabled, feed2Hour, feed2Minute)
                        val durationSeconds = duration.replace(',', '.').toFloatOrNull()
                        validationError = when {
                            first == null || second == null -> "Enter a valid time (hours 0–23, minutes 0–59)"
                            durationSeconds == null || durationSeconds !in 0.1f..60f -> "Duration must be between 0.1 and 60 seconds"
                            else -> null
                        }
                        if (validationError == null) {
                            viewModel.saveFeederSettings(
                                first!!.first, first.second,
                                second!!.first, second.second,
                                durationSeconds!!,
                                filterPauseEnabled
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
                ) {
                    Text("Save settings", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }

        Button(
            onClick = { viewModel.feedNow() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800))
        ) {
            Text("Feed now", color = Color.Black, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FeedingTimeRow(
    label: String,
    enabled: Boolean,
    hour: String,
    minute: String,
    onEnabledChange: (Boolean) -> Unit,
    onHourChange: (String) -> Unit,
    onMinuteChange: (String) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = enabled,
            onCheckedChange = onEnabledChange,
            colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
        )
        Text(label, color = Color.White, modifier = Modifier.weight(1f))
        OutlinedTextField(
            value = hour,
            onValueChange = { onHourChange(it.filter(Char::isDigit).take(2)) },
            label = { Text("h") },
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.7f),
            singleLine = true
        )
        OutlinedTextField(
            value = minute,
            onValueChange = { onMinuteChange(it.filter(Char::isDigit).take(2)) },
            label = { Text("min") },
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.7f),
            singleLine = true
        )
    }
}

private fun parseFeedingTime(enabled: Boolean, hour: String, minute: String): Pair<Int, Int>? {
    if (!enabled) return 25 to 0
    val parsedHour = hour.toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val parsedMinute = minute.toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return parsedHour to parsedMinute
}
