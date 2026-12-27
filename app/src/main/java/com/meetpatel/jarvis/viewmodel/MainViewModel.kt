package com.meetpatel.jarvis.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.meetpatel.jarvis.JarvisApplication
import com.meetpatel.jarvis.core.DeviceInfoHelper
import com.meetpatel.jarvis.core.DeviceSnapshot
import com.meetpatel.jarvis.core.DocumentReader
import com.meetpatel.jarvis.core.EncryptedBackupManager
import com.meetpatel.jarvis.core.FlashcardGenerator
import com.meetpatel.jarvis.core.OcrScanner
import com.meetpatel.jarvis.core.OfflineRagEngine
import com.meetpatel.jarvis.core.PdfTextExtractor
import com.meetpatel.jarvis.core.PersonaProfiles
import com.meetpatel.jarvis.data.db.BenchmarkEntryEntity
import com.meetpatel.jarvis.data.db.CapturedNotificationEntity
import com.meetpatel.jarvis.data.db.ChatMessageEntity
import com.meetpatel.jarvis.data.db.ConversationEntity
import com.meetpatel.jarvis.data.db.ExpenseEntity
import com.meetpatel.jarvis.data.db.FlashcardEntity
import com.meetpatel.jarvis.data.db.HabitEntity
import com.meetpatel.jarvis.data.db.IndexedDocumentEntity
import com.meetpatel.jarvis.data.db.MemoryItemEntity
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.db.NoteEntity
import com.meetpatel.jarvis.data.db.ReminderEntity
import com.meetpatel.jarvis.data.db.RoutineEntity
import com.meetpatel.jarvis.data.db.TaskEntity
import com.meetpatel.jarvis.data.prefs.JarvisSettings
import com.meetpatel.jarvis.service.FloatingOrbService
import com.meetpatel.jarvis.service.JarvisVoiceService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as JarvisApplication
    private val c = app.container
    private val gson = Gson()

    val assistantState = c.orchestrator.uiState
    val llmState = c.llmEngine.state
    val sttState = c.speechEngine.state
    val ttsState = c.ttsManager.state
    val importProgress = c.modelManager.importProgress
    val audioLevel = c.audioCapture.level
    val waveform = c.audioCapture.waveform

    val settings: StateFlow<JarvisSettings> = c.settings.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JarvisSettings())

    val conversations: StateFlow<List<ConversationEntity>> = c.repository.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val messages: StateFlow<List<ChatMessageEntity>> = c.orchestrator.uiState
        .map { it.activeConversationId }
        .flatMapLatest { id -> if (id > 0L) c.repository.observeMessages(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<ReminderEntity>> = c.repository.reminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val notes: StateFlow<List<NoteEntity>> = c.repository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tasks: StateFlow<List<TaskEntity>> = c.repository.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memories: StateFlow<List<MemoryItemEntity>> = c.repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val models: StateFlow<List<ModelRecordEntity>> = c.repository.models
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // v2.0 flows
    val indexedDocuments: StateFlow<List<IndexedDocumentEntity>> = c.repository.indexedDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val flashcards: StateFlow<List<FlashcardEntity>> = c.repository.flashcards
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val routines: StateFlow<List<RoutineEntity>> = c.repository.routines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = c.repository.expenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val habits: StateFlow<List<HabitEntity>> = c.repository.habits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val capturedNotifications: StateFlow<List<CapturedNotificationEntity>> = c.repository.capturedNotifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val benchmarks: StateFlow<List<BenchmarkEntryEntity>> = c.repository.benchmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _deviceSnapshot = MutableStateFlow(DeviceInfoHelper.getSnapshot(application))
    val deviceSnapshot: StateFlow<DeviceSnapshot> = _deviceSnapshot.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    val searchResults: StateFlow<List<ChatMessageEntity>> = _searchResults.asStateFlow()

    private val _lastOcrText = MutableStateFlow("")
    val lastOcrText: StateFlow<String> = _lastOcrText.asStateFlow()

    private val _ocrBusy = MutableStateFlow(false)
    val ocrBusy: StateFlow<Boolean> = _ocrBusy.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                _deviceSnapshot.value = DeviceInfoHelper.getSnapshot(app)
                delay(8_000L)
            }
        }
    }

    fun consumeToast() { _toastMessage.value = null }
    private fun showToast(msg: String) { _toastMessage.value = msg }

    fun updateSettings(block: (JarvisSettings) -> JarvisSettings) {
        viewModelScope.launch { c.settings.update(block) }
    }

    fun selectPersona(personaId: String) {
        val persona = PersonaProfiles.byId(personaId)
        updateSettings { it.copy(activePersonaId = persona.id, systemPrompt = persona.systemPrompt) }
        showToast("Persona: ${persona.label}")
    }

    fun sendCommand(text: String) = c.orchestrator.handleUserInput(text, source = "text")
    fun triggerPushToTalk() = c.orchestrator.startPushToTalk()
    fun bargeIn() = c.orchestrator.bargeIn()
    fun stopGeneration() = c.orchestrator.stopGeneration()
    fun confirmPendingAction() = c.orchestrator.confirmPendingAction()
    fun cancelPendingAction() = c.orchestrator.cancelPendingAction()
    fun clearAssistantError() = c.orchestrator.clearError()
    fun consumeDocPickerRequest() = c.orchestrator.consumeDocPickerRequest()
    fun speakText(text: String) = c.orchestrator.speakText(text)
    fun runSpeakerTest() = c.orchestrator.runSpeakerTest()
    fun runMicTest() = c.orchestrator.runMicrophoneTest()

    fun startBackgroundService() {
        JarvisVoiceService.startListening(app)
        updateSettings { it.copy(backgroundListeningEnabled = true) }
    }
    fun stopBackgroundService() {
        JarvisVoiceService.stopListening(app)
        updateSettings { it.copy(backgroundListeningEnabled = false) }
    }
    fun pauseOrResumeBackgroundService() {
        if (assistantState.value.status == AssistantStatus.PAUSED) JarvisVoiceService.resumeListening(app)
        else JarvisVoiceService.pauseListening(app)
    }

    fun toggleFloatingOrb(enabled: Boolean) {
        updateSettings { it.copy(floatingOrbEnabled = enabled) }
        if (enabled) FloatingOrbService.start(app) else FloatingOrbService.stop(app)
    }

    // Chat
    fun selectConversation(id: Long) = c.orchestrator.selectConversation(id)
    fun newConversation() {
        viewModelScope.launch { c.orchestrator.startNewConversation("Session ${conversations.value.size + 1}") }
    }
    fun searchChat(query: String) {
        viewModelScope.launch {
            _searchResults.value = if (query.isBlank()) emptyList() else c.repository.searchMessages(query.trim())
        }
    }

    // Document summarization (supports PDF + TXT/MD/CSV/JSON/HTML!)
    fun importDocumentAndSummarize(uri: Uri) {
        viewModelScope.launch {
            val name = DocumentReader.getDisplayName(app, uri)
            val res = if (name.lowercase().endsWith(".pdf")) PdfTextExtractor.extractText(app, uri)
            else DocumentReader.readText(app, uri)
            res.onSuccess { doc -> c.orchestrator.summarizeDocument(doc) }
                .onFailure { err -> showToast(err.message ?: "Could not read document.") }
        }
    }

    // Offline RAG Indexing & Flashcard generation
    fun indexDocumentForRag(uri: Uri, generateQuiz: Boolean = false) {
        viewModelScope.launch {
            val name = DocumentReader.getDisplayName(app, uri)
            val isPdf = name.lowercase().endsWith(".pdf")
            val res = if (isPdf) PdfTextExtractor.extractText(app, uri) else DocumentReader.readText(app, uri)
            res.onSuccess { doc ->
                val (entity, chunks) = OfflineRagEngine.chunkAndBuild(
                    title = doc.name,
                    docType = if (isPdf) "PDF" else "TXT",
                    fullText = doc.content
                )
                c.repository.addIndexedDocument(entity, chunks)
                if (generateQuiz) {
                    val cards = FlashcardGenerator.generateFromText(doc.name, doc.content, maxCards = 8)
                    if (cards.isNotEmpty()) c.repository.addFlashcards(cards)
                    showToast("Indexed ${chunks.size} chunks & created ${cards.size} flashcards!")
                } else {
                    showToast("Indexed ${doc.name} (${chunks.size} searchable chunks).")
                }
            }.onFailure { err -> showToast(err.message ?: "Indexing failed.") }
        }
    }

    fun generateFlashcardsFromDoc(doc: IndexedDocumentEntity) {
        viewModelScope.launch {
            val chunks = c.repository.getChunksForDoc(doc.id)
            val fullText = chunks.joinToString("\n") { it.content }
            val cards = FlashcardGenerator.generateFromText(doc.title, fullText, maxCards = 8)
            if (cards.isNotEmpty()) {
                c.repository.addFlashcards(cards)
                showToast("Generated ${cards.size} offline flashcards from ${doc.title}.")
            } else {
                showToast("Not enough factual sentences to generate flashcards.")
            }
        }
    }

    fun deleteIndexedDoc(doc: IndexedDocumentEntity) {
        viewModelScope.launch { c.repository.deleteIndexedDocument(doc) }
    }
    fun toggleFlashcardMastered(card: FlashcardEntity) {
        viewModelScope.launch { c.repository.setFlashcardMastered(card.id, !card.mastered) }
    }
    fun deleteFlashcard(card: FlashcardEntity) {
        viewModelScope.launch { c.repository.deleteFlashcard(card) }
    }
    fun clearFlashcards() {
        viewModelScope.launch { c.repository.clearFlashcards() }
    }

    // Offline OCR
    fun scanImageOcr(uri: Uri) {
        viewModelScope.launch {
            _ocrBusy.value = true
            val res = OcrScanner.recognizeFromUri(app, uri)
            _ocrBusy.value = false
            res.onSuccess { text ->
                _lastOcrText.value = text
                showToast("Extracted ${text.length} chars offline!")
            }.onFailure { err ->
                showToast(err.message ?: "OCR failed.")
            }
        }
    }

    fun indexOcrTextAsRag(title: String, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val (doc, chunks) = OfflineRagEngine.chunkAndBuild(title.ifBlank { "OCR Scan" }, "OCR", text)
            c.repository.addIndexedDocument(doc, chunks)
            val cards = FlashcardGenerator.generateFromText(doc.title, text, maxCards = 5)
            if (cards.isNotEmpty()) c.repository.addFlashcards(cards)
            showToast("Saved OCR to RAG (${chunks.size} chunks) & ${cards.size} flashcards!")
        }
    }

    // Routines
    fun addRoutine(name: String, trigger: String, steps: List<String>) {
        if (name.isBlank() || trigger.isBlank() || steps.isEmpty()) return
        viewModelScope.launch {
            c.repository.addRoutine(name, trigger, gson.toJson(steps))
            showToast("Routine \"$name\" created.")
        }
    }
    fun toggleRoutine(routine: RoutineEntity) { viewModelScope.launch { c.repository.toggleRoutine(routine) } }
    fun runRoutine(routine: RoutineEntity) = sendCommand(routine.triggerPhrase)
    fun deleteRoutine(routine: RoutineEntity) { viewModelScope.launch { c.repository.deleteRoutine(routine) } }

    // Expenses & Habits
    fun addExpense(title: String, amount: Double, category: String) {
        if (title.isBlank() || amount <= 0.0) return
        viewModelScope.launch {
            c.repository.addExpense(title, amount, category)
            showToast("Logged ₹${amount.toInt()} ($category).")
        }
    }
    fun deleteExpense(expense: ExpenseEntity) { viewModelScope.launch { c.repository.deleteExpense(expense) } }

    fun addHabit(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { c.repository.addHabit(name) }
    }
    fun checkInHabit(habit: HabitEntity) { viewModelScope.launch { c.repository.checkInHabit(habit) } }
    fun deleteHabit(habit: HabitEntity) { viewModelScope.launch { c.repository.deleteHabit(habit) } }

    // Notifications & Benchmarks
    fun clearCapturedNotifications() { viewModelScope.launch { c.repository.clearNotifications() } }
    fun clearBenchmarks() { viewModelScope.launch { c.repository.clearBenchmarks() } }

    // Encrypted Backup & Restore
    fun exportEncryptedBackup(uri: Uri, password: String) {
        viewModelScope.launch {
            EncryptedBackupManager.exportToUri(app, uri, password, c.repository)
                .onSuccess { showToast(it) }
                .onFailure { showToast(it.message ?: "Backup export failed.") }
        }
    }
    fun importEncryptedBackup(uri: Uri, password: String) {
        viewModelScope.launch {
            EncryptedBackupManager.importFromUri(app, uri, password, c.repository)
                .onSuccess { showToast(it) }
                .onFailure { showToast(it.message ?: "Backup restore failed.") }
        }
    }

    // Planner actions
    fun addReminder(title: String, triggerAtMillis: Long, notes: String = "", repeatRule: String = "NONE") {
        if (title.isBlank()) return
        viewModelScope.launch {
            val id = c.repository.addReminder(title, triggerAtMillis, notes, repeatRule)
            val exact = c.reminderScheduler.schedule(id, title, triggerAtMillis)
            showToast(if (exact) "Reminder scheduled." else "Reminder scheduled (approximate).")
        }
    }
    fun toggleReminder(reminder: ReminderEntity) {
        viewModelScope.launch {
            val nextDone = !reminder.completed
            c.repository.setReminderCompleted(reminder.id, nextDone)
            if (nextDone) c.reminderScheduler.cancel(reminder.id)
            else c.reminderScheduler.schedule(reminder.id, reminder.title, reminder.triggerAtMillis)
        }
    }
    fun deleteReminder(reminder: ReminderEntity) {
        viewModelScope.launch { c.reminderScheduler.cancel(reminder.id); c.repository.deleteReminder(reminder) }
    }
    fun addNote(title: String, content: String) {
        if (content.isBlank() && title.isBlank()) return
        viewModelScope.launch { c.repository.addNote(title.ifBlank { content.take(28) }, content); showToast("Note saved.") }
    }
    fun togglePinNote(note: NoteEntity) { viewModelScope.launch { c.repository.updateNote(note.copy(pinned = !note.pinned)) } }
    fun deleteNote(note: NoteEntity) { viewModelScope.launch { c.repository.deleteNote(note) } }
    fun addTask(title: String, priority: String = "NORMAL") {
        if (title.isBlank()) return
        viewModelScope.launch { c.repository.addTask(title, priority); showToast("Task added.") }
    }
    fun toggleTask(task: TaskEntity) { viewModelScope.launch { c.repository.setTaskCompleted(task.id, !task.completed) } }
    fun deleteTask(task: TaskEntity) { viewModelScope.launch { c.repository.deleteTask(task) } }
    fun saveMemory(key: String, value: String) {
        if (value.isBlank()) return
        viewModelScope.launch { c.repository.saveMemory(key.ifBlank { value.take(24) }, value); showToast("Saved to memory.") }
    }
    fun deleteMemory(item: MemoryItemEntity) { viewModelScope.launch { c.repository.deleteMemory(item) } }

    // Model management
    fun importLlmModel(uri: Uri) {
        viewModelScope.launch {
            c.modelManager.importLlmModel(uri)
                .onSuccess { record -> c.settings.update { it.copy(activeLlmModelId = record.id) }; showToast("Imported ${record.displayName}.") }
                .onFailure { showToast(it.message ?: "Model import failed.") }
        }
    }
    fun importVoskModel(uri: Uri, languageCode: String) {
        viewModelScope.launch {
            c.modelManager.importVoskZipModel(uri, languageCode)
                .onSuccess { record ->
                    c.settings.update { it.copy(activeSttModelId = record.id, selectedLanguage = languageCode) }
                    c.speechEngine.loadModel(record)
                    showToast("Installed ${record.displayName}.")
                }
                .onFailure { showToast(it.message ?: "Speech model import failed.") }
        }
    }
    fun cancelModelImport() = c.modelManager.cancelImport()
    fun clearImportStatus() = c.modelManager.clearImportStatus()
    fun loadLlm(record: ModelRecordEntity) {
        viewModelScope.launch {
            c.settings.update { it.copy(activeLlmModelId = record.id) }
            c.llmEngine.loadModel(record, c.settings.current().llmBackend)
                .onSuccess { showToast("Loaded ${record.displayName}.") }
                .onFailure { showToast(it.message ?: "Load failed.") }
        }
    }
    fun unloadLlm() { viewModelScope.launch { c.llmEngine.unloadModel(); showToast("Model unloaded; RAM freed.") } }
    fun activateStt(record: ModelRecordEntity) {
        viewModelScope.launch {
            c.settings.update { it.copy(activeSttModelId = record.id, selectedLanguage = record.languageCode) }
            c.speechEngine.loadModel(record)
                .onSuccess { showToast("Active STT: ${record.displayName}") }
                .onFailure { showToast(it.message ?: "Load failed.") }
        }
    }
    fun deleteModel(record: ModelRecordEntity) {
        viewModelScope.launch {
            if (record.type == "LLM" && llmState.value.loadedModel?.id == record.id) c.llmEngine.unloadModel()
            if (record.type == "STT" && sttState.value.loadedModel?.id == record.id) c.speechEngine.unloadModel()
            c.modelManager.deleteModel(record)
            showToast("Deleted ${record.displayName}.")
        }
    }
    fun refreshTtsVoices() = c.ttsManager.refreshVoices()
    fun canScheduleExactAlarms(): Boolean = c.reminderScheduler.canScheduleExactAlarms()
    fun totalModelsDiskBytes(): Long = c.modelManager.getTotalModelsDiskBytes()

    fun clearChatHistory() {
        viewModelScope.launch {
            c.repository.clearAllChats()
            val conv = c.repository.getOrCreateActiveConversation()
            c.orchestrator.selectConversation(conv.id)
            showToast("Chat history deleted.")
        }
    }
    fun wipeAllData() {
        viewModelScope.launch {
            stopBackgroundService()
            c.llmEngine.unloadModel()
            c.repository.wipeAllUserData()
            val conv = c.repository.getOrCreateActiveConversation()
            c.orchestrator.selectConversation(conv.id)
            showToast("All local user data erased.")
        }
    }
}
