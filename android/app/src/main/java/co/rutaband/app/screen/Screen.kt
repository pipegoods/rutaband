package co.rutaband.app.screen

import android.graphics.Bitmap
import android.graphics.Matrix
import co.rutaband.navigation.Maneuver
import co.rutaband.roads.RoadAlert

/** Todo lo que se dibuja en un momento dado. Lo que falta simplemente no aparece. */
class Screen(val maneuver: Maneuver?, val map: Bitmap?, val speedKmh: Int?, val clock: String?,
             val limit: Int? = null, val alert: RoadAlert? = null) {
    /** Margen de 2 km/h por la imprecisión del GPS. */
    val speeding get() = limit != null && speedKmh != null && speedKmh > limit + 2
}

/**
 * Cómo se lleva la pulsera. Los grados giran el dibujo hacia la pantalla vertical de la Band 10.
 * Con la mano en el manubrio, la parte alta de la pulsera apunta a la izquierda en el brazo
 * izquierdo y a la derecha en el derecho.
 */
enum class Orientation(val degrees: Int) {
    LEFT_ARM(90), RIGHT_ARM(270), PORTRAIT(0), PORTRAIT_FLIPPED(180);

    val landscape get() = degrees % 180 == 90

    /** Tamaño del mapa para esta orientación. Sin indicación ocupa toda la pantalla. */
    fun mapSize(guided: Boolean) = when {
        landscape -> (if (guided) ScreenRenderer.LONG - ScreenRenderer.PANEL else ScreenRenderer.LONG) to ScreenRenderer.SHORT
        else -> ScreenRenderer.SHORT to if (guided) ScreenRenderer.PORTRAIT_MAP else ScreenRenderer.LONG
    }
}

/** Endereza la imagen para mostrarla en el teléfono. */
fun Bitmap.upright(orientation: Orientation): Bitmap = if (orientation == Orientation.PORTRAIT) this else
    Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(-orientation.degrees.toFloat()) }, true)
