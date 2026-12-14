package com.example.studymateai

import com.example.studymateai.ai.Scheduler
import com.example.studymateai.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SchedulerTest {

    private val zone = ZoneId.of("UTC")
    private val baseNow = LocalDate.of(2026, 12, 14).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun urgentHardTaskGetsHigherPriorityThanEasyLaterTask() {
        val urgent = Task(
            id = 1,
            title = "DB Exam",
            subject = "Databases",
            deadline = baseNow + 86_400_000L,
            estimatedHours = 4f,
            difficulty = 3
        )
        val relaxed = Task(
            id = 2,
            title = "History Reading",
            subject = "History",
            deadline = baseNow + 5 * 86_400_000L,
            estimatedHours = 2f,
            difficulty = 1
        )

        val plan = Scheduler.buildPlan(
            tasks = listOf(relaxed, urgent),
            freeHours = listOf(9, 11, 14, 16),
            now = baseNow,
            zoneId = zone
        )

        assertTrue(plan.isNotEmpty())
        assertEquals("DB Exam", plan.first().task.title)
        assertTrue(plan.all { it.hours <= 1.5f })
    }

    @Test
    fun speedFactorScalesScheduledEffort() {
        val task = Task(
            id = 10,
            title = "Algorithms Lab",
            subject = "Algorithms",
            deadline = baseNow + 3 * 86_400_000L,
            estimatedHours = 2f,
            difficulty = 2
        )

        val plan = Scheduler.buildPlan(
            tasks = listOf(task),
            freeHours = listOf(9, 11, 14, 16),
            now = baseNow,
            speedFactors = mapOf("algorithms" to 1.5f),
            zoneId = zone
        )

        val totalPlanned = plan.sumOf { it.hours.toDouble() }
        assertEquals(3.0, totalPlanned, 0.01)
        assertTrue(plan.first().reason.contains("Adjusted"))
    }
}
