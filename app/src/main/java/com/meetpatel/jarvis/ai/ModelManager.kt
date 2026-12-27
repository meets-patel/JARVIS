package com.meetpatel.jarvis.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.meetpatel.jarvis.core.Constants
import com.meetpatel.jarvis.core.DeviceInfoHelper
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.repository.JarvisRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

data class ModelImportProgress(
    val active: Boolean = false,
    val modelName: String = "",
    val stage: String = "",
    val bytesProcessed: Long = 0L,
    val totalBytes: Long = -1L,
    val percent: Int = 0,
    val error: String? = null,
    val lastCompletedMessage: String? = null
)

/**
 * Manages offline model import (via Android SAF Document Picker), integrity validation,
 * zip-slip-safe Vosk extraction, SHA-256 verification, selection, and deletion.
 */
class ModelManager(
    private val context: Context,
    private val repository: JarvisRepository
) {
    private val _importProgress = MutableStateFlow(ModelImportProgress())
    val importProgress: StateFlow<ModelImportProgress> = _importProgress.asStateFlow()

    @Volatile
    private var cancelRequested = false

    val llmDir: File get() = File(context.filesDir, Constants.LLM_MODELS_DIR).apply { mkdirs() }
    val sttDir: File get() = File(context.filesDir, Constants.STT_MODELS_DIR).apply { mkdirs() }

    fun cancelImport() {
        cancelRequested = true
    }

    fun clearImportStatus() {
        _importProgress.value = ModelImportProgress()
    }

    suspend fun importLlmModel(uri: Uri): Result<ModelRecordEntity> = withContext(Dispatchers.IO) {
        cancelRequested = false
        val displayName = getDisplayName(uri) ?: "imported_model.litertlm"
        val ext = displayName.substringAfterLast('.', "").lowercase()

        if (ext != "litertlm" && ext != "task") {
            val err = "Unsupported LLM format '.$ext'. Please select a .litertlm (recommended, e.g. Gemma 3 1B INT4) or .task file."
            _importProgress.value = ModelImportProgress(error = err)
            return@withContext Result.failure(IllegalArgumentException(err))
        }

        val totalBytes = getFileSize(uri)
        val freeBytes = DeviceInfoHelper.getAvailableBytes(llmDir)
        if (totalBytes > 0 && freeBytes < totalBytes + Constants.MIN_FREE_SPACE_BUFFER_BYTES) {
            val err = "Insufficient storage. Need ${DeviceInfoHelper.formatBytes(totalBytes + Constants.MIN_FREE_SPACE_BUFFER_BYTES)}, have ${DeviceInfoHelper.formatBytes(freeBytes)} free."
            _importProgress.value = ModelImportProgress(error = err)
            return@withContext Result.failure(IllegalStateException(err))
        }

        val safeName = displayName.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
        val modelId = "llm_${safeName.substringBeforeLast('.')}_${UUID.randomUUID().toString().take(6)}"
        val partFile = File(llmDir, "$modelId.$ext.part")
        val finalFile = File(llmDir, "$modelId.$ext")

        _importProgress.value = ModelImportProgress(
            active = true,
            modelName = displayName,
            stage = "Copying model into private storage…",
            totalBytes = totalBytes
        )

        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            val buffer = ByteArray(128 * 1024)
            var lastUiUpdate = 0L

            context.contentResolver.openInputStream(uri)?.use { rawIn ->
                BufferedInputStream(rawIn, buffer.size).use { input ->
                    FileOutputStream(partFile).use { output ->
                        var read = input.read(buffer)
                        while (read != -1) {
                            currentCoroutineContext().ensureActive()
                            if (cancelRequested) {
                                throw InterruptedException("Import cancelled by user.")
                            }
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdate > 150) {
                                val pct = if (totalBytes > 0) ((copied * 100L) / totalBytes).toInt().coerceIn(0, 99) else 0
                                _importProgress.value = ModelImportProgress(
                                    active = true,
                                    modelName = displayName,
                                    stage = "Importing (${DeviceInfoHelper.formatBytes(copied)})…",
                                    bytesProcessed = copied,
                                    totalBytes = totalBytes,
                                    percent = pct
                                )
                                lastUiUpdate = now
                            }
                            read = input.read(buffer)
                        }
                        output.fd.sync()
                    }
                }
            } ?: throw IllegalStateException("Could not open selected file.")

            _importProgress.value = _importProgress.value.copy(
                stage = "Validating model file integrity…",
                percent = 99
            )

            // Basic validation: non-trivial size & readable binary header
            val (valid, validationMsg) = validateLlmFile(partFile, ext)
            if (!valid) {
                partFile.delete()
                _importProgress.value = ModelImportProgress(error = validationMsg)
                return@withContext Result.failure(IllegalArgumentException(validationMsg))
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val record = ModelRecordEntity(
                id = modelId,
                displayName = displayName.substringBeforeLast('.').replace('_', ' '),
                type = "LLM",
                languageCode = "multi",
                filePath = finalFile.absolutePath,
                sizeBytes = finalFile.length(),
                sha256 = sha256,
                format = ext,
                validated = true,
                validationMessage = validationMsg
            )
            repository.upsertModel(record)

            _importProgress.value = ModelImportProgress(
                active = false,
                modelName = displayName,
                percent = 100,
                lastCompletedMessage = "Imported ${record.displayName} (${DeviceInfoHelper.formatBytes(record.sizeBytes)}) successfully."
            )
            Result.success(record)
        } catch (t: Throwable) {
            partFile.delete()
            val msg = t.message ?: "LLM import failed."
            _importProgress.value = ModelImportProgress(active = false, error = msg)
            Result.failure(t)
        }
    }

    suspend fun importVoskZipModel(uri: Uri, languageCode: String): Result<ModelRecordEntity> =
        withContext(Dispatchers.IO) {
            cancelRequested = false
            val displayName = getDisplayName(uri) ?: "vosk-$languageCode.zip"
            val tempDir = File(sttDir, ".tmp_${languageCode}_${UUID.randomUUID().toString().take(6)}")
            val targetDir = File(sttDir, languageCode)

            _importProgress.value = ModelImportProgress(
                active = true,
                modelName = displayName,
                stage = "Extracting Vosk speech model ($languageCode)…"
            )

            try {
                tempDir.mkdirs()
                val canonicalTemp = tempDir.canonicalPath
                val digest = MessageDigest.getInstance("SHA-256")
                var totalExtracted = 0L
                val buffer = ByteArray(64 * 1024)
                var lastUiUpdate = 0L

                context.contentResolver.openInputStream(uri)?.use { rawIn ->
                    ZipInputStream(BufferedInputStream(rawIn, buffer.size)).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            currentCoroutineContext().ensureActive()
                            if (cancelRequested) {
                                throw InterruptedException("Speech model import cancelled.")
                            }
                            val outFile = File(tempDir, entry.name)
                            // Zip-Slip path traversal protection!
                            val canonicalOut = outFile.canonicalPath
                            if (!canonicalOut.startsWith(canonicalTemp + File.separator) && canonicalOut != canonicalTemp) {
                                throw SecurityException("Unsafe ZIP entry blocked: ${entry.name}")
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    var read = zis.read(buffer)
                                    while (read != -1) {
                                        fos.write(buffer, 0, read)
                                        digest.update(buffer, 0, read)
                                        totalExtracted += read
                                        val now = System.currentTimeMillis()
                                        if (now - lastUiUpdate > 150) {
                                            _importProgress.value = ModelImportProgress(
                                                active = true,
                                                modelName = displayName,
                                                stage = "Extracted ${DeviceInfoHelper.formatBytes(totalExtracted)}…",
                                                bytesProcessed = totalExtracted
                                            )
                                            lastUiUpdate = now
                                        }
                                        read = zis.read(buffer)
                                    }
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                } ?: throw IllegalStateException("Could not open selected ZIP file.")

                // Locate actual Vosk model root (archives usually contain one nested folder)
                val modelRoot = findVoskModelRoot(tempDir)
                    ?: throw IllegalArgumentException(
                        "Invalid Vosk model archive. Expected folders 'am/' (with final.mdl), 'conf/', and 'graph/'."
                    )

                _importProgress.value = _importProgress.value.copy(
                    stage = "Finalizing speech model…"
                )

                // Move cleanly into targetDir
                if (targetDir.exists()) targetDir.deleteRecursively()
                targetDir.mkdirs()
                modelRoot.copyRecursively(targetDir, overwrite = true)
                tempDir.deleteRecursively()

                val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
                val langLabel = when (languageCode) {
                    "en-US" -> "Vosk English (US)"
                    "en-IN" -> "Vosk English (India)"
                    "hi-IN" -> "Vosk Hindi"
                    "gu-IN" -> "Vosk Gujarati"
                    else -> "Vosk ($languageCode)"
                }

                val record = ModelRecordEntity(
                    id = "stt_$languageCode",
                    displayName = langLabel,
                    type = "STT",
                    languageCode = languageCode,
                    filePath = targetDir.absolutePath,
                    sizeBytes = directorySize(targetDir),
                    sha256 = sha256,
                    format = "vosk",
                    validated = true,
                    validationMessage = "Valid Vosk Kaldi model structure verified."
                )
                repository.upsertModel(record)

                _importProgress.value = ModelImportProgress(
                    active = false,
                    modelName = langLabel,
                    percent = 100,
                    lastCompletedMessage = "Installed $langLabel (${DeviceInfoHelper.formatBytes(record.sizeBytes)})."
                )
                Result.success(record)
            } catch (t: Throwable) {
                tempDir.deleteRecursively()
                val msg = t.message ?: "Speech model import failed."
                _importProgress.value = ModelImportProgress(active = false, error = msg)
                Result.failure(t)
            }
        }

    suspend fun deleteModel(record: ModelRecordEntity) = withContext(Dispatchers.IO) {
        val target = File(record.filePath)
        if (target.exists()) {
            if (target.isDirectory) target.deleteRecursively() else target.delete()
        }
        repository.deleteModelRecord(record.id)
    }

    fun getTotalModelsDiskBytes(): Long {
        return directorySize(llmDir) + directorySize(sttDir)
    }

    private fun validateLlmFile(file: File, ext: String): Pair<Boolean, String> {
        if (!file.exists() || file.length() < 1024L * 1024L) {
            return false to "File is too small to be a valid LLM (${DeviceInfoHelper.formatBytes(file.length())})."
        }
        // Check header bytes aren't HTML error page from a bad download
        val header = ByteArray(64)
        val read = file.inputStream().use { it.read(header) }
        val headText = String(header, 0, read.coerceAtLeast(0), Charsets.ISO_8859_1).trim().lowercase()
        if (headText.startsWith("<!doctype") || headText.startsWith("<html") || headText.startsWith("{\"error\"")) {
            return false to "Downloaded file looks like an HTML/JSON error page instead of a binary .$ext model."
        }
        return true to "Validated binary .$ext file (${DeviceInfoHelper.formatBytes(file.length())})."
    }

    private fun findVoskModelRoot(root: File): File? {
        if (isValidVoskDir(root)) return root
        val children = root.listFiles()?.filter { it.isDirectory } ?: return null
        for (child in children) {
            if (isValidVoskDir(child)) return child
            child.listFiles()?.filter { it.isDirectory }?.forEach { sub ->
                if (isValidVoskDir(sub)) return sub
            }
        }
        return null
    }

    private fun isValidVoskDir(dir: File): Boolean {
        val hasAm = File(dir, "am/final.mdl").exists()
        val hasConf = File(dir, "conf").isDirectory
        val hasGraph = File(dir, "graph").isDirectory
        return hasAm && hasConf && hasGraph
    }

    private fun directorySize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun getDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun getFileSize(uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else -1L
            }
        }.getOrNull() ?: -1L
    }
}
