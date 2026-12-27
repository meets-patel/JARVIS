package com.meetpatel.jarvis.ai

import android.content.Context
import android.util.Log
import com.meetpatel.jarvis.core.Constants
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.repository.JarvisRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Automatically extracts bundled Apache-2.0 Vosk offline speech models from APK assets:
 * - English (US): assets/models/vosk-en-us.zip  -> filesDir/models/stt/en-US/
 * - Hindi (IN):   assets/models/vosk-hi-in.zip  -> filesDir/models/stt/hi-IN/
 * Both work immediately out of the box with zero manual download required!
 */
class ModelAssetInstaller(
    private val context: Context,
    private val repository: JarvisRepository
) {
    private val tag = "ModelAssetInstaller"

    private data class BundledSpec(
        val id: String,
        val assetFile: String,
        val langCode: String,
        val displayName: String
    )

    private val specs = listOf(
        BundledSpec("stt_en-US", "vosk-en-us.zip", "en-US", "Vosk English (US) [Built-In]"),
        BundledSpec("stt_hi-IN", "vosk-hi-in.zip", "hi-IN", "Vosk Hindi (IN) [Built-In]")
    )

    suspend fun ensureAllBundledModelsInstalled(): List<ModelRecordEntity> = withContext(Dispatchers.IO) {
        val availableAssets = runCatching { context.assets.list("models")?.toSet().orEmpty() }.getOrDefault(emptySet())
        val installed = mutableListOf<ModelRecordEntity>()
        for (spec in specs) {
            if (spec.assetFile in availableAssets) {
                installIfMissing(spec)?.let { installed.add(it) }
            }
        }
        installed
    }

    suspend fun ensureBundledVoskInstalled(): ModelRecordEntity? {
        return ensureAllBundledModelsInstalled().firstOrNull { it.languageCode == "en-US" }
            ?: ensureAllBundledModelsInstalled().firstOrNull()
    }

    private suspend fun installIfMissing(spec: BundledSpec): ModelRecordEntity? {
        val existing = repository.getModel(spec.id)
        if (existing != null && File(existing.filePath, "am/final.mdl").exists()) {
            return existing
        }

        val sttRoot = File(context.filesDir, Constants.STT_MODELS_DIR).apply { mkdirs() }
        val tempDir = File(sttRoot, ".tmp_bundled_${spec.langCode}")
        val targetDir = File(sttRoot, spec.langCode)

        return try {
            if (tempDir.exists()) tempDir.deleteRecursively()
            tempDir.mkdirs()
            val canonicalTemp = tempDir.canonicalPath
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)

            Log.i(tag, "Extracting bundled ${spec.displayName}…")
            context.assets.open("models/${spec.assetFile}").use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn, buffer.size)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(tempDir, entry.name)
                        val canon = outFile.canonicalPath
                        if (!canon.startsWith(canonicalTemp + File.separator) && canon != canonicalTemp) {
                            throw SecurityException("Unsafe zip entry: ${entry.name}")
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
                                    read = zis.read(buffer)
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            val modelRoot = tempDir.listFiles()?.firstOrNull { it.isDirectory && File(it, "am/final.mdl").exists() }
                ?: if (File(tempDir, "am/final.mdl").exists()) tempDir
                else throw IllegalStateException("Bundled model ${spec.assetFile} missing am/final.mdl")

            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()
            modelRoot.copyRecursively(targetDir, overwrite = true)
            tempDir.deleteRecursively()

            val sizeBytes = targetDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val record = ModelRecordEntity(
                id = spec.id,
                displayName = spec.displayName,
                type = "STT",
                languageCode = spec.langCode,
                filePath = targetDir.absolutePath,
                sizeBytes = sizeBytes,
                sha256 = sha256,
                format = "vosk",
                validated = true,
                validationMessage = "Auto-installed from bundled offline APK assets."
            )
            repository.upsertModel(record)
            Log.i(tag, "Bundled ${spec.displayName} ready (${sizeBytes / (1024 * 1024)} MB).")
            record
        } catch (t: Throwable) {
            Log.e(tag, "Failed to install bundled ${spec.displayName}: ${t.message}", t)
            tempDir.deleteRecursively()
            null
        }
    }
}
