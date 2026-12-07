package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

private const val MILES_TO_KM = 1.609344

@JsonClass(generateAdapter = true)
data class FleetVehiclesEnvelope(
    val response: List<FleetVehicleSummary>? = null
)

@JsonClass(generateAdapter = true)
data class FleetVehicleSummary(
    val id: Long? = null,
    @Json(name = "vehicle_id") val vehicleId: Long? = null,
    val vin: String? = null,
    @Json(name = "display_name") val displayName: String? = null,
    val state: String? = null
)

@JsonClass(generateAdapter = true)
data class FleetVehicleDataEnvelope(
    val response: FleetVehicleData? = null
)

@JsonClass(generateAdapter = true)
data class FleetVehicleData(
    val vin: String? = null,
    @Json(name = "display_name") val displayName: String? = null,
    val state: String? = null,
    @Json(name = "charge_state") val chargeState: FleetChargeState? = null,
    @Json(name = "climate_state") val climateState: FleetClimateState? = null,
    @Json(name = "drive_state") val driveState: FleetDriveState? = null,
    @Json(name = "vehicle_state") val vehicleState: FleetVehicleState? = null
)

@JsonClass(generateAdapter = true)
data class FleetChargeState(
    @Json(name = "battery_level") val batteryLevel: Int? = null,
    @Json(name = "usable_battery_level") val usableBatteryLevel: Int? = null,
    @Json(name = "battery_range") val batteryRangeMiles: Double? = null,
    @Json(name = "charge_limit_soc") val chargeLimitSoc: Int? = null,
    @Json(name = "charging_state") val chargingState: String? = null,
    @Json(name = "charger_power") val chargerPowerKw: Double? = null,
    @Json(name = "charge_energy_added") val chargeEnergyAddedKwh: Double? = null
)

