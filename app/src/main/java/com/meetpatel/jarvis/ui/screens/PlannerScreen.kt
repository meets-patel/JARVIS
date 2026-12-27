package com.meetpatel.jarvis.ui.screens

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.data.db.MemoryItemEntity
import com.meetpatel.jarvis.data.db.NoteEntity
import com.meetpatel.jarvis.data.db.ReminderEntity
import com.meetpatel.jarvis.data.db.TaskEntity
import com.meetpatel.jarvis.ui.components.GlassPanel
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlannerScreen(
    reminders: List<ReminderEntity>,
    tasks: List<TaskEntity>,
    notes: List<NoteEntity>,
    memories: List<MemoryItemEntity>,
    onAddReminder: (title: String, triggerAtMillis: Long, notes: String, repeatRule: String) -> Unit,
    onToggleReminder: (ReminderEntity) -> Unit,
    onDeleteReminder: (ReminderEntity) -> Unit,
    onAddTask: (title: String, priority: String) -> Unit,
    onToggleTask: (TaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit,
    onAddNote: (title: String, content: String) -> Unit,
    onTogglePinNote: (NoteEntity) -> Unit,
    onDeleteNote: (NoteEntity) -> Unit,
    onSaveMemory: (key: String, value: String) -> Unit,
    onDeleteMemory: (MemoryItemEntity) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val tabs = listOf("Reminders", "Tasks", "Notes", "Memory")
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = palette.accent,
                contentColor = Color(0xFF040812)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text("PLANNER & MEMORY", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
            Spacer(Modifier.height(8.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = palette.surface.copy(alpha = 0.6f),
                contentColor = palette.accent
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            when (selectedTab) {
                0 -> RemindersList(reminders, onToggleReminder, onDeleteReminder)
                1 -> TasksList(tasks, onToggleTask, onDeleteTask)
                2 -> NotesList(notes, onTogglePinNote, onDeleteNote)
                3 -> MemoryList(memories, onDeleteMemory)
            }
        }
    }

    if (showAddDialog) {
        when (selectedTab) {
            0 -> AddReminderDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, offsetMin, notes, repeat ->
                    showAddDialog = false
                    onAddReminder(title, System.currentTimeMillis() + offsetMin * 60_000L, notes, repeat)
                }
            )
            1 -> AddTaskDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, priority ->
                    showAddDialog = false
                    onAddTask(title, priority)
                }
            )
            2 -> AddNoteDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, content ->
                    showAddDialog = false
                    onAddNote(title, content)
                }
            )
            3 -> AddMemoryDialog(
                onDismiss = { showAddDialog = false },
                onSave = { key, value ->
                    showAddDialog = false
                    onSaveMemory(key, value)
                }
            )
        }
    }
}

