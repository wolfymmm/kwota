package com.example.smartresidentialcomplex.data.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

data class MultiSensorVectorReading(
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 9.81f,
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val gyroZ: Float = 0f,
    val isSimulated: Boolean = false
) {
    val accelMagnitude: Float
        get() = hypot(accelX, hypot(accelY, accelZ))

    val gyroMagnitude: Float
        get() = hypot(gyroX, hypot(gyroY, gyroZ))

    val tiltAngleDeg: Float
        get() = ((atan2(accelX.toDouble(), accelY.toDouble()) * 180.0 / Math.PI + 360.0) % 360.0).toFloat()

    fun roundedAccelX(): Double = (accelX * 10).roundToInt() / 10.0
    fun roundedAccelY(): Double = (accelY * 10).roundToInt() / 10.0
    fun roundedGyroZ(): Double = (gyroZ * 100).roundToInt() / 100.0
}

object DeviceVectorSensorManager {

    fun observeMotionSensors(context: Context): Flow<MultiSensorVectorReading> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        if (sensorManager == null || (accelSensor == null && gyroSensor == null)) {
            trySend(MultiSensorVectorReading(isSimulated = true))
            close()
            return@callbackFlow
        }

        var current = MultiSensorVectorReading(isSimulated = false)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                current = when (event.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> current.copy(
                        accelX = event.values.getOrElse(0) { 0f },
                        accelY = event.values.getOrElse(1) { 0f },
                        accelZ = event.values.getOrElse(2) { 9.81f },
                        isSimulated = false
                    )
                    Sensor.TYPE_GYROSCOPE -> current.copy(
                        gyroX = event.values.getOrElse(0) { 0f },
                        gyroY = event.values.getOrElse(1) { 0f },
                        gyroZ = event.values.getOrElse(2) { 0f },
                        isSimulated = false
                    )
                    else -> current
                }
                trySend(current)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        accelSensor?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
        }
        gyroSensor?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
        }

        awaitClose {
            sensorManager.unregisterListener(listener)
        }
    }
}