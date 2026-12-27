package com.meetpatel.jarvis.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatest(): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getById(id: Long): ConversationEntity?

    @Insert
    suspend fun insert(conversation: ConversationEntity): Long

    @Update
    suspend fun update(conversation: ConversationEntity)

    @Query("UPDATE conversations SET summary = :summary, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSummary(id: Long, summary: String, updatedAt: Long)

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: Long, updatedAt: Long)

    @Delete
    suspend fun delete(conversation: ConversationEntity)

    @Query("DELETE FROM conversations")
    suspend fun deleteAll()
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC, id ASC")
    fun observeByConversation(conversationId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    suspend fun getAll(): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecent(conversationId: Long, limit: Int): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE content LIKE '%' || :query || '%' ORDER BY timestamp DESC LIMIT 100")
    suspend fun search(query: String): List<ChatMessageEntity>

    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE conversationId = :conversationId")
    suspend fun deleteByConversation(conversationId: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<MemoryItemEntity>>

    @Query("SELECT * FROM memories WHERE approvedByUser = 1 ORDER BY createdAt DESC")
    suspend fun getApproved(): List<MemoryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MemoryItemEntity): Long

    @Delete
    suspend fun delete(item: MemoryItemEntity)

    @Query("DELETE FROM memories")
    suspend fun deleteAll()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY completed ASC, triggerAtMillis ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE completed = 0 ORDER BY triggerAtMillis ASC")
    suspend fun getActive(): List<ReminderEntity>

    @Query("SELECT * FROM reminders")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: Long): ReminderEntity?

    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("UPDATE reminders SET completed = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Query("UPDATE reminders SET triggerAtMillis = :triggerAt WHERE id = :id")
    suspend fun reschedule(id: Long, triggerAt: Long)

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Query("DELETE FROM reminders")
    suspend fun deleteAll()
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes")
    suspend fun getAll(): List<NoteEntity>

    @Insert
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity)

    @Delete
    suspend fun delete(note: NoteEntity)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY completed ASC, CASE priority WHEN 'HIGH' THEN 0 WHEN 'NORMAL' THEN 1 ELSE 2 END, createdAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE completed = 0")
    suspend fun getPending(): List<TaskEntity>

    @Query("SELECT * FROM tasks")
    suspend fun getAll(): List<TaskEntity>

    @Insert
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Query("UPDATE tasks SET completed = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Delete
    suspend fun delete(task: TaskEntity)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

@Dao
interface ModelRecordDao {
    @Query("SELECT * FROM model_records ORDER BY type ASC, importedAt DESC")
    fun observeAll(): Flow<List<ModelRecordEntity>>

    @Query("SELECT * FROM model_records WHERE type = :type ORDER BY importedAt DESC")
    suspend fun getByType(type: String): List<ModelRecordEntity>

    @Query("SELECT * FROM model_records WHERE id = :id")
    suspend fun getById(id: String): ModelRecordEntity?

    @Query("SELECT * FROM model_records WHERE type = 'STT' AND languageCode = :langCode AND validated = 1 LIMIT 1")
    suspend fun getSttForLanguage(langCode: String): ModelRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: ModelRecordEntity)

    @Delete
    suspend fun delete(record: ModelRecordEntity)

    @Query("DELETE FROM model_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM model_records")
    suspend fun deleteAll()
}

// ==================== v2.0 DAOs ====================

@Dao
interface RagDao {
    @Query("SELECT * FROM indexed_documents ORDER BY createdAt DESC")
    fun observeDocuments(): Flow<List<IndexedDocumentEntity>>

    @Query("SELECT * FROM document_chunks")
    suspend fun getAllChunks(): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_chunks WHERE documentId = :docId ORDER BY chunkIndex ASC")
    suspend fun getChunksForDoc(docId: Long): List<DocumentChunkEntity>

    @Insert
    suspend fun insertDocument(doc: IndexedDocumentEntity): Long

    @Insert
    suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    @Delete
    suspend fun deleteDocument(doc: IndexedDocumentEntity)

    @Query("DELETE FROM indexed_documents")
    suspend fun deleteAll()
}

@Dao
interface FlashcardDao {
    @Query("SELECT * FROM flashcards ORDER BY mastered ASC, createdAt DESC")
    fun observeAll(): Flow<List<FlashcardEntity>>

    @Insert
    suspend fun insertAll(cards: List<FlashcardEntity>)

    @Query("UPDATE flashcards SET mastered = :mastered WHERE id = :id")
    suspend fun setMastered(id: Long, mastered: Boolean)

    @Delete
    suspend fun delete(card: FlashcardEntity)

    @Query("DELETE FROM flashcards")
    suspend fun deleteAll()
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines ORDER BY name ASC")
    fun observeAll(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines WHERE enabled = 1")
    suspend fun getEnabled(): List<RoutineEntity>

    @Query("SELECT * FROM routines")
    suspend fun getAll(): List<RoutineEntity>

    @Insert
    suspend fun insert(routine: RoutineEntity): Long

    @Update
    suspend fun update(routine: RoutineEntity)

    @Query("UPDATE routines SET lastRunAt = :ts WHERE id = :id")
    suspend fun markRun(id: Long, ts: Long)

    @Delete
    suspend fun delete(routine: RoutineEntity)

    @Query("DELETE FROM routines")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
    suspend fun getSince(sinceMillis: Long): List<ExpenseEntity>

    @Insert
    suspend fun insert(expense: ExpenseEntity): Long

    @Delete
    suspend fun delete(expense: ExpenseEntity)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits")
    suspend fun getAll(): List<HabitEntity>

    @Insert
    suspend fun insert(habit: HabitEntity): Long

    @Update
    suspend fun update(habit: HabitEntity)

    @Delete
    suspend fun delete(habit: HabitEntity)

    @Query("DELETE FROM habits")
    suspend fun deleteAll()
}

@Dao
interface NotificationLogDao {
    @Query("SELECT * FROM captured_notifications ORDER BY timestamp DESC LIMIT 100")
    fun observeRecent(): Flow<List<CapturedNotificationEntity>>

    @Query("SELECT * FROM captured_notifications ORDER BY timestamp DESC LIMIT 40")
    suspend fun getRecent(): List<CapturedNotificationEntity>

    @Insert
    suspend fun insert(item: CapturedNotificationEntity): Long

    @Query("DELETE FROM captured_notifications WHERE id NOT IN (SELECT id FROM captured_notifications ORDER BY timestamp DESC LIMIT 150)")
    suspend fun trimOld()

    @Query("DELETE FROM captured_notifications")
    suspend fun deleteAll()
}

@Dao
interface BenchmarkDao {
    @Query("SELECT * FROM benchmark_entries ORDER BY timestamp DESC LIMIT 60")
    fun observeRecent(): Flow<List<BenchmarkEntryEntity>>

    @Insert
    suspend fun insert(entry: BenchmarkEntryEntity): Long

    @Query("DELETE FROM benchmark_entries")
    suspend fun deleteAll()
}
