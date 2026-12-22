package co.rutaband.app.screen

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/** PNG de 16 colores: pesa unas tres veces menos que el normal y llega antes por Bluetooth. */
object PalettePng {
    // Grises para calles y texto, tres tonos de la indicación, azul de la velocidad, rojos de alerta, agua, amarillo y parques.
    private val BASE = intArrayOf(
        0x000000, 0xffc800, 0x4a4d52, 0x6f7680, 0x92989f, 0xb4bac2, 0xd8dce0, 0xffffff,
        0, 0, 0, 0x0046e6, 0xe61414, 0x8099f0, 0x0a3a66, 0x062b12,
    )

    /** Los tonos oscuros suavizan los bordes de la flecha y del texto. */
    internal fun palette(accent: Int) = BASE.copyOf().also {
        for (shade in 0..2) it[8 + shade] = listOf(16, 8, 0).fold(0) { rgb, shift ->
            rgb or ((accent shr shift and 255) * (3 - shade) / 3 shl shift)
        }
    }

    fun encode(pixels: IntArray, width: Int, height: Int, accent: Int): ByteArray {
        val palette = palette(accent)
        val stride = (width + 1) / 2
        val rows = ByteArray((stride + 1) * height)
        var lastColor = -1
        var lastIndex = 0
        for (y in 0 until height) for (x in 0 until width) {
            val color = pixels[y * width + x] and 0xffffff
            if (color != lastColor) {
                lastColor = color
                lastIndex = nearest(color, palette)
            }
            val at = y * (stride + 1) + 1 + x / 2
            rows[at] = (rows[at].toInt() or (lastIndex shl if (x % 2 == 0) 4 else 0)).toByte()
        }
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a))
        chunk(out, "IHDR") { writeInt(width); writeInt(height); write(byteArrayOf(4, 3, 0, 0, 0)) }
        chunk(out, "PLTE") { palette.forEach { writeByte(it shr 16); writeByte(it shr 8); writeByte(it) } }
        chunk(out, "IDAT") { DeflaterOutputStream(this, Deflater(Deflater.BEST_COMPRESSION)).apply { write(rows); finish() } }
        chunk(out, "IEND") {}
        return out.toByteArray()
    }

    internal fun nearest(color: Int, palette: IntArray): Int = palette.indices.minBy {
        val r = (color shr 16 and 255) - (palette[it] shr 16 and 255)
        val g = (color shr 8 and 255) - (palette[it] shr 8 and 255)
        val b = (color and 255) - (palette[it] and 255)
        r * r + g * g + b * b
    }

    private fun chunk(out: ByteArrayOutputStream, type: String, body: DataOutputStream.() -> Unit) {
        val content = ByteArrayOutputStream()
        DataOutputStream(content).apply { writeBytes(type); body(); flush() }
        val bytes = content.toByteArray()
        DataOutputStream(out).apply {
            writeInt(bytes.size - 4)
            write(bytes)
            writeInt(CRC32().apply { update(bytes) }.value.toInt())
        }
    }
}
