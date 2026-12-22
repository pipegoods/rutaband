package co.rutaband.app.screen

import co.rutaband.app.settings.Accent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.util.zip.InflaterInputStream

class PalettePngTest {
    private val green = 0x00ff78
    private val palette = PalettePng.palette(green)

    @Test fun `conserva los colores de la paleta y ajusta los demas`() {
        palette.forEachIndexed { index, color -> assertEquals(index, PalettePng.nearest(color, palette)) }
        assertEquals(7, PalettePng.nearest(0xfafafa, palette))
        assertEquals(8, PalettePng.nearest(0x08f474, palette))
        assertEquals(12, PalettePng.nearest(0xe01818, palette))
    }

    @Test fun `empaqueta dos pixeles por byte y rellena el ancho impar`() {
        val p = palette
        val png = PalettePng.encode(intArrayOf(p[1], p[2], p[3], p[4], p[5], p[6]), 3, 2, green)
        // Firma 8, IHDR 25, PLTE 12 + 48: el siguiente bloque es IDAT.
        val length = ByteBuffer.wrap(png, 93, 4).int
        assertEquals("IDAT", String(png, 97, 4))
        val rows = InflaterInputStream(png.inputStream(101, length)).readBytes()
        assertArrayEquals(byteArrayOf(0, 0x12, 0x30, 0, 0x45, 0x60), rows)
    }

    @Test fun `el color elegido llega intacto a la pulsera`() {
        for (accent in Accent.entries) assertEquals(accent.rgb, PalettePng.palette(accent.rgb).let { it[PalettePng.nearest(accent.rgb, it)] })
    }
}
