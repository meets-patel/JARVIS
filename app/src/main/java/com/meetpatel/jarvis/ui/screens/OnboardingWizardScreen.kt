package com.meetpatel.jarvis.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.ai.ModelImportProgress
import com.meetpatel.jarvis.core.Constants
import com.meetpatel.jarvis.ui.components.GlassPanel
import com.meetpatel.jarvis.ui.components.JarvisCoreOrb
import com.meetpatel.jarvis.ui.components.OfflineTrustPill
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import com.meetpatel.jarvis.viewmodel.AssistantStatus
import com.meetpatel.jarvis.viewmodel.MicTestResult

@Composable
fun OnboardingWizardScreen(
    hasMicPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasSttModel: Boolean,
    hasLlmModel: Boolean,
    importProgress: ModelImportProgress,
    micTest: MicTestResult,
    speakerTestStatus: String,
    onRequestPermissions: () -> Unit,
    onImportVosk: (String) -> Unit,
    onImportLlm: () -> Unit,
    onRunMicTest: () -> Unit,
    onRunSpeakerTest: () -> Unit,
    onFinish: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 5

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { (step + 1) / totalSteps.toFloat() },
            modifier = Modifier.fillMaxWidth(),
            color = palette.accent
        )
        Spacer(Modifier.height(6.dp))
        Text("SETUP WIZARD • STEP ${step + 1} OF $totalSteps", style = MaterialTheme.typography.labelMedium, color = palette.accent)
        Spacer(Modifier.height(16.dp))

        when (step) {
            0 -> {
                JarvisCoreOrb(status = AssistantStatus.IDLE, audioLevel = 0f, size = 170.dp)
                Spacer(Modifier.height(12.dp))
                Text(Constants.APP_NAME, style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary, textAlign = TextAlign.Center)
                Text(Constants.AUTHOR_CREDIT, style = MaterialTheme.typography.labelMedium, color = palette.accent)
                Spacer(Modifier.height(14.dp))
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    OfflineTrustPill()
                    Spacer(Modifier.height(8.dp))
                    Text("100% Private & Offline", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Text(
                        "• Zero cloud AI, zero paid APIs, zero telemetry.\n" +
                            "• No INTERNET permission in this build.\n" +
                            "• Optimized for iQOO Z7 Pro (Dimensity 7200, 8 GB RAM, ARM64).\n" +
                            "• Sensitive actions always ask for your confirmation first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            }

            1 -> {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = palette.accent, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(10.dp))
                Text("Permissions", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                Spacer(Modifier.height(10.dp))
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    PermissionRow("Microphone (RECORD_AUDIO)", "Used only for offline wake word & voice commands. Audio is never saved or uploaded.", hasMicPermission)
                    Spacer(Modifier.height(8.dp))
                    PermissionRow("Notifications (POST_NOTIFICATIONS)", "Shows the persistent Stop/Pause voice indicator and fires your local reminders.", hasNotificationPermission)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812))
                    ) {
                        Text(if (hasMicPermission && hasNotificationPermission) "All Core Permissions Granted ✓" else "Grant Core Permissions")
                    }
                }
            }

            2 -> {
                Icon(Icons.Filled.Mic, contentDescription = null, tint = palette.accent, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(10.dp))
                Text("Offline Speech Model (Vosk)", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (hasSttModel) "Speech model installed ✓" else "Import a small Vosk ZIP from alphacephei.com/vosk/models for offline voice recognition:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (hasSttModel) palette.success else palette.textSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onImportVosk("en-US") }, modifier = Modifier.weight(1f)) { Text("EN-US") }
                        OutlinedButton(onClick = { onImportVosk("hi-IN") }, modifier = Modifier.weight(1f)) { Text("Hindi") }
                        OutlinedButton(onClick = { onImportVosk("gu-IN") }, modifier = Modifier.weight(1f)) { Text("Gujarati") }
                    }
                    if (importProgress.active) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accent)
                        Text(importProgress.stage, style = MaterialTheme.typography.labelMedium, color = palette.accent)
                    }
                    if (importProgress.lastCompletedMessage != null) {
                        Text(importProgress.lastCompletedMessage, style = MaterialTheme.typography.bodySmall, color = palette.success)
                    }
                }
            }

            3 -> {
                Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = palette.success, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(10.dp))
                Text("Mic & Speaker Check", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                Spacer(Modifier.height(10.dp))
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onRunSpeakerTest,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.success, contentColor = Color(0xFF040812))
                    ) {
                        Icon(Icons.Filled.VolumeUp, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Run Speaker (TTS) Test")
                    }
                    if (speakerTestStatus.isNotBlank()) {
                        Text(speakerTestStatus, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onRunMicTest, modifier = Modifier.fillMaxWidth(), enabled = !micTest.running) {
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = palette.accent)
                        Spacer(Modifier.width(6.dp))
                        Text(if (micTest.running) "Listening 3s…" else "Run 3s Microphone Test", color = palette.accent)
                    }
                    if (micTest.statusMessage.isNotBlank()) {
                        Text(micTest.statusMessage, style = MaterialTheme.typography.bodySmall, color = palette.accent)
                    }
                }
            }

            4 -> {
                Icon(Icons.Filled.Memory, contentDescription = null, tint = palette.accent, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(10.dp))
                Text("Offline AI Brain (Optional Now)", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (hasLlmModel) "LLM imported and ready! ✓"
                        else "Import Gemma 3 1B INT4 (.litertlm, ~584 MB) from huggingface.co/litert-community/Gemma3-1B-IT for full local AI chat. You can also skip and import later in Models.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (hasLlmModel) palette.success else palette.textSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onImportLlm,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812))
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Import .litertlm Model")
                    }
                    if (importProgress.active) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accent)
                        Text(importProgress.stage, style = MaterialTheme.typography.labelMedium, color = palette.accent)
                    }
                    if (importProgress.error != null) {
                        Text(importProgress.error, style = MaterialTheme.typography.bodySmall, color = palette.error)
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) {
                OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Text("Back")
                }
            }
            Button(
                onClick = { if (step < totalSteps - 1) step++ else onFinish() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812))
            ) {
                Text(if (step < totalSteps - 1) "Next" else "Launch JARVIS", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (step < totalSteps - 1) {
            OutlinedButton(onClick = onFinish, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Skip Wizard & Start Now", color = palette.textSecondary)
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean) {
    val palette = JarvisThemeAccess.colors
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = if (granted) palette.success else palette.textSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(20.dp)
        )
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
    }
}
