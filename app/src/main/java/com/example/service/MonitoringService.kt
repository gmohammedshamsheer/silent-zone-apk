package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.SilentZoneApplication
import com.example.audio.SoundSwitchResult
import com.example.data.AppSettings
import com.example.data.EventType
import com.example.domain.SignalHealth
import com.example.domain.ZoneAction
import com.example.domain.ZoneSnapshot
import com.example.domain.ZoneState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MonitoringService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var evaluationJob: Job? = null
    private var packetJob: Job? = null
    private var settingsWatchJob: Job? = null
    private var receiversRegistered = false
    private var currentSettings: AppSettings = AppSettings()

    private val container by lazy { (application as SilentZoneApplication).container }

    private val systemStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    handleBluetoothStateChanged(state)
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION,
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    container.soundProfileManager.readSystemSoundState()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerSystemReceivers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_MONITORING -> {
                stopMonitoringAndShutdown(logUserStop = true)
                return START_NOT_STICKY
            }
            ACTION_START_MONITORING, null -> {
                startMonitoringForeground()
                return START_STICKY
            }
            else -> return START_STICKY
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        unregisterSystemReceivers()
        container.bleScanner.stopScanning()
        container.zoneDetectionManager.reset(isMonitoring = false)
        container.setMonitoringActive(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startMonitoringForeground() {
        val notification = buildNotification("Initializing BLE scanner…")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (se: SecurityException) {
            serviceScope.launch {
                container.eventHistoryManager.logEvent(
                    type = EventType.SYSTEM_ALERT,
                    title = "Foreground BLE permission error",
                    details = se.localizedMessage ?: "Missing Bluetooth scan permission for foreground service."
                )
            }
            container.setMonitoringActive(false)
            stopSelf()
            return
        }

        if (container.isMonitoringActive.value) {
            return
        }

        container.setMonitoringActive(true)
        container.rssiProcessor.clearReadings()
        container.zoneDetectionManager.reset(isMonitoring = true)

        serviceScope.launch {
            currentSettings = container.settingsManager.getCurrentSettings()
            container.soundProfileManager.readSystemSoundState()

            val started = container.bleScanner.startScanning(
                beaconName = currentSettings.beaconName,
                macFilter = currentSettings.beaconMacFilter,
                scanPowerMode = currentSettings.scanPowerMode
            )

            container.eventHistoryManager.logEvent(
                type = if (started) EventType.MONITORING_STARTED else EventType.SYSTEM_ALERT,
                title = if (started) "BLE monitoring started" else "BLE monitoring waiting",
                details = if (started) {
                    val macNote = if (currentSettings.beaconMacFilter.isNotBlank()) {
                        " (MAC: ${currentSettings.beaconMacFilter})"
                    } else ""
                    "Scanning for '${currentSettings.beaconName}'$macNote"
                } else {
                    container.bleScanner.scannerState.value.scanErrorMessage
                        ?: "Bluetooth or permissions unavailable"
                }
            )
            updateNotificationFromState()
        }

        observeSettingsChanges()
        observeBlePackets()
        startEvaluationTicker()
    }

    private fun observeSettingsChanges() {
        settingsWatchJob?.cancel()
        settingsWatchJob = serviceScope.launch {
            container.settingsManager.settingsFlow.collectLatest { updated ->
                val scanConfigChanged = updated.beaconName != currentSettings.beaconName ||
                    updated.beaconMacFilter != currentSettings.beaconMacFilter ||
                    updated.scanPowerMode != currentSettings.scanPowerMode
                currentSettings = updated

                if (scanConfigChanged && container.isMonitoringActive.value) {
                    container.rssiProcessor.clearReadings()
                    container.bleScanner.startScanning(
                        beaconName = updated.beaconName,
                        macFilter = updated.beaconMacFilter,
                        scanPowerMode = updated.scanPowerMode
                    )
                }
            }
        }
    }

    private fun observeBlePackets() {
        packetJob?.cancel()
        packetJob = serviceScope.launch {
            container.bleScanner.beaconPackets.collect { packet ->
                val telemetry = container.rssiProcessor.processRssi(
                    rawRssi = packet.rssi,
                    timestampMs = packet.timestampMs,
                    averagingPeriodSec = currentSettings.averagingPeriodSec
                )
                val actions = container.zoneDetectionManager.evaluate(
                    nowMs = packet.timestampMs,
                    telemetry = telemetry,
                    settings = currentSettings,
                    isMonitoring = container.isMonitoringActive.value
                )
                handleZoneActions(actions)
            }
        }
    }

    private fun startEvaluationTicker() {
        evaluationJob?.cancel()
        evaluationJob = serviceScope.launch {
            while (isActive && container.isMonitoringActive.value) {
                delay(500L)
                val nowMs = System.currentTimeMillis()
                val telemetry = container.rssiProcessor.telemetry.value
                val actions = container.zoneDetectionManager.evaluate(
                    nowMs = nowMs,
                    telemetry = telemetry,
                    settings = currentSettings,
                    isMonitoring = true
                )
                if (container.zoneDetectionManager.zoneSnapshot.value.signalHealth == SignalHealth.SIGNAL_LOSS_GRACE ||
                    container.zoneDetectionManager.zoneSnapshot.value.signalHealth == SignalHealth.LOST_TIMEOUT
                ) {
                    container.bleScanner.markBeaconLost()
                }
                handleZoneActions(actions)
                updateNotificationFromState()
            }
        }
    }

    private suspend fun handleZoneActions(actions: List<ZoneAction>) {
        if (actions.isEmpty()) return

        for (action in actions) {
            when (action) {
                is ZoneAction.EntryConfirmed -> {
                    val rssiRounded = action.filteredRssi.toInt()
                    container.eventHistoryManager.logEvent(
                        type = EventType.ENTRY_CONFIRMED,
                        title = "Confirmed INSIDE ZONE",
                        details = "Filtered RSSI $rssiRounded dBm stayed >= ${currentSettings.entryThresholdDbm} dBm for ${currentSettings.entryConfirmationSec}s.",
                        filteredRssi = rssiRounded
                    )
                    if (currentSettings.automationEnabled) {
                        when (val result = container.soundProfileManager.activateOnZoneEntry(currentSettings.targetSilentMode)) {
                            is SoundSwitchResult.Success -> {
                                container.eventHistoryManager.logEvent(
                                    type = EventType.SILENT_ACTIVATED,
                                    title = "Automatic silent mode active",
                                    details = result.message,
                                    filteredRssi = rssiRounded
                                )
                            }
                            is SoundSwitchResult.Failure -> {
                                container.eventHistoryManager.logEvent(
                                    type = EventType.SYSTEM_ALERT,
                                    title = "Silent mode switch failed",
                                    details = result.reason,
                                    filteredRssi = rssiRounded
                                )
                            }
                            is SoundSwitchResult.NoOp -> Unit
                        }
                    } else {
                        container.eventHistoryManager.logEvent(
                            type = EventType.AUTOMATION_TOGGLED,
                            title = "Auto-silent skipped (Automation OFF)",
                            details = "Entered zone, but automatic sound switching is currently disabled.",
                            filteredRssi = rssiRounded
                        )
                    }
                }

                is ZoneAction.ExitConfirmed -> {
                    val rssiRounded = action.filteredRssi?.toInt()
                    val reason = if (action.causedBySignalLoss) {
                        "Beacon remained undetected past signal-loss timeout and exit policy."
                    } else {
                        "Filtered RSSI ${rssiRounded ?: "--"} dBm stayed <= ${currentSettings.exitThresholdDbm} dBm for ${currentSettings.exitConfirmationSec}s."
                    }
                    container.eventHistoryManager.logEvent(
                        type = EventType.EXIT_CONFIRMED,
                        title = "Confirmed OUTSIDE ZONE",
                        details = reason,
                        filteredRssi = rssiRounded
                    )
                    if (currentSettings.automationEnabled) {
                        when (val result = container.soundProfileManager.restoreOnZoneExit()) {
                            is SoundSwitchResult.Success -> {
                                container.eventHistoryManager.logEvent(
                                    type = EventType.PROFILE_RESTORED,
                                    title = "Previous sound profile restored",
                                    details = result.message,
                                    filteredRssi = rssiRounded
                                )
                            }
                            is SoundSwitchResult.Failure -> {
                                container.eventHistoryManager.logEvent(
                                    type = EventType.SYSTEM_ALERT,
                                    title = "Profile restore failed",
                                    details = result.reason,
                                    filteredRssi = rssiRounded
                                )
                            }
                            is SoundSwitchResult.NoOp -> Unit
                        }
                    }
                }

                is ZoneAction.SignalLostStarted -> {
                    container.eventHistoryManager.logEvent(
                        type = EventType.SIGNAL_LOST,
                        title = "BLE signal lost",
                        details = "Beacon packets paused. Starting ${action.timeoutSec}s grace window before exit check."
                    )
                }

                is ZoneAction.SignalLossTimedOut -> {
                    container.eventHistoryManager.logEvent(
                        type = EventType.SIGNAL_TIMEOUT,
                        title = "Signal-loss timeout reached",
                        details = "Beacon missing for ${action.timeoutSec}s. Evaluating exit policy."
                    )
                }

                is ZoneAction.SignalRecovered -> {
                    container.eventHistoryManager.logEvent(
                        type = EventType.SIGNAL_RECOVERED,
                        title = "BLE signal recovered",
                        details = "ESP32 beacon detected again (${action.filteredRssi.toInt()} dBm). Exit cancelled.",
                        filteredRssi = action.filteredRssi.toInt()
                    )
                }
            }
        }
        updateNotificationFromState()
    }

    private fun handleBluetoothStateChanged(state: Int) {
        container.bleScanner.refreshEnvironmentState()
        when (state) {
            BluetoothAdapter.STATE_OFF, BluetoothAdapter.STATE_TURNING_OFF -> {
                container.bleScanner.stopScanning()
                serviceScope.launch {
                    container.eventHistoryManager.logEvent(
                        type = EventType.SYSTEM_ALERT,
                        title = "Bluetooth turned OFF",
                        details = "BLE scanning paused. Enable Bluetooth to resume SilentZone detection."
                    )
                    updateNotificationText("Bluetooth OFF — Enable Bluetooth to resume")
                }
            }
            BluetoothAdapter.STATE_ON -> {
                if (container.isMonitoringActive.value) {
                    serviceScope.launch {
                        val settings = container.settingsManager.getCurrentSettings()
                        val restarted = container.bleScanner.startScanning(
                            beaconName = settings.beaconName,
                            macFilter = settings.beaconMacFilter,
                            scanPowerMode = settings.scanPowerMode
                        )
                        container.eventHistoryManager.logEvent(
                            type = if (restarted) EventType.SIGNAL_RECOVERED else EventType.SYSTEM_ALERT,
                            title = if (restarted) "Bluetooth restored — scanning resumed" else "Bluetooth ON — scan failed",
                            details = if (restarted) {
                                "Automatically resumed BLE scan for '${settings.beaconName}'."
                            } else {
                                container.bleScanner.scannerState.value.scanErrorMessage ?: "Unable to resume scan."
                            }
                        )
                        updateNotificationFromState()
                    }
                }
            }
        }
    }

    private fun stopMonitoringAndShutdown(logUserStop: Boolean) {
        evaluationJob?.cancel()
        packetJob?.cancel()
        settingsWatchJob?.cancel()
        container.bleScanner.stopScanning()
        container.zoneDetectionManager.reset(isMonitoring = false)
        container.setMonitoringActive(false)
        if (logUserStop) {
            serviceScope.launch {
                container.eventHistoryManager.logEvent(
                    type = EventType.MONITORING_STOPPED,
                    title = "BLE monitoring stopped",
                    details = "Foreground monitoring service stopped by user."
                )
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNotificationFromState() {
        val zone = container.zoneDetectionManager.zoneSnapshot.value
        val rssi = container.rssiProcessor.telemetry.value.filteredRssiRounded
        val sound = container.soundProfileManager.currentSoundState.value.displayLabel
        val scanState = container.bleScanner.scannerState.value

        val contentText = when {
            !scanState.isBluetoothEnabled -> "Bluetooth OFF — Waiting for Bluetooth"
            scanState.scanErrorMessage != null -> scanState.scanErrorMessage
            zone.zoneState == ZoneState.INSIDE && zone.signalHealth == SignalHealth.SIGNAL_LOSS_GRACE ->
                "Signal lost (${zone.signalLossRemainingSec ?: 0}s grace) • $sound"
            zone.zoneState == ZoneState.INSIDE ->
                "INSIDE ZONE (${rssi ?: "--"} dBm) • $sound"
            zone.zoneState == ZoneState.ENTERING ->
                "ENTERING (${zone.confirmationElapsedSec}/${zone.confirmationTargetSec}s) • ${rssi ?: "--"} dBm"
            zone.zoneState == ZoneState.EXITING ->
                "EXITING (${zone.confirmationElapsedSec}/${zone.confirmationTargetSec}s) • ${rssi ?: "--"} dBm"
            scanState.beaconDetected ->
                "OUTSIDE (${rssi ?: "--"} dBm) • $sound"
            else ->
                "Scanning for '${currentSettings.beaconName}'…"
        }
        updateNotificationText(contentText)
    }

    private fun updateNotificationText(contentText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MonitoringService::class.java).apply {
            action = ACTION_STOP_MONITORING
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_title_active))
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                0,
                getString(R.string.notification_action_stop),
                stopPendingIntent
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun registerSystemReceivers() {
        if (receiversRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            systemStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiversRegistered = true
    }

    private fun unregisterSystemReceivers() {
        if (!receiversRegistered) return
        try {
            unregisterReceiver(systemStateReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered
        }
        receiversRegistered = false
    }

    companion object {
        private const val CHANNEL_ID = "silentzone_monitoring_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_START_MONITORING = "com.example.action.START_MONITORING"
        const val ACTION_STOP_MONITORING = "com.example.action.STOP_MONITORING"

        fun start(context: Context) {
            val intent = Intent(context, MonitoringService::class.java).apply {
                action = ACTION_START_MONITORING
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, MonitoringService::class.java).apply {
                action = ACTION_STOP_MONITORING
            }
            context.startService(intent)
        }
    }
}
