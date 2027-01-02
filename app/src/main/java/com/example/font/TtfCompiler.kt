package com.example.font

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class GlyphCompileInput(
    val character: String,
    val pngFile: File,
    val lsb: Int,
    val rsb: Int,
)

data class CompileResult(
    val ok: Boolean,
    val glyphCount: Int = 0,
    val conjunctCount: Int = 0,
    val ttfFile: File? = null,
    val error: String? = null,
)

data class IntPt(val x: Int, val y: Int)
private data class FloatPt(val x: Float, val y: Float)

internal data class PrebuiltGlyphInput(
    val character: String,
    val loops: List<List<IntPt>>,
    val advanceWidth: Int,
)

private data class CompiledGlyph(
    val name: String,
    val codePoint: Int?,
    val loops: List<List<IntPt>>,
    val advanceWidth: Int,
    val lsb: Int,
    val bounds: IntArray?, // [minX, minY, maxX, maxY]
)

internal data class LigRule(val sequenceGids: List<Int>, val targetGid: Int)

object TtfCompiler {
    private const val GRID_SIZE = 200
    private const val VIRAMA = "\u0D4D"
    private val RIGHT_SIGNS = setOf("\u0D3E", "\u0D57", "\u0D02", "\u0D03") // ാ, ൗ, ം, ഃ
    private val TUCK_RIGHT_SIGNS = setOf("\u0D3F", "\u0D40", "\u0D41", "\u0D42", "\u0D43") // ി, ീ, ു, ൂ, ൃ
    private val LEFT_SIGNS = setOf("\u0D46", "\u0D47", "\u0D48") // െ, േ, ൈ

    internal suspend fun compileFromPrebuiltGlyphs(
        familyName: String,
        baseGap: Int,
        fontScale: Float,
        signTight: Int,
        prebuiltGlyphs: List<PrebuiltGlyphInput>,
        outputTtfFile: File,
    ): CompileResult = withContext(Dispatchers.Default) {
        try {
            val cleanName = familyName.trim().ifEmpty { "ConvertedUnicodeFont" }
            val glyphs = mutableListOf<CompiledGlyph>()
            glyphs += CompiledGlyph(".notdef", null, emptyList(), 600, 0, null)
            glyphs += CompiledGlyph("space", 32, emptyList(), max(140, (260f * fontScale).roundToInt()), 0, null)

            val charToGid = HashMap<String, Int>()
            charToGid[" "] = 1

            val akhnRules = mutableListOf<LigRule>()
            val blwfRules = mutableListOf<LigRule>()
            val pstfRules = mutableListOf<LigRule>()
            val prefRules = mutableListOf<LigRule>()
            val halfRules = mutableListOf<LigRule>()
            val baseConsonants = mutableListOf<Int>()

            val singles = prebuiltGlyphs.filter { it.character.codePointCount(0, it.character.length) == 1 }
            val conjuncts = prebuiltGlyphs.filter {
                it.character.codePointCount(0, it.character.length) > 1
            }

            var builtCount = 0
            for (item in singles) {
                val cp = item.character.codePointAt(0)
                if (item.character == " ") {
                    if (item.advanceWidth > 0) {
                        glyphs[1] = glyphs[1].copy(advanceWidth = max(20, (item.advanceWidth * fontScale).roundToInt()))
                    }
                    continue
                }
                if (charToGid.containsKey(item.character)) continue
                val scaledLoops = item.loops.map { loop ->
                    loop.map { p -> IntPt((p.x * fontScale).roundToInt(), (p.y * fontScale).roundToInt()) }
                }
                val bounds = computeBounds(scaledLoops)
                val gid = glyphs.size
                charToGid[item.character] = gid
                glyphs += CompiledGlyph(
                    name = "uni%04X".format(cp),
                    codePoint = cp,
                    loops = scaledLoops,
                    advanceWidth = max(0, (item.advanceWidth * fontScale).roundToInt()),
                    lsb = bounds?.get(0) ?: 0,
                    bounds = bounds,
                )
                builtCount++
                if (cp in 0x0D15..0x0D39) baseConsonants += gid
            }

            // Ensure zero-width joiners (ZWNJ/ZWJ) exist in cmap for chillu sequences
            for (zwCp in intArrayOf(0x200C, 0x200D)) {
                val zwStr = zwCp.toChar().toString()
                if (!charToGid.containsKey(zwStr)) {
                    val gid = glyphs.size
                    charToGid[zwStr] = gid
                    glyphs += CompiledGlyph(
                        name = "uni%04X".format(zwCp),
                        codePoint = zwCp,
                        loops = emptyList(),
                        advanceWidth = 0,
                        lsb = 0,
                        bounds = null,
                    )
                }
            }

            fun ensureSingleChar(ch: String): Int {
                charToGid[ch]?.let { return it }
                val cp = ch.codePointAt(0)
                val gid = glyphs.size
                charToGid[ch] = gid
                if (ch == VIRAMA) {
                    val vLoops = makeFallbackViramaLoops(fontScale)
                    val vb = computeBounds(vLoops)
                    glyphs += CompiledGlyph(
                        name = "uni0D4D",
                        codePoint = cp,
                        loops = vLoops,
                        advanceWidth = (40f * fontScale).roundToInt(),
                        lsb = vb?.get(0) ?: 0,
                        bounds = vb,
                    )
                } else {
                    glyphs += CompiledGlyph(
                        name = "uni%04X".format(cp),
                        codePoint = cp,
                        loops = emptyList(),
                        advanceWidth = (400f * fontScale).roundToInt(),
                        lsb = 0,
                        bounds = null,
                    )
                }
                return gid
            }

            for (item in conjuncts) {
                var idx = 0
                while (idx < item.character.length) {
                    val cp = item.character.codePointAt(idx)
                    ensureSingleChar(String(Character.toChars(cp)))
                    idx += Character.charCount(cp)
                }
            }

            charToGid["ഔ"]?.let { auGid ->
                val oGid = ensureSingleChar("ഒ")
                val auSignGid = ensureSingleChar("ൗ")
                akhnRules += LigRule(listOf(oGid, auSignGid), auGid)
            }

            // Chillu ligatures for <consonant> + virama + ZWJ -> chillu glyph
            val zwjGid = charToGid["\u200D"]
            if (zwjGid != null && charToGid.containsKey(VIRAMA)) {
                val viramaGid = charToGid.getValue(VIRAMA)
                for ((cons, chillu) in LegacyMalayalamMaps.chilluZwjPairs) {
                    val consGid = charToGid[cons]
                    val chilluGid = charToGid[chillu]
                    if (consGid != null && chilluGid != null) {
                        akhnRules += LigRule(listOf(consGid, viramaGid, zwjGid), chilluGid)
                    }
                }
            }

            var builtConjuncts = 0
            for (item in conjuncts) {
                val scaledLoops = item.loops.map { loop ->
                    loop.map { p -> IntPt((p.x * fontScale).roundToInt(), (p.y * fontScale).roundToInt()) }
                }
                val bounds = computeBounds(scaledLoops)
                val gid = glyphs.size
                val cps = toCodePoints(item.character)
                val ligName = "lig_" + cps.joinToString("_") { "%04X".format(it) }
                glyphs += CompiledGlyph(
                    name = ligName,
                    codePoint = null,
                    loops = scaledLoops,
                    advanceWidth = max(20, (item.advanceWidth * fontScale).roundToInt()),
                    lsb = bounds?.get(0) ?: 0,
                    bounds = bounds,
                )
                builtCount++
                builtConjuncts++

                val seqGids = cps.map { ensureSingleChar(String(Character.toChars(it))) }
                when {
                    item.character == "്ര" -> {
                        prefRules += LigRule(seqGids, gid)
                        val raConsGid = ensureSingleChar("ര")
                        val viramaGid = ensureSingleChar(VIRAMA)
                        prefRules += LigRule(listOf(raConsGid, viramaGid), gid)
                    }
                    item.character == "്യ" || item.character == "്വ" -> {
                        pstfRules += LigRule(seqGids, gid)
                    }
                    cps.size == 2 && cps[0] == 0x0D4D && cps[1] !in intArrayOf(0x0D2F, 0x0D30, 0x0D35) -> {
                        blwfRules += LigRule(seqGids, gid)
                    }
                    else -> {
                        akhnRules += LigRule(seqGids, gid)
                        if (item.character == "ന്റ" && charToGid.containsKey("ൻ")) {
                            val chilluN = charToGid.getValue("ൻ")
                            val viramaGid = ensureSingleChar(VIRAMA)
                            val raGid = ensureSingleChar("റ")
                            akhnRules += LigRule(listOf(chilluN, viramaGid, raGid), gid)
                        }
                    }
                }
            }

            if (builtCount == 0) {
                return@withContext CompileResult(ok = false, error = "No mapped glyphs to convert.")
            }

            val fontBytes = assembleSfnt(
                familyName = cleanName,
                fontScale = fontScale,
                glyphs = glyphs,
                akhnRules = akhnRules,
                blwfRules = blwfRules,
                halfRules = halfRules,
                pstfRules = pstfRules,
                prefRules = prefRules,
            )
            outputTtfFile.parentFile?.mkdirs()
            outputTtfFile.writeBytes(fontBytes)

            CompileResult(
                ok = true,
                glyphCount = builtCount,
                conjunctCount = builtConjuncts,
                ttfFile = outputTtfFile,
            )
        } catch (t: Throwable) {
            CompileResult(ok = false, error = t.message ?: "Conversion failed.")
        }
    }

