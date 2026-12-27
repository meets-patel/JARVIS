package com.meetpatel.jarvis.voice

import com.meetpatel.jarvis.commands.CommandRouter

/**
 * Offline wake-word detector supporting "Hey Jarvis", Hindi/Gujarati variants,
 * and user-defined custom wake aliases.
 */
class WakeWordDetector(private val speechEngine: VoskSpeechEngine) {

    companion object {
        val WAKE_PHRASES_EN = listOf("hey jarvis", "hi jarvis", "ok jarvis", "jarvis")
        val WAKE_PHRASES_HI = listOf("हे जार्विस", "सुनो जार्विस", "जार्विस")
        val WAKE_PHRASES_GU = listOf("હે જાર્વિસ", "જાર્વિસ")
    }

    fun phrasesForLanguage(languageCode: String, customCsv: String = ""): List<String> {
        val custom = customCsv.split(",").map { it.trim().lowercase() }.filter { it.length >= 3 }
        val base = when {
            languageCode.startsWith("hi") -> WAKE_PHRASES_HI + WAKE_PHRASES_EN
            languageCode.startsWith("gu") -> WAKE_PHRASES_GU + WAKE_PHRASES_EN
            else -> WAKE_PHRASES_EN
        }
        return (custom + base).distinct()
    }

    data class WakeMatch(
        val triggered: Boolean,
        val trailingCommand: String = "",
        val matchedText: String = ""
    )

    fun evaluateTranscript(text: String, customCsv: String = ""): WakeMatch {
        if (text.isBlank()) return WakeMatch(false)
        val custom = customCsv.split(",").map { it.trim() }.filter { it.length >= 3 }
        val parsed = CommandRouter.parseWakePhrase(text, custom)
        return if (parsed.detected) {
            WakeMatch(triggered = true, trailingCommand = parsed.trailingCommand, matchedText = text)
        } else WakeMatch(false)
    }

    fun createRecognizer(languageCode: String, customCsv: String = "") =
        speechEngine.createWakeRecognizer(phrasesForLanguage(languageCode, customCsv))
}
