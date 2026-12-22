package co.rutaband.app.mifitness

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import android.provider.Settings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/** La pulsera acepta un solo acompañante, y Mi Fitness la ocupa mientras tenga permiso de Bluetooth. */
class MiFitness(private val context: Context) {
    /** Estado de Shizuku, la app opcional que permite cambiar ese permiso con un toque. */
    enum class OneTouch { MISSING, STOPPED, NOT_ALLOWED, READY }

    private val turn = Mutex()

    val installed get() = isInstalled(PACKAGE)

    val holdsBand get() = context.packageManager
        .checkPermission(Manifest.permission.BLUETOOTH_CONNECT, PACKAGE) == PackageManager.PERMISSION_GRANTED

    val oneTouch get() = when {
        !isInstalled(SHIZUKU) -> OneTouch.MISSING
        !Shizuku.pingBinder() -> OneTouch.STOPPED
        runCatching { Shizuku.checkSelfPermission() }.getOrNull() != PackageManager.PERMISSION_GRANTED -> OneTouch.NOT_ALLOWED
        else -> OneTouch.READY
    }

    val canSwitch get() = oneTouch == OneTouch.READY

    /** Da o quita el permiso con Shizuku. Devuelve false si no fue posible. */
    suspend fun setBluetooth(allowed: Boolean): Boolean = turn.withLock {
        if (!installed || !canSwitch) return false
        val binder = CompletableDeferred<IBinder>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) { binder.complete(service) }
            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        val args = Shizuku.UserServiceArgs(ComponentName(context, BluetoothSwitch::class.java))
            .daemon(false).processNameSuffix("bluetooth").version(1)
        runCatching {
            Shizuku.bindUserService(args, connection)
            withTimeoutOrNull(TIMEOUT_MS) {
                val remote = IBluetoothSwitch.Stub.asInterface(binder.await())
                withContext(Dispatchers.IO) { remote.setAllowed(allowed) }
            }
        }.also { runCatching { Shizuku.unbindUserService(args, connection, true) } }
        return holdsBand == allowed
    }

    /** Android no deja abrir directamente la página del permiso, solo la de la app. */
    fun settings() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$PACKAGE"))

    fun oneTouchSetup() = context.packageManager.getLaunchIntentForPackage(SHIZUKU)
        ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))

    fun askOneTouch() = runCatching { Shizuku.requestPermission(1) }

    private fun isInstalled(name: String) = runCatching { context.packageManager.getPackageInfo(name, 0) }.isSuccess

    companion object {
        const val PACKAGE = "com.xiaomi.wearable"
        val PERMISSIONS = listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        private const val SHIZUKU = "moe.shizuku.privileged.api"
        private const val TIMEOUT_MS = 8_000L
    }
}
