package com.meetpatel.jarvis.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.meetpatel.jarvis.data.prefs.VoiceGenderPref
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID

data class TtsVoiceOption(
    val name: String,
    val displayName: String,
    val localeTag: String,
    val isOffline: Boolean,
    val estimatedGender: String // "Female", "Male", "Neutral"
)

data class TtsState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val availableOfflineVoices: List<TtsVoiceOption> = emptyList(),
    val activeVoiceName: String = "",
    val error: String? = null
)

/**
 * Offline Android Text-to-Speech manager.
 * Prefers strictly offline installed voices (!isNetworkConnectionRequired), supports
 * Male/Female heuristics, explicit voice selection, speech rate, pitch, and acoustic
 * echo cooldown so JARVIS never triggers itself while speaking.
 */
class TtsManager(private val context: Context) {

    private val tag = "TtsManager"
    private var tts: TextToSpeech? = null
    private val initLatch = CompletableDeferred<Boolean>()
    private var activeUtteranceDeferred: CompletableDeferred<Unit>? = null

    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state.asStateFlow()

    @Volatile
    private var rate = 1.0f

    @Volatile
    private var pitch = 0.95f

    @Volatile
    private var preferredGender = VoiceGenderPref.MALE

    @Volatile
    private var preferredVoiceName: String? = null

    @Volatile
    private var preferredLanguage = "en-US"

