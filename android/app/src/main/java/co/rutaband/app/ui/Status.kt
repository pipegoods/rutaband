package co.rutaband.app.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import co.rutaband.app.mifitness.MiFitness
import co.rutaband.app.rutaBand
import co.rutaband.band.BandKeyStore
import co.rutaband.navigation.MapsListener

/** Permisos y apps de los que depende RutaBand. Android no avisa cuando cambian: se consulta con la pantalla abierta. */
data class Status(
    val bluetooth: Boolean,
    val maps: Boolean,
    val key: Boolean,
    val location: Boolean,
    val notifications: Boolean,
    val miFitness: Boolean,
    val holdsBand: Boolean,
    val oneTouch: MiFitness.OneTouch,
) {
    val missing get() = listOf(bluetooth, maps, key).count { !it }

    companion object {
        fun read(context: Context): Status {
            val app = context.rutaBand.miFitness
            fun granted(name: String) = context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
            return Status(
                bluetooth = granted(Manifest.permission.BLUETOOTH_CONNECT),
                maps = context.getSystemService(NotificationManager::class.java)
                    .isNotificationListenerAccessGranted(ComponentName(context, MapsListener::class.java)),
                key = BandKeyStore(context).saved,
                location = granted(Manifest.permission.ACCESS_FINE_LOCATION),
                notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
                miFitness = app.installed,
                holdsBand = app.holdsBand,
                oneTouch = app.oneTouch,
            )
        }
    }
}
