package co.rutaband.roads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

class RoadMapTest {
    // Celda (345, -7654): esquina en 3.45, -76.54. Una vía sur-norte de 60/40 y otra paralela a 55 m sin dato.
    private val map = RoadMap(ByteArrayOutputStream().also { out ->
        DataOutputStream(out).apply {
            writeBytes("RBR1"); writeInt(1); writeInt(345); writeInt(-7654); writeInt(20)
            writeShort(2)
            for ((limits, column) in listOf((60 to 40) to 5000, (0 to 0) to 5500)) {
                writeByte(limits.first); writeByte(limits.second); writeByte(0); writeByte(2)
                writeShort(1000); writeShort(column); writeShort(9000); writeShort(column)
            }
            writeShort(2)
            writeByte(1); writeByte(50); writeByte(255); writeShort(7000); writeShort(5000)
            writeByte(2); writeByte(0); writeByte(255); writeShort(5500); writeShort(5500)
        }
    }.toByteArray())

    @Test fun `usa el limite del sentido de marcha`() {
        assertEquals(60, map.limit(3.455, -76.535, 5f))
        assertEquals(40, map.limit(3.455, -76.535, 182f))
    }

    @Test fun `no inventa el limite de la paralela ni de la transversal`() {
        assertNull(map.limit(3.455, -76.5345, 0f))
        assertNull(map.limit(3.455, -76.535, 90f))
    }

    @Test fun `avisa de la camara solo por delante y en rango`() {
        val alert = map.alert(3.455, -76.535, 0f)!!
        assertEquals(AlertKind.CAMERA, alert.kind)
        assertEquals(222.0, alert.metres.toDouble(), 2.0)
        assertEquals(50, alert.limit)
        assertNull(map.alert(3.455, -76.535, 180f))
        assertNull(map.alert(3.452, -76.535, 0f))
    }

    @Test fun `los datos reales de Colombia se leen`() {
        val real = RoadMap(File("src/main/assets/roads.bin").readBytes())
        val found = (0 until 4_000).count { real.limit(3.40 + (it / 40) * 0.0008, -76.55 + (it % 40) * 0.0012, 0f) != null }
        assert(found > 50) { "solo $found puntos de Cali con límite" }
    }

    @Test fun `un tipo oculto no tapa el siguiente aviso`() {
        assertEquals(AlertKind.BUMP, map.alert(3.4545, -76.5346, 0f)?.kind)
        assertEquals(AlertKind.CAMERA, map.alert(3.4545, -76.5349, 0f, setOf(AlertKind.CAMERA))?.kind)
        assertNull(map.alert(3.4545, -76.5349, 0f, emptySet()))
    }
}
