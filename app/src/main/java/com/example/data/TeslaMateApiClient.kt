package com.example.data

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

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

// --- Real TeslaMateAPI & TM3voltmate Windows Bridge DTOs ---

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

@JsonClass(generateAdapter = true)
data class BridgeSyncRequest(
    val status: TmCarStatus? = null,
    val drives: List<TmDriveItem> = emptyList(),
    val charges: List<TmChargeItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BridgeSyncResponse(
    val status: String? = null,
    @Json(name = "added_drives") val addedDrives: Int = 0,
    @Json(name = "added_charges") val addedCharges: Int = 0,
    @Json(name = "server_status") val serverStatus: TmCarStatus? = null,
    val drives: List<TmDriveItem>? = null,
    val charges: List<TmChargeItem>? = null
)

@JsonClass(generateAdapter = true)
data class PairingPayload(
    @Json(name = "u") val url: String? = null,
    @Json(name = "t") val token: String? = null,
    @Json(name = "c") val carId: Int? = null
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
        @Query("show") show: Int = 30,
        @Header("Authorization") authorization: String?
    ): TmDrivesEnvelope

    @GET("api/v1/cars/{carId}/charges")
    suspend fun getCarCharges(
        @Path("carId") carId: Int,
        @Query("show") show: Int = 30,
        @Header("Authorization") authorization: String?
    ): TmChargesEnvelope

    @POST("api/v1/cars/{carId}/sync")
    suspend fun syncBidirectional(
        @Path("carId") carId: Int,
        @Header("Authorization") authorization: String?,
        @Body payload: BridgeSyncRequest
    ): BridgeSyncResponse
}

data class TeslaMateSyncResult(
    val status: TmCarStatus?,
    val recentDrives: List<TmDriveItem>,
    val recentCharges: List<TmChargeItem>,
    val bidirectionalSupported: Boolean = false,
    val pushedDrivesToServer: Int = 0,
    val pushedChargesToServer: Int = 0
)

class TeslaMateApiClient {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    fun parsePairingCode(rawInput: String): Result<TeslaMateServerConfig> = runCatching {
        val cleaned = rawInput.trim()
        require(cleaned.startsWith("tm3bridge://", ignoreCase = true)) {
            "O código deve começar por tm3bridge://"
        }
        val encoded = cleaned.substringAfter("://").trim()
        require(encoded.isNotEmpty()) { "Código de ponte vazio." }
        val jsonBytes = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val payload = moshi.adapter(PairingPayload::class.java).fromJson(String(jsonBytes, Charsets.UTF_8))
            ?: error("Código de ponte inválido.")
        val url = payload.url?.trim().orEmpty()
        require(url.startsWith("https://") || url.startsWith("http://")) {
            "URL inválido dentro do código de ponte."
        }
        val token = payload.token?.trim().orEmpty()
        require(token.isNotEmpty()) { "API Token ausente no código de ponte." }
        TeslaMateServerConfig(
            baseUrl = url,
            apiToken = token,
            carId = (payload.carId ?: 1).coerceAtLeast(1)
        )
    }

    suspend fun syncWithServer(
        config: TeslaMateServerConfig,
        localVehicle: Vehicle?,
        localDrives: List<DriveSession>,
        localCharges: List<ChargeSession>
    ): Result<TeslaMateSyncResult> = withContext(Dispatchers.IO) {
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

            val requestPayload = BridgeSyncRequest(
                status = localVehicle?.toTmStatus(),
                drives = localDrives.take(50).map { it.toTmDriveItem() },
                charges = localCharges.take(50).map { it.toTmChargeItem() }
            )

            // Prefer bidirectional Windows Bridge sync; fall back to standard TeslaMateAPI GET if 404/405
            try {
                val resp = api.syncBidirectional(config.carId, authHeader, requestPayload)
                return@withContext Result.success(
                    TeslaMateSyncResult(
                        status = resp.serverStatus,
                        recentDrives = resp.drives.orEmpty(),
                        recentCharges = resp.charges.orEmpty(),
                        bidirectionalSupported = true,
                        pushedDrivesToServer = resp.addedDrives,
                        pushedChargesToServer = resp.addedCharges
                    )
                )
            } catch (httpErr: HttpException) {
                if (httpErr.code() != 404 && httpErr.code() != 405) {
                    throw httpErr
                }
            }

            val statusResp = api.getCarStatus(config.carId, authHeader)
            val drivesResp = runCatching { api.getCarDrives(config.carId, 30, authHeader) }.getOrNull()
            val chargesResp = runCatching { api.getCarCharges(config.carId, 30, authHeader) }.getOrNull()

            Result.success(
                TeslaMateSyncResult(
                    status = statusResp.data?.status,
                    recentDrives = drivesResp?.data?.drives.orEmpty(),
                    recentCharges = chargesResp?.data?.charges.orEmpty(),
                    bidirectionalSupported = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun Vehicle.toTmStatus(): TmCarStatus = TmCarStatus(
        displayName = name,
        state = state.lowercase(),
        odometer = odometerKm,
        carStatus = TmCarFlags(sentryMode = sentryActive),
        batteryDetails = TmBatteryDetails(
            batteryLevel = batteryLevel,
            ratedBatteryRange = ratedRangeKm,
            usableBatteryLevel = batteryLevel
        ),
        chargingDetails = TmChargingDetails(
            pluggedIn = pluggedIn,
            chargeLimitSoc = chargeLimitSoc
        ),
        climateDetails = TmClimateDetails(
            climateOn = climateActive,
            insideTemp = insideTempC,
            outsideTemp = outsideTempC
        ),
        carVersions = TmCarVersions(version = softwareVersion)
    )

    private fun DriveSession.toTmDriveItem(): TmDriveItem = TmDriveItem(
        startAddress = startAddress,
        endAddress = endAddress,
        startDate = dateLabel,
        distance = distanceKm,
        durationMin = durationMin,
        speedAvg = avgSpeedKmh,
        speedMax = maxSpeedKmh,
        outsideTempAvg = outsideTempC,
        batteryDetails = TmDriveBattery(
            startBatteryLevel = startBattery,
            endBatteryLevel = endBattery
        )
    )

    private fun ChargeSession.toTmChargeItem(): TmChargeItem = TmChargeItem(
        address = locationName,
        startDate = dateLabel,
        chargeEnergyAdded = energyAddedKwh,
        chargeEnergyUsed = energyUsedKwh,
        durationMin = durationMin,
        cost = totalCost,
        outsideTempAvg = outsideTempC,
        fastCharger = parsedChargerType != ChargerType.AC,
        batteryDetails = TmChargeBattery(
            startBatteryLevel = startBattery,
            endBatteryLevel = endBattery
        )
    )
}
