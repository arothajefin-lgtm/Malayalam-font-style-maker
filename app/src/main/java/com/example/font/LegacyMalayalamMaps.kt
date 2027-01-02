package com.example.font

enum class LegacyPreset(val title: String, val subtitle: String) {
    ML_TT("ML-TT (Karthika / Revathi)", "Standard ML-TT ASCII encoding"),
    FML("FML (Indulekha / Leela)", "Classic FML DTP encoding"),
}

object LegacyMalayalamMaps {

    // Windows-1252 (0x80..0x9F) -> Latin-1 byte equivalent
    private val win1252ToByte: Map<Char, Int> = mapOf(
        '\u20AC' to 0x80, '\u201A' to 0x82, '\u0192' to 0x83, '\u201E' to 0x84,
        '\u2026' to 0x85, '\u2020' to 0x86, '\u2021' to 0x87, '\u02C6' to 0x88,
        '\u2030' to 0x89, '\u0160' to 0x8A, '\u2039' to 0x8B, '\u0152' to 0x8C,
        '\u017D' to 0x8E, '\u2018' to 0x91, '\u2019' to 0x92, '\u201C' to 0x93,
        '\u201D' to 0x94, '\u2022' to 0x95, '\u2013' to 0x96, '\u2014' to 0x97,
        '\u02DC' to 0x98, '\u2122' to 0x99, '\u0161' to 0x9A, '\u203A' to 0x9B,
        '\u0153' to 0x9C, '\u017E' to 0x9E, '\u0178' to 0x9F,
    )

    // Standard ML-TT (Karthika / Revathi / Ambili / Nandini) codepoint (0..255) -> Unicode Malayalam
    val mlttMap: Map<Int, String> = mapOf(
        // Vowels
        'A'.code to "അ", 'B'.code to "ആ", 'C'.code to "ഇ", 'D'.code to "ഉ",
        'E'.code to "ഋ", 'F'.code to "എ", 'G'.code to "ഏ", 'H'.code to "ഒ",
        // Consonants
        'I'.code to "ക", 'J'.code to "ഖ", 'K'.code to "ഗ", 'L'.code to "ഘ", 'M'.code to "ങ",
        'N'.code to "ച", 'O'.code to "ഛ", 'P'.code to "ജ", 'Q'.code to "ഝ", 'R'.code to "ഞ",
        'S'.code to "ട", 'T'.code to "ഠ", 'U'.code to "ഡ", 'V'.code to "ഢ", 'W'.code to "ണ",
        'X'.code to "ത", 'Y'.code to "ഥ", 'Z'.code to "ദ", '['.code to "ധ", '\\'.code to "ന",
        ']'.code to "പ", '^'.code to "ഫ", '_'.code to "ബ", '`'.code to "ഭ", 'a'.code to "മ",
        'b'.code to "യ", 'c'.code to "ര", 'd'.code to "ല", 'e'.code to "വ", 'f'.code to "ശ",
        'g'.code to "ഷ", 'h'.code to "സ", 'i'.code to "ഹ", 'j'.code to "ള", 'k'.code to "ഴ",
        'l'.code to "റ",
        // Vowel signs & modifiers
        'm'.code to "ാ", 'n'.code to "ി", 'o'.code to "ീ", 'p'.code to "ു",
        'q'.code to "ൂ", 'r'.code to "ൃ", 's'.code to "െ", 't'.code to "േ",
        'u'.code to "ൗ", 'v'.code to "്യ", 'w'.code to "ം", 'x'.code to "ഃ",
        'y'.code to "്ര", 'z'.code to "്വ", '{'.code to "്", '|'.code to "്ല",
        // High-byte Conjuncts & Chillus (ML-TT standard)
        0xA1 to "ക്ക", 0xA2 to "ങ്ക", 0xA3 to "ച്ച", 0xA4 to "ഞ്ച", 0xA5 to "ഞ്ഞ",
        0xA6 to "ട്ട", 0xA7 to "ണ്ട", 0xA8 to "ണ്ണ", 0xA9 to "ത്ത", 0xAA to "ന്ത",
        0xAB to "ന്ദ", 0xAC to "ന്ന", 0xAD to "പ്പ", 0xAE to "പ്പ", 0xAF to "മ്പ",
        0xB0 to "മ്മ", 0xB1 to "യ്യ", 0xB2 to "ല്ല", 0xB3 to "ള്ള", 0xB4 to "വ്വ",
        0xB5 to "റ്റ", 0xB6 to "ൻ", 0xB7 to "ർ", 0xB8 to "ൽ", 0xB9 to "ൾ",
        0xBA to "ൺ", 0xBB to "ൿ", 0xBC to "ങ്ങ", 0xBD to "ജ്ജ", 0xBE to "ദ്ധ",
        0xBF to "ബ്ബ", 0xC0 to "ക്ഷ", 0xC1 to "ജ്ഞ", 0xC2 to "ത്ഭ", 0xC3 to "ത്മ",
        0xC4 to "ത്സ", 0xC5 to "ന്ധ", 0xC6 to "ന്മ", 0xC7 to "പ്ര", 0xC8 to "സ്റ്റ",
        0xC9 to "സ്ത", 0xCA to "സ്ഥ", 0xCB to "ഹ്മ", 0xCC to "ന്റ", 0xCD to "ക്ര",
        0xCE to "ഗ്ര", 0xCF to "ത്ര", 0xD0 to "ദ്ര", 0xD1 to "ഭ്ര", 0xD2 to "ശ്ര",
        0xD3 to "സ്വ", 0xD4 to "ശ്ച", 0xD5 to "ഷ്ട", 0xD6 to "ണ്ട", 0xD7 to "ക്ത",
        0xD8 to "ക്ല", 0xD9 to "ഗ്ല", 0xDA to "പ്ല", 0xDB to "ശ്ല", 0xDC to "ന്ദ",
        0xDD to "ച്ഛ", 0xDE to "ദ്യ", 0xDF to "ത്യ",
        // Numbers & basic punctuation
        '0'.code to "0", '1'.code to "1", '2'.code to "2", '3'.code to "3", '4'.code to "4",
        '5'.code to "5", '6'.code to "6", '7'.code to "7", '8'.code to "8", '9'.code to "9",
        '.'.code to ".", ','.code to ",", '!'.code to "!", '?'.code to "?",
        ':'.code to ":", ';'.code to ";", '-'.code to "-", '('.code to "(", ')'.code to ")",
    )

