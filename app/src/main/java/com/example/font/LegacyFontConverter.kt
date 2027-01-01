package com.example.font

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt

data class LegacySlotMapping(
    val legacyCodePoint: Int,
    val legacyLabel: String,
    val glyphId: Int,
    val targetUnicodeChar: String,
    val loops: List<List<IntPt>>,
    val advanceWidth: Int,
)

data class LegacyFontInspection(
    val ok: Boolean,
    val fontName: String = "",
    val presetUsed: LegacyPreset = LegacyPreset.ML_TT,
    val totalCmapEntries: Int = 0,
    val mappedSlots: List<LegacySlotMapping> = emptyList(),
    val error: String? = null,
)

object LegacyFontConverter {

    suspend fun inspectLegacyFont(
        ttfFile: File,
        preset: LegacyPreset,
    ): LegacyFontInspection = withContext(Dispatchers.Default) {
        try {
            val bytes = ttfFile.readBytes()
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
            if (bytes.size < 12) {
                return@withContext LegacyFontInspection(ok = false, error = "Invalid font file.")
            }
            val numTables = buf.getShort(4).toInt() and 0xFFFF
            val tables = mutableMapOf<String, IntRange>()
            for (i in 0 until numTables) {
                val off = 12 + i * 16
                if (off + 16 > bytes.size) break
                val tag = String(bytes, off, 4, Charsets.US_ASCII)
                val tOff = buf.getInt(off + 8)
                val tLen = buf.getInt(off + 12)
                if (tOff >= 0 && tLen >= 0 && tOff + tLen <= bytes.size) {
                    tables[tag] = tOff until (tOff + tLen)
                }
            }

            val glyfRange = tables["glyf"]
                ?: return@withContext LegacyFontInspection(
                    ok = false,
                    error = "Only TrueType (.ttf) outline fonts with a 'glyf' table can be converted directly.",
                )
            val locaRange = tables["loca"]
                ?: return@withContext LegacyFontInspection(ok = false, error = "Missing 'loca' table.")
            val headRange = tables["head"]
                ?: return@withContext LegacyFontInspection(ok = false, error = "Missing 'head' table.")
            val maxpRange = tables["maxp"]
                ?: return@withContext LegacyFontInspection(ok = false, error = "Missing 'maxp' table.")
            val hheaRange = tables["hhea"]
            val hmtxRange = tables["hmtx"]

            val upm = (buf.getShort(headRange.first + 18).toInt() and 0xFFFF).coerceAtLeast(1)
            val indexToLocFormat = buf.getShort(headRange.first + 50).toInt()
            val numGlyphs = buf.getShort(maxpRange.first + 4).toInt() and 0xFFFF
            val numberOfHMetrics = if (hheaRange != null && hheaRange.first + 36 <= bytes.size) {
                buf.getShort(hheaRange.first + 34).toInt() and 0xFFFF
            } else 0

            val cmap = readAnyCmap(buf, tables["cmap"])
            val scaleTo1000 = 1000f / upm.toFloat()
            val map = LegacyMalayalamMaps.mapForPreset(preset)

            val slots = mutableListOf<LegacySlotMapping>()
            val seenTargets = HashSet<String>()

            for ((cp, gid) in cmap.entries.sortedBy { it.key }) {
                if (gid <= 0 || gid >= numGlyphs) continue
                val normCp = LegacyMalayalamMaps.normalizeLegacyCodePoint(cp)
                val targetUni = map[normCp] ?: continue
                if (targetUni == " " || !seenTargets.add(targetUni)) continue

                val loops = extractTrueTypeGlyphLoops(
                    buf = buf,
                    glyfBase = glyfRange.first,
                    locaBase = locaRange.first,
                    indexToLocFormat = indexToLocFormat,
                    numGlyphs = numGlyphs,
                    gid = gid,
                    scale = scaleTo1000,
                    depth = 0,
                )
                if (loops.isEmpty()) continue

                val rawAdv = readAdvanceWidth(buf, hmtxRange, numberOfHMetrics, gid)
                val adv = if (rawAdv > 0) (rawAdv * scaleTo1000).roundToInt() else 500
                val label = if (normCp in 33..126) "'${normCp.toChar()}'" else "0x%02X".format(normCp)

                slots += LegacySlotMapping(
                    legacyCodePoint = normCp,
                    legacyLabel = label,
                    glyphId = gid,
                    targetUnicodeChar = targetUni,
                    loops = loops,
                    advanceWidth = adv,
                )
            }

            val info = TtfInspector.inspect(ttfFile)
            val fontName = info.fontName.ifBlank { ttfFile.nameWithoutExtension }

            LegacyFontInspection(
                ok = true,
                fontName = fontName,
                presetUsed = preset,
                totalCmapEntries = cmap.size,
                mappedSlots = slots,
            )
        } catch (t: Throwable) {
            LegacyFontInspection(ok = false, error = t.message ?: "Failed to parse legacy font.")
        }
    }

