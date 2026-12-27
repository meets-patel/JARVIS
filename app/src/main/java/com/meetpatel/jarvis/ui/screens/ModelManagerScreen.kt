package com.meetpatel.jarvis.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.ai.LlmEngineState
import com.meetpatel.jarvis.ai.ModelImportProgress
import com.meetpatel.jarvis.core.Constants
import com.meetpatel.jarvis.core.DeviceInfoHelper
import com.meetpatel.jarvis.core.DeviceSnapshot
import com.meetpatel.jarvis.data.db.ModelRecordEntity
import com.meetpatel.jarvis.data.prefs.LlmBackendPref
import com.meetpatel.jarvis.ui.components.GlassPanel
import com.meetpatel.jarvis.ui.components.OfflineTrustPill
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import com.meetpatel.jarvis.voice.SttEngineState

@Composable
fun ModelManagerScreen(
    models: List<ModelRecordEntity>,
    llmState: LlmEngineState,
    sttState: SttEngineState,
    importProgress: ModelImportProgress,
    device: DeviceSnapshot,
    backendPref: LlmBackendPref,
    diskUsedBytes: Long,
    onBackendChange: (LlmBackendPref) -> Unit,
    onImportLlm: () -> Unit,
    onImportVosk: (languageCode: String) -> Unit,
    onCancelImport: () -> Unit,
    onDismissImportStatus: () -> Unit,
    onLoadLlm: (ModelRecordEntity) -> Unit,
    onUnloadLlm: () -> Unit,
    onActivateStt: (ModelRecordEntity) -> Unit,
    onDeleteModel: (ModelRecordEntity) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val context = LocalContext.current
    val llmModels = models.filter { it.type == "LLM" }
    val sttModels = models.filter { it.type == "STT" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("MODEL MANAGER", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                OfflineTrustPill()
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Models are imported through Android's document picker into private storage. JARVIS never accesses the internet.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        // Hardware / Memory Telemetry Card
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TelemetryStat("FREE RAM", "${device.availableRamMb} MB", palette.accent)
                    TelemetryStat("THERMAL", device.thermalLabel, if (device.thermalStatus >= 3) palette.error else palette.success)
                    TelemetryStat("MODELS DISK", DeviceInfoHelper.formatBytes(diskUsedBytes), palette.textPrimary)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Backend:", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    FilterChip(
                        selected = backendPref == LlmBackendPref.CPU,
                        onClick = { onBackendChange(LlmBackendPref.CPU) },
                        label = { Text("CPU (${DeviceInfoHelper.recommendedCpuThreads()} threads)") }
                    )
                    FilterChip(
                        selected = backendPref == LlmBackendPref.GPU,
                        onClick = { onBackendChange(LlmBackendPref.GPU) },
                        label = { Text("GPU (OpenCL)") }
                    )
                }
                Text(
                    "Dimensity 7200 note: CPU 4-thread INT4 is most stable; GPU falls back to CPU automatically if unsupported.",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
            }
        }

        // Live Import Progress / Status Banner
        if (importProgress.active || importProgress.error != null || importProgress.lastCompletedMessage != null) {
            item {
                val border = when {
                    importProgress.error != null -> palette.error
                    importProgress.active -> palette.accent
                    else -> palette.success
                }
                GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = border) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    importProgress.active -> "Importing ${importProgress.modelName}"
                                    importProgress.error != null -> "Import Error"
                                    else -> "Import Complete"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = border
                            )
                            Text(
                                text = importProgress.error ?: importProgress.lastCompletedMessage ?: importProgress.stage,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary
                            )
                        }
                        IconButton(onClick = if (importProgress.active) onCancelImport else onDismissImportStatus) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = border)
                        }
                    }
                    if (importProgress.active) {
                        Spacer(Modifier.height(6.dp))
                        if (importProgress.percent > 0) {
                            LinearProgressIndicator(
                                progress = { importProgress.percent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = palette.accent
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accent)
                        }
                    }
                }
            }
        }

        // Section: Local LLM Models
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("AI LLM (.litertlm / .task)", style = MaterialTheme.typography.titleMedium, color = palette.accent)
                Button(
                    onClick = onImportLlm,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Import LLM", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (llmModels.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text("No LLM imported yet.", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Text(
                        "Download Gemma 3 1B INT4 (.litertlm, ~584 MB) using your browser from the official link below, then tap Import LLM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        } else {
            items(llmModels, key = { it.id }) { m ->
                val isLoaded = llmState.isReady && llmState.loadedModel?.id == m.id
                InstalledModelCard(
                    record = m,
                    isActive = isLoaded,
                    statusLabel = if (isLoaded) "LOADED • ${llmState.activeBackend}" else "READY ON DISK",
                    onPrimaryClick = { if (isLoaded) onUnloadLlm() else onLoadLlm(m) },
                    primaryLabel = if (isLoaded) "Unload" else "Load",
                    primaryIcon = if (isLoaded) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    onDelete = { onDeleteModel(m) }
                )
            }
        }

        // Section: Offline Speech Models (Vosk)
        item {
            Spacer(Modifier.height(4.dp))
            Text("OFFLINE SPEECH (VOSK .zip)", style = MaterialTheme.typography.titleMedium, color = palette.accent)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("en-US" to "EN-US", "en-IN" to "EN-IN", "hi-IN" to "Hindi", "gu-IN" to "Gujarati").forEach { (code, label) ->
                    OutlinedButton(
                        onClick = { onImportVosk(code) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("+ $label", style = MaterialTheme.typography.labelMedium, color = palette.accent, maxLines = 1)
                    }
                }
            }
        }

        if (sttModels.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No offline Vosk speech model installed yet. Download English, Hindi, or Gujarati small ZIP from alphacephei.com/vosk/models and tap + EN-US / + Hindi / + Gujarati.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        } else {
            items(sttModels, key = { it.id }) { m ->
                val isLoaded = sttState.isReady && sttState.loadedModel?.id == m.id
                InstalledModelCard(
                    record = m,
                    isActive = isLoaded,
                    statusLabel = if (isLoaded) "ACTIVE STT" else "INSTALLED (${m.languageCode})",
                    onPrimaryClick = { onActivateStt(m) },
                    primaryLabel = if (isLoaded) "Active" else "Activate",
                    primaryIcon = if (isLoaded) Icons.Filled.CheckCircle else Icons.Filled.PlayArrow,
                    onDelete = { onDeleteModel(m) }
                )
            }
        }

        // Section: Official Download Links (copy-only; app never makes network requests)
        item {
            Spacer(Modifier.height(6.dp))
            Text("OFFICIAL MODEL DOWNLOAD LINKS", style = MaterialTheme.typography.titleMedium, color = palette.accent)
            Text(
                "Tap Copy to open in your phone's browser, download the file, then import it above.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        items(Constants.OFFICIAL_MODELS, key = { it.id }) { info ->
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(info.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            if (info.recommended) {
                                Surface(shape = RoundedCornerShape(6.dp), color = palette.accent.copy(alpha = 0.2f)) {
                                    Text(
                                        "RECOMMENDED",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.accent,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text("${info.format} • ${info.approxSize} • File: ${info.directFileName}", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                        Spacer(Modifier.height(3.dp))
                        Text(info.description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Text(info.officialPageUrl, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    }
                    IconButton(onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText(info.name, info.officialPageUrl))
                        Toast.makeText(context, "Copied official URL", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy URL", tint = palette.accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledModelCard(
    record: ModelRecordEntity,
    isActive: Boolean,
    statusLabel: String,
    onPrimaryClick: () -> Unit,
    primaryLabel: String,
    primaryIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onDelete: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (isActive) palette.success else palette.glassBorder
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(
                Icons.Filled.Memory,
                contentDescription = null,
                tint = if (isActive) palette.success else palette.accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(record.displayName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text(
                    "$statusLabel • ${DeviceInfoHelper.formatBytes(record.sizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isActive) palette.success else palette.accent
                )
                Text(
                    "SHA-256: ${record.sha256.take(16)}…",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onPrimaryClick,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isActive) palette.surface else palette.accent,
                    contentColor = if (isActive) palette.textPrimary else Color(0xFF040812)
                ),
                border = if (isActive) BorderStroke(1.dp, palette.success) else null,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(primaryLabel)
            }
            OutlinedButton(
                onClick = onDelete,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.error.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.error, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Delete", color = palette.error)
            }
        }
    }
}

@Composable
private fun TelemetryStat(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = JarvisThemeAccess.colors.textSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
    }
}
