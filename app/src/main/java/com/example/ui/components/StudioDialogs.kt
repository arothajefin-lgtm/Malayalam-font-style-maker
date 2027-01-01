package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.SystemUpdateAlt
import com.example.update.AppReleaseInfo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CharGroup
import com.example.data.GlyphCatalog
import com.example.ui.theme.CrimsonBg
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElectricCyanDark
import com.example.ui.theme.ElectricCyanLight
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.NotoMalayalamFamily
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceDeep
import com.example.ui.theme.TextMuted
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CharPickerDialog(
    currentChar: String,
    allChars: List<String>,
    importedPackChars: List<String>,
    savedChars: Set<String>,
    onSelectChar: (String) -> Unit,
    onAddCustomChar: (String) -> Unit,
    onRequestResetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    var customInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val groups = remember(importedPackChars, allChars) {
        buildList {
            if (importedPackChars.isNotEmpty()) {
                add(
                    CharGroup(
                        id = "ttf_imp",
                        jumpTag = "TTF Pack",
                        title = "ലോഡ് ചെയ്ത TTF Pack അക്ഷരങ്ങൾ",
                        chars = importedPackChars,
                    ),
                )
            }
            addAll(GlyphCatalog.defaultGroups)
            val known = flatMap { it.chars }.toSet()
            val extra = allChars.filter { it !in known }
            if (extra.isNotEmpty()) {
                add(
                    CharGroup(
                        id = "custom_grp",
                        jumpTag = null,
                        title = "മറ്റുള്ളവ (Custom)",
                        chars = extra,
                    ),
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f),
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "അക്ഷരം തിരഞ്ഞെടുക്കുക",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close character picker",
                        )
                    }
                }

                // Category jump bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    groups.forEachIndexed { idx, group ->
                        val tag = group.jumpTag
                        if (tag != null) {
                            Surface(
                                onClick = { scope.launch { listState.animateScrollToItem(idx) } },
                                shape = RoundedCornerShape(10.dp),
                                color = StudioSurfaceDeep,
                                border = BorderStroke(1.dp, StudioBorder),
                            ) {
                                Text(
                                    text = tag,
                                    color = ElectricCyanLight,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                // Custom character adder
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { if (it.length <= 12) customInput = it },
                        placeholder = { Text("പുതിയ അക്ഷരം (ഉദാ: ന്ദ, ñ)", maxLines = 1) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            if (customInput.isNotBlank()) {
                                onAddCustomChar(customInput)
                                customInput = ""
                            }
                        },
                        modifier = Modifier.height(52.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ചേർക്കുക")
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(groups, key = { it.id }) { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = group.title,
                                color = TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                group.chars.forEach { ch ->
                                    val isActive = ch == currentChar
                                    val isSaved = ch in savedChars
                                    Surface(
                                        onClick = { onSelectChar(ch) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isActive) ElectricCyanContainer else StudioSurfaceDeep,
                                        border = BorderStroke(
                                            width = if (isActive) 1.5.dp else 1.dp,
                                            color = if (isActive) ElectricCyan else StudioBorder,
                                        ),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .sizeIn(minWidth = 52.dp, minHeight = 48.dp)
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = ch,
                                                fontFamily = NotoMalayalamFamily,
                                                fontSize = 18.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            if (isSaved) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(top = 5.dp)
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(EmeraldGreen),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onRequestResetAll,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CrimsonBg,
                        contentColor = CrimsonSoft,
                    ),
                    border = BorderStroke(1.dp, CrimsonDanger),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("പഴയ ഫോണ്ട് മുഴുവൻ മായ്ക്കുക (Clear All)")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CopyGlyphDialog(
    savedChars: Set<String>,
    loadThumbnail: (String, (Bitmap?) -> Unit) -> Unit,
    onSelectSource: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "വരച്ച അക്ഷരങ്ങളിൽ നിന്ന് പകർത്തുക",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close copy dialog")
                    }
                }

                if (savedChars.isEmpty()) {
                    Text(
                        text = "ആദ്യം കുറഞ്ഞത് ഒരു അക്ഷരമെങ്കിലും വരച്ച് സേവ് ചെയ്യുക!",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                savedChars.forEach { ch ->
                                    var thumb by remember(ch) { mutableStateOf<Bitmap?>(null) }
                                    LaunchedEffect(ch) {
                                        loadThumbnail(ch) { thumb = it }
                                    }
                                    Surface(
                                        onClick = { onSelectSource(ch) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = StudioSurfaceDeep,
                                        border = BorderStroke(1.dp, StudioBorder),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .size(width = 62.dp, height = 66.dp)
                                                .padding(4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            if (thumb != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color.White),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Image(
                                                        bitmap = thumb!!.asImageBitmap(),
                                                        contentDescription = ch,
                                                        modifier = Modifier.size(32.dp),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = ch,
                                                fontFamily = NotoMalayalamFamily,
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResetConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("എല്ലാം മായ്ക്കണോ?") },
        text = {
            Text("മുൻപ് വരച്ച എല്ലാ അക്ഷരങ്ങളും ഫോണ്ടും പൂർണ്ണമായി മായ്ക്കണോ? തിരിച്ചെടുക്കാൻ കഴിയില്ല.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CrimsonDanger,
                    contentColor = Color.White,
                ),
            ) {
                Text("മായ്ക്കുക")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("റദ്ദാക്കുക")
            }
        },
    )
}

@Composable
fun UpdateAvailableDialog(
    currentVersion: String,
    release: AppReleaseInfo,
    onDownloadUpdate: (String) -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.SystemUpdateAlt,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = "പുതിയ പതിപ്പ് ലഭ്യമാണ് (${release.tagName})",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "ഇപ്പോഴത്തെ പതിപ്പ്: v$currentVersion  →  പുതിയത്: ${release.tagName}" +
                        if (release.formattedSize.isNotBlank()) " (${release.formattedSize})" else "",
                    color = ElectricCyan,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                )
                if (release.releaseNotes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StudioSurfaceDeep,
                        border = BorderStroke(1.dp, StudioBorder),
                    ) {
                        Text(
                            text = release.releaseNotes,
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                } else {
                    Text(
                        text = "പുതിയ ഫീച്ചറുകളും ബഗ് പരിഹാരങ്ങളും ഉൾപ്പെടുത്തിയ പുതിയ APK ലഭ്യമാണ്.",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDownloadUpdate(release.primaryActionUrl) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = Color.Black,
                ),
                modifier = Modifier.testTag("confirm_download_update_button"),
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (release.apkDownloadUrl != null) "APK Update" else "Open Release")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (release.apkDownloadUrl != null) {
                    TextButton(onClick = { onOpenReleasePage(release.releasePageUrl) }) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Notes")
                    }
                }
                TextButton(onClick = onSkipVersion) {
                    Text("Skip")
                }
                TextButton(onClick = onDismiss) {
                    Text("Later")
                }
            }
        },
    )
}
