package com.example.font

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class ReferencePackInfo(
    val ok: Boolean,
    val fontName: String = "",
    val singles: List<String> = emptyList(),
    val conjuncts: List<String> = emptyList(),
    val suggestedScale: Int = 100,
    val suggestedSpacing: Int = 14,
    val error: String? = null,
)

object TtfInspector {
    private const val VIRAMA = "\u0D4D"

    fun inspect(ttfFile: File): ReferencePackInfo {
        return try {
            val bytes = ttfFile.readBytes()
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
            if (bytes.size < 12) {
                return ReferencePackInfo(ok = false, error = "Invalid font file.")
            }
            val sfntVersion = buf.getInt(0)
            if (sfntVersion == 0x74746366) {
                return ReferencePackInfo(ok = false, error = "TTC collections are not supported; please pick a .ttf or .otf file.")
            }
            val numTables = buf.getShort(4).toInt() and 0xFFFF
            val tables = mutableMapOf<String, IntRange>()
            for (i in 0 until numTables) {
                val recOff = 12 + i * 16
                if (recOff + 16 > bytes.size) break
                val tag = String(bytes, recOff, 4, Charsets.US_ASCII)
                val offset = buf.getInt(recOff + 8)
                val length = buf.getInt(recOff + 12)
                if (offset >= 0 && length >= 0 && offset + length <= bytes.size) {
                    tables[tag] = offset until (offset + length)
                }
            }

            val familyName = readFamilyName(bytes, buf, tables["name"]) ?: ttfFile.nameWithoutExtension
            val upm = readUnitsPerEm(buf, tables["head"]).toFloat().coerceAtLeast(1f)
            val charToGlyph = readCmap(buf, tables["cmap"])
            val glyphToChar = mutableMapOf<Int, String>()
            val mlSingles = mutableListOf<String>()
            val seenSingles = HashSet<String>()

            for ((cp, gid) in charToGlyph) {
                val ch = String(Character.toChars(cp))
                if (!glyphToChar.containsKey(gid)) {
                    glyphToChar[gid] = ch
                }
                if (cp in 0x0D00..0x0D7F && seenSingles.add(ch)) {
                    mlSingles.add(ch)
                }
            }

            val (suggestedScale, suggestedSpacing) = estimateMetrics(
                buf = buf,
                tables = tables,
                upm = upm,
                charToGlyph = charToGlyph,
            )

            val mlConjuncts = readGsubConjuncts(
                buf = buf,
                gsubRange = tables["GSUB"],
                glyphToChar = glyphToChar,
            )

            ReferencePackInfo(
                ok = true,
                fontName = familyName,
                singles = mlSingles,
                conjuncts = mlConjuncts,
                suggestedScale = suggestedScale,
                suggestedSpacing = suggestedSpacing,
            )
        } catch (t: Throwable) {
            ReferencePackInfo(ok = false, error = t.message ?: "Unable to read font file.")
        }
    }

    private fun readFamilyName(bytes: ByteArray, buf: ByteBuffer, range: IntRange?): String? {
        range ?: return null
        val base = range.first
        if (base + 6 > bytes.size) return null
        val count = buf.getShort(base + 2).toInt() and 0xFFFF
        val strStorage = base + (buf.getShort(base + 4).toInt() and 0xFFFF)
        val priorityIds = listOf(16, 1, 4)
        for (targetId in priorityIds) {
            var fallback: String? = null
            for (i in 0 until count) {
                val rec = base + 6 + i * 12
                if (rec + 12 > bytes.size) break
                val platformId = buf.getShort(rec).toInt() and 0xFFFF
                val nameId = buf.getShort(rec + 6).toInt() and 0xFFFF
                if (nameId != targetId) continue
                val len = buf.getShort(rec + 8).toInt() and 0xFFFF
                val off = strStorage + (buf.getShort(rec + 10).toInt() and 0xFFFF)
                if (off < 0 || off + len > bytes.size || len == 0) continue
                val decoded = if (platformId == 3 || platformId == 0) {
                    String(bytes, off, len, Charsets.UTF_16BE).trim()
                } else {
                    String(bytes, off, len, Charsets.ISO_8859_1).trim()
                }
                if (decoded.isNotEmpty()) {
                    if (platformId == 3) return decoded
                    if (fallback == null) fallback = decoded
                }
            }
            if (fallback != null) return fallback
        }
        return null
    }

