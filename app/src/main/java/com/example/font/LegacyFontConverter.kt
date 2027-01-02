package com.example.font

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
    val isCffOtf: Boolean = false,
    val totalCmapEntries: Int = 0,
    val mappedSlots: List<LegacySlotMapping> = emptyList(),
    val error: String? = null,
)

object LegacyFontConverter {

    suspend fun inspectLegacyFont(
        fontFile: File,
        preset: LegacyPreset,
        customMap: Map<Int, String>? = null,
        autoDetectPreset: Boolean = false,
        originalFileName: String? = null,
    ): LegacyFontInspection = withContext(Dispatchers.Default) {
        try {
            val bytes = fontFile.readBytes()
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
            val locaRange = tables["loca"]
            val cffRange = tables["CFF "]
            val isCffOtf = glyfRange == null && cffRange != null

            if (glyfRange == null && cffRange == null) {
                return@withContext LegacyFontInspection(
                    ok = false,
                    error = "Only .ttf (TrueType) or .otf (OpenType CFF) font files are supported.",
                )
            }
            if (!isCffOtf && locaRange == null) {
                return@withContext LegacyFontInspection(ok = false, error = "Missing 'loca' table.")
            }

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

            val info = TtfInspector.inspect(fontFile)
            val fontName = info.fontName.ifBlank {
                originalFileName?.substringBeforeLast('.') ?: fontFile.nameWithoutExtension
            }
            val effectivePreset = if (customMap == null && autoDetectPreset) {
                LegacyMalayalamMaps.detectPresetFromNames(
                    listOfNotNull(originalFileName, fontName, fontFile.nameWithoutExtension),
                )
            } else {
                preset
            }

            val cmap = readAnyCmap(buf, tables["cmap"])
            val scaleTo1000 = 1000f / upm.toFloat()
            val map = customMap ?: LegacyMalayalamMaps.mapForPreset(effectivePreset)

            data class RawSlot(
                val normCp: Int,
                val targetUni: String,
                val gid: Int,
            )

            val rawSlots = mutableListOf<RawSlot>()
            val seenTargets = HashSet<String>()

            // Pass 1: mapped legacy Malayalam slots
            for ((cp, gid) in cmap.entries.sortedBy { it.key }) {
                if (gid <= 0 || gid >= numGlyphs) continue
                val normCp = LegacyMalayalamMaps.normalizeLegacyCodePoint(cp)
                val targetUni = map[normCp] ?: continue
                if (!seenTargets.add(targetUni)) continue
                rawSlots += RawSlot(normCp, targetUni, gid)
            }

            // Pass 2: preserve ASCII digits, space, and punctuation unless key was used for Malayalam
            for ((cp, gid) in cmap.entries.sortedBy { it.key }) {
                if (gid <= 0 || gid >= numGlyphs) continue
                val normCp = LegacyMalayalamMaps.normalizeLegacyCodePoint(cp)
                if (normCp in 0x20..0x7E && !map.containsKey(normCp)) {
                    val targetUni = normCp.toChar().toString()
                    if (seenTargets.add(targetUni)) {
                        rawSlots += RawSlot(normCp, targetUni, gid)
                    }
                }
            }

            val cffLoopsByGid: Map<Int, List<List<IntPt>>> = if (cffRange != null) {
                val gids = rawSlots.map { it.gid }.toSet()
                CffOutlineExtractor.extractAllGlyphLoops(
                    cffBytes = bytes.copyOfRange(cffRange.first, cffRange.last + 1),
                    scaleTo1000 = scaleTo1000,
                    gidSet = gids,
                )
            } else {
                emptyMap()
            }

            val slots = mutableListOf<LegacySlotMapping>()
            for (rs in rawSlots) {
                val loops = if (!isCffOtf && glyfRange != null && locaRange != null) {
                    val extracted = extractTrueTypeGlyphLoops(
                        buf = buf,
                        glyfBase = glyfRange.first,
                        locaBase = locaRange.first,
                        indexToLocFormat = indexToLocFormat,
                        numGlyphs = numGlyphs,
                        gid = rs.gid,
                        scale = scaleTo1000,
                        depth = 0,
                    )
                    if (extracted.isEmpty() && rs.normCp != 0x20) continue
                    extracted
                } else {
                    cffLoopsByGid[rs.gid].orEmpty()
                }

                val rawAdv = readAdvanceWidth(buf, hmtxRange, numberOfHMetrics, rs.gid)
                val adv = if (rawAdv > 0) (rawAdv * scaleTo1000).roundToInt() else if (rs.normCp == 0x20) 260 else 500
                val label = if (rs.normCp in 33..126) "'${rs.normCp.toChar()}'" else "0x%02X".format(rs.normCp)

                slots += LegacySlotMapping(
                    legacyCodePoint = rs.normCp,
                    legacyLabel = label,
                    glyphId = rs.gid,
                    targetUnicodeChar = rs.targetUni,
                    loops = loops,
                    advanceWidth = adv,
                )
            }

            LegacyFontInspection(
                ok = true,
                fontName = fontName,
                presetUsed = effectivePreset,
                isCffOtf = isCffOtf,
                totalCmapEntries = cmap.size,
                mappedSlots = slots,
            )
        } catch (t: Throwable) {
            LegacyFontInspection(ok = false, error = t.message ?: "Failed to parse legacy font.")
        }
    }

