package com.meetpatel.jarvis.viewmodel

import android.content.Context
import android.os.PowerManager
import android.util.Log
import com.meetpatel.jarvis.ai.GenerationConfig
import com.meetpatel.jarvis.ai.LlmEngine
import com.meetpatel.jarvis.ai.ModelAssetInstaller
import com.meetpatel.jarvis.ai.ModelManager
import com.meetpatel.jarvis.commands.ActionExecutionResult
import com.meetpatel.jarvis.commands.ActionExecutor
import com.meetpatel.jarvis.commands.CommandRouter
import com.meetpatel.jarvis.commands.PendingConfirmation
import com.meetpatel.jarvis.core.ConversationalBrain
import com.meetpatel.jarvis.core.DeviceInfoHelper
import com.meetpatel.jarvis.core.ImportedDocument
import com.meetpatel.jarvis.core.OfflineRagEngine
import com.meetpatel.jarvis.core.TextSummarizer
import com.meetpatel.jarvis.data.db.BenchmarkEntryEntity
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.prefs.SettingsRepository
import com.meetpatel.jarvis.data.prefs.SpeechEngineMode
import com.meetpatel.jarvis.data.repository.JarvisRepository
import com.meetpatel.jarvis.voice.AndroidOnDeviceSpeechEngine
import com.meetpatel.jarvis.voice.AudioCaptureController
import com.meetpatel.jarvis.voice.TtsManager
import com.meetpatel.jarvis.voice.VoskSpeechEngine
import com.meetpatel.jarvis.voice.WakeChimePlayer
import com.meetpatel.jarvis.voice.WakeWordDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.vosk.Recognizer
import kotlin.random.Random

enum class AssistantStatus(val label: String) {
    IDLE("IDLE"),
    WAKE_LISTENING("WAKE LISTENING"),
    RECORDING("LISTENING"),
    PROCESSING("THINKING"),
    SPEAKING("SPEAKING"),
    PAUSED("PAUSED"),
    ERROR("ERROR")
}

data class MicTestResult(
    val running: Boolean = false,
    val peakLevel: Float = 0f,
    val averageLevel: Float = 0f,
    val recognizedSample: String = "",
    val statusMessage: String = ""
)

data class AssistantUiState(
    val status: AssistantStatus = AssistantStatus.IDLE,
    val serviceActive: Boolean = false,
    val micActive: Boolean = false,
    val activeConversationId: Long = 0L,
    val liveTranscript: String = "",
    val lastAssistantReply: String = "Hey! I'm JARVIS, ready offline. Tap the orb or turn on Wake Mode and talk to me like a friend.",
    val streamingReply: String = "",
    val lastError: String? = null,
    val pendingConfirmation: PendingConfirmation? = null,
    val shouldOpenDocPicker: Boolean = false,
    val sessionRemainingLabel: String = "",
    val micTest: MicTestResult = MicTestResult(),
    val speakerTestStatus: String = "",
    val lastRagSources: List<String> = emptyList(),
    val bundledModelExtracting: Boolean = false,
    val activeSttEngineLabel: String = "Smart Hybrid"
)

/**
 * v2.2 Interactive Assistant Orchestrator:
 * - Hybrid STT: Android 13+ On-Device SpeechRecognizer (ultra-accurate EN-IN/HI/GU/Hinglish) + Vosk DSP fallback
 * - Crisp Vosk wake-word listener with chime feedback & strict anti-false-trigger matching
 * - Hands-free continuous conversation follow-up mode (no need to repeat "Hey Jarvis" mid-chat!)
 * - Chained multi-command execution ("Torch on and volume 70%")
 * - Warm human-like ConversationalBrain + LiteRT-LM local LLM + Offline RAG
 */
