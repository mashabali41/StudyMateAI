package com.example.studymateai.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.studymateai.data.StudySession
import java.util.concurrent.TimeUnit

class ReminderWorker(
    ctx: Context,
    params: WorkerParameters
) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "Time to study" }
        val subject = inputData.getString(KEY_SUBJECT).orEmpty()
        val hours = inputData.getFloat(KEY_HOURS, 1.0f)
        val reason = inputData.getString(KEY_REASON).orEmpty()

        val body = buildString {
            if (subject.isNotBlank()) append("[$subject] ")
            append("$hours hr session")
            if (reason.isNotBlank()) append(" · $reason")
        }

        NotificationHelper.showStudyReminder(
            context = applicationContext,
            notificationId = title.hashCode(),
            title = "StudyMate AI: $title",
            body = body
        )
        return Result.success()
    }

    companion object {
        const val KEY_TITLE = "title"
        const val KEY_SUBJECT = "subject"
        const val KEY_HOURS = "hours"
        const val KEY_REASON = "reason"
        private const val REMINDER_TAG = "studymate_session_reminder"

        /**
         * Schedules smart reminders 10 minutes before upcoming sessions (or shortly before the user's
         * preferred focus hour if applicable), cancelling stale pending reminders first.
         */
        fun scheduleUpcoming(
            context: Context,
            sessions: List<StudySession>,
            bestFocusHour: Int? = null,
            nowMillis: Long = System.currentTimeMillis()
        ) {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelAllWorkByTag(REMINDER_TAG)

            val upcoming = sessions
                .filter { !it.completed && it.startTimeMillis > nowMillis }
                .take(5)

            upcoming.forEachIndexed { index, session ->
                // Trigger 10 minutes before session start, or 15 minutes before if it's the user's focus hour.
                val leadMillis = if (bestFocusHour != null && session.startHour == bestFocusHour) {
                    15 * 60_000L
                } else {
                    10 * 60_000L
                }
                val delayMillis = (session.startTimeMillis - leadMillis - nowMillis).coerceAtLeast(5_000L)

                val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                    .addTag(REMINDER_TAG)
                    .setInputData(
                        workDataOf(
                            KEY_TITLE to session.taskTitle,
                            KEY_SUBJECT to session.subject,
                            KEY_HOURS to session.plannedHours,
                            KEY_REASON to session.reason
                        )
                    )
                    .build()

                workManager.enqueueUniqueWork(
                    "studymate_reminder_${session.taskId}_${session.startTimeMillis}_$index",
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }
    }
}
