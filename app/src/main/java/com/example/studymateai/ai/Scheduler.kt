package com.example.studymateai.ai

import com.example.studymateai.data.StudySession
import com.example.studymateai.data.Task
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Represents a single scheduled study slot produced by the rule-based AI scheduler.
 */
data class Slot(
    val task: Task,
    val startTimeMillis: Long,
    val startHour: Int,
    val hours: Float,
    val reason: String,
    val dayOffset: Int
)

object Scheduler {

    val DEFAULT_FREE_HOURS = listOf(9, 11, 14, 16, 19, 21)

    /**
     * Computes task urgency * workload * difficulty.
     * Higher score means the task should be scheduled earlier.
     */
    fun priorityScore(task: Task, now: Long = System.currentTimeMillis()): Double {
        val daysLeft = ((task.deadline - now) / 86_400_000.0).coerceAtLeast(0.5)
        return (task.estimatedHours * task.difficulty) / daysLeft
    }

    /**
     * Generates a multi-day study plan in max 90-minute (1.5h) chunks,
     * applying per-subject speed factors and focus-hour preferences.
     */
    fun buildPlan(
        tasks: List<Task>,
        freeHours: List<Int> = DEFAULT_FREE_HOURS,
        now: Long = System.currentTimeMillis(),
        speedFactors: Map<String, Float> = emptyMap(),
        bestFocusHour: Int? = null,
        daysAhead: Int = 7,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Slot> {
        val activeTasks = tasks.filter { !it.done && it.estimatedHours > 0f }
        if (activeTasks.isEmpty() || freeHours.isEmpty()) return emptyList()

        val sortedTasks = activeTasks.sortedByDescending { priorityScore(it, now) }

        val todayDate = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val availableSlots = buildAvailableSlots(
            todayDate = todayDate,
            freeHours = freeHours.distinct().sorted(),
            now = now,
            daysAhead = daysAhead,
            zoneId = zoneId
        )

        if (availableSlots.isEmpty()) return emptyList()

        val plan = mutableListOf<Slot>()
        var slotIndex = 0

        for (task in sortedTasks) {
            val subjectKey = task.subject.trim().lowercase()
            val speedFactor = speedFactors[subjectKey] ?: 1.0f
            val adjustedHours = roundToQuarterHour((task.estimatedHours * speedFactor).coerceAtLeast(0.5f))
            var remaining = adjustedHours
            val daysUntilDue = ((task.deadline - now) / 86_400_000L).coerceAtLeast(0L)
            val difficultyLabel = when (task.difficulty) {
                1 -> "Easy"
                3 -> "Hard"
                else -> "Medium"
            }

            while (remaining > 0.01f && slotIndex < availableSlots.size) {
                val candidate = availableSlots[slotIndex]
                val chunk = minOf(remaining, 1.5f)
                val reasonParts = mutableListOf(
                    if (daysUntilDue == 0L) "Due today" else "Due in $daysUntilDue day${if (daysUntilDue == 1L) "" else "s"}",
                    "$difficultyLabel difficulty"
                )
                if (speedFactor != 1.0f) {
                    reasonParts += "Adjusted ×${String.format("%.2f", speedFactor)} from your pace"
                }
                if (bestFocusHour != null && candidate.hour == bestFocusHour) {
                    reasonParts += "Matches your peak focus hour"
                }

                plan += Slot(
                    task = task,
                    startTimeMillis = candidate.startTimeMillis,
                    startHour = candidate.hour,
                    hours = roundToQuarterHour(chunk),
                    reason = reasonParts.joinToString(" · "),
                    dayOffset = candidate.dayOffset
                )

                remaining -= chunk
                slotIndex++
            }
        }

        return plan
    }

    fun slotsToEntities(slots: List<Slot>): List<StudySession> {
        return slots.map { slot ->
            StudySession(
                taskId = slot.task.id,
                taskTitle = slot.task.title,
                subject = slot.task.subject,
                startTimeMillis = slot.startTimeMillis,
                startHour = slot.startHour,
                plannedHours = slot.hours,
                reason = slot.reason
            )
        }
    }

    private data class CandidateSlot(
        val dayOffset: Int,
        val hour: Int,
        val startTimeMillis: Long
    )

    private fun buildAvailableSlots(
        todayDate: LocalDate,
        freeHours: List<Int>,
        now: Long,
        daysAhead: Int,
        zoneId: ZoneId
    ): List<CandidateSlot> {
        val result = mutableListOf<CandidateSlot>()
        // Allow scheduling into the current hour if we're within 20 minutes of its start.
        val graceCutoff = now - 20 * 60_000L

        for (dayOffset in 0 until daysAhead) {
            val date = todayDate.plusDays(dayOffset.toLong())
            for (hour in freeHours) {
                if (hour !in 0..23) continue
                val startMillis = date.atTime(hour, 0).atZone(zoneId).toInstant().toEpochMilli()
                if (startMillis >= graceCutoff) {
                    result += CandidateSlot(dayOffset, hour, startMillis)
                }
            }
        }
        return result
    }

    private fun roundToQuarterHour(value: Float): Float {
        return (value * 4f).roundToInt() / 4f
    }
}
