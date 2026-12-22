package co.rutaband.navigation

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class Maneuver(val text: MapsText, val icon: Bitmap?)

/** Lee solo la notificación de navegación de Google Maps. Las demás se descartan sin abrirlas. */
class MapsListener : NotificationListenerService() {
    private var activeKey: String? = null

    override fun onListenerConnected() {
        runCatching { activeNotifications }.getOrNull()?.forEach(::read)
    }

    override fun onListenerDisconnected() = clear()

    override fun onNotificationPosted(sbn: StatusBarNotification) = read(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key == activeKey) clear()
    }

    private fun clear() {
        activeKey = null
        mutableCurrent.value = null
    }

    private fun read(sbn: StatusBarNotification) {
        if (sbn.packageName != MAPS || !sbn.isOngoing) return
        val notification = sbn.notification
        if (notification.category != Notification.CATEGORY_NAVIGATION) return
        val extras = notification.extras
        val text = MapsText.parse(
            title = extras.text(Notification.EXTRA_TITLE),
            text = extras.text(Notification.EXTRA_TEXT),
            arrival = extras.text(Notification.EXTRA_SUB_TEXT),
            street = extras.text(SAMSUNG_STREET),
            remaining = extras.getInt(Notification.EXTRA_PROGRESS_MAX) - extras.getInt(Notification.EXTRA_PROGRESS),
        ) ?: return
        activeKey = sbn.key
        mutableCurrent.value = Maneuver(text, notification.getLargeIcon()?.let(::bitmap))
    }

    private fun bitmap(icon: Icon): Bitmap? = runCatching {
        val drawable = icon.loadDrawable(this) ?: return null
        Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888).also {
            drawable.setBounds(0, 0, ICON_SIZE, ICON_SIZE)
            drawable.draw(Canvas(it))
        }
    }.getOrNull()

    private fun Bundle.text(key: String) = getCharSequence(key)?.toString().orEmpty()

    companion object {
        private const val MAPS = "com.google.android.apps.maps"
        private const val SAMSUNG_STREET = "android.ongoingActivityNoti.secondaryInfo"
        private const val ICON_SIZE = 180

        private val mutableCurrent = MutableStateFlow<Maneuver?>(null)
        val current = mutableCurrent.asStateFlow()
    }
}
