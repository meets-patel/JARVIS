# Test & Verification Report — JARVIS Local AI Assistant v1.0.0

**Date:** 2026-12-27  
**Target Device:** iQOO Z7 Pro (MediaTek Dimensity 7200, 8 GB RAM, `arm64-v8a`, Android 13+ / Funtouch OS)  
**Build Environment:** Linux x86_64, OpenJDK 21.0.13, Gradle 8.10.2, AGP 8.7.3, Kotlin 2.2.21, KSP 2.2.21-2.0.5, Android SDK 35, Build-Tools 35.0.0  
**Attached Android Device/Emulator:** None (`adb devices -l` returned empty)

---

## 1. Automated Checks PASSED in Build Environment

| # | Check / Test Suite | Result | Details |
| --- | --- | --- | --- |
| 1 | `CommandRouterTest` (10 unit tests) | **PASS** (10/10, 0 failures, 0 skipped) | Wake-only EN, wake+command EN, HI/GU wake phrases, time/date/battery/device info, HI/GU commands, flashlight/volume, reminders/alarms/timers/notes/tasks, sensitive confirmation gates (dialer/SMS/nav/browser/memory), LLM fallback routing |
| 2 | `MathEvaluatorTest` (7 unit tests) | **PASS** (7/7, 0 failures, 0 skipped) | Arithmetic, parentheses/exponents, natural percentage (`15% of 450`), `sqrt`/`sin`, divide-by-zero, negative `sqrt`, arbitrary injection rejection |
| 3 | `TextSummarizerTest` (2 unit tests) | **PASS** (2/2, 0 failures, 0 skipped) | Multi-sentence offline extractive summarization, empty document guard |
| 4 | `compileDebugAndroidTestKotlin` | **PASS** | Instrumentation tests (`JarvisDeviceSmokeTest`) compile cleanly |
| 5 | `assembleRelease` (R8 + signing) | **PASS** | Signed release APK built successfully (38,037,615 bytes / ~36.3 MiB) |
| 6 | APK Signature (`apksigner verify`) | **PASS** | Verified using APK Signature Scheme v3; RSA 2048-bit; DN `CN=JARVIS Local AI Assistant, OU=Mobile Engineering, O=Meet Patel, L=India, ST=Gujarat, C=IN`; cert SHA-256 `c6d897c392d4493450180f6cbd3fcadbe883f7d90d58f8e5213c795d2887a8bc` |
| 7 | Offline-Only Permission Audit (`aapt2 dump permissions` & merged manifest) | **PASS** | **Zero** `INTERNET` and **zero** `ACCESS_NETWORK_STATE` permissions present. Only minimal required permissions: `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `WAKE_LOCK`, plus AndroidX `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |
| 8 | ARM64 ABI Verification (`unzip -l`) | **PASS** | Contains `arm64-v8a` native libs only: `libLiteRt.so` (5.0 MB), `libLiteRtClGlAccelerator.so` (2.8 MB), `liblitertlm_jni.so` (15.4 MB), `libvosk.so` (10.0 MB), `libjnidispatch.so` (176 KB), `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so` |
| 9 | R8 Keep-Rule Verification (`mapping.txt`) | **PASS** | LiteRT-LM (`Backend`, `CPU`, `GPU`, `NPU`, `Conversation`, etc.) preserved un-obfuscated |
| 10 | Build Artifacts SHA-256 | **PASS** | APK SHA-256: `492e52a2cb7acf0834700bc69dcc511a77f1a2b96e72d3f435fd82fbfeb9e788` |

### Build Warnings Noted (Non-Blocking)
- `android.defaults.buildfeatures.buildconfig=true` deprecation notice for AGP 9.0.
- `jvmTarget: String` deprecation notice (can migrate to `compilerOptions` DSL in future).
- R8 Kotlin metadata parser warnings due to AGP 8.7.3's bundled R8 predating Kotlin 2.2 metadata (`-keep` rules ensure LiteRT-LM, Vosk, JNA, Room, and Gson classes are retained).
- Native `.so` libraries from upstream AARs (`liblitertlm_jni.so`, `libvosk.so`, etc.) packaged unstripped as shipped.
- `tools:node="remove"` warnings on `INTERNET` / `ACCESS_NETWORK_STATE` confirm no dependency attempted to introduce those permissions.

---

## 2. Tests Requiring Physical iQOO Z7 Pro Hardware

Because no physical Android device or ARM64 emulator is connected in this remote build VM, the following **cannot** be claimed as verified and **must be tested on the physical iQOO Z7 Pro**:

| Feature / Scenario | Status | What to Verify on Device |
| --- | --- | --- |
| `JarvisDeviceSmokeTest` instrumentation suite | **NOT RUN** (compiled only) | Run via Android Studio / `connectedDebugAndroidTest` on iQOO Z7 Pro |
| Spoken wake word ("Hey Jarvis") | **REQUIRES DEVICE** | Import Vosk EN-US zip, enable Wake Mode, test in quiet & noisy rooms |
| Wake-only follow-up ("Hey Jarvis" → "Yes, sir." → command) | **REQUIRES DEVICE** | Verify TTS finishes, mic pauses cleanly during speech, no self-trigger |
| Complete utterance ("Hey Jarvis what time is it") | **REQUIRES DEVICE** | Verify single-breath trigger executes immediately |
| Hindi / Gujarati voice recognition | **REQUIRES DEVICE** | Import `vosk-model-small-hi-0.22.zip` and `vosk-model-small-gu-0.42.zip`, switch language |
| Offline Android TTS (male/female, rate, pitch) | **REQUIRES DEVICE** | Install offline voices, run Speaker Test, verify echo cooldown |
| Real Gemma 3 1B INT4 (`.litertlm`) inference | **REQUIRES DEVICE** | Import `gemma3-1b-it-int4.litertlm`, test CPU 4-thread vs GPU OpenCL & tok/s |
| Text input & chat history persistence | **REQUIRES DEVICE** | Send commands & AI prompts, force-close & reopen app |
| Reminder persistence & reboot restoration | **REQUIRES DEVICE** | Schedule reminder, reboot phone, verify reminder fires & mic stays off until user taps |
| Screen-off background listening on Funtouch OS | **REQUIRES DEVICE** | Enable High background power usage, lock screen 15+ min, test wake word |
| Foreground notification Stop / Pause / Resume | **REQUIRES DEVICE** | Verify Stop immediately releases mic indicator dot |
| Denied permissions & missing models UX | **REQUIRES DEVICE** | Deny mic/notifications, clear models, verify clear error messages without crash |
| Unavailable TTS fallback | **REQUIRES DEVICE** | Disable TTS engine, verify app stays functional in text mode |
| Interrupted recording (phone call / another mic app) | **REQUIRES DEVICE** | Play call/voice recorder during Wake Mode, verify safe pause & recovery |
| Low RAM & thermal auto-pause | **REQUIRES DEVICE** | Run heavy app/game alongside loaded LLM, verify graceful unload without crash |
| Airplane mode end-to-end | **REQUIRES DEVICE** | Turn Airplane Mode ON, verify all commands, STT, TTS, LLM, notes & reminders work |
| R8 release runtime check with LiteRT-LM JNI | **REQUIRES DEVICE** | Confirm no `ClassNotFoundException` or missing `kotlin-reflect` metadata error during streaming on release APK |

> **Honest Note:** Never assume untested hardware scenarios work until verified directly on the physical iQOO Z7 Pro. If R8 Kotlin-metadata warnings cause any runtime reflection issue inside `litertlm-android` on the device, test with a debug build (`./gradlew assembleDebug`) or set `isMinifyEnabled = false` in `app/build.gradle.kts` and re-sign.
