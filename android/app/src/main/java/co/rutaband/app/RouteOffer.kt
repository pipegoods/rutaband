package co.rutaband.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.rutaband.band.BandKeyStore
import co.rutaband.navigation.MapsListener

/** Avisos que ahorran abrir la app: al empezar una ruta y al terminarla. */
class RouteOffer(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun show() {
        if (!BandKeyStore(context).saved) return
        val miFitness = context.rutaBand.miFitness
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        // Si Mi Fitness ocupa la pulsera y no hay Shizuku, hace falta la pantalla para explicar qué tocar.
        val start = if (miFitness.holdsBand && !miFitness.canSwitch) open else PendingIntent.getForegroundService(
            context, 2, Intent(context, NavigationService::class.java), PendingIntent.FLAG_IMMUTABLE)
        val dismiss = PendingIntent.getBroadcast(context, 3, Intent(context, Dismiss::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(OFFER, builder(R.string.offer_title)
            .setContentText(MapsListener.current.value?.text?.footer)
            // Plegado, el aviso esconde los botones: tocarlo también inicia.
            .setContentIntent(start)
            .addAction(Notification.Action.Builder(null, context.getString(R.string.offer_show), start).build())
            .addAction(Notification.Action.Builder(null, context.getString(R.string.offer_dismiss), dismiss).build())
            .build())
    }

    fun hide() = manager.cancel(OFFER)

    fun remindReturn() {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(RETURN, builder(R.string.return_title).setContentText(context.getString(R.string.return_text))
            .setContentIntent(open).build())
    }

    fun hideReturn() = manager.cancel(RETURN)

    private fun builder(title: Int): Notification.Builder {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_routes), NotificationManager.IMPORTANCE_HIGH))
        return Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(title)).setAutoCancel(true)
    }

    class Dismiss : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = RouteOffer(context).hide()
    }

    private companion object {
        const val CHANNEL = "routes"
        const val OFFER = 2
        const val RETURN = 3
    }
}
