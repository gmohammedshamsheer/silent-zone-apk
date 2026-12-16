package com.example.data

import android.content.Context
import android.media.AudioManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.silentZoneDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "silentzone_preferences"
)

enum class TargetSilentMode(val displayName: String, val shortLabel: String, val description: String) {
    TOTAL_SILENCE_DND(
        displayName = "Total Silence Do Not Disturb",
        shortLabel = "Total Silence",
        description = "Blocks all calls, notifications, media, and alarms (INTERRUPTION_FILTER_NONE)."
    ),
    PRIORITY_DND(
        displayName = "Priority Only Do Not Disturb",
        shortLabel = "Priority DND",
        description = "Allows starred contacts and alarms while muting general alerts."
    ),
    ALARMS_ONLY_DND(
        displayName = "Alarms Only Do Not Disturb",
        shortLabel = "Alarms Only",
        description = "Mutes calls and notifications while keeping system alarms audible."
    ),
    VIBRATE_ONLY(
        displayName = "Vibrate Only Mode",
        shortLabel = "Vibrate",
        description = "Sets ringer mode to vibrate without enabling Do Not Disturb."
    ),
    SILENT_RINGER(
        displayName = "Silent Ringer Mode",
        shortLabel = "Silent Ringer",
        description = "Mutes ringer and notifications using AudioManager silent mode."
    )
}

enum class ScanPowerMode(val displayName: String, val description: String) {
    LOW_LATENCY(
        displayName = "Low Latency (Fastest)",
        description = "Best for live testing and quick entry/exit response; higher battery use."
    ),
    BALANCED(
        displayName = "Balanced",
        description = "Moderate scan duty cycle recommended for daily classroom use."
    ),
    LOW_POWER(
        displayName = "Low Power",
        description = "Lowest battery impact; slower RSSI refresh intervals."
    )
}

data class AppSettings(
    val beaconName: String = "SilentZone",
    val beaconMacFilter: String = "",
    val entryThresholdDbm: Int = -65,
    val exitThresholdDbm: Int = -78,
    val averagingPeriodSec: Int = 5,
    val entryConfirmationSec: Int = 10,
    val exitConfirmationSec: Int = 15,
    val signalLossTimeoutSec: Int = 20,
    val targetSilentMode: TargetSilentMode = TargetSilentMode.TOTAL_SILENCE_DND,
    val automationEnabled: Boolean = true,
    val scanPowerMode: ScanPowerMode = ScanPowerMode.LOW_LATENCY
)

data class SavedSoundSnapshot(
    val ringerMode: Int,
    val interruptionFilter: Int,
    val capturedAtMs: Long,
    val isAutoSilencedActive: Boolean
)

class SettingsManager(private val context: Context) {

    private object Keys {
        val BEACON_NAME = stringPreferencesKey("beacon_name")
        val BEACON_MAC_FILTER = stringPreferencesKey("beacon_mac_filter")
        val ENTRY_THRESHOLD_DBM = intPreferencesKey("entry_threshold_dbm")
        val EXIT_THRESHOLD_DBM = intPreferencesKey("exit_threshold_dbm")
        val AVERAGING_PERIOD_SEC = intPreferencesKey("averaging_period_sec")
        val ENTRY_CONFIRM_SEC = intPreferencesKey("entry_confirm_sec")
        val EXIT_CONFIRM_SEC = intPreferencesKey("exit_confirm_sec")
        val SIGNAL_LOSS_TIMEOUT_SEC = intPreferencesKey("signal_loss_timeout_sec")
        val TARGET_SILENT_MODE = stringPreferencesKey("target_silent_mode")
        val AUTOMATION_ENABLED = booleanPreferencesKey("automation_enabled")
        val SCAN_POWER_MODE = stringPreferencesKey("scan_power_mode")

        val SAVED_RINGER_MODE = intPreferencesKey("saved_ringer_mode")
        val SAVED_INTERRUPTION_FILTER = intPreferencesKey("saved_interruption_filter")
        val SAVED_CAPTURED_AT_MS = longPreferencesKey("saved_captured_at_ms")
        val AUTO_SILENCED_ACTIVE = booleanPreferencesKey("auto_silenced_active")
        val HAS_SAVED_SNAPSHOT = booleanPreferencesKey("has_saved_snapshot")
    }

