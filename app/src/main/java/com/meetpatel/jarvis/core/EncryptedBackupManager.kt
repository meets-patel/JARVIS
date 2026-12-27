package com.meetpatel.jarvis.core

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.meetpatel.jarvis.data.db.ExpenseEntity
import com.meetpatel.jarvis.data.db.HabitEntity
import com.meetpatel.jarvis.data.db.MemoryItemEntity
import com.meetpatel.jarvis.data.db.NoteEntity
import com.meetpatel.jarvis.data.db.ReminderEntity
import com.meetpatel.jarvis.data.db.RoutineEntity
import com.meetpatel.jarvis.data.db.TaskEntity
import com.meetpatel.jarvis.data.repository.JarvisRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-encrypted local backup & restore using AES-256-GCM + PBKDF2-HMAC-SHA256 (120,000 iterations).
 * Format: [4-byte magic "JBK1"][16-byte salt][12-byte IV][AES-GCM ciphertext+tag]
 */
object EncryptedBackupManager {

    private val MAGIC = byteArrayOf('J'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte(), '1'.code.toByte())
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private val gson = Gson()

    data class BackupPayload(
        val version: Int = 2,
        val exportedAt: Long = System.currentTimeMillis(),
        val notes: List<NoteEntity> = emptyList(),
        val tasks: List<TaskEntity> = emptyList(),
        val reminders: List<ReminderEntity> = emptyList(),
        val memories: List<MemoryItemEntity> = emptyList(),
        val expenses: List<ExpenseEntity> = emptyList(),
        val habits: List<HabitEntity> = emptyList(),
        val routines: List<RoutineEntity> = emptyList()
    )

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        password: String,
        repository: JarvisRepository
    ): Result<String> = withContext(Dispatchers.IO) {
        if (password.length < 4) {
            return@withContext Result.failure(IllegalArgumentException("Password must be at least 4 characters."))
        }
        try {
            val payload = BackupPayload(
                notes = repository.getAllNotes(),
                tasks = repository.getAllTasks(),
                reminders = repository.getAllReminders(),
                memories = repository.getApprovedMemories(),
                expenses = repository.getAllExpenses(),
                habits = repository.getAllHabits(),
                routines = repository.getAllRoutines()
            )
            val plain = gson.toJson(payload).toByteArray(Charsets.UTF_8)
            val encrypted = encryptBytes(plain, password)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(encrypted)
                out.flush()
            } ?: return@withContext Result.failure(IllegalStateException("Could not write backup file."))

            val count = payload.notes.size + payload.tasks.size + payload.reminders.size +
                payload.memories.size + payload.expenses.size + payload.habits.size + payload.routines.size
            Result.success("Encrypted backup saved ($count records, ${DeviceInfoHelper.formatBytes(encrypted.size.toLong())}).")
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        password: String,
        repository: JarvisRepository
    ): Result<String> = withContext(Dispatchers.IO) {
        if (password.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter the backup password."))
        }
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Could not open backup file."))
            val plain = decryptBytes(bytes, password)
            val payload = gson.fromJson(String(plain, Charsets.UTF_8), BackupPayload::class.java)
                ?: return@withContext Result.failure(IllegalArgumentException("Backup payload is corrupted."))

            payload.notes.forEach { repository.addNote(it.title, it.content, it.pinned) }
            payload.tasks.forEach { repository.addTask(it.title, it.priority, it.dueAtMillis) }
            payload.reminders.forEach { repository.addReminder(it.title, it.triggerAtMillis, it.notes, it.repeatRule) }
            payload.memories.forEach { repository.saveMemory(it.key, it.value, it.category) }
            payload.expenses.forEach { repository.addExpense(it.title, it.amount, it.category) }
            payload.habits.forEach { repository.addHabit(it.name) }
            payload.routines.forEach { repository.addRoutine(it.name, it.triggerPhrase, it.stepsJson) }

            val total = payload.notes.size + payload.tasks.size + payload.reminders.size +
                payload.memories.size + payload.expenses.size + payload.habits.size + payload.routines.size
            Result.success("Restored $total encrypted local records successfully.")
        } catch (_: javax.crypto.AEADBadTagException) {
            Result.failure(IllegalArgumentException("Wrong password or corrupted backup file."))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun encryptBytes(plain: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plain)

        return ByteBuffer.allocate(MAGIC.size + SALT_LEN + IV_LEN + ct.size)
            .put(MAGIC).put(salt).put(iv).put(ct).array()
    }

    fun decryptBytes(data: ByteArray, password: String): ByteArray {
        if (data.size < MAGIC.size + SALT_LEN + IV_LEN + 16) {
            throw IllegalArgumentException("File is too small to be a valid JARVIS encrypted backup.")
        }
        val buf = ByteBuffer.wrap(data)
        val magic = ByteArray(MAGIC.size).also { buf.get(it) }
        if (!magic.contentEquals(MAGIC)) {
            throw IllegalArgumentException("Unrecognized backup format (expected JBK1).")
        }
        val salt = ByteArray(SALT_LEN).also { buf.get(it) }
        val iv = ByteArray(IV_LEN).also { buf.get(it) }
        val ct = ByteArray(buf.remaining()).also { buf.get(it) }

        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
