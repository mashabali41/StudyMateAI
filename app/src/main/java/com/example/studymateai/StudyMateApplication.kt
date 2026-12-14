package com.example.studymateai

import android.app.Application
import com.example.studymateai.data.AppDatabase
import com.example.studymateai.data.TaskRepository
import com.example.studymateai.worker.NotificationHelper

class StudyMateApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: TaskRepository by lazy {
        TaskRepository(database.taskDao(), database.studySessionDao())
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannel(this)
    }
}
