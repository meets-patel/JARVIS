package com.meetpatel.jarvis.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.meetpatel.jarvis.core.DeviceSnapshot
import com.meetpatel.jarvis.data.db.BenchmarkEntryEntity
import com.meetpatel.jarvis.data.db.CapturedNotificationEntity
import com.meetpatel.jarvis.data.db.ExpenseEntity
import com.meetpatel.jarvis.data.db.FlashcardEntity
import com.meetpatel.jarvis.data.db.HabitEntity
import com.meetpatel.jarvis.data.db.IndexedDocumentEntity
import com.meetpatel.jarvis.data.db.MemoryItemEntity
import com.meetpatel.jarvis.data.db.NoteEntity
import com.meetpatel.jarvis.data.db.ReminderEntity
import com.meetpatel.jarvis.data.db.RoutineEntity
import com.meetpatel.jarvis.data.db.TaskEntity
import com.meetpatel.jarvis.ui.components.CategoryBarChart
import com.meetpatel.jarvis.ui.components.GlassPanel
import com.meetpatel.jarvis.ui.components.SparklineChart
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudioScreen(
    reminders: List<ReminderEntity>,
    tasks: List<TaskEntity>,
    notes: List<NoteEntity>,
    memories: List<MemoryItemEntity>,
    indexedDocs: List<IndexedDocumentEntity>,
    flashcards: List<FlashcardEntity>,
    routines: List<RoutineEntity>,
    expenses: List<ExpenseEntity>,
    habits: List<HabitEntity>,
    notifications: List<CapturedNotificationEntity>,
    benchmarks: List<BenchmarkEntryEntity>,
    device: DeviceSnapshot,
    monthlyBudgetInr: Double,
    lastOcrText: String,
    ocrBusy: Boolean,
    onAddReminder: (String, Long, String, String) -> Unit,
    onToggleReminder: (ReminderEntity) -> Unit,
    onDeleteReminder: (ReminderEntity) -> Unit,
    onAddTask: (String, String) -> Unit,
    onToggleTask: (TaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit,
    onAddNote: (String, String) -> Unit,
    onTogglePinNote: (NoteEntity) -> Unit,
    onDeleteNote: (NoteEntity) -> Unit,
    onSaveMemory: (String, String) -> Unit,
    onDeleteMemory: (MemoryItemEntity) -> Unit,
    onPickRagDocument: (generateQuiz: Boolean) -> Unit,
    onGenerateQuizFromDoc: (IndexedDocumentEntity) -> Unit,
    onDeleteIndexedDoc: (IndexedDocumentEntity) -> Unit,
    onAskRagQuestion: (String) -> Unit,
    onPickOcrImage: () -> Unit,
    onSaveOcrAsNote: (String, String) -> Unit,
    onIndexOcrToRag: (String, String) -> Unit,
    onToggleFlashcardMastered: (FlashcardEntity) -> Unit,
    onDeleteFlashcard: (FlashcardEntity) -> Unit,
    onClearFlashcards: () -> Unit,
    onAddRoutine: (String, String, List<String>) -> Unit,
    onToggleRoutine: (RoutineEntity) -> Unit,
    onRunRoutine: (RoutineEntity) -> Unit,
    onDeleteRoutine: (RoutineEntity) -> Unit,
    onAddExpense: (String, Double, String) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit,
    onAddHabit: (String) -> Unit,
    onCheckInHabit: (HabitEntity) -> Unit,
    onDeleteHabit: (HabitEntity) -> Unit,
    onSummarizeNotifications: () -> Unit,
    onClearNotifications: () -> Unit,
    onClearBenchmarks: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val sections = listOf("Planner", "RAG / PDF", "OCR", "Study", "Routines", "Life", "Alerts", "Bench")
    var selected by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sections.forEachIndexed { idx, label ->
                FilterChip(
                    selected = selected == idx,
                    onClick = { selected = idx },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        when (selected) {
            0 -> PlannerScreen(
                reminders, tasks, notes, memories,
                onAddReminder, onToggleReminder, onDeleteReminder,
                onAddTask, onToggleTask, onDeleteTask,
                onAddNote, onTogglePinNote, onDeleteNote,
                onSaveMemory, onDeleteMemory
            )
            1 -> RagDocumentsSection(indexedDocs, onPickRagDocument, onGenerateQuizFromDoc, onDeleteIndexedDoc, onAskRagQuestion)
            2 -> OcrScannerSection(lastOcrText, ocrBusy, onPickOcrImage, onSaveOcrAsNote, onIndexOcrToRag)
            3 -> FlashcardsQuizSection(flashcards, onToggleFlashcardMastered, onDeleteFlashcard, onClearFlashcards)
            4 -> RoutinesSection(routines, onAddRoutine, onToggleRoutine, onRunRoutine, onDeleteRoutine)
            5 -> LifeSection(expenses, habits, monthlyBudgetInr, onAddExpense, onDeleteExpense, onAddHabit, onCheckInHabit, onDeleteHabit)
            6 -> NotificationsSection(notifications, onSummarizeNotifications, onClearNotifications)
            7 -> BenchmarksSection(benchmarks, device, onClearBenchmarks)
        }
    }
}

@Composable
private fun RagDocumentsSection(
    docs: List<IndexedDocumentEntity>,
    onPick: (Boolean) -> Unit,
    onQuiz: (IndexedDocumentEntity) -> Unit,
    onDelete: (IndexedDocumentEntity) -> Unit,
    onAsk: (String) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    var ragQuestion by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("OFFLINE RAG KNOWLEDGE BASE", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
            Text(
                "Index PDFs, TXT, MD, CSV, JSON, or HTML locally in SQLite. Questions automatically retrieve cited chunks offline.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onPick(false) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812))
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Index PDF/Doc")
                }
                OutlinedButton(onClick = { onPick(true) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                    Spacer(Modifier.width(4.dp))
                    Text("Index + Quiz", color = palette.accent)
                }
            }
        }
        item {
            OutlinedTextField(
                value = ragQuestion,
                onValueChange = { ragQuestion = it },
                label = { Text("Ask your indexed documents…") },
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    Button(
                        onClick = { if (ragQuestion.isNotBlank()) { onAsk(ragQuestion); ragQuestion = "" } },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) { Text("Ask") }
                }
            )
        }
        if (docs.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text("No documents indexed yet. Tap Index PDF/Doc to build your private local knowledge base.", color = palette.textSecondary)
                }
            }
        } else {
            items(docs, key = { it.id }) { doc ->
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.LibraryBooks, contentDescription = null, tint = palette.accent)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(doc.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text("${doc.docType} • ${doc.chunkCount} chunks • ${doc.charCount} chars", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                        }
                        IconButton(onClick = { onQuiz(doc) }) {
                            Icon(Icons.Filled.Quiz, contentDescription = "Make flashcards", tint = palette.success)
                        }
                        IconButton(onClick = { onDelete(doc) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = palette.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrScannerSection(
    lastOcrText: String,
    ocrBusy: Boolean,
    onPickImage: () -> Unit,
    onSaveNote: (String, String) -> Unit,
    onIndexRag: (String, String) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("OFFLINE OCR SCANNER", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
            Text(
                "Powered by bundled ML Kit Text Recognition — extracts text from screenshots, bills, receipts, and book pages 100% offline.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onPickImage,
                enabled = !ocrBusy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812))
            ) {
                Icon(Icons.Filled.DocumentScanner, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (ocrBusy) "Scanning image offline…" else "Pick Image / Screenshot")
            }
            if (ocrBusy) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accent)
            }
        }
        if (lastOcrText.isNotBlank()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("EXTRACTED TEXT", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                        IconButton(onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("OCR", lastOcrText))
                            Toast.makeText(context, "Copied OCR text", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(lastOcrText, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onSaveNote("OCR Scan", lastOcrText) }, modifier = Modifier.weight(1f)) { Text("Save Note") }
                        Button(onClick = { onIndexRag("OCR Scan", lastOcrText) }, modifier = Modifier.weight(1f)) { Text("Index + Quiz") }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashcardsQuizSection(
    cards: List<FlashcardEntity>,
    onMaster: (FlashcardEntity) -> Unit,
    onDelete: (FlashcardEntity) -> Unit,
    onClear: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val gson = remember { Gson() }
    val listType = remember { object : TypeToken<List<String>>() {}.type }
    var quizMode by remember { mutableStateOf(false) }
    var revealedIds by remember { mutableStateOf(setOf<Long>()) }
    var selectedAnswers by remember { mutableStateOf(mapOf<Long, Int>()) }
    val score = cards.count { c -> selectedAnswers[c.id] == c.correctIndex }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("FLASHCARDS & QUIZ", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                if (cards.isNotEmpty()) {
                    OutlinedButton(onClick = onClear) { Text("Clear", color = palette.error) }
                }
            }
            if (cards.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = !quizMode, onClick = { quizMode = false }, label = { Text("Flip Cards") })
                    FilterChip(selected = quizMode, onClick = { quizMode = true }, label = { Text("MCQ Quiz ($score/${cards.size})") })
                }
            }
        }
        if (cards.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text("No flashcards yet. Go to RAG / PDF and tap \"Index + Quiz\" on any study PDF or notes file!", color = palette.textSecondary)
                }
            }
        } else {
            items(cards, key = { it.id }) { card ->
                val revealed = card.id in revealedIds
                val options: List<String> = remember(card.optionsJson) {
                    runCatching { gson.fromJson<List<String>>(card.optionsJson, listType) }.getOrDefault(emptyList())
                }
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (card.mastered) palette.success else palette.glassBorder
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(card.sourceTitle, style = MaterialTheme.typography.labelMedium, color = palette.accent)
                        Row {
                            IconButton(onClick = { onMaster(card) }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Mastered", tint = if (card.mastered) palette.success else palette.textSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDelete(card) }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = palette.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Text(card.question, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    if (!quizMode) {
                        if (revealed) {
                            Text("Answer: ${card.answer}", style = MaterialTheme.typography.titleMedium, color = palette.success, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = {
                            revealedIds = if (revealed) revealedIds - card.id else revealedIds + card.id
                        }) { Text(if (revealed) "Hide Answer" else "Reveal Answer") }
                    } else {
                        val picked = selectedAnswers[card.id]
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            options.forEachIndexed { idx, opt ->
                                val isCorrect = idx == card.correctIndex
                                val isPicked = picked == idx
                                val border = when {
                                    picked == null -> palette.glassBorder
                                    isCorrect -> palette.success
                                    isPicked -> palette.error
                                    else -> palette.glassBorder
                                }
                                Surface(
                                    onClick = { if (picked == null) selectedAnswers = selectedAnswers + (card.id to idx) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (picked != null && isCorrect) palette.success.copy(alpha = 0.16f) else palette.surface,
                                    border = BorderStroke(1.dp, border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(opt, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutinesSection(
    routines: List<RoutineEntity>,
    onAdd: (String, String, List<String>) -> Unit,
    onToggle: (RoutineEntity) -> Unit,
    onRun: (RoutineEntity) -> Unit,
    onDelete: (RoutineEntity) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    var showAdd by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("OFFLINE ROUTINES", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                Button(onClick = { showAdd = true }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF040812))) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
            Text("Run multi-step device automations with one voice phrase or tap.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        items(routines, key = { it.id }) { r ->
            GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = if (r.enabled) palette.accent.copy(alpha = 0.5f) else palette.glassBorder) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = palette.accent)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(r.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text("Trigger: “${r.triggerPhrase}” • ${r.stepsJson}", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    }
                    Switch(checked = r.enabled, onCheckedChange = { onToggle(r) })
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onRun(r) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run Now")
                    }
                    OutlinedButton(onClick = { onDelete(r) }) { Text("Delete", color = palette.error) }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var trigger by remember { mutableStateOf("") }
        var steps by remember { mutableStateOf(setOf("BRIEFING", "VOL_50")) }
        val allSteps = listOf("BRIEFING", "TIME", "BATTERY", "TASKS", "TORCH_ON", "TORCH_OFF", "VOL_MUTE", "VOL_20", "VOL_50")
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Create Offline Routine") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Routine Name") }, singleLine = true)
                    OutlinedTextField(value = trigger, onValueChange = { trigger = it }, label = { Text("Voice Trigger Phrase") }, singleLine = true)
                    Text("Steps:", style = MaterialTheme.typography.bodySmall)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        allSteps.forEach { st ->
                            FilterChip(
                                selected = st in steps,
                                onClick = { steps = if (st in steps) steps - st else steps + st },
                                label = { Text(st) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && trigger.isNotBlank() && steps.isNotEmpty()) {
                        onAdd(name, trigger, steps.toList()); showAdd = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { OutlinedButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun LifeSection(
    expenses: List<ExpenseEntity>,
    habits: List<HabitEntity>,
    monthlyBudgetInr: Double,
    onAddExpense: (String, Double, String) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit,
    onAddHabit: (String) -> Unit,
    onCheckInHabit: (HabitEntity) -> Unit,
    onDeleteHabit: (HabitEntity) -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val totalSpent = expenses.sumOf { it.amount }
    val byCat = expenses.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value }.map { it.key to it.value }
    var expTitle by remember { mutableStateOf("") }
    var expAmount by remember { mutableStateOf("") }
    var expCat by remember { mutableStateOf("Food") }
    var habitName by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("EXPENSES & HABITS", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = palette.accent)
                        Text("₹${totalSpent.toInt()} / ₹${monthlyBudgetInr.toInt()}", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    Text("${((totalSpent / monthlyBudgetInr.coerceAtLeast(1.0)) * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (totalSpent / monthlyBudgetInr.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (totalSpent > monthlyBudgetInr) palette.error else palette.accent
                )
                if (byCat.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    CategoryBarChart(items = byCat, accent = palette.accent)
                }
            }
        }
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Text("Quick Add (or say “Coffee 120 rupees add karo”)", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = expTitle, onValueChange = { expTitle = it }, label = { Text("Item") }, modifier = Modifier.weight(1.3f), singleLine = true)
                    OutlinedTextField(value = expAmount, onValueChange = { expAmount = it }, label = { Text("₹") }, modifier = Modifier.weight(0.7f), singleLine = true)
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Food", "Travel", "Bills", "Shopping", "Health", "Other").forEach { c ->
                        FilterChip(selected = expCat == c, onClick = { expCat = c }, label = { Text(c) })
                    }
                }
                Button(onClick = {
                    val amt = expAmount.toDoubleOrNull() ?: 0.0
                    if (expTitle.isNotBlank() && amt > 0) { onAddExpense(expTitle, amt, expCat); expTitle = ""; expAmount = "" }
                }) { Text("Log Expense") }
            }
        }
        items(expenses.take(10), key = { it.id }) { e ->
            GlassPanel(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(e.title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        Text("${e.category} • ₹${e.amount.toInt()}", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                    }
                    IconButton(onClick = { onDeleteExpense(e) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = palette.error) }
                }
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            Text("HABIT STREAKS", style = MaterialTheme.typography.titleMedium, color = palette.accent)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = habitName, onValueChange = { habitName = it }, label = { Text("New habit (e.g. Workout)") }, modifier = Modifier.weight(1f), singleLine = true)
                Button(onClick = { if (habitName.isNotBlank()) { onAddHabit(habitName); habitName = "" } }) { Text("Add") }
            }
        }
        items(habits, key = { it.id }) { h ->
            val doneToday = h.lastCompletedDay == today
            GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = if (doneToday) palette.success else palette.glassBorder) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(h.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text("Streak: ${h.streak}d • Best: ${h.bestStreak}d", style = MaterialTheme.typography.labelMedium, color = if (doneToday) palette.success else palette.accent)
                    }
                    Button(onClick = { onCheckInHabit(h) }, enabled = !doneToday) { Text(if (doneToday) "Done ✓" else "Check In") }
                    IconButton(onClick = { onDeleteHabit(h) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = palette.error) }
                }
            }
        }
    }
}

