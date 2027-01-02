package com.example.font

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

enum class LegacyPreset(val title: String, val subtitle: String) {
    ML_TT("ML-TT (Urundalipi / Karthika)", "Standard ML-TT ASCII encoding"),
    FML("FML (Indulekha / Kaumudi)", "Classic FML DTP encoding"),
}

object LegacyMalayalamMaps {

    // Windows-1252 (0x80..0x9F) -> Unicode char (used both for normalizing inputs and encoding JSON keys)
    private val win1252ToByte: Map<Char, Int> = mapOf(
        '\u20AC' to 0x80, '\u201A' to 0x82, '\u0192' to 0x83, '\u201E' to 0x84,
        '\u2026' to 0x85, '\u2020' to 0x86, '\u2021' to 0x87, '\u02C6' to 0x88,
        '\u2030' to 0x89, '\u0160' to 0x8A, '\u2039' to 0x8B, '\u0152' to 0x8C,
        '\u017D' to 0x8E, '\u2018' to 0x91, '\u2019' to 0x92, '\u201C' to 0x93,
        '\u201D' to 0x94, '\u2022' to 0x95, '\u2013' to 0x96, '\u2014' to 0x97,
        '\u02DC' to 0x98, '\u2122' to 0x99, '\u0161' to 0x9A, '\u203A' to 0x9B,
        '\u0153' to 0x9C, '\u017E' to 0x9E, '\u0178' to 0x9F,
    )

    private val byteToWin1252: Map<Int, Char> = win1252ToByte.entries.associate { (ch, b) -> b to ch }

    // Signs and vowels built from two legacy pieces when missing in the source font
    val composeRules: LinkedHashMap<String, String> = linkedMapOf(
        "ഈ" to "ഇൗ",
        "ഊ" to "ഉൗ",
        "ഐ" to "െഎ",
        "ഓ" to "ഒാ",
        "ഔ" to "ഒൗ",
        "ൈ" to "െെ",
        "ൊ" to "ൊ",
        "ോ" to "ോ",
        "ൌ" to "ൌ",
    )

    val chilluZwjPairs: List<Pair<String, String>> = listOf(
        "ണ" to "ൺ",
        "ന" to "ൻ",
        "ര" to "ർ",
        "ല" to "ൽ",
        "ള" to "ൾ",
    )

    // Standard ML-TT style layout (tested with Malayalam-Editor-Urundalipi)
    val mlttMap: Map<Int, String> = buildMap {
        val vowels = "അആഇഉഋഎഏഒ"
        "ABCDEFGH".forEachIndexed { idx, ch -> put(ch.code, vowels[idx].toString()) }

        val consonants = "കഖഗഘങചഛജഝഞടഠഡഢണതഥദധനപഫബഭമയരറലളഴവശഷസഹ"
        "IJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijkl".forEachIndexed { idx, ch ->
            put(ch.code, consonants[idx].toString())
        }

        val signs = intArrayOf(
            0x0D3E, 0x0D3F, 0x0D40, 0x0D41, 0x0D42, 0x0D43,
            0x0D46, 0x0D47, 0x0D57, 0x0D4D, 0x0D02, 0x0D03,
        )
        "mnopqrstuvwx".forEachIndexed { idx, ch -> put(ch.code, signs[idx].toChar().toString()) }

        put('y'.code, "്യ")
        put('z'.code, "്വ")
        put('{'.code, "്ര")
        put(0xAC, "ൺ") // ¬
        put(0xB3, "ൻ") // ³
        put(0xC0, "ർ") // À
        put(0xC2, "ൽ") // Â
        put(0xC4, "ൾ") // Ä

        val codes = buildList {
            for (c in 0xA1..0xAB) add(c)
            for (c in 0xAE..0xB2) add(c)
            for (c in 0xB4..0xBF) add(c)
            add(0xC1)
            add(0xC3)
            for (c in 0xC5..0xE3) add(c)
            add(0xEF)
        }
        val words = (
            "ക്ക ക്ല ക്ഷ ഗ്ഗ ഗ്ല ങ്ക ങ്ങ ച്ച ഞ്ച ഞ്ഞ ട്ട ണ്ണ ത്ത ത്ഥ ദ്ദ ദ്ധ ന്ത ന്ദ ന്ന ന്മ പ്പ പ്ല ബ്ബ ബ്ല മ്പ മ്മ മ്ല യ്യ റ്റ ല്ല " +
                "ള്ള വ്വ ശ്ല ശ്ശ സ്ല സ്സ ഹ്ല സ്റ്റ ഡ്ഡ ക്ട ബ്ധ ബ്ദ ച്ഛ ഹ്മ ഹ്ന ന്ധ ത്സ ജ്ജ ണ്മ സ്ഥ ന്ഥ ജ്ഞ ത്ഭ ഗ്മ ശ്ച ണ്ഡ ത്മ ക്ത ഗ്ന ന്റ ഷ്ട ണ്ട"
            ).split(" ")
        require(codes.size == words.size)
        codes.forEachIndexed { idx, code -> put(code, words[idx]) }
    }

