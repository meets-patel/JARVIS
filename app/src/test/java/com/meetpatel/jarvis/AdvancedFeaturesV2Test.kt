package com.meetpatel.jarvis

import com.meetpatel.jarvis.commands.CommandRouter
import com.meetpatel.jarvis.commands.JarvisAction
import com.meetpatel.jarvis.core.EncryptedBackupManager
import com.meetpatel.jarvis.core.FlashcardGenerator
import com.meetpatel.jarvis.core.OfflineRagEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedFeaturesV2Test {

    @Test
    fun offlineRagChunksAndRetrievesCitedMatch() {
        val text = """
            Project Alpha kick-off meeting is scheduled for January 14 in Conference Room B.
            The iQOO Z7 Pro features a MediaTek Dimensity 7200 chipset built on a 4nm process.
            Always back up encryption keys safely offline in password-protected local storage.
        """.trimIndent()
        val (doc, chunks) = OfflineRagEngine.chunkAndBuild("Project Notes.pdf", "PDF", text, chunkSizeChars = 120, overlapChars = 20)
        assertTrue(doc.chunkCount >= 2)
        val matches = OfflineRagEngine.retrieveTopK("When is Project Alpha meeting?", chunks, topK = 2, minScore = 0.05)
        assertTrue(matches.isNotEmpty())
        assertTrue(matches.first().content.contains("January 14"))
    }

    @Test
    fun flashcardGeneratorProducesMcqs() {
        val doc = """
            LiteRT is Google's high-performance on-device runtime optimized for ARM64 processors.
            Vosk provides lightweight offline speech recognition models for Android applications.
            Room Database persists structured application data locally using SQLite storage.
            Biometric authentication protects private conversations and memories with fingerprint access.
        """.trimIndent()
        val cards = FlashcardGenerator.generateFromText("Study Notes", doc, maxCards = 4)
        assertTrue(cards.isNotEmpty())
        assertTrue(cards.first().question.contains("______"))
        assertTrue(cards.first().correctIndex in 0..3)
    }

    @Test
    fun encryptedBackupRoundTripAndWrongPasswordReject() {
        val payload = """{"secret":"JARVIS offline memory by Meet Patel"}""".toByteArray(Charsets.UTF_8)
        val encrypted = EncryptedBackupManager.encryptBytes(payload, "StrongPass!23")
        val decrypted = EncryptedBackupManager.decryptBytes(encrypted, "StrongPass!23")
        assertArrayEquals(payload, decrypted)

        var failedOnWrongPass = false
        try {
            EncryptedBackupManager.decryptBytes(encrypted, "WrongPass")
        } catch (_: Exception) {
            failedOnWrongPass = true
        }
        assertTrue(failedOnWrongPass)
    }

    @Test
    fun routesV2ExpenseHabitBriefingNotificationAndCustomWake() {
        val exp1 = CommandRouter.route("Spent 450 on petrol")
        assertTrue(exp1 is JarvisAction.AddExpense)
        assertEquals(450.0, (exp1 as JarvisAction.AddExpense).amount, 0.01)
        assertEquals("Travel", exp1.category)

        val exp2 = CommandRouter.route("Coffee 120 rupees add karo")
        assertTrue(exp2 is JarvisAction.AddExpense)
        assertEquals("Food", (exp2 as JarvisAction.AddExpense).category)

        val habit = CommandRouter.route("Completed habit workout")
        assertTrue(habit is JarvisAction.CheckInHabit)

        assertTrue(CommandRouter.route("Daily briefing") is JarvisAction.DailyBriefing)
        assertTrue(CommandRouter.route("Koi message aaya?") is JarvisAction.SummarizeNotifications)

        val contact = CommandRouter.route("Call Meet Patel")
        assertTrue(contact is JarvisAction.CallContactByName)
        assertTrue(contact!!.requiresConfirmation)

        val customWake = CommandRouter.parseWakePhrase("Hello bhai battery level", listOf("hello bhai"))
        assertTrue(customWake.detected)
        assertEquals("battery level", customWake.trailingCommand)
    }
}
