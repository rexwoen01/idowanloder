package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AdmCategory
import com.example.data.model.AdmFormatters
import com.example.data.model.AdmLinkDraft
import com.example.data.model.AdmPostAction
import com.example.data.model.LocalAdmStrings
import com.example.ui.components.GlassChip
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusError

/**
 * ADM-styled Editor dialog matching the user's video:
 * - Matte dark rounded surface with crisp teal accent
 * - Header: Editor + Globe + Eye + Overflow menu
 * - Link field with subtle underline
 * - Name field with inline live "fileSize / freeSpace" readout in teal
 * - Expandable "Advanced (path, speed, etc.)" accordion (Path, Threads slider, Speed limit, Category dropdown, etc.)
 * - Footer: Add (left) | Cancel   Start (right, bold teal)
 */
@Composable
fun AdmEditorDialog(
    draft: AdmLinkDraft,
    freeBytes: Long,
    isProbing: Boolean,
    baseSubfolder: String = "idowanloder/ADM",
    onDraftChange: ((AdmLinkDraft) -> AdmLinkDraft) -> Unit,
    onPasteClipboard: () -> Unit,
    onRefreshProbe: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onAddQueue: () -> Unit,
    onStartNow: () -> Unit,
    onDeleteExisting: () -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val s = LocalAdmStrings.current
    var showAdvanced by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(true) }
    var showOverflow by remember { mutableStateOf(false) }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var speedDraft by remember(draft.speedLimitKbps) {
        mutableStateOf(if (draft.speedLimitKbps > 0) draft.speedLimitKbps.toString() else "")
    }

    val admTeal = if (style.isDark) Color(0xFF4FB5AC) else style.palette.primary
    val surfaceColor = if (style.isDark) Color(0xFF141819) else style.cardElevatedFill
    val borderColor = if (style.isDark) Color.White.copy(alpha = 0.09f) else style.dividerColor
    val underlineColor = if (style.isDark) Color.White.copy(alpha = 0.24f) else style.palette.primary.copy(alpha = 0.45f)
    val pathPreview = remember(baseSubfolder, draft.category, draft.customFolderUri) {
        if (!draft.customFolderUri.isNullOrBlank()) {
            "SAF / ${draft.category.folderName.ifBlank { "Others" }}"
        } else {
            "/storage/emulated/0/Download/$baseSubfolder/${draft.category.folderName.ifBlank { "Others" }}/"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .heightIn(max = 660.dp)
                .border(0.8.dp, borderColor, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            color = surfaceColor,
            tonalElevation = 0.dp,
            shadowElevation = 18.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header row: Editor title + Eye + Globe + Overflow
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = s.editorTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = style.textPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showDetails = !showDetails },
                            modifier = Modifier.testTag("adm_editor_preview_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = s.togglePreviewDesc,
                                tint = if (showDetails) admTeal else style.textMuted,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (draft.url.isNotBlank()) onOpenInBrowser(draft.url.trim())
                                else onOpenInBrowser("")
                            },
                            modifier = Modifier.testTag("adm_editor_browser_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = s.openInBrowserDesc,
                                tint = style.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflow = true },
                                modifier = Modifier.testTag("adm_editor_more_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = s.editorTitle,
                                    tint = style.textSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflow,
                                onDismissRequest = { showOverflow = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(s.pasteClipboard) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) },
                                    onClick = {
                                        showOverflow = false
                                        onPasteClipboard()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(s.refreshBtn) },
                                    leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                                    onClick = {
                                        showOverflow = false
                                        onRefreshProbe()
                                    }
                                )
                                if (draft.existingId != null) {
                                    DropdownMenuItem(
                                        text = { Text(s.deleteFromListBtn, color = StatusError) },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = StatusError) },
                                        onClick = {
                                            showOverflow = false
                                            onDeleteExisting()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (draft.isFromClipboard) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(admTeal.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = null,
                            tint = admTeal,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = s.clipboardPastedToast,
                            style = MaterialTheme.typography.labelSmall,
                            color = admTeal
                        )
                    }
                }

                // Link input (clean ADM underlined style)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.linkLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = style.textPrimary
                        )
                        Text(
                            text = s.pasteClipboard,
                            style = MaterialTheme.typography.labelSmall,
                            color = admTeal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onPasteClipboard() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            if (draft.url.isEmpty()) {
                                Text(
                                    text = s.linkHint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = style.textMuted
                                )
                            }
                            BasicTextField(
                                value = draft.url,
                                onValueChange = { url ->
                                    val trimmed = url.trim()
                                    val guess = if (draft.existingId == null && trimmed.startsWith("http")) {
                                        AdmFormatters.inferFileNameFromUrl(trimmed)
                                    } else draft.fileName
                                    onDraftChange {
                                        it.copy(
                                            url = url,
                                            fileName = if (it.existingId == null && it.fileName.isBlank()) guess else it.fileName,
                                            isFromClipboard = false
                                        )
                                    }
                                },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = style.textPrimary,
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                cursorBrush = SolidColor(admTeal),
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("adm_editor_link_input")
                            )
                        }
                    }
                    HorizontalDivider(color = underlineColor, thickness = 1.dp)
                }

                // Name input with live teal "size / freeSpace" readout (exact video look: Name 10.6g / 61.6g)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.nameLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = style.textPrimary
                        )
                        if (isProbing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.8.dp,
                                color = admTeal
                            )
                        }
                        if (showDetails) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                val sizeStr = if (draft.totalBytes > 0L) {
                                    AdmFormatters.formatCompactBytes(draft.totalBytes)
                                } else "?"
                                val freeStr = AdmFormatters.formatCompactBytes(freeBytes)
                                Text(
                                    text = "$sizeStr / $freeStr",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = admTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = !isProbing) { onRefreshProbe() }
                                        .padding(horizontal = 2.dp)
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        BasicTextField(
                            value = draft.fileName,
                            onValueChange = { name ->
                                val cat = AdmCategory.detect(name)
                                onDraftChange { it.copy(fileName = name, category = cat) }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = style.textPrimary,
                                fontWeight = FontWeight.Normal
                            ),
                            cursorBrush = SolidColor(admTeal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("adm_editor_name_input")
                        )
                    }
                    HorizontalDivider(color = underlineColor, thickness = 1.dp)
                }

                // Expandable Advanced accordion ("Advanced (path, speed, etc.)")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.advancedToggle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = style.textPrimary
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = style.textSecondary
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Path row (underlined ADM style)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = s.editorPathLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = style.textPrimary
                                )
                                Text(
                                    text = s.categoryLabel(draft.category),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = admTeal
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = pathPreview,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = style.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                            HorizontalDivider(color = admTeal.copy(alpha = 0.65f), thickness = 1.dp)
                        }

                        // Threads per download slider (1..9 matching engine)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = s.editorThreadsLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = style.textPrimary
                                )
                                Text(
                                    text = draft.threads.toString(),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = admTeal
                                )
                            }
                            Slider(
                                value = draft.threads.toFloat(),
                                onValueChange = { v -> onDraftChange { it.copy(threads = v.toInt().coerceIn(1, 9)) } },
                                valueRange = 1f..9f,
                                steps = 7,
                                colors = SliderDefaults.colors(
                                    thumbColor = admTeal,
                                    activeTrackColor = admTeal,
                                    inactiveTrackColor = style.dividerColor
                                )
                            )
                        }

                        // Download speed row (MAX / limit)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = s.editorSpeedLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = style.textPrimary
                                )
                                Text(
                                    text = if (draft.speedLimitKbps <= 0) s.editorSpeedMax else "${draft.speedLimitKbps} KB/s",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = admTeal
                                )
                            }
                            Slider(
                                value = if (draft.speedLimitKbps <= 0) 0f else draft.speedLimitKbps.coerceIn(0, 10240).toFloat(),
                                onValueChange = { v ->
                                    val kbps = (v.toInt() / 128) * 128
                                    speedDraft = if (kbps > 0) kbps.toString() else ""
                                    onDraftChange { it.copy(speedLimitKbps = kbps) }
                                },
                                valueRange = 0f..10240f,
                                colors = SliderDefaults.colors(
                                    thumbColor = admTeal,
                                    activeTrackColor = admTeal,
                                    inactiveTrackColor = style.dividerColor
                                )
                            )
                        }

                        // Category dropdown selector (exact ADM style!)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = s.editorCategoryLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = style.textPrimary
                            )
                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showCategoryMenu = true }
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = s.categoryLabel(draft.category),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = style.textPrimary
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = null,
                                        tint = style.textSecondary
                                    )
                                }
                                DropdownMenu(
                                    expanded = showCategoryMenu,
                                    onDismissRequest = { showCategoryMenu = false }
                                ) {
                                    AdmCategory.selectableCategories.forEach { cat ->
                                        DropdownMenuItem(
                                            text = { Text(s.categoryLabel(cat)) },
                                            onClick = {
                                                showCategoryMenu = false
                                                onDraftChange { it.copy(category = cat) }
                                            }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = underlineColor, thickness = 1.dp)
                        }

                        // Pre-allocate toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = s.preallocateField,
                                style = MaterialTheme.typography.bodySmall,
                                color = style.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = draft.preallocate,
                                onCheckedChange = { on -> onDraftChange { it.copy(preallocate = on) } },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = admTeal
                                )
                            )
                        }

                        // Speed exact input & schedule row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditorSmallInput(
                                label = s.speedLimitField,
                                value = speedDraft,
                                placeholder = s.speedUnlimited,
                                keyboardType = KeyboardType.Number,
                                accentColor = admTeal,
                                modifier = Modifier.weight(1f)
                            ) { txt ->
                                speedDraft = txt.filter { it.isDigit() }
                                onDraftChange { it.copy(speedLimitKbps = speedDraft.toIntOrNull() ?: 0) }
                            }
                            EditorSmallInput(
                                label = s.scheduleField,
                                value = draft.scheduledTime,
                                placeholder = s.scheduleHint,
                                accentColor = admTeal,
                                modifier = Modifier.weight(1f)
                            ) { txt ->
                                onDraftChange { it.copy(scheduledTime = txt) }
                            }
                        }

                        EditorSmallInput(
                            label = s.userAgentField,
                            value = draft.userAgent,
                            placeholder = s.userAgentHint,
                            accentColor = admTeal
                        ) { txt ->
                            onDraftChange { it.copy(userAgent = txt) }
                        }
                        EditorSmallInput(
                            label = s.refererField,
                            value = draft.referer,
                            placeholder = "https://",
                            accentColor = admTeal
                        ) { txt ->
                            onDraftChange { it.copy(referer = txt) }
                        }

                        Text(
                            text = s.postActionField,
                            style = MaterialTheme.typography.labelSmall,
                            color = style.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AdmPostAction.entries.forEach { action ->
                                GlassChip(
                                    text = s.postActionLabel(action),
                                    selected = draft.postAction == action,
                                    onClick = { onDraftChange { it.copy(postAction = action) } }
                                )
                            }
                        }
                    }
                }

                // Bottom ADM action row: Add (left) | Cancel   Start (right, bold teal)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onAddQueue,
                        modifier = Modifier.testTag("adm_editor_add_btn")
                    ) {
                        Text(
                            text = s.addToQueueBtn,
                            color = style.textPrimary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("adm_editor_cancel_btn")
                        ) {
                            Text(
                                text = s.cancelBtn,
                                color = style.textSecondary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                        TextButton(
                            onClick = onStartNow,
                            modifier = Modifier.testTag("adm_editor_start_btn")
                        ) {
                            Text(
                                text = s.startBtn,
                                color = admTeal,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (draft.existingId != null) {
                    HorizontalDivider(color = borderColor)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onDeleteExisting() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, null, tint = StatusError, modifier = Modifier.size(18.dp))
                            Text(text = s.deleteFromListBtn, color = StatusError, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showAdvanced = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, null, tint = style.textSecondary, modifier = Modifier.size(18.dp))
                            Text(text = s.renameDownloadBtn, color = style.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorSmallInput(
    label: String,
    value: String,
    placeholder: String,
    accentColor: Color,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    val style = LocalGlassStyle.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = style.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = if (style.isDark) 0.06f else 0.72f))
                    .border(0.8.dp, style.dividerColor, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodySmall,
                        color = style.textMuted,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        color = style.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    cursorBrush = SolidColor(accentColor),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