    suspend fun convertToUnicodeFont(
        sourceFile: File?,
        isCffOtf: Boolean,
        familyName: String,
        slots: List<LegacySlotMapping>,
        outputFontFile: File,
    ): CompileResult {
        val wantsOtf = outputFontFile.extension.equals("otf", ignoreCase = true)
        val hasLoops = slots.any { it.loops.isNotEmpty() }
        if (isCffOtf && sourceFile != null && sourceFile.exists() && (wantsOtf || !hasLoops)) {
            return rebuildCffOtfWithUnicodeCmap(sourceFile, familyName, slots, outputFontFile)
        }
        val byChar = LinkedHashMap<String, PrebuiltGlyphInput>()
        for (slot in slots) {
            if (!byChar.containsKey(slot.targetUnicodeChar)) {
                byChar[slot.targetUnicodeChar] = PrebuiltGlyphInput(
                    character = slot.targetUnicodeChar,
                    loops = slot.loops,
                    advanceWidth = slot.advanceWidth,
                )
            }
        }
        // Build composite vowels/signs (ഈ, ഊ, ഐ, ഓ, ഔ, ൈ, ൊ, ോ, ൌ) from two pieces when missing
        for ((composed, parts) in LegacyMalayalamMaps.composeRules) {
            if (byChar.containsKey(composed)) continue
            val partInputs = parts.map { byChar[it.toString()] }
            if (partInputs.any { it == null }) continue
            val combinedLoops = mutableListOf<List<IntPt>>()
            var xOffset = 0
            for (p in partInputs) {
                val part = p!!
                for (loop in part.loops) {
                    combinedLoops += loop.map { pt -> IntPt(pt.x + xOffset, pt.y) }
                }
                xOffset += part.advanceWidth
            }
            byChar[composed] = PrebuiltGlyphInput(
                character = composed,
                loops = combinedLoops,
                advanceWidth = xOffset.coerceAtLeast(20),
            )
        }
        return TtfCompiler.compileFromPrebuiltGlyphs(
            familyName = familyName,
            baseGap = 14,
            fontScale = 1.0f,
            signTight = 26,
            prebuiltGlyphs = byChar.values.toList(),
            outputTtfFile = outputFontFile,
        )
    }

    suspend fun convertToUnicodeTtf(
        familyName: String,
        slots: List<LegacySlotMapping>,
        outputTtfFile: File,
    ): CompileResult = convertToUnicodeFont(
        sourceFile = null,
        isCffOtf = false,
        familyName = familyName,
        slots = slots,
        outputFontFile = outputTtfFile,
    )

