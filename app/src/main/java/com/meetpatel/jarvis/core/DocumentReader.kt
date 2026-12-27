package com.meetpatel.jarvis.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedReader
import java.io.InputStreamReader

data class ImportedDocument(
    val name: String,
    val content: String,
    val truncated: Boolean,
    val totalCharsRead: Int
)

object DocumentReader {

    fun getDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "document.txt"
    }

    fun readText(context: Context, uri: Uri): Result<ImportedDocument> {
        return try {
            val name = getDisplayName(context, uri)
            val ext = name.substringAfterLast('.', "").lowercase()
            val supportedText = setOf("txt", "md", "csv", "json", "log", "xml", "html", "htm", "kt", "java", "py", "js", "ts", "")
            if (ext !in supportedText) {
                return Result.failure(
                    IllegalArgumentException(
                        "Unsupported file format '.$ext'. Please select a plain text document (.txt, .md, .csv, .json, .html, .log, or code file)."
                    )
                )
            }

            val sb = StringBuilder()
            var truncated = false
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    val buffer = CharArray(4096)
                    var read = reader.read(buffer)
                    while (read != -1) {
                        val remaining = Constants.MAX_DOCUMENT_CHARS - sb.length
                        if (remaining <= 0) {
                            truncated = true
                            break
                        }
                        if (read > remaining) {
                            sb.append(buffer, 0, remaining)
                            truncated = true
                            break
                        }
                        sb.append(buffer, 0, read)
                        read = reader.read(buffer)
                    }
                }
            } ?: return Result.failure(IllegalStateException("Could not open selected document."))

            var text = sb.toString()
            if (ext == "html" || ext == "htm" || ext == "xml") {
                text = text
                    .replace(Regex("""<(script|style)[^>]*>[\s\S]*?</\1>""", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("""<[^>]+>"""), " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
            }

            Result.success(
                ImportedDocument(
                    name = name,
                    content = text,
                    truncated = truncated,
                    totalCharsRead = text.length
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
