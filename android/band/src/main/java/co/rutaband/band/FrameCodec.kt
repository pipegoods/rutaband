package co.rutaband.band

/** Parte una imagen en mensajes que la app de la pulsera sabe volver a unir. */
object FrameCodec {
    // Múltiplo de 4: solo el último trozo de base64 puede llevar relleno.
    private const val CHUNK = 6000

    fun encode(id: Int, base64: String): List<String> {
        val parts = base64.chunked(CHUNK)
        return parts.mapIndexed { i, part -> """{"t":"img","id":$id,"i":$i,"n":${parts.size},"d":"$part"}""" }
    }
}
