package com.example.font

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Extracts glyph contour loops (scaled to 1000 UPM) from an OpenType CFF (`CFF `) table
 * so CFF .otf fonts can also be converted to TrueType .ttf (with composite Malayalam vowels)
 * and imported into Draw Studio.
 */
internal object CffOutlineExtractor {

    private data class DictInfo(
        val charStringsOffset: Int = -1,
        val privateSize: Int = 0,
        val privateOffset: Int = -1,
        val isCid: Boolean = false,
        val upmScale: Float = 1f,
    )

    fun extractAllGlyphLoops(
        cffBytes: ByteArray,
        scaleTo1000: Float,
        gidSet: Set<Int>,
    ): Map<Int, List<List<IntPt>>> {
        if (cffBytes.size < 4) return emptyMap()
        val major = cffBytes[0].toInt() and 0xFF
        val hdrSize = cffBytes[2].toInt() and 0xFF
        if (major != 1 || hdrSize < 4 || hdrSize > cffBytes.size) return emptyMap()

        var pos = hdrSize
        val nameEnd = skipIndex(cffBytes, pos) ?: return emptyMap()
        val (topDicts, topEnd) = readIndex(cffBytes, nameEnd) ?: return emptyMap()
        if (topDicts.isEmpty()) return emptyMap()
        val strEnd = skipIndex(cffBytes, topEnd) ?: return emptyMap()
        val (globalSubrs, _) = readIndex(cffBytes, strEnd) ?: return emptyMap()

        val topInfo = parseTopDict(topDicts[0])
        if (topInfo.isCid || topInfo.charStringsOffset < 0) return emptyMap()

        val (charStrings, _) = readIndex(cffBytes, topInfo.charStringsOffset) ?: return emptyMap()
        val localSubrs: List<ByteArray> = if (topInfo.privateSize > 0 && topInfo.privateOffset > 0) {
            val privEnd = (topInfo.privateOffset + topInfo.privateSize).coerceAtMost(cffBytes.size)
            val subrRel = parsePrivateSubrOffset(cffBytes, topInfo.privateOffset, privEnd)
            if (subrRel > 0 && topInfo.privateOffset + subrRel < cffBytes.size) {
                readIndex(cffBytes, topInfo.privateOffset + subrRel)?.first ?: emptyList()
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        val result = LinkedHashMap<Int, List<List<IntPt>>>()
        val totalScale = scaleTo1000 * topInfo.upmScale
        for (gid in gidSet) {
            if (gid <= 0 || gid >= charStrings.size) continue
            val loops = try {
                executeCharString(charStrings[gid], globalSubrs, localSubrs, totalScale)
            } catch (_: Throwable) {
                emptyList()
            }
            if (loops.isNotEmpty()) {
                result[gid] = loops
            }
        }
        return result
    }

    private fun readUInt(bytes: ByteArray, off: Int, size: Int): Int {
        var v = 0
        for (i in 0 until size) {
            if (off + i >= bytes.size) return v
            v = (v shl 8) or (bytes[off + i].toInt() and 0xFF)
        }
        return v
    }

    private fun skipIndex(bytes: ByteArray, start: Int): Int? {
        if (start + 2 > bytes.size) return null
        val count = readUInt(bytes, start, 2)
        if (count == 0) return start + 2
        if (start + 3 > bytes.size) return null
        val offSize = bytes[start + 2].toInt() and 0xFF
        if (offSize !in 1..4) return null
        val lastOffPos = start + 3 + count * offSize
        if (lastOffPos + offSize > bytes.size) return null
        val lastOffset = readUInt(bytes, lastOffPos, offSize)
        val dataBase = start + 3 + (count + 1) * offSize - 1
        val end = dataBase + lastOffset
        return if (end <= bytes.size) end else null
    }

    private fun readIndex(bytes: ByteArray, start: Int): Pair<List<ByteArray>, Int>? {
        if (start + 2 > bytes.size) return null
        val count = readUInt(bytes, start, 2)
        if (count == 0) return emptyList<ByteArray>() to (start + 2)
        if (start + 3 > bytes.size) return null
        val offSize = bytes[start + 2].toInt() and 0xFF
        if (offSize !in 1..4) return null
        val offTableBytes = (count + 1) * offSize
        if (start + 3 + offTableBytes > bytes.size) return null

        val offsets = IntArray(count + 1)
        for (i in 0..count) {
            offsets[i] = readUInt(bytes, start + 3 + i * offSize, offSize)
        }
        val dataBase = start + 3 + offTableBytes - 1
        val items = ArrayList<ByteArray>(count)
        for (i in 0 until count) {
            val s = dataBase + offsets[i]
            val e = dataBase + offsets[i + 1]
            if (s < 0 || e < s || e > bytes.size) return null
            items += bytes.copyOfRange(s, e)
        }
        val end = dataBase + offsets[count]
        return items to end
    }

    private fun parseTopDict(dict: ByteArray): DictInfo {
        var charStringsOff = -1
        var privSize = 0
        var privOff = -1
        var isCid = false
        var upmScale = 1f
        val stack = mutableListOf<Double>()
        var i = 0
        while (i < dict.size) {
            val b0 = dict[i].toInt() and 0xFF
            if (b0 <= 21) {
                var op = b0
                if (b0 == 12 && i + 1 < dict.size) {
                    op = 0x0C00 or (dict[i + 1].toInt() and 0xFF)
                    i += 2
                } else {
                    i += 1
                }
                when (op) {
                    17 -> if (stack.isNotEmpty()) charStringsOff = stack.last().roundToInt()
                    18 -> if (stack.size >= 2) {
                        privSize = stack[stack.size - 2].roundToInt()
                        privOff = stack[stack.size - 1].roundToInt()
                    }
                    0x0C07 -> if (stack.isNotEmpty()) {
                        val sx = stack[0].toFloat()
                        if (sx > 0f) upmScale = sx * 1000f
                    }
                    0x0C1E -> isCid = true
                }
                stack.clear()
            } else {
                val (v, next) = readDictNumber(dict, i)
                stack += v
                i = next
            }
        }
        return DictInfo(charStringsOff, privSize, privOff, isCid, upmScale)
    }

    private fun parsePrivateSubrOffset(bytes: ByteArray, start: Int, end: Int): Int {
        val stack = mutableListOf<Double>()
        var i = start
        while (i < end) {
            val b0 = bytes[i].toInt() and 0xFF
            if (b0 <= 21) {
                val op = if (b0 == 12 && i + 1 < end) {
                    val v = 0x0C00 or (bytes[i + 1].toInt() and 0xFF)
                    i += 2
                    v
                } else {
                    i += 1
                    b0
                }
                if (op == 19 && stack.isNotEmpty()) {
                    return stack.last().roundToInt()
                }
                stack.clear()
            } else {
                val (v, next) = readDictNumber(bytes, i)
                stack += v
                i = next
            }
        }
        return 0
    }

    private fun readDictNumber(bytes: ByteArray, pos: Int): Pair<Double, Int> {
        val b0 = bytes[pos].toInt() and 0xFF
        return when {
            b0 in 32..246 -> (b0 - 139).toDouble() to (pos + 1)
            b0 in 247..250 -> {
                val b1 = if (pos + 1 < bytes.size) bytes[pos + 1].toInt() and 0xFF else 0
                ((b0 - 247) * 256 + b1 + 108).toDouble() to (pos + 2)
            }
            b0 in 251..254 -> {
                val b1 = if (pos + 1 < bytes.size) bytes[pos + 1].toInt() and 0xFF else 0
                (-(b0 - 251) * 256 - b1 - 108).toDouble() to (pos + 2)
            }
            b0 == 28 -> {
                val v = if (pos + 2 < bytes.size) {
                    (((bytes[pos + 1].toInt() and 0xFF) shl 8) or (bytes[pos + 2].toInt() and 0xFF)).toShort().toInt()
                } else 0
                v.toDouble() to (pos + 3)
            }
            b0 == 29 -> {
                val v = if (pos + 4 < bytes.size) {
                    ByteBuffer.wrap(bytes, pos + 1, 4).order(ByteOrder.BIG_ENDIAN).int
                } else 0
                v.toDouble() to (pos + 5)
            }
            b0 == 30 -> {
                val sb = StringBuilder()
                var p = pos + 1
                while (p < bytes.size) {
                    val b = bytes[p++].toInt() and 0xFF
                    for (nib in intArrayOf((b ushr 4) and 0xF, b and 0xF)) {
                        when (nib) {
                            in 0..9 -> sb.append(('0'.code + nib).toChar())
                            0xA -> sb.append('.')
                            0xB -> sb.append('E')
                            0xC -> sb.append("E-")
                            0xE -> sb.append('-')
                            0xF -> return (sb.toString().toDoubleOrNull() ?: 0.0) to p
                        }
                    }
                }
                (sb.toString().toDoubleOrNull() ?: 0.0) to p
            }
            else -> 0.0 to (pos + 1)
        }
    }

    private fun subrBias(count: Int): Int = when {
        count < 1240 -> 107
        count < 33900 -> 1131
        else -> 32768
    }

    private class Type2Runner(
        private val globalSubrs: List<ByteArray>,
        private val localSubrs: List<ByteArray>,
        private val scale: Float,
    ) {
        private val globalBias = subrBias(globalSubrs.size)
        private val localBias = subrBias(localSubrs.size)
        private val stack = mutableListOf<Float>()
        private val loops = mutableListOf<MutableList<IntPt>>()
        private var currentLoop: MutableList<IntPt>? = null
        private var curX = 0f
        private var curY = 0f
        private var stemCount = 0
        private var widthChecked = false
        private var finished = false

        fun run(cs: ByteArray): List<List<IntPt>> {
            exec(cs, depth = 0)
            finishLoop()
            // Reverse loop winding so CFF CCW outer becomes TrueType CW outer (matching TtfCompiler)
            return loops
                .filter { it.size >= 3 }
                .map { pts -> pts.reversed() }
        }

        private fun consumeWidthIfNeeded(expectedParityMod2: Int) {
            if (!widthChecked) {
                if (stack.size % 2 != expectedParityMod2 && stack.isNotEmpty()) {
                    stack.removeAt(0)
                }
                widthChecked = true
            }
        }

        private fun finishLoop() {
            val lp = currentLoop
            if (lp != null && lp.size >= 3) {
                loops += lp
            }
            currentLoop = null
        }

        private fun startContour(nx: Float, ny: Float) {
            finishLoop()
            curX = nx
            curY = ny
            val lp = mutableListOf<IntPt>()
            addCornerPoint(lp, curX, curY)
            currentLoop = lp
        }

        private fun addCornerPoint(lp: MutableList<IntPt>, px: Float, py: Float) {
            val pt = IntPt((px * scale).roundToInt(), (py * scale).roundToInt())
            // Duplicate sharp vertices so midpoint-spline keeps crisp corners
            if (lp.isEmpty() || lp.last() != pt) {
                lp += pt
                lp += pt
            } else {
                lp += pt
            }
        }

        private fun lineTo(dx: Float, dy: Float) {
            val lp = currentLoop ?: return
            curX += dx
            curY += dy
            addCornerPoint(lp, curX, curY)
        }

        private fun cubicTo(
            dx1: Float, dy1: Float,
            dx2: Float, dy2: Float,
            dx3: Float, dy3: Float,
        ) {
            val lp = currentLoop ?: return
            val x0 = curX
            val y0 = curY
            val x1 = x0 + dx1
            val y1 = y0 + dy1
            val x2 = x1 + dx2
            val y2 = y1 + dy2
            val x3 = x2 + dx3
            val y3 = y2 + dy3
            curX = x3
            curY = y3

            val span = abs(x3 - x0) + abs(y3 - y0) + abs(x1 - x0) + abs(y1 - y0)
            val steps = when {
                span < 30f -> 3
                span < 120f -> 5
                else -> 7
            }
            for (s in 1 until steps) {
                val t = s.toFloat() / steps.toFloat()
                val mt = 1f - t
                val bx = mt * mt * mt * x0 + 3f * mt * mt * t * x1 + 3f * mt * t * t * x2 + t * t * t * x3
                val by = mt * mt * mt * y0 + 3f * mt * mt * t * y1 + 3f * mt * t * t * y2 + t * t * t * y3
                val pt = IntPt((bx * scale).roundToInt(), (by * scale).roundToInt())
                if (lp.lastOrNull() != pt) lp += pt
            }
            addCornerPoint(lp, x3, y3)
        }

        private fun exec(cs: ByteArray, depth: Int) {
            if (depth > 12 || finished) return
            var i = 0
            while (i < cs.size && !finished) {
                val b0 = cs[i].toInt() and 0xFF
                when {
                    b0 in 32..246 -> {
                        stack += (b0 - 139).toFloat()
                        i += 1
                    }
                    b0 in 247..250 -> {
                        val b1 = if (i + 1 < cs.size) cs[i + 1].toInt() and 0xFF else 0
                        stack += ((b0 - 247) * 256 + b1 + 108).toFloat()
                        i += 2
                    }
                    b0 in 251..254 -> {
                        val b1 = if (i + 1 < cs.size) cs[i + 1].toInt() and 0xFF else 0
                        stack += (-(b0 - 251) * 256 - b1 - 108).toFloat()
                        i += 2
                    }
                    b0 == 28 -> {
                        val v = if (i + 2 < cs.size) {
                            (((cs[i + 1].toInt() and 0xFF) shl 8) or (cs[i + 2].toInt() and 0xFF)).toShort().toInt()
                        } else 0
                        stack += v.toFloat()
                        i += 3
                    }
                    b0 == 255 -> {
                        val fixed = if (i + 4 < cs.size) {
                            ByteBuffer.wrap(cs, i + 1, 4).order(ByteOrder.BIG_ENDIAN).int
                        } else 0
                        stack += fixed / 65536f
                        i += 5
                    }
                    b0 == 12 -> {
                        val b1 = if (i + 1 < cs.size) cs[i + 1].toInt() and 0xFF else 0
                        i += 2
                        execEscaped(b1)
                    }
                    else -> {
                        i += 1
                        when (b0) {
                            1, 3, 18, 23 -> {
                                consumeWidthIfNeeded(0)
                                stemCount += stack.size / 2
                                stack.clear()
                            }
                            19, 20 -> {
                                consumeWidthIfNeeded(0)
                                stemCount += stack.size / 2
                                stack.clear()
                                i += (stemCount + 7) / 8
                            }
                            21 -> { // rmoveto
                                if (!widthChecked && stack.size > 2) stack.removeAt(0)
                                widthChecked = true
                                if (stack.size >= 2) {
                                    startContour(curX + stack[0], curY + stack[1])
                                }
                                stack.clear()
                            }
                            22 -> { // hmoveto
                                if (!widthChecked && stack.size > 1) stack.removeAt(0)
                                widthChecked = true
                                if (stack.isNotEmpty()) {
                                    startContour(curX + stack[0], curY)
                                }
                                stack.clear()
                            }
                            4 -> { // vmoveto
                                if (!widthChecked && stack.size > 1) stack.removeAt(0)
                                widthChecked = true
                                if (stack.isNotEmpty()) {
                                    startContour(curX, curY + stack[0])
                                }
                                stack.clear()
                            }
                            5 -> { // rlineto
                                var k = 0
                                while (k + 1 < stack.size) {
                                    lineTo(stack[k], stack[k + 1])
                                    k += 2
                                }
                                stack.clear()
                            }
                            6, 7 -> { // hlineto / vlineto
                                var isH = b0 == 6
                                for (v in stack) {
                                    if (isH) lineTo(v, 0f) else lineTo(0f, v)
                                    isH = !isH
                                }
                                stack.clear()
                            }
                            8 -> { // rrcurveto
                                var k = 0
                                while (k + 5 < stack.size) {
                                    cubicTo(stack[k], stack[k + 1], stack[k + 2], stack[k + 3], stack[k + 4], stack[k + 5])
                                    k += 6
                                }
                                stack.clear()
                            }
                            24 -> { // rcurveline
                                var k = 0
                                while (k + 7 < stack.size) {
                                    cubicTo(stack[k], stack[k + 1], stack[k + 2], stack[k + 3], stack[k + 4], stack[k + 5])
                                    k += 6
                                }
                                if (k + 1 < stack.size) lineTo(stack[k], stack[k + 1])
                                stack.clear()
                            }
                            25 -> { // rlinecurve
                                var k = 0
                                while (k + 7 < stack.size) {
                                    lineTo(stack[k], stack[k + 1])
                                    k += 2
                                }
                                if (k + 5 < stack.size) {
                                    cubicTo(stack[k], stack[k + 1], stack[k + 2], stack[k + 3], stack[k + 4], stack[k + 5])
                                }
                                stack.clear()
                            }
                            26 -> { // vvcurveto
                                var k = 0
                                val firstDx = if (stack.size % 4 == 1) stack[k++] else 0f
                                var first = true
                                while (k + 3 < stack.size) {
                                    val dx1 = if (first) firstDx else 0f
                                    first = false
                                    cubicTo(dx1, stack[k], stack[k + 1], stack[k + 2], 0f, stack[k + 3])
                                    k += 4
                                }
                                stack.clear()
                            }
                            27 -> { // hhcurveto
                                var k = 0
                                val firstDy = if (stack.size % 4 == 1) stack[k++] else 0f
                                var first = true
                                while (k + 3 < stack.size) {
                                    val dy1 = if (first) firstDy else 0f
                                    first = false
                                    cubicTo(stack[k], dy1, stack[k + 1], stack[k + 2], stack[k + 3], 0f)
                                    k += 4
                                }
                                stack.clear()
                            }
                            30, 31 -> { // vhcurveto / hvcurveto
                                var isV = b0 == 30
                                var k = 0
                                while (k + 3 < stack.size) {
                                    val rem = stack.size - k
                                    val extra = if (rem == 5) stack[k + 4] else 0f
                                    if (isV) {
                                        cubicTo(0f, stack[k], stack[k + 1], stack[k + 2], stack[k + 3], extra)
                                    } else {
                                        cubicTo(stack[k], 0f, stack[k + 1], stack[k + 2], extra, stack[k + 3])
                                    }
                                    k += if (rem == 5) 5 else 4
                                    isV = !isV
                                }
                                stack.clear()
                            }
                            10 -> { // callsubr
                                if (stack.isNotEmpty()) {
                                    val idx = stack.removeAt(stack.lastIndex).roundToInt() + localBias
                                    if (idx in localSubrs.indices) exec(localSubrs[idx], depth + 1)
                                }
                            }
                            29 -> { // callgsubr
                                if (stack.isNotEmpty()) {
                                    val idx = stack.removeAt(stack.lastIndex).roundToInt() + globalBias
                                    if (idx in globalSubrs.indices) exec(globalSubrs[idx], depth + 1)
                                }
                            }
                            11 -> return // return
                            14 -> { // endchar
                                finishLoop()
                                stack.clear()
                                finished = true
                                return
                            }
                            else -> stack.clear()
                        }
                    }
                }
            }
        }

        private fun execEscaped(op: Int) {
            when (op) {
                34 -> if (stack.size >= 7) { // hflex
                    cubicTo(stack[0], 0f, stack[1], stack[2], stack[3], 0f)
                    cubicTo(stack[4], 0f, stack[5], -stack[2], stack[6], 0f)
                    stack.clear()
                }
                35 -> if (stack.size >= 12) { // flex
                    cubicTo(stack[0], stack[1], stack[2], stack[3], stack[4], stack[5])
                    cubicTo(stack[6], stack[7], stack[8], stack[9], stack[10], stack[11])
                    stack.clear()
                }
                36 -> if (stack.size >= 9) { // hflex1
                    cubicTo(stack[0], stack[1], stack[2], stack[3], stack[4], 0f)
                    cubicTo(stack[5], 0f, stack[6], stack[7], stack[8], -(stack[1] + stack[3] + stack[7]))
                    stack.clear()
                }
                37 -> if (stack.size >= 11) { // flex1
                    val sumDx = stack[0] + stack[2] + stack[4] + stack[6] + stack[8]
                    val sumDy = stack[1] + stack[3] + stack[5] + stack[7] + stack[9]
                    val (dx6, dy6) = if (abs(sumDx) > abs(sumDy)) stack[10] to -sumDy else -sumDx to stack[10]
                    cubicTo(stack[0], stack[1], stack[2], stack[3], stack[4], stack[5])
                    cubicTo(stack[6], stack[7], stack[8], stack[9], dx6, dy6)
                    stack.clear()
                }
                else -> stack.clear()
            }
        }
    }

    private fun executeCharString(
        cs: ByteArray,
        globalSubrs: List<ByteArray>,
        localSubrs: List<ByteArray>,
        scale: Float,
    ): List<List<IntPt>> = Type2Runner(globalSubrs, localSubrs, scale).run(cs)
}
