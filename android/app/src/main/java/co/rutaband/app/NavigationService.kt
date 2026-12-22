package co.rutaband.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.util.Log
import co.rutaband.app.map.MapRenderer
import co.rutaband.app.map.Position
import co.rutaband.app.map.positions
import co.rutaband.app.screen.ScreenRenderer
import co.rutaband.app.screen.upright
import co.rutaband.app.settings.AlertMode
import co.rutaband.app.settings.Layout
import co.rutaband.app.settings.Settings
import co.rutaband.band.BandKeyStore
import co.rutaband.band.BandLink
import co.rutaband.band.protocol.RpkFile
import co.rutaband.navigation.Maneuver
import co.rutaband.navigation.MapsListener
import co.rutaband.navigation.MapsText
import co.rutaband.navigation.TurnAlert
import co.rutaband.roads.AlertKind
import co.rutaband.roads.RoadAlert
import co.rutaband.roads.RoadMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Mantiene la pulsera conectada y al día con el teléfono guardado en el bolsillo. */
class NavigationService : Service() {
    private data class Frame(val text: MapsText?, val position: Position?, val settings: Settings, val clock: String)

    private data class Input(val maneuver: Maneuver?, val position: Position?, val state: BandLink.State, val settings: Settings)

    private val scope = MainScope()
    private val renderer = ScreenRenderer()
    private lateinit var map: MapRenderer
    private lateinit var link: BandLink
    private val miFitness get() = rutaBand.miFitness
    private var speedKmh = 0

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        map = MapRenderer(this)
        val rpk = File(cacheDir, "rutaband.rpk").apply { writeBytes(assets.open("rutaband.rpk").use { it.readBytes() }) }
        link = BandLink(packageName, RpkFile.read(rpk), scope) { if (BuildConfig.DEBUG) Log.i(TAG, it) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val located = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        startForeground(1, notification(getString(R.string.state_connecting)),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                if (located) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        if (mutableState.value == null) {
            mutableState.value = BandLink.State.Connecting
            mutableRideEnded.value = false
            RouteOffer(this).hide()
            scope.launch { stopOnArrival() }
            scope.launch { keepConnected() }
            scope.launch { draw(located) }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        link.disconnect()
        map.close()
        scope.cancel()
        mutableState.value = null
        mutableImage.value = null
        rutaBand.giveBandBack()
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun findBand(): BluetoothDevice? = getSystemService(BluetoothManager::class.java).adapter?.bondedDevices
        ?.firstOrNull { it.name.orEmpty().startsWith("Xiaomi Smart Band 10") }

    private suspend fun keepConnected() {
        val key = BandKeyStore(this).load() ?: return fail(R.string.no_key)
        val band = findBand() ?: return fail(R.string.no_band)
        var failures = 0
        if (miFitness.holdsBand) miFitness.setBluetooth(false)
        awaitRelease()
        link.connect(band, key)
        link.state.collectLatest {
            mutableState.value = it
            Log.i(TAG, "Estado: $it")
            getSystemService(NotificationManager::class.java).notify(1, notification(describe(this, it)))
            if (it == BandLink.State.Ready) {
                failures = 0
                mutableRideEnded.value = true
            }
            if (it is BandLink.State.Failed && it.retry) {
                if (!miFitness.holdsBand) delay(minOf(2_000L shl minOf(failures++, 4), MAX_WAIT_MS))
                awaitRelease()
                link.connect(band, key)
            }
        }
    }

    /** Mientras Mi Fitness ocupe la pulsera, insistir solo estorba. Cada tanto se prueba igual, por si la soltó. */
    private suspend fun awaitRelease() {
        if (!miFitness.holdsBand) return
        withTimeoutOrNull(MAX_WAIT_MS) { while (miFitness.holdsBand) delay(500) }
        delay(500)
    }

    /** Tres minutos sin indicaciones y sin moverse: se llegó. Si nunca hubo ruta, no se detiene sola. */
    private suspend fun stopOnArrival() {
        var guided = false
        MapsListener.current.map { it != null }.distinctUntilChanged().collectLatest { active ->
            if (active) guided = true else if (guided) {
                delay(ARRIVAL_MS)
                while (speedKmh >= MIN_ALERT_SPEED) delay(15_000)
                stopSelf()
            }
        }
    }

    private fun fail(message: Int) {
        mutableState.value = BandLink.State.Failed(getString(message), retry = false)
    }

    private suspend fun draw(located: Boolean) {
        val here = if (located) positions(this).onStart<Position?> { emit(null) } else flowOf(null)
        val roads = if (located) withContext(Dispatchers.IO) { RoadMap(assets.open("roads.bin").use { it.readBytes() }) } else null
        val turns = TurnAlert()
        var lastAlert = 0L
        var last: Frame? = null
        combine(MapsListener.current, here, link.state, rutaBand.settings.current) { maneuver, position, state, settings ->
            Input(maneuver, position, state, settings)
        }
            .conflate()
            .collect { (maneuver, position, state, settings) ->
                speedKmh = position?.speedKmh ?: 0
                if (state != BandLink.State.Ready) {
                    last = null
                    return@collect
                }
                val frame = Frame(maneuver?.text, position?.settled(last?.position), settings, clock())
                if (frame == last) return@collect
                last = frame
                if (maneuver == null && (position == null || settings.layout == Layout.ARROW)) {
                    link.idle()
                    mutableImage.value = null
                } else {
                    val alert = position?.takeIf { it.speedKmh >= MIN_ALERT_SPEED }
                        ?.let { roads?.alert(it.latitude, it.longitude, it.bearing, settings.visibleAlerts) }
                    if (turns.update(maneuver?.text, speedKmh, settings.turn)) link.vibrate(TURN_PULSES)
                    if (alert != null && alert.id != lastAlert) {
                        lastAlert = alert.id
                        if (settings.mode(alert.kind) == AlertMode.BUZZ) link.vibrate(if (alert.kind == AlertKind.CAMERA) CAMERA_PULSES else 1)
                    }
                    val limit = position?.let { roads?.limit(it.latitude, it.longitude, it.bearing) }
                    show(maneuver, position, frame, limit, alert)
                    delay(MIN_INTERVAL_MS)
                }
            }
    }

    private suspend fun show(maneuver: Maneuver?, position: Position?, frame: Frame, limit: Int?, alert: RoadAlert?) {
        val settings = frame.settings
        val image = position?.let {
            settings.mapSize(maneuver != null)?.let { (width, height) -> map.render(it, width, height, settings.zoom.offset, settings.streets) }
        }
        val screen = settings.screen(maneuver, image, position?.speedKmh, frame.clock, limit, alert)
        val (bitmap, png) = withContext(Dispatchers.Default) {
            val bitmap = renderer.render(screen, settings.orientation, settings.accent.argb)
            bitmap.upright(settings.orientation) to ScreenRenderer.png(bitmap, settings.accent.argb)
        }
        mutableImage.value = bitmap
        if (BuildConfig.DEBUG) File(cacheDir, "sent.png").writeBytes(png)
        link.show(png)
    }

    /** Parado, el GPS tiembla unos metros: no vale la pena redibujar. */
    private fun Position.settled(previous: Position?): Position =
        if (previous != null && speedKmh < 3 && previous.speedKmh < 3) previous else this

    private fun notification(text: String): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, stopIntent(this), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build())
            .build()
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "RutaBand"
        private const val CHANNEL = "band"
        private const val ACTION_STOP = "co.rutaband.app.STOP"
        private const val MAX_WAIT_MS = 30_000L
        private const val ARRIVAL_MS = 180_000L
        private const val MIN_INTERVAL_MS = 900L
        private const val MIN_ALERT_SPEED = 10
        private const val TURN_PULSES = 2
        private const val CAMERA_PULSES = 3
        private val CLOCK = DateTimeFormatter.ofPattern("h:mm")

        /** null cuando el servicio está detenido. */
        private val mutableState = MutableStateFlow<BandLink.State?>(null)
        val state = mutableState.asStateFlow()

        /** Lo último que se envió a la pulsera, al derecho. */
        private val mutableImage = MutableStateFlow<Bitmap?>(null)
        val image = mutableImage.asStateFlow()

        /** Verdadero desde que la pulsera se conecta hasta el siguiente inicio. */
        private val mutableRideEnded = MutableStateFlow(false)
        val rideEnded = mutableRideEnded.asStateFlow()

        fun clock(): String = LocalTime.now().format(CLOCK)
        fun stopIntent(context: Context): Intent = Intent(context, NavigationService::class.java).setAction(ACTION_STOP)

        /** El motivo técnico queda en el registro; aquí va lo que la persona puede hacer. */
        fun describe(context: Context, state: BandLink.State): String = when (state) {
            BandLink.State.Disconnected, BandLink.State.Connecting -> context.getString(R.string.state_connecting)
            is BandLink.State.Installing -> context.getString(R.string.state_installing, state.percent)
            BandLink.State.Ready -> context.getString(R.string.state_ready)
            is BandLink.State.Failed -> when {
                !state.retry -> state.reason
                context.rutaBand.miFitness.holdsBand -> context.getString(R.string.busy_title)
                else -> context.getString(R.string.state_retry)
            }
        }
    }
}
