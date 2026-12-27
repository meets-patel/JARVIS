package com.meetpatel.jarvis.voice

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

data class SttEngineState(
    val isReady: Boolean = false,
    val isLoading: Boolean = false,
    val loadedModel: ModelRecordEntity? = null,
    val error: String? = null
)

/**
 * Offline speech recognition engine backed by Vosk (com.alphacephei:vosk-android:0.3.75).
 * Supports English (US / IN), Hindi, and Gujarati locally with zero network dependency.
 */
class VoskSpeechEngine {

    private val tag = "VoskSpeechEngine"
    private val gson = Gson()
    private val mutex = Mutex()

    private var model: Model? = null
    private var loadedRecord: ModelRecordEntity? = null

    private val _state = MutableStateFlow(SttEngineState())
    val state: StateFlow<SttEngineState> = _state.asStateFlow()

    init {
        runCatching { LibVosk.setLogLevel(LogLevel.WARNINGS) }
    }

    suspend fun loadModel(record: ModelRecordEntity): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_state.value.isReady && loadedRecord?.id == record.id && loadedRecord?.filePath == record.filePath) {
                return@withLock Result.success(Unit)
            }
            val dir = File(record.filePath)
            if (!dir.exists() || !dir.isDirectory || !File(dir, "am/final.mdl").exists()) {
                val msg = "Vosk speech model files missing for ${record.displayName}. Re-import in Models."
                _state.value = SttEngineState(error = msg)
                return@withLock Result.failure(IllegalStateException(msg))
            }

            releaseLocked()
            _state.value = SttEngineState(isLoading = true, loadedModel = record)

            return@withLock try {
                Log.i(tag, "Loading Vosk model from ${dir.absolutePath}")
                val loaded = Model(dir.absolutePath)
                model = loaded
                loadedRecord = record
                _state.value = SttEngineState(isReady = true, isLoading = false, loadedModel = record)
                Result.success(Unit)
            } catch (t: Throwable) {
                Log.e(tag, "Failed to load Vosk model: ${t.message}", t)
                model = null
                loadedRecord = null
                _state.value = SttEngineState(error = t.message ?: "Failed to load Vosk model.")
                Result.failure(t)
            }
        }
    }

    fun createFullRecognizer(sampleRate: Float = AudioCaptureController.SAMPLE_RATE.toFloat()): Recognizer? {
        val m = model ?: return null
        return runCatching { Recognizer(m, sampleRate) }.getOrNull()
    }

    /**
     * Creates a lightweight grammar-constrained recognizer optimized for wake-word detection.
     * Falls back to a normal recognizer if the acoustic model doesn't support dynamic graphs.
     */
    fun createWakeRecognizer(
        phrases: List<String>,
        sampleRate: Float = AudioCaptureController.SAMPLE_RATE.toFloat()
    ): Recognizer? {
        val m = model ?: return null
        val grammar = gson.toJson(phrases + "[unk]")
        return runCatching { Recognizer(m, sampleRate, grammar) }
            .getOrElse {
                Log.i(tag, "Dynamic grammar unsupported for ${loadedRecord?.languageCode}; falling back to full recognizer.")
                runCatching { Recognizer(m, sampleRate) }.getOrNull()
            }
    }

    fun extractText(jsonResult: String, field: String = "text"): String {
        return try {
            val obj = gson.fromJson(jsonResult, JsonObject::class.java)
            obj?.get(field)?.asString?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun unloadModel() = withContext(Dispatchers.IO) {
        mutex.withLock {
            releaseLocked()
        }
    }

    private fun releaseLocked() {
        model?.let { m ->
            runCatching { m.close() }
        }
        model = null
        loadedRecord = null
        _state.value = SttEngineState()
    }
}
