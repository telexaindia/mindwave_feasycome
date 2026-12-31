package com.telexaindia.godaura.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class TransportMode {
    BLE,
    SPP
}

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class ScannedDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val mode: TransportMode,
    val device: BluetoothDevice
) {
    val isGodAura: Boolean
        get() = name.contains("God Aura", ignoreCase = true) ||
            name.contains("FSC-BT1026", ignoreCase = true) ||
            name.contains("Feasy", ignoreCase = true)
}

data class LogEntry(
    val timestamp: String,
    val direction: String, // "TX", "RX", "SYS"
    val message: String
)

/**
 * Dual-mode Bluetooth manager for Feasycom FSC-BT1026 (BLE GATT + Classic SPP).
 *
 * FSC-BT1026 GATT Transparent Service:
 *   Service: 0xFFF0 (0000fff0-0000-1000-8000-00805f9b34fb)
 *   Write:   0xFFF2 (0000fff2-0000-1000-8000-00805f9b34fb)
 *   Notify:  0xFFF1 (0000fff1-0000-1000-8000-00805f9b34fb)
 */
@SuppressLint("MissingPermission")
class FeasycomBluetoothManager(private val context: Context) {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        // Feasycom FSC-BT1026 primary GATT transparent UUIDs
        private val FEASY_SERVICE_FFF0: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
        private val FEASY_CHAR_NOTIFY_FFF1: UUID = UUID.fromString("0000fff1-0000-1000-8000-00805f9b34fb")
        private val FEASY_CHAR_WRITE_FFF2: UUID = UUID.fromString("0000fff2-0000-1000-8000-00805f9b34fb")

        // Fallback Feasycom / HM-10 transparent UUIDs
        private val FEASY_SERVICE_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        private val FEASY_CHAR_FFE1: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager.adapter

    private val _transportMode = MutableStateFlow(TransportMode.BLE)
    val transportMode: StateFlow<TransportMode> = _transportMode.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _devices = MutableStateFlow<List<ScannedDevice>>(emptyList())
    val devices: StateFlow<List<ScannedDevice>> = _devices.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private var bluetoothGatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null

    private var sppSocket: BluetoothSocket? = null
    private var sppOutput: OutputStream? = null
    private var sppReadJob: Job? = null
    private var scanTimeoutJob: Job? = null

    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

    private fun log(direction: String, message: String) {
        val entry = LogEntry(timeFmt.format(Date()), direction, message.trimEnd('\r', '\n'))
        _logs.update { current ->
            (current + entry).takeLast(120)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun setTransportMode(mode: TransportMode) {
        if (_transportMode.value == mode) return
        stopScan()
        disconnect()
        _transportMode.value = mode
        _devices.value = emptyList()
    }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    private val bleScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: "Unnamed BLE"
            val item = ScannedDevice(
                name = name,
                address = device.address,
                rssi = result.rssi,
                mode = TransportMode.BLE,
                device = device
            )
            upsertDevice(item)
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            log("SYS", "BLE scan failed (code $errorCode)")
        }
    }