@Composable
private fun RemindersList(
    reminders: List<ReminderEntity>,
    onToggle: (ReminderEntity) -> Unit,
    onDelete: (ReminderEntity) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val fmt = remember { SimpleDateFormat("EEE, MMM d · hh:mm a", Locale.getDefault()) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
        if (reminders.isEmpty()) {
            item { EmptyPlannerHint("No reminders yet. Say \"Remind me in 15 minutes to drink water\" or tap +.") }
        } else {
            items(reminders, key = { it.id }) { r ->
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { onToggle(r) }) {
                            Icon(
                                if (r.completed) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                                contentDescription = "Complete",
                                tint = if (r.completed) palette.success else palette.accent
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = r.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                                textDecoration = if (r.completed) TextDecoration.LineThrough else TextDecoration.None
                            )
                            Text(
                                text = "${fmt.format(Date(r.triggerAtMillis))}${if (r.repeatRule != "NONE") " • ${r.repeatRule}" else ""}",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent
                            )
                            if (r.notes.isNotBlank()) {
                                Text(r.notes, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                        IconButton(onClick = { onDelete(r) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = palette.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksList(
    tasks: List<TaskEntity>,
    onToggle: (TaskEntity) -> Unit,
    onDelete: (TaskEntity) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
        if (tasks.isEmpty()) {
            item { EmptyPlannerHint("No tasks yet. Tap + or say \"Add task submit report\".") }
        } else {
            items(tasks, key = { it.id }) { t ->
                val pColor = when (t.priority) {
                    "HIGH" -> palette.error
                    "LOW" -> palette.success
                    else -> palette.accent
                }
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { onToggle(t) }) {
                            Icon(
                                if (t.completed) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                                contentDescription = "Complete",
                                tint = if (t.completed) palette.success else pColor
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                                textDecoration = if (t.completed) TextDecoration.LineThrough else TextDecoration.None
                            )
                            Text("${t.priority} PRIORITY", style = MaterialTheme.typography.labelMedium, color = pColor)
                        }
                        IconButton(onClick = { onDelete(t) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = palette.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesList(
    notes: List<NoteEntity>,
    onPin: (NoteEntity) -> Unit,
    onDelete: (NoteEntity) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val fmt = remember { SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
        if (notes.isEmpty()) {
            item { EmptyPlannerHint("No notes yet. Tap + or say \"Take a note buy charger\".") }
        } else {
            items(notes, key = { it.id }) { n ->
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (n.pinned) palette.accent else null
                ) {
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(n.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(n.content, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            Spacer(Modifier.height(4.dp))
                            Text("Updated ${fmt.format(Date(n.updatedAt))}", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                        }
                        IconButton(onClick = { onPin(n) }) {
                            Icon(
                                Icons.Filled.PushPin,
                                contentDescription = "Pin",
                                tint = if (n.pinned) palette.accent else palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onDelete(n) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = palette.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryList(
    memories: List<MemoryItemEntity>,
    onDelete: (MemoryItemEntity) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
        item {
            Text(
                "Only facts you explicitly approve are stored here and passed to the local LLM context. Delete any item anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        if (memories.isEmpty()) {
            item { EmptyPlannerHint("No saved memories yet. Say \"Remember that I prefer concise replies\" or tap +.") }
        } else {
            items(memories, key = { it.id }) { m ->
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.key, style = MaterialTheme.typography.labelMedium, color = palette.accent)
                            Text(m.value, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        }
                        IconButton(onClick = { onDelete(m) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Forget", tint = palette.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPlannerHint(text: String) {
    val palette = JarvisThemeAccess.colors
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        shape = RoundedCornerShape(14.dp),
        color = palette.surface.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, palette.glassBorder)
    ) {
        Text(text, modifier = Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
    }
}

@Composable
private fun AddReminderDialog(onDismiss: () -> Unit, onSave: (String, Long, String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var offsetMin by remember { mutableStateOf(15L) }
    var repeat by remember { mutableStateOf("NONE") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Offline Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("What to remind?") }, singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") })
                Text("Trigger in:", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5L to "5m", 15L to "15m", 60L to "1h", 180L to "3h", 1440L to "1d").forEach { (m, label) ->
                        FilterChip(selected = offsetMin == m, onClick = { offsetMin = m }, label = { Text(label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("NONE", "DAILY", "WEEKLY").forEach { rule ->
                        FilterChip(selected = repeat == rule, onClick = { repeat = rule }, label = { Text(rule) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onSave(title, offsetMin, notes, repeat) },
                colors = ButtonDefaults.buttonColors(containerColor = JarvisThemeAccess.colors.accent, contentColor = Color(0xFF040812))
            ) { Text("Save") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddTaskDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("NORMAL") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task description") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("LOW", "NORMAL", "HIGH").forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (title.isNotBlank()) onSave(title, priority) }) { Text("Add Task") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddNoteDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Local Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content") }, minLines = 3)
            }
        },
        confirmButton = {
            Button(onClick = { if (content.isNotBlank() || title.isNotBlank()) onSave(title, content) }) { Text("Save Note") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddMemoryDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Approved Local Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Label (e.g. Preference)") }, singleLine = true)
                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Fact to remember locally") }, minLines = 2)
            }
        },
        confirmButton = {
            Button(onClick = { if (value.isNotBlank()) onSave(key, value) }) { Text("Save Memory") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
