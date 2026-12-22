package co.rutaband.app.map

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

data class Position(val latitude: Double, val longitude: Double, val bearing: Float, val speedKmh: Int) {
    /** Punto situado a [metres] en la dirección de marcha. */
    fun ahead(metres: Double): Position {
        val angle = Math.toRadians(bearing.toDouble())
        return copy(
            latitude = latitude + metres * cos(angle) / METRES_PER_DEGREE,
            longitude = longitude + metres * sin(angle) / (METRES_PER_DEGREE * cos(Math.toRadians(latitude))),
        )
    }

    private companion object {
        const val METRES_PER_DEGREE = 111_320.0
    }
}

/** Escala de los mapas vectoriales, que usan teselas de 512 px. */
fun metresPerPixel(latitude: Double, zoom: Double) =
    2 * PI * 6_378_137 * cos(Math.toRadians(latitude)) / (512 * 2.0.pow(zoom))
