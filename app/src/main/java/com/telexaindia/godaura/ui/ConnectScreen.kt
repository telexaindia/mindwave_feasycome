package com.telexaindia.godaura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telexaindia.godaura.GodAuraViewModel
import com.telexaindia.godaura.bluetooth.ConnectionState
import com.telexaindia.godaura.bluetooth.TransportMode

@Composable
fun ConnectScreen(
    viewModel: GodAuraViewModel,
    onRequestBtPermissions: () -> Unit
) {
    val mode by viewModel.btManager.transportMode.collectAsState()
    val state by viewModel.btManager.connectionState.collectAsState()
    val isScanning by viewModel.btManager.isScanning.collectAsState()
    val devices by viewModel.btManager.devices.collectAsState()
    val logs by viewModel.btManager.logs.collectAsState()

    var rawCmd by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mode & Scan header
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "FSC-BT1026 Connection",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "MCU Profile 418 uses BLE GATT (0xFFF0) for commands and A2DP for audio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = mode == TransportMode.BLE,
                        onClick = { viewModel.setTransportMode(TransportMode.BLE) },
                        label = { Text("BLE (GATT)") }
                    )
                    FilterChip(
                        selected = mode == TransportMode.SPP,
                        onClick = { viewModel.setTransportMode(TransportMode.SPP) },
                        label = { Text("Classic SPP") }
                    )
                    Spacer(Modifier.weight(1f))
                    if (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) {
                        OutlinedButton(onClick = { viewModel.disconnect() }) {
                            Text("Disconnect")
                        }
                    } else {
                        Button(onClick = {
                            onRequestBtPermissions()
                            if (isScanning) viewModel.stopScan() else viewModel.startScan()
                        }) {
                            Icon(
                                if (isScanning) Icons.Default.BluetoothSearching else Icons.Default.Bluetooth,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isScanning) "Stop" else "Scan")
                        }
                    }
                }
            }
        }

        // Device list
        Text(
            "Nearby Devices (${devices.size})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(devices, key = { it.address }) { dev ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (dev.isGodAura)
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else
                            MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    dev.name,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                if (dev.isGodAura) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "TARGET",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .background(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                                RoundedCornerShape(4.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                "${dev.address}  •  RSSI: ${if (dev.rssi != 0) "${dev.rssi} dBm" else "Paired"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { viewModel.connect(dev) },
                            enabled = state != ConnectionState.CONNECTING
                        ) {
                            Text("Connect")
                        }
                    }
                }
            }
        }

        // FeasyBlue-style raw command console
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Serial Console (TX / RX)",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.clearLogs() }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear logs")
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .background(Color(0xFF070A12), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    items(logs) { entry ->
                        val color = when (entry.direction) {
                            "TX" -> Color(0xFF38BDF8)
                            "RX" -> Color(0xFF4ADE80)
                            else -> Color(0xFF94A3B8)
                        }
                        Text(
                            "[${entry.timestamp}] ${entry.direction}: ${entry.message}",
                            color = color,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = rawCmd,
                        onValueChange = { rawCmd = it },
                        placeholder = { Text("e.g. LED:ON,255,0,0") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (rawCmd.isNotBlank()) {
                                viewModel.sendRawCommand(rawCmd.trim())
                                rawCmd = ""
                            }
                        },
                        enabled = state == ConnectionState.CONNECTED
                    ) {
                        Icon(Icons.Default.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }
}
