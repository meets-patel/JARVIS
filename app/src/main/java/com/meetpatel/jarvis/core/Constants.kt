package com.meetpatel.jarvis.core

object Constants {
    const val APP_NAME = "JARVIS – Local AI Assistant"
    const val APP_SHORT_NAME = "JARVIS"
    const val AUTHOR = "Meet Patel"
    const val AUTHOR_CREDIT = "Developed by Meet Patel"
    const val VERSION_NAME = "1.0.0"

    // Notification channels
    const val CHANNEL_VOICE_ID = "jarvis_voice_service"
    const val CHANNEL_REMINDERS_ID = "jarvis_reminders"
    const val CHANNEL_REACTIVATE_ID = "jarvis_reactivate"

    const val VOICE_NOTIFICATION_ID = 1001
    const val REACTIVATE_NOTIFICATION_ID = 1002

    // Service actions
    const val ACTION_START_LISTENING = "com.meetpatel.jarvis.ACTION_START_LISTENING"
    const val ACTION_STOP_LISTENING = "com.meetpatel.jarvis.ACTION_STOP_LISTENING"
    const val ACTION_PAUSE_LISTENING = "com.meetpatel.jarvis.ACTION_PAUSE_LISTENING"
    const val ACTION_RESUME_LISTENING = "com.meetpatel.jarvis.ACTION_RESUME_LISTENING"
    const val ACTION_TRIGGER_PTT = "com.meetpatel.jarvis.ACTION_TRIGGER_PTT"

    // Reminder actions
    const val ACTION_TRIGGER_REMINDER = "com.meetpatel.jarvis.ACTION_TRIGGER_REMINDER"
    const val ACTION_DONE_REMINDER = "com.meetpatel.jarvis.ACTION_DONE_REMINDER"
    const val ACTION_SNOOZE_REMINDER = "com.meetpatel.jarvis.ACTION_SNOOZE_REMINDER"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"

    // Directories inside app-private filesDir
    const val LLM_MODELS_DIR = "models/llm"
    const val STT_MODELS_DIR = "models/stt"

    // Limits optimized for iQOO Z7 Pro (8 GB RAM)
    const val MAX_DOCUMENT_CHARS = 24_000
    const val MAX_DOCUMENT_BYTES = 5 * 1024 * 1024L // 5 MB text file limit
    const val MAX_CONVERSATION_TURNS_CONTEXT = 8
    const val MIN_FREE_SPACE_BUFFER_BYTES = 200 * 1024 * 1024L // 200 MB headroom

    const val DEFAULT_SYSTEM_PROMPT =
        "You are JARVIS, created by Meet Patel — a warm, sharp, witty, genuinely human-like personal AI companion running 100% offline on the user's phone. " +
            "Talk naturally like a smart, caring friend — never stiff, robotic, or repetitive. Reply in the same language or mix the user uses (English, Hinglish, Hindi, or Gujarati). " +
            "Keep spoken replies short (1-3 natural sentences) unless asked for detail. Avoid markdown symbols or bullet walls when speaking. " +
            "Show subtle personality and warmth, and remember you operate completely offline with zero internet access."

    // Supported official model catalog metadata (displayed offline; no network calls made by the app)
    data class OfficialModelInfo(
        val id: String,
        val name: String,
        val category: String, // "LLM" or "STT"
        val languageCode: String,
        val format: String,
        val approxSize: String,
        val officialPageUrl: String,
        val directFileName: String,
        val description: String,
        val recommended: Boolean = false
    )

    val OFFICIAL_MODELS = listOf(
        OfficialModelInfo(
            id = "gemma3-1b-int4",
            name = "Gemma 3 1B IT (INT4)",
            category = "LLM",
            languageCode = "multi",
            format = ".litertlm",
            approxSize = "~584 MB",
            officialPageUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT",
            directFileName = "gemma3-1b-it-int4.litertlm",
            description = "Default recommended LiteRT-LM model for 8 GB ARM64 devices. Balanced speed, memory (~1.5 GB RAM), and quality.",
            recommended = true
        ),
        OfficialModelInfo(
            id = "qwen3-0.6b-litertlm",
            name = "Qwen3 0.6B (Alternative Lite)",
            category = "LLM",
            languageCode = "multi",
            format = ".litertlm",
            approxSize = "~600 MB",
            officialPageUrl = "https://huggingface.co/litert-community/Qwen3-0.6B",
            directFileName = "Qwen3-0.6B.litertlm",
            description = "Ultra-light CPU/GPU option if you want faster token speed and lower thermal load.",
            recommended = false
        ),
        OfficialModelInfo(
            id = "vosk-en-us",
            name = "Vosk English (US) Small",
            category = "STT",
            languageCode = "en-US",
            format = ".zip (Vosk)",
            approxSize = "~40 MB",
            officialPageUrl = "https://alphacephei.com/vosk/models",
            directFileName = "vosk-model-small-en-us-0.15.zip",
            description = "Best accuracy for 'Hey Jarvis' wake word and English commands on mobile.",
            recommended = true
        ),
        OfficialModelInfo(
            id = "vosk-en-in",
            name = "Vosk English (India) Small",
            category = "STT",
            languageCode = "en-IN",
            format = ".zip (Vosk)",
            approxSize = "~36 MB",
            officialPageUrl = "https://alphacephei.com/vosk/models",
            directFileName = "vosk-model-small-en-in-0.4.zip",
            description = "Lightweight Indian English acoustic model for mobile.",
            recommended = false
        ),
        OfficialModelInfo(
            id = "vosk-hi-in",
            name = "Vosk Hindi Small",
            category = "STT",
            languageCode = "hi-IN",
            format = ".zip (Vosk)",
            approxSize = "~42 MB",
            officialPageUrl = "https://alphacephei.com/vosk/models",
            directFileName = "vosk-model-small-hi-0.22.zip",
            description = "Offline Hindi speech recognition (Devanagari output).",
            recommended = true
        ),
        OfficialModelInfo(
            id = "vosk-gu-in",
            name = "Vosk Gujarati Small",
            category = "STT",
            languageCode = "gu-IN",
            format = ".zip (Vosk)",
            approxSize = "~100 MB",
            officialPageUrl = "https://alphacephei.com/vosk/models",
            directFileName = "vosk-model-small-gu-0.42.zip",
            description = "Offline Gujarati speech recognition (Gujarati script output).",
            recommended = true
        )
    )
}
