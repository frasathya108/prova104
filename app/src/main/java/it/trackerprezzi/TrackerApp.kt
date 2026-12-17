package it.trackerprezzi

import android.app.Application
import android.content.Context
import it.trackerprezzi.data.AppDatabase
import it.trackerprezzi.data.Repository
import it.trackerprezzi.data.Settings
import it.trackerprezzi.notify.Notifier
import it.trackerprezzi.work.Scheduler

class TrackerApp : Application() {
    lateinit var repository: Repository
        private set
    lateinit var settings: Settings
        private set

    override fun onCreate() {
        super.onCreate()
        repository = Repository(AppDatabase.get(this).productDao())
        settings = Settings(this)
        Notifier.createChannel(this)
        Scheduler.schedule(this, settings.intervalHours, replace = false)
    }
}

val Context.app: TrackerApp get() = applicationContext as TrackerApp
