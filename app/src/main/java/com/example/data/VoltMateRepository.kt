package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

interface TelemetryRepository {
    fun observeVehicles(userId: String): Flow<List<Vehicle>>
    fun observeDrives(userId: String): Flow<List<DriveSession>>
    fun observeCharges(userId: String): Flow<List<ChargeSession>>
    fun observeBatteryLogs(userId: String): Flow<List<BatteryHealthLog>>
    fun observeGeofences(userId: String): Flow<List<Geofence>>

    suspend fun ensureUserProfile(displayName: String, email: String?): Result<Unit>
    suspend fun addVehicle(vehicle: Vehicle): Result<String>
    suspend fun updateVehicleTelemetry(
        vehicleId: String,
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
        pluggedIn: Boolean,
        currentCapacityKwh: Double? = null
    ): Result<Unit>
    suspend fun deleteVehicle(vehicleId: String): Result<Unit>
    suspend fun addDrive(drive: DriveSession): Result<Unit>
    suspend fun deleteDrive(driveId: String): Result<Unit>
    suspend fun addCharge(charge: ChargeSession): Result<Unit>
    suspend fun deleteCharge(chargeId: String): Result<Unit>
    suspend fun addBatteryLog(log: BatteryHealthLog): Result<Unit>
    suspend fun deleteBatteryLog(logId: String): Result<Unit>
    suspend fun addGeofence(geofence: Geofence): Result<Unit>
    suspend fun deleteGeofence(geofenceId: String): Result<Unit>
}

class VoltMateRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : TelemetryRepository {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("É necessário iniciar sessão com Google para aceder à base de dados.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeSubcollection(
        uid: String,
        subcollection: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid) { "Sessão de utilizador alterada." }
        val path = "users/$uid/$subcollection"
        emitAll(
            userDoc(uid).collection(subcollection)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeVehicles(userId: String): Flow<List<Vehicle>> =
        observeSubcollection(userId, "vehicles", Vehicle::class.java)

    override fun observeDrives(userId: String): Flow<List<DriveSession>> =
        observeSubcollection(userId, "drives", DriveSession::class.java)

    override fun observeCharges(userId: String): Flow<List<ChargeSession>> =
        observeSubcollection(userId, "charges", ChargeSession::class.java)

    override fun observeBatteryLogs(userId: String): Flow<List<BatteryHealthLog>> =
        observeSubcollection(userId, "batteryLogs", BatteryHealthLog::class.java)

    override fun observeGeofences(userId: String): Flow<List<Geofence>> =
        observeSubcollection(userId, "geofences", Geofence::class.java)

    override suspend fun ensureUserProfile(displayName: String, email: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Condutor EV" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email?.trim()?.take(120),
                    "currency" to "EUR",
                    "distanceUnit" to "km",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun addVehicle(vehicle: Vehicle): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vehicles"
        return try {
            val uid = requireUserId()
            val name = vehicle.name.trim().take(60)
            val model = vehicle.model.trim().take(60)
            require(name.isNotEmpty() && model.isNotEmpty()) { "Indica o nome e o modelo do veículo." }
            val ref = userDoc(uid).collection("vehicles").document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "name" to name,
                "model" to model,
                "trim" to vehicle.trim.trim().take(60),
                "originalCapacityKwh" to vehicle.originalCapacityKwh.coerceIn(10.0, 300.0),
                "currentCapacityKwh" to vehicle.currentCapacityKwh.coerceIn(5.0, 300.0),
                "originalRangeKm" to vehicle.originalRangeKm.coerceIn(50.0, 2000.0),
                "ratedEfficiencyWhKm" to vehicle.ratedEfficiencyWhKm.coerceIn(50.0, 500.0),
                "odometerKm" to vehicle.odometerKm.coerceIn(0.0, 2000000.0),
                "batteryLevel" to vehicle.batteryLevel.coerceIn(0, 100),
                "chargeLimitSoc" to vehicle.chargeLimitSoc.coerceIn(50, 100),
                "ratedRangeKm" to vehicle.ratedRangeKm.coerceIn(0.0, 2000.0),
                "state" to VehicleState.fromRaw(vehicle.state).name,
                "softwareVersion" to vehicle.softwareVersion.trim().take(40),
                "insideTempC" to vehicle.insideTempC.coerceIn(-40.0, 80.0),
                "outsideTempC" to vehicle.outsideTempC.coerceIn(-50.0, 70.0),
                "sentryActive" to vehicle.sentryActive,
                "climateActive" to vehicle.climateActive,
                "pluggedIn" to vehicle.pluggedIn,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateVehicleTelemetry(
        vehicleId: String,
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
        pluggedIn: Boolean,
        currentCapacityKwh: Double?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vehicles/$vehicleId"
        return try {
            val uid = requireUserId()
            require(vehicleId.isNotBlank()) { "ID de veículo inválido." }
            val ref = userDoc(uid).collection("vehicles").document(vehicleId)
            docPath = ref.path
            val updates = mutableMapOf<String, Any>(
                "batteryLevel" to batteryLevel.coerceIn(0, 100),
                "chargeLimitSoc" to chargeLimitSoc.coerceIn(50, 100),
                "ratedRangeKm" to ratedRangeKm.coerceIn(0.0, 2000.0),
                "odometerKm" to odometerKm.coerceIn(0.0, 2000000.0),
                "state" to state.name,
                "softwareVersion" to softwareVersion.trim().take(40),
                "insideTempC" to insideTempC.coerceIn(-40.0, 80.0),
                "outsideTempC" to outsideTempC.coerceIn(-50.0, 70.0),
                "sentryActive" to sentryActive,
                "climateActive" to climateActive,
                "pluggedIn" to pluggedIn,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (currentCapacityKwh != null) {
                updates["currentCapacityKwh"] = currentCapacityKwh.coerceIn(5.0, 300.0)
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteVehicle(vehicleId: String): Result<Unit> =
        deleteSubdoc("vehicles", vehicleId)

    override suspend fun addDrive(drive: DriveSession): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/drives"
        return try {
            val uid = requireUserId()
            val start = drive.startAddress.trim().take(120)
            val end = drive.endAddress.trim().take(120)
            require(drive.vehicleId.isNotBlank()) { "Seleciona um veículo primeiro." }
            require(start.isNotEmpty() && end.isNotEmpty()) { "Indica origem e destino." }
            require(drive.distanceKm > 0.0) { "A distância deve ser superior a 0 km." }

            val ref = userDoc(uid).collection("drives").document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "vehicleId" to drive.vehicleId.take(128),
                "startAddress" to start,
                "endAddress" to end,
                "dateLabel" to drive.dateLabel.trim().ifBlank { "Hoje" }.take(40),
                "distanceKm" to drive.distanceKm.coerceIn(0.1, 5000.0),
                "durationMin" to drive.durationMin.coerceIn(1, 10000),
                "startBattery" to drive.startBattery.coerceIn(0, 100),
                "endBattery" to drive.endBattery.coerceIn(0, 100),
                "energyUsedKwh" to drive.energyUsedKwh.coerceIn(0.0, 500.0),
                "efficiencyWhKm" to drive.efficiencyWhKm.coerceIn(0.0, 1000.0),
                "avgSpeedKmh" to drive.avgSpeedKmh.coerceIn(0.0, 350.0),
                "maxSpeedKmh" to drive.maxSpeedKmh.coerceIn(0.0, 400.0),
                "outsideTempC" to drive.outsideTempC.coerceIn(-50.0, 70.0),
                "elevationGainM" to drive.elevationGainM.coerceIn(-5000, 10000),
                "estimatedCost" to drive.estimatedCost.coerceIn(0.0, 10000.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteDrive(driveId: String): Result<Unit> =
        deleteSubdoc("drives", driveId)

    override suspend fun addCharge(charge: ChargeSession): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/charges"
        return try {
            val uid = requireUserId()
            val loc = charge.locationName.trim().take(100)
            require(charge.vehicleId.isNotBlank()) { "Seleciona um veículo primeiro." }
            require(loc.isNotEmpty()) { "Indica o local de carregamento." }
            require(charge.energyAddedKwh > 0.0) { "A energia adicionada deve ser superior a 0 kWh." }

            val ref = userDoc(uid).collection("charges").document()
            docPath = ref.path
            val safeAdded = charge.energyAddedKwh.coerceIn(0.1, 500.0)
            val safeUsed = charge.energyUsedKwh.coerceAtLeast(safeAdded).coerceIn(0.1, 600.0)
            val payload = mapOf(
                "userId" to uid,
                "vehicleId" to charge.vehicleId.take(128),
                "locationName" to loc,
                "dateLabel" to charge.dateLabel.trim().ifBlank { "Hoje" }.take(40),
                "chargerType" to ChargerType.fromRaw(charge.chargerType).name,
                "startBattery" to charge.startBattery.coerceIn(0, 100),
                "endBattery" to charge.endBattery.coerceIn(0, 100),
                "energyAddedKwh" to safeAdded,
                "energyUsedKwh" to safeUsed,
                "peakPowerKw" to charge.peakPowerKw.coerceIn(0.5, 1000.0),
                "durationMin" to charge.durationMin.coerceIn(1, 10000),
                "costPerKwh" to charge.costPerKwh.coerceIn(0.0, 20.0),
                "totalCost" to charge.totalCost.coerceIn(0.0, 10000.0),
                "outsideTempC" to charge.outsideTempC.coerceIn(-50.0, 70.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteCharge(chargeId: String): Result<Unit> =
        deleteSubdoc("charges", chargeId)

    override suspend fun addBatteryLog(log: BatteryHealthLog): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/batteryLogs"
        return try {
            val uid = requireUserId()
            require(log.vehicleId.isNotBlank()) { "Seleciona um veículo primeiro." }
            val ref = userDoc(uid).collection("batteryLogs").document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "vehicleId" to log.vehicleId.take(128),
                "dateLabel" to log.dateLabel.trim().ifBlank { "Hoje" }.take(40),
                "odometerKm" to log.odometerKm.coerceIn(0.0, 2000000.0),
                "usableCapacityKwh" to log.usableCapacityKwh.coerceIn(1.0, 300.0),
                "projectedRangeKm" to log.projectedRangeKm.coerceIn(10.0, 2000.0),
                "sohPercent" to log.sohPercent.coerceIn(1.0, 105.0),
                "vampireDrainPctPerDay" to log.vampireDrainPctPerDay.coerceIn(0.0, 50.0),
                "notes" to log.notes.trim().take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteBatteryLog(logId: String): Result<Unit> =
        deleteSubdoc("batteryLogs", logId)

    override suspend fun addGeofence(geofence: Geofence): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/geofences"
        return try {
            val uid = requireUserId()
            val name = geofence.name.trim().take(80)
            require(name.isNotEmpty()) { "Indica o nome da geofence." }
            val ref = userDoc(uid).collection("geofences").document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "name" to name,
                "category" to GeofenceCategory.fromRaw(geofence.category).name,
                "costPerKwh" to geofence.costPerKwh.coerceIn(0.0, 20.0),
                "fixedFee" to geofence.fixedFee.coerceIn(0.0, 100.0),
                "radiusMeters" to geofence.radiusMeters.coerceIn(10, 5000),
                "address" to geofence.address.trim().take(160),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteGeofence(geofenceId: String): Result<Unit> =
        deleteSubdoc("geofences", geofenceId)

    private suspend fun deleteSubdoc(subcollection: String, docId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$subcollection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "ID inválido." }
            val ref = userDoc(uid).collection(subcollection).document(docId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}

/**
 * Fallback repository used ONLY when an APK was compiled in CI without google-services.json
 * (so FirebaseApp is not initialized). Prevents startup crashes and allows full use with the
 * TM3voltmate Windows Server Internet Bridge / Direct Port and Tesla Fleet API.
 */
class LocalBridgeTelemetryRepository(context: Context) : TelemetryRepository {
    private val storeFile = File(context.applicationContext.filesDir, "tm3voltmate_local_store.json")
    private val vehiclesFlow = MutableStateFlow<List<Vehicle>>(emptyList())
    private val drivesFlow = MutableStateFlow<List<DriveSession>>(emptyList())
    private val chargesFlow = MutableStateFlow<List<ChargeSession>>(emptyList())
    private val batteryLogsFlow = MutableStateFlow<List<BatteryHealthLog>>(emptyList())
    private val geofencesFlow = MutableStateFlow<List<Geofence>>(emptyList())

    init {
        loadFromDisk()
    }

    override fun observeVehicles(userId: String): Flow<List<Vehicle>> = vehiclesFlow.asStateFlow()
    override fun observeDrives(userId: String): Flow<List<DriveSession>> = drivesFlow.asStateFlow()
    override fun observeCharges(userId: String): Flow<List<ChargeSession>> = chargesFlow.asStateFlow()
    override fun observeBatteryLogs(userId: String): Flow<List<BatteryHealthLog>> = batteryLogsFlow.asStateFlow()
    override fun observeGeofences(userId: String): Flow<List<Geofence>> = geofencesFlow.asStateFlow()

    override suspend fun ensureUserProfile(displayName: String, email: String?): Result<Unit> = Result.success(Unit)

    override suspend fun addVehicle(vehicle: Vehicle): Result<String> = runCatching {
        val id = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val item = vehicle.copy(id = id, userId = "local", createdAt = now, updatedAt = now)
        vehiclesFlow.value = vehiclesFlow.value + item
        persistToDisk()
        id
    }

    override suspend fun updateVehicleTelemetry(
        vehicleId: String,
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
        pluggedIn: Boolean,
        currentCapacityKwh: Double?
    ): Result<Unit> = runCatching {
        vehiclesFlow.value = vehiclesFlow.value.map { car ->
            if (car.id == vehicleId) {
                car.copy(
                    batteryLevel = batteryLevel.coerceIn(0, 100),
                    chargeLimitSoc = chargeLimitSoc.coerceIn(50, 100),
                    ratedRangeKm = ratedRangeKm.coerceIn(0.0, 2000.0),
                    odometerKm = odometerKm.coerceIn(0.0, 2000000.0),
                    state = state.name,
                    softwareVersion = softwareVersion.trim().take(40),
                    insideTempC = insideTempC.coerceIn(-40.0, 80.0),
                    outsideTempC = outsideTempC.coerceIn(-50.0, 70.0),
                    sentryActive = sentryActive,
                    climateActive = climateActive,
                    pluggedIn = pluggedIn,
                    currentCapacityKwh = currentCapacityKwh?.coerceIn(5.0, 300.0) ?: car.currentCapacityKwh,
                    updatedAt = Timestamp.now()
                )
            } else car
        }
        persistToDisk()
    }

    override suspend fun deleteVehicle(vehicleId: String): Result<Unit> = runCatching {
        vehiclesFlow.value = vehiclesFlow.value.filterNot { it.id == vehicleId }
        persistToDisk()
    }

    override suspend fun addDrive(drive: DriveSession): Result<Unit> = runCatching {
        val now = Timestamp.now()
        val item = drive.copy(id = UUID.randomUUID().toString(), userId = "local", createdAt = now, updatedAt = now)
        drivesFlow.value = listOf(item) + drivesFlow.value
        persistToDisk()
    }

    override suspend fun deleteDrive(driveId: String): Result<Unit> = runCatching {
        drivesFlow.value = drivesFlow.value.filterNot { it.id == driveId }
        persistToDisk()
    }

    override suspend fun addCharge(charge: ChargeSession): Result<Unit> = runCatching {
        val now = Timestamp.now()
        val item = charge.copy(id = UUID.randomUUID().toString(), userId = "local", createdAt = now, updatedAt = now)
        chargesFlow.value = listOf(item) + chargesFlow.value
        persistToDisk()
    }

    override suspend fun deleteCharge(chargeId: String): Result<Unit> = runCatching {
        chargesFlow.value = chargesFlow.value.filterNot { it.id == chargeId }
        persistToDisk()
    }

    override suspend fun addBatteryLog(log: BatteryHealthLog): Result<Unit> = runCatching {
        val now = Timestamp.now()
        val item = log.copy(id = UUID.randomUUID().toString(), userId = "local", createdAt = now, updatedAt = now)
        batteryLogsFlow.value = listOf(item) + batteryLogsFlow.value
        persistToDisk()
    }

    override suspend fun deleteBatteryLog(logId: String): Result<Unit> = runCatching {
        batteryLogsFlow.value = batteryLogsFlow.value.filterNot { it.id == logId }
        persistToDisk()
    }

    override suspend fun addGeofence(geofence: Geofence): Result<Unit> = runCatching {
        val now = Timestamp.now()
        val item = geofence.copy(id = UUID.randomUUID().toString(), userId = "local", createdAt = now, updatedAt = now)
        geofencesFlow.value = geofencesFlow.value + item
        persistToDisk()
    }

    override suspend fun deleteGeofence(geofenceId: String): Result<Unit> = runCatching {
        geofencesFlow.value = geofencesFlow.value.filterNot { it.id == geofenceId }
        persistToDisk()
    }

    private fun loadFromDisk() {
        try {
            if (!storeFile.exists()) return
            val root = JSONObject(storeFile.readText())

            root.optJSONArray("vehicles")?.let { arr ->
                val list = mutableListOf<Vehicle>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list += Vehicle(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        userId = "local",
                        name = o.optString("name", "Model 3"),
                        model = o.optString("model", "Model 3"),
                        trim = o.optString("trim", ""),
                        originalCapacityKwh = o.optDouble("originalCapacityKwh", 75.0),
                        currentCapacityKwh = o.optDouble("currentCapacityKwh", 75.0),
                        originalRangeKm = o.optDouble("originalRangeKm", 560.0),
                        ratedEfficiencyWhKm = o.optDouble("ratedEfficiencyWhKm", 138.0),
                        odometerKm = o.optDouble("odometerKm", 0.0),
                        batteryLevel = o.optInt("batteryLevel", 80),
                        chargeLimitSoc = o.optInt("chargeLimitSoc", 80),
                        ratedRangeKm = o.optDouble("ratedRangeKm", 440.0),
                        state = o.optString("state", VehicleState.PARKED.name),
                        softwareVersion = o.optString("softwareVersion", ""),
                        insideTempC = o.optDouble("insideTempC", 21.0),
                        outsideTempC = o.optDouble("outsideTempC", 18.0),
                        sentryActive = o.optBoolean("sentryActive", false),
                        climateActive = o.optBoolean("climateActive", false),
                        pluggedIn = o.optBoolean("pluggedIn", false)
                    )
                }
                vehiclesFlow.value = list
            }

            root.optJSONArray("drives")?.let { arr ->
                val list = mutableListOf<DriveSession>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list += DriveSession(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        userId = "local",
                        vehicleId = o.optString("vehicleId"),
                        startAddress = o.optString("startAddress"),
                        endAddress = o.optString("endAddress"),
                        dateLabel = o.optString("dateLabel"),
                        distanceKm = o.optDouble("distanceKm", 0.0),
                        durationMin = o.optInt("durationMin", 1),
                        startBattery = o.optInt("startBattery", 80),
                        endBattery = o.optInt("endBattery", 70),
                        energyUsedKwh = o.optDouble("energyUsedKwh", 0.0),
                        efficiencyWhKm = o.optDouble("efficiencyWhKm", 145.0),
                        avgSpeedKmh = o.optDouble("avgSpeedKmh", 0.0),
                        maxSpeedKmh = o.optDouble("maxSpeedKmh", 0.0),
                        outsideTempC = o.optDouble("outsideTempC", 18.0),
                        elevationGainM = o.optInt("elevationGainM", 0),
                        estimatedCost = o.optDouble("estimatedCost", 0.0)
                    )
                }
                drivesFlow.value = list
            }

            root.optJSONArray("charges")?.let { arr ->
                val list = mutableListOf<ChargeSession>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list += ChargeSession(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        userId = "local",
                        vehicleId = o.optString("vehicleId"),
                        locationName = o.optString("locationName"),
                        dateLabel = o.optString("dateLabel"),
                        chargerType = o.optString("chargerType", ChargerType.AC.name),
                        startBattery = o.optInt("startBattery", 20),
                        endBattery = o.optInt("endBattery", 80),
                        energyAddedKwh = o.optDouble("energyAddedKwh", 0.0),
                        energyUsedKwh = o.optDouble("energyUsedKwh", 0.0),
                        peakPowerKw = o.optDouble("peakPowerKw", 11.0),
                        durationMin = o.optInt("durationMin", 30),
                        costPerKwh = o.optDouble("costPerKwh", 0.16),
                        totalCost = o.optDouble("totalCost", 0.0),
                        outsideTempC = o.optDouble("outsideTempC", 18.0)
                    )
                }
                chargesFlow.value = list
            }

            root.optJSONArray("batteryLogs")?.let { arr ->
                val list = mutableListOf<BatteryHealthLog>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list += BatteryHealthLog(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        userId = "local",
                        vehicleId = o.optString("vehicleId"),
                        dateLabel = o.optString("dateLabel"),
                        odometerKm = o.optDouble("odometerKm", 0.0),
                        usableCapacityKwh = o.optDouble("usableCapacityKwh", 75.0),
                        projectedRangeKm = o.optDouble("projectedRangeKm", 540.0),
                        sohPercent = o.optDouble("sohPercent", 100.0),
                        vampireDrainPctPerDay = o.optDouble("vampireDrainPctPerDay", 0.5),
                        notes = o.optString("notes", "")
                    )
                }
                batteryLogsFlow.value = list
            }

            root.optJSONArray("geofences")?.let { arr ->
                val list = mutableListOf<Geofence>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list += Geofence(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        userId = "local",
                        name = o.optString("name"),
                        category = o.optString("category", GeofenceCategory.HOME.name),
                        costPerKwh = o.optDouble("costPerKwh", 0.16),
                        fixedFee = o.optDouble("fixedFee", 0.0),
                        radiusMeters = o.optInt("radiusMeters", 50),
                        address = o.optString("address", "")
                    )
                }
                geofencesFlow.value = list
            }
        } catch (e: Exception) {
            Log.w("LocalBridgeRepo", "Failed to load local store: ${e.message}")
        }
    }

    private suspend fun persistToDisk() = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject()
            root.put("vehicles", JSONArray().apply {
                vehiclesFlow.value.forEach { v ->
                    put(JSONObject().apply {
                        put("id", v.id)
                        put("name", v.name)
                        put("model", v.model)
                        put("trim", v.trim)
                        put("originalCapacityKwh", v.originalCapacityKwh)
                        put("currentCapacityKwh", v.currentCapacityKwh)
                        put("originalRangeKm", v.originalRangeKm)
                        put("ratedEfficiencyWhKm", v.ratedEfficiencyWhKm)
                        put("odometerKm", v.odometerKm)
                        put("batteryLevel", v.batteryLevel)
                        put("chargeLimitSoc", v.chargeLimitSoc)
                        put("ratedRangeKm", v.ratedRangeKm)
                        put("state", v.state)
                        put("softwareVersion", v.softwareVersion)
                        put("insideTempC", v.insideTempC)
                        put("outsideTempC", v.outsideTempC)
                        put("sentryActive", v.sentryActive)
                        put("climateActive", v.climateActive)
                        put("pluggedIn", v.pluggedIn)
                    })
                }
            })
            root.put("drives", JSONArray().apply {
                drivesFlow.value.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("vehicleId", d.vehicleId)
                        put("startAddress", d.startAddress)
                        put("endAddress", d.endAddress)
                        put("dateLabel", d.dateLabel)
                        put("distanceKm", d.distanceKm)
                        put("durationMin", d.durationMin)
                        put("startBattery", d.startBattery)
                        put("endBattery", d.endBattery)
                        put("energyUsedKwh", d.energyUsedKwh)
                        put("efficiencyWhKm", d.efficiencyWhKm)
                        put("avgSpeedKmh", d.avgSpeedKmh)
                        put("maxSpeedKmh", d.maxSpeedKmh)
                        put("outsideTempC", d.outsideTempC)
                        put("elevationGainM", d.elevationGainM)
                        put("estimatedCost", d.estimatedCost)
                    })
                }
            })
            root.put("charges", JSONArray().apply {
                chargesFlow.value.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("vehicleId", c.vehicleId)
                        put("locationName", c.locationName)
                        put("dateLabel", c.dateLabel)
                        put("chargerType", c.chargerType)
                        put("startBattery", c.startBattery)
                        put("endBattery", c.endBattery)
                        put("energyAddedKwh", c.energyAddedKwh)
                        put("energyUsedKwh", c.energyUsedKwh)
                        put("peakPowerKw", c.peakPowerKw)
                        put("durationMin", c.durationMin)
                        put("costPerKwh", c.costPerKwh)
                        put("totalCost", c.totalCost)
                        put("outsideTempC", c.outsideTempC)
                    })
                }
            })
            root.put("batteryLogs", JSONArray().apply {
                batteryLogsFlow.value.forEach { b ->
                    put(JSONObject().apply {
                        put("id", b.id)
                        put("vehicleId", b.vehicleId)
                        put("dateLabel", b.dateLabel)
                        put("odometerKm", b.odometerKm)
                        put("usableCapacityKwh", b.usableCapacityKwh)
                        put("projectedRangeKm", b.projectedRangeKm)
                        put("sohPercent", b.sohPercent)
                        put("vampireDrainPctPerDay", b.vampireDrainPctPerDay)
                        put("notes", b.notes)
                    })
                }
            })
            root.put("geofences", JSONArray().apply {
                geofencesFlow.value.forEach { g ->
                    put(JSONObject().apply {
                        put("id", g.id)
                        put("name", g.name)
                        put("category", g.category)
                        put("costPerKwh", g.costPerKwh)
                        put("fixedFee", g.fixedFee)
                        put("radiusMeters", g.radiusMeters)
                        put("address", g.address)
                    })
                }
            })
            storeFile.writeText(root.toString())
        } catch (e: Exception) {
            Log.w("LocalBridgeRepo", "Failed to save local store: ${e.message}")
        }
    }
}