    suspend fun convertToUnicodeTtf(
        familyName: String,
        slots: List<LegacySlotMapping>,
        outputTtfFile: File,
    ): CompileResult {
        val inputs = slots.map { slot ->
            PrebuiltGlyphInput(
                character = slot.targetUnicodeChar,
                loops = slot.loops,
                advanceWidth = slot.advanceWidth,
            )
        }
        return TtfCompiler.compileFromPrebuiltGlyphs(
            familyName = familyName,
            baseGap = 14,
            fontScale = 1.0f,
            signTight = 26,
            prebuiltGlyphs = inputs,
            outputTtfFile = outputTtfFile,
        )
    }

    /**
     * Renders a glyph's TrueType loops onto a 600x600 studio canvas bitmap so users can edit it in Draw Studio.
     */
    fun renderLoopsToStudioBitmap(loops: List<List<IntPt>>): Bitmap {
        val size = 600
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (loops.isEmpty()) return bmp
        val canvas = Canvas(bmp)
        val path = Path().apply { fillType = Path.FillType.WINDING }
        val scale = 200f / (1000f * 1.35f) * (size / 200f)
        val baselineY = size * 0.78f

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        for (loop in loops) {
            for (p in loop) {
                val sx = p.x * scale
                if (sx < minX) minX = sx
                if (sx > maxX) maxX = sx
            }
        }
        val shiftX = if (minX.isFinite()) (size / 2f) - ((minX + maxX) / 2f) else 0f

        for (loop in loops) {
            val n = loop.size
            if (n < 3) continue
            val firstMidX = ((loop[n - 1].x + loop[0].x) * 0.5f) * scale + shiftX
            val firstMidY = baselineY - ((loop[n - 1].y + loop[0].y) * 0.5f) * scale
            path.moveTo(firstMidX, firstMidY)
            for (i in 0 until n) {
                val p = loop[i]
                val nxt = loop[(i + 1) % n]
                val cx = p.x * scale + shiftX
                val cy = baselineY - p.y * scale
                val ex = ((p.x + nxt.x) * 0.5f) * scale + shiftX
                val ey = baselineY - ((p.y + nxt.y) * 0.5f) * scale
                path.quadTo(cx, cy, ex, ey)
            }
            path.close()
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, paint)
        return bmp
    }

    private fun readAdvanceWidth(
        buf: ByteBuffer,
        hmtxRange: IntRange?,
        numberOfHMetrics: Int,
        gid: Int,
    ): Int {
        if (hmtxRange == null || numberOfHMetrics == 0) return 500
        val idx = gid.coerceAtMost(numberOfHMetrics - 1)
        val off = hmtxRange.first + idx * 4
        return if (off + 2 <= buf.limit()) buf.getShort(off).toInt() and 0xFFFF else 500
    }