    // FML (Indulekha / Leela) differences overlay on ML-TT
    val fmlMap: Map<Int, String> = mlttMap + mapOf(
        0x7D to "്", '}' .code to "്",
        0xA1 to "ക്ക", 0xA2 to "ക്ല", 0xA3 to "ക്ഷ", 0xA4 to "ങ്ക", 0xA5 to "ങ്ങ",
        0xA6 to "ച്ച", 0xA7 to "ജ്ജ", 0xA8 to "ജ്ഞ", 0xA9 to "ഞ്ച", 0xAA to "ഞ്ഞ",
        0xAB to "ട്ട", 0xAC to "ണ്ട", 0xAE to "ണ്ണ", 0xAF to "ത്ത",
        0xB0 to "ത്ഥ", 0xB1 to "ദ്ദ", 0xB2 to "ദ്ധ", 0xB3 to "ന്ത", 0xB4 to "ന്ദ",
        0xB5 to "ന്ന", 0xB6 to "ന്മ", 0xB7 to "പ്പ", 0xB8 to "ബ്ബ", 0xB9 to "മ്പ",
        0xBA to "മ്മ", 0xBB to "യ്യ", 0xBC to "ല്ല", 0xBD to "വ്വ", 0xBE to "ശ്ശ",
        0xBF to "ള്ള", 0xC0 to "റ്റ", 0xC1 to "ൻ", 0xC2 to "ർ", 0xC3 to "ൽ",
        0xC4 to "ൾ", 0xC5 to "ൺ", 0xC6 to "ൿ", 0xC7 to "ന്റ",
    )

    fun mapForPreset(preset: LegacyPreset): Map<Int, String> = when (preset) {
        LegacyPreset.ML_TT -> mlttMap
        LegacyPreset.FML -> fmlMap
    }

    fun normalizeLegacyCodePoint(cp: Int): Int {
        if (cp in 0xF000..0xF0FF) return cp and 0xFF
        if (cp in 0..255) return cp
        return win1252ToByte[cp.toChar()] ?: cp
    }

    /**
     * Converts ML-TT / FML ASCII-encoded Malayalam text into properly reordered Unicode Malayalam.
     */
    fun convertLegacyTextToUnicode(input: String, preset: LegacyPreset): String {
        if (input.isEmpty()) return ""
        val map = mapForPreset(preset)
        val tokens = ArrayList<String>(input.length)

        for (ch in input) {
            val code = normalizeLegacyCodePoint(ch.code)
            val mapped = map[code]
            tokens += mapped ?: ch.toString()
        }

        // Visual reordering pass for pre-base ്ര ('്ര'), െ, േ, ൈ, and compound vowels
        val out = StringBuilder(input.length * 2)
        var i = 0
        while (i < tokens.size) {
            val cur = tokens[i]

            // Handle pre-base െ / േ / ൈ
            if ((cur == "െ" || cur == "േ") && i + 1 < tokens.size) {
                // Check double െ + െ = ൈ
                if (cur == "െ" && tokens[i + 1] == "െ" && i + 2 < tokens.size) {
                    val baseCluster = collectCluster(tokens, i + 2)
                    out.append(baseCluster.first).append("ൈ")
                    i += 2 + baseCluster.second
                    continue
                }
                // Check െ + എ = ഐ
                if (cur == "െ" && tokens[i + 1] == "എ") {
                    out.append("ഐ")
                    i += 2
                    continue
                }
                val baseCluster = collectCluster(tokens, i + 1)
                val nextIdx = i + 1 + baseCluster.second
                if (nextIdx < tokens.size && tokens[nextIdx] == "ാ") {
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

            // Handle pre-base ്ര (y) -> <consonant> + ് + ര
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
        // If pre-base '്ര' appears right after െ/േ, e.g. 'syI' -> 'ക്രെ'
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
    fun convertUnicodeToLegacyText(unicode: String, preset: LegacyPreset): String {
        if (unicode.isEmpty()) return ""
        val reverseMap = HashMap<String, Char>()
        for ((cp, uni) in mapForPreset(preset)) {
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
        val sortedConjuncts = reverseMap.keys.filter { it.length > 1 }.sortedByDescending { it.length }
        while (i < expanded.length) {
            val matchedConj = sortedConjuncts.firstOrNull { expanded.startsWith(it, i) }
            if (matchedConj != null) {
                // Handle pre-base sign reordering before emitting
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
