package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TeslaMateServerConfig
import com.example.data.Vehicle
import com.example.data.VehicleState
import com.example.ui.components.AcDcDistributionBar
import com.example.ui.components.BatterySocCockpitBar
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonCardElevated
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldCharge
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.SuperchargerAmber
import com.example.ui.theme.TelemetryMetricLarge
import com.example.ui.theme.TelemetryMetricMedium
import com.example.ui.theme.TelemetryMetricSmall
import com.example.ui.theme.VampireCrimson
import com.example.viewmodel.FleetAnalytics
import java.util.Locale

@Composable
fun DashboardScreen(
    vehicles: List<Vehicle>,
    activeVehicle: Vehicle?,
    analytics: FleetAnalytics,
    serverConfig: TeslaMateServerConfig,
    fleetConfig: com.example.data.TeslaFleetConfig,
    isSyncingAny: Boolean,
    onSelectVehicle: (String) -> Unit,
    onAddVehicleClick: () -> Unit,
    onEditTelemetryClick: (Vehicle) -> Unit,
    onQuickAddDrive: () -> Unit,
    onQuickAddCharge: () -> Unit,
    onQuickAddBatteryLog: () -> Unit,
    onSyncTelemetry: () -> Unit
) {
    val hasRemoteSync = serverConfig.baseUrl.isNotBlank() || fleetConfig.accessToken.isNotBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Vehicle selector
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TM3voltmate",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = when {
                            serverConfig.lastSyncLabel.isNotBlank() -> "TeslaMateAPI · Sync ${serverConfig.lastSyncLabel}"
                            fleetConfig.lastSyncLabel.isNotBlank() -> "Tesla Fleet API · Sync ${fleetConfig.lastSyncLabel}"
                            else -> "Cloud Sync Ativo"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelMuted
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasRemoteSync) {
                        IconButton(
                            onClick = onSyncTelemetry,
                            enabled = !isSyncingAny,
                            modifier = Modifier.testTag("sync_teslamate_api_button")
                        ) {
                            if (isSyncingAny) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricCyan
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sincronizar telemetria remota",
                                    tint = ElectricCyan
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onAddVehicleClick,
                        modifier = Modifier.testTag("header_add_vehicle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Adicionar veículo",
                            tint = ElectricCyan
                        )
                    }
                }
            }
        }

        if (vehicles.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(vehicles, key = { it.id }) { car ->
                        FilterChip(
                            selected = car.id == activeVehicle?.id,
                            onClick = { onSelectVehicle(car.id) },
                            label = { Text(car.name) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DirectionsCar,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }
        }

        if (activeVehicle == null) {
            item {
                EmptyGarageCard(onAddVehicleClick = onAddVehicleClick)
            }
            return@LazyColumn
        }

        // Hero Vehicle Cockpit Card
        item {
            VehicleHeroCockpitCard(
                vehicle = activeVehicle,
                onEditClick = { onEditTelemetryClick(activeVehicle) }
            )
        }

        // Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionPill(
                    icon = Icons.Rounded.Route,
                    label = "+ Viagem",
                    accent = ElectricCyan,
                    onClick = onQuickAddDrive,
                    modifier = Modifier.weight(1f).testTag("quick_add_drive_button")
                )
                QuickActionPill(
                    icon = Icons.Rounded.Bolt,
                    label = "+ Carga",
                    accent = EmeraldCharge,
                    onClick = onQuickAddCharge,
                    modifier = Modifier.weight(1f).testTag("quick_add_charge_button")
                )
                QuickActionPill(
                    icon = Icons.Rounded.HealthAndSafety,
                    label = "+ Bateria",
                    accent = SuperchargerAmber,
                    onClick = onQuickAddBatteryLog,
                    modifier = Modifier.weight(1f).testTag("quick_add_battery_button")
                )
            }
        }

        // 2x2 Telemetry KPI Bento Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiBentoCard(
                        icon = Icons.Rounded.Speed,
                        tint = ElectricCyan,
                        title = "Consumo Médio",
                        value = String.format(Locale.getDefault(), "%.0f Wh/km", analytics.avgEfficiencyWhKm),
                        subtitle = String.format(Locale.getDefault(), "Eficiência %.0f%% vs EPA", analytics.efficiencyVsRatedPct),
                        modifier = Modifier.weight(1f)
                    )
                    KpiBentoCard(
                        icon = Icons.Rounded.Route,
                        tint = EmeraldCharge,
                        title = "Distância Registada",
                        value = String.format(Locale.getDefault(), "%.1f km", analytics.totalDistanceKm),
                        subtitle = "${analytics.totalDrivesCount} viagens registadas",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiBentoCard(
                        icon = Icons.Rounded.Euro,
                        tint = SuperchargerAmber,
                        title = "Custos de Carga",
                        value = String.format(Locale.getDefault(), "%.2f €", analytics.totalChargingCost),
                        subtitle = String.format(
                            Locale.getDefault(),
                            "%.2f €/kWh · %.2f €/100km",
                            analytics.avgCostPerKwh,
                            analytics.costPer100Km
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    KpiBentoCard(
                        icon = Icons.Rounded.BatteryChargingFull,
                        tint = if (analytics.latestSohPct >= 90.0) EmeraldCharge else SuperchargerAmber,
                        title = "Saúde da Bateria",
                        value = String.format(Locale.getDefault(), "%.1f%% SoH", analytics.latestSohPct),
                        subtitle = String.format(
                            Locale.getDefault(),
                            "-%.1f%% (-%.0f km)",
                            analytics.degradationPct,
                            analytics.lostRangeKm
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // AC vs DC + Charging Efficiency Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CarbonCard),
                border = BorderStroke(1.dp, CarbonBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Balanço Energético AC / DC", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = String.format(
                                Locale.getDefault(),
                                "%.1f kWh · %.0f%% efic.",
                                analytics.totalEnergyChargedKwh,
                                analytics.avgChargingEfficiencyPct
                            ),
                            style = TelemetryMetricSmall,
                            color = EmeraldCharge
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    AcDcDistributionBar(
                        acKwh = analytics.acEnergyKwh,
                        dcKwh = analytics.dcEnergyKwh,
                        superchargerKwh = analytics.superchargerEnergyKwh
                    )
                }
            }
        }

        // Vampire Drain & Idle Telemetry Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CarbonCard),
                border = BorderStroke(1.dp, CarbonBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vampire Drain (Repouso)", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (analytics.avgVampireDrainPctPerDay > 0.0) {
                                "Média observada nas leituras de bateria em repouso."
                            } else {
                                "Regista leituras na aba Bateria para monitorizar perdas em repouso."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelMuted
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (analytics.avgVampireDrainPctPerDay > 2.0) {
                            VampireCrimson.copy(alpha = 0.16f)
                        } else {
                            ElectricCyan.copy(alpha = 0.14f)
                        }
                    ) {
                        Text(
                            text = String.format(Locale.getDefault(), "%.2f%%/dia", analytics.avgVampireDrainPctPerDay),
                            style = TelemetryMetricMedium,
                            color = if (analytics.avgVampireDrainPctPerDay > 2.0) VampireCrimson else ElectricCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun VehicleHeroCockpitCard(
    vehicle: Vehicle,
    onEditClick: () -> Unit
) {
    val stateColor = when (vehicle.parsedState) {
        VehicleState.CHARGING -> EmeraldCharge
        VehicleState.DRIVING -> ElectricCyan
        VehicleState.ASLEEP -> SteelMuted
        VehicleState.ONLINE -> SuperchargerAmber
        VehicleState.PARKED -> ElectricCyan
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_ev_hero_banner_1796637473539),
                    contentDescription = "Ilustração do veículo elétrico",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianVoid.copy(alpha = 0.45f),
                                    Color.Transparent,
                                    CarbonCard
                                )
                            )
                        )
                )

                // Top status & edit row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, stateColor.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(stateColor)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = vehicle.parsedState.labelPt,
                                style = MaterialTheme.typography.labelMedium,
                                color = stateColor
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onEditClick)
                            .testTag("edit_vehicle_telemetry_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Atualizar telemetria",
                                tint = ElectricCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Atualizar",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }
                    }
                }

                // Vehicle name & software bottom overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = vehicle.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${vehicle.model} ${vehicle.trim} · v${vehicle.softwareVersion.ifBlank { "—" }} · ${
                            String.format(Locale.getDefault(), "%,.0f km", vehicle.odometerKm)
                        }",
                        style = TelemetryMetricSmall,
                        color = SteelMuted
                    )
                }
            }

            // Battery & Live Telemetry Section
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${vehicle.batteryLevel}%",
                            style = TelemetryMetricLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = String.format(Locale.getDefault(), "%.0f km", vehicle.ratedRangeKm),
                            style = TelemetryMetricMedium,
                            color = ElectricCyan,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                    Text(
                        text = String.format(
                            Locale.getDefault(),
                            "%.1f kWh · Lim %d%%",
                            vehicle.remainingKwh,
                            vehicle.chargeLimitSoc
                        ),
                        style = TelemetryMetricSmall,
                        color = SteelMuted
                    )
                }

                BatterySocCockpitBar(
                    batteryLevel = vehicle.batteryLevel,
                    chargeLimitSoc = vehicle.chargeLimitSoc,
                    isCharging = vehicle.parsedState == VehicleState.CHARGING
                )

                // Hardware Status Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryMiniBadge(
                        icon = Icons.Rounded.Thermostat,
                        label = String.format(Locale.getDefault(), "Int %.0f° / Ext %.0f°", vehicle.insideTempC, vehicle.outsideTempC),
                        active = true,
                        activeColor = ElectricCyan,
                        modifier = Modifier.weight(1.4f)
                    )
                    TelemetryMiniBadge(
                        icon = Icons.Rounded.Power,
                        label = if (vehicle.pluggedIn) "Ligado" else "Deslig.",
                        active = vehicle.pluggedIn,
                        activeColor = EmeraldCharge,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMiniBadge(
                        icon = Icons.Rounded.Shield,
                        label = "Sentry",
                        active = vehicle.sentryActive,
                        activeColor = VampireCrimson,
                        modifier = Modifier.weight(0.9f)
                    )
                    TelemetryMiniBadge(
                        icon = Icons.Rounded.AcUnit,
                        label = "AC",
                        active = vehicle.climateActive,
                        activeColor = ElectricCyan,
                        modifier = Modifier.weight(0.7f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryMiniBadge(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (active) activeColor.copy(alpha = 0.13f) else CarbonCardElevated,
        border = BorderStroke(1.dp, if (active) activeColor.copy(alpha = 0.35f) else CarbonBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeColor else SteelMuted,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) activeColor else SteelMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = accent
            )
        }
    }
}

@Composable
private fun KpiBentoCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = SteelMuted,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = value,
                style = TelemetryMetricMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SteelMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyGarageCard(onAddVehicleClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_ev_hero_banner_1796637473539),
                contentDescription = "Ilustração do veículo elétrico",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Adiciona o teu primeiro EV",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Configura o teu Tesla ou veículo elétrico para acompanhar viagens, carregamentos AC/DC, degradação da bateria e custos — ou liga ao teu servidor TeslaMateAPI na aba Definições.",
                style = MaterialTheme.typography.bodyMedium,
                color = SteelMuted
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAddVehicleClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_add_vehicle_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Configurar Veículo", fontWeight = FontWeight.Bold)
            }
        }
    }
}
