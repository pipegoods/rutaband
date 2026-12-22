package co.rutaband.app.settings

import co.rutaband.app.screen.Orientation
import co.rutaband.app.screen.Screen
import co.rutaband.navigation.Maneuver
import co.rutaband.navigation.TurnBuzz
import co.rutaband.roads.AlertKind
import co.rutaband.roads.RoadAlert
import android.graphics.Bitmap

/** Colores que se distinguen al sol. El rojo queda fuera: está reservado para las alertas. */
enum class Accent(val rgb: Int) {
    GREEN(0x00ff78), WHITE(0xffffff), YELLOW(0xffe600), CYAN(0x00e5ff), ORANGE(0xff9100);

    val argb get() = rgb or (0xff shl 24)
}

enum class Layout { BOTH, ARROW, MAP }

enum class Zoom(val offset: Double) { CLOSE(1.0), NORMAL(0.0), FAR(-1.0) }

enum class AlertMode { BUZZ, SHOW, HIDE }

/** Todo lo que se puede personalizar. Los valores iniciales son los de la versión 0.3. */
data class Settings(
    val orientation: Orientation = Orientation.LEFT_ARM,
    val accent: Accent = Accent.GREEN,
    val layout: Layout = Layout.BOTH,
    val zoom: Zoom = Zoom.NORMAL,
    val speed: Boolean = true,
    val limit: Boolean = true,
    val clock: Boolean = true,
    val arrival: Boolean = true,
    val streets: Boolean = true,
    val camera: AlertMode = AlertMode.BUZZ,
    val bump: AlertMode = AlertMode.SHOW,
    val rail: AlertMode = AlertMode.SHOW,
    val turn: TurnBuzz = TurnBuzz.NORMAL,
) {
    fun mode(kind: AlertKind) = when (kind) {
        AlertKind.CAMERA -> camera
        AlertKind.BUMP -> bump
        AlertKind.RAIL -> rail
    }

    val visibleAlerts get() = AlertKind.entries.filterTo(mutableSetOf()) { mode(it) != AlertMode.HIDE }

    /** Tamaño del mapa, o null si no hace falta pedirlo. */
    fun mapSize(guided: Boolean) =
        if (layout == Layout.ARROW) null else orientation.mapSize(guided && layout == Layout.BOTH)

    /** Quita lo que no se quiere ver. Sin mapa, la indicación se muestra aunque se haya elegido solo el mapa. */
    fun screen(maneuver: Maneuver?, map: Bitmap?, speedKmh: Int?, clock: String, limit: Int?, alert: RoadAlert?) = Screen(
        maneuver = maneuver?.takeUnless { layout == Layout.MAP && map != null }
            ?.let { if (arrival) it else Maneuver(it.text.copy(footer = ""), it.icon) },
        map = map,
        speedKmh = speedKmh.takeIf { speed },
        clock = clock.takeIf { this.clock },
        limit = limit.takeIf { this.limit },
        alert = alert?.takeIf { mode(it.kind) != AlertMode.HIDE },
    )
}
