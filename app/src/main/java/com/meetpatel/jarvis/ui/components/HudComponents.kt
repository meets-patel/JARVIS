package com.meetpatel.jarvis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.commands.PendingConfirmation
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = JarvisThemeAccess.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = palette.glass,
        border = BorderStroke(1.dp, borderColor ?: palette.glassBorder),
        tonalElevation = if (palette.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun MicPrivacyBadge(
    micActive: Boolean,
    offlineOnly: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = JarvisThemeAccess.colors
    val dotColor = if (micActive) palette.success else palette.textSecondary.copy(alpha = 0.5f)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (micActive) palette.success.copy(alpha = 0.14f) else palette.surface,
        border = BorderStroke(
            1.dp,
            if (micActive) palette.success.copy(alpha = 0.55f) else palette.glassBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Icon(
                imageVector = if (micActive) Icons.Filled.Mic else Icons.Filled.MicOff,
                contentDescription = null,
                tint = if (micActive) palette.success else palette.textSecondary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (micActive) "MIC LIVE" else if (offlineOnly) "OFFLINE" else "IDLE",
                style = MaterialTheme.typography.labelMedium,
                color = if (micActive) palette.success else palette.textSecondary
            )
        }
    }
}

@Composable
fun OfflineTrustPill(modifier: Modifier = Modifier) {
    val palette = JarvisThemeAccess.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = palette.accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Shield, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text("NO INTERNET PERM", style = MaterialTheme.typography.labelMedium, color = palette.accent)
        }
    }
}

@Composable
fun ActionConfirmationDialog(
    confirmation: PendingConfirmation,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = palette.surface,
        icon = {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = palette.warning)
        },
        title = {
            Text(
                text = "Confirm: ${confirmation.action.actionLabel}",
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(confirmation.summary, color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                Text(
                    confirmation.warning,
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812))
            ) {
                Text("Confirm & Proceed", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onCancel) {
                Text("Cancel", color = palette.textSecondary)
            }
        }
    )
}
