package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.font.LegacyPreset
import com.example.ui.StudioUiState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElectricCyanDark
import com.example.ui.theme.ElectricCyanLight
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NotoMalayalamFamily
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceDeep
import com.example.ui.theme.TextMuted

@Composable
fun ConverterScreen(
    state: StudioUiState,
    onSelectPreset: (LegacyPreset) -> Unit,
    onLoadCustomMapUri: (Uri) -> Unit,
    onExportMapJsonUri: (Uri) -> Unit,
    onLoadLegacyTtfUri: (Uri) -> Unit,
    onConvertedFontNameChange: (String) -> Unit,
    onConvertedPreviewTextChange: (String) -> Unit,
    onExportConvertedFontUri: (Uri, String) -> Unit,
    onImportConvertedToStudio: () -> Unit,
    onLegacyInputTextChange: (String) -> Unit,
    onToggleDirection: () -> Unit,
    onExportConvertedTextUri: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copiedNotice by remember { mutableStateOf(false) }

    val openLegacyTtfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onLoadLegacyTtfUri(uri)
    }

    val saveUnicodeTtfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("font/ttf"),
    ) { uri ->
        if (uri != null) onExportConvertedFontUri(uri, "ttf")
    }

    val saveUnicodeOtfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("font/otf"),
    ) { uri ->
        if (uri != null) onExportConvertedFontUri(uri, "otf")
    }

    val saveTextLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) onExportConvertedTextUri(uri)
    }

    val openJsonMapLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onLoadCustomMapUri(uri)
    }

    val saveJsonMapLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) onExportMapJsonUri(uri)
    }

    val convertedFontFamily = remember(state.convertedTypeface) {
        state.convertedTypeface?.let { FontFamily(it) } ?: NotoMalayalamFamily
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Preset Selector Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "ASCII / Legacy എൻകോഡിംഗ് തിരഞ്ഞെടുക്കുക",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LegacyPreset.entries.forEach { preset ->
                            val selected = state.customJsonMap == null && state.converterPreset == preset
                            Surface(
                                onClick = { onSelectPreset(preset) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) ElectricCyanContainer else StudioSurfaceDeep,
                                border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioBorder),
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = preset.title,
                                        color = if (selected) ElectricCyanLight else MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = preset.subtitle,
                                        color = TextMuted,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { openJsonMapLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (state.customJsonMap != null) ElectricCyan else StudioBorder,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("load_json_map_button"),
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = state.customMapName ?: "Load Map (.json)",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val fileName = if (state.converterPreset == LegacyPreset.FML) "fml_map.json" else "mltt_map.json"
                                saveJsonMapLauncher.launch(fileName)
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_json_map_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Export Map (.json)",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Card 1: Legacy .ttf Font File -> Unicode .ttf Converter & Download
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Transform,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "1. Legacy ഫോണ്ട് → Unicode (.ttf / .otf)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }

                    Text(
                        text = "പഴയ ML-TT / FML ASCII (.ttf അല്ലെങ്കിൽ .otf) ഫയൽ തിരഞ്ഞെടുത്ത് Unicode മലയാളം .ttf / .otf ആക്കി ഡൗൺലോഡ് ചെയ്യാം.",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )

                    Button(
                        onClick = {
                            openLegacyTtfLauncher.launch(
                                arrayOf(
                                    "font/ttf",
                                    "font/otf",
                                    "application/font-sfnt",
                                    "application/vnd.ms-opentype",
                                    "application/x-font-ttf",
                                    "application/octet-stream",
                                    "*/*",
                                ),
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyanContainer,
                            contentColor = ElectricCyanLight,
                        ),
                        border = BorderStroke(1.dp, ElectricCyan),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("pick_legacy_ttf_button"),
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.legacySourceName.isBlank()) {
                                "Legacy ASCII .ttf / .otf തിരഞ്ഞെടുക്കുക"
                            } else {
                                "മാറ്റുക: ${state.legacySourceName}"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.isConvertingFont) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ElectricCyan,
                            )
                        }
                        Text(
                            text = state.converterFontStatus,
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    if (state.legacySlots.isNotEmpty()) {
                        // Sample mapped slots preview
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.legacySlots.take(24).forEach { slot ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = StudioSurfaceDeep,
                                    border = BorderStroke(1.dp, StudioBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "${slot.legacyLabel} → ${slot.targetUnicodeChar}",
                                            fontFamily = NotoMalayalamFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyanLight,
                                        )
                                        if (state.convertedTypeface != null) {
                                            Text(
                                                text = slot.targetUnicodeChar,
                                                fontFamily = convertedFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Live preview box in converted Unicode font
                        OutlinedTextField(
                            value = state.convertedPreviewText,
                            onValueChange = onConvertedPreviewTextChange,
                            textStyle = TextStyle(
                                fontFamily = convertedFontFamily,
                                fontSize = 28.sp,
                                lineHeight = 38.sp,
                                color = Color.Black,
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White,
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = StudioBorder,
                                focusedTextColor = Color.Black,
                                unfocusedTextColor = Color.Black,
                                cursorColor = Color.Black,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 110.dp),
                        )

                        OutlinedTextField(
                            value = state.convertedFontName,
                            onValueChange = onConvertedFontNameChange,
                            label = { Text("Converted Font Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (state.legacySlots.any { it.loops.isNotEmpty() }) {
                            OutlinedButton(
                                onClick = onImportConvertedToStudio,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = EmeraldDark,
                                    contentColor = EmeraldSoft,
                                ),
                                border = BorderStroke(1.dp, EmeraldGreen),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("import_legacy_to_studio_button"),
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Draw Studio-യിലേക്ക് Import ചെയ്ത് തിരുത്തുക",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Always-visible Font Download & Share controls (.ttf and .otf)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val clean = state.convertedFontName.trim().ifEmpty { "ConvertedUnicodeFont" }
                                saveUnicodeTtfLauncher.launch("$clean.ttf")
                            },
                            enabled = state.legacySlots.isNotEmpty() && !state.isConvertingFont,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = ElectricCyanDark,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("download_converted_ttf_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Download .ttf",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Button(
                            onClick = {
                                val clean = state.convertedFontName.trim().ifEmpty { "ConvertedUnicodeFont" }
                                saveUnicodeOtfLauncher.launch("$clean.otf")
                            },
                            enabled = state.legacySlots.isNotEmpty() && !state.isConvertingFont,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyanContainer,
                                contentColor = ElectricCyanLight,
                            ),
                            border = BorderStroke(1.dp, ElectricCyan),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("download_converted_otf_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Download .otf",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (state.convertedTtfFile != null) {
                        OutlinedButton(
                            onClick = {
                                val file = state.convertedTtfFile ?: return@OutlinedButton
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                val mime = if (file.name.endsWith(".otf", ignoreCase = true)) "font/otf" else "font/ttf"
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = mime
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Share Converted Font (${state.convertedTtfFile.name})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (!state.converterToast.isNullOrBlank()) {
                        HorizontalDivider(color = StudioBorder)
                        Text(
                            text = state.converterToast,
                            color = EmeraldSoft,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Card 2: Legacy ASCII Text <-> Unicode Text Converter & Download
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (state.reverseAsciiMode) {
                                "2. Unicode → ASCII (ML-TT/FML)"
                            } else {
                                "2. ASCII (ML-TT/FML) → Unicode"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = onToggleDirection,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.SwapVert, contentDescription = "Swap direction", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "തിരിക്കുക",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.legacyInputText,
                        onValueChange = {
                            copiedNotice = false
                            onLegacyInputTextChange(it)
                        },
                        label = {
                            Text(
                                if (state.reverseAsciiMode) "യൂണികോഡ് മലയാളം നൽകുക" else "ASCII / ML-TT ടെക്സ്റ്റ് നൽകുക (ഉദാ: aebmfw)",
                            )
                        },
                        textStyle = TextStyle(
                            fontFamily = if (state.reverseAsciiMode) NotoMalayalamFamily else JetBrainsMonoFamily,
                            fontSize = 15.sp,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp)
                            .testTag("legacy_text_input"),
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioSurfaceDeep,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (state.reverseAsciiMode) "ASCII (ML-TT/FML) ഫലം:" else "Unicode ഫലം:",
                                color = TextMuted,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                text = state.convertedUnicodeText.ifBlank { "—" },
                                fontFamily = if (state.reverseAsciiMode) JetBrainsMonoFamily else NotoMalayalamFamily,
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                                color = Color.White,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(state.convertedUnicodeText))
                                copiedNotice = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("copy_converted_text_button"),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (copiedNotice) "Copied!" else "Copy",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Button(
                            onClick = {
                                val fileName = if (state.reverseAsciiMode) "converted_ascii.txt" else "converted_unicode.txt"
                                saveTextLauncher.launch(fileName)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldGreen,
                                contentColor = EmeraldDark,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                                .testTag("download_converted_txt_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Save Text (.txt)",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
