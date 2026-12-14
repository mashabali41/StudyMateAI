package com.example.studymateai.ai

import com.example.studymateai.data.Task
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Structured task draft extracted from natural language voice/text or OCR date-sheet lines.
 */
data class ParsedTask(
    val title: String,
    val subject: String,
    val deadlineMillis: Long,
    val estimatedHours: Float,
    val difficulty: Int,
    val confidenceNote: String
) {
    fun toTask(): Task = Task(
        title = title,
        subject = subject,
        deadline = deadlineMillis,
        estimatedHours = estimatedHours,
        difficulty = difficulty
    )
}

/**
 * Rule-based NLP parser converting natural-language commands and OCR date-sheet text into Tasks.
 */
object VoiceParser {

    private val hoursRegex = Regex(
        """(\d+(?:\.\d+)?)\s*(?:hours?|hrs?|h)\b""",
        RegexOption.IGNORE_CASE
    )
    private val minutesRegex = Regex(
        """(\d+)\s*(?:minutes?|mins?|m)\b""",
        RegexOption.IGNORE_CASE
    )
    private val inDaysRegex = Regex(
        """\bin\s+(\d+)\s+days?\b""",
        RegexOption.IGNORE_CASE
    )
    private val monthDayRegex = Regex(
        """\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s+(\d{1,2})\b""",
        RegexOption.IGNORE_CASE
    )
    private val dayMonthRegex = Regex(
        """\b(\d{1,2})\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val numericDateRegex = Regex("""\b(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?\b""")
    private val courseCodeRegex = Regex("""\b([A-Z]{2,5}\s?-?\d{2,4})\b""")

    private val difficultyHardRegex = Regex("""\b(hard|difficult|tough|heavy|complex)\b""", RegexOption.IGNORE_CASE)
    private val difficultyEasyRegex = Regex("""\b(easy|simple|light|quick|basic)\b""", RegexOption.IGNORE_CASE)
    private val difficultyMediumRegex = Regex("""\b(medium|moderate|normal|average)\b""", RegexOption.IGNORE_CASE)

    private val weekdayMap = mapOf(
        "monday" to DayOfWeek.MONDAY, "mon" to DayOfWeek.MONDAY,
        "tuesday" to DayOfWeek.TUESDAY, "tue" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY,
        "wednesday" to DayOfWeek.WEDNESDAY, "wed" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "thu" to DayOfWeek.THURSDAY, "thur" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY,
        "friday" to DayOfWeek.FRIDAY, "fri" to DayOfWeek.FRIDAY,
        "saturday" to DayOfWeek.SATURDAY, "sat" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY, "sun" to DayOfWeek.SUNDAY
    )

    private val weekdayRegex = Regex(
        """\b(?:(next|this|on)\s+)?(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sat|sunday|sun)\b""",
        RegexOption.IGNORE_CASE
    )

    private val taskKeywordsRegex = Regex(
        """\b(exam|quiz|test|midterm|final|assignment|homework|hw|project|lab|paper|presentation|viva|study|revise)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parseTask(
        input: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        defaultHours: Float = 2.0f,
        defaultDifficulty: Int = 2
    ): ParsedTask? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null

        val notes = mutableListOf<String>()
        var working = trimmed

        // 1. Difficulty
        val difficulty = when {
            difficultyHardRegex.containsMatchIn(working) -> {
                working = difficultyHardRegex.replace(working, " ")
                3
            }
            difficultyEasyRegex.containsMatchIn(working) -> {
                working = difficultyEasyRegex.replace(working, " ")
                1
            }
            difficultyMediumRegex.containsMatchIn(working) -> {
                working = difficultyMediumRegex.replace(working, " ")
                2
            }
            else -> {
                notes += "difficulty defaulted"
                defaultDifficulty
            }
        }

        // 2. Estimated hours
        val estimatedHours = extractHours(working)?.let { (hrs, cleaned) ->
            working = cleaned
            hrs
        } ?: run {
            notes += "hours defaulted"
            defaultHours
        }

        // 3. Deadline
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val (deadlineDate, cleanedAfterDate, dateFound) = extractDate(working, today)
        working = cleanedAfterDate
        if (!dateFound) {
            notes += "due date defaulted to +3 days"
        }
        val deadlineMillis = deadlineDate.atTime(23, 59).atZone(zoneId).toInstant().toEpochMilli()

        // 4. Clean title & subject
        val cleanedTitle = cleanTitle(working)
        val title = cleanedTitle.ifBlank { "Study Session" }
        val subject = inferSubject(title)

        val confidenceNote = if (notes.isEmpty()) {
            "Parsed all fields from your input"
        } else {
            "Parsed (${notes.joinToString(", ")})"
        }

        return ParsedTask(
            title = title,
            subject = subject,
            deadlineMillis = deadlineMillis,
            estimatedHours = estimatedHours,
            difficulty = difficulty,
            confidenceNote = confidenceNote
        )
    }

    /**
     * Parses multi-line OCR text from a printed/photographed exam date sheet.
     */
    fun parseDateSheet(
        rawText: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ParsedTask> {
        val ignoredHeaders = setOf("date sheet", "timetable", "exam schedule", "sr no", "course", "subject", "date", "time")
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.length >= 6 }
            .filter { line -> line.lowercase(Locale.getDefault()) !in ignoredHeaders }

        val parsed = mutableListOf<ParsedTask>()
        for (line in lines) {
            val hasDateCue = monthDayRegex.containsMatchIn(line) ||
                dayMonthRegex.containsMatchIn(line) ||
                numericDateRegex.containsMatchIn(line) ||
                weekdayRegex.containsMatchIn(line)
            val hasTaskCue = taskKeywordsRegex.containsMatchIn(line) || courseCodeRegex.containsMatchIn(line)

            if (hasDateCue || hasTaskCue) {
                val item = parseTask(
                    input = line,
                    nowMillis = nowMillis,
                    zoneId = zoneId,
                    defaultHours = 4.0f,
                    defaultDifficulty = if (line.contains("exam", ignoreCase = true) || line.contains("final", ignoreCase = true)) 3 else 2
                )
                if (item != null && item.title != "Study Session") {
                    parsed += item
                }
            }
        }
        return parsed.distinctBy { "${it.title.lowercase()}|${it.deadlineMillis}" }
    }

    private fun extractHours(text: String): Pair<Float, String>? {
        hoursRegex.find(text)?.let { match ->
            val value = match.groupValues[1].toFloatOrNull()?.coerceIn(0.5f, 40f)
            if (value != null) {
                val cleaned = text.removeRange(match.range)
                return value to cleaned
            }
        }
        minutesRegex.find(text)?.let { match ->
            val mins = match.groupValues[1].toFloatOrNull()
            if (mins != null) {
                val hrs = (mins / 60f).coerceAtLeast(0.5f)
                return hrs to text.removeRange(match.range)
            }
        }
        val halfHourRegex = Regex("""\bhalf\s+(?:an\s+)?hour\b""", RegexOption.IGNORE_CASE)
        halfHourRegex.find(text)?.let { match ->
            return 0.5f to text.removeRange(match.range)
        }
        val oneHourRegex = Regex("""\b(?:an|one)\s+hour\b""", RegexOption.IGNORE_CASE)
        oneHourRegex.find(text)?.let { match ->
            return 1.0f to text.removeRange(match.range)
        }
        return null
    }

    private fun extractDate(text: String, today: LocalDate): Triple<LocalDate, String, Boolean> {
        val tomorrowRegex = Regex("""\btomorrow\b""", RegexOption.IGNORE_CASE)
        tomorrowRegex.find(text)?.let {
            return Triple(today.plusDays(1), text.removeRange(it.range), true)
        }

        val todayRegex = Regex("""\b(?:today|tonight)\b""", RegexOption.IGNORE_CASE)
        todayRegex.find(text)?.let {
            return Triple(today, text.removeRange(it.range), true)
        }

        val nextWeekRegex = Regex("""\bnext\s+week\b""", RegexOption.IGNORE_CASE)
        nextWeekRegex.find(text)?.let {
            return Triple(today.plusWeeks(1), text.removeRange(it.range), true)
        }

        inDaysRegex.find(text)?.let { match ->
            val days = match.groupValues[1].toLongOrNull()?.coerceIn(0L, 365L)
            if (days != null) {
                return Triple(today.plusDays(days), text.removeRange(match.range), true)
            }
        }

        weekdayRegex.find(text)?.let { match ->
            val prefix = match.groupValues[1].lowercase(Locale.getDefault())
            val dayKey = match.groupValues[2].lowercase(Locale.getDefault())
            val targetDow = weekdayMap[dayKey]
            if (targetDow != null) {
                val date = if (prefix == "next") {
                    today.with(TemporalAdjusters.next(targetDow))
                } else {
                    today.with(TemporalAdjusters.nextOrSame(targetDow))
                }
                return Triple(date, text.removeRange(match.range), true)
            }
        }

        monthDayRegex.find(text)?.let { match ->
            val month = parseMonth(match.groupValues[1])
            val day = match.groupValues[2].toIntOrNull()
            if (month != null && day != null) {
                val date = resolveMonthDay(today, month, day)
                if (date != null) return Triple(date, text.removeRange(match.range), true)
            }
        }

        dayMonthRegex.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = parseMonth(match.groupValues[2])
            if (month != null && day != null) {
                val date = resolveMonthDay(today, month, day)
                if (date != null) return Triple(date, text.removeRange(match.range), true)
            }
        }

        numericDateRegex.find(text)?.let { match ->
            val first = match.groupValues[1].toIntOrNull()
            val second = match.groupValues[2].toIntOrNull()
            val yearRaw = match.groupValues[3].toIntOrNull()
            if (first != null && second != null) {
                val (monthNum, dayNum) = when {
                    first > 12 -> second to first // DD/MM
                    second > 12 -> first to second // MM/DD
                    else -> second to first // default DD/MM common on student date sheets
                }
                val year = when {
                    yearRaw == null -> today.year
                    yearRaw < 100 -> 2000 + yearRaw
                    else -> yearRaw
                }
                val date = runCatching { LocalDate.of(year, monthNum, dayNum) }.getOrNull()
                    ?.let { if (yearRaw == null && it.isBefore(today)) it.plusYears(1) else it }
                if (date != null) {
                    return Triple(date, text.removeRange(match.range), true)
                }
            }
        }

        return Triple(today.plusDays(3), text, false)
    }

