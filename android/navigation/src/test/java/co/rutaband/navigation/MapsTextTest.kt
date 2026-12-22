package co.rutaband.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapsTextTest {
    @Test fun `lee la notificacion real de Google Maps en Colombia`() {
        val text = MapsText.parse("60 m · Gira a la izquierda hacia Av. 6 Nte.", arrival = "Llegada: 8:55 p. m.", remaining = 4_230)
        assertEquals(MapsText("60", "m", "Av. 6 Nte.", "4,2 km · 8:55 pm"), text)
    }

    @Test fun `prefiere la calle que Maps publica aparte`() {
        assertEquals("Av. 6 Nte.", MapsText.parse("1,4 km · Gira a la derecha", street = "Av. 6 Nte.")!!.street)
    }

    @Test fun `acepta espacios duros y hora de 24 horas`() {
        val text = MapsText.parse("1,4\u00a0km · Continúa por Cra. 1", arrival = "Llegada: 14:52", remaining = 4_230)
        assertEquals(MapsText("1,4", "km", "Cra. 1", "4,2 km · 14:52"), text)
    }

    @Test fun `acepta hora con espacio estrecho`() {
        assertEquals("8:55 am", MapsText.parse("60 m", "Gira", "Llegada: 8:55\u202fa.\u00a0m.")!!.footer)
    }

    @Test fun `la rotonda conserva la calle de salida`() {
        assertEquals("Cl. 5", MapsText.parse("200 m · En la rotonda, toma la segunda salida hacia Cl. 5")!!.street)
    }

    @Test fun `muestra la instruccion cuando no hay distancia ni calle`() {
        assertEquals(MapsText("", "", "Recalculando…", ""), MapsText.parse("Recalculando…"))
    }

    @Test fun `la instruccion puede venir en el texto`() {
        assertEquals("Cl. 9", MapsText.parse("50 m", "Gira a la derecha por Cl. 9")!!.street)
    }

    @Test fun `ignora una notificacion vacia`() = assertNull(MapsText.parse(""))
}
