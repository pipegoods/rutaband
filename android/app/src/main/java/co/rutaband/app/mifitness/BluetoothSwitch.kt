package co.rutaband.app.mifitness

import kotlin.system.exitProcess

/**
 * Corre dentro de Shizuku con permisos de `adb`. A propósito solo sabe hacer una cosa:
 * dar o quitar a Mi Fitness el permiso Dispositivos cercanos.
 */
class BluetoothSwitch : IBluetoothSwitch.Stub() {
    override fun destroy() = exitProcess(0)

    override fun setAllowed(allowed: Boolean): Boolean = MiFitness.PERMISSIONS.map {
        val process = ProcessBuilder("pm", if (allowed) "grant" else "revoke", MiFitness.PACKAGE, it)
            .redirectErrorStream(true).start()
        process.inputStream.readBytes()
        process.waitFor() == 0
    }.all { it }
}
