package com.example.ui.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class DrawTool(val shortTitle: String, val contentDesc: String) {
    CALLIGRAPHY("നിബ്", "Calligraphy Nib"),
    REED_PEN("മുള പേന", "Reed Qalam Pen"),
    FOUNTAIN("ഫൗണ്ടൻ", "Fountain Pen"),
    BRUSH("ബ്രഷ്", "Brush Pen"),
    MARKER("മാർക്കർ", "Chisel Marker"),
    GEL_PEN("ജെൽ", "Gel Pen"),
    RIBBON("ഇരട്ട വര", "Parallel Twin Nib"),
    MONO("മോണോ", "Monoline Pen"),
    ERASER("ഇറേസർ", "Eraser"),
}

data class PasteLayer(
    val sourceBitmap: Bitmap,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val origW: Float,
    val origH: Float,
    val extraThick: Float = 0f,
    val flipH: Boolean = false,
    val keepThickness: Boolean = true,
    val cachedBitmap: Bitmap? = null,
    val cachedPad: Int = 0,
)

class DrawingCanvasEngine {
    companion object {
        const val CANVAS_SIZE = 600
        private const val MAX_HISTORY = 25
    }

    val inkBitmap: Bitmap = Bitmap.createBitmap(CANVAS_SIZE, CANVAS_SIZE, Bitmap.Config.ARGB_8888)
    private val inkCanvas = Canvas(inkBitmap)
    private val history = ArrayDeque<Bitmap>()
    private val reusableRow = IntArray(CANVAS_SIZE)

    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }
    private val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.FILL
    }
    private val tempRect = RectF()

    private var stabX = 0f
    private var stabY = 0f
    private var lastDrawX = 0f
    private var lastDrawY = 0f
    private var lastMidX = 0f
    private var lastMidY = 0f
    private var lastW = 20f
    private var lastMidW = 20f
    private var lastTimeMs = 0L
    private var hasMoved = false

    init {
        pushHistory()
    }

    fun loadBitmap(source: Bitmap?) {
        inkBitmap.eraseColor(Color.TRANSPARENT)
        if (source != null) {
            val dest = RectF(0f, 0f, CANVAS_SIZE.toFloat(), CANVAS_SIZE.toFloat())
            inkCanvas.drawBitmap(source, null, dest, null)
        }
        history.clear()
        pushHistory()
    }

    fun clear(saveHistory: Boolean = true) {
        inkBitmap.eraseColor(Color.TRANSPARENT)
        if (saveHistory) {
            history.clear()
            pushHistory()
        }
    }

    fun hasInk(): Boolean {
        for (y in 0 until CANVAS_SIZE step 2) {
            inkBitmap.getPixels(reusableRow, 0, CANVAS_SIZE, 0, y, CANVAS_SIZE, 1)
            for (x in 0 until CANVAS_SIZE step 2) {
                if (((reusableRow[x] ushr 24) and 0xFF) > 20) return true
            }
        }
        return false
    }

    fun copyInkBitmap(): Bitmap = inkBitmap.copy(Bitmap.Config.ARGB_8888, true)

    fun undo(): Boolean {
        if (history.size <= 1) {
            clear(saveHistory = true)
            return true
        }
        history.removeLast()
        val prev = history.last()
        inkBitmap.eraseColor(Color.TRANSPARENT)
        inkCanvas.drawBitmap(prev, 0f, 0f, null)
        return true
    }

    fun importPhotoBitmap(source: Bitmap) {
        inkBitmap.eraseColor(Color.TRANSPARENT)
        val scale = min(440f / source.width, 440f / source.height)
        val w = source.width * scale
        val h = source.height * scale
        val left = (CANVAS_SIZE - w) / 2f
        val top = (520f - h) / 2f
        val temp = Bitmap.createBitmap(CANVAS_SIZE, CANVAS_SIZE, Bitmap.Config.ARGB_8888)
        val tempCanvas = Canvas(temp)
        tempCanvas.drawBitmap(source, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))

        val pixels = IntArray(CANVAS_SIZE * CANVAS_SIZE)
        temp.getPixels(pixels, 0, CANVAS_SIZE, 0, 0, CANVAS_SIZE, CANVAS_SIZE)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            pixels[i] = if (a > 60 && lum < 165f) Color.BLACK else Color.TRANSPARENT
        }
        inkBitmap.setPixels(pixels, 0, CANVAS_SIZE, 0, 0, CANVAS_SIZE, CANVAS_SIZE)
        temp.recycle()
        pushHistory()
    }

    fun beginStroke(
        x: Float,
        y: Float,
        pressure: Float,
        isStylus: Boolean,
        tool: DrawTool,
        brushSize: Int,
        nibAngle: Int,
    ) {
        stabX = x
        stabY = y
        lastDrawX = x
        lastDrawY = y
        lastMidX = x
        lastMidY = y
        lastTimeMs = System.currentTimeMillis()
        hasMoved = false
        lastW = computeTargetWidth(0.2f, pressure, isStylus, tool, brushSize)
        lastMidW = lastW
        stamp(x, y, lastW, tool, nibAngle)
    }

    fun moveStroke(
        x: Float,
        y: Float,
        pressure: Float,
        isStylus: Boolean,
        tool: DrawTool,
        brushSize: Int,
        smoothLevel: Int,
        nibAngle: Int,
    ) {
        val effectiveSmooth = if (tool == DrawTool.GEL_PEN) max(smoothLevel, 75) else smoothLevel
        val alpha = 1f - (effectiveSmooth / 100f) * 0.85f
        stabX += (x - stabX) * alpha
        stabY += (y - stabY) * alpha
        val dist = hypot(stabX - lastDrawX, stabY - lastDrawY)
        if (dist < 1.8f) return
        hasMoved = true
        val now = System.currentTimeMillis()
        val dt = max(2L, now - lastTimeMs).toFloat()
        lastTimeMs = now
        val speed = dist / dt
        val curW = lastW * 0.68f + computeTargetWidth(speed, pressure, isStylus, tool, brushSize) * 0.32f
        val midX = (lastDrawX + stabX) / 2f
        val midY = (lastDrawY + stabY) / 2f
        val midW = (lastW + curW) / 2f
        drawQuadSegment(lastMidX, lastMidY, lastMidW, lastDrawX, lastDrawY, midX, midY, midW, tool, nibAngle)
        lastMidX = midX
        lastMidY = midY
        lastMidW = midW
        lastDrawX = stabX
        lastDrawY = stabY
        lastW = curW
    }

    fun endStroke(tool: DrawTool, nibAngle: Int) {
        if (hasMoved) {
            val endW = when (tool) {
                DrawTool.BRUSH -> max(3f, lastW * 0.65f)
                DrawTool.GEL_PEN -> max(2f, lastW * 0.82f)
                else -> lastW
            }
            drawQuadSegment(lastMidX, lastMidY, lastMidW, lastDrawX, lastDrawY, stabX, stabY, endW, tool, nibAngle)
        }
        pushHistory()
    }

    fun commitPaste(layer: PasteLayer) {
        val bmp = layer.cachedBitmap ?: layer.sourceBitmap
        val dx = layer.x - layer.cachedPad
        val dy = layer.y - layer.cachedPad
        inkCanvas.drawBitmap(bmp, dx, dy, null)
        pushHistory()
    }

    private fun pushHistory() {
        if (history.size >= MAX_HISTORY) history.removeFirst()
        history.addLast(inkBitmap.copy(Bitmap.Config.ARGB_8888, false))
    }

    private fun computeTargetWidth(
        speed: Float,
        pressure: Float,
        isStylus: Boolean,
        tool: DrawTool,
        brushSize: Int,
    ): Float {
        val base = brushSize.toFloat()
        val hasPen = isStylus && pressure > 0f && pressure <= 1f
        return when (tool) {
            DrawTool.MONO, DrawTool.CALLIGRAPHY, DrawTool.REED_PEN, DrawTool.MARKER, DrawTool.RIBBON -> base
            DrawTool.ERASER -> base * 1.35f
            DrawTool.GEL_PEN -> base * if (hasPen) {
                (0.68f + pressure * 0.25f)
            } else {
                (0.84f - speed * 0.10f).coerceIn(0.62f, 0.84f)
            }
            DrawTool.FOUNTAIN -> base * if (hasPen) {
                0.45f + pressure * 0.75f
            } else {
                (1.12f - speed * 0.28f).coerceIn(0.42f, 1.12f)
            }
            DrawTool.BRUSH -> base * if (hasPen) {
                0.22f + pressure * 1.15f
            } else {
                (1.35f - speed * 0.45f).coerceIn(0.24f, 1.35f)
            }
        }
    }

    private fun stamp(x: Float, y: Float, size: Float, tool: DrawTool, nibAngle: Int) {
        when (tool) {
            DrawTool.ERASER -> {
                inkCanvas.drawCircle(x, y, max(1f, size / 2f), erasePaint)
            }
            DrawTool.CALLIGRAPHY -> {
                val rx = max(2f, size * 0.62f)
                val ry = max(1.5f, size * 0.16f)
                inkCanvas.save()
                inkCanvas.translate(x, y)
                inkCanvas.rotate(-nibAngle.toFloat())
                tempRect.set(-rx, -ry, rx, ry)
                inkCanvas.drawOval(tempRect, drawPaint)
                inkCanvas.restore()
            }
            DrawTool.REED_PEN -> {
                // Traditional Malayalam reed qalam: sharp hairline & broad downstroke
                val rx = max(2.5f, size * 0.72f)
                val ry = max(1.1f, size * 0.10f)
                inkCanvas.save()
                inkCanvas.translate(x, y)
                inkCanvas.rotate(-(nibAngle + 15f).coerceIn(15f, 80f))
                tempRect.set(-rx, -ry, rx, ry)
                inkCanvas.drawOval(tempRect, drawPaint)
                inkCanvas.restore()
            }
            DrawTool.MARKER -> {
                // Chisel-tip felt marker with crisp rounded-rectangle edges
                val rx = max(2.5f, size * 0.65f)
                val ry = max(2f, size * 0.24f)
                inkCanvas.save()
                inkCanvas.translate(x, y)
                inkCanvas.rotate(-nibAngle.toFloat())
                tempRect.set(-rx, -ry, rx, ry)
                inkCanvas.drawRoundRect(tempRect, 2f, 2f, drawPaint)
                inkCanvas.restore()
            }
            DrawTool.RIBBON -> {
                // Parallel twin-nib calligraphy stroke
                val offset = max(3f, size * 0.42f)
                val subSize = max(2.2f, size * 0.22f)
                val rad = -nibAngle * Math.PI / 180.0
                val ox = (cos(rad) * offset).toFloat()
                val oy = (sin(rad) * offset).toFloat()
                inkCanvas.drawCircle(x - ox, y - oy, subSize, drawPaint)
                inkCanvas.drawCircle(x + ox, y + oy, subSize, drawPaint)
            }
            else -> {
                inkCanvas.drawCircle(x, y, max(1f, size / 2f), drawPaint)
            }
        }
    }

    private fun drawQuadSegment(
        x0: Float,
        y0: Float,
        w0: Float,
        cx: Float,
        cy: Float,
        x1: Float,
        y1: Float,
        w1: Float,
        tool: DrawTool,
        nibAngle: Int,
    ) {
        val dist = hypot(cx - x0, cy - y0) + hypot(x1 - cx, y1 - cy)
        val divisor = when (tool) {
            DrawTool.CALLIGRAPHY, DrawTool.REED_PEN, DrawTool.MARKER, DrawTool.RIBBON -> 1.1f
            else -> 1.5f
        }
        val steps = max(4, ceil(dist / divisor).toInt())
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val mt = 1f - t
            val px = mt * mt * x0 + 2f * mt * t * cx + t * t * x1
            val py = mt * mt * y0 + 2f * mt * t * cy + t * t * y1
            val pw = w0 + (w1 - w0) * t
            stamp(px, py, pw, tool, nibAngle)
        }
    }
}

