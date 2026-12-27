# JARVIS – Local AI Assistant

**Developed by Meet Patel**

A 100% offline, privacy-first Android AI & voice assistant engineered in **Kotlin + Jetpack Compose** and optimized for the **iQOO Z7 Pro** (MediaTek Dimensity 7200, 8 GB RAM, `arm64-v8a`, Android 13+ / Funtouch OS).

- **Zero Cloud AI / Zero Paid APIs / Zero Telemetry**
- **No `INTERNET` permission** in the compiled runtime APK (verified via `aapt2` and merged manifest)
- **On-device LLM**: LiteRT-LM (`com.google.ai.edge.litertlm:litertlm-android:0.11.0`) supporting **Gemma 3 1B INT4 (`.litertlm`)**
- **Offline Speech Recognition & Wake Word**: Vosk (`com.alphacephei:vosk-android:0.3.75`) for **English (US / India)**, **Hindi**, and **Gujarati**
- **Offline Voice Output**: Installed offline Android TTS voices with male/female selection, rate, pitch, and acoustic echo suppression
- **Safe Action Architecture**: Model-generated text is **never** executed as a command; only validated, allowlisted Android actions run, and sensitive actions always require explicit user confirmation.

---

## Quick Start (Beginner-Friendly Installation on iQOO Z7 Pro)

### Step 1: Install the Signed ARM64 APK
1. Copy `JARVIS-Local-AI-Assistant-v1.0.0-arm64-signed.apk` to your iQOO Z7 Pro (USB, Quick Share, or Files).
2. Tap the APK file in **Files** / **File Manager**.
3. If prompted, allow **Install unknown apps** for your file manager, then tap **Install**.
4. Open **JARVIS**.

> **APK Verification**
> - File size: **38,037,615 bytes (~36.3 MiB)**
> - SHA-256: `492e52a2cb7acf0834700bc69dcc511a77f1a2b96e72d3f435fd82fbfeb9e788`
> - ABI: `arm64-v8a` only
> - Signature: APK Signature Scheme v3 (RSA 2048-bit, CN=`JARVIS Local AI Assistant, O=Meet Patel, ST=Gujarat, C=IN`)

### Step 2: Download Official Offline Models (in Your Phone's Browser)
Because JARVIS intentionally ships with **no `INTERNET` permission**, download the model files once using Chrome/any browser, then import them via Android's document picker:

#### AI Language Models (LiteRT-LM)
| Model | Format | Size | Official Download Page | Notes |
| --- | --- | --- | --- | --- |
| **Gemma 3 1B IT (INT4)** *(Recommended)* | `.litertlm` | ~584 MB | https://huggingface.co/litert-community/Gemma3-1B-IT | File: `gemma3-1b-it-int4.litertlm` (~1.5 GB RAM runtime; ideal for 8 GB iQOO Z7 Pro) |
| **Qwen3 0.6B** *(Alternative Lite)* | `.litertlm` | ~600 MB | https://huggingface.co/litert-community/Qwen3-0.6B | Lightweight CPU/GPU option if lower thermal load is desired |

#### Offline Speech Models (Vosk)
Download from https://alphacephei.com/vosk/models:

| Language | File Name | Size | Notes |
| --- | --- | --- | --- |
| **English (US)** *(Recommended)* | `vosk-model-small-en-us-0.15.zip` | ~40 MB | Best accuracy for *"Hey Jarvis"* wake word + English commands |
| **English (India)** | `vosk-model-small-en-in-0.4.zip` | ~36 MB | Lightweight Indian English acoustic model |
| **Hindi** | `vosk-model-small-hi-0.22.zip` | ~42 MB | Devanagari offline speech recognition |
| **Gujarati** | `vosk-model-small-gu-0.42.zip` | ~100 MB | Gujarati script offline speech recognition |

*(Do NOT unzip Vosk archives — import the `.zip` directly. JARVIS validates structure and extracts safely with zip-slip protection.)*

