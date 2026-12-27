package com.meetpatel.jarvis.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Low-latency 16 kHz PCM mono 16-bit microphone capture optimized for Vosk & wake-word VAD.
 * Exposes live RMS audio level (0..1) and a 32-sample waveform history for the HUD visualizer.
 */
class AudioCaptureController(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        const val CHUNK_SAMPLES = 1600 // 100 ms chunks — great balance of latency & battery
        const val WAVEFORM_BARS = 32
    }

    private val tag = "AudioCaptureController"
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var isCapturing = false

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _waveform = MutableStateFlow(List(WAVEFORM_BARS) { 0.05f })
    val waveform: StateFlow<List<Float>> = _waveform.asStateFlow()

    private val waveRing = ArrayDeque<Float>(WAVEFORM_BARS).apply {
        repeat(WAVEFORM_BARS) { add(0.05f) }
    }

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun start(): Result<Unit> {
        if (isCapturing && audioRecord != null) return Result.success(Unit)
        if (!hasRecordPermission()) {
            return Result.failure(SecurityException("Microphone permission is not granted."))
        }

        stop()
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBuf <= 0) {
            return Result.failure(IllegalStateException("Device audio hardware does not support 16kHz PCM recording."))
        }
        val bufferSize = maxOf(minBuf * 2, CHUNK_SAMPLES * 4)

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferSize
            )
        } catch (e: Exception) {
            Log.w(tag, "VOICE_RECOGNITION source failed, falling back to MIC: ${e.message}")
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferSize
            )
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return Result.failure(IllegalStateException("Failed to initialize microphone AudioRecord."))
        }

        return try {
            record.startRecording()
            audioRecord = record
            isCapturing = true
            Result.success(Unit)
        } catch (e: Exception) {
            record.release()
            Result.failure(e)
        }
    }

    /**
     * Reads up to [outBuffer.size] PCM16 samples. Returns number of samples read, or negative error code.
     */
    fun read(outBuffer: ShortArray): Int {
        val rec = audioRecord ?: return -1
        if (!isCapturing) return -1
        val read = rec.read(outBuffer, 0, outBuffer.size)
        if (read > 0) {
            val normalized = computeNormalizedRms(outBuffer, read)
            _level.value = normalized
            synchronized(waveRing) {
                waveRing.removeFirst()
                waveRing.addLast(normalized.coerceIn(0.05f, 1f))
                _waveform.value = waveRing.toList()
            }
        }
        return read
    }

    fun stop() {
        isCapturing = false
        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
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

    fun isSpeechEnergyPresent(samples: ShortArray, count: Int, sensitivity: Float): Boolean {
        if (count <= 0) return false
        val rms = computeNormalizedRms(samples, count)
        // Higher sensitivity -> lower threshold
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
        val db = 20.0 * log10(rms / 32768.0) // roughly -60 dB .. 0 dB
        return ((db + 55.0) / 48.0).toFloat().coerceIn(0f, 1f)
    }
}