object PasteHelper {
    fun createPasteLayerFromBitmap(source: Bitmap, brushSize: Int): PasteLayer? {
        val size = DrawingCanvasEngine.CANVAS_SIZE
        val scaled = if (source.width == size && source.height == size) {
            source
        } else {
            Bitmap.createScaledBitmap(source, size, size, true)
        }
        val pixels = IntArray(size * size)
        scaled.getPixels(pixels, 0, size, 0, 0, size, size)
        var minX = size
        var minY = size
        var maxX = -1
        var maxY = -1
        for (y in 0 until size) {
            val row = y * size
            for (x in 0 until size) {
                if (((pixels[row + x] ushr 24) and 0xFF) > 20) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX) return null
        minX = max(0, minX - 6)
        minY = max(0, minY - 6)
        maxX = min(size - 1, maxX + 6)
        maxY = min(size - 1, maxY + 6)
        val w = maxX - minX + 1
        val h = maxY - minY + 1
        val cropped = Bitmap.createBitmap(scaled, minX, minY, w, h)
        if (scaled !== source) scaled.recycle()
        return refreshPasteBitmap(
            PasteLayer(
                sourceBitmap = cropped,
                x = minX.toFloat(),
                y = minY.toFloat(),
                w = w.toFloat(),
                h = h.toFloat(),
                origW = w.toFloat(),
                origH = h.toFloat(),
            ),
            brushSize,
        )
    }

    fun refreshPasteBitmap(layer: PasteLayer, brushSize: Int): PasteLayer {
        val tw = max(4, layer.w.roundToInt())
        val th = max(4, layer.h.roundToInt())
        val scaleRatio = tw.toFloat() / layer.origW
        val autoR = if (layer.keepThickness && scaleRatio < 0.96f) {
            min(12f, (brushSize * (1f - scaleRatio)) * 0.45f)
        } else {
            0f
        }
        val r = (autoR + layer.extraThick).coerceIn(0f, 16f)
        val pad = ceil(r).toInt() + 2
        val cw = tw + pad * 2
        val ch = th + pad * 2
        val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun drawOriented(dx: Float, dy: Float) {
            c.save()
            if (layer.flipH) {
                c.translate(dx + tw, dy)
                c.scale(-1f, 1f)
                c.drawBitmap(layer.sourceBitmap, null, RectF(0f, 0f, tw.toFloat(), th.toFloat()), paint)
            } else {
                c.drawBitmap(layer.sourceBitmap, null, RectF(dx, dy, dx + tw, dy + th), paint)
            }
            c.restore()
        }

        if (r < 0.4f) {
            drawOriented(pad.toFloat(), pad.toFloat())
        } else {
            val rings = if (r > 3f) listOf(r * 0.5f, r) else listOf(r)
            for (rad in rings) {
                val steps = max(10, ceil(rad * 4f).toInt())
                for (i in 0 until steps) {
                    val ang = (i.toFloat() / steps) * (Math.PI * 2.0).toFloat()
                    drawOriented(pad + cos(ang) * rad, pad + sin(ang) * rad)
                }
            }
            drawOriented(pad.toFloat(), pad.toFloat())
            val pixels = IntArray(cw * ch)
            out.getPixels(pixels, 0, cw, 0, 0, cw, ch)
            for (i in pixels.indices) {
                val alpha = (pixels[i] ushr 24) and 0xFF
                pixels[i] = if (alpha > 90) Color.BLACK else Color.TRANSPARENT
            }
            out.setPixels(pixels, 0, cw, 0, 0, cw, ch)
        }
        return layer.copy(cachedBitmap = out, cachedPad = pad)
    }
}

class GhostWatermarkRenderer {
    private var cachedFontKey: String = ""
    private var cachedScale: Float? = null
    private var lastChar: String = ""
    private var lastKey: String = ""
    private var lastBitmap: Bitmap? = null

