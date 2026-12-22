package co.rutaband.app.map

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.roundToInt

/** Posición del teléfono una vez por segundo. Requiere el permiso de ubicación ya concedido. */
@SuppressLint("MissingPermission")
fun positions(context: Context): Flow<Position> = callbackFlow {
    val manager = context.getSystemService(LocationManager::class.java)
    var bearing = 0f
    val listener = LocationListener { fix: Location ->
        // Casi parado el rumbo del GPS es ruido: se conserva el último bueno.
        if (fix.hasBearing() && fix.speed > 1.5f) bearing = fix.bearing
        trySend(Position(fix.latitude, fix.longitude, bearing, (fix.speed * 3.6f).roundToInt()))
    }
    val request = LocationRequest.Builder(1_000).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
    manager.requestLocationUpdates(LocationManager.FUSED_PROVIDER, request, context.mainExecutor, listener)
    awaitClose { manager.removeUpdates(listener) }
}
