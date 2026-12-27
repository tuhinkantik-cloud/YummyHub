package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class GpsPoint(
    val lat: Double,
    val lng: Double,
    val bearingDeg: Double = 0.0,
    val speedMps: Float = 0f,
    val isSimulated: Boolean = false
)

class LiveLocationTracker(private val context: Context) {

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun getLastLocationOrNull(): GpsPoint? {
        if (!hasLocationPermission()) return null
        return try {
            val loc: Location? = fusedClient.lastLocation.await()
            loc?.let { GpsPoint(it.latitude, it.longitude, it.bearing.toDouble(), it.speed, false) }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun locationUpdatesFlow(intervalMillis: Long = 3500L): Flow<GpsPoint> = callbackFlow {
        if (!hasLocationPermission()) {
            close(SecurityException("Location permission required for live GPS tracking."))
            return@callbackFlow
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMillis)
            .setMinUpdateIntervalMillis(2000L)
            .setMinUpdateDistanceMeters(3f)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                trySend(
                    GpsPoint(
                        lat = loc.latitude,
                        lng = loc.longitude,
                        bearingDeg = loc.bearing.toDouble(),
                        speedMps = loc.speed,
                        isSimulated = false
                    )
                )
            }
        }

        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (e: Exception) {
            close(e)
            return@callbackFlow
        }

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }
}

object GeoUtils {
    private const val EARTH_RADIUS_KM = 6371.0

    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun estimateEtaMinutes(distanceKm: Double): Int {
        // Local town scooter speed ~22 km/h in Khowai/Kalyanpur/Teliamura + 2 min handover
        val minutes = (distanceKm / 22.0 * 60.0).toInt() + 2
        return minutes.coerceIn(2, 60)
    }

    fun formatDistance(km: Double): String =
        if (km < 1.0) "${(km * 1000).toInt()} m"
        else String.format("%.1f km", km)

    fun calculateBearing(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaLambda = Math.toRadians(lng2 - lng1)
        val y = sin(deltaLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg % 360.0) + 360.0) % 360.0
    }
}
