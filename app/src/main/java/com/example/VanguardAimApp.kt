package com.example

import android.app.Application
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.VanguardDatabase
import com.example.data.repository.AimTrainingRepository
import com.example.notifications.OfflineReminderScheduler

class VanguardAimApp : Application() {

    lateinit var repository: AimTrainingRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = VanguardDatabase.getInstance(this)
        val prefsRepo = UserPreferencesRepository(this)
        repository = AimTrainingRepository(
            dao = database.vanguardDao(),
            prefsRepo = prefsRepo
        )
        OfflineReminderScheduler.ensureChannel(this)
    }
}
