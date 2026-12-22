package co.rutaband.band

import co.rutaband.band.MiFitnessLog.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MiFitnessLogTest {
    private val key = "0123456789abcdef0123456789abcdef"

    private fun read(vararg files: String) = MiFitnessLog.read(ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            files.forEachIndexed { i, text -> zip.putNextEntry(ZipEntry("$i.log")); zip.write(text.toByteArray()); zip.closeEntry() }
        }
    }.toByteArray().inputStream())

    private fun found(result: Result) = (result as Result.Found).key

    @Test fun `encuentra la clave aunque se repita`() {
        assertEquals(key, found(read("nada", """{"encryptKey":"$key"}""", "encrypt_key=${key.uppercase()}")))
    }

    @Test fun `la encuentra en cualquier punto del bloque`() {
        for (offset in 65_536 - 60..65_536 + 5) assertEquals(key, found(read("x".repeat(offset) + " encryptKey: $key" + " y".repeat(300))))
    }

    @Test fun `distingue no tenerla de tener varias`() {
        assertEquals(Result.None, read("encryptKey: 1234", "encryptKey: ${key}0"))
        assertEquals(Result.Several, read("encryptKey: $key", "encryptKey: ${key.reversed()}"))
    }

    @Test fun `un archivo que no es zip no tiene clave`() = assertTrue(MiFitnessLog.read("hola".byteInputStream()) == Result.None)
}
