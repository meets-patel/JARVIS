package com.meetpatel.jarvis.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.meetpatel.jarvis.JarvisApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Optional local-only notification reader.
 * Only logs notifications when the user explicitly grants Android Notification Access
 * AND toggles the reader ON inside JARVIS Settings. Nothing ever leaves the device.
 */
class JarvisNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val app = application as? JarvisApplication ?: return

        scope.launch {
            if (!app.container.settings.current().notificationReaderEnabled) return@launch
            val extras = sbn.notification.extras ?: return@launch
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            if (title.isBlank() && text.isBlank()) return@launch
            // Skip ongoing silent system progress notifications
            if (sbn.isOngoing) return@launch

            val appName = runCatching {
                val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
                packageManager.getApplicationLabel(ai).toString()
            }.getOrDefault(sbn.packageName.substringAfterLast('.'))

            val category = when (sbn.notification.category) {
                Notification.CATEGORY_MESSAGE, Notification.CATEGORY_EMAIL -> "Message"
                Notification.CATEGORY_ALARM, Notification.CATEGORY_REMINDER, Notification.CATEGORY_EVENT -> "Alert"
                Notification.CATEGORY_PROMO -> "Promo"
                else -> "Other"
            }

            app.container.repository.logNotification(
                pkg = sbn.packageName,
                appName = appName,
                title = title,
                text = text.take(240),
                category = category
            )
        }
    }
}