class AssistantOrchestrator(
    private val context: Context,
    val repository: JarvisRepository,
    val settings: SettingsRepository,
    val llmEngine: LlmEngine,
    val modelManager: ModelManager,
    val modelAssetInstaller: ModelAssetInstaller,
    val speechEngine: VoskSpeechEngine,
    val androidSttEngine: AndroidOnDeviceSpeechEngine,
    val wakeWordDetector: WakeWordDetector,
    val audioCapture: AudioCaptureController,
    val ttsManager: TtsManager,
    val actionExecutor: ActionExecutor
) {
    private val tag = "AssistantOrchestrator"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val random = Random(System.currentTimeMillis())

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private var voiceLoopJob: Job? = null
    private var pttJob: Job? = null
    private var generationJob: Job? = null
    private var sessionTimeoutJob: Job? = null
    private var micTestJob: Job? = null

    @Volatile private var paused = false
    @Volatile private var backgroundSessionActive = false
    private var onSessionTimeoutCallback: (() -> Unit)? = null

    private val wakeReplies = listOf("Yes, listening!", "Haan boliye?", "Ji, sun raha hoon!", "Go ahead!", "Tell me!")

    init {
        scope.launch {
            repository.seedDefaultRoutinesIfEmpty()
            val conv = repository.getOrCreateActiveConversation()
            _uiState.update { it.copy(activeConversationId = conv.id) }

            _uiState.update { it.copy(bundledModelExtracting = true) }
            val bundledList = modelAssetInstaller.ensureAllBundledModelsInstalled()
            val bundledEn = bundledList.firstOrNull { it.languageCode == "en-US" } ?: bundledList.firstOrNull()
            _uiState.update { it.copy(bundledModelExtracting = false) }
            if (bundledEn != null && settings.current().activeSttModelId == null) {
                settings.update { it.copy(activeSttModelId = bundledEn.id, selectedLanguage = bundledEn.languageCode) }
                speechEngine.loadModel(bundledEn)
            } else {
                val activeStt = settings.current().activeSttModelId?.let { repository.getModel(it) }
                if (activeStt != null) speechEngine.loadModel(activeStt)
            }

            ttsManager.initialize()
            settings.settingsFlow.collect { latest ->
                ttsManager.applyConfiguration(
                    languageCode = latest.selectedLanguage,
                    gender = latest.ttsVoiceGender,
                    explicitVoiceName = latest.ttsVoiceName,
                    speechRate = latest.ttsRate,
                    speechPitch = latest.ttsPitch
                )
            }
        }
    }

    fun selectConversation(conversationId: Long) {
        _uiState.update { it.copy(activeConversationId = conversationId, streamingReply = "", lastRagSources = emptyList()) }
    }

    suspend fun startNewConversation(title: String = "JARVIS Session"): Long {
        val id = repository.createConversation(title)
        llmEngine.resetConversation(buildGenerationConfig(settings.current()))
        _uiState.update {
            it.copy(activeConversationId = id, streamingReply = "", lastRagSources = emptyList(), lastAssistantReply = "Fresh chat started! Kya baat karein?")
        }
        return id
    }

    fun consumeDocPickerRequest() { _uiState.update { it.copy(shouldOpenDocPicker = false) } }

    fun clearError() {
        _uiState.update { it.copy(lastError = null, status = if (it.status == AssistantStatus.ERROR) AssistantStatus.IDLE else it.status) }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(status = AssistantStatus.ERROR, lastError = message) }
    }

    fun startBackgroundSession(onSessionTimeout: () -> Unit) {
        onSessionTimeoutCallback = onSessionTimeout
        backgroundSessionActive = true
        paused = false
        _uiState.update { it.copy(serviceActive = true, lastError = null) }
        startSessionTimer()
        restartVoiceLoop()
    }

    fun stopBackgroundSession() {
        backgroundSessionActive = false
        paused = false
        sessionTimeoutJob?.cancel()
        voiceLoopJob?.cancel()
        pttJob?.cancel()
        audioCapture.stop()
        ttsManager.stop()
        _uiState.update {
            it.copy(serviceActive = false, micActive = false, status = AssistantStatus.IDLE, liveTranscript = "", sessionRemainingLabel = "")
        }
    }

    fun pauseListening() {
        paused = true
        voiceLoopJob?.cancel()
        audioCapture.stop()
        _uiState.update { it.copy(micActive = false, status = AssistantStatus.PAUSED, liveTranscript = "") }
    }

    fun resumeListening() {
        if (!backgroundSessionActive) return
        paused = false
        restartVoiceLoop()
    }

    fun bargeIn() {
        generationJob?.cancel()
        scope.launch { llmEngine.cancelGeneration() }
        ttsManager.stop()
        _uiState.update { it.copy(streamingReply = "") }
        startPushToTalk()
    }

    private fun startSessionTimer() {
        sessionTimeoutJob?.cancel()
        sessionTimeoutJob = scope.launch {
            val timeoutMin = settings.current().sessionTimeoutMinutes
            if (timeoutMin <= 0) {
                _uiState.update { it.copy(sessionRemainingLabel = "ALWAYS ON") }
                return@launch
            }
            val endTime = System.currentTimeMillis() + timeoutMin * 60_000L
            while (isActive && backgroundSessionActive) {
                val leftMs = endTime - System.currentTimeMillis()
                if (leftMs <= 0) {
                    _uiState.update { it.copy(lastAssistantReply = "Voice session timed out to save battery.") }
                    stopBackgroundSession()
                    onSessionTimeoutCallback?.invoke()
                    break
                }
                val mins = (leftMs / 60_000L).toInt()
                val secs = ((leftMs % 60_000L) / 1000L).toInt()
                _uiState.update { it.copy(sessionRemainingLabel = String.format("%02d:%02d", mins, secs)) }
                delay(1_000L)
            }
        }
    }

    private fun restartVoiceLoop() {
        voiceLoopJob?.cancel()
        voiceLoopJob = scope.launch { runContinuousWakeLoop() }
    }

    private suspend fun ensureSttModelLoaded(): ModelRecordEntity? {
        val s = settings.current()
        val chosen = s.activeSttModelId?.let { repository.getModel(it) }
            ?: repository.getSttModelForLanguage(s.selectedLanguage)
            ?: modelAssetInstaller.ensureBundledVoskInstalled()
            ?: repository.getModelsByType("STT").firstOrNull { it.validated }
            ?: return null
        return if (speechEngine.loadModel(chosen).isSuccess) chosen else null
    }

    private suspend fun runContinuousWakeLoop() {
        if (!audioCapture.hasRecordPermission()) {
            _uiState.update { it.copy(status = AssistantStatus.ERROR, micActive = false, lastError = "Microphone permission required.") }
            return
        }
        val sttRecord = ensureSttModelLoaded()
        if (sttRecord == null) {
            _uiState.update { it.copy(status = AssistantStatus.ERROR, micActive = false, lastError = "Offline speech model unavailable.") }
            return
        }

        val pcmBuffer = ShortArray(AudioCaptureController.CHUNK_SAMPLES)
        var wakeRecognizer: Recognizer? = null

        try {
            while (voiceLoopJob?.isActive == true && backgroundSessionActive && !paused) {
                val s = settings.current()
                val snap = DeviceInfoHelper.getSnapshot(context)

                // Soft auto-throttle (waits & AUTO-RESUMES when charged / cooled!)
                if (!snap.isCharging && snap.batteryPercent in 1..s.batterySaverThreshold) {
                    audioCapture.stop()
                    _uiState.update { it.copy(micActive = false, status = AssistantStatus.PAUSED, lastError = "Waiting for charge (${snap.batteryPercent}%)…") }
                    delay(15_000L)
                    continue
                }
                if (s.autoPauseOnThermal && snap.thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
                    audioCapture.stop()
                    _uiState.update { it.copy(micActive = false, status = AssistantStatus.PAUSED, lastError = "Cooling down (${snap.thermalLabel})…") }
                    delay(12_000L)
                    continue
                }
                if (_uiState.value.lastError?.startsWith("Waiting") == true || _uiState.value.lastError?.startsWith("Cooling") == true) {
                    _uiState.update { it.copy(lastError = null) }
                }

                if (ttsManager.state.value.isSpeaking) {
                    audioCapture.stop()
                    _uiState.update { it.copy(micActive = false, status = AssistantStatus.SPEAKING) }
                    delay(120L)
                    continue
                }

                if (!_uiState.value.micActive) {
                    val started = audioCapture.start()
                    if (started.isFailure) {
                        _uiState.update { it.copy(status = AssistantStatus.ERROR, micActive = false, lastError = started.exceptionOrNull()?.message) }
                        delay(1500L)
                        continue
                    }
                    _uiState.update { it.copy(micActive = true, status = AssistantStatus.WAKE_LISTENING, liveTranscript = "") }
                }

                if (wakeRecognizer == null) {
                    wakeRecognizer = wakeWordDetector.createRecognizer(s.selectedLanguage, s.customWakePhrases)
                    if (wakeRecognizer == null) {
                        _uiState.update { it.copy(status = AssistantStatus.ERROR, lastError = "Could not create wake recognizer.") }
                        return
                    }
                }

                val read = audioCapture.read(pcmBuffer)
                if (read < 0) {
                    audioCapture.stop()
                    _uiState.update { it.copy(micActive = false, status = AssistantStatus.PAUSED, lastError = "Mic interrupted by another app; retrying…") }
                    delay(1200L)
                    continue
                }
                if (read == 0) { delay(20L); continue }

                val isFinal = wakeRecognizer.acceptWaveForm(pcmBuffer, read)
                val transcript = if (isFinal) speechEngine.extractText(wakeRecognizer.result, "text")
                else speechEngine.extractText(wakeRecognizer.partialResult, "partial")

                // Only trigger wake word on exact non-[unk] matches (prevents garbage false triggers!)
                val cleanWakeText = transcript.replace("[unk]", "").trim()
                val wake = wakeWordDetector.evaluateTranscript(cleanWakeText, s.customWakePhrases)
                if (wake.triggered) {
                    wakeRecognizer.reset()
                    audioCapture.stop()
                    _uiState.update { it.copy(micActive = false, liveTranscript = "") }
                    if (s.wakeChimeEnabled) WakeChimePlayer.playWakeChime()

                    // Respond naturally then capture command with the HIGH-ACCURACY hybrid recognizer!
                    val ack = wakeReplies[random.nextInt(wakeReplies.size)]
                    _uiState.update { it.copy(status = AssistantStatus.SPEAKING, lastAssistantReply = ack) }
                    if (s.speakReplies) ttsManager.speakAndWait(ack, maxWaitMs = 4_000L) else delay(180L)

                    runInteractiveDialogueLoop(fromVoice = true)
                }
            }
        } catch (_: CancellationException) {
        } catch (t: Throwable) {
            Log.e(tag, "Wake loop error: ${t.message}", t)
            _uiState.update { it.copy(status = AssistantStatus.ERROR, lastError = t.message) }
        } finally {
            runCatching { wakeRecognizer?.close() }
            if (!backgroundSessionActive || paused) {
                audioCapture.stop()
                _uiState.update { it.copy(micActive = false) }
            }
        }
    }

    /**
     * Captures a command, replies naturally, and if Continuous Conversation Mode is enabled,
     * automatically listens for the next turn (like talking to a real human!).
     */
    private suspend fun runInteractiveDialogueLoop(fromVoice: Boolean, maxTurns: Int = 6) {
        var turn = 0
        while (turn < maxTurns) {
            val s = settings.current()
            val spoken = captureCommandHybrid(s.selectedLanguage, s.speechEngineMode)
            if (spoken.isBlank()) {
                if (turn == 0) {
                    _uiState.update {
                        it.copy(
                            status = if (backgroundSessionActive && !paused) AssistantStatus.WAKE_LISTENING else AssistantStatus.IDLE,
                            liveTranscript = "",
                            lastAssistantReply = "Didn't catch that — tap the orb or say Hey Jarvis again."
                        )
                    }
                } else {
                    if (s.wakeChimeEnabled) WakeChimePlayer.playSleepChime()
                }
                break
            }

            val endDialogue = processUserInputSuspend(spoken, source = if (fromVoice) "voice" else "text")
            turn++
            if (endDialogue || !s.continuousConversation) break
            // Brief acoustic breath before opening mic for natural follow-up
            delay(180L)
        }
        _uiState.update {
            it.copy(
                status = if (backgroundSessionActive && !paused) AssistantStatus.WAKE_LISTENING else AssistantStatus.IDLE,
                liveTranscript = ""
            )
        }
    }

    fun startPushToTalk() {
        if (_uiState.value.status == AssistantStatus.RECORDING && pttJob?.isActive == true) {
            pttJob?.cancel()
            return
        }
        voiceLoopJob?.cancel()
        pttJob?.cancel()
        ttsManager.stop()

        pttJob = scope.launch {
            if (!audioCapture.hasRecordPermission()) {
                _uiState.update { it.copy(status = AssistantStatus.ERROR, lastError = "Microphone permission required.") }
                return@launch
            }
            if (settings.current().wakeChimeEnabled) WakeChimePlayer.playWakeChime()
            runInteractiveDialogueLoop(fromVoice = true)
            if (backgroundSessionActive && !paused) restartVoiceLoop()
        }
    }

    /**
     * Hybrid Speech Recognition for MAXIMUM accuracy:
     * 1. AUTO / ANDROID_OFFLINE -> tries Android 13+ On-Device SpeechRecognizer (best EN-IN/HI/GU/Hinglish!)
     * 2. Automatically falls back to Vosk DSP full-vocabulary recognizer (NO [unk] grammar!) if unavailable.
     */
    private suspend fun captureCommandHybrid(languageCode: String, mode: SpeechEngineMode): String {
        if (mode != SpeechEngineMode.VOSK_ONLY && androidSttEngine.isAvailable()) {
            _uiState.update { it.copy(status = AssistantStatus.RECORDING, micActive = true, liveTranscript = "", activeSttEngineLabel = "Android On-Device") }
            val outcome = androidSttEngine.listenOnce(
                languageTag = languageCode,
                onPartial = { p -> _uiState.update { it.copy(liveTranscript = p) } },
                onRmsLevel = { lvl -> audioCapture.pushExternalLevel(lvl) }
            )
            _uiState.update { it.copy(micActive = false) }
            if (outcome.succeeded && outcome.text.isNotBlank()) {
                return outcome.text
            }
            if (mode == SpeechEngineMode.ANDROID_OFFLINE && !outcome.fallbackRecommended) {
                return ""
            }
            Log.i(tag, "Falling back to Vosk offline command recognizer (error=${outcome.errorCode})")
        }

        val stt = ensureSttModelLoaded() ?: return ""
        _uiState.update { it.copy(activeSttEngineLabel = "Vosk (${stt.languageCode})") }
        return captureSingleCommandVosk(maxDurationMs = 14_000L, silenceTimeoutMs = 2_000L)
    }

    private suspend fun captureSingleCommandVosk(maxDurationMs: Long, silenceTimeoutMs: Long): String {
        val recognizer = speechEngine.createFullRecognizer() ?: return ""
        val buffer = ShortArray(AudioCaptureController.CHUNK_SAMPLES)
        if (audioCapture.start().isFailure) {
            recognizer.close()
            return ""
        }

        _uiState.update { it.copy(status = AssistantStatus.RECORDING, micActive = true, liveTranscript = "") }
        val startMs = System.currentTimeMillis()
        var lastSpeechMs = startMs
        var heardAnySpeech = false
        val finals = StringBuilder()
        var latestPartial = ""

        try {
            while (System.currentTimeMillis() - startMs < maxDurationMs) {
                val read = audioCapture.read(buffer)
                if (read < 0) break
                if (read == 0) { delay(20L); continue }
                if (audioCapture.isSpeechEnergyPresent(buffer, read, settings.current().wakeWordSensitivity)) {
                    lastSpeechMs = System.currentTimeMillis()
                    heardAnySpeech = true
                }
                if (recognizer.acceptWaveForm(buffer, read)) {
                    val seg = speechEngine.extractText(recognizer.result, "text")
                    if (seg.isNotBlank()) { finals.append(seg).append(' '); latestPartial = "" }
                } else {
                    latestPartial = speechEngine.extractText(recognizer.partialResult, "partial")
                }
                val combined = (finals.toString() + latestPartial).trim()
                if (combined.isNotBlank()) _uiState.update { it.copy(liveTranscript = combined) }
                if (heardAnySpeech && System.currentTimeMillis() - lastSpeechMs > silenceTimeoutMs) break
            }
            val tail = speechEngine.extractText(recognizer.finalResult, "text")
            if (tail.isNotBlank()) finals.append(tail)
        } finally {
            runCatching { recognizer.close() }
            audioCapture.stop()
            _uiState.update { it.copy(micActive = false) }
        }
        return finals.toString().trim().ifBlank { latestPartial.trim() }
    }

    fun handleUserInput(rawText: String, source: String = "text") {
        generationJob?.cancel()
        generationJob = scope.launch {
            processUserInputSuspend(rawText, source)
            _uiState.update {
                it.copy(status = if (backgroundSessionActive && !paused) AssistantStatus.WAKE_LISTENING else AssistantStatus.IDLE)
            }
        }
    }

    /**
     * Returns true if the conversation should gracefully return to Wake Listening (e.g., user said "bye").
     */
    private suspend fun processUserInputSuspend(rawText: String, source: String): Boolean {
        val text = rawText.trim()
        if (text.isEmpty()) return true

        val s = settings.current()
        val convId = _uiState.value.activeConversationId.takeIf { it > 0L }
            ?: repository.getOrCreateActiveConversation().also { c -> _uiState.update { it.copy(activeConversationId = c.id) } }.id

        val customList = s.customWakePhrases.split(",").map { it.trim() }.filter { it.length >= 3 }
        val cleanUserText = CommandRouter.parseWakePhrase(text, customList).let {
            if (it.detected && it.trailingCommand.isNotBlank()) it.trailingCommand else text
        }
        repository.addMessage(convId, role = "user", content = cleanUserText, source = source)
        _uiState.update { it.copy(status = AssistantStatus.PROCESSING, liveTranscript = "", streamingReply = "", lastError = null, lastRagSources = emptyList()) }

        // 1. Check validated allowlisted phone commands (including chained multi-actions!)
        val routineTriggers = repository.getEnabledRoutines().map { it.triggerPhrase }
        val actions = CommandRouter.routeAll(cleanUserText, customWakePhrases = customList, routineTriggers = routineTriggers)
        if (actions.isNotEmpty()) {
            val spokenParts = mutableListOf<String>()
            val displayParts = mutableListOf<String>()
            var triggerDoc = false
            for (act in actions) {
                when (val result = actionExecutor.execute(act, userConfirmed = false)) {
                    is ActionExecutionResult.NeedsConfirmation -> {
                        val msg = "Confirmation needed: ${result.confirmation.summary}"
                        repository.addMessage(convId, role = "assistant", content = msg, source = "action")
                        _uiState.update { it.copy(pendingConfirmation = result.confirmation, lastAssistantReply = msg, status = AssistantStatus.IDLE) }
                        speakIfEnabled("Please confirm on screen first.")
                        return true // Pause auto-listen while user confirms on screen
                    }
                    is ActionExecutionResult.Executed -> {
                        spokenParts.add(result.spokenReply)
                        displayParts.add(result.displayText)
                        if (result.triggerDocPicker) triggerDoc = true
                    }
                    is ActionExecutionResult.Failed -> {
                        spokenParts.add(result.message)
                        displayParts.add(result.message)
                    }
                }
            }
            val combinedDisplay = displayParts.joinToString("\n\n")
            val combinedSpoken = spokenParts.joinToString(" ")
            repository.addMessage(convId, role = "assistant", content = combinedDisplay, source = "action")
            _uiState.update { it.copy(lastAssistantReply = combinedDisplay, shouldOpenDocPicker = triggerDoc) }
            speakIfEnabled(combinedSpoken)
            return triggerDoc
        }

        // 2. Warm human-like conversational brain (instant, zero latency, great before & alongside LLM!)
        val humanReply = ConversationalBrain.replyIfConversational(cleanUserText, s.userName.ifBlank { null })
        if (humanReply != null && !llmEngine.state.value.isReady) {
            repository.addMessage(convId, role = "assistant", content = humanReply.text, source = "chat")
            _uiState.update { it.copy(lastAssistantReply = humanReply.text) }
            speakIfEnabled(humanReply.text)
            return humanReply.endConversation
        }
        // Always handle farewell instantly even with LLM loaded
        if (humanReply?.endConversation == true) {
            repository.addMessage(convId, role = "assistant", content = humanReply.text, source = "chat")
            _uiState.update { it.copy(lastAssistantReply = humanReply.text) }
            speakIfEnabled(humanReply.text)
            return true
        }

        // 3. Offline RAG lookup
        val ragMatches = if (s.ragAutoContext) {
            OfflineRagEngine.retrieveTopK(cleanUserText, repository.getAllChunks(), topK = 3, minScore = 0.16)
        } else emptyList()
        val ragLabels = ragMatches.map { "${it.documentTitle} (#${it.chunkIndex})" }
        if (ragLabels.isNotEmpty()) _uiState.update { it.copy(lastRagSources = ragLabels) }

        // 4. LiteRT-LM local LLM inference
        if (!llmEngine.state.value.isReady) {
            val savedModel = s.activeLlmModelId?.let { repository.getModel(it) }
                ?: repository.getModelsByType("LLM").firstOrNull { it.validated }
            if (savedModel != null) {
                _uiState.update { it.copy(lastAssistantReply = "Waking up ${savedModel.displayName} locally…") }
                llmEngine.loadModel(savedModel, s.llmBackend)
            }
        }

        if (!llmEngine.state.value.isReady) {
            val reply = if (ragMatches.isNotEmpty()) {
                "Maine aapke local documents mein ye dhoondha:\n\n" +
                    ragMatches.joinToString("\n\n") { "📄 ${it.documentTitle} (#${it.chunkIndex}):\n${it.content}" }
            } else {
                "Main abhi bina AI brain file ke chal raha hoon, par saare phone commands aur humari basic baat-cheet ready hai! " +
                    "Agar full human-like AI chat chahiye to Models tab mein Gemma 3 1B INT4 (.litertlm) import kar lo."
            }
            repository.addMessage(convId, role = "assistant", content = reply, source = if (ragMatches.isNotEmpty()) "rag" else "chat")
            _uiState.update { it.copy(lastAssistantReply = reply) }
            speakIfEnabled(if (ragMatches.isNotEmpty()) "Found relevant info in ${ragMatches.first().documentTitle}." else "Full AI chat ke liye Models tab mein Gemma 3 import kar lijiye.")
            return false
        }

        val config = buildGenerationConfig(s)
        val prompt = buildContextualPrompt(convId, cleanUserText, s.rememberContext, s.userName, OfflineRagEngine.formatCitedContext(ragMatches))
        val startNs = System.nanoTime()
        val acc = StringBuilder()

        return try {
            llmEngine.generateStream(prompt, config).collect { token ->
                acc.append(token)
                _uiState.update { it.copy(streamingReply = acc.toString()) }
            }
            val finalReply = acc.toString().trim().ifEmpty { "Hmm, could you say that once more?" }
            val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
            val display = if (ragLabels.isNotEmpty()) "$finalReply\n\nSources: ${ragLabels.joinToString(", ")}" else finalReply
            repository.addMessage(convId, role = "assistant", content = display, source = if (ragMatches.isNotEmpty()) "rag" else "llm", latencyMs = latencyMs)

            val snap = DeviceInfoHelper.getSnapshot(context)
            repository.recordBenchmark(
                BenchmarkEntryEntity(
                    modelName = llmEngine.state.value.loadedModel?.displayName ?: "LiteRT-LM",
                    backend = llmEngine.state.value.activeBackend,
                    tokensPerSec = llmEngine.state.value.lastTokensPerSec ?: 0.0,
                    latencyMs = latencyMs,
                    ramFreeMb = snap.availableRamMb,
                    thermalStatus = snap.thermalStatus
                )
            )
            if (s.autoSummarizeHistory) updateConversationSummary(convId)
            _uiState.update { it.copy(streamingReply = "", lastAssistantReply = display) }
            speakIfEnabled(finalReply)
            false
        } catch (_: CancellationException) {
            _uiState.update { it.copy(streamingReply = "") }
            true
        } catch (t: Throwable) {
            val err = "Local AI error: ${t.message ?: "Generation failed."}"
            repository.addMessage(convId, role = "assistant", content = err, source = "system")
            _uiState.update { it.copy(streamingReply = "", lastAssistantReply = err, lastError = err, status = AssistantStatus.ERROR) }
            true
        }
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }
        scope.launch {
            val convId = _uiState.value.activeConversationId
            when (val res = actionExecutor.execute(pending.action, userConfirmed = true)) {
                is ActionExecutionResult.Executed -> {
                    if (convId > 0L) repository.addMessage(convId, role = "assistant", content = res.displayText, source = "action")
                    _uiState.update { it.copy(lastAssistantReply = res.displayText) }
                    speakAndReturn(res.spokenReply)
                }
                is ActionExecutionResult.Failed -> {
                    if (convId > 0L) repository.addMessage(convId, role = "assistant", content = res.message, source = "action")
                    _uiState.update { it.copy(lastAssistantReply = res.message, lastError = res.message, status = AssistantStatus.ERROR) }
                }
                else -> Unit
            }
        }
    }

    fun cancelPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null, lastAssistantReply = "Cancelled: ${pending.action.actionLabel}.") }
    }

    fun summarizeDocument(doc: ImportedDocument) {
        scope.launch {
            val convId = _uiState.value.activeConversationId.takeIf { it > 0L } ?: repository.getOrCreateActiveConversation().id
            repository.addMessage(convId, role = "user", content = "Summarize document: ${doc.name}", source = "local")
            _uiState.update { it.copy(status = AssistantStatus.PROCESSING, streamingReply = "") }
            val extractive = TextSummarizer.summarize(doc.content, maxSentences = 5)
            val s = settings.current()
            if (llmEngine.state.value.isReady) {
                val prompt = "Summarize \"${doc.name}\" clearly in short bullet points:\n\n${doc.content.take(4500)}\n\nKEY POINTS:\n$extractive"
                val acc = StringBuilder()
                try {
                    llmEngine.generateStream(prompt, buildGenerationConfig(s)).collect { chunk ->
                        acc.append(chunk); _uiState.update { it.copy(streamingReply = acc.toString()) }
                    }
                    val result = "Summary of ${doc.name}:\n\n${acc.toString().trim().ifEmpty { extractive }}"
                    repository.addMessage(convId, role = "assistant", content = result, source = "llm")
                    _uiState.update { it.copy(streamingReply = "", lastAssistantReply = result) }
                    speakAndReturn("Summary of ${doc.name} is ready!")
                } catch (_: Throwable) {
                    val fb = "Offline summary of ${doc.name}:\n\n$extractive"
                    repository.addMessage(convId, role = "assistant", content = fb, source = "summarizer")
                    _uiState.update { it.copy(streamingReply = "", lastAssistantReply = fb) }
                    speakAndReturn("Offline summary of ${doc.name} is ready.")
                }
            } else {
                val fb = "Offline summary of ${doc.name}:\n\n$extractive"
                repository.addMessage(convId, role = "assistant", content = fb, source = "summarizer")
                _uiState.update { it.copy(lastAssistantReply = fb) }
                speakAndReturn("Summary of ${doc.name} is ready.")
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        scope.launch { llmEngine.cancelGeneration() }
        ttsManager.stop()
        _uiState.update { it.copy(streamingReply = "", status = if (backgroundSessionActive && !paused) AssistantStatus.WAKE_LISTENING else AssistantStatus.IDLE) }
    }

    fun runSpeakerTest() {
        scope.launch {
            _uiState.update { it.copy(speakerTestStatus = "Testing voice…") }
            val ok = ttsManager.speakAndWait("Hey! I'm JARVIS, and my voice is working loud and clear.")
            _uiState.update {
                it.copy(speakerTestStatus = if (ok) "Speaker OK (${ttsManager.state.value.activeVoiceName})" else "TTS unavailable. Install offline voices in Android Settings.")
            }
        }
    }

    fun runMicrophoneTest() {
        micTestJob?.cancel()
        micTestJob = scope.launch {
            if (!audioCapture.hasRecordPermission()) {
                _uiState.update { it.copy(micTest = MicTestResult(statusMessage = "Microphone permission denied.")) }
                return@launch
            }
            val wasListening = backgroundSessionActive && !paused
            if (wasListening) pauseListening()

            val s = settings.current()
            if (s.speechEngineMode != SpeechEngineMode.VOSK_ONLY && androidSttEngine.isAvailable()) {
                _uiState.update { it.copy(micTest = MicTestResult(running = true, statusMessage = "Speak now (Android On-Device STT)…")) }
                val res = androidSttEngine.listenOnce(
                    languageTag = s.selectedLanguage,
                    onPartial = { p -> _uiState.update { it.copy(micTest = it.micTest.copy(recognizedSample = p)) } },
                    onRmsLevel = { lvl -> audioCapture.pushExternalLevel(lvl) }
                )
                if (res.succeeded) {
                    _uiState.update { it.copy(micTest = MicTestResult(running = false, peakLevel = 0.8f, recognizedSample = res.text, statusMessage = "Heard perfectly via Android On-Device STT!")) }
                    if (wasListening) resumeListening()
                    return@launch
                }
            }

            if (audioCapture.start().isFailure) {
                _uiState.update { it.copy(micTest = MicTestResult(statusMessage = "Mic unavailable.")) }
                return@launch
            }
            _uiState.update { it.copy(micTest = MicTestResult(running = true, statusMessage = "Speak now for 3 seconds (Vosk)…")) }
            val recognizer = if (speechEngine.state.value.isReady) speechEngine.createFullRecognizer() else null
            val buffer = ShortArray(AudioCaptureController.CHUNK_SAMPLES)
            var peak = 0f; var sum = 0f; var count = 0; var partial = ""
            val start = System.currentTimeMillis()
            try {
                while (System.currentTimeMillis() - start < 3_000L) {
                    val read = audioCapture.read(buffer)
                    if (read > 0) {
                        val lvl = audioCapture.level.value
                        if (lvl > peak) peak = lvl
                        sum += lvl; count++
                        recognizer?.let { rec ->
                            if (rec.acceptWaveForm(buffer, read)) {
                                val t = speechEngine.extractText(rec.result, "text")
                                if (t.isNotBlank()) partial = "$partial $t".trim()
                            } else {
                                val p = speechEngine.extractText(rec.partialResult, "partial")
                                if (p.isNotBlank()) partial = p
                            }
                        }
                    }
                    delay(20L)
                }
                recognizer?.let { rec ->
                    val tail = speechEngine.extractText(rec.finalResult, "text")
                    if (tail.isNotBlank()) partial = "$partial $tail".trim()
                }
            } finally {
                runCatching { recognizer?.close() }
                audioCapture.stop()
            }
            val avg = if (count > 0) sum / count else 0f
            _uiState.update {
                it.copy(micTest = MicTestResult(false, peak, avg, partial, if (peak < 0.08f) "Very quiet mic (${(peak * 100).toInt()}%)." else "Mic OK! Peak ${(peak * 100).toInt()}%, avg ${(avg * 100).toInt()}%."))
            }
            if (wasListening) resumeListening()
        }
    }

    fun speakText(text: String) { scope.launch { ttsManager.speakAndWait(text) } }

    private suspend fun speakAndReturn(text: String) {
        speakIfEnabled(text)
        _uiState.update { it.copy(status = if (backgroundSessionActive && !paused) AssistantStatus.WAKE_LISTENING else AssistantStatus.IDLE) }
    }

    private suspend fun speakIfEnabled(text: String) {
        if (!settings.current().speakReplies) return
        if (_uiState.value.micActive) {
            audioCapture.stop()
            _uiState.update { it.copy(micActive = false) }
        }
        _uiState.update { it.copy(status = AssistantStatus.SPEAKING) }
        ttsManager.speakAndWait(text)
    }

    private suspend fun buildContextualPrompt(conversationId: Long, userMessage: String, includeMemory: Boolean, userName: String, ragContext: String): String {
        val sb = StringBuilder()
        if (userName.isNotBlank()) sb.append("[User's name is ").append(userName.trim()).append(".]\n")
        if (includeMemory) {
            val memories = repository.getApprovedMemories()
            if (memories.isNotEmpty()) {
                sb.append("[Things you remember about the user:\n")
                memories.take(10).forEach { sb.append("- ").append(it.value).append('\n') }
                sb.append("]\n")
            }
            val conv = repository.getConversation(conversationId)
            if (!conv?.summary.isNullOrBlank() && conv!!.summary.length > 20) {
                sb.append("[Earlier chat summary: ").append(conv.summary.take(400)).append("]\n")
            }
        }
        if (ragContext.isNotBlank()) {
            sb.append("[Local document passages — cite source names:\n").append(ragContext.take(2400)).append("\n]\n")
        }
        sb.append(userMessage)
        return sb.toString()
    }

    private suspend fun updateConversationSummary(conversationId: Long) {
        val recent = repository.getRecentMessages(conversationId, 12)
        if (recent.size >= 6) {
            repository.updateConversationSummary(conversationId, TextSummarizer.summarize(recent.joinToString("\n") { "${it.role}: ${it.content}" }, 3))
        }
    }

    private fun buildGenerationConfig(s: com.meetpatel.jarvis.data.prefs.JarvisSettings) = GenerationConfig(
        systemPrompt = s.systemPrompt,
        maxTokens = s.maxTokens,
        temperature = s.temperature,
        topK = s.topK,
        topP = s.topP
    )

    fun handleLowMemory() {
        scope.launch {
            llmEngine.unloadModel()
            _uiState.update { it.copy(lastError = "RAM critically low; unloaded LLM to keep JARVIS stable.") }
        }
    }
}