    private fun resolveMonthDay(today: LocalDate, month: Month, day: Int): LocalDate? {
        val candidate = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return null
        return if (candidate.isBefore(today.minusDays(1))) candidate.plusYears(1) else candidate
    }

    private fun parseMonth(token: String): Month? = when (token.lowercase(Locale.getDefault()).take(3)) {
        "jan" -> Month.JANUARY
        "feb" -> Month.FEBRUARY
        "mar" -> Month.MARCH
        "apr" -> Month.APRIL
        "may" -> Month.MAY
        "jun" -> Month.JUNE
        "jul" -> Month.JULY
        "aug" -> Month.AUGUST
        "sep" -> Month.SEPTEMBER
        "oct" -> Month.OCTOBER
        "nov" -> Month.NOVEMBER
        "dec" -> Month.DECEMBER
        else -> null
    }

    private fun cleanTitle(raw: String): String {
        val stripped = raw
            .replace(Regex("""^(?:please\s+)?(?:add|create|schedule|remind me to|i have|got|study)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\b(?:for|on|at|by|due)\s*$""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""[,;|•\-–]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (stripped.isBlank()) return ""
        return stripped.split(" ").joinToString(" ") { word ->
            if (word.uppercase(Locale.getDefault()) == word && word.length <= 6) {
                word
            } else {
                word.replaceFirstChar { it.titlecase(Locale.getDefault()) }
            }
        }
    }

    private fun inferSubject(title: String): String {
        courseCodeRegex.find(title)?.let { return it.groupValues[1].uppercase(Locale.getDefault()) }

        val words = title.split(" ").filter { it.isNotBlank() }
        val stopWords = setOf(
            "exam", "quiz", "test", "midterm", "final", "assignment",
            "homework", "hw", "project", "lab", "paper", "study", "session", "review", "prep"
        )
        val subjectWords = words.takeWhile { it.lowercase(Locale.getDefault()) !in stopWords }
        return when {
            subjectWords.isNotEmpty() -> subjectWords.take(2).joinToString(" ")
            words.isNotEmpty() -> words.first()
            else -> "General"
        }
    }
}
