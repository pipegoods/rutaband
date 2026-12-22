package co.rutaband.app.ui

import co.rutaband.band.BandLink

/** Qué mostrar en Inicio. Cada etapa tiene un solo botón principal. */
enum class HomeStage { SETUP, BUSY, READY, CONNECTING, CONNECTED, ERROR, RETURN }

/**
 * @param holdsBand Mi Fitness conserva su permiso de Bluetooth
 * @param canSwitch RutaBand puede cambiar ese permiso por su cuenta
 */
fun homeStage(missingSteps: Int, state: BandLink.State?, holdsBand: Boolean, canSwitch: Boolean, rideEnded: Boolean, miFitness: Boolean = true) = when {
    state == BandLink.State.Ready -> HomeStage.CONNECTED
    state is BandLink.State.Failed && !state.retry -> HomeStage.ERROR
    state == null && missingSteps > 0 -> HomeStage.SETUP
    holdsBand && !canSwitch -> HomeStage.BUSY
    state != null -> HomeStage.CONNECTING
    rideEnded && miFitness && !holdsBand -> HomeStage.RETURN
    else -> HomeStage.READY
}
