package co.rutaband.band.protocol

/** Owned by BandSession. Control packets bypass the data window so ACKs never wait for an ACK. */
internal class V2Sender(private val write: (ByteArray) -> Unit, private val log: (String) -> Unit) {
    private class Frame(val seq: Int, val bytes: ByteArray, var onAck: (() -> Unit)? = null)
    private class Batch(val channel: Int, val op: Int, val bodies: Iterator<ByteArray>,
                        val onSent: () -> Unit, val onAck: (() -> Unit)?)
    private val unacked = ArrayDeque<Frame>()
    private val pending = ArrayDeque<Batch>()
    private var nextSeq = 0
    private var window = 32

    fun reset() {
        unacked.clear()
        pending.clear()
        nextSeq = 0
        window = 32
    }

    // Session response: opcode followed by (tag, u16 LE length, value) entries.
    fun configure(config: ByteArray) {
        var pos = 1
        fun u16(i: Int) = (config[i].toInt() and 255) or ((config[i + 1].toInt() and 255) shl 8)
        while (pos + 3 <= config.size) {
            val tag = config[pos].toInt()
            val len = u16(pos + 1)
            pos += 3
            if (pos + len > config.size) break
            if (tag == 3 && len == 2) window = u16(pos).coerceIn(1, 32)
            pos += len
        }
        log("V2 tx_win=$window")
    }

    fun enqueue(channel: Int, op: Int, bodies: Sequence<ByteArray>, onAck: (() -> Unit)? = null,
                onSent: () -> Unit = {}) {
        pending.addLast(Batch(channel, op, bodies.iterator(), onSent, onAck))
        drain()
    }

    private fun drain() {
        while (unacked.size < window && pending.isNotEmpty()) {
            val batch = pending.first()
            val body = batch.bodies.next()
            val bytes = SppPacketV2.data(nextSeq, batch.channel, batch.op, body).encode()
            val frame = Frame(nextSeq, bytes)
            unacked.addLast(frame)
            nextSeq = (nextSeq + 1) and 255
            write(bytes)
            if (!batch.bodies.hasNext()) {
                frame.onAck = batch.onAck
                pending.removeFirst()
                batch.onSent()
            }
        }
    }

    // ACK is cumulative. NACK identifies the first missing frame, including across 255 -> 0.
    fun acknowledge(seq: Int, nack: Boolean) {
        val index = unacked.indexOfFirst { it.seq == seq }
        if (index < 0) return
        repeat(if (nack) index else index + 1) { unacked.removeFirst().onAck?.invoke() }
        if (nack) unacked.forEach { write(it.bytes) }
        drain()
    }
}
