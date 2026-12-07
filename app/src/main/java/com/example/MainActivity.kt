package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EvStation
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LocalBridgeTelemetryRepository
import com.example.data.ServerConfigStore
import com.example.data.TeslaFleetApiClient
import com.example.data.TeslaMateApiClient
import com.example.data.UiState
import com.example.data.Vehicle
import com.example.data.VoltMateRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutVoltMate
import com.example.ui.components.AddBatteryLogDialog
import com.example.ui.components.AddChargeDialog
import com.example.ui.components.AddDriveDialog
import com.example.ui.components.AddGeofenceDialog
import com.example.ui.components.AddVehicleDialog
import com.example.ui.components.UpdateTelemetryDialog
import com.example.ui.screens.BatteryHealthScreen
import com.example.ui.screens.ChargesScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DrivesScreen
import com.example.ui.screens.SettingsGeofencesScreen
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.VoltMateTheme
import com.example.viewmodel.VoltMateViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class VoltMateTab(
    val routeId: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", "Painel", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    DRIVES("drives", "Viagens", Icons.Rounded.Route, Icons.Outlined.Route),
    CHARGES("charges", "Cargas", Icons.Rounded.EvStation, Icons.Outlined.EvStation),
    BATTERY("battery", "Bateria", Icons.Rounded.BatteryChargingFull, Icons.Outlined.BatteryChargingFull),
    SETTINGS("settings", "Config", Icons.Rounded.Tune, Icons.Outlined.Tune)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            VoltMateTheme {
                VoltMateRoot()
            }
        }
    }
}

