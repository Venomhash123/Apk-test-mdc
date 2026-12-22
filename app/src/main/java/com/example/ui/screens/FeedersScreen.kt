package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.zIndex
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.engine.TokenSources
import com.example.core.model.CustomTokenConfig
import com.example.core.model.FeederRow
import com.example.ui.ToolkitUiState
import com.example.ui.components.CompactActionButton
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.ExtraColumnTableCell
import com.example.ui.components.PickableValue
import com.example.ui.components.TokenDataAddress
import com.example.ui.components.highlightAccentColor
import com.example.ui.components.highlightRowBgColor
import com.example.ui.components.SheetKeyboardAutoScroller
import com.example.ui.components.pinchToZoom
import com.example.ui.components.rememberHairlineDp
import com.example.ui.components.rememberSheetBottomClearance
import com.example.ui.components.syncedHorizontalOffset
import com.example.ui.theme.ColHeaderTone
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import com.example.ui.theme.LocalToolkitScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedersScreen(
    state: ToolkitUiState,
    onAddFeeder: () -> Unit,
    onUpdateFeeder: (String, (FeederRow) -> FeederRow) -> Unit,
    onCustomCellChange: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteFeeder: (String) -> Unit,
    onResetDefaults: () -> Unit,
    countEventsUsingCb: (String) -> Int,
    findTokensUsingFeeder: (FeederRow) -> List<CustomTokenConfig> = { emptyList() },
    onZoomChange: (Float) -> Unit
) {
    val extra = LocalToolkitColors.current
    val scale = LocalToolkitScale.current
    val appS = scale.app
    val sheetS = scale.sheet
    val hairline = rememberHairlineDp()
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    var activeEditKey by remember { mutableStateOf<String?>(null) }
    val sheetBottomClearance = rememberSheetBottomClearance()
    val activeRowIndex = remember(activeEditKey, state.feeders) {
        val feederId = activeEditKey?.substringBefore(':') ?: return@remember null
        state.feeders.indexOfFirst { it.id == feederId }.takeIf { it >= 0 }
    }
    SheetKeyboardAutoScroller(listState = listState, activeRowIndex = activeRowIndex)

    BackHandler(enabled = activeEditKey != null) {
        activeEditKey = null
        focusManager.clearFocus()
    }

    var showResetDialog by remember { mutableStateOf(false) }
    var pendingDeleteFeeder by remember { mutableStateOf<FeederRow?>(null) }

    val borderColor = extra.gridBorder
    val fdLayout = state.config.feedersLayout
    fun colBaseW(key: String, fallback: Float): Float =
        fdLayout.columnWidths[key]?.takeIf { it > 0 }?.toFloat() ?: fallback
    val cbBase = colBaseW("cbNo", 52f)
    val kvBase = colBaseW("kv", 72f)
    val nameBase = colBaseW("name", 108f)
    val hide33Base = colBaseW("hideIn33kV", 92f)
    val jbBase = colBaseW("isJackBus", 66f)
    val delBase = colBaseW("delete", 32f)
    val cbW = (cbBase * sheetS).dp
    val kvW = (kvBase * sheetS).dp
    val nameW = (nameBase * sheetS).dp
    val hide33W = (hide33Base * sheetS).dp
    val jbW = (jbBase * sheetS).dp
    val delW = (delBase * sheetS).dp
    val headerH = (28f * sheetS).dp
    val isAutoRowH = fdLayout.rowHeightDp <= 0
    val fixedRowH = (fdLayout.rowHeightDp.coerceIn(22, 96).toFloat() * sheetS).dp
    val headerFontSp = (8f * sheetS).sp
    val baseCellFont = fdLayout.fontSizeSp.coerceIn(7f, 18f)
    val cellFontSp = (baseCellFont * sheetS).sp
    val cellMaxLines = if (isAutoRowH) 4 else if (fdLayout.wrapText) 2 else 1
    val visibleExtraCols = remember(state.config.feedersExtraColumns) {
        state.config.feedersExtraColumns.filter { it.visible }
    }
    val hasFeederHlMsg = state.feederHighlights.values.any { it.message.isNotBlank() }
    val hlNoteW = (110f * sheetS).dp
    val extraColW = (76f * sheetS).dp
    val cellPad = (6f * sheetS).dp
    val totalBaseWidthDp = cbBase + kvBase + nameBase + hide33Base + jbBase + delBase +
        (visibleExtraCols.size * 76f) + (if (hasFeederHlMsg) 110f else 0f)

    val cardPad = (8f * appS).dp
    val cardGap = (8f * appS).dp
    val cardCorner = (8f * appS).dp
    val btnH = (26f * appS).dp
    val btnCorner = (6f * appS).dp
    val btnFont = (8f * appS).sp
    val btnIcon = (11f * appS).dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(cardPad)
    ) {
        val fitZoom = remember(maxWidth.value, scale.screenScale) {
            ((maxWidth.value - 2f) / (totalBaseWidthDp * scale.screenScale)).coerceIn(0.7f, 1.6f)
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(cardGap)
        ) {
            // Top Feeders Master List Card (exact match to 4_feeders screenshot)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardCorner))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(cardCorner))
                    .padding(cardPad),
                verticalArrangement = Arrangement.spacedBy((7f * appS).dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((8f * appS).dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size((24f * appS).dp)
                            .clip(RoundedCornerShape((6f * appS).dp))
                            .background(extra.jackBusBadgeBg)
                            .border(BorderStroke(1.dp, extra.jackBusBadgeText.copy(alpha = 0.35f)), RoundedCornerShape((6f * appS).dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = extra.jackBusBadgeText,
                            modifier = Modifier.size((13f * appS).dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.feeders_master_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = (10.5f * appS).sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.feeders_subtitle, state.config.feedersMaxRows),
                            fontSize = (7.8f * appS).sp,
                            lineHeight = (10f * appS).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy((5f * appS).dp),
                    verticalArrangement = Arrangement.spacedBy((5f * appS).dp)
                ) {
                    CompactActionButton(
                        onClick = { showResetDialog = true },
                        bgColor = MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = extra.gridBorder,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (8f * appS).dp,
                        modifier = Modifier.testTag("reset_feeders_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = "Reset Default Feeders",
                            fontSize = btnFont,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    CompactActionButton(
                        onClick = { onZoomChange(fitZoom) },
                        bgColor = MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = extra.gridBorder,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (7f * appS).dp,
                        modifier = Modifier.testTag("fit_feeders_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FitScreen,
                            contentDescription = null,
                            tint = extra.activeNavAccent,
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = stringResource(R.string.btn_fit),
                            fontSize = btnFont,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    CompactActionButton(
                        onClick = onAddFeeder,
                        enabled = state.feeders.size < state.config.feedersMaxRows,
                        bgColor = MaterialTheme.colorScheme.primary,
                        borderColor = null,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (9f * appS).dp,
                        modifier = Modifier.testTag("add_feeder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = "${stringResource(R.string.btn_add_feeder)} (${state.feeders.size}/${state.config.feedersMaxRows})",
                            fontSize = btnFont,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            // Feeders Table Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(cardCorner))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(cardCorner))
            ) {
                // Frozen colored header row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerH)
                        .background(extra.colCb.bg)
                ) {
                    PickableValue(
                        TokenDataAddress(TokenSources.FEEDERS, "cbNo", displayLabel = "Feeders > Sabhi > CB no.", isColumnHeader = true)
                    ) {
                        FeederHeaderCell("A · CB no.", cbW, headerH, headerFontSp, cellPad, extra.colCb, hairline)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(hScroll)
                    ) {
                        PickableValue(TokenDataAddress(TokenSources.FEEDERS, "kv", displayLabel = "Feeders > Sabhi > kV", isColumnHeader = true)) {
                            FeederHeaderCell("B · kV (11/33/132)", kvW, headerH, headerFontSp, cellPad, extra.colFlag, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.FEEDERS, "name", displayLabel = "Feeders > Sabhi > Name", isColumnHeader = true)) {
                            FeederHeaderCell("C · Name", nameW, headerH, headerFontSp, cellPad, extra.colSe, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.FEEDERS, "hideIn33kV", displayLabel = "Feeders > Sabhi > 33 kV me dikhaye", isColumnHeader = true)) {
                            FeederHeaderCell(stringResource(R.string.col_feeder_hide_33_long), hide33W, headerH, headerFontSp, cellPad, extra.colTak, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.FEEDERS, "isJackBus", displayLabel = "Feeders > Sabhi > Jack Bus", isColumnHeader = true)) {
                            FeederHeaderCell(stringResource(R.string.col_feeder_jack_bus_long), jbW, headerH, headerFontSp, cellPad, extra.colSide, hairline)
                        }
                        visibleExtraCols.forEach { col ->
                            PickableValue(TokenDataAddress(TokenSources.FEEDERS, "extra:${col.id}", displayLabel = "Feeders > Sabhi > ${col.label}", isColumnHeader = true)) {
                                FeederHeaderCell(col.label, extraColW, headerH, headerFontSp, cellPad, extra.colSe, hairline)
                            }
                        }
                        if (hasFeederHlMsg) {
                            FeederHeaderCell("Note", hlNoteW, headerH, headerFontSp, cellPad, extra.colCheck, hairline)
                        }
                        FeederHeaderCell("", delW, headerH, headerFontSp, cellPad, extra.colType, hairline)
                    }
                }

                HorizontalDivider(thickness = hairline, color = borderColor, modifier = Modifier.zIndex(2f))

                // Virtualized rows: single horizontal gesture + placement-only offset + free-slide under sticky header
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = sheetBottomClearance),
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .clipToBounds()
                        .scrollable(
                            state = hScroll,
                            orientation = Orientation.Horizontal,
                            reverseDirection = true
                        )
                        .pinchToZoom(
                            currentZoom = state.sheetZoomScale,
                            onZoomChange = onZoomChange
                        )
                ) {
                    itemsIndexed(
                        items = state.feeders,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "feeder_row" }
                    ) { index, feeder ->
                        val isJackBus = feeder.isJackBus.trim().equals("Y", ignoreCase = true)
                        val hl = state.feederHighlights[feeder.id]
                        val extraMap = state.feederExtraValues[feeder.id] ?: feeder.customValues
                        val rowH = remember(
                            isAutoRowH,
                            fixedRowH,
                            sheetS,
                            baseCellFont,
                            feeder.cbNo,
                            feeder.name,
                            hl?.message,
                            extraMap,
                            visibleExtraCols
                        ) {
                            if (!isAutoRowH) fixedRowH
                            else {
                                var maxL = 1
                                fun checkLines(txt: String, colW: Float, fSize: Float = baseCellFont) {
                                    if (txt.isBlank()) return
                                    val cpl = ((colW - 10f) / (fSize * 0.60f)).toInt().coerceAtLeast(4)
                                    val explicit = txt.count { it == '\n' } + 1
                                    val wrapped = ((txt.length + cpl - 1) / cpl).coerceAtLeast(1)
                                    maxL = maxOf(maxL, explicit, wrapped).coerceIn(1, 4)
                                }
                                checkLines(feeder.cbNo, cbBase)
                                checkLines(feeder.name, nameBase)
                                checkLines(hl?.message.orEmpty(), 110f, 8f)
                                visibleExtraCols.forEach { col ->
                                    checkLines(extraMap[col.id] ?: feeder.customValues[col.id].orEmpty(), 76f)
                                }
                                ((18f + maxL * (baseCellFont * 1.45f)).coerceIn(32f, 108f) * sheetS).dp
                            }
                        }
                        val rowBg = when {
                            hl != null -> highlightRowBgColor(hl.color)
                            isJackBus -> extra.jackBusBadgeBg.copy(alpha = if (extra.isDark) 0.45f else 0.55f)
                            else -> MaterialTheme.colorScheme.surface
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowH)
                                .background(rowBg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val fDisplay = feeder.name.ifBlank { "CB-${feeder.cbNo}" }
                            val cbKey = "${feeder.id}:cb"
                            PickableValue(
                                TokenDataAddress(TokenSources.FEEDERS, "cbNo", feeder.id, feeder.cbNo, "Feeders > $fDisplay > CB no.", feeder.cbNo),
                                modifier = Modifier
                                    .width(cbW)
                                    .height(rowH)
                                    .background(if (isJackBus || hl != null) rowBg else extra.frozenColBg)
                            ) {
                                Box(modifier = Modifier.width(cbW).height(rowH)) {
                                    FeederTextCell(
                                    cellKey = cbKey,
                                    value = feeder.cbNo,
                                    width = cbW,
                                    height = rowH,
                                    fontSp = cellFontSp,
                                    cellPad = cellPad,
                                    hairline = hairline,
                                    borderColor = borderColor,
                                    mono = true,
                                    bold = false,
                                    maxLines = cellMaxLines,
                                    placeholder = "",
                                    textAlign = TextAlign.Start,
                                    isEditing = activeEditKey == cbKey,
                                    onStartEdit = { activeEditKey = cbKey },
                                    onStopEdit = { if (activeEditKey == cbKey) activeEditKey = null },
                                    onValueChange = { newVal ->
                                        onUpdateFeeder(feeder.id) { it.copy(cbNo = newVal) }
                                    }
                                )
                                if (hl != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .width((2f * sheetS).dp)
                                            .height(rowH)
                                            .background(highlightAccentColor(hl.color))
                                    )
                                }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clipToBounds()
                            ) {
                                Row(modifier = Modifier.syncedHorizontalOffset(hScroll)) {
                                    val kvKey = "${feeder.id}:kv"
                                    PickableValue(TokenDataAddress(TokenSources.FEEDERS, "kv", feeder.id, feeder.cbNo, "Feeders > $fDisplay > kV", feeder.kv)) {
                                        FeederTextCell(
                                            cellKey = kvKey,
                                            value = feeder.kv,
                                            width = kvW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = borderColor,
                                            mono = true,
                                            placeholder = "",
                                            numericOnly = true,
                                            textAlign = TextAlign.Start,
                                            isEditing = activeEditKey == kvKey,
                                            onStartEdit = { activeEditKey = kvKey },
                                            onStopEdit = { if (activeEditKey == kvKey) activeEditKey = null },
                                            onValueChange = { newVal ->
                                                onUpdateFeeder(feeder.id) { it.copy(kv = newVal) }
                                            }
                                        )
                                    }

                                    val nameKey = "${feeder.id}:name"
                                    PickableValue(TokenDataAddress(TokenSources.FEEDERS, "name", feeder.id, feeder.cbNo, "Feeders > $fDisplay > Name", feeder.name)) {
                                        FeederTextCell(
                                            cellKey = nameKey,
                                            value = feeder.name,
                                            width = nameW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = borderColor,
                                            placeholder = "Feeder name",
                                            maxLines = cellMaxLines,
                                            textAlign = TextAlign.Start,
                                            isEditing = activeEditKey == nameKey,
                                            onStartEdit = { activeEditKey = nameKey },
                                            onStopEdit = { if (activeEditKey == nameKey) activeEditKey = null },
                                            onValueChange = { newVal ->
                                                onUpdateFeeder(feeder.id) { it.copy(name = newVal) }
                                            }
                                        )
                                    }

                                    // D · hideIn33kV toggle cell ('Y' shows, 'N' hides) — plain text matching screenshot
                                    val isHidden33 = feeder.hideIn33kV.trim().equals("N", ignoreCase = true)
                                    PickableValue(TokenDataAddress(TokenSources.FEEDERS, "hideIn33kV", feeder.id, feeder.cbNo, "Feeders > $fDisplay > 33 kV me dikhaye", if (isHidden33) "N" else "Y")) {
                                        Box(
                                            modifier = Modifier
                                                .width(hide33W)
                                                .height(rowH)
                                                .border(hairline, borderColor)
                                                .clickable {
                                                    activeEditKey = null
                                                    val next = if (isHidden33) "Y" else "N"
                                                    onUpdateFeeder(feeder.id) { it.copy(hideIn33kV = next) }
                                                }
                                                .padding(horizontal = cellPad),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = if (isHidden33) "N" else "Y",
                                                fontFamily = JetBrainsMonoFont,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = cellFontSp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    // E · isJackBus toggle cell ('Y' marks Jack Bus, '' otherwise)
                                    PickableValue(TokenDataAddress(TokenSources.FEEDERS, "isJackBus", feeder.id, feeder.cbNo, "Feeders > $fDisplay > Jack Bus", if (isJackBus) "Y" else "")) {
                                        Box(
                                            modifier = Modifier
                                                .width(jbW)
                                                .height(rowH)
                                                .border(hairline, borderColor)
                                                .clickable {
                                                    activeEditKey = null
                                                    val next = if (isJackBus) "" else "Y"
                                                    onUpdateFeeder(feeder.id) { it.copy(isJackBus = next) }
                                                }
                                                .padding(horizontal = cellPad),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = if (isJackBus) "Y" else "",
                                                fontFamily = JetBrainsMonoFont,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = cellFontSp,
                                                color = if (isJackBus) extra.jackBusBadgeText
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    visibleExtraCols.forEach { col ->
                                        val valStr = extraMap[col.id] ?: feeder.customValues[col.id].orEmpty()
                                        val eKey = "${feeder.id}:x:${col.id}"
                                        PickableValue(TokenDataAddress(TokenSources.FEEDERS, "extra:${col.id}", feeder.id, feeder.cbNo, "Feeders > $fDisplay > ${col.label}", valStr)) {
                                            ExtraColumnTableCell(
                                                cellKey = eKey,
                                                column = col,
                                                value = valStr,
                                                width = extraColW,
                                                height = rowH,
                                                fontSp = cellFontSp,
                                                cellPad = cellPad,
                                                hairline = hairline,
                                                borderColor = borderColor,
                                                maxLines = cellMaxLines,
                                                isEditing = activeEditKey == eKey,
                                                onStartEdit = { activeEditKey = eKey },
                                                onStopEdit = { if (activeEditKey == eKey) activeEditKey = null },
                                                onValueChange = { onCustomCellChange(feeder.id, col.id, it) }
                                            )
                                        }
                                    }

                                    if (hasFeederHlMsg) {
                                        Box(
                                            modifier = Modifier
                                                .width(hlNoteW)
                                                .height(rowH)
                                                .border(hairline, borderColor)
                                                .padding(horizontal = cellPad),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (hl != null && hl.message.isNotBlank()) {
                                                Text(
                                                    text = hl.message,
                                                    fontSize = (8f * sheetS).sp,
                                                    color = highlightAccentColor(hl.color),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    // Delete button
                                    Box(
                                        modifier = Modifier
                                            .width(delW)
                                            .height(rowH)
                                            .border(hairline, borderColor)
                                            .clickable { pendingDeleteFeeder = feeder }
                                            .testTag("delete_feeder_$index"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = extra.errorAccent,
                                            modifier = Modifier.size((13f * sheetS).dp)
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
        val depTokens = findTokensUsingFeeder(target)
        val warnParts = mutableListOf<String>()
        if (usedCount > 0) {
            warnParts.add(stringResource(R.string.dialog_delete_feeder_warn, usedCount, target.cbNo.trim()))
        }
        if (depTokens.isNotEmpty()) {
            warnParts.add("Ye custom tokens is feeder se jude hain (delete karne par BROKEN ho jayenge): ${depTokens.joinToString(", ") { "{${it.key}}" }}")
        }
        val warn = warnParts.takeIf { it.isNotEmpty() }?.joinToString("\n")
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
private fun FeederHeaderCell(
    label: String,
    width: Dp,
    height: Dp,
    fontSp: TextUnit,
    cellPad: Dp,
    tone: ColHeaderTone,
    hairline: Dp
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(tone.bg)
            .border(hairline, extra.gridBorder)
            .padding(horizontal = cellPad),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = fontSp,
            lineHeight = (fontSp.value + 1.8f).sp,
            color = tone.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FeederTextCell(
    cellKey: String,
    value: String,
    width: Dp,
    height: Dp,
    fontSp: TextUnit,
    cellPad: Dp,
    hairline: Dp,
    borderColor: Color,
    placeholder: String,
    mono: Boolean = false,
    bold: Boolean = false,
    numericOnly: Boolean = false,
    maxLines: Int = 1,
    textAlign: TextAlign = TextAlign.Start,
    isEditing: Boolean,
    onStartEdit: () -> Unit,
    onStopEdit: () -> Unit,
    onValueChange: (String) -> Unit
) {
    val extra = LocalToolkitColors.current
    if (!isEditing) {
        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .border(hairline, borderColor)
                .clickable(onClick = onStartEdit)
                .padding(horizontal = cellPad),
            contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart
        ) {
            Text(
                text = value.ifEmpty { placeholder },
                fontFamily = if (mono) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                fontWeight = if (bold && value.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = fontSp,
                color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.onSurface,
                textAlign = textAlign,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
        return
    }

    val requester = remember(cellKey) { FocusRequester() }
    var localText by remember(cellKey) { mutableStateOf(value) }
    LaunchedEffect(cellKey) {
        try { requester.requestFocus() } catch (_: Exception) { }
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            .border(1.dp, extra.activeNavAccent)
            .padding(horizontal = cellPad),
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
                keyboardType = if (numericOnly) KeyboardType.Number else KeyboardType.Text,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onStopEdit() }),
            cursorBrush = SolidColor(extra.activeNavAccent),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(requester)
        )
    }
}
