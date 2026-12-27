package com.meetpatel.jarvis.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.meetpatel.jarvis.core.Constants

class ReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean = alarmManager.canScheduleExactAlarms()

    /**
     * Schedules a local reminder alarm. Returns true if exact alarm was used, false if inexact fallback.
     */
    fun schedule(reminderId: Long, title: String, triggerAtMillis: Long): Boolean {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = Constants.ACTION_TRIGGER_REMINDER
            putExtra(Constants.EXTRA_REMINDER_ID, reminderId)
            putExtra("extra_title", title)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val safeTrigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 2_000L)
        return try {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
                true
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
                false
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
            false
        }
    }

    fun cancel(reminderId: Long) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = Constants.ACTION_TRIGGER_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }
}
