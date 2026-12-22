package co.rutaband.app.map

import org.junit.Assert.assertEquals
import org.junit.Test

class PositionTest {
    private val cali = Position(3.45, -76.53, 0f, 40)

    @Test fun `adelanta el centro hacia el norte`() {
        val point = cali.ahead(111.32)
        assertEquals(3.451, point.latitude, 1e-6)
        assertEquals(-76.53, point.longitude, 1e-6)
    }

    @Test fun `adelanta el centro hacia el este`() {
        val point = cali.copy(bearing = 90f).ahead(111.32)
        assertEquals(3.45, point.latitude, 1e-6)
        assertEquals(-76.528998, point.longitude, 1e-5)
    }

    @Test fun `la escala se reduce a la mitad por nivel`() =
        assertEquals(metresPerPixel(3.45, 15.0) / 2, metresPerPixel(3.45, 16.0), 1e-9)
}
