package co.rutaband.roads

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class AlertKind(val range: Int, internal val corridor: Int) {
    // El corredor es la separación lateral máxima: evita avisos de la calle paralela.
    CAMERA(400, 35), BUMP(120, 15), RAIL(200, 20)
}

data class RoadAlert(val kind: AlertKind, val metres: Int, val limit: Int?, val id: Long)

/** Límites y avisos de Colombia sin conexión. El formato está descrito en scripts/build-roads.py. */
class RoadMap(bytes: ByteArray) {
    private val data = ByteBuffer.wrap(bytes)
    private val cells: Int

    init {
        require(bytes.size >= 8 && String(bytes, 0, 4, Charsets.US_ASCII) == "RBR1") { "roads.bin no es válido" }
        cells = data.getInt(4)
    }

    /** Límite de la vía por la que se circula, o null si el mapa no lo sabe. */
    fun limit(latitude: Double, longitude: Double, bearing: Float): Int? {
        var best = Double.MAX_VALUE
        var limit = 0
        visit(latitude, longitude, bearing, { score, value -> if (score < best) { best = score; limit = value } }, null)
        return limit.takeIf { it > 0 }
    }

    /** El aviso más cercano que queda por delante, entre los tipos pedidos. */
    fun alert(latitude: Double, longitude: Double, bearing: Float, kinds: Set<AlertKind> = AlertKind.entries.toSet()): RoadAlert? {
        var nearest: RoadAlert? = null
        visit(latitude, longitude, bearing, null) { if (it.kind in kinds && it.metres < (nearest?.metres ?: Int.MAX_VALUE)) nearest = it }
        return nearest
    }

    private fun visit(latitude: Double, longitude: Double, bearing: Float,
                      onRoad: ((Double, Int) -> Unit)?, onAlert: ((RoadAlert) -> Unit)?) {
        val row = floor(latitude * 1e6 / CELL).toInt()
        val column = floor(longitude * 1e6 / CELL).toInt()
        val scaleY = METRES_PER_DEGREE / 1e6
        val scaleX = scaleY * cos(Math.toRadians(latitude))
        for (r in row - 1..row + 1) for (c in column - 1..column + 1) {
            var at = find(r, c)
            if (at < 0) continue
            val originY = (r.toDouble() * CELL - latitude * 1e6) * scaleY
            val originX = (c.toDouble() * CELL - longitude * 1e6) * scaleX
            val roads = data.getShort(at).toInt() and 0xffff
            at += 2
            repeat(roads) {
                val forward = byte(at)
                val backward = byte(at + 1)
                val oneway = byte(at + 2) == 1
                val count = byte(at + 3)
                at += 4
                if (onRoad != null) {
                    var y1 = originY + data.getShort(at) * scaleY
                    var x1 = originX + data.getShort(at + 2) * scaleX
                    for (i in 1 until count) {
                        val y2 = originY + data.getShort(at + i * 4) * scaleY
                        val x2 = originX + data.getShort(at + i * 4 + 2) * scaleX
                        score(x1, y1, x2, y2, bearing, oneway) { score, along -> onRoad(score, if (along) forward else backward) }
                        x1 = x2
                        y1 = y2
                    }
                }
                at += count * 4
            }
            val alerts = data.getShort(at).toInt() and 0xffff
            at += 2
            if (onAlert != null) for (i in 0 until alerts) {
                val p = at + i * 7
                val y = originY + data.getShort(p + 3) * scaleY
                val x = originX + data.getShort(p + 5) * scaleX
                val id = (r.toLong() shl 40) xor (c.toLong() and 0xffffff shl 16) xor i.toLong()
                ahead(AlertKind.entries[byte(p) - 1], x, y, bearing, byte(p + 1), byte(p + 2), id)?.let(onAlert)
            }
        }
    }

    private fun ahead(kind: AlertKind, x: Double, y: Double, bearing: Float, limit: Int, heading: Int, id: Long): RoadAlert? {
        val angle = Math.toRadians(bearing.toDouble())
        val forward = x * sin(angle) + y * cos(angle)
        val side = abs(x * cos(angle) - y * sin(angle))
        if (forward < 0 || forward > kind.range || side > kind.corridor) return null
        // El rumbo de una cámara puede anotarse mirando al tráfico o en su mismo sentido.
        if (heading != NO_HEADING) {
            val off = difference(heading * 2.0, bearing.toDouble())
            if (off in 60.0..120.0) return null
        }
        return RoadAlert(kind, forward.roundToInt(), limit.takeIf { it > 0 }, id)
    }

    /** Distancia a la vía más una penalización si no va en la dirección de marcha. */
    private inline fun score(x1: Double, y1: Double, x2: Double, y2: Double, bearing: Float, oneway: Boolean,
                             result: (Double, Boolean) -> Unit) {
        val dx = x2 - x1
        val dy = y2 - y1
        val length = dx * dx + dy * dy
        if (length == 0.0) return
        val t = (-(x1 * dx + y1 * dy) / length).coerceIn(0.0, 1.0)
        val distance = hypot(x1 + t * dx, y1 + t * dy)
        if (distance > MATCH_METRES) return
        val off = difference(Math.toDegrees(atan2(dx, dy)), bearing.toDouble())
        if (off in 45.0..135.0) return
        val along = off < 90
        result(distance + if (oneway && !along) MATCH_METRES else 0.0, along)
    }

    private fun difference(a: Double, b: Double) = abs((a - b + 540).mod(360.0) - 180)

    private fun byte(at: Int) = data.get(at).toInt() and 0xff

    private fun find(row: Int, column: Int): Int {
        var low = 0
        var high = cells - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val at = 8 + middle * 12
            val order = compareValuesBy(data.getInt(at) to data.getInt(at + 4), row to column, { it.first }, { it.second })
            if (order == 0) return data.getInt(at + 8)
            if (order < 0) low = middle + 1 else high = middle - 1
        }
        return -1
    }

    private companion object {
        const val CELL = 10_000
        const val NO_HEADING = 255
        const val MATCH_METRES = 25.0
        const val METRES_PER_DEGREE = 111_195.0
    }
}
