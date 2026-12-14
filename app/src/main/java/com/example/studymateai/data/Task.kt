package com.example.studymateai.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Represents a student study task or exam deadline stored in Room.
 */
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val subject: String,
    val deadline: Long,
    val estimatedHours: Float,
    val difficulty: Int, // 1 = easy, 2 = medium, 3 = hard
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
