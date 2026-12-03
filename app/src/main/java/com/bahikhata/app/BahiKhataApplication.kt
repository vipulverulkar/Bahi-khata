package com.bahikhata.app

import android.app.Application
import com.bahikhata.app.feature.reminders.DueReminderWorker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class BahiKhataApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DueReminderWorker.schedule(this)
    }
}
