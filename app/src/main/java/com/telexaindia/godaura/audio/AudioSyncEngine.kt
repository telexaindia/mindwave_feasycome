package com.telexaindia.godaura.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.net.Uri
import android.provider.OpenableColumns
import com.telexaindia.godaura.protocol.GodAuraProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class AudioOperationFormat(val label: String) {
    AUDIO_REACTIVE("Audio Reactive (FFT)"),
    CUSTOM_LOOP("Custom Loop Timer")
}

enum class AudioSyncMode(val label: String) {
    SPECTRUM_RGB("Spectrum RGB"),
    CUSTOM_PULSE("Color Pulse"),
    MOOD_CYCLE("Mood Cycle")
}

data class AudioSpectrum(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val energy: Float = 0f
)

class AudioSyncEngine(
    private val context: Context,
    private val onLedUpdate: (r: Int, g: Int, b: Int, brightness: Int) -> Unit,
    private val onMotorPulse: (durationMs: Int) -> Unit,
    private val onLedOff: () -> Unit = {},
    private val onMotorOff: () -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var mediaPlayer: MediaPlayer? = null
    private var visualizer: Visualizer? = null
    private var progressJob: Job? = null
    private var customLedLoopJob: Job? = null
    private var customMotorLoopJob: Job? = null

    private val _trackName = MutableStateFlow<String?>(null)
    val trackName: StateFlow<String?> = _trackName.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0)
    val positionMs: StateFlow<Int> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0)
    val durationMs: StateFlow<Int> = _durationMs.asStateFlow()

    private val _spectrum = MutableStateFlow(AudioSpectrum())
    val spectrum: StateFlow<AudioSpectrum> = _spectrum.asStateFlow()

    // Format selector: Old (Audio Reactive FFT) vs New (Custom Loop Timer)
    @Volatile var operationFormat: AudioOperationFormat = AudioOperationFormat.AUDIO_REACTIVE

    // --- Old Format: Audio Reactive (FFT) settings ---
    @Volatile var syncLedEnabled: Boolean = true
    @Volatile var syncVibrationEnabled: Boolean = true
    @Volatile var syncMode: AudioSyncMode = AudioSyncMode.SPECTRUM_RGB
    @Volatile var customColorRgb: Triple<Int, Int, Int> = Triple(0, 168, 232)
    @Volatile var beatThreshold: Float = 0.55f
    @Volatile var vibrationPulseMs: Int = 120
    @Volatile var updateIntervalMs: Long = 120L

    // --- New Format: Custom Loop Timer settings ---
    @Volatile var loopLedEnabled: Boolean = true
    @Volatile var loopLedColorRgb: Triple<Int, Int, Int> = Triple(0, 168, 232)
    @Volatile var loopLedBrightness: Int = 255
    @Volatile var loopLedOnMs: Int = 500
    @Volatile var loopLedOffMs: Int = 500
    @Volatile var loopAutoColorChange: Boolean = false
    @Volatile var loopColorChangeMs: Int = 1000
    @Volatile var loopAutoColorRainbow: Boolean = false

    @Volatile var loopMotorEnabled: Boolean = true
    @Volatile var loopMotorOnMs: Int = 400
    @Volatile var loopMotorOffMs: Int = 600

    private var lastLedSendTime = 0L
    private var lastMotorPulseTime = 0L
    private var moodHue = 0f

    fun loadAudio(uri: Uri) {
        stop()
        try {
            val name = resolveFileName(uri) ?: "Audio Track"
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, uri)
                prepare()
                setOnCompletionListener {
                    _isPlaying.value = false
                    _positionMs.value = 0
                    _spectrum.value = AudioSpectrum()
                    stopVisualizer()
                    stopCustomLoops(turnOffOutputs = true)
                }
            }
            mediaPlayer = mp
            _trackName.value = name
            _durationMs.value = mp.duration.coerceAtLeast(0)
            _positionMs.value = 0
        } catch (_: Exception) {
            _trackName.value = "Failed to load audio"
        }
    }

    fun playPause() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) {
            mp.pause()
            _isPlaying.value = false
            stopVisualizer()
            stopCustomLoops(turnOffOutputs = true)
            progressJob?.cancel()
        } else {
            mp.start()
            _isPlaying.value = true
            startSelectedFormatLoops(mp.audioSessionId)
            startProgressTracker()
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        stopVisualizer()
        stopCustomLoops(turnOffOutputs = true)
        mediaPlayer?.let {
            try {
                if (it.isPlaying) it.stop()
                it.release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
        _isPlaying.value = false
        _positionMs.value = 0
        _spectrum.value = AudioSpectrum()
    }

    fun applyFormatOrLoopChange() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) {
            stopVisualizer()
            stopCustomLoops(turnOffOutputs = false)
            startSelectedFormatLoops(mp.audioSessionId)
        }
    }

    private fun startSelectedFormatLoops(audioSessionId: Int) {
        when (operationFormat) {
            AudioOperationFormat.AUDIO_REACTIVE -> startVisualizer(audioSessionId)
            AudioOperationFormat.CUSTOM_LOOP -> startCustomLoops()
        }
    }

    private fun startCustomLoops() {
        stopCustomLoops(turnOffOutputs = false)

        if (loopLedEnabled) {
            customLedLoopJob = scope.launch(Dispatchers.IO) {
                var presetIdx = 0
                var rainbowHue = 0f
                var lastColorChangeAt = System.currentTimeMillis()
                var activeRgb = loopLedColorRgb

                while (isActive && _isPlaying.value && operationFormat == AudioOperationFormat.CUSTOM_LOOP && loopLedEnabled) {
                    val now = System.currentTimeMillis()
                    if (loopAutoColorChange) {
                        val interval = loopColorChangeMs.coerceIn(100, 60000)
                        if (now - lastColorChangeAt >= interval) {
                            lastColorChangeAt = now
                            activeRgb = if (loopAutoColorRainbow) {
                                rainbowHue = (rainbowHue + 24f) % 360f
                                hsvToRgb(rainbowHue, 1f, 1f)
                            } else {
                                val p = GodAuraProtocol.presets[presetIdx % GodAuraProtocol.presets.size]
                                presetIdx++
                                Triple(p.r, p.g, p.b)
                            }
                        }
                    } else {
                        activeRgb = loopLedColorRgb
                    }

                    val (r, g, b) = activeRgb
                    val bright = loopLedBrightness.coerceIn(0, 255)
                    val onMs = loopLedOnMs.coerceIn(50, 60000)
                    val offMs = loopLedOffMs.coerceIn(0, 60000)

                    onLedUpdate(r, g, b, bright)
                    val stepDelay = if (offMs == 0 && loopAutoColorChange) {
                        loopColorChangeMs.coerceIn(100, 60000).toLong()
                    } else {
                        onMs.toLong()
                    }
                    delay(stepDelay)

                    if (!isActive || !_isPlaying.value || operationFormat != AudioOperationFormat.CUSTOM_LOOP || !loopLedEnabled) {
                        break
                    }
                    if (offMs > 0) {
                        onLedOff()
                        delay(offMs.toLong())
                    }
                }
            }
        }

        if (loopMotorEnabled) {
            customMotorLoopJob = scope.launch(Dispatchers.IO) {
                while (isActive && _isPlaying.value && operationFormat == AudioOperationFormat.CUSTOM_LOOP && loopMotorEnabled) {
                    val onMs = loopMotorOnMs.coerceIn(50, 60000)
                    val offMs = loopMotorOffMs.coerceIn(0, 60000)

                    onMotorPulse(onMs)
                    delay((onMs + offMs).toLong())
                }
            }
        }
    }

    private fun stopCustomLoops(turnOffOutputs: Boolean) {
        val hadLoops = customLedLoopJob != null || customMotorLoopJob != null
        customLedLoopJob?.cancel()
        customLedLoopJob = null
        customMotorLoopJob?.cancel()
        customMotorLoopJob = null
        if (turnOffOutputs && hadLoops) {
            onLedOff()
            onMotorOff()
        }
    }

    fun seekTo(ms: Int) {
        val mp = mediaPlayer ?: return
        mp.seekTo(ms.coerceIn(0, _durationMs.value))
        _positionMs.value = mp.currentPosition
    }

    private fun startProgressTracker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && mediaPlayer?.isPlaying == true) {
                _positionMs.value = mediaPlayer?.currentPosition ?: 0
                delay(200)
            }
        }
    }

    private fun startVisualizer(audioSessionId: Int) {
        stopVisualizer()
        try {
            val viz = Visualizer(audioSessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            v: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) {
                            // Handled in FFT capture
                        }

                        override fun onFftDataCapture(
                            v: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft != null) processFft(fft)
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true
                )
                enabled = true
            }
            visualizer = viz
        } catch (_: Exception) {
            // RECORD_AUDIO permission not granted or Visualizer unsupported on device
        }
    }

    private fun stopVisualizer() {
        visualizer?.let {
            try {
                it.enabled = false
                it.release()
            } catch (_: Exception) {
            }
        }
        visualizer = null
    }

    private fun processFft(fft: ByteArray) {
        val n = fft.size / 2
        if (n < 8) return

        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f

        val bassEnd = (n * 0.12f).toInt().coerceAtLeast(2)
        val midEnd = (n * 0.45f).toInt().coerceAtLeast(bassEnd + 1)

        for (i in 1 until n) {
            val re = fft[2 * i].toFloat()
            val im = fft[2 * i + 1].toFloat()
            val mag = hypot(re, im) / 128f
            when {
                i < bassEnd -> bassSum += mag
                i < midEnd -> midSum += mag
                else -> trebleSum += mag
            }
        }

        val bass = (bassSum / bassEnd).coerceIn(0f, 1f)
        val mid = (midSum / (midEnd - bassEnd)).coerceIn(0f, 1f)
        val treble = (trebleSum / (n - midEnd).coerceAtLeast(1)).coerceIn(0f, 1f)
        val energy = ((bass * 0.5f) + (mid * 0.3f) + (treble * 0.2f)).coerceIn(0f, 1f)

        _spectrum.value = AudioSpectrum(bass, mid, treble, energy)

        val now = System.currentTimeMillis()
        if (syncLedEnabled && (now - lastLedSendTime) >= updateIntervalMs) {
            lastLedSendTime = now
            val brightness = (30 + (energy * 225f)).roundToInt().coerceIn(0, 255)
            when (syncMode) {
                AudioSyncMode.SPECTRUM_RGB -> {
                    val r = (bass * 255f).roundToInt().coerceIn(0, 255)
                    val g = (mid * 255f).roundToInt().coerceIn(0, 255)
                    val b = (treble * 255f).roundToInt().coerceIn(0, 255)
                    onLedUpdate(r, g, b, brightness)
                }
                AudioSyncMode.CUSTOM_PULSE -> {
                    val (cr, cg, cb) = customColorRgb
                    onLedUpdate(cr, cg, cb, brightness)
                }
                AudioSyncMode.MOOD_CYCLE -> {
                    moodHue = (moodHue + 6f + energy * 12f) % 360f
                    val rgb = hsvToRgb(moodHue, 1f, 1f)
                    onLedUpdate(rgb.first, rgb.second, rgb.third, brightness)
                }
            }
        }

        if (syncVibrationEnabled && bass >= beatThreshold) {
            val cooldown = (vibrationPulseMs + 90).coerceAtLeast(220)
            if ((now - lastMotorPulseTime) >= cooldown) {
                lastMotorPulseTime = now
                onMotorPulse(vibrationPulseMs)
            }
        }
    }

    private fun hsvToRgb(h: Float, s: Float, v: Float): Triple<Int, Int, Int> {
        val androidColor = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
        return Triple(
            android.graphics.Color.red(androidColor),
            android.graphics.Color.green(androidColor),
            android.graphics.Color.blue(androidColor)
        )
    }

    private fun resolveFileName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    fun release() {
        stop()
    }
}
