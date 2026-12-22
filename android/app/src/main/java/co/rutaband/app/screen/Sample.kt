package co.rutaband.app.screen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import co.rutaband.app.BuildConfig
import co.rutaband.app.NavigationService
import co.rutaband.app.R
import co.rutaband.app.map.MapRenderer
import co.rutaband.app.map.Position
import co.rutaband.app.settings.Settings
import co.rutaband.navigation.Maneuver
import co.rutaband.navigation.MapsText
import co.rutaband.roads.AlertKind
import co.rutaband.roads.RoadAlert
import java.io.File

/** Ejemplo fijo en el centro de Cali, dibujado con el mismo código que usa la pulsera. */
class Sample(private val context: Context) {
    private val map by lazy { MapRenderer(context) }
    private val maps = mutableMapOf<List<Any>, Bitmap>()
    private val maneuver by lazy {
        val icon = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888)
        context.getDrawable(R.drawable.ic_turn)!!.apply { setBounds(0, 0, 180, 180) }.draw(Canvas(icon))
        Maneuver(MapsText("120", "m", "Cl. 5", "4,2 km · 8:55 pm"), icon)
    }

    suspend fun render(settings: Settings): Bitmap {
        val alert = ALERTS.find { it.kind in settings.visibleAlerts }
        val screen = settings.screen(maneuver, map(settings), POSITION.speedKmh, NavigationService.clock(), limit = 30, alert)
        val image = ScreenRenderer().render(screen, settings.orientation, settings.accent.argb)
        if (BuildConfig.DEBUG) File(context.cacheDir, "screen.png").writeBytes(ScreenRenderer.png(image, settings.accent.argb))
        return image.upright(settings.orientation)
    }

    /** Cambiar un color no debe volver a pedir el mapa. */
    private suspend fun map(settings: Settings): Bitmap? {
        val (width, height) = settings.mapSize(guided = true) ?: return null
        val key = listOf(width, height, settings.zoom, settings.streets)
        return maps[key] ?: map.render(POSITION, width, height, settings.zoom.offset, settings.streets)?.also { maps[key] = it }
    }

    fun close() {
        if (maps.isNotEmpty()) map.close()
    }

    private companion object {
        val POSITION = Position(3.4516, -76.5320, 30f, 38)
        val ALERTS = listOf(RoadAlert(AlertKind.CAMERA, 180, 30, 0), RoadAlert(AlertKind.BUMP, 80, null, 1), RoadAlert(AlertKind.RAIL, 150, null, 2))
    }
}
