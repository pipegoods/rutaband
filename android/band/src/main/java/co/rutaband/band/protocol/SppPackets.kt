package co.rutaband.band.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * V1 SPP frame:
 * ba dc fe | channel (low nibble) | flags (0x80 flag, 0x40 needsResponse) | u16 LE (payload+3)
 * | opCode | frameSerial | dataType | payload | ef
 */
data class SppPacketV1(
    val channel: Int,
    val flag: Boolean,
    val needsResponse: Boolean,
    val opCode: Int,
    val frameSerial: Int,
    val dataType: Int,
    val payload: ByteArray,
) {
    fun encode(): ByteArray {
        val b = ByteBuffer.allocate(11 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        b.put(PREAMBLE)
        b.put((channel and 0xF).toByte())
        b.put(((if (flag) 0x80 else 0) or (if (needsResponse) 0x40 else 0)).toByte())
        b.putShort((payload.size + 3).toShort())
        b.put(opCode.toByte()); b.put(frameSerial.toByte()); b.put(dataType.toByte())
        b.put(payload)
        b.put(EPILOGUE)
        return b.array()
    }

    companion object {
        val PREAMBLE = byteArrayOf(0xba.toByte(), 0xdc.toByte(), 0xfe.toByte())
        const val EPILOGUE: Byte = 0xef.toByte()

        const val CHANNEL_VERSION = 0
        const val CHANNEL_PROTO_RX = 1
        const val CHANNEL_PROTO_TX = 2
        const val CHANNEL_FITNESS = 3
        const val CHANNEL_MASS = 5

        const val DATA_TYPE_PLAIN = 0
        const val DATA_TYPE_ENCRYPTED = 1
        const val DATA_TYPE_AUTH = 2

        const val OPCODE_READ = 0
        const val OPCODE_SEND = 2

        /** The very first frame sent after the socket opens: asks for the protocol version. */
        fun versionRequest() = SppPacketV1(CHANNEL_VERSION, true, true, OPCODE_READ, 0, DATA_TYPE_PLAIN, ByteArray(0))

        /** Size of the frame starting at [buf] offset 0, or -1 if not enough bytes yet. */
        fun frameSize(buf: ByteArray, len: Int): Int {
            if (len < 7) return -1
            val payloadPlus3 = (buf[5].toInt() and 0xFF) or ((buf[6].toInt() and 0xFF) shl 8)
            val size = 8 + payloadPlus3
            return if (len >= size) size else -1
        }

        fun decode(frame: ByteArray): SppPacketV1? {
            if (frame.size < 11) return null
            for (i in 0 until 3) if (frame[i] != PREAMBLE[i]) return null
            val b = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
            b.position(3)
            val channel = b.get().toInt() and 0x0F
            val flags = b.get().toInt() and 0xFF
            val payloadLen = (b.short.toInt() and 0xFFFF) - 3
            if (payloadLen < 0 || payloadLen + 11 > frame.size) return null
            val opCode = b.get().toInt() and 0xFF
            val serial = b.get().toInt() and 0xFF
            val dataType = b.get().toInt() and 0xFF
            val payload = ByteArray(payloadLen).also { b.get(it) }
            if (b.get() != EPILOGUE) return null
            return SppPacketV1(channel, flags and 0x80 != 0, flags and 0x40 != 0, opCode, serial, dataType, payload)
        }
    }

    override fun equals(other: Any?) = other is SppPacketV1 && encode().contentEquals(other.encode())
    override fun hashCode() = encode().contentHashCode()
}

/**
 * V2 SPP frame: a5 a5 | type (low nibble) | seq | u16 LE payload length | u16 LE CRC-16/ARC(payload) | payload
 */
data class SppPacketV2(val type: Int, val sequence: Int, val payload: ByteArray) {

    fun encode(): ByteArray {
        val b = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        b.put(0xa5.toByte()); b.put(0xa5.toByte())
        b.put((type and 0xF).toByte())
        b.put(sequence.toByte())
        b.putShort(payload.size.toShort())
        b.putShort(crc16Arc(payload).toShort())
        b.put(payload)
        return b.array()
    }

    companion object {
        const val TYPE_NACK = 0
        const val TYPE_ACK = 1
        const val TYPE_SESSION_CONFIG = 2
        const val TYPE_DATA = 3

        const val CHANNEL_PROTOBUF = 1
        const val CHANNEL_DATA = 2
        const val CHANNEL_ACTIVITY = 5

        const val OPCODE_PLAINTEXT = 1
        const val OPCODE_ENCRYPTED = 2

        const val SESSION_START_REQUEST = 1

        /** Session config as captured from the official app: version 1.0.0, frame 0xfc00, window 32, timeout 10 s. */
        fun sessionStart() = SppPacketV2(
            TYPE_SESSION_CONFIG, 0,
            byteArrayOf(
                SESSION_START_REQUEST.toByte(),
                1, 3, 0, 1, 0, 0,
                2, 2, 0, 0x00, 0xfc.toByte(),
                3, 2, 0, 0x20, 0x00,
                4, 2, 0, 0x10, 0x27,
            )
        )

        fun ack(sequence: Int) = SppPacketV2(TYPE_ACK, sequence, ByteArray(0))

        /** Data payload = channel | opcode | bytes (bytes already encrypted by the caller when needed). */
        fun data(sequence: Int, channel: Int, opCode: Int, body: ByteArray) =
            SppPacketV2(TYPE_DATA, sequence, byteArrayOf(channel.toByte(), opCode.toByte()) + body)

        fun frameSize(buf: ByteArray, len: Int): Int {
            if (len < 8) return -1
            val payloadLen = (buf[4].toInt() and 0xFF) or ((buf[5].toInt() and 0xFF) shl 8)
            val size = 8 + payloadLen
            return if (len >= size) size else -1
        }

        /** Returns null for a bad preamble or checksum. */
        fun decode(frame: ByteArray): SppPacketV2? {
            if (frame.size < 8 || frame[0] != 0xa5.toByte() || frame[1] != 0xa5.toByte()) return null
            val type = frame[2].toInt() and 0x0F
            val seq = frame[3].toInt() and 0xFF
            val len = (frame[4].toInt() and 0xFF) or ((frame[5].toInt() and 0xFF) shl 8)
            val crc = (frame[6].toInt() and 0xFF) or ((frame[7].toInt() and 0xFF) shl 8)
            if (frame.size < 8 + len) return null
            val payload = frame.copyOfRange(8, 8 + len)
            if (crc16Arc(payload) != crc) return null
            return SppPacketV2(type, seq, payload)
        }

        /** CRC-16/ARC: poly 0x8005 reflected (0xA001), init 0, no final xor. */
        fun crc16Arc(data: ByteArray): Int {
            var crc = 0
            for (byte in data) {
                crc = crc xor (byte.toInt() and 0xFF)
                repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor 0xA001 else crc ushr 1 }
            }
            return crc and 0xFFFF
        }
    }

    override fun equals(other: Any?) = other is SppPacketV2 && encode().contentEquals(other.encode())
    override fun hashCode() = encode().contentHashCode()
}