    val settingsFlow: Flow<AppSettings> = context.silentZoneDataStore.data.map { prefs ->
        val entryDbm = prefs[Keys.ENTRY_THRESHOLD_DBM] ?: -65
        val rawExitDbm = prefs[Keys.EXIT_THRESHOLD_DBM] ?: -78
        val exitDbm = if (rawExitDbm >= entryDbm) entryDbm - 5 else rawExitDbm

        AppSettings(
            beaconName = prefs[Keys.BEACON_NAME] ?: "SilentZone",
            beaconMacFilter = prefs[Keys.BEACON_MAC_FILTER] ?: "",
            entryThresholdDbm = entryDbm,
            exitThresholdDbm = exitDbm,
            averagingPeriodSec = (prefs[Keys.AVERAGING_PERIOD_SEC] ?: 5).coerceIn(1, 30),
            entryConfirmationSec = (prefs[Keys.ENTRY_CONFIRM_SEC] ?: 10).coerceIn(2, 120),
            exitConfirmationSec = (prefs[Keys.EXIT_CONFIRM_SEC] ?: 15).coerceIn(2, 180),
            signalLossTimeoutSec = (prefs[Keys.SIGNAL_LOSS_TIMEOUT_SEC] ?: 20).coerceIn(5, 180),
            targetSilentMode = prefs[Keys.TARGET_SILENT_MODE]?.let { stored ->
                TargetSilentMode.entries.firstOrNull { it.name == stored }
            } ?: TargetSilentMode.TOTAL_SILENCE_DND,
            automationEnabled = prefs[Keys.AUTOMATION_ENABLED] ?: true,
            scanPowerMode = prefs[Keys.SCAN_POWER_MODE]?.let { stored ->
                ScanPowerMode.entries.firstOrNull { it.name == stored }
            } ?: ScanPowerMode.LOW_LATENCY
        )
    }

