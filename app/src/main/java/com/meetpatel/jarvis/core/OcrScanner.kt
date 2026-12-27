package com.meetpatel.jarvis.core

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * 100% offline bundled OCR scanner powered by ML Kit Text Recognition.
 * Reads screenshots, bills, whiteboards, book pages, and receipts with zero internet access.
 */
object OcrScanner {

    suspend fun recognizeFromUri(context: Context, uri: Uri): Result<String> {
        return try {
            val image = InputImage.fromFilePath(context, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        val text = visionText.text.trim()
                        recognizer.close()
                        if (text.isEmpty()) {
                            cont.resume(Result.failure(IllegalArgumentException("No readable text detected in this image.")))
                        } else {
                            cont.resume(Result.success(text))
                        }
                    }
                    .addOnFailureListener { ex ->
                        recognizer.close()
                        cont.resume(Result.failure(ex))
                    }
                cont.invokeOnCancellation {
                    runCatching { recognizer.close() }
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
