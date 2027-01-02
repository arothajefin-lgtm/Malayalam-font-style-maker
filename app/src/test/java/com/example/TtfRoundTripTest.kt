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
        assertEquals("മലയാളം", LegacyMalayalamMaps.convertLegacyTextToUnicode("adbmjw", LegacyPreset.ML_TT))
        assertEquals("കെ", LegacyMalayalamMaps.convertLegacyTextToUnicode("sI", LegacyPreset.ML_TT))
        assertEquals("കേ", LegacyMalayalamMaps.convertLegacyTextToUnicode("tI", LegacyPreset.ML_TT))
        assertEquals("കൈ", LegacyMalayalamMaps.convertLegacyTextToUnicode("ssI", LegacyPreset.ML_TT))
        assertEquals("കൊ", LegacyMalayalamMaps.convertLegacyTextToUnicode("sIm", LegacyPreset.ML_TT))
        assertEquals("കോ", LegacyMalayalamMaps.convertLegacyTextToUnicode("tIm", LegacyPreset.ML_TT))
        assertEquals("ക്ര", LegacyMalayalamMaps.convertLegacyTextToUnicode("yI", LegacyPreset.ML_TT))
        assertEquals("ക്രെ", LegacyMalayalamMaps.convertLegacyTextToUnicode("syI", LegacyPreset.ML_TT))
        assertEquals("ക്", LegacyMalayalamMaps.convertLegacyTextToUnicode("I}", LegacyPreset.FML))

        assertEquals("adbmjw", LegacyMalayalamMaps.convertUnicodeToLegacyText("മലയാളം", LegacyPreset.ML_TT))
        assertEquals("tIm", LegacyMalayalamMaps.convertUnicodeToLegacyText("കോ", LegacyPreset.ML_TT))
        assertEquals('a'.code, LegacyMalayalamMaps.normalizeLegacyCodePoint(0xF061))
        assertEquals('I'.code, LegacyMalayalamMaps.normalizeLegacyCodePoint(0xF049))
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

            val legacyBuild = TtfCompiler.compileFromPrebuiltGlyphs(
                familyName = "MLTT-Karthika-Mock",
                baseGap = 14,
                fontScale = 1.0f,
                signTight = 26,
                prebuiltGlyphs = listOf("a", "d", "b", "m", "j", "w", "I", "s", "t").map { ch ->
                    PrebuiltGlyphInput(ch, listOf(squareLoop), 600)
                },
                outputTtfFile = legacyTtf,
            )
            assertTrue("Legacy mock TTF build should succeed", legacyBuild.ok)

            val inspection = LegacyFontConverter.inspectLegacyFont(legacyTtf, LegacyPreset.ML_TT)
            assertTrue("Inspection should succeed: ${inspection.error}", inspection.ok)
            assertEquals(9, inspection.mappedSlots.size)

            val conversionTtf = LegacyFontConverter.convertToUnicodeFont(
                sourceFile = legacyTtf,
                isCffOtf = inspection.isCffOtf,
                familyName = "ConvertedUnicodeTest",
                slots = inspection.mappedSlots,
                outputFontFile = unicodeTtf,
            )
            assertTrue("TTF Conversion should succeed: ${conversionTtf.error}", conversionTtf.ok)
            assertEquals(9, conversionTtf.glyphCount)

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
                "Unicode singles should include mapped Malayalam characters",
                inspectedUnicode.singles.containsAll(listOf("മ", "ല", "യ", "ാ", "ള", "ം", "ക", "െ", "േ")),
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
