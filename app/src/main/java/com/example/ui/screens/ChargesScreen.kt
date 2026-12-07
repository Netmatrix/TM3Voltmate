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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EvStation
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
import com.example.data.ChargeSession
import com.example.data.ChargerType
import com.example.data.Vehicle
import com.example.ui.components.AcDcDistributionBar
import com.example.ui.components.ChargeEnergyBarChart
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
import java.util.Locale

@Composable
fun ChargesScreen(
    vehicle: Vehicle?,
    charges: List<ChargeSession>,
    selectedType: ChargerType?,
    selectedLocation: String?,
    onSelectType: (ChargerType?) -> Unit,
    onSelectLocation: (String?) -> Unit,
    onAddChargeClick: () -> Unit,
    onDeleteCharge: (String) -> Unit
) {
    val distinctLocations = charges.map { it.locationName }.distinct().sorted()
    val filtered = charges.filter { session ->
        (selectedType == null || session.parsedChargerType == selectedType) &&
            (selectedLocation == null || session.locationName == selectedLocation)
    }

    val totalAdded = filtered.sumOf { it.energyAddedKwh }
    val totalUsed = filtered.sumOf { it.energyUsedKwh }
    val totalCost = filtered.sumOf { it.totalCost }
    val avgEff = if (totalUsed > 0.0) (totalAdded / totalUsed * 100.0).coerceIn(0.0, 100.0) else 100.0
    val avgPrice = if (totalUsed > 0.0) totalCost / totalUsed else 0.0

    val acKwh = filtered.filter { it.parsedChargerType == ChargerType.AC }.sumOf { it.energyAddedKwh }
    val dcKwh = filtered.filter { it.parsedChargerType == ChargerType.DC }.sumOf { it.energyAddedKwh }
    val sucKwh = filtered.filter { it.parsedChargerType == ChargerType.SUPERCHARGER }.sumOf { it.energyAddedKwh }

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
                    Text("Cargas v2 & Custos", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "${filtered.size} sessões · ${String.format(Locale.getDefault(), "%.2f €", totalCost)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelMuted
                    )
                }
                if (vehicle != null) {
                    Button(
                        onClick = onAddChargeClick,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldCharge, contentColor = ObsidianVoid),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("add_charge_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Carga")
                    }
                }
            }
        }

        // Carlos Cuezva Charges v2 Style Filter Bar (AC / DC / Supercharger)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { onSelectType(null) },
                        label = { Text("Todas") }
                    )
                }
                items(ChargerType.entries) { ct ->
                    FilterChip(
                        selected = selectedType == ct,
                        onClick = { onSelectType(if (selectedType == ct) null else ct) },
                        label = { Text(ct.labelPt) }
                    )
                }
            }
        }

        // Location / Geofence Filter Row
        if (distinctLocations.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedLocation == null,
                            onClick = { onSelectLocation(null) },
                            label = { Text("Todos Locais") }
                        )
                    }
                    items(distinctLocations) { loc ->
                        FilterChip(
                            selected = selectedLocation == loc,
                            onClick = { onSelectLocation(if (selectedLocation == loc) null else loc) },
                            label = { Text(loc) }
                        )
                    }
                }
            }
        }

        // Summary KPI Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChargeSummaryTile(
                    label = "Adicionado",
                    value = String.format(Locale.getDefault(), "%.1f kWh", totalAdded),
                    accent = EmeraldCharge,
                    modifier = Modifier.weight(1f)
                )
                ChargeSummaryTile(
                    label = "Eficiência",
                    value = String.format(Locale.getDefault(), "%.1f%%", avgEff),
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                ChargeSummaryTile(
                    label = "Média €/kWh",
                    value = String.format(Locale.getDefault(), "%.2f €", avgPrice),
                    accent = SuperchargerAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Energy Bar Chart & AC/DC Breakdown Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CarbonCard),
                border = BorderStroke(1.dp, CarbonBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Energia por Sessão (Adicionada vs Faturada)", style = MaterialTheme.typography.titleMedium)
                    ChargeEnergyBarChart(charges = filtered)
                    AcDcDistributionBar(acKwh = acKwh, dcKwh = dcKwh, superchargerKwh = sucKwh)
                }
            }
        }

        if (filtered.isEmpty()) {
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
                            imageVector = Icons.Rounded.EvStation,
                            contentDescription = null,
                            tint = EmeraldCharge,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Sem carregamentos neste filtro", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Regista sessões AC, DC ou Supercharger com tarifa por geofence para controlar custos e eficiência.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelMuted
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { charge ->
                ChargeSessionCard(
                    charge = charge,
                    onDelete = { onDeleteCharge(charge.id) }
                )
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ChargeSummaryTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = SteelMuted)
            Spacer(Modifier.height(4.dp))
            Text(value, style = TelemetryMetricMedium, color = accent, maxLines = 1)
        }
    }
}

@Composable
private fun ChargeSessionCard(
    charge: ChargeSession,
    onDelete: () -> Unit
) {
    val badgeColor = when (charge.parsedChargerType) {
        ChargerType.AC -> EmeraldCharge
        ChargerType.DC -> ElectricCyan
        ChargerType.SUPERCHARGER -> SuperchargerAmber
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = badgeColor, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(charge.parsedChargerType.labelPt, style = MaterialTheme.typography.labelSmall, color = badgeColor)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = charge.locationName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Eliminar carregamento",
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
                        text = String.format(Locale.getDefault(), "+%.1f kWh", charge.energyAddedKwh),
                        style = TelemetryMetricMedium,
                        color = badgeColor
                    )
                    Text(
                        text = "${charge.dateLabel} · ${charge.startBattery}% → ${charge.endBattery}% (+${charge.socGained}%)",
                        style = TelemetryMetricSmall,
                        color = SteelMuted
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format(Locale.getDefault(), "%.2f €", charge.totalCost),
                        style = TelemetryMetricMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format(Locale.getDefault(), "%.2f €/kWh", charge.costPerKwh),
                        style = TelemetryMetricSmall,
                        color = SteelMuted
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = CarbonCardElevated
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = String.format(Locale.getDefault(), "Pico %.0f kW", charge.peakPowerKw),
                        style = TelemetryMetricSmall,
                        color = SteelMuted
                    )
                    Text(
                        text = "${charge.durationMin} min",
                        style = TelemetryMetricSmall,
                        color = SteelMuted
                    )
                    Text(
                        text = String.format(Locale.getDefault(), "Efic. %.0f%%", charge.chargingEfficiencyPct),
                        style = TelemetryMetricSmall,
                        color = EmeraldCharge
                    )
                }
            }
        }
    }
}
