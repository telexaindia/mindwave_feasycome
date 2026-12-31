package com.telexaindia.godaura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.telexaindia.godaura.GodAuraViewModel
import com.telexaindia.godaura.bluetooth.ConnectionState
import com.telexaindia.godaura.protocol.GodAuraProtocol
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlScreen(viewModel: GodAuraViewModel) {
    val connState by viewModel.btManager.connectionState.collectAsState()
    val isConnected = connState == ConnectionState.CONNECTED

    val r by viewModel.ledRed.collectAsState()
    val g by viewModel.ledGreen.collectAsState()
    val b by viewModel.ledBlue.collectAsState()
    val brightness by viewModel.ledBrightness.collectAsState()
    val ledDurationMs by viewModel.ledDurationMs.collectAsState()

    val motorDurationMs by viewModel.motorDurationMs.collectAsState()
    val patternActive by viewModel.motorPatternActive.collectAsState()

    val previewColor = Color(r, g, b)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // WS2812B LED Control Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = previewColor)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "WS2812B LED Control",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    )
                }

                // Quick Color Presets
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GodAuraProtocol.presets.forEach { preset ->
                        val selected = preset.r == r && preset.g == g && preset.b == b
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(preset.color)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color.White else Color.Gray.copy(alpha = 0.5f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    viewModel.setLedColor(preset.r, preset.g, preset.b, sendImmediately = isConnected)
                                }
                        )
                    }
                }

                // RGB Sliders
                ColorChannelSlider("Red", r, Color(0xFFEF4444)) {
                    viewModel.setLedColor(it, g, b, sendImmediately = false)
                }
                ColorChannelSlider("Green", g, Color(0xFF22C55E)) {
                    viewModel.setLedColor(r, it, b, sendImmediately = false)
                }
                ColorChannelSlider("Blue", b, Color(0xFF3B82F6)) {
                    viewModel.setLedColor(r, g, it, sendImmediately = false)
                }

                // Brightness Slider
                Text("Brightness: $brightness / 255", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = brightness.toFloat(),
                    onValueChange = { viewModel.setLedBrightness(it.roundToInt(), sendThrottled = isConnected) },
                    valueRange = 0f..255f
                )

                // Duration Chips
                Text(
                    "Duration: ${if (ledDurationMs == 0) "Stay On" else "$ledDurationMs ms"}",
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Stay On", 500 to "500 ms", 1000 to "1 s", 3000 to "3 s", 5000 to "5 s").forEach { (ms, label) ->
                        FilterChip(
                            selected = ledDurationMs == ms,
                            onClick = { viewModel.setLedDurationMs(ms) },
                            label = { Text(label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { viewModel.applyLed() },
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply LED")
                    }
                    OutlinedButton(
                        onClick = { viewModel.turnOffLed() },
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("LED Off")
                    }
                }
            }
        }

        // Vibration Motor Control Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Vibration,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Vibration Motor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    "Pulse Duration: $motorDurationMs ms",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = motorDurationMs.toFloat(),
                    onValueChange = { viewModel.setMotorDurationMs(it.roundToInt()) },
                    valueRange = 50f..5000f
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100, 250, 500, 1000, 3000, 10000).forEach { ms ->
                        FilterChip(
                            selected = motorDurationMs == ms,
                            onClick = { viewModel.setMotorDurationMs(ms) },
                            label = { Text(if (ms >= 1000) "${ms / 1000}s" else "${ms}ms") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { viewModel.triggerMotor() },
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Vibrate")
                    }
                    OutlinedButton(
                        onClick = { viewModel.stopMotor() },
                        enabled = isConnected,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stop")
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (patternActive) viewModel.stopMotorPattern()
                        else viewModel.startHeartbeatPattern()
                    },
                    enabled = isConnected,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (patternActive) "Stop Heartbeat Pattern" else "Run Heartbeat Pattern")
                }
            }
        }
    }
}

@Composable
private fun ColorChannelSlider(
    label: String,
    value: Int,
    tint: Color,
    onValueChange: (Int) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text("$value", style = MaterialTheme.typography.bodySmall, color = tint)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint
            )
        )
    }
}
