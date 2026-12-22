package co.rutaband.navigation

/** Con cuánta anticipación vibrar por un giro. A baja velocidad manda la distancia mínima. */
enum class TurnBuzz(internal val seconds: Int, internal val minimumMetres: Int) { OFF(0, 0), NORMAL(8, 60), EARLY(15, 120) }

/** Decide cuándo vibrar por un giro: una sola vez por maniobra. */
class TurnAlert {
    private var street = ""
    private var lastMetres = Int.MAX_VALUE
    private var done = false

    fun update(text: MapsText?, speedKmh: Int, buzz: TurnBuzz = TurnBuzz.NORMAL): Boolean {
        val metres = text?.metres ?: return false
        // Otra calle, o la distancia vuelve a crecer: es una maniobra nueva.
        if (text.street != street || metres > lastMetres + 50) done = false
        street = text.street
        lastMetres = metres
        if (buzz == TurnBuzz.OFF || done || metres > maxOf(buzz.minimumMetres, speedKmh * buzz.seconds * 10 / 36)) return false
        done = true
        return true
    }
}