    private var sppReceiverRegistered = false
    private val sppReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    device?.let {
                        upsertDevice(
                            ScannedDevice(
                                name = it.name ?: "Unnamed Classic",
                                address = it.address,
                                rssi = rssi,
                                mode = TransportMode.SPP,
                                device = it
                            )
                        )
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }
            }
        }
    }

    private fun upsertDevice(item: ScannedDevice) {
        _devices.update { current ->
            val filtered = current.filterNot { it.address == item.address }
            (filtered + item).sortedWith(
                compareByDescending<ScannedDevice> { it.isGodAura }
                    .thenByDescending { it.rssi }
            )
        }
    }

    fun startScan() {
        if (!isBluetoothEnabled()) {
            log("SYS", "Bluetooth is disabled. Please enable Bluetooth.")
            return
        }
        stopScan()
        _devices.value = emptyList()
        _isScanning.value = true

        if (_transportMode.value == TransportMode.BLE) {
            val scanner = adapter?.bluetoothLeScanner
            if (scanner == null) {
                _isScanning.value = false
                log("SYS", "BLE scanner unavailable on this device.")
                return
            }
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, bleScanCallback)
            log("SYS", "Scanning BLE devices (look for 'God Aura')...")
            scanTimeoutJob = scope.launch {
                delay(12_000)
                stopScan()
            }
        } else {
            // Add bonded devices first
            adapter?.bondedDevices?.forEach { bonded ->
                upsertDevice(
                    ScannedDevice(
                        name = bonded.name ?: "Paired Device",
                        address = bonded.address,
                        rssi = 0,
                        mode = TransportMode.SPP,
                        device = bonded
                    )
                )
            }
            if (!sppReceiverRegistered) {
                val filter = IntentFilter().apply {
                    addAction(BluetoothDevice.ACTION_FOUND)
                    addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                }
                context.registerReceiver(sppReceiver, filter)
                sppReceiverRegistered = true
            }
            adapter?.startDiscovery()
            log("SYS", "Scanning Classic SPP devices...")
        }
    }

    fun stopScan() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        if (_isScanning.value) {
            if (_transportMode.value == TransportMode.BLE) {
                adapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
            } else {
                adapter?.cancelDiscovery()
            }
        }
        _isScanning.value = false
    }

    fun connect(deviceItem: ScannedDevice) {
        stopScan()
        disconnect()
        _connectionState.value = ConnectionState.CONNECTING
        _connectedDeviceName.value = deviceItem.name
        log("SYS", "Connecting to ${deviceItem.name} (${deviceItem.address}) via ${deviceItem.mode}...")

        if (deviceItem.mode == TransportMode.BLE) {
            connectBle(deviceItem.device)
        } else {
            connectSpp(deviceItem.device)
        }
    }

    private fun connectBle(device: BluetoothDevice) {
        bluetoothGatt = device.connectGatt(
            context,
            false,
            object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        log("SYS", "BLE GATT connected, discovering services...")
                        gatt.requestMtu(128)
                        gatt.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        log("SYS", "BLE disconnected (status=$status)")
                        writeCharacteristic = null
                        _connectionState.value = ConnectionState.DISCONNECTED
                        _connectedDeviceName.value = null
                        gatt.close()
                        if (bluetoothGatt == gatt) bluetoothGatt = null
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        log("SYS", "Service discovery failed: $status")
                        _connectionState.value = ConnectionState.ERROR
                        return
                    }

                    val fff0 = gatt.getService(FEASY_SERVICE_FFF0)
                    val ffe0 = gatt.getService(FEASY_SERVICE_FFE0)

                    val targetWrite: BluetoothGattCharacteristic? =
                        fff0?.getCharacteristic(FEASY_CHAR_WRITE_FFF2)
                            ?: ffe0?.getCharacteristic(FEASY_CHAR_FFE1)
                            ?: findAnyWritableCharacteristic(gatt)

                    val targetNotify: BluetoothGattCharacteristic? =
                        fff0?.getCharacteristic(FEASY_CHAR_NOTIFY_FFF1)
                            ?: ffe0?.getCharacteristic(FEASY_CHAR_FFE1)

                    if (targetWrite == null) {
                        log("SYS", "No writable GATT characteristic found!")
                        _connectionState.value = ConnectionState.ERROR
                        return
                    }

                    writeCharacteristic = targetWrite
                    targetNotify?.let { notifyChar ->
                        gatt.setCharacteristicNotification(notifyChar, true)
                        val cccd = notifyChar.getDescriptor(CCCD_UUID)
                        if (cccd != null) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                            } else {
                                @Suppress("DEPRECATION")
                                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                                @Suppress("DEPRECATION")
                                gatt.writeDescriptor(cccd)
                            }
                        }
                    }

                    _connectionState.value = ConnectionState.CONNECTED
                    log("SYS", "Ready! Write UUID=${targetWrite.uuid.toString().substring(4, 8)}")
                }

                @Deprecated("Deprecated in API 33")
                override fun onCharacteristicChanged(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic
                ) {
                    @Suppress("DEPRECATION")
                    val text = characteristic.value?.toString(Charsets.UTF_8) ?: return
                    log("RX", text)
                }

                override fun onCharacteristicChanged(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray
                ) {
                    log("RX", value.toString(Charsets.UTF_8))
                }
            },
            BluetoothDevice.TRANSPORT_LE
        )
    }

    private fun findAnyWritableCharacteristic(gatt: BluetoothGatt): BluetoothGattCharacteristic? {
        for (service in gatt.services) {
            for (char in service.characteristics) {
                val props = char.properties
                if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                    (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                ) {
                    return char
                }
            }
        }
        return null
    }

    private fun connectSpp(device: BluetoothDevice) {
        scope.launch {
            try {
                val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket.connect()
                sppSocket = socket
                sppOutput = socket.outputStream
                _connectionState.value = ConnectionState.CONNECTED
                log("SYS", "SPP connected!")

                val input: InputStream = socket.inputStream
                val buffer = ByteArray(256)
                sppReadJob = scope.launch {
                    while (true) {
                        try {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            val msg = String(buffer, 0, read, Charsets.UTF_8)
                            log("RX", msg)
                        } catch (_: IOException) {
                            break
                        }
                    }
                    if (_connectionState.value == ConnectionState.CONNECTED) {
                        _connectionState.value = ConnectionState.DISCONNECTED
                        _connectedDeviceName.value = null
                        log("SYS", "SPP disconnected")
                    }
                }
            } catch (e: IOException) {
                log("SYS", "SPP connection failed: ${e.message}")
                _connectionState.value = ConnectionState.ERROR
                _connectedDeviceName.value = null
            }
        }
    }

    fun sendCommand(command: String): Boolean {
        if (_connectionState.value != ConnectionState.CONNECTED) {
            return false
        }
        val bytes = command.toByteArray(Charsets.UTF_8)

        val gatt = bluetoothGatt
        val char = writeCharacteristic
        if (gatt != null && char != null) {
            val writeType = if ((char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }

            val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(char, bytes, writeType) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                char.writeType = writeType
                @Suppress("DEPRECATION")
                char.value = bytes
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(char)
            }
            if (ok) log("TX", command)
            return ok
        }

        val out = sppOutput
        if (out != null) {
            scope.launch {
                try {
                    out.write(bytes)
                    out.flush()
                    log("TX", command)
                } catch (e: IOException) {
                    log("SYS", "SPP write error: ${e.message}")
                    disconnect()
                }
            }
            return true
        }
        return false
    }

    fun disconnect() {
        bluetoothGatt?.let {
            it.disconnect()
            it.close()
        }
        bluetoothGatt = null
        writeCharacteristic = null

        sppReadJob?.cancel()
        sppReadJob = null
        try {
            sppOutput?.close()
            sppSocket?.close()
        } catch (_: IOException) {
        }
        sppOutput = null
        sppSocket = null

        _connectionState.value = ConnectionState.DISCONNECTED
        _connectedDeviceName.value = null
    }

    fun release() {
        stopScan()
        disconnect()
        if (sppReceiverRegistered) {
            try {
                context.unregisterReceiver(sppReceiver)
            } catch (_: IllegalArgumentException) {
            }
            sppReceiverRegistered = false
        }
    }
}