    /**
     * Rebuilds an OpenType CFF (.otf) font with a Unicode Format-4 cmap table and GSUB ligatures
     * while preserving CFF outlines.
     */
    private suspend fun rebuildCffOtfWithUnicodeCmap(
        sourceOtf: File,
        familyName: String,
        slots: List<LegacySlotMapping>,
        outputOtfFile: File,
    ): CompileResult = withContext(Dispatchers.Default) {
        try {
            val src = sourceOtf.readBytes()
            val buf = ByteBuffer.wrap(src).order(ByteOrder.BIG_ENDIAN)
            if (src.size < 12) {
                return@withContext CompileResult(ok = false, error = "Invalid .otf file.")
            }
            val sfntVersion = buf.getInt(0)
            val numTables = buf.getShort(4).toInt() and 0xFFFF
            val rawTables = linkedMapOf<String, ByteArray>()
            val tableRanges = linkedMapOf<String, IntRange>()
            for (i in 0 until numTables) {
                val off = 12 + i * 16
                if (off + 16 > src.size) break
                val tag = String(src, off, 4, Charsets.US_ASCII)
                val tOff = buf.getInt(off + 8)
                val tLen = buf.getInt(off + 12)
                if (tOff >= 0 && tLen >= 0 && tOff + tLen <= src.size) {
                    rawTables[tag] = src.copyOfRange(tOff, tOff + tLen)
                    tableRanges[tag] = tOff until (tOff + tLen)
                }
            }

            val origNumGlyphs = tableRanges["maxp"]?.let { r ->
                if (r.first + 6 <= src.size) buf.getShort(r.first + 4).toInt() and 0xFFFF else 0
            } ?: 0
            val origCmap = readAnyCmap(buf, tableRanges["cmap"])
            val spaceGid = origCmap[0x0020]
                ?: origCmap[0xF020]
                ?: (if (origNumGlyphs > 1) 1 else 0)

            val singleMap = linkedMapOf<Int, Int>()
            val multiCharSlots = mutableListOf<Pair<String, Int>>()
            for (slot in slots) {
                if (slot.targetUnicodeChar.codePointCount(0, slot.targetUnicodeChar.length) == 1) {
                    val cp = slot.targetUnicodeChar.codePointAt(0)
                    if (cp in 0..0xFFFF && !singleMap.containsKey(cp)) {
                        singleMap[cp] = slot.glyphId
                    }
                } else {
                    multiCharSlots += slot.targetUnicodeChar to slot.glyphId
                }
            }
            singleMap.putIfAbsent(0x0020, spaceGid)
            singleMap.putIfAbsent(0x00A0, spaceGid)

            rawTables["cmap"] = buildFormat4CmapTable(singleMap)
            rawTables["name"] = buildSimpleNameTable(familyName.ifBlank { "ConvertedUnicodeFont" })
            val gsubBytes = TtfCompiler.buildGsubTableForSlotMap(singleMap, multiCharSlots)
            if (gsubBytes != null) {
                rawTables["GSUB"] = gsubBytes
            } else {
                rawTables.remove("GSUB")
            }
            rawTables.remove("DSIG")

            val outBytes = assembleSfnt(sfntVersion, rawTables)
            outputOtfFile.parentFile?.mkdirs()
            outputOtfFile.writeBytes(outBytes)
            CompileResult(
                ok = true,
                glyphCount = singleMap.size + multiCharSlots.size,
                conjunctCount = multiCharSlots.size,
                ttfFile = outputOtfFile,
            )
        } catch (t: Throwable) {
            CompileResult(ok = false, error = t.message ?: "Failed to convert .otf font.")
        }
    }

    private fun buildFormat4CmapTable(cpToGid: Map<Int, Int>): ByteArray {
        val sorted = cpToGid.keys.sorted()
        val segStarts = mutableListOf<Int>()
        val segEnds = mutableListOf<Int>()
        val segGids = mutableListOf<MutableList<Int>>()

        for (cp in sorted) {
            val gid = cpToGid[cp] ?: 0
            if (segEnds.isNotEmpty() && cp == segEnds.last() + 1) {
                segEnds[segEnds.lastIndex] = cp
                segGids.last().add(gid)
            } else {
                segStarts += cp
                segEnds += cp
                segGids += mutableListOf(gid)
            }
        }
        segStarts += 0xFFFF
        segEnds += 0xFFFF
        segGids += mutableListOf(0)

        val segCount = segStarts.size
        val glyphIdArray = mutableListOf<Int>()
        val idDeltas = IntArray(segCount)
        val idRangeOffsets = IntArray(segCount)

        for (i in 0 until segCount) {
            if (segStarts[i] == 0xFFFF) {
                idDeltas[i] = 1
                idRangeOffsets[i] = 0
                continue
            }
            val gids = segGids[i]
            val sequential = gids.indices.all { k -> gids[k] == gids[0] + k }
            if (sequential) {
                idDeltas[i] = (gids[0] - segStarts[i]) and 0xFFFF
                idRangeOffsets[i] = 0
            } else {
                idDeltas[i] = 0
                idRangeOffsets[i] = (segCount - i) * 2 + glyphIdArray.size * 2
                glyphIdArray.addAll(gids)
            }
        }

        val subBaos = ByteArrayOutputStream()
        val sub = DataOutputStream(subBaos)
        val subLength = 16 + segCount * 8 + glyphIdArray.size * 2
        val searchRange = Integer.highestOneBit(segCount) * 2
        val entrySelector = Integer.numberOfTrailingZeros(Integer.highestOneBit(segCount))
        val rangeShift = segCount * 2 - searchRange

        sub.writeShort(4)
        sub.writeShort(subLength)
        sub.writeShort(0)
        sub.writeShort(segCount * 2)
        sub.writeShort(searchRange)
        sub.writeShort(entrySelector)
        sub.writeShort(rangeShift)
        segEnds.forEach { sub.writeShort(it) }
        sub.writeShort(0)
        segStarts.forEach { sub.writeShort(it) }
        idDeltas.forEach { sub.writeShort(it) }
        idRangeOffsets.forEach { sub.writeShort(it) }
        glyphIdArray.forEach { sub.writeShort(it) }
        val subBytes = subBaos.toByteArray()

        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        dos.writeShort(0)
        dos.writeShort(1)
        dos.writeShort(3) // Windows
        dos.writeShort(1) // Unicode BMP
        dos.writeInt(12)
        dos.write(subBytes)
        return baos.toByteArray()
    }

