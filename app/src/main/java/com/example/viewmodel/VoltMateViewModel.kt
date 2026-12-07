package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BatteryHealthLog
import com.example.data.ChargeSession
import com.example.data.ChargerType
import com.example.data.DriveSession
import com.example.data.Geofence
import com.example.data.ServerConfigStore
import com.example.data.TeslaFleetApiClient
import com.example.data.TeslaFleetConfig
import com.example.data.TeslaFleetRegion
import com.example.data.TeslaMateApiClient
import com.example.data.TeslaMateServerConfig
import com.example.data.UiState
import com.example.data.Vehicle
import com.example.data.VehicleState
import com.example.data.VoltMateRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FleetAnalytics(
    val totalDistanceKm: Double = 0.0,
    val totalDrivesCount: Int = 0,
    val avgEfficiencyWhKm: Double = 0.0,
    val efficiencyVsRatedPct: Double = 100.0,
    val totalEnergyChargedKwh: Double = 0.0,
    val totalEnergyBilledKwh: Double = 0.0,
    val avgChargingEfficiencyPct: Double = 100.0,
    val totalChargingCost: Double = 0.0,
    val avgCostPerKwh: Double = 0.0,
    val costPer100Km: Double = 0.0,
    val acEnergyKwh: Double = 0.0,
    val dcEnergyKwh: Double = 0.0,
    val superchargerEnergyKwh: Double = 0.0,
    val acRatioPct: Double = 100.0,
    val latestSohPct: Double = 100.0,
    val degradationPct: Double = 0.0,
    val lostRangeKm: Double = 0.0,
    val avgVampireDrainPctPerDay: Double = 0.0
)

enum class DriveFilter(val label: String) {
    ALL("Todas"),
    EFFICIENT("Eficientes (<155 Wh/km)"),
    LONG("Longas (>50 km)")
}

