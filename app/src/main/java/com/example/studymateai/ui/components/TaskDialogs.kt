package com.example.studymateai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.studymateai.data.StudySession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Shared dialog for creating a new task or modifying an assistant-parsed task draft.
 */
@Composable
fun TaskEditorDialog(
    dialogTitle: String,
    initialTitle: String = "",
    initialSubject: String = "",
    initialDaysUntilDue: Int = 3,
    initialHours: Float = 2f,
    initialDifficulty: Int = 2,
    onDismiss: () -> Unit,
    onConfirm: (title: String, subject: String, deadlineMillis: Long, hours: Float, difficulty: Int) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var subject by remember { mutableStateOf(initialSubject) }
    var daysUntilDue by remember { mutableIntStateOf(initialDaysUntilDue.coerceIn(0, 30)) }
    var hours by remember { mutableFloatStateOf(initialHours.coerceIn(0.5f, 20f)) }
    var difficulty by remember { mutableIntStateOf(initialDifficulty.coerceIn(1, 3)) }
    var titleError by remember { mutableStateOf(false) }

    val zone = ZoneId.systemDefault()
    val dueDate = LocalDate.now(zone).plusDays(daysUntilDue.toLong())
    val dueDateFormatted = dueDate.format(DateTimeFormatter.ofPattern("EEE, MMM d"))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (titleError && it.isNotBlank()) titleError = false
                    },
                    label = { Text("Task title") },
                    placeholder = { Text("e.g., DB Midterm Exam") },
                    isError = titleError,
                    supportingText = if (titleError) {
                        { Text("Please enter a task title") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    placeholder = { Text("e.g., Databases") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Due: $dueDateFormatted (in $daysUntilDue day${if (daysUntilDue == 1) "" else "s"})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "Today", 1 to "Tmrw", 3 to "3d", 7 to "7d").forEach { (d, label) ->
                        FilterChip(
                            selected = daysUntilDue == d,
                            onClick = { daysUntilDue = d },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Slider(
                    value = daysUntilDue.toFloat(),
                    onValueChange = { daysUntilDue = it.roundToInt() },
                    valueRange = 0f..21f,
                    steps = 20
                )

                Text(
                    text = "Estimated effort: ${String.format(Locale.getDefault(), "%.1f", hours)} hrs",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = hours,
                    onValueChange = { hours = ((it * 2f).roundToInt() / 2f).coerceIn(0.5f, 20f) },
                    valueRange = 0.5f..20f
                )

                Text("Difficulty", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1 to "Easy", 2 to "Medium", 3 to "Hard").forEach { (level, label) ->
                        FilterChip(
                            selected = difficulty == level,
                            onClick = { difficulty = level },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (title.isBlank()) {
                        titleError = true
                    } else {
                        val deadlineMillis = dueDate.atTime(23, 59)
                            .atZone(zone)
                            .toInstant()
                            .toEpochMilli()
                        onConfirm(
                            title.trim(),
                            subject.trim().ifBlank { "General" },
                            deadlineMillis,
                            hours,
                            difficulty
                        )
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun CompleteSessionDialog(
    session: StudySession,
    onDismiss: () -> Unit,
    onConfirm: (actualHours: Float) -> Unit
) {
    var actualHours by remember { mutableFloatStateOf(session.plannedHours.coerceIn(0.25f, 6f)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Complete Study Session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${session.taskTitle} (${session.subject})",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Planned: ${session.plannedHours}h · How long did it actually take? StudyMate uses this to calibrate your future pace.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Actual time: ${String.format(Locale.getDefault(), "%.2f", actualHours)} hrs",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = actualHours,
                    onValueChange = { actualHours = ((it * 4f).roundToInt() / 4f).coerceIn(0.25f, 6f) },
                    valueRange = 0.25f..6f
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(actualHours) },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Log Session")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun WhyThisDialog(
    session: StudySession,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Why this session?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(session.taskTitle, style = MaterialTheme.typography.titleMedium)
                Text(session.reason, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Scheduled in a ${session.plannedHours}h focus block (max 90 min per block to prevent burnout).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Got it")
            }
        }
    )
}

fun daysUntilEpoch(deadlineMillis: Long): Int {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val target = Instant.ofEpochMilli(deadlineMillis).atZone(zone).toLocalDate()
    return java.time.temporal.ChronoUnit.DAYS.between(today, target).toInt().coerceAtLeast(0)
}
