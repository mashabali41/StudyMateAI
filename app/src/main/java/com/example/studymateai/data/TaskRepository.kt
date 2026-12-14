package com.example.studymateai.data

import kotlinx.coroutines.flow.Flow

/**
 * Single source of truth coordinating Room persistence for tasks and study sessions.
 */
class TaskRepository(
    private val taskDao: TaskDao,
    private val sessionDao: StudySessionDao
) {
    val allTasks: Flow<List<Task>> = taskDao.allTasks()
    val pendingTasks: Flow<List<Task>> = taskDao.pending()
    val allSessions: Flow<List<StudySession>> = sessionDao.allSessions()
    val pendingSessions: Flow<List<StudySession>> = sessionDao.pendingSessions()
    val completedSessions: Flow<List<StudySession>> = sessionDao.completedSessions()

    suspend fun getPendingTasksSnapshot(): List<Task> = taskDao.getPendingList()

    suspend fun getCompletedSessionsSnapshot(): List<StudySession> = sessionDao.getCompletedList()

    suspend fun addTask(task: Task): Long = taskDao.insert(task)

    suspend fun addTasks(tasks: List<Task>): List<Long> = taskDao.insertAll(tasks)

    suspend fun updateTask(task: Task) = taskDao.update(task)

    suspend fun deleteTask(task: Task) = taskDao.delete(task)

    suspend fun setTaskDone(taskId: Int, done: Boolean) = taskDao.setDone(taskId, done)

    suspend fun replacePendingSessions(sessions: List<StudySession>) =
        sessionDao.replacePendingSessions(sessions)

    suspend fun completeSession(session: StudySession, actualHours: Float, completedAtMillis: Long) {
        sessionDao.markCompleted(
            sessionId = session.id,
            actualHours = actualHours.coerceAtLeast(0.25f),
            completedAtMillis = completedAtMillis
        )
    }

    /**
     * Computes per-subject speed factor = sum(actual) / sum(planned), clamped to [0.6, 2.0].
     */
    fun computeSpeedFactors(completed: List<StudySession>): Map<String, Float> {
        return completed
            .filter { it.actualHours != null && it.plannedHours > 0f }
            .groupBy { it.subject.trim().lowercase() }
            .mapValues { (_, list) ->
                val planned = list.sumOf { it.plannedHours.toDouble() }
                val actual = list.sumOf { (it.actualHours ?: it.plannedHours).toDouble() }
                if (planned <= 0.0) 1f else (actual / planned).toFloat().coerceIn(0.6f, 2.0f)
            }
    }

    /**
     * Returns the hour of day (0..23) with the highest count of completed sessions.
     */
    fun computeBestFocusHour(completed: List<StudySession>): Int? {
        if (completed.isEmpty()) return null
        return completed
            .groupingBy { it.startHour }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
    }
}
