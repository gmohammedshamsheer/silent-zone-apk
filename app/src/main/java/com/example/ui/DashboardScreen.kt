package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SensorsOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.ManualSoundAction
import com.example.audio.SoundProfileManager
import com.example.domain.RssiSample
import com.example.domain.SignalHealth
import com.example.domain.ZoneState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTransition
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonSilent
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InstrumentSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VioletAccent
import com.example.viewmodel.SilentZoneUiState

@Composable
fun DashboardScreen(
    uiState: SilentZoneUiState,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onToggleAutomation: (Boolean) -> Unit,
    onManualSoundAction: (ManualSoundAction) -> Unit,
    onRequestBlePermissions: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onDismissFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand Header
            DashboardHeader(isMonitoring = uiState.isMonitoring)

            // Transient Feedback Banner
            AnimatedVisibility(visible = uiState.feedbackBanner != null) {
                uiState.feedbackBanner?.let { bannerText ->
                    Surface(
                        color = CyanContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissFeedback,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss message",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Readiness / Permissions / Radio Checks
            ReadinessSection(
                uiState = uiState,
                onRequestBlePermissions = onRequestBlePermissions,
                onRequestEnableBluetooth = onRequestEnableBluetooth,
                onOpenLocationSettings = onOpenLocationSettings,
                onOpenDndSettings = onOpenDndSettings,
                onRequestNotificationPermission = onRequestNotificationPermission
            )

            // B. ROOM STATUS HERO CARD
            RoomStatusHeroCard(uiState = uiState)

            // E. PRIMARY MONITORING & OVERRIDE CONTROLS
            MonitoringControlsCard(
                uiState = uiState,
                onStartMonitoring = onStartMonitoring,
                onStopMonitoring = onStopMonitoring,
                onManualSoundAction = onManualSoundAction
            )

            // A. CONNECTION STATUS CARD
            ConnectionStatusCard(uiState = uiState)

            // C. SIGNAL MONITOR & LIVE WAVEFORM CARD
            SignalMonitorCard(uiState = uiState)

            // D. SOUND PROFILE CARD
            SoundProfileCard(
                uiState = uiState,
                onToggleAutomation = onToggleAutomation,
                onOpenDndSettings = onOpenDndSettings
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DashboardHeader(isMonitoring: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "scan_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "SILENTZONE",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "ESP32 BLE Proximity Telemetry",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Surface(
            color = if (isMonitoring) CyanContainer else ElevatedSlate,
            shape = RoundedCornerShape(50),
            border = BorderStroke(
                1.dp,
                if (isMonitoring) ElectricCyan.copy(alpha = 0.6f) else HairlineBorder
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isMonitoring) ElectricCyan.copy(alpha = pulseAlpha) else TextTertiary
                        )
                )
                Text(
                    text = if (isMonitoring) "LIVE" else "STANDBY",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isMonitoring) ElectricCyan else TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ReadinessSection(
    uiState: SilentZoneUiState,
    onRequestBlePermissions: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val scanner = uiState.scannerState
    val sound = uiState.soundState
    val issues = buildList {
        if (!scanner.hasScanPermission) {
            add(
                ReadinessItem(
                    title = "BLE Permission Required",
                    subtitle = "Grant Nearby Devices / Location permission so SilentZone can scan ESP32 advertisements.",
                    actionLabel = "Grant",
                    icon = Icons.Default.BluetoothSearching,
                    onClick = onRequestBlePermissions
                )
            )
        }
        if (!scanner.isBluetoothEnabled) {
            add(
                ReadinessItem(
                    title = "Bluetooth is Turned OFF",
                    subtitle = "SilentZone respects user control and never forces Bluetooth ON automatically.",
                    actionLabel = "Enable BT",
                    icon = Icons.Default.BluetoothDisabled,
                    onClick = onRequestEnableBluetooth
                )
            )
        }
        if (!scanner.isLocationEnabledIfNeeded) {
            add(
                ReadinessItem(
                    title = "Location Services OFF",
                    subtitle = "Android 11 and older require device Location ON to return BLE scan results.",
                    actionLabel = "Turn On",
                    icon = Icons.Default.LocationOn,
                    onClick = onOpenLocationSettings
                )
            )
        }
        if (!sound.hasDndPolicyAccess) {
            add(
                ReadinessItem(
                    title = "DND Policy Access Missing",
                    subtitle = "Android requires Do Not Disturb access before automatic Total Silence can engage.",
                    actionLabel = "Allow DND",
                    icon = Icons.Default.DoNotDisturbOn,
                    onClick = onOpenDndSettings
                )
            )
        }
        if (!uiState.readiness.hasNotificationPermission) {
            add(
                ReadinessItem(
                    title = "Notification Permission Needed",
                    subtitle = "Allows the persistent foreground monitoring indicator to stay visible.",
                    actionLabel = "Allow",
                    icon = Icons.Default.NotificationsActive,
                    onClick = onRequestNotificationPermission
                )
            )
        }
    }

    if (issues.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            issues.forEach { issue ->
                Surface(
                    color = AmberContainer.copy(alpha = 0.72f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, AmberTransition.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = issue.icon,
                            contentDescription = null,
                            tint = AmberTransition,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = issue.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = issue.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        OutlinedButton(
                            onClick = issue.onClick,
                            border = BorderStroke(1.dp, AmberTransition),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = issue.actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberTransition
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class ReadinessItem(
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
private fun RoomStatusHeroCard(uiState: SilentZoneUiState) {
    val zone = uiState.zoneSnapshot
    val accentColor by animateColorAsState(
        targetValue = when (zone.zoneState) {
            ZoneState.INSIDE -> CrimsonSilent
            ZoneState.ENTERING, ZoneState.EXITING -> AmberTransition
            ZoneState.OUTSIDE -> if (uiState.isMonitoring) EmeraldSignal else ElectricCyan
        },
        animationSpec = tween(260),
        label = "zone_accent"
    )
    val bgTint = when (zone.zoneState) {
        ZoneState.INSIDE -> CrimsonContainer.copy(alpha = 0.45f)
        ZoneState.ENTERING, ZoneState.EXITING -> AmberContainer.copy(alpha = 0.45f)
        ZoneState.OUTSIDE -> if (uiState.isMonitoring) EmeraldContainer.copy(alpha = 0.35f) else InstrumentSurface
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = InstrumentSurface),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_status_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(bgTint, InstrumentSurface),
                        radius = 750f
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ROOM ZONE STATE",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    if (zone.signalHealth == SignalHealth.SIGNAL_LOSS_GRACE &&
                        zone.signalLossRemainingSec != null
                    ) {
                        Surface(
                            color = AmberContainer,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, AmberTransition)
                        ) {
                            Text(
                                text = "SIGNAL GRACE ${zone.signalLossRemainingSec}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberTransition,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = accentColor.copy(alpha = 0.16f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when (zone.zoneState) {
                                    ZoneState.INSIDE -> Icons.Default.DoNotDisturbOn
                                    ZoneState.ENTERING, ZoneState.EXITING -> Icons.Default.Sensors
                                    ZoneState.OUTSIDE -> if (uiState.isMonitoring) {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    } else {
                                        Icons.Default.SensorsOff
                                    }
                                },
                                contentDescription = zone.zoneState.label,
                                tint = accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = zone.zoneState.label,
                            style = MaterialTheme.typography.headlineMedium,
                            color = accentColor
                        )
                        Text(
                            text = zone.statusDetail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (zone.zoneState == ZoneState.ENTERING || zone.zoneState == ZoneState.EXITING) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (zone.zoneState == ZoneState.ENTERING) {
                                    "Entry confirmation timer"
                                } else {
                                    "Exit confirmation timer"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "${zone.confirmationElapsedSec}s / ${zone.confirmationTargetSec}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor
                            )
                        }
                        LinearProgressIndicator(
                            progress = { zone.confirmationProgress },
                            color = accentColor,
                            trackColor = ElevatedSlate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonitoringControlsCard(
    uiState: SilentZoneUiState,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onManualSoundAction: (ManualSoundAction) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = InstrumentSurface),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!uiState.isMonitoring) {
                    Button(
                        onClick = onStartMonitoring,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("start_monitoring_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Start Monitoring",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    Button(
                        onClick = onStopMonitoring,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrimsonSilent,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("stop_monitoring_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Stop Monitoring",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            HorizontalDivider(color = HairlineBorder)

            Text(
                text = "MANUAL SOUND PROFILE OVERRIDE",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ManualProfileChip(
                    label = "Total Silence",
                    icon = Icons.Default.DoNotDisturbOn,
                    accent = CrimsonSilent,
                    testTag = "manual_total_silence_button",
                    onClick = { onManualSoundAction(ManualSoundAction.TOTAL_SILENCE_DND) }
                )
                ManualProfileChip(
                    label = "Vibrate",
                    icon = Icons.Default.Vibration,
                    accent = AmberTransition,
                    testTag = "manual_vibrate_button",
                    onClick = { onManualSoundAction(ManualSoundAction.VIBRATE) }
                )
                ManualProfileChip(
                    label = "Normal",
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    accent = EmeraldSignal,
                    testTag = "manual_normal_button",
                    onClick = { onManualSoundAction(ManualSoundAction.NORMAL) }
                )
                ManualProfileChip(
                    label = "Restore Prev",
                    icon = Icons.Default.Restore,
                    accent = ElectricCyan,
                    testTag = "manual_restore_button",
                    onClick = { onManualSoundAction(ManualSoundAction.RESTORE_PREVIOUS) }
                )
            }
        }
    }
}

@Composable
private fun ManualProfileChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, HairlineBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = ElevatedSlate,
            contentColor = TextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
    }
}

@Composable
private fun ConnectionStatusCard(uiState: SilentZoneUiState) {
    val scanner = uiState.scannerState
    val settings = uiState.settings
    val detected = scanner.beaconDetected && uiState.isMonitoring

    Card(
        colors = CardDefaults.cardColors(containerColor = InstrumentSurface),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bluetooth,
                        contentDescription = null,
                        tint = if (detected) ElectricCyan else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "CONNECTION STATUS",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Surface(
                    color = if (detected) EmeraldContainer else ElevatedSlate,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        1.dp,
                        if (detected) EmeraldSignal else HairlineBorder
                    )
                ) {
                    Text(
                        text = if (detected) "ESP32 DETECTED" else "NOT DETECTED",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (detected) EmeraldSignal else TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            TelemetryKeyValueRow(
                key = "Target Beacon Name",
                value = settings.beaconName.ifBlank { "(Any matching MAC)" }
            )
            TelemetryKeyValueRow(
                key = "Detected Device / MAC",
                value = if (detected) {
                    "${scanner.detectedBeaconName ?: settings.beaconName} • ${scanner.detectedBeaconAddress ?: "--"}"
                } else if (settings.beaconMacFilter.isNotBlank()) {
                    "Filter: ${settings.beaconMacFilter}"
                } else {
                    "Awaiting advertisement…"
                }
            )
            TelemetryKeyValueRow(
                key = "BLE Scanning Status",
                value = when {
                    scanner.scanErrorMessage != null -> "Error: ${scanner.scanErrorMessage}"
                    scanner.isScanning -> "Active (${settings.scanPowerMode.name}) • ${uiState.rssiTelemetry.packetCount} pkts"
                    else -> "Stopped"
                },
                valueColor = when {
                    scanner.scanErrorMessage != null -> CrimsonSilent
                    scanner.isScanning -> ElectricCyan
                    else -> TextSecondary
                }
            )
        }
    }
}

@Composable
private fun SignalMonitorCard(uiState: SilentZoneUiState) {
    val telemetry = uiState.rssiTelemetry
    val settings = uiState.settings

    Card(
        colors = CardDefaults.cardColors(containerColor = InstrumentSurface),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "RSSI SIGNAL MONITOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Text(
                    text = "EMA ${settings.averagingPeriodSec}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }

            // 4-Metric Grid: Live RSSI, Filtered RSSI, Entry Threshold, Exit Threshold
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBox(
                    label = "LIVE RSSI",
                    value = telemetry.liveRssi?.let { "$it dBm" } ?: "-- dBm",
                    accent = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    label = "FILTERED RSSI",
                    value = telemetry.filteredRssiRounded?.let { "$it dBm" } ?: "-- dBm",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBox(
                    label = "ENTRY THRESHOLD",
                    value = ">= ${settings.entryThresholdDbm} dBm",
                    accent = CrimsonSilent,
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    label = "EXIT THRESHOLD",
                    value = "<= ${settings.exitThresholdDbm} dBm",
                    accent = AmberTransition,
                    modifier = Modifier.weight(1f)
                )
            }

            // Live Canvas Telemetry Waveform
            RssiWaveformChart(
                samples = telemetry.samples,
                entryThresholdDbm = settings.entryThresholdDbm,
                exitThresholdDbm = settings.exitThresholdDbm,
                isMonitoring = uiState.isMonitoring
            )
        }
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ElevatedSlate,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MaterialTheme.typography.labelMedium.fontFamily),
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun RssiWaveformChart(
    samples: List<RssiSample>,
    entryThresholdDbm: Int,
    exitThresholdDbm: Int,
    isMonitoring: Boolean
) {
    Surface(
        color = ObsidianBg,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
    ) {
        if (samples.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Sensors,
                        contentDescription = null,
                        tint = TextTertiary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = if (isMonitoring) {
                            "Waiting for SilentZone BLE packets…"
                        } else {
                            "Start monitoring to plot live & filtered RSSI"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary
                    )
                }
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 12.dp)
            ) {
                val minDbm = -100f
                val maxDbm = -35f
                val dbmSpan = maxDbm - minDbm

                fun yForDbm(dbm: Float): Float {
                    val norm = ((dbm - minDbm) / dbmSpan).coerceIn(0f, 1f)
                    return size.height * (1f - norm)
                }

                val entryY = yForDbm(entryThresholdDbm.toFloat())
                val exitY = yForDbm(exitThresholdDbm.toFloat())

                // Hysteresis band shading between entry and exit thresholds
                drawRect(
                    color = AmberTransition.copy(alpha = 0.08f),
                    topLeft = Offset(0f, entryY),
                    size = androidx.compose.ui.geometry.Size(size.width, (exitY - entryY).coerceAtLeast(2f))
                )

                // Entry threshold dashed line
                drawLine(
                    color = CrimsonSilent.copy(alpha = 0.75f),
                    start = Offset(0f, entryY),
                    end = Offset(size.width, entryY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                // Exit threshold dashed line
                drawLine(
                    color = AmberTransition.copy(alpha = 0.75f),
                    start = Offset(0f, exitY),
                    end = Offset(size.width, exitY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                val count = samples.size
                val stepX = if (count > 1) size.width / (count - 1).toFloat() else size.width

                // Raw RSSI subtle trace
                val rawPath = Path()
                val filteredPath = Path()

                samples.forEachIndexed { idx, sample ->
                    val x = if (count == 1) size.width / 2f else idx * stepX
                    val rawY = yForDbm(sample.rawRssi.toFloat())
                    val filtY = yForDbm(sample.filteredRssi.toFloat())

                    if (idx == 0) {
                        rawPath.moveTo(x, rawY)
                        filteredPath.moveTo(x, filtY)
                    } else {
                        rawPath.lineTo(x, rawY)
                        filteredPath.lineTo(x, filtY)
                    }

                    drawCircle(
                        color = TextTertiary.copy(alpha = 0.55f),
                        radius = 3f,
                        center = Offset(x, rawY)
                    )
                }

                if (count > 1) {
                    drawPath(
                        path = rawPath,
                        color = TextTertiary.copy(alpha = 0.4f),
                        style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = filteredPath,
                        color = ElectricCyan,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                } else {
                    val only = samples.first()
                    drawCircle(
                        color = ElectricCyan,
                        radius = 6f,
                        center = Offset(size.width / 2f, yForDbm(only.filteredRssi.toFloat()))
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundProfileCard(
    uiState: SilentZoneUiState,
    onToggleAutomation: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit
) {
    val sound = uiState.soundState
    val saved = uiState.savedSnapshot
    val previousLabel = if (saved != null) {
        val label = SoundProfileManager.formatProfileLabel(saved.ringerMode, saved.interruptionFilter)
        if (saved.isAutoSilencedActive) "$label (Active backup)" else "$label (Last saved)"
    } else {
        "Standby — captured on room entry"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = InstrumentSurface),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = null,
                        tint = VioletAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "SOUND PROFILE AUTOMATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Switch(
                    checked = uiState.settings.automationEnabled,
                    onCheckedChange = onToggleAutomation,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = ElectricCyan,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = ElevatedSlate
                    ),
                    modifier = Modifier.testTag("automation_switch")
                )
            }

            TelemetryKeyValueRow(
                key = "Current Sound Mode",
                value = sound.displayLabel,
                valueColor = ElectricCyan
            )
            TelemetryKeyValueRow(
                key = "Previous Sound Mode",
                value = previousLabel
            )
            TelemetryKeyValueRow(
                key = "Entry Target Profile",
                value = uiState.settings.targetSilentMode.displayName
            )
            TelemetryKeyValueRow(
                key = "Automation Status",
                value = if (uiState.settings.automationEnabled) "ON (Auto-switch active)" else "OFF (Manual only)",
                valueColor = if (uiState.settings.automationEnabled) EmeraldSignal else AmberTransition
            )

            if (!sound.hasDndPolicyAccess) {
                Surface(
                    color = CrimsonContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, CrimsonSilent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = CrimsonSilent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Android blocks DND / Silent ringer changes until Notification Policy Access is granted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onOpenDndSettings,
                            border = BorderStroke(1.dp, CrimsonSilent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Grant", style = MaterialTheme.typography.bodySmall, color = CrimsonSilent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryKeyValueRow(
    key: String,
    value: String,
    valueColor: Color = TextPrimary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.weight(0.46f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.54f)
        )
    }
}
