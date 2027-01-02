package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.font.GlyphCompileInput
import com.example.font.IntPt
import com.example.font.LegacyFontConverter
import com.example.font.LegacyMalayalamMaps
import com.example.font.LegacyPreset
import com.example.font.PrebuiltGlyphInput
import com.example.font.TtfCompiler
import com.example.font.TtfInspector
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TtfRoundTripTest {

    private fun createStrokePng(file: File) {
        val bmp = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply {
            color = Color.BLACK
            strokeWidth = 32f
            style = Paint.Style.STROKE
        }
        c.drawCircle(300f, 340f, 120f, p)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }

    @Test
    fun compileAndInspectMalayalamAndEnglishTtf() = runTest {
        val tempDir = kotlin.io.path.createTempDirectory("lipi_test").toFile()
        try {
            val pngA = File(tempDir, "a.png").also(::createStrokePng)
            val pngKa = File(tempDir, "ka.png").also(::createStrokePng)
            val pngVirama = File(tempDir, "virama.png").also(::createStrokePng)
            val pngKka = File(tempDir, "kka.png").also(::createStrokePng)
            val pngEn = File(tempDir, "A.png").also(::createStrokePng)
            val outTtf = File(tempDir, "LipiTest.ttf")

            val result = TtfCompiler.compile(
                familyName = "LipiTestFont",
                baseGap = 14,
                fontScale = 1.0f,
                signTight = 26,
                inputs = listOf(
                    GlyphCompileInput("അ", pngA, 0, 0),
                    GlyphCompileInput("ക", pngKa, 0, 0),
                    GlyphCompileInput("്", pngVirama, 0, 0),
                    GlyphCompileInput("ക്ക", pngKka, 0, 0),
                    GlyphCompileInput("A", pngEn, 0, 0),
                ),
                outputTtfFile = outTtf,
            )

            assertTrue("Compile should succeed: ${result.error}", result.ok)
            assertTrue("Output TTF should exist", outTtf.exists() && outTtf.length() > 500)
            assertEquals(5, result.glyphCount)
            assertEquals(1, result.conjunctCount)

            val inspected = TtfInspector.inspect(outTtf)
            assertTrue("Inspect should succeed: ${inspected.error}", inspected.ok)
            assertEquals("LipiTestFont", inspected.fontName)
            assertTrue(inspected.singles.containsAll(listOf("അ", "ക", "്")))
            assertTrue("Conjuncts should include ക്ക", inspected.conjuncts.contains("ക്ക"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun legacyAsciiTextConvertsToAndFromUnicode() {
        assertEquals("മലയാളം", LegacyMalayalamMaps.convertLegacyTextToUnicode("aebmfw", LegacyPreset.ML_TT))
        assertEquals("മലയാളം യൂണികോഡ്", LegacyMalayalamMaps.convertLegacyTextToUnicode("aebmfw bqWntImUv", LegacyPreset.ML_TT))
        assertEquals("റ", LegacyMalayalamMaps.convertLegacyTextToUnicode("d", LegacyPreset.ML_TT))
        assertEquals("ഷ", LegacyMalayalamMaps.convertLegacyTextToUnicode("j", LegacyPreset.ML_TT))
        assertEquals("ക്യ", LegacyMalayalamMaps.convertLegacyTextToUnicode("Iy", LegacyPreset.ML_TT))
        assertEquals("ക്വ", LegacyMalayalamMaps.convertLegacyTextToUnicode("Iz", LegacyPreset.ML_TT))
        assertEquals("കെ", LegacyMalayalamMaps.convertLegacyTextToUnicode("sI", LegacyPreset.ML_TT))
        assertEquals("കേ", LegacyMalayalamMaps.convertLegacyTextToUnicode("tI", LegacyPreset.ML_TT))
        assertEquals("കൈ", LegacyMalayalamMaps.convertLegacyTextToUnicode("ssI", LegacyPreset.ML_TT))
        assertEquals("കൊ", LegacyMalayalamMaps.convertLegacyTextToUnicode("sIm", LegacyPreset.ML_TT))
        assertEquals("കോ", LegacyMalayalamMaps.convertLegacyTextToUnicode("tIm", LegacyPreset.ML_TT))
        assertEquals("ക്ര", LegacyMalayalamMaps.convertLegacyTextToUnicode("{I", LegacyPreset.ML_TT))
        assertEquals("ക്രെ", LegacyMalayalamMaps.convertLegacyTextToUnicode("s{I", LegacyPreset.ML_TT))
        assertEquals("ക്", LegacyMalayalamMaps.convertLegacyTextToUnicode("Iv", LegacyPreset.ML_TT))
        assertEquals("ക്", LegacyMalayalamMaps.convertLegacyTextToUnicode("Iv", LegacyPreset.FML))
        assertEquals("ൺൻർൽൾ", LegacyMalayalamMaps.convertLegacyTextToUnicode("\u00AC\u00B3\u00C0\u00C2\u00C4", LegacyPreset.ML_TT))
        assertEquals("ണ്ട", LegacyMalayalamMaps.convertLegacyTextToUnicode("\u00EF", LegacyPreset.ML_TT))
        assertEquals("ണ്ടനു", LegacyMalayalamMaps.convertLegacyTextToUnicode("\u00AD\u00E5", LegacyPreset.FML))
        assertTrue(LegacyMalayalamMaps.fmlMap[0xDB] == null)
        assertEquals("ത്ഭ", LegacyMalayalamMaps.mlttMap[0xDB])

        assertEquals(LegacyPreset.FML, LegacyMalayalamMaps.detectPresetFromNames(listOf("FML-TT-Kaumudi")))
        assertEquals(LegacyPreset.ML_TT, LegacyMalayalamMaps.detectPresetFromNames(listOf("Malayalam-Editor-Urundalipi")))

        assertEquals("aebmfw", LegacyMalayalamMaps.convertUnicodeToLegacyText("മലയാളം", LegacyPreset.ML_TT))
        assertEquals("aebmfw bqWntImUv", LegacyMalayalamMaps.convertUnicodeToLegacyText("മലയാളം യൂണികോഡ്", LegacyPreset.ML_TT))
        assertEquals("{I", LegacyMalayalamMaps.convertUnicodeToLegacyText("ക്ര", LegacyPreset.ML_TT))
        assertEquals("s{I", LegacyMalayalamMaps.convertUnicodeToLegacyText("ക്രെ", LegacyPreset.ML_TT))
        assertEquals("tIm", LegacyMalayalamMaps.convertUnicodeToLegacyText("കോ", LegacyPreset.ML_TT))
        assertEquals('a'.code, LegacyMalayalamMaps.normalizeLegacyCodePoint(0xF061))
        assertEquals('I'.code, LegacyMalayalamMaps.normalizeLegacyCodePoint(0xF049))

        val customJson = """{"k":"ക","z":"ണ്\u200D\u200C","bad":"bad"}"""
        val parsed = LegacyMalayalamMaps.parseCustomJsonMap(customJson)
        assertEquals("ക", parsed['k'.code])
        assertEquals("ൺ", parsed['z'.code])
        assertTrue(!parsed.containsKey('b'.code))
        val exported = LegacyMalayalamMaps.exportMapToJson(parsed)
        assertTrue(exported.contains("\"k\""))
    }

    @Test
    fun legacyTtfConvertsToUnicodeTtfAndOtf() = runTest {
        val tempDir = kotlin.io.path.createTempDirectory("lipi_legacy_test").toFile()
        try {
            val squareLoop = listOf(
                IntPt(100, 100),
                IntPt(100, 500),
                IntPt(500, 500),
                IntPt(500, 100),
            )
            val legacyTtf = File(tempDir, "MLTT_Mock.ttf")
            val unicodeTtf = File(tempDir, "Unicode_Out.ttf")
            val unicodeOtf = File(tempDir, "Unicode_Out.otf")

            val keys = listOf("a", "e", "b", "m", "f", "w", "I", "W", "U", "n", "q", "t", "v", "s", "C", "u", "7")
            val legacyBuild = TtfCompiler.compileFromPrebuiltGlyphs(
                familyName = "MLTT-Karthika-Mock",
                baseGap = 14,
                fontScale = 1.0f,
                signTight = 26,
                prebuiltGlyphs = keys.map { ch -> PrebuiltGlyphInput(ch, listOf(squareLoop), 600) },
                outputTtfFile = legacyTtf,
            )
            assertTrue("Legacy mock TTF build should succeed", legacyBuild.ok)

            val inspection = LegacyFontConverter.inspectLegacyFont(legacyTtf, LegacyPreset.ML_TT)
            assertTrue("Inspection should succeed: ${inspection.error}", inspection.ok)
            assertEquals(keys.size + 1, inspection.mappedSlots.size) // 17 keys + preserved space ' '
            val targetChars = inspection.mappedSlots.map { it.targetUnicodeChar }.toSet()
            assertTrue("Preserved ASCII digit '7' and space ' ' should be mapped", targetChars.containsAll(listOf("7", " ")))

            val conversionTtf = LegacyFontConverter.convertToUnicodeFont(
                sourceFile = legacyTtf,
                isCffOtf = inspection.isCffOtf,
                familyName = "ConvertedUnicodeTest",
                slots = inspection.mappedSlots,
                outputFontFile = unicodeTtf,
            )
            assertTrue("TTF Conversion should succeed: ${conversionTtf.error}", conversionTtf.ok)

            val conversionOtf = LegacyFontConverter.convertToUnicodeFont(
                sourceFile = legacyTtf,
                isCffOtf = inspection.isCffOtf,
                familyName = "ConvertedUnicodeTestOtf",
                slots = inspection.mappedSlots,
                outputFontFile = unicodeOtf,
            )
            assertTrue("OTF Conversion should succeed: ${conversionOtf.error}", conversionOtf.ok)
            assertTrue(unicodeOtf.exists() && unicodeOtf.length() > 500)

            val inspectedUnicode = TtfInspector.inspect(unicodeTtf)
            assertTrue("Unicode inspect should succeed", inspectedUnicode.ok)
            assertEquals("ConvertedUnicodeTest", inspectedUnicode.fontName)
            assertTrue(
                "Unicode singles should include mapped Malayalam characters + COMPOSE vowels (ഈ, ൈ, ൊ, ോ, ൌ)",
                inspectedUnicode.singles.containsAll(
                    listOf("മ", "ല", "യ", "ാ", "ള", "ം", "ക", "ണ", "ഡ", "ി", "ൂ", "േ", "്", "ഈ", "ൈ", "ൊ", "ോ", "ൌ"),
                ),
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun cffOtfConversionIncludesGsubConjunctsAndExtractsLoopsForTtf() = runTest {
        val tempDir = kotlin.io.path.createTempDirectory("lipi_cff_test").toFile()
        try {
            val sourceOtf = File(tempDir, "LegacyCffMock.otf")
            val outOtf = File(tempDir, "ConvertedCff.otf")
            val outTtf = File(tempDir, "ConvertedFromCff.ttf")

            // Build a valid minimal CFF v1.0 table with Type 2 charstrings (square glyph + .notdef)
            fun t2Num(v: Int): ByteArray {
                val n = v + 139
                return if (n in 32..246) byteArrayOf(n.toByte())
                else byteArrayOf(28, ((v shr 8) and 0xFF).toByte(), (v and 0xFF).toByte())
            }
            // Square charstring: 100 100 rmoveto(21) 400 0 rlineto(5) 0 400 -400 0 rlineto(5) endchar(14)
            val squareCs = t2Num(100) + t2Num(100) + byteArrayOf(21) +
                t2Num(400) + t2Num(0) + byteArrayOf(5) +
                t2Num(0) + t2Num(400) + byteArrayOf(5) +
                t2Num(-400) + t2Num(0) + byteArrayOf(5) +
                byteArrayOf(14)
            val emptyCs = byteArrayOf(14)

            fun buildCffIndex(items: List<ByteArray>): ByteArray {
                val out = java.io.ByteArrayOutputStream()
                val d = java.io.DataOutputStream(out)
                d.writeShort(items.size)
                if (items.isEmpty()) return out.toByteArray()
                d.writeByte(2) // offSize = 2
                var off = 1
                d.writeShort(off)
                for (it in items) {
                    off += it.size
                    d.writeShort(off)
                }
                for (it in items) d.write(it)
                return out.toByteArray()
            }

            // GID 0=.notdef, 1=space, 2=I(ക), 3=v(്), 4=e(ല), 5=0xA1(ക്ക), 6='7'
            val charStringsIndex = buildCffIndex(listOf(emptyCs, emptyCs, squareCs, squareCs, squareCs, squareCs, squareCs))
            val nameIndex = buildCffIndex(listOf("MockCff".toByteArray(Charsets.US_ASCII)))
            val strIndex = buildCffIndex(emptyList())
            val gsubrIndex = buildCffIndex(emptyList())

            fun dictInt29(v: Int): ByteArray = byteArrayOf(
                29,
                ((v ushr 24) and 0xFF).toByte(),
                ((v ushr 16) and 0xFF).toByte(),
                ((v ushr 8) and 0xFF).toByte(),
                (v and 0xFF).toByte(),
            )
            // Compute TopDICT offset for CharStrings
            val dummyTopDict = buildCffIndex(listOf(dictInt29(0) + byteArrayOf(17)))
            val charStringsOff = 4 + nameIndex.size + dummyTopDict.size + strIndex.size + gsubrIndex.size
            val topDictIndex = buildCffIndex(listOf(dictInt29(charStringsOff) + byteArrayOf(17)))
            val cffBytes = byteArrayOf(1, 0, 4, 1) + nameIndex + topDictIndex + strIndex + gsubrIndex + charStringsIndex

            val head = ByteArray(54).also {
                val bb = java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.BIG_ENDIAN)
                bb.putInt(0, 0x00010000)
                bb.putShort(18, 1000)
            }
            val maxp = ByteArray(6).also {
                val bb = java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.BIG_ENDIAN)
                bb.putInt(0, 0x00005000)
                bb.putShort(4, 7)
            }
            val hhea = ByteArray(36).also {
                val bb = java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.BIG_ENDIAN)
                bb.putInt(0, 0x00010000)
                bb.putShort(34, 7)
            }
            val hmtx = ByteArray(28).also {
                val bb = java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.BIG_ENDIAN)
                for (g in 0 until 7) bb.putShort(g * 4, 550)
            }
            val cmapSub = ByteArray(262).also {
                val bb = java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.BIG_ENDIAN)
                bb.putShort(0, 0)
                bb.putShort(2, 262)
                it[6 + 0x20] = 1 // space
                it[6 + 0x49] = 2 // 'I' -> ക
                it[6 + 0x76] = 3 // 'v' -> ്
                it[6 + 0x65] = 4 // 'e' -> ല
                it[6 + 0xA1] = 5 // 0xA1 -> ക്ക
                it[6 + 0x37] = 6 // '7' -> preserved ASCII digit
            }
            val cmap = ByteArray(12 + cmapSub.size).also {
                val bb = java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.BIG_ENDIAN)
                bb.putShort(0, 0)
                bb.putShort(2, 1)
                bb.putShort(4, 1)
                bb.putShort(6, 0)
                bb.putInt(8, 12)
                System.arraycopy(cmapSub, 0, it, 12, cmapSub.size)
            }
            val tables = linkedMapOf(
                "CFF " to cffBytes,
                "cmap" to cmap,
                "head" to head,
                "hhea" to hhea,
                "hmtx" to hmtx,
                "maxp" to maxp,
            )
            val sfntOut = java.io.ByteArrayOutputStream()
            val dos = java.io.DataOutputStream(sfntOut)
            dos.writeInt(0x4F54544F) // OTTO
            dos.writeShort(tables.size)
            dos.writeShort(64)
            dos.writeShort(2)
            dos.writeShort(tables.size * 16 - 64)
            var off = 12 + tables.size * 16
            val dataOut = java.io.ByteArrayOutputStream()
            for ((tag, bytes) in tables.entries.sortedBy { it.key }) {
                dos.write(tag.toByteArray(Charsets.US_ASCII))
                dos.writeInt(0)
                dos.writeInt(off)
                dos.writeInt(bytes.size)
                dataOut.write(bytes)
                val pad = (4 - bytes.size % 4) % 4
                repeat(pad) { dataOut.write(0) }
                off += bytes.size + pad
            }
            dos.write(dataOut.toByteArray())
            sourceOtf.writeBytes(sfntOut.toByteArray())

            val inspection = LegacyFontConverter.inspectLegacyFont(sourceOtf, LegacyPreset.ML_TT)
            assertTrue("CFF inspection should succeed: ${inspection.error}", inspection.ok)
            assertTrue("Should detect CFF OTF", inspection.isCffOtf)
            assertEquals(6, inspection.mappedSlots.size) // space, ക, ്, ല, ക്ക, 7
            assertTrue(
                "CFF outline extraction should populate loops for Studio & TTF",
                inspection.mappedSlots.first { it.targetUnicodeChar == "ക" }.loops.isNotEmpty(),
            )

            val resOtf = LegacyFontConverter.convertToUnicodeFont(
                sourceFile = sourceOtf,
                isCffOtf = true,
                familyName = "UrundaUnicode",
                slots = inspection.mappedSlots,
                outputFontFile = outOtf,
            )
            assertTrue("CFF OTF conversion should succeed: ${resOtf.error}", resOtf.ok)
            assertEquals(1, resOtf.conjunctCount)

            val inspectedOtf = TtfInspector.inspect(outOtf)
            assertTrue("Converted CFF OTF inspect should succeed: ${inspectedOtf.error}", inspectedOtf.ok)
            assertEquals("UrundaUnicode", inspectedOtf.fontName)
            assertTrue("Singles should include ക, ്, ല", inspectedOtf.singles.containsAll(listOf("ക", "്", "ല")))
            assertTrue("GSUB conjuncts in OTF should include ക്ക", inspectedOtf.conjuncts.contains("ക്ക"))

            val resTtf = LegacyFontConverter.convertToUnicodeFont(
                sourceFile = sourceOtf,
                isCffOtf = true,
                familyName = "UrundaUnicodeTtf",
                slots = inspection.mappedSlots,
                outputFontFile = outTtf,
            )
            assertTrue("CFF-to-TTF conversion should succeed: ${resTtf.error}", resTtf.ok)
            val inspectedTtf = TtfInspector.inspect(outTtf)
            assertTrue("Converted TTF inspect should succeed", inspectedTtf.ok)
            assertTrue("TTF should include ക്ക conjunct", inspectedTtf.conjuncts.contains("ക്ക"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
