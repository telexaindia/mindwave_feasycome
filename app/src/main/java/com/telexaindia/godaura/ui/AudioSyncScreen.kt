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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.telexaindia.godaura.GodAuraViewModel
import com.telexaindia.godaura.audio.AudioOperationFormat
import com.telexaindia.godaura.audio.AudioSyncMode
import com.telexaindia.godaura.protocol.GodAuraProtocol
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioSyncScreen(
    viewModel: GodAuraViewModel,
    onBrowseAudio: () -> Unit
) {
    val trackName by viewModel.audioEngine.trackName.collectAsState()
    val isPlaying by viewModel.audioEngine.isPlaying.collectAsState()
    val positionMs by viewModel.audioEngine.positionMs.collectAsState()
    val durationMs by viewModel.audioEngine.durationMs.collectAsState()
    val spectrum by viewModel.audioEngine.spectrum.collectAsState()

    val operationFormat by viewModel.operationFormat.collectAsState()

    // Old format state
    val syncLed by viewModel.syncLed.collectAsState()
    val syncVibration by viewModel.syncVibration.collectAsState()
    val syncMode by viewModel.syncMode.collectAsState()
    val beatThreshold by viewModel.beatThreshold.collectAsState()
    val audioPulseMs by viewModel.audioPulseMs.collectAsState()

    // New format state (Custom Loop Timer)
    val loopLedEnabled by viewModel.loopLedEnabled.collectAsState()
    val loopLedRed by viewModel.loopLedRed.collectAsState()
    val loopLedGreen by viewModel.loopLedGreen.collectAsState()
    val loopLedBlue by viewModel.loopLedBlue.collectAsState()
    val loopLedBrightness by viewModel.loopLedBrightness.collectAsState()
    val loopLedOnMs by viewModel.loopLedOnMs.collectAsState()
    val loopLedOffMs by viewModel.loopLedOffMs.collectAsState()
    val loopAutoColorChange by viewModel.loopAutoColorChange.collectAsState()
    val loopColorChangeMs by viewModel.loopColorChangeMs.collectAsState()
    val loopAutoColorRainbow by viewModel.loopAutoColorRainbow.collectAsState()

    val loopMotorEnabled by viewModel.loopMotorEnabled.collectAsState()
    val loopMotorOnMs by viewModel.loopMotorOnMs.collectAsState()
    val loopMotorOffMs by viewModel.loopMotorOffMs.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Audio File Browser & Player Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.AudioFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Audio Player & A2DP Stream",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    trackName ?: "No audio file selected",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (trackName != null)
                        MaterialTheme.colorScheme.onSurface
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onBrowseAudio,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Browse Audio File")
                }

                if (durationMs > 0) {
                    Slider(
                        value = positionMs.toFloat(),
                        onValueChange = { viewModel.seekAudio(it.roundToInt()) },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatTime(positionMs), style = MaterialTheme.typography.bodySmall)
                        Text(formatTime(durationMs), style = MaterialTheme.typography.bodySmall)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { viewModel.toggleAudioPlayPause() },
                        enabled = trackName != null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPlaying) "Pause" else "Play")
                    }
                    OutlinedButton(
                        onClick = { viewModel.stopAudio() },
                        enabled = trackName != null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Stop")
                    }
                }
            }
        }

        // Format Selector Card (Old Format vs New Format)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Operation Format",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioOperationFormat.entries.forEach { format ->
                        FilterChip(
                            selected = operationFormat == format,
                            onClick = { viewModel.setOperationFormat(format) },
                            label = { Text(format.label) }
                        )
                    }
                }
            }
        }

        if (operationFormat == AudioOperationFormat.AUDIO_REACTIVE) {
            // =================================================================
            // OLD FORMAT: Real-time Spectrum & Sync Controls Card
            // =================================================================
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Light & Vibration Audio Sync",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    SpectrumBar("Bass (Red / Beat)", spectrum.bass, Color(0xFFEF4444))
                    SpectrumBar("Mid (Green)", spectrum.mid, Color(0xFF22C55E))
                    SpectrumBar("Treble (Blue)", spectrum.treble, Color(0xFF3B82F6))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sync LED Color & Brightness", modifier = Modifier.weight(1f))
                        Switch(checked = syncLed, onCheckedChange = { viewModel.setSyncLed(it) })
                    }

                    Text("LED Sync Mode", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioSyncMode.entries.forEach { mode ->
                            FilterChip(
                                selected = syncMode == mode,
                                onClick = { viewModel.setSyncMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sync Vibration on Beat", modifier = Modifier.weight(1f))
                        Switch(checked = syncVibration, onCheckedChange = { viewModel.setSyncVibration(it) })
                    }

                    Text(
                        "Beat Sensitivity Threshold: ${(beatThreshold * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = beatThreshold,
                        onValueChange = { viewModel.setBeatThreshold(it) },
                        valueRange = 0.15f..0.90f
                    )

                    Text(
                        "Beat Vibration Pulse: $audioPulseMs ms",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = audioPulseMs.toFloat(),
                        onValueChange = { viewModel.setAudioPulseMs(it.roundToInt()) },
                        valueRange = 50f..400f
                    )
                }
            }
        } else {
            // =================================================================
            // NEW FORMAT: Custom Loop Timer Block (LED + Vibration Motor)
            // =================================================================
            val loopPreviewColor = Color(loopLedRed, loopLedGreen, loopLedBlue)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Custom Loop Timer (LED & Motor)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (isPlaying)
                            "Active: loops are running while audio plays."
                        else
                            "Loops start automatically when you press Play.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPlaying) Color(0xFF4ADE80) else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider()

                    // --- LED Loop Section ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "LED Loop",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(loopPreviewColor)
                                .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = loopLedEnabled,
                            onCheckedChange = { viewModel.setLoopLedEnabled(it) }
                        )
                    }

                    // Quick Color Presets
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GodAuraProtocol.presets.forEach { preset ->
                            val selected = preset.r == loopLedRed && preset.g == loopLedGreen && preset.b == loopLedBlue
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(preset.color)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) Color.White else Color.Gray.copy(alpha = 0.5f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        viewModel.setLoopLedColor(preset.r, preset.g, preset.b)
                                    }
                            )
                        }
                    }

                    LoopRgbSlider("Red", loopLedRed, Color(0xFFEF4444)) {
                        viewModel.setLoopLedColor(it, loopLedGreen, loopLedBlue)
                    }
                    LoopRgbSlider("Green", loopLedGreen, Color(0xFF22C55E)) {
                        viewModel.setLoopLedColor(loopLedRed, it, loopLedBlue)
                    }
                    LoopRgbSlider("Blue", loopLedBlue, Color(0xFF3B82F6)) {
                        viewModel.setLoopLedColor(loopLedRed, loopLedGreen, it)
                    }

                    Text("LED Brightness: $loopLedBrightness / 255", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = loopLedBrightness.toFloat(),
                        onValueChange = { viewModel.setLoopLedBrightness(it.roundToInt()) },
                        valueRange = 0f..255f
                    )

                    Text("LED ON Time: ${formatMs(loopLedOnMs)}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = loopLedOnMs.toFloat(),
                        onValueChange = { viewModel.setLoopLedOnMs(it.roundToInt()) },
                        valueRange = 50f..5000f
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(100, 250, 500, 1000, 2000, 5000).forEach { ms ->
                            FilterChip(
                                selected = loopLedOnMs == ms,
                                onClick = { viewModel.setLoopLedOnMs(ms) },
                                label = { Text(formatMs(ms)) }
                            )
                        }
                    }

                    Text(
                        "LED OFF Time: ${if (loopLedOffMs == 0) "0 ms (Always On)" else formatMs(loopLedOffMs)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = loopLedOffMs.toFloat(),
                        onValueChange = { viewModel.setLoopLedOffMs(it.roundToInt()) },
                        valueRange = 0f..5000f
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 250, 500, 1000, 2000, 5000).forEach { ms ->
                            FilterChip(
                                selected = loopLedOffMs == ms,
                                onClick = { viewModel.setLoopLedOffMs(ms) },
                                label = { Text(if (ms == 0) "Always On" else formatMs(ms)) }
                            )
                        }
                    }

                    // --- Auto Color Change Panel ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Auto Color Change",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Automatically cycle LED colors at set time",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = loopAutoColorChange,
                            onCheckedChange = { viewModel.setLoopAutoColorChange(it) }
                        )
                    }

                    if (loopAutoColorChange) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !loopAutoColorRainbow,
                                onClick = { viewModel.setLoopAutoColorRainbow(false) },
                                label = { Text("Preset Colors") }
                            )
                            FilterChip(
                                selected = loopAutoColorRainbow,
                                onClick = { viewModel.setLoopAutoColorRainbow(true) },
                                label = { Text("Smooth Rainbow") }
                            )
                        }

                        Text(
                            "Color Change Interval: ${formatMs(loopColorChangeMs)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = loopColorChangeMs.toFloat(),
                            onValueChange = { viewModel.setLoopColorChangeMs(it.roundToInt()) },
                            valueRange = 100f..10000f
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(200, 500, 1000, 2000, 5000, 10000).forEach { ms ->
                                FilterChip(
                                    selected = loopColorChangeMs == ms,
                                    onClick = { viewModel.setLoopColorChangeMs(ms) },
                                    label = { Text(formatMs(ms)) }
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    // --- Vibration Motor Loop Section ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Vibration Motor Loop",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = loopMotorEnabled,
                            onCheckedChange = { viewModel.setLoopMotorEnabled(it) }
                        )
                    }

                    Text("Motor ON Time: ${formatMs(loopMotorOnMs)}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = loopMotorOnMs.toFloat(),
                        onValueChange = { viewModel.setLoopMotorOnMs(it.roundToInt()) },
                        valueRange = 50f..5000f
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(100, 250, 400, 1000, 2000, 5000).forEach { ms ->
                            FilterChip(
                                selected = loopMotorOnMs == ms,
                                onClick = { viewModel.setLoopMotorOnMs(ms) },
                                label = { Text(formatMs(ms)) }
                            )
                        }
                    }

                    Text(
                        "Motor OFF Time (Pause): ${if (loopMotorOffMs == 0) "0 ms (Continuous)" else formatMs(loopMotorOffMs)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = loopMotorOffMs.toFloat(),
                        onValueChange = { viewModel.setLoopMotorOffMs(it.roundToInt()) },
                        valueRange = 0f..5000f
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 250, 600, 1000, 2000, 5000).forEach { ms ->
                            FilterChip(
                                selected = loopMotorOffMs == ms,
                                onClick = { viewModel.setLoopMotorOffMs(ms) },
                                label = { Text(if (ms == 0) "Continuous" else formatMs(ms)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoopRgbSlider(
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

@Composable
private fun SpectrumBar(label: String, value: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = color)
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        )
    }
}

private fun formatTime(ms: Int): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}

private fun formatMs(ms: Int): String =
    if (ms >= 1000 && ms % 1000 == 0) "${ms / 1000}s" else "$ms ms"
