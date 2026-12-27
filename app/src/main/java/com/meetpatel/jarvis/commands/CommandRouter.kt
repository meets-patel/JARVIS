package com.meetpatel.jarvis.commands

import com.meetpatel.jarvis.core.MathEvaluator
import java.util.Calendar

/**
 * Natural multilingual intent router (English, Hinglish, Hindi, Gujarati, Gujlish).
 * Also supports chained multi-actions ("torch on and volume 70%", "time aur battery batao").
 */
object CommandRouter {

    private val defaultWakePrefixes = listOf(
        "hey jarvis", "hi jarvis", "hello jarvis", "ok jarvis", "okay jarvis", "sun jarvis", "suno jarvis",
        "jarvis", "हे जार्विस", "सुनो जार्विस", "जार्विस", "હે જાર્વિસ", "જાર્વિસ"
    )

    data class WakeParseResult(val detected: Boolean, val trailingCommand: String)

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
            if (idx in 1..14 && (lower[idx - 1].isWhitespace() || lower[idx - 1] == ',')) {
                val rest = trimmed.substring(idx + prefix.length).trimStart(',', '.', ' ', ':', '-', '!')
                return WakeParseResult(detected = true, trailingCommand = rest)
            }
        }
        return WakeParseResult(detected = false, trailingCommand = trimmed)
    }

    /**
     * Parses one or multiple chained validated commands in a single spoken sentence.
     */
    fun routeAll(
        rawInput: String,
        nowMillis: Long = System.currentTimeMillis(),
        customWakePhrases: List<String> = emptyList(),
        routineTriggers: List<String> = emptyList()
    ): List<JarvisAction> {
        val stripped = parseWakePhrase(rawInput, customWakePhrases).let {
            if (it.detected && it.trailingCommand.isNotBlank()) it.trailingCommand else rawInput.trim()
        }
        // Only split when the whole phrase doesn't already match a single rich command (like a note or reminder)
        val single = route(stripped, nowMillis, customWakePhrases, routineTriggers)
        if (single != null && (single is JarvisAction.CreateNote || single is JarvisAction.CreateTask ||
                single is JarvisAction.CreateReminder || single is JarvisAction.OpenMessageComposer ||
                single is JarvisAction.OpenWhatsAppComposer || single is JarvisAction.SaveMemorySuggestion ||
                single is JarvisAction.SearchWeb || single is JarvisAction.AddExpense)
        ) {
            return listOf(single)
        }

        val parts = stripped.split(Regex("""\s+(?:and|aur|then|phir|અને)\s+""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (parts.size > 1) {
            val actions = parts.mapNotNull { route(it, nowMillis, customWakePhrases, routineTriggers) }
            if (actions.size >= 2) return actions.take(4)
        }
        return listOfNotNull(single)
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
        val text = stripped.trim().removeSuffix("?").trim()
        val lower = text.lowercase()
        if (text.isEmpty()) return null

        // 0. Routines & Daily Briefing
        routineTriggers.firstOrNull { it.isNotBlank() && (lower == it.lowercase() || lower.startsWith(it.lowercase())) }?.let {
            return JarvisAction.RunRoutineByTrigger(it.lowercase())
        }
        if (matchesAny(lower, "good morning", "morning briefing", "daily briefing", "start my day", "subah ki briefing")) {
            return JarvisAction.DailyBriefing
        }

        // 1. Notifications
        if (matchesAny(lower, "notifications", "any new message", "important message", "unread message", "koi message aaya", "read notifications")) {
            return JarvisAction.SummarizeNotifications
        }

        // 2. Time / Date / Battery / Device Info
        if (matchesAny(lower, "what time", "current time", "tell me the time", "time is it", "time please",
                "time batao", "kya time", "kitne baje", "samay kya", "समय क्या", "कितने बजे", "સમય શું", "કેટલા વાગ્યા") || lower == "time"
        ) return JarvisAction.TellTime

        if (matchesAny(lower, "what date", "today's date", "todays date", "what day", "current date",
                "aaj ki tarikh", "aaj kya din", "tarikh batao", "आज की तारीख", "आज क्या दिन", "આજની તારીખ", "આજે કયો વાર") || lower == "date"
        ) return JarvisAction.TellDate

        if (matchesAny(lower, "battery", "charge level", "charge kitna", "charging", "बैटरी", "બેટરી")) return JarvisAction.TellBattery

        if (matchesAny(lower, "device info", "phone info", "system status", "ram usage", "available ram",
                "free storage", "storage left", "thermal", "temperature", "specs", "डिवाइस जानकारी", "ફોન માહિતી")
        ) return JarvisAction.TellDeviceInfo

        // 3. Camera
        if (matchesAny(lower, "open camera", "take a photo", "take photo", "click photo", "camera kholo", "photo khicho", "selfie")) {
            return JarvisAction.OpenCamera
        }

        // 4. Flashlight / Torch (English + Hinglish + Hindi + Gujarati)
        if (matchesAny(lower, "flashlight on", "torch on", "turn on flashlight", "turn on the flashlight",
                "turn on torch", "turn on the torch", "enable flashlight", "light on",
                "torch chalu", "light chalu", "light jalao", "flashlight chalu",
                "टॉर्च चालू", "फ्लैशलाइट चालू", "ટોર્ચ ચાલુ", "ફ્લેશલાઇટ ચાલુ")
        ) return JarvisAction.SetFlashlight(true)

        if (matchesAny(lower, "flashlight off", "torch off", "turn off flashlight", "turn off the flashlight",
                "turn off torch", "turn off the torch", "disable flashlight", "light off",
                "torch band", "light band", "light bujhao", "flashlight band",
                "टॉर्च बंद", "फ्लैशलाइट बंद", "ટોર્ચ બંધ", "ફ્લેશલાઇટ બંધ")
        ) return JarvisAction.SetFlashlight(false)

        // 5. Brightness
        Regex("""(?:set\s+)?brightness\s+(?:to\s+)?(\d{1,3})\s*%?""").find(lower)?.let { m ->
            return JarvisAction.SetBrightness((m.groupValues[1].toIntOrNull() ?: 50).coerceIn(5, 100))
        }
        if (matchesAny(lower, "full brightness", "max brightness", "brightness full", "brightness max")) return JarvisAction.SetBrightness(100)
        if (matchesAny(lower, "low brightness", "dim screen", "brightness low", "brightness kam")) return JarvisAction.SetBrightness(20)
        if (matchesAny(lower, "half brightness", "medium brightness")) return JarvisAction.SetBrightness(50)

        // 6. Ringer mode
        if (matchesAny(lower, "silent mode", "put phone on silent", "phone silent", "ring silent", "silent karo")) {
            return JarvisAction.SetRingerMode(RingerTarget.SILENT)
        }
        if (matchesAny(lower, "vibrate mode", "vibration mode", "phone vibrate", "vibrate karo")) {
            return JarvisAction.SetRingerMode(RingerTarget.VIBRATE)
        }
        if (matchesAny(lower, "normal mode", "sound mode", "ring mode", "unmute phone")) {
            return JarvisAction.SetRingerMode(RingerTarget.NORMAL)
        }

        // 7. Media controls (Spotify, YouTube Music, YT, local player!)
        if (matchesAny(lower, "next song", "next track", "skip song", "agla gaana", "next music", "change song")) {
            return JarvisAction.MediaControl(MediaCommand.NEXT)
        }
        if (matchesAny(lower, "previous song", "previous track", "last song", "pichla gaana", "prev song")) {
            return JarvisAction.MediaControl(MediaCommand.PREVIOUS)
        }
        if (matchesAny(lower, "pause music", "stop music", "pause song", "gaana roko", "music roko", "gaana band")) {
            return JarvisAction.MediaControl(MediaCommand.PAUSE)
        }
        if (matchesAny(lower, "play music", "resume music", "play song", "gaana bajao", "gaana chalu", "music chalu")) {
            return JarvisAction.MediaControl(MediaCommand.PLAY)
        }

        // 8. System Settings Panels (official Android APIs!)
        if (matchesAny(lower, "wifi", "wi-fi", "wifi settings", "wifi on", "wifi off", "wifi kholo")) return JarvisAction.OpenSystemPanel(SystemPanel.WIFI)
        if (matchesAny(lower, "bluetooth", "bluetooth settings", "bluetooth on", "bluetooth off")) return JarvisAction.OpenSystemPanel(SystemPanel.BLUETOOTH)
        if (matchesAny(lower, "mobile data", "internet settings", "hotspot")) return JarvisAction.OpenSystemPanel(if (lower.contains("hotspot")) SystemPanel.HOTSPOT else SystemPanel.INTERNET)
        if (matchesAny(lower, "airplane mode", "flight mode")) return JarvisAction.OpenSystemPanel(SystemPanel.AIRPLANE)
        if (matchesAny(lower, "dnd", "do not disturb")) return JarvisAction.OpenSystemPanel(SystemPanel.DND)
        if (matchesAny(lower, "display settings", "screen settings")) return JarvisAction.OpenSystemPanel(SystemPanel.DISPLAY)
        if (matchesAny(lower, "sound settings", "audio settings")) return JarvisAction.OpenSystemPanel(SystemPanel.SOUND)
        if (matchesAny(lower, "battery settings")) return JarvisAction.OpenSystemPanel(SystemPanel.BATTERY)
        if (matchesAny(lower, "location settings", "gps settings")) return JarvisAction.OpenSystemPanel(SystemPanel.LOCATION)

        // 9. Volume (media / ring / alarm)
        val volStream = when {
            lower.contains("ring") -> VolumeStream.RING
            lower.contains("alarm") -> VolumeStream.ALARM
            else -> VolumeStream.MEDIA
        }
        Regex("""(?:set\s+)?(?:media\s+|ring\s+|alarm\s+)?(?:volume|awaj|awaaz)\s+(?:to\s+)?(\d{1,3})\s*%?""").find(lower)?.let { m ->
            val pct = m.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: return@let
            return JarvisAction.AdjustVolume(VolumeMode.SET_PERCENT, pct, volStream)
        }
        if (matchesAny(lower, "mute volume", "mute media", "volume mute", "awaj band", "silence media", "आवाज बंद", "અવાજ બંધ")) return JarvisAction.AdjustVolume(VolumeMode.MUTE, streamType = volStream)
        if (matchesAny(lower, "unmute volume", "unmute media", "volume unmute")) return JarvisAction.AdjustVolume(VolumeMode.UNMUTE, streamType = volStream)
        if (matchesAny(lower, "max volume", "full volume", "volume max", "volume full")) return JarvisAction.AdjustVolume(VolumeMode.MAX, streamType = volStream)
        if (matchesAny(lower, "volume up", "increase volume", "louder", "raise volume", "awaj badhao", "awaaz badhao", "volume badhao", "आवाज बढ़ाओ", "અવાજ વધારો")) return JarvisAction.AdjustVolume(VolumeMode.UP, streamType = volStream)
        if (matchesAny(lower, "volume down", "decrease volume", "quieter", "lower volume", "awaj kam", "awaaz kam", "volume kam", "आवाज कम", "અવાજ ઓછો")) return JarvisAction.AdjustVolume(VolumeMode.DOWN, streamType = volStream)

        // 10. Schedule / Expenses / Habits
        if (matchesAny(lower, "my schedule", "daily schedule", "today's schedule", "upcoming reminders", "show reminders", "list reminders", "my agenda")) return JarvisAction.TellSchedule
        if (matchesAny(lower, "show expenses", "my expenses", "expense summary", "monthly budget", "how much spent", "kitna kharcha")) return JarvisAction.ShowExpenses
        if (matchesAny(lower, "show habits", "my habits", "habit status", "habit streak")) return JarvisAction.ShowHabits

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
        Regex("""^(?:completed habit|done habit|checked in|habit done|finished habit)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.CheckInHabit(m.groupValues[1].trim())
        }

        // 11. Document Summary & Memory
        if (matchesAny(lower, "summarize document", "summarize file", "summarize a document", "read document", "summary of document")) {
            return JarvisAction.RequestDocumentSummary
        }
        Regex("""^(?:remember that|remember|save memory|yaad rakhna|note about me)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val fact = m.groupValues[1].trim()
            if (fact.length >= 3) return JarvisAction.SaveMemorySuggestion(key = fact.split(" ").take(4).joinToString(" "), value = fact)
        }

        // 12. Notes & Tasks
        if (matchesAny(lower, "show notes", "list notes", "my notes", "read my notes")) return JarvisAction.ListNotes
        Regex("""^(?:take a note|create note|add note|save note|make a note|note likho|note)\s*:?\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val content = m.groupValues[1].trim()
            if (content.isNotEmpty()) return JarvisAction.CreateNote(title = content.split(" ").take(4).joinToString(" "), content = content)
        }
        if (matchesAny(lower, "show tasks", "list tasks", "my tasks", "todo list", "to-do list")) return JarvisAction.ListTasks
        Regex("""^(?:add task|create task|new task|add to-?do|task add karo|task)\s*:?\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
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

        // 13. Timers, Alarms & Reminders (EN + Hinglish)
        Regex("""(?:set\s+(?:a\s+)?)?timer\s+(?:for\s+)?(\d+)\s*(second|seconds|sec|secs|minute|minutes|min|mins|hour|hours|hr|hrs)(?:\s+(?:for|called|named)\s+(.+))?""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val amount = m.groupValues[1].toIntOrNull() ?: return@let
            val unit = m.groupValues[2].lowercase()
            val label = m.groupValues[3].trim().ifEmpty { "JARVIS Timer" }
            val seconds = when { unit.startsWith("h") -> amount * 3600; unit.startsWith("m") -> amount * 60; else -> amount }.coerceIn(1, 86_400)
            return JarvisAction.SetTimer(seconds, label)
        }
        Regex("""(\d+)\s*(minute|min|second|sec|hour)\s+ka\s+timer(?:\s+lagao)?""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val amount = m.groupValues[1].toIntOrNull() ?: return@let
            val unit = m.groupValues[2].lowercase()
            val seconds = when { unit.startsWith("h") -> amount * 3600; unit.startsWith("m") -> amount * 60; else -> amount }.coerceIn(1, 86_400)
            return JarvisAction.SetTimer(seconds, "JARVIS Timer")
        }
        Regex("""(?:set\s+(?:an?\s+)?)?alarm\s+(?:for|at|lagao)?\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje)?(?:\s+(?:for|called|named)\s+(.+))?""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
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
            val offsetMs = when { unit.startsWith("d") -> amount * 86_400_000L; unit.startsWith("h") -> amount * 3_600_000L; unit.startsWith("m") -> amount * 60_000L; else -> amount * 1_000L }
            return JarvisAction.CreateReminder(title = title, triggerAtMillis = nowMillis + offsetMs)
        }
        Regex("""remind\s+me\s+(?:to\s+)?(.+?)\s+in\s+(\d+)\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr|day|days)""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val title = m.groupValues[1].trim()
            val amount = m.groupValues[2].toLongOrNull() ?: return@let
            val unit = m.groupValues[3].lowercase()
            val offsetMs = when { unit.startsWith("d") -> amount * 86_400_000L; unit.startsWith("h") -> amount * 3_600_000L; unit.startsWith("m") -> amount * 60_000L; else -> amount * 1_000L }
            return JarvisAction.CreateReminder(title = title, triggerAtMillis = nowMillis + offsetMs)
        }
        Regex("""(\d+)\s*(minute|min|hour|second)\s+baad\s+yaad\s+dilao\s+(.+)""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val amount = m.groupValues[1].toLongOrNull() ?: return@let
            val unit = m.groupValues[2].lowercase()
            val title = m.groupValues[3].trim()
            val offsetMs = when { unit.startsWith("h") -> amount * 3_600_000L; unit.startsWith("m") -> amount * 60_000L; else -> amount * 1_000L }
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
                    set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= nowMillis) add(Calendar.DAY_OF_YEAR, 1)
                }
                return JarvisAction.CreateReminder(title = title, triggerAtMillis = cal.timeInMillis)
            }
        }

        // 14. Sensitive: Call number OR Contact lookup (EN + Hinglish)
        Regex("""^(?:call|dial|phone)\s+([+0-9\s\-()]{3,20})$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val number = m.groupValues[1].replace(Regex("""[^\d+]"""), "")
            if (number.length >= 3) return JarvisAction.OpenDialer(number)
        }
        Regex("""^([a-zA-Z][a-zA-Z\s]{1,30})\s+ko\s+(?:call|phone)\s+(?:lagao|karo)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.CallContactByName(m.groupValues[1].trim())
        }
        Regex("""^(?:call|dial)\s+(?:karo\s+)?([a-zA-Z][a-zA-Z\s]{1,30})$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.CallContactByName(m.groupValues[1].trim())
        }

        // 15. Sensitive: WhatsApp / SMS / Email / Search / Navigation / Browser
        Regex("""^whatsapp\s+([+0-9]{3,16})\s+(?:saying\s+|that\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.OpenWhatsAppComposer(m.groupValues[1].trim(), m.groupValues[2].trim())
        }
        Regex("""^(?:text|sms|message)\s+([+0-9]{3,16})\s+(?:saying\s+|that\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.OpenMessageComposer(m.groupValues[1].trim(), m.groupValues[2].trim())
        }
        Regex("""^(?:email|send email to)\s+(\S+@\S+)\s+(?:subject\s+(.+?)\s+)?(?:saying\s+|body\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.OpenEmailComposer(m.groupValues[1].trim(), m.groupValues[2].trim().ifEmpty { "Message from JARVIS" }, m.groupValues[3].trim())
        }
        Regex("""^(?:play|search)\s+(.+?)\s+on\s+youtube$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.SearchWeb(m.groupValues[1].trim(), youtube = true)
        }
        Regex("""^youtube\s+(?:search|par)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.SearchWeb(m.groupValues[1].trim(), youtube = true)
        }
        Regex("""^(?:search|google)\s+(?:for\s+)?(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return JarvisAction.SearchWeb(m.groupValues[1].trim(), youtube = false)
        }
        Regex("""^(?:navigate to|directions to|take me to|route to|open maps? (?:for|to))\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val dest = m.groupValues[1].trim()
            if (dest.isNotEmpty()) return JarvisAction.OpenNavigation(dest)
        }
        Regex("""^(?:open website|open url|browse to|go to website)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val rawUrl = m.groupValues[1].trim()
            if (rawUrl.isNotEmpty()) return JarvisAction.OpenBrowser(if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl")
        }

        // 16. Open App (EN + Hinglish: "open YouTube", "WhatsApp kholo", "camera chalu karo")
        Regex("""^(.+?)\s+(?:kholo|open karo|chalu karo)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val app = m.groupValues[1].trim()
            if (app.isNotEmpty() && !app.startsWith("http")) return JarvisAction.OpenApp(app)
        }
        Regex("""^(?:open|launch|start)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val appName = m.groupValues[1].trim()
            if (appName.isNotEmpty() && !appName.startsWith("http")) return JarvisAction.OpenApp(appName)
        }

        // 17. Math
        MathEvaluator.extractExpression(text)?.let { expr ->
            if (MathEvaluator.evaluate(expr) is MathEvaluator.EvalResult.Success) return JarvisAction.Calculate(expr)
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

    private fun matchesAny(lower: String, vararg phrases: String): Boolean = phrases.any { lower.contains(it) }
}
