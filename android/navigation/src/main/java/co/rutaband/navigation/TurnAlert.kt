package co.rutaband.navigation

/** Decide cuándo vibrar por un giro: una sola vez, unos 8 segundos antes. */
class TurnAlert {
    private var street = ""
    private var lastMetres = Int.MAX_VALUE
    private var done = false

    fun update(text: MapsText?, speedKmh: Int): Boolean {
        val metres = text?.metres ?: return false
        // Otra calle, o la distancia vuelve a crecer: es una maniobra nueva.
        if (text.street != street || metres > lastMetres + 50) done = false
        street = text.street
        lastMetres = metres
        if (done || metres > maxOf(60, speedKmh * 8 * 10 / 36)) return false
        done = true
        return true
    }
}
