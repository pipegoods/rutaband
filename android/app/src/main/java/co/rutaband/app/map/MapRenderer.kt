package co.rutaband.app.map

import android.content.Context
import android.graphics.Bitmap
import co.rutaband.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import kotlin.coroutines.resume

/** Dibuja el mapa con el rumbo hacia arriba. MapLibre exige usarlo siempre desde el hilo principal. */
class MapRenderer(private val context: Context) {
    private val style = context.resources.openRawResource(R.raw.map_style).bufferedReader().use { it.readText() }
    private var snapshotter: MapSnapshotter? = null
    private var size = 0 to 0

    init {
        MapLibre.getInstance(context)
    }

    /** Devuelve null si el mapa no llega a tiempo; la indicación se muestra igual. */
    suspend fun render(position: Position, width: Int, height: Int): Bitmap? {
        val current = snapshotter?.takeIf { size == width to height } ?: create(width, height)
        val zoom = if (position.speedKmh > 70) 15.0 else 16.0
        val centre = position.ahead((PUCK_HEIGHT - 0.5) * height * metresPerPixel(position.latitude, zoom))
        current.setCameraPosition(CameraPosition.Builder()
            .target(LatLng(centre.latitude, centre.longitude)).bearing(position.bearing.toDouble()).zoom(zoom).build())
        return try {
            val map = withTimeoutOrNull(TIMEOUT_MS) {
                suspendCancellableCoroutine<Bitmap?> { result ->
                    current.start({ if (result.isActive) result.resume(it.bitmap) }, { if (result.isActive) result.resume(null) })
                }
            }
            if (map == null) current.cancel()
            map
        } catch (e: CancellationException) {
            current.cancel()
            throw e
        }
    }

    fun close() {
        snapshotter?.cancel()
        snapshotter = null
    }

    private fun create(width: Int, height: Int): MapSnapshotter {
        close()
        size = width to height
        return MapSnapshotter(context, MapSnapshotter.Options(width, height)
            .withPixelRatio(1f)
            .withStyleBuilder(Style.Builder().fromJson(style))
            .withLogo(false)
            .withAttribution(false)).also { snapshotter = it }
    }

    companion object {
        /** Altura de la moto dentro del mapa: más cerca del borde inferior para ver lo que viene. */
        const val PUCK_HEIGHT = 0.72f
        private const val TIMEOUT_MS = 4_000L
    }
}
