package com.meetpatel.jarvis.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.meetpatel.jarvis.JarvisApplication
import com.meetpatel.jarvis.MainActivity
import com.meetpatel.jarvis.R
import com.meetpatel.jarvis.core.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restores all active Room reminders after device reboot or app update.
 * Intentionally does NOT silently start the microphone foreground service (Android 13/14+ privacy compliant).
 * Instead, if background listening was previously enabled, posts a gentle notification letting the user reactivate manually.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val app = context.applicationContext as? JarvisApplication ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val active = app.container.repository.getActiveReminders()
                val now = System.currentTimeMillis()
                active.forEach { r ->
                    if (r.triggerAtMillis > now) {
                        app.container.reminderScheduler.schedule(r.id, r.title, r.triggerAtMillis)
                    } else {
                        // Missed while powered off — notify shortly so user sees it
                        app.container.reminderScheduler.schedule(r.id, "${r.title} (missed)", now + 5_000L)
                    }
                }
                Log.i("BootReceiver", "Restored ${active.size} active reminders.")

                val settings = app.container.settings.current()
                if (settings.backgroundListeningEnabled) {
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val openPi = PendingIntent.getActivity(
                        context,
                        99,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val notif = NotificationCompat.Builder(context, Constants.CHANNEL_REACTIVATE_ID)
                        .setSmallIcon(R.drawable.ic_launcher_foreground)
                        .setContentTitle("JARVIS Ready After Reboot")
                        .setContentText("Restored ${active.size} reminder(s). Tap to manually reactivate voice listening.")
                        .setPriority(NotificationCompat.PRIORITY_LOW)
                        .setAutoCancel(true)
                        .setContentIntent(openPi)
                        .build()
                    runCatching { nm.notify(Constants.REACTIVATE_NOTIFICATION_ID, notif) }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
