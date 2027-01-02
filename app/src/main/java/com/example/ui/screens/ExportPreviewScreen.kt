package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.ui.StudioUiState
import com.example.ui.theme.CrimsonBg
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanDark
import com.example.ui.theme.NotoMalayalamFamily
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceDeep
import com.example.ui.theme.TextMuted
import kotlin.math.roundToInt

@Composable
fun ExportPreviewScreen(
    state: StudioUiState,
    onPreviewTextChange: (String) -> Unit,
    onFontNameChange: (String) -> Unit,
    onBuildSettingsChange: (Int?, Int?, Int?) -> Unit,
    onApplyAvgSize: () -> Unit,
    onExportToUri: (Uri) -> Unit,
    onRequestResetAll: () -> Unit,
    onAutoUpdateToggle: (Boolean) -> Unit,
    onUpdateRepoChange: (String) -> Unit,
    onCheckUpdatesNow: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onSaveApkToUri: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val createTtfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("font/ttf"),
    ) { uri ->
        if (uri != null) onExportToUri(uri)
    }

    val createOtfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("font/otf"),
    ) { uri ->
        if (uri != null) onExportToUri(uri)
    }

    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
    ) { uri ->
        if (uri != null) onSaveApkToUri(uri)
    }

    val previewFontFamily = remember(state.previewTypeface) {
        state.previewTypeface?.let { FontFamily(it) } ?: NotoMalayalamFamily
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
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.availableUpdate != null) {
                Surface(
                    onClick = onOpenUpdateDialog,
                    shape = RoundedCornerShape(14.dp),
                    color = ElectricCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ElectricCyan),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdateAlt,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "പുതിയ പതിപ്പ് ലഭ്യമാണ് (${state.availableUpdate.tagName})",
                                color = ElectricCyan,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "അപ്ഡേറ്റ് ചെയ്യാൻ ടാപ്പ് ചെയ്യുക",
                                color = TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                Text(
                    text = "1. ഫോണ്ട് പ്രിവ്യൂ (മലയാളം + English ടൈപ്പ് ചെയ്യാം)",
                    style = MaterialTheme.typography.titleSmall,
                )

                OutlinedTextField(
                    value = state.previewText,
                    onValueChange = onPreviewTextChange,
                    placeholder = { Text("ടൈപ്പ് ചെയ്യുക...") },
                    textStyle = TextStyle(
                        fontFamily = previewFontFamily,
                        fontSize = 32.sp,
                        lineHeight = 44.sp,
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
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp)
                        .testTag("preview_text_input"),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.isCompiling) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan,
                        )
                    }
                    Text(
                        text = state.buildStatus,
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                // Font Metrics Controls
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceDeep,
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BuildStepperRow(
                            label = "വലിപ്പം (Size)",
                            value = state.globalScale,
                            range = 50..160,
                            step = 5,
                            valueLabel = "${state.globalScale}%",
                            onValueChange = { onBuildSettingsChange(it, null, null) },
                        )
                        BuildStepperRow(
                            label = "അകലം (Spacing)",
                            value = state.globalSpacing,
                            range = -30..60,
                            step = 4,
                            valueLabel = state.globalSpacing.toString(),
                            onValueChange = { onBuildSettingsChange(null, it, null) },
                        )
                        BuildStepperRow(
                            label = "ചിഹ്നങ്ങളുടെ അടുപ്പം",
                            value = state.signTight,
                            range = 0..65,
                            step = 5,
                            valueLabel = state.signTight.toString(),
                            onValueChange = { onBuildSettingsChange(null, null, it) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ചിഹ്നങ്ങൾ ചേർത്തുവരാൻ അടുപ്പം കൂട്ടുക.",
                                color = TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(
                                onClick = onApplyAvgSize,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Default.Straighten, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Avg Size", style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                Text(
                    text = "2. ഫോണ്ട് പേര് & ഡൗൺലോഡ്",
                    style = MaterialTheme.typography.titleSmall,
                )

                OutlinedTextField(
                    value = state.fontName,
                    onValueChange = onFontNameChange,
                    placeholder = { Text("Font Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("font_name_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            val clean = state.fontName.trim().ifEmpty { "MyMalayalamFont" }
                            createTtfLauncher.launch("$clean.ttf")
                        },
                        enabled = state.savedChars.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ElectricCyanDark,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("download_ttf_button"),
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

                    OutlinedButton(
                        onClick = {
                            val clean = state.fontName.trim().ifEmpty { "MyMalayalamFont" }
                            createOtfLauncher.launch("$clean.otf")
                        },
                        enabled = state.savedChars.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("download_otf_button"),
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

                OutlinedButton(
                    onClick = {
                        val file = state.compiledTtfFile ?: return@OutlinedButton
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "font/ttf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share ${file.name}"))
                    },
                    enabled = state.compiledTtfFile != null && state.compiledTtfFile.exists(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_ttf_button"),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Font")
                }

                if (!state.toastMessage.isNullOrBlank()) {
                    Text(
                        text = state.toastMessage,
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                HorizontalDivider(color = StudioBorder)

                // App Auto-Update Section (placed prominently above Clear All)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceDeep,
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SystemUpdateAlt,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(
                                        text = "3. ആപ്പ് ഓട്ടോ അപ്ഡേറ്റ് (APK Update)",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "Current: v${state.currentAppVersion} (Build ${state.currentAppVersionCode})",
                                        color = TextMuted,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                            Switch(
                                checked = state.autoUpdateEnabled,
                                onCheckedChange = onAutoUpdateToggle,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ElectricCyanDark,
                                    checkedTrackColor = ElectricCyan,
                                ),
                                modifier = Modifier.testTag("auto_update_switch"),
                            )
                        }

                        OutlinedTextField(
                            value = state.updateRepoSlug,
                            onValueChange = onUpdateRepoChange,
                            label = { Text("GitHub Repo (owner/repo)") },
                            placeholder = { Text("username/lipi-studio") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    onCheckUpdatesNow()
                                },
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_repo_input"),
                        )

                        val releaseForDownload = state.availableUpdate ?: state.latestReleaseInfo
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onCheckUpdatesNow()
                                },
                                enabled = !state.isCheckingUpdate && state.apkDownloadProgress == null,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ElectricCyan),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("check_updates_button"),
                            ) {
                                if (state.isCheckingUpdate) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ElectricCyan,
                                    )
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Check Updates", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }

                            if (state.availableUpdate != null) {
                                Button(
                                    onClick = onOpenUpdateDialog,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = ElectricCyanDark,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("open_update_dialog_button"),
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Update ${state.availableUpdate.tagName}",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else if (releaseForDownload?.apkDownloadUrl != null) {
                                OutlinedButton(
                                    onClick = {
                                        saveApkLauncher.launch("LipiStudio-${releaseForDownload.tagName}.apk")
                                    },
                                    enabled = state.apkDownloadProgress == null,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("save_latest_apk_button"),
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Save ${releaseForDownload.tagName}",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (state.apkDownloadProgress != null) {
                            LinearProgressIndicator(
                                progress = { state.apkDownloadProgress / 100f },
                                color = ElectricCyan,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (state.updateStatusText.isNotBlank()) {
                            Text(
                                text = state.updateStatusText,
                                color = if (state.availableUpdate != null) ElectricCyan else TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                HorizontalDivider(color = StudioBorder)

                OutlinedButton(
                    onClick = onRequestResetAll,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CrimsonBg,
                        contentColor = CrimsonSoft,
                    ),
                    border = BorderStroke(1.dp, CrimsonDanger),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reset_all_button"),
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("എല്ലാം മായ്ക്കുക (Clear All Saved Font)")
                }
            }
        }
    }
}
}

@Composable
private fun BuildStepperRow(
    label: String,
    value: Int,
    range: IntRange,
    step: Int,
    valueLabel: String,
    onValueChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = TextMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(102.dp),
        )
        Surface(
            onClick = { onValueChange((value - step).coerceIn(range)) },
            shape = RoundedCornerShape(8.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(16.dp))
            }
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(range)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
            ),
            modifier = Modifier.weight(1f),
        )
        Surface(
            onClick = { onValueChange((value + step).coerceIn(range)) },
            shape = RoundedCornerShape(8.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label", modifier = Modifier.size(16.dp))
            }
        }
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
    }
}