    private fun readUnitsPerEm(buf: ByteBuffer, range: IntRange?): Int {
        range ?: return 1000
        val base = range.first
        if (base + 20 > buf.limit()) return 1000
        return buf.getShort(base + 18).toInt() and 0xFFFF
    }

    private fun readCmap(buf: ByteBuffer, range: IntRange?): Map<Int, Int> {
        val result = LinkedHashMap<Int, Int>()
        range ?: return result
        val base = range.first
        if (base + 4 > buf.limit()) return result
        val numTables = buf.getShort(base + 2).toInt() and 0xFFFF
        var format4Offset = -1
        var format12Offset = -1

        for (i in 0 until numTables) {
            val rec = base + 4 + i * 8
            if (rec + 8 > buf.limit()) break
            val platformId = buf.getShort(rec).toInt() and 0xFFFF
            val encodingId = buf.getShort(rec + 2).toInt() and 0xFFFF
            val subOffset = base + buf.getInt(rec + 4)
            if (subOffset < base || subOffset + 4 > buf.limit()) continue
            val format = buf.getShort(subOffset).toInt() and 0xFFFF
            if (format == 12 && (platformId == 3 || platformId == 0)) {
                format12Offset = subOffset
            } else if (format == 4 && ((platformId == 3 && encodingId == 1) || platformId == 0)) {
                if (format4Offset == -1 || platformId == 3) format4Offset = subOffset
            }
        }

        if (format12Offset != -1 && format12Offset + 16 <= buf.limit()) {
            val numGroups = buf.getInt(format12Offset + 12)
            for (g in 0 until numGroups) {
                val gOff = format12Offset + 16 + g * 12
                if (gOff + 12 > buf.limit()) break
                val startCp = buf.getInt(gOff)
                val endCp = buf.getInt(gOff + 4)
                val startGid = buf.getInt(gOff + 8)
                val count = (endCp - startCp).coerceAtMost(65536)
                for (k in 0..count) {
                    result[startCp + k] = startGid + k
                }
            }
            if (result.isNotEmpty()) return result
        }

        if (format4Offset != -1 && format4Offset + 14 <= buf.limit()) {
            val segCount = (buf.getShort(format4Offset + 6).toInt() and 0xFFFF) / 2
            val endCodesOff = format4Offset + 14
            val startCodesOff = endCodesOff + segCount * 2 + 2
            val idDeltaOff = startCodesOff + segCount * 2
            val idRangeOff = idDeltaOff + segCount * 2
            for (s in 0 until segCount) {
                if (idRangeOff + s * 2 + 2 > buf.limit()) break
                val endCode = buf.getShort(endCodesOff + s * 2).toInt() and 0xFFFF
                val startCode = buf.getShort(startCodesOff + s * 2).toInt() and 0xFFFF
                if (startCode == 0xFFFF && endCode == 0xFFFF) break
                val idDelta = buf.getShort(idDeltaOff + s * 2).toInt()
                val rangeOffset = buf.getShort(idRangeOff + s * 2).toInt() and 0xFFFF
                for (cp in startCode..endCode) {
                    val gid = if (rangeOffset == 0) {
                        (cp + idDelta) and 0xFFFF
                    } else {
                        val ptr = idRangeOff + s * 2 + rangeOffset + (cp - startCode) * 2
                        if (ptr + 2 <= buf.limit()) {
                            val raw = buf.getShort(ptr).toInt() and 0xFFFF
                            if (raw == 0) 0 else (raw + idDelta) and 0xFFFF
                        } else {
                            0
                        }
                    }
                    if (gid != 0) result[cp] = gid
                }
            }
        }
        return result
    }

