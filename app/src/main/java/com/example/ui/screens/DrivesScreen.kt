package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DriveSession
import com.example.data.Vehicle
import com.example.ui.components.EfficiencyTrendChart
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonCardElevated
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldCharge
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.SuperchargerAmber
import com.example.ui.theme.TelemetryMetricMedium
import com.example.ui.theme.TelemetryMetricSmall
import com.example.viewmodel.DriveFilter
import java.util.Locale

@Composable
fun DrivesScreen(
    vehicle: Vehicle?,
    drives: List<DriveSession>,
    selectedFilter: DriveFilter,
    onSelectFilter: (DriveFilter) -> Unit,
    onAddDriveClick: () -> Unit,
    onDeleteDrive: (String) -> Unit
) {
    val filteredDrives = when (selectedFilter) {
        DriveFilter.ALL -> drives
        DriveFilter.EFFICIENT -> drives.filter { it.efficiencyWhKm <= 155.0 }
        DriveFilter.LONG -> drives.filter { it.distanceKm >= 50.0 }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Viagens & Eficiência", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "${filteredDrives.size} viagens · ${
                            String.format(Locale.getDefault(), "%.1f km", filteredDrives.sumOf { it.distanceKm })
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelMuted
                    )
                }
                if (vehicle != null) {
                    Button(
                        onClick = onAddDriveClick,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("add_drive_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Viagem")
                    }
                }
            }
        }

        // Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DriveFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }
        }

        // Efficiency Trend Chart Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CarbonCard),
                border = BorderStroke(1.dp, CarbonBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Curva de Consumo (Wh/km)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    EfficiencyTrendChart(
                        drives = filteredDrives,
                        ratedEfficiencyWhKm = vehicle?.ratedEfficiencyWhKm ?: 145.0
                    )
                }
            }
        }

        if (filteredDrives.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CarbonCard),
                    border = BorderStroke(1.dp, CarbonBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Route,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Nenhuma viagem registada", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Regista os teus percursos para analisar consumo real em Wh/km, velocidades e custos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelMuted
                        )
                    }
                }
            }
        } else {
            items(filteredDrives, key = { it.id }) { drive ->
                DriveSessionCard(
                    drive = drive,
                    ratedEfficiency = vehicle?.ratedEfficiencyWhKm ?: 145.0,
                    onDelete = { onDeleteDrive(drive.id) }
                )
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun DriveSessionCard(
    drive: DriveSession,
    ratedEfficiency: Double,
    onDelete: () -> Unit
) {
    val isEfficient = drive.efficiencyWhKm <= ratedEfficiency * 1.05
    val effColor = if (isEfficient) EmeraldCharge else SuperchargerAmber

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = drive.startAddress,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "para",
                        tint = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 6.dp).size(15.dp)
                    )
                    Text(
                        text = drive.endAddress,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Eliminar viagem",
                        tint = SteelMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = String.format(Locale.getDefault(), "%.1f km", drive.distanceKm),
                        style = TelemetryMetricMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${drive.dateLabel} · ${drive.startBattery}% → ${drive.endBattery}% (-${drive.socDelta}%)",
                        style = TelemetryMetricSmall,
                        color = SteelMuted
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = effColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, effColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = String.format(Locale.getDefault(), "%.0f Wh/km", drive.efficiencyWhKm),
                        style = TelemetryMetricSmall,
                        color = effColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DriveMetricChip(
                    icon = Icons.Rounded.Timer,
                    text = "${drive.durationMin} min",
                    modifier = Modifier.weight(1f)
                )
                DriveMetricChip(
                    icon = Icons.Rounded.Speed,
                    text = String.format(Locale.getDefault(), "%.0f/%.0f km/h", drive.avgSpeedKmh, drive.maxSpeedKmh),
                    modifier = Modifier.weight(1.3f)
                )
                DriveMetricChip(
                    icon = Icons.Rounded.Thermostat,
                    text = String.format(Locale.getDefault(), "%.0f°C · %.2f€", drive.outsideTempC, drive.estimatedCost),
                    modifier = Modifier.weight(1.2f)
                )
            }
        }
    }
}

@Composable
private fun DriveMetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = CarbonCardElevated
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = SteelMuted, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, color = SteelMuted, maxLines = 1)
        }
    }
}
