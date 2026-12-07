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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.BatteryHealthLog
import com.example.data.Vehicle
import com.example.ui.components.AcDcDistributionBar
import com.example.ui.components.BatteryHealthArcGauge
import com.example.ui.components.DegradationCurveChart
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
import com.example.ui.theme.VampireCrimson
import com.example.viewmodel.FleetAnalytics
import java.util.Locale

@Composable
fun BatteryHealthScreen(
    vehicle: Vehicle?,
    logs: List<BatteryHealthLog>,
    analytics: FleetAnalytics,
    onAddLogClick: () -> Unit,
    onDeleteLog: (String) -> Unit
) {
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
                    Text("Saúde da Bateria", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Degradação, capacidade útil e autonomia 100%",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelMuted
                    )
                }
                if (vehicle != null) {
                    Button(
                        onClick = onAddLogClick,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("add_battery_log_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Leitura")
                    }
                }
            }
        }

        if (vehicle != null) {
            val latestLog = logs.maxByOrNull { it.odometerKm }
            val currentKwh = latestLog?.usableCapacityKwh ?: vehicle.currentCapacityKwh
            val currentRange100 = latestLog?.projectedRangeKm ?: (vehicle.originalRangeKm * (analytics.latestSohPct / 100.0))

            // Hero SoH Gauge & Capacity Comparison Card (Carlos Cuezva Battery Health style)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = CarbonCard),
                    border = BorderStroke(1.dp, CarbonBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BatteryHealthArcGauge(
                            sohPercent = analytics.latestSohPct,
                            degradationPercent = analytics.degradationPct
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BatteryComparisonTile(
                                title = "Capacidade Útil",
                                current = String.format(Locale.getDefault(), "%.1f kWh", currentKwh),
                                baseline = String.format(Locale.getDefault(), "Novo: %.1f kWh", vehicle.originalCapacityKwh),
                                accent = EmeraldCharge,
                                modifier = Modifier.weight(1f)
                            )
                            BatteryComparisonTile(
                                title = "Autonomia 100%",
                                current = String.format(Locale.getDefault(), "%.0f km", currentRange100),
                                baseline = String.format(Locale.getDefault(), "Perda: -%.0f km", analytics.lostRangeKm),
                                accent = ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Degradation Curve over Odometer
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CarbonCard),
                    border = BorderStroke(1.dp, CarbonBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Curva de Degradação vs Odómetro", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        DegradationCurveChart(
                            logs = logs,
                            originalCapacityKwh = vehicle.originalCapacityKwh
                        )
                    }
                }
            }

            // AC vs DC Health Stress & Vampire Drain
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CarbonCard),
                    border = BorderStroke(1.dp, CarbonBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Proporção AC vs Carga Rápida", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = String.format(Locale.getDefault(), "%.0f%% AC", analytics.acRatioPct),
                                style = TelemetryMetricSmall,
                                color = if (analytics.acRatioPct >= 70.0) EmeraldCharge else SuperchargerAmber
                            )
                        }
                        AcDcDistributionBar(
                            acKwh = analytics.acEnergyKwh,
                            dcKwh = analytics.dcEnergyKwh,
                            superchargerKwh = analytics.superchargerEnergyKwh
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonCardElevated
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.BatteryAlert,
                                        contentDescription = null,
                                        tint = if (analytics.avgVampireDrainPctPerDay > 2.0) VampireCrimson else ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Vampire Drain Médio", style = MaterialTheme.typography.bodyMedium)
                                }
                                Text(
                                    text = String.format(Locale.getDefault(), "%.2f %% / dia", analytics.avgVampireDrainPctPerDay),
                                    style = TelemetryMetricSmall,
                                    color = if (analytics.avgVampireDrainPctPerDay > 2.0) VampireCrimson else ElectricCyan
                                )
                            }
                        }
                    }
                }
            }
        }

        if (logs.isEmpty()) {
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
                            imageVector = Icons.Rounded.HealthAndSafety,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Sem leituras de bateria", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Regista periodicamente a capacidade útil (kWh) e autonomia projetada a 100% para acompanhar o SoH real ao longo dos quilómetros.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelMuted
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "Histórico de Calibrações (${logs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(logs, key = { it.id }) { log ->
                BatteryLogItemCard(log = log, onDelete = { onDeleteLog(log.id) })
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun BatteryComparisonTile(
    title: String,
    current: String,
    baseline: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CarbonCardElevated,
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = SteelMuted)
            Spacer(Modifier.height(4.dp))
            Text(current, style = TelemetryMetricMedium, color = accent)
            Spacer(Modifier.height(2.dp))
            Text(baseline, style = TelemetryMetricSmall, color = SteelMuted)
        }
    }
}

@Composable
private fun BatteryLogItemCard(
    log: BatteryHealthLog,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = String.format(Locale.getDefault(), "%.1f%% SoH", log.sohPercent),
                        style = TelemetryMetricMedium,
                        color = if (log.sohPercent >= 90.0) EmeraldCharge else SuperchargerAmber
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = String.format(Locale.getDefault(), "%.1f kWh · %.0f km", log.usableCapacityKwh, log.projectedRangeKm),
                        style = TelemetryMetricSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${log.dateLabel} · ${String.format(Locale.getDefault(), "%,.0f km", log.odometerKm)} · Drain ${
                        String.format(Locale.getDefault(), "%.1f%%/dia", log.vampireDrainPctPerDay)
                    }",
                    style = TelemetryMetricSmall,
                    color = SteelMuted
                )
                if (log.notes.isNotBlank()) {
                    Text(log.notes, style = MaterialTheme.typography.bodySmall, color = SteelMuted)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Eliminar leitura",
                    tint = SteelMuted
                )
            }
        }
    }
}
