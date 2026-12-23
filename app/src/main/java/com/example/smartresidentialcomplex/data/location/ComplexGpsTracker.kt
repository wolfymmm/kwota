package com.example.smartresidentialcomplex.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale

data class GpsPosition(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val sourceLabel: String
)

object ComplexGpsTracker {

    // Базові координати ЖК (Київ) як резерв, якщо GPS у емуляторі вимкнений
    val defaultComplexPosition = GpsPosition(
        latitude = 50.45010,
        longitude = 30.52340,
        accuracyMeters = 12f,
        sourceLabel = "GPS ЖК (Київ)"
    )

    /**
     * Потік реальних GPS-координат через системний LocationManager (callbackFlow)
     */
    @SuppressLint("MissingPermission")
    fun observeDeviceLocation(context: Context): Flow<GpsPosition> = callbackFlow {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (locationManager == null) {
            trySend(defaultComplexPosition)
            close()
            return@callbackFlow
        }

        val lastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

        if (lastKnown != null) {
            trySend(
                GpsPosition(
                    latitude = lastKnown.latitude,
                    longitude = lastKnown.longitude,
                    accuracyMeters = lastKnown.accuracy,
                    sourceLabel = "GPS-приймач"
                )
            )
        } else {
            trySend(defaultComplexPosition)
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(
                    GpsPosition(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyMeters = location.accuracy,
                        sourceLabel = "GPS Live"
                    )
                )
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }

        providers.forEach { provider ->
            runCatching {
                locationManager.requestLocationUpdates(provider, 3000L, 1f, listener)
            }
        }

        awaitClose {
            runCatching { locationManager.removeUpdates(listener) }
        }
    }

    /**
     * Розрахунок геодезичної відстані в метрах між двома точками
     */
    fun calculateDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Int {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0].toInt()
    }

    fun formatCoordinates(lat: Double, lon: Double): String {
        return "${String.format(Locale.US, "%.5f", lat)}° N, ${String.format(Locale.US, "%.5f", lon)}° E"
    }
}