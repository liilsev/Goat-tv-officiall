package com.example

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.example.data.BrowserDatabase
import com.example.data.BrowserPreferences
import com.example.data.BrowserRepository
import com.example.media.DownloadManagerEngine
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch

class GoatBrowserApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: BrowserDatabase by lazy {
        Room.databaseBuilder(
            applicationContext,
            BrowserDatabase::class.java,
            "goat_browser.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    val repository: BrowserRepository by lazy {
        BrowserRepository(database)
    }

    val preferences: BrowserPreferences by lazy {
        BrowserPreferences(applicationContext)
    }

    val accountSync: com.example.data.AccountSync by lazy {
        com.example.data.AccountSync(applicationContext, database, preferences)
    }

    val downloadEngine: DownloadManagerEngine by lazy {
        DownloadManagerEngine(applicationContext, repository)
    }

    override fun onCreate() {
        super.onCreate()
        // The engine's helper processes start this class too.
        if (isMainProcess()) applyStartupSettings()
        com.example.media.BrowserNotifications.ensureChannels(applicationContext)
        // Initialize Google Mobile Ads off the main thread AFTER the first UI frame draws
        // so WebView/GMS init cannot contend with launch splash rendering.
        appScope.launch {
            delay(800L)
            runCatching {
                MobileAds.initialize(applicationContext) { status ->
                    runCatching {
                        MobileAds.setAppMuted(true)
                        MobileAds.setAppVolume(0f)
                    }
                    _adsInitialized.value = true
                    Log.i("GoatBrowserApp", "AdMob initialized (muted video ads enabled): ${status.adapterStatusMap.keys}")
                }
            }.onFailure { err ->
                _adsInitFailed.value = true
                Log.w("GoatBrowserApp", "AdMob init skipped: ${err.message}")
            }
        }
    }

    private fun isMainProcess(): Boolean {
        val process = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            runCatching { java.io.File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrNull()
        }
        return process == packageName
    }

    private fun applyStartupSettings() {
        // Read before any page can load.
        val settings = runBlocking { preferences.stateFlow.first() }
        com.example.browser.GoatRuntime.setHttpsOnly(settings.httpsOnly)
        if (settings.clearOnExit) {
            com.example.browser.GoatRuntime.clearDataOnStart()
            runBlocking(Dispatchers.IO) {
                repository.clearHistory()
                repository.clearClosedTabs()
            }
        }
        CoroutineScope(Dispatchers.Main).launch {
            preferences.stateFlow.map { it.httpsOnly to it.savePasswords }.distinctUntilChanged()
                .collect { (httpsOnly, savePasswords) ->
                    com.example.browser.GoatRuntime.setHttpsOnly(httpsOnly)
                    com.example.browser.GoatRuntime.savePasswords = savePasswords
                }
        }
    }

    companion object {
        private val _adsInitialized = MutableStateFlow(false)
        val adsInitialized: StateFlow<Boolean> = _adsInitialized.asStateFlow()

        private val _adsInitFailed = MutableStateFlow(false)
        val adsInitFailed: StateFlow<Boolean> = _adsInitFailed.asStateFlow()
    }
}
