package com.meetpatel.jarvis.ai

import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.prefs.LlmBackendPref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class LlmEngineState(
    val isReady: Boolean = false,
    val isLoading: Boolean = false,
    val isGenerating: Boolean = false,
    val loadedModel: ModelRecordEntity? = null,
    val activeBackend: String = "CPU",
    val loadTimeMs: Long = 0L,
    val lastTokensPerSec: Double? = null,
    val error: String? = null
)

data class GenerationConfig(
    val systemPrompt: String,
    val maxTokens: Int = 512,
    val temperature: Double = 0.7,
    val topK: Int = 20,
    val topP: Double = 0.92
)

interface LlmEngine {
    val state: StateFlow<LlmEngineState>

    suspend fun loadModel(model: ModelRecordEntity, preferredBackend: LlmBackendPref): Result<Unit>
    suspend fun resetConversation(config: GenerationConfig)
    fun generateStream(prompt: String, config: GenerationConfig): Flow<String>
    suspend fun cancelGeneration()
    suspend fun unloadModel()
}
