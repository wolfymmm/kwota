package com.example.smartresidentialcomplex.data.stream

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.random.Random

data class SubstationSensorReading(
    val voltageVolts: Double = 229.4,
    val currentAmperes: Double = 78.5,
    val transformerTempCelsius: Double = 44.2,
    val frequencyHz: Double = 50.01,
    val instantLoadKw: Double = 54.0,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class ComplexForecastReading(
    val predictedLoadKw: Double = 51.5,
    val recommendation: String = "Штатний режим роботи мережі ЖК"
)

data class CombinedTelemetryState(
    val liveSensor: SubstationSensorReading = SubstationSensorReading(),
    val forecast: ComplexForecastReading = ComplexForecastReading(),
    val powerReserveKw: Double = 66.0,
    val isSensorStreamHealthy: Boolean = true,
    val isAutoProtectionActive: Boolean = false,
    val retryStatusMessage: String? = null
)

class LiveTelemetryStreamManager {

    private val _sensorEvents = MutableSharedFlow<SubstationSensorReading>(replay = 1)
    private var simulateGlitchOnce = false
    private var simulateOverloadCycles = 0

    fun triggerSensorGlitch() {
        simulateGlitchOnce = true
    }

    fun triggerThermalOverload() {
        simulateOverloadCycles = 3
    }

    private fun observeHotSensorStream(): Flow<SubstationSensorReading> = flow {
        while (true) {
            if (simulateGlitchOnce) {
                simulateGlitchOnce = false
                throw IOException("Втрата пакету від контролера сенсорів ТП-1")
            }

            val isOverload = simulateOverloadCycles > 0
            if (isOverload) {
                simulateOverloadCycles--
            }

            val baseLoadKw = if (isOverload) {
                Random.nextDouble(104.0, 114.0)
            } else {
                Random.nextDouble(48.0, 62.0)
            }

            val voltage = if (isOverload) {
                Random.nextDouble(214.0, 219.5)
            } else {
                Random.nextDouble(226.5, 232.0)
            }

            // Розрахунок фазного струму I = (P * 1000) / (3 * U * cosφ), cosφ = 0.92
            val currentAmps = (baseLoadKw * 1000.0) / (3.0 * voltage * 0.92)

            val tempCelsius = if (isOverload) {
                Random.nextDouble(68.5, 74.0)
            } else {
                Random.nextDouble(41.0, 48.5)
            }

            val reading = SubstationSensorReading(
                voltageVolts = (voltage * 10).roundToInt() / 10.0,
                currentAmperes = (currentAmps * 10).roundToInt() / 10.0,
                transformerTempCelsius = (tempCelsius * 10).roundToInt() / 10.0,
                frequencyHz = (Random.nextDouble(49.94, 50.06) * 100).roundToInt() / 100.0,
                instantLoadKw = (baseLoadKw * 10).roundToInt() / 10.0,
                timestampMillis = System.currentTimeMillis()
            )
            _sensorEvents.emit(reading)
            emit(reading)
            delay(2000L)
        }
    }

    private fun observeColdForecastStream(): Flow<ComplexForecastReading> = flow {
        while (true) {
            delay(1500L)
            val predicted = (Random.nextDouble(44.0, 58.0) * 10).roundToInt() / 10.0
            emit(
                ComplexForecastReading(
                    predictedLoadKw = predicted,
                    recommendation = "Штатний режим роботи мережі ЖК"
                )
            )
        }
    }

    fun observeCombinedTelemetry(solarGenerationKw: Double): Flow<CombinedTelemetryState> {
        val statusMessageFlow = MutableStateFlow<String?>(null)
        val healthyFlow = MutableStateFlow(true)

        val resilientSensorFlow = observeHotSensorStream()
            .onEach {
                healthyFlow.value = true
                statusMessageFlow.value = null
            }
            .retryWhen { cause, attempt ->
                healthyFlow.value = false
                statusMessageFlow.value = "Збій сенсора (${cause.message}). Спроба відновлення #${attempt + 1}..."
                delay(1200L)
                true
            }

        return combine(
            resilientSensorFlow,
            observeColdForecastStream(),
            statusMessageFlow,
            healthyFlow
        ) { sensor, forecast, retryMsg, isHealthy ->
            val maxSubstationKw = 120.0
            val reserve = (maxSubstationKw - sensor.instantLoadKw + solarGenerationKw)
                .coerceAtLeast(0.0)

            // Кіберфізичне правило: перегрів (> 65°C) або перевантаження за струмом (> 145 А)
            val needsProtection = sensor.transformerTempCelsius > 65.0 || sensor.currentAmperes > 145.0

            val dynamicRecommendation = when {
                needsProtection -> "АВТОЗАХИСТ: Перегрів ТП-1 (${sensor.transformerTempCelsius}°C, ${sensor.currentAmperes} А) → підключено резерв BESS!"
                reserve < 45.0 -> "Підвищене навантаження: рекомендовано задіяти накопичувач BESS"
                else -> forecast.recommendation
            }

            CombinedTelemetryState(
                liveSensor = sensor,
                forecast = forecast.copy(recommendation = dynamicRecommendation),
                powerReserveKw = (reserve * 10).roundToInt() / 10.0,
                isSensorStreamHealthy = isHealthy && !needsProtection,
                isAutoProtectionActive = needsProtection,
                retryStatusMessage = retryMsg
            )
        }
    }
}