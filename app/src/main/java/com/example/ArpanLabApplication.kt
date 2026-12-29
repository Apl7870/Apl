package com.example

import android.app.Application
import com.example.data.ArpanLabDatabase
import com.example.data.ArpanLabRepository
import com.example.security.SecurityPreferences

class AppContainer(application: Application) {
    private val database: ArpanLabDatabase = ArpanLabDatabase.getInstance(application)
    val securityPreferences: SecurityPreferences = SecurityPreferences(application)
    val repository: ArpanLabRepository = ArpanLabRepository(
        dao = database.dao(),
        securityPrefs = securityPreferences,
    )
}

class ArpanLabApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