    private data class InkBox(val minX: Int, val minY: Int, val w: Int, val h: Int)

    fun render(character: String, typeface: Typeface?, fontKey: String): Bitmap? {
        if (character.isEmpty()) return null
        if (character == lastChar && fontKey == lastKey && lastBitmap != null) {
            return lastBitmap
        }
        val size = DrawingCanvasEngine.CANVAS_SIZE
        val off = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val ox = Canvas(off)
        val baseOriginY = 380f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 170f
            textAlign = Paint.Align.CENTER
            this.typeface = typeface ?: Typeface.DEFAULT
        }
        val pixels = IntArray(size * size)

        fun measureInk(str: String): InkBox? {
            off.eraseColor(Color.TRANSPARENT)
            ox.drawText(str, 300f, baseOriginY, paint)
            off.getPixels(pixels, 0, size, 0, 0, size, size)
            var minX = size
            var minY = size
            var maxX = -1
            var maxY = -1
            for (y in 0 until size) {
                val row = y * size
                for (x in 0 until size) {
                    if (((pixels[row + x] ushr 24) and 0xFF) > 12) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            return if (maxX >= minX) InkBox(minX, minY, maxX - minX + 1, maxY - minY + 1) else null
        }

        if (cachedFontKey != fontKey || cachedScale == null) {
            val bA = measureInk("അ")
            val bWide = measureInk("ക്ഷ")
            val bTall = measureInk("ഈ")
            var s = if (bA != null) 240f / bA.h else 1.4f
            if (bWide != null && bWide.w * s > 515f) s = min(s, 515f / bWide.w)
            if (bTall != null && (baseOriginY - bTall.minY) * s > 382f) {
                s = min(s, 382f / (baseOriginY - bTall.minY))
            }
            cachedFontKey = fontKey
            cachedScale = s
        }

        val chB = measureInk(character)
        if (chB == null) {
            off.recycle()
            return null
        }
        var scale = cachedScale ?: 1.4f
        if (chB.w * scale > 540f) scale = 540f / chB.w

        val targetBaselineY = 468f
        val destW = chB.w * scale
        val destH = chB.h * scale
        val destX = 300f - destW / 2f
        var destY = targetBaselineY + (chB.minY - baseOriginY) * scale
        if (destY < 45f) destY = 45f
        if (destY + destH > 575f) destY = 575f - destH

        off.eraseColor(Color.TRANSPARENT)
        ox.drawText(character, 300f, baseOriginY, paint)
        val cropped = Bitmap.createBitmap(off, chB.minX, chB.minY, chB.w, chB.h)

        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val rx = Canvas(result)
        val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 34
        }
        rx.drawBitmap(cropped, null, RectF(destX, destY, destX + destW, destY + destH), ghostPaint)
        cropped.recycle()
        off.recycle()

        lastChar = character
        lastKey = fontKey
        lastBitmap = result
        return result
    }
}
