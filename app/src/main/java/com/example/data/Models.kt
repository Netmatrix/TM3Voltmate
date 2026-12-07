package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class VehicleState(val labelPt: String) {
    PARKED("Estacionado"),
    ASLEEP("A Dormir"),
    DRIVING("Em Condução"),
    CHARGING("A Carregar"),
    ONLINE("Online");

    companion object {
        fun fromRaw(raw: String?): VehicleState =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PARKED
    }
}

enum class ChargerType(val labelPt: String) {
    AC("AC"),
    DC("DC Rápido"),
    SUPERCHARGER("Supercharger");

    companion object {
        fun fromRaw(raw: String?): ChargerType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AC
    }
}

enum class GeofenceCategory(val labelPt: String) {
    HOME("Casa"),
    WORK("Trabalho"),
    SUPERCHARGER("Supercharger"),
    PUBLIC("Posto Público"),
    OTHER("Outro");

    companion object {
        fun fromRaw(raw: String?): GeofenceCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val currency: String = "EUR",
    val distanceUnit: String = "km",
    val activeVehicleId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Vehicle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val model: String = "Model 3",
    val trim: String = "Long Range AWD",
    val originalCapacityKwh: Double = 75.0,
    val currentCapacityKwh: Double = 75.0,
    val originalRangeKm: Double = 560.0,
    val ratedEfficiencyWhKm: Double = 138.0,
    val odometerKm: Double = 0.0,
    val batteryLevel: Int = 80,
    val chargeLimitSoc: Int = 80,
    val ratedRangeKm: Double = 448.0,
    val state: String = VehicleState.PARKED.name,
    val softwareVersion: String = "2026.2.6",
    val insideTempC: Double = 21.0,
    val outsideTempC: Double = 18.0,
    val sentryActive: Boolean = false,
    val climateActive: Boolean = false,
    val pluggedIn: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedState: VehicleState get() = VehicleState.fromRaw(state)
    val sohPercent: Double
        get() = if (originalCapacityKwh > 0.0) {
            ((currentCapacityKwh / originalCapacityKwh) * 100.0).coerceIn(0.0, 105.0)
        } else 100.0
    val degradationPercent: Double get() = (100.0 - sohPercent).coerceAtLeast(0.0)
    val remainingKwh: Double get() = currentCapacityKwh * (batteryLevel / 100.0)
}

@Keep
@IgnoreExtraProperties
data class DriveSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val startAddress: String = "",
    val endAddress: String = "",
    val dateLabel: String = "",
    val distanceKm: Double = 0.0,
    val durationMin: Int = 1,
    val startBattery: Int = 80,
    val endBattery: Int = 70,
    val energyUsedKwh: Double = 0.0,
    val efficiencyWhKm: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val outsideTempC: Double = 18.0,
    val elevationGainM: Int = 0,
    val estimatedCost: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val socDelta: Int get() = (startBattery - endBattery).coerceAtLeast(0)
}

@Keep
@IgnoreExtraProperties
data class ChargeSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val locationName: String = "",
    val dateLabel: String = "",
    val chargerType: String = ChargerType.AC.name,
    val startBattery: Int = 20,
    val endBattery: Int = 80,
    val energyAddedKwh: Double = 0.0,
    val energyUsedKwh: Double = 0.0,
    val peakPowerKw: Double = 11.0,
    val durationMin: Int = 60,
    val costPerKwh: Double = 0.0,
    val totalCost: Double = 0.0,
    val outsideTempC: Double = 18.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedChargerType: ChargerType get() = ChargerType.fromRaw(chargerType)
    val chargingEfficiencyPct: Double
        get() = if (energyUsedKwh > 0.0) {
            ((energyAddedKwh / energyUsedKwh) * 100.0).coerceIn(0.0, 100.0)
        } else 100.0
    val socGained: Int get() = (endBattery - startBattery).coerceAtLeast(0)
}

@Keep
@IgnoreExtraProperties
data class BatteryHealthLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val dateLabel: String = "",
    val odometerKm: Double = 0.0,
    val usableCapacityKwh: Double = 75.0,
    val projectedRangeKm: Double = 540.0,
    val sohPercent: Double = 100.0,
    val vampireDrainPctPerDay: Double = 0.5,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Geofence(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = GeofenceCategory.HOME.name,
    val costPerKwh: Double = 0.16,
    val fixedFee: Double = 0.0,
    val radiusMeters: Int = 50,
    val address: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: GeofenceCategory get() = GeofenceCategory.fromRaw(category)
}

data class TeslaMateServerConfig(
    val baseUrl: String = "",
    val apiToken: String = "",
    val carId: Int = 1,
    val lastSyncLabel: String = ""
)

enum class TeslaFleetRegion(val labelPt: String, val baseUrl: String) {
    EU("Europa / EMEA", "https://fleet-api.prd.eu.vn.cloud.tesla.com/"),
    NA("América / APAC", "https://fleet-api.prd.na.vn.cloud.tesla.com/"),
    CN("China", "https://fleet-api.prd.cn.vn.cloud.tesla.cn/");

    companion object {
        fun fromRaw(raw: String?): TeslaFleetRegion =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EU
    }
}

data class TeslaFleetConfig(
    val region: TeslaFleetRegion = TeslaFleetRegion.EU,
    val accessToken: String = "",
    val vehicleTag: String = "",
    val lastSyncLabel: String = ""
)

