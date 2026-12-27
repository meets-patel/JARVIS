package com.meetpatel.jarvis.commands

import com.meetpatel.jarvis.core.MathEvaluator
import java.util.Calendar

/**
 * Deterministic multilingual intent parser (English, Hindi, Gujarati, Hinglish/Gujlish).
 * Supports custom wake phrases, expenses, habits, daily briefing, notification summaries,
 * routines, and contact lookup in addition to all v1 commands.
 */
object CommandRouter {

    private val defaultWakePrefixes = listOf(
        "hey jarvis", "hi jarvis", "hello jarvis", "ok jarvis", "okay jarvis", "jarvis",
        "हे जार्विस", "सुनो जार्विस", "जार्विस",
        "હે જાર્વિસ", "જાર્વિસ"
    )

    data class WakeParseResult(
        val detected: Boolean,
        val trailingCommand: String
    )

    fun parseWakePhrase(raw: String, extraPhrases: List<String> = emptyList()): WakeParseResult {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase()
        val allPrefixes = (extraPhrases.map { it.trim().lowercase() }.filter { it.length >= 3 } + defaultWakePrefixes)
            .distinct()
            .sortedByDescending { it.length }

        for (prefix in allPrefixes) {
            if (lower == prefix) return WakeParseResult(detected = true, trailingCommand = "")
            if (lower.startsWith("$prefix ") || lower.startsWith("$prefix,") || lower.startsWith("$prefix.")) {
                val rest = trimmed.substring(prefix.length).trimStart(',', '.', ' ', ':', '-', '!')
                return WakeParseResult(detected = true, trailingCommand = rest)
            }
            val idx = lower.indexOf(prefix)
            if (idx in 1..12 && (lower[idx - 1].isWhitespace() || lower[idx - 1] == ',')) {
                val rest = trimmed.substring(idx + prefix.length).trimStart(',', '.', ' ', ':', '-', '!')
                return WakeParseResult(detected = true, trailingCommand = rest)
            }
        }
        return WakeParseResult(detected = false, trailingCommand = trimmed)
    }

