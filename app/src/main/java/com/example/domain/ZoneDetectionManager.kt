package com.example.domain

import com.example.data.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ZoneState(val label: String) {
    OUTSIDE("OUTSIDE ZONE"),
    ENTERING("ENTERING ZONE"),
    INSIDE("INSIDE ZONE"),
    EXITING("EXITING ZONE")
}

enum class SignalHealth {
    IDLE,
    SEARCHING,
    ACTIVE,
    SIGNAL_LOSS_GRACE,
    LOST_TIMEOUT
}

data class ZoneSnapshot(
    val zoneState: ZoneState = ZoneState.OUTSIDE,
    val signalHealth: SignalHealth = SignalHealth.IDLE,
    val confirmationElapsedSec: Int = 0,
    val confirmationTargetSec: Int = 0,
    val confirmationProgress: Float = 0f,
    val signalLossRemainingSec: Int? = null,
    val observationsInWindow: Int = 0,
    val statusDetail: String = "Monitoring stopped"
)

sealed class ZoneAction {
    data class EntryConfirmed(val filteredRssi: Double) : ZoneAction()
    data class ExitConfirmed(val filteredRssi: Double?, val causedBySignalLoss: Boolean) : ZoneAction()
    data class SignalLostStarted(val timeoutSec: Int) : ZoneAction()
    data class SignalLossTimedOut(val timeoutSec: Int) : ZoneAction()
    data class SignalRecovered(val filteredRssi: Double) : ZoneAction()
}

/**
 * Deterministic hysteresis + dual-timer + signal-loss grace state machine for room entry/exit detection.
 * Never triggers entry or exit from a single RSSI packet.
 */
