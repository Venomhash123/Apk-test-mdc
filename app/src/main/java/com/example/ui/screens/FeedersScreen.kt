package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.FeederRow
import com.example.ui.ToolkitUiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun FeedersScreen(
    state: ToolkitUiState,
    onAddFeeder: () -> Unit,
    onUpdateFeeder: (String, (FeederRow) -> FeederRow) -> Unit,
    onDeleteFeeder: (String) -> Unit,
    onResetDefaults: () -> Unit,
    countEventsUsingCb: (String) -> Int
) {
    val extra = LocalToolkitColors.current
    val zoom = state.zoomScale
    val hScroll = rememberScrollState()

    var showResetDialog by remember { mutableStateOf(false) }
    var pendingDeleteFeeder by remember { mutableStateOf<FeederRow?>(null) }

    val idxW = (40 * zoom).dp
    val cbW = (76 * zoom).dp
    val kvW = (66 * zoom).dp
    val nameW = (176 * zoom).dp
    val hide33W = (84 * zoom).dp
    val jbW = (84 * zoom).dp
    val delW = 52.dp
    val rowH = (48 * zoom).coerceAtLeast(48f).dp
    val cellFontSp = (13f * zoom).sp
    val headerFontSp = (11.5f * zoom).sp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Control bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, extra.gridBorder)
                ) {
                    Text(
                        text = stringResource(
                            R.string.feeders_count,
                            state.feeders.size,
                            state.config.feedersMaxRows
                        ),
                        fontFamily = JetBrainsMonoFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showResetDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reset_feeders_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.btn_reset_feeders),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Button(
                        onClick = onAddFeeder,
                        enabled = state.feeders.size < state.config.feedersMaxRows,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("add_feeder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.btn_add_feeder),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = extra.gridBorder)

        // Frozen Table Header (CB column frozen on left, rest scrolls horizontally)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.headerBg)
                .border(0.5.dp, extra.gridBorder)
        ) {
            Row(modifier = Modifier.background(extra.headerBg)) {
                HeaderCell("#", idxW, headerFontSp)
                HeaderCell(stringResource(R.string.col_feeder_cb), cbW, headerFontSp)
            }
            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                HeaderCell(stringResource(R.string.col_feeder_kv), kvW, headerFontSp)
                HeaderCell(stringResource(R.string.col_feeder_name), nameW, headerFontSp, TextAlign.Start)
                HeaderCell(stringResource(R.string.col_feeder_hide_33), hide33W, headerFontSp)
                HeaderCell(stringResource(R.string.col_feeder_jack_bus), jbW, headerFontSp)
                HeaderCell("", delW, headerFontSp)
            }
        }

        // Scrollable rows
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            itemsIndexed(
                items = state.feeders,
                key = { _, item -> item.id }
            ) { index, feeder ->
                val isJackBus = feeder.isJackBus.trim().equals("Y", ignoreCase = true)
                val rowBg = when {
                    isJackBus -> extra.jackBusBadgeBg.copy(alpha = if (extra.isDark) 0.42f else 0.55f)
                    index % 2 == 1 -> extra.rowAlt
                    else -> MaterialTheme.colorScheme.surface
                }
                val frozenBg = when {
                    isJackBus -> extra.jackBusBadgeBg.copy(alpha = if (extra.isDark) 0.55f else 0.7f)
                    else -> extra.frozenColBg
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowH)
                        .background(rowBg)
                        .border(0.5.dp, extra.gridBorder.copy(alpha = 0.7f)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Frozen columns
                    Row(modifier = Modifier.background(frozenBg)) {
                        Box(
                            modifier = Modifier
                                .width(idxW)
                                .height(rowH)
                                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontFamily = JetBrainsMonoFont,
                                fontSize = (11f * zoom).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FeederTextCell(
                            value = feeder.cbNo,
                            width = cbW,
                            height = rowH,
                            fontSp = cellFontSp,
                            mono = true,
                            bold = true,
                            placeholder = "CB",
                            textAlign = TextAlign.Center,
                            onValueChange = { newVal ->
                                onUpdateFeeder(feeder.id) { it.copy(cbNo = newVal) }
                            }
                        )
                    }

                    // Horizontally scrollable columns
                    Row(modifier = Modifier.horizontalScroll(hScroll)) {
                        FeederTextCell(
                            value = feeder.kv,
                            width = kvW,
                            height = rowH,
                            fontSp = cellFontSp,
                            mono = true,
                            placeholder = "33",
                            numericOnly = true,
                            textAlign = TextAlign.Center,
                            onValueChange = { newVal ->
                                onUpdateFeeder(feeder.id) { it.copy(kv = newVal) }
                            }
                        )

                        FeederTextCell(
                            value = feeder.name,
                            width = nameW,
                            height = rowH,
                            fontSp = cellFontSp,
                            placeholder = "Feeder name",
                            textAlign = TextAlign.Start,
                            onValueChange = { newVal ->
                                onUpdateFeeder(feeder.id) { it.copy(name = newVal) }
                            }
                        )

                        // hideIn33kV toggle cell ('Y' shows, 'N' hides)
                        val isHidden33 = feeder.hideIn33kV.trim().equals("N", ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .width(hide33W)
                                .height(rowH)
                                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
                                .clickable {
                                    val next = if (isHidden33) "Y" else "N"
                                    onUpdateFeeder(feeder.id) { it.copy(hideIn33kV = next) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isHidden33) MaterialTheme.colorScheme.surfaceVariant
                                else extra.validBadgeBg
                            ) {
                                Text(
                                    text = if (isHidden33) "N (Hide)" else "Y (Show)",
                                    fontFamily = JetBrainsMonoFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = (10.5f * zoom).sp,
                                    color = if (isHidden33) MaterialTheme.colorScheme.onSurfaceVariant
                                    else extra.validBadgeText,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // isJackBus toggle cell ('Y' marks Jack Bus, '' otherwise)
                        Box(
                            modifier = Modifier
                                .width(jbW)
                                .height(rowH)
                                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
                                .clickable {
                                    val next = if (isJackBus) "" else "Y"
                                    onUpdateFeeder(feeder.id) { it.copy(isJackBus = next) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isJackBus) extra.jackBusBadgeBg
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = if (isJackBus) "Y (JB)" else "—",
                                    fontFamily = JetBrainsMonoFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = (11f * zoom).sp,
                                    color = if (isJackBus) extra.jackBusBadgeText
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Delete action
                        Box(
                            modifier = Modifier
                                .width(delW)
                                .height(rowH),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(
                                onClick = { pendingDeleteFeeder = feeder },
                                modifier = Modifier.testTag("delete_feeder_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showResetDialog) {
        ConfirmActionDialog(
            title = stringResource(R.string.dialog_reset_feeders_title),
            message = stringResource(R.string.dialog_reset_feeders_msg),
            confirmLabel = stringResource(R.string.action_reset),
            isDestructive = true,
            onConfirm = {
                showResetDialog = false
                onResetDefaults()
            },
            onDismiss = { showResetDialog = false }
        )
    }

    pendingDeleteFeeder?.let { target ->
        val usedCount = countEventsUsingCb(target.cbNo)
        val warn = if (usedCount > 0) {
            stringResource(R.string.dialog_delete_feeder_warn, usedCount, target.cbNo.trim())
        } else {
            null
        }
        ConfirmActionDialog(
            title = stringResource(R.string.dialog_delete_feeder_title),
            message = stringResource(
                R.string.dialog_delete_feeder_msg,
                target.cbNo.ifBlank { "?" },
                target.name.ifBlank { "Unnamed" }
            ),
            warning = warn,
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                pendingDeleteFeeder = null
                onDeleteFeeder(target.id)
            },
            onDismiss = { pendingDeleteFeeder = null }
        )
    }
}

@Composable
private fun HeaderCell(
    label: String,
    width: Dp,
    fontSp: androidx.compose.ui.unit.TextUnit,
    textAlign: TextAlign = TextAlign.Center
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .width(width)
            .height(40.dp)
            .border(0.5.dp, extra.gridBorder)
            .padding(horizontal = 6.dp),
        contentAlignment = if (textAlign == TextAlign.Start) Alignment.CenterStart else Alignment.Center
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = fontSp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            textAlign = textAlign
        )
    }
}

@Composable
private fun FeederTextCell(
    value: String,
    width: Dp,
    height: Dp,
    fontSp: androidx.compose.ui.unit.TextUnit,
    placeholder: String,
    mono: Boolean = false,
    bold: Boolean = false,
    numericOnly: Boolean = false,
    textAlign: TextAlign = TextAlign.Start,
    onValueChange: (String) -> Unit
) {
    val extra = LocalToolkitColors.current
    var localText by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (localText != value) localText = value
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp),
        contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart
    ) {
        BasicTextField(
            value = localText,
            onValueChange = { raw ->
                localText = raw
                onValueChange(raw)
            },
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = if (mono) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = fontSp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = textAlign
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (numericOnly) KeyboardType.Number else KeyboardType.Text
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart
                ) {
                    if (localText.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = fontSp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            textAlign = textAlign,
                            maxLines = 1
                        )
                    }
                    inner()
                }
            }
        )
    }
}