    private fun estimateMetrics(
        buf: ByteBuffer,
        tables: Map<String, IntRange>,
        upm: Float,
        charToGlyph: Map<Int, Int>,
    ): Pair<Int, Int> {
        val headRange = tables["head"] ?: return 100 to 14
        val maxpRange = tables["maxp"] ?: return 100 to 14
        val hheaRange = tables["hhea"] ?: return 100 to 14
        val hmtxRange = tables["hmtx"] ?: return 100 to 14
        val locaRange = tables["loca"]
        val glyfRange = tables["glyf"]

        val indexToLocFormat = if (headRange.first + 52 <= buf.limit()) {
            buf.getShort(headRange.first + 50).toInt()
        } else 0
        val numGlyphs = if (maxpRange.first + 6 <= buf.limit()) {
            buf.getShort(maxpRange.first + 4).toInt() and 0xFFFF
        } else 0
        val numberOfHMetrics = if (hheaRange.first + 36 <= buf.limit()) {
            buf.getShort(hheaRange.first + 34).toInt() and 0xFFFF
        } else 0

        fun getAdvanceWidth(gid: Int): Int {
            if (numberOfHMetrics == 0) return 0
            val idx = gid.coerceAtMost(numberOfHMetrics - 1)
            val off = hmtxRange.first + idx * 4
            return if (off + 2 <= buf.limit()) buf.getShort(off).toInt() and 0xFFFF else 0
        }

        fun getGlyphBox(gid: Int): IntArray? {
            if (locaRange == null || glyfRange == null || gid < 0 || gid >= numGlyphs) return null
            val startOff: Int
            val endOff: Int
            if (indexToLocFormat == 0) {
                val p = locaRange.first + gid * 2
                if (p + 4 > buf.limit()) return null
                startOff = (buf.getShort(p).toInt() and 0xFFFF) * 2
                endOff = (buf.getShort(p + 2).toInt() and 0xFFFF) * 2
            } else {
                val p = locaRange.first + gid * 4
                if (p + 8 > buf.limit()) return null
                startOff = buf.getInt(p)
                endOff = buf.getInt(p + 4)
            }
            if (endOff <= startOff) return null
            val gOff = glyfRange.first + startOff
            if (gOff + 10 > buf.limit()) return null
            val xMin = buf.getShort(gOff + 2).toInt()
            val yMin = buf.getShort(gOff + 4).toInt()
            val xMax = buf.getShort(gOff + 6).toInt()
            val yMax = buf.getShort(gOff + 8).toInt()
            return intArrayOf(xMin, yMin, xMax, yMax)
        }

        val sampleChars = listOf("അ", "ക", "മ", "ര", "ന", "ത", "പ")
        var hSum = 0f
        var hCnt = 0
        var sbSum = 0f
        var sbCnt = 0

        for (sc in sampleChars) {
            val cp = sc.codePointAt(0)
            val gid = charToGlyph[cp] ?: continue
            val box = getGlyphBox(gid) ?: continue
            val gh = (box[3] - box[1]) / upm
            if (gh in 0.15f..1.2f) {
                hSum += gh
                hCnt++
            }
            val adv = getAdvanceWidth(gid)
            if (adv > 0) {
                val sb = ((adv - (box[2] - box[0])) / 2f) * (1000f / upm)
                if (sb in -20f..80f) {
                    sbSum += sb
                    sbCnt++
                }
            }
        }

        val avgRatio = if (hCnt > 0) hSum / hCnt else 0.54f
        val scale = ((avgRatio / 0.54f) * 100f).roundToInt().coerceIn(70, 145)
        val spacing = if (sbCnt > 0) (sbSum / sbCnt).roundToInt().coerceIn(-10, 40) else 14
        return scale to spacing
    }

