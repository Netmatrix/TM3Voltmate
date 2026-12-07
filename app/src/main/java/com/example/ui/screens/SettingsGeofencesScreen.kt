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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.Geofence
import com.example.data.TeslaMateServerConfig
import com.example.data.Vehicle
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonCardElevated
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldCharge
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.SuperchargerAmber
import com.example.ui.theme.TelemetryMetricSmall
import com.example.ui.theme.VampireCrimson
import java.util.Locale

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.FilterChip
import com.example.data.TeslaFleetConfig
import com.example.data.TeslaFleetRegion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsGeofencesScreen(
    userEmail: String?,
    userDisplayName: String?,
    isCloudAuthEnabled: Boolean = true,
    vehicles: List<Vehicle>,
    geofences: List<Geofence>,
    serverConfig: TeslaMateServerConfig,
    isSyncingApi: Boolean,
    fleetConfig: TeslaFleetConfig,
    isSyncingFleet: Boolean,
    onAddGeofenceClick: () -> Unit,
    onDeleteGeofence: (String) -> Unit,
    onAddVehicleClick: () -> Unit,
    onDeleteVehicle: (String) -> Unit,
    onSaveAndSyncServer: (baseUrl: String, apiToken: String, carId: Int) -> Unit,
    onApplyPairingCode: (pairingCode: String) -> Unit,
    onSaveAndSyncFleet: (region: TeslaFleetRegion, accessToken: String, vehicleTag: String) -> Unit,
    onSignOutClick: () -> Unit
) {
    var pairingCode by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(serverConfig.baseUrl) }
    var apiToken by remember { mutableStateOf(serverConfig.apiToken) }
    var carId by remember { mutableStateOf(serverConfig.carId.toString()) }

    var fleetRegion by remember { mutableStateOf(fleetConfig.region) }
    var fleetToken by remember { mutableStateOf(fleetConfig.accessToken) }
    var fleetVehicleTag by remember { mutableStateOf(fleetConfig.vehicleTag) }

    LaunchedEffect(serverConfig.baseUrl, serverConfig.apiToken, serverConfig.carId) {
        if (serverConfig.baseUrl.isNotBlank()) baseUrl = serverConfig.baseUrl
        if (serverConfig.apiToken.isNotBlank()) apiToken = serverConfig.apiToken
        carId = serverConfig.carId.toString()
    }

    LaunchedEffect(fleetConfig.region, fleetConfig.accessToken, fleetConfig.vehicleTag) {
        fleetRegion = fleetConfig.region
        if (fleetToken.isBlank() && fleetConfig.accessToken.isNotBlank()) fleetToken = fleetConfig.accessToken
        if (fleetVehicleTag.isBlank() && fleetConfig.vehicleTag.isNotBlank()) fleetVehicleTag = fleetConfig.vehicleTag
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Geofences & Ligações", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Tarifas automáticas, Tesla Fleet API, servidor Windows 11 e garagem",
                    style = MaterialTheme.typography.bodySmall,
                    color = SteelMuted
                )
            }
        }

        // Geofences & Tariffs Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Geofences & Tarifas (${geofences.size})", style = MaterialTheme.typography.titleMedium)
                Button(
                    onClick = onAddGeofenceClick,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("add_geofence_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Geofence")
                }
            }
        }

        if (geofences.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CarbonCard),
                    border = BorderStroke(1.dp, CarbonBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = ElectricCyan)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Cria geofences (Casa, Trabalho, Supercharger) com tarifa €/kWh para preenchimento automático ao registar cargas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelMuted
                        )
                    }
                }
            }
        } else {
            items(geofences, key = { it.id }) { gf ->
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
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(gf.name, style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = CarbonCardElevated
                                ) {
                                    Text(
                                        text = gf.parsedCategory.labelPt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = String.format(
                                    Locale.getDefault(),
                                    "%.2f €/kWh · Fixa %.2f € · Raio %d m",
                                    gf.costPerKwh,
                                    gf.fixedFee,
                                    gf.radiusMeters
                                ),
                                style = TelemetryMetricSmall,
                                color = EmeraldCharge
                            )
                            if (gf.address.isNotBlank()) {
                                Text(gf.address, style = MaterialTheme.typography.bodySmall, color = SteelMuted)
                            }
                        }
                        IconButton(onClick = { onDeleteGeofence(gf.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Eliminar geofence",
                                tint = SteelMuted
                            )
                        }
                    }
                }
            }
        }

        // Direct Tesla Fleet API Card (No self-hosted server required)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CarbonCard),
                border = BorderStroke(1.dp, CarbonBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = EmeraldCharge)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Tesla Fleet API (Ligação Direta)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Lê telemetria diretamente da Tesla sem alojar servidor (token guardado localmente).",
                                style = MaterialTheme.typography.bodySmall,
                                color = SteelMuted
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TeslaFleetRegion.entries.forEach { reg ->
                            FilterChip(
                                selected = fleetRegion == reg,
                                onClick = { fleetRegion = reg },
                                label = { Text(reg.labelPt) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = fleetToken,
                        onValueChange = { fleetToken = it },
                        label = { Text("Tesla Fleet OAuth Access Token") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("tesla_fleet_token_input")
                    )

                    OutlinedTextField(
                        value = fleetVehicleTag,
                        onValueChange = { fleetVehicleTag = it },
                        label = { Text("VIN ou Vehicle ID (opcional — vazio deteta o 1.º carro)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("tesla_fleet_vin_input")
                    )

                    if (fleetConfig.lastSyncLabel.isNotBlank()) {
                        Text(
                            text = "Última sincronização Fleet: ${fleetConfig.lastSyncLabel}",
                            style = TelemetryMetricSmall,
                            color = EmeraldCharge
                        )
                    }

                    Button(
                        onClick = {
                            onSaveAndSyncFleet(fleetRegion, fleetToken, fleetVehicleTag)
                        },
                        enabled = !isSyncingFleet && fleetToken.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_sync_fleet_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldCharge, contentColor = ObsidianVoid)
                    ) {
                        if (isSyncingFleet) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ObsidianVoid)
                            Spacer(Modifier.width(8.dp))
                            Text("A sincronizar Tesla Fleet...")
                        } else {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Guardar & Sincronizar Tesla Fleet")
                        }
                    }
                }
            }
        }

        // Windows Native Server + Internet Bridge / TeslaMateAPI Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CarbonCard),
                border = BorderStroke(1.dp, CarbonBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = ElectricCyan)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Servidor Windows & Ponte Internet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Cola o Código de Ponte (tm3bridge://...) gerado no PC Windows para sincronizar via Internet (4G/5G/Wi-Fi) nos dois sentidos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SteelMuted
                            )
                        }
                    }

                    OutlinedTextField(
                        value = pairingCode,
                        onValueChange = { pairingCode = it },
                        label = { Text("Código de Ponte 1-Clique (tm3bridge://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("bridge_pairing_code_input")
                    )

                    OutlinedButton(
                        onClick = {
                            onApplyPairingCode(pairingCode)
                            pairingCode = ""
                        },
                        enabled = !isSyncingApi && pairingCode.trim().startsWith("tm3bridge://", ignoreCase = true),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("apply_pairing_code_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmeraldCharge.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldCharge)
                    ) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ligar Ponte Internet & Sincronizar")
                    }

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("URL Ponte HTTPS ou LAN (ex. https://....trycloudflare.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("teslamate_url_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = apiToken,
                            onValueChange = { apiToken = it },
                            label = { Text("API Token (Bearer)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = carId,
                            onValueChange = { carId = it },
                            label = { Text("Car ID") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                    }

                    if (serverConfig.lastSyncLabel.isNotBlank()) {
                        Text(
                            text = "Última sincronização: ${serverConfig.lastSyncLabel}",
                            style = TelemetryMetricSmall,
                            color = EmeraldCharge
                        )
                    }

                    Button(
                        onClick = {
                            onSaveAndSyncServer(
                                baseUrl,
                                apiToken,
                                carId.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
                            )
                        },
                        enabled = !isSyncingApi && baseUrl.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_sync_teslamate_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid)
                    ) {
                        if (isSyncingApi) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ObsidianVoid)
                            Spacer(Modifier.width(8.dp))
                            Text("A sincronizar...")
                        } else {
                            Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Guardar & Sincronizar Agora")
                        }
                    }
                }
            }
        }

        // Garage Management
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Garagem (${vehicles.size})", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = onAddVehicleClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("settings_add_vehicle_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adicionar EV")
                }
            }
        }

        items(vehicles, key = { it.id }) { car ->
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = SuperchargerAmber)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(car.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${car.model} · ${String.format(Locale.getDefault(), "%.1f kWh · %,.0f km", car.currentCapacityKwh, car.odometerKm)}",
                                style = TelemetryMetricSmall,
                                color = SteelMuted
                            )
                        }
                    }
                    IconButton(onClick = { onDeleteVehicle(car.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remover veículo",
                            tint = SteelMuted
                        )
                    }
                }
            }
        }

        // Account & Sign Out Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CarbonCard),
                border = BorderStroke(1.dp, CarbonBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = ElectricCyan)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Conta Google",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = userEmail ?: "Sessão ativa com Cloud Firestore",
                                style = MaterialTheme.typography.bodySmall,
                                color = SteelMuted
                            )
                        }
                    }
                    if (isCloudAuthEnabled) {
                        OutlinedButton(
                            onClick = onSignOutClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sign_out_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, VampireCrimson.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VampireCrimson)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Terminar Sessão")
                        }
                    } else {
                        Text(
                            text = "Este APK está a correr em modo local + Servidor Windows. Para ativar Google Sign-In + Cloud Firestore, configura o secret GOOGLE_SERVICES_JSON_BASE64 no GitHub e gera novo APK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelMuted
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
