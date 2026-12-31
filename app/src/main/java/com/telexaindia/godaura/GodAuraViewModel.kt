package com.telexaindia.godaura

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.telexaindia.godaura.audio.AudioOperationFormat
import com.telexaindia.godaura.audio.AudioSyncEngine
import com.telexaindia.godaura.audio.AudioSyncMode
import com.telexaindia.godaura.bluetooth.FeasycomBluetoothManager
import com.telexaindia.godaura.bluetooth.ScannedDevice
import com.telexaindia.godaura.bluetooth.TransportMode
import com.telexaindia.godaura.protocol.GodAuraProtocol
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GodAuraViewModel(application: Application) : AndroidViewModel(application) {

    val btManager = FeasycomBluetoothManager(application.applicationContext)

    val audioEngine = AudioSyncEngine(
        context = application.applicationContext,
        onLedUpdate = { r, g, b, bright ->
            btManager.sendCommand(GodAuraProtocol.ledOn(r, g, b, durationMs = 0, brightness = bright))
        },
        onMotorPulse = { durationMs ->
            btManager.sendCommand(GodAuraProtocol.motorOn(durationMs))
        },
        onLedOff = {
            btManager.sendCommand(GodAuraProtocol.ledOff())
        },
        onMotorOff = {
            btManager.sendCommand(GodAuraProtocol.motorOff())
        }
    )

    // LED UI state
    private val _ledRed = MutableStateFlow(0)
    val ledRed: StateFlow<Int> = _ledRed.asStateFlow()

    private val _ledGreen = MutableStateFlow(168)
    val ledGreen: StateFlow<Int> = _ledGreen.asStateFlow()

    private val _ledBlue = MutableStateFlow(232)
    val ledBlue: StateFlow<Int> = _ledBlue.asStateFlow()

    private val _ledBrightness = MutableStateFlow(255)
    val ledBrightness: StateFlow<Int> = _ledBrightness.asStateFlow()

    private val _ledDurationMs = MutableStateFlow(0) // 0 = stay on
    val ledDurationMs: StateFlow<Int> = _ledDurationMs.asStateFlow()

    // Motor UI state
    private val _motorDurationMs = MutableStateFlow(500)
    val motorDurationMs: StateFlow<Int> = _motorDurationMs.asStateFlow()

    private val _motorPatternActive = MutableStateFlow(false)
    val motorPatternActive: StateFlow<Boolean> = _motorPatternActive.asStateFlow()

    // Audio Sync UI state (Old Format: Audio Reactive FFT)
    private val _operationFormat = MutableStateFlow(AudioOperationFormat.AUDIO_REACTIVE)
    val operationFormat: StateFlow<AudioOperationFormat> = _operationFormat.asStateFlow()

    private val _syncLed = MutableStateFlow(true)
    val syncLed: StateFlow<Boolean> = _syncLed.asStateFlow()

    private val _syncVibration = MutableStateFlow(true)
    val syncVibration: StateFlow<Boolean> = _syncVibration.asStateFlow()

    private val _syncMode = MutableStateFlow(AudioSyncMode.SPECTRUM_RGB)
    val syncMode: StateFlow<AudioSyncMode> = _syncMode.asStateFlow()

    private val _beatThreshold = MutableStateFlow(0.55f)
    val beatThreshold: StateFlow<Float> = _beatThreshold.asStateFlow()

    private val _audioPulseMs = MutableStateFlow(120)
    val audioPulseMs: StateFlow<Int> = _audioPulseMs.asStateFlow()

    // Audio Player Custom Loop Timer UI state (New Format)
    private val _loopLedEnabled = MutableStateFlow(true)
    val loopLedEnabled: StateFlow<Boolean> = _loopLedEnabled.asStateFlow()

    private val _loopLedRed = MutableStateFlow(0)
    val loopLedRed: StateFlow<Int> = _loopLedRed.asStateFlow()

    private val _loopLedGreen = MutableStateFlow(168)
    val loopLedGreen: StateFlow<Int> = _loopLedGreen.asStateFlow()

    private val _loopLedBlue = MutableStateFlow(232)
    val loopLedBlue: StateFlow<Int> = _loopLedBlue.asStateFlow()

    private val _loopLedBrightness = MutableStateFlow(255)
    val loopLedBrightness: StateFlow<Int> = _loopLedBrightness.asStateFlow()

    private val _loopLedOnMs = MutableStateFlow(500)
    val loopLedOnMs: StateFlow<Int> = _loopLedOnMs.asStateFlow()

    private val _loopLedOffMs = MutableStateFlow(500)
    val loopLedOffMs: StateFlow<Int> = _loopLedOffMs.asStateFlow()

    private val _loopAutoColorChange = MutableStateFlow(false)
    val loopAutoColorChange: StateFlow<Boolean> = _loopAutoColorChange.asStateFlow()

    private val _loopColorChangeMs = MutableStateFlow(1000)
    val loopColorChangeMs: StateFlow<Int> = _loopColorChangeMs.asStateFlow()

    private val _loopAutoColorRainbow = MutableStateFlow(false)
    val loopAutoColorRainbow: StateFlow<Boolean> = _loopAutoColorRainbow.asStateFlow()

    private val _loopMotorEnabled = MutableStateFlow(true)
    val loopMotorEnabled: StateFlow<Boolean> = _loopMotorEnabled.asStateFlow()

    private val _loopMotorOnMs = MutableStateFlow(400)
    val loopMotorOnMs: StateFlow<Int> = _loopMotorOnMs.asStateFlow()

    private val _loopMotorOffMs = MutableStateFlow(600)
    val loopMotorOffMs: StateFlow<Int> = _loopMotorOffMs.asStateFlow()

    private var patternJob: Job? = null
    private var lastBrightSentAt = 0L

    fun setTransportMode(mode: TransportMode) = btManager.setTransportMode(mode)
    fun startScan() = btManager.startScan()
    fun stopScan() = btManager.stopScan()
    fun connect(device: ScannedDevice) = btManager.connect(device)
    fun disconnect() = btManager.disconnect()
    fun clearLogs() = btManager.clearLogs()

    fun sendRawCommand(text: String) {
        val cmd = if (text.endsWith("\n")) text else "$text\n"
        btManager.sendCommand(cmd)
    }

    fun setLedColor(r: Int, g: Int, b: Int, sendImmediately: Boolean = false) {
        _ledRed.value = r.coerceIn(0, 255)
        _ledGreen.value = g.coerceIn(0, 255)
        _ledBlue.value = b.coerceIn(0, 255)
        audioEngine.customColorRgb = Triple(_ledRed.value, _ledGreen.value, _ledBlue.value)
        if (sendImmediately) {
            applyLed()
        }
    }

    fun setLedBrightness(bright: Int, sendThrottled: Boolean = true) {
        _ledBrightness.value = bright.coerceIn(0, 255)
        if (sendThrottled) {
            val now = System.currentTimeMillis()
            if (now - lastBrightSentAt >= 90L) {
                lastBrightSentAt = now
                btManager.sendCommand(GodAuraProtocol.ledBright(_ledBrightness.value))
            }
        }
    }

    fun setLedDurationMs(ms: Int) {
        _ledDurationMs.value = ms.coerceIn(0, 65535)
    }

    fun applyLed() {
        btManager.sendCommand(
            GodAuraProtocol.ledOn(
                r = _ledRed.value,
                g = _ledGreen.value,
                b = _ledBlue.value,
                durationMs = _ledDurationMs.value,
                brightness = _ledBrightness.value
            )
        )
    }

    fun turnOffLed() {
        btManager.sendCommand(GodAuraProtocol.ledOff())
    }

    fun setMotorDurationMs(ms: Int) {
        _motorDurationMs.value = ms.coerceIn(1, 65535)
    }

    fun triggerMotor() {
        stopMotorPattern()
        btManager.sendCommand(GodAuraProtocol.motorOn(_motorDurationMs.value))
    }

    fun stopMotor() {
        stopMotorPattern()
        btManager.sendCommand(GodAuraProtocol.motorOff())
    }

    fun startHeartbeatPattern() {
        stopMotorPattern()
        _motorPatternActive.value = true
        patternJob = viewModelScope.launch {
            while (isActive) {
                btManager.sendCommand(GodAuraProtocol.motorOn(120))
                delay(220)
                btManager.sendCommand(GodAuraProtocol.motorOn(180))
                delay(780)
            }
        }
    }

    fun stopMotorPattern() {
        patternJob?.cancel()
        patternJob = null
        _motorPatternActive.value = false
    }

    fun loadAudioUri(uri: Uri) = audioEngine.loadAudio(uri)
    fun toggleAudioPlayPause() = audioEngine.playPause()
    fun stopAudio() = audioEngine.stop()
    fun seekAudio(ms: Int) = audioEngine.seekTo(ms)

    fun setSyncLed(enabled: Boolean) {
        _syncLed.value = enabled
        audioEngine.syncLedEnabled = enabled
    }

    fun setSyncVibration(enabled: Boolean) {
        _syncVibration.value = enabled
        audioEngine.syncVibrationEnabled = enabled
    }

    fun setSyncMode(mode: AudioSyncMode) {
        _syncMode.value = mode
        audioEngine.syncMode = mode
    }

    fun setBeatThreshold(threshold: Float) {
        _beatThreshold.value = threshold.coerceIn(0.1f, 0.95f)
        audioEngine.beatThreshold = _beatThreshold.value
    }

    fun setAudioPulseMs(ms: Int) {
        _audioPulseMs.value = ms.coerceIn(40, 500)
        audioEngine.vibrationPulseMs = _audioPulseMs.value
    }

    // --- New Format: Custom Loop Timer setters ---
    fun setOperationFormat(format: AudioOperationFormat) {
        _operationFormat.value = format
        audioEngine.operationFormat = format
        audioEngine.applyFormatOrLoopChange()
    }

    fun setLoopLedEnabled(enabled: Boolean) {
        _loopLedEnabled.value = enabled
        audioEngine.loopLedEnabled = enabled
        if (!enabled) btManager.sendCommand(GodAuraProtocol.ledOff())
        audioEngine.applyFormatOrLoopChange()
    }

    fun setLoopLedColor(r: Int, g: Int, b: Int) {
        _loopLedRed.value = r.coerceIn(0, 255)
        _loopLedGreen.value = g.coerceIn(0, 255)
        _loopLedBlue.value = b.coerceIn(0, 255)
        audioEngine.loopLedColorRgb = Triple(_loopLedRed.value, _loopLedGreen.value, _loopLedBlue.value)
    }

    fun setLoopLedBrightness(bright: Int) {
        _loopLedBrightness.value = bright.coerceIn(0, 255)
        audioEngine.loopLedBrightness = _loopLedBrightness.value
    }

    fun setLoopLedOnMs(ms: Int) {
        _loopLedOnMs.value = ms.coerceIn(50, 60000)
        audioEngine.loopLedOnMs = _loopLedOnMs.value
    }

    fun setLoopLedOffMs(ms: Int) {
        _loopLedOffMs.value = ms.coerceIn(0, 60000)
        audioEngine.loopLedOffMs = _loopLedOffMs.value
    }

    fun setLoopAutoColorChange(enabled: Boolean) {
        _loopAutoColorChange.value = enabled
        audioEngine.loopAutoColorChange = enabled
        audioEngine.applyFormatOrLoopChange()
    }

    fun setLoopColorChangeMs(ms: Int) {
        _loopColorChangeMs.value = ms.coerceIn(100, 60000)
        audioEngine.loopColorChangeMs = _loopColorChangeMs.value
    }

    fun setLoopAutoColorRainbow(rainbow: Boolean) {
        _loopAutoColorRainbow.value = rainbow
        audioEngine.loopAutoColorRainbow = rainbow
    }

    fun setLoopMotorEnabled(enabled: Boolean) {
        _loopMotorEnabled.value = enabled
        audioEngine.loopMotorEnabled = enabled
        if (!enabled) btManager.sendCommand(GodAuraProtocol.motorOff())
        audioEngine.applyFormatOrLoopChange()
    }

    fun setLoopMotorOnMs(ms: Int) {
        _loopMotorOnMs.value = ms.coerceIn(50, 60000)
        audioEngine.loopMotorOnMs = _loopMotorOnMs.value
    }

    fun setLoopMotorOffMs(ms: Int) {
        _loopMotorOffMs.value = ms.coerceIn(0, 60000)
        audioEngine.loopMotorOffMs = _loopMotorOffMs.value
    }

    override fun onCleared() {
        super.onCleared()
        stopMotorPattern()
        audioEngine.release()
        btManager.release()
    }
}
