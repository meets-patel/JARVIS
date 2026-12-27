package com.meetpatel.jarvis

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentCallbacks2
import com.meetpatel.jarvis.core.AppContainer
import com.meetpatel.jarvis.core.Constants

class JarvisApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return

        val voiceChannel = NotificationChannel(
            Constants.CHANNEL_VOICE_ID,
            getString(R.string.notif_channel_voice_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_voice_desc)
            setShowBadge(false)
            enableVibration(false)
        }

        val reminderChannel = NotificationChannel(
            Constants.CHANNEL_REMINDERS_ID,
            getString(R.string.notif_channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.notif_channel_reminders_desc)
            enableVibration(true)
        }

        val reactivateChannel = NotificationChannel(
            Constants.CHANNEL_REACTIVATE_ID,
            getString(R.string.notif_channel_reactivate_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_reactivate_desc)
        }

        nm.createNotificationChannels(listOf(voiceChannel, reminderChannel, reactivateChannel))
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        ) {
            container.orchestrator.handleLowMemory()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        container.orchestrator.handleLowMemory()
    }
}