    fun initialize() {
        if (tts != null) return
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                val ok = status == TextToSpeech.SUCCESS
                if (ok) {
                    setupListener()
                    refreshVoices()
                    applyConfiguration(preferredLanguage, preferredGender, preferredVoiceName, rate, pitch)
                    _state.value = _state.value.copy(isReady = true, error = null)
                } else {
                    _state.value = _state.value.copy(
                        isReady = false,
                        error = "No offline Text-to-Speech engine is available on this device. Install Google Speech Services offline voices in Android Settings."
                    )
                }
                initLatch.complete(ok)
            }
        } catch (t: Throwable) {
            Log.e(tag, "TTS init error: ${t.message}", t)
            _state.value = TtsState(error = "TTS initialization failed: ${t.message}")
            initLatch.complete(false)
        }
    }

    private fun setupListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.value = _state.value.copy(isSpeaking = true)
            }

            override fun onDone(utteranceId: String?) {
                _state.value = _state.value.copy(isSpeaking = false)
                activeUtteranceDeferred?.complete(Unit)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _state.value = _state.value.copy(isSpeaking = false)
                activeUtteranceDeferred?.complete(Unit)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _state.value = _state.value.copy(isSpeaking = false)
                activeUtteranceDeferred?.complete(Unit)
            }
        })
    }

    fun refreshVoices() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val mapped = voices
            .filter { !it.isNetworkConnectionRequired }
            .filter {
                val lang = it.locale.language.lowercase()
                lang == "en" || lang == "hi" || lang == "gu"
            }
            .map { v ->
                val gender = estimateGender(v)
                val friendly = "${v.locale.displayLanguage} (${v.locale.country}) · $gender · ${v.name.takeLast(8)}"
                TtsVoiceOption(
                    name = v.name,
                    displayName = friendly,
                    localeTag = v.locale.toLanguageTag(),
                    isOffline = !v.isNetworkConnectionRequired,
                    estimatedGender = gender
                )
            }
            .sortedWith(compareBy({ it.localeTag }, { it.estimatedGender }, { it.name }))

        _state.value = _state.value.copy(availableOfflineVoices = mapped)
    }

    fun applyConfiguration(
        languageCode: String,
        gender: VoiceGenderPref,
        explicitVoiceName: String?,
        speechRate: Float,
        speechPitch: Float
    ) {
        preferredLanguage = languageCode
        preferredGender = gender
        preferredVoiceName = explicitVoiceName
        rate = speechRate.coerceIn(0.5f, 2.0f)
        pitch = speechPitch.coerceIn(0.5f, 1.5f)

        val engine = tts ?: return
        engine.setSpeechRate(rate)
        engine.setPitch(pitch)

        val locale = Locale.forLanguageTag(languageCode)
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val offlineVoices = voices.filter { !it.isNetworkConnectionRequired }

        val chosen: Voice? =
            explicitVoiceName?.let { name -> offlineVoices.firstOrNull { it.name == name } }
                ?: pickBestVoice(offlineVoices, locale, gender)
                ?: offlineVoices.firstOrNull { it.locale.language == locale.language }
                ?: offlineVoices.firstOrNull { it.locale.language == "en" }

        if (chosen != null) {
            runCatching { engine.voice = chosen }
            _state.value = _state.value.copy(activeVoiceName = chosen.name)
        } else {
            val langRes = engine.setLanguage(locale)
            if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            _state.value = _state.value.copy(activeVoiceName = "System Default (${locale.toLanguageTag()})")
        }
    }

    suspend fun speakAndWait(text: String, maxWaitMs: Long = 25_000L): Boolean {
        val clean = sanitizeForSpeech(text)
        if (clean.isEmpty()) return false
        if (!initLatch.isCompleted) {
            withTimeoutOrNull(5_000L) { initLatch.await() }
        }
        val engine = tts ?: return false
        if (!_state.value.isReady) return false

        val deferred = CompletableDeferred<Unit>()
        activeUtteranceDeferred = deferred
        val utteranceId = UUID.randomUUID().toString()
        val params = Bundle()

        val result = withContext(Dispatchers.Main) {
            _state.value = _state.value.copy(isSpeaking = true)
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }
        if (result != TextToSpeech.SUCCESS) {
            _state.value = _state.value.copy(isSpeaking = false)
            return false
        }

        withTimeoutOrNull(maxWaitMs) { deferred.await() }
        _state.value = _state.value.copy(isSpeaking = false)
        // Acoustic tail cooldown so speaker echo never self-triggers the mic
        delay(350L)
        return true
    }

    fun stop() {
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(isSpeaking = false)
        activeUtteranceDeferred?.complete(Unit)
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        _state.value = _state.value.copy(isReady = false, isSpeaking = false)
    }

    private fun pickBestVoice(voices: List<Voice>, locale: Locale, gender: VoiceGenderPref): Voice? {
        val exactLocale = voices.filter { it.locale.language == locale.language && it.locale.country == locale.country }
        val sameLang = if (exactLocale.isNotEmpty()) exactLocale else voices.filter { it.locale.language == locale.language }
        if (sameLang.isEmpty()) return null

        return when (gender) {
            VoiceGenderPref.MALE -> sameLang.firstOrNull { estimateGender(it) == "Male" } ?: sameLang.first()
            VoiceGenderPref.FEMALE -> sameLang.firstOrNull { estimateGender(it) == "Female" } ?: sameLang.first()
            VoiceGenderPref.DEFAULT -> sameLang.maxByOrNull { it.quality } ?: sameLang.first()
        }
    }

    private fun estimateGender(voice: Voice): String {
        val n = voice.name.lowercase()
        val features = voice.features?.joinToString(" ")?.lowercase().orEmpty()
        val combined = "$n $features"
        return when {
            combined.contains("female") || Regex("""\b(sfg|iob|tpc|sfb|woman|girl|f\d)\b""").containsMatchIn(n) ||
                n.contains("-iom-") -> "Female"
            combined.contains("male") || Regex("""\b(tpd|iom|iol|man|boy|m\d)\b""").containsMatchIn(n) ||
                n.contains("-tpd-") -> "Male"
            // Common Google TTS voice suffix conventions
            n.endsWith("a-local") || n.endsWith("c-local") || n.endsWith("e-local") || n.endsWith("f-local") -> "Female"
            n.endsWith("b-local") || n.endsWith("d-local") || n.endsWith("g-local") || n.endsWith("i-local") -> "Male"
            else -> "Neutral"
        }
    }

    private fun sanitizeForSpeech(text: String): String {
        return text
            .replace(Regex("""[*_`#~]+"""), "")
            .replace("•", ". ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(1200)
    }
}
