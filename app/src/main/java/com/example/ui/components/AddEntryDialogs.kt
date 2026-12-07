package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BatteryHealthLog
import com.example.data.ChargeSession
import com.example.data.ChargerType
import com.example.data.DriveSession
import com.example.data.Geofence
import com.example.data.GeofenceCategory
import com.example.data.Vehicle
import com.example.data.VehicleState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldCharge
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TelemetryMetricSmall
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun nowShortLabel(): String =
    SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date())

private fun nowDayLabel(): String =
    SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

private fun String.toSafeDouble(fallback: Double): Double =
    replace(",", ".").trim().toDoubleOrNull() ?: fallback

private fun String.toSafeInt(fallback: Int): Int =
    trim().toIntOrNull() ?: fallback

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddVehicleDialog(
    onDismiss: () -> Unit,
    onConfirm: (Vehicle) -> Unit
) {
    var name by remember { mutableStateOf("Model 3 LR") }
    var model by remember { mutableStateOf("Model 3") }
    var trim by remember { mutableStateOf("Long Range AWD") }
    var origKwh by remember { mutableStateOf("75.0") }
    var origRange by remember { mutableStateOf("560") }
    var ratedWhKm by remember { mutableStateOf("138") }
    var odometer by remember { mutableStateOf("25000") }
    var batteryLevel by remember { mutableStateOf("80") }
    var software by remember { mutableStateOf("2026.2.6") }

    val modelPresets = listOf("Model 3", "Model Y", "Model S", "Model X", "Outro EV")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar Veículo", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    modelPresets.forEach { preset ->
                        FilterChip(
                            selected = model == preset,
                            onClick = {
                                model = preset
                                when (preset) {
                                    "Model 3" -> { origKwh = "75.0"; origRange = "560"; ratedWhKm = "138" }
                                    "Model Y" -> { origKwh = "75.0"; origRange = "533"; ratedWhKm = "148" }
                                    "Model S" -> { origKwh = "100.0"; origRange = "634"; ratedWhKm = "162" }
                                    "Model X" -> { origKwh = "100.0"; origRange = "576"; ratedWhKm = "182" }
                                }
                            },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do Veículo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vehicle_name_input")
                )
                OutlinedTextField(
                    value = trim,
                    onValueChange = { trim = it },
                    label = { Text("Versão / Bateria") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = origKwh,
                        onValueChange = { origKwh = it },
                        label = { Text("Bateria (kWh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = origRange,
                        onValueChange = { origRange = it },
                        label = { Text("Autonomia 100% (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ratedWhKm,
                        onValueChange = { ratedWhKm = it },
                        label = { Text("Ref. Wh/km") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = batteryLevel,
                        onValueChange = { batteryLevel = it },
                        label = { Text("Bateria Atual (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = odometer,
                        onValueChange = { odometer = it },
                        label = { Text("Odómetro (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = software,
                        onValueChange = { software = it },
                        label = { Text("Firmware") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cap = origKwh.toSafeDouble(75.0).coerceIn(10.0, 300.0)
                    val rng = origRange.toSafeDouble(540.0).coerceIn(50.0, 2000.0)
                    val soc = batteryLevel.toSafeInt(80).coerceIn(0, 100)
                    onConfirm(
                        Vehicle(
                            name = name.trim().ifBlank { model },
                            model = model.trim().ifBlank { "EV" },
                            trim = trim.trim(),
                            originalCapacityKwh = cap,
                            currentCapacityKwh = cap,
                            originalRangeKm = rng,
                            ratedEfficiencyWhKm = ratedWhKm.toSafeDouble(145.0).coerceIn(50.0, 500.0),
                            odometerKm = odometer.toSafeDouble(0.0).coerceIn(0.0, 2000000.0),
                            batteryLevel = soc,
                            chargeLimitSoc = 80,
                            ratedRangeKm = rng * (soc / 100.0),
                            state = VehicleState.PARKED.name,
                            softwareVersion = software.trim(),
                            insideTempC = 21.0,
                            outsideTempC = 17.0
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                modifier = Modifier.testTag("confirm_add_vehicle_button")
            ) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpdateTelemetryDialog(
    vehicle: Vehicle,
    onDismiss: () -> Unit,
    onConfirm: (
        batteryLevel: Int,
        chargeLimitSoc: Int,
        ratedRangeKm: Double,
        odometerKm: Double,
        state: VehicleState,
        softwareVersion: String,
        insideTempC: Double,
        outsideTempC: Double,
        sentryActive: Boolean,
        climateActive: Boolean,
        pluggedIn: Boolean
    ) -> Unit
) {
    var soc by remember { mutableStateOf(vehicle.batteryLevel.toString()) }
    var limit by remember { mutableStateOf(vehicle.chargeLimitSoc.toString()) }
    var range by remember { mutableStateOf(String.format(Locale.US, "%.0f", vehicle.ratedRangeKm)) }
    var odometer by remember { mutableStateOf(String.format(Locale.US, "%.1f", vehicle.odometerKm)) }
    var state by remember { mutableStateOf(vehicle.parsedState) }
    var software by remember { mutableStateOf(vehicle.softwareVersion) }
    var insideTemp by remember { mutableStateOf(String.format(Locale.US, "%.1f", vehicle.insideTempC)) }
    var outsideTemp by remember { mutableStateOf(String.format(Locale.US, "%.1f", vehicle.outsideTempC)) }
    var sentry by remember { mutableStateOf(vehicle.sentryActive) }
    var climate by remember { mutableStateOf(vehicle.climateActive) }
    var plugged by remember { mutableStateOf(vehicle.pluggedIn) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atualizar Telemetria", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Estado do Veículo", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VehicleState.entries.forEach { st ->
                        FilterChip(
                            selected = state == st,
                            onClick = { state = st },
                            label = { Text(st.labelPt) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = soc,
                        onValueChange = { soc = it },
                        label = { Text("SoC (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = limit,
                        onValueChange = { limit = it },
                        label = { Text("Limite (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = range,
                        onValueChange = { range = it },
                        label = { Text("Autonomia (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = odometer,
                        onValueChange = { odometer = it },
                        label = { Text("Odómetro (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = insideTemp,
                        onValueChange = { insideTemp = it },
                        label = { Text("Interior (°C)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = outsideTemp,
                        onValueChange = { outsideTemp = it },
                        label = { Text("Exterior (°C)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = software,
                    onValueChange = { software = it },
                    label = { Text("Versão Software") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ToggleRow("Cabo Ligado (Plugged In)", plugged) { plugged = it }
                ToggleRow("Modo Sentinela (Sentry)", sentry) { sentry = it }
                ToggleRow("Climatização Ativa", climate) { climate = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        soc.toSafeInt(vehicle.batteryLevel).coerceIn(0, 100),
                        limit.toSafeInt(vehicle.chargeLimitSoc).coerceIn(50, 100),
                        range.toSafeDouble(vehicle.ratedRangeKm).coerceIn(0.0, 2000.0),
                        odometer.toSafeDouble(vehicle.odometerKm).coerceIn(0.0, 2000000.0),
                        state,
                        software.trim(),
                        insideTemp.toSafeDouble(vehicle.insideTempC).coerceIn(-40.0, 80.0),
                        outsideTemp.toSafeDouble(vehicle.outsideTempC).coerceIn(-50.0, 70.0),
                        sentry,
                        climate,
                        plugged
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                modifier = Modifier.testTag("confirm_telemetry_button")
            ) { Text("Atualizar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AddDriveDialog(
    vehicle: Vehicle,
    avgCostPerKwh: Double,
    onDismiss: () -> Unit,
    onConfirm: (DriveSession) -> Unit
) {
    var startAddr by remember { mutableStateOf("Casa") }
    var endAddr by remember { mutableStateOf("Trabalho") }
    var distance by remember { mutableStateOf("32.5") }
    var duration by remember { mutableStateOf("34") }
    var startSoc by remember { mutableStateOf(vehicle.batteryLevel.toString()) }
    var endSoc by remember { mutableStateOf((vehicle.batteryLevel - 8).coerceAtLeast(5).toString()) }
    var energyKwh by remember { mutableStateOf("4.8") }
    var maxSpeed by remember { mutableStateOf("118") }
    var outsideTemp by remember { mutableStateOf("18.0") }
    var elevation by remember { mutableStateOf("120") }

    val parsedDist = distance.toSafeDouble(1.0).coerceAtLeast(0.1)
    val parsedEnergy = energyKwh.toSafeDouble(0.0).coerceAtLeast(0.0)
    val computedWhKm = (parsedEnergy * 1000.0) / parsedDist
    val tariff = if (avgCostPerKwh > 0.0) avgCostPerKwh else 0.18
    val estCost = parsedEnergy * tariff

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registar Viagem", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = startAddr,
                    onValueChange = { startAddr = it },
                    label = { Text("Origem") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("drive_origin_input")
                )
                OutlinedTextField(
                    value = endAddr,
                    onValueChange = { endAddr = it },
                    label = { Text("Destino") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("drive_dest_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = distance,
                        onValueChange = { distance = it },
                        label = { Text("Distância (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it },
                        label = { Text("Duração (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startSoc,
                        onValueChange = { startSoc = it },
                        label = { Text("SoC Início (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endSoc,
                        onValueChange = { endSoc = it },
                        label = { Text("SoC Fim (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = energyKwh,
                        onValueChange = { energyKwh = it },
                        label = { Text("Energia (kWh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxSpeed,
                        onValueChange = { maxSpeed = it },
                        label = { Text("Vel. Máx (km/h)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = outsideTemp,
                        onValueChange = { outsideTemp = it },
                        label = { Text("Temp. Ext (°C)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = elevation,
                        onValueChange = { elevation = it },
                        label = { Text("Desnível (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = String.format(
                        Locale.getDefault(),
                        "Consumo calculado: %.1f Wh/km · Custo est.: %.2f €",
                        computedWhKm,
                        estCost
                    ),
                    style = TelemetryMetricSmall,
                    color = EmeraldCharge
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val durMin = duration.toSafeInt(1).coerceAtLeast(1)
                    val avgSpd = (parsedDist / (durMin / 60.0)).coerceIn(0.0, 350.0)
                    onConfirm(
                        DriveSession(
                            vehicleId = vehicle.id,
                            startAddress = startAddr.trim().ifBlank { "Origem" },
                            endAddress = endAddr.trim().ifBlank { "Destino" },
                            dateLabel = nowShortLabel(),
                            distanceKm = parsedDist.coerceIn(0.1, 5000.0),
                            durationMin = durMin,
                            startBattery = startSoc.toSafeInt(vehicle.batteryLevel).coerceIn(0, 100),
                            endBattery = endSoc.toSafeInt(vehicle.batteryLevel).coerceIn(0, 100),
                            energyUsedKwh = parsedEnergy.coerceIn(0.0, 500.0),
                            efficiencyWhKm = computedWhKm.coerceIn(0.0, 1000.0),
                            avgSpeedKmh = avgSpd,
                            maxSpeedKmh = maxSpeed.toSafeDouble(avgSpd).coerceIn(0.0, 400.0),
                            outsideTempC = outsideTemp.toSafeDouble(18.0).coerceIn(-50.0, 70.0),
                            elevationGainM = elevation.toSafeInt(0).coerceIn(-5000, 10000),
                            estimatedCost = estCost.coerceIn(0.0, 10000.0)
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                modifier = Modifier.testTag("confirm_add_drive_button")
            ) { Text("Registar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddChargeDialog(
    vehicle: Vehicle,
    geofences: List<Geofence>,
    onDismiss: () -> Unit,
    onConfirm: (ChargeSession) -> Unit
) {
    var location by remember { mutableStateOf(geofences.firstOrNull()?.name ?: "Casa") }
    var chargerType by remember { mutableStateOf(ChargerType.AC) }
    var startSoc by remember { mutableStateOf((vehicle.batteryLevel - 35).coerceAtLeast(10).toString()) }
    var endSoc by remember { mutableStateOf("80") }
    var energyAdded by remember { mutableStateOf("32.4") }
    var energyUsed by remember { mutableStateOf("35.0") }
    var peakKw by remember { mutableStateOf("11.0") }
    var duration by remember { mutableStateOf("195") }
    var costPerKwh by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", geofences.firstOrNull()?.costPerKwh ?: 0.16))
    }
    var fixedFee by remember { mutableStateOf(geofences.firstOrNull()?.fixedFee ?: 0.0) }
    var outsideTemp by remember { mutableStateOf("16.0") }

    val addedVal = energyAdded.toSafeDouble(10.0).coerceAtLeast(0.1)
    val usedVal = energyUsed.toSafeDouble(addedVal).coerceAtLeast(addedVal)
    val rateVal = costPerKwh.toSafeDouble(0.0).coerceAtLeast(0.0)
    val effPct = (addedVal / usedVal * 100.0).coerceIn(0.0, 100.0)
    val totalCost = (usedVal * rateVal) + fixedFee

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registar Carregamento", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (geofences.isNotEmpty()) {
                    Text("Geofences Guardadas", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        geofences.forEach { gf ->
                            FilterChip(
                                selected = location == gf.name,
                                onClick = {
                                    location = gf.name
                                    costPerKwh = String.format(Locale.US, "%.2f", gf.costPerKwh)
                                    fixedFee = gf.fixedFee
                                    if (gf.parsedCategory == GeofenceCategory.SUPERCHARGER) {
                                        chargerType = ChargerType.SUPERCHARGER
                                        peakKw = "175.0"
                                    } else if (gf.parsedCategory == GeofenceCategory.HOME) {
                                        chargerType = ChargerType.AC
                                        peakKw = "11.0"
                                    }
                                },
                                label = { Text("${gf.name} (${String.format(Locale.getDefault(), "%.2f€", gf.costPerKwh)})") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Local / Posto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("charge_location_input")
                )

                Text("Tipo de Carregador", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChargerType.entries.forEach { ct ->
                        FilterChip(
                            selected = chargerType == ct,
                            onClick = {
                                chargerType = ct
                                peakKw = when (ct) {
                                    ChargerType.AC -> "11.0"
                                    ChargerType.DC -> "120.0"
                                    ChargerType.SUPERCHARGER -> "210.0"
                                }
                            },
                            label = { Text(ct.labelPt) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startSoc,
                        onValueChange = { startSoc = it },
                        label = { Text("SoC Início (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endSoc,
                        onValueChange = { endSoc = it },
                        label = { Text("SoC Fim (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = energyAdded,
                        onValueChange = { energyAdded = it },
                        label = { Text("Adicionado (kWh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = energyUsed,
                        onValueChange = { energyUsed = it },
                        label = { Text("Faturado (kWh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = peakKw,
                        onValueChange = { peakKw = it },
                        label = { Text("Pico (kW)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it },
                        label = { Text("Duração (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costPerKwh,
                        onValueChange = { costPerKwh = it },
                        label = { Text("Tarifa (€/kWh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = outsideTemp,
                        onValueChange = { outsideTemp = it },
                        label = { Text("Temp. Ext (°C)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = String.format(
                        Locale.getDefault(),
                        "Eficiência: %.1f%% · Total: %.2f €",
                        effPct,
                        totalCost
                    ),
                    style = TelemetryMetricSmall,
                    color = EmeraldCharge
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        ChargeSession(
                            vehicleId = vehicle.id,
                            locationName = location.trim().ifBlank { "Posto EV" },
                            dateLabel = nowShortLabel(),
                            chargerType = chargerType.name,
                            startBattery = startSoc.toSafeInt(20).coerceIn(0, 100),
                            endBattery = endSoc.toSafeInt(80).coerceIn(0, 100),
                            energyAddedKwh = addedVal.coerceIn(0.1, 500.0),
                            energyUsedKwh = usedVal.coerceIn(0.1, 600.0),
                            peakPowerKw = peakKw.toSafeDouble(11.0).coerceIn(0.5, 1000.0),
                            durationMin = duration.toSafeInt(30).coerceIn(1, 10000),
                            costPerKwh = rateVal.coerceIn(0.0, 20.0),
                            totalCost = totalCost.coerceIn(0.0, 10000.0),
                            outsideTempC = outsideTemp.toSafeDouble(16.0).coerceIn(-50.0, 70.0)
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldCharge, contentColor = ObsidianVoid),
                modifier = Modifier.testTag("confirm_add_charge_button")
            ) { Text("Registar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun AddBatteryLogDialog(
    vehicle: Vehicle,
    onDismiss: () -> Unit,
    onConfirm: (BatteryHealthLog) -> Unit
) {
    var odometer by remember { mutableStateOf(String.format(Locale.US, "%.0f", vehicle.odometerKm)) }
    var usableKwh by remember { mutableStateOf(String.format(Locale.US, "%.1f", vehicle.currentCapacityKwh)) }
    var projectedRange by remember {
        mutableStateOf(String.format(Locale.US, "%.0f", vehicle.originalRangeKm * (vehicle.sohPercent / 100.0)))
    }
    var vampireDrain by remember { mutableStateOf("0.6") }
    var notes by remember { mutableStateOf("") }

    val kwhVal = usableKwh.toSafeDouble(vehicle.currentCapacityKwh).coerceIn(1.0, 300.0)
    val sohVal = if (vehicle.originalCapacityKwh > 0.0) {
        (kwhVal / vehicle.originalCapacityKwh * 100.0).coerceIn(1.0, 105.0)
    } else 100.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Leitura Saúde da Bateria", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = odometer,
                    onValueChange = { odometer = it },
                    label = { Text("Odómetro (km)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = usableKwh,
                        onValueChange = { usableKwh = it },
                        label = { Text("Capacidade Útil (kWh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("battery_kwh_input")
                    )
                    OutlinedTextField(
                        value = projectedRange,
                        onValueChange = { projectedRange = it },
                        label = { Text("Autonomia 100% (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = vampireDrain,
                    onValueChange = { vampireDrain = it },
                    label = { Text("Vampire Drain (%/dia)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notas (ex. Calibração BMS 100%)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = String.format(
                        Locale.getDefault(),
                        "SoH calculado: %.1f%% (Degradação: %.1f%%)",
                        sohVal,
                        (100.0 - sohVal).coerceAtLeast(0.0)
                    ),
                    style = TelemetryMetricSmall,
                    color = ElectricCyan
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        BatteryHealthLog(
                            vehicleId = vehicle.id,
                            dateLabel = nowDayLabel(),
                            odometerKm = odometer.toSafeDouble(vehicle.odometerKm).coerceIn(0.0, 2000000.0),
                            usableCapacityKwh = kwhVal,
                            projectedRangeKm = projectedRange.toSafeDouble(vehicle.originalRangeKm).coerceIn(10.0, 2000.0),
                            sohPercent = sohVal,
                            vampireDrainPctPerDay = vampireDrain.toSafeDouble(0.5).coerceIn(0.0, 50.0),
                            notes = notes.trim().take(200)
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                modifier = Modifier.testTag("confirm_add_battery_log_button")
            ) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddGeofenceDialog(
    onDismiss: () -> Unit,
    onConfirm: (Geofence) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(GeofenceCategory.HOME) }
    var costPerKwh by remember { mutableStateOf("0.15") }
    var fixedFee by remember { mutableStateOf("0.00") }
    var radius by remember { mutableStateOf("50") }
    var address by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova Geofence & Tarifa", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome (ex. Casa, SuC Fátima)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("geofence_name_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GeofenceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelPt) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costPerKwh,
                        onValueChange = { costPerKwh = it },
                        label = { Text("Preço (€/kWh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fixedFee,
                        onValueChange = { fixedFee = it },
                        label = { Text("Taxa Fixa (€)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = radius,
                        onValueChange = { radius = it },
                        label = { Text("Raio (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Morada") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        Geofence(
                            name = name.trim().ifBlank { category.labelPt },
                            category = category.name,
                            costPerKwh = costPerKwh.toSafeDouble(0.15).coerceIn(0.0, 20.0),
                            fixedFee = fixedFee.toSafeDouble(0.0).coerceIn(0.0, 100.0),
                            radiusMeters = radius.toSafeInt(50).coerceIn(10, 5000),
                            address = address.trim().take(160)
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                modifier = Modifier.testTag("confirm_add_geofence_button")
            ) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
