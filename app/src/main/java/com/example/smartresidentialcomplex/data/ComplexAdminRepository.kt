package com.example.smartresidentialcomplex.data

import com.example.smartresidentialcomplex.data.datasource.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

data class ComplexAdminDashboardData(
    val apartments: List<ApartmentMeterEntity>,
    val totalComplexConsumptionKwh: Double,
    val estimatedTotalCostUah: Double,
    val overLimitCount: Int,
    val solarGenerationKw: Double,
    val dailySolarForecastKwh: Double,
    val solarSavingsUah: Double,
    val ambientTempCelsius: Double,
    val cloudCoverPercent: Int,
    val gridLoadPercent: Int,
    val hourlyProfile: List<HourlyComplexLoadPoint>,
    val energyNodes: List<ComplexEnergyNode>,
    val isFromCache: Boolean,
    val errorMessage: String?
)

/**
 * Архітектурне рішення (Завдання 10 та 12 — Repository + Retrofit + Offline Cache):
 * 1. Репозиторій оркеструє взаємодію між локальним джерелом лічильників та мережевим Retrofit-клієнтом.
 * 2. На основі отриманих JSON-даних про сонячну радіацію обчислює прогноз добової генерації СЕС (кВт·год)
 *    та фінансову економію житлового комплексу у гривнях.
 * 3. При збої мережевих запитів (503, 404, 401, Timeout) повертає останній збережений знімок із кешу
 *    для офлайн-доступу та передає деталізоване повідомлення помилки в UI.
 */
class ComplexAdminRepository(
    private val localMetersDataSource: LocalMetersDataSource,
    private val telemetryDataSource: BuildingTelemetryDataSource
) {
    private var cachedTelemetry: BuildingTelemetryDto = BuildingTelemetryDto(
        solarGenerationKw = 12.4,
        gridLoadPercent = 62,
        tariffUahPerKwh = 4.32,
        ambientTempCelsius = 11.0,
        cloudCoverPercent = 35,
        dailySolarForecastKwh = 84.5,
        hourlyProfile = listOf(
            HourlyComplexLoadPoint("00:00", 24f, 0f),
            HourlyComplexLoadPoint("04:00", 19f, 0f),
            HourlyComplexLoadPoint("08:00", 46f, 5.2f),
            HourlyComplexLoadPoint("12:00", 38f, 14.8f),
            HourlyComplexLoadPoint("16:00", 44f, 9.6f),
            HourlyComplexLoadPoint("20:00", 64f, 0.5f),
            HourlyComplexLoadPoint("23:00", 35f, 0f)
        ),
        energyNodes = RemoteRetrofitTelemetryDataSource.defaultComplexNodes(12.4, 11),
        timestampMillis = System.currentTimeMillis()
    )

    private val _telemetryState = MutableStateFlow(
        TelemetryCacheWrapper(data = cachedTelemetry, isFromCache = true, error = null)
    )

    private data class TelemetryCacheWrapper(
        val data: BuildingTelemetryDto,
        val isFromCache: Boolean,
        val error: String?
    )

    fun observeDashboardData(): Flow<ComplexAdminDashboardData> {
        return combine(
            localMetersDataSource.observeApartments(),
            _telemetryState
        ) { apartments, telemetryWrapper ->
            val data = telemetryWrapper.data
            val totalKwh = apartments.sumOf { it.currentMonthKwh }
            val totalCost = totalKwh * data.tariffUahPerKwh
            val overLimit = apartments.count { it.isOverLimit }
            val monthlySolarSavings = data.dailySolarForecastKwh * 30.0 * data.tariffUahPerKwh

            ComplexAdminDashboardData(
                apartments = apartments,
                totalComplexConsumptionKwh = totalKwh,
                estimatedTotalCostUah = totalCost,
                overLimitCount = overLimit,
                solarGenerationKw = data.solarGenerationKw,
                dailySolarForecastKwh = data.dailySolarForecastKwh,
                solarSavingsUah = monthlySolarSavings,
                ambientTempCelsius = data.ambientTempCelsius,
                cloudCoverPercent = data.cloudCoverPercent,
                gridLoadPercent = data.gridLoadPercent,
                hourlyProfile = data.hourlyProfile,
                energyNodes = data.energyNodes,
                isFromCache = telemetryWrapper.isFromCache,
                errorMessage = telemetryWrapper.error
            )
        }
    }

    suspend fun refreshTelemetry(
        simulationType: ErrorSimulationType = ErrorSimulationType.NONE
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val freshTelemetry = telemetryDataSource.fetchLatestTelemetry(simulationType)
                cachedTelemetry = freshTelemetry
                _telemetryState.value = TelemetryCacheWrapper(
                    data = freshTelemetry,
                    isFromCache = false,
                    error = null
                )
            }.onFailure { throwable ->
                _telemetryState.value = TelemetryCacheWrapper(
                    data = cachedTelemetry,
                    isFromCache = true,
                    error = throwable.message ?: "Помилка мережі: увімкнено офлайн-кеш"
                )
            }
        }

    suspend fun updateApartmentLimit(apartmentNumber: Int, newLimit: Double) =
        withContext(Dispatchers.IO) {
            localMetersDataSource.updateApartmentLimit(apartmentNumber, newLimit)
        }

    fun toggleEnergyNode(nodeId: String) {
        val currentWrapper = _telemetryState.value
        val updatedNodes = currentWrapper.data.energyNodes.map { node ->
            if (node.id == nodeId) {
                val nextActive = !node.isActive
                node.copy(
                    isActive = nextActive,
                    currentPowerKw = if (nextActive) (node.maxCapacityKw * 0.45) else 0.0,
                    status = if (nextActive) "Активна робота" else "Вимкнено диспетчером"
                )
            } else {
                node
            }
        }
        val updatedData = currentWrapper.data.copy(energyNodes = updatedNodes)
        cachedTelemetry = updatedData
        _telemetryState.value = currentWrapper.copy(data = updatedData)
    }
}