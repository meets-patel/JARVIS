package com.meetpatel.jarvis.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.core.Constants
import com.meetpatel.jarvis.core.ContactsHelper
import com.meetpatel.jarvis.core.DeviceInfoHelper
import com.meetpatel.jarvis.core.DeviceSnapshot
import com.meetpatel.jarvis.core.PersonaProfiles
import com.meetpatel.jarvis.data.prefs.FontScaleOption
import com.meetpatel.jarvis.data.prefs.JarvisSettings
import com.meetpatel.jarvis.data.prefs.ThemeMode
import com.meetpatel.jarvis.data.prefs.VoiceGenderPref
import com.meetpatel.jarvis.ui.components.GlassPanel
import com.meetpatel.jarvis.ui.components.OfflineTrustPill
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import com.meetpatel.jarvis.viewmodel.MicTestResult
import com.meetpatel.jarvis.voice.TtsState

@Composable
fun SettingsScreen(
    settings: JarvisSettings,
    ttsState: TtsState,
    micTest: MicTestResult,
    speakerTestStatus: String,
    device: DeviceSnapshot,
    canScheduleExactAlarms: Boolean,
    onUpdateSettings: ((JarvisSettings) -> JarvisSettings) -> Unit,
    onSelectPersona: (String) -> Unit,
    onToggleFloatingOrb: (Boolean) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onExportBackup: (String) -> Unit,
    onImportBackup: (String) -> Unit,
    onRunMicTest: () -> Unit,
    onRunSpeakerTest: () -> Unit,
    onRefreshVoices: () -> Unit,
    onRerunWizard: () -> Unit,
    onClearHistory: () -> Unit,
    onWipeAllData: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val context = LocalContext.current
    var showWipeDialog by remember { mutableStateOf(false) }
    var promptDraft by remember(settings.systemPrompt) { mutableStateOf(settings.systemPrompt) }
    var wakeDraft by remember(settings.customWakePhrases) { mutableStateOf(settings.customWakePhrases) }
    var budgetDraft by remember(settings.monthlyBudgetInr) { mutableStateOf(settings.monthlyBudgetInr.toInt().toString()) }
    var backupPassword by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("SETTINGS & SECURITY", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary) }

        // 1. Voice, Custom Wake Phrases & TTS
        item {
            var nameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("VOICE, INTERACTIVITY & OFFLINE TTS")
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Your Name (for personal greetings)") },
                    placeholder = { Text("Meet") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        TextButton(onClick = { onUpdateSettings { it.copy(userName = nameDraft.trim()) } }) { Text("Save") }
                    }
                )
                Spacer(Modifier.height(6.dp))
                Text("Recognition Engine", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.meetpatel.jarvis.data.prefs.SpeechEngineMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.speechEngineMode == mode,
                            onClick = { onUpdateSettings { it.copy(speechEngineMode = mode) } },
                            label = { Text(mode.label, maxLines = 1) }
                        )
                    }
                }
                Text("Speech Language", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("en-US" to "EN", "en-IN" to "EN-IN", "hi-IN" to "Hindi", "gu-IN" to "Gujarati").forEach { (code, label) ->
                        FilterChip(selected = settings.selectedLanguage == code, onClick = { onUpdateSettings { it.copy(selectedLanguage = code, ttsVoiceName = null) } }, label = { Text(label, maxLines = 1) })
                    }
                }
                ToggleRow("Hands-Free Continuous Dialogue", settings.continuousConversation) { v -> onUpdateSettings { it.copy(continuousConversation = v) } }
                ToggleRow("Wake Detection Chime", settings.wakeChimeEnabled) { v -> onUpdateSettings { it.copy(wakeChimeEnabled = v) } }
                ToggleRow("Wake Word (“Hey Jarvis”)", settings.wakeWordEnabled) { v -> onUpdateSettings { it.copy(wakeWordEnabled = v) } }
                OutlinedTextField(
                    value = wakeDraft,
                    onValueChange = { wakeDraft = it },
                    label = { Text("Custom wake aliases (comma-separated)") },
                    placeholder = { Text("hello bhai, jarvis awake") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = { onUpdateSettings { it.copy(customWakePhrases = wakeDraft.trim()) } }) { Text("Save Wake Aliases") }

                Text("Wake Sensitivity: ${(settings.wakeWordSensitivity * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Slider(value = settings.wakeWordSensitivity, onValueChange = { v -> onUpdateSettings { it.copy(wakeWordSensitivity = v) } }, valueRange = 0.2f..1.0f)
                ToggleRow("Speak Responses Aloud", settings.speakReplies) { v -> onUpdateSettings { it.copy(speakReplies = v) } }
                ToggleRow("Show Live Transcript", settings.showLiveTranscript) { v -> onUpdateSettings { it.copy(showLiveTranscript = v) } }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("TTS Voice Gender", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    IconButton(onClick = onRefreshVoices, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = palette.accent, modifier = Modifier.size(16.dp)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VoiceGenderPref.entries.forEach { g ->
                        FilterChip(selected = settings.ttsVoiceGender == g && settings.ttsVoiceName == null, onClick = { onUpdateSettings { it.copy(ttsVoiceGender = g, ttsVoiceName = null) } }, label = { Text(g.name) })
                    }
                }
                Text("Active Voice: ${ttsState.activeVoiceName.ifBlank { "System default" }}", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                Text("Rate: ${String.format(java.util.Locale.US, "%.2fx", settings.ttsRate)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Slider(value = settings.ttsRate, onValueChange = { v -> onUpdateSettings { it.copy(ttsRate = v) } }, valueRange = 0.6f..1.6f)
                Text("Pitch: ${String.format(java.util.Locale.US, "%.2fx", settings.ttsPitch)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Slider(value = settings.ttsPitch, onValueChange = { v -> onUpdateSettings { it.copy(ttsPitch = v) } }, valueRange = 0.6f..1.4f)

                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRunMicTest, modifier = Modifier.weight(1f), enabled = !micTest.running) {
                        Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                        Spacer(Modifier.width(4.dp))
                        Text(if (micTest.running) "Testing…" else "Test Mic", color = palette.accent)
                    }
                    OutlinedButton(onClick = onRunSpeakerTest, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.success)
                        Spacer(Modifier.width(4.dp))
                        Text("Test Speaker", color = palette.success)
                    }
                }
                if (micTest.statusMessage.isNotBlank()) Text("Mic: ${micTest.statusMessage}", style = MaterialTheme.typography.bodySmall, color = palette.accent)
                if (micTest.recognizedSample.isNotBlank()) Text("Heard: “${micTest.recognizedSample}”", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                if (speakerTestStatus.isNotBlank()) Text("Speaker: $speakerTestStatus", style = MaterialTheme.typography.bodySmall, color = palette.success)
            }
        }

        // 2. Security, Biometric Lock & Encrypted Backup
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = palette.accent.copy(alpha = 0.45f)) {
                SectionHeader("SECURITY & ENCRYPTED BACKUP (AES-256-GCM)")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = palette.accent)
                    Text("Biometric / Fingerprint App Lock", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = settings.biometricLockEnabled, onCheckedChange = { v -> onUpdateSettings { it.copy(biometricLockEnabled = v) } })
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it },
                    label = { Text("Backup Password (min 4 chars)") },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onExportBackup(backupPassword) },
                        enabled = backupPassword.length >= 4,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812))
                    ) { Text("Export .jbackup") }
                    OutlinedButton(
                        onClick = { onImportBackup(backupPassword) },
                        enabled = backupPassword.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Restore") }
                }
            }
        }

        // 3. System Integrations (Floating Orb, Notification Reader, Contacts, Tile, Widget)
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("INTEGRATIONS & OVERLAYS")
                ToggleRow("Floating Mini HUD Orb", settings.floatingOrbEnabled) { enabled ->
                    if (enabled && !Settings.canDrawOverlays(context)) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
                    } else onToggleFloatingOrb(enabled)
                }
                ToggleRow("Local Notification Summarizer", settings.notificationReaderEnabled) { enabled ->
                    onUpdateSettings { it.copy(notificationReaderEnabled = enabled) }
                    if (enabled) runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onRequestContactsPermission, modifier = Modifier.weight(1f)) {
                        Text(if (ContactsHelper.hasPermission(context)) "Contacts ✓" else "Enable Contacts")
                    }
                    OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.BatterySaver, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Battery Rules")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tip: Add the \"JARVIS Voice\" Quick Settings tile by pulling down the notification shade → Edit, or long-press your home screen → Widgets → JARVIS Quick HUD.",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
            }
        }

        // 4. Background & Battery
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("BACKGROUND & BUDGET")
                Text("Session Timeout", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 15, 30, 60, 0).forEach { m ->
                        FilterChip(selected = settings.sessionTimeoutMinutes == m, onClick = { onUpdateSettings { it.copy(sessionTimeoutMinutes = m) } }, label = { Text(if (m == 0) "∞" else "${m}m") })
                    }
                }
                ToggleRow("Auto-pause on high temperature", settings.autoPauseOnThermal) { v -> onUpdateSettings { it.copy(autoPauseOnThermal = v) } }
                OutlinedTextField(
                    value = budgetDraft,
                    onValueChange = { budgetDraft = it },
                    label = { Text("Monthly Expense Budget (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        TextButton(onClick = {
                            budgetDraft.toDoubleOrNull()?.let { amt -> onUpdateSettings { it.copy(monthlyBudgetInr = amt) } }
                        }) { Text("Save") }
                    }
                )
                OutlinedButton(
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply { data = Uri.parse("package:${context.packageName}") }) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (canScheduleExactAlarms) "Exact Alarms Allowed ✓" else "Allow Exact Alarms") }
            }
        }

        // 5. AI Engine & Personas
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("AI PERSONAS, RAG & PARAMETERS")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PersonaProfiles.ALL.take(3).forEach { p ->
                        FilterChip(selected = settings.activePersonaId == p.id, onClick = { onSelectPersona(p.id) }, label = { Text(p.label) })
                    }
                }
                ToggleRow("Auto-use Offline RAG Documents in Chat", settings.ragAutoContext) { v -> onUpdateSettings { it.copy(ragAutoContext = v) } }
                ToggleRow("Include Approved Memory & Summary", settings.rememberContext) { v -> onUpdateSettings { it.copy(rememberContext = v) } }
                ToggleRow("Auto-summarize Long Conversations", settings.autoSummarizeHistory) { v -> onUpdateSettings { it.copy(autoSummarizeHistory = v) } }
                Text("Temperature: ${String.format(java.util.Locale.US, "%.2f", settings.temperature)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Slider(value = settings.temperature.toFloat(), onValueChange = { v -> onUpdateSettings { it.copy(temperature = v.toDouble()) } }, valueRange = 0.0f..1.3f)
                OutlinedTextField(value = promptDraft, onValueChange = { promptDraft = it }, label = { Text("System Instruction") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Button(onClick = { onUpdateSettings { it.copy(systemPrompt = promptDraft.trim().ifEmpty { Constants.DEFAULT_SYSTEM_PROMPT }) } }) { Text("Save Prompt") }
            }
        }

        // 6. Appearance & Privacy
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                SectionHeader("APPEARANCE & PRIVACY")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(selected = settings.themeMode == mode, onClick = { onUpdateSettings { it.copy(themeMode = mode) } }, label = { Text(mode.name) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FontScaleOption.entries.forEach { opt ->
                        FilterChip(selected = settings.fontScale == opt, onClick = { onUpdateSettings { it.copy(fontScale = opt) } }, label = { Text(opt.label, maxLines = 1) })
                    }
                }
                ToggleRow("Haptic Feedback", settings.hapticsEnabled) { v -> onUpdateSettings { it.copy(hapticsEnabled = v) } }
                Spacer(Modifier.height(6.dp))
                OfflineTrustPill()
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onClearHistory, modifier = Modifier.weight(1f)) { Text("Clear Chats", color = palette.warning) }
                    OutlinedButton(onClick = { showWipeDialog = true }, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, palette.error)) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = palette.error, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Erase All", color = palette.error)
                    }
                }
                OutlinedButton(onClick = onRerunWizard, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Setup Wizard")
                }
            }
        }

        // 7. About & Built-in vs External honesty card
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = palette.accent.copy(alpha = 0.55f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = palette.accent)
                    Text("ABOUT", style = MaterialTheme.typography.titleMedium, color = palette.accent)
                }
                Spacer(Modifier.height(4.dp))
                Text("${Constants.APP_NAME} v2.2.0", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                Text(Constants.AUTHOR_CREDIT, style = MaterialTheme.typography.titleMedium, color = palette.accent, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Built-in inside this APK (ready immediately):\n" +
                        "• Hybrid STT: Android 13+ On-Device Speech + bundled Vosk EN/HI offline wake word\n" +
                        "• Hardware Mic DSP (NoiseSuppressor, EchoCanceler, AGC) & Wake Chime\n" +
                        "• Interactive Hinglish/English dialogue, chained commands & always-on background mode\n" +
                        "• ML Kit bundled offline OCR & PDFBox PDF reader\n" +
                        "• Offline RAG, Flashcards/MCQ, Routines, Expenses, Habits\n" +
                        "• Quick Settings Tile, Home Widget, Floating Orb, Biometric Lock, AES-256-GCM Backup\n\n" +
                        "External downloads (per license & size):\n" +
                        "• Gemma 3 1B INT4 (.litertlm, ~584 MB) — import in Models tab or push via ADB\n" +
                        "• Vosk Gujarati (100 MB) — import in Models tab\n" +
                        "• Offline TTS / Speech Services voice packs — Android Settings → Languages / TTS",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text("Device: ${DeviceInfoHelper.formatDeviceSummary(device)}", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            }
        }
    }

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            containerColor = palette.surface,
            title = { Text("Erase all local user data?", color = palette.textPrimary) },
            text = { Text("Deletes all chats, RAG docs, flashcards, reminders, tasks, notes, expenses, habits, notifications, and memories. Model files remain intact.", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = { showWipeDialog = false; onWipeAllData() }) { Text("Erase Everything", color = palette.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { OutlinedButton(onClick = { showWipeDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(title, style = MaterialTheme.typography.labelMedium, color = JarvisThemeAccess.colors.accent, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = JarvisThemeAccess.colors.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
