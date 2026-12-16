package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.EventType
import com.example.data.ZoneEvent
import com.example.ui.theme.AmberTransition
import com.example.ui.theme.CrimsonSilent
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InstrumentSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VioletAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    ZONE("Zone"),
    SOUND("Sound"),
    ALERTS("Alerts")
}

@Composable
fun EventHistoryScreen(
    events: List<ZoneEvent>,
    onClearHistory: () -> Unit,
    onNavigateBackToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBackToDashboard)

    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    val filteredEvents = remember(events, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> events
            HistoryFilter.ZONE -> events.filter {
                it.type in listOf(
                    EventType.ENTRY_CONFIRMED,
                    EventType.EXIT_CONFIRMED,
                    EventType.SIGNAL_LOST,
                    EventType.SIGNAL_TIMEOUT,
                    EventType.SIGNAL_RECOVERED
                )
            }
            HistoryFilter.SOUND -> events.filter {
                it.type in listOf(
                    EventType.SILENT_ACTIVATED,
                    EventType.PROFILE_RESTORED,
                    EventType.MANUAL_OVERRIDE,
                    EventType.AUTOMATION_TOGGLED
                )
            }
            HistoryFilter.ALERTS -> events.filter {
                it.type in listOf(EventType.SYSTEM_ALERT, EventType.SIGNAL_LOST, EventType.SIGNAL_TIMEOUT)
            }
        }
    }

    val timeFormat = remember { SimpleDateFormat("MMM dd • HH:mm:ss", Locale.getDefault()) }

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
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "EVENT LOG",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${events.size} recorded telemetry events",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (events.isNotEmpty()) {
                    IconButton(
                        onClick = onClearHistory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear event history",
                            tint = CrimsonSilent
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                HistoryFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = ElectricCyan,
                            containerColor = InstrumentSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedFilter == filter,
                            borderColor = HairlineBorder,
                            selectedBorderColor = ElectricCyan
                        )
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (filteredEvents.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = TextTertiary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "No events recorded yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "Start monitoring to log ESP32 entry, exit, signal-loss, and sound profile transitions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredEvents, key = { it.id }) { event ->
                        EventRowCard(
                            event = event,
                            formattedTime = timeFormat.format(Date(event.timestampMs))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EventRowCard(
    event: ZoneEvent,
    formattedTime: String
) {
    val accent: Color = when (event.type) {
        EventType.ENTRY_CONFIRMED, EventType.SILENT_ACTIVATED -> CrimsonSilent
        EventType.EXIT_CONFIRMED, EventType.PROFILE_RESTORED, EventType.SIGNAL_RECOVERED -> EmeraldSignal
        EventType.SIGNAL_LOST, EventType.SIGNAL_TIMEOUT, EventType.AUTOMATION_TOGGLED -> AmberTransition
        EventType.MANUAL_OVERRIDE -> VioletAccent
        EventType.SYSTEM_ALERT -> CrimsonSilent
        EventType.MONITORING_STARTED, EventType.MONITORING_STOPPED -> ElectricCyan
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = InstrumentSurface),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = event.type.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    event.filteredRssi?.let { rssi ->
                        Text(
                            text = "$rssi dBm",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                }
            }

            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            Text(
                text = event.details,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