    private fun buildSimpleNameTable(family: String): ByteArray {
        val records = listOf(
            1 to family,
            2 to "Regular",
            4 to family,
            6 to family.replace(Regex("[^A-Za-z0-9]"), ""),
        )
        val strStream = ByteArrayOutputStream()
        val entries = mutableListOf<Triple<Int, Int, Int>>()
        for ((id, value) in records) {
            val utf16 = value.toByteArray(Charsets.UTF_16BE)
            entries += Triple(id, utf16.size, strStream.size())
            strStream.write(utf16)
        }
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        dos.writeShort(0)
        dos.writeShort(entries.size)
        dos.writeShort(6 + entries.size * 12)
        for ((id, len, off) in entries) {
            dos.writeShort(3)
            dos.writeShort(1)
            dos.writeShort(0x0409)
            dos.writeShort(id)
            dos.writeShort(len)
            dos.writeShort(off)
        }
        dos.write(strStream.toByteArray())
        return baos.toByteArray()
    }

    private fun assembleSfnt(sfntVersion: Int, tables: Map<String, ByteArray>): ByteArray {
        val sortedTags = tables.keys.sorted()
        val numTables = sortedTags.size
        val headerSize = 12 + numTables * 16
        var offset = headerSize
        val recordBaos = ByteArrayOutputStream()
        val recDos = DataOutputStream(recordBaos)
        val dataBaos = ByteArrayOutputStream()

        for (tag in sortedTags) {
            val raw = tables[tag]!!
            val paddedLen = (raw.size + 3) and 3.inv()
            recDos.write(tag.toByteArray(Charsets.US_ASCII).copyOf(4))
            recDos.writeInt(0)
            recDos.writeInt(offset)
            recDos.writeInt(raw.size)
            dataBaos.write(raw)
            repeat(paddedLen - raw.size) { dataBaos.write(0) }
            offset += paddedLen
        }

        val pow2 = Integer.highestOneBit(numTables)
        val searchRange = pow2 * 16
        val entrySelector = Integer.numberOfTrailingZeros(pow2)
        val rangeShift = numTables * 16 - searchRange

        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.writeInt(sfntVersion)
        dos.writeShort(numTables)
        dos.writeShort(searchRange)
        dos.writeShort(entrySelector)
        dos.writeShort(rangeShift)
        dos.write(recordBaos.toByteArray())
        dos.write(dataBaos.toByteArray())
        return out.toByteArray()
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
        var bestScore = -1

        for (i in 0 until numTables) {
            val rec = base + 4 + i * 8
            if (rec + 8 > buf.limit()) break
            val platformId = buf.getShort(rec).toInt() and 0xFFFF
            val encodingId = buf.getShort(rec + 2).toInt() and 0xFFFF
            val subOff = base + buf.getInt(rec + 4)
            if (subOff < base || subOff + 4 > buf.limit()) continue
            val fmt = buf.getShort(subOff).toInt() and 0xFFFF
            val score = when {
                fmt == 4 && platformId == 3 && encodingId == 1 -> 100
                fmt == 4 && platformId == 3 && encodingId == 0 -> 95 // Windows Symbol
                fmt == 4 && (platformId == 3 || platformId == 0) -> 90
                fmt == 6 && platformId == 1 -> 60
                fmt == 0 && platformId == 1 -> 50
                fmt == 0 -> 40
                fmt == 6 -> 35
                else -> -1
            }
            if (score > bestScore) {
                bestScore = score
                bestSub = subOff
                bestFormat = fmt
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
