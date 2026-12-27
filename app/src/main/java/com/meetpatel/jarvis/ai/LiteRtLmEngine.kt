package com.meetpatel.jarvis.ai

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.meetpatel.jarvis.core.DeviceInfoHelper
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.prefs.LlmBackendPref
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * Real on-device LiteRT-LM engine (com.google.ai.edge.litertlm:litertlm-android:0.11.0).
 *
 * Follows Google AI Edge lifecycle mandates:
 * - Single dedicated background thread owns Engine and Conversation.
 * - initialize() never runs on the main thread.
 * - Engine is stored ONLY after initialize() returns successfully.
 * - Conversation is closed before Engine, each exactly once.
 * - GPU backend automatically falls back to CPU if OpenCL is unsupported on device drivers.
 */
@OptIn(com.google.ai.edge.litertlm.ExperimentalApi::class)
class LiteRtLmEngine(private val context: Context) : LlmEngine {

    private val tag = "LiteRtLmEngine"
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "jarvis-litertlm-worker").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var currentSystemPrompt: String? = null
    private var activeGeneratingFlag = false

    private val _state = MutableStateFlow(LlmEngineState())
    override val state: StateFlow<LlmEngineState> = _state.asStateFlow()

    override suspend fun loadModel(
        model: ModelRecordEntity,
        preferredBackend: LlmBackendPref
    ): Result<Unit> = withContext(dispatcher) {
        mutex.withLock {
            val file = File(model.filePath)
            if (!file.exists() || !file.canRead() || file.length() < 1024L) {
                val msg = "Model file is missing or unreadable: ${model.displayName}"
                _state.value = LlmEngineState(error = msg)
                return@withLock Result.failure(IllegalStateException(msg))
            }

            // Skip reload if exact same model is already ready
            if (_state.value.isReady &&
                _state.value.loadedModel?.id == model.id &&
                _state.value.activeBackend == preferredBackend.name
            ) {
                return@withLock Result.success(Unit)
            }

            releaseLocked()
            _state.value = LlmEngineState(isLoading = true, loadedModel = model)

            val startNs = System.nanoTime()
            val cacheDir = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }.absolutePath
            val memSnap = DeviceInfoHelper.getSnapshot(context)
            if (memSnap.availableRamMb in 1..600) {
                val warn = "Low available RAM (${memSnap.availableRamMb} MB). Close other apps before loading ${model.displayName}."
                _state.value = LlmEngineState(error = warn)
                return@withLock Result.failure(OutOfMemoryError(warn))
            }

            val attempts = when (preferredBackend) {
                LlmBackendPref.GPU -> listOf(
                    "GPU" to Backend.GPU(),
                    "CPU" to Backend.CPU(numOfThreads = DeviceInfoHelper.recommendedCpuThreads())
                )
                LlmBackendPref.CPU -> listOf(
                    "CPU" to Backend.CPU(numOfThreads = DeviceInfoHelper.recommendedCpuThreads())
                )
            }

            var lastError: Throwable? = null
            for ((backendLabel, backendObj) in attempts) {
                var candidate: Engine? = null
                try {
                    Log.i(tag, "Initializing LiteRT-LM (${model.displayName}) on $backendLabel backend")
                    val config = EngineConfig(
                        modelPath = file.absolutePath,
                        backend = backendObj,
                        maxNumTokens = 2048,
                        cacheDir = cacheDir
                    )
                    candidate = Engine(config)
                    candidate.initialize() // Blocking native load on dedicated executor
                    engine = candidate // Store ONLY after initialize() succeeded!

                    val loadMs = (System.nanoTime() - startNs) / 1_000_000L
                    _state.value = LlmEngineState(
                        isReady = true,
                        isLoading = false,
                        loadedModel = model,
                        activeBackend = backendLabel,
                        loadTimeMs = loadMs,
                        error = if (preferredBackend == LlmBackendPref.GPU && backendLabel == "CPU") {
                            "GPU backend unavailable on this driver; running safely on CPU."
                        } else null
                    )
                    return@withLock Result.success(Unit)
                } catch (t: Throwable) {
                    Log.w(tag, "Failed initializing on $backendLabel: ${t.message}", t)
                    // Per LiteRT-LM mandate: NEVER call close() on an Engine whose initialize() threw.
                    candidate = null
                    engine = null
                    lastError = t
                }
            }

            val errMsg = lastError?.message ?: "Failed to initialize LiteRT-LM model."
            _state.value = LlmEngineState(isReady = false, isLoading = false, error = errMsg)
            Result.failure(lastError ?: IllegalStateException(errMsg))
        }
    }

    override suspend fun resetConversation(config: GenerationConfig) = withContext(dispatcher) {
        mutex.withLock {
            closeConversationLocked()
            val eng = engine ?: return@withLock
            conversation = eng.createConversation(buildConversationConfig(config))
            currentSystemPrompt = config.systemPrompt
        }
    }

    override fun generateStream(prompt: String, config: GenerationConfig): Flow<String> = callbackFlow {
        val job = scope.launch {
            mutex.withLock {
                val eng = engine
                if (eng == null || !_state.value.isReady) {
                    close(IllegalStateException("Offline LLM engine is not loaded. Import and load a .litertlm model in Models."))
                    return@withLock
                }

                // Ensure conversation exists with current config
                if (conversation == null || currentSystemPrompt != config.systemPrompt) {
                    closeConversationLocked()
                    conversation = eng.createConversation(buildConversationConfig(config))
                    currentSystemPrompt = config.systemPrompt
                }

                val conv = checkNotNull(conversation)
                activeGeneratingFlag = true
                _state.update { it.copy(isGenerating = true, error = null) }

                try {
                    val sanitizedPrompt = sanitizeForTokenizer(prompt)
                    val replyFlow = conv.sendMessageAsync(sanitizedPrompt)
                    replyFlow.collect { chunk ->
                        val text = chunk.toString()
                        if (text.isNotEmpty()) {
                            trySend(text)
                        }
                    }
                    // Capture real benchmark info if supported
                    val tps = runCatching { conv.getBenchmarkInfo().lastDecodeTokensPerSecond }.getOrNull()
                    if (tps != null && tps > 0.0) {
                        _state.update { it.copy(lastTokensPerSec = tps) }
                    }
                    close()
                } catch (e: CancellationException) {
                    runCatching { conv.cancelProcess() }
                    close()
                    throw e
                } catch (t: Throwable) {
                    Log.e(tag, "LiteRT-LM generation error: ${t.message}", t)
                    _state.update { it.copy(error = t.message) }
                    close(t)
                } finally {
                    activeGeneratingFlag = false
                    _state.update { it.copy(isGenerating = false) }
                }
            }
        }

        awaitClose {
            if (activeGeneratingFlag) {
                runCatching { conversation?.cancelProcess() }
            }
            job.cancel()
        }
    }

    override suspend fun cancelGeneration() = withContext(dispatcher) {
        if (activeGeneratingFlag) {
            runCatching { conversation?.cancelProcess() }
        }
    }

    override suspend fun unloadModel() = withContext(dispatcher) {
        mutex.withLock {
            releaseLocked()
        }
    }

    private suspend fun releaseLocked() {
        _state.update { it.copy(isReady = false, isLoading = false) }
        var attempts = 0
        while (activeGeneratingFlag && attempts < 20) {
            runCatching { conversation?.cancelProcess() }
            delay(100)
            attempts++
        }
        closeConversationLocked()
        engine?.let { eng ->
            runCatching { eng.close() }
                .onFailure { Log.w(tag, "Engine close warning: ${it.message}") }
        }
        engine = null
        currentSystemPrompt = null
        _state.value = LlmEngineState()
    }

    private fun closeConversationLocked() {
        conversation?.let { conv ->
            runCatching { conv.close() }
                .onFailure { Log.w(tag, "Conversation close warning: ${it.message}") }
        }
        conversation = null
    }

    private fun buildConversationConfig(config: GenerationConfig): ConversationConfig {
        return ConversationConfig(
            systemInstruction = Contents.of(sanitizeForTokenizer(config.systemPrompt)),
            samplerConfig = SamplerConfig(
                topK = config.topK.coerceIn(1, 64),
                topP = config.topP.coerceIn(0.1, 1.0),
                temperature = config.temperature.coerceIn(0.0, 1.5),
                seed = 0
            )
        )
    }

    /**
     * Guards against control chars that can confuse native tokenizer templates.
     */
    private fun sanitizeForTokenizer(input: String): String {
        return input.filter { ch -> ch == '\n' || ch == '\t' || ch.code >= 0x20 }.trim()
    }
}
