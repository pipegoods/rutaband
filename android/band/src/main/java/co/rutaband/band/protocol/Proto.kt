package co.rutaband.band.protocol

import java.io.ByteArrayOutputStream

/** Minimal protobuf (proto2) writer, enough for the few messages the band needs. */
class ProtoWriter {
    private val out = ByteArrayOutputStream()

    private fun varint(value: Long) {
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
    }

    private fun tag(field: Int, wireType: Int) = varint(((field shl 3) or wireType).toLong())

    fun uint(field: Int, value: Long) = apply { tag(field, 0); varint(value) }

    fun bytes(field: Int, value: ByteArray) = apply {
        tag(field, 2); varint(value.size.toLong()); out.write(value)
    }

    fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun message(field: Int, value: ProtoWriter) = bytes(field, value.toByteArray())

    fun float(field: Int, value: Float) = apply {
        tag(field, 5)
        val bits = java.lang.Float.floatToIntBits(value)
        for (i in 0 until 4) out.write((bits ushr (8 * i)) and 0xFF)
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

/** One decoded field. [value] is a Long for varint/fixed types and a ByteArray for length-delimited. */
data class ProtoField(val number: Int, val wireType: Int, val value: Any)

/** Minimal protobuf reader: decodes a message into a flat list of fields. */
class ProtoMessage(val fields: List<ProtoField>) {

    fun long(number: Int): Long? = fields.firstOrNull { it.number == number && it.value is Long }?.value as Long?

    fun bytes(number: Int): ByteArray? =
        fields.firstOrNull { it.number == number && it.value is ByteArray }?.value as ByteArray?

    fun message(number: Int): ProtoMessage? = bytes(number)?.let { parse(it) }

    fun allBytes(number: Int): List<ByteArray> =
        fields.filter { it.number == number && it.value is ByteArray }.map { it.value as ByteArray }

    /** Human-readable dump, nesting sub-messages when they parse cleanly. */
    fun dump(indent: String = ""): String = buildString {
        for (f in fields) {
            append(indent).append(f.number).append(": ")
            when (val v = f.value) {
                is Long -> append(v)
                is ByteArray -> {
                    val nested = tryParse(v)
                    val printable = v.isNotEmpty() && v.all { it in 0x20..0x7E }
                    when {
                        printable -> append('"').append(String(v, Charsets.UTF_8)).append('"')
                        nested != null && nested.fields.isNotEmpty() ->
                            append("{\n").append(nested.dump("$indent  ")).append(indent).append("}")
                        else -> append(v.toHex())
                    }
                }
            }
            append('\n')
        }
    }

    companion object {
        fun parse(data: ByteArray): ProtoMessage = tryParse(data)
            ?: throw IllegalArgumentException("invalid protobuf: ${data.toHex()}")

        fun tryParse(data: ByteArray): ProtoMessage? {
            val fields = ArrayList<ProtoField>()
            var pos = 0
            fun readVarint(): Long? {
                var result = 0L
                var shift = 0
                while (pos < data.size && shift < 64) {
                    val b = data[pos++].toInt() and 0xFF
                    result = result or ((b and 0x7F).toLong() shl shift)
                    if (b and 0x80 == 0) return result
                    shift += 7
                }
                return null
            }
            while (pos < data.size) {
                val key = readVarint() ?: return null
                val number = (key ushr 3).toInt()
                val wireType = (key and 7).toInt()
                if (number == 0) return null
                when (wireType) {
                    0 -> fields += ProtoField(number, 0, readVarint() ?: return null)
                    1 -> {
                        if (pos + 8 > data.size) return null
                        var v = 0L
                        for (i in 0 until 8) v = v or ((data[pos + i].toLong() and 0xFF) shl (8 * i))
                        pos += 8
                        fields += ProtoField(number, 1, v)
                    }
                    2 -> {
                        val len = readVarint()?.toInt() ?: return null
                        if (len < 0 || pos + len > data.size) return null
                        fields += ProtoField(number, 2, data.copyOfRange(pos, pos + len))
                        pos += len
                    }
                    5 -> {
                        if (pos + 4 > data.size) return null
                        var v = 0L
                        for (i in 0 until 4) v = v or ((data[pos + i].toLong() and 0xFF) shl (8 * i))
                        pos += 4
                        fields += ProtoField(number, 5, v)
                    }
                    else -> return null
                }
            }
            return ProtoMessage(fields)
        }
    }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

fun String.hexToBytes(): ByteArray {
    val s = trim().removePrefix("0x").removePrefix("0X")
    require(s.length % 2 == 0) { "hex length must be even" }
    return ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
