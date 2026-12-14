package com.example.studymateai.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StudySessionDao {
    @Query("SELECT * FROM study_sessions ORDER BY startTimeMillis ASC")
    fun allSessions(): Flow<List<StudySession>>

    @Query("SELECT * FROM study_sessions WHERE completed = 0 ORDER BY startTimeMillis ASC")
    fun pendingSessions(): Flow<List<StudySession>>

    @Query("SELECT * FROM study_sessions WHERE completed = 1 ORDER BY completedAtMillis DESC")
    fun completedSessions(): Flow<List<StudySession>>

    @Query("SELECT * FROM study_sessions WHERE completed = 1")
    suspend fun getCompletedList(): List<StudySession>

    @Query("DELETE FROM study_sessions WHERE completed = 0")
    suspend fun clearPendingSessions()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<StudySession>)

    @Transaction
    suspend fun replacePendingSessions(sessions: List<StudySession>) {
        clearPendingSessions()
        if (sessions.isNotEmpty()) {
            insertAll(sessions)
        }
    }

    @Query(
        """
        UPDATE study_sessions
        SET completed = 1, actualHours = :actualHours, completedAtMillis = :completedAtMillis
        WHERE id = :sessionId
        """
    )
    suspend fun markCompleted(sessionId: Int, actualHours: Float, completedAtMillis: Long)
}
