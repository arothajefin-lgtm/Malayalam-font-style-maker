package com.example.data

data class CharGroup(
    val id: String,
    val jumpTag: String?,
    val title: String,
    val chars: List<String>,
)

object GlyphCatalog {
    val defaultGroups: List<CharGroup> = listOf(
        CharGroup(
            id = "ml_v",
            jumpTag = "മലയാളം",
            title = "സ്വരാക്ഷരങ്ങൾ (Malayalam Vowels)",
            chars = listOf("അ", "ആ", "ഇ", "ഈ", "ഉ", "ഊ", "ഋ", "എ", "ഏ", "ഐ", "ഒ", "ഓ", "ഔ"),
        ),
        CharGroup(
            id = "ml_c",
            jumpTag = null,
            title = "വ്യഞ്ജനങ്ങൾ (Consonants)",
            chars = listOf(
                "ക", "ഖ", "ഗ", "ഘ", "ങ", "ച", "ഛ", "ജ", "ഝ", "ഞ",
                "ട", "ഠ", "ഡ", "ഢ", "ണ", "ത", "ഥ", "ദ", "ധ", "ന",
                "പ", "ഫ", "ബ", "ഭ", "മ", "യ", "ര", "ല", "വ", "ശ",
                "ഷ", "സ", "ഹ", "ള", "ഴ", "റ",
            ),
        ),
        CharGroup(
            id = "ml_p",
            jumpTag = null,
            title = "കൂട്ടക്ഷര ചിഹ്നങ്ങൾ (Conjunct Tails)",
            chars = listOf("്ര", "്യ", "്വ", "്ല"),
        ),
        CharGroup(
            id = "ml_j",
            jumpTag = "കൂട്ടക്ഷരം",
            title = "കൂട്ടക്ഷരങ്ങൾ (Conjuncts)",
            chars = listOf(
                "ക്ക", "ക്യ", "ക്ര", "ക്ല", "ക്വ", "ക്ഷ", "ക്സ", "ഗ്ഗ", "ഗ്യ", "ഗ്ര", "ഗ്ല", "ങ്ങ", "ങ്ക",
                "ച്ച", "ച്ഛ", "ഞ്ച", "ജ്ജ", "ജ്ഞ", "ഞ്ജ", "ഞ്ഞ",
                "ട്ട", "ണ്ട", "ണ്ഡ", "ണ്ണ", "ണ്മ",
                "ത്ത", "ത്ഥ", "ത്യ", "ത്ര", "ത്വ", "ത്ഭ", "ത്സ",
                "ദ്ദ", "ദ്ധ", "ദ്യ", "ദ്ര", "ദ്വ", "ധ്യ", "ധ്ര",
                "ന്ന", "ന്ത", "ന്ദ", "ന്ധ", "ന്മ", "ന്യ",
                "പ്പ", "പ്ര", "പ്ല", "ബ്ബ", "ബ്ദ", "ബ്ര", "ഭ്യ",
                "മ്മ", "മ്പ", "മ്ബ", "മ്ര", "യ്യ", "ര്യ",
                "ല്ല", "ല്യ", "വ്വ", "വ്യ",
                "ശ്ശ", "ശ്ച", "ശ്യ", "ശ്ര", "ശ്ല", "ശ്വ",
                "ഷ്ട", "ഷ്യ", "സ്സ", "സ്ക", "സ്റ്റ", "സ്ത", "സ്ഥ", "സ്ന", "സ്പ", "സ്മ", "സ്യ", "സ്ര", "സ്വ",
                "ള്ള", "റ്റ", "ന്റ", "ഹ്മ", "ഹ്യ", "ഹ്ര",
            ),
        ),
        CharGroup(
            id = "ml_ch",
            jumpTag = null,
            title = "ചില്ലുകൾ (Chillus)",
            chars = listOf("ൺ", "ൻ", "ർ", "ൽ", "ൾ", "ൿ"),
        ),
        CharGroup(
            id = "ml_s",
            jumpTag = "ചിഹ്നങ്ങൾ",
            title = "സ്വരചിഹ്നങ്ങൾ (Malayalam Signs)",
            chars = listOf("ാ", "ി", "ീ", "ു", "ൂ", "ൃ", "െ", "േ", "ൈ", "ൊ", "ോ", "ൗ", "ം", "ഃ", "്"),
        ),
        CharGroup(
            id = "en_u",
            jumpTag = "A–Z",
            title = "English Uppercase (A–Z)",
            chars = ('A'..'Z').map { it.toString() },
        ),
        CharGroup(
            id = "en_l",
            jumpTag = "a–z",
            title = "English Lowercase (a–z)",
            chars = ('a'..'z').map { it.toString() },
        ),
        CharGroup(
            id = "num",
            jumpTag = "123",
            title = "നമ്പറുകൾ (Numbers 0–9)",
            chars = ('0'..'9').map { it.toString() },
        ),
        CharGroup(
            id = "sym",
            jumpTag = "!@#",
            title = "Punctuation & Symbols",
            chars = listOf(".", ",", "!", "?", ":", ";", "-", "+", "=", "(", ")", "\"", "'", "/", "@", "&", "%"),
        ),
    )

