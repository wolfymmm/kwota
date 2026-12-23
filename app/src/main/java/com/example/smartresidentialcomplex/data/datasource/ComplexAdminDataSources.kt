package com.example.smartresidentialcomplex.data.datasource

import com.example.smartresidentialcomplex.data.auth.AuthSessionManager
import com.example.smartresidentialcomplex.data.remote.ComplexSolarApiService
import com.example.smartresidentialcomplex.data.remote.NetworkErrorFileLogger
import com.example.smartresidentialcomplex.data.remote.NetworkErrorMapper
import com.example.smartresidentialcomplex.data.remote.NetworkFailure
import com.example.smartresidentialcomplex.data.remote.RetrofitClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

enum class ErrorSimulationType(val label: String) {
    NONE("Без помилок"),
    SERVER_503("Збій 503 (Retry)"),
    NOT_FOUND_404("Помилка 404"),
    UNAUTHORIZED_401("Помилка 401")
}

data class ApartmentMeterEntity(
    val apartmentNumber: Int,
    val entrance: Int,
    val ownerName: String,
    val currentMonthKwh: Double,
    val monthlyLimitKwh: Double
) {
    val isOverLimit: Boolean
        get() = currentMonthKwh > monthlyLimitKwh

    val efficiencyPercent: Int
        get() = ((monthlyLimitKwh / currentMonthKwh.coerceAtLeast(1.0)) * 100)
            .toInt()
            .coerceIn(10, 100)
}

data class ComplexEnergyNode(
    val id: String,
    val code: String,
    val title: String,
    val locationLabel: String,
    val currentPowerKw: Double,
    val maxCapacityKw: Double,
    val temperatureCelsius: Int,
    val status: String,
    val isGeneration: Boolean,
    val mapXRatio: Float,
    val mapYRatio: Float,
    val latitude: Double = 50.45010,
    val longitude: Double = 30.52340,
    val isActive: Boolean = true
) {
    val loadPercent: Int
        get() = if (!isActive) 0 else ((currentPowerKw / maxCapacityKw.coerceAtLeast(1.0)) * 100).toInt().coerceIn(0, 100)
}

data class HourlyComplexLoadPoint(
    val hourLabel: String,
    val consumptionKw: Float,
    val solarKw: Float
)

data class BuildingTelemetryDto(
    val solarGenerationKw: Double,
    val gridLoadPercent: Int,
    val tariffUahPerKwh: Double,
    val ambientTempCelsius: Double,
    val cloudCoverPercent: Int,
    val dailySolarForecastKwh: Double,
    val hourlyProfile: List<HourlyComplexLoadPoint>,
    val energyNodes: List<ComplexEnergyNode>,
    val timestampMillis: Long
)

interface LocalMetersDataSource {
    fun observeApartments(): Flow<List<ApartmentMeterEntity>>
    suspend fun updateApartmentLimit(apartmentNumber: Int, newLimit: Double)
}

class InMemoryLocalMetersDataSource : LocalMetersDataSource {
    private val _apartments = MutableStateFlow(
        listOf(
            ApartmentMeterEntity(12, 1, "Мельник А.В.", 245.5, 300.0),
            ApartmentMeterEntity(22, 1, "Коваль О.С.", 198.0, 280.0),
            ApartmentMeterEntity(35, 2, "Бондаренко І.П.", 412.8, 350.0),
            ApartmentMeterEntity(41, 2, "Шевченко М.О.", 165.2, 250.0),
            ApartmentMeterEntity(54, 3, "Ткаченко Д.Р.", 389.0, 320.0),
            ApartmentMeterEntity(68, 3, "Кравчук О.М.", 210.4, 300.0)
        )
    )

    override fun observeApartments(): Flow<List<ApartmentMeterEntity>> = _apartments.asStateFlow()

    override suspend fun updateApartmentLimit(apartmentNumber: Int, newLimit: Double) {
        delay(200)
        _apartments.value = _apartments.value.map { apt ->
            if (apt.apartmentNumber == apartmentNumber) apt.copy(monthlyLimitKwh = newLimit) else apt
        }
    }
}

interface BuildingTelemetryDataSource {
    suspend fun fetchLatestTelemetry(
        simulationType: ErrorSimulationType = ErrorSimulationType.NONE
    ): BuildingTelemetryDto
}

