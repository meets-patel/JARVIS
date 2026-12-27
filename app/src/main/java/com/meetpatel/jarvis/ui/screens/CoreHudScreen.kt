package com.meetpatel.jarvis.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.ai.LlmEngineState
import com.meetpatel.jarvis.core.DeviceSnapshot
import com.meetpatel.jarvis.core.PersonaProfiles
import com.meetpatel.jarvis.data.db.RoutineEntity
import com.meetpatel.jarvis.ui.components.GlassPanel
import com.meetpatel.jarvis.ui.components.JarvisCoreOrb
import com.meetpatel.jarvis.ui.components.MicPrivacyBadge
import com.meetpatel.jarvis.ui.components.VoiceWaveform
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import com.meetpatel.jarvis.viewmodel.AssistantStatus
import com.meetpatel.jarvis.viewmodel.AssistantUiState
import com.meetpatel.jarvis.voice.SttEngineState

@Composable
fun CoreHudScreen(
    assistantState: AssistantUiState,
    llmState: LlmEngineState,
    sttState: SttEngineState,
    device: DeviceSnapshot,
    audioLevel: Float,
    waveform: List<Float>,
    selectedLanguage: String,
    activePersonaId: String,
    routines: List<RoutineEntity>,
    hapticsEnabled: Boolean,
    onSelectPersona: (String) -> Unit,
    onRunRoutine: (RoutineEntity) -> Unit,
    onPushToTalk: () -> Unit,
    onBargeIn: () -> Unit,
    onToggleBackgroundService: () -> Unit,
    onPauseResumeService: () -> Unit,
    onStopGeneration: () -> Unit,
    onSendCommand: (String) -> Unit,
    onPickDocument: () -> Unit,
    onOpenModels: () -> Unit,
    onSpeakReply: (String) -> Unit,
    onClearError: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val haptic = LocalHapticFeedback.current
    var commandInput by remember { mutableStateOf("") }

    fun tapHaptic() {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Telemetry Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MicPrivacyBadge(micActive = assistantState.micActive)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (assistantState.serviceActive && assistantState.sessionRemainingLabel.isNotBlank()) {
                    HudMiniChip(text = "TTL ${assistantState.sessionRemainingLabel}", color = palette.warning)
                }
                HudMiniChip(
                    text = "${device.batteryPercent}%",
                    icon = if (device.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                    color = if (device.batteryPercent <= 15) palette.error else palette.accent
                )
                HudMiniChip(text = selectedLanguage.uppercase(), color = palette.textSecondary)
            }
        }

        Spacer(Modifier.height(8.dp))

        // First-launch built-in Vosk extraction bar
        if (assistantState.bundledModelExtracting) {
            GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = palette.accent) {
                Text("Setting up built-in offline English voice engine…", style = MaterialTheme.typography.bodySmall, color = palette.accent)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accent)
            }
            Spacer(Modifier.height(8.dp))
        }

        // Model & STT Telemetry Pill
        Surface(
            onClick = { tapHaptic(); onOpenModels() },
            shape = RoundedCornerShape(14.dp),
            color = palette.surface.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, palette.glassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Memory, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                    Text(
                        text = when {
                            llmState.isLoading -> "Loading ${llmState.loadedModel?.displayName ?: "model"}…"
                            llmState.isReady -> "${llmState.loadedModel?.displayName} • ${llmState.activeBackend}"
                            else -> "Quick + RAG Mode (tap to load Gemma 3 1B)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (sttState.isReady) "STT READY" else "STT INIT",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (sttState.isReady) palette.success else palette.warning
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Switchable AI Persona Pills
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PersonaProfiles.ALL.forEach { persona ->
                FilterChip(
                    selected = activePersonaId == persona.id,
                    onClick = { tapHaptic(); onSelectPersona(persona.id) },
                    label = { Text(persona.label, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        // Hero Animated AI Core Orb (tap while speaking/processing triggers BARGE-IN!)
        JarvisCoreOrb(
            status = assistantState.status,
            audioLevel = audioLevel,
            size = 206.dp,
            onClick = {
                tapHaptic()
                if (assistantState.status == AssistantStatus.SPEAKING || assistantState.status == AssistantStatus.PROCESSING) {
                    onBargeIn()
                } else {
                    onPushToTalk()
                }
            }
        )

        VoiceWaveform(samples = waveform, status = assistantState.status, modifier = Modifier.padding(horizontal = 10.dp))

        // Barge-In hint pill while JARVIS is speaking/generating
        if (assistantState.status == AssistantStatus.SPEAKING || assistantState.status == AssistantStatus.PROCESSING) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { tapHaptic(); onBargeIn() }, shape = RoundedCornerShape(50)) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Interrupt & Speak", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = { tapHaptic(); onStopGeneration() }, shape = RoundedCornerShape(50)) {
                    Icon(Icons.Filled.Stop, contentDescription = null, tint = palette.error, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop", color = palette.error, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (assistantState.liveTranscript.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "“${assistantState.liveTranscript}”",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.accent,
                textAlign = TextAlign.Center
            )
        }

        assistantState.lastError?.let { err ->
            Spacer(Modifier.height(6.dp))
            GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = palette.error.copy(alpha = 0.6f), contentPadding = PaddingValues(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = palette.error, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClearError, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = palette.error, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // JARVIS Output Panel
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (assistantState.streamingReply.isNotEmpty()) "STREAMING • LOCAL AI" else "JARVIS OUTPUT",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent
                )
                IconButton(
                    onClick = {
                        tapHaptic()
                        onSpeakReply(assistantState.streamingReply.ifBlank { assistantState.lastAssistantReply })
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Filled.VolumeUp, contentDescription = "Speak", tint = palette.accent, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = assistantState.streamingReply.ifEmpty { assistantState.lastAssistantReply },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary
            )
            if (assistantState.lastRagSources.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "RAG Sources: ${assistantState.lastRagSources.joinToString(" · ")}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.success
                )
            }
            llmState.lastTokensPerSec?.let { tps ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${String.format(java.util.Locale.US, "%.1f", tps)} tok/s • ${device.availableRamMb} MB free • ${device.thermalLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Primary Voice Controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { tapHaptic(); onPushToTalk() },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (assistantState.status == AssistantStatus.RECORDING) palette.error else palette.accent,
                    contentColor = Color(0xFF040812)
                )
            ) {
                Icon(
                    if (assistantState.status == AssistantStatus.RECORDING) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (assistantState.status == AssistantStatus.RECORDING) "Stop" else "Push to Talk", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = { tapHaptic(); onToggleBackgroundService() },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (assistantState.serviceActive) palette.success else palette.accent)
            ) {
                Icon(
                    if (assistantState.serviceActive) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = if (assistantState.serviceActive) palette.success else palette.accent,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (assistantState.serviceActive) "Stop Wake" else "Wake Mode",
                    color = if (assistantState.serviceActive) palette.success else palette.accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (assistantState.serviceActive) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { tapHaptic(); onPauseResumeService() },
                modifier = Modifier.fillMaxWidth().height(38.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.6f))
            ) {
                Icon(
                    if (assistantState.status == AssistantStatus.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (assistantState.status == AssistantStatus.PAUSED) "Resume Background Mic" else "Pause Background Mic", color = palette.warning)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Routines + Daily Briefing quick row
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChip("Daily Briefing", Icons.Filled.WbSunny) { tapHaptic(); onSendCommand("Daily briefing") }
            routines.filter { it.enabled }.take(4).forEach { r ->
                QuickChip(r.name, Icons.Filled.Bolt) { tapHaptic(); onRunRoutine(r) }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Quick Actions Row
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChip("Time", Icons.Filled.Schedule) { tapHaptic(); onSendCommand("What time is it?") }
            QuickChip("Battery", Icons.Filled.BatteryStd) { tapHaptic(); onSendCommand("Battery level") }
            QuickChip("Torch On", Icons.Filled.FlashlightOn) { tapHaptic(); onSendCommand("Turn on flashlight") }
            QuickChip("Torch Off", Icons.Filled.FlashlightOn) { tapHaptic(); onSendCommand("Turn off flashlight") }
            QuickChip("15% of 450", Icons.Filled.Calculate) { tapHaptic(); onSendCommand("Calculate 15% of 450") }
            QuickChip("Summarize Doc", Icons.Filled.Description) { tapHaptic(); onPickDocument() }
        }

        Spacer(Modifier.height(10.dp))

        // Direct Command Bar
        OutlinedTextField(
            value = commandInput,
            onValueChange = { commandInput = it },
            placeholder = { Text("Command, expense, RAG question, or AI prompt…", color = palette.textSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.glassBorder,
                focusedContainerColor = palette.surface,
                unfocusedContainerColor = palette.surface.copy(alpha = 0.75f),
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = {
                if (commandInput.isNotBlank()) { tapHaptic(); onSendCommand(commandInput); commandInput = "" }
            }),
            trailingIcon = {
                IconButton(onClick = {
                    if (commandInput.isNotBlank()) { tapHaptic(); onSendCommand(commandInput); commandInput = "" }
                }) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = palette.accent)
                }
            }
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun HudMiniChip(text: String, color: Color, icon: ImageVector? = null) {
    val palette = JarvisThemeAccess.colors
    Surface(shape = RoundedCornerShape(50), color = palette.surface.copy(alpha = 0.7f), border = BorderStroke(1.dp, color.copy(alpha = 0.35f))) {
        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            icon?.let { Icon(it, contentDescription = null, tint = color, modifier = Modifier.size(12.dp)) }
            Text(text, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

@Composable
private fun QuickChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    val palette = JarvisThemeAccess.colors
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = palette.glass, border = BorderStroke(1.dp, palette.glassBorder)) {
        Row(modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        }
    }
}
