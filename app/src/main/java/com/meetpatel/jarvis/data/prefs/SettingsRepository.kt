package com.meetpatel.jarvis.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.meetpatel.jarvis.core.Constants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

enum class ThemeMode { DARK, LIGHT, SYSTEM }
enum class FontScaleOption(val scale: Float, val label: String) {
    SMALL(0.9f, "Compact"),
    NORMAL(1.0f, "Default"),
    LARGE(1.15f, "Large"),
    EXTRA_LARGE(1.3f, "Accessible XL")
}
enum class LlmBackendPref { CPU, GPU }
enum class VoiceGenderPref { FEMALE, MALE, DEFAULT }
enum class SpeechEngineMode(val label: String) {
    AUTO("Smart Hybrid"),
    ANDROID_OFFLINE("Android Offline"),
    VOSK_ONLY("Vosk Only")
}

data class JarvisSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val fontScale: FontScaleOption = FontScaleOption.NORMAL,
    val hapticsEnabled: Boolean = true,
    val userName: String = "",

    // Speech & language
    val selectedLanguage: String = "en-US",
    val activeSttModelId: String? = null,
    val speechEngineMode: SpeechEngineMode = SpeechEngineMode.AUTO,
    val wakeWordEnabled: Boolean = true,
    val wakeWordSensitivity: Float = 0.65f,
    val customWakePhrases: String = "",
    val wakeChimeEnabled: Boolean = true,
    val continuousConversation: Boolean = true,
    val showLiveTranscript: Boolean = true,
    val speakReplies: Boolean = true,

    // TTS
    val ttsVoiceGender: VoiceGenderPref = VoiceGenderPref.MALE,
    val ttsVoiceName: String? = null,
    val ttsRate: Float = 0.98f,
    val ttsPitch: Float = 0.98f,

    // Background operation & battery (default 0 = Always On while Wake Mode is active!)
    val backgroundListeningEnabled: Boolean = false,
    val sessionTimeoutMinutes: Int = 0,
    val batterySaverThreshold: Int = 10,
    val autoPauseOnThermal: Boolean = true,

    // Offline AI Engine
    val activeLlmModelId: String? = null,
    val llmBackend: LlmBackendPref = LlmBackendPref.CPU,
    val maxTokens: Int = 512,
    val temperature: Double = 0.78,
    val topK: Int = 24,
    val topP: Double = 0.92,
    val rememberContext: Boolean = true,
    val autoSummarizeHistory: Boolean = true,
    val ragAutoContext: Boolean = true,
    val activePersonaId: String = "jarvis",
    val systemPrompt: String = Constants.DEFAULT_SYSTEM_PROMPT,

    // Security, Productivity & System Integrations
    val biometricLockEnabled: Boolean = false,
    val floatingOrbEnabled: Boolean = false,
    val notificationReaderEnabled: Boolean = false,
    val monthlyBudgetInr: Double = 15000.0
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val USER_NAME = stringPreferencesKey("user_name")

        val SELECTED_LANG = stringPreferencesKey("selected_language")
        val ACTIVE_STT_ID = stringPreferencesKey("active_stt_model_id")
        val SPEECH_ENGINE = stringPreferencesKey("speech_engine_mode")
        val WAKE_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_SENSITIVITY = floatPreferencesKey("wake_word_sensitivity")
        val CUSTOM_WAKE = stringPreferencesKey("custom_wake_phrases")
        val WAKE_CHIME = booleanPreferencesKey("wake_chime_enabled")
        val CONTINUOUS_CONV = booleanPreferencesKey("continuous_conversation")
        val SHOW_LIVE_TRANSCRIPT = booleanPreferencesKey("show_live_transcript")
        val SPEAK_REPLIES = booleanPreferencesKey("speak_replies")

        val TTS_GENDER = stringPreferencesKey("tts_voice_gender")
        val TTS_VOICE_NAME = stringPreferencesKey("tts_voice_name")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")

        val BG_LISTENING = booleanPreferencesKey("bg_listening_enabled")
        val SESSION_TIMEOUT = intPreferencesKey("session_timeout_minutes")
        val BATTERY_THRESHOLD = intPreferencesKey("battery_saver_threshold")
        val THERMAL_PAUSE = booleanPreferencesKey("auto_pause_on_thermal")

        val ACTIVE_LLM_ID = stringPreferencesKey("active_llm_model_id")
        val LLM_BACKEND = stringPreferencesKey("llm_backend")
        val MAX_TOKENS = intPreferencesKey("max_tokens")
        val TEMPERATURE = doublePreferencesKey("temperature")
        val TOP_K = intPreferencesKey("top_k")
        val TOP_P = doublePreferencesKey("top_p")
        val REMEMBER_CONTEXT = booleanPreferencesKey("remember_context")
        val AUTO_SUMMARIZE = booleanPreferencesKey("auto_summarize_history")
        val RAG_AUTO = booleanPreferencesKey("rag_auto_context")
        val PERSONA_ID = stringPreferencesKey("active_persona_id")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")

        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val FLOATING_ORB = booleanPreferencesKey("floating_orb_enabled")
        val NOTIF_READER = booleanPreferencesKey("notification_reader_enabled")
        val MONTHLY_BUDGET = doublePreferencesKey("monthly_budget_inr")
    }

    private fun readFrom(prefs: Preferences): JarvisSettings = JarvisSettings(
        onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
        themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
        fontScale = prefs[Keys.FONT_SCALE]?.let { runCatching { FontScaleOption.valueOf(it) }.getOrNull() } ?: FontScaleOption.NORMAL,
        hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
        userName = prefs[Keys.USER_NAME] ?: "",
        selectedLanguage = prefs[Keys.SELECTED_LANG] ?: "en-US",
        activeSttModelId = prefs[Keys.ACTIVE_STT_ID],
        speechEngineMode = prefs[Keys.SPEECH_ENGINE]?.let { runCatching { SpeechEngineMode.valueOf(it) }.getOrNull() } ?: SpeechEngineMode.AUTO,
        wakeWordEnabled = prefs[Keys.WAKE_ENABLED] ?: true,
        wakeWordSensitivity = prefs[Keys.WAKE_SENSITIVITY] ?: 0.65f,
        customWakePhrases = prefs[Keys.CUSTOM_WAKE] ?: "",
        wakeChimeEnabled = prefs[Keys.WAKE_CHIME] ?: true,
        continuousConversation = prefs[Keys.CONTINUOUS_CONV] ?: true,
        showLiveTranscript = prefs[Keys.SHOW_LIVE_TRANSCRIPT] ?: true,
        speakReplies = prefs[Keys.SPEAK_REPLIES] ?: true,
        ttsVoiceGender = prefs[Keys.TTS_GENDER]?.let { runCatching { VoiceGenderPref.valueOf(it) }.getOrNull() } ?: VoiceGenderPref.MALE,
        ttsVoiceName = prefs[Keys.TTS_VOICE_NAME],
        ttsRate = prefs[Keys.TTS_RATE] ?: 0.98f,
        ttsPitch = prefs[Keys.TTS_PITCH] ?: 0.98f,
        backgroundListeningEnabled = prefs[Keys.BG_LISTENING] ?: false,
        sessionTimeoutMinutes = prefs[Keys.SESSION_TIMEOUT] ?: 0,
        batterySaverThreshold = prefs[Keys.BATTERY_THRESHOLD] ?: 10,
        autoPauseOnThermal = prefs[Keys.THERMAL_PAUSE] ?: true,
        activeLlmModelId = prefs[Keys.ACTIVE_LLM_ID],
        llmBackend = prefs[Keys.LLM_BACKEND]?.let { runCatching { LlmBackendPref.valueOf(it) }.getOrNull() } ?: LlmBackendPref.CPU,
        maxTokens = prefs[Keys.MAX_TOKENS] ?: 512,
        temperature = prefs[Keys.TEMPERATURE] ?: 0.78,
        topK = prefs[Keys.TOP_K] ?: 24,
        topP = prefs[Keys.TOP_P] ?: 0.92,
        rememberContext = prefs[Keys.REMEMBER_CONTEXT] ?: true,
        autoSummarizeHistory = prefs[Keys.AUTO_SUMMARIZE] ?: true,
        ragAutoContext = prefs[Keys.RAG_AUTO] ?: true,
        activePersonaId = prefs[Keys.PERSONA_ID] ?: "jarvis",
        systemPrompt = prefs[Keys.SYSTEM_PROMPT] ?: Constants.DEFAULT_SYSTEM_PROMPT,
        biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
        floatingOrbEnabled = prefs[Keys.FLOATING_ORB] ?: false,
        notificationReaderEnabled = prefs[Keys.NOTIF_READER] ?: false,
        monthlyBudgetInr = prefs[Keys.MONTHLY_BUDGET] ?: 15000.0
    )

    val settingsFlow: Flow<JarvisSettings> = context.dataStore.data.map { readFrom(it) }

    suspend fun current(): JarvisSettings = settingsFlow.first()

    suspend fun update(block: (JarvisSettings) -> JarvisSettings) {
        context.dataStore.edit { prefs ->
            val next = block(readFrom(prefs))
            prefs[Keys.ONBOARDING_DONE] = next.onboardingCompleted
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.FONT_SCALE] = next.fontScale.name
            prefs[Keys.HAPTICS] = next.hapticsEnabled
            prefs[Keys.USER_NAME] = next.userName
            prefs[Keys.SELECTED_LANG] = next.selectedLanguage
            if (next.activeSttModelId != null) prefs[Keys.ACTIVE_STT_ID] = next.activeSttModelId else prefs.remove(Keys.ACTIVE_STT_ID)
            prefs[Keys.SPEECH_ENGINE] = next.speechEngineMode.name
            prefs[Keys.WAKE_ENABLED] = next.wakeWordEnabled
            prefs[Keys.WAKE_SENSITIVITY] = next.wakeWordSensitivity.coerceIn(0.1f, 1.0f)
            prefs[Keys.CUSTOM_WAKE] = next.customWakePhrases
            prefs[Keys.WAKE_CHIME] = next.wakeChimeEnabled
            prefs[Keys.CONTINUOUS_CONV] = next.continuousConversation
            prefs[Keys.SHOW_LIVE_TRANSCRIPT] = next.showLiveTranscript
            prefs[Keys.SPEAK_REPLIES] = next.speakReplies
            prefs[Keys.TTS_GENDER] = next.ttsVoiceGender.name
            if (next.ttsVoiceName != null) prefs[Keys.TTS_VOICE_NAME] = next.ttsVoiceName else prefs.remove(Keys.TTS_VOICE_NAME)
            prefs[Keys.TTS_RATE] = next.ttsRate.coerceIn(0.5f, 2.0f)
            prefs[Keys.TTS_PITCH] = next.ttsPitch.coerceIn(0.5f, 1.5f)
            prefs[Keys.BG_LISTENING] = next.backgroundListeningEnabled
            prefs[Keys.SESSION_TIMEOUT] = next.sessionTimeoutMinutes.coerceIn(0, 240)
            prefs[Keys.BATTERY_THRESHOLD] = next.batterySaverThreshold.coerceIn(5, 50)
            prefs[Keys.THERMAL_PAUSE] = next.autoPauseOnThermal
            if (next.activeLlmModelId != null) prefs[Keys.ACTIVE_LLM_ID] = next.activeLlmModelId else prefs.remove(Keys.ACTIVE_LLM_ID)
            prefs[Keys.LLM_BACKEND] = next.llmBackend.name
            prefs[Keys.MAX_TOKENS] = next.maxTokens.coerceIn(128, 2048)
            prefs[Keys.TEMPERATURE] = next.temperature.coerceIn(0.0, 1.5)
            prefs[Keys.TOP_K] = next.topK.coerceIn(1, 64)
            prefs[Keys.TOP_P] = next.topP.coerceIn(0.1, 1.0)
            prefs[Keys.REMEMBER_CONTEXT] = next.rememberContext
            prefs[Keys.AUTO_SUMMARIZE] = next.autoSummarizeHistory
            prefs[Keys.RAG_AUTO] = next.ragAutoContext
            prefs[Keys.PERSONA_ID] = next.activePersonaId
            prefs[Keys.SYSTEM_PROMPT] = next.systemPrompt
            prefs[Keys.BIOMETRIC_LOCK] = next.biometricLockEnabled
            prefs[Keys.FLOATING_ORB] = next.floatingOrbEnabled
            prefs[Keys.NOTIF_READER] = next.notificationReaderEnabled
            prefs[Keys.MONTHLY_BUDGET] = next.monthlyBudgetInr.coerceAtLeast(100.0)
        }
    }

    suspend fun resetAllPreferences() {
        context.dataStore.edit { it.clear() }
    }
}