    private val smartReuseMap: Map<String, List<String>> = mapOf(
        "ആ" to listOf("അ", "ാ"),
        "ഈ" to listOf("ഇ", "ൗ", "ഊ", "ഔ"),
        "ഊ" to listOf("ഉ", "ൗ", "ഈ", "ഔ"),
        "ഏ" to listOf("എ"),
        "ഐ" to listOf("െ", "എ"),
        "ഓ" to listOf("ഒ", "ാ", "ആ"),
        "ഔ" to listOf("ഒ", "ൗ", "ഈ", "ഊ"),
        "ൗ" to listOf("ഈ", "ഊ", "ഔ"),
        "ൊ" to listOf("െ", "ാ"),
        "ോ" to listOf("േ", "ാ", "ൊ"),
        "േ" to listOf("െ"),
        "ൈ" to listOf("െ"),
        "െ" to listOf("േ", "ൈ", "ൊ"),
        "ാ" to listOf("ആ", "ഓ"),
        "ീ" to listOf("ി", "ൂ"),
        "ി" to listOf("ീ"),
        "ൂ" to listOf("ു", "ീ"),
        "ു" to listOf("ൂ"),
        "ഫ" to listOf("പ"),
        "ഷ" to listOf("പ", "വ"),
        "പ" to listOf("ഫ", "ഷ"),
        "ഖ" to listOf("വ"),
        "വ" to listOf("ഖ"),
        "റ" to listOf("ര"),
        "ര" to listOf("റ"),
        "ഴ" to listOf("ള"),
        "ള" to listOf("ഴ"),
        "ഥ" to listOf("ധ"),
        "ധ" to listOf("ഥ"),
        "ഭ" to listOf("സ"),
        "സ" to listOf("ഭ"),
        "ൺ" to listOf("ണ"),
        "ൻ" to listOf("ന"),
        "ർ" to listOf("ര"),
        "ൽ" to listOf("ല"),
        "ൾ" to listOf("ള"),
        "ൿ" to listOf("ക"),
        "്ര" to listOf("ര"),
        "്യ" to listOf("യ"),
        "്വ" to listOf("വ"),
        "്ല" to listOf("ല"),
        "B" to listOf("P", "R", "D"),
        "P" to listOf("R", "B"),
        "R" to listOf("P", "B"),
        "E" to listOf("F", "L"),
        "F" to listOf("E"),
        "G" to listOf("C", "O"),
        "Q" to listOf("O"),
        "O" to listOf("Q", "C", "0"),
        "M" to listOf("N", "W"),
        "W" to listOf("M", "V"),
        "V" to listOf("W"),
        "K" to listOf("X"),
        "b" to listOf("d", "p", "q", "h", "l"),
        "d" to listOf("b", "a", "o", "g"),
        "p" to listOf("q", "b"),
        "q" to listOf("p", "d", "g"),
        "h" to listOf("n", "m", "b"),
        "n" to listOf("m", "h", "r", "u"),
        "m" to listOf("n"),
        "u" to listOf("n"),
        "i" to listOf("j", "l"),
        "w" to listOf("v"),
        "v" to listOf("w", "y"),
        "c" to listOf("o", "e"),
        "o" to listOf("c", "O", "0"),
    )

    fun getSuggestionsForChar(ch: String): List<String> {
        smartReuseMap[ch]?.let { return it }
        if (ch.length > 1) {
            val tails = listOf("്ര", "്യ", "്വ", "്ല")
            val matchedTail = tails.firstOrNull { ch.endsWith(it) }
            if (matchedTail != null) {
                val base = ch.removeSuffix(matchedTail)
                return buildList {
                    if (base.isNotEmpty()) add(base)
                    add(matchedTail)
                }
            }
            return ch.map { it.toString() }.distinct()
        }
        return emptyList()
    }
}
