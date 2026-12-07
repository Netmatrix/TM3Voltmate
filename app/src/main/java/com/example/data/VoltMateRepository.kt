package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VoltMateRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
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

    fun observeVehicles(userId: String): Flow<List<Vehicle>> =
        observeSubcollection(userId, "vehicles", Vehicle::class.java)

    fun observeDrives(userId: String): Flow<List<DriveSession>> =
        observeSubcollection(userId, "drives", DriveSession::class.java)

    fun observeCharges(userId: String): Flow<List<ChargeSession>> =
        observeSubcollection(userId, "charges", ChargeSession::class.java)

    fun observeBatteryLogs(userId: String): Flow<List<BatteryHealthLog>> =
        observeSubcollection(userId, "batteryLogs", BatteryHealthLog::class.java)

    fun observeGeofences(userId: String): Flow<List<Geofence>> =
        observeSubcollection(userId, "geofences", Geofence::class.java)

    suspend fun ensureUserProfile(displayName: String, email: String?): Result<Unit> {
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

    suspend fun addVehicle(vehicle: Vehicle): Result<String> {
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

    suspend fun deleteVehicle(vehicleId: String): Result<Unit> =
        deleteSubdoc("vehicles", vehicleId)

    suspend fun addDrive(drive: DriveSession): Result<Unit> {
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

    suspend fun deleteDrive(driveId: String): Result<Unit> =
        deleteSubdoc("drives", driveId)

    suspend fun addCharge(charge: ChargeSession): Result<Unit> {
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

    suspend fun deleteCharge(chargeId: String): Result<Unit> =
        deleteSubdoc("charges", chargeId)

    suspend fun addBatteryLog(log: BatteryHealthLog): Result<Unit> {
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

    suspend fun deleteBatteryLog(logId: String): Result<Unit> =
        deleteSubdoc("batteryLogs", logId)

    suspend fun addGeofence(geofence: Geofence): Result<Unit> {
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

    suspend fun deleteGeofence(geofenceId: String): Result<Unit> =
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
