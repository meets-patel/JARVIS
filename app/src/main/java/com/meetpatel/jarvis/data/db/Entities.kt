package com.meetpatel.jarvis.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId"), Index("timestamp")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val source: String = "local", // "llm", "action", "rag", "summarizer", "voice", "system"
    val timestamp: Long = System.currentTimeMillis(),
    val latencyMs: Long = 0L
)

@Entity(tableName = "memories")
data class MemoryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val key: String,
    val value: String,
    val category: String = "general",
    val approvedByUser: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reminders",
    indices = [Index("triggerAtMillis"), Index("completed")]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val triggerAtMillis: Long,
    val repeatRule: String = "NONE", // NONE, DAILY, WEEKLY
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val pinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val priority: String = "NORMAL", // LOW, NORMAL, HIGH
    val dueAtMillis: Long? = null,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "model_records")
data class ModelRecordEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val type: String, // "LLM" or "STT"
    val languageCode: String,
    val filePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val format: String, // "litertlm", "task", "vosk"
    val validated: Boolean,
    val validationMessage: String = "",
    val importedAt: Long = System.currentTimeMillis()
)

// ==================== v2.0 ADVANCED ENTITIES ====================

@Entity(tableName = "indexed_documents")
data class IndexedDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val docType: String, // "PDF", "TXT", "OCR", "NOTE"
    val charCount: Int,
    val chunkCount: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "document_chunks",
    foreignKeys = [
        ForeignKey(
            entity = IndexedDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId")]
)
data class DocumentChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val documentTitle: String,
    val chunkIndex: Int,
    val content: String,
    val termFreqJson: String
)

@Entity(tableName = "flashcards")
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceTitle: String,
    val question: String,
    val answer: String,
    val optionsJson: String, // JSON array of 4 MCQ choices
    val correctIndex: Int,
    val mastered: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val triggerPhrase: String,
    val stepsJson: String, // JSON array of allowlisted step strings (e.g. ["TIME","BATTERY","BRIEFING"])
    val enabled: Boolean = true,
    val lastRunAt: Long = 0L
)

@Entity(tableName = "expenses", indices = [Index("timestamp"), Index("category")])
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Double,
    val currency: String = "INR",
    val category: String = "Other", // Food, Travel, Shopping, Bills, Health, Other
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val lastCompletedDay: String = "", // yyyy-MM-dd
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "captured_notifications", indices = [Index("timestamp")])
data class CapturedNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val category: String = "Message", // Message, Alert, Promo, Other
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "benchmark_entries", indices = [Index("timestamp")])
data class BenchmarkEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val modelName: String,
    val backend: String,
    val tokensPerSec: Double,
    val latencyMs: Long,
    val ramFreeMb: Long,
    val thermalStatus: Int
)
