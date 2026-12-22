package co.rutaband.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnAlertTest {
    private fun at(distance: String, unit: String = "m", street: String = "Cl. 5") = MapsText(distance, unit, street, "")

    @Test fun `vibra una vez por maniobra y antes si vas mas rapido`() {
        val alert = TurnAlert()
        assertFalse(alert.update(at("1,2", "km"), 50))
        assertFalse(alert.update(at("150"), 50))
        assertTrue(alert.update(at("110"), 50))
        assertFalse(alert.update(at("40"), 50))
        assertTrue(alert.update(at("50", street = "Cra. 1"), 20))
    }

    @Test fun `una segunda maniobra en la misma calle tambien avisa`() {
        val alert = TurnAlert()
        assertTrue(alert.update(at("30"), 20))
        assertFalse(alert.update(at("400"), 20))
        assertTrue(alert.update(at("60"), 20))
    }

    @Test fun `convierte la distancia a metros`() {
        assertEquals(1400, at("1,4", "km").metres)
        assertEquals(null, at("300", "ft").metres)
    }

    @Test fun `la vibracion se puede anticipar o apagar`() {
        assertTrue(TurnAlert().update(at("200"), 50, TurnBuzz.EARLY))
        assertFalse(TurnAlert().update(at("200"), 50, TurnBuzz.NORMAL))
        assertFalse(TurnAlert().update(at("10"), 50, TurnBuzz.OFF))
    }
}
