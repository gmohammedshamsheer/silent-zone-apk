package com.example.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SilentZoneApplication
import com.example.audio.ManualSoundAction
import com.example.audio.SoundSwitchResult
import com.example.audio.SystemSoundState
import com.example.ble.BleScannerState
import com.example.data.AppSettings
import com.example.data.EventType
import com.example.data.SavedSoundSnapshot
import com.example.data.ScanPowerMode
import com.example.data.TargetSilentMode
import com.example.data.ZoneEvent
import com.example.domain.RssiTelemetry
import com.example.domain.ZoneSnapshot
import com.example.service.MonitoringService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReadinessFlags(
    val hasNotificationPermission: Boolean = true,
    val isBatteryOptimizationIgnored: Boolean = false
)

data class SilentZoneUiState(
    val isMonitoring: Boolean = false,
    val scannerState: BleScannerState = BleScannerState(),
    val rssiTelemetry: RssiTelemetry = RssiTelemetry(),
    val zoneSnapshot: ZoneSnapshot = ZoneSnapshot(),
    val soundState: SystemSoundState = SystemSoundState(),
    val savedSnapshot: SavedSoundSnapshot? = null,
    val settings: AppSettings = AppSettings(),
    val events: List<ZoneEvent> = emptyList(),
    val readiness: ReadinessFlags = ReadinessFlags(),
    val feedbackBanner: String? = null
)

class SilentZoneViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as SilentZoneApplication).container
    private val readinessFlags = MutableStateFlow(readSystemReadiness(application))
    private val feedbackBanner = MutableStateFlow<String?>(null)

    private val baseStateFlow = combine(
        container.isMonitoringActive,
        container.bleScanner.scannerState,
        container.rssiProcessor.telemetry,
        container.zoneDetectionManager.zoneSnapshot,
        container.soundProfileManager.currentSoundState
    ) { isMonitoring, scanner, telemetry, zone, sound ->
        BaseSnapshot(isMonitoring, scanner, telemetry, zone, sound)
    }

    private val persistenceStateFlow = combine(
        container.settingsManager.settingsFlow,
        container.settingsManager.savedSnapshotFlow,
        container.eventHistoryManager.eventsFlow,
        readinessFlags,
        feedbackBanner
    ) { settings, saved, events, readiness, banner ->
        PersistenceSnapshot(settings, saved, events, readiness, banner)
    }

    val uiState: StateFlow<SilentZoneUiState> = combine(
        baseStateFlow,
        persistenceStateFlow
    ) { base, persisted ->
        SilentZoneUiState(
            isMonitoring = base.isMonitoring,
            scannerState = base.scanner,
            rssiTelemetry = base.telemetry,
            zoneSnapshot = base.zone,
            soundState = base.sound,
            savedSnapshot = persisted.savedSnapshot,
            settings = persisted.settings,
            events = persisted.events,
            readiness = persisted.readiness,
            feedbackBanner = persisted.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SilentZoneUiState()
    )

    fun refreshSystemReadiness() {
        val context = getApplication<Application>()
        container.bleScanner.refreshEnvironmentState()
        container.soundProfileManager.readSystemSoundState()
        readinessFlags.value = readSystemReadiness(context)
    }

    fun startMonitoring() {
        refreshSystemReadiness()
        val scannerState = container.bleScanner.scannerState.value
        if (!scannerState.isBluetoothSupported) {
            feedbackBanner.value = "Bluetooth Low Energy is not supported on this device."
            return
        }
        if (!scannerState.hasScanPermission) {
            feedbackBanner.value = "Grant Bluetooth / Location permissions before starting monitoring."
            return
        }
        if (!scannerState.isBluetoothEnabled) {
            feedbackBanner.value = "Turn ON Bluetooth first. SilentZone will not enable it automatically."
            return
        }
        if (!scannerState.isLocationEnabledIfNeeded) {
            feedbackBanner.value = "Enable Location Services so Android can deliver BLE advertisements."
            return
        }
        MonitoringService.start(getApplication())
        feedbackBanner.value = null
    }

    fun stopMonitoring() {
        MonitoringService.stop(getApplication())
    }

    fun setAutomationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsManager.setAutomationEnabled(enabled)
            container.eventHistoryManager.logEvent(
                type = EventType.AUTOMATION_TOGGLED,
                title = if (enabled) "Automatic silent mode enabled" else "Automatic silent mode disabled",
                details = if (enabled) {
                    "SilentZone will automatically manage sound profiles on confirmed entry/exit."
                } else {
                    "Automatic switching paused. Zone telemetry continues in monitor-only mode."
                }
            )
            feedbackBanner.value = if (enabled) {
                "Automatic silent mode enabled."
            } else {
                "Automatic switching disabled. Manual controls remain active."
            }
        }
    }

    fun applyManualSoundAction(action: ManualSoundAction) {
        viewModelScope.launch {
            when (val result = container.soundProfileManager.applyManualAction(action)) {
                is SoundSwitchResult.Success -> {
                    container.eventHistoryManager.logEvent(
                        type = EventType.MANUAL_OVERRIDE,
                        title = "Manual sound profile change",
                        details = result.message,
                        filteredRssi = container.rssiProcessor.telemetry.value.filteredRssiRounded
                    )
                    feedbackBanner.value = result.message
                }
                is SoundSwitchResult.Failure -> {
                    container.eventHistoryManager.logEvent(
                        type = EventType.SYSTEM_ALERT,
                        title = "Manual sound change failed",
                        details = result.reason
                    )
                    feedbackBanner.value = result.reason
                }
                is SoundSwitchResult.NoOp -> {
                    feedbackBanner.value = result.reason
                }
            }
        }
    }

    fun saveBeaconIdentity(name: String, macFilter: String) {
        viewModelScope.launch {
            container.settingsManager.updateBeaconIdentity(name, macFilter)
            feedbackBanner.value = "Beacon target updated."
        }
    }

    fun saveThresholds(entryDbm: Int, exitDbm: Int) {
        viewModelScope.launch {
            container.settingsManager.updateThresholds(entryDbm, exitDbm)
        }
    }

    fun saveTimers(
        averagingPeriodSec: Int,
        entryConfirmationSec: Int,
        exitConfirmationSec: Int,
        signalLossTimeoutSec: Int
    ) {
        viewModelScope.launch {
            container.settingsManager.updateTimers(
                averagingPeriodSec = averagingPeriodSec,
                entryConfirmationSec = entryConfirmationSec,
                exitConfirmationSec = exitConfirmationSec,
                signalLossTimeoutSec = signalLossTimeoutSec
            )
        }
    }

    fun saveTargetSilentMode(mode: TargetSilentMode) {
        viewModelScope.launch {
            container.settingsManager.updateTargetSilentMode(mode)
        }
    }

    fun saveScanPowerMode(mode: ScanPowerMode) {
        viewModelScope.launch {
            container.settingsManager.updateScanPowerMode(mode)
        }
    }

    fun resetSettingsToDefaults() {
        viewModelScope.launch {
            container.settingsManager.resetToDefaults()
            feedbackBanner.value = "Settings restored to defaults (-65 / -78 dBm, Total Silence DND)."
        }
    }

    fun clearEventHistory() {
        viewModelScope.launch {
            container.eventHistoryManager.clearHistory()
            feedbackBanner.value = "Event history cleared."
        }
    }

    fun dismissFeedbackBanner() {
        feedbackBanner.value = null
    }

    private fun readSystemReadiness(context: Context): ReadinessFlags {
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        return ReadinessFlags(
            hasNotificationPermission = notifOk,
            isBatteryOptimizationIgnored = batteryIgnored
        )
    }

    private data class BaseSnapshot(
        val isMonitoring: Boolean,
        val scanner: BleScannerState,
        val telemetry: RssiTelemetry,
        val zone: ZoneSnapshot,
        val sound: SystemSoundState
    )

    private data class PersistenceSnapshot(
        val settings: AppSettings,
        val savedSnapshot: SavedSoundSnapshot?,
        val events: List<ZoneEvent>,
        val readiness: ReadinessFlags,
        val banner: String?
    )
}
