package com.meetpatel.jarvis

import com.meetpatel.jarvis.core.TextSummarizer
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSummarizerTest {

    @Test
    fun summarizesMultiSentenceDocumentOffline() {
        val doc = """
            JARVIS is a fully offline Android AI assistant built for ARM64 devices like the iQOO Z7 Pro.
            It uses LiteRT-LM with Gemma 3 1B INT4 quantized weights stored strictly in app-private storage.
            Speech recognition runs locally using Vosk models for English, Hindi, and Gujarati languages.
            No internet permission is included in the runtime build, guaranteeing zero cloud telemetry or data leaks.
            The user can set alarms, reminders, notes, tasks, and summarize local documents cleanly.
            Battery and thermal monitors automatically pause background listening when the phone is warm or low on charge.
            Every sensitive action such as opening the dialer or message composer requires explicit user confirmation.
        """.trimIndent()

        val summary = TextSummarizer.summarize(doc, maxSentences = 3)
        assertTrue(summary.startsWith("• "))
        assertTrue(summary.contains("JARVIS"))
        assertTrue(summary.length < doc.length)
    }

    @Test
    fun handlesEmptyDocumentGracefully() {
        val summary = TextSummarizer.summarize("   \n  ")
        assertTrue(summary.contains("no readable text"))
    }
}
