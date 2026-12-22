package co.rutaband.band

import java.io.InputStream
import java.util.zip.ZipInputStream

/** Busca la clave de la pulsera en el registro que exporta Mi Fitness. No guarda ni muestra nada más. */
object MiFitnessLog {
    sealed interface Result {
        class Found(val key: String) : Result
        data object None : Result
        data object Several : Result
    }

    private val KEY = Regex("""encrypt_?key\W{1,6}([0-9a-f]{32})(?!\w)""", RegexOption.IGNORE_CASE)
    private const val BLOCK = 1 shl 16
    // Más largo que cualquier coincidencia: una clave partida entre dos bloques se encuentra igual.
    private const val OVERLAP = 128

    fun read(zip: InputStream): Result {
        val keys = mutableSetOf<String>()
        ZipInputStream(zip).use { log ->
            while (log.nextEntry != null) scan(log, keys)
        }
        return when (keys.size) {
            0 -> Result.None
            1 -> Result.Found(keys.single())
            else -> Result.Several
        }
    }

    private fun scan(entry: InputStream, keys: MutableSet<String>) {
        val block = ByteArray(BLOCK)
        var tail = ""
        while (true) {
            val size = entry.read(block)
            val text = tail + if (size > 0) String(block, 0, size, Charsets.ISO_8859_1) else ""
            KEY.findAll(text).filter { size < 0 || it.range.last < text.lastIndex }.forEach { keys += it.groupValues[1].lowercase() }
            if (size < 0) return
            tail = text.takeLast(OVERLAP)
        }
    }
}
