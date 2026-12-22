package co.rutaband.app.screen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import co.rutaband.app.map.MapRenderer
import co.rutaband.navigation.Maneuver
import co.rutaband.roads.AlertKind
import co.rutaband.roads.RoadAlert

/**
 * Dibuja la pantalla completa en el teléfono. Vela no sabe rotar contenido, así que la pulsera
 * recibe la imagen ya girada y las cuatro orientaciones usan el mismo código.
 */
class ScreenRenderer {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tint = Paint(image)
    private var accent = Color.WHITE
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.BOLD) }

    fun render(screen: Screen, orientation: Orientation, accent: Int): Bitmap {
        this.accent = accent
        tint.colorFilter = PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN)
        val bitmap = Bitmap.createBitmap(SHORT, LONG, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        canvas.translate(SHORT / 2f, LONG / 2f)
        canvas.rotate(orientation.degrees.toFloat())
        val width = if (orientation.landscape) LONG else SHORT
        val height = if (orientation.landscape) SHORT else LONG
        canvas.translate(-width / 2f, -height / 2f)
        val maneuver = screen.maneuver
        if (screen.map != null) drawMap(canvas, screen, orientation.landscape, width.toFloat())
        when {
            maneuver == null -> Unit
            !orientation.landscape -> drawPortrait(canvas, maneuver, screen)
            screen.map != null -> drawPanel(canvas, maneuver)
            else -> drawWide(canvas, maneuver, screen)
        }
        return bitmap
    }

    // Los extremos son semicírculos: lo importante queda lejos de las esquinas.
    private fun drawWide(c: Canvas, m: Maneuver, screen: Screen) {
        val left = if (m.icon == null) 70f else 204f
        // La columna derecha solo ocupa sitio si hay algo que mostrar en ella.
        val right = if (screen.speedKmh != null || screen.limit != null || screen.alert != null) 415f else 470f
        drawIcon(c, m.icon, 112f, 106f, 150f)
        drawDistance(c, m, left, 112f, if (screen.clock == null) 108f else 96f, minOf(250f, right - left))
        drawLine(c, m.text.street, left, 151f, 36f, right - left, accent)
        drawLine(c, m.text.footer, left, 187f, 26f, minOf(430f, right) - left, Color.WHITE)
        centred {
            screen.clock?.let { pill(c, 260f, 22f, it) }
            drawSpeed(c, screen, LONG - 60f, SHORT - 62f)
            // Una sola casilla: el aviso, que dura segundos, tapa el límite.
            val top = SHORT - 132f
            screen.alert?.let { drawAlert(c, it, LONG - 64f, top - 10f) } ?: screen.limit?.let { drawLimit(c, it, LONG - 60f, top) }
        }
    }

    private fun drawPanel(c: Canvas, m: Maneuver) {
        val centre = 122f
        drawIcon(c, m.icon, centre, 48f, 76f)
        centred {
            drawDistance(c, m, centre, 131f, 56f, 180f)
            drawLine(c, m.text.street, centre, 163f, 27f, 184f, accent)
            drawLine(c, m.text.footer, centre + 6f, 190f, 18f, 148f, Color.WHITE)
        }
    }

    private fun drawPortrait(c: Canvas, m: Maneuver, screen: Screen) {
        val centre = SHORT / 2f
        val map = screen.map != null
        if (!map) drawIcon(c, m.icon, centre, 180f, 136f) else drawIcon(c, m.icon, centre, PORTRAIT_MAP + 48f, 84f)
        centred {
            val top = if (map) PORTRAIT_MAP + 148f else 335f
            drawDistance(c, m, centre, top, if (map) 62f else 80f, 190f)
            drawLine(c, m.text.street, centre, top + 38f, 28f, 192f, accent)
            drawLine(c, m.text.footer, centre, top + 68f, 20f, 150f, Color.WHITE)
            if (map) return@centred
            screen.alert?.let { drawAlert(c, it, centre, 56f) } ?: screen.clock?.let { pill(c, centre, 40f, it) }
            val paired = screen.speedKmh != null && screen.limit != null
            screen.limit?.let { drawLimit(c, it, if (paired) 72f else centre, 455f) }
            drawSpeed(c, screen, if (paired) 140f else centre, 455f)
        }
    }

    private fun drawMap(c: Canvas, screen: Screen, landscape: Boolean, width: Float) {
        val map = screen.map ?: return
        val left = if (landscape) width - map.width else 0f
        c.drawBitmap(map, left, 0f, image)
        val x = left + map.width / 2f
        drawPuck(c, x, map.height * MapRenderer.PUCK_HEIGHT)
        centred {
            screen.clock?.let { pill(c, x, if (landscape) 24f else 40f, it) }
            val sx = if (landscape) width - 60f else width - 38f
            // Con el mapa vertical a pantalla completa, la esquina inferior es curva.
            val sy = map.height - if (landscape) 62f else if (map.height == LONG) 110f else 36f
            drawSpeed(c, screen, sx, sy)
            screen.limit?.let { drawLimit(c, it, sx, if (screen.speedKmh == null) sy else sy - 70f) }
            screen.alert?.let { drawAlert(c, it, if (!landscape) 40f else if (left == 0f) 92f else left + 48f, if (landscape) 60f else 84f) }
        }
    }

    private fun drawSpeed(c: Canvas, screen: Screen, x: Float, y: Float) {
        val speed = screen.speedKmh ?: return
        fill.color = Color.WHITE
        c.drawCircle(x, y, 33f, fill)
        fill.color = if (screen.speeding) DANGER else SPEED
        c.drawCircle(x, y, 30f, fill)
        drawFitted(c, speed.toString(), x, y + 8f, 32f, 50f, Color.WHITE)
        drawFitted(c, "km/h", x, y + 21f, 13f, 40f, Color.WHITE)
    }

    private fun drawPuck(c: Canvas, x: Float, y: Float) {
        fill.color = Color.BLACK
        c.drawCircle(x, y, 24f, fill)
        fill.color = accent
        c.drawPath(Path().apply {
            moveTo(x, y - 20f); lineTo(x + 15f, y + 15f); lineTo(x, y + 7f); lineTo(x - 15f, y + 15f); close()
        }, fill)
    }

    private fun drawLimit(c: Canvas, limit: Int, x: Float, y: Float) {
        fill.color = DANGER
        c.drawCircle(x, y, 30f, fill)
        fill.color = Color.WHITE
        c.drawCircle(x, y, 23f, fill)
        drawFitted(c, limit.toString(), x, y + 10f, 28f, 38f, Color.BLACK)
    }

    private fun drawAlert(c: Canvas, alert: RoadAlert, x: Float, y: Float) {
        fill.color = Color.BLACK
        c.drawRoundRect(RectF(x - 38f, y - 34f, x + 38f, y + 46f), 14f, 14f, fill)
        if (alert.kind == AlertKind.CAMERA) {
            fill.color = DANGER
            c.drawRoundRect(RectF(x - 26f, y - 22f, x + 26f, y + 16f), 8f, 8f, fill)
            c.drawRect(x - 9f, y - 29f, x + 9f, y - 20f, fill)
            fill.color = Color.WHITE
            c.drawCircle(x, y - 3f, 12f, fill)
            fill.color = Color.BLACK
            c.drawCircle(x, y - 3f, 6f, fill)
        } else {
            fill.color = WARNING
            c.drawPath(Path().apply { moveTo(x, y - 30f); lineTo(x + 30f, y + 18f); lineTo(x - 30f, y + 18f); close() }, fill)
            fill.color = Color.BLACK
            if (alert.kind == AlertKind.BUMP) c.drawArc(RectF(x - 15f, y - 6f, x + 15f, y + 24f), 180f, 180f, true, fill)
            else {
                c.drawRect(x - 9f, y - 8f, x - 5f, y + 13f, fill)
                c.drawRect(x + 5f, y - 8f, x + 9f, y + 13f, fill)
                for (rung in 0..2) c.drawRect(x - 13f, y - 5f + rung * 7f, x + 13f, y - 2f + rung * 7f, fill)
            }
        }
        drawFitted(c, "${(alert.metres + 5) / 10 * 10} m", x, y + 40f, 20f, 70f, Color.WHITE)
    }

    private fun pill(c: Canvas, x: Float, y: Float, value: String) {
        text.textSize = 22f
        val half = text.measureText(value) / 2 + 10f
        fill.color = Color.BLACK
        c.drawRoundRect(RectF(x - half, y - 15f, x + half, y + 15f), 15f, 15f, fill)
        text.color = Color.WHITE
        c.drawText(value, x, y + 8f, text)
    }

    private fun drawIcon(c: Canvas, icon: Bitmap?, x: Float, y: Float, size: Float) {
        if (icon != null) c.drawBitmap(icon, null, RectF(x - size / 2, y - size / 2, x + size / 2, y + size / 2), tint)
    }

    /** Número grande y unidad pequeña en la misma línea, alineados según el texto actual. */
    private fun drawDistance(c: Canvas, m: Maneuver, x: Float, y: Float, size: Float, max: Float) {
        val number = m.text.distance
        if (number.isEmpty()) return
        val unit = " " + m.text.unit
        text.textSize = size
        val numberWidth = text.measureText(number)
        text.textSize = size * UNIT_SCALE
        val total = numberWidth + text.measureText(unit)
        val scale = minOf(1f, max / total)
        val start = if (text.textAlign == Paint.Align.CENTER) x - total * scale / 2 else x
        val align = text.textAlign
        text.textAlign = Paint.Align.LEFT
        text.color = Color.WHITE
        text.textSize = size * scale
        c.drawText(number, start, y, text)
        text.textSize = size * UNIT_SCALE * scale
        c.drawText(unit, start + numberWidth * scale, y, text)
        text.textAlign = align
    }

    private fun drawFitted(c: Canvas, value: String, x: Float, y: Float, size: Float, max: Float, color: Int) {
        text.textSize = size
        val width = text.measureText(value)
        if (width > max) text.textSize = size * max / width
        text.color = color
        c.drawText(value, x, y, text)
    }

    /** Encoge hasta un 25 % antes de recortar con puntos suspensivos. */
    private fun drawLine(c: Canvas, value: String, x: Float, y: Float, size: Float, max: Float, color: Int) {
        text.textSize = size
        text.textSize = size * (max / text.measureText(value).coerceAtLeast(1f)).coerceIn(0.75f, 1f)
        text.color = color
        c.drawText(TextUtils.ellipsize(value, text, max, TextUtils.TruncateAt.END).toString(), x, y, text)
    }

    private inline fun centred(block: () -> Unit) {
        text.textAlign = Paint.Align.CENTER
        block()
        text.textAlign = Paint.Align.LEFT
    }

    companion object {
        const val SHORT = 212
        const val LONG = 520
        const val PANEL = 220
        const val PORTRAIT_MAP = 270
        private const val UNIT_SCALE = 0.55f
        private val SPEED = Color.rgb(0, 70, 230)
        private val DANGER = Color.rgb(230, 20, 20)
        private val WARNING = Color.rgb(255, 200, 0)

        fun png(bitmap: Bitmap, accent: Int): ByteArray {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return PalettePng.encode(pixels, bitmap.width, bitmap.height, accent and 0xffffff)
        }
    }
}