    fun route(
        rawInput: String,
        nowMillis: Long = System.currentTimeMillis(),
        customWakePhrases: List<String> = emptyList(),
        routineTriggers: List<String> = emptyList()
    ): JarvisAction? {
        val stripped = parseWakePhrase(rawInput, customWakePhrases).let {
            if (it.detected && it.trailingCommand.isNotBlank()) it.trailingCommand else rawInput.trim()
        }
        val text = stripped.trim()
        val lower = text.lowercase()
        if (text.isEmpty()) return null

        // 0. Custom / Built-in Routines
        val matchedRoutine = routineTriggers.firstOrNull { trig ->
            trig.isNotBlank() && (lower == trig.lowercase() || lower.startsWith(trig.lowercase()))
        }
        if (matchedRoutine != null) {
            return JarvisAction.RunRoutineByTrigger(matchedRoutine.lowercase())
        }
        if (matchesAny(lower, "good morning", "morning briefing", "daily briefing", "start my day", "subah ki briefing")) {
            return JarvisAction.DailyBriefing
        }

        // 1. Notifications summary
        if (matchesAny(lower, "notifications", "any new message", "important message", "unread message", "koi message aaya", "read notifications")) {
            return JarvisAction.SummarizeNotifications
        }

        // 2. Time / Date / Battery / Device Info
        if (matchesAny(lower, "what time", "current time", "tell me the time", "time is it", "time please",
                "kitne baje", "samay kya", "time kya", "समय क्या", "कितने बजे", "સમય શું", "કેટલા વાગ્યા") || lower == "time"
        ) return JarvisAction.TellTime

        if (matchesAny(lower, "what date", "today's date", "todays date", "what day", "current date",
                "aaj ki tarikh", "aaj kya din", "आज की तारीख", "आज क्या दिन", "આજની તારીખ", "આજે કયો વાર") || lower == "date"
        ) return JarvisAction.TellDate

        if (matchesAny(lower, "battery", "charge level", "charging", "बैटरी", "બેટરી")) return JarvisAction.TellBattery

        if (matchesAny(lower, "device info", "phone info", "system status", "ram usage", "available ram",
                "free storage", "storage left", "thermal", "temperature", "specs", "डिवाइस जानकारी", "ફોન માહિતી")
        ) return JarvisAction.TellDeviceInfo

        // 3. Schedule / Habits / Expenses
        if (matchesAny(lower, "my schedule", "daily schedule", "today's schedule", "upcoming reminders",
                "show reminders", "list reminders", "what are my reminders", "my agenda")
        ) return JarvisAction.TellSchedule

        if (matchesAny(lower, "show expenses", "my expenses", "expense summary", "monthly budget", "how much spent", "kitna kharcha")) {
            return JarvisAction.ShowExpenses
        }

        if (matchesAny(lower, "show habits", "my habits", "habit status", "habit streak")) {
            return JarvisAction.ShowHabits
        }

        // Log expense: "spent 450 on petrol", "add expense coffee 120", "coffee 120 rupees add karo"
        Regex("""^(?:spent|paid|expense)\s+(?:rs\.?|₹|inr)?\s*(\d+(?:\.\d{1,2})?)\s+(?:on|for)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val amt = m.groupValues[1].toDoubleOrNull() ?: return@let
            val title = m.groupValues[2].trim()
            return JarvisAction.AddExpense(title, amt, inferExpenseCategory(title))
        }
        Regex("""^(?:add\s+expense|log\s+expense)\s+(.+?)\s+(?:rs\.?|₹|inr)?\s*(\d+(?:\.\d{1,2})?)(?:\s*(?:rs|rupees|inr))?$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val title = m.groupValues[1].trim()
            val amt = m.groupValues[2].toDoubleOrNull() ?: return@let
            return JarvisAction.AddExpense(title, amt, inferExpenseCategory(title))
        }
        Regex("""^(.+?)\s+(\d+(?:\.\d{1,2})?)\s*(?:rs|rupees|rupee|inr)\s*(?:add\s+karo|expense|spent)?$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val title = m.groupValues[1].trim()
            val amt = m.groupValues[2].toDoubleOrNull() ?: return@let
            if (title.length >= 2) return JarvisAction.AddExpense(title, amt, inferExpenseCategory(title))
        }

        // Habit check-in
        Regex("""^(?:completed habit|done habit|checked in|habit done|finished habit)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.CheckInHabit(m.groupValues[1].trim())
        }

        // 4. Flashlight / Torch
        if (matchesAny(lower, "flashlight on", "torch on", "turn on flashlight", "turn on the flashlight",
                "turn on torch", "turn on the torch", "enable flashlight", "light on",
                "टॉर्च चालू", "फ्लैशलाइट चालू", "ટોર્ચ ચાલુ", "ફ્લેશલાઇટ ચાલુ")
        ) return JarvisAction.SetFlashlight(true)

        if (matchesAny(lower, "flashlight off", "torch off", "turn off flashlight", "turn off the flashlight",
                "turn off torch", "turn off the torch", "disable flashlight", "light off",
                "टॉर्च बंद", "फ्लैशलाइट बंद", "ટોર્ચ બંધ", "ફ્લેશલાઇટ બંધ")
        ) return JarvisAction.SetFlashlight(false)

        // 5. Volume
        Regex("""(?:set\s+)?(?:media\s+)?volume\s+(?:to\s+)?(\d{1,3})\s*%?""").find(lower)?.let { m ->
            val pct = m.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: return@let
            return JarvisAction.AdjustVolume(VolumeMode.SET_PERCENT, pct)
        }
        if (matchesAny(lower, "mute volume", "mute media", "volume mute", "silence media", "आवाज बंद", "અવાજ બંધ")) return JarvisAction.AdjustVolume(VolumeMode.MUTE)
        if (matchesAny(lower, "unmute volume", "unmute media", "volume unmute")) return JarvisAction.AdjustVolume(VolumeMode.UNMUTE)
        if (matchesAny(lower, "max volume", "full volume", "volume max")) return JarvisAction.AdjustVolume(VolumeMode.MAX)
        if (matchesAny(lower, "volume up", "increase volume", "louder", "raise volume", "आवाज बढ़ाओ", "અવાજ વધારો")) return JarvisAction.AdjustVolume(VolumeMode.UP)
        if (matchesAny(lower, "volume down", "decrease volume", "quieter", "lower volume", "आवाज कम", "અવાજ ઓછો")) return JarvisAction.AdjustVolume(VolumeMode.DOWN)

        // 6. Document summary
        if (matchesAny(lower, "summarize document", "summarize file", "summarize a document", "read document", "summary of document")) {
            return JarvisAction.RequestDocumentSummary
        }

        // 7. Memory suggestion
        Regex("""^(?:remember that|remember|save memory|note about me)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val fact = m.groupValues[1].trim()
            if (fact.length >= 3) {
                return JarvisAction.SaveMemorySuggestion(key = fact.split(" ").take(4).joinToString(" "), value = fact)
            }
        }

        // 8. Notes & Tasks
        if (matchesAny(lower, "show notes", "list notes", "my notes", "read my notes")) return JarvisAction.ListNotes
        Regex("""^(?:take a note|create note|add note|save note|make a note|note)\s*:?\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val content = m.groupValues[1].trim()
            if (content.isNotEmpty()) return JarvisAction.CreateNote(title = content.split(" ").take(4).joinToString(" "), content = content)
        }
        if (matchesAny(lower, "show tasks", "list tasks", "my tasks", "todo list", "to-do list")) return JarvisAction.ListTasks
        Regex("""^(?:add task|create task|new task|add to-?do|task)\s*:?\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val title = m.groupValues[1].trim()
            if (title.isNotEmpty()) {
                val prio = when {
                    lower.contains("urgent") || lower.contains("high priority") -> "HIGH"
                    lower.contains("low priority") -> "LOW"
                    else -> "NORMAL"
                }
                return JarvisAction.CreateTask(title = title, priority = prio)
            }
        }

        // 9. Timer / Alarm / Reminders
        Regex("""(?:set\s+(?:a\s+)?)?timer\s+(?:for\s+)?(\d+)\s*(second|seconds|sec|secs|minute|minutes|min|mins|hour|hours|hr|hrs)(?:\s+(?:for|called|named)\s+(.+))?""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val amount = m.groupValues[1].toIntOrNull() ?: return@let
            val unit = m.groupValues[2].lowercase()
            val label = m.groupValues[3].trim().ifEmpty { "JARVIS Timer" }
            val seconds = when {
                unit.startsWith("h") -> amount * 3600
                unit.startsWith("m") -> amount * 60
                else -> amount
            }.coerceIn(1, 86_400)
            return JarvisAction.SetTimer(seconds, label)
        }
        Regex("""(?:set\s+(?:an?\s+)?)?alarm\s+(?:for|at)\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?:\s+(?:for|called|named)\s+(.+))?""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            var hour = m.groupValues[1].toIntOrNull() ?: return@let
            val minute = m.groupValues[2].toIntOrNull() ?: 0
            val ampm = m.groupValues[3].lowercase()
            val label = m.groupValues[4].trim().ifEmpty { "JARVIS Alarm" }
            if (ampm == "pm" && hour < 12) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            if (hour in 0..23 && minute in 0..59) return JarvisAction.SetAlarm(hour, minute, label)
        }
        Regex("""remind\s+me\s+in\s+(\d+)\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr|day|days)\s+(?:to\s+|about\s+)?(.+)""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val amount = m.groupValues[1].toLongOrNull() ?: return@let
            val unit = m.groupValues[2].lowercase()
            val title = m.groupValues[3].trim()
            val offsetMs = when {
                unit.startsWith("d") -> amount * 86_400_000L
                unit.startsWith("h") -> amount * 3_600_000L
                unit.startsWith("m") -> amount * 60_000L
                else -> amount * 1_000L
            }
            return JarvisAction.CreateReminder(title = title, triggerAtMillis = nowMillis + offsetMs)
        }
        Regex("""remind\s+me\s+(?:to\s+)?(.+?)\s+in\s+(\d+)\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr|day|days)""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val title = m.groupValues[1].trim()
            val amount = m.groupValues[2].toLongOrNull() ?: return@let
            val unit = m.groupValues[3].lowercase()
            val offsetMs = when {
                unit.startsWith("d") -> amount * 86_400_000L
                unit.startsWith("h") -> amount * 3_600_000L
                unit.startsWith("m") -> amount * 60_000L
                else -> amount * 1_000L
            }
            return JarvisAction.CreateReminder(title = title, triggerAtMillis = nowMillis + offsetMs)
        }
        Regex("""remind\s+me\s+at\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\s+(?:to\s+|about\s+)?(.+)""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            var hour = m.groupValues[1].toIntOrNull() ?: return@let
            val minute = m.groupValues[2].toIntOrNull() ?: 0
            val ampm = m.groupValues[3].lowercase()
            val title = m.groupValues[4].trim()
            if (ampm == "pm" && hour < 12) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            if (hour in 0..23 && minute in 0..59) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= nowMillis) add(Calendar.DAY_OF_YEAR, 1)
                }
                return JarvisAction.CreateReminder(title = title, triggerAtMillis = cal.timeInMillis)
            }
        }

        // 10. Sensitive: Call number OR Contact lookup by name
        Regex("""^(?:call|dial|phone)\s+([+0-9\s\-()]{3,20})$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val number = m.groupValues[1].replace(Regex("""[^\d+]"""), "")
            if (number.length >= 3) return JarvisAction.OpenDialer(number)
        }
        Regex("""^(?:call|dial)\s+([a-zA-Z][a-zA-Z\s]{1,30})(?:\s+ko\s+call\s+lagao)?$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.CallContactByName(m.groupValues[1].trim())
        }

        // 11. Sensitive: SMS / Navigation / Browser
        Regex("""^(?:text|sms|message)\s+([+0-9]{3,16})\s+(?:saying\s+|that\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.OpenMessageComposer(m.groupValues[1].trim(), m.groupValues[2].trim())
        }
        Regex("""^(?:navigate to|directions to|take me to|route to|open maps? (?:for|to))\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val dest = m.groupValues[1].trim()
            if (dest.isNotEmpty()) return JarvisAction.OpenNavigation(dest)
        }
        Regex("""^(?:open website|open url|browse to|go to website)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val rawUrl = m.groupValues[1].trim()
            if (rawUrl.isNotEmpty()) {
                val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
                return JarvisAction.OpenBrowser(url)
            }
        }

        // 12. Open App
        Regex("""^(?:open|launch|start)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val appName = m.groupValues[1].trim()
            if (appName.isNotEmpty() && !appName.startsWith("http")) return JarvisAction.OpenApp(appName)
        }

        // 13. Offline Math
        MathEvaluator.extractExpression(text)?.let { expr ->
            if (MathEvaluator.evaluate(expr) is MathEvaluator.EvalResult.Success) {
                return JarvisAction.Calculate(expr)
            }
        }

        return null
    }

    fun inferExpenseCategory(title: String): String {
        val l = title.lowercase()
        return when {
            listOf("coffee", "tea", "chai", "food", "lunch", "dinner", "breakfast", "pizza", "burger", "snacks", "swiggy", "zomato", "restaurant").any { l.contains(it) } -> "Food"
            listOf("petrol", "fuel", "diesel", "uber", "ola", "auto", "metro", "bus", "train", "flight", "travel", "cab").any { l.contains(it) } -> "Travel"
            listOf("bill", "rent", "electricity", "wifi", "recharge", "mobile", "water", "gas").any { l.contains(it) } -> "Bills"
            listOf("medicine", "doctor", "pharmacy", "gym", "health", "hospital").any { l.contains(it) } -> "Health"
            listOf("shirt", "shoes", "amazon", "flipkart", "phone", "cable", "shop", "buy", "clothes").any { l.contains(it) } -> "Shopping"
            else -> "Other"
        }
    }

    private fun matchesAny(lower: String, vararg phrases: String): Boolean =
        phrases.any { lower.contains(it) }
}