@Composable
fun VoltMateRoot() {
    val context = LocalContext.current
    val isFirebaseReady = remember(context) {
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    }

    if (!isFirebaseReady) {
        key("local_bridge_session") {
            VoltMateAuthenticatedApp(
                useFirebase = false,
                currentUserId = "local_bridge_user",
                userDisplayName = "Modo Local / Servidor Windows",
                userEmail = "APK sem google-services.json — sincronização via Servidor Windows"
            )
        }
        return
    }

    var currentUser by remember {
        mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull())
    }

    DisposableEffect(Unit) {
        val authInstance = runCatching { Firebase.auth }.getOrNull()
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        authInstance?.addAuthStateListener(listener)
        onDispose { authInstance?.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {
            currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        })
    } else {
        val uid = user.uid
        key(uid) {
            VoltMateAuthenticatedApp(
                useFirebase = true,
                currentUserId = uid,
                userDisplayName = user.displayName ?: "",
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun VoltMateAuthenticatedApp(
    useFirebase: Boolean,
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: VoltMateViewModel = viewModel(
        key = "${if (useFirebase) "fb" else "local"}_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val repo = if (useFirebase) {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    VoltMateRepository(db)
                } else {
                    LocalBridgeTelemetryRepository(app.applicationContext)
                }
                VoltMateViewModel(
                    repository = repo,
                    serverConfigStore = ServerConfigStore(app.applicationContext),
                    apiClient = TeslaMateApiClient(),
                    fleetApiClient = TeslaFleetApiClient(),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail
                )
            }
        }
    )

    val vehiclesState by viewModel.vehiclesState.collectAsStateWithLifecycle()
    val geofencesState by viewModel.geofencesState.collectAsStateWithLifecycle()
    val activeVehicle by viewModel.activeVehicle.collectAsStateWithLifecycle()
    val activeDrives by viewModel.activeDrives.collectAsStateWithLifecycle()
    val activeCharges by viewModel.activeCharges.collectAsStateWithLifecycle()
    val activeBatteryLogs by viewModel.activeBatteryLogs.collectAsStateWithLifecycle()
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()
    val driveFilter by viewModel.driveFilter.collectAsStateWithLifecycle()
    val chargeTypeFilter by viewModel.chargeTypeFilter.collectAsStateWithLifecycle()
    val chargeLocationFilter by viewModel.chargeLocationFilter.collectAsStateWithLifecycle()
    val serverConfig by viewModel.serverConfig.collectAsStateWithLifecycle()
    val isSyncingApi by viewModel.isSyncingApi.collectAsStateWithLifecycle()
    val fleetConfig by viewModel.fleetConfig.collectAsStateWithLifecycle()
    val isSyncingFleet by viewModel.isSyncingFleet.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(VoltMateTab.DASHBOARD) }
    var showAddVehicle by remember { mutableStateOf(false) }
    var telemetryEditTarget by remember { mutableStateOf<Vehicle?>(null) }
    var showAddDrive by remember { mutableStateOf(false) }
    var showAddCharge by remember { mutableStateOf(false) }
    var showAddBatteryLog by remember { mutableStateOf(false) }
    var showAddGeofence by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (currentTab != VoltMateTab.DASHBOARD) {
        BackHandler {
            currentTab = VoltMateTab.DASHBOARD
        }
    }

    val vehicles = (vehiclesState as? UiState.Success)?.data.orEmpty()
    val geofences = (geofencesState as? UiState.Success)?.data.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianSurface,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = CarbonCard) {
                        VoltMateTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyanContainer,
                                    unselectedIconColor = SteelMuted,
                                    unselectedTextColor = SteelMuted
                                ),
                                modifier = Modifier.testTag("nav_${tab.routeId}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = CarbonCard,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(12.dp))
                        VoltMateTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyanContainer,
                                    unselectedIconColor = SteelMuted,
                                    unselectedTextColor = SteelMuted
                                ),
                                modifier = Modifier.testTag("rail_${tab.routeId}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize()
                    ) {
                        when (val state = vehiclesState) {
                            is UiState.Loading -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = ElectricCyan)
                                }
                            }
                            is UiState.Error -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "Erro ao sincronizar telemetria",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SteelMuted
                                        )
                                    }
                                }
                            }
                            is UiState.Success -> {
                                when (currentTab) {
                                    VoltMateTab.DASHBOARD -> DashboardScreen(
                                        vehicles = vehicles,
                                        activeVehicle = activeVehicle,
                                        analytics = analytics,
                                        serverConfig = serverConfig,
                                        fleetConfig = fleetConfig,
                                        isSyncingAny = isSyncingApi || isSyncingFleet,
                                        onSelectVehicle = viewModel::selectVehicle,
                                        onAddVehicleClick = { showAddVehicle = true },
                                        onEditTelemetryClick = { telemetryEditTarget = it },
                                        onQuickAddDrive = { showAddDrive = true },
                                        onQuickAddCharge = { showAddCharge = true },
                                        onQuickAddBatteryLog = { showAddBatteryLog = true },
                                        onSyncTelemetry = { viewModel.syncConfiguredTelemetry() }
                                    )
                                    VoltMateTab.DRIVES -> DrivesScreen(
                                        vehicle = activeVehicle,
                                        drives = activeDrives,
                                        selectedFilter = driveFilter,
                                        onSelectFilter = viewModel::setDriveFilter,
                                        onAddDriveClick = { showAddDrive = true },
                                        onDeleteDrive = viewModel::deleteDrive
                                    )
                                    VoltMateTab.CHARGES -> ChargesScreen(
                                        vehicle = activeVehicle,
                                        charges = activeCharges,
                                        selectedType = chargeTypeFilter,
                                        selectedLocation = chargeLocationFilter,
                                        onSelectType = viewModel::setChargeTypeFilter,
                                        onSelectLocation = viewModel::setChargeLocationFilter,
                                        onAddChargeClick = { showAddCharge = true },
                                        onDeleteCharge = viewModel::deleteCharge
                                    )
                                    VoltMateTab.BATTERY -> BatteryHealthScreen(
                                        vehicle = activeVehicle,
                                        logs = activeBatteryLogs,
                                        analytics = analytics,
                                        onAddLogClick = { showAddBatteryLog = true },
                                        onDeleteLog = viewModel::deleteBatteryLog
                                    )
                                    VoltMateTab.SETTINGS -> SettingsGeofencesScreen(
                                        userEmail = userEmail,
                                        userDisplayName = userDisplayName,
                                        isCloudAuthEnabled = useFirebase,
                                        vehicles = vehicles,
                                        geofences = geofences,
                                        serverConfig = serverConfig,
                                        isSyncingApi = isSyncingApi,
                                        fleetConfig = fleetConfig,
                                        isSyncingFleet = isSyncingFleet,
                                        onAddGeofenceClick = { showAddGeofence = true },
                                        onDeleteGeofence = viewModel::deleteGeofence,
                                        onAddVehicleClick = { showAddVehicle = true },
                                        onDeleteVehicle = viewModel::deleteVehicle,
                                        onSaveAndSyncServer = viewModel::saveServerConfigAndSync,
                                        onApplyPairingCode = viewModel::applyPairingCodeAndSync,
                                        onSaveAndSyncFleet = viewModel::saveFleetConfigAndSync,
                                        onSignOutClick = {
                                            if (useFirebase) {
                                                signOutVoltMate(
                                                    credentialManager = credentialManager,
                                                    scope = scope
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Entry & Telemetry Dialogs
    if (showAddVehicle) {
        AddVehicleDialog(
            onDismiss = { showAddVehicle = false },
            onConfirm = { newVehicle ->
                showAddVehicle = false
                viewModel.addVehicle(newVehicle)
            }
        )
    }

    telemetryEditTarget?.let { targetCar ->
        UpdateTelemetryDialog(
            vehicle = targetCar,
            onDismiss = { telemetryEditTarget = null },
            onConfirm = { soc, limit, range, odo, state, sw, inT, outT, sentry, climate, plugged ->
                telemetryEditTarget = null
                viewModel.updateVehicleTelemetry(
                    vehicle = targetCar,
                    batteryLevel = soc,
                    chargeLimitSoc = limit,
                    ratedRangeKm = range,
                    odometerKm = odo,
                    state = state,
                    softwareVersion = sw,
                    insideTempC = inT,
                    outsideTempC = outT,
                    sentryActive = sentry,
                    climateActive = climate,
                    pluggedIn = plugged
                )
            }
        )
    }

    if (showAddDrive && activeVehicle != null) {
        AddDriveDialog(
            vehicle = activeVehicle!!,
            avgCostPerKwh = analytics.avgCostPerKwh,
            onDismiss = { showAddDrive = false },
            onConfirm = { drive ->
                showAddDrive = false
                viewModel.addDrive(drive)
            }
        )
    }

    if (showAddCharge && activeVehicle != null) {
        AddChargeDialog(
            vehicle = activeVehicle!!,
            geofences = geofences,
            onDismiss = { showAddCharge = false },
            onConfirm = { charge ->
                showAddCharge = false
                viewModel.addCharge(charge)
            }
        )
    }

    if (showAddBatteryLog && activeVehicle != null) {
        AddBatteryLogDialog(
            vehicle = activeVehicle!!,
            onDismiss = { showAddBatteryLog = false },
            onConfirm = { log ->
                showAddBatteryLog = false
                viewModel.addBatteryLog(log)
            }
        )
    }

    if (showAddGeofence) {
        AddGeofenceDialog(
            onDismiss = { showAddGeofence = false },
            onConfirm = { gf ->
                showAddGeofence = false
                viewModel.addGeofence(gf)
            }
        )
    }
}
