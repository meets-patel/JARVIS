package com.meetpatel.jarvis.commands

enum class ActionRisk { SAFE, SENSITIVE }

/**
 * Strictly allowlisted actions that JARVIS can execute.
 * Model-generated text is NEVER executed directly — only validated instances
 * produced by CommandRouter or explicitly confirmed by the user.
 */
sealed class JarvisAction(
    val actionId: String,
    val actionLabel: String,
    val risk: ActionRisk = ActionRisk.SAFE,
    val requiresConfirmation: Boolean = risk == ActionRisk.SENSITIVE
) {
    data object TellTime : JarvisAction("tell_time", "Tell Time")
    data object TellDate : JarvisAction("tell_date", "Tell Date")
    data object TellBattery : JarvisAction("tell_battery", "Check Battery")
    data object TellDeviceInfo : JarvisAction("tell_device_info", "Device Information")
    data object TellSchedule : JarvisAction("tell_schedule", "Daily Schedule")
    data object DailyBriefing : JarvisAction("daily_briefing", "Daily Briefing")
    data object ListNotes : JarvisAction("list_notes", "List Notes")
    data object ListTasks : JarvisAction("list_tasks", "List Tasks")
    data object ShowExpenses : JarvisAction("show_expenses", "Expense Summary")
    data object ShowHabits : JarvisAction("show_habits", "Habits Status")
    data object SummarizeNotifications : JarvisAction("summarize_notifications", "Summarize Notifications")
    data object RequestDocumentSummary : JarvisAction("summarize_doc", "Summarize Document")

    data class Calculate(val expression: String) : JarvisAction("calculate", "Calculate Expression")
    data class SetFlashlight(val enabled: Boolean) :
        JarvisAction("flashlight", if (enabled) "Turn Flashlight On" else "Turn Flashlight Off")

    data class AdjustVolume(val mode: VolumeMode, val percent: Int? = null) :
        JarvisAction("volume", "Adjust Media Volume")

    data class OpenApp(val appQuery: String) : JarvisAction("open_app", "Open App")
    data class CreateNote(val title: String, val content: String) : JarvisAction("create_note", "Save Note")
    data class CreateTask(val title: String, val priority: String = "NORMAL") : JarvisAction("create_task", "Add Task")
    data class CreateReminder(val title: String, val triggerAtMillis: Long) : JarvisAction("create_reminder", "Set Reminder")
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : JarvisAction("set_alarm", "Set Alarm")
    data class SetTimer(val seconds: Int, val label: String) : JarvisAction("set_timer", "Set Timer")

    // v2.0 Productivity & Automation actions
    data class AddExpense(val title: String, val amount: Double, val category: String) :
        JarvisAction("add_expense", "Log Expense")

    data class CheckInHabit(val habitName: String) : JarvisAction("checkin_habit", "Complete Habit")
    data class RunRoutineByTrigger(val triggerPhrase: String) : JarvisAction("run_routine", "Run Routine")

    // Sensitive actions ALWAYS require explicit user confirmation before launching
    data class OpenDialer(val phoneNumber: String, val contactLabel: String? = null) :
        JarvisAction("open_dialer", "Open Phone Dialer", ActionRisk.SENSITIVE)

    data class CallContactByName(val nameQuery: String) :
        JarvisAction("call_contact", "Lookup & Dial Contact", ActionRisk.SENSITIVE)

    data class OpenMessageComposer(val recipient: String, val body: String) :
        JarvisAction("open_sms", "Open Message Composer", ActionRisk.SENSITIVE)

    data class OpenBrowser(val url: String) :
        JarvisAction("open_browser", "Open Web Browser", ActionRisk.SENSITIVE)

    data class OpenNavigation(val destination: String) :
        JarvisAction("open_navigation", "Open Navigation", ActionRisk.SENSITIVE)

    data class SaveMemorySuggestion(val key: String, val value: String) :
        JarvisAction("save_memory", "Save to Local Memory", ActionRisk.SENSITIVE)
}

enum class VolumeMode { UP, DOWN, MUTE, UNMUTE, MAX, SET_PERCENT }

data class PendingConfirmation(
    val id: String = java.util.UUID.randomUUID().toString(),
    val action: JarvisAction,
    val summary: String,
    val warning: String
)

sealed class ActionExecutionResult {
    data class Executed(
        val spokenReply: String,
        val displayText: String = spokenReply,
        val triggerDocPicker: Boolean = false
    ) : ActionExecutionResult()

    data class NeedsConfirmation(val confirmation: PendingConfirmation) : ActionExecutionResult()
    data class Failed(val message: String) : ActionExecutionResult()
}
