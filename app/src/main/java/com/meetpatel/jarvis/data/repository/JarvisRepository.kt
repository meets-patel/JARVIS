package com.meetpatel.jarvis.data.repository

import com.meetpatel.jarvis.data.db.BenchmarkEntryEntity
import com.meetpatel.jarvis.data.db.CapturedNotificationEntity
import com.meetpatel.jarvis.data.db.ChatMessageEntity
import com.meetpatel.jarvis.data.db.ConversationEntity
import com.meetpatel.jarvis.data.db.DocumentChunkEntity
import com.meetpatel.jarvis.data.db.ExpenseEntity
import com.meetpatel.jarvis.data.db.FlashcardEntity
import com.meetpatel.jarvis.data.db.HabitEntity
import com.meetpatel.jarvis.data.db.IndexedDocumentEntity
import com.meetpatel.jarvis.data.db.JarvisDatabase
import com.meetpatel.jarvis.data.db.MemoryItemEntity
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.db.NoteEntity
import com.meetpatel.jarvis.data.db.ReminderEntity
import com.meetpatel.jarvis.data.db.RoutineEntity
import com.meetpatel.jarvis.data.db.TaskEntity
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JarvisRepository(private val db: JarvisDatabase) {

    // Conversations & Chat
    val conversations: Flow<List<ConversationEntity>> = db.conversationDao().observeAll()
    fun observeMessages(conversationId: Long): Flow<List<ChatMessageEntity>> =
        db.chatMessageDao().observeByConversation(conversationId)

    suspend fun getOrCreateActiveConversation(): ConversationEntity {
        return db.conversationDao().getLatest() ?: run {
            val id = db.conversationDao().insert(ConversationEntity(title = "JARVIS Session"))
            db.conversationDao().getById(id)!!
        }
    }

    suspend fun createConversation(title: String): Long =
        db.conversationDao().insert(ConversationEntity(title = title.ifBlank { "New Session" }))

    suspend fun getConversation(id: Long): ConversationEntity? = db.conversationDao().getById(id)

    suspend fun addMessage(
        conversationId: Long,
        role: String,
        content: String,
        source: String = "local",
        latencyMs: Long = 0L
    ): Long {
        val now = System.currentTimeMillis()
        val id = db.chatMessageDao().insert(
            ChatMessageEntity(
                conversationId = conversationId,
                role = role,
                content = content,
                source = source,
                timestamp = now,
                latencyMs = latencyMs
            )
        )
        db.conversationDao().touch(conversationId, now)
        return id
    }

    suspend fun getRecentMessages(conversationId: Long, limit: Int): List<ChatMessageEntity> =
        db.chatMessageDao().getRecent(conversationId, limit).reversed()

    suspend fun getAllMessages(): List<ChatMessageEntity> = db.chatMessageDao().getAll()

    suspend fun searchMessages(query: String): List<ChatMessageEntity> =
        db.chatMessageDao().search(query)

    suspend fun updateConversationSummary(conversationId: Long, summary: String) =
        db.conversationDao().updateSummary(conversationId, summary, System.currentTimeMillis())

    suspend fun deleteConversation(conversation: ConversationEntity) = db.conversationDao().delete(conversation)

    suspend fun clearAllChats() {
        db.chatMessageDao().deleteAll()
        db.conversationDao().deleteAll()
    }

    // Memory
    val memories: Flow<List<MemoryItemEntity>> = db.memoryDao().observeAll()
    suspend fun getApprovedMemories(): List<MemoryItemEntity> = db.memoryDao().getApproved()
    suspend fun saveMemory(key: String, value: String, category: String = "general"): Long =
        db.memoryDao().insert(MemoryItemEntity(key = key.trim(), value = value.trim(), category = category))
    suspend fun deleteMemory(item: MemoryItemEntity) = db.memoryDao().delete(item)
    suspend fun clearMemories() = db.memoryDao().deleteAll()

    // Reminders
    val reminders: Flow<List<ReminderEntity>> = db.reminderDao().observeAll()
    suspend fun getActiveReminders(): List<ReminderEntity> = db.reminderDao().getActive()
    suspend fun getAllReminders(): List<ReminderEntity> = db.reminderDao().getAll()
    suspend fun getReminder(id: Long): ReminderEntity? = db.reminderDao().getById(id)
    suspend fun addReminder(title: String, triggerAtMillis: Long, notes: String = "", repeatRule: String = "NONE"): Long =
        db.reminderDao().insert(
            ReminderEntity(title = title.trim(), notes = notes.trim(), triggerAtMillis = triggerAtMillis, repeatRule = repeatRule)
        )
    suspend fun setReminderCompleted(id: Long, completed: Boolean) = db.reminderDao().setCompleted(id, completed)
    suspend fun rescheduleReminder(id: Long, triggerAtMillis: Long) = db.reminderDao().reschedule(id, triggerAtMillis)
    suspend fun deleteReminder(reminder: ReminderEntity) = db.reminderDao().delete(reminder)

    // Notes
    val notes: Flow<List<NoteEntity>> = db.noteDao().observeAll()
    suspend fun getAllNotes(): List<NoteEntity> = db.noteDao().getAll()
    suspend fun addNote(title: String, content: String, pinned: Boolean = false): Long =
        db.noteDao().insert(NoteEntity(title = title.trim().ifEmpty { "Note" }, content = content.trim(), pinned = pinned))
    suspend fun updateNote(note: NoteEntity) = db.noteDao().update(note.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteNote(note: NoteEntity) = db.noteDao().delete(note)

    // Tasks
    val tasks: Flow<List<TaskEntity>> = db.taskDao().observeAll()
    suspend fun getPendingTasks(): List<TaskEntity> = db.taskDao().getPending()
    suspend fun getAllTasks(): List<TaskEntity> = db.taskDao().getAll()
    suspend fun addTask(title: String, priority: String = "NORMAL", dueAtMillis: Long? = null): Long =
        db.taskDao().insert(TaskEntity(title = title.trim(), priority = priority, dueAtMillis = dueAtMillis))
    suspend fun setTaskCompleted(id: Long, completed: Boolean) = db.taskDao().setCompleted(id, completed)
    suspend fun deleteTask(task: TaskEntity) = db.taskDao().delete(task)

    // Model Registry
    val models: Flow<List<ModelRecordEntity>> = db.modelRecordDao().observeAll()
    suspend fun getModelsByType(type: String): List<ModelRecordEntity> = db.modelRecordDao().getByType(type)
    suspend fun getModel(id: String): ModelRecordEntity? = db.modelRecordDao().getById(id)
    suspend fun getSttModelForLanguage(langCode: String): ModelRecordEntity? =
        db.modelRecordDao().getSttForLanguage(langCode)
    suspend fun upsertModel(record: ModelRecordEntity) = db.modelRecordDao().upsert(record)
    suspend fun deleteModelRecord(id: String) = db.modelRecordDao().deleteById(id)

    // Offline RAG Documents
    val indexedDocuments: Flow<List<IndexedDocumentEntity>> = db.ragDao().observeDocuments()
    suspend fun getAllChunks(): List<DocumentChunkEntity> = db.ragDao().getAllChunks()
    suspend fun getChunksForDoc(docId: Long): List<DocumentChunkEntity> = db.ragDao().getChunksForDoc(docId)
    suspend fun addIndexedDocument(doc: IndexedDocumentEntity, chunks: List<DocumentChunkEntity>): Long {
        val docId = db.ragDao().insertDocument(doc)
        db.ragDao().insertChunks(chunks.map { it.copy(documentId = docId) })
        return docId
    }
    suspend fun deleteIndexedDocument(doc: IndexedDocumentEntity) = db.ragDao().deleteDocument(doc)

    // Flashcards
    val flashcards: Flow<List<FlashcardEntity>> = db.flashcardDao().observeAll()
    suspend fun addFlashcards(cards: List<FlashcardEntity>) = db.flashcardDao().insertAll(cards)
    suspend fun setFlashcardMastered(id: Long, mastered: Boolean) = db.flashcardDao().setMastered(id, mastered)
    suspend fun deleteFlashcard(card: FlashcardEntity) = db.flashcardDao().delete(card)
    suspend fun clearFlashcards() = db.flashcardDao().deleteAll()

    // Routines
    val routines: Flow<List<RoutineEntity>> = db.routineDao().observeAll()
    suspend fun getEnabledRoutines(): List<RoutineEntity> = db.routineDao().getEnabled()
    suspend fun getAllRoutines(): List<RoutineEntity> = db.routineDao().getAll()
    suspend fun addRoutine(name: String, triggerPhrase: String, stepsJson: String): Long =
        db.routineDao().insert(RoutineEntity(name = name.trim(), triggerPhrase = triggerPhrase.trim().lowercase(), stepsJson = stepsJson))
    suspend fun toggleRoutine(routine: RoutineEntity) = db.routineDao().update(routine.copy(enabled = !routine.enabled))
    suspend fun markRoutineRun(id: Long) = db.routineDao().markRun(id, System.currentTimeMillis())
    suspend fun deleteRoutine(routine: RoutineEntity) = db.routineDao().delete(routine)

    suspend fun seedDefaultRoutinesIfEmpty() {
        if (db.routineDao().getAll().isEmpty()) {
            db.routineDao().insert(
                RoutineEntity(
                    name = "Good Morning",
                    triggerPhrase = "good morning",
                    stepsJson = """["BRIEFING","TORCH_OFF","VOL_50"]"""
                )
            )
            db.routineDao().insert(
                RoutineEntity(
                    name = "Night Mode",
                    triggerPhrase = "night mode",
                    stepsJson = """["TIME","BATTERY","TORCH_OFF","VOL_MUTE"]"""
                )
            )
            db.routineDao().insert(
                RoutineEntity(
                    name = "Focus Mode",
                    triggerPhrase = "focus mode",
                    stepsJson = """["TASKS","VOL_20"]"""
                )
            )
        }
    }

    // Expenses
    val expenses: Flow<List<ExpenseEntity>> = db.expenseDao().observeAll()
    suspend fun getAllExpenses(): List<ExpenseEntity> = db.expenseDao().getAll()
    suspend fun getExpensesSince(sinceMillis: Long): List<ExpenseEntity> = db.expenseDao().getSince(sinceMillis)
    suspend fun addExpense(title: String, amount: Double, category: String = "Other"): Long =
        db.expenseDao().insert(ExpenseEntity(title = title.trim(), amount = amount, category = category))
    suspend fun deleteExpense(expense: ExpenseEntity) = db.expenseDao().delete(expense)

    // Habits
    val habits: Flow<List<HabitEntity>> = db.habitDao().observeAll()
    suspend fun getAllHabits(): List<HabitEntity> = db.habitDao().getAll()
    suspend fun addHabit(name: String): Long = db.habitDao().insert(HabitEntity(name = name.trim()))
    suspend fun checkInHabit(habit: HabitEntity) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = fmt.format(Date())
        if (habit.lastCompletedDay == today) return
        val yesterday = fmt.format(Date(System.currentTimeMillis() - 86_400_000L))
        val newStreak = if (habit.lastCompletedDay == yesterday) habit.streak + 1 else 1
        db.habitDao().update(
            habit.copy(
                streak = newStreak,
                bestStreak = maxOf(habit.bestStreak, newStreak),
                lastCompletedDay = today
            )
        )
    }
    suspend fun deleteHabit(habit: HabitEntity) = db.habitDao().delete(habit)

    // Captured Notifications (strictly local, user-controlled)
    val capturedNotifications: Flow<List<CapturedNotificationEntity>> = db.notificationLogDao().observeRecent()
    suspend fun getRecentNotifications(): List<CapturedNotificationEntity> = db.notificationLogDao().getRecent()
    suspend fun logNotification(pkg: String, appName: String, title: String, text: String, category: String) {
        db.notificationLogDao().insert(
            CapturedNotificationEntity(packageName = pkg, appName = appName, title = title, text = text, category = category)
        )
        db.notificationLogDao().trimOld()
    }
    suspend fun clearNotifications() = db.notificationLogDao().deleteAll()

    // Benchmarks
    val benchmarks: Flow<List<BenchmarkEntryEntity>> = db.benchmarkDao().observeRecent()
    suspend fun recordBenchmark(entry: BenchmarkEntryEntity) = db.benchmarkDao().insert(entry)
    suspend fun clearBenchmarks() = db.benchmarkDao().deleteAll()

    suspend fun wipeAllUserData() {
        clearAllChats()
        clearMemories()
        db.reminderDao().deleteAll()
        db.noteDao().deleteAll()
        db.taskDao().deleteAll()
        db.ragDao().deleteAll()
        db.flashcardDao().deleteAll()
        db.expenseDao().deleteAll()
        db.habitDao().deleteAll()
        db.notificationLogDao().deleteAll()
        db.benchmarkDao().deleteAll()
        db.routineDao().deleteAll()
        seedDefaultRoutinesIfEmpty()
    }
}
