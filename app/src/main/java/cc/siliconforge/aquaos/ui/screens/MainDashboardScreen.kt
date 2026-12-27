package cc.siliconforge.aquaos.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.siliconforge.aquaos.ui.viewmodel.AquaViewModel
import kotlin.math.pow

private val BgDark = Color(0xFF121212)
private val CardDark = Color(0xFF1E1E1E)
private val CyanAccent = Color(0xFF00BCD4)
private val GreenSync = Color(0xFF4CAF50)
private val LightChannelSymbols = listOf("R", "B", "W1", "W2", "W3")
private val WarmWhite = Color(0xFFFFF3D0)

@Composable
fun MainDashboardScreen(
    viewModel: AquaViewModel,
    showAccessPointButton: Boolean,
    isDemoMode: Boolean,
    onConnectToAccessPoint: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenSettings: (SystemSettingsSection) -> Unit,
    onOpenSocketSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val isConnected by viewModel.isConnected.collectAsState()
    val uriHandler = LocalUriHandler.current
    val (lightModeIcon, lightModeDescription) = when (state.lightState) {
        "day" -> "☀️" to "Day"
        "sunrise" -> "🌅" to "Sunrise"
        "sunset" -> "🌇" to "Sunset"
        "pause" -> "⏸️" to "Pause"
        "moon" -> "🌙" to "Moonlight"
        else -> "🌑" to "Night"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("AQUAOS SILICONFORGE", color = CyanAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "https://siliconforge.cc/",
                    color = CyanAccent,
                    fontSize = 13.sp,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { uriHandler.openUri("https://siliconforge.cc/") }
                )
                Text(
                    text = if (isDemoMode) "DEMO • Sample aquarium data"
                    else if (isConnected) "Online • AquaOS: ${state.formattedDeviceTime}"
                    else "Offline • Searching...",
                    color = if (isDemoMode || isConnected) GreenSync else Color(0xFFF44336),
                    fontSize = 13.sp
                )
                if (!isDemoMode && showAccessPointButton && !isConnected) {
                    Button(
                        onClick = onConnectToAccessPoint,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
                    ) {
                        Text(
                            "Connect to AquaOS Access Point",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            IconButton(
                onClick = onOpenCamera,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Icon(
                    imageVector = Icons.Default.Videocam,
                    contentDescription = "Open camera",
                    tint = CyanAccent
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard("Water", "%.1f °C".format(state.tempWater), Modifier.weight(1f))
            MetricCard("Radiator", "%.1f °C".format(state.tempHeatsink), Modifier.weight(1f))
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AquariumWaterLevelIcon(state.aquariumWaterLevel)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Aquarium Water Level",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            "${state.aquariumWaterLevel.coerceIn(0f, 100f).toInt()}%",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Column {
                            Text(
                                "Ambient",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )
                            Text(
                                "%.1f °C".format(state.bmp280Temperature),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                IconButton(onClick = { onOpenSettings(SystemSettingsSection.WaterLevel) }) {
                    Text(
                        text = "⚙️",
                        fontSize = 22.sp,
                        modifier = Modifier.semantics {
                            contentDescription = "Aquarium Water Level settings"
                        }
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Fan", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            "On: ${"%.1f".format(state.fanOnTemp)} °C",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                        Text(
                            "Off: ${"%.1f".format(state.fanOnTemp - state.fanHysteresis)} °C",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                    }
                    FanStatusIcon(
                        isRunning = state.isFanOn,
                        speedPercent = state.actualFanSpeedPercent
                    )
                    IconButton(onClick = { onOpenSettings(SystemSettingsSection.Fan) }) {
                        Text("⚙️", fontSize = 22.sp)
                    }
                }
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Lighting", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = lightModeIcon,
                            fontSize = 20.sp,
                            modifier = Modifier.semantics {
                                contentDescription = lightModeDescription
                            }
                        )
                    }
                    IconButton(onClick = { onOpenSettings(SystemSettingsSection.Lighting) }) {
                        Text(
                            text = "⚙️",
                            fontSize = 22.sp,
                            modifier = Modifier.semantics {
                                contentDescription = "Lighting settings"
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (channel in LightChannelSymbols.indices) {
                        val channelColor = when (channel) {
                            0 -> Color(0xFFF44336)
                            1 -> Color(0xFF2196F3)
                            else -> WarmWhite
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                LightChannelSymbols[channel],
                                color = channelColor,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${state.activeLight.getOrElse(channel) { 0 }}%",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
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
                    Text("Sockets", color = Color.White, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onOpenSocketSettings) {
                        Text(
                            text = "⚙️",
                            fontSize = 22.sp,
                            modifier = Modifier.semantics {
                                contentDescription = "Socket settings"
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (socket in state.relayNames.indices) {
                        val isActive = state.relayStates.getOrElse(socket) { false }
                        val socketName = state.relayNames.getOrElse(socket) { "Socket ${socket + 1}" }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .semantics {
                                    contentDescription =
                                        "$socketName: ${if (isActive) "on" else "off"}"
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            SocketStatusIcon(isActive = isActive)
                            Text(
                                text = socketName,
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AquariumWaterLevelIcon(levelPercent: Float) {
    val normalizedLevel = levelPercent.coerceIn(0f, 100f) / 100f
    val displayLevel = normalizedLevel * 100f

    Canvas(
        modifier = Modifier
            .semantics {
                contentDescription = "Aquarium water level: ${displayLevel.toInt()}%"
            }
            .width(82.dp)
            .height(56.dp)
    ) {
        val inset = size.width * 0.06f
        val tankTop = size.height * 0.12f
        val tankBottom = size.height * 0.92f
        val tankWidth = size.width - inset * 2f
        val tankHeight = tankBottom - tankTop
        val waterHeight = tankHeight * normalizedLevel
        val waterTop = tankBottom - waterHeight
        val cornerRadius = CornerRadius(size.minDimension * 0.08f)

        clipRect(
            left = inset,
            top = tankTop,
            right = size.width - inset,
            bottom = tankBottom
        ) {
            drawRoundRect(
                color = Color(0xFF29B6F6).copy(alpha = 0.25f),
                topLeft = Offset(inset, tankTop),
                size = Size(tankWidth, tankHeight),
                cornerRadius = cornerRadius
            )
            if (waterHeight > 0f) {
                drawRoundRect(
                    color = Color(0xFF29B6F6),
                    topLeft = Offset(inset, waterTop),
                    size = Size(tankWidth, waterHeight),
                    cornerRadius = cornerRadius
                )
            }
        }

        drawRoundRect(
            color = Color.LightGray,
            topLeft = Offset(inset, tankTop),
            size = Size(tankWidth, tankHeight),
            cornerRadius = cornerRadius,
            style = Stroke(width = size.minDimension * 0.035f)
        )
        drawLine(
            color = Color.LightGray,
            start = Offset(inset * 0.45f, tankTop),
            end = Offset(size.width - inset * 0.45f, tankTop),
            strokeWidth = size.minDimension * 0.035f
        )
    }
}

@Composable
private fun SocketStatusIcon(isActive: Boolean) {
    val socketColor = if (isActive) GreenSync else Color.Gray

    Canvas(modifier = Modifier.width(36.dp).height(36.dp)) {
        val radius = size.minDimension * 0.46f
        drawCircle(color = socketColor, radius = radius)
        val contactColor = CardDark
        val contactRadius = radius * 0.11f
        drawCircle(
            color = contactColor,
            radius = contactRadius,
            center = Offset(center.x - radius * 0.28f, center.y - radius * 0.12f)
        )
        drawCircle(
            color = contactColor,
            radius = contactRadius,
            center = Offset(center.x + radius * 0.28f, center.y - radius * 0.12f)
        )
        drawArc(
            color = contactColor,
            startAngle = 25f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.32f, center.y - radius * 0.12f),
            size = Size(radius * 0.64f, radius * 0.64f),
            style = Stroke(width = radius * 0.1f)
        )
    }
}

@Composable
private fun FanStatusIcon(isRunning: Boolean, speedPercent: Int) {
    val rotation = remember { Animatable(0f) }
    val color = if (isRunning) GreenSync else Color.Gray
    val normalizedSpeed = speedPercent.coerceIn(1, 100) / 100f
    val rotationDuration = (
        1800 - 1500 * normalizedSpeed.pow(0.25f)
    ).toInt().coerceIn(300, 1800)

    LaunchedEffect(isRunning, rotationDuration) {
        if (isRunning) {
            while (true) {
                rotation.animateTo(
                    targetValue = 360f,
                    animationSpec = tween(durationMillis = rotationDuration, easing = LinearEasing)
                )
                rotation.snapTo(0f)
            }
        } else {
            rotation.snapTo(0f)
        }
    }

    Canvas(
        modifier = Modifier
            .semantics {
                contentDescription = if (isRunning) "Fan is running" else "Fan is off"
            }
            .padding(horizontal = 8.dp)
            .width(44.dp)
            .height(44.dp)
    ) {
        val bladeWidth = size.minDimension * 0.2f
        val bladeLength = size.minDimension * 0.38f
        rotate(degrees = rotation.value, pivot = center) {
            repeat(3) { blade ->
                rotate(degrees = blade * 120f, pivot = center) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(center.x - bladeWidth / 2f, center.y - bladeLength),
                        size = Size(bladeWidth, bladeLength),
                        cornerRadius = CornerRadius(bladeWidth / 2f)
                    )
                }
            }
            drawCircle(color = color, radius = size.minDimension * 0.1f, center = center)
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}