    suspend fun compile(
        familyName: String,
        baseGap: Int,
        fontScale: Float,
        signTight: Int,
        inputs: List<GlyphCompileInput>,
        outputTtfFile: File,
    ): CompileResult = withContext(Dispatchers.Default) {
        try {
            val cleanName = familyName.trim().ifEmpty { "MyMalayalamFont" }
            val glyphs = mutableListOf<CompiledGlyph>()
            glyphs += CompiledGlyph(".notdef", null, emptyList(), 600, 0, null)
            glyphs += CompiledGlyph("space", 32, emptyList(), max(120, (260f * fontScale).roundToInt()), 0, null)

            val charToGid = HashMap<String, Int>()
            charToGid[" "] = 1

            val akhnRules = mutableListOf<LigRule>()
            val blwfRules = mutableListOf<LigRule>()
            val pstfRules = mutableListOf<LigRule>()
            val prefRules = mutableListOf<LigRule>()
            val halfRules = mutableListOf<LigRule>()
            val baseConsonants = mutableListOf<Int>()

            val singles = inputs.filter { it.character.codePointCount(0, it.character.length) == 1 }
            val conjuncts = inputs.filter {
                it.character.codePointCount(0, it.character.length) > 1
            }

            var builtCount = 0
            for (item in singles) {
                if (!item.pngFile.exists()) continue
                val cp = item.character.codePointAt(0)
                if (charToGid.containsKey(item.character)) continue
                val mask = loadMask(item.pngFile) ?: continue
                val (loops, advW) = buildGlyphLoopsAndWidth(
                    mask = mask,
                    ch = item.character,
                    baseGap = baseGap,
                    fontScale = fontScale,
                    signTight = signTight,
                    metaLsb = item.lsb,
                    metaRsb = item.rsb,
                )
                val bounds = computeBounds(loops)
                val gid = glyphs.size
                charToGid[item.character] = gid
                glyphs += CompiledGlyph(
                    name = "uni%04X".format(cp),
                    codePoint = cp,
                    loops = loops,
                    advanceWidth = advW,
                    lsb = bounds?.get(0) ?: 0,
                    bounds = bounds,
                )
                builtCount++
                if (cp in 0x0D15..0x0D39) {
                    baseConsonants += gid
                }
            }

            fun ensureSingleChar(ch: String): Int {
                charToGid[ch]?.let { return it }
                val cp = ch.codePointAt(0)
                val gid = glyphs.size
                charToGid[ch] = gid
                if (ch == VIRAMA) {
                    val vLoops = makeFallbackViramaLoops(fontScale)
                    val vb = computeBounds(vLoops)
                    glyphs += CompiledGlyph(
                        name = "uni0D4D",
                        codePoint = cp,
                        loops = vLoops,
                        advanceWidth = (40f * fontScale).roundToInt(),
                        lsb = vb?.get(0) ?: 0,
                        bounds = vb,
                    )
                } else {
                    glyphs += CompiledGlyph(
                        name = "uni%04X".format(cp),
                        codePoint = cp,
                        loops = emptyList(),
                        advanceWidth = (400f * fontScale).roundToInt(),
                        lsb = 0,
                        bounds = null,
                    )
                }
                return gid
            }

            for (item in conjuncts) {
                var idx = 0
                while (idx < item.character.length) {
                    val cp = item.character.codePointAt(idx)
                    ensureSingleChar(String(Character.toChars(cp)))
                    idx += Character.charCount(cp)
                }
            }

            charToGid["ഔ"]?.let { auGid ->
                val oGid = ensureSingleChar("ഒ")
                val auSignGid = ensureSingleChar("ൗ")
                akhnRules += LigRule(listOf(oGid, auSignGid), auGid)
            }

            var builtConjuncts = 0
            for (item in conjuncts) {
                if (!item.pngFile.exists()) continue
                val mask = loadMask(item.pngFile) ?: continue
                val (loops, advW) = buildGlyphLoopsAndWidth(
                    mask = mask,
                    ch = item.character,
                    baseGap = baseGap,
                    fontScale = fontScale,
                    signTight = signTight,
                    metaLsb = item.lsb,
                    metaRsb = item.rsb,
                )
                val bounds = computeBounds(loops)
                val gid = glyphs.size
                val cps = toCodePoints(item.character)
                val ligName = "lig_" + cps.joinToString("_") { "%04X".format(it) }
                glyphs += CompiledGlyph(
                    name = ligName,
                    codePoint = null,
                    loops = loops,
                    advanceWidth = advW,
                    lsb = bounds?.get(0) ?: 0,
                    bounds = bounds,
                )
                builtCount++
                builtConjuncts++

                val seqGids = cps.map { ensureSingleChar(String(Character.toChars(it))) }
                when (item.character) {
                    "്ല" -> blwfRules += LigRule(seqGids, gid)
                    "്യ", "്വ" -> pstfRules += LigRule(seqGids, gid)
                    "്ര" -> prefRules += LigRule(seqGids, gid)
                    else -> {
                        akhnRules += LigRule(seqGids, gid)
                        baseConsonants += gid
                        if (item.character == "ന്റ" && charToGid.containsKey("ൻ")) {
                            val chilluN = charToGid.getValue("ൻ")
                            val viramaGid = ensureSingleChar(VIRAMA)
                            val raGid = ensureSingleChar("റ")
                            akhnRules += LigRule(listOf(chilluN, viramaGid, raGid), gid)
                        }
                    }
                }
            }

            if (builtCount == 0) {
                return@withContext CompileResult(ok = false, error = "No drawn glyphs to compile.")
            }

            if (baseConsonants.isNotEmpty()) {
                val viramaGid = ensureSingleChar(VIRAMA)
                val viramaGlyph = glyphs[viramaGid]
                for (baseGid in baseConsonants) {
                    val baseGlyph = glyphs[baseGid]
                    val (hLoops, hAdv) = buildCombinedHalfLoops(
                        baseLoops = baseGlyph.loops,
                        baseAdv = baseGlyph.advanceWidth,
                        viramaLoops = viramaGlyph.loops,
                        baseGap = baseGap,
                        signTight = signTight,
                    )
                    val hBounds = computeBounds(hLoops)
                    val hGid = glyphs.size
                    glyphs += CompiledGlyph(
                        name = "${baseGlyph.name}_virama",
                        codePoint = null,
                        loops = hLoops,
                        advanceWidth = hAdv,
                        lsb = hBounds?.get(0) ?: 0,
                        bounds = hBounds,
                    )
                    halfRules += LigRule(listOf(baseGid, viramaGid), hGid)
                }
            }

            val fontBytes = assembleSfnt(
                familyName = cleanName,
                fontScale = fontScale,
                glyphs = glyphs,
                akhnRules = akhnRules,
                blwfRules = blwfRules,
                halfRules = halfRules,
                pstfRules = pstfRules,
                prefRules = prefRules,
            )
            outputTtfFile.parentFile?.mkdirs()
            outputTtfFile.writeBytes(fontBytes)

            CompileResult(
                ok = true,
                glyphCount = builtCount,
                conjunctCount = builtConjuncts,
                ttfFile = outputTtfFile,
            )
        } catch (t: Throwable) {
            CompileResult(ok = false, error = t.message ?: "TTF compilation error.")
        }
    }

