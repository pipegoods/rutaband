package co.rutaband.app

import android.app.Application
import co.rutaband.app.mifitness.MiFitness
import co.rutaband.app.settings.SettingsStore
import co.rutaband.navigation.MapsListener
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Vive mientras Android mantiene la lectura de Google Maps, aunque la app no esté abierta. */
class RutaBandApp : Application() {
    val scope = MainScope()
    val settings by lazy { SettingsStore(this) }
    val miFitness by lazy { MiFitness(this) }

    /** Con la app a la vista, Inicio ya lo explica y el aviso sobra. */
    var visible = false

    override fun onCreate() {
        super.onCreate()
        val offer = RouteOffer(this)
        scope.launch {
            var offered = false
            MapsListener.current.map { it != null }.distinctUntilChanged().collectLatest { active ->
                if (active) {
                    if (!offered && NavigationService.state.value == null) offer.show()
                    offered = true
                } else {
                    offer.hide()
                    // Maps retira y vuelve a poner su aviso a veces: no es una ruta nueva.
                    delay(SAME_ROUTE_MS)
                    offered = false
                }
            }
        }
    }

    /** Al terminar, Mi Fitness recupera la pulsera. Sin Shizuku hay que recordárselo a la persona. */
    fun giveBandBack() {
        if (!miFitness.installed || miFitness.holdsBand) return
        scope.launch { if (!miFitness.setBluetooth(true) && !visible) RouteOffer(this@RutaBandApp).remindReturn() }
    }

    private companion object {
        const val SAME_ROUTE_MS = 60_000L
    }
}

val android.content.Context.rutaBand get() = applicationContext as RutaBandApp
