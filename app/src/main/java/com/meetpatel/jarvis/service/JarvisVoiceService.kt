package com.meetpatel.jarvis.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.meetpatel.jarvis.JarvisApplication
import com.meetpatel.jarvis.MainActivity
import com.meetpatel.jarvis.R
import com.meetpatel.jarvis.core.Constants
import com.meetpatel.jarvis.viewmodel.AssistantStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Always-available explicit user-activated foreground voice service.
 * Survives Recents swipe (onTaskRemoved), restarts cleanly on START_STICKY if user enabled Wake Mode,
 * and shows a persistent notification with Pause/Resume and Stop controls.
 */
class JarvisVoiceService : Service() {

    private val tag = "JarvisVoiceService"
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null
    private var observerStarted = false

    companion object {
        fun startListening(context: Context) {
            context.startForegroundService(
                Intent(context, JarvisVoiceService::class.java).apply {
                    action = Constants.ACTION_START_LISTENING
                }
            )
        }

        fun stopListening(context: Context) {
            context.startService(
                Intent(context, JarvisVoiceService::class.java).apply {
                    action = Constants.ACTION_STOP_LISTENING
                }
            )
        }

        fun pauseListening(context: Context) {
            context.startService(
                Intent(context, JarvisVoiceService::class.java).apply {
                    action = Constants.ACTION_PAUSE_LISTENING
                }
            )
        }

        fun resumeListening(context: Context) {
            context.startService(
                Intent(context, JarvisVoiceService::class.java).apply {
                    action = Constants.ACTION_RESUME_LISTENING
                }
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:VoiceServiceLock").apply {
            setReferenceCounted(false)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as JarvisApplication
        val orchestrator = app.container.orchestrator

        when (intent?.action) {
            Constants.ACTION_STOP_LISTENING -> {
                orchestrator.stopBackgroundSession()
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            Constants.ACTION_PAUSE_LISTENING -> {
                orchestrator.pauseListening()
                updateNotification(AssistantStatus.PAUSED, "Voice listening paused by user.")
                return START_STICKY
            }

            Constants.ACTION_RESUME_LISTENING -> {
                acquireSessionWakeLock(app)
                orchestrator.resumeListening()
                updateNotification(AssistantStatus.WAKE_LISTENING, "Listening for \"Hey Jarvis\" offline…")
                return START_STICKY
            }

            Constants.ACTION_TRIGGER_PTT -> {
                promoteToForeground(AssistantStatus.RECORDING, "Listening to your voice…")
                orchestrator.startPushToTalk()
                return START_STICKY
            }

            null -> {
                // System restarted service after memory kill: only keep alive if user left Wake Mode ON!
                serviceScope.launch {
                    val enabled = app.container.settings.current().backgroundListeningEnabled
                    if (!enabled || !app.container.audioCapture.hasRecordPermission()) {
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        promoteToForeground(AssistantStatus.WAKE_LISTENING, "Always-on wake listening active…")
                        acquireSessionWakeLock(app)
                        orchestrator.startBackgroundSession(onSessionTimeout = {
                            releaseWakeLock()
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                        })
                        startStateObserver(app)
                    }
                }
                return START_STICKY
            }

            else -> {
                if (!app.container.audioCapture.hasRecordPermission()) {
                    Log.w(tag, "Microphone permission missing; stopping service safely.")
                    orchestrator.reportError("Microphone permission is required for voice listening.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                promoteToForeground(AssistantStatus.WAKE_LISTENING, "Listening for \"Hey Jarvis\" offline…")
                acquireSessionWakeLock(app)
                orchestrator.startBackgroundSession(onSessionTimeout = {
                    releaseWakeLock()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                })
                startStateObserver(app)
                return START_STICKY
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the user-activated background service alive even if app is swiped from Recents!
        val app = application as? JarvisApplication
        if (app != null) {
            serviceScope.launch {
                val shouldStayAlive = app.container.settings.current().backgroundListeningEnabled &&
                    app.container.audioCapture.hasRecordPermission()
                if (shouldStayAlive) {
                    Log.i(tag, "Task removed from Recents; keeping JARVIS Wake Service alive.")
                    runCatching { startListening(applicationContext) }
                }
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun promoteToForeground(status: AssistantStatus, detail: String) {
        val notification = buildNotification(status, detail)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceCompat.startForeground(
                this,
                Constants.VOICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(Constants.VOICE_NOTIFICATION_ID, notification)
        }
    }

    private fun startStateObserver(app: JarvisApplication) {
        if (observerStarted) return
        observerStarted = true
        serviceScope.launch {
            app.container.orchestrator.uiState.collectLatest { state ->
                if (!state.serviceActive && state.status == AssistantStatus.IDLE) return@collectLatest
                val text = when (state.status) {
                    AssistantStatus.WAKE_LISTENING -> "Always listening for \"Hey Jarvis\" • Mic Active"
                    AssistantStatus.RECORDING -> state.liveTranscript.ifBlank { "Listening carefully…" }
                    AssistantStatus.PROCESSING -> "Thinking…"
                    AssistantStatus.SPEAKING -> "Speaking reply (mic paused)…"
                    AssistantStatus.PAUSED -> "Paused • Tap Resume to continue"
                    AssistantStatus.ERROR -> state.lastError ?: "Voice service attention"
                    AssistantStatus.IDLE -> "JARVIS ready"
                }
                updateNotification(state.status, text)
            }
        }
    }

    private fun updateNotification(status: AssistantStatus, detail: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(Constants.VOICE_NOTIFICATION_ID, buildNotification(status, detail))
    }

    private fun buildNotification(status: AssistantStatus, detail: String): Notification {
        val openPi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 1,
            Intent(this, JarvisVoiceService::class.java).apply { action = Constants.ACTION_STOP_LISTENING },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isPaused = status == AssistantStatus.PAUSED
        val pauseResumePi = PendingIntent.getService(
            this, 2,
            Intent(this, JarvisVoiceService::class.java).apply {
                action = if (isPaused) Constants.ACTION_RESUME_LISTENING else Constants.ACTION_PAUSE_LISTENING
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = when (status) {
            AssistantStatus.WAKE_LISTENING -> "JARVIS • Always Listening"
            AssistantStatus.RECORDING -> "JARVIS • Hearing You"
            AssistantStatus.PROCESSING -> "JARVIS • Thinking"
            AssistantStatus.SPEAKING -> "JARVIS • Speaking"
            AssistantStatus.PAUSED -> "JARVIS • Paused"
            AssistantStatus.ERROR -> "JARVIS • Attention"
            AssistantStatus.IDLE -> "JARVIS • Ready"
        }
        return NotificationCompat.Builder(this, Constants.CHANNEL_VOICE_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(detail)
            .setSubText("100% Offline • No Audio Saved")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPi)
            .addAction(0, if (isPaused) "Resume" else "Pause", pauseResumePi)
            .addAction(0, "Stop", stopPi)
            .build()
    }

    private fun acquireSessionWakeLock(app: JarvisApplication) {
        serviceScope.launch {
            val timeoutMin = app.container.settings.current().sessionTimeoutMinutes
            // Use 2-hour renewable window in always-on mode to keep CPU attentive without draining excessively
            val durationMs = if (timeoutMin > 0) timeoutMin * 60_000L else 120 * 60_000L
            runCatching { wakeLock?.acquire(durationMs) }
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