    private fun toCodePoints(str: String): List<Int> {
        val out = mutableListOf<Int>()
        var i = 0
        while (i < str.length) {
            val cp = str.codePointAt(i)
            out += cp
            i += Character.charCount(cp)
        }
        return out
    }

    private fun loadMask(pngFile: File): BooleanArray? {
        val decoded = BitmapFactory.decodeFile(pngFile.absolutePath) ?: return null
        val scaled = if (decoded.width == GRID_SIZE && decoded.height == GRID_SIZE) {
            decoded
        } else {
            Bitmap.createScaledBitmap(decoded, GRID_SIZE, GRID_SIZE, true).also {
                decoded.recycle()
            }
        }
        val pixels = IntArray(GRID_SIZE * GRID_SIZE)
        scaled.getPixels(pixels, 0, GRID_SIZE, 0, 0, GRID_SIZE, GRID_SIZE)
        scaled.recycle()

        var hasInk = false
        val mask = BooleanArray(pixels.size)
        for (i in pixels.indices) {
            if (((pixels[i] ushr 24) and 0xFF) > 90) {
                mask[i] = true
                hasInk = true
            }
        }
        return if (hasInk) mask else null
    }

    private data class Edge(val x1: Int, val y1: Int, val x2: Int, val y2: Int, var used: Boolean = false)

    private fun extractContours(mask: BooleanArray): List<List<FloatPt>> {
        val s = GRID_SIZE
        val stride = s + 2
        val grid = BooleanArray(stride * stride)
        for (y in 0 until s) {
            val srcOff = y * s
            val dstOff = (y + 1) * stride + 1
            for (x in 0 until s) {
                if (mask[srcOff + x]) grid[dstOff + x] = true
            }
        }

        val edgeMap = HashMap<Long, MutableList<Edge>>()
        fun key(x: Int, y: Int): Long = (x.toLong() shl 16) or (y.toLong() and 0xFFFFL)
        fun addEdge(x1: Int, y1: Int, x2: Int, y2: Int) {
            edgeMap.getOrPut(key(x1, y1)) { mutableListOf() }.add(Edge(x1, y1, x2, y2))
        }

        for (y in 1..s) {
            val row = y * stride
            for (x in 1..s) {
                if (!grid[row + x]) continue
                if (!grid[row - stride + x]) addEdge(x, y, x + 1, y)
                if (!grid[row + x + 1]) addEdge(x + 1, y, x + 1, y + 1)
                if (!grid[row + stride + x]) addEdge(x + 1, y + 1, x, y + 1)
                if (!grid[row + x - 1]) addEdge(x, y + 1, x, y)
            }
        }

        val loops = mutableListOf<List<FloatPt>>()
        for (edges in edgeMap.values) {
            for (startEdge in edges) {
                if (startEdge.used) continue
                val pts = mutableListOf<FloatPt>()
                var cur: Edge? = startEdge
                while (cur != null && !cur.used) {
                    cur.used = true
                    pts += FloatPt(cur.x1.toFloat(), cur.y1.toFloat())
                    val dx = cur.x2 - cur.x1
                    val dy = cur.y2 - cur.y1
                    val nextList = edgeMap[key(cur.x2, cur.y2)]?.filter { !it.used }.orEmpty()
                    if (nextList.isEmpty()) break
                    cur = if (nextList.size == 1) {
                        nextList[0]
                    } else {
                        nextList.firstOrNull { (it.x2 - it.x1) == -dy && (it.y2 - it.y1) == dx } ?: nextList[0]
                    }
                }
                if (pts.size >= 4 && loopArea(pts) >= 4f) {
                    loops += pts
                }
            }
        }

        return loops.mapNotNull { pts ->
            val clean = mutableListOf<FloatPt>()
            val n = pts.size
            for (i in 0 until n) {
                val p0 = pts[(i - 1 + n) % n]
                val p1 = pts[i]
                val p2 = pts[(i + 1) % n]
                if ((p1.x - p0.x) * (p2.y - p1.y) != (p1.y - p0.y) * (p2.x - p1.x)) {
                    clean += p1
                }
            }
            val cand = if (clean.size >= 3) clean else pts
            val rdp = rdpClosed(cand, 0.9f)
            if (rdp.size >= 3) rdp else null
        }
    }

