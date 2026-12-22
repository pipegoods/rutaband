package co.rutaband.app.settings

import co.rutaband.app.screen.Orientation
import co.rutaband.navigation.Maneuver
import co.rutaband.navigation.MapsText
import co.rutaband.roads.AlertKind
import co.rutaband.roads.RoadAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsTest {
    private val maneuver = Maneuver(MapsText("120", "m", "Cl. 5", "4,2 km · 8:55 pm"), null)
    private fun Settings.sample(kind: AlertKind = AlertKind.CAMERA) = screen(maneuver, null, 50, "8:40", 30, RoadAlert(kind, 100, null, 1))

    @Test fun `por defecto se ve todo`() {
        val screen = Settings().sample()
        assertEquals("4,2 km · 8:55 pm", screen.maneuver!!.text.footer)
        assertEquals(listOf(50, "8:40", 30), listOf(screen.speedKmh, screen.clock, screen.limit))
        assertNotNull(screen.alert)
    }

    @Test fun `cada dato se oculta por separado`() {
        assertNull(Settings(speed = false).sample().speedKmh)
        assertNull(Settings(limit = false).sample().limit)
        assertNull(Settings(clock = false).sample().clock)
        val screen = Settings(arrival = false).sample()
        assertEquals("", screen.maneuver!!.text.footer)
        assertEquals("Cl. 5", screen.maneuver.text.street)
    }

    @Test fun `ocultar un tipo de aviso no afecta a los demas`() {
        val settings = Settings(bump = AlertMode.HIDE)
        assertNull(settings.sample(AlertKind.BUMP).alert)
        assertNotNull(settings.sample(AlertKind.CAMERA).alert)
        assertEquals(setOf(AlertKind.CAMERA, AlertKind.RAIL), settings.visibleAlerts)
    }

    @Test fun `solo flecha no pide mapa y solo mapa lo pide completo`() {
        assertNull(Settings(layout = Layout.ARROW).mapSize(true))
        assertEquals(520 to 212, Settings(layout = Layout.MAP).mapSize(true))
        assertEquals(300 to 212, Settings().mapSize(true))
        assertEquals(212 to 270, Settings(orientation = Orientation.PORTRAIT).mapSize(true))
    }

    @Test fun `solo mapa conserva la indicacion si el mapa no llega`() = assertNotNull(Settings(layout = Layout.MAP).sample().maneuver)
}
