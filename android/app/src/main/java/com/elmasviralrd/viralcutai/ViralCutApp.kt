package com.elmasviralrd.viralcutai

import android.app.Application
import androidx.room.Room
import com.elmasviralrd.viralcutai.data.SettingsStore
import com.elmasviralrd.viralcutai.data.ViralCutRepository
import com.elmasviralrd.viralcutai.data.local.AppDatabase

class ViralCutApp : Application() {
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var repository: ViralCutRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(this)
        database = Room.databaseBuilder(this, AppDatabase::class.java, "viralcut.db").build()
        repository = ViralCutRepository(this, settingsStore, database)
    }
}
