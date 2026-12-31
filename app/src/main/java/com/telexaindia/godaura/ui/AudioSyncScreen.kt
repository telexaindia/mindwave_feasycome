package com.telexaindia.godaura.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.telexaindia.godaura.GodAuraViewModel
import com.telexaindia.godaura.audio.AudioSyncMode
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

    val syncLed by viewModel.syncLed.collectAsState()
    val syncVibration by viewModel.syncVibration.collectAsState()
    val syncMode by viewModel.syncMode.collectAsState()
    val beatThreshold by viewModel.beatThreshold.collectAsState()
    val audioPulseMs by viewModel.audioPulseMs.collectAsState()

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

        // Real-time Spectrum & Sync Controls Card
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
