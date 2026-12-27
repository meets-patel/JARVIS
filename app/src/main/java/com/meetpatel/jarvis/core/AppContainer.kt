package com.meetpatel.jarvis.core

import android.content.Context
import com.meetpatel.jarvis.ai.LiteRtLmEngine
import com.meetpatel.jarvis.ai.ModelAssetInstaller
import com.meetpatel.jarvis.ai.ModelManager
import com.meetpatel.jarvis.commands.ActionExecutor
import com.meetpatel.jarvis.data.db.JarvisDatabase
import com.meetpatel.jarvis.data.prefs.SettingsRepository
import com.meetpatel.jarvis.data.repository.JarvisRepository
import com.meetpatel.jarvis.service.ReminderScheduler
import com.meetpatel.jarvis.viewmodel.AssistantOrchestrator
import com.meetpatel.jarvis.voice.AndroidOnDeviceSpeechEngine
import com.meetpatel.jarvis.voice.AudioCaptureController
import com.meetpatel.jarvis.voice.TtsManager
import com.meetpatel.jarvis.voice.VoskSpeechEngine
import com.meetpatel.jarvis.voice.WakeWordDetector

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: JarvisDatabase = JarvisDatabase.getInstance(appContext)
    val repository: JarvisRepository = JarvisRepository(database)
    val settings: SettingsRepository = SettingsRepository(appContext)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(appContext)
    val modelManager: ModelManager = ModelManager(appContext, repository)
    val modelAssetInstaller: ModelAssetInstaller = ModelAssetInstaller(appContext, repository)
    val llmEngine: LiteRtLmEngine = LiteRtLmEngine(appContext)
    val audioCapture: AudioCaptureController = AudioCaptureController(appContext)
    val speechEngine: VoskSpeechEngine = VoskSpeechEngine()
    val androidSttEngine: AndroidOnDeviceSpeechEngine = AndroidOnDeviceSpeechEngine(appContext)
    val wakeWordDetector: WakeWordDetector = WakeWordDetector(speechEngine)
    val ttsManager: TtsManager = TtsManager(appContext)
    val actionExecutor: ActionExecutor = ActionExecutor(appContext, repository, reminderScheduler)

    val orchestrator: AssistantOrchestrator = AssistantOrchestrator(
        context = appContext,
        repository = repository,
        settings = settings,
        llmEngine = llmEngine,
        modelManager = modelManager,
        modelAssetInstaller = modelAssetInstaller,
        speechEngine = speechEngine,
        androidSttEngine = androidSttEngine,
        wakeWordDetector = wakeWordDetector,
        audioCapture = audioCapture,
        ttsManager = ttsManager,
        actionExecutor = actionExecutor
    )
}
