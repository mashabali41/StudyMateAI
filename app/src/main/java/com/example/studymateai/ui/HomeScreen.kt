package com.example.studymateai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.studymateai.data.StudySession
import com.example.studymateai.data.Task
import com.example.studymateai.ui.components.CompleteSessionDialog
import com.example.studymateai.ui.components.TaskEditorDialog
import com.example.studymateai.ui.components.WhyThisDialog
import com.example.studymateai.viewmodel.StudyMateUiState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: StudyMateUiState,
    onAddTask: (title: String, subject: String, deadlineMillis: Long, hours: Float, difficulty: Int) -> Unit,
    onToggleTaskDone: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit,
    onCompleteSession: (StudySession, Float) -> Unit,
    onReplan: () -> Unit,
    onSeedSamples: () -> Unit,
    onOpenAssistant: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var sessionForWhy by remember { mutableStateOf<StudySession?>(null) }
    var sessionToComplete by remember { mutableStateOf<StudySession?>(null) }

    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val todayFormatted = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d"))
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add task")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = todayFormatted,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                AiTipCard(
                    tip = uiState.aiTip,
                    hasTasks = uiState.tasks.any { !it.done },
                    onReplan = onReplan
                )
            }

            if (uiState.tasks.isEmpty()) {
                item {
                    EmptyPlannerCard(
                        onAddTask = { showAddDialog = true },
                        onSeedSamples = onSeedSamples,
                        onOpenAssistant = onOpenAssistant
                    )
                }
            } else {
                item {
                    Text(
                        text = "Today's Study Plan",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                if (uiState.todaySessions.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "No remaining blocks for today",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (uiState.upcomingSessions.isNotEmpty()) {
                                        "Your next sessions are scheduled starting tomorrow below."
                                    } else {
                                        "All active tasks are completed or waiting to be scheduled."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.todaySessions, key = { "today_${it.id}" }) { session ->
                        SessionCard(
                            session = session,
                            showDate = false,
                            onWhyClick = { sessionForWhy = session },
                            onDoneClick = { sessionToComplete = session }
                        )
                    }
                }

                if (uiState.upcomingSessions.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Upcoming Sessions",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    items(uiState.upcomingSessions.take(6), key = { "up_${it.id}" }) { session ->
                        SessionCard(
                            session = session,
                            showDate = true,
                            onWhyClick = { sessionForWhy = session },
                            onDoneClick = { sessionToComplete = session }
                        )
                    }
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Your Tasks (${uiState.tasks.count { !it.done }} active)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                items(uiState.tasks, key = { "task_${it.id}" }) { task ->
                    TaskRowCard(
                        task = task,
                        onToggleDone = { onToggleTaskDone(task) },
                        onDelete = { onDeleteTask(task) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        TaskEditorDialog(
            dialogTitle = "Add Study Task",
            onDismiss = { showAddDialog = false },
            onConfirm = { title, subject, deadline, hours, difficulty ->
                onAddTask(title, subject, deadline, hours, difficulty)
                showAddDialog = false
            }
        )
    }

    sessionForWhy?.let { session ->
        WhyThisDialog(
            session = session,
            onDismiss = { sessionForWhy = null }
        )
    }

    sessionToComplete?.let { session ->
        CompleteSessionDialog(
            session = session,
            onDismiss = { sessionToComplete = null },
            onConfirm = { actualHours ->
                onCompleteSession(session, actualHours)
                sessionToComplete = null
            }
        )
    }
}

@Composable
private fun AiTipCard(
    tip: String,
    hasTasks: Boolean,
    onReplan: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "StudyMate AI Tip",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                if (hasTasks) {
                    TextButton(
                        onClick = onReplan,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Replan")
                    }
                }
            }
            Text(
                text = tip,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun SessionCard(
    session: StudySession,
    showDate: Boolean,
    onWhyClick: () -> Unit,
    onDoneClick: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val startZoned = Instant.ofEpochMilli(session.startTimeMillis).atZone(zone)
    val timeLabel = if (showDate) {
        startZoned.format(DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a"))
    } else {
        startZoned.format(DateTimeFormatter.ofPattern("h:mm a"))
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$timeLabel · ${String.format(Locale.getDefault(), "%.1f", session.plannedHours)}h",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                AssistChip(
                    onClick = {},
                    label = { Text(session.subject) }
                )
            }

            Text(
                text = session.taskTitle,
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onWhyClick,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Why this?")
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onDoneClick,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Done")
                }
            }
        }
    }
}

@Composable
private fun TaskRowCard(
    task: Task,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit
) {
    val dueFormatted = Instant.ofEpochMilli(task.deadline)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(DateTimeFormatter.ofPattern("MMM d"))
    val diffText = when (task.difficulty) {
        1 -> "Easy"
        3 -> "Hard"
        else -> "Medium"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (task.done) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Checkbox(
                    checked = task.done,
                    onCheckedChange = { onToggleDone() }
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None
                )
                Text(
                    text = "${task.subject} · Due $dueFormatted · ${String.format(Locale.getDefault(), "%.1f", task.estimatedHours)}h · $diffText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete ${task.title}"
                )
            }
        }
    }
}

@Composable
private fun EmptyPlannerCard(
    onAddTask: () -> Unit,
    onSeedSamples: () -> Unit,
    onOpenAssistant: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.School,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "No study tasks yet",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Add your upcoming exams or assignments and StudyMate AI will split them into realistic 90-minute focus blocks.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddTask,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Add Task")
                }
                OutlinedButton(
                    onClick = onOpenAssistant,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Voice / OCR")
                }
            }
            TextButton(
                onClick = onSeedSamples,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Load sample student plan")
            }
        }
    }
}
