package com.meetpatel.jarvis.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationEntity::class,
        ChatMessageEntity::class,
        MemoryItemEntity::class,
        ReminderEntity::class,
        NoteEntity::class,
        TaskEntity::class,
        ModelRecordEntity::class,
        IndexedDocumentEntity::class,
        DocumentChunkEntity::class,
        FlashcardEntity::class,
        RoutineEntity::class,
        ExpenseEntity::class,
        HabitEntity::class,
        CapturedNotificationEntity::class,
        BenchmarkEntryEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun reminderDao(): ReminderDao
    abstract fun noteDao(): NoteDao
    abstract fun taskDao(): TaskDao
    abstract fun modelRecordDao(): ModelRecordDao
    abstract fun ragDao(): RagDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun routineDao(): RoutineDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun habitDao(): HabitDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun benchmarkDao(): BenchmarkDao

    companion object {
        private const val DB_NAME = "jarvis_local.db"

        @Volatile
        private var instance: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