@JsonClass(generateAdapter = true)
data class FleetClimateState(
    @Json(name = "inside_temp") val insideTempC: Double? = null,
    @Json(name = "outside_temp") val outsideTempC: Double? = null,
    @Json(name = "is_climate_on") val climateOn: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class FleetDriveState(
    @Json(name = "shift_state") val shiftState: String? = null,
    val speed: Double? = null,
    val power: Int? = null
)

@JsonClass(generateAdapter = true)
data class FleetVehicleState(
    val odometer: Double? = null,
    @Json(name = "car_version") val carVersion: String? = null,
    @Json(name = "sentry_mode") val sentryMode: Boolean? = null
)

interface TeslaFleetRetrofitApi {
    @GET("api/1/vehicles")
    suspend fun listVehicles(
        @Header("Authorization") authorization: String
    ): FleetVehiclesEnvelope

    @GET("api/1/vehicles/{vehicleTag}/vehicle_data")
    suspend fun getVehicleData(
        @Path("vehicleTag") vehicleTag: String,
        @Header("Authorization") authorization: String
    ): FleetVehicleDataEnvelope
}

data class TeslaFleetTelemetrySnapshot(
    val vehicleTag: String,
    val displayName: String,
    val state: VehicleState,
    val batteryLevel: Int?,
    val chargeLimitSoc: Int?,
    val ratedRangeKm: Double?,
    val odometerKm: Double?,
    val softwareVersion: String?,
    val insideTempC: Double?,
    val outsideTempC: Double?,
    val sentryActive: Boolean?,
    val climateActive: Boolean?,
    val pluggedIn: Boolean?
)

class TeslaFleetApiClient {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLiveTelemetry(config: TeslaFleetConfig): Result<TeslaFleetTelemetrySnapshot> =
        withContext(Dispatchers.IO) {
            try {
                val token = config.accessToken.trim()
                require(token.isNotEmpty()) {
                    "Introduz um Access Token OAuth válido da Tesla Fleet API."
                }
                val authHeader = if (token.startsWith("Bearer ", ignoreCase = true)) token else "Bearer $token"

                val retrofit = Retrofit.Builder()
                    .baseUrl(config.region.baseUrl)
                    .client(okHttpClient)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()

                val api = retrofit.create(TeslaFleetRetrofitApi::class.java)

                val vehicles = api.listVehicles(authHeader).response.orEmpty()
                val requestedTag = config.vehicleTag.trim()
                val matchedSummary = if (requestedTag.isNotEmpty()) {
                    vehicles.firstOrNull {
                        it.vin.equals(requestedTag, ignoreCase = true) ||
                            it.id?.toString() == requestedTag
                    }
                } else {
                    vehicles.firstOrNull()
                }

                val targetTag = requestedTag.ifEmpty {
                    matchedSummary?.vin ?: matchedSummary?.id?.toString()
                        ?: throw IllegalStateException("Nenhum veículo encontrado nesta conta Tesla Fleet.")
                }

                if (matchedSummary?.state.equals("asleep", ignoreCase = true)) {
                    return@withContext Result.success(
                        TeslaFleetTelemetrySnapshot(
                            vehicleTag = targetTag,
                            displayName = matchedSummary?.displayName ?: "Tesla ($targetTag)",
                            state = VehicleState.ASLEEP,
                            batteryLevel = null,
                            chargeLimitSoc = null,
                            ratedRangeKm = null,
                            odometerKm = null,
                            softwareVersion = null,
                            insideTempC = null,
                            outsideTempC = null,
                            sentryActive = null,
                            climateActive = null,
                            pluggedIn = null
                        )
                    )
                }

                val data = api.getVehicleData(targetTag, authHeader).response
                    ?: throw IllegalStateException("Resposta vazia da Tesla Fleet API.")

                val charge = data.chargeState
                val climate = data.climateState
                val drive = data.driveState
                val vState = data.vehicleState

                val chargingState = charge?.chargingState.orEmpty()
                val pluggedIn = chargingState.isNotBlank() && !chargingState.equals("Disconnected", ignoreCase = true)
                val resolvedState = when {
                    chargingState.equals("Charging", ignoreCase = true) -> VehicleState.CHARGING
                    !drive?.shiftState.isNullOrBlank() && drive?.shiftState != "P" -> VehicleState.DRIVING
                    data.state.equals("asleep", ignoreCase = true) -> VehicleState.ASLEEP
                    data.state.equals("online", ignoreCase = true) -> VehicleState.ONLINE
                    else -> VehicleState.PARKED
                }

                val cleanVersion = vState?.carVersion?.substringBefore(" ")?.trim()

                Result.success(
                    TeslaFleetTelemetrySnapshot(
                        vehicleTag = data.vin ?: targetTag,
                        displayName = data.displayName ?: matchedSummary?.displayName ?: "Model 3",
                        state = resolvedState,
                        batteryLevel = charge?.batteryLevel ?: charge?.usableBatteryLevel,
                        chargeLimitSoc = charge?.chargeLimitSoc,
                        ratedRangeKm = charge?.batteryRangeMiles?.let { it * MILES_TO_KM },
                        odometerKm = vState?.odometer?.let { it * MILES_TO_KM },
                        softwareVersion = cleanVersion,
                        insideTempC = climate?.insideTempC,
                        outsideTempC = climate?.outsideTempC,
                        sentryActive = vState?.sentryMode,
                        climateActive = climate?.climateOn,
                        pluggedIn = pluggedIn
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                val msg = when (e.code()) {
                    401 -> "Token Tesla Fleet inválido ou expirado (HTTP 401)."
                    403 -> "Sem permissões/scopes Tesla Fleet API (HTTP 403)."
                    408 -> "O veículo está a dormir (HTTP 408). Acorda o carro para ler telemetria completa."
                    429 -> "Limite de pedidos Tesla Fleet atingido (HTTP 429)."
                    else -> "Erro Tesla Fleet API (HTTP ${e.code()})."
                }
                Result.failure(IllegalStateException(msg, e))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
