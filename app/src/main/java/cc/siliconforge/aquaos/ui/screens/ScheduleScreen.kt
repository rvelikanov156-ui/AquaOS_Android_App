package cc.siliconforge.aquaos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.siliconforge.aquaos.ui.viewmodel.AquaViewModel

private val BgDark = Color(0xFF121212)
private val CardDark = Color(0xFF1E1E1E)
private val CyanAccent = Color(0xFF00BCD4)

@Composable
fun ScheduleScreen(viewModel: AquaViewModel) {
    val state by viewModel.uiState.collectAsState()
    var selectedChannel by remember { mutableIntStateOf(0) }
    var scheduleSlots by remember { mutableStateOf(List(48) { false }) }
    var selectedSettingsTab by remember { mutableIntStateOf(0) }
    var relayName by remember { mutableStateOf("") }
    var setPoint by remember { mutableStateOf("") }
    var hysteresis by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        selectedChannel,
        state.relayNames,
        state.relayModes,
        state.relaySetPoints,
        state.relayHysteresis
    ) {
        relayName = state.relayNames.getOrElse(selectedChannel) { "Relay ${selectedChannel + 1}" }
        selectedSettingsTab = if (state.relayModes.getOrElse(selectedChannel) { 1 } == 0) 1 else 0
        setPoint = state.relaySetPoints.getOrElse(selectedChannel) { 25f }.toString()
        hysteresis = state.relayHysteresis.getOrElse(selectedChannel) { 0.5f }.toString()
        validationError = null
    }

    LaunchedEffect(selectedChannel) {
        viewModel.loadRelaySchedule(selectedChannel) { slots ->
            if (slots.size == 48) {
                scheduleSlots = slots
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "24-Hour Relay Schedule",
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
                            text = state.relayNames.getOrElse(i) { "Relay ${i + 1}" },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Outlet settings", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (selectedSettingsTab == 0) "Schedule" else "Thermostat",
                        color = Color(0xFF4CAF50),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedTextField(
                    value = relayName,
                    onValueChange = { relayName = it.take(15) },
                    label = { Text("Name (max 15 characters)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                validationError?.let { Text(it, color = Color(0xFFF44336), fontSize = 13.sp) }
            }
        }

        TabRow(
            selectedTabIndex = selectedSettingsTab,
            containerColor = BgDark,
            contentColor = CyanAccent
        ) {
            Tab(
                selected = selectedSettingsTab == 0,
                onClick = {
                    selectedSettingsTab = 0
                    validationError = null
                },
                text = { Text("Schedule") }
            )
            Tab(
                selected = selectedSettingsTab == 1,
                onClick = {
                    selectedSettingsTab = 1
                    validationError = null
                },
                text = { Text("Thermostat") }
            )
        }

        if (selectedSettingsTab == 0) {
            ScheduleEditor(
                modifier = Modifier.weight(1f),
                scheduleSlots = scheduleSlots,
                onToggleSlot = { index ->
                    scheduleSlots = scheduleSlots.toMutableList().also {
                        it[index] = !it[index]
                    }
                },
                onSetAll = { scheduleSlots = List(48) { true } },
                onClear = { scheduleSlots = List(48) { false } },
                onSave = {
                    val targetTemp = setPoint.replace(',', '.').toFloatOrNull()
                        ?: state.relaySetPoints.getOrElse(selectedChannel) { 25f }
                    val hysteresisValue = hysteresis.replace(',', '.').toFloatOrNull()
                        ?: state.relayHysteresis.getOrElse(selectedChannel) { 0.5f }
                    when {
                        relayName.isBlank() -> validationError = "Enter an outlet name"
                        else -> {
                            validationError = null
                            viewModel.saveRelaySchedule(
                                selectedChannel,
                                scheduleSlots,
                                relayName.trim(),
                                targetTemp,
                                hysteresisValue
                            )
                        }
                    }
                }
            )
        } else {
            RelaySettingsEditor(
                modifier = Modifier.weight(1f),
                setPoint = setPoint,
                onSetPointChange = { setPoint = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) },
                hysteresis = hysteresis,
                onHysteresisChange = { hysteresis = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) },
                onSave = {
                    val targetTemp = setPoint.replace(',', '.').toFloatOrNull()
                    val hysteresisValue = hysteresis.replace(',', '.').toFloatOrNull()
                    validationError = when {
                        relayName.isBlank() -> "Enter an outlet name"
                        targetTemp == null -> "Enter a valid temperature"
                        hysteresisValue == null || hysteresisValue < 0f -> "Hysteresis must be zero or greater"
                        else -> null
                    }
                    if (validationError == null) {
                        viewModel.saveRelaySettings(
                            selectedChannel,
                            relayName.trim(),
                            0,
                            targetTemp!!,
                            hysteresisValue!!
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun ScheduleEditor(
    modifier: Modifier,
    scheduleSlots: List<Boolean>,
    onToggleSlot: (Int) -> Unit,
    onSetAll: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("30-minute intervals:", color = Color.Gray, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onSetAll) {
                        Text("All ON", color = CyanAccent, fontSize = 12.sp)
                    }
                    TextButton(onClick = onClear) {
                        Text("Clear", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(48) { index ->
                    val hour = index / 2
                    val minute = if (index % 2 == 0) "00" else "30"
                    val timeLabel = "%02d:%s".format(hour, minute)
                    val isChecked = scheduleSlots.getOrElse(index) { false }

                    Surface(
                        onClick = { onToggleSlot(index) },
                        color = if (isChecked) CyanAccent.copy(alpha = 0.25f) else Color(0xFF2A2A2A),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, if (isChecked) CyanAccent else Color(0xFF444444))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(timeLabel, color = Color.White, fontSize = 12.sp)
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(checkedColor = CyanAccent),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Save schedule", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RelaySettingsEditor(
    modifier: Modifier,
    setPoint: String,
    onSetPointChange: (String) -> Unit,
    hysteresis: String,
    onHysteresisChange: (String) -> Unit,
    onSave: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = setPoint,
                onValueChange = onSetPointChange,
                label = { Text("Target water temperature (°C)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = hysteresis,
                onValueChange = onHysteresisChange,
                label = { Text("Hysteresis (°C)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Button(
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("Save settings", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}