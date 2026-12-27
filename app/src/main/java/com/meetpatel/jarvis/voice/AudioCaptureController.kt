package com.meetpatel.jarvis.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Low-latency 16 kHz PCM mono 16-bit capture with hardware NoiseSuppressor,
 * AcousticEchoCanceler, AutomaticGainControl, and DC-offset removal + soft gain boost.
 */
class AudioCaptureController(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        const val CHUNK_SAMPLES = 1600 // 100 ms chunks
        const val WAVEFORM_BARS = 32
    }

    private val tag = "AudioCaptureController"
    private var audioRecord: AudioRecord? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var autoGain: AutomaticGainControl? = null

    @Volatile private var isCapturing = false

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _waveform = MutableStateFlow(List(WAVEFORM_BARS) { 0.05f })
    val waveform: StateFlow<List<Float>> = _waveform.asStateFlow()

    private val waveRing = ArrayDeque<Float>(WAVEFORM_BARS).apply { repeat(WAVEFORM_BARS) { add(0.05f) } }

    fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /** Allows Android On-Device SpeechRecognizer to drive the HUD waveform cleanly. */
    fun pushExternalLevel(normalizedLevel: Float) {
        val clamped = normalizedLevel.coerceIn(0f, 1f)
        _level.value = clamped
        synchronized(waveRing) {
            waveRing.removeFirst()
            waveRing.addLast(clamped.coerceIn(0.05f, 1f))
            _waveform.value = waveRing.toList()
        }
    }

    @SuppressLint("MissingPermission")
    fun start(): Result<Unit> {
        if (isCapturing && audioRecord != null) return Result.success(Unit)
        if (!hasRecordPermission()) return Result.failure(SecurityException("Microphone permission is not granted."))

        stop()
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBuf <= 0) return Result.failure(IllegalStateException("Device does not support 16kHz PCM audio."))
        val bufferSize = maxOf(minBuf * 2, CHUNK_SAMPLES * 4)

        val record = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, bufferSize)
        } catch (_: Exception) {
            try {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, bufferSize)
            } catch (e: Exception) {
                Log.w(tag, "Fallback to MIC source: ${e.message}")
                AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, bufferSize)
            }
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return Result.failure(IllegalStateException("Failed to initialize AudioRecord."))
        }

        // Attach hardware audio DSP effects when available on device (MediaTek Dimensity 7200 supports these!)
        val sessionId = record.audioSessionId
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (AutomaticGainControl.isAvailable()) {
                autoGain = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            }
        }

        return try {
            record.startRecording()
            audioRecord = record
            isCapturing = true
            Result.success(Unit)
        } catch (e: Exception) {
            releaseEffects()
            record.release()
            Result.failure(e)
        }
    }

    fun read(outBuffer: ShortArray): Int {
        val rec = audioRecord ?: return -1
        if (!isCapturing) return -1
        val read = rec.read(outBuffer, 0, outBuffer.size)
        if (read > 0) {
            preprocessInPlace(outBuffer, read)
            pushExternalLevel(computeNormalizedRms(outBuffer, read))
        }
        return read
    }

    /**
     * Removes DC offset and applies gentle automatic gain boost on quiet speech
     * so Vosk hears words accurately instead of garbling low-volume audio.
     */
    private fun preprocessInPlace(samples: ShortArray, count: Int) {
        var mean = 0.0
        var peak = 0
        for (i in 0 until count) {
            val s = samples[i].toInt()
            mean += s
            val a = abs(s)
            if (a > peak) peak = a
        }
        mean /= count.coerceAtLeast(1)

        val gain = when {
            peak in 300..5500 -> (9000f / peak.toFloat()).coerceIn(1.0f, 3.2f)
            else -> 1.0f
        }

        for (i in 0 until count) {
            val cleaned = ((samples[i] - mean) * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            samples[i] = cleaned.toShort()
        }
    }

    fun stop() {
        isCapturing = false
        releaseEffects()
        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
            }
            runCatching { rec.release() }
        }
        _level.value = 0f
        synchronized(waveRing) {
            waveRing.clear()
            repeat(WAVEFORM_BARS) { waveRing.add(0.05f) }
            _waveform.value = waveRing.toList()
        }
    }

    private fun releaseEffects() {
        runCatching { noiseSuppressor?.release() }; noiseSuppressor = null
        runCatching { echoCanceler?.release() }; echoCanceler = null
        runCatching { autoGain?.release() }; autoGain = null
    }

    fun isSpeechEnergyPresent(samples: ShortArray, count: Int, sensitivity: Float): Boolean {
        if (count <= 0) return false
        val rms = computeNormalizedRms(samples, count)
        val threshold = (0.28f - (sensitivity.coerceIn(0.1f, 1.0f) * 0.22f)).coerceIn(0.04f, 0.26f)
        return rms >= threshold
    }

    private fun computeNormalizedRms(samples: ShortArray, count: Int): Float {
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        val rms = sqrt(sumSq / count.coerceAtLeast(1))
        if (rms <= 1.0) return 0f
        val db = 20.0 * log10(rms / 32768.0)
        return ((db + 55.0) / 48.0).toFloat().coerceIn(0f, 1f)
    }
}
