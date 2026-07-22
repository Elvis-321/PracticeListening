package com.example.practicelistening.di

import android.content.Context
import com.example.practicelistening.data.local.AppDatabaseProvider
import com.example.practicelistening.data.repository.ContentRepository
import com.example.practicelistening.data.repository.PracticeRepository
import com.example.practicelistening.data.repository.ThemeRepository

class AppContainer(context: Context) {
    private val applicationContext = context.applicationContext
    private val database by lazy {
        AppDatabaseProvider.getInstance(applicationContext)
    }

    val contentRepository by lazy {
        ContentRepository(applicationContext, database.listeningContentDao())
    }

    val practiceRepository by lazy {
        PracticeRepository(database.listeningContentDao())
    }

    val themeRepository by lazy {
        ThemeRepository(applicationContext)
    }
}
