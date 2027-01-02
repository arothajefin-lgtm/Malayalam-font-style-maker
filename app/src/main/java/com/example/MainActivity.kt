package com.example

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FontStudioViewModel
import com.example.ui.StudioTab
import com.example.ui.StudioUiState
import com.example.ui.components.CharPickerDialog
import com.example.ui.components.CopyGlyphDialog
import com.example.ui.components.ResetConfirmDialog
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.screens.ConverterScreen
import com.example.ui.screens.DrawStudioScreen
import com.example.ui.screens.ExportPreviewScreen
import com.example.update.AppUpdateChecker
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanDark
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.StudioBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                LipiStudioApp()
            }
        }
    }
}

@Composable
fun LipiStudioApp(
    viewModel: FontStudioViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    fun openSafeGitHubUrl(url: String) {
        if (!AppUpdateChecker.isSafeHttpsUrl(url)) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.showBrowserFallbackError()
        }
    }

    BackHandler(enabled = state.activeTab != StudioTab.DRAW) {
        viewModel.switchTab(StudioTab.DRAW)
    }

    Scaffold(
        containerColor = StudioBg,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = state.activeTab == StudioTab.DRAW,
                            onClick = { viewModel.switchTab(StudioTab.DRAW) },
                            icon = { Icon(Icons.Default.Edit, contentDescription = "Draw") },
                            label = { Text("വരയ്ക്കുക") },
                            modifier = Modifier.testTag("tab_draw"),
                        )
                        NavigationRailItem(
                            selected = state.activeTab == StudioTab.CONVERTER,
                            onClick = { viewModel.switchTab(StudioTab.CONVERTER) },
                            icon = { Icon(Icons.Default.Transform, contentDescription = "Converter") },
                            label = { Text("Converter") },
                            modifier = Modifier.testTag("tab_converter"),
                        )
                        NavigationRailItem(
                            selected = state.activeTab == StudioTab.EXPORT,
                            onClick = { viewModel.switchTab(StudioTab.EXPORT) },
                            icon = { Icon(Icons.Default.Download, contentDescription = "Export") },
                            label = { Text("Export (${state.savedChars.size})") },
                            modifier = Modifier.testTag("tab_export"),
                        )
                    }
                    StudioScreenContent(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    CompactStudioTabBar(
                        activeTab = state.activeTab,
                        savedCount = state.savedChars.size,
                        onSelectTab = viewModel::switchTab,
                    )
                    StudioScreenContent(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (state.showCharPicker) {
        CharPickerDialog(
            currentChar = state.currentChar,
            allChars = state.allChars,
            importedPackChars = state.importedPackChars,
            savedChars = state.savedChars,
            onSelectChar = {
                viewModel.selectChar(it)
                viewModel.setCharPickerVisible(false)
            },
            onAddCustomChar = viewModel::addCustomChar,
            onRequestResetAll = { viewModel.setResetConfirmVisible(true) },
            onDismiss = { viewModel.setCharPickerVisible(false) },
        )
    }

    if (state.showCopyModal) {
        CopyGlyphDialog(
            savedChars = state.savedChars,
            loadThumbnail = viewModel::loadSavedGlyphThumbnail,
            onSelectSource = viewModel::startPasteFromSaved,
            onDismiss = { viewModel.setCopyModalVisible(false) },
        )
    }

    if (state.showResetConfirm) {
        ResetConfirmDialog(
            onConfirm = viewModel::resetAllSavedFont,
            onDismiss = { viewModel.setResetConfirmVisible(false) },
        )
    }

    val pendingUpdate = state.availableUpdate
    if (state.showUpdateDialog && pendingUpdate != null) {
        UpdateAvailableDialog(
            currentVersion = state.currentAppVersion,
            release = pendingUpdate,
            onDownloadUpdate = { url ->
                viewModel.dismissUpdateDialog()
                openSafeGitHubUrl(url)
            },
            onOpenReleasePage = { url ->
                openSafeGitHubUrl(url)
            },
            onSkipVersion = viewModel::skipAvailableUpdate,
            onDismiss = viewModel::dismissUpdateDialog,
        )
    }
}

@Composable
private fun CompactStudioTabBar(
    activeTab: StudioTab,
    savedCount: Int,
    onSelectTab: (StudioTab) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StudioTabButton(
                    selected = activeTab == StudioTab.DRAW,
                    icon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = "വരയ്ക്കുക",
                    onClick = { onSelectTab(StudioTab.DRAW) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_draw"),
                )
                StudioTabButton(
                    selected = activeTab == StudioTab.CONVERTER,
                    icon = { Icon(Icons.Default.Transform, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = "ASCII→Uni",
                    onClick = { onSelectTab(StudioTab.CONVERTER) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_converter"),
                )
                StudioTabButton(
                    selected = activeTab == StudioTab.EXPORT,
                    icon = { Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = "Export ($savedCount)",
                    onClick = { onSelectTab(StudioTab.EXPORT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_export"),
                )
            }
        }
    }
}

@Composable
private fun StudioTabButton(
    selected: Boolean,
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) ElectricCyan else StudioSurface,
        contentColor = if (selected) ElectricCyanDark else TextMuted,
        modifier = modifier.height(48.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            icon()
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
private fun StudioScreenContent(
    state: StudioUiState,
    viewModel: FontStudioViewModel,
    modifier: Modifier = Modifier,
) {
    when (state.activeTab) {
        StudioTab.DRAW -> DrawStudioScreen(
            state = state,
            drawingEngine = viewModel.drawingEngine,
            onStepChar = viewModel::stepChar,
            onOpenCharPicker = { viewModel.setCharPickerVisible(true) },
            onOpenCopyModal = { viewModel.setCopyModalVisible(true) },
            onToggleGhost = viewModel::toggleGhost,
            onUseSmartChip = viewModel::startPasteFromSaved,
            onSelectTool = viewModel::setTool,
            onToggleSettings = viewModel::toggleSettingsDrawer,
            onBrushSizeChange = viewModel::updateBrushSize,
            onSmoothLevelChange = viewModel::updateSmoothLevel,
            onNibAngleChange = viewModel::updateNibAngle,
            onBearingsChange = viewModel::updateGlyphBearings,
            onInkUpdated = viewModel::notifyInkChanged,
            onDragPaste = viewModel::dragPasteBy,
            onNudgePaste = viewModel::nudgePaste,
            onScalePaste = viewModel::scalePaste,
            onFlipPasteH = viewModel::flipPasteH,
            onToggleKeepThickness = viewModel::toggleKeepThickness,
            onAdjustPasteThickness = viewModel::adjustPasteThickness,
            onCommitPaste = viewModel::commitPaste,
            onCancelPaste = viewModel::cancelPaste,
            onUndo = viewModel::undo,
            onMoveAll = viewModel::moveWholeDrawing,
            onClear = viewModel::clearCanvas,
            onImportPhotoUri = viewModel::importPhotoFromUri,
            onImportTtfUri = viewModel::importReferenceTtf,
            onSaveGlyph = viewModel::saveCurrentGlyph,
            modifier = modifier,
        )

        StudioTab.CONVERTER -> ConverterScreen(
            state = state,
            onSelectPreset = viewModel::setConverterPreset,
            onLoadCustomMapUri = viewModel::loadCustomJsonMapUri,
            onExportMapJsonUri = viewModel::exportMappingJsonToUri,
            onLoadLegacyTtfUri = viewModel::loadLegacyFontUri,
            onConvertedFontNameChange = viewModel::updateConvertedFontName,
            onConvertedPreviewTextChange = viewModel::updateConvertedPreviewText,
            onExportConvertedFontUri = viewModel::exportConvertedFontToUri,
            onImportConvertedToStudio = viewModel::importConvertedGlyphsToStudio,
            onLegacyInputTextChange = viewModel::updateLegacyInputText,
            onToggleDirection = viewModel::toggleConverterDirection,
            onExportConvertedTextUri = viewModel::exportConvertedTextToUri,
            modifier = modifier,
        )

        StudioTab.EXPORT -> ExportPreviewScreen(
            state = state,
            onPreviewTextChange = viewModel::updatePreviewText,
            onFontNameChange = viewModel::updateFontName,
            onBuildSettingsChange = viewModel::updateBuildSettings,
            onApplyAvgSize = viewModel::applyAverageMetrics,
            onExportToUri = viewModel::exportTtfToUri,
            onRequestResetAll = { viewModel.setResetConfirmVisible(true) },
            onAutoUpdateToggle = viewModel::setAutoUpdateEnabled,
            onUpdateRepoChange = viewModel::updateRepoSlugInput,
            onCheckUpdatesNow = viewModel::checkForUpdatesManual,
            onOpenUpdateDialog = viewModel::openUpdateDialog,
            onSaveApkToUri = viewModel::downloadLatestApkToUri,
            modifier = modifier,
        )
    }
}