    private fun readAnyCmap(buf: ByteBuffer, range: IntRange?): Map<Int, Int> {
        val result = LinkedHashMap<Int, Int>()
        range ?: return result
        val base = range.first
        if (base + 4 > buf.limit()) return result
        val numTables = buf.getShort(base + 2).toInt() and 0xFFFF
        var bestSub = -1
        var bestFormat = -1

        for (i in 0 until numTables) {
            val rec = base + 4 + i * 8
            if (rec + 8 > buf.limit()) break
            val platformId = buf.getShort(rec).toInt() and 0xFFFF
            val encodingId = buf.getShort(rec + 2).toInt() and 0xFFFF
            val subOff = base + buf.getInt(rec + 4)
            if (subOff < base || subOff + 4 > buf.limit()) continue
            val fmt = buf.getShort(subOff).toInt() and 0xFFFF
            if (fmt == 4 && (platformId == 3 || platformId == 0)) {
                if (bestFormat != 4 || (platformId == 3 && encodingId == 1)) {
                    bestSub = subOff; bestFormat = 4
                }
            } else if (fmt == 0 && bestSub == -1) {
                bestSub = subOff; bestFormat = 0
            } else if (fmt == 6 && bestSub == -1) {
                bestSub = subOff; bestFormat = 6
            }
        }

        when (bestFormat) {
            0 -> if (bestSub + 262 <= buf.limit()) {
                for (cp in 0 until 256) {
                    val gid = buf.get(bestSub + 6 + cp).toInt() and 0xFF
                    if (gid != 0) result[cp] = gid
                }
            }
            6 -> if (bestSub + 10 <= buf.limit()) {
                val firstCode = buf.getShort(bestSub + 6).toInt() and 0xFFFF
                val entryCount = buf.getShort(bestSub + 8).toInt() and 0xFFFF
                for (k in 0 until entryCount) {
                    val p = bestSub + 10 + k * 2
                    if (p + 2 > buf.limit()) break
                    val gid = buf.getShort(p).toInt() and 0xFFFF
                    if (gid != 0) result[firstCode + k] = gid
                }
            }
            4 -> if (bestSub + 14 <= buf.limit()) {
                val segCount = (buf.getShort(bestSub + 6).toInt() and 0xFFFF) / 2
                val endOff = bestSub + 14
                val startOff = endOff + segCount * 2 + 2
                val deltaOff = startOff + segCount * 2
                val rangeOff = deltaOff + segCount * 2
                for (s in 0 until segCount) {
                    if (rangeOff + s * 2 + 2 > buf.limit()) break
                    val endCode = buf.getShort(endOff + s * 2).toInt() and 0xFFFF
                    val startCode = buf.getShort(startOff + s * 2).toInt() and 0xFFFF
                    if (startCode == 0xFFFF && endCode == 0xFFFF) break
                    val idDelta = buf.getShort(deltaOff + s * 2).toInt()
                    val rOff = buf.getShort(rangeOff + s * 2).toInt() and 0xFFFF
                    for (cp in startCode..endCode) {
                        val gid = if (rOff == 0) {
                            (cp + idDelta) and 0xFFFF
                        } else {
                            val ptr = rangeOff + s * 2 + rOff + (cp - startCode) * 2
                            if (ptr + 2 <= buf.limit()) {
                                val raw = buf.getShort(ptr).toInt() and 0xFFFF
                                if (raw == 0) 0 else (raw + idDelta) and 0xFFFF
                            } else 0
                        }
                        if (gid != 0) result[cp] = gid
                    }
                }
            }
        }
        return result
    }

