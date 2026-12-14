package com.example.studymateai.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.studymateai.StudyMateApplication
import com.example.studymateai.ai.OcrDateSheetHelper
import com.example.studymateai.ai.ParsedTask
import com.example.studymateai.ai.Scheduler
import com.example.studymateai.ai.VoiceParser
import com.example.studymateai.data.AppDatabase
import com.example.studymateai.data.StudySession
import com.example.studymateai.data.Task
import com.example.studymateai.data.TaskRepository
import com.example.studymateai.worker.ReminderWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class DayStudyStat(
    val label: String,
    val hours: Float,
    val isToday: Boolean
)

data class AssistantMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val draftTask: ParsedTask? = null,
    val ocrDrafts: List<ParsedTask> = emptyList(),
    val resolved: Boolean = false
)

data class StudyMateUiState(
    val tasks: List<Task> = emptyList(),
    val todaySessions: List<StudySession> = emptyList(),
    val upcomingSessions: List<StudySession> = emptyList(),
    val completedSessions: List<StudySession> = emptyList(),
    val weeklyStats: List<DayStudyStat> = emptyList(),
    val streakDays: Int = 0,
    val completionPercent: Int = 0,
    val totalHoursThisWeek: Float = 0f,
    val bestFocusHour: Int? = null,
    val speedFactors: Map<String, Float> = emptyMap(),
    val aiTip: String = "Add a task or speak to the assistant to generate your personalized study plan.",
    val assistantMessages: List<AssistantMessage> = emptyList(),
    val isOcrProcessing: Boolean = false,
    val statusBanner: String? = null
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: TaskRepository = (application as? StudyMateApplication)?.repository
        ?: AppDatabase.getInstance(application).let { TaskRepository(it.taskDao(), it.studySessionDao()) }

    private val messageIdCounter = AtomicLong(1L)

    private val assistantMessages = MutableStateFlow(
        listOf(
            AssistantMessage(
                id = messageIdCounter.getAndIncrement(),
                fromUser = false,
                text = "Hi! Tell me what you need to study (for example: \"DB exam on Friday, 10 hours, hard\") or scan an exam date sheet photo. I'll draft a task for your confirmation."
            )
        )
    )
    private val isOcrProcessing = MutableStateFlow(false)
    private val statusBanner = MutableStateFlow<String?>(null)

    private val extraState = combine(
        assistantMessages,
        isOcrProcessing,
        statusBanner
    ) { messages, ocrBusy, banner ->
        Triple(messages, ocrBusy, banner)
    }

    val uiState: StateFlow<StudyMateUiState> = combine(
        repository.allTasks,
        repository.pendingSessions,
        repository.completedSessions,
        extraState
    ) { tasks, pendingSessions, completedSessions, extra ->
        val (messages, ocrBusy, banner) = extra
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val todaySessions = pendingSessions.filter { session ->
            Instant.ofEpochMilli(session.startTimeMillis).atZone(zone).toLocalDate() == today
        }
        val upcomingSessions = pendingSessions.filter { session ->
            Instant.ofEpochMilli(session.startTimeMillis).atZone(zone).toLocalDate().isAfter(today)
        }

        val speedFactors = repository.computeSpeedFactors(completedSessions)
        val bestFocusHour = repository.computeBestFocusHour(completedSessions)
        val weeklyStats = buildWeeklyStats(completedSessions, today, zone)
        val streakDays = computeStreak(completedSessions, today, zone)
        val totalSessionsCount = pendingSessions.size + completedSessions.size
        val completionPercent = if (totalSessionsCount == 0) {
            val doneTasks = tasks.count { it.done }
            if (tasks.isEmpty()) 0 else ((doneTasks * 100f) / tasks.size).toInt()
        } else {
            ((completedSessions.size * 100f) / totalSessionsCount).toInt().coerceIn(0, 100)
        }

        val aiTip = buildAiTip(
            tasks = tasks,
            todaySessions = todaySessions,
            bestFocusHour = bestFocusHour,
            speedFactors = speedFactors
        )

        StudyMateUiState(
            tasks = tasks,
            todaySessions = todaySessions,
            upcomingSessions = upcomingSessions,
            completedSessions = completedSessions,
            weeklyStats = weeklyStats,
            streakDays = streakDays,
            completionPercent = completionPercent,
            totalHoursThisWeek = weeklyStats.sumOf { it.hours.toDouble() }.toFloat(),
            bestFocusHour = bestFocusHour,
            speedFactors = speedFactors,
            aiTip = aiTip,
            assistantMessages = messages,
            isOcrProcessing = ocrBusy,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudyMateUiState()
    )

    fun addTask(
        title: String,
        subject: String,
        deadlineMillis: Long,
        estimatedHours: Float,
        difficulty: Int
    ) {
        viewModelScope.launch {
            repository.addTask(
                Task(
                    title = title.trim(),
                    subject = subject.trim().ifBlank { "General" },
                    deadline = deadlineMillis,
                    estimatedHours = estimatedHours.coerceIn(0.5f, 40f),
                    difficulty = difficulty.coerceIn(1, 3)
                )
            )
            replanInternal()
            statusBanner.value = "Added \"$title\" and updated your study plan."
        }
    }

    fun toggleTaskDone(task: Task) {
        viewModelScope.launch {
            repository.setTaskDone(task.id, !task.done)
            replanInternal()
        }
    }

    fun deleteTask(task: Task) {
        viewModelScope.launch {
            repository.deleteTask(task)
            replanInternal()
            statusBanner.value = "Removed \"${task.title}\" and rescheduled."
        }
    }

    fun completeSession(session: StudySession, actualHours: Float) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.completeSession(session, actualHours, now)

            // Deduct completed hours from the parent task so auto-rescheduling reflects progress.
            val pendingTasks = repository.getPendingTasksSnapshot()
            val parent = pendingTasks.firstOrNull { it.id == session.taskId }
            if (parent != null) {
                val remaining = parent.estimatedHours - session.plannedHours
                if (remaining <= 0.25f) {
                    repository.setTaskDone(parent.id, true)
                } else {
                    repository.updateTask(parent.copy(estimatedHours = remaining))
                }
            }

            replanInternal()
            statusBanner.value = "Logged ${String.format(Locale.getDefault(), "%.1f", actualHours)}h for ${session.subject}!"
        }
    }

    fun replan() {
        viewModelScope.launch {
            replanInternal()
            statusBanner.value = "Schedule refreshed based on your latest priorities."
        }
    }

    fun clearStatusBanner() {
        statusBanner.value = null
    }

    fun seedSampleTasks() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val dayMs = 86_400_000L
            val samples = listOf(
                Task(
                    title = "Database Systems Midterm",
                    subject = "Databases",
                    deadline = now + 2 * dayMs,
                    estimatedHours = 4.5f,
                    difficulty = 3
                ),
                Task(
                    title = "Operating Systems Lab 4",
                    subject = "OS",
                    deadline = now + 3 * dayMs,
                    estimatedHours = 3.0f,
                    difficulty = 2
                ),
                Task(
                    title = "Discrete Math Problem Set",
                    subject = "Math",
                    deadline = now + 5 * dayMs,
                    estimatedHours = 2.0f,
                    difficulty = 1
                )
            )
            repository.addTasks(samples)
            replanInternal()
            statusBanner.value = "Added 3 sample tasks and built today's plan."
        }
    }

    fun handleCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isBlank()) return

        appendMessage(AssistantMessage(id = messageIdCounter.getAndIncrement(), fromUser = true, text = text))

        if (text.contains("reschedule", ignoreCase = true) ||
            text.contains("replan", ignoreCase = true) ||
            text.contains("refresh plan", ignoreCase = true)
        ) {
            viewModelScope.launch {
                replanInternal()
                appendMessage(
                    AssistantMessage(
                        id = messageIdCounter.getAndIncrement(),
                        fromUser = false,
                        text = "Done! I rebuilt your study schedule using your latest deadlines, difficulty scores, and pace."
                    )
                )
            }
            return
        }

        val parsed = VoiceParser.parseTask(text)
        if (parsed == null) {
            appendMessage(
                AssistantMessage(
                    id = messageIdCounter.getAndIncrement(),
                    fromUser = false,
                    text = "I couldn't recognize a task there. Try something like \"OS lab tomorrow, 3 hours, medium\"."
                )
            )
            return
        }

        appendMessage(
            AssistantMessage(
                id = messageIdCounter.getAndIncrement(),
                fromUser = false,
                text = "Here is what I understood (${parsed.confidenceNote}). Review and tap Accept to add it:",
                draftTask = parsed
            )
        )
    }

    fun acceptDraft(messageId: Long, finalDraft: ParsedTask) {
        viewModelScope.launch {
            repository.addTask(finalDraft.toTask())
            replanInternal()
            markMessageResolved(messageId)
            appendMessage(
                AssistantMessage(
                    id = messageIdCounter.getAndIncrement(),
                    fromUser = false,
                    text = "Saved \"${finalDraft.title}\" (${finalDraft.estimatedHours}h) and updated your study plan!"
                )
            )
        }
    }

    fun dismissDraft(messageId: Long) {
        markMessageResolved(messageId)
        appendMessage(
            AssistantMessage(
                id = messageIdCounter.getAndIncrement(),
                fromUser = false,
                text = "Discarded that draft. Let me know whenever you want to add another task."
            )
        )
    }

    fun processDateSheetImage(imageUri: Uri) {
        viewModelScope.launch {
            isOcrProcessing.value = true
            appendMessage(
                AssistantMessage(
                    id = messageIdCounter.getAndIncrement(),
                    fromUser = true,
                    text = "Scanned a date sheet image"
                )
            )

            val result = OcrDateSheetHelper.extractText(getApplication(), imageUri)
            isOcrProcessing.value = false

            result.fold(
                onSuccess = { rawText ->
                    val drafts = VoiceParser.parseDateSheet(rawText)
                    if (drafts.isEmpty()) {
                        appendMessage(
                            AssistantMessage(
                                id = messageIdCounter.getAndIncrement(),
                                fromUser = false,
                                text = "I read text from the image, but couldn't match exam rows cleanly. Try cropping closer to the course & date lines, or type/speak the task directly."
                            )
                        )
                    } else {
                        appendMessage(
                            AssistantMessage(
                                id = messageIdCounter.getAndIncrement(),
                                fromUser = false,
                                text = "I found ${drafts.size} item(s) in your date sheet. Confirm to add them to your planner:",
                                ocrDrafts = drafts
                            )
                        )
                    }
                },
                onFailure = { err ->
                    appendMessage(
                        AssistantMessage(
                            id = messageIdCounter.getAndIncrement(),
                            fromUser = false,
                            text = "Could not read that image (${err.localizedMessage ?: "OCR error"}). Please try another photo."
                        )
                    )
                }
            )
        }
    }

    fun acceptOcrDrafts(messageId: Long, drafts: List<ParsedTask>) {
        viewModelScope.launch {
            if (drafts.isNotEmpty()) {
                repository.addTasks(drafts.map { it.toTask() })
                replanInternal()
            }
            markMessageResolved(messageId)
            appendMessage(
                AssistantMessage(
                    id = messageIdCounter.getAndIncrement(),
                    fromUser = false,
                    text = "Imported ${drafts.size} task(s) from your date sheet and scheduled your study blocks!"
                )
            )
        }
    }

    private suspend fun replanInternal() {
        val pendingTasks = repository.getPendingTasksSnapshot()
        val completedSessions = repository.getCompletedSessionsSnapshot()
        val speedFactors = repository.computeSpeedFactors(completedSessions)
        val bestFocusHour = repository.computeBestFocusHour(completedSessions)

        val slots = Scheduler.buildPlan(
            tasks = pendingTasks,
            speedFactors = speedFactors,
            bestFocusHour = bestFocusHour
        )
        val entities = Scheduler.slotsToEntities(slots)
        repository.replacePendingSessions(entities)
        ReminderWorker.scheduleUpcoming(
            context = getApplication(),
            sessions = entities,
            bestFocusHour = bestFocusHour
        )
    }

    private fun appendMessage(message: AssistantMessage) {
        assistantMessages.update { it + message }
    }

    private fun markMessageResolved(messageId: Long) {
        assistantMessages.update { list ->
            list.map { if (it.id == messageId) it.copy(resolved = true) else it }
        }
    }

    private fun buildWeeklyStats(
        completed: List<StudySession>,
        today: LocalDate,
        zone: ZoneId
    ): List<DayStudyStat> {
        val hoursByDate = completed
            .filter { it.completedAtMillis != null }
            .groupBy {
                Instant.ofEpochMilli(it.completedAtMillis!!).atZone(zone).toLocalDate()
            }
            .mapValues { (_, list) ->
                list.sumOf { (it.actualHours ?: it.plannedHours).toDouble() }.toFloat()
            }

        return (6 downTo 0).map { daysAgo ->
            val date = today.minusDays(daysAgo.toLong())
            val label = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            DayStudyStat(
                label = label,
                hours = hoursByDate[date] ?: 0f,
                isToday = daysAgo == 0
            )
        }
    }

    private fun computeStreak(
        completed: List<StudySession>,
        today: LocalDate,
        zone: ZoneId
    ): Int {
        val activeDates = completed
            .mapNotNull { it.completedAtMillis }
            .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            .toSet()

        if (activeDates.isEmpty()) return 0

        var cursor = if (today in activeDates) today else today.minusDays(1)
        var streak = 0
        while (cursor in activeDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private fun buildAiTip(
        tasks: List<Task>,
        todaySessions: List<StudySession>,
        bestFocusHour: Int?,
        speedFactors: Map<String, Float>
    ): String {
        val pendingCount = tasks.count { !it.done }
        if (pendingCount == 0) {
            return "All clear! Add an exam or assignment with + or ask the Assistant to build today's study blocks."
        }
        if (bestFocusHour != null) {
            val formatted = formatHourWindow(bestFocusHour)
            return "You focus best around $formatted. Reminders are timed shortly before your peak hours."
        }
        val adjustedSubject = speedFactors.entries.firstOrNull { kotlin.math.abs(it.value - 1f) >= 0.1f }
        if (adjustedSubject != null) {
            return "Your ${adjustedSubject.key} pace is ×${String.format(Locale.getDefault(), "%.2f", adjustedSubject.value)} planned time — future blocks adapt automatically."
        }
        val firstSession = todaySessions.firstOrNull()
        return if (firstSession != null) {
            "Start with \"${firstSession.taskTitle}\" (${firstSession.plannedHours}h) — highest urgency × difficulty score."
        } else {
            "You have $pendingCount active task(s). Check upcoming slots or tap Replan to refresh."
        }
    }

    companion object {
        fun formatHourWindow(hour: Int): String {
            fun fmt(h: Int): String {
                val normalized = ((h % 24) + 24) % 24
                val period = if (normalized < 12) "AM" else "PM"
                val h12 = when {
                    normalized == 0 -> 12
                    normalized > 12 -> normalized - 12
                    else -> normalized
                }
                return "$h12 $period"
            }
            return "${fmt(hour)} – ${fmt(hour + 2)}"
        }
    }
}
