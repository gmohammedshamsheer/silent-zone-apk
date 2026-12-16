package com.example.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import com.example.data.SavedSoundSnapshot
import com.example.data.SettingsManager
import com.example.data.TargetSilentMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SystemSoundState(
    val ringerMode: Int = AudioManager.RINGER_MODE_NORMAL,
    val interruptionFilter: Int = NotificationManager.INTERRUPTION_FILTER_ALL,
    val hasDndPolicyAccess: Boolean = false,
    val displayLabel: String = "Normal (Ring)"
)

enum class ManualSoundAction {
    TOTAL_SILENCE_DND,
    VIBRATE,
    NORMAL,
    RESTORE_PREVIOUS
}

sealed class SoundSwitchResult {
    data class Success(val message: String, val appliedState: SystemSoundState) : SoundSwitchResult()
    data class Failure(val reason: String, val currentState: SystemSoundState) : SoundSwitchResult()
    data class NoOp(val reason: String) : SoundSwitchResult()
}

class SoundProfileManager(
    private val context: Context,
    private val settingsManager: SettingsManager,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val _currentSoundState = MutableStateFlow(buildSystemSoundState())
    val currentSoundState: StateFlow<SystemSoundState> = _currentSoundState.asStateFlow()

    private val _lastSwitchStatus = MutableStateFlow<String?>(null)
    val lastSwitchStatus: StateFlow<String?> = _lastSwitchStatus.asStateFlow()

    fun hasDndPolicyAccess(): Boolean {
        return notificationManager.isNotificationPolicyAccessGranted
    }

    private fun buildSystemSoundState(): SystemSoundState {
        val ringer = audioManager.ringerMode
        val filter = notificationManager.currentInterruptionFilter
        val policyAccess = notificationManager.isNotificationPolicyAccessGranted
        return SystemSoundState(
            ringerMode = ringer,
            interruptionFilter = filter,
            hasDndPolicyAccess = policyAccess,
            displayLabel = formatProfileLabel(ringer, filter)
        )
    }

    fun readSystemSoundState(): SystemSoundState {
        val state = buildSystemSoundState()
        _currentSoundState.value = state
        return state
    }

    suspend fun activateOnZoneEntry(targetMode: TargetSilentMode): SoundSwitchResult {
        val before = readSystemSoundState()

        val requiresDndPolicy = targetMode != TargetSilentMode.VIBRATE_ONLY ||
            before.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

        if (requiresDndPolicy && !before.hasDndPolicyAccess) {
            val msg = "DND Policy Access denied. Grant access in Settings to allow automatic silent mode."
            _lastSwitchStatus.value = msg
            return SoundSwitchResult.Failure(msg, before)
        }

        // Capture previous profile ONLY if not already captured during this inside-zone session
        settingsManager.savePreEntrySnapshotIfNotActive(
            ringerMode = before.ringerMode,
            interruptionFilter = before.interruptionFilter,
            capturedAtMs = clockMs()
        )

        val applyError = applyTargetModeInternal(targetMode)
        val after = readSystemSoundState()

        if (applyError != null) {
            settingsManager.markAutoSilencedInactive()
            _lastSwitchStatus.value = applyError
            return SoundSwitchResult.Failure(applyError, after)
        }

        val verified = verifyTargetApplied(targetMode, after)
        return if (verified) {
            val msg = "Activated ${targetMode.displayName}"
            _lastSwitchStatus.value = msg
            SoundSwitchResult.Success(msg, after)
        } else {
            settingsManager.markAutoSilencedInactive()
            val msg = "System blocked ${targetMode.shortLabel} change (current: ${after.displayLabel})."
            _lastSwitchStatus.value = msg
            SoundSwitchResult.Failure(msg, after)
        }
    }

    suspend fun restoreOnZoneExit(): SoundSwitchResult {
        val snapshot = settingsManager.getSavedSnapshot()
        if (snapshot == null || !snapshot.isAutoSilencedActive) {
            return SoundSwitchResult.NoOp("No active saved profile to restore.")
        }

        val before = readSystemSoundState()
        val needsDndPolicy = before.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL ||
            snapshot.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL ||
            snapshot.ringerMode == AudioManager.RINGER_MODE_SILENT

        if (needsDndPolicy && !before.hasDndPolicyAccess) {
            val msg = "Cannot restore previous profile: DND Policy Access was revoked."
            _lastSwitchStatus.value = msg
            return SoundSwitchResult.Failure(msg, before)
        }

        val restoreError = applySnapshotInternal(snapshot)
        val after = readSystemSoundState()

        if (restoreError != null) {
            _lastSwitchStatus.value = restoreError
            return SoundSwitchResult.Failure(restoreError, after)
        }

        settingsManager.markAutoSilencedInactive()
        val restoredLabel = formatProfileLabel(snapshot.ringerMode, snapshot.interruptionFilter)
        val msg = "Restored previous profile: $restoredLabel"
        _lastSwitchStatus.value = msg
        return SoundSwitchResult.Success(msg, after)
    }

    suspend fun applyManualAction(action: ManualSoundAction): SoundSwitchResult {
        val before = readSystemSoundState()
        return when (action) {
            ManualSoundAction.RESTORE_PREVIOUS -> {
                val snapshot = settingsManager.getSavedSnapshot()
                if (snapshot == null) {
                    SoundSwitchResult.Failure("No previous sound profile has been saved yet.", before)
                } else {
                    if (!before.hasDndPolicyAccess &&
                        (before.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL ||
                            snapshot.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL)
                    ) {
                        val msg = "DND Policy Access required to restore DND state."
                        _lastSwitchStatus.value = msg
                        return SoundSwitchResult.Failure(msg, before)
                    }
                    val err = applySnapshotInternal(snapshot)
                    val after = readSystemSoundState()
                    if (err != null) {
                        _lastSwitchStatus.value = err
                        SoundSwitchResult.Failure(err, after)
                    } else {
                        settingsManager.markAutoSilencedInactive()
                        val msg = "Manually restored: ${after.displayLabel}"
                        _lastSwitchStatus.value = msg
                        SoundSwitchResult.Success(msg, after)
                    }
                }
            }

            ManualSoundAction.TOTAL_SILENCE_DND -> {
                if (!before.hasDndPolicyAccess) {
                    val msg = "DND Policy Access required for Total Silence DND."
                    _lastSwitchStatus.value = msg
                    return SoundSwitchResult.Failure(msg, before)
                }
                val err = applyTargetModeInternal(TargetSilentMode.TOTAL_SILENCE_DND)
                val after = readSystemSoundState()
                if (err != null || after.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_NONE) {
                    val msg = err ?: "Device rejected Total Silence DND mode."
                    _lastSwitchStatus.value = msg
                    SoundSwitchResult.Failure(msg, after)
                } else {
                    val msg = "Manual override: Total Silence DND active"
                    _lastSwitchStatus.value = msg
                    SoundSwitchResult.Success(msg, after)
                }
            }

            ManualSoundAction.VIBRATE -> {
                if (before.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                    !before.hasDndPolicyAccess
                ) {
                    val msg = "DND Policy Access required to exit current DND filter."
                    _lastSwitchStatus.value = msg
                    return SoundSwitchResult.Failure(msg, before)
                }
                try {
                    if (before.hasDndPolicyAccess &&
                        before.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                    ) {
                        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    }
                    audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                    settingsManager.markAutoSilencedInactive()
                    val after = readSystemSoundState()
                    if (after.ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
                        val msg = "Manual override: Vibrate mode"
                        _lastSwitchStatus.value = msg
                        SoundSwitchResult.Success(msg, after)
                    } else {
                        val msg = "System kept ringer as ${after.displayLabel}"
                        _lastSwitchStatus.value = msg
                        SoundSwitchResult.Failure(msg, after)
                    }
                } catch (se: SecurityException) {
                    val after = readSystemSoundState()
                    val msg = "Permission denied changing to Vibrate: ${se.localizedMessage}"
                    _lastSwitchStatus.value = msg
                    SoundSwitchResult.Failure(msg, after)
                }
            }

            ManualSoundAction.NORMAL -> {
                if (before.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                    !before.hasDndPolicyAccess
                ) {
                    val msg = "DND Policy Access required to exit Do Not Disturb."
                    _lastSwitchStatus.value = msg
                    return SoundSwitchResult.Failure(msg, before)
                }
                try {
                    if (before.hasDndPolicyAccess &&
                        before.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                    ) {
                        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    }
                    audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    settingsManager.markAutoSilencedInactive()
                    val after = readSystemSoundState()
                    if (after.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
                        after.interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
                    ) {
                        val msg = "Manual override: Normal sound mode"
                        _lastSwitchStatus.value = msg
                        SoundSwitchResult.Success(msg, after)
                    } else {
                        val msg = "Could not restore Normal mode (current: ${after.displayLabel})"
                        _lastSwitchStatus.value = msg
                        SoundSwitchResult.Failure(msg, after)
                    }
                } catch (se: SecurityException) {
                    val after = readSystemSoundState()
                    val msg = "Permission denied changing to Normal: ${se.localizedMessage}"
                    _lastSwitchStatus.value = msg
                    SoundSwitchResult.Failure(msg, after)
                }
            }
        }
    }

    private fun applyTargetModeInternal(targetMode: TargetSilentMode): String? {
        return try {
            when (targetMode) {
                TargetSilentMode.TOTAL_SILENCE_DND -> {
                    notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
                }
                TargetSilentMode.PRIORITY_DND -> {
                    notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                }
                TargetSilentMode.ALARMS_ONLY_DND -> {
                    notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                }
                TargetSilentMode.VIBRATE_ONLY -> {
                    if (notificationManager.isNotificationPolicyAccessGranted &&
                        notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                    ) {
                        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    }
                    audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                }
                TargetSilentMode.SILENT_RINGER -> {
                    if (notificationManager.isNotificationPolicyAccessGranted &&
                        notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                    ) {
                        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    }
                    audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                }
            }
            null
        } catch (se: SecurityException) {
            "SecurityException: DND policy permission required (${se.localizedMessage})."
        } catch (e: Exception) {
            "Failed to change sound profile: ${e.localizedMessage ?: "Unknown error"}"
        }
    }

    private fun applySnapshotInternal(snapshot: SavedSoundSnapshot): String? {
        return try {
            if (notificationManager.isNotificationPolicyAccessGranted) {
                notificationManager.setInterruptionFilter(snapshot.interruptionFilter)
            }
            if (snapshot.interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                audioManager.ringerMode = snapshot.ringerMode
            }
            null
        } catch (se: SecurityException) {
            "SecurityException restoring sound profile (${se.localizedMessage})."
        } catch (e: Exception) {
            "Failed to restore previous profile: ${e.localizedMessage ?: "Unknown error"}"
        }
    }

    private fun verifyTargetApplied(targetMode: TargetSilentMode, actual: SystemSoundState): Boolean {
        return when (targetMode) {
            TargetSilentMode.TOTAL_SILENCE_DND ->
                actual.interruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
            TargetSilentMode.PRIORITY_DND ->
                actual.interruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
            TargetSilentMode.ALARMS_ONLY_DND ->
                actual.interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS
            TargetSilentMode.VIBRATE_ONLY ->
                actual.ringerMode == AudioManager.RINGER_MODE_VIBRATE
            TargetSilentMode.SILENT_RINGER ->
                actual.ringerMode == AudioManager.RINGER_MODE_SILENT ||
                    actual.interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        }
    }

    companion object {
        fun formatProfileLabel(ringerMode: Int, interruptionFilter: Int): String {
            return when (interruptionFilter) {
                NotificationManager.INTERRUPTION_FILTER_NONE -> "Total Silence (DND)"
                NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "Priority Only (DND)"
                NotificationManager.INTERRUPTION_FILTER_ALARMS -> "Alarms Only (DND)"
                else -> when (ringerMode) {
                    AudioManager.RINGER_MODE_NORMAL -> "Normal (Ring)"
                    AudioManager.RINGER_MODE_VIBRATE -> "Vibrate Only"
                    AudioManager.RINGER_MODE_SILENT -> "Silent (Muted)"
                    else -> "Unknown"
                }
            }
        }
    }
}