class RemoteRetrofitTelemetryDataSource(
    private val apiService: ComplexSolarApiService = RetrofitClient.solarApi
) : BuildingTelemetryDataSource {

    companion object {
        private const val SOLAR_ARRAY_AREA_M2 = 180.0
        private const val PANEL_EFFICIENCY = 0.21

        fun calculateSolarKw(radiationWm2: Double): Double {
            return ((radiationWm2 * SOLAR_ARRAY_AREA_M2 * PANEL_EFFICIENCY) / 1000.0)
                .coerceIn(0.0, 35.0)
        }

        fun defaultComplexNodes(solarKw: Double = 14.2, outdoorTemp: Int = 12): List<ComplexEnergyNode> = listOf(
            ComplexEnergyNode(
                id = "tp_1",
                code = "ТП-1",
                title = "Трансформаторна підстанція 10/0.4 кВ",
                locationLabel = "Технічна зона, в'їзд №1",
                currentPowerKw = 68.4,
                maxCapacityKw = 120.0,
                temperatureCelsius = outdoorTemp + 28,
                status = "Норма",
                isGeneration = false,
                mapXRatio = 0.22f,
                mapYRatio = 0.28f,
                latitude = 50.45010,
                longitude = 30.52340
            ),
            ComplexEnergyNode(
                id = "ses_roof",
                code = "СЕС",
                title = "Дахова сонячна електростанція",
                locationLabel = "Покрівля корпусу А (Під'їзд 1–2)",
                currentPowerKw = solarKw,
                maxCapacityKw = 35.0,
                temperatureCelsius = outdoorTemp + 9,
                status = if (solarKw > 0.5) "Активна генерація" else "Режим очікування (ніч)",
                isGeneration = true,
                mapXRatio = 0.52f,
                mapYRatio = 0.22f,
                latitude = 50.45065,
                longitude = 30.52410
            ),
            ComplexEnergyNode(
                id = "bess_1",
                code = "BESS",
                title = "Акумуляторний накопичувач енергії",
                locationLabel = "Підземний паркінг, секція Б",
                currentPowerKw = 14.2,
                maxCapacityKw = 40.0,
                temperatureCelsius = 22,
                status = "Заряд 86%",
                isGeneration = true,
                mapXRatio = 0.76f,
                mapYRatio = 0.42f,
                latitude = 50.44975,
                longitude = 30.52285
            ),
            ComplexEnergyNode(
                id = "heat_pump",
                code = "ІТП",
                title = "Індивідуальний тепловий пункт",
                locationLabel = "Підвал, Під'їзд 3",
                currentPowerKw = (34.0 - outdoorTemp * 0.6).coerceIn(12.0, 48.0),
                maxCapacityKw = 50.0,
                temperatureCelsius = 52,
                status = "Погодозалежний режим",
                isGeneration = false,
                mapXRatio = 0.34f,
                mapYRatio = 0.68f,
                latitude = 50.45040,
                longitude = 30.52260
            ),
            ComplexEnergyNode(
                id = "ev_hub",
                code = "EV",
                title = "Зарядний хаб електромобілів (4 порти)",
                locationLabel = "Гостьовий паркінг",
                currentPowerKw = 22.0,
                maxCapacityKw = 44.0,
                temperatureCelsius = outdoorTemp + 11,
                status = "2 авто на зарядці",
                isGeneration = false,
                mapXRatio = 0.72f,
                mapYRatio = 0.76f,
                latitude = 50.44955,
                longitude = 30.52425
            )
        )
    }

    override suspend fun fetchLatestTelemetry(
        simulationType: ErrorSimulationType
    ): BuildingTelemetryDto {
        val maxRetries = 3
        var lastFailure: NetworkFailure? = null

        for (attempt in 1..maxRetries) {
            try {
                when (simulationType) {
                    ErrorSimulationType.SERVER_503 ->
                        throw IOException("HTTP 503 Service Unavailable (спроба $attempt/$maxRetries)")
                    ErrorSimulationType.NOT_FOUND_404 ->
                        throw IOException("HTTP 404 Not Found: ендпоінт не знайдено")
                    ErrorSimulationType.UNAUTHORIZED_401 -> {
                        AuthSessionManager.corruptTokenForTest()
                    }
                    ErrorSimulationType.NONE -> Unit
                }

                val response = apiService.getSolarTelemetry()
                val currentSolarKw = calculateSolarKw(response.current.radiationWm2)

                val hourlySolarKwList = response.hourly.radiationListWm2.map { calculateSolarKw(it) }
                val totalForecastSolarKwh = hourlySolarKwList.sum()

                val sampleHours = listOf(0, 4, 8, 12, 16, 20, 23)
                val baseLoads = listOf(24f, 19f, 46f, 38f, 44f, 64f, 35f)
                val profile = sampleHours.mapIndexed { idx, hour ->
                    val solarAtHour = hourlySolarKwList.getOrElse(hour) { 0.0 }.toFloat()
                    HourlyComplexLoadPoint(
                        hourLabel = String.format("%02d:00", hour),
                        consumptionKw = baseLoads[idx],
                        solarKw = solarAtHour
                    )
                }

                val tempRounded = response.current.temperatureCelsius.toInt()
                val gridLoad = (68 - (currentSolarKw * 0.5).toInt()).coerceIn(35, 88)

                return BuildingTelemetryDto(
                    solarGenerationKw = currentSolarKw,
                    gridLoadPercent = gridLoad,
                    tariffUahPerKwh = 4.32,
                    ambientTempCelsius = response.current.temperatureCelsius,
                    cloudCoverPercent = response.current.cloudCoverPercent,
                    dailySolarForecastKwh = totalForecastSolarKwh,
                    hourlyProfile = profile,
                    energyNodes = defaultComplexNodes(currentSolarKw, tempRounded),
                    timestampMillis = System.currentTimeMillis()
                )
            } catch (e: Throwable) {
                val mappedFailure = NetworkErrorMapper.map(e)
                lastFailure = mappedFailure
                NetworkErrorFileLogger.logError(
                    operation = "GET /v1/forecast (спроба $attempt)",
                    failure = mappedFailure,
                    rawThrowable = e
                )

                if (mappedFailure.isRetryable && attempt < maxRetries) {
                    delay(450L * attempt)
                } else {
                    break
                }
            }
        }

        throw IllegalStateException(
            "${lastFailure?.userTitle}: ${lastFailure?.userMessage}"
        )
    }
}