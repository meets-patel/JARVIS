# Troubleshooting Guide — JARVIS Local AI Assistant

Target device: **iQOO Z7 Pro (MediaTek Dimensity 7200, 8 GB RAM, Android 13+ / Funtouch OS)**

---

## 1. Model Import Issues

### "Unsupported LLM format" or "Downloaded file looks like an HTML/JSON error page"
- Make sure you downloaded the actual binary `.litertlm` file (~584 MB for `gemma3-1b-it-int4.litertlm`), **not** the GitHub/Hugging Face web page HTML.
- Verify the file size in your File Manager before importing.

### "Insufficient storage"
- Importing copies the model into app-private storage (`filesDir/models/`). You need at least **model size + 200 MB free** (approx. ~800 MB free for Gemma 3 1B INT4).
- Once import succeeds, you may safely delete the duplicate downloaded copy from your `Downloads` folder to reclaim space.

### Vosk speech model import fails ("Invalid Vosk model archive")
- Do **not** extract the `.zip` beforehand. Select the original `.zip` downloaded from `https://alphacephei.com/vosk/models`.
- Valid Vosk models contain `am/final.mdl`, `conf/`, and `graph/`.

---

## 2. Offline LLM Performance & Backend Issues

### GPU (OpenCL) fails to initialize
- MediaTek Dimensity GPU OpenCL drivers vary across Funtouch OS updates.
- JARVIS automatically catches GPU initialization errors and falls back to **CPU (4 threads)**. You can manually switch back to **CPU** in **Models → Backend**.

### Slow first response or app pauses briefly while loading
- Initializing a 584 MB INT4 model allocates tensors and builds the LiteRT-LM cache inside `cacheDir/litertlm_cache/`. The first load takes several seconds; subsequent loads are faster.

### Model unloads automatically / "RAM was critically low"
- On 8 GB RAM devices, switching between heavy apps/games and an LLM can trigger Android's `TRIM_MEMORY_RUNNING_CRITICAL`.
- JARVIS safely unloads the LLM to prevent crashes. Close background games/browsers and tap **Load** in **Models**.

---

## 3. Voice Recognition & Wake Word ("Hey Jarvis")

### "No offline Vosk speech model installed"
- Import at least one Vosk `.zip` model in **Models** (`+ EN-US` recommended for best wake-word accuracy).

### Wake word doesn't trigger or triggers too often
- Adjust **Wake Sensitivity** in **Settings → Voice & Speech**.
- Run **Settings → Test Mic** to verify peak/average audio levels and check whether Vosk transcribes your voice clearly.
- In loud environments, use **Push to Talk** as the instant fallback.

### Hindi / Gujarati recognition accuracy
- Make sure the matching Vosk model (`hi-IN` or `gu-IN`) is **Active** in **Models** and selected in **Settings → Language**.
- For wake word across mixed Hinglish/Gujlish, speaking **"Hey Jarvis"** clearly after switching to EN-US or keeping the active language matching your command works best.

---

## 4. Offline Text-to-Speech (TTS)

### "TTS unavailable" or silence during Speaker Test
1. Open Android **Settings → System → Text-to-speech output**.
2. Set **Speech Recognition & Synthesis from Google** (or another offline TTS engine) as preferred engine.
3. Tap the **Settings gear → Install voice data**.
4. Download offline voices for **English (US / India)**, **Hindi**, and **Gujarati**.
5. Return to JARVIS → **Settings** → tap the **Refresh** icon next to *TTS Voice Gender*, then tap **Test Speaker**.

### JARVIS triggers itself right after speaking
- JARVIS automatically pauses `AudioRecord` during TTS and waits 350 ms after playback ends.
- If your phone speaker volume is at 100% in a reverberant room, lower media volume slightly or lower **Wake Sensitivity**.

---

## 5. Background Listening & Funtouch OS Battery Rules

### Background Wake Mode stops after locking the screen
Funtouch OS applies aggressive background task killing. To allow reliable user-started background listening:
1. Open **Settings → Apps → JARVIS → Battery** (or tap **Battery Rules** inside JARVIS Settings).
2. Select **High background power usage** / **Unrestricted**.
3. Open Recent Apps, tap the down arrow next to **JARVIS**, and **Lock** the app card if desired.
4. Keep the **Session Timeout** realistic (e.g., 30 minutes) to preserve battery and thermals.

### Reminders fire a few minutes late
- Android 13/14+ restricts exact alarms unless allowed by the user.
- Open **JARVIS Settings → Allow Alarms** and turn on **Alarms & reminders** for JARVIS.

### Microphone doesn't automatically restart after reboot
- This is **intentional** and required for Android 13+ privacy compliance.
- After reboot, JARVIS automatically restores all saved reminders and displays a gentle notification inviting you to tap and manually reactivate voice listening.

---

## 6. Installing / Updating the APK

### "App not installed"
- Ensure your device is **ARM64** and running **Android 13 (API 33) or newer**.
- If you previously installed a debug build signed with a different key, uninstall the old build first (note: uninstalling removes app-private models and history).
