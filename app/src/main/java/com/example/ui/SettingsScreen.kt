package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ScanPowerMode
import com.example.data.SettingsManager
import com.example.data.TargetSilentMode
import com.example.ui.theme.AmberTransition
import com.example.ui.theme.CrimsonSilent
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InstrumentSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.viewmodel.SilentZoneUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: SilentZoneUiState,
    onSaveBeaconIdentity: (name: String, macFilter: String) -> Unit,
    onSaveThresholds: (entryDbm: Int, exitDbm: Int) -> Unit,
    onSaveTimers: (avgSec: Int, entrySec: Int, exitSec: Int, lossSec: Int) -> Unit,
    onSaveTargetSilentMode: (TargetSilentMode) -> Unit,
    onToggleAutomation: (Boolean) -> Unit,
    onSaveScanPowerMode: (ScanPowerMode) -> Unit,
    onResetDefaults: () -> Unit,
    onRequestIgnoreBatteryOptimization: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onNavigateBackToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBackToDashboard)

    val settings = uiState.settings
    var beaconNameDraft by remember { mutableStateOf(settings.beaconName) }
    var macFilterDraft by remember { mutableStateOf(settings.beaconMacFilter) }

    LaunchedEffect(settings.beaconName, settings.beaconMacFilter) {
        beaconNameDraft = settings.beaconName
        macFilterDraft = settings.beaconMacFilter
    }

    val isMacValid = SettingsManager.isValidMacOrBlank(macFilterDraft)
    val isBeaconTargetValid = isMacValid && (beaconNameDraft.isNotBlank() || macFilterDraft.isNotBlank())

    var showVivoGuide by remember { mutableStateOf(true) }
    var showTestProtocol by remember { mutableStateOf(false) }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CONFIGURATION",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Beacon filter, hysteresis thresholds & Vivo V20 tuning",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                OutlinedButton(
                    onClick = onResetDefaults,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }

            // 1. BLE Beacon Name & Optional MAC Filter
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BluetoothSearching,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ESP32 BEACON IDENTITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    OutlinedTextField(
                        value = beaconNameDraft,
                        onValueChange = { beaconNameDraft = it },
                        label = { Text("BLE Beacon Name") },
                        placeholder = { Text("SilentZone") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = ElectricCyan,
                            unfocusedLabelColor = TextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("beacon_name_input")
                    )

                    OutlinedTextField(
                        value = macFilterDraft,
                        onValueChange = { macFilterDraft = it.uppercase() },
                        label = { Text("Optional ESP32 MAC Filter") },
                        placeholder = { Text("AA:BB:CC:DD:EE:FF (leave blank for any)") },
                        singleLine = true,
                        isError = !isMacValid,
                        supportingText = {
                            Text(
                                text = if (!isMacValid) {
                                    "Enter a valid MAC (AA:BB:CC:DD:EE:FF) or leave blank."
                                } else {
                                    "Optional: locks scanning to a specific ESP32 hardware MAC address."
                                },
                                color = if (!isMacValid) CrimsonSilent else TextTertiary
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = ElectricCyan,
                            unfocusedLabelColor = TextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("beacon_mac_input")
                    )

                    Button(
                        onClick = { onSaveBeaconIdentity(beaconNameDraft, macFilterDraft) },
                        enabled = isBeaconTargetValid,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("save_beacon_button")
                    ) {
                        Text("Apply Beacon Target", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // 2. RSSI Thresholds & Timing Parameters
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "RSSI HYSTERESIS & TIMERS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    ThresholdSliderRow(
                        label = "Entry Threshold",
                        valueText = "${settings.entryThresholdDbm} dBm",
                        value = settings.entryThresholdDbm.toFloat(),
                        range = -90f..-40f,
                        steps = 49,
                        accent = CrimsonSilent,
                        onValueChange = { newEntry ->
                            val entryInt = newEntry.roundToInt()
                            val exitInt = settings.exitThresholdDbm.coerceAtMost(entryInt - 3)
                            onSaveThresholds(entryInt, exitInt)
                        }
                    )

                    ThresholdSliderRow(
                        label = "Exit Threshold",
                        valueText = "${settings.exitThresholdDbm} dBm",
                        value = settings.exitThresholdDbm.toFloat(),
                        range = -100f..(settings.entryThresholdDbm - 3).toFloat(),
                        steps = ((settings.entryThresholdDbm - 3) - (-100) - 1).coerceAtLeast(1),
                        accent = AmberTransition,
                        onValueChange = { newExit ->
                            onSaveThresholds(settings.entryThresholdDbm, newExit.roundToInt())
                        }
                    )

                    HorizontalDivider(color = HairlineBorder)

                    ThresholdSliderRow(
                        label = "Signal Averaging Period (EMA)",
                        valueText = "${settings.averagingPeriodSec} sec",
                        value = settings.averagingPeriodSec.toFloat(),
                        range = 1f..20f,
                        steps = 18,
                        accent = ElectricCyan,
                        onValueChange = {
                            onSaveTimers(
                                it.roundToInt(),
                                settings.entryConfirmationSec,
                                settings.exitConfirmationSec,
                                settings.signalLossTimeoutSec
                            )
                        }
                    )

                    ThresholdSliderRow(
                        label = "Entry Confirmation Duration",
                        valueText = "${settings.entryConfirmationSec} sec",
                        value = settings.entryConfirmationSec.toFloat(),
                        range = 3f..60f,
                        steps = 56,
                        accent = ElectricCyan,
                        onValueChange = {
                            onSaveTimers(
                                settings.averagingPeriodSec,
                                it.roundToInt(),
                                settings.exitConfirmationSec,
                                settings.signalLossTimeoutSec
                            )
                        }
                    )

                    ThresholdSliderRow(
                        label = "Exit Confirmation Duration",
                        valueText = "${settings.exitConfirmationSec} sec",
                        value = settings.exitConfirmationSec.toFloat(),
                        range = 3f..90f,
                        steps = 86,
                        accent = ElectricCyan,
                        onValueChange = {
                            onSaveTimers(
                                settings.averagingPeriodSec,
                                settings.entryConfirmationSec,
                                it.roundToInt(),
                                settings.signalLossTimeoutSec
                            )
                        }
                    )

                    ThresholdSliderRow(
                        label = "Signal Loss Grace Timeout",
                        valueText = "${settings.signalLossTimeoutSec} sec",
                        value = settings.signalLossTimeoutSec.toFloat(),
                        range = 5f..90f,
                        steps = 84,
                        accent = AmberTransition,
                        onValueChange = {
                            onSaveTimers(
                                settings.averagingPeriodSec,
                                settings.entryConfirmationSec,
                                settings.exitConfirmationSec,
                                it.roundToInt()
                            )
                        }
                    )
                }
            }

            // 3. Automatic Sound Profile & Scan Mode Preferences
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
                                imageVector = Icons.Default.VolumeOff,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "AUTOMATIC SILENT MODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = settings.automationEnabled,
                            onCheckedChange = onToggleAutomation,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianBg,
                                checkedTrackColor = ElectricCyan,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = ElevatedSlate
                            )
                        )
                    }

                    Text(
                        text = "Entry Target Profile",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )

                    TargetSilentMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSaveTargetSilentMode(mode) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.targetSilentMode == mode,
                                onClick = { onSaveTargetSilentMode(mode) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = ElectricCyan,
                                    unselectedColor = TextTertiary
                                )
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextTertiary
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = HairlineBorder)

                    Text(
                        text = "BLE Scan Duty Cycle",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )

                    ScanPowerMode.entries.forEach { power ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSaveScanPowerMode(power) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.scanPowerMode == power,
                                onClick = { onSaveScanPowerMode(power) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = ElectricCyan,
                                    unselectedColor = TextTertiary
                                )
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = power.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = power.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextTertiary
                                )
                            }
                        }
                    }
                }
            }

            // 4. Vivo V20 Background & Battery Optimization Guide
            Card(
                colors = CardDefaults.cardColors(containerColor = InstrumentSurface),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showVivoGuide = !showVivoGuide },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BatteryAlert,
                                contentDescription = null,
                                tint = AmberTransition,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "VIVO V20 BACKGROUND GUIDE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = if (showVivoGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle Vivo V20 Guide",
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = showVivoGuide) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Vivo FuntouchOS aggressively restricts background BLE scans when the screen turns off. Apply these steps on Vivo V20 for reliable background detection (subject to OEM OS limits):",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            BulletGuideLine("1. Settings > Battery > Background power consumption management > SilentZone > Allow high background power usage.")
                            BulletGuideLine("2. Open Vivo iManager > App management > Autostart > Enable SilentZone.")
                            BulletGuideLine("3. Open Recent Apps, tap SilentZone's top icon, and choose Lock to prevent task sweeping.")
                            BulletGuideLine("4. Ensure Do Not Disturb Policy Access is granted below.")

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = onRequestIgnoreBatteryOptimization,
                                    border = BorderStroke(
                                        1.dp,
                                        if (uiState.readiness.isBatteryOptimizationIgnored) EmeraldSignal else AmberTransition
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = if (uiState.readiness.isBatteryOptimizationIgnored) {
                                            "Battery Unrestricted"
                                        } else {
                                            "Disable Battery Opt."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (uiState.readiness.isBatteryOptimizationIgnored) EmeraldSignal else AmberTransition
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenDndSettings,
                                    border = BorderStroke(1.dp, ElectricCyan),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = if (uiState.soundState.hasDndPolicyAccess) {
                                            "DND Access OK"
                                        } else {
                                            "Open DND Access"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ElectricCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. 10-Test Hardware Verification Procedure Reference
            Card(
                colors = CardDefaults.cardColors(containerColor = InstrumentSurface),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTestProtocol = !showTestProtocol },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "ECE LAB TEST PROCEDURE (TESTS 1–10)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = if (showTestProtocol) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle test procedure",
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = showTestProtocol) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BulletGuideLine("TEST 1 (Detection): Power ESP32 advertising 'SilentZone', tap Start Monitoring -> verify ESP32 DETECTED & MAC shown.")
                            BulletGuideLine("TEST 2 (Approach): Move Vivo V20 closer -> verify Live & Filtered RSSI move toward 0 dBm.")
                            BulletGuideLine("TEST 3 (Retreat): Walk farther away -> verify RSSI weakens smoothly without sudden jumps.")
                            BulletGuideLine("TEST 4 (Entry Hold): Hold Filtered RSSI >= -65 dBm for 10s -> verify ENTERING progress reaches INSIDE ZONE.")
                            BulletGuideLine("TEST 5 (Auto-Silent): Upon INSIDE ZONE -> verify Total Silence DND activates & Previous Sound Mode is preserved.")
                            BulletGuideLine("TEST 6 (Zone Exit): Move away until Filtered RSSI <= -78 dBm for 15s -> verify EXITING transitions to OUTSIDE ZONE.")
                            BulletGuideLine("TEST 7 (Restore): Upon OUTSIDE ZONE -> verify previous ringer/DND mode is accurately restored.")
                            BulletGuideLine("TEST 8 (Signal Loss): Shield/unplug ESP32 briefly (<20s) -> verify grace timer holds state without false exit.")
                            BulletGuideLine("TEST 9 (Screen OFF): Lock Vivo V20 screen -> verify persistent notification stays active and transitions still fire.")
                            BulletGuideLine("TEST 10 (Manual Override): Toggle automation OFF or tap Normal/Vibrate -> verify auto-switching stops cleanly.")
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ThresholdSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    accent: androidx.compose.ui.graphics.Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = ElevatedSlate
            )
        )
    }
}

@Composable
private fun BulletGuideLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary
    )
}