    private fun extractTrueTypeGlyphLoops(
        buf: ByteBuffer,
        glyfBase: Int,
        locaBase: Int,
        indexToLocFormat: Int,
        numGlyphs: Int,
        gid: Int,
        scale: Float,
        depth: Int,
    ): List<List<IntPt>> {
        if (depth > 4 || gid < 0 || gid >= numGlyphs) return emptyList()
        val startOff: Int
        val endOff: Int
        if (indexToLocFormat == 0) {
            val p = locaBase + gid * 2
            if (p + 4 > buf.limit()) return emptyList()
            startOff = (buf.getShort(p).toInt() and 0xFFFF) * 2
            endOff = (buf.getShort(p + 2).toInt() and 0xFFFF) * 2
        } else {
            val p = locaBase + gid * 4
            if (p + 8 > buf.limit()) return emptyList()
            startOff = buf.getInt(p)
            endOff = buf.getInt(p + 4)
        }
        if (endOff <= startOff) return emptyList()
        val gOff = glyfBase + startOff
        if (gOff + 10 > buf.limit()) return emptyList()

        val numContours = buf.getShort(gOff).toInt()
        if (numContours == 0) return emptyList()

        // Composite glyph
        if (numContours < 0) {
            var pos = gOff + 10
            val out = mutableListOf<List<IntPt>>()
            while (pos + 4 <= buf.limit()) {
                val flags = buf.getShort(pos).toInt() and 0xFFFF
                val subGid = buf.getShort(pos + 2).toInt() and 0xFFFF
                pos += 4
                val dx: Int
                val dy: Int
                if ((flags and 0x0001) != 0) { // ARG_1_AND_2_ARE_WORDS
                    if (pos + 4 > buf.limit()) break
                    dx = buf.getShort(pos).toInt()
                    dy = buf.getShort(pos + 2).toInt()
                    pos += 4
                } else {
                    if (pos + 2 > buf.limit()) break
                    dx = buf.get(pos).toInt()
                    dy = buf.get(pos + 1).toInt()
                    pos += 2
                }
                if ((flags and 0x0008) != 0) pos += 2
                else if ((flags and 0x0040) != 0) pos += 4
                else if ((flags and 0x0080) != 0) pos += 8

                val subLoops = extractTrueTypeGlyphLoops(
                    buf, glyfBase, locaBase, indexToLocFormat, numGlyphs, subGid, scale, depth + 1,
                )
                val sdx = (dx * scale).roundToInt()
                val sdy = (dy * scale).roundToInt()
                for (loop in subLoops) {
                    out += loop.map { IntPt(it.x + sdx, it.y + sdy) }
                }
                if ((flags and 0x0020) == 0) break // MORE_COMPONENTS
            }
            return out
        }

        // Simple glyph
        var pos = gOff + 10
        if (pos + numContours * 2 + 2 > buf.limit()) return emptyList()
        val endPts = IntArray(numContours)
        for (c in 0 until numContours) {
            endPts[c] = buf.getShort(pos).toInt() and 0xFFFF
            pos += 2
        }
        val numPoints = (endPts.lastOrNull() ?: -1) + 1
        if (numPoints <= 0) return emptyList()

        val instrLen = buf.getShort(pos).toInt() and 0xFFFF
        pos += 2 + instrLen
        if (pos > buf.limit()) return emptyList()

        val flags = IntArray(numPoints)
        var fi = 0
        while (fi < numPoints && pos < buf.limit()) {
            val f = buf.get(pos++).toInt() and 0xFF
            flags[fi++] = f
            if ((f and 0x08) != 0 && pos < buf.limit()) {
                val repeat = buf.get(pos++).toInt() and 0xFF
                for (r in 0 until repeat) {
                    if (fi < numPoints) flags[fi++] = f
                }
            }
        }

        val xs = IntArray(numPoints)
        var curX = 0
        for (i in 0 until numPoints) {
            val f = flags[i]
            val dx = when {
                (f and 0x02) != 0 -> {
                    val v = if (pos < buf.limit()) buf.get(pos++).toInt() and 0xFF else 0
                    if ((f and 0x10) != 0) v else -v
                }
                (f and 0x10) != 0 -> 0
                else -> {
                    if (pos + 2 <= buf.limit()) {
                        val v = buf.getShort(pos).toInt()
                        pos += 2
                        v
                    } else 0
                }
            }
            curX += dx
            xs[i] = curX
        }

        val ys = IntArray(numPoints)
        var curY = 0
        for (i in 0 until numPoints) {
            val f = flags[i]
            val dy = when {
                (f and 0x04) != 0 -> {
                    val v = if (pos < buf.limit()) buf.get(pos++).toInt() and 0xFF else 0
                    if ((f and 0x20) != 0) v else -v
                }
                (f and 0x20) != 0 -> 0
                else -> {
                    if (pos + 2 <= buf.limit()) {
                        val v = buf.getShort(pos).toInt()
                        pos += 2
                        v
                    } else 0
                }
            }
            curY += dy
            ys[i] = curY
        }

        val loops = mutableListOf<List<IntPt>>()
        var startPt = 0
        for (c in 0 until numContours) {
            val endPt = endPts[c].coerceAtMost(numPoints - 1)
            val loop = mutableListOf<IntPt>()
            for (k in startPt..endPt) {
                loop += IntPt((xs[k] * scale).roundToInt(), (ys[k] * scale).roundToInt())
            }
            if (loop.size >= 3) loops += loop
            startPt = endPt + 1
        }
        return loops
    }
}
