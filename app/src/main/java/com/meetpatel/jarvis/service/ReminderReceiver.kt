package com.meetpatel.jarvis.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.meetpatel.jarvis.JarvisApplication
import com.meetpatel.jarvis.MainActivity
import com.meetpatel.jarvis.R
import com.meetpatel.jarvis.core.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(Constants.EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        val app = context.applicationContext as? JarvisApplication ?: return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Constants.ACTION_DONE_REMINDER -> {
                        app.container.repository.setReminderCompleted(reminderId, true)
                        nm.cancel(reminderId.toInt() + 20_000)
                    }
                    Constants.ACTION_SNOOZE_REMINDER -> {
                        val snoozeAt = System.currentTimeMillis() + 10 * 60_000L
                        val reminder = app.container.repository.getReminder(reminderId)
                        app.container.repository.rescheduleReminder(reminderId, snoozeAt)
                        app.container.reminderScheduler.schedule(
                            reminderId,
                            reminder?.title ?: "Reminder",
                            snoozeAt
                        )
                        nm.cancel(reminderId.toInt() + 20_000)
                    }
                    Constants.ACTION_TRIGGER_REMINDER -> {
                        val reminder = app.container.repository.getReminder(reminderId)
                        val title = reminder?.title ?: intent.getStringExtra("extra_title") ?: "JARVIS Reminder"
                        if (reminder == null || !reminder.completed) {
                            showReminderNotification(context, nm, reminderId, title, reminder?.notes.orEmpty())
                            // Handle repeat rules
                            if (reminder != null && reminder.repeatRule == "DAILY") {
                                val next = reminder.triggerAtMillis + 86_400_000L
                                app.container.repository.rescheduleReminder(reminderId, next)
                                app.container.reminderScheduler.schedule(reminderId, reminder.title, next)
                            } else if (reminder != null && reminder.repeatRule == "WEEKLY") {
                                val next = reminder.triggerAtMillis + 7 * 86_400_000L
                                app.container.repository.rescheduleReminder(reminderId, next)
                                app.container.reminderScheduler.schedule(reminderId, reminder.title, next)
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showReminderNotification(
        context: Context,
        nm: NotificationManager,
        reminderId: Long,
        title: String,
        notes: String
    ) {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            reminderId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val donePi = PendingIntent.getBroadcast(
            context,
            reminderId.toInt() + 10_000,
            Intent(context, ReminderReceiver::class.java).apply {
                action = Constants.ACTION_DONE_REMINDER
                putExtra(Constants.EXTRA_REMINDER_ID, reminderId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePi = PendingIntent.getBroadcast(
            context,
            reminderId.toInt() + 15_000,
            Intent(context, ReminderReceiver::class.java).apply {
                action = Constants.ACTION_SNOOZE_REMINDER
                putExtra(Constants.EXTRA_REMINDER_ID, reminderId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, Constants.CHANNEL_REMINDERS_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("JARVIS Reminder: $title")
            .setContentText(notes.ifBlank { "Scheduled offline reminder" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(0, "Done", donePi)
            .addAction(0, "Snooze 10m", snoozePi)
            .build()

        runCatching { nm.notify(reminderId.toInt() + 20_000, notif) }
    }
}
