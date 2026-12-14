package com.example.studymateai.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE done = 0 ORDER BY deadline ASC")
    fun pending(): Flow<List<Task>>

    @Query("SELECT * FROM tasks ORDER BY done ASC, deadline ASC")
    fun allTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE done = 0 ORDER BY deadline ASC")
    suspend fun getPendingList(): List<Task>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: Task): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<Task>): List<Long>

    @Update
    suspend fun update(task: Task)

    @Delete
    suspend fun delete(task: Task)

    @Query("UPDATE tasks SET done = :done WHERE id = :taskId")
    suspend fun setDone(taskId: Int, done: Boolean)
}
