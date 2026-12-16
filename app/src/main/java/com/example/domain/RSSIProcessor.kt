package com.example.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.exp
import kotlin.math.roundToInt

data class RssiSample(
    val timestampMs: Long,
    val rawRssi: Int,
    val filteredRssi: Double
)

data class RssiTelemetry(
    val liveRssi: Int? = null,
    val filteredRssi: Double? = null,
    val lastPacketAtMs: Long? = null,
    val packetCount: Long = 0L,
    val samples: List<RssiSample> = emptyList()
) {
    val filteredRssiRounded: Int?
        get() = filteredRssi?.roundToInt()
}

/**
 * Applies a time-aware Exponential Moving Average (EMA) filter to incoming BLE RSSI values
 * to attenuate multipath fading and human body shadowing without computing unreliable meter distances.
 */
class RSSIProcessor(
    private val maxHistoryPoints: Int = 120,
    private val maxHistoryAgeMs: Long = 90_000L
) {
    private val _telemetry = MutableStateFlow(RssiTelemetry())
    val telemetry: StateFlow<RssiTelemetry> = _telemetry.asStateFlow()

    @Synchronized
    fun processRssi(
        rawRssi: Int,
        timestampMs: Long,
        averagingPeriodSec: Int
    ): RssiTelemetry {
        val current = _telemetry.value
        val previousFiltered = current.filteredRssi
        val previousTimestamp = current.lastPacketAtMs

        val newFiltered = if (previousFiltered == null || previousTimestamp == null) {
            rawRssi.toDouble()
        } else {
            val dtSec = ((timestampMs - previousTimestamp).coerceAtLeast(50L)) / 1000.0
            val tauSec = averagingPeriodSec.coerceIn(1, 30).toDouble()
            // If signal was absent for longer than 2x averaging window, adapt faster
            val alpha = if (dtSec > tauSec * 2.5) {
                0.75
            } else {
                (1.0 - exp(-dtSec / tauSec)).coerceIn(0.12, 0.90)
            }
            alpha * rawRssi + (1.0 - alpha) * previousFiltered
        }

        val cutoff = timestampMs - maxHistoryAgeMs
        val updatedSamples = (current.samples + RssiSample(timestampMs, rawRssi, newFiltered))
            .filter { it.timestampMs >= cutoff }
            .takeLast(maxHistoryPoints)

        val next = RssiTelemetry(
            liveRssi = rawRssi,
            filteredRssi = newFiltered,
            lastPacketAtMs = timestampMs,
            packetCount = current.packetCount + 1L,
            samples = updatedSamples
        )
        _telemetry.value = next
        return next
    }

    @Synchronized
    fun clearReadings() {
        _telemetry.value = RssiTelemetry()
    }
}