class VoltMateViewModel(
    private val repository: VoltMateRepository,
    private val serverConfigStore: ServerConfigStore,
    private val apiClient: TeslaMateApiClient,
    private val fleetApiClient: TeslaFleetApiClient,
    private val currentUserId: String,
    userDisplayName: String,
    userEmail: String?
) : ViewModel() {

    private val _selectedVehicleId = MutableStateFlow<String?>(null)
    val selectedVehicleId: StateFlow<String?> = _selectedVehicleId.asStateFlow()

    private val _driveFilter = MutableStateFlow(DriveFilter.ALL)
    val driveFilter: StateFlow<DriveFilter> = _driveFilter.asStateFlow()

    private val _chargeTypeFilter = MutableStateFlow<ChargerType?>(null)
    val chargeTypeFilter: StateFlow<ChargerType?> = _chargeTypeFilter.asStateFlow()

    private val _chargeLocationFilter = MutableStateFlow<String?>(null)
    val chargeLocationFilter: StateFlow<String?> = _chargeLocationFilter.asStateFlow()

    private val _isSyncingApi = MutableStateFlow(false)
    val isSyncingApi: StateFlow<Boolean> = _isSyncingApi.asStateFlow()

    private val _isSyncingFleet = MutableStateFlow(false)
    val isSyncingFleet: StateFlow<Boolean> = _isSyncingFleet.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(userDisplayName, userEmail)
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tag", rootError)
                emit(UiState.Error(rootError.message ?: "Erro ao carregar dados ($tag)"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val vehiclesState: StateFlow<UiState<List<Vehicle>>> =
        repository.observeVehicles(currentUserId)
            .map { list -> list.sortedBy { it.createdAt ?: Timestamp(0, 0) } }
            .toUiStateFlow("vehicles")

    val drivesState: StateFlow<UiState<List<DriveSession>>> =
        repository.observeDrives(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
            .toUiStateFlow("drives")

    val chargesState: StateFlow<UiState<List<ChargeSession>>> =
        repository.observeCharges(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
            .toUiStateFlow("charges")

    val batteryLogsState: StateFlow<UiState<List<BatteryHealthLog>>> =
        repository.observeBatteryLogs(currentUserId)
            .map { list -> list.sortedByDescending { it.odometerKm } }
            .toUiStateFlow("batteryLogs")

    val geofencesState: StateFlow<UiState<List<Geofence>>> =
        repository.observeGeofences(currentUserId)
            .map { list -> list.sortedBy { it.name.lowercase(Locale.getDefault()) } }
            .toUiStateFlow("geofences")

    val serverConfig: StateFlow<TeslaMateServerConfig> = serverConfigStore.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TeslaMateServerConfig())

    val fleetConfig: StateFlow<TeslaFleetConfig> = serverConfigStore.fleetConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TeslaFleetConfig())

    val activeVehicle: StateFlow<Vehicle?> = combine(vehiclesState, _selectedVehicleId) { state, selectedId ->
        val list = (state as? UiState.Success)?.data.orEmpty()
        list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeDrives: StateFlow<List<DriveSession>> = combine(drivesState, activeVehicle) { state, car ->
        val all = (state as? UiState.Success)?.data.orEmpty()
        if (car == null) all else all.filter { it.vehicleId == car.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeCharges: StateFlow<List<ChargeSession>> = combine(chargesState, activeVehicle) { state, car ->
        val all = (state as? UiState.Success)?.data.orEmpty()
        if (car == null) all else all.filter { it.vehicleId == car.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeBatteryLogs: StateFlow<List<BatteryHealthLog>> = combine(batteryLogsState, activeVehicle) { state, car ->
        val all = (state as? UiState.Success)?.data.orEmpty()
        if (car == null) all else all.filter { it.vehicleId == car.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val analytics: StateFlow<FleetAnalytics> = combine(
        activeVehicle,
        activeDrives,
        activeCharges,
        activeBatteryLogs
    ) { car, drives, charges, logs ->
        val totalDist = drives.sumOf { it.distanceKm }
        val totalDriveEnergy = drives.sumOf { it.energyUsedKwh }
        val avgEff = if (totalDist > 0.0 && totalDriveEnergy > 0.0) {
            (totalDriveEnergy * 1000.0) / totalDist
        } else if (drives.isNotEmpty()) {
            drives.map { it.efficiencyWhKm }.average()
        } else {
            car?.ratedEfficiencyWhKm ?: 0.0
        }

        val ratedEff = car?.ratedEfficiencyWhKm ?: 145.0
        val effVsRated = if (avgEff > 0.0) (ratedEff / avgEff * 100.0).coerceIn(40.0, 150.0) else 100.0

        val totalAdded = charges.sumOf { it.energyAddedKwh }
        val totalBilled = charges.sumOf { it.energyUsedKwh }
        val chargeEff = if (totalBilled > 0.0) (totalAdded / totalBilled * 100.0).coerceIn(50.0, 100.0) else 100.0
        val totalCost = charges.sumOf { it.totalCost }
        val avgCostKwh = if (totalBilled > 0.0) totalCost / totalBilled else 0.0
        val costPer100 = if (avgEff > 0.0 && avgCostKwh > 0.0) (avgEff / 10.0) * avgCostKwh else 0.0

        val acKwh = charges.filter { it.parsedChargerType == ChargerType.AC }.sumOf { it.energyAddedKwh }
        val dcKwh = charges.filter { it.parsedChargerType == ChargerType.DC }.sumOf { it.energyAddedKwh }
        val sucKwh = charges.filter { it.parsedChargerType == ChargerType.SUPERCHARGER }.sumOf { it.energyAddedKwh }
        val acRatio = if (totalAdded > 0.0) (acKwh / totalAdded * 100.0) else 100.0

        val latestLog = logs.maxByOrNull { it.odometerKm }
        val latestSoh = latestLog?.sohPercent ?: car?.sohPercent ?: 100.0
        val degradation = (100.0 - latestSoh).coerceAtLeast(0.0)
        val origRange = car?.originalRangeKm ?: 0.0
        val latestProjRange = latestLog?.projectedRangeKm ?: (origRange * (latestSoh / 100.0))
        val lostRange = (origRange - latestProjRange).coerceAtLeast(0.0)
        val avgVampire = if (logs.isNotEmpty()) logs.map { it.vampireDrainPctPerDay }.average() else 0.0

        FleetAnalytics(
            totalDistanceKm = totalDist,
            totalDrivesCount = drives.size,
            avgEfficiencyWhKm = avgEff,
            efficiencyVsRatedPct = effVsRated,
            totalEnergyChargedKwh = totalAdded,
            totalEnergyBilledKwh = totalBilled,
            avgChargingEfficiencyPct = chargeEff,
            totalChargingCost = totalCost,
            avgCostPerKwh = avgCostKwh,
            costPer100Km = costPer100,
            acEnergyKwh = acKwh,
            dcEnergyKwh = dcKwh,
            superchargerEnergyKwh = sucKwh,
            acRatioPct = acRatio,
            latestSohPct = latestSoh,
            degradationPct = degradation,
            lostRangeKm = lostRange,
            avgVampireDrainPctPerDay = avgVampire
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FleetAnalytics())

    fun selectVehicle(vehicleId: String) {
        _selectedVehicleId.value = vehicleId
    }

    fun setDriveFilter(filter: DriveFilter) {
        _driveFilter.value = filter
    }

    fun setChargeTypeFilter(type: ChargerType?) {
        _chargeTypeFilter.value = type
    }

    fun setChargeLocationFilter(location: String?) {
        _chargeLocationFilter.value = location
    }

    fun addVehicle(vehicle: Vehicle) {
        viewModelScope.launch {
            val res = repository.addVehicle(vehicle)
            res.onSuccess { newId ->
                _selectedVehicleId.value = newId
                _snackbarMessages.tryEmit("Veículo \"${vehicle.name}\" adicionado.")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Erro ao guardar veículo.")
            }
        }
    }

    fun updateVehicleTelemetry(
        vehicle: Vehicle,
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
    ) {
        viewModelScope.launch {
            val res = repository.updateVehicleTelemetry(
                vehicleId = vehicle.id,
                batteryLevel = batteryLevel,
                chargeLimitSoc = chargeLimitSoc,
                ratedRangeKm = ratedRangeKm,
                odometerKm = odometerKm,
                state = state,
                softwareVersion = softwareVersion,
                insideTempC = insideTempC,
                outsideTempC = outsideTempC,
                sentryActive = sentryActive,
                climateActive = climateActive,
                pluggedIn = pluggedIn
            )
            res.onSuccess {
                _snackbarMessages.tryEmit("Telemetria atualizada.")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Erro ao atualizar telemetria.")
            }
        }
    }

    fun deleteVehicle(vehicleId: String) {
        viewModelScope.launch {
            repository.deleteVehicle(vehicleId)
                .onSuccess { _snackbarMessages.tryEmit("Veículo removido.") }
                .onFailure { _snackbarMessages.tryEmit(it.localizedMessage ?: "Erro ao remover veículo.") }
        }
    }

    fun addDrive(drive: DriveSession) {
        viewModelScope.launch {
            val res = repository.addDrive(drive)
            res.onSuccess {
                // Also advance vehicle odometer & battery level if active
                activeVehicle.value?.takeIf { it.id == drive.vehicleId }?.let { car ->
                    val newOdo = car.odometerKm + drive.distanceKm
                    val newRange = (car.originalRangeKm * (car.sohPercent / 100.0) * (drive.endBattery / 100.0))
                    repository.updateVehicleTelemetry(
                        vehicleId = car.id,
                        batteryLevel = drive.endBattery,
                        chargeLimitSoc = car.chargeLimitSoc,
                        ratedRangeKm = newRange,
                        odometerKm = newOdo,
                        state = VehicleState.PARKED,
                        softwareVersion = car.softwareVersion,
                        insideTempC = car.insideTempC,
                        outsideTempC = drive.outsideTempC,
                        sentryActive = car.sentryActive,
                        climateActive = false,
                        pluggedIn = false
                    )
                }
                _snackbarMessages.tryEmit("Viagem registada com sucesso.")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Erro ao registar viagem.")
            }
        }
    }

    fun deleteDrive(driveId: String) {
        viewModelScope.launch {
            repository.deleteDrive(driveId)
                .onSuccess { _snackbarMessages.tryEmit("Viagem eliminada.") }
                .onFailure { _snackbarMessages.tryEmit(it.localizedMessage ?: "Erro ao eliminar viagem.") }
        }
    }

    fun addCharge(charge: ChargeSession) {
        viewModelScope.launch {
            val res = repository.addCharge(charge)
            res.onSuccess {
                activeVehicle.value?.takeIf { it.id == charge.vehicleId }?.let { car ->
                    val newRange = (car.originalRangeKm * (car.sohPercent / 100.0) * (charge.endBattery / 100.0))
                    repository.updateVehicleTelemetry(
                        vehicleId = car.id,
                        batteryLevel = charge.endBattery,
                        chargeLimitSoc = car.chargeLimitSoc,
                        ratedRangeKm = newRange,
                        odometerKm = car.odometerKm,
                        state = VehicleState.PARKED,
                        softwareVersion = car.softwareVersion,
                        insideTempC = car.insideTempC,
                        outsideTempC = charge.outsideTempC,
                        sentryActive = car.sentryActive,
                        climateActive = car.climateActive,
                        pluggedIn = true
                    )
                }
                _snackbarMessages.tryEmit("Carregamento registado.")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Erro ao registar carregamento.")
            }
        }
    }

    fun deleteCharge(chargeId: String) {
        viewModelScope.launch {
            repository.deleteCharge(chargeId)
                .onSuccess { _snackbarMessages.tryEmit("Carregamento eliminado.") }
                .onFailure { _snackbarMessages.tryEmit(it.localizedMessage ?: "Erro ao eliminar carregamento.") }
        }
    }

    fun addBatteryLog(log: BatteryHealthLog) {
        viewModelScope.launch {
            val res = repository.addBatteryLog(log)
            res.onSuccess {
                activeVehicle.value?.takeIf { it.id == log.vehicleId }?.let { car ->
                    repository.updateVehicleTelemetry(
                        vehicleId = car.id,
                        batteryLevel = car.batteryLevel,
                        chargeLimitSoc = car.chargeLimitSoc,
                        ratedRangeKm = (log.projectedRangeKm * (car.batteryLevel / 100.0)),
                        odometerKm = maxOf(car.odometerKm, log.odometerKm),
                        state = car.parsedState,
                        softwareVersion = car.softwareVersion,
                        insideTempC = car.insideTempC,
                        outsideTempC = car.outsideTempC,
                        sentryActive = car.sentryActive,
                        climateActive = car.climateActive,
                        pluggedIn = car.pluggedIn,
                        currentCapacityKwh = log.usableCapacityKwh
                    )
                }
                _snackbarMessages.tryEmit("Leitura de saúde da bateria guardada.")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Erro ao guardar leitura.")
            }
        }
    }

    fun deleteBatteryLog(logId: String) {
        viewModelScope.launch {
            repository.deleteBatteryLog(logId)
                .onSuccess { _snackbarMessages.tryEmit("Leitura removida.") }
                .onFailure { _snackbarMessages.tryEmit(it.localizedMessage ?: "Erro ao remover leitura.") }
        }
    }

    fun addGeofence(geofence: Geofence) {
        viewModelScope.launch {
            repository.addGeofence(geofence)
                .onSuccess { _snackbarMessages.tryEmit("Geofence \"${geofence.name}\" guardada.") }
                .onFailure { _snackbarMessages.tryEmit(it.localizedMessage ?: "Erro ao guardar geofence.") }
        }
    }

    fun deleteGeofence(geofenceId: String) {
        viewModelScope.launch {
            repository.deleteGeofence(geofenceId)
                .onSuccess { _snackbarMessages.tryEmit("Geofence removida.") }
                .onFailure { _snackbarMessages.tryEmit(it.localizedMessage ?: "Erro ao remover geofence.") }
        }
    }

    fun saveServerConfigAndSync(baseUrl: String, apiToken: String, carId: Int) {
        viewModelScope.launch {
            serverConfigStore.saveConfig(baseUrl, apiToken, carId)
            syncWithTeslaMateServer(TeslaMateServerConfig(baseUrl, apiToken, carId))
        }
    }

    fun syncWithTeslaMateServer(configOverride: TeslaMateServerConfig? = null) {
        val cfg = configOverride ?: serverConfig.value
        if (cfg.baseUrl.isBlank()) {
            _snackbarMessages.tryEmit("Configura o URL do teu servidor TeslaMateAPI em Definições.")
            return
        }
        viewModelScope.launch {
            _isSyncingApi.value = true
            try {
                val result = apiClient.fetchLiveTelemetry(cfg)
                result.onSuccess { sync ->
                    val car = activeVehicle.value
                    val status = sync.status
                    val nowLabel = SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date())
                    if (car != null && status != null) {
                        val mappedState = when (status.state?.lowercase(Locale.ROOT)) {
                            "asleep" -> VehicleState.ASLEEP
                            "driving" -> VehicleState.DRIVING
                            "charging" -> VehicleState.CHARGING
                            "online" -> VehicleState.ONLINE
                            else -> VehicleState.PARKED
                        }
                        repository.updateVehicleTelemetry(
                            vehicleId = car.id,
                            batteryLevel = status.batteryDetails?.batteryLevel ?: car.batteryLevel,
                            chargeLimitSoc = status.chargingDetails?.chargeLimitSoc ?: car.chargeLimitSoc,
                            ratedRangeKm = status.batteryDetails?.ratedBatteryRange ?: car.ratedRangeKm,
                            odometerKm = status.odometer ?: car.odometerKm,
                            state = mappedState,
                            softwareVersion = status.carVersions?.version ?: car.softwareVersion,
                            insideTempC = status.climateDetails?.insideTemp ?: car.insideTempC,
                            outsideTempC = status.climateDetails?.outsideTemp ?: car.outsideTempC,
                            sentryActive = status.carStatus?.sentryMode ?: car.sentryActive,
                            climateActive = status.climateDetails?.climateOn ?: car.climateActive,
                            pluggedIn = status.chargingDetails?.pluggedIn ?: car.pluggedIn
                        )
                    } else if (car == null && status != null) {
                        repository.addVehicle(
                            Vehicle(
                                name = status.displayName ?: "TeslaMate Car #${cfg.carId}",
                                model = "EV",
                                trim = "TeslaMateAPI Sync",
                                odometerKm = status.odometer ?: 0.0,
                                batteryLevel = status.batteryDetails?.batteryLevel ?: 80,
                                chargeLimitSoc = status.chargingDetails?.chargeLimitSoc ?: 80,
                                ratedRangeKm = status.batteryDetails?.ratedBatteryRange ?: 400.0,
                                state = VehicleState.fromRaw(status.state).name,
                                softwareVersion = status.carVersions?.version ?: "",
                                insideTempC = status.climateDetails?.insideTemp ?: 20.0,
                                outsideTempC = status.climateDetails?.outsideTemp ?: 18.0,
                                sentryActive = status.carStatus?.sentryMode ?: false,
                                climateActive = status.climateDetails?.climateOn ?: false,
                                pluggedIn = status.chargingDetails?.pluggedIn ?: false
                            )
                        )
                    }
                    serverConfigStore.updateLastSyncLabel(nowLabel)
                    _snackbarMessages.tryEmit(
                        "Sincronizado com TeslaMateAPI (${sync.recentDrives.size} viagens, ${sync.recentCharges.size} cargas lidas)."
                    )
                }.onFailure { err ->
                    _snackbarMessages.tryEmit(
                        "Falha na ligação TeslaMateAPI: ${err.localizedMessage ?: "verifica o URL e o token"}"
                    )
                }
            } finally {
                _isSyncingApi.value = false
            }
        }
    }

    fun saveFleetConfigAndSync(region: TeslaFleetRegion, accessToken: String, vehicleTag: String) {
        viewModelScope.launch {
            serverConfigStore.saveFleetConfig(region, accessToken, vehicleTag)
            syncWithTeslaFleetApi(TeslaFleetConfig(region, accessToken, vehicleTag))
        }
    }

    fun syncWithTeslaFleetApi(configOverride: TeslaFleetConfig? = null) {
        val cfg = configOverride ?: fleetConfig.value
        if (cfg.accessToken.isBlank()) {
            _snackbarMessages.tryEmit("Configura o Access Token da Tesla Fleet API em Config.")
            return
        }
        viewModelScope.launch {
            _isSyncingFleet.value = true
            try {
                val result = fleetApiClient.fetchLiveTelemetry(cfg)
                result.onSuccess { snap ->
                    val car = activeVehicle.value
                    val nowLabel = SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date())
                    if (car != null) {
                        repository.updateVehicleTelemetry(
                            vehicleId = car.id,
                            batteryLevel = snap.batteryLevel ?: car.batteryLevel,
                            chargeLimitSoc = snap.chargeLimitSoc ?: car.chargeLimitSoc,
                            ratedRangeKm = snap.ratedRangeKm ?: car.ratedRangeKm,
                            odometerKm = snap.odometerKm ?: car.odometerKm,
                            state = snap.state,
                            softwareVersion = snap.softwareVersion ?: car.softwareVersion,
                            insideTempC = snap.insideTempC ?: car.insideTempC,
                            outsideTempC = snap.outsideTempC ?: car.outsideTempC,
                            sentryActive = snap.sentryActive ?: car.sentryActive,
                            climateActive = snap.climateActive ?: car.climateActive,
                            pluggedIn = snap.pluggedIn ?: car.pluggedIn
                        )
                    } else {
                        repository.addVehicle(
                            Vehicle(
                                name = snap.displayName,
                                model = "Model 3",
                                trim = "Tesla Fleet API",
                                odometerKm = snap.odometerKm ?: 0.0,
                                batteryLevel = snap.batteryLevel ?: 80,
                                chargeLimitSoc = snap.chargeLimitSoc ?: 80,
                                ratedRangeKm = snap.ratedRangeKm ?: 400.0,
                                state = snap.state.name,
                                softwareVersion = snap.softwareVersion ?: "",
                                insideTempC = snap.insideTempC ?: 20.0,
                                outsideTempC = snap.outsideTempC ?: 18.0,
                                sentryActive = snap.sentryActive ?: false,
                                climateActive = snap.climateActive ?: false,
                                pluggedIn = snap.pluggedIn ?: false
                            )
                        )
                    }
                    serverConfigStore.updateFleetLastSyncLabel(nowLabel)
                    val note = if (snap.state == VehicleState.ASLEEP) {
                        "Tesla Fleet: ${snap.displayName} está a dormir."
                    } else {
                        "Tesla Fleet sincronizado (${snap.displayName} · ${snap.batteryLevel ?: "--"}%)."
                    }
                    _snackbarMessages.tryEmit(note)
                }.onFailure { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Falha na ligação Tesla Fleet API.")
                }
            } finally {
                _isSyncingFleet.value = false
            }
        }
    }

    fun syncConfiguredTelemetry() {
        when {
            serverConfig.value.baseUrl.isNotBlank() -> syncWithTeslaMateServer()
            fleetConfig.value.accessToken.isNotBlank() -> syncWithTeslaFleetApi()
            else -> _snackbarMessages.tryEmit("Configura o TeslaMateAPI ou Tesla Fleet API na aba Config.")
        }
    }

    private companion object {
        const val TAG = "VoltMateVM"
    }
}
