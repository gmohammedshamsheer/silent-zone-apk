package com.example

import android.app.Application
import com.example.audio.SoundProfileManager
import com.example.ble.BLEScanner
import com.example.data.EventHistoryManager
import com.example.data.SettingsManager
import com.example.data.SilentZoneDatabase
import com.example.domain.RSSIProcessor
import com.example.domain.ZoneDetectionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppContainer(application: Application) {
    val settingsManager = SettingsManager(application)
    private val database = SilentZoneDatabase.getInstance(application)
    val eventHistoryManager = EventHistoryManager(database.zoneEventDao())
    val rssiProcessor = RSSIProcessor()
    val zoneDetectionManager = ZoneDetectionManager()
    val soundProfileManager = SoundProfileManager(application, settingsManager)
    val bleScanner = BLEScanner(application)

    private val _isMonitoringActive = MutableStateFlow(false)
    val isMonitoringActive: StateFlow<Boolean> = _isMonitoringActive.asStateFlow()

    fun setMonitoringActive(active: Boolean) {
        _isMonitoringActive.value = active
    }
}

class SilentZoneApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
