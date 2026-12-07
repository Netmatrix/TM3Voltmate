package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

import androidx.datastore.preferences.preferencesDataStore

private val Context.voltMateServerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voltmate_teslamate_server"
)

class ServerConfigStore(private val context: Context) {
    private val keyBaseUrl = stringPreferencesKey("teslamate_base_url")
    private val keyApiToken = stringPreferencesKey("teslamate_api_token")
    private val keyCarId = intPreferencesKey("teslamate_car_id")
    private val keyLastSync = stringPreferencesKey("teslamate_last_sync")

    private val keyFleetRegion = stringPreferencesKey("tesla_fleet_region")
    private val keyFleetToken = stringPreferencesKey("tesla_fleet_access_token")
    private val keyFleetVehicleTag = stringPreferencesKey("tesla_fleet_vehicle_tag")
    private val keyFleetLastSync = stringPreferencesKey("tesla_fleet_last_sync")

    val configFlow: Flow<TeslaMateServerConfig> = context.voltMateServerDataStore.data.map { prefs ->
        TeslaMateServerConfig(
            baseUrl = prefs[keyBaseUrl].orEmpty(),
            apiToken = prefs[keyApiToken].orEmpty(),
            carId = prefs[keyCarId] ?: 1,
            lastSyncLabel = prefs[keyLastSync].orEmpty()
        )
    }

    val fleetConfigFlow: Flow<TeslaFleetConfig> = context.voltMateServerDataStore.data.map { prefs ->
        TeslaFleetConfig(
            region = TeslaFleetRegion.fromRaw(prefs[keyFleetRegion]),
            accessToken = prefs[keyFleetToken].orEmpty(),
            vehicleTag = prefs[keyFleetVehicleTag].orEmpty(),
            lastSyncLabel = prefs[keyFleetLastSync].orEmpty()
        )
    }

    suspend fun saveConfig(baseUrl: String, apiToken: String, carId: Int) {
        context.voltMateServerDataStore.edit { prefs ->
            prefs[keyBaseUrl] = baseUrl.trim()
            prefs[keyApiToken] = apiToken.trim()
            prefs[keyCarId] = carId.coerceAtLeast(1)
        }
    }

    suspend fun updateLastSyncLabel(label: String) {
        context.voltMateServerDataStore.edit { prefs ->
            prefs[keyLastSync] = label
        }
    }

    suspend fun saveFleetConfig(region: TeslaFleetRegion, accessToken: String, vehicleTag: String) {
        context.voltMateServerDataStore.edit { prefs ->
            prefs[keyFleetRegion] = region.name
            prefs[keyFleetToken] = accessToken.trim()
            prefs[keyFleetVehicleTag] = vehicleTag.trim()
        }
    }

    suspend fun updateFleetLastSyncLabel(label: String) {
        context.voltMateServerDataStore.edit { prefs ->
            prefs[keyFleetLastSync] = label
        }
    }
}

// --- Real TeslaMateAPI (https://github.com/tobiasehlert/teslamateapi) Response DTOs ---

@JsonClass(generateAdapter = true)
data class TmStatusEnvelope(
    val data: TmStatusData? = null
)

@JsonClass(generateAdapter = true)
data class TmStatusData(
    val car: TmCarMeta? = null,
    val status: TmCarStatus? = null
)

@JsonClass(generateAdapter = true)
data class TmCarMeta(
    @Json(name = "car_id") val carId: Int? = null,
    @Json(name = "car_name") val carName: String? = null
)

@JsonClass(generateAdapter = true)
data class TmCarStatus(
    @Json(name = "display_name") val displayName: String? = null,
    val state: String? = null,
    val odometer: Double? = null,
    @Json(name = "car_status") val carStatus: TmCarFlags? = null,
    @Json(name = "battery_details") val batteryDetails: TmBatteryDetails? = null,
    @Json(name = "charging_details") val chargingDetails: TmChargingDetails? = null,
    @Json(name = "climate_details") val climateDetails: TmClimateDetails? = null,
    @Json(name = "car_versions") val carVersions: TmCarVersions? = null
)

