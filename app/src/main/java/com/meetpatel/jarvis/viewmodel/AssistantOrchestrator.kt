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
import com.meetpatel.jarvis.core.Constants
import com.meetpatel.jarvis.core.DeviceInfoHelper
import com.meetpatel.jarvis.core.ImportedDocument
import com.meetpatel.jarvis.core.OfflineRagEngine
import com.meetpatel.jarvis.core.TextSummarizer
import com.meetpatel.jarvis.data.db.BenchmarkEntryEntity
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.prefs.SettingsRepository
import com.meetpatel.jarvis.data.repository.JarvisRepository
import com.meetpatel.jarvis.voice.AudioCaptureController
import com.meetpatel.jarvis.voice.TtsManager
import com.meetpatel.jarvis.voice.VoskSpeechEngine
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

enum class AssistantStatus(val label: String) {
    IDLE("IDLE"),
    WAKE_LISTENING("WAKE LISTENING"),
    RECORDING("LISTENING"),
    PROCESSING("PROCESSING"),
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
    val lastAssistantReply: String = "Standing by, sir. English voice recognition is built in and 100% offline.",
    val streamingReply: String = "",
    val lastError: String? = null,
    val pendingConfirmation: PendingConfirmation? = null,
    val shouldOpenDocPicker: Boolean = false,
    val sessionRemainingLabel: String = "",
    val micTest: MicTestResult = MicTestResult(),
    val speakerTestStatus: String = "",
    val lastRagSources: List<String> = emptyList(),
    val bundledModelExtracting: Boolean = false
)