    private fun loopArea(pts: List<FloatPt>): Float {
        var sum = 0f
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) * 0.5f
    }

    private fun rdpClosed(pts: List<FloatPt>, eps: Float): List<FloatPt> {
        if (pts.size < 4) return pts
        val h = pts.size / 2
        val left = rdpOpen(pts.subList(0, h + 1), eps).dropLast(1)
        val right = rdpOpen(pts.subList(h, pts.size) + pts[0], eps).dropLast(1)
        return left + right
    }

    private fun rdpOpen(pts: List<FloatPt>, eps: Float): List<FloatPt> {
        if (pts.size <= 2) return pts
        var maxD = 0f
        var idx = 0
        val a = pts.first()
        val b = pts.last()
        val dx = b.x - a.x
        val dy = b.y - a.y
        val l2 = dx * dx + dy * dy
        for (i in 1 until pts.size - 1) {
            val p = pts[i]
            val d = if (l2 == 0f) {
                hypot(p.x - a.x, p.y - a.y)
            } else {
                abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x) / sqrt(l2)
            }
            if (d > maxD) {
                maxD = d
                idx = i
            }
        }
        return if (maxD > eps) {
            rdpOpen(pts.subList(0, idx + 1), eps).dropLast(1) + rdpOpen(pts.subList(idx, pts.size), eps)
        } else {
            listOf(a, b)
        }
    }

    private fun buildGlyphLoopsAndWidth(
        mask: BooleanArray,
        ch: String,
        baseGap: Int,
        fontScale: Float,
        signTight: Int,
        metaLsb: Int,
        metaRsb: Int,
    ): Pair<List<List<IntPt>>, Int> {
        val rawLoops = extractContours(mask)
        val scale = (1000f / GRID_SIZE) * 1.35f * fontScale
        val baselineGridY = GRID_SIZE * 0.78f + 1f

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        val fontLoops = rawLoops.map { loop ->
            val fl = loop.map { p ->
                val fx = (p.x - 1f) * scale
                val fy = (baselineGridY - p.y) * scale
                if (fx < minX) minX = fx
                if (fx > maxX) maxX = fx
                FloatPt(fx, fy)
            }
            fl.asReversed()
        }

        if (fontLoops.isEmpty() || !minX.isFinite()) {
            return emptyList<List<IntPt>>() to (400f * fontScale).roundToInt()
        }

        var lsb = baseGap + metaLsb
        var rsb = baseGap + metaRsb

        when {
            ch in RIGHT_SIGNS -> {
                lsb = (baseGap - signTight) + metaLsb
                rsb = max(-4, baseGap - (signTight * 0.25f).roundToInt()) + metaRsb
            }
            ch in TUCK_RIGHT_SIGNS -> {
                lsb = (baseGap - signTight - 12) + metaLsb
                rsb = max(-4, baseGap - (signTight * 0.35f).roundToInt()) + metaRsb
            }
            ch in LEFT_SIGNS -> {
                lsb = max(0, baseGap - (signTight * 0.2f).roundToInt()) + metaLsb
                rsb = (baseGap - signTight) + metaRsb
            }
            ch == VIRAMA -> {
                val w = maxX - minX
                lsb = -(w * 0.75f + signTight * 0.5f).roundToInt() + metaLsb
                rsb = (baseGap * 0.4f).roundToInt() + metaRsb
            }
        }

        val shiftX = lsb - minX
        val advWidth = if (ch == VIRAMA) {
            max(0, ((maxX - minX) + lsb + rsb).roundToInt())
        } else {
            max(30, ((maxX - minX) + lsb + rsb).roundToInt())
        }

        val shifted = fontLoops.map { fl ->
            fl.map { p -> IntPt((p.x + shiftX).roundToInt(), p.y.roundToInt()) }
        }
        return shifted to advWidth
    }

    private fun makeFallbackViramaLoops(fontScale: Float): List<List<IntPt>> {
        val s = fontScale
        return listOf(
            listOf(
                IntPt((20 * s).roundToInt(), (670 * s).roundToInt()),
                IntPt((45 * s).roundToInt(), (595 * s).roundToInt()),
                IntPt((105 * s).roundToInt(), (595 * s).roundToInt()),
                IntPt((130 * s).roundToInt(), (670 * s).roundToInt()),
                IntPt((108 * s).roundToInt(), (670 * s).roundToInt()),
                IntPt((92 * s).roundToInt(), (620 * s).roundToInt()),
                IntPt((58 * s).roundToInt(), (620 * s).roundToInt()),
                IntPt((42 * s).roundToInt(), (670 * s).roundToInt()),
            ),
        )
    }

    private fun computeBounds(loops: List<List<IntPt>>): IntArray? {
        if (loops.isEmpty()) return null
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE
        for (loop in loops) {
            for (p in loop) {
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
        }
        return if (minX <= maxX) intArrayOf(minX, minY, maxX, maxY) else null
    }

    private fun buildCombinedHalfLoops(
        baseLoops: List<List<IntPt>>,
        baseAdv: Int,
        viramaLoops: List<List<IntPt>>,
        baseGap: Int,
        signTight: Int,
    ): Pair<List<List<IntPt>>, Int> {
        val bb = computeBounds(baseLoops) ?: return baseLoops to baseAdv
        val vb = computeBounds(viramaLoops) ?: return baseLoops to baseAdv

        val vw = vb[2] - vb[0]
        val vh = vb[3] - vb[1]
        val targetVX = bb[2] - vw * (0.45f + min(0.35f, signTight / 120f))
        val dx = (targetVX - vb[0]).roundToInt()
        val minSafeY = bb[3] - vh * 0.12f
        val dy = if (vb[1] < minSafeY) (minSafeY - vb[1]).roundToInt() else 0

        val combined = baseLoops.toMutableList()
        for (loop in viramaLoops) {
            combined += loop.map { IntPt(it.x + dx, it.y + dy) }
        }
        val adv = max(
            baseAdv,
            (targetVX + vw + max(2, baseGap - (signTight * 0.25f).roundToInt())).roundToInt(),
        )
        return combined to adv
    }

    // ==================== Binary SFNT Assembler ====================

    private fun assembleSfnt(
        familyName: String,
        fontScale: Float,
        glyphs: List<CompiledGlyph>,
        akhnRules: List<LigRule>,
        blwfRules: List<LigRule>,
        halfRules: List<LigRule>,
        pstfRules: List<LigRule>,
        prefRules: List<LigRule> = emptyList(),
    ): ByteArray {
        val ascender = (850f * max(1f, fontScale)).roundToInt()
        val descender = (-220f * max(1f, fontScale)).roundToInt()

        var gMinX = 0
        var gMinY = 0
        var gMaxX = 0
        var gMaxY = 0
        var hasGlobalBounds = false
        var maxPoints = 0
        var maxContours = 0

        val glyfOut = ByteArrayOutputStream()
        val locaOffsets = IntArray(glyphs.size + 1)

        for (i in glyphs.indices) {
            locaOffsets[i] = glyfOut.size()
            val g = glyphs[i]
            if (g.loops.isEmpty() || g.bounds == null) continue

            val b = g.bounds
            if (!hasGlobalBounds) {
                gMinX = b[0]; gMinY = b[1]; gMaxX = b[2]; gMaxY = b[3]
                hasGlobalBounds = true
            } else {
                gMinX = min(gMinX, b[0]); gMinY = min(gMinY, b[1])
                gMaxX = max(gMaxX, b[2]); gMaxY = max(gMaxY, b[3])
            }

            // Convert each polygon loop into TrueType quadratic midpoint spline (alternating onCurve mid, offCurve vertex)
            val contourPoints = mutableListOf<Pair<IntPt, Boolean>>()
            val endPts = IntArray(g.loops.size)
            for (cIdx in g.loops.indices) {
                val loop = g.loops[cIdx]
                val n = loop.size
                for (k in 0 until n) {
                    val prev = loop[(k - 1 + n) % n]
                    val cur = loop[k]
                    val mid = IntPt(((prev.x + cur.x) * 0.5f).roundToInt(), ((prev.y + cur.y) * 0.5f).roundToInt())
                    contourPoints += mid to true
                    contourPoints += cur to false
                }
                endPts[cIdx] = contourPoints.size - 1
            }

            maxContours = max(maxContours, g.loops.size)
            maxPoints = max(maxPoints, contourPoints.size)

            val gDos = DataOutputStream(glyfOut)
            gDos.writeShort(g.loops.size)
            gDos.writeShort(b[0])
            gDos.writeShort(b[1])
            gDos.writeShort(b[2])
            gDos.writeShort(b[3])
            for (ep in endPts) gDos.writeShort(ep)
            gDos.writeShort(0) // instructionLength = 0
            for ((_, onCurve) in contourPoints) {
                gDos.writeByte(if (onCurve) 1 else 0)
            }
            var prevX = 0
            for ((pt, _) in contourPoints) {
                gDos.writeShort(pt.x - prevX)
                prevX = pt.x
            }
            var prevY = 0
            for ((pt, _) in contourPoints) {
                gDos.writeShort(pt.y - prevY)
                prevY = pt.y
            }
            while (glyfOut.size() % 4 != 0) glyfOut.write(0)
        }
        locaOffsets[glyphs.size] = glyfOut.size()

        val glyfBytes = glyfOut.toByteArray()
        val locaBytes = ByteBuffer.allocate(locaOffsets.size * 4).order(ByteOrder.BIG_ENDIAN).apply {
            for (off in locaOffsets) putInt(off)
        }.array()

        val hmtxBytes = ByteBuffer.allocate(glyphs.size * 4).order(ByteOrder.BIG_ENDIAN).apply {
            for (g in glyphs) {
                putShort(g.advanceWidth.coerceIn(0, 65535).toShort())
                putShort(g.lsb.coerceIn(-32768, 32767).toShort())
            }
        }.array()

        val advMax = glyphs.maxOfOrNull { it.advanceWidth } ?: 600
        val minLsb = glyphs.filter { it.bounds != null }.minOfOrNull { it.lsb } ?: 0
        val minRsb = glyphs.filter { it.bounds != null }.minOfOrNull { g ->
            val b = g.bounds!!
            g.advanceWidth - g.lsb - (b[2] - b[0])
        } ?: 0
        val xMaxExtent = glyphs.filter { it.bounds != null }.maxOfOrNull { g ->
            val b = g.bounds!!
            g.lsb + (b[2] - b[0])
        } ?: 0

        val hheaBytes = buildHhea(ascender, descender, advMax, minLsb, minRsb, xMaxExtent, glyphs.size)
        val maxpBytes = buildMaxp(glyphs.size, maxPoints, maxContours)
        val headBytes = buildHead(gMinX, gMinY, gMaxX, gMaxY)
        val cmapBytes = buildCmap(glyphs)
        val os2Bytes = buildOs2(glyphs, ascender, descender)
        val nameBytes = buildNameTable(familyName)
        val postBytes = buildPostTable()
        val gsubBytes = buildGsubTable(akhnRules, blwfRules, halfRules, pstfRules, prefRules)

        val tableMap = linkedMapOf<String, ByteArray>(
            "OS/2" to os2Bytes,
            "cmap" to cmapBytes,
            "glyf" to glyfBytes,
            "head" to headBytes,
            "hhea" to hheaBytes,
            "hmtx" to hmtxBytes,
            "loca" to locaBytes,
            "maxp" to maxpBytes,
            "name" to nameBytes,
            "post" to postBytes,
        )
        if (gsubBytes != null) {
            tableMap["GSUB"] = gsubBytes
        }

        val sortedTags = tableMap.keys.sorted()
        val numTables = sortedTags.size
        val highestPow2 = Integer.highestOneBit(numTables)
        val searchRange = highestPow2 * 16
        val entrySelector = Integer.numberOfTrailingZeros(highestPow2)
        val rangeShift = numTables * 16 - searchRange

        val headerSize = 12 + numTables * 16
        val outBuf = ByteArrayOutputStream()
        val dos = DataOutputStream(outBuf)
        dos.writeInt(0x00010000)
        dos.writeShort(numTables)
        dos.writeShort(searchRange)
        dos.writeShort(entrySelector)
        dos.writeShort(rangeShift)

        var curOffset = headerSize
        val headOffsetInFile: Int
        var headFileOff = -1
        for (tag in sortedTags) {
            val data = tableMap.getValue(tag)
            val paddedLen = (data.size + 3) and -4
            val checksum = calcTableChecksum(data)
            dos.write(tag.toByteArray(Charsets.US_ASCII))
            dos.writeInt(checksum)
            dos.writeInt(curOffset)
            dos.writeInt(data.size)
            if (tag == "head") headFileOff = curOffset
            curOffset += paddedLen
        }
        headOffsetInFile = headFileOff

        for (tag in sortedTags) {
            val data = tableMap.getValue(tag)
            outBuf.write(data)
            var rem = (4 - (data.size % 4)) % 4
            while (rem-- > 0) outBuf.write(0)
        }

        val finalBytes = outBuf.toByteArray()
        if (headOffsetInFile >= 0) {
            val totalSum = calcTableChecksum(finalBytes)
            val checkSumAdj = (0xB1B0AFBAL - (totalSum.toLong() and 0xFFFFFFFFL)).toInt()
            ByteBuffer.wrap(finalBytes).order(ByteOrder.BIG_ENDIAN).putInt(headOffsetInFile + 8, checkSumAdj)
        }
        return finalBytes
    }

    private fun calcTableChecksum(data: ByteArray): Int {
        var sum = 0L
        var i = 0
        while (i < data.size) {
            val b0 = (data[i].toInt() and 0xFF).toLong() shl 24
            val b1 = if (i + 1 < data.size) ((data[i + 1].toInt() and 0xFF).toLong() shl 16) else 0L
            val b2 = if (i + 2 < data.size) ((data[i + 2].toInt() and 0xFF).toLong() shl 8) else 0L
            val b3 = if (i + 3 < data.size) (data[i + 3].toInt() and 0xFF).toLong() else 0L
            sum = (sum + (b0 or b1 or b2 or b3)) and 0xFFFFFFFFL
            i += 4
        }
        return sum.toInt()
    }

    private fun buildHead(xMin: Int, yMin: Int, xMax: Int, yMax: Int): ByteArray {
        return ByteBuffer.allocate(54).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(1); putShort(0) // version 1.0
            putInt(0x00010000) // fontRevision
            putInt(0) // checkSumAdjustment placeholder
            putInt(0x5F0F3CF5) // magicNumber
            putShort(0x000B) // flags
            putShort(1000) // unitsPerEm
            putLong(0L); putLong(0L) // created / modified
            putShort(xMin.toShort()); putShort(yMin.toShort())
            putShort(xMax.toShort()); putShort(yMax.toShort())
            putShort(0) // macStyle
            putShort(8) // lowestRecPPEM
            putShort(2) // fontDirectionHint
            putShort(1) // indexToLocFormat = long
            putShort(0) // glyphDataFormat
        }.array()
    }

    private fun buildHhea(
        ascender: Int,
        descender: Int,
        advMax: Int,
        minLsb: Int,
        minRsb: Int,
        xMaxExtent: Int,
        numGlyphs: Int,
    ): ByteArray {
        return ByteBuffer.allocate(36).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(1); putShort(0)
            putShort(ascender.toShort())
            putShort(descender.toShort())
            putShort(0) // lineGap
            putShort(advMax.coerceIn(0, 65535).toShort())
            putShort(minLsb.coerceIn(-32768, 32767).toShort())
            putShort(minRsb.coerceIn(-32768, 32767).toShort())
            putShort(xMaxExtent.coerceIn(-32768, 32767).toShort())
            putShort(1); putShort(0); putShort(0) // caret
            putLong(0L) // 4 reserved shorts
            putShort(0) // metricDataFormat
            putShort(numGlyphs.toShort())
        }.array()
    }

    private fun buildMaxp(numGlyphs: Int, maxPoints: Int, maxContours: Int): ByteArray {
        return ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0x00010000)
            putShort(numGlyphs.toShort())
            putShort(maxPoints.toShort())
            putShort(maxContours.toShort())
            putShort(0); putShort(0) // composite
            putShort(1) // maxZones
            putShort(0); putShort(0); putShort(0); putShort(0)
            putShort(0); putShort(0); putShort(0); putShort(0)
        }.array()
    }

    private fun buildOs2(glyphs: List<CompiledGlyph>, ascender: Int, descender: Int): ByteArray {
        val cps = glyphs.mapNotNull { it.codePoint }
        val firstChar = (cps.minOrNull() ?: 32).coerceIn(0, 0xFFFF)
        val lastChar = (cps.maxOrNull() ?: 32).coerceIn(0, 0xFFFF)
        val avgWidth = glyphs.filter { it.advanceWidth > 0 }.map { it.advanceWidth }.average()
            .let { if (it.isNaN()) 500 else it.roundToInt() }

        return ByteBuffer.allocate(96).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(4) // version 4
            putShort(avgWidth.toShort())
            putShort(400) // weight
            putShort(5) // width
            putShort(0) // fsType (installable)
            putShort(650); putShort(600); putShort(0); putShort(477) // subscript
            putShort(650); putShort(600); putShort(0); putShort(143) // superscript
            putShort(50); putShort(258) // strikeout
            putShort(0) // sFamilyClass
            put(ByteArray(10)) // panose
            putInt(1) // ulUnicodeRange1: Basic Latin
            putInt(0) // ulUnicodeRange2
            putInt(1 shl 9) // ulUnicodeRange3: Malayalam (bit 73 = bit 9 of word 3)
            putInt(0) // ulUnicodeRange4
            put("LIPI".toByteArray(Charsets.US_ASCII))
            putShort(0x0040) // fsSelection: Regular
            putShort(firstChar.toShort())
            putShort(lastChar.toShort())
            putShort(ascender.toShort())
            putShort(descender.toShort())
            putShort(0) // sTypoLineGap
            putShort(max(850, ascender).toShort())
            putShort(abs(min(-220, descender)).toShort())
            putInt(1) // ulCodePageRange1
            putInt(0) // ulCodePageRange2
            putShort(500) // sxHeight
            putShort(700) // sCapHeight
            putShort(0) // usDefaultChar
            putShort(32) // usBreakChar
            putShort(6) // usMaxContext
        }.array()
    }

    private fun buildPostTable(): ByteArray {
        return ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0x00030000) // version 3.0
            putInt(0) // italicAngle
            putShort(-100) // underlinePosition
            putShort(50) // underlineThickness
            putInt(0) // isFixedPitch
            putInt(0); putInt(0); putInt(0); putInt(0)
        }.array()
    }

    private fun buildNameTable(familyName: String): ByteArray {
        val psName = familyName.replace(Regex("[^A-Za-z0-9\\-]"), "").ifEmpty { "LipiCustomFont" }
        val entries = listOf(
            1 to familyName,
            2 to "Regular",
            3 to "LipiStudio:$psName",
            4 to "$familyName Regular",
            5 to "Version 1.0",
            6 to "$psName-Regular",
        )
        val records = mutableListOf<Triple<Int, Int, ByteArray>>()
        // Platform 1 (Mac Roman) + Platform 3 (Windows Unicode BMP)
        for ((nameId, text) in entries) {
            records += Triple(1, nameId, text.toByteArray(Charsets.ISO_8859_1))
        }
        for ((nameId, text) in entries) {
            records += Triple(3, nameId, text.toByteArray(Charsets.UTF_16BE))
        }

        val strOut = ByteArrayOutputStream()
        val header = ByteBuffer.allocate(6 + records.size * 12).order(ByteOrder.BIG_ENDIAN)
        header.putShort(0) // format 0
        header.putShort(records.size.toShort())
        header.putShort((6 + records.size * 12).toShort())
        for ((platformId, nameId, bytes) in records) {
            val offset = strOut.size()
            strOut.write(bytes)
            header.putShort(platformId.toShort())
            header.putShort(if (platformId == 3) 1 else 0)
            header.putShort(if (platformId == 3) 0x0409 else 0)
            header.putShort(nameId.toShort())
            header.putShort(bytes.size.toShort())
            header.putShort(offset.toShort())
        }
        return header.array() + strOut.toByteArray()
    }

    private fun buildCmap(glyphs: List<CompiledGlyph>): ByteArray {
        val pairs = glyphs.mapIndexedNotNull { gid, g ->
            g.codePoint?.let { it to gid }
        }.sortedBy { it.first }

        // Build Format 4 for BMP
        val bmp = pairs.filter { it.first <= 0xFFFF }
        val segStarts = mutableListOf<Int>()
        val segEnds = mutableListOf<Int>()
        val segDeltas = mutableListOf<Int>()

        var i = 0
        while (i < bmp.size) {
            val startCp = bmp[i].first
            val startGid = bmp[i].second
            var endCp = startCp
            var j = i + 1
            while (j < bmp.size && bmp[j].first == endCp + 1 && bmp[j].second == startGid + (bmp[j].first - startCp)) {
                endCp = bmp[j].first
                j++
            }
            segStarts += startCp
            segEnds += endCp
            segDeltas += (startGid - startCp) and 0xFFFF
            i = j
        }
        segStarts += 0xFFFF
        segEnds += 0xFFFF
        segDeltas += 1

        val segCount = segStarts.size
        val f4Len = 16 + segCount * 8
        val highestPow2 = Integer.highestOneBit(segCount)
        val searchRange = highestPow2 * 2
        val entrySelector = Integer.numberOfTrailingZeros(highestPow2)
        val rangeShift = segCount * 2 - searchRange

        val f4 = ByteBuffer.allocate(f4Len).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(4); putShort(f4Len.toShort()); putShort(0)
            putShort((segCount * 2).toShort())
            putShort(searchRange.toShort())
            putShort(entrySelector.toShort())
            putShort(rangeShift.toShort())
            for (v in segEnds) putShort(v.toShort())
            putShort(0) // reservedPad
            for (v in segStarts) putShort(v.toShort())
            for (v in segDeltas) putShort(v.toShort())
            for (k in 0 until segCount) putShort(0) // idRangeOffset
        }.array()

        // Build Format 12 for all Unicode
        val f12Groups = mutableListOf<Triple<Int, Int, Int>>()
        var p = 0
        while (p < pairs.size) {
            val startCp = pairs[p].first
            val startGid = pairs[p].second
            var endCp = startCp
            var q = p + 1
            while (q < pairs.size && pairs[q].first == endCp + 1 && pairs[q].second == startGid + (pairs[q].first - startCp)) {
                endCp = pairs[q].first
                q++
            }
            f12Groups += Triple(startCp, endCp, startGid)
            p = q
        }
        val f12Len = 16 + f12Groups.size * 12
        val f12 = ByteBuffer.allocate(f12Len).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(12); putShort(0)
            putInt(f12Len); putInt(0)
            putInt(f12Groups.size)
            for ((s, e, g) in f12Groups) {
                putInt(s); putInt(e); putInt(g)
            }
        }.array()

        // 3 subtable records: (0,3)->f4, (3,1)->f4, (3,10)->f12
        val headerSize = 4 + 3 * 8
        val f4Off = headerSize
        val f12Off = f4Off + f4.size
        val header = ByteBuffer.allocate(headerSize).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(0) // version
            putShort(3) // numTables
            putShort(0); putShort(3); putInt(f4Off)
            putShort(3); putShort(1); putInt(f4Off)
            putShort(3); putShort(10); putInt(f12Off)
        }.array()

        return header + f4 + f12
    }

    internal fun buildGsubTableForSlotMap(
        singleCpToGid: Map<Int, Int>,
        multiCharSlots: List<Pair<String, Int>>,
    ): ByteArray? {
        val akhnRules = mutableListOf<LigRule>()
        val blwfRules = mutableListOf<LigRule>()
        val pstfRules = mutableListOf<LigRule>()
        val prefRules = mutableListOf<LigRule>()

        val oGid = singleCpToGid[0x0D12]
        val auSignGid = singleCpToGid[0x0D57]
        val auGid = singleCpToGid[0x0D14]
        if (oGid != null && auSignGid != null && auGid != null) {
            akhnRules += LigRule(listOf(oGid, auSignGid), auGid)
        }

        val chilluNGid = singleCpToGid[0x0D7B]
        val viramaGid = singleCpToGid[0x0D4D]
        val raGid = singleCpToGid[0x0D31]
        val raConsGid = singleCpToGid[0x0D30]
        val zwjGid = singleCpToGid[0x200D]

        if (zwjGid != null && viramaGid != null) {
            for ((cons, chillu) in LegacyMalayalamMaps.chilluZwjPairs) {
                val consGid = singleCpToGid[cons.codePointAt(0)]
                val chilluGid = singleCpToGid[chillu.codePointAt(0)]
                if (consGid != null && chilluGid != null) {
                    akhnRules += LigRule(listOf(consGid, viramaGid, zwjGid), chilluGid)
                }
            }
        }

        for ((str, targetGid) in multiCharSlots) {
            if (targetGid <= 0) continue
            val cps = toCodePoints(str)
            if (cps.size < 2) continue
            val seqGids = ArrayList<Int>(cps.size)
            var missing = false
            for (cp in cps) {
                val gid = singleCpToGid[cp]
                if (gid == null || gid <= 0) {
                    missing = true
                    break
                }
                seqGids += gid
            }
            if (missing) continue

            when {
                str == "്ര" -> {
                    prefRules += LigRule(seqGids, targetGid)
                    if (raConsGid != null && viramaGid != null) {
                        prefRules += LigRule(listOf(raConsGid, viramaGid), targetGid)
                    }
                }
                str == "്യ" || str == "്വ" -> {
                    pstfRules += LigRule(seqGids, targetGid)
                }
                cps.size == 2 && cps[0] == 0x0D4D && cps[1] !in intArrayOf(0x0D2F, 0x0D30, 0x0D35) -> {
                    blwfRules += LigRule(seqGids, targetGid)
                }
                else -> {
                    akhnRules += LigRule(seqGids, targetGid)
                    if (str == "ന്റ" && chilluNGid != null && viramaGid != null && raGid != null) {
                        akhnRules += LigRule(listOf(chilluNGid, viramaGid, raGid), targetGid)
                    }
                }
            }
        }
        return buildGsubTable(
            akhnRules = akhnRules,
            blwfRules = blwfRules,
            halfRules = emptyList(),
            pstfRules = pstfRules,
            prefRules = prefRules,
        )
    }

    private fun buildGsubTable(
        akhnRules: List<LigRule>,
        blwfRules: List<LigRule>,
        halfRules: List<LigRule>,
        pstfRules: List<LigRule>,
        prefRules: List<LigRule> = emptyList(),
    ): ByteArray? {
        val lookups = mutableListOf<ByteArray>()
        val featureEntries = mutableListOf<Pair<String, Int>>()

        fun addFeatureLookup(tag: String, rules: List<LigRule>, reuseLookupIndex: Int? = null): Int? {
            if (rules.isEmpty() && reuseLookupIndex == null) return null
            val lIdx = reuseLookupIndex ?: run {
                val bytes = buildLigatureLookupBytes(rules) ?: return null
                val idx = lookups.size
                lookups += bytes
                idx
            }
            featureEntries += tag to lIdx
            return lIdx
        }

        val akhnIdx = addFeatureLookup("akhn", akhnRules)
        if (akhnIdx != null) addFeatureLookup("liga", akhnRules, reuseLookupIndex = akhnIdx)
        addFeatureLookup("blwf", blwfRules)
        addFeatureLookup("half", halfRules)
        addFeatureLookup("pref", prefRules)
        addFeatureLookup("pstf", pstfRules)

        if (lookups.isEmpty() || featureEntries.isEmpty()) return null

        val sortedFeatures = featureEntries.sortedBy { it.first }
        val featureIndices = sortedFeatures.indices.toList()

        val scriptListBytes = buildScriptListBytes(listOf("DFLT", "mlm2", "mlym"), featureIndices)
        val featureListBytes = buildFeatureListBytes(sortedFeatures)
        val lookupListBytes = buildLookupListBytes(lookups)

        val scriptOff = 10
        val featureOff = scriptOff + scriptListBytes.size
        val lookupOff = featureOff + featureListBytes.size

        val header = ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(1); putShort(0) // GSUB 1.0
            putShort(scriptOff.toShort())
            putShort(featureOff.toShort())
            putShort(lookupOff.toShort())
        }.array()

        return header + scriptListBytes + featureListBytes + lookupListBytes
    }

    private fun buildScriptListBytes(scriptTags: List<String>, featureIndices: List<Int>): ByteArray {
        val sortedTags = scriptTags.sorted()
        val langSysBytes = ByteBuffer.allocate(6 + featureIndices.size * 2).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(0) // lookupOrder
            putShort(0xFFFF.toShort()) // reqFeatureIndex
            putShort(featureIndices.size.toShort())
            for (fi in featureIndices) putShort(fi.toShort())
        }.array()

        val scriptTableBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(4) // defaultLangSysOffset right after Script header
            putShort(0) // langSysCount
        }.array() + langSysBytes

        val recLen = 2 + sortedTags.size * 6
        val out = ByteArrayOutputStream()
        val head = ByteBuffer.allocate(recLen).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(sortedTags.size.toShort())
            var off = recLen
            for (tag in sortedTags) {
                put(tag.toByteArray(Charsets.US_ASCII))
                putShort(off.toShort())
                off += scriptTableBytes.size
            }
        }.array()
        out.write(head)
        repeat(sortedTags.size) { out.write(scriptTableBytes) }
        return out.toByteArray()
    }

    private fun buildFeatureListBytes(features: List<Pair<String, Int>>): ByteArray {
        val recLen = 2 + features.size * 6
        val out = ByteArrayOutputStream()
        val head = ByteBuffer.allocate(recLen).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(features.size.toShort())
            var off = recLen
            for ((tag, lIdx) in features) {
                put(tag.toByteArray(Charsets.US_ASCII))
                putShort(off.toShort())
                val bb = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN).apply {
                    putShort(0) // featureParams
                    putShort(1) // lookupCount
                    putShort(lIdx.toShort())
                }.array()
                out.write(bb)
                off += bb.size
            }
        }.array()
        return head + out.toByteArray()
    }

    private fun buildLookupListBytes(lookups: List<ByteArray>): ByteArray {
        val headerSize = 2 + lookups.size * 2
        val out = ByteArrayOutputStream()
        val head = ByteBuffer.allocate(headerSize).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(lookups.size.toShort())
            var off = headerSize
            for (lk in lookups) {
                putShort(off.toShort())
                off += lk.size
            }
        }.array()
        out.write(head)
        for (lk in lookups) out.write(lk)
        return out.toByteArray()
    }

    private fun buildLigatureLookupBytes(rules: List<LigRule>): ByteArray? {
        val byFirst = LinkedHashMap<Int, MutableList<LigRule>>()
        for (r in rules) {
            if (r.sequenceGids.size < 2) continue
            byFirst.getOrPut(r.sequenceGids[0]) { mutableListOf() }.add(r)
        }
        val firstGids = byFirst.keys.sorted()
        if (firstGids.isEmpty()) return null

        // Build CoverageFormat1
        val covBytes = ByteBuffer.allocate(4 + firstGids.size * 2).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(1)
            putShort(firstGids.size.toShort())
            for (gid in firstGids) putShort(gid.toShort())
        }.array()

        // Build LigatureSets
        val ligSetByteList = firstGids.map { fg ->
            val list = byFirst.getValue(fg).sortedByDescending { it.sequenceGids.size }
            val ligByteList = list.map { r ->
                val compCount = r.sequenceGids.size
                ByteBuffer.allocate(4 + (compCount - 1) * 2).order(ByteOrder.BIG_ENDIAN).apply {
                    putShort(r.targetGid.toShort())
                    putShort(compCount.toShort())
                    for (k in 1 until compCount) putShort(r.sequenceGids[k].toShort())
                }.array()
            }
            val setHeadSize = 2 + ligByteList.size * 2
            val setBuf = ByteArrayOutputStream()
            val setHead = ByteBuffer.allocate(setHeadSize).order(ByteOrder.BIG_ENDIAN).apply {
                putShort(ligByteList.size.toShort())
                var off = setHeadSize
                for (lb in ligByteList) {
                    putShort(off.toShort())
                    off += lb.size
                }
            }.array()
            setBuf.write(setHead)
            for (lb in ligByteList) setBuf.write(lb)
            setBuf.toByteArray()
        }

        val substHeaderSize = 6 + firstGids.size * 2
        val covOff = substHeaderSize
        var curSetOff = covOff + covBytes.size
        val substHead = ByteBuffer.allocate(substHeaderSize).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(1) // substFormat = 1
            putShort(covOff.toShort())
            putShort(firstGids.size.toShort())
            for (ls in ligSetByteList) {
                putShort(curSetOff.toShort())
                curSetOff += ls.size
            }
        }.array()

        val subtableOut = ByteArrayOutputStream()
        subtableOut.write(substHead)
        subtableOut.write(covBytes)
        for (ls in ligSetByteList) subtableOut.write(ls)
        val subtableBytes = subtableOut.toByteArray()

        // Lookup header: lookupType=4, lookupFlag=0, subTableCount=1, subTableOffset=8
        val lookupHead = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(4) // LigatureSubst
            putShort(0) // lookupFlag
            putShort(1) // subTableCount
            putShort(8) // subTableOffsets[0]
        }.array()
        return lookupHead + subtableBytes
    }
}