    private fun readGsubConjuncts(
        buf: ByteBuffer,
        gsubRange: IntRange?,
        glyphToChar: Map<Int, String>,
    ): List<String> {
        gsubRange ?: return emptyList()
        val base = gsubRange.first
        if (base + 10 > buf.limit()) return emptyList()
        val lookupListOff = base + (buf.getShort(base + 8).toInt() and 0xFFFF)
        if (lookupListOff + 2 > buf.limit()) return emptyList()

        val lookupCount = buf.getShort(lookupListOff).toInt() and 0xFFFF
        val out = mutableListOf<String>()
        val seen = HashSet<String>()

        for (i in 0 until lookupCount) {
            val ptr = lookupListOff + 2 + i * 2
            if (ptr + 2 > buf.limit()) break
            val lookupOff = lookupListOff + (buf.getShort(ptr).toInt() and 0xFFFF)
            if (lookupOff + 6 > buf.limit()) continue
            val lookupType = buf.getShort(lookupOff).toInt() and 0xFFFF
            val subCount = buf.getShort(lookupOff + 4).toInt() and 0xFFFF

            for (s in 0 until subCount) {
                val subPtr = lookupOff + 6 + s * 2
                if (subPtr + 2 > buf.limit()) break
                var subOff = lookupOff + (buf.getShort(subPtr).toInt() and 0xFFFF)
                var effectiveType = lookupType

                if (lookupType == 7 && subOff + 8 <= buf.limit()) {
                    effectiveType = buf.getShort(subOff + 2).toInt() and 0xFFFF
                    subOff += buf.getInt(subOff + 4)
                }

                if (effectiveType != 4 || subOff + 6 > buf.limit()) continue
                val substFormat = buf.getShort(subOff).toInt() and 0xFFFF
                if (substFormat != 1) continue
                val covOff = subOff + (buf.getShort(subOff + 2).toInt() and 0xFFFF)
                val ligSetCount = buf.getShort(subOff + 4).toInt() and 0xFFFF
                val covGlyphs = readCoverage(buf, covOff)

                for (k in 0 until minOf(ligSetCount, covGlyphs.size)) {
                    val firstChar = glyphToChar[covGlyphs[k]] ?: continue
                    val ligSetPtr = subOff + 6 + k * 2
                    if (ligSetPtr + 2 > buf.limit()) break
                    val ligSetOff = subOff + (buf.getShort(ligSetPtr).toInt() and 0xFFFF)
                    if (ligSetOff + 2 > buf.limit()) continue
                    val ligCount = buf.getShort(ligSetOff).toInt() and 0xFFFF

                    for (l in 0 until ligCount) {
                        val ligPtr = ligSetOff + 2 + l * 2
                        if (ligPtr + 2 > buf.limit()) break
                        val ligOff = ligSetOff + (buf.getShort(ligPtr).toInt() and 0xFFFF)
                        if (ligOff + 4 > buf.limit()) continue
                        val compCount = buf.getShort(ligOff + 2).toInt() and 0xFFFF
                        if (compCount < 2 || ligOff + 4 + (compCount - 1) * 2 > buf.limit()) continue

                        val sb = StringBuilder(firstChar)
                        var valid = true
                        for (c in 0 until compCount - 1) {
                            val gid = buf.getShort(ligOff + 4 + c * 2).toInt() and 0xFFFF
                            val ch = glyphToChar[gid]
                            if (ch == null) {
                                valid = false
                                break
                            }
                            sb.append(ch)
                        }
                        if (!valid) continue
                        val seq = sb.toString()
                        val cpCount = seq.codePointCount(0, seq.length)
                        if (cpCount in 2..6 && seq.contains(VIRAMA) && seen.add(seq)) {
                            out.add(seq)
                        }
                    }
                }
            }
        }
        return out
    }

    private fun readCoverage(buf: ByteBuffer, covOff: Int): List<Int> {
        if (covOff + 4 > buf.limit()) return emptyList()
        val format = buf.getShort(covOff).toInt() and 0xFFFF
        return when (format) {
            1 -> {
                val count = buf.getShort(covOff + 2).toInt() and 0xFFFF
                buildList(count) {
                    for (i in 0 until count) {
                        val p = covOff + 4 + i * 2
                        if (p + 2 > buf.limit()) break
                        add(buf.getShort(p).toInt() and 0xFFFF)
                    }
                }
            }
            2 -> {
                val rangeCount = buf.getShort(covOff + 2).toInt() and 0xFFFF
                buildList {
                    for (i in 0 until rangeCount) {
                        val p = covOff + 4 + i * 6
                        if (p + 6 > buf.limit()) break
                        val start = buf.getShort(p).toInt() and 0xFFFF
                        val end = buf.getShort(p + 2).toInt() and 0xFFFF
                        for (gid in start..end) add(gid)
                    }
                }
            }
            else -> emptyList()
        }
    }
}