#### Offline Text-to-Speech (TTS) Voices
1. Open Android **Settings → System → Languages & input → Text-to-speech output** (on Funtouch OS: **Settings → Shortcuts & accessibility / System → Text-to-speech**).
2. Tap the gear icon next to **Speech Services by Google → Install voice data**.
3. Download offline packs for **English (India/US)**, **Hindi**, and/or **Gujarati**.

### Step 3: Complete the First-Run Setup Wizard
On first launch, JARVIS opens a 5-step guided setup wizard:
1. **Welcome & Offline Privacy Promise** — explains offline-only architecture and zero telemetry.
2. **Permissions** — requests `RECORD_AUDIO` and `POST_NOTIFICATIONS` with plain-language explanations.
3. **Offline Speech Model Import** — import English, Hindi, or Gujarati Vosk `.zip` model.
4. **Speaker & Microphone Check** — run independent offline TTS speaker test and 3-second microphone level + transcript test.
5. **Offline AI Model Import** *(optional now)* — import `gemma3-1b-it-int4.litertlm` via Android's document picker. You can skip and import anytime in **Models**.

---

## Key Features

### 1. Offline AI Engine (`ai/`)
- Real **LiteRT-LM Kotlin API** (`Engine`, `EngineConfig`, `Conversation`, `ConversationConfig`, `SamplerConfig`).
- Single dedicated background worker thread (`jarvis-litertlm-worker`) owns `Engine` and `Conversation`.
- Safe lifecycle management: `initialize()` never runs on the main thread; `Conversation` closes before `Engine`; failed init never triggers double-close.
- CPU (4-thread optimized for Dimensity 7200's 2×A715 + 6×A510 layout) and GPU (OpenCL) backends with **automatic fallback to CPU**.
- SHA-256 checksum, HTML/error-page header rejection, free-space check, progress bar, cancel, and atomic `.part` rename.
- Low-RAM protection (`onTrimMemory` unloads LLM automatically under critical pressure).

### 2. Offline Voice Assistant (`voice/`)
- Real **Vosk** offline ASR (`en-US`, `en-IN`, `hi-IN`, `gu-IN`).
- Grammar-constrained **"Hey Jarvis"** wake-word detector (also recognizes Hindi `"सुनो जार्विस"` and Gujarati `"હે જાર્વિસ"`).
  - Wake-only: *"Hey Jarvis"* → replies *"Yes, sir."* → listens for follow-up command.
  - Wake + command: *"Hey Jarvis, what time is it?"* → executes immediately.
- Recognition strictly pauses while TTS speaks (+ 350 ms acoustic tail cooldown) to prevent self-triggering.
- Push-to-talk fallback, live RMS audio level, 32-bar waveform visualizer, temporary recognized transcript, and independent Mic/Speaker tests.

### 3. Background Operation & Privacy (`service/`)
- Explicit user-activated foreground service (`foregroundServiceType="microphone"`).
- Persistent visible notification showing current state (`Wake Listening`, `Listening`, `Thinking`, `Speaking`, `Paused`) with **Pause/Resume** and **Stop** actions.
- Session timeout (5 / 15 / 30 / 60 min / Unlimited), battery-saver auto-pause threshold, and thermal auto-pause (`PowerManager.currentThermalStatus`).
- After reboot (`BootReceiver`), saved reminders are **restored automatically** and a gentle notification invites the user to manually reactivate voice listening — JARVIS **never** silently starts the microphone on boot.

### 4. Personal Assistant & Safety (`commands/`)
- Quick offline deterministic commands (instant, works even without LLM loaded):
  - Time, date, battery %, temperature, RAM, free storage, thermal status, device info
  - Safe recursive-descent calculator (`15% of 450`, `sqrt(144)`, `sin(30)`, `(3+5)^2/4`, etc.)
  - Flashlight on/off (`CameraManager.setTorchMode` — no `CAMERA` permission needed!)
  - Media volume up/down/mute/unmute/max/set %
  - Alarms & timers (official `AlarmClock` intents with local reminder fallback)
  - Reminders (Room + `AlarmManager` with Done / Snooze 10m notification actions & Daily/Weekly repeat)
  - Notes (pin/unpin, edit, delete), Tasks (priority levels, completion), Daily schedule summary
  - Open installed apps by name (`PackageManager` launch intents)
  - Offline document summarization (`.txt`, `.md`, `.csv`, `.json`, `.html`, `.xml`, `.log`, code files — extractive TF-IDF fallback + optional LLM rewrite)
- Sensitive actions **always show a confirmation dialog** before launching:
  - Open Phone Dialer (`ACTION_DIAL` — never places a call automatically)
  - Open SMS Composer (`ACTION_SENDTO` `smsto:` — never sends automatically)
  - Open External Browser (`ACTION_VIEW` `https://` — validated scheme only)
  - Open Navigation (`geo:` intent)
  - Save fact to persistent local Memory

### 5. UI Overview (App Screens)
| Tab | Purpose |
| --- | --- |
| **Core** | Dark navy/black futuristic HUD, animated circular `JarvisCoreOrb`, live 32-bar `VoiceWaveform`, live mic privacy badge, temporary transcript, Push-to-Talk, Wake Mode toggle, Pause/Resume, quick action chips, text command bar |
| **Chat** | Multi-session local chat history, streaming token output, search, copy/speak/save-to-memory buttons, document picker for offline summarization, clear history |
| **Planner** | Tabbed dashboard for **Reminders**, **Tasks**, **Notes**, and **User-Approved Memory** |
| **Models** | Hardware/RAM/thermal telemetry, CPU/GPU backend selector, SAF import with live progress & cancel, SHA-256 verification badges, official download link copy cards |
| **Settings** | Language & wake sensitivity, TTS gender/rate/pitch, independent **Mic Test** & **Speaker Test**, Funtouch OS battery/exact alarm shortcuts, AI parameters, Dark/Light/System theme, accessible text scale, haptics, privacy wipe controls, and **About** (*"Developed by Meet Patel"*) |

---

## Project Architecture

```
app/src/main/java/com/meetpatel/jarvis/
├── JarvisApplication.kt        # App-scoped container, notification channels, onTrimMemory
├── MainActivity.kt             # Edge-to-edge Compose host, permissions, SAF pickers, nav
├── core/
│   ├── AppContainer.kt         # Manual DI container (avoids Hilt/Dagger Kotlin metadata issues)
│   ├── Constants.kt            # Official model catalog metadata, notification/action IDs
│   ├── DeviceInfoHelper.kt     # Battery, RAM, storage, thermal, Dimensity 7200 thread tuning
│   ├── DocumentReader.kt       # Safe size-capped SAF text reader
│   ├── MathEvaluator.kt        # Safe recursive-descent math parser (no eval/exec)
│   └── TextSummarizer.kt       # Pure-Kotlin offline extractive TF-IDF summarizer
├── data/
│   ├── db/                     # Room database, entities, DAOs (exported schema v1)
│   ├── prefs/                  # Preferences DataStore (SettingsRepository)
│   └── repository/             # Unified JarvisRepository
├── ai/
│   ├── LlmEngine.kt            # Inference interface & state models
│   ├── LiteRtLmEngine.kt       # Real LiteRT-LM 0.11.0 engine with single-thread owner
│   └── ModelManager.kt         # SAF import, progress, SHA-256, zip-slip-safe Vosk extractor
├── voice/
│   ├── AudioCaptureController.kt # 16 kHz PCM capture, RMS dBFS meter, waveform buffer
│   ├── VoskSpeechEngine.kt     # Offline Vosk ASR (EN-US, EN-IN, HI, GU)
│   ├── WakeWordDetector.kt     # Grammar-constrained "Hey Jarvis" detector
│   └── TtsManager.kt           # Offline Android TTS with echo cooldown
├── commands/
│   ├── JarvisAction.kt         # Typed allowlisted actions & risk levels
│   ├── CommandRouter.kt        # Deterministic EN/HI/GU parser + wake-phrase splitter
│   └── ActionExecutor.kt       # Official Android API executor + confirmation gates
├── service/
│   ├── JarvisVoiceService.kt   # Explicit microphone foreground service
│   ├── ReminderScheduler.kt    # AlarmManager exact/inexact scheduler
│   ├── ReminderReceiver.kt     # Reminder notifications (Done / Snooze 10m / Repeat)
│   └── BootReceiver.kt         # Restores reminders post-boot (no silent mic start)
├── viewmodel/
│   ├── AssistantOrchestrator.kt # Central voice/AI/action state machine
│   └── MainViewModel.kt        # Lifecycle-aware UI state & actions
└── ui/
    ├── theme/                  # Dark cyan HUD + Light theme + accessible font scales
    ├── components/             # JarvisCoreOrb, VoiceWaveform, GlassPanel, badges, dialog
    └── screens/                # Core, Chat, Planner, Models, Settings/About, Onboarding
```

---

## Building from Source (Android Studio / CLI)

1. Extract `JARVIS-Local-AI-Assistant-v1.0.0-source.zip`.
2. Open the folder in **Android Studio Ladybug/Meerkat+** (requires **JDK 21** and **Android SDK 35**).
3. Wait for Gradle sync (`gradle-8.10.2`, AGP `8.7.3`, Kotlin `2.2.21`, KSP `2.2.21-2.0.5`).
4. Run unit tests and build APK:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
5. For a **release build signed with your own key**, create `keystore.properties` in the project root:
   ```properties
   storeFile=signing/your-release.jks
   storePassword=YOUR_PASSWORD
   keyAlias=your_alias
   keyPassword=YOUR_PASSWORD
   ```
   Then run:
   ```bash
   ./gradlew assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`.

*(Note: Release keystore and `keystore.properties` are intentionally excluded from the source ZIP for security.)*

---

## Permissions Explained

| Permission | Why It Is Needed |
| --- | --- |
| `RECORD_AUDIO` | Offline wake-word detection and voice commands (audio stays in RAM, never saved or sent). |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MICROPHONE` | Explicit user-activated background listening with a persistent visible notification & Stop button. |
| `POST_NOTIFICATIONS` | Persistent voice status notification and scheduled local reminder alerts. |
| `SCHEDULE_EXACT_ALARM` | Optional precise timing for user-created reminders (gracefully falls back to inexact if disabled). |
| `RECEIVE_BOOT_COMPLETED` | Re-schedules saved reminders after device reboot (does **not** auto-start the microphone). |
| `VIBRATE` | Haptic feedback and reminder vibration alerts. |
| `WAKE_LOCK` | Keeps CPU briefly responsive during an active user-started listening session. |

**Explicitly removed (`tools:node="remove"`):** `INTERNET`, `ACCESS_NETWORK_STATE`.

---

## Known Android & Hardware Limitations
- **Funtouch OS background management:** Vivo/iQOO battery optimization can stop foreground services aggressively during deep sleep unless the user allows **High background power usage** for JARVIS in Android Battery Settings.
- **No lock-screen bypass / force-stop bypass:** Per Android 13–15 policy, JARVIS cannot bypass the lock screen, force-stop state, OS permission revocations, or boot microphone restrictions.
- **Gujarati/Hindi TTS quality:** Depends on offline voice packs installed on the phone by Google Speech Services (or another offline TTS engine).
- **Gemma 3 1B on Dimensity 7200:** Runs well on 4 CPU threads (~1.5 GB RAM); GPU OpenCL support varies by MediaTek driver version, so automatic CPU fallback is enabled.
- **Wake word accuracy:** Vosk grammar spotting works well in quiet/moderate environments; noisy rooms may require higher sensitivity or Push-to-Talk fallback.