@JsonClass(generateAdapter = true)
data class TmCarFlags(
    @Json(name = "sentry_mode") val sentryMode: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class TmBatteryDetails(
    @Json(name = "battery_level") val batteryLevel: Int? = null,
    @Json(name = "rated_battery_range") val ratedBatteryRange: Double? = null,
    @Json(name = "usable_battery_level") val usableBatteryLevel: Int? = null
)

@JsonClass(generateAdapter = true)
data class TmChargingDetails(
    @Json(name = "plugged_in") val pluggedIn: Boolean? = null,
    @Json(name = "charge_limit_soc") val chargeLimitSoc: Int? = null
)

@JsonClass(generateAdapter = true)
data class TmClimateDetails(
    @Json(name = "is_climate_on") val climateOn: Boolean? = null,
    @Json(name = "inside_temp") val insideTemp: Double? = null,
    @Json(name = "outside_temp") val outsideTemp: Double? = null
)

@JsonClass(generateAdapter = true)
data class TmCarVersions(
    val version: String? = null
)

@JsonClass(generateAdapter = true)
data class TmDrivesEnvelope(
    val data: TmDrivesData? = null
)

@JsonClass(generateAdapter = true)
data class TmDrivesData(
    val drives: List<TmDriveItem>? = null
)

@JsonClass(generateAdapter = true)
data class TmDriveItem(
    @Json(name = "start_address") val startAddress: String? = null,
    @Json(name = "end_address") val endAddress: String? = null,
    @Json(name = "start_date") val startDate: String? = null,
    val distance: Double? = null,
    @Json(name = "duration_min") val durationMin: Int? = null,
    @Json(name = "speed_avg") val speedAvg: Double? = null,
    @Json(name = "speed_max") val speedMax: Double? = null,
    @Json(name = "outside_temp_avg") val outsideTempAvg: Double? = null,
    @Json(name = "battery_details") val batteryDetails: TmDriveBattery? = null
)

@JsonClass(generateAdapter = true)
data class TmDriveBattery(
    @Json(name = "start_battery_level") val startBatteryLevel: Int? = null,
    @Json(name = "end_battery_level") val endBatteryLevel: Int? = null
)

@JsonClass(generateAdapter = true)
data class TmChargesEnvelope(
    val data: TmChargesData? = null
)

@JsonClass(generateAdapter = true)
data class TmChargesData(
    val charges: List<TmChargeItem>? = null
)

@JsonClass(generateAdapter = true)
data class TmChargeItem(
    val address: String? = null,
    @Json(name = "start_date") val startDate: String? = null,
    @Json(name = "charge_energy_added") val chargeEnergyAdded: Double? = null,
    @Json(name = "charge_energy_used") val chargeEnergyUsed: Double? = null,
    @Json(name = "duration_min") val durationMin: Int? = null,
    val cost: Double? = null,
    @Json(name = "outside_temp_avg") val outsideTempAvg: Double? = null,
    @Json(name = "is_fast_charger") val fastCharger: Boolean? = null,
    @Json(name = "battery_details") val batteryDetails: TmChargeBattery? = null
)

@JsonClass(generateAdapter = true)
data class TmChargeBattery(
    @Json(name = "start_battery_level") val startBatteryLevel: Int? = null,
    @Json(name = "end_battery_level") val endBatteryLevel: Int? = null
)

interface TeslaMateRetrofitApi {
    @GET("api/v1/cars/{carId}/status")
    suspend fun getCarStatus(
        @Path("carId") carId: Int,
        @Header("Authorization") authorization: String?
    ): TmStatusEnvelope

    @GET("api/v1/cars/{carId}/drives")
    suspend fun getCarDrives(
        @Path("carId") carId: Int,
        @Query("show") show: Int = 10,
        @Header("Authorization") authorization: String?
    ): TmDrivesEnvelope

    @GET("api/v1/cars/{carId}/charges")
    suspend fun getCarCharges(
        @Path("carId") carId: Int,
        @Query("show") show: Int = 10,
        @Header("Authorization") authorization: String?
    ): TmChargesEnvelope
}

data class TeslaMateSyncResult(
    val status: TmCarStatus?,
    val recentDrives: List<TmDriveItem>,
    val recentCharges: List<TmChargeItem>
)

class TeslaMateApiClient {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLiveTelemetry(config: TeslaMateServerConfig): Result<TeslaMateSyncResult> =
        withContext(Dispatchers.IO) {
            try {
                val rawUrl = config.baseUrl.trim()
                require(rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    "O URL do servidor deve começar por http:// ou https://"
                }
                val normalizedUrl = if (rawUrl.endsWith("/")) rawUrl else "$rawUrl/"
                val retrofit = Retrofit.Builder()
                    .baseUrl(normalizedUrl)
                    .client(okHttpClient)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()

                val api = retrofit.create(TeslaMateRetrofitApi::class.java)
                val authHeader = config.apiToken.trim().takeIf { it.isNotEmpty() }?.let { "Bearer $it" }

                val statusResp = api.getCarStatus(config.carId, authHeader)
                val drivesResp = runCatching { api.getCarDrives(config.carId, 10, authHeader) }.getOrNull()
                val chargesResp = runCatching { api.getCarCharges(config.carId, 10, authHeader) }.getOrNull()

                Result.success(
                    TeslaMateSyncResult(
                        status = statusResp.data?.status,
                        recentDrives = drivesResp?.data?.drives.orEmpty(),
                        recentCharges = chargesResp?.data?.charges.orEmpty()
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
