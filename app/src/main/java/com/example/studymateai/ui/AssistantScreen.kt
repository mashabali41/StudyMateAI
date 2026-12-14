package com.example.studymateai.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.studymateai.ai.ParsedTask
import com.example.studymateai.ui.components.TaskEditorDialog
import com.example.studymateai.ui.components.daysUntilEpoch
import com.example.studymateai.viewmodel.AssistantMessage
import com.example.studymateai.viewmodel.StudyMateUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AssistantScreen(
    uiState: StudyMateUiState,
    onSendCommand: (String) -> Unit,
    onAcceptDraft: (messageId: Long, draft: ParsedTask) -> Unit,
    onDismissDraft: (messageId: Long) -> Unit,
    onAcceptOcrDrafts: (messageId: Long, drafts: List<ParsedTask>) -> Unit,
    onScanDateSheetUri: (android.net.Uri) -> Unit,
    onShowNotice: (String) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var editingTarget by remember { mutableStateOf<Pair<Long, ParsedTask>?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.assistantMessages.size) {
        if (uiState.assistantMessages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.assistantMessages.lastIndex)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            onSendCommand(spoken)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onScanDateSheetUri(uri)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Study Assistant",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Speak, type, or scan a date sheet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = { imagePickerLauncher.launch("image/*") },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scan OCR")
            }
        }

        if (uiState.isOcrProcessing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(uiState.assistantMessages, key = { it.id }) { msg ->
                MessageBubble(
                    message = msg,
                    onAcceptDraft = { draft -> onAcceptDraft(msg.id, draft) },
                    onEditDraft = { draft -> editingTarget = msg.id to draft },
                    onDismissDraft = { onDismissDraft(msg.id) },
                    onAcceptOcrAll = { drafts -> onAcceptOcrDrafts(msg.id, drafts) }
                )
            }
        }

        val suggestions = listOf(
            "DB exam on Friday, 10 hours, hard",
            "Math quiz tomorrow, 2 hours, easy",
            "Reschedule my day"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(suggestions) { suggestion ->
                AssistChip(
                    onClick = { onSendCommand(suggestion) },
                    label = { Text(suggestion) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        Surface(tonalElevation = 3.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(
                                RecognizerIntent.EXTRA_PROMPT,
                                "Say a task, e.g. DB exam on Friday 10 hours hard"
                            )
                        }
                        try {
                            speechLauncher.launch(intent)
                        } catch (_: ActivityNotFoundException) {
                            onShowNotice("Speech recognition is not available on this device. Please type your task instead.")
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Speak task")
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("e.g. OS lab tomorrow 3h medium") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendCommand(inputText)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }

    editingTarget?.let { (messageId, draft) ->
        TaskEditorDialog(
            dialogTitle = "Edit Parsed Task",
            initialTitle = draft.title,
            initialSubject = draft.subject,
            initialDaysUntilDue = daysUntilEpoch(draft.deadlineMillis),
            initialHours = draft.estimatedHours,
            initialDifficulty = draft.difficulty,
            onDismiss = { editingTarget = null },
            onConfirm = { title, subject, deadlineMillis, hours, difficulty ->
                val updated = draft.copy(
                    title = title,
                    subject = subject,
                    deadlineMillis = deadlineMillis,
                    estimatedHours = hours,
                    difficulty = difficulty
                )
                onAcceptDraft(messageId, updated)
                editingTarget = null
            }
        )
    }
}

@Composable
private fun MessageBubble(
    message: AssistantMessage,
    onAcceptDraft: (ParsedTask) -> Unit,
    onEditDraft: (ParsedTask) -> Unit,
    onDismissDraft: () -> Unit,
    onAcceptOcrAll: (List<ParsedTask>) -> Unit
) {
    val alignment = if (message.fromUser) Alignment.End else Alignment.Start
    val containerColor = if (message.fromUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Card(
            modifier = Modifier.widthIn(max = 340.dp),
            colors = CardDefaults.cardColors(containerColor = containerColor)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium
                )

                message.draftTask?.takeIf { !message.resolved }?.let { draft ->
                    DraftSummaryCard(
                        draft = draft,
                        onAccept = { onAcceptDraft(draft) },
                        onChange = { onEditDraft(draft) },
                        onDismiss = onDismissDraft
                    )
                }

                if (message.ocrDrafts.isNotEmpty() && !message.resolved) {
                    OcrDraftListCard(
                        drafts = message.ocrDrafts,
                        onImportAll = { onAcceptOcrAll(message.ocrDrafts) },
                        onDismiss = onDismissDraft
                    )
                }
            }
        }
    }
}

@Composable
private fun DraftSummaryCard(
    draft: ParsedTask,
    onAccept: () -> Unit,
    onChange: () -> Unit,
    onDismiss: () -> Unit
) {
    val dueText = Instant.ofEpochMilli(draft.deadlineMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    val difficultyLabel = when (draft.difficulty) {
        1 -> "Easy"
        3 -> "Hard"
        else -> "Medium"
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(draft.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Subject: ${draft.subject} · Due $dueText\nEffort: ${String.format(Locale.getDefault(), "%.1f", draft.estimatedHours)}h · $difficultyLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onAccept,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Accept")
                }
                OutlinedButton(
                    onClick = onChange,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Change")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun OcrDraftListCard(
    drafts: List<ParsedTask>,
    onImportAll: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            drafts.forEach { item ->
                val due = Instant.ofEpochMilli(item.deadlineMillis)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
                    .format(DateTimeFormatter.ofPattern("MMM d"))
                Text(
                    text = "• ${item.title} (${item.subject}, $due, ${item.estimatedHours}h)",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onImportAll,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Accept All (${drafts.size})")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}