class AssistantOrchestrator(
    private val context: Context,
    val repository: JarvisRepository,
    val settings: SettingsRepository,
    val llmEngine: LlmEngine,
    val modelManager: ModelManager,
    val modelAssetInstaller: ModelAssetInstaller,
    val speechEngine: VoskSpeechEngine,
    val wakeWordDetector: WakeWordDetector,
    val audioCapture: AudioCaptureController,
    val ttsManager: TtsManager,
    val actionExecutor: ActionExecutor
) {
    private val tag = "AssistantOrchestrator"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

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

    init {
        scope.launch {
            repository.seedDefaultRoutinesIfEmpty()
            val conv = repository.getOrCreateActiveConversation()
            _uiState.update { it.copy(activeConversationId = conv.id) }

            // Auto-extract bundled Vosk EN-US + Hindi models on first launch!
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

            // Initialize offline TTS lazily in background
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
            it.copy(activeConversationId = id, streamingReply = "", lastRagSources = emptyList(), lastAssistantReply = "New session started, sir.")
        }
        return id
    }

    fun consumeDocPickerRequest() { _uiState.update { it.copy(shouldOpenDocPicker = false) } }

    fun clearError() {
        _uiState.update {
            it.copy(lastError = null, status = if (it.status == AssistantStatus.ERROR) AssistantStatus.IDLE else it.status)
        }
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

    /**
     * Barge-in: immediately stops JARVIS speaking or generating and opens the mic for the next command.
     */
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
                _uiState.update { it.copy(sessionRemainingLabel = "Unlimited") }
                return@launch
            }
            val endTime = System.currentTimeMillis() + timeoutMin * 60_000L
            while (isActive && backgroundSessionActive) {
                val leftMs = endTime - System.currentTimeMillis()
                if (leftMs <= 0) {
                    _uiState.update { it.copy(lastAssistantReply = "Voice session timed out to save battery, sir.") }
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
            _uiState.update { it.copy(status = AssistantStatus.ERROR, micActive = false, lastError = "No offline Vosk model available.") }
            return
        }

        val pcmBuffer = ShortArray(AudioCaptureController.CHUNK_SAMPLES)
        var wakeRecognizer: Recognizer? = null

        try {
            while (voiceLoopJob?.isActive == true && backgroundSessionActive && !paused) {
                val s = settings.current()
                val snap = DeviceInfoHelper.getSnapshot(context)
                if (!snap.isCharging && snap.batteryPercent in 1..s.batterySaverThreshold) {
                    pauseWithMessage("Auto-paused wake word at ${snap.batteryPercent}% battery.")
                    return
                }
                if (s.autoPauseOnThermal && snap.thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
                    pauseWithMessage("Auto-paused listening due to device heat (${snap.thermalLabel}).")
                    return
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
                        _uiState.update { it.copy(status = AssistantStatus.ERROR, lastError = "Failed to initialize wake recognizer.") }
                        return
                    }
                }

                val read = audioCapture.read(pcmBuffer)
                if (read < 0) {
                    audioCapture.stop()
                    _uiState.update { it.copy(micActive = false, status = AssistantStatus.PAUSED, lastError = "Microphone interrupted by another app.") }
                    delay(1000L)
                    continue
                }
                if (read == 0) { delay(20L); continue }

                val isFinal = wakeRecognizer.acceptWaveForm(pcmBuffer, read)
                val transcript = if (isFinal) speechEngine.extractText(wakeRecognizer.result, "text")
                else speechEngine.extractText(wakeRecognizer.partialResult, "partial")

                if (transcript.isNotBlank() && s.showLiveTranscript) {
                    _uiState.update { it.copy(liveTranscript = transcript) }
                }

                val wake = wakeWordDetector.evaluateTranscript(transcript, s.customWakePhrases)
                if (wake.triggered) {
                    wakeRecognizer.reset()
                    audioCapture.stop()
                    _uiState.update { it.copy(micActive = false, liveTranscript = "") }

                    if (wake.trailingCommand.isNotBlank() && wake.trailingCommand.split(" ").size >= 2) {
                        handleUserInput(wake.trailingCommand, source = "voice")
                    } else {
                        _uiState.update { it.copy(status = AssistantStatus.SPEAKING, lastAssistantReply = "Yes, sir.") }
                        if (s.speakReplies) ttsManager.speakAndWait("Yes, sir.") else delay(250L)
                        val command = captureSingleCommand(maxDurationMs = 9_000L, silenceTimeoutMs = 2_200L)
                        if (command.isNotBlank()) handleUserInput(command, source = "voice")
                        else _uiState.update { it.copy(status = AssistantStatus.WAKE_LISTENING, liveTranscript = "", lastAssistantReply = "No command heard, sir.") }
                    }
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

    private fun pauseWithMessage(message: String) {
        paused = true
        audioCapture.stop()
        _uiState.update { it.copy(micActive = false, status = AssistantStatus.PAUSED, lastError = message, lastAssistantReply = message) }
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
                _uiState.update { it.copy(status = AssistantStatus.ERROR, lastError = "Microphone permission is required.") }
                return@launch
            }
            val stt = ensureSttModelLoaded()
            if (stt == null) {
                _uiState.update { it.copy(status = AssistantStatus.ERROR, lastError = "No offline speech model available.") }
                return@launch
            }
            val spoken = captureSingleCommand(maxDurationMs = 15_000L, silenceTimeoutMs = 2_400L)
            if (spoken.isNotBlank()) handleUserInput(spoken, source = "voice")
            else _uiState.update {
                it.copy(
                    status = if (backgroundSessionActive && !paused) AssistantStatus.WAKE_LISTENING else AssistantStatus.IDLE,
                    liveTranscript = "",
                    lastAssistantReply = "Didn't catch anything, sir. Tap the orb to speak."
                )
            }
            if (backgroundSessionActive && !paused) restartVoiceLoop()
        }
    }

    private suspend fun captureSingleCommand(maxDurationMs: Long, silenceTimeoutMs: Long): String {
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
        val text = rawText.trim()
        if (text.isEmpty()) return

        generationJob?.cancel()
        generationJob = scope.launch {
            val s = settings.current()
            val convId = _uiState.value.activeConversationId.takeIf { it > 0L }
                ?: repository.getOrCreateActiveConversation().also { c -> _uiState.update { it.copy(activeConversationId = c.id) } }.id

            val customList = s.customWakePhrases.split(",").map { it.trim() }.filter { it.length >= 3 }
            val cleanUserText = CommandRouter.parseWakePhrase(text, customList).let {
                if (it.detected && it.trailingCommand.isNotBlank()) it.trailingCommand else text
            }
            repository.addMessage(convId, role = "user", content = cleanUserText, source = source)
            _uiState.update { it.copy(status = AssistantStatus.PROCESSING, liveTranscript = "", streamingReply = "", lastError = null, lastRagSources = emptyList()) }

            // 1. Check validated allowlisted commands & routines
            val routineTriggers = repository.getEnabledRoutines().map { it.triggerPhrase }
            val matchedAction = CommandRouter.route(cleanUserText, customWakePhrases = customList, routineTriggers = routineTriggers)
            if (matchedAction != null) {
                when (val result = actionExecutor.execute(matchedAction, userConfirmed = false)) {
                    is ActionExecutionResult.NeedsConfirmation -> {
                        val msg = "Confirmation required: ${result.confirmation.summary}"
                        repository.addMessage(convId, role = "assistant", content = msg, source = "action")
                        _uiState.update { it.copy(pendingConfirmation = result.confirmation, lastAssistantReply = msg, status = AssistantStatus.IDLE) }
                        speakIfEnabled("Please confirm on screen, sir.")
                        return@launch
                    }
                    is ActionExecutionResult.Executed -> {
                        repository.addMessage(convId, role = "assistant", content = result.displayText, source = "action")
                        _uiState.update { it.copy(lastAssistantReply = result.displayText, shouldOpenDocPicker = result.triggerDocPicker) }
                        speakAndReturn(result.spokenReply)
                        return@launch
                    }
                    is ActionExecutionResult.Failed -> {
                        repository.addMessage(convId, role = "assistant", content = result.message, source = "action")
                        _uiState.update { it.copy(lastAssistantReply = result.message, lastError = result.message) }
                        speakAndReturn(result.message)
                        return@launch
                    }
                }
            }

            // 2. Offline RAG lookup from indexed PDFs/Notes/OCR documents
            val ragMatches = if (s.ragAutoContext) {
                val allChunks = repository.getAllChunks()
                OfflineRagEngine.retrieveTopK(cleanUserText, allChunks, topK = 3, minScore = 0.16)
            } else emptyList()
            val ragLabels = ragMatches.map { "${it.documentTitle} (#${it.chunkIndex})" }
            if (ragLabels.isNotEmpty()) {
                _uiState.update { it.copy(lastRagSources = ragLabels) }
            }

            // 3. Offline LiteRT-LM inference (or cited RAG fallback!)
            if (!llmEngine.state.value.isReady) {
                val savedModel = s.activeLlmModelId?.let { repository.getModel(it) }
                    ?: repository.getModelsByType("LLM").firstOrNull { it.validated }
                if (savedModel != null) {
                    _uiState.update { it.copy(lastAssistantReply = "Loading ${savedModel.displayName} locally…") }
                    llmEngine.loadModel(savedModel, s.llmBackend)
                }
            }

            if (!llmEngine.state.value.isReady) {
                val reply = if (ragMatches.isNotEmpty()) {
                    "Found in your indexed local documents:\n\n" +
                        ragMatches.joinToString("\n\n") { "📄 ${it.documentTitle} (Chunk #${it.chunkIndex}):\n${it.content}" } +
                        "\n\n(Import Gemma 3 1B in Models for AI-synthesized answers.)"
                } else {
                    "No offline LLM is loaded yet. Built-in English voice & all quick commands work now! " +
                        "Try: \"Daily briefing\", \"Spent 120 on coffee\", \"Battery\", \"Flashlight on\", or \"Calculate 15% of 450\". " +
                        "For open-ended AI chat, import Gemma 3 1B INT4 (.litertlm) in Models."
                }
                val src = if (ragMatches.isNotEmpty()) "rag" else "system"
                repository.addMessage(convId, role = "assistant", content = reply, source = src)
                _uiState.update { it.copy(lastAssistantReply = reply) }
                speakAndReturn(if (ragMatches.isNotEmpty()) "I found relevant passages in ${ragMatches.first().documentTitle}." else "No offline AI model is loaded yet. All quick commands are ready.")
                return@launch
            }

            val config = buildGenerationConfig(s)
            val ragContext = OfflineRagEngine.formatCitedContext(ragMatches)
            val prompt = buildContextualPrompt(convId, cleanUserText, s.rememberContext, ragContext)
            val startNs = System.nanoTime()
            val accumulated = StringBuilder()

            try {
                llmEngine.generateStream(prompt, config).collect { token ->
                    accumulated.append(token)
                    _uiState.update { it.copy(streamingReply = accumulated.toString()) }
                }
                val finalReply = accumulated.toString().trim().ifEmpty { "I couldn't generate a response, sir." }
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                val src = if (ragMatches.isNotEmpty()) "rag" else "llm"
                val displayWithCites = if (ragLabels.isNotEmpty()) "$finalReply\n\nSources: ${ragLabels.joinToString(", ")}" else finalReply
                repository.addMessage(convId, role = "assistant", content = displayWithCites, source = src, latencyMs = latencyMs)

                // Record real benchmark entry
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
                _uiState.update { it.copy(streamingReply = "", lastAssistantReply = displayWithCites) }
                speakAndReturn(finalReply)
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(streamingReply = "", status = if (backgroundSessionActive && !paused) AssistantStatus.WAKE_LISTENING else AssistantStatus.IDLE)
                }
            } catch (t: Throwable) {
                val err = "Local AI error: ${t.message ?: "Generation failed."}"
                repository.addMessage(convId, role = "assistant", content = err, source = "system")
                _uiState.update { it.copy(streamingReply = "", lastAssistantReply = err, lastError = err, status = AssistantStatus.ERROR) }
            }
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
            repository.addMessage(convId, role = "user", content = "Summarize document: ${doc.name} (${doc.totalCharsRead} chars)", source = "local")
            _uiState.update { it.copy(status = AssistantStatus.PROCESSING, streamingReply = "") }

            val extractive = TextSummarizer.summarize(doc.content, maxSentences = 5)
            val s = settings.current()
            if (llmEngine.state.value.isReady) {
                val prompt = "Provide a concise bullet-point summary of \"${doc.name}\".\n\nEXCERPTS:\n${doc.content.take(4500)}\n\nKEY POINTS:\n$extractive"
                val acc = StringBuilder()
                try {
                    llmEngine.generateStream(prompt, buildGenerationConfig(s)).collect { chunk ->
                        acc.append(chunk)
                        _uiState.update { it.copy(streamingReply = acc.toString()) }
                    }
                    val result = "Summary of ${doc.name}:\n\n${acc.toString().trim().ifEmpty { extractive }}"
                    repository.addMessage(convId, role = "assistant", content = result, source = "llm")
                    _uiState.update { it.copy(streamingReply = "", lastAssistantReply = result) }
                    speakAndReturn("Summary of ${doc.name} is ready, sir.")
                } catch (_: Throwable) {
                    val fallback = "Offline summary of ${doc.name}:\n\n$extractive"
                    repository.addMessage(convId, role = "assistant", content = fallback, source = "summarizer")
                    _uiState.update { it.copy(streamingReply = "", lastAssistantReply = fallback) }
                    speakAndReturn("Here is an offline summary of ${doc.name}.")
                }
            } else {
                val fallback = "Offline extractive summary of ${doc.name}:\n\n$extractive\n\n(Load Gemma 3 1B for AI-rewritten summaries.)"
                repository.addMessage(convId, role = "assistant", content = fallback, source = "summarizer")
                _uiState.update { it.copy(lastAssistantReply = fallback) }
                speakAndReturn("Offline summary of ${doc.name} is ready.")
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
            _uiState.update { it.copy(speakerTestStatus = "Testing offline speaker…") }
            val ok = ttsManager.speakAndWait("JARVIS offline voice check complete. All audio systems are nominal, sir.")
            _uiState.update {
                it.copy(speakerTestStatus = if (ok) "Speaker test passed (${ttsManager.state.value.activeVoiceName})" else "TTS unavailable. Install offline voices in Android Settings.")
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
            if (audioCapture.start().isFailure) {
                _uiState.update { it.copy(micTest = MicTestResult(statusMessage = "Mic unavailable.")) }
                return@launch
            }
            _uiState.update { it.copy(micTest = MicTestResult(running = true, statusMessage = "Speak now for 3 seconds…")) }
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
                it.copy(
                    micTest = MicTestResult(
                        running = false,
                        peakLevel = peak,
                        averageLevel = avg,
                        recognizedSample = partial,
                        statusMessage = if (peak < 0.08f) "Very quiet mic (${(peak * 100).toInt()}%)." else "Mic OK! Peak ${(peak * 100).toInt()}%, avg ${(avg * 100).toInt()}%."
                    )
                )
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

    private suspend fun buildContextualPrompt(conversationId: Long, userMessage: String, includeMemory: Boolean, ragContext: String): String {
        val sb = StringBuilder()
        if (includeMemory) {
            val memories = repository.getApprovedMemories()
            if (memories.isNotEmpty()) {
                sb.append("[User-approved local facts:\n")
                memories.take(10).forEach { sb.append("- ").append(it.value).append('\n') }
                sb.append("]\n")
            }
            val conv = repository.getConversation(conversationId)
            if (!conv?.summary.isNullOrBlank() && conv!!.summary.length > 20) {
                sb.append("[Earlier summary: ").append(conv.summary.take(400)).append("]\n")
            }
        }
        if (ragContext.isNotBlank()) {
            sb.append("[Relevant passages from user's local documents — cite source names when answering:\n")
            sb.append(ragContext.take(2400)).append("\n]\n")
        }
        sb.append(userMessage)
        return sb.toString()
    }

    private suspend fun updateConversationSummary(conversationId: Long) {
        val recent = repository.getRecentMessages(conversationId, 12)
        if (recent.size >= 6) {
            val summary = TextSummarizer.summarize(recent.joinToString("\n") { "${it.role}: ${it.content}" }, maxSentences = 3)
            repository.updateConversationSummary(conversationId, summary)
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
