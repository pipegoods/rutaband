package co.rutaband.navigation

import java.util.Locale

/** Texto de una indicación, ya separado para la pantalla. */
data class MapsText(val distance: String, val unit: String, val street: String, val footer: String) {
    /** Distancia en metros, o null si Maps no la da en metros o kilómetros. */
    val metres: Int? get() = when (unit) {
        "m" -> distance.replace(Regex("[.,]"), "").toIntOrNull()
        "km" -> distance.replace(',', '.').toDoubleOrNull()?.let { (it * 1000).toInt() }
        else -> null
    }

    companion object {
        private val DISTANCE = Regex("""^(\d[\d.,]*)\s*(km|m|mi|ft|pies)\b[\s·:-]*(.*)$""", RegexOption.IGNORE_CASE)
        private val STREET = listOf(Regex("""\s(?:hacia|por)\s+(.+)$"""), Regex("""\sen\s+(.+)$"""))
        private val ARRIVAL = Regex("""(\d{1,2}:\d{2})\s*([ap])?\.?\s*(?:m\b)?""", RegexOption.IGNORE_CASE)

        /**
         * @param title "60 m · Gira a la izquierda hacia Av. 6 Nte."
         * @param text línea secundaria; las versiones antiguas de Maps ponen aquí la instrucción
         * @param arrival "Llegada: 8:55 p. m."
         * @param street calle que Maps publica aparte en algunos teléfonos
         * @param remaining metros que faltan para el destino
         */
        fun parse(title: String, text: String = "", arrival: String = "", street: String = "", remaining: Int = 0): MapsText? {
            val clean = clean(title)
            val match = DISTANCE.find(clean)
            val instruction = (match?.groupValues?.get(3) ?: clean).ifBlank { clean(text) }
            if (match == null && instruction.isBlank()) return null
            return MapsText(
                distance = match?.groupValues?.get(1).orEmpty(),
                unit = match?.groupValues?.get(2).orEmpty().lowercase(),
                street = clean(street).ifBlank { streetOf(instruction) },
                footer = listOf(remainingText(remaining), arrivalText(clean(arrival))).filter(String::isNotEmpty).joinToString(" · "),
            )
        }

        private fun streetOf(instruction: String) =
            STREET.firstNotNullOfOrNull { it.find(instruction)?.groupValues?.get(1) } ?: instruction

        private fun arrivalText(value: String) = ARRIVAL.find(value)?.let {
            val half = it.groupValues[2].lowercase()
            it.groupValues[1] + if (half.isEmpty()) "" else " ${half}m"
        }.orEmpty()

        internal fun remainingText(metres: Int) = when {
            metres <= 0 -> ""
            metres < 1_000 -> "$metres m"
            metres < 100_000 -> String.format(Locale.forLanguageTag("es-CO"), "%.1f km", metres / 1000.0)
            else -> "${metres / 1000} km"
        }

        // Maps mezcla espacios duros y marcas invisibles de dirección de texto.
        private fun clean(value: String) = value.replace(Regex("[\\u00a0\\u202f\\u2007]"), " ")
            .replace(Regex("[\\u200b-\\u200f\\u202a-\\u202e\\u2066-\\u2069]"), "").trim()
    }
}
