package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.FontStudioRepository
import com.example.data.GlyphCatalog
import com.example.data.GlyphEntity
import com.example.font.LegacyMalayalamMaps
import com.example.font.LegacyPreset
import com.example.font.LegacySlotMapping
import com.example.ui.drawing.DrawTool
import com.example.ui.drawing.DrawingCanvasEngine
import com.example.ui.drawing.GhostWatermarkRenderer
import com.example.ui.drawing.PasteHelper
import com.example.ui.drawing.PasteLayer
import com.example.update.AppReleaseInfo
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class StudioTab {
    DRAW,
    CONVERTER,
    EXPORT,
}

data class SmartChip(
    val character: String,
    val enabled: Boolean,
    val isRecent: Boolean = false,
)

data class StudioUiState(
    val activeTab: StudioTab = StudioTab.DRAW,
    val allChars: List<String> = GlyphCatalog.defaultGroups.flatMap { it.chars }.distinct(),
    val importedPackChars: List<String> = emptyList(),
    val currentChar: String = "അ",
    val savedChars: Set<String> = emptySet(),
    val glyphEntities: Map<String, GlyphEntity> = emptyMap(),
    val ttfStatusText: String = "മലയാളം + English (അല്ലെങ്കിൽ .ttf നൽകുക)",
    val showGhost: Boolean = true,
    val ghostBitmap: Bitmap? = null,
    val inkVersion: Int = 0,
    val activeTool: DrawTool = DrawTool.CALLIGRAPHY,
    val brushSize: Int = 24,
    val smoothLevel: Int = 64,
    val nibAngle: Int = 40,
    val glyphLsb: Int = 0,
    val glyphRsb: Int = 0,
    val pasteLayer: PasteLayer? = null,
    val lastPastedChar: String? = null,
    val smartChips: List<SmartChip> = emptyList(),
    val showSettingsDrawer: Boolean = false,
    val fontName: String = "MyMalayalamFont",
    val globalScale: Int = 100,
    val globalSpacing: Int = 14,
    val signTight: Int = 26,
    val previewText: String = "അ ആ ഇ ഉ കാ കി കു കെ കേ പൊ പോ എക്സ്പോ കാക്ക ABC",
    val previewTypeface: Typeface? = null,
    val compiledTtfFile: File? = null,
    val buildStatus: String = "വരയ്ക്കുക ടാബിൽ അക്ഷരങ്ങൾ വരച്ച് സേവ് ചെയ്യുക.",
    val isCompiling: Boolean = false,
    val toastMessage: String? = null,
    val showCharPicker: Boolean = false,
    val showCopyModal: Boolean = false,
    val showResetConfirm: Boolean = false,
    // ASCII / Legacy -> Unicode Converter State
    val converterPreset: LegacyPreset = LegacyPreset.ML_TT,
    val customJsonMap: Map<Int, String>? = null,
    val customMapName: String? = null,
    val legacySourceName: String = "",
    val legacyIsCffOtf: Boolean = false,
    val legacySlots: List<LegacySlotMapping> = emptyList(),
    val convertedFontName: String = "ConvertedUnicodeFont",
    val convertedTtfFile: File? = null,
    val convertedTypeface: Typeface? = null,
    val convertedPreviewText: String = "മലയാളം യൂണികോഡ് ഫോണ്ട് കാക്ക കൈ ഈ ഊ ഐ ഓ ഔ ABC 123",
    val converterFontStatus: String = "പഴയ ASCII / ML-TT / FML (.ttf അല്ലെങ്കിൽ .otf) ഫയൽ തിരഞ്ഞെടുക്കുക.",
    val isConvertingFont: Boolean = false,
    val legacyInputText: String = "aebmfw",
    val convertedUnicodeText: String = "മലയാളം",
    val reverseAsciiMode: Boolean = false,
    val converterToast: String? = null,
    // App Auto-Update State
    val currentAppVersion: String = BuildConfig.VERSION_NAME,
    val currentAppVersionCode: Int = BuildConfig.VERSION_CODE,
    val autoUpdateEnabled: Boolean = true,
    val updateRepoSlug: String = BuildConfig.GITHUB_UPDATE_REPO,
    val updateStatusText: String = "",
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: AppReleaseInfo? = null,
    val latestReleaseInfo: AppReleaseInfo? = null,
    val apkDownloadProgress: Int? = null,
    val showUpdateDialog: Boolean = false,
)

class FontStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FontStudioRepository(application)
    val drawingEngine = DrawingCanvasEngine()
    private val ghostRenderer = GhostWatermarkRenderer()

    private val defaultRefTypeface: Typeface? =
        ResourcesCompat.getFont(application, R.font.noto_sans_malayalam)
    private var customRefTypeface: Typeface? = null
    private var refFontKey: String = "default_noto_ml"

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var compileDebounceJob: Job? = null
    private var compileExecJob: Job? = null
    private var ghostJob: Job? = null
    private var updateCheckJob: Job? = null
    private var initialLoaded = false

    companion object {
        private const val UPDATE_CHECK_COOLDOWN_MS = 12L * 60L * 60L * 1000L // 12 hours (battery friendly)
    }

    init {
        viewModelScope.launch {
            combine(repository.allGlyphsFlow, repository.prefsFlow) { glyphs, prefs ->
                glyphs to prefs
            }.collect { (glyphs, prefs) ->
                val map = glyphs.associateBy { it.character }
                val savedSet = glyphs.filter { it.hasInk }.map { it.character }.toSet()
                val resolvedRepo = prefs.updateRepoSlug.ifBlank { BuildConfig.GITHUB_UPDATE_REPO }
                _uiState.update { state ->
                    val mergedChars = buildAllChars(state.importedPackChars, map.keys)
                    val curMeta = map[state.currentChar]
                    state.copy(
                        allChars = mergedChars,
                        savedChars = savedSet,
                        glyphEntities = map,
                        fontName = prefs.fontName,
                        globalScale = prefs.globalScale,
                        globalSpacing = prefs.globalSpacing,
                        signTight = prefs.signTight,
                        brushSize = prefs.brushSize,
                        smoothLevel = prefs.smoothLevel,
                        nibAngle = prefs.nibAngle,
                        autoUpdateEnabled = prefs.autoUpdateEnabled,
                        updateRepoSlug = if (!initialLoaded) resolvedRepo else state.updateRepoSlug,
                        glyphLsb = curMeta?.lsb ?: state.glyphLsb,
                        glyphRsb = curMeta?.rsb ?: state.glyphRsb,
                        smartChips = computeSmartChips(state.currentChar, savedSet, state.lastPastedChar),
                    )
                }
                if (!initialLoaded) {
                    initialLoaded = true
                    loadCharIntoCanvas(_uiState.value.currentChar)
                    if (prefs.autoUpdateEnabled && resolvedRepo.isNotBlank()) {
                        val elapsed = System.currentTimeMillis() - prefs.lastUpdateCheckMs
                        if (elapsed >= UPDATE_CHECK_COOLDOWN_MS) {
                            runUpdateCheck(
                                repoInput = resolvedRepo,
                                isAutomatic = true,
                                showErrors = false,
                                skippedTag = prefs.skippedUpdateTag,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun buildAllChars(imported: List<String>, dbChars: Set<String>): List<String> {
        val defaultChars = GlyphCatalog.defaultGroups.flatMap { it.chars }
        return (imported + defaultChars + dbChars).distinct()
    }

    private fun computeSmartChips(
        ch: String,
        savedSet: Set<String>,
        lastPasted: String?,
    ): List<SmartChip> {
        val raw = GlyphCatalog.getSuggestionsForChar(ch)
        val savedMatches = raw.filter { it in savedSet }
        val unsavedMatches = raw.filter { it !in savedSet }.take(2)
        val display = (savedMatches + unsavedMatches).map {
            SmartChip(character = it, enabled = it in savedSet, isRecent = false)
        }.toMutableList()
        if (lastPasted != null && lastPasted != ch && lastPasted in savedSet && display.none { it.character == lastPasted }) {
            display.add(SmartChip(character = lastPasted, enabled = true, isRecent = true))
        }
        return display
    }

    fun switchTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == StudioTab.EXPORT) {
            compilePreviewFont()
        }
    }

    fun selectChar(ch: String) {
        _uiState.update {
            val meta = it.glyphEntities[ch]
            it.copy(
                currentChar = ch,
                pasteLayer = null,
                toastMessage = null,
                glyphLsb = meta?.lsb ?: 0,
                glyphRsb = meta?.rsb ?: 0,
                smartChips = computeSmartChips(ch, it.savedChars, it.lastPastedChar),
            )
        }
        loadCharIntoCanvas(ch)
    }

    private fun loadCharIntoCanvas(ch: String) {
        viewModelScope.launch {
            val bmp = repository.loadGlyphBitmap(ch)
            drawingEngine.loadBitmap(bmp)
            _uiState.update { it.copy(inkVersion = it.inkVersion + 1) }
            refreshGhostWatermark()
        }
    }

    fun stepChar(dir: Int) {
        val chars = _uiState.value.allChars
        if (chars.isEmpty()) return
        val idx = chars.indexOf(_uiState.value.currentChar).coerceAtLeast(0)
        val nextIdx = (idx + dir + chars.size) % chars.size
        selectChar(chars[nextIdx])
    }

    fun addCustomChar(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            val updated = if (trimmed in state.allChars) state.allChars else state.allChars + trimmed
            state.copy(allChars = updated, showCharPicker = false)
        }
        selectChar(trimmed)
    }

    fun toggleGhost() {
        val next = !_uiState.value.showGhost
        _uiState.update { it.copy(showGhost = next) }
        refreshGhostWatermark()
    }

    private fun refreshGhostWatermark() {
        ghostJob?.cancel()
        val state = _uiState.value
        if (!state.showGhost) {
            _uiState.update { it.copy(ghostBitmap = null) }
            return
        }
        val ch = state.currentChar
        val tf = customRefTypeface ?: defaultRefTypeface
        val key = refFontKey
        ghostJob = viewModelScope.launch(Dispatchers.Default) {
            val bmp = ghostRenderer.render(ch, tf, key)
            _uiState.update { it.copy(ghostBitmap = bmp) }
        }
    }

    fun setTool(tool: DrawTool) {
        _uiState.update { it.copy(activeTool = tool) }
    }

    fun toggleSettingsDrawer() {
        _uiState.update { it.copy(showSettingsDrawer = !it.showSettingsDrawer) }
    }

    fun updateBrushSize(value: Int) {
        _uiState.update { it.copy(brushSize = value) }
        viewModelScope.launch { repository.updateBrushSettings(brushSize = value) }
        _uiState.value.pasteLayer?.let { layer ->
            _uiState.update { it.copy(pasteLayer = PasteHelper.refreshPasteBitmap(layer, value)) }
        }
    }

    fun updateSmoothLevel(value: Int) {
        _uiState.update { it.copy(smoothLevel = value) }
        viewModelScope.launch { repository.updateBrushSettings(smoothLevel = value) }
    }

    fun updateNibAngle(value: Int) {
        _uiState.update { it.copy(nibAngle = value) }
        viewModelScope.launch { repository.updateBrushSettings(nibAngle = value) }
    }

    fun updateGlyphBearings(lsb: Int, rsb: Int) {
        val ch = _uiState.value.currentChar
        _uiState.update { it.copy(glyphLsb = lsb, glyphRsb = rsb) }
        viewModelScope.launch { repository.updateGlyphBearings(ch, lsb, rsb) }
    }

    fun notifyInkChanged() {
        _uiState.update { it.copy(inkVersion = it.inkVersion + 1) }
    }

    fun undo() {
        val state = _uiState.value
        if (state.pasteLayer != null) {
            cancelPaste()
            return
        }
        if (drawingEngine.undo()) {
            _uiState.update { it.copy(inkVersion = it.inkVersion + 1) }
        }
    }

    fun clearCanvas() {
        drawingEngine.clear(saveHistory = true)
        _uiState.update { it.copy(pasteLayer = null, inkVersion = it.inkVersion + 1) }
    }

    fun moveWholeDrawing() {
        if (!drawingEngine.hasInk()) return
        val copy = drawingEngine.copyInkBitmap()
        drawingEngine.clear(saveHistory = false)
        _uiState.update { it.copy(inkVersion = it.inkVersion + 1) }
        startPasteFromBitmap(copy, sourceChar = null)
    }

    fun startPasteFromSaved(sourceChar: String) {
        viewModelScope.launch {
            val bmp = repository.loadGlyphBitmap(sourceChar) ?: return@launch
            _uiState.update { it.copy(showCopyModal = false) }
            startPasteFromBitmap(bmp, sourceChar)
        }
    }

    private fun startPasteFromBitmap(bitmap: Bitmap, sourceChar: String?) {
        val existing = _uiState.value.pasteLayer
        if (existing != null) {
            drawingEngine.commitPaste(existing)
        }
        val layer = PasteHelper.createPasteLayerFromBitmap(bitmap, _uiState.value.brushSize) ?: return
        _uiState.update { state ->
            val lastPasted = sourceChar ?: state.lastPastedChar
            state.copy(
                pasteLayer = layer,
                lastPastedChar = lastPasted,
                inkVersion = state.inkVersion + 1,
                smartChips = computeSmartChips(state.currentChar, state.savedChars, lastPasted),
            )
        }
    }

    fun dragPasteBy(dx: Float, dy: Float) {
        _uiState.update { state ->
            val layer = state.pasteLayer ?: return@update state
            state.copy(pasteLayer = layer.copy(x = layer.x + dx, y = layer.y + dy))
        }
    }

    fun nudgePaste(dx: Float, dy: Float) = dragPasteBy(dx, dy)

    fun scalePaste(factor: Float) {
        _uiState.update { state ->
            val layer = state.pasteLayer ?: return@update state
            val cx = layer.x + layer.w / 2f
            val cy = layer.y + layer.h / 2f
            val nw = (layer.w * factor).coerceAtLeast(20f)
            val nh = (layer.h * factor).coerceAtLeast(20f)
            val resized = layer.copy(
                w = nw,
                h = nh,
                x = cx - nw / 2f,
                y = cy - nh / 2f,
            )
            state.copy(pasteLayer = PasteHelper.refreshPasteBitmap(resized, state.brushSize))
        }
    }

    fun flipPasteH() {
        _uiState.update { state ->
            val layer = state.pasteLayer ?: return@update state
            val flipped = layer.copy(flipH = !layer.flipH)
            state.copy(pasteLayer = PasteHelper.refreshPasteBitmap(flipped, state.brushSize))
        }
    }

    fun toggleKeepThickness(keep: Boolean) {
        _uiState.update { state ->
            val layer = state.pasteLayer ?: return@update state
            val updated = layer.copy(keepThickness = keep)
            state.copy(pasteLayer = PasteHelper.refreshPasteBitmap(updated, state.brushSize))
        }
    }

    fun adjustPasteThickness(delta: Float) {
        _uiState.update { state ->
            val layer = state.pasteLayer ?: return@update state
            val updated = layer.copy(extraThick = (layer.extraThick + delta).coerceIn(-8f, 12f))
            state.copy(pasteLayer = PasteHelper.refreshPasteBitmap(updated, state.brushSize))
        }
    }

    fun commitPaste() {
        val layer = _uiState.value.pasteLayer ?: return
        drawingEngine.commitPaste(layer)
        _uiState.update { it.copy(pasteLayer = null, inkVersion = it.inkVersion + 1) }
    }

    fun cancelPaste() {
        _uiState.update { it.copy(pasteLayer = null) }
    }

    fun importPhotoFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } ?: return@launch
            drawingEngine.importPhotoBitmap(bmp)
            bmp.recycle()
            _uiState.update {
                it.copy(
                    pasteLayer = null,
                    inkVersion = it.inkVersion + 1,
                    toastMessage = "ചിത്രം ക്യാൻവാസിലേക്ക് മാറ്റി!",
                )
            }
        }
    }

    fun importReferenceTtf(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(toastMessage = "TTF Pack വായിക്കുന്നു...") }
            val (info, typeface) = repository.importReferenceFont(uri)
            if (!info.ok) {
                _uiState.update { it.copy(toastMessage = info.error ?: "TTF വായിക്കാൻ സാധിച്ചില്ല") }
                return@launch
            }
            customRefTypeface = typeface
            refFontKey = "${info.fontName}_${System.currentTimeMillis()}"
            val packChars = (info.singles + info.conjuncts).distinct()
            repository.updateFontSettings(
                globalScale = info.suggestedScale,
                globalSpacing = info.suggestedSpacing,
            )
            _uiState.update { state ->
                val merged = buildAllChars(packChars, state.glyphEntities.keys)
                state.copy(
                    importedPackChars = packChars,
                    allChars = merged,
                    globalScale = info.suggestedScale,
                    globalSpacing = info.suggestedSpacing,
                    ttfStatusText = "${info.fontName} (${info.singles.size} അക്ഷരം, ${info.conjuncts.size} കൂട്ടക്ഷരം)",
                    toastMessage = "'${info.fontName}' പായ്ക്ക് ലോഡ് ചെയ്തു!",
                )
            }
            val first = _uiState.value.allChars.firstOrNull() ?: "അ"
            selectChar(first)
        }
    }

    fun saveCurrentGlyph(goNext: Boolean) {
        val layer = _uiState.value.pasteLayer
        if (layer != null) {
            drawingEngine.commitPaste(layer)
        }
        val state = _uiState.value
        val ch = state.currentChar
        val bitmapCopy = drawingEngine.copyInkBitmap()
        val isCustom = GlyphCatalog.defaultGroups.none { ch in it.chars }
        viewModelScope.launch {
            val saved = repository.saveGlyphBitmap(
                ch = ch,
                bitmap = bitmapCopy,
                lsb = state.glyphLsb,
                rsb = state.glyphRsb,
                isCustom = isCustom,
            )
            bitmapCopy.recycle()
            _uiState.update { it.copy(pasteLayer = null, inkVersion = it.inkVersion + 1) }
            if (goNext) {
                stepChar(1)
                val nextCh = _uiState.value.currentChar
                _uiState.update {
                    it.copy(
                        toastMessage = if (saved) {
                            "'$ch' സേവ് ചെയ്തു! അടുത്തത്: '$nextCh'"
                        } else {
                            "'$ch' മായ്ച്ചു. അടുത്തത്: '$nextCh'"
                        },
                    )
                }
            } else {
                _uiState.update {
                    it.copy(toastMessage = if (saved) "'$ch' സേവ് ചെയ്തു!" else "'$ch' ഒഴിവാക്കി")
                }
            }
        }
    }

    fun updatePreviewText(text: String) {
        _uiState.update { it.copy(previewText = text) }
    }

    fun updateFontName(name: String) {
        _uiState.update { it.copy(fontName = name) }
        viewModelScope.launch { repository.updateFontSettings(fontName = name) }
    }

    fun updateBuildSettings(scale: Int? = null, spacing: Int? = null, signTight: Int? = null) {
        _uiState.update {
            it.copy(
                globalScale = scale ?: it.globalScale,
                globalSpacing = spacing ?: it.globalSpacing,
                signTight = signTight ?: it.signTight,
            )
        }
        viewModelScope.launch {
            repository.updateFontSettings(
                globalScale = scale,
                globalSpacing = spacing,
                signTight = signTight,
            )
        }
        compileDebounceJob?.cancel()
        compileDebounceJob = viewModelScope.launch {
            delay(350)
            compilePreviewFont()
        }
    }

    fun applyAverageMetrics() {
        updateBuildSettings(scale = 100, spacing = 14, signTight = 26)
    }

    fun compilePreviewFont() {
        val state = _uiState.value
        if (state.savedChars.isEmpty()) {
            _uiState.update {
                it.copy(
                    previewTypeface = null,
                    compiledTtfFile = null,
                    buildStatus = "ആദ്യം വരയ്ക്കുക ടാബിൽ അക്ഷരങ്ങൾ വരച്ച് സേവ് ചെയ്യുക!",
                )
            }
            return
        }
        compileExecJob?.cancel()
        compileExecJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCompiling = true,
                    buildStatus = "ഫോണ്ട് തയ്യാറാക്കുന്നു...",
                )
            }
            val result = repository.compilePreviewFont(
                familyName = state.fontName,
                baseGap = state.globalSpacing,
                globalScalePercent = state.globalScale,
                signTight = state.signTight,
            )
            if (!result.ok || result.ttfFile == null) {
                _uiState.update {
                    it.copy(
                        isCompiling = false,
                        buildStatus = "പിശക്: ${result.error ?: "Unknown error"}",
                    )
                }
                return@launch
            }
            val tf = withContext(Dispatchers.IO) {
                try {
                    Typeface.createFromFile(result.ttfFile)
                } catch (_: Throwable) {
                    null
                }
            }
            _uiState.update {
                it.copy(
                    isCompiling = false,
                    previewTypeface = tf,
                    compiledTtfFile = result.ttfFile,
                    buildStatus = "തയ്യാർ! (${result.glyphCount} അക്ഷരങ്ങൾ, ${result.conjunctCount} കൂട്ടക്ഷരങ്ങൾ)",
                )
            }
        }
    }

    fun exportTtfToUri(targetUri: Uri) {
        viewModelScope.launch {
            val currentFile = _uiState.value.compiledTtfFile
            val fileToCopy = if (currentFile != null && currentFile.exists()) {
                currentFile
            } else {
                val res = repository.compilePreviewFont(
                    familyName = _uiState.value.fontName,
                    baseGap = _uiState.value.globalSpacing,
                    globalScalePercent = _uiState.value.globalScale,
                    signTight = _uiState.value.signTight,
                )
                res.ttfFile
            }
            if (fileToCopy == null || !fileToCopy.exists()) {
                _uiState.update { it.copy(toastMessage = "ഫോണ്ട് നിർമ്മിക്കാൻ കഴിഞ്ഞില്ല.") }
                return@launch
            }
            val ok = repository.copyFileToUri(fileToCopy, targetUri)
            _uiState.update {
                it.copy(
                    compiledTtfFile = fileToCopy,
                    toastMessage = if (ok) "${_uiState.value.fontName}.ttf സേവ് ചെയ്തു!" else "സേവ് പരാജയപ്പെട്ടു.",
                )
            }
        }
    }

    // ==================== ASCII / Legacy -> Unicode Converter ====================

    fun setConverterPreset(preset: LegacyPreset) {
        _uiState.update { state ->
            val converted = if (state.reverseAsciiMode) {
                LegacyMalayalamMaps.convertUnicodeToLegacyText(state.legacyInputText, preset, null)
            } else {
                LegacyMalayalamMaps.convertLegacyTextToUnicode(state.legacyInputText, preset, null)
            }
            state.copy(
                converterPreset = preset,
                customJsonMap = null,
                customMapName = null,
                convertedUnicodeText = converted,
            )
        }
        if (_uiState.value.legacySlots.isNotEmpty()) {
            viewModelScope.launch {
                val inspection = repository.reinspectCachedLegacyFont(preset, customMap = null)
                if (inspection.ok) {
                    applyLegacyInspection(inspection)
                }
            }
        }
    }

    fun loadCustomJsonMapUri(uri: Uri) {
        viewModelScope.launch {
            val raw = repository.readTextFromUri(uri)
            if (raw.isNullOrBlank()) {
                _uiState.update { it.copy(converterToast = "JSON മാപ്പ് ഫയൽ വായിക്കാൻ സാധിച്ചില്ല.") }
                return@launch
            }
            val parsed = try {
                LegacyMalayalamMaps.parseCustomJsonMap(raw)
            } catch (_: Throwable) {
                emptyMap()
            }
            if (parsed.isEmpty()) {
                _uiState.update { it.copy(converterToast = "സാധുവായ JSON മാപ്പിംഗ് കണ്ടെത്താനായില്ല.") }
                return@launch
            }
            val fileName = repository.queryDisplayName(uri) ?: "custom_map.json"
            _uiState.update { state ->
                val converted = if (state.reverseAsciiMode) {
                    LegacyMalayalamMaps.convertUnicodeToLegacyText(state.legacyInputText, state.converterPreset, parsed)
                } else {
                    LegacyMalayalamMaps.convertLegacyTextToUnicode(state.legacyInputText, state.converterPreset, parsed)
                }
                state.copy(
                    customJsonMap = parsed,
                    customMapName = fileName,
                    convertedUnicodeText = converted,
                    converterToast = "'$fileName' (${parsed.size} entries) ലോഡ് ചെയ്തു!",
                )
            }
            if (_uiState.value.legacySlots.isNotEmpty()) {
                val inspection = repository.reinspectCachedLegacyFont(_uiState.value.converterPreset, customMap = parsed)
                if (inspection.ok) {
                    applyLegacyInspection(inspection)
                }
            }
        }
    }

    fun exportMappingJsonToUri(uri: Uri) {
        viewModelScope.launch {
            val state = _uiState.value
            val activeMap = state.customJsonMap ?: LegacyMalayalamMaps.mapForPreset(state.converterPreset)
            val json = LegacyMalayalamMaps.exportMapToJson(activeMap)
            val ok = repository.saveTextToUri(json, uri)
            _uiState.update {
                it.copy(converterToast = if (ok) "മാപ്പിംഗ് JSON സേവ് ചെയ്തു!" else "സേവ് പരാജയപ്പെട്ടു.")
            }
        }
    }

    fun loadLegacyFontUri(uri: Uri) {
        viewModelScope.launch {
            val activeCustom = _uiState.value.customJsonMap
            _uiState.update {
                it.copy(
                    isConvertingFont = true,
                    converterFontStatus = "Legacy ഫോണ്ട് പരിശോധിക്കുന്നു...",
                    converterToast = null,
                )
            }
            val inspection = repository.inspectLegacyFontUri(
                uri = uri,
                preset = _uiState.value.converterPreset,
                customMap = activeCustom,
                autoDetectPreset = (activeCustom == null),
            )
            if (!inspection.ok) {
                _uiState.update {
                    it.copy(
                        isConvertingFont = false,
                        converterFontStatus = inspection.error ?: "ഫോണ്ട് വായിക്കാൻ സാധിച്ചില്ല.",
                    )
                }
                return@launch
            }
            applyLegacyInspection(inspection)
        }
    }

    private suspend fun applyLegacyInspection(inspection: com.example.font.LegacyFontInspection) {
        val outName = "${inspection.fontName.ifBlank { "Converted" }}Unicode"
        _uiState.update {
            it.copy(
                converterPreset = if (it.customJsonMap == null) inspection.presetUsed else it.converterPreset,
                legacySourceName = inspection.fontName,
                legacyIsCffOtf = inspection.isCffOtf,
                legacySlots = inspection.mappedSlots,
                convertedFontName = outName,
                converterFontStatus = "${inspection.mappedSlots.size} Unicode glyphs മാപ്പ് ചെയ്തു — .ttf/.otf നിർമ്മിക്കുന്നു...",
            )
        }
        if (inspection.mappedSlots.isEmpty()) {
            _uiState.update {
                it.copy(
                    isConvertingFont = false,
                    convertedTtfFile = null,
                    convertedTypeface = null,
                    converterFontStatus = "ML-TT/FML ASCII ഗ്ലിഫുകൾ കണ്ടെത്താനായില്ല. മറ്റൊരു Preset അല്ലെങ്കിൽ JSON Map ശ്രമിക്കുക.",
                )
            }
            return
        }
        val hasLoops = inspection.mappedSlots.any { it.loops.isNotEmpty() }
        val previewExt = if (inspection.isCffOtf && !hasLoops) "otf" else "ttf"
        val res = repository.convertLegacySlotsToUnicodeTtf(
            familyName = outName,
            slots = inspection.mappedSlots,
            isCffOtf = inspection.isCffOtf,
            extension = previewExt,
        )
        if (!res.ok || res.ttfFile == null) {
            _uiState.update {
                it.copy(
                    isConvertingFont = false,
                    converterFontStatus = res.error ?: "Conversion പരാജയപ്പെട്ടു.",
                )
            }
            return
        }
        val tf = withContext(Dispatchers.IO) {
            try {
                Typeface.createFromFile(res.ttfFile)
            } catch (_: Throwable) {
                null
            }
        }
        val modeNote = _uiState.value.customMapName ?: inspection.presetUsed.name
        _uiState.update {
            it.copy(
                isConvertingFont = false,
                convertedTtfFile = res.ttfFile,
                convertedTypeface = tf,
                converterFontStatus = "തയ്യാർ! '${inspection.fontName}' [$modeNote] → Unicode (${res.glyphCount} glyphs, ${res.conjunctCount} conjuncts)",
                converterToast = "Unicode .$previewExt വിജയകരമായി നിർമ്മിച്ചു! .ttf / .otf ആയി ഡൗൺലോഡ് ചെയ്യാം.",
            )
        }
    }

    fun updateConvertedFontName(name: String) {
        _uiState.update { it.copy(convertedFontName = name) }
    }

    fun updateConvertedPreviewText(text: String) {
        _uiState.update { it.copy(convertedPreviewText = text) }
    }

    fun exportConvertedFontToUri(uri: Uri, extension: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val slots = state.legacySlots
            if (slots.isEmpty()) {
                _uiState.update { it.copy(converterToast = "ആദ്യം ഒരു Legacy .ttf / .otf ഫയൽ തിരഞ്ഞെടുക്കുക.") }
                return@launch
            }
            val cleanExt = if (extension.equals("otf", ignoreCase = true)) "otf" else "ttf"
            val cleanName = state.convertedFontName.trim().ifEmpty { "ConvertedUnicodeFont" }
            val res = repository.convertLegacySlotsToUnicodeTtf(
                familyName = cleanName,
                slots = slots,
                isCffOtf = state.legacyIsCffOtf,
                extension = cleanExt,
            )
            val file = res.ttfFile
            if (!res.ok || file == null || !file.exists()) {
                _uiState.update { it.copy(converterToast = res.error ?: "ഫോണ്ട് ഫയൽ നിർമ്മിക്കാൻ സാധിച്ചില്ല.") }
                return@launch
            }
            val ok = repository.copyFileToUri(file, uri)
            _uiState.update {
                it.copy(
                    convertedTtfFile = file,
                    converterToast = if (ok) "$cleanName.$cleanExt ഡൗൺലോഡ് ചെയ്തു!" else "സേവ് പരാജയപ്പെട്ടു.",
                )
            }
        }
    }

    fun importConvertedGlyphsToStudio() {
        val slots = _uiState.value.legacySlots
        if (slots.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isConvertingFont = true, converterToast = "Studio-യിലേക്ക് Import ചെയ്യുന്നു...") }
            val imported = repository.importLegacySlotsIntoStudio(slots)
            _uiState.update {
                it.copy(
                    isConvertingFont = false,
                    activeTab = StudioTab.DRAW,
                    toastMessage = "$imported അക്ഷരങ്ങൾ Draw Studio-യിലേക്ക് Import ചെയ്തു!",
                    converterToast = null,
                )
            }
            loadCharIntoCanvas(_uiState.value.currentChar)
        }
    }

    fun updateLegacyInputText(text: String) {
        _uiState.update { state ->
            val out = if (state.reverseAsciiMode) {
                LegacyMalayalamMaps.convertUnicodeToLegacyText(text, state.converterPreset, state.customJsonMap)
            } else {
                LegacyMalayalamMaps.convertLegacyTextToUnicode(text, state.converterPreset, state.customJsonMap)
            }
            state.copy(legacyInputText = text, convertedUnicodeText = out)
        }
    }

    fun toggleConverterDirection() {
        _uiState.update { state ->
            val nextReverse = !state.reverseAsciiMode
            val newInput = state.convertedUnicodeText
            val newOutput = if (nextReverse) {
                LegacyMalayalamMaps.convertUnicodeToLegacyText(newInput, state.converterPreset, state.customJsonMap)
            } else {
                LegacyMalayalamMaps.convertLegacyTextToUnicode(newInput, state.converterPreset, state.customJsonMap)
            }
            state.copy(
                reverseAsciiMode = nextReverse,
                legacyInputText = newInput,
                convertedUnicodeText = newOutput,
            )
        }
    }

    fun exportConvertedTextToUri(uri: Uri) {
        val text = _uiState.value.convertedUnicodeText
        viewModelScope.launch {
            val ok = repository.saveTextToUri(text, uri)
            _uiState.update {
                it.copy(converterToast = if (ok) "ടെക്സ്റ്റ് ഫയൽ (.txt) സേവ് ചെയ്തു!" else "സേവ് പരാജയപ്പെട്ടു.")
            }
        }
    }

    fun loadSavedGlyphThumbnail(ch: String, onLoaded: (Bitmap?) -> Unit) {
        viewModelScope.launch {
            onLoaded(repository.loadGlyphBitmap(ch))
        }
    }

    fun setCharPickerVisible(visible: Boolean) {
        _uiState.update { it.copy(showCharPicker = visible) }
    }

    fun setCopyModalVisible(visible: Boolean) {
        _uiState.update { it.copy(showCopyModal = visible) }
    }

    fun setResetConfirmVisible(visible: Boolean) {
        _uiState.update { it.copy(showResetConfirm = visible) }
    }

    fun resetAllSavedFont() {
        viewModelScope.launch {
            repository.clearAllGlyphs()
            drawingEngine.clear(saveHistory = true)
            _uiState.update { state ->
                val defaultChars = buildAllChars(state.importedPackChars, emptySet())
                state.copy(
                    allChars = defaultChars,
                    currentChar = defaultChars.firstOrNull() ?: "അ",
                    savedChars = emptySet(),
                    glyphEntities = emptyMap(),
                    pasteLayer = null,
                    lastPastedChar = null,
                    previewTypeface = null,
                    compiledTtfFile = null,
                    showCharPicker = false,
                    showResetConfirm = false,
                    activeTab = StudioTab.DRAW,
                    inkVersion = state.inkVersion + 1,
                    buildStatus = "എല്ലാം മായ്ച്ചു! പുതിയതായി വരച്ചു തുടങ്ങാം.",
                    toastMessage = "പഴയ ഫോണ്ട് മുഴുവൻ ക്ലിയർ ചെയ്തു!",
                )
            }
            refreshGhostWatermark()
        }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                autoUpdateEnabled = enabled,
                updateStatusText = if (enabled) {
                    "ഓട്ടോ-അപ്‌ഡേറ്റ് ഓൺ ആക്കി."
                } else {
                    "ഓട്ടോ-അപ്‌ഡേറ്റ് ഓഫ് ആക്കി."
                },
            )
        }
        viewModelScope.launch {
            repository.updateAppUpdateSettings(autoUpdateEnabled = enabled)
            if (enabled) {
                val normalized = AppUpdateChecker.normalizeRepoSlug(_uiState.value.updateRepoSlug)
                if (normalized != null) {
                    repository.updateAppUpdateSettings(updateRepoSlug = normalized)
                    runUpdateCheck(
                        repoInput = normalized,
                        isAutomatic = true,
                        showErrors = true,
                        skippedTag = "",
                    )
                } else {
                    _uiState.update {
                        it.copy(updateStatusText = "ഓട്ടോ-അപ്‌ഡേറ്റ് ഓൺ ആണ് — താഴെ GitHub Repo (owner/repo) നൽകുക.")
                    }
                }
            }
        }
    }

    fun updateRepoSlugInput(repoInput: String) {
        _uiState.update { it.copy(updateRepoSlug = repoInput) }
        val trimmed = repoInput.trim()
        val normalized = if (trimmed.isEmpty()) "" else AppUpdateChecker.normalizeRepoSlug(trimmed)
        if (normalized != null) {
            viewModelScope.launch {
                repository.updateAppUpdateSettings(updateRepoSlug = normalized)
            }
        }
    }

    fun checkForUpdatesManual() {
        val rawRepo = _uiState.value.updateRepoSlug.trim()
        val normalized = AppUpdateChecker.normalizeRepoSlug(rawRepo)
        if (normalized == null) {
            _uiState.update {
                it.copy(updateStatusText = "ശരിയായ GitHub Repo നൽകുക (ഉദാ: username/lipi-studio)")
            }
            return
        }
        _uiState.update { it.copy(updateRepoSlug = normalized) }
        viewModelScope.launch {
            repository.updateAppUpdateSettings(updateRepoSlug = normalized, skippedUpdateTag = "")
            runUpdateCheck(
                repoInput = normalized,
                isAutomatic = false,
                showErrors = true,
                skippedTag = "",
            )
        }
    }

    private fun runUpdateCheck(
        repoInput: String,
        isAutomatic: Boolean,
        showErrors: Boolean,
        skippedTag: String,
    ) {
        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateStatusText = if (!showErrors) it.updateStatusText else "പുതിയ പതിപ്പ് പരിശോധിക്കുന്നു...",
                )
            }
            val result = AppUpdateChecker.checkLatestRelease(
                repoInput = repoInput,
                currentVersion = BuildConfig.VERSION_NAME,
            )
            repository.updateAppUpdateSettings(lastUpdateCheckMs = System.currentTimeMillis())

            when (result) {
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            latestReleaseInfo = result.latestRelease,
                            showUpdateDialog = false,
                            updateStatusText = "ഏറ്റവും പുതിയ പതിപ്പാണ് (v${result.currentVersion} / Latest: ${result.latestTag})",
                        )
                    }
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    val release = result.release
                    val shouldShowDialog = !isAutomatic || release.tagName != skippedTag
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = release,
                            latestReleaseInfo = release,
                            showUpdateDialog = shouldShowDialog,
                            updateStatusText = "പുതിയ പതിപ്പ് ലഭ്യമാണ്: ${release.tagName} (${release.formattedSize.ifBlank { "APK" }})",
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusText = if (showErrors) result.message else it.updateStatusText,
                        )
                    }
                }
            }
        }
    }

    fun downloadLatestApkToUri(targetUri: Uri) {
        val release = _uiState.value.availableUpdate ?: _uiState.value.latestReleaseInfo ?: return
        val apkUrl = release.apkDownloadUrl ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    apkDownloadProgress = 0,
                    updateStatusText = "${release.tagName} APK ഡൗൺലോഡ് ചെയ്യുന്നു...",
                )
            }
            val ok = AppUpdateChecker.downloadApkToUri(
                apkUrl = apkUrl,
                contentResolver = getApplication<Application>().contentResolver,
                targetUri = targetUri,
                onProgress = { pct ->
                    _uiState.update { it.copy(apkDownloadProgress = pct) }
                },
            )
            _uiState.update {
                it.copy(
                    apkDownloadProgress = null,
                    updateStatusText = if (ok) {
                        "${release.tagName} APK സേവ് ചെയ്തു! Files ആപ്പിൽ തുറന്ന് ഇൻസ്റ്റാൾ ചെയ്യാം."
                    } else {
                        "APK ഡൗൺലോഡ് പരാജയപ്പെട്ടു. Browser വഴി ശ്രമിക്കുക."
                    },
                )
            }
        }
    }

    fun showBrowserFallbackError() {
        _uiState.update {
            it.copy(updateStatusText = "ലിങ്ക് തുറക്കാൻ Browser ആപ്പ് കണ്ടെത്താനായില്ല. 'Save .apk' ഉപയോഗിക്കുക.")
        }
    }

    fun openUpdateDialog() {
        if (_uiState.value.availableUpdate != null) {
            _uiState.update { it.copy(showUpdateDialog = true) }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun skipAvailableUpdate() {
        val tag = _uiState.value.availableUpdate?.tagName ?: return
        _uiState.update { it.copy(showUpdateDialog = false) }
        viewModelScope.launch {
            repository.updateAppUpdateSettings(skippedUpdateTag = tag)
        }
    }
}
