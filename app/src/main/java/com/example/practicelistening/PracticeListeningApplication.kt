package com.example.practicelistening

import android.app.Application
import com.example.practicelistening.di.AppContainer

class PracticeListeningApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