    val savedSnapshotFlow: Flow<SavedSoundSnapshot?> = context.silentZoneDataStore.data.map { prefs ->
        val hasSnapshot = prefs[Keys.HAS_SAVED_SNAPSHOT] ?: false
        if (!hasSnapshot) {
            null
        } else {
            SavedSoundSnapshot(
                ringerMode = prefs[Keys.SAVED_RINGER_MODE] ?: AudioManager.RINGER_MODE_NORMAL,
                interruptionFilter = prefs[Keys.SAVED_INTERRUPTION_FILTER] ?: 1,
                capturedAtMs = prefs[Keys.SAVED_CAPTURED_AT_MS] ?: 0L,
                isAutoSilencedActive = prefs[Keys.AUTO_SILENCED_ACTIVE] ?: false
            )
        }
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun getSavedSnapshot(): SavedSoundSnapshot? = savedSnapshotFlow.first()

    suspend fun updateBeaconIdentity(name: String, macFilter: String) {
        val cleanName = name.trim()
        val cleanMac = normalizeMac(macFilter)
        context.silentZoneDataStore.edit { prefs ->
            prefs[Keys.BEACON_NAME] = cleanName
            prefs[Keys.BEACON_MAC_FILTER] = cleanMac
        }
    }

    suspend fun updateThresholds(entryDbm: Int, exitDbm: Int) {
        val clampedEntry = entryDbm.coerceIn(-95, -30)
        val clampedExit = exitDbm.coerceIn(-105, clampedEntry - 3)
        context.silentZoneDataStore.edit { prefs ->
            prefs[Keys.ENTRY_THRESHOLD_DBM] = clampedEntry
            prefs[Keys.EXIT_THRESHOLD_DBM] = clampedExit
        }
    }

    suspend fun updateTimers(
        averagingPeriodSec: Int,
        entryConfirmationSec: Int,
        exitConfirmationSec: Int,
        signalLossTimeoutSec: Int
    ) {
        context.silentZoneDataStore.edit { prefs ->
            prefs[Keys.AVERAGING_PERIOD_SEC] = averagingPeriodSec.coerceIn(1, 30)
            prefs[Keys.ENTRY_CONFIRM_SEC] = entryConfirmationSec.coerceIn(2, 120)
            prefs[Keys.EXIT_CONFIRM_SEC] = exitConfirmationSec.coerceIn(2, 180)
            prefs[Keys.SIGNAL_LOSS_TIMEOUT_SEC] = signalLossTimeoutSec.coerceIn(5, 180)
        }
    }

    suspend fun updateTargetSilentMode(mode: TargetSilentMode) {
        context.silentZoneDataStore.edit { prefs ->
            prefs[Keys.TARGET_SILENT_MODE] = mode.name
        }
    }

    suspend fun setAutomationEnabled(enabled: Boolean) {
        context.silentZoneDataStore.edit { prefs ->
            prefs[Keys.AUTOMATION_ENABLED] = enabled
        }
    }

    suspend fun updateScanPowerMode(mode: ScanPowerMode) {
        context.silentZoneDataStore.edit { prefs ->
            prefs[Keys.SCAN_POWER_MODE] = mode.name
        }
    }

    suspend fun resetToDefaults() {
        val defaults = AppSettings()
        context.silentZoneDataStore.edit { prefs ->
            prefs[Keys.BEACON_NAME] = defaults.beaconName
            prefs[Keys.BEACON_MAC_FILTER] = defaults.beaconMacFilter
            prefs[Keys.ENTRY_THRESHOLD_DBM] = defaults.entryThresholdDbm
            prefs[Keys.EXIT_THRESHOLD_DBM] = defaults.exitThresholdDbm
            prefs[Keys.AVERAGING_PERIOD_SEC] = defaults.averagingPeriodSec
            prefs[Keys.ENTRY_CONFIRM_SEC] = defaults.entryConfirmationSec
            prefs[Keys.EXIT_CONFIRM_SEC] = defaults.exitConfirmationSec
            prefs[Keys.SIGNAL_LOSS_TIMEOUT_SEC] = defaults.signalLossTimeoutSec
            prefs[Keys.TARGET_SILENT_MODE] = defaults.targetSilentMode.name
            prefs[Keys.AUTOMATION_ENABLED] = defaults.automationEnabled
            prefs[Keys.SCAN_POWER_MODE] = defaults.scanPowerMode.name
        }
    }

    /**
     * Atomically captures the pre-entry sound profile ONLY when auto-silencing is not already active.
     * Prevents repeated BLE scans or restarts from overwriting the user's original sound profile.
     */
    suspend fun savePreEntrySnapshotIfNotActive(
        ringerMode: Int,
        interruptionFilter: Int,
        capturedAtMs: Long
    ): Boolean {
        var didSave = false
        context.silentZoneDataStore.edit { prefs ->
            val alreadyActive = prefs[Keys.AUTO_SILENCED_ACTIVE] ?: false
            if (!alreadyActive) {
                prefs[Keys.SAVED_RINGER_MODE] = ringerMode
                prefs[Keys.SAVED_INTERRUPTION_FILTER] = interruptionFilter
                prefs[Keys.SAVED_CAPTURED_AT_MS] = capturedAtMs
                prefs[Keys.AUTO_SILENCED_ACTIVE] = true
                prefs[Keys.HAS_SAVED_SNAPSHOT] = true
                didSave = true
            }
        }
        return didSave
    }

    suspend fun markAutoSilencedInactive() {
        context.silentZoneDataStore.edit { prefs ->
            prefs[Keys.AUTO_SILENCED_ACTIVE] = false
        }
    }

    companion object {
        private val MAC_REGEX = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")

        fun normalizeMac(raw: String): String {
            return raw.trim().uppercase().replace("-", ":")
        }

        fun isValidMacOrBlank(raw: String): Boolean {
            val normalized = normalizeMac(raw)
            return normalized.isEmpty() || MAC_REGEX.matches(normalized)
        }
    }
}
