package com.example.studymateai

import com.example.studymateai.ai.VoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class VoiceParserTest {

    private val zone = ZoneId.of("UTC")
    // Monday, Dec 14, 2026
    private val nowMillis = LocalDate.of(2026, 12, 14).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun parsesExampleSentenceIntoStructuredTask() {
        val parsed = VoiceParser.parseTask(
            input = "DB exam on Friday, 10 hours, hard",
            nowMillis = nowMillis,
            zoneId = zone
        )

        assertNotNull(parsed)
        assertEquals("DB Exam", parsed!!.title)
        assertEquals("DB", parsed.subject)
        assertEquals(10f, parsed.estimatedHours, 0.01f)
        assertEquals(3, parsed.difficulty)

        val dueDate = Instant.ofEpochMilli(parsed.deadlineMillis).atZone(zone).toLocalDate()
        assertEquals(DayOfWeek.FRIDAY, dueDate.dayOfWeek)
    }

    @Test
    fun parsesDateSheetLines() {
        val rawOcr = """
            DATE SHEET
            CS301 Databases Exam - Dec 18 - 6h
            OS202 Operating Systems Quiz - 20 Dec - easy
        """.trimIndent()

        val items = VoiceParser.parseDateSheet(rawOcr, nowMillis = nowMillis, zoneId = zone)
        assertEquals(2, items.size)
        assertEquals("CS301", items[0].subject)
        assertEquals(6f, items[0].estimatedHours, 0.01f)
        assertTrue(items[1].difficulty == 1)
    }
}
