package com.meetpatel.jarvis.core

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Offline PDF text extractor using PDFBox Android.
 * Adds page markers so RAG citations and study flashcards stay organized.
 */
object PdfTextExtractor {

    @Volatile
    private var initialized = false

    fun ensureInit(context: Context) {
        if (!initialized) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
                initialized = true
            }
        }
    }

    suspend fun extractText(context: Context, uri: Uri): Result<ImportedDocument> = withContext(Dispatchers.IO) {
        ensureInit(context)
        try {
            val name = DocumentReader.getDisplayName(context, uri)
            val sb = StringBuilder()
            var truncated = false

            context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream).use { doc ->
                    val stripper = PDFTextStripper()
                    val pageCount = doc.numberOfPages
                    for (page in 1..pageCount) {
                        stripper.startPage = page
                        stripper.endPage = page
                        val pageText = stripper.getText(doc).trim()
                        if (pageText.isNotEmpty()) {
                            val block = "[Page $page]\n$pageText\n\n"
                            if (sb.length + block.length > Constants.MAX_DOCUMENT_CHARS * 2) {
                                sb.append(block.take((Constants.MAX_DOCUMENT_CHARS * 2 - sb.length).coerceAtLeast(0)))
                                truncated = true
                                break
                            }
                            sb.append(block)
                        }
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("Could not open PDF file."))

            val text = sb.toString().trim()
            if (text.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("No selectable text found in PDF. If this is a scanned PDF, take a screenshot and use OCR Scan in Studio.")
                )
            }
            Result.success(
                ImportedDocument(
                    name = name,
                    content = text,
                    truncated = truncated,
                    totalCharsRead = text.length
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
