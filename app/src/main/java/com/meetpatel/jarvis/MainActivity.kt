package com.meetpatel.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meetpatel.jarvis.ui.components.ActionConfirmationDialog
import com.meetpatel.jarvis.ui.components.HudBackdrop
import com.meetpatel.jarvis.ui.screens.ChatScreen
import com.meetpatel.jarvis.ui.screens.CoreHudScreen
import com.meetpatel.jarvis.ui.screens.ModelManagerScreen
import com.meetpatel.jarvis.ui.screens.OnboardingWizardScreen
import com.meetpatel.jarvis.ui.screens.SettingsScreen
import com.meetpatel.jarvis.ui.screens.StudioScreen
import com.meetpatel.jarvis.ui.theme.JarvisTheme
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import com.meetpatel.jarvis.viewmodel.MainViewModel

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLaunchIntent(intent)
        setContent {
            JarvisRootApp(
                activity = this,
                viewModel = viewModel
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        when (intent?.getStringExtra("extra_launch_action")) {
            "ptt" -> viewModel.triggerPushToTalk()
            "briefing" -> viewModel.sendCommand("Daily briefing")
        }
    }

    fun promptBiometric(onSuccess: () -> Unit, onFallback: () -> Unit) {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onFallback()
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock JARVIS")
            .setSubtitle("Verify identity to access private offline AI data")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}

private data class NavTab(val label: String, val icon: ImageVector)

@Composable
private fun JarvisRootApp(activity: MainActivity, viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()
    val llmState by viewModel.llmState.collectAsStateWithLifecycle()
    val sttState by viewModel.sttState.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val waveform by viewModel.waveform.collectAsStateWithLifecycle()
    val device by viewModel.deviceSnapshot.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val indexedDocs by viewModel.indexedDocuments.collectAsStateWithLifecycle()
    val flashcards by viewModel.flashcards.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val notifications by viewModel.capturedNotifications.collectAsStateWithLifecycle()
    val benchmarks by viewModel.benchmarks.collectAsStateWithLifecycle()
    val lastOcrText by viewModel.lastOcrText.collectAsStateWithLifecycle()
    val ocrBusy by viewModel.ocrBusy.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }
    var forceShowWizard by remember { mutableStateOf(false) }
    var pendingVoskLang by remember { mutableStateOf("en-US") }
    var pendingRagQuiz by remember { mutableStateOf(false) }
    var pendingBackupPassword by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }

    var hasMicPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var hasNotifPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }

    val snackbarHost = remember { SnackbarHostState() }
    LaunchedEffect(toastMsg) {
        toastMsg?.let { snackbarHost.showSnackbar(it); viewModel.consumeToast() }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        hasMicPerm = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        hasNotifPerm = results[Manifest.permission.POST_NOTIFICATIONS]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val llmPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::importLlmModel) }
    val voskPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.importVoskModel(it, pendingVoskLang) } }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::importDocumentAndSummarize) }
    val ragPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.indexDocumentForRag(it, pendingRagQuiz) } }
    val ocrPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::scanImageOcr) }
    val backupExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { viewModel.exportEncryptedBackup(it, pendingBackupPassword) }
    }
    val backupImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importEncryptedBackup(it, pendingBackupPassword) }
    }

    LaunchedEffect(assistantState.shouldOpenDocPicker) {
        if (assistantState.shouldOpenDocPicker) {
            viewModel.consumeDocPickerRequest()
            docPicker.launch(arrayOf("application/pdf", "text/*", "application/json", "application/xml"))
        }
    }

    fun requestCorePermissions() {
        permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
    }

    val tabs = remember {
        listOf(
            NavTab("Core", Icons.Filled.Radar),
            NavTab("Chat", Icons.AutoMirrored.Filled.Chat),
            NavTab("Studio", Icons.Filled.DashboardCustomize),
            NavTab("Models", Icons.Filled.Memory),
            NavTab("Settings", Icons.Filled.Settings)
        )
    }

    // Prevent accidental app exit on Back press: return to Core tab or minimize cleanly to background!
    BackHandler(enabled = true) {
        when {
            assistantState.pendingConfirmation != null -> viewModel.cancelPendingAction()
            forceShowWizard -> forceShowWizard = false
            currentTab != 0 -> currentTab = 0
            else -> {
                if (assistantState.serviceActive) {
                    Toast.makeText(
                        context,
                        "JARVIS background mein chal raha hai — band karne ke liye notification mein Stop dabayein.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                activity.moveTaskToBack(true)
            }
        }
    }

    JarvisTheme(themeMode = settings.themeMode, fontScale = settings.fontScale) {
        val palette = JarvisThemeAccess.colors
        val showWizard = !settings.onboardingCompleted || forceShowWizard
        val needsLock = settings.biometricLockEnabled && !unlocked && !showWizard

        Box(modifier = Modifier.fillMaxSize()) {
            HudBackdrop()

            if (needsLock) {
                LaunchedEffect(Unit) {
                    activity.promptBiometric(onSuccess = { unlocked = true }, onFallback = { unlocked = true })
                }
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = palette.accent, modifier = Modifier.size(72.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("JARVIS LOCKED", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text("Authenticate to access private offline AI data.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = { activity.promptBiometric(onSuccess = { unlocked = true }, onFallback = { unlocked = true }) }) {
                        Text("Unlock with Biometric")
                    }
                }
            } else if (showWizard) {
                Scaffold(containerColor = Color.Transparent, snackbarHost = { SnackbarHost(snackbarHost) }) { pad ->
                    Box(modifier = Modifier.fillMaxSize().padding(pad)) {
                        OnboardingWizardScreen(
                            hasMicPermission = hasMicPerm,
                            hasNotificationPermission = hasNotifPerm,
                            hasSttModel = models.any { it.type == "STT" && it.validated },
                            hasLlmModel = models.any { it.type == "LLM" && it.validated },
                            importProgress = importProgress,
                            micTest = assistantState.micTest,
                            speakerTestStatus = assistantState.speakerTestStatus,
                            onRequestPermissions = ::requestCorePermissions,
                            onImportVosk = { lang ->
                                pendingVoskLang = lang
                                voskPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                            },
                            onImportLlm = { llmPicker.launch(arrayOf("*/*")) },
                            onRunMicTest = { if (!hasMicPerm) requestCorePermissions() else viewModel.runMicTest() },
                            onRunSpeakerTest = viewModel::runSpeakerTest,
                            onFinish = { forceShowWizard = false; unlocked = true; viewModel.updateSettings { it.copy(onboardingCompleted = true) } }
                        )
                    }
                }
            } else {
                Scaffold(
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHost) },
                    bottomBar = {
                        NavigationBar(containerColor = palette.surface.copy(alpha = 0.94f)) {
                            tabs.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = currentTab == idx,
                                    onClick = { currentTab = idx },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = palette.accent,
                                        selectedTextColor = palette.accent,
                                        unselectedIconColor = palette.textSecondary,
                                        unselectedTextColor = palette.textSecondary,
                                        indicatorColor = palette.accent.copy(alpha = 0.14f)
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        when (currentTab) {
                            0 -> CoreHudScreen(
                                assistantState = assistantState,
                                llmState = llmState,
                                sttState = sttState,
                                device = device,
                                audioLevel = audioLevel,
                                waveform = waveform,
                                selectedLanguage = settings.selectedLanguage,
                                activePersonaId = settings.activePersonaId,
                                routines = routines,
                                hapticsEnabled = settings.hapticsEnabled,
                                onSelectPersona = viewModel::selectPersona,
                                onRunRoutine = viewModel::runRoutine,
                                onPushToTalk = { if (!hasMicPerm) requestCorePermissions() else viewModel.triggerPushToTalk() },
                                onBargeIn = { if (!hasMicPerm) requestCorePermissions() else viewModel.bargeIn() },
                                onToggleBackgroundService = {
                                    if (assistantState.serviceActive) viewModel.stopBackgroundService()
                                    else if (!hasMicPerm) requestCorePermissions()
                                    else viewModel.startBackgroundService()
                                },
                                onPauseResumeService = viewModel::pauseOrResumeBackgroundService,
                                onStopGeneration = viewModel::stopGeneration,
                                onSendCommand = viewModel::sendCommand,
                                onPickDocument = { docPicker.launch(arrayOf("application/pdf", "text/*", "application/json", "application/xml")) },
                                onOpenModels = { currentTab = 3 },
                                onSpeakReply = viewModel::speakText,
                                onClearError = viewModel::clearAssistantError
                            )

                            1 -> ChatScreen(
                                conversations = conversations,
                                activeConversationId = assistantState.activeConversationId,
                                messages = messages,
                                streamingReply = assistantState.streamingReply,
                                searchResults = searchResults,
                                onSelectConversation = viewModel::selectConversation,
                                onNewConversation = viewModel::newConversation,
                                onSendMessage = viewModel::sendCommand,
                                onPushToTalk = { if (!hasMicPerm) requestCorePermissions() else viewModel.triggerPushToTalk() },
                                onPickDocument = { docPicker.launch(arrayOf("application/pdf", "text/*", "application/json", "application/xml")) },
                                onSpeakText = viewModel::speakText,
                                onSaveToMemory = { text -> viewModel.saveMemory(text.take(28), text) },
                                onSearch = viewModel::searchChat,
                                onClearHistory = viewModel::clearChatHistory
                            )

                            2 -> StudioScreen(
                                reminders = reminders, tasks = tasks, notes = notes, memories = memories,
                                indexedDocs = indexedDocs, flashcards = flashcards, routines = routines,
                                expenses = expenses, habits = habits, notifications = notifications,
                                benchmarks = benchmarks, device = device,
                                monthlyBudgetInr = settings.monthlyBudgetInr,
                                lastOcrText = lastOcrText, ocrBusy = ocrBusy,
                                onAddReminder = viewModel::addReminder, onToggleReminder = viewModel::toggleReminder, onDeleteReminder = viewModel::deleteReminder,
                                onAddTask = viewModel::addTask, onToggleTask = viewModel::toggleTask, onDeleteTask = viewModel::deleteTask,
                                onAddNote = viewModel::addNote, onTogglePinNote = viewModel::togglePinNote, onDeleteNote = viewModel::deleteNote,
                                onSaveMemory = viewModel::saveMemory, onDeleteMemory = viewModel::deleteMemory,
                                onPickRagDocument = { quiz -> pendingRagQuiz = quiz; ragPicker.launch(arrayOf("application/pdf", "text/*", "application/json", "application/xml")) },
                                onGenerateQuizFromDoc = viewModel::generateFlashcardsFromDoc,
                                onDeleteIndexedDoc = viewModel::deleteIndexedDoc,
                                onAskRagQuestion = { q -> viewModel.sendCommand(q); currentTab = 1 },
                                onPickOcrImage = { ocrPicker.launch(arrayOf("image/*")) },
                                onSaveOcrAsNote = viewModel::addNote,
                                onIndexOcrToRag = viewModel::indexOcrTextAsRag,
                                onToggleFlashcardMastered = viewModel::toggleFlashcardMastered,
                                onDeleteFlashcard = viewModel::deleteFlashcard,
                                onClearFlashcards = viewModel::clearFlashcards,
                                onAddRoutine = viewModel::addRoutine, onToggleRoutine = viewModel::toggleRoutine,
                                onRunRoutine = { r -> viewModel.runRoutine(r); currentTab = 0 },
                                onDeleteRoutine = viewModel::deleteRoutine,
                                onAddExpense = viewModel::addExpense, onDeleteExpense = viewModel::deleteExpense,
                                onAddHabit = viewModel::addHabit, onCheckInHabit = viewModel::checkInHabit, onDeleteHabit = viewModel::deleteHabit,
                                onSummarizeNotifications = { viewModel.sendCommand("Summarize notifications"); currentTab = 0 },
                                onClearNotifications = viewModel::clearCapturedNotifications,
                                onClearBenchmarks = viewModel::clearBenchmarks
                            )

                            3 -> ModelManagerScreen(
                                models = models, llmState = llmState, sttState = sttState,
                                importProgress = importProgress, device = device,
                                backendPref = settings.llmBackend, diskUsedBytes = viewModel.totalModelsDiskBytes(),
                                onBackendChange = { pref -> viewModel.updateSettings { it.copy(llmBackend = pref) } },
                                onImportLlm = { llmPicker.launch(arrayOf("*/*")) },
                                onImportVosk = { lang -> pendingVoskLang = lang; voskPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                                onCancelImport = viewModel::cancelModelImport,
                                onDismissImportStatus = viewModel::clearImportStatus,
                                onLoadLlm = viewModel::loadLlm, onUnloadLlm = viewModel::unloadLlm,
                                onActivateStt = viewModel::activateStt, onDeleteModel = viewModel::deleteModel
                            )

                            4 -> SettingsScreen(
                                settings = settings, ttsState = ttsState,
                                micTest = assistantState.micTest, speakerTestStatus = assistantState.speakerTestStatus,
                                device = device, canScheduleExactAlarms = viewModel.canScheduleExactAlarms(),
                                onUpdateSettings = viewModel::updateSettings,
                                onSelectPersona = viewModel::selectPersona,
                                onToggleFloatingOrb = viewModel::toggleFloatingOrb,
                                onRequestContactsPermission = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
                                onExportBackup = { pw -> pendingBackupPassword = pw; backupExportPicker.launch("jarvis-backup.jbackup") },
                                onImportBackup = { pw -> pendingBackupPassword = pw; backupImportPicker.launch(arrayOf("*/*")) },
                                onRunMicTest = { if (!hasMicPerm) requestCorePermissions() else viewModel.runMicTest() },
                                onRunSpeakerTest = viewModel::runSpeakerTest,
                                onRefreshVoices = viewModel::refreshTtsVoices,
                                onRerunWizard = { forceShowWizard = true },
                                onClearHistory = viewModel::clearChatHistory,
                                onWipeAllData = viewModel::wipeAllData
                            )
                        }
                    }
                }
            }

            assistantState.pendingConfirmation?.let { pending ->
                ActionConfirmationDialog(
                    confirmation = pending,
                    onConfirm = viewModel::confirmPendingAction,
                    onCancel = viewModel::cancelPendingAction
                )
            }
        }
    }
}
