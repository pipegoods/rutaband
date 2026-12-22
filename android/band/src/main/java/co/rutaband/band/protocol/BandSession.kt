package co.rutaband.band.protocol

import java.io.ByteArrayOutputStream
import java.security.SecureRandom

/**
 * Talks the Xiaomi SPP protocol over an already-open byte stream.
 *
 * Flow: V1 version request -> (version >= 2) V2 session config -> auth nonce (26) -> verify watch hmac
 * -> confirm (27) -> band replies 27 -> authenticated. Subsequent protobuf commands are encrypted.
 *
 * The class has no Android dependency so it can be unit-tested with a fake band.
 */
class BandSession(
    private val secretKey: ByteArray,
    private val phoneModel: String,
    private val apiLevel: Int,
    private val region: String,
    private val write: (ByteArray) -> Unit,
    private val log: (String) -> Unit,
    private val random: SecureRandom = SecureRandom(),
) {
    enum class State { Idle, WaitVersion, WaitSession, WaitWatchNonce, WaitConfirm, Authenticated, Failed }

    var state = State.Idle
        private set
    var protocolVersion = 0
        private set

    /** Called for every protobuf command received after authentication. */
    var onCommand: (XiaomiCommands.Parsed) -> Unit = {}
    var onStateChanged: (State) -> Unit = {}

    private val rx = ByteArrayOutputStream()
    private var v2 = false
    private val sender = V2Sender(write, log)
    private var v1Serial = 0
    private var v1Counter = 0
    private val phoneNonce = ByteArray(16)
    private var keys: SessionKeys? = null

    init {
        require(secretKey.size == 16) { "auth key must be 16 bytes (32 hex chars)" }
    }

    private fun setState(s: State) {
        state = s
        log("Trạng thái: $s")
        onStateChanged(s)
    }

    @Synchronized
    fun start() {
        rx.reset(); v2 = false; sender.reset(); v1Serial = 0; v1Counter = 0; keys = null
        setState(State.WaitVersion)
        send(SppPacketV1.versionRequest().encode(), "version request")
    }

    /** Call when the 5 s version timeout passes without an answer: falls back to V1 auth. */
    @Synchronized
    fun onVersionTimeout() {
        if (state == State.WaitVersion) {
            log("Không nhận được version, thử giao thức V1")
            startAuth()
        }
    }

    private fun send(bytes: ByteArray, what: String) {
        log("→ $what (${bytes.size} B) ${bytes.toHex().take(120)}")
        write(bytes)
    }

    // ---------- receive ----------

    @Synchronized
    fun onBytes(data: ByteArray) {
        rx.write(data)
        var buf = rx.toByteArray()
        var len = buf.size
        var pos = 0
        while (pos < len) {
            val b0 = buf[pos]
            val v1Start = b0 == 0xba.toByte()
            val v2Start = b0 == 0xa5.toByte()
            if (!v1Start && !v2Start) { pos++; continue }
            val rest = buf.copyOfRange(pos, len)
            val size = if (v2Start) SppPacketV2.frameSize(rest, rest.size) else SppPacketV1.frameSize(rest, rest.size)
            if (size < 0) break
            val frame = rest.copyOf(size)
            val ok = if (v2Start) handleV2(frame) else handleV1(frame)
            pos += if (ok) size else 1
        }
        buf = buf.copyOfRange(pos, len)
        rx.reset(); rx.write(buf)
    }

    private fun handleV1(frame: ByteArray): Boolean {
        val p = SppPacketV1.decode(frame) ?: return false
        log("← V1 ch=${p.channel} op=${p.opCode} type=${p.dataType} ${p.payload.toHex().take(80)}")
        if (p.channel == SppPacketV1.CHANNEL_VERSION) {
            protocolVersion = p.payload.firstOrNull()?.toInt()?.and(0xFF) ?: 0
            log("Phiên bản giao thức của vòng: $protocolVersion")
            if (protocolVersion >= 2) {
                v2 = true
                setState(State.WaitSession)
                send(SppPacketV2.sessionStart().encode(), "V2 session start")
            } else {
                startAuth()
            }
            return true
        }
        val body = when (p.dataType) {
            SppPacketV1.DATA_TYPE_ENCRYPTED -> {
                val k = keys ?: return true
                // Encrypted protobuf frames carry a u16 counter prefix on the phone side only; incoming
                // frames use nonce counter 0.
                AesCcm.decrypt(k.decryptionKey, XiaomiCrypto.ccmNonce(k.decryptionNonce, 0), p.payload)
                    ?: run { log("Giải mã V1 thất bại"); return true }
            }
            else -> p.payload
        }
        onProtobuf(body)
        return true
    }

    private fun handleV2(frame: ByteArray): Boolean {
        val p = SppPacketV2.decode(frame) ?: run { log("Khung V2 hỏng (CRC)"); return false }
        when (p.type) {
            SppPacketV2.TYPE_SESSION_CONFIG -> {
                log("← V2 session config ${p.payload.toHex()}")
                if (state == State.WaitSession) {
                    sender.configure(p.payload)
                    startAuth()
                }
            }
            SppPacketV2.TYPE_ACK, SppPacketV2.TYPE_NACK -> {
                val nack = p.type == SppPacketV2.TYPE_NACK
                if (nack) log("← V2 NACK, vòng chờ gói ${p.sequence}")
                sender.acknowledge(p.sequence, nack)
            }
            SppPacketV2.TYPE_DATA -> {
                send(SppPacketV2.ack(p.sequence).encode(), "ack ${p.sequence}")
                if (p.payload.size < 2) return true
                val channel = p.payload[0].toInt() and 0x0F
                val op = p.payload[1].toInt() and 0xFF
                var body = p.payload.copyOfRange(2, p.payload.size)
                if (op == SppPacketV2.OPCODE_ENCRYPTED) {
                    val k = keys ?: run { log("Nhận gói mã hóa trước khi có khóa"); return true }
                    body = XiaomiCrypto.ctr(k.decryptionKey, body)
                }
                log("← V2 data seq=${p.sequence} ch=$channel op=$op ${body.size} B")
                if (channel == SppPacketV2.CHANNEL_PROTOBUF) onProtobuf(body)
            }
            else -> log("← V2 loại lạ ${p.type}")
        }
        return true
    }

    private fun onProtobuf(bytes: ByteArray) {
        val cmd = XiaomiCommands.parse(bytes) ?: run { log("Protobuf không đọc được: ${bytes.toHex()}"); return }
        log("← lệnh ${cmd.type}/${cmd.subtype}")
        if (cmd.type == XiaomiCommands.TYPE_AUTH) handleAuth(cmd) else onCommand(cmd)
    }

    // ---------- auth ----------

    private fun startAuth() {
        random.nextBytes(phoneNonce)
        setState(State.WaitWatchNonce)
        sendCommand(XiaomiCommands.nonceCommand(phoneNonce), auth = true, what = "auth 26 (nonce)")
    }

    private fun handleAuth(cmd: XiaomiCommands.Parsed) {
        when (cmd.subtype) {
            XiaomiCommands.AUTH_NONCE -> {
                val (watchNonce, watchHmac) = cmd.watchNonce() ?: run {
                    log("Vòng không gửi watch nonce. Trạng thái: ${cmd.authStatus()} ${cmd.status()}")
                    log(cmd.message.dump())
                    setState(State.Failed); return
                }
                val k = XiaomiCrypto.deriveSessionKeys(secretKey, phoneNonce, watchNonce)
                val expected = XiaomiCrypto.hmacSha256(k.decryptionKey, watchNonce, phoneNonce)
                if (!expected.contentEquals(watchHmac)) {
                    log("HMAC của vòng KHÔNG khớp: khóa sai hoặc đã bị đổi (ghép lại với Mi Fitness?)")
                    setState(State.Failed); return
                }
                log("HMAC của vòng khớp: khóa đúng")
                keys = k
                val encNonces = XiaomiCrypto.hmacSha256(k.encryptionKey, phoneNonce, watchNonce)
                val info = XiaomiCommands.companionDevice(apiLevel, phoneModel, region)
                val encInfo = AesCcm.encrypt(k.encryptionKey, XiaomiCrypto.ccmNonce(k.encryptionNonce, 0), info)
                setState(State.WaitConfirm)
                sendCommand(XiaomiCommands.confirmCommand(encNonces, encInfo), auth = true, what = "auth 27 (confirm)")
            }
            XiaomiCommands.AUTH_CONFIRM -> {
                log("Xác thực thành công")
                setState(State.Authenticated)
            }
            else -> {
                log("Lệnh auth khác: ${cmd.subtype}\n${cmd.message.dump()}")
                if (state != State.Authenticated) setState(State.Failed)
            }
        }
    }

    // ---------- send ----------

    /**
     * Sends a protobuf command. Auth commands go in plaintext; everything else is encrypted
     * (AES-CTR on V2, AES-CCM with a u16 counter prefix on V1).
     */
    @Synchronized
    fun sendCommand(protobuf: ByteArray, auth: Boolean = false, what: String = "command", onSent: () -> Unit = {}) {
        if (v2) {
            require(protobuf.size <= 65533) { "Lệnh quá dài cho khung V2" }
            val (op, body) = if (auth) SppPacketV2.OPCODE_PLAINTEXT to protobuf
            else SppPacketV2.OPCODE_ENCRYPTED to XiaomiCrypto.ctr(requireNotNull(keys).encryptionKey, protobuf)
            log("→ $what (${body.size} B)")
            sender.enqueue(SppPacketV2.CHANNEL_PROTOBUF, op, sequenceOf(body), onSent = onSent)
        } else {
            val payload: ByteArray
            val dataType: Int
            if (auth) {
                payload = protobuf; dataType = SppPacketV1.DATA_TYPE_AUTH
            } else {
                val k = requireNotNull(keys)
                v1Counter++
                val enc = AesCcm.encrypt(k.encryptionKey, XiaomiCrypto.ccmNonce(k.encryptionNonce, v1Counter), protobuf)
                payload = byteArrayOf(v1Counter.toByte(), (v1Counter ushr 8).toByte()) + enc
                dataType = SppPacketV1.DATA_TYPE_ENCRYPTED
            }
            val serial = v1Serial
            v1Serial = (v1Serial + 1) and 0xFF
            send(
                SppPacketV1(SppPacketV1.CHANNEL_PROTO_TX, true, false, SppPacketV1.OPCODE_SEND, serial, dataType, payload).encode(),
                what
            )
            onSent()
        }
    }

    @Synchronized
    internal fun sendChunks(chunks: Sequence<ByteArray>, onAck: (() -> Unit)? = null) {
        check(v2 && state == State.Authenticated)
        sender.enqueue(SppPacketV2.CHANNEL_DATA, SppPacketV2.OPCODE_PLAINTEXT, chunks, onAck = onAck)
    }
}
