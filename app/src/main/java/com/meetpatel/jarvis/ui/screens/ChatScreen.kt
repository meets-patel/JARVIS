package com.meetpatel.jarvis.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.data.db.ChatMessageEntity
import com.meetpatel.jarvis.data.db.ConversationEntity
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    conversations: List<ConversationEntity>,
    activeConversationId: Long,
    messages: List<ChatMessageEntity>,
    streamingReply: String,
    searchResults: List<ChatMessageEntity>,
    onSelectConversation: (Long) -> Unit,
    onNewConversation: () -> Unit,
    onSendMessage: (String) -> Unit,
    onPushToTalk: () -> Unit,
    onPickDocument: () -> Unit,
    onSpeakText: (String) -> Unit,
    onSaveToMemory: (String) -> Unit,
    onSearch: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    LaunchedEffect(messages.size, streamingReply.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("LOCAL CHAT", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
            Row {
                IconButton(onClick = { showSearch = !showSearch; if (!showSearch) { searchQuery = ""; onSearch("") } }) {
                    Icon(Icons.Filled.Search, contentDescription = "Search", tint = palette.accent)
                }
                IconButton(onClick = onPickDocument) {
                    Icon(Icons.Filled.AttachFile, contentDescription = "Summarize document", tint = palette.accent)
                }
                IconButton(onClick = onNewConversation) {
                    Icon(Icons.Filled.Add, contentDescription = "New session", tint = palette.accent)
                }
                IconButton(onClick = { showClearDialog = true }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear history", tint = palette.error)
                }
            }
        }

        // Session switcher pills
        if (conversations.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                conversations.forEach { conv ->
                    val selected = conv.id == activeConversationId
                    Surface(
                        onClick = { onSelectConversation(conv.id) },
                        shape = RoundedCornerShape(50),
                        color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surface,
                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder)
                    ) {
                        Text(
                            text = conv.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) palette.accent else palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it; onSearch(it) },
                placeholder = { Text("Search local history…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
        }

        val displayed = if (showSearch && searchQuery.isNotBlank()) searchResults else messages

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (displayed.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No messages yet.", style = MaterialTheme.typography.titleMedium, color = palette.textSecondary)
                            Text(
                                "Everything stays encrypted in app-private local storage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(displayed, key = { it.id }) { msg ->
                    ChatBubble(
                        message = msg,
                        onCopy = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("JARVIS", msg.content))
                        },
                        onSpeak = { onSpeakText(msg.content) },
                        onSaveMemory = { onSaveToMemory(msg.content) }
                    )
                }
            }

            if (streamingReply.isNotEmpty()) {
                item {
                    ChatBubble(
                        message = ChatMessageEntity(
                            id = -1L,
                            conversationId = activeConversationId,
                            role = "assistant",
                            content = "$streamingReply ▍",
                            source = "llm"
                        ),
                        onCopy = {},
                        onSpeak = {},
                        onSaveMemory = {}
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Input Composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask offline AI or give a command…", color = palette.textSecondary) },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.glassBorder,
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (input.isNotBlank()) { onSendMessage(input); input = "" }
                }),
                trailingIcon = {
                    IconButton(onClick = onPushToTalk) {
                        Icon(Icons.Filled.Mic, contentDescription = "Voice input", tint = palette.accent)
                    }
                }
            )
            Surface(
                onClick = {
                    if (input.isNotBlank()) {
                        onSendMessage(input)
                        input = ""
                    }
                },
                shape = RoundedCornerShape(14.dp),
                color = palette.accent,
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color(0xFF040812))
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = palette.surface,
            title = { Text("Delete all chat history?", color = palette.textPrimary) },
            text = { Text("This permanently deletes all local conversations on this device. This cannot be undone.", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = { showClearDialog = false; onClearHistory() }) {
                    Text("Delete All", color = palette.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onSaveMemory: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val isUser = message.role == "user"
    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = if (isUser) palette.accent.copy(alpha = if (palette.isDark) 0.18f else 0.14f) else palette.glass,
            border = BorderStroke(
                1.dp,
                if (isUser) palette.accent.copy(alpha = 0.5f) else palette.glassBorder
            ),
            modifier = Modifier.widthIn(max = 315.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(message.content, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = buildString {
                            append(timeFmt.format(Date(message.timestamp)))
                            if (!isUser) append(" • ${message.source.uppercase()}")
                            if (message.latencyMs > 0) append(" • ${message.latencyMs}ms")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary
                    )
                    if (!isUser && message.id > 0L) {
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = onSpeak, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = "Speak", tint = palette.accent, modifier = Modifier.size(14.dp))
                        }
                        IconButton(onClick = onCopy, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                        }
                        IconButton(onClick = onSaveMemory, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Filled.BookmarkAdd, contentDescription = "Save to memory", tint = palette.accent, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}
