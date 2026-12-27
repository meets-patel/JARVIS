package com.meetpatel.jarvis.commands

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.meetpatel.jarvis.core.ContactsHelper
import com.meetpatel.jarvis.core.DeviceInfoHelper
import com.meetpatel.jarvis.core.MathEvaluator
import com.meetpatel.jarvis.data.repository.JarvisRepository
import com.meetpatel.jarvis.service.ReminderScheduler
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ActionExecutor(
    private val context: Context,
    private val repository: JarvisRepository,
    private val reminderScheduler: ReminderScheduler
) {
    private val gson = Gson()
    private val strListType = object : TypeToken<List<String>>() {}.type

    private val appAliases = mapOf(
        "yt" to "youtube",
        "wa" to "whatsapp",
        "wp" to "whatsapp",
        "insta" to "instagram",
        "ig" to "instagram",
        "fb" to "facebook",
        "calc" to "calculator",
        "cam" to "camera",
        "pics" to "photos",
        "gallery" to "album",
        "setting" to "settings",
        "browser" to "chrome",
        "msg" to "messages",
        "sms" to "messages",
        "call" to "phone",
        "dialer" to "phone",
        "music" to "spotify",
        "file manager" to "files"
    )

    suspend fun execute(action: JarvisAction, userConfirmed: Boolean = false): ActionExecutionResult {
        if (action is JarvisAction.CallContactByName && !userConfirmed) {
            val match = ContactsHelper.findByName(context, action.nameQuery)
                ?: return ActionExecutionResult.Failed(
                    if (!ContactsHelper.hasPermission(context))
                        "Grant optional Contacts permission in Settings to call contacts by name, or say the phone number."
                    else "No contact found matching \"${action.nameQuery}\"."
                )
            return ActionExecutionResult.NeedsConfirmation(buildConfirmation(JarvisAction.OpenDialer(match.phoneNumber, match.name)))
        }

        if (action.requiresConfirmation && !userConfirmed) {
            return ActionExecutionResult.NeedsConfirmation(buildConfirmation(action))
        }

        return try {
            when (action) {
                is JarvisAction.TellTime -> ActionExecutionResult.Executed("It is ${SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())}.")
                is JarvisAction.TellDate -> ActionExecutionResult.Executed("Today is ${SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())}.")
                is JarvisAction.TellBattery -> {
                    val snap = DeviceInfoHelper.getSnapshot(context)
                    ActionExecutionResult.Executed("Battery is at ${snap.batteryPercent}%, ${if (snap.isCharging) "charging" else "on battery"} (${snap.batteryTempC}°C).")
                }
                is JarvisAction.TellDeviceInfo -> ActionExecutionResult.Executed(DeviceInfoHelper.formatDeviceSummary(DeviceInfoHelper.getSnapshot(context)))
                is JarvisAction.DailyBriefing -> buildDailyBriefing()
                is JarvisAction.OpenCamera -> {
                    context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionExecutionResult.Executed("Opening camera!")
                }
                is JarvisAction.SetBrightness -> setBrightness(action.percent)
                is JarvisAction.SetRingerMode -> setRingerMode(action.mode)
                is JarvisAction.MediaControl -> sendMediaKey(action.command)
                is JarvisAction.OpenSystemPanel -> openSystemPanel(action.panel)

                is JarvisAction.TellSchedule -> {
                    val reminders = repository.getActiveReminders()
                    val tasks = repository.getPendingTasks()
                    val fmt = SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault())
                    val sb = StringBuilder()
                    if (reminders.isEmpty() && tasks.isEmpty()) sb.append("You have no upcoming reminders or pending tasks.")
                    else {
                        if (reminders.isNotEmpty()) {
                            sb.append("Upcoming reminders:\n")
                            reminders.take(5).forEach { sb.append("• ${it.title} (${fmt.format(Date(it.triggerAtMillis))})\n") }
                        }
                        if (tasks.isNotEmpty()) {
                            sb.append("Pending tasks:\n")
                            tasks.take(5).forEach { sb.append("• ${it.title} [${it.priority}]\n") }
                        }
                    }
                    val txt = sb.toString().trim()
                    ActionExecutionResult.Executed(if (reminders.isEmpty() && tasks.isEmpty()) txt else "You have ${reminders.size} reminders and ${tasks.size} pending tasks.", txt)
                }

                is JarvisAction.ListNotes -> ActionExecutionResult.Executed("Open Studio → Planner → Notes to browse your notes.")
                is JarvisAction.ListTasks -> {
                    val tasks = repository.getPendingTasks()
                    if (tasks.isEmpty()) ActionExecutionResult.Executed("All tasks are complete!")
                    else ActionExecutionResult.Executed("You have ${tasks.size} pending tasks.", "Pending tasks (${tasks.size}):\n" + tasks.take(8).joinToString("\n• ", prefix = "• ") { "${it.title} [${it.priority}]" })
                }
                is JarvisAction.ShowExpenses -> {
                    val startOfMonth = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis
                    val list = repository.getExpensesSince(startOfMonth)
                    val total = list.sumOf { it.amount }
                    val breakdown = list.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value }
                        .joinToString("\n") { "• ${it.key}: ₹${String.format(Locale.US, "%.0f", it.value)}" }
                    val text = if (list.isEmpty()) "No expenses logged this month." else "This month: ₹${String.format(Locale.US, "%.0f", total)} across ${list.size} entries.\n$breakdown"
                    ActionExecutionResult.Executed("You spent ${total.toInt()} rupees this month across ${list.size} entries.", text)
                }
                is JarvisAction.AddExpense -> {
                    repository.addExpense(action.title, action.amount, action.category)
                    ActionExecutionResult.Executed("Done! Logged ₹${action.amount.toInt()} for ${action.title} (${action.category}).")
                }
                is JarvisAction.ShowHabits -> {
                    val habits = repository.getAllHabits()
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    if (habits.isEmpty()) ActionExecutionResult.Executed("No habits yet. Add them in Studio → Life.")
                    else {
                        val done = habits.count { it.lastCompletedDay == today }
                        val lines = habits.joinToString("\n") { h -> "${if (h.lastCompletedDay == today) "✓" else "○"} ${h.name} (streak: ${h.streak}d)" }
                        ActionExecutionResult.Executed("$done of ${habits.size} habits done today.", "Today's Habits ($done/${habits.size}):\n$lines")
                    }
                }
                is JarvisAction.CheckInHabit -> {
                    val habit = repository.getAllHabits().firstOrNull { it.name.lowercase().contains(action.habitName.lowercase()) }
                        ?: return ActionExecutionResult.Failed("Habit \"${action.habitName}\" not found.")
                    repository.checkInHabit(habit)
                    ActionExecutionResult.Executed("Awesome! Marked \"${habit.name}\" complete.")
                }
                is JarvisAction.SummarizeNotifications -> {
                    val notifs = repository.getRecentNotifications()
                    if (notifs.isEmpty()) ActionExecutionResult.Executed("No recent notifications captured. Enable Notification Access in Settings.")
                    else ActionExecutionResult.Executed(
                        "You have ${notifs.size} recent notifications. Latest is from ${notifs.first().appName}.",
                        "Recent Notifications (${notifs.size}):\n" + notifs.take(6).joinToString("\n") { "• [${it.appName}] ${it.title}: ${it.text}" }
                    )
                }
                is JarvisAction.RunRoutineByTrigger -> {
                    val routine = repository.getEnabledRoutines().firstOrNull { it.triggerPhrase.equals(action.triggerPhrase, ignoreCase = true) }
                        ?: return ActionExecutionResult.Failed("No enabled routine for \"${action.triggerPhrase}\".")
                    val steps = runCatching { gson.fromJson<List<String>>(routine.stepsJson, strListType) }.getOrDefault(emptyList())
                    val outs = steps.map { executeRoutineStep(it) }
                    repository.markRoutineRun(routine.id)
                    ActionExecutionResult.Executed("Routine ${routine.name} done! " + outs.take(2).joinToString(" "), "Routine \"${routine.name}\":\n• " + outs.joinToString("\n• "))
                }
                is JarvisAction.RequestDocumentSummary -> ActionExecutionResult.Executed("Opening document picker for offline summary.", "Opening local document picker…", triggerDocPicker = true)
                is JarvisAction.Calculate -> when (val res = MathEvaluator.evaluate(action.expression)) {
                    is MathEvaluator.EvalResult.Success -> ActionExecutionResult.Executed("That's ${res.formatted}.", "${res.normalizedExpression} = ${res.formatted}")
                    is MathEvaluator.EvalResult.Failure -> ActionExecutionResult.Failed(res.reason)
                }
                is JarvisAction.SetFlashlight -> setFlashlight(action.enabled)
                is JarvisAction.AdjustVolume -> adjustVolume(action.mode, action.percent, action.streamType)
                is JarvisAction.OpenApp -> openAppByName(action.appQuery)
                is JarvisAction.CreateNote -> {
                    repository.addNote(action.title, action.content)
                    ActionExecutionResult.Executed("Got it, note saved: ${action.content}")
                }
                is JarvisAction.CreateTask -> {
                    repository.addTask(action.title, action.priority)
                    ActionExecutionResult.Executed("Added task: ${action.title}.")
                }
                is JarvisAction.CreateReminder -> {
                    val id = repository.addReminder(action.title, action.triggerAtMillis)
                    val exact = reminderScheduler.schedule(id, action.title, action.triggerAtMillis)
                    val fmt = SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault())
                    ActionExecutionResult.Executed("Reminder set for ${fmt.format(Date(action.triggerAtMillis))}: ${action.title}." + if (exact) "" else " (approx)")
                }
                is JarvisAction.SetAlarm -> {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, action.hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                        putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        ActionExecutionResult.Executed("Opening Clock for an alarm at %02d:%02d.".format(action.hour, action.minute))
                    } else ActionExecutionResult.Failed("No Clock app available.")
                }
                is JarvisAction.SetTimer -> {
                    val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
                        putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        ActionExecutionResult.Executed("Timer set for ${action.seconds} seconds!")
                    } else {
                        val id = repository.addReminder(action.label, System.currentTimeMillis() + action.seconds * 1000L)
                        reminderScheduler.schedule(id, action.label, System.currentTimeMillis() + action.seconds * 1000L)
                        ActionExecutionResult.Executed("Local reminder timer set for ${action.seconds} seconds.")
                    }
                }
                is JarvisAction.OpenDialer -> {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(action.phoneNumber)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionExecutionResult.Executed("Opening dialer for ${action.contactLabel ?: action.phoneNumber}.")
                }
                is JarvisAction.CallContactByName -> ActionExecutionResult.Failed("Contact lookup requires confirmation.")
                is JarvisAction.OpenMessageComposer -> {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(action.recipient)}")).putExtra("sms_body", action.body).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionExecutionResult.Executed("SMS composer opened. Nothing sent yet.")
                }
                is JarvisAction.OpenWhatsAppComposer -> {
                    val clean = action.recipient.replace(Regex("""[^\d+]"""), "").removePrefix("+")
                    val url = "https://wa.me/$clean?text=${Uri.encode(action.body)}"
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionExecutionResult.Executed("Opening WhatsApp draft. Tap send when ready.")
                }
                is JarvisAction.OpenEmailComposer -> {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(action.to)}")).apply {
                        putExtra(Intent.EXTRA_SUBJECT, action.subject)
                        putExtra(Intent.EXTRA_TEXT, action.body)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    ActionExecutionResult.Executed("Email composer opened for ${action.to}.")
                }
                is JarvisAction.OpenBrowser -> {
                    val uri = Uri.parse(action.url)
                    if (uri.scheme?.lowercase() !in setOf("http", "https")) return ActionExecutionResult.Failed("Blocked unsafe URL scheme.")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionExecutionResult.Executed("Opening browser.")
                }
                is JarvisAction.SearchWeb -> {
                    val url = if (action.youtube) "https://www.youtube.com/results?search_query=${Uri.encode(action.query)}"
                    else "https://www.google.com/search?q=${Uri.encode(action.query)}"
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionExecutionResult.Executed(if (action.youtube) "Searching YouTube for ${action.query}." else "Searching web for ${action.query}.")
                }
                is JarvisAction.OpenNavigation -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(action.destination)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        ActionExecutionResult.Executed("Opening maps for ${action.destination}.")
                    } else ActionExecutionResult.Failed("No navigation app found.")
                }
                is JarvisAction.SaveMemorySuggestion -> {
                    repository.saveMemory(action.key, action.value, category = "preference")
                    ActionExecutionResult.Executed("Remembered! I'll keep that in mind.")
                }
            }
        } catch (e: SecurityException) {
            ActionExecutionResult.Failed("Permission denied by Android: ${e.message}")
        } catch (e: Exception) {
            ActionExecutionResult.Failed("Couldn't complete action: ${e.message ?: "Unknown error"}")
        }
    }

    private fun setBrightness(percent: Int): ActionExecutionResult {
        if (!Settings.System.canWrite(context)) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return ActionExecutionResult.Executed("Please allow Modify System Settings for JARVIS so I can adjust screen brightness.")
        }
        val value = ((percent.coerceIn(5, 100) / 100f) * 255f).toInt().coerceIn(10, 255)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return ActionExecutionResult.Executed("Screen brightness set to $percent percent.")
    }

    private fun setRingerMode(target: RingerTarget): ActionExecutionResult {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (target == RingerTarget.SILENT && !nm.isNotificationPolicyAccessGranted) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return ActionExecutionResult.Executed("Grant Do Not Disturb access so I can switch the phone to Silent mode.")
        }
        val mode = when (target) {
            RingerTarget.SILENT -> AudioManager.RINGER_MODE_SILENT
            RingerTarget.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            RingerTarget.NORMAL -> AudioManager.RINGER_MODE_NORMAL
        }
        audio.ringerMode = mode
        return ActionExecutionResult.Executed("Phone switched to ${target.name.lowercase()} mode.")
    }

    private fun sendMediaKey(command: MediaCommand): ActionExecutionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (command) {
            MediaCommand.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            MediaCommand.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaCommand.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaCommand.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaCommand.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        val msg = when (command) {
            MediaCommand.NEXT -> "Skipped to the next track!"
            MediaCommand.PREVIOUS -> "Going back to the previous track."
            MediaCommand.PAUSE -> "Music paused."
            MediaCommand.PLAY -> "Resuming playback!"
            MediaCommand.PLAY_PAUSE -> "Toggled playback."
        }
        return ActionExecutionResult.Executed(msg)
    }

    private fun openSystemPanel(panel: SystemPanel): ActionExecutionResult {
        val intent = when (panel) {
            SystemPanel.WIFI -> Intent(Settings.Panel.ACTION_WIFI)
            SystemPanel.INTERNET -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            SystemPanel.SOUND -> Intent(Settings.Panel.ACTION_VOLUME)
            SystemPanel.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            SystemPanel.AIRPLANE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            SystemPanel.HOTSPOT -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            SystemPanel.DISPLAY -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            SystemPanel.BATTERY -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            SystemPanel.APPS -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
            SystemPanel.LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            SystemPanel.DND -> Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)
            SystemPanel.SETTINGS -> Intent(Settings.ACTION_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return ActionExecutionResult.Executed("Opening ${panel.name.lowercase().replace('_', ' ')} settings.")
    }

    private suspend fun buildDailyBriefing(): ActionExecutionResult {
        val snap = DeviceInfoHelper.getSnapshot(context)
        val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
        val dateStr = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
        val reminders = repository.getActiveReminders()
        val tasks = repository.getPendingTasks()
        val habits = repository.getAllHabits()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val pendingHabits = habits.count { it.lastCompletedDay != today }
        val startOfDay = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis
        val spentToday = repository.getExpensesSince(startOfDay).sumOf { it.amount }.toInt()
        val notifs = repository.getRecentNotifications().size
        val display = "☀️ Daily Briefing — $dateStr, $timeStr\n\n• Battery: ${snap.batteryPercent}% (${snap.batteryTempC}°C)\n• RAM Free: ${snap.availableRamMb} MB • Thermal: ${snap.thermalLabel}\n• Reminders: ${reminders.size} upcoming\n• Tasks: ${tasks.size} pending\n• Habits left: $pendingHabits/${habits.size}\n• Spent today: ₹$spentToday" +
            if (notifs > 0) "\n• Notifications: $notifs captured" else ""
        val spoken = "Hey! It's $timeStr on $dateStr. Battery is ${snap.batteryPercent} percent. You've got ${reminders.size} reminders, ${tasks.size} tasks, and $pendingHabits habits left today."
        return ActionExecutionResult.Executed(spoken, display)
    }

    private suspend fun executeRoutineStep(step: String): String = when (step.uppercase()) {
        "BRIEFING" -> (buildDailyBriefing() as? ActionExecutionResult.Executed)?.spokenReply ?: "Briefing ready"
        "TIME" -> "Time: ${SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())}"
        "BATTERY" -> "Battery: ${DeviceInfoHelper.getSnapshot(context).batteryPercent}%"
        "TORCH_ON" -> runCatching { (setFlashlight(true) as? ActionExecutionResult.Executed)?.spokenReply ?: "Torch on" }.getOrDefault("Torch unavailable")
        "TORCH_OFF" -> runCatching { (setFlashlight(false) as? ActionExecutionResult.Executed)?.spokenReply ?: "Torch off" }.getOrDefault("Torch off")
        "VOL_MUTE" -> (adjustVolume(VolumeMode.MUTE, null, VolumeStream.MEDIA) as? ActionExecutionResult.Executed)?.spokenReply ?: "Muted"
        "VOL_20" -> (adjustVolume(VolumeMode.SET_PERCENT, 20, VolumeStream.MEDIA) as? ActionExecutionResult.Executed)?.spokenReply ?: "Volume 20%"
        "VOL_50" -> (adjustVolume(VolumeMode.SET_PERCENT, 50, VolumeStream.MEDIA) as? ActionExecutionResult.Executed)?.spokenReply ?: "Volume 50%"
        "TASKS" -> "Pending tasks: ${repository.getPendingTasks().size}"
        else -> "Skipped: $step"
    }

    private fun buildConfirmation(action: JarvisAction): PendingConfirmation = when (action) {
        is JarvisAction.OpenDialer -> PendingConfirmation(
            action = action,
            summary = if (action.contactLabel != null) "Open Phone Dialer for ${action.contactLabel} (${action.phoneNumber})" else "Open Phone Dialer with ${action.phoneNumber}",
            warning = "JARVIS only opens the dialer; it never places calls automatically."
        )
        is JarvisAction.OpenMessageComposer -> PendingConfirmation(action = action, summary = "Open SMS to ${action.recipient}:\n\"${action.body}\"", warning = "Nothing is sent until you tap Send.")
        is JarvisAction.OpenWhatsAppComposer -> PendingConfirmation(action = action, summary = "Open WhatsApp draft to ${action.recipient}:\n\"${action.body}\"", warning = "Nothing is sent automatically.")
        is JarvisAction.OpenEmailComposer -> PendingConfirmation(action = action, summary = "Open Email draft to ${action.to}\nSubject: ${action.subject}", warning = "Nothing is sent automatically.")
        is JarvisAction.OpenBrowser -> PendingConfirmation(action = action, summary = "Open browser:\n${action.url}", warning = "JARVIS itself has NO internet permission.")
        is JarvisAction.SearchWeb -> PendingConfirmation(action = action, summary = "${if (action.youtube) "Search YouTube" else "Search Google"} for:\n\"${action.query}\"", warning = "Opens external browser/YouTube app.")
        is JarvisAction.OpenNavigation -> PendingConfirmation(action = action, summary = "Open Maps to:\n${action.destination}", warning = "Confirm to launch navigation.")
        is JarvisAction.SaveMemorySuggestion -> PendingConfirmation(action = action, summary = "Remember locally:\n\"${action.value}\"", warning = "Delete anytime in Studio → Planner.")
        else -> PendingConfirmation(action = action, summary = action.actionLabel, warning = "Please confirm.")
    }

    private fun setFlashlight(enabled: Boolean): ActionExecutionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: return ActionExecutionResult.Failed("No rear flash found.")
        cm.setTorchMode(cameraId, enabled)
        return ActionExecutionResult.Executed(if (enabled) "Flashlight on!" else "Flashlight off!")
    }

    private fun adjustVolume(mode: VolumeMode, percent: Int?, stream: VolumeStream): ActionExecutionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val androidStream = when (stream) {
            VolumeStream.MEDIA -> AudioManager.STREAM_MUSIC
            VolumeStream.RING -> AudioManager.STREAM_RING
            VolumeStream.ALARM -> AudioManager.STREAM_ALARM
        }
        val max = audio.getStreamMaxVolume(androidStream).coerceAtLeast(1)
        when (mode) {
            VolumeMode.UP -> audio.adjustStreamVolume(androidStream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            VolumeMode.DOWN -> audio.adjustStreamVolume(androidStream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            VolumeMode.MUTE -> audio.adjustStreamVolume(androidStream, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            VolumeMode.UNMUTE -> audio.adjustStreamVolume(androidStream, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            VolumeMode.MAX -> audio.setStreamVolume(androidStream, max, AudioManager.FLAG_SHOW_UI)
            VolumeMode.SET_PERCENT -> audio.setStreamVolume(androidStream, ((percent ?: 50) / 100f * max).toInt().coerceIn(0, max), AudioManager.FLAG_SHOW_UI)
        }
        val pct = (audio.getStreamVolume(androidStream) * 100) / max
        return ActionExecutionResult.Executed("${stream.name.lowercase().replaceFirstChar { it.uppercase() }} volume is now $pct percent.")
    }

    private fun openAppByName(rawQuery: String): ActionExecutionResult {
        val pm = context.packageManager
        val base = rawQuery.lowercase().trim()
        val normalized = appAliases[base] ?: base
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val match = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == normalized }
            ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(normalized) }
            ?: apps.firstOrNull { normalized.contains(it.loadLabel(pm).toString().lowercase()) }
            ?: return ActionExecutionResult.Failed("Couldn't find an installed app matching \"$rawQuery\".")
        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return ActionExecutionResult.Failed("Cannot launch ${match.loadLabel(pm)}.")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return ActionExecutionResult.Executed("Opening ${match.loadLabel(pm)}!")
    }
}
