package com.example

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.audio.SoundProfileManager
import com.example.audio.SoundSwitchResult
import com.example.data.SettingsManager
import com.example.data.TargetSilentMode
import com.example.ui.DashboardScreen
import com.example.ui.theme.SilentZoneTheme
import com.example.viewmodel.SilentZoneUiState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches SilentZone`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("SilentZone", context.getString(R.string.app_name))
    }

    @Test
    fun `sound manager captures previous profile once and restores on exit`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)

        val settingsManager = SettingsManager(context)
        val soundManager = SoundProfileManager(context, settingsManager)

        val entryResult = soundManager.activateOnZoneEntry(TargetSilentMode.TOTAL_SILENCE_DND)
        assertTrue(entryResult is SoundSwitchResult.Success)
        assertEquals(
            NotificationManager.INTERRUPTION_FILTER_NONE,
            notificationManager.currentInterruptionFilter
        )

        // Repeated entry attempt must not overwrite saved NORMAL profile
        val repeatedResult = soundManager.activateOnZoneEntry(TargetSilentMode.TOTAL_SILENCE_DND)
        assertTrue(repeatedResult is SoundSwitchResult.Success)

        val exitResult = soundManager.restoreOnZoneExit()
        assertTrue(exitResult is SoundSwitchResult.Success)
        assertEquals(
            NotificationManager.INTERRUPTION_FILTER_ALL,
            notificationManager.currentInterruptionFilter
        )
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)
    }

    @Test
    fun `dashboard renders telemetry cards and controls`() {
        composeRule.setContent {
            SilentZoneTheme {
                DashboardScreen(
                    uiState = SilentZoneUiState(),
                    onStartMonitoring = {},
                    onStopMonitoring = {},
                    onToggleAutomation = {},
                    onManualSoundAction = {},
                    onRequestBlePermissions = {},
                    onRequestEnableBluetooth = {},
                    onOpenLocationSettings = {},
                    onOpenDndSettings = {},
                    onRequestNotificationPermission = {},
                    onDismissFeedback = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SILENTZONE").assertIsDisplayed()
        composeRule.onNodeWithTag("room_status_card").assertIsDisplayed()
        composeRule.onNodeWithTag("start_monitoring_button").assertIsDisplayed()
    }
}