    // FML (Indulekha / Kaumudi) differs from ML-TT in a few high-byte keys
    val fmlMap: Map<Int, String> = (mlttMap - 0xDB) + mapOf(
        0xAD to "ണ്ട",
        0xE5 to "നു",
    )

    fun mapForPreset(preset: LegacyPreset): Map<Int, String> = when (preset) {
        LegacyPreset.ML_TT -> mlttMap
        LegacyPreset.FML -> fmlMap
    }

    fun detectPresetFromNames(names: List<String>): LegacyPreset {
        val hasFml = names.any { raw ->
            val norm = raw.lowercase().filter { it.isLetterOrDigit() }
            norm.contains("fml")
        }
        return if (hasFml) LegacyPreset.FML else LegacyPreset.ML_TT
    }

    fun normalizeLegacyCodePoint(cp: Int): Int {
        if (cp in 0xF000..0xF0FF) return cp and 0xFF
        if (cp in 0..255) return cp
        return win1252ToByte[cp.toChar()] ?: cp
    }

    /**
     * Parses a JSON mapping file (single-char key -> Unicode Malayalam value) matching
     * the Python converter's clean() logic.
     */
    fun parseCustomJsonMap(jsonText: String): Map<Int, String> {
        val obj = JSONObject(jsonText)
        val out = LinkedHashMap<Int, String>()
        val cp1252 = Charset.forName("windows-1252")
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.length != 1) continue
            var v = obj.optString(k, "")
            if (v.isEmpty()) continue
            v = v.replace("\u200C", "")
            for ((c, ch) in chilluZwjPairs + ("ക" to "ൿ")) {
                v = v.replace("${c}്\u200D", ch)
            }
            if (v.isNotEmpty() && v != k) {
                val rawCp = k[0].code
                val normalizedCp = normalizeLegacyCodePoint(rawCp)
                out[normalizedCp] = v
                // Also support cp1252 byte fallback when key is a Unicode punctuation char
                val encoded = encodeSingleCp1252(cp1252, k[0])
                if (encoded != null && !out.containsKey(encoded)) {
                    out[encoded] = v
                }
            }
        }
        return out
    }

    private fun encodeSingleCp1252(cp1252: Charset, ch: Char): Int? {
        return try {
            val encoder = cp1252.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val bb: ByteBuffer = encoder.encode(CharBuffer.wrap(charArrayOf(ch)))
            if (bb.remaining() == 1) bb.get().toInt() and 0xFF else null
        } catch (_: Throwable) {
            null
        }
    }

    fun exportMapToJson(map: Map<Int, String>): String {
        val obj = JSONObject()
        for ((cp, value) in map.entries.sortedBy { it.key }) {
            val keyChar = byteToWin1252[cp] ?: cp.toChar()
            obj.put(keyChar.toString(), value)
        }
        return obj.toString(2)
    }

    /**
     * Converts ML-TT / FML ASCII-encoded Malayalam text into properly reordered Unicode Malayalam.
     */
    fun convertLegacyTextToUnicode(
        input: String,
        preset: LegacyPreset,
        customMap: Map<Int, String>? = null,
    ): String {
        if (input.isEmpty()) return ""
        val map = customMap ?: mapForPreset(preset)
        val tokens = ArrayList<String>(input.length)

        for (ch in input) {
            val code = normalizeLegacyCodePoint(ch.code)
            val mapped = map[code]
            tokens += mapped ?: ch.toString()
        }

        // Visual reordering pass for pre-base ്ര ('{'), െ, േ, ൈ, and compound vowels
        val out = StringBuilder(input.length * 2)
        var i = 0
        while (i < tokens.size) {
            val cur = tokens[i]

            // Handle pre-base െ / േ / ൈ
            if ((cur == "െ" || cur == "േ" || cur == "ൈ") && i + 1 < tokens.size) {
                if (cur == "െ" && tokens[i + 1] == "െ" && i + 2 < tokens.size) {
                    val baseCluster = collectCluster(tokens, i + 2)
                    out.append(baseCluster.first).append("ൈ")
                    i += 2 + baseCluster.second
                    continue
                }
                if (cur == "െ" && tokens[i + 1] == "എ") {
                    out.append("ഐ")
                    i += 2
                    continue
                }
                val baseCluster = collectCluster(tokens, i + 1)
                val nextIdx = i + 1 + baseCluster.second
                if (cur != "ൈ" && nextIdx < tokens.size && tokens[nextIdx] == "ാ") {
                    out.append(baseCluster.first).append(if (cur == "െ") "ൊ" else "ോ")
                    i = nextIdx + 1
                    continue
                }
                if (cur == "െ" && nextIdx < tokens.size && tokens[nextIdx] == "ൗ") {
                    out.append(baseCluster.first).append("ൌ")
                    i = nextIdx + 1
                    continue
                }
                out.append(baseCluster.first).append(cur)
                i = nextIdx
                continue
            }

            // Handle pre-base ്ര ('{') -> <consonant> + ് + ര
            if (cur == "്ര" && i + 1 < tokens.size) {
                val baseCluster = collectCluster(tokens, i + 1)
                out.append(baseCluster.first).append("്ര")
                i += 1 + baseCluster.second
                continue
            }

            // Compound vowels: ഇ + ൗ = ഈ, ഉ + ൗ = ഊ, ഒ + ാ = ഓ, ഒ + ൗ = ഔ
            if (cur == "ഇ" && i + 1 < tokens.size && tokens[i + 1] == "ൗ") {
                out.append("ഈ"); i += 2; continue
            }
            if (cur == "ഉ" && i + 1 < tokens.size && tokens[i + 1] == "ൗ") {
                out.append("ഊ"); i += 2; continue
            }
            if (cur == "ഒ" && i + 1 < tokens.size && tokens[i + 1] == "ാ") {
                out.append("ഓ"); i += 2; continue
            }
            if (cur == "ഒ" && i + 1 < tokens.size && tokens[i + 1] == "ൗ") {
                out.append("ഔ"); i += 2; continue
            }

            out.append(cur)
            i++
        }
        return out.toString()
    }

    private fun collectCluster(tokens: List<String>, startIdx: Int): Pair<String, Int> {
        if (startIdx >= tokens.size) return "" to 0
        var idx = startIdx
        val sb = StringBuilder()
        // If pre-base '്ര' appears right after െ/േ, e.g. 's{I' -> 'ക്രെ'
        if (tokens[idx] == "്ര" && idx + 1 < tokens.size) {
            sb.append(tokens[idx + 1]).append("്ര")
            idx += 2
        } else {
            sb.append(tokens[idx])
            idx += 1
        }
        while (idx < tokens.size && tokens[idx] in setOf("്യ", "്വ", "്ല")) {
            sb.append(tokens[idx])
            idx++
        }
        return sb.toString() to (idx - startIdx)
    }

    /**
     * Converts Unicode Malayalam text back to ML-TT / FML ASCII string.
     */
    fun convertUnicodeToLegacyText(
        unicode: String,
        preset: LegacyPreset,
        customMap: Map<Int, String>? = null,
    ): String {
        if (unicode.isEmpty()) return ""
        val reverseMap = HashMap<String, Char>()
        for ((cp, uni) in (customMap ?: mapForPreset(preset))) {
            if (!reverseMap.containsKey(uni) && cp in 32..255) {
                reverseMap[uni] = cp.toChar()
            }
        }
        val expanded = unicode
            .replace("ഈ", "ഇൗ")
            .replace("ഊ", "ഉൗ")
            .replace("ഐ", "െഎ")
            .replace("ഓ", "ഒാ")
            .replace("ഔ", "ഒൗ")
            .replace("ൊ", "ൊ")
            .replace("ോ", "ോ")
            .replace("ൌ", "ൌ")

        val out = StringBuilder()
        var i = 0
        val sortedConjuncts = reverseMap.keys
            .filter { it.length > 1 && it != "്ര" }
            .sortedByDescending { it.length }
        while (i < expanded.length) {
            val matchedConj = sortedConjuncts.firstOrNull { expanded.startsWith(it, i) }
            if (matchedConj != null) {
                if (i + matchedConj.length < expanded.length) {
                    val nextCh = expanded[i + matchedConj.length].toString()
                    if (nextCh == "െ" || nextCh == "േ" || nextCh == "ൈ") {
                        if (nextCh == "ൈ") out.append("ss") else out.append(reverseMap[nextCh] ?: nextCh)
                        out.append(reverseMap[matchedConj])
                        i += matchedConj.length + 1
                        continue
                    }
                }
                out.append(reverseMap[matchedConj])
                i += matchedConj.length
                continue
            }
            val chStr = expanded[i].toString()
            // Handle <consonant> + '്ര' (+ optional pre-base vowel sign) -> pre-base '{'
            if (expanded.startsWith("്ര", i + 1) && reverseMap.containsKey("്ര")) {
                val raGlyph = reverseMap["്ര"]!!
                val baseGlyph = reverseMap[chStr] ?: chStr
                if (i + 3 < expanded.length) {
                    val nextSign = expanded[i + 3].toString()
                    if (nextSign == "െ" || nextSign == "േ" || nextSign == "ൈ") {
                        if (nextSign == "ൈ") out.append("ss") else out.append(reverseMap[nextSign] ?: nextSign)
                        out.append(raGlyph).append(baseGlyph)
                        i += 4
                        continue
                    }
                }
                out.append(raGlyph).append(baseGlyph)
                i += 3
                continue
            }
            if (i + 1 < expanded.length) {
                val nextStr = expanded[i + 1].toString()
                if (nextStr == "െ" || nextStr == "േ" || nextStr == "ൈ") {
                    if (nextStr == "ൈ") out.append("ss") else out.append(reverseMap[nextStr] ?: nextStr)
                    out.append(reverseMap[chStr] ?: chStr)
                    i += 2
                    continue
                }
            }
            out.append(reverseMap[chStr] ?: chStr)
            i++
        }
        return out.toString()
    }
}