class ZoneDetectionManager(
    private val stalePacketThresholdMs: Long = 3_500L,
    private val minConsistentObservations: Int = 2
) {
    private val _zoneSnapshot = MutableStateFlow(ZoneSnapshot())
    val zoneSnapshot: StateFlow<ZoneSnapshot> = _zoneSnapshot.asStateFlow()

    private var currentState: ZoneState = ZoneState.OUTSIDE
    private var enteringStartedMs: Long? = null
    private var enteringPacketCount: Int = 0
    private var exitingStartedMs: Long? = null
    private var exitingPacketCount: Int = 0
    private var signalLostStartedMs: Long? = null
    private var signalLossTimeoutTriggered: Boolean = false
    private var lastProcessedPacketMs: Long? = null

    @Synchronized
    fun reset(isMonitoring: Boolean = false, initialZone: ZoneState = ZoneState.OUTSIDE) {
        currentState = initialZone
        enteringStartedMs = null
        enteringPacketCount = 0
        exitingStartedMs = null
        exitingPacketCount = 0
        signalLostStartedMs = null
        signalLossTimeoutTriggered = false
        lastProcessedPacketMs = null
        _zoneSnapshot.value = ZoneSnapshot(
            zoneState = initialZone,
            signalHealth = if (isMonitoring) SignalHealth.SEARCHING else SignalHealth.IDLE,
            statusDetail = if (isMonitoring) "Scanning for SilentZone beacon…" else "Monitoring stopped"
        )
    }

    /**
     * Evaluates the current RSSI telemetry and elapsed timers. Should be called on every new packet
     * and periodically (e.g. every 500ms) while monitoring is active.
     */
    @Synchronized
    fun evaluate(
        nowMs: Long,
        telemetry: RssiTelemetry,
        settings: AppSettings,
        isMonitoring: Boolean
    ): List<ZoneAction> {
        if (!isMonitoring) {
            if (_zoneSnapshot.value.signalHealth != SignalHealth.IDLE) {
                reset(isMonitoring = false, initialZone = currentState)
            }
            return emptyList()
        }

        val actions = mutableListOf<ZoneAction>()
        val lastPacketAt = telemetry.lastPacketAtMs
        val filtered = telemetry.filteredRssi
        val isNewPacket = lastPacketAt != null && lastPacketAt != lastProcessedPacketMs
        if (isNewPacket) {
            lastProcessedPacketMs = lastPacketAt
        }

        val packetAgeMs = if (lastPacketAt != null) (nowMs - lastPacketAt).coerceAtLeast(0L) else Long.MAX_VALUE
        val isSignalFresh = lastPacketAt != null && filtered != null && packetAgeMs <= stalePacketThresholdMs

        if (isSignalFresh && filtered != null) {
            // Handle recovery if we were in signal-loss state
            if (signalLostStartedMs != null) {
                actions.add(ZoneAction.SignalRecovered(filtered))
                signalLostStartedMs = null
                signalLossTimeoutTriggered = false
            }

            when (currentState) {
                ZoneState.OUTSIDE -> {
                    if (filtered >= settings.entryThresholdDbm) {
                        currentState = ZoneState.ENTERING
                        enteringStartedMs = nowMs
                        enteringPacketCount = if (isNewPacket) 1 else 0
                        exitingStartedMs = null
                        exitingPacketCount = 0
                    }
                }

                ZoneState.ENTERING -> {
                    if (filtered >= settings.entryThresholdDbm) {
                        if (isNewPacket) enteringPacketCount++
                        val startMs = enteringStartedMs ?: nowMs.also { enteringStartedMs = it }
                        val elapsedMs = (nowMs - startMs).coerceAtLeast(0L)
                        val requiredMs = settings.entryConfirmationSec * 1000L
                        if (elapsedMs >= requiredMs && enteringPacketCount >= minConsistentObservations) {
                            currentState = ZoneState.INSIDE
                            enteringStartedMs = null
                            enteringPacketCount = 0
                            actions.add(ZoneAction.EntryConfirmed(filtered))
                        }
                    } else {
                        // Signal dropped below entry threshold; reset timer and return to OUTSIDE
                        currentState = ZoneState.OUTSIDE
                        enteringStartedMs = null
                        enteringPacketCount = 0
                    }
                }

                ZoneState.INSIDE -> {
                    if (filtered <= settings.exitThresholdDbm) {
                        currentState = ZoneState.EXITING
                        exitingStartedMs = nowMs
                        exitingPacketCount = if (isNewPacket) 1 else 0
                    }
                }

                ZoneState.EXITING -> {
                    if (filtered <= settings.exitThresholdDbm) {
                        if (isNewPacket) exitingPacketCount++
                        val startMs = exitingStartedMs ?: nowMs.also { exitingStartedMs = it }
                        val elapsedMs = (nowMs - startMs).coerceAtLeast(0L)
                        val requiredMs = settings.exitConfirmationSec * 1000L
                        if (elapsedMs >= requiredMs && exitingPacketCount >= minConsistentObservations) {
                            currentState = ZoneState.OUTSIDE
                            exitingStartedMs = null
                            exitingPacketCount = 0
                            actions.add(ZoneAction.ExitConfirmed(filtered, causedBySignalLoss = false))
                        }
                    } else {
                        // Hysteresis: signal rose back above exit threshold; reset exit timer
                        currentState = ZoneState.INSIDE
                        exitingStartedMs = null
                        exitingPacketCount = 0
                    }
                }
            }

            publishSnapshot(
                nowMs = nowMs,
                settings = settings,
                signalHealth = SignalHealth.ACTIVE,
                statusDetail = when (currentState) {
                    ZoneState.OUTSIDE -> "Beacon outside entry zone (${filtered.toInt()} dBm)"
                    ZoneState.ENTERING -> "Strong signal — confirming room entry…"
                    ZoneState.INSIDE -> "Confirmed inside SilentZone (${filtered.toInt()} dBm)"
                    ZoneState.EXITING -> "Weak signal — confirming room exit…"
                }
            )
        } else {
            // No fresh BLE packet received
            if (lastPacketAt == null) {
                // Beacon never seen in this session
                if (currentState == ZoneState.ENTERING) {
                    currentState = ZoneState.OUTSIDE
                    enteringStartedMs = null
                    enteringPacketCount = 0
                }
                publishSnapshot(
                    nowMs = nowMs,
                    settings = settings,
                    signalHealth = SignalHealth.SEARCHING,
                    statusDetail = "Scanning for ${settings.beaconName.ifBlank { "ESP32" }} beacon…"
                )
            } else {
                // Beacon was previously seen, now advertising has stopped/disappeared
                if (currentState == ZoneState.ENTERING) {
                    // Cancel tentative entry immediately if signal drops out before confirmation
                    currentState = ZoneState.OUTSIDE
                    enteringStartedMs = null
                    enteringPacketCount = 0
                }

                if (currentState == ZoneState.INSIDE || currentState == ZoneState.EXITING) {
                    val lostSince = signalLostStartedMs ?: nowMs.also {
                        signalLostStartedMs = it
                        actions.add(ZoneAction.SignalLostStarted(settings.signalLossTimeoutSec))
                    }
                    val lostElapsedMs = (nowMs - lostSince).coerceAtLeast(0L)
                    val lossTimeoutMs = settings.signalLossTimeoutSec * 1000L

                    if (lostElapsedMs < lossTimeoutMs) {
                        // Within grace period: freeze exit transitions and retry detection
                        if (currentState == ZoneState.EXITING) {
                            // Pause exit confirmation timer while in grace window so brief interference doesn't rush exit
                            exitingStartedMs = nowMs
                        }
                        val remainingSec = (((lossTimeoutMs - lostElapsedMs) + 999L) / 1000L).toInt()
                        publishSnapshot(
                            nowMs = nowMs,
                            settings = settings,
                            signalHealth = SignalHealth.SIGNAL_LOSS_GRACE,
                            signalLossRemainingSec = remainingSec,
                            statusDetail = "Signal lost — retrying detection (${remainingSec}s grace)"
                        )
                    } else {
                        // Signal loss exceeded configured timeout: treat as possible exit & enforce exit policy
                        if (!signalLossTimeoutTriggered) {
                            signalLossTimeoutTriggered = true
                            actions.add(ZoneAction.SignalLossTimedOut(settings.signalLossTimeoutSec))
                        }

                        if (currentState == ZoneState.INSIDE) {
                            currentState = ZoneState.EXITING
                            exitingStartedMs = nowMs
                        }

                        val exitStart = exitingStartedMs ?: nowMs.also { exitingStartedMs = it }
                        val exitElapsedMs = (nowMs - exitStart).coerceAtLeast(0L)
                        val exitRequiredMs = settings.exitConfirmationSec * 1000L

                        if (exitElapsedMs >= exitRequiredMs) {
                            currentState = ZoneState.OUTSIDE
                            exitingStartedMs = null
                            exitingPacketCount = 0
                            signalLostStartedMs = null
                            signalLossTimeoutTriggered = false
                            actions.add(ZoneAction.ExitConfirmed(filtered, causedBySignalLoss = true))
                            publishSnapshot(
                                nowMs = nowMs,
                                settings = settings,
                                signalHealth = SignalHealth.LOST_TIMEOUT,
                                statusDetail = "Signal lost beyond timeout — exited zone"
                            )
                        } else {
                            publishSnapshot(
                                nowMs = nowMs,
                                settings = settings,
                                signalHealth = SignalHealth.LOST_TIMEOUT,
                                statusDetail = "Beacon missing — verifying exit policy…"
                            )
                        }
                    }
                } else {
                    // OUTSIDE and signal lost
                    publishSnapshot(
                        nowMs = nowMs,
                        settings = settings,
                        signalHealth = SignalHealth.SEARCHING,
                        statusDetail = "Beacon not detected — scanning…"
                    )
                }
            }
        }

        return actions
    }

    private fun publishSnapshot(
        nowMs: Long,
        settings: AppSettings,
        signalHealth: SignalHealth,
        signalLossRemainingSec: Int? = null,
        statusDetail: String
    ) {
        val (elapsedSec, targetSec, obsCount) = when (currentState) {
            ZoneState.ENTERING -> {
                val elapsed = enteringStartedMs?.let { ((nowMs - it) / 1000L).toInt() } ?: 0
                Triple(elapsed.coerceAtLeast(0), settings.entryConfirmationSec, enteringPacketCount)
            }
            ZoneState.EXITING -> {
                val elapsed = exitingStartedMs?.let { ((nowMs - it) / 1000L).toInt() } ?: 0
                Triple(elapsed.coerceAtLeast(0), settings.exitConfirmationSec, exitingPacketCount)
            }
            else -> Triple(0, 0, 0)
        }

        val progress = if (targetSec > 0) {
            (elapsedSec.toFloat() / targetSec.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        _zoneSnapshot.value = ZoneSnapshot(
            zoneState = currentState,
            signalHealth = signalHealth,
            confirmationElapsedSec = elapsedSec,
            confirmationTargetSec = targetSec,
            confirmationProgress = progress,
            signalLossRemainingSec = signalLossRemainingSec,
            observationsInWindow = obsCount,
            statusDetail = statusDetail
        )
    }
}
