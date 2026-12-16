package com.example

import com.example.ble.BLEScanner
import com.example.data.AppSettings
import com.example.data.SettingsManager
import com.example.domain.RSSIProcessor
import com.example.domain.SignalHealth
import com.example.domain.ZoneAction
import com.example.domain.ZoneDetectionManager
import com.example.domain.ZoneState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilentZoneLogicTest {

    @Test
    fun `beacon matcher verifies name and optional MAC filter`() {
        assertTrue(
            BLEScanner.matchesConfiguredBeacon(
                advertisedName = "SilentZone",
                deviceAddress = "AA:BB:CC:DD:EE:FF",
                expectedName = "SilentZone",
                expectedMacFilter = ""
            )
        )
        assertTrue(
            BLEScanner.matchesConfiguredBeacon(
                advertisedName = "silentzone",
                deviceAddress = "aa:bb:cc:dd:ee:ff",
                expectedName = "SilentZone",
                expectedMacFilter = "AA:BB:CC:DD:EE:FF"
            )
        )
        assertFalse(
            BLEScanner.matchesConfiguredBeacon(
                advertisedName = "SilentZone",
                deviceAddress = "11:22:33:44:55:66",
                expectedName = "SilentZone",
                expectedMacFilter = "AA:BB:CC:DD:EE:FF"
            )
        )
        assertFalse(
            BLEScanner.matchesConfiguredBeacon(
                advertisedName = "OtherESP32",
                deviceAddress = "AA:BB:CC:DD:EE:FF",
                expectedName = "SilentZone",
                expectedMacFilter = ""
            )
        )
    }

    @Test
    fun `mac validator validates colon-separated MAC or blank`() {
        assertTrue(SettingsManager.isValidMacOrBlank(""))
        assertTrue(SettingsManager.isValidMacOrBlank("AA:BB:CC:DD:EE:FF"))
        assertTrue(SettingsManager.isValidMacOrBlank("aa-bb-cc-dd-ee-ff"))
        assertFalse(SettingsManager.isValidMacOrBlank("AA:BB:CC"))
        assertFalse(SettingsManager.isValidMacOrBlank("GG:HH:II:JJ:KK:LL"))
    }

    @Test
    fun `rssi processor smooths noisy spike with EMA`() {
        val processor = RSSIProcessor()
        processor.processRssi(rawRssi = -82, timestampMs = 1000L, averagingPeriodSec = 5)
        processor.processRssi(rawRssi = -80, timestampMs = 2000L, averagingPeriodSec = 5)
        val afterSpike = processor.processRssi(rawRssi = -55, timestampMs = 3000L, averagingPeriodSec = 5)

        val filtered = afterSpike.filteredRssi ?: 0.0
        // Single strong spike must not jump filtered RSSI past -65 entry threshold immediately
        assertTrue("Expected filtered RSSI < -65 after single spike, got $filtered", filtered < -65.0)
    }

    @Test
    fun `zone manager requires sustained entry duration and uses hysteresis`() {
        val processor = RSSIProcessor()
        val manager = ZoneDetectionManager()
        val settings = AppSettings(
            entryThresholdDbm = -65,
            exitThresholdDbm = -78,
            averagingPeriodSec = 1,
            entryConfirmationSec = 10,
            exitConfirmationSec = 15,
            signalLossTimeoutSec = 20
        )

        var t = 10_000L
        // Initial strong signal starts ENTERING
        val tel1 = processor.processRssi(-58, t, settings.averagingPeriodSec)
        var actions = manager.evaluate(t, tel1, settings, isMonitoring = true)
        assertTrue(actions.isEmpty())
        assertEquals(ZoneState.ENTERING, manager.zoneSnapshot.value.zoneState)

        // At +5s still ENTERING, not yet confirmed
        t += 5_000L
        val tel2 = processor.processRssi(-60, t, settings.averagingPeriodSec)
        actions = manager.evaluate(t, tel2, settings, isMonitoring = true)
        assertTrue(actions.isEmpty())
        assertEquals(ZoneState.ENTERING, manager.zoneSnapshot.value.zoneState)

        // At +10s entry confirms -> INSIDE
        t += 5_000L
        val tel3 = processor.processRssi(-59, t, settings.averagingPeriodSec)
        actions = manager.evaluate(t, tel3, settings, isMonitoring = true)
        assertTrue(actions.any { it is ZoneAction.EntryConfirmed })
        assertEquals(ZoneState.INSIDE, manager.zoneSnapshot.value.zoneState)

        // Hysteresis check: signal at -71 dBm (between -65 and -78) stays INSIDE
        t += 2_000L
        val tel4 = processor.processRssi(-71, t, settings.averagingPeriodSec)
        actions = manager.evaluate(t, tel4, settings, isMonitoring = true)
        assertTrue(actions.isEmpty())
        assertEquals(ZoneState.INSIDE, manager.zoneSnapshot.value.zoneState)

        // Weak signal <= -78 dBm starts EXITING
        t += 2_000L
        processor.processRssi(-85, t, settings.averagingPeriodSec)
        t += 2_000L
        val tel5 = processor.processRssi(-85, t, settings.averagingPeriodSec)
        actions = manager.evaluate(t, tel5, settings, isMonitoring = true)
        assertEquals(ZoneState.EXITING, manager.zoneSnapshot.value.zoneState)

        // Hold <= -78 for 15s -> confirms OUTSIDE
        t += 15_000L
        val tel6 = processor.processRssi(-86, t, settings.averagingPeriodSec)
        actions = manager.evaluate(t, tel6, settings, isMonitoring = true)
        assertTrue(actions.any { it is ZoneAction.ExitConfirmed && !it.causedBySignalLoss })
        assertEquals(ZoneState.OUTSIDE, manager.zoneSnapshot.value.zoneState)
    }

    @Test
    fun `temporary signal loss inside zone does not trigger false exit`() {
        val processor = RSSIProcessor()
        val manager = ZoneDetectionManager()
        val settings = AppSettings(
            entryThresholdDbm = -65,
            exitThresholdDbm = -78,
            averagingPeriodSec = 1,
            entryConfirmationSec = 4,
            exitConfirmationSec = 5,
            signalLossTimeoutSec = 10
        )

        var t = 1_000L
        manager.evaluate(t, processor.processRssi(-55, t, 1), settings, true)
        t += 4_500L
        manager.evaluate(t, processor.processRssi(-55, t, 1), settings, true)
        assertEquals(ZoneState.INSIDE, manager.zoneSnapshot.value.zoneState)

        // Signal disappears for 8s (< 10s signalLossTimeoutSec)
        t += 6_000L
        val lostActions = manager.evaluate(t, processor.telemetry.value, settings, true)
        assertTrue(lostActions.any { it is ZoneAction.SignalLostStarted })
        assertEquals(SignalHealth.SIGNAL_LOSS_GRACE, manager.zoneSnapshot.value.signalHealth)
        assertEquals(ZoneState.INSIDE, manager.zoneSnapshot.value.zoneState)

        // Signal recovers at +8s
        t += 2_000L
        val recActions = manager.evaluate(t, processor.processRssi(-60, t, 1), settings, true)
        assertTrue(recActions.any { it is ZoneAction.SignalRecovered })
        assertEquals(ZoneState.INSIDE, manager.zoneSnapshot.value.zoneState)
        assertEquals(SignalHealth.ACTIVE, manager.zoneSnapshot.value.signalHealth)
    }

    @Test
    fun `prolonged signal loss past timeout evaluates exit policy and exits`() {
        val processor = RSSIProcessor()
        val manager = ZoneDetectionManager()
        val settings = AppSettings(
            entryThresholdDbm = -65,
            exitThresholdDbm = -78,
            averagingPeriodSec = 1,
            entryConfirmationSec = 4,
            exitConfirmationSec = 5,
            signalLossTimeoutSec = 10
        )

        var t = 1_000L
        manager.evaluate(t, processor.processRssi(-55, t, 1), settings, true)
        t += 4_500L
        manager.evaluate(t, processor.processRssi(-55, t, 1), settings, true)
        assertEquals(ZoneState.INSIDE, manager.zoneSnapshot.value.zoneState)

        // Signal lost for > 3.5s -> starts grace window
        t += 5_000L
        manager.evaluate(t, processor.telemetry.value, settings, true)
        assertEquals(SignalHealth.SIGNAL_LOSS_GRACE, manager.zoneSnapshot.value.signalHealth)

        // Advance past 10s signalLossTimeoutSec -> enters EXITING policy check
        t += 10_500L
        val timeoutActions = manager.evaluate(t, processor.telemetry.value, settings, true)
        assertTrue(timeoutActions.any { it is ZoneAction.SignalLossTimedOut })
        assertEquals(ZoneState.EXITING, manager.zoneSnapshot.value.zoneState)

        // Advance past 5s exitConfirmationSec -> confirms exit
        t += 5_500L
        val exitActions = manager.evaluate(t, processor.telemetry.value, settings, true)
        assertTrue(exitActions.any { it is ZoneAction.ExitConfirmed && it.causedBySignalLoss })
        assertEquals(ZoneState.OUTSIDE, manager.zoneSnapshot.value.zoneState)
    }
}
