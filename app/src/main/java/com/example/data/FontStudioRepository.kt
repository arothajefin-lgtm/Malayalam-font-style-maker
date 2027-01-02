package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.example.font.CompileResult
import com.example.font.GlyphCompileInput
import com.example.font.LegacyFontConverter
import com.example.font.LegacyFontInspection
import com.example.font.LegacyPreset
import com.example.font.LegacySlotMapping
import com.example.font.ReferencePackInfo
import com.example.font.TtfCompiler
import com.example.font.TtfInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class FontStudioRepository(private val context: Context) {
    private val dao = AppDatabase.getInstance(context).glyphDao()
    private val prefs = StudioPreferences(context)

    private val glyphsDir: File
        get() = File(context.filesDir, "glyphs").apply { if (!exists()) mkdirs() }

    private val buildDir: File
        get() = File(context.cacheDir, "fonts").apply { if (!exists()) mkdirs() }

    val allGlyphsFlow: Flow<List<GlyphEntity>> = dao.observeAllGlyphs()
    val prefsFlow: Flow<StudioPrefs> = prefs.prefsFlow

    private fun fileNameForChar(ch: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(ch.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return "g_$hex.png"
    }

    suspend fun loadGlyphBitmap(ch: String): Bitmap? = withContext(Dispatchers.IO) {
        val entity = dao.getGlyph(ch) ?: return@withContext null
        val file = File(glyphsDir, entity.pngFileName)
        if (!file.exists()) return@withContext null
        BitmapFactory.decodeFile(file.absolutePath)?.copy(Bitmap.Config.ARGB_8888, true)
    }

    suspend fun saveGlyphBitmap(
        ch: String,
        bitmap: Bitmap,
        lsb: Int,
        rsb: Int,
        isCustom: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        val hasInk = bitmapHasInk(bitmap, threshold = 128)
        val existing = dao.getGlyph(ch)
        if (!hasInk) {
            if (existing != null) {
                File(glyphsDir, existing.pngFileName).delete()
                dao.deleteGlyph(ch)
            }
            return@withContext false
        }

        val fileName = existing?.pngFileName ?: fileNameForChar(ch)
        val file = File(glyphsDir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        dao.upsertGlyph(
            GlyphEntity(
                character = ch,
                pngFileName = fileName,
                hasInk = true,
                lsb = lsb,
                rsb = rsb,
                isCustom = existing?.isCustom ?: isCustom,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        true
    }

    suspend fun updateGlyphBearings(ch: String, lsb: Int, rsb: Int) = withContext(Dispatchers.IO) {
        val existing = dao.getGlyph(ch) ?: return@withContext
        dao.upsertGlyph(existing.copy(lsb = lsb, rsb = rsb))
    }

    suspend fun clearAllGlyphs() = withContext(Dispatchers.IO) {
        dao.deleteAllGlyphs()
        glyphsDir.listFiles()?.forEach { it.delete() }
        buildDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun updateFontSettings(
        fontName: String? = null,
        globalScale: Int? = null,
        globalSpacing: Int? = null,
        signTight: Int? = null,
    ) = prefs.updateFontSettings(fontName, globalScale, globalSpacing, signTight)

    suspend fun updateBrushSettings(
        brushSize: Int? = null,
        smoothLevel: Int? = null,
        nibAngle: Int? = null,
    ) = prefs.updateBrushSettings(brushSize, smoothLevel, nibAngle)

    suspend fun updateAppUpdateSettings(
        autoUpdateEnabled: Boolean? = null,
        updateRepoSlug: String? = null,
        lastUpdateCheckMs: Long? = null,
        skippedUpdateTag: String? = null,
    ) = prefs.updateAppUpdateSettings(autoUpdateEnabled, updateRepoSlug, lastUpdateCheckMs, skippedUpdateTag)

    suspend fun importReferenceFont(uri: Uri): Pair<ReferencePackInfo, Typeface?> = withContext(Dispatchers.IO) {
        val refFile = File(buildDir, "reference_pack.ttf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(refFile).use { output -> input.copyTo(output) }
        } ?: return@withContext ReferencePackInfo(ok = false, error = "Unable to open font file.") to null

        val info = TtfInspector.inspect(refFile)
        val typeface = try {
            Typeface.createFromFile(refFile)
        } catch (_: Throwable) {
            null
        }
        info to typeface
    }

    suspend fun inspectLegacyFontUri(
        uri: Uri,
        preset: LegacyPreset,
        customMap: Map<Int, String>? = null,
        autoDetectPreset: Boolean = true,
    ): LegacyFontInspection = withContext(Dispatchers.IO) {
        val legacyFile = File(buildDir, "legacy_source.ttf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(legacyFile).use { output -> input.copyTo(output) }
        } ?: return@withContext LegacyFontInspection(ok = false, error = "Unable to open legacy font file.")
        val displayName = queryDisplayName(uri)
        LegacyFontConverter.inspectLegacyFont(
            fontFile = legacyFile,
            preset = preset,
            customMap = customMap,
            autoDetectPreset = autoDetectPreset,
            originalFileName = displayName,
        )
    }

    suspend fun reinspectCachedLegacyFont(
        preset: LegacyPreset,
        customMap: Map<Int, String>? = null,
    ): LegacyFontInspection = withContext(Dispatchers.IO) {
        val legacyFile = File(buildDir, "legacy_source.ttf")
        if (!legacyFile.exists()) {
            return@withContext LegacyFontInspection(ok = false, error = "No legacy font file loaded yet.")
        }
        LegacyFontConverter.inspectLegacyFont(
            fontFile = legacyFile,
            preset = preset,
            customMap = customMap,
            autoDetectPreset = false,
        )
    }

    fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun readTextFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun convertLegacySlotsToUnicodeTtf(
        familyName: String,
        slots: List<LegacySlotMapping>,
        isCffOtf: Boolean = false,
        extension: String = "ttf",
    ): CompileResult = withContext(Dispatchers.IO) {
        val cleanName = familyName.trim().ifEmpty { "ConvertedUnicodeFont" }
        val safeFileName = cleanName.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        val ext = if (extension.equals("otf", ignoreCase = true)) "otf" else "ttf"
        val outFile = File(buildDir, "${safeFileName}_Unicode.$ext")
        val sourceFile = File(buildDir, "legacy_source.ttf")
        LegacyFontConverter.convertToUnicodeFont(
            sourceFile = sourceFile,
            isCffOtf = isCffOtf,
            familyName = cleanName,
            slots = slots,
            outputFontFile = outFile,
        )
    }

    suspend fun importLegacySlotsIntoStudio(slots: List<LegacySlotMapping>): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (slot in slots) {
            if (slot.loops.isEmpty()) continue
            val bmp = LegacyFontConverter.renderLoopsToStudioBitmap(slot.loops)
            val saved = saveGlyphBitmap(
                ch = slot.targetUnicodeChar,
                bitmap = bmp,
                lsb = 0,
                rsb = 0,
                isCustom = false,
            )
            bmp.recycle()
            if (saved) count++
        }
        count
    }

    suspend fun compilePreviewFont(
        familyName: String,
        baseGap: Int,
        globalScalePercent: Int,
        signTight: Int,
    ): CompileResult = withContext(Dispatchers.IO) {
        val saved = dao.getAllGlyphs().filter { it.hasInk }
        val inputs = saved.map { entity ->
            GlyphCompileInput(
                character = entity.character,
                pngFile = File(glyphsDir, entity.pngFileName),
                lsb = entity.lsb,
                rsb = entity.rsb,
            )
        }
        val cleanName = familyName.trim().ifEmpty { "MyMalayalamFont" }
        val safeFileName = cleanName.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        val outFile = File(buildDir, "${safeFileName}.ttf")
        TtfCompiler.compile(
            familyName = cleanName,
            baseGap = baseGap,
            fontScale = globalScalePercent / 100f,
            signTight = signTight,
            inputs = inputs,
            outputTtfFile = outFile,
        )
    }

    suspend fun copyFileToUri(sourceFile: File, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(targetUri)?.use { output ->
                sourceFile.inputStream().use { input -> input.copyTo(output) }
            } != null
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun saveTextToUri(text: String, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(targetUri)?.use { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
            } != null
        } catch (_: Throwable) {
            false
        }
    }

    private fun bitmapHasInk(bitmap: Bitmap, threshold: Int): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        val row = IntArray(w)
        for (y in 0 until h step 2) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w step 2) {
                if (((row[x] ushr 24) and 0xFF) > threshold) return true
            }
        }
        return false
    }
}
