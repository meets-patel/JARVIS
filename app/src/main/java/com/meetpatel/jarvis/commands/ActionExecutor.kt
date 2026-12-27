package com.meetpatel.jarvis.commands

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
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

    suspend fun execute(action: JarvisAction, userConfirmed: Boolean = false): ActionExecutionResult {
        // Resolve contact name safely BEFORE showing confirmation dialog
        if (action is JarvisAction.CallContactByName && !userConfirmed) {
            val match = ContactsHelper.findByName(context, action.nameQuery)
                ?: return ActionExecutionResult.Failed(
                    if (!ContactsHelper.hasPermission(context))
                        "Grant optional Contacts permission in Settings to call contacts by name, or say the phone number."
                    else "No contact found matching \"${action.nameQuery}\"."
                )
            val dialAction = JarvisAction.OpenDialer(match.phoneNumber, contactLabel = match.name)
            return ActionExecutionResult.NeedsConfirmation(buildConfirmation(dialAction))
        }

        if (action.requiresConfirmation && !userConfirmed) {
            return ActionExecutionResult.NeedsConfirmation(buildConfirmation(action))
        }

        return try {
            when (action) {
                is JarvisAction.TellTime -> {
                    val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
                    ActionExecutionResult.Executed("It is ${fmt.format(Date())}, sir.")
                }

                is JarvisAction.TellDate -> {
                    val fmt = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
                    ActionExecutionResult.Executed("Today is ${fmt.format(Date())}, sir.")
                }

                is JarvisAction.TellBattery -> {
                    val snap = DeviceInfoHelper.getSnapshot(context)
                    val state = if (snap.isCharging) "charging" else "on battery"
                    ActionExecutionResult.Executed("Battery is at ${snap.batteryPercent}%, $state (${snap.batteryTempC}°C).")
                }

                is JarvisAction.TellDeviceInfo -> {
                    ActionExecutionResult.Executed(DeviceInfoHelper.formatDeviceSummary(DeviceInfoHelper.getSnapshot(context)))
                }

                is JarvisAction.DailyBriefing -> buildDailyBriefing()

                is JarvisAction.TellSchedule -> {
                    val reminders = repository.getActiveReminders()
                    val tasks = repository.getPendingTasks()
                    val fmt = SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault())
                    val sb = StringBuilder()
                    if (reminders.isEmpty() && tasks.isEmpty()) {
                        sb.append("You have no upcoming reminders or pending tasks, sir.")
                    } else {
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
                    val spoken = if (reminders.isEmpty() && tasks.isEmpty()) txt else "You have ${reminders.size} reminders and ${tasks.size} pending tasks."
                    ActionExecutionResult.Executed(spoken, txt)
                }

                is JarvisAction.ListNotes -> ActionExecutionResult.Executed(
                    "Open Studio → Planner to browse your notes, sir.",
                    "Open Studio → Planner → Notes to browse, pin, or edit your saved notes."
                )

                is JarvisAction.ListTasks -> {
                    val tasks = repository.getPendingTasks()
                    if (tasks.isEmpty()) ActionExecutionResult.Executed("All tasks are complete, sir.")
                    else ActionExecutionResult.Executed(
                        "You have ${tasks.size} pending tasks.",
                        "Pending tasks (${tasks.size}):\n" + tasks.take(8).joinToString("\n• ", prefix = "• ") { "${it.title} [${it.priority}]" }
                    )
                }

                is JarvisAction.ShowExpenses -> {
                    val startOfMonth = Calendar.getInstance().apply {
                        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                    }.timeInMillis
                    val list = repository.getExpensesSince(startOfMonth)
                    val total = list.sumOf { it.amount }
                    val byCat = list.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }
                    val breakdown = byCat.entries.sortedByDescending { it.value }
                        .joinToString("\n") { "• ${it.key}: ₹${String.format(Locale.US, "%.0f", it.value)}" }
                    val text = if (list.isEmpty()) "No expenses logged this month."
                    else "This month: ₹${String.format(Locale.US, "%.0f", total)} across ${list.size} entries.\n$breakdown"
                    ActionExecutionResult.Executed(
                        spokenReply = "You have spent ${total.toInt()} rupees this month across ${list.size} entries.",
                        displayText = text
                    )
                }

                is JarvisAction.AddExpense -> {
                    repository.addExpense(action.title, action.amount, action.category)
                    ActionExecutionResult.Executed(
                        "Logged ₹${action.amount.toInt()} for ${action.title} under ${action.category}.",
                        "Expense saved: ₹${String.format(Locale.US, "%.2f", action.amount)} · ${action.title} [${action.category}]"
                    )
                }

                is JarvisAction.ShowHabits -> {
                    val habits = repository.getAllHabits()
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    if (habits.isEmpty()) ActionExecutionResult.Executed("No habits tracked yet. Add habits in Studio → Life.")
                    else {
                        val lines = habits.joinToString("\n") { h ->
                            val mark = if (h.lastCompletedDay == today) "✓" else "○"
                            "$mark ${h.name} (streak: ${h.streak}d)"
                        }
                        val doneCount = habits.count { it.lastCompletedDay == today }
                        ActionExecutionResult.Executed(
                            "$doneCount of ${habits.size} habits completed today.",
                            "Today's Habits ($doneCount/${habits.size}):\n$lines"
                        )
                    }
                }

                is JarvisAction.CheckInHabit -> {
                    val habit = repository.getAllHabits().firstOrNull {
                        it.name.lowercase().contains(action.habitName.lowercase())
                    } ?: return ActionExecutionResult.Failed("Habit \"${action.habitName}\" not found. Add it in Studio → Life.")
                    repository.checkInHabit(habit)
                    ActionExecutionResult.Executed("Marked habit \"${habit.name}\" complete! Great consistency, sir.")
                }

                is JarvisAction.SummarizeNotifications -> {
                    val notifs = repository.getRecentNotifications()
                    if (notifs.isEmpty()) {
                        ActionExecutionResult.Executed("No recent notifications captured. Enable Notification Access in Settings → Integrations.")
                    } else {
                        val top = notifs.take(6).joinToString("\n") { "• [${it.appName}] ${it.title}: ${it.text}" }
                        ActionExecutionResult.Executed(
                            "You have ${notifs.size} recent notifications captured locally. Latest is from ${notifs.first().appName}.",
                            "Recent Notifications (${notifs.size}):\n$top"
                        )
                    }
                }

                is JarvisAction.RunRoutineByTrigger -> {
                    val routine = repository.getEnabledRoutines().firstOrNull {
                        it.triggerPhrase.equals(action.triggerPhrase, ignoreCase = true)
                    } ?: return ActionExecutionResult.Failed("No enabled routine for \"${action.triggerPhrase}\".")
                    val steps = runCatching { gson.fromJson<List<String>>(routine.stepsJson, strListType) }.getOrDefault(emptyList())
                    val outputs = mutableListOf<String>()
                    steps.forEach { step ->
                        val res = executeRoutineStep(step)
                        outputs.add(res)
                    }
                    repository.markRoutineRun(routine.id)
                    val joined = "Routine \"${routine.name}\" complete:\n" + outputs.joinToString("\n• ", prefix = "• ")
                    ActionExecutionResult.Executed("Routine ${routine.name} complete. " + outputs.take(2).joinToString(" "), joined)
                }

                is JarvisAction.RequestDocumentSummary -> ActionExecutionResult.Executed(
                    "Opening document picker for offline summary.",
                    "Opening local document picker…",
                    triggerDocPicker = true
                )

                is JarvisAction.Calculate -> when (val res = MathEvaluator.evaluate(action.expression)) {
                    is MathEvaluator.EvalResult.Success -> ActionExecutionResult.Executed("The answer is ${res.formatted}.", "${res.normalizedExpression} = ${res.formatted}")
                    is MathEvaluator.EvalResult.Failure -> ActionExecutionResult.Failed(res.reason)
                }

                is JarvisAction.SetFlashlight -> setFlashlight(action.enabled)
                is JarvisAction.AdjustVolume -> adjustVolume(action.mode, action.percent)
                is JarvisAction.OpenApp -> openAppByName(action.appQuery)
                is JarvisAction.CreateNote -> {
                    repository.addNote(action.title, action.content)
                    ActionExecutionResult.Executed("Note saved locally: ${action.content}")
                }
                is JarvisAction.CreateTask -> {
                    repository.addTask(action.title, action.priority)
                    ActionExecutionResult.Executed("Task added: ${action.title} (${action.priority} priority).")
                }
                is JarvisAction.CreateReminder -> {
                    val id = repository.addReminder(action.title, action.triggerAtMillis)
                    val exact = reminderScheduler.schedule(id, action.title, action.triggerAtMillis)
                    val fmt = SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault())
                    ActionExecutionResult.Executed(
                        "Reminder set for ${fmt.format(Date(action.triggerAtMillis))}: ${action.title}." +
                            if (exact) "" else " (approximate timing)"
                    )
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
                        ActionExecutionResult.Executed("Opening Clock to set an alarm for %02d:%02d.".format(action.hour, action.minute))
                    } else ActionExecutionResult.Failed("No alarm app available.")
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
                        ActionExecutionResult.Executed("Timer requested for ${action.seconds} seconds.")
                    } else {
                        val id = repository.addReminder(action.label, System.currentTimeMillis() + action.seconds * 1000L)
                        reminderScheduler.schedule(id, action.label, System.currentTimeMillis() + action.seconds * 1000L)
                        ActionExecutionResult.Executed("Set a local reminder for ${action.seconds} seconds.")
                    }
                }
                is JarvisAction.OpenDialer -> {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(action.phoneNumber)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionExecutionResult.Executed("Opening dialer for ${action.contactLabel ?: action.phoneNumber}. Tap call when ready.")
                }
                is JarvisAction.CallContactByName -> ActionExecutionResult.Failed("Use contact lookup confirmation first.")
                is JarvisAction.OpenMessageComposer -> {
                    context.startActivity(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(action.recipient)}"))
                            .putExtra("sms_body", action.body)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    ActionExecutionResult.Executed("Opening SMS composer for ${action.recipient}. Nothing has been sent.")
                }
                is JarvisAction.OpenBrowser -> {
                    val uri = Uri.parse(action.url)
                    val scheme = uri.scheme?.lowercase()
                    if (scheme != "http" && scheme != "https") return ActionExecutionResult.Failed("Blocked unsafe URL scheme.")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionExecutionResult.Executed("Opening browser to ${action.url}.")
                }
                is JarvisAction.OpenNavigation -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(action.destination)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        ActionExecutionResult.Executed("Opening navigation for ${action.destination}.")
                    } else ActionExecutionResult.Failed("No navigation app found.")
                }
                is JarvisAction.SaveMemorySuggestion -> {
                    repository.saveMemory(action.key, action.value, category = "preference")
                    ActionExecutionResult.Executed("Saved to local memory: \"${action.value}\".")
                }
            }
        } catch (e: SecurityException) {
            ActionExecutionResult.Failed("Permission denied: ${e.message}")
        } catch (e: Exception) {
            ActionExecutionResult.Failed("Action failed: ${e.message ?: "Unknown error"}")
        }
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
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        }.timeInMillis
        val spentToday = repository.getExpensesSince(startOfDay).sumOf { it.amount }.toInt()
        val notifs = repository.getRecentNotifications().size

        val display = buildString {
            append("☀️ Daily Briefing — $dateStr, $timeStr\n\n")
            append("• Battery: ${snap.batteryPercent}% (${if (snap.isCharging) "charging" else "on battery"}, ${snap.batteryTempC}°C)\n")
            append("• RAM Free: ${snap.availableRamMb} MB • Thermal: ${snap.thermalLabel}\n")
            append("• Reminders: ${reminders.size} upcoming\n")
            append("• Tasks: ${tasks.size} pending\n")
            append("• Habits left today: $pendingHabits of ${habits.size}\n")
            append("• Spent today: ₹$spentToday\n")
            if (notifs > 0) append("• Recent notifications captured: $notifs")
        }
        val spoken = "Good day, sir. It is $timeStr on $dateStr. Battery is ${snap.batteryPercent} percent. " +
            "You have ${reminders.size} reminders, ${tasks.size} pending tasks, and $pendingHabits habits left today."
        return ActionExecutionResult.Executed(spoken, display)
    }

    private suspend fun executeRoutineStep(step: String): String = when (step.uppercase()) {
        "BRIEFING" -> (buildDailyBriefing() as? ActionExecutionResult.Executed)?.spokenReply ?: "Briefing ready"
        "TIME" -> "Time: ${SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())}"
        "BATTERY" -> "Battery: ${DeviceInfoHelper.getSnapshot(context).batteryPercent}%"
        "TORCH_ON" -> runCatching { (setFlashlight(true) as? ActionExecutionResult.Executed)?.spokenReply ?: "Torch on" }.getOrDefault("Torch unavailable")
        "TORCH_OFF" -> runCatching { (setFlashlight(false) as? ActionExecutionResult.Executed)?.spokenReply ?: "Torch off" }.getOrDefault("Torch off")
        "VOL_MUTE" -> (adjustVolume(VolumeMode.MUTE, null) as? ActionExecutionResult.Executed)?.spokenReply ?: "Muted"
        "VOL_20" -> (adjustVolume(VolumeMode.SET_PERCENT, 20) as? ActionExecutionResult.Executed)?.spokenReply ?: "Volume 20%"
        "VOL_50" -> (adjustVolume(VolumeMode.SET_PERCENT, 50) as? ActionExecutionResult.Executed)?.spokenReply ?: "Volume 50%"
        "TASKS" -> "Pending tasks: ${repository.getPendingTasks().size}"
        else -> "Skipped unknown step: $step"
    }

    private fun buildConfirmation(action: JarvisAction): PendingConfirmation = when (action) {
        is JarvisAction.OpenDialer -> PendingConfirmation(
            action = action,
            summary = if (action.contactLabel != null) {
                "Open Phone Dialer for ${action.contactLabel} (${action.phoneNumber})"
            } else {
                "Open Phone Dialer with number ${action.phoneNumber}"
            },
            warning = "JARVIS only opens the dialer; it never places calls automatically."
        )
        is JarvisAction.OpenMessageComposer -> PendingConfirmation(
            action = action,
            summary = "Open SMS composer to ${action.recipient}:\n\"${action.body}\"",
            warning = "JARVIS never sends messages automatically."
        )
        is JarvisAction.OpenBrowser -> PendingConfirmation(
            action = action,
            summary = "Open external browser:\n${action.url}",
            warning = "JARVIS has NO internet permission and only hands links off after confirmation."
        )
        is JarvisAction.OpenNavigation -> PendingConfirmation(
            action = action,
            summary = "Open Maps / Navigation to:\n${action.destination}",
            warning = "Confirm to launch your navigation app."
        )
        is JarvisAction.SaveMemorySuggestion -> PendingConfirmation(
            action = action,
            summary = "Save this fact to your private local memory?\n\"${action.value}\"",
            warning = "Manage or delete saved memories anytime in Studio → Planner."
        )
        else -> PendingConfirmation(action = action, summary = action.actionLabel, warning = "Please confirm this action.")
    }

    private fun setFlashlight(enabled: Boolean): ActionExecutionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: return ActionExecutionResult.Failed("No rear camera flash found.")
        cm.setTorchMode(cameraId, enabled)
        return ActionExecutionResult.Executed(if (enabled) "Flashlight turned on." else "Flashlight turned off.")
    }

    private fun adjustVolume(mode: VolumeMode, percent: Int?): ActionExecutionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        when (mode) {
            VolumeMode.UP -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            VolumeMode.DOWN -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            VolumeMode.MUTE -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            VolumeMode.UNMUTE -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            VolumeMode.MAX -> audio.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
            VolumeMode.SET_PERCENT -> audio.setStreamVolume(AudioManager.STREAM_MUSIC, ((percent ?: 50) / 100f * max).toInt().coerceIn(0, max), AudioManager.FLAG_SHOW_UI)
        }
        val pct = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
        return ActionExecutionResult.Executed("Media volume is now $pct percent.")
    }

    private fun openAppByName(query: String): ActionExecutionResult {
        val pm = context.packageManager
        val normalized = query.lowercase().trim()
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val match = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == normalized }
            ?: apps.firstOrNull {
                val label = it.loadLabel(pm).toString().lowercase()
                label.contains(normalized) || normalized.contains(label)
            } ?: return ActionExecutionResult.Failed("Couldn't find an installed app matching \"$query\".")
        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return ActionExecutionResult.Failed("Cannot launch ${match.loadLabel(pm)}.")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return ActionExecutionResult.Executed("Opening ${match.loadLabel(pm)}, sir.")
    }
}
