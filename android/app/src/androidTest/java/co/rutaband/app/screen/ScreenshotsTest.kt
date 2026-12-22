package co.rutaband.app.screen

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import co.rutaband.app.settings.Accent
import co.rutaband.app.settings.Layout
import co.rutaband.app.settings.Settings
import co.rutaband.app.settings.Zoom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Dibuja las variantes en segundo plano y las deja en `cache/screenshots` para revisarlas a ojo
 * o actualizar `docs/images`. Necesita internet para el mapa.
 */
class ScreenshotsTest {
    @Test fun dibujaLasVariantes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.cacheDir, "screenshots").apply { mkdirs() }
        val variants = mapOf(
            "horizontal" to Settings(),
            "vertical" to Settings(orientation = Orientation.PORTRAIT),
            "solo-flecha" to Settings(layout = Layout.ARROW, accent = Accent.ORANGE),
            "solo-mapa" to Settings(layout = Layout.MAP, accent = Accent.CYAN),
            "vertical-solo-mapa" to Settings(orientation = Orientation.PORTRAIT, layout = Layout.MAP, accent = Accent.YELLOW),
            "sin-datos" to Settings(speed = false, limit = false, clock = false, arrival = false, streets = false, zoom = Zoom.FAR),
        )
        withContext(Dispatchers.Main) {
            val sample = Sample(context)
            for ((name, settings) in variants) {
                val image = sample.render(settings)
                assertEquals(settings.orientation.landscape, image.width > image.height)
                File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            sample.close()
        }
    }
}
