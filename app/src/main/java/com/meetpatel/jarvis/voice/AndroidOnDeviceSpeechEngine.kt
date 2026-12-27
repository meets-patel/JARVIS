package com.meetpatel.jarvis.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

data class OnDeviceSttOutcome(
    val text: String,
    val succeeded: Boolean,
    val errorCode: Int = 0,
    val fallbackRecommended: Boolean = false
)

/**
 * High-accuracy Android 13+ On-Device SpeechRecognizer wrapper (uses EXTRA_PREFER_OFFLINE = true).
 * Gives dramatic accuracy improvements over small Vosk models for Indian English, Hindi, Gujarati,
 * and Hinglish while falling back gracefully to Vosk if no device offline pack is installed.
 */
class AndroidOnDeviceSpeechEngine(private val context: Context) {

    private val tag = "AndroidOnDeviceSTT"

    fun isAvailable(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } else {
                SpeechRecognizer.isRecognitionAvailable(context)
            }
        }.getOrDefault(false)
    }

    suspend fun listenOnce(
        languageTag: String,
        onPartial: (String) -> Unit,
        onRmsLevel: (Float) -> Unit
    ): OnDeviceSttOutcome = withContext(Dispatchers.Main.immediate) {
        if (!isAvailable()) {
            return@withContext OnDeviceSttOutcome(
                text = "",
                succeeded = false,
                fallbackRecommended = true
            )
        }

        val recognizer = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        } catch (t: Throwable) {
            Log.w(tag, "Could not create SpeechRecognizer: ${t.message}")
            return@withContext OnDeviceSttOutcome("", succeeded = false, fallbackRecommended = true)
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, mapToRecognizerLocale(languageTag))
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, mapToRecognizerLocale(languageTag))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 700L)
        }

        suspendCancellableCoroutine { cont ->
            var latestPartial = ""
            var finished = false

            fun finish(outcome: OnDeviceSttOutcome) {
                if (finished) return
                finished = true
                runCatching { recognizer.cancel() }
                runCatching { recognizer.destroy() }
                if (cont.isActive) cont.resume(outcome)
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                    onRmsLevel(norm)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    Log.w(tag, "On-device STT error=$error partial='$latestPartial'")
                    if (latestPartial.isNotBlank() &&
                        (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    ) {
                        finish(OnDeviceSttOutcome(latestPartial, succeeded = true))
                        return
                    }
                    // Network/language pack missing -> transparently fall back to bundled Vosk!
                    val shouldFallback = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                        error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_SERVER ||
                        error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                        error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT ||
                        error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                    finish(
                        OnDeviceSttOutcome(
                            text = "",
                            succeeded = false,
                            errorCode = error,
                            fallbackRecommended = shouldFallback
                        )
                    )
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                        .ifBlank { latestPartial }
                    finish(OnDeviceSttOutcome(text = best, succeeded = best.isNotBlank()))
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (p.isNotBlank()) {
                        latestPartial = p
                        onPartial(p)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            cont.invokeOnCancellation {
                runCatching { recognizer.cancel() }
                runCatching { recognizer.destroy() }
            }

            runCatching {
                recognizer.startListening(intent)
            }.onFailure {
                finish(OnDeviceSttOutcome("", succeeded = false, fallbackRecommended = true))
            }
        }
    }

    private fun mapToRecognizerLocale(lang: String): String = when {
        lang.startsWith("hi") -> "hi-IN"
        lang.startsWith("gu") -> "gu-IN"
        lang.equals("en-US", ignoreCase = true) -> "en-IN" // Indian English accent handles Hinglish & names best!
        else -> lang
    }
}
