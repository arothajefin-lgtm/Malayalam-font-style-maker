package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.BorderStyle
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.StudioUiState
import com.example.ui.components.DrawingCanvasCard
import com.example.ui.drawing.DrawTool
import com.example.ui.drawing.DrawingCanvasEngine
import com.example.ui.theme.AmberBg
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElectricCyanDark
import com.example.ui.theme.ElectricCyanLight
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.NotoMalayalamFamily
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceDeep
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VioletBg
import com.example.ui.theme.VioletChip
import com.example.ui.theme.VioletSoft
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DrawStudioScreen(
    state: StudioUiState,
    drawingEngine: DrawingCanvasEngine,
    onStepChar: (Int) -> Unit,
    onOpenCharPicker: () -> Unit,
    onOpenCopyModal: () -> Unit,
    onToggleGhost: () -> Unit,
    onUseSmartChip: (String) -> Unit,
    onSelectTool: (DrawTool) -> Unit,
    onToggleSettings: () -> Unit,
    onBrushSizeChange: (Int) -> Unit,
    onSmoothLevelChange: (Int) -> Unit,
    onNibAngleChange: (Int) -> Unit,
    onBearingsChange: (Int, Int) -> Unit,
    onInkUpdated: () -> Unit,
    onDragPaste: (Float, Float) -> Unit,
    onNudgePaste: (Float, Float) -> Unit,
    onScalePaste: (Float) -> Unit,
    onFlipPasteH: () -> Unit,
    onToggleKeepThickness: (Boolean) -> Unit,
    onAdjustPasteThickness: (Float) -> Unit,
    onCommitPaste: () -> Unit,
    onCancelPaste: () -> Unit,
    onUndo: () -> Unit,
    onMoveAll: () -> Unit,
    onClear: () -> Unit,
    onImportPhotoUri: (Uri) -> Unit,
    onImportTtfUri: (Uri) -> Unit,
    onSaveGlyph: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onImportPhotoUri(uri)
    }

    val ttfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportTtfUri(uri)
    }

    val charCodeInfo = remember(state.currentChar) {
        if (state.currentChar.codePointCount(0, state.currentChar.length) == 1) {
            "U+%04X".format(state.currentChar.codePointAt(0))
        } else {
            "Conjunct"
        }
    }
    val isCurrentSaved = state.currentChar in state.savedChars

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1. Reference TTF Pack Bar
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceDeep,
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            onClick = {
                                ttfPickerLauncher.launch(
                                    arrayOf(
                                        "font/ttf",
                                        "font/otf",
                                        "application/x-font-ttf",
                                        "application/octet-stream",
                                        "*/*",
                                    ),
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = ElectricCyanContainer,
                            border = BorderStroke(1.dp, ElectricCyan),
                            modifier = Modifier.testTag("load_ttf_pack_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = ElectricCyanLight,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "TTF Pack ലോഡ്",
                                    color = ElectricCyanLight,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }

                        Text(
                            text = state.ttfStatusText,
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // 2. Character Navigator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            onClick = { onStepChar(-1) },
                            shape = RoundedCornerShape(10.dp),
                            color = StudioSurfaceDeep,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.testTag("prev_char_button"),
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Previous character",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        Surface(
                            onClick = onOpenCharPicker,
                            shape = RoundedCornerShape(10.dp),
                            color = ElectricCyanContainer,
                            border = BorderStroke(1.dp, ElectricCyan),
                            modifier = Modifier.testTag("char_picker_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(48.dp)
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = state.currentChar,
                                    fontFamily = NotoMalayalamFamily,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                                Column {
                                    Text(
                                        text = charCodeInfo,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = ElectricCyanLight,
                                    )
                                    if (isCurrentSaved) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Saved",
                                                tint = EmeraldGreen,
                                                modifier = Modifier.size(10.dp),
                                            )
                                            Text(
                                                text = "Saved",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                color = EmeraldSoft,
                                            )
                                        }
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = ElectricCyanLight,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Surface(
                            onClick = { onStepChar(1) },
                            shape = RoundedCornerShape(10.dp),
                            color = StudioSurfaceDeep,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.testTag("next_char_button"),
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Next character",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            onClick = onOpenCopyModal,
                            shape = RoundedCornerShape(10.dp),
                            color = StudioSurfaceDeep,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.testTag("copy_glyph_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(48.dp)
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy from saved",
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "പകർത്തുക",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        Surface(
                            onClick = onToggleGhost,
                            shape = RoundedCornerShape(10.dp),
                            color = if (state.showGhost) ElectricCyanContainer else StudioSurfaceDeep,
                            border = BorderStroke(1.dp, if (state.showGhost) ElectricCyan else StudioBorder),
                            modifier = Modifier.testTag("ghost_toggle_button"),
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (state.showGhost) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle ghost guide",
                                    tint = if (state.showGhost) ElectricCyanLight else TextMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                // 3. Smart Reuse Chips
                if (state.smartChips.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "സജഷൻ:",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        state.smartChips.forEach { chip ->
                            val bg = when {
                                !chip.enabled -> StudioSurfaceDeep
                                chip.isRecent -> VioletBg
                                else -> ElectricCyanDark
                            }
                            val border = when {
                                !chip.enabled -> StudioBorder
                                chip.isRecent -> VioletChip
                                else -> ElectricCyan
                            }
                            val txtColor = when {
                                !chip.enabled -> TextMuted.copy(alpha = 0.45f)
                                chip.isRecent -> VioletSoft
                                else -> ElectricCyanLight
                            }
                            Surface(
                                onClick = { if (chip.enabled) onUseSmartChip(chip.character) },
                                enabled = chip.enabled,
                                shape = RoundedCornerShape(999.dp),
                                color = bg,
                                border = BorderStroke(1.dp, border),
                            ) {
                                Text(
                                    text = if (chip.isRecent) "📌 + ${chip.character}" else "+ ${chip.character}",
                                    color = txtColor,
                                    fontFamily = NotoMalayalamFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }

                // 4. Drawing Canvas
                DrawingCanvasCard(
                    drawingEngine = drawingEngine,
                    inkVersion = state.inkVersion,
                    ghostBitmap = state.ghostBitmap,
                    pasteLayer = state.pasteLayer,
                    activeTool = state.activeTool,
                    brushSize = state.brushSize,
                    smoothLevel = state.smoothLevel,
                    nibAngle = state.nibAngle,
                    onInkUpdated = onInkUpdated,
                    onDragPaste = onDragPaste,
                )

                // 5. Floating Paste / Transform Bar
                AnimatedVisibility(visible = state.pasteLayer != null) {
                    val keepThick = state.pasteLayer?.keepThickness ?: true
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberBg,
                        border = BorderStroke(1.dp, AmberWarn),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PasteIconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Left") { onNudgePaste(-10f, 0f) }
                                PasteIconBtn(Icons.Default.ArrowUpward, "Up") { onNudgePaste(0f, -10f) }
                                PasteIconBtn(Icons.Default.ArrowDownward, "Down") { onNudgePaste(0f, 10f) }
                                PasteIconBtn(Icons.AutoMirrored.Filled.ArrowForward, "Right") { onNudgePaste(10f, 0f) }
                                PasteIconBtn(Icons.Default.Remove, "Shrink") { onScalePaste(0.92f) }
                                PasteIconBtn(Icons.Default.Add, "Enlarge") { onScalePaste(1.08f) }
                                PasteTextBtn(icon = Icons.Default.Flip, label = "Flip", onClick = onFlipPasteH)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = keepThick,
                                        onCheckedChange = onToggleKeepThickness,
                                    )
                                    Text(
                                        text = "കനം നിലനിർത്തുക",
                                        color = AmberSoft,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                PasteTextBtn(label = "കനം -", onClick = { onAdjustPasteThickness(-1.2f) })
                                PasteTextBtn(label = "കനം +", onClick = { onAdjustPasteThickness(1.2f) })
                                Button(
                                    onClick = onCommitPaste,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldGreen,
                                        contentColor = EmeraldDark,
                                    ),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Merge", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = onCancelPaste,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CrimsonDanger,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Cancel paste", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // 6. Scrollable 9-Tool Writing Pen Strip + Settings Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val toolItems = remember {
                        listOf(
                            Triple(DrawTool.CALLIGRAPHY, Icons.Default.Edit, "Calligraphy"),
                            Triple(DrawTool.REED_PEN, Icons.Default.AutoFixHigh, "Reed Pen"),
                            Triple(DrawTool.FOUNTAIN, Icons.Default.Create, "Fountain"),
                            Triple(DrawTool.BRUSH, Icons.Default.Brush, "Brush"),
                            Triple(DrawTool.MARKER, Icons.Default.Highlight, "Marker"),
                            Triple(DrawTool.GEL_PEN, Icons.Default.Gesture, "Gel Pen"),
                            Triple(DrawTool.RIBBON, Icons.Default.BorderStyle, "Twin Nib"),
                            Triple(DrawTool.MONO, Icons.Default.Draw, "Mono"),
                            Triple(DrawTool.ERASER, Icons.Default.AutoFixNormal, "Eraser"),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        toolItems.forEach { (tool, icon, _) ->
                            val active = state.activeTool == tool
                            Surface(
                                onClick = { onSelectTool(tool) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) ElectricCyanContainer else StudioSurfaceDeep,
                                border = BorderStroke(1.dp, if (active) ElectricCyan else StudioBorder),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("tool_${tool.name.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = tool.contentDesc,
                                        tint = if (active) ElectricCyanLight else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = tool.shortTitle,
                                        color = if (active) ElectricCyanLight else TextMuted,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        onClick = onToggleSettings,
                        shape = RoundedCornerShape(10.dp),
                        color = if (state.showSettingsDrawer) ElectricCyanContainer else StudioSurfaceDeep,
                        border = BorderStroke(
                            1.dp,
                            if (state.showSettingsDrawer) ElectricCyan else StudioBorder,
                        ),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Brush and bearing settings",
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = state.brushSize.toString(),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                // 7. Expandable Brush & Bearing Settings
                AnimatedVisibility(visible = state.showSettingsDrawer) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioSurfaceDeep,
                        border = BorderStroke(1.dp, StudioBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SettingSliderRow(
                                label = "കനം (Size)",
                                value = state.brushSize.toFloat(),
                                range = 6f..54f,
                                valueText = state.brushSize.toString(),
                                onChange = { onBrushSizeChange(it.roundToInt()) },
                            )
                            SettingSliderRow(
                                label = "സ്മൂത്ത്‌നസ് (Flow)",
                                value = state.smoothLevel.toFloat(),
                                range = 0f..92f,
                                valueText = "${state.smoothLevel}%",
                                onChange = { onSmoothLevelChange(it.roundToInt()) },
                            )
                            if (state.activeTool in setOf(
                                    DrawTool.CALLIGRAPHY,
                                    DrawTool.REED_PEN,
                                    DrawTool.MARKER,
                                    DrawTool.RIBBON,
                                )
                            ) {
                                SettingSliderRow(
                                    label = "നിബ് ചരിവ് (Angle)",
                                    value = state.nibAngle.toFloat(),
                                    range = 0f..90f,
                                    valueText = "${state.nibAngle}°",
                                    onChange = { onNibAngleChange(it.roundToInt()) },
                                )
                            }
                            HorizontalDivider(color = StudioBorder, modifier = Modifier.padding(vertical = 4.dp))
                            SettingSliderRow(
                                label = "ഇടത് നീക്കം (LSB)",
                                value = state.glyphLsb.toFloat(),
                                range = -150f..100f,
                                valueText = state.glyphLsb.toString(),
                                onChange = { onBearingsChange(it.roundToInt(), state.glyphRsb) },
                            )
                            SettingSliderRow(
                                label = "വലത് അകലം (RSB)",
                                value = state.glyphRsb.toFloat(),
                                range = -100f..120f,
                                valueText = state.glyphRsb.toString(),
                                onChange = { onBearingsChange(state.glyphLsb, it.roundToInt()) },
                            )
                        }
                    }
                }

                // 8. Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ActionStripButton(
                        icon = Icons.AutoMirrored.Filled.Undo,
                        label = "Undo",
                        onClick = onUndo,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("undo_button"),
                    )
                    ActionStripButton(
                        icon = Icons.Default.OpenWith,
                        label = "Move",
                        onClick = onMoveAll,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("move_button"),
                    )
                    ActionStripButton(
                        icon = Icons.Default.DeleteOutline,
                        label = "Clear",
                        onClick = onClear,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clear_button"),
                    )
                    ActionStripButton(
                        icon = Icons.Default.Image,
                        label = "Image",
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_image_button"),
                    )
                }

                // 9. Save & Next Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onSaveGlyph(false) },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = EmeraldDark,
                            contentColor = EmeraldSoft,
                        ),
                        border = BorderStroke(1.dp, EmeraldGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("save_button"),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { onSaveGlyph(true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldGreen,
                            contentColor = EmeraldDark,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(50.dp)
                            .testTag("save_next_button"),
                    ) {
                        Text("Save & Next", fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }

                if (!state.toastMessage.isNullOrBlank()) {
                    Text(
                        text = state.toastMessage,
                        color = EmeraldSoft,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun PasteIconBtn(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = StudioSurfaceDeep,
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun PasteTextBtn(
    icon: ImageVector? = null,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = StudioSurfaceDeep,
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Row(
            modifier = Modifier
                .height(48.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ActionStripButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = StudioSurfaceDeep,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier.height(48.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

@Composable
private fun SettingSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            color = TextMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(116.dp),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(46.dp),
        )
    }
}
