package co.rutaband.band

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.os.Build
import android.util.Base64
import co.rutaband.band.protocol.BandApp
import co.rutaband.band.protocol.BandSession
import co.rutaband.band.protocol.RpkClient
import co.rutaband.band.protocol.RpkFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.UUID

/**
 * Conexión Bluetooth directa con la pulsera. La pulsera solo admite un acompañante a la vez,
 * así que Mi Fitness debe estar cerrada mientras dure.
 */
class BandLink(
    private val appId: String,
    private val rpk: RpkFile,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit,
) {
    sealed interface State {
        data object Disconnected : State
        data object Connecting : State
        data class Installing(val percent: Int) : State
        data object Ready : State
        /** [retry] es falso cuando repetir no sirve, por ejemplo con una clave equivocada. */
        data class Failed(val reason: String, val retry: Boolean = true) : State
    }

    private val mutableState = MutableStateFlow<State>(State.Disconnected)
    val state = mutableState.asStateFlow()

    private var job: Job? = null
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var client: RpkClient? = null
    private val sending = ArrayDeque<String>()
    private var next: List<String>? = null
    private var urgent: String? = null
    private var inFlight = false
    private var frameId = 0
    private var sentAt = 0L

    fun connect(device: BluetoothDevice, key: ByteArray) {
        disconnect()
        mutableState.value = State.Connecting
        job = scope.launch(Dispatchers.IO) {
            val failure = try {
                run(device, key)
                "La pulsera cerró la conexión"
            } catch (e: IOException) {
                e.message ?: "No se pudo conectar"
            } finally {
                runCatching { socket?.close() }
                client = null
            }
            if (isActive && mutableState.value !is State.Failed) mutableState.value = State.Failed(failure)
        }
    }

    fun disconnect() {
        runCatching { client?.endSession(appId) }
        job?.cancel()
        runCatching { socket?.close() }
        client = null
        synchronized(sending) { sending.clear(); next = null; urgent = null; inFlight = false }
        mutableState.value = State.Disconnected
    }

    /** Envía una pantalla completa. Termina la que esté en camino y se salta las intermedias. */
    fun show(image: ByteArray) {
        val chunks = FrameCodec.encode(++frameId, Base64.encodeToString(image, Base64.NO_WRAP))
        synchronized(sending) { next = chunks }
        pump()
    }

    /** Vibra de 1 a 3 veces. Se adelanta a la imagen que esté en camino. */
    fun vibrate(pulses: Int) {
        synchronized(sending) { urgent = """{"t":"buzz","n":$pulses}""" }
        pump()
    }

    /** Vuelve a la pantalla de espera y deja que la pulsera se apague. */
    fun idle() {
        synchronized(sending) { next = listOf("""{"t":"idle"}""") }
        pump()
    }

    private fun pump() {
        val target = client ?: return
        val next = synchronized(sending) {
            if (inFlight || state.value != State.Ready) return
            urgent?.let { sending.addFirst(it); urgent = null }
            if (sending.isEmpty()) {
                sending.addAll(next ?: return)
                next = null
                sentAt = System.currentTimeMillis()
            }
            sending.removeFirst().also { inFlight = true }
        }
        scope.launch(Dispatchers.IO) {
            runCatching { target.sendMessage(appId, next.toByteArray()) }.onFailure {
                log("Envío fallido: ${it.message}")
                synchronized(sending) { sending.clear(); inFlight = false }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun run(device: BluetoothDevice, key: ByteArray) = coroutineScope {
        synchronized(sending) { sending.clear(); inFlight = false }
        val s = device.createRfcommSocketToServiceRecord(SPP)
        socket = s
        s.connect()
        val out = s.outputStream
        val session = BandSession(
            secretKey = key,
            phoneModel = Build.MODEL,
            apiLevel = Build.VERSION.SDK_INT,
            region = Locale.getDefault().country.ifEmpty { "CO" },
            write = { bytes -> synchronized(out) { out.write(bytes); out.flush() } },
            log = log,
        )
        val rpkClient = RpkClient(session, log, schedule = { ms, action ->
            launch {
                delay(ms)
                runCatching(action).onFailure { log("Tarea pendiente fallida: ${it.message}") }
            }
        }, onApps = ::onApps)
        rpkClient.companionId = appId
        rpkClient.onInstall = { progress ->
            mutableState.value = State.Installing(progress.percent)
            progress.result?.let { log("Instalación terminada: $it") }
        }
        rpkClient.onMessageSent = { _, _ ->
            synchronized(sending) { inFlight = false }
            pump()
        }
        rpkClient.onMessage = { _, bytes -> onBandMessage(bytes.decodeToString()) }
        session.onCommand = { rpkClient.handle(it) }
        session.onStateChanged = {
            when (it) {
                BandSession.State.Authenticated -> launch { rpkClient.listApps() }
                BandSession.State.Failed -> {
                    mutableState.value = State.Failed("La pulsera rechazó la clave", retry = false)
                    runCatching { s.close() }
                }
                else -> Unit
            }
        }
        client = rpkClient
        try {
            session.start()
            launch { delay(5_000); session.onVersionTimeout() }
            val buffer = ByteArray(4096)
            while (isActive) {
                val n = s.inputStream.read(buffer)
                if (n < 0) break
                session.onBytes(buffer.copyOf(n))
            }
        } finally {
            coroutineContext[Job]?.cancelChildren()
        }
    }

    private fun onApps(apps: List<BandApp>) {
        val target = client ?: return
        val installed = apps.find { it.id == appId }?.versionCode
        if (installed != null && installed >= rpk.versionCode) {
            mutableState.value = State.Ready
            pump()
        } else if (mutableState.value is State.Installing) {
            mutableState.value = State.Failed("La pulsera no aceptó la app", retry = false)
        } else {
            mutableState.value = State.Installing(0)
            scope.launch(Dispatchers.IO) { runCatching { target.installRpk(rpk) }.onFailure { log("Instalación: ${it.message}") } }
        }
    }

    private fun onBandMessage(json: String) {
        val type = runCatching { JSONObject(json).optString("t") }.getOrNull()
        if (type == "shown") log("Imagen visible en la pulsera tras ${System.currentTimeMillis() - sentAt} ms")
        else log("Mensaje de la pulsera: $type")
    }

    private companion object {
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    }
}