@Composable
private fun NotificationsSection(
    notifications: List<CapturedNotificationEntity>,
    onSummarize: () -> Unit,
    onClear: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val context = LocalContext.current
    val fmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("LOCAL NOTIFICATION READER", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
            Text("Optional, strictly offline. Enable Notification Access in Android Settings + toggle on in JARVIS Settings.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }, modifier = Modifier.weight(1f)) {
                    Text("Access Settings")
                }
                Button(onClick = onSummarize, modifier = Modifier.weight(1f)) { Text("Summarize") }
            }
            if (notifications.isNotEmpty()) {
                OutlinedButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) { Text("Clear Notification Log", color = palette.error) }
            }
        }
        if (notifications.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = palette.textSecondary)
                    Text("No notifications captured locally yet.", color = palette.textSecondary)
                }
            }
        } else {
            items(notifications, key = { it.id }) { n ->
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text("${n.appName} • ${n.category} • ${fmt.format(Date(n.timestamp))}", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                    if (n.title.isNotBlank()) Text(n.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    if (n.text.isNotBlank()) Text(n.text, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun BenchmarksSection(
    benchmarks: List<BenchmarkEntryEntity>,
    device: DeviceSnapshot,
    onClear: () -> Unit
) {
    val palette = JarvisThemeAccess.colors
    val ordered = benchmarks.reversed()
    val tpsSeries = ordered.map { it.tokensPerSec.toFloat() }.filter { it > 0f }
    val latSeries = ordered.map { it.latencyMs.toFloat() / 1000f }
    val avgTps = if (tpsSeries.isNotEmpty()) tpsSeries.average() else 0.0
    val avgLat = if (latSeries.isNotEmpty()) latSeries.average() else 0.0

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("PERFORMANCE TELEMETRY", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                if (benchmarks.isNotEmpty()) OutlinedButton(onClick = onClear) { Text("Reset") }
            }
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BenchStat("AVG TOK/S", String.format(Locale.US, "%.1f", avgTps), palette.accent)
                    BenchStat("AVG LATENCY", String.format(Locale.US, "%.1fs", avgLat), palette.success)
                    BenchStat("THERMAL", device.thermalLabel, if (device.thermalStatus >= 3) palette.error else palette.success)
                }
                Spacer(Modifier.height(6.dp))
                Text("RAM Free: ${device.availableRamMb} / ${device.totalRamMb} MB • Battery: ${device.batteryPercent}% (${device.batteryTempC}°C)", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            }
        }
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = palette.accent)
                    Text("TOKENS / SECOND HISTORY", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                }
                Spacer(Modifier.height(6.dp))
                if (tpsSeries.size >= 2) SparklineChart(values = tpsSeries, color = palette.accent)
                else Text("Send 2+ AI prompts with Gemma 3 loaded to plot live tok/s.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Text("RESPONSE LATENCY (SECONDS)", style = MaterialTheme.typography.labelMedium, color = palette.success)
                Spacer(Modifier.height(6.dp))
                if (latSeries.size >= 2) SparklineChart(values = latSeries, color = palette.success)
                else Text("Awaiting AI inference samples…", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
        items(benchmarks.take(12), key = { it.id }) { b ->
            GlassPanel(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
                Text("${b.modelName} [${b.backend}]", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                Text("${String.format(Locale.US, "%.1f", b.tokensPerSec)} tok/s • ${b.latencyMs}ms • ${b.ramFreeMb} MB free", style = MaterialTheme.typography.labelMedium, color = palette.accent)
            }
        }
    }
}

@Composable
private fun BenchStat(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = JarvisThemeAccess.colors.textSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
    }
}
