package com.example

import android.app.Application
import com.example.data.local.AbrobDatabase
import com.example.data.repository.AbrobRepository
import com.example.data.security.KeystoreManager
import com.example.data.security.PreferencesManager

class AbrobForexApp : Application() {
    lateinit var database: AbrobDatabase
        private set
    lateinit var keystoreManager: KeystoreManager
        private set
    lateinit var preferencesManager: PreferencesManager
        private set
    lateinit var repository: AbrobRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = AbrobDatabase.getInstance(this)
        keystoreManager = KeystoreManager(this)
        preferencesManager = PreferencesManager(this)
        repository = AbrobRepository(
            db = database,
            keystore = keystoreManager
        )
    }
}
