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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.zIndex
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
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
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.EventColumnKey
import com.example.ui.ToolkitUiState
import com.example.ui.components.CompactActionButton
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.ExtraColumnTableCell
import com.example.ui.components.FullFormsDialog
import com.example.ui.components.OptionPickerDialog
import com.example.ui.components.PickableValue
import com.example.ui.components.highlightAccentColor
import com.example.ui.components.highlightRowBgColor
import com.example.ui.components.PickerChoice
import com.example.ui.components.TokenDataAddress
import com.example.ui.components.SheetKeyboardAutoScroller
import com.example.ui.components.pinchToZoom
import com.example.ui.components.rememberHairlineDp
import com.example.ui.components.rememberSheetBottomClearance
import com.example.ui.components.syncedHorizontalOffset
import com.example.ui.theme.ColHeaderTone
import com.example.ui.theme.DevanagariFallbackFont
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import com.example.ui.theme.LocalToolkitScale

private data class ActivePickerRequest(
    val rowId: String,
    val rowNumber: Int,
    val column: EventColumnKey,
    val currentValue: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventsScreen(
    state: ToolkitUiState,
    onDateChange: (String) -> Unit,
    onTodayClick: () -> Unit,
    onModeChange: (String) -> Unit,
    onCellChange: (String, EventColumnKey, String) -> Unit,
    onCustomCellChange: (String, String, String) -> Unit = { _, _, _ -> },
    onAddRow: () -> Unit,
    onClearEvents: () -> Unit,
    onLoadSampleDay: () -> Unit = {},
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onDeleteRow: (String) -> Unit,
    onZoomChange: (Float) -> Unit
) {
    val extra = LocalToolkitColors.current
    val scale = LocalToolkitScale.current
    val appS = scale.app
    val sheetS = scale.sheet
    val hairline = rememberHairlineDp()
    val rules = state.config.columnRules
    val evLayout = state.config.eventsLayout
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    var activeEditKey by remember { mutableStateOf<String?>(null) }
    val sheetBottomClearance = rememberSheetBottomClearance()
    val activeRowIndex = remember(activeEditKey, state.events) {
        val rowId = activeEditKey?.substringBefore(':') ?: return@remember null
        state.events.indexOfFirst { it.id == rowId }.takeIf { it >= 0 }
    }
    SheetKeyboardAutoScroller(listState = listState, activeRowIndex = activeRowIndex)

    var showFullForms by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showSampleConfirm by remember { mutableStateOf(false) }
    var activePicker by remember { mutableStateOf<ActivePickerRequest?>(null) }

    fun colBaseW(key: String, fallback: Float): Float =
        evLayout.columnWidths[key]?.takeIf { it > 0 }?.toFloat() ?: fallback

    val cbBase = colBaseW("cbNo", 56f)
    val seBase = colBaseW("se", 73f)
    val flagBase = colBaseW("flag", 61f)
    val takBase = colBaseW("tak", 77f)
    val typeBase = colBaseW("type", 61f)
    val sideBase = colBaseW("side", 84f)
    val reasonBase = colBaseW("reason", 92f)
    val jbBase = colBaseW("jackBusCb", 63f)
    val checkBase = colBaseW("check", 140f)
    val actionsBase = colBaseW("actions", 64f)

    val cbW = (cbBase * sheetS).dp
    val seW = (seBase * sheetS).dp
    val flagW = (flagBase * sheetS).dp
    val takW = (takBase * sheetS).dp
    val typeW = (typeBase * sheetS).dp
    val sideW = (sideBase * sheetS).dp
    val reasonW = (reasonBase * sheetS).dp
    val jbW = (jbBase * sheetS).dp
    val checkW = (checkBase * sheetS).dp
    val actionsW = (actionsBase * sheetS).dp
    val headerH = (26f * sheetS).dp
    val isAutoRowH = evLayout.rowHeightDp <= 0
    val fixedRowH = (evLayout.rowHeightDp.coerceIn(22, 96).toFloat() * sheetS).dp
    val headerFontSp = (8f * sheetS).sp
    val baseCellFont = evLayout.fontSizeSp.coerceIn(7f, 18f)
    val cellFontSp = (baseCellFont * sheetS).sp
    val cellMaxLines = if (isAutoRowH) 4 else if (evLayout.wrapText) 2 else 1
    val visibleExtraCols = remember(state.config.eventsExtraColumns) {
        state.config.eventsExtraColumns.filter { it.visible }
    }
    val extraColW = (76f * sheetS).dp
    val cellPad = (6f * sheetS).dp
    val totalBaseWidthDp = cbBase + seBase + flagBase + takBase + typeBase + sideBase + reasonBase + jbBase + checkBase + actionsBase + (visibleExtraCols.size * 76f)

    // Memoize card/button tokens
    val cardPad = (8f * appS).dp
    val cardGap = (8f * appS).dp
    val cardCorner = (8f * appS).dp
    val btnH = (26f * appS).dp
    val btnCorner = (6f * appS).dp
    val btnFont = (8f * appS).sp
    val btnIcon = (11f * appS).dp
    val labelFont = (8f * appS).sp

    val cellBorderColor = extra.gridBorder
    val rowBorderColor = extra.gridBorder

    val cbChoices = remember(state.feeders) {
        state.feeders
            .filter { it.cbNo.isNotBlank() }
            .distinctBy { it.cbNo.trim() }
            .map { fd ->
                PickerChoice(
                    value = fd.cbNo.trim(),
                    primaryLabel = "CB-${fd.cbNo.trim()}",
                    secondaryLabel = listOf(
                        fd.name.trim(),
                        if (fd.kv.isNotBlank()) "${fd.kv.trim()} kV" else ""
                    ).filter { it.isNotEmpty() }.joinToString(" · "),
                    badge = if (fd.isJackBus.trim().equals("Y", ignoreCase = true)) "JB" else ""
                )
            }
    }

    val jackBusChoices = remember(state.feeders) {
        state.feeders
            .filter { it.cbNo.isNotBlank() && it.isJackBus.trim().equals("Y", ignoreCase = true) }
            .distinctBy { it.cbNo.trim() }
            .map { fd ->
                PickerChoice(
                    value = fd.cbNo.trim(),
                    primaryLabel = "CB-${fd.cbNo.trim()}",
                    secondaryLabel = fd.name.trim().ifEmpty { "Jack Bus" },
                    badge = "JB"
                )
            }
    }

    val flagChoices = remember(state.config.dropdowns.flag) {
        state.config.dropdowns.flag.map {
            PickerChoice(value = it.code, primaryLabel = "${it.code} — ${it.fullForm}")
        }
    }

    val typeChoices = remember(state.config.dropdowns.type) {
        state.config.dropdowns.type.map {
            PickerChoice(value = it.code, primaryLabel = "${it.code} — ${it.fullForm}")
        }
    }

    val sideChoices = remember(state.config.dropdowns.side) {
        state.config.dropdowns.side.map {
            PickerChoice(value = it.code, primaryLabel = "${it.code} — ${it.fullForm}")
        }
    }

    fun focusEditKey(key: String?) {
        activeEditKey = key
        if (key == null) focusManager.clearFocus()
    }

    BackHandler(enabled = activeEditKey != null) {
        focusEditKey(null)
    }

    fun nextEditableTarget(rowIndex: Int, currentCol: EventColumnKey): String? {
        val order = listOf(
            EventColumnKey.SE,
            EventColumnKey.FLAG,
            EventColumnKey.TAK,
            EventColumnKey.TYPE,
            EventColumnKey.SIDE,
            EventColumnKey.REASON,
            EventColumnKey.JACK_BUS_CB
        )
        val startPos = order.indexOf(currentCol) + 1
        for (p in startPos until order.size) {
            val col = order[p]
            if (!rules.get(col).disableManualEntry) {
                return "${state.events[rowIndex].id}:${col.key}"
            }
        }
        val nextIdx = rowIndex + 1
        if (nextIdx < state.events.size) {
            for (col in order) {
                if (!rules.get(col).disableManualEntry) {
                    return "${state.events[nextIdx].id}:${col.key}"
                }
            }
        }
        return null
    }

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
            // Control Card (exact match to 1_events screenshot)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardCorner))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(cardCorner))
                    .padding(cardPad),
                verticalArrangement = Arrangement.spacedBy((6f * appS).dp)
            ) {
                // Row 1: Date + Today + Mode segmented toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy((6f * appS).dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy((3f * appS).dp)
                    ) {
                        Text(
                            text = "Date (mm/dd/yyyy)",
                            fontSize = labelFont,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((4f * appS).dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PickableValue(
                                address = TokenDataAddress(TokenSources.META, "date", displayLabel = "Summary > Date", liveValue = state.date),
                                modifier = Modifier.weight(1f)
                            ) {
                                DateInputBox(
                                    date = state.date,
                                    onDateChange = onDateChange,
                                    height = btnH,
                                    corner = btnCorner,
                                    fontSp = (9.5f * appS).sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            CompactActionButton(
                                onClick = onTodayClick,
                                bgColor = MaterialTheme.colorScheme.surfaceVariant,
                                borderColor = extra.gridBorder,
                                height = btnH,
                                cornerRadius = btnCorner,
                                horizontalPadding = (7f * appS).dp,
                                modifier = Modifier.testTag("today_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Today,
                                    contentDescription = null,
                                    tint = extra.activeNavAccent,
                                    modifier = Modifier.size(btnIcon)
                                )
                                Text(
                                    text = stringResource(R.string.btn_today),
                                    fontSize = btnFont,
                                    fontWeight = FontWeight.SemiBold,
                                    color = extra.activeNavAccent
                                )
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy((3f * appS).dp)
                    ) {
                        Text(
                            text = "Mode (E / R)",
                            fontSize = labelFont,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        PickableValue(
                            address = TokenDataAddress(TokenSources.META, "mode", displayLabel = "Summary > Mode", liveValue = state.mode)
                        ) {
                            ModeSegmentedToggle(
                                mode = state.mode,
                                onModeChange = onModeChange,
                                height = btnH,
                                corner = btnCorner,
                                fontSp = btnFont,
                                horizontalPad = (8f * appS).dp
                            )
                        }
                    }
                }

                // Row 2: Wrapping compact action buttons (26dp high, 8sp text, 6dp corner)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy((5f * appS).dp),
                    verticalArrangement = Arrangement.spacedBy((5f * appS).dp)
                ) {
                    CompactActionButton(
                        onClick = { showFullForms = true },
                        bgColor = if (extra.isDark) Color(0xFF1F1E3F) else Color(0xFFEEF2FF),
                        borderColor = if (extra.isDark) Color(0xFF3E3B75) else Color(0xFFC7D2FE),
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (7f * appS).dp,
                        modifier = Modifier.testTag("full_forms_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = null,
                            tint = if (extra.isDark) Color(0xFFC4B5FD) else Color(0xFF4338CA),
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = stringResource(R.string.btn_full_forms),
                            fontSize = btnFont,
                            fontWeight = FontWeight.Medium,
                            color = if (extra.isDark) Color(0xFFE0E7FF) else Color(0xFF3730A3)
                        )
                    }

                    CompactActionButton(
                        onClick = {
                            if (state.events.any { !it.isCompletelyBlank() }) {
                                showSampleConfirm = true
                            } else {
                                onLoadSampleDay()
                            }
                        },
                        bgColor = MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = extra.gridBorder,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (7f * appS).dp,
                        modifier = Modifier.testTag("sample_day_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = extra.jackBusBadgeText,
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = "Sample Day",
                            fontSize = btnFont,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    CompactActionButton(
                        onClick = { showClearConfirm = true },
                        bgColor = MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = extra.gridBorder,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (7f * appS).dp,
                        modifier = Modifier.testTag("clear_events_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = stringResource(R.string.btn_clear_events),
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
                        modifier = Modifier.testTag("fit_events_button")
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
                        onClick = onAddRow,
                        enabled = state.events.size < state.config.eventsMaxRows,
                        bgColor = MaterialTheme.colorScheme.primary,
                        borderColor = null,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (9f * appS).dp,
                        modifier = Modifier.testTag("add_event_row_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = stringResource(
                                R.string.btn_add_row,
                                state.events.size,
                                state.config.eventsMaxRows
                            ),
                            fontSize = btnFont,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

                HorizontalDivider(thickness = hairline, color = extra.gridBorder)

                // Status line matching screenshot: Valid: 4 · Check errors: 1
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((6f * appS).dp)
                ) {
                    PickableValue(
                        TokenDataAddress(TokenSources.META, "validCount", displayLabel = "Summary > Valid count", liveValue = state.validCount.toString())
                    ) {
                        Text(
                            text = stringResource(R.string.counter_valid, state.validCount),
                            fontFamily = JetBrainsMonoFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (8.5f * appS).sp,
                            color = extra.validBadgeText,
                            modifier = Modifier.testTag("valid_counter")
                        )
                    }
                    Text(
                        text = "·",
                        fontSize = (8.5f * appS).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PickableValue(
                        TokenDataAddress(TokenSources.META, "errorCount", displayLabel = "Summary > Error count", liveValue = state.errorCount.toString())
                    ) {
                        Text(
                            text = stringResource(R.string.counter_errors, state.errorCount),
                            fontFamily = JetBrainsMonoFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (8.5f * appS).sp,
                            color = if (state.errorCount > 0) extra.errorAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("error_counter")
                        )
                    }
                }
            }

            // Events Table Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(cardCorner))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(cardCorner))
            ) {
                // Frozen Colored Header Row (CB frozen left, rest scrolls horizontally)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerH)
                        .zIndex(2f)
                        .background(extra.colCb.bg)
                ) {
                    PickableValue(TokenDataAddress(TokenSources.EVENTS, "cbNo", displayLabel = "Events > Sabhi > CB no.", isColumnHeader = true)) {
                        EventHeaderCell(rules.cbNo.label, cbW, headerH, headerFontSp, cellPad, extra.colCb, hairline)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(hScroll)
                    ) {
                        PickableValue(TokenDataAddress(TokenSources.EVENTS, "se", displayLabel = "Events > Sabhi > Se", isTimeValue = true, isColumnHeader = true)) {
                            EventHeaderCell(rules.se.label, seW, headerH, headerFontSp, cellPad, extra.colSe, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.EVENTS, "flag", displayLabel = "Events > Sabhi > Flag", isColumnHeader = true)) {
                            EventHeaderCell(rules.flag.label, flagW, headerH, headerFontSp, cellPad, extra.colFlag, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.EVENTS, "tak", displayLabel = "Events > Sabhi > Tak", isTimeValue = true, isColumnHeader = true)) {
                            EventHeaderCell(rules.tak.label, takW, headerH, headerFontSp, cellPad, extra.colTak, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.EVENTS, "type", displayLabel = "Events > Sabhi > Type", isColumnHeader = true)) {
                            EventHeaderCell(rules.type.label, typeW, headerH, headerFontSp, cellPad, extra.colType, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.EVENTS, "side", displayLabel = "Events > Sabhi > कारण (Reason)", isColumnHeader = true)) {
                            EventHeaderCell(rules.side.label, sideW, headerH, headerFontSp, cellPad, extra.colSide, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.EVENTS, "evReason", displayLabel = "Events > Sabhi > Remark", isColumnHeader = true)) {
                            EventHeaderCell(rules.reason.label, reasonW, headerH, headerFontSp, cellPad, extra.colFlag, hairline)
                        }
                        PickableValue(TokenDataAddress(TokenSources.EVENTS, "jackBusCb", displayLabel = "Events > Sabhi > Jack Bus CB", isColumnHeader = true)) {
                            EventHeaderCell(rules.jackBusCb.label, jbW, headerH, headerFontSp, cellPad, extra.colJackBus, hairline)
                        }
                        visibleExtraCols.forEach { col ->
                            EventHeaderCell(col.label, extraColW, headerH, headerFontSp, cellPad, extra.colSe, hairline)
                        }
                        EventHeaderCell(stringResource(R.string.col_check), checkW, headerH, headerFontSp, cellPad, extra.colCheck, hairline)
                        EventHeaderCell(stringResource(R.string.col_actions), actionsW, headerH, headerFontSp, cellPad, extra.colActions, hairline, TextAlign.Center)
                    }
                }

                HorizontalDivider(thickness = hairline, color = extra.gridBorder, modifier = Modifier.zIndex(2f))

                // Virtualized Rows: single horizontal gesture + placement-only offset + free-slide under sticky header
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
                            currentZoom = scale.sheetZoom,
                            onZoomChange = onZoomChange
                        )
                ) {
                    itemsIndexed(
                        items = state.events,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "event_row" }
                    ) { index, row ->
                        val validation = state.validationById[row.id]
                        val hasError = validation != null && !validation.isEmpty && !validation.isValid
                        val isValid = validation != null && validation.isValid
                        val hl = state.eventHighlights[row.id]
                        val extraMap = state.eventExtraValues[row.id] ?: row.customValues

                        val rowH = remember(
                            isAutoRowH,
                            fixedRowH,
                            sheetS,
                            baseCellFont,
                            row.cbNo,
                            row.flag,
                            row.type,
                            validation?.checkMessage,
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
                                checkLines(row.cbNo, cbBase)
                                checkLines(row.flag, flagBase)
                                checkLines(row.type, typeBase)
                                checkLines(validation?.checkMessage.orEmpty(), checkBase, 8f)
                                checkLines(hl?.message.orEmpty(), checkBase, 8f)
                                visibleExtraCols.forEach { col ->
                                    checkLines(extraMap[col.id] ?: row.customValues[col.id].orEmpty(), 76f)
                                }
                                ((18f + maxL * (baseCellFont * 1.45f)).coerceIn(32f, 108f) * sheetS).dp
                            }
                        }

                        val rowBg = when {
                            hl != null -> highlightRowBgColor(hl.color)
                            hasError -> extra.errorRowBg
                            else -> MaterialTheme.colorScheme.surface
                        }
                        val cbBg = when {
                            hl != null -> highlightRowBgColor(hl.color)
                            hasError -> extra.errorCbBg
                            else -> extra.frozenColBg
                        }
                        val accentBarColor = when {
                            hl != null -> highlightAccentColor(hl.color)
                            hasError -> extra.errorAccent
                            isValid -> extra.validBadgeText.copy(alpha = 0.65f)
                            else -> extra.gridBorder
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowH)
                                .background(rowBg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val matchedFeeder = remember(state.feeders, row.cbNo) {
                                state.feeders.firstOrNull { it.cbNo.trim().equals(row.cbNo.trim(), ignoreCase = true) }
                            }
                            val fId = matchedFeeder?.id.orEmpty()
                            val fName = matchedFeeder?.name?.takeIf { it.isNotBlank() } ?: if (row.cbNo.isNotBlank()) "CB-${row.cbNo}" else "Event row"
                            val typeHint = remember(row.type) {
                                row.type.trim().uppercase().takeIf { it.isNotEmpty() }?.let { listOf(it) } ?: emptyList()
                            }

                            // Frozen A · CB no. cell with thin status edge bar
                            PickableValue(
                                TokenDataAddress(TokenSources.EVENTS, "cbNo", fId, row.cbNo, "Events > $fName > CB no.", row.cbNo, eventTypesHint = typeHint),
                                modifier = Modifier
                                    .width(cbW)
                                    .height(rowH)
                                    .background(cbBg)
                            ) {
                                Box(modifier = Modifier.width(cbW).height(rowH)) {
                                    EventPickerOrTextCell(
                                        rowId = row.id,
                                        column = EventColumnKey.CB_NO,
                                        value = row.cbNo,
                                        rule = rules.cbNo,
                                        width = cbW,
                                        height = rowH,
                                        fontSp = cellFontSp,
                                        cellPad = cellPad,
                                        hairline = hairline,
                                        borderColor = cellBorderColor,
                                        numeric = false,
                                        isEditing = activeEditKey == "${row.id}:${EventColumnKey.CB_NO.key}",
                                        onStartEdit = { activeEditKey = "${row.id}:${EventColumnKey.CB_NO.key}" },
                                        onStopEdit = { if (activeEditKey == "${row.id}:${EventColumnKey.CB_NO.key}") focusEditKey(null) },
                                        onValueChange = { onCellChange(row.id, EventColumnKey.CB_NO, it) },
                                        onOpenPicker = {
                                            focusEditKey(null)
                                            activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.CB_NO, row.cbNo)
                                        },
                                        maxLines = cellMaxLines,
                                        onNextFocus = { focusEditKey(nextEditableTarget(index, EventColumnKey.CB_NO)) },
                                        tag = "cell_cb_$index"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .width((2f * sheetS).dp)
                                            .height(rowH)
                                            .background(accentBarColor)
                                    )
                                }
                            }

                            // Clipped Right Pane (zero nested ScrollableNodes)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clipToBounds()
                            ) {
                                Row(modifier = Modifier.syncedHorizontalOffset(hScroll)) {
                                    PickableValue(TokenDataAddress(TokenSources.EVENTS, "se", fId, row.cbNo, "Events > $fName > Se", row.se, isTimeValue = true, eventTypesHint = typeHint)) {
                                        EventPickerOrTextCell(
                                            rowId = row.id,
                                            column = EventColumnKey.SE,
                                            value = row.se,
                                            rule = rules.se,
                                            width = seW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = cellBorderColor,
                                            numeric = true,
                                            maxChars = 4,
                                            isEditing = activeEditKey == "${row.id}:${EventColumnKey.SE.key}",
                                            onStartEdit = { activeEditKey = "${row.id}:${EventColumnKey.SE.key}" },
                                            onStopEdit = { if (activeEditKey == "${row.id}:${EventColumnKey.SE.key}") focusEditKey(null) },
                                            onValueChange = { onCellChange(row.id, EventColumnKey.SE, it) },
                                            onOpenPicker = null,
                                            maxLines = cellMaxLines,
                                            onNextFocus = { focusEditKey(nextEditableTarget(index, EventColumnKey.SE)) },
                                            tag = "cell_se_$index"
                                        )
                                    }

                                    PickableValue(TokenDataAddress(TokenSources.EVENTS, "flag", fId, row.cbNo, "Events > $fName > Flag", row.flag, eventTypesHint = typeHint)) {
                                        EventPickerOrTextCell(
                                            rowId = row.id,
                                            column = EventColumnKey.FLAG,
                                            value = row.flag,
                                            rule = rules.flag,
                                            width = flagW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = cellBorderColor,
                                            numeric = false,
                                            isEditing = activeEditKey == "${row.id}:${EventColumnKey.FLAG.key}",
                                            onStartEdit = { activeEditKey = "${row.id}:${EventColumnKey.FLAG.key}" },
                                            onStopEdit = { if (activeEditKey == "${row.id}:${EventColumnKey.FLAG.key}") focusEditKey(null) },
                                            onValueChange = { onCellChange(row.id, EventColumnKey.FLAG, it) },
                                            onOpenPicker = {
                                                focusEditKey(null)
                                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.FLAG, row.flag)
                                            },
                                            maxLines = cellMaxLines,
                                            onNextFocus = { focusEditKey(nextEditableTarget(index, EventColumnKey.FLAG)) },
                                            tag = "cell_flag_$index"
                                        )
                                    }

                                    PickableValue(TokenDataAddress(TokenSources.EVENTS, "tak", fId, row.cbNo, "Events > $fName > Tak", row.tak, isTimeValue = true, eventTypesHint = typeHint)) {
                                        EventPickerOrTextCell(
                                            rowId = row.id,
                                            column = EventColumnKey.TAK,
                                            value = row.tak,
                                            rule = rules.tak,
                                            width = takW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = cellBorderColor,
                                            numeric = true,
                                            maxChars = 4,
                                            isEditing = activeEditKey == "${row.id}:${EventColumnKey.TAK.key}",
                                            onStartEdit = { activeEditKey = "${row.id}:${EventColumnKey.TAK.key}" },
                                            onStopEdit = { if (activeEditKey == "${row.id}:${EventColumnKey.TAK.key}") focusEditKey(null) },
                                            onValueChange = { onCellChange(row.id, EventColumnKey.TAK, it) },
                                            onOpenPicker = null,
                                            maxLines = cellMaxLines,
                                            onNextFocus = { focusEditKey(nextEditableTarget(index, EventColumnKey.TAK)) },
                                            tag = "cell_tak_$index"
                                        )
                                    }

                                    PickableValue(TokenDataAddress(TokenSources.EVENTS, "type", fId, row.cbNo, "Events > $fName > Type", row.type, eventTypesHint = typeHint)) {
                                        EventPickerOrTextCell(
                                            rowId = row.id,
                                            column = EventColumnKey.TYPE,
                                            value = row.type,
                                            rule = rules.type,
                                            width = typeW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = cellBorderColor,
                                            numeric = false,
                                            isEditing = activeEditKey == "${row.id}:${EventColumnKey.TYPE.key}",
                                            onStartEdit = { activeEditKey = "${row.id}:${EventColumnKey.TYPE.key}" },
                                            onStopEdit = { if (activeEditKey == "${row.id}:${EventColumnKey.TYPE.key}") focusEditKey(null) },
                                            onValueChange = { onCellChange(row.id, EventColumnKey.TYPE, it) },
                                            onOpenPicker = {
                                                focusEditKey(null)
                                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.TYPE, row.type)
                                            },
                                            maxLines = cellMaxLines,
                                            onNextFocus = { focusEditKey(nextEditableTarget(index, EventColumnKey.TYPE)) },
                                            tag = "cell_type_$index"
                                        )
                                    }

                                    PickableValue(TokenDataAddress(TokenSources.EVENTS, "side", fId, row.cbNo, "Events > $fName > कारण (Reason)", row.side, eventTypesHint = typeHint)) {
                                        EventPickerOrTextCell(
                                            rowId = row.id,
                                            column = EventColumnKey.SIDE,
                                            value = row.side,
                                            rule = rules.side,
                                            width = sideW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = cellBorderColor,
                                            numeric = false,
                                            isEditing = activeEditKey == "${row.id}:${EventColumnKey.SIDE.key}",
                                            onStartEdit = { activeEditKey = "${row.id}:${EventColumnKey.SIDE.key}" },
                                            onStopEdit = { if (activeEditKey == "${row.id}:${EventColumnKey.SIDE.key}") focusEditKey(null) },
                                            onValueChange = { onCellChange(row.id, EventColumnKey.SIDE, it) },
                                            onOpenPicker = {
                                                focusEditKey(null)
                                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.SIDE, row.side)
                                            },
                                            maxLines = cellMaxLines,
                                            onNextFocus = { focusEditKey(nextEditableTarget(index, EventColumnKey.SIDE)) },
                                            tag = "cell_side_$index"
                                        )
                                    }

                                    PickableValue(TokenDataAddress(TokenSources.EVENTS, "evReason", fId, row.cbNo, "Events > $fName > Remark", row.reason, eventTypesHint = typeHint)) {
                                        EventPickerOrTextCell(
                                            rowId = row.id,
                                            column = EventColumnKey.REASON,
                                            value = row.reason,
                                            rule = rules.reason,
                                            width = reasonW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = cellBorderColor,
                                            numeric = false,
                                            isEditing = activeEditKey == "${row.id}:${EventColumnKey.REASON.key}",
                                            onStartEdit = { activeEditKey = "${row.id}:${EventColumnKey.REASON.key}" },
                                            onStopEdit = { if (activeEditKey == "${row.id}:${EventColumnKey.REASON.key}") focusEditKey(null) },
                                            onValueChange = { onCellChange(row.id, EventColumnKey.REASON, it) },
                                            onOpenPicker = {
                                                focusEditKey(null)
                                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.REASON, row.reason)
                                            },
                                            maxLines = cellMaxLines,
                                            onNextFocus = { focusEditKey(nextEditableTarget(index, EventColumnKey.REASON)) },
                                            tag = "cell_reason_$index"
                                        )
                                    }

                                    PickableValue(TokenDataAddress(TokenSources.EVENTS, "jackBusCb", fId, row.cbNo, "Events > $fName > Jack Bus CB", row.jackBusCb, eventTypesHint = typeHint)) {
                                        EventPickerOrTextCell(
                                            rowId = row.id,
                                            column = EventColumnKey.JACK_BUS_CB,
                                            value = row.jackBusCb,
                                            rule = rules.jackBusCb,
                                            width = jbW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = cellBorderColor,
                                            numeric = true,
                                            isEditing = activeEditKey == "${row.id}:${EventColumnKey.JACK_BUS_CB.key}",
                                            onStartEdit = { activeEditKey = "${row.id}:${EventColumnKey.JACK_BUS_CB.key}" },
                                            onStopEdit = { if (activeEditKey == "${row.id}:${EventColumnKey.JACK_BUS_CB.key}") focusEditKey(null) },
                                            onValueChange = { onCellChange(row.id, EventColumnKey.JACK_BUS_CB, it) },
                                            onOpenPicker = {
                                                focusEditKey(null)
                                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.JACK_BUS_CB, row.jackBusCb)
                                            },
                                            maxLines = cellMaxLines,
                                            onNextFocus = { focusEditKey(nextEditableTarget(index, EventColumnKey.JACK_BUS_CB)) },
                                            tag = "cell_jb_$index"
                                        )
                                    }

                                    visibleExtraCols.forEach { col ->
                                        val valStr = extraMap[col.id] ?: row.customValues[col.id].orEmpty()
                                        val eKey = "${row.id}:x:${col.id}"
                                        ExtraColumnTableCell(
                                            cellKey = eKey,
                                            column = col,
                                            value = valStr,
                                            width = extraColW,
                                            height = rowH,
                                            fontSp = cellFontSp,
                                            cellPad = cellPad,
                                            hairline = hairline,
                                            borderColor = cellBorderColor,
                                            maxLines = cellMaxLines,
                                            isEditing = activeEditKey == eKey,
                                            onStartEdit = { activeEditKey = eKey },
                                            onStopEdit = { if (activeEditKey == eKey) focusEditKey(null) },
                                            onValueChange = { onCustomCellChange(row.id, col.id, it) }
                                        )
                                    }

                                    // H · Check (strict fixed width 140dp scaled)
                                    Box(
                                        modifier = Modifier
                                            .width(checkW)
                                            .height(rowH)
                                            .border(hairline, rowBorderColor)
                                            .padding(horizontal = cellPad, vertical = 2.dp)
                                            .testTag("cell_check_$index"),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        val hlNote = hl?.message?.trim().orEmpty()
                                        when {
                                            hasError -> {
                                                val errTxt = if (hl != null && !hl.countAsError && hlNote.isNotEmpty()) {
                                                    listOf(validation.checkMessage, hlNote).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                                                } else {
                                                    validation.checkMessage
                                                }
                                                Text(
                                                    text = errTxt,
                                                    fontFamily = DevanagariFallbackFont,
                                                    fontSize = (8f * sheetS).sp,
                                                    lineHeight = (10.5f * sheetS).sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = extra.errorAccent,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            hl != null && hlNote.isNotEmpty() -> Text(
                                                text = hlNote,
                                                fontFamily = DevanagariFallbackFont,
                                                fontSize = (8f * sheetS).sp,
                                                lineHeight = (10.5f * sheetS).sp,
                                                fontWeight = FontWeight.Medium,
                                                color = highlightAccentColor(hl.color),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            isValid -> Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Valid",
                                                    tint = extra.validBadgeText,
                                                    modifier = Modifier.size((11f * sheetS).dp)
                                                )
                                                Text(
                                                    text = "OK",
                                                    fontFamily = JetBrainsMonoFont,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = (8.5f * sheetS).sp,
                                                    color = extra.validBadgeText
                                                )
                                            }
                                            else -> Text(text = "", fontSize = (8f * sheetS).sp)
                                        }
                                    }

                                    // Compact row actions
                                    Row(
                                        modifier = Modifier
                                            .width(actionsW)
                                            .height(rowH)
                                            .border(hairline, rowBorderColor),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size((19f * sheetS).dp)
                                                .alpha(if (index > 0) 1f else 0.3f)
                                                .clickable(enabled = index > 0) { onMoveUp(row.id) }
                                                .testTag("move_up_$index"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = stringResource(R.string.action_move_up),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size((12f * sheetS).dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size((19f * sheetS).dp)
                                                .alpha(if (index < state.events.lastIndex) 1f else 0.3f)
                                                .clickable(enabled = index < state.events.lastIndex) { onMoveDown(row.id) }
                                                .testTag("move_down_$index"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDownward,
                                                contentDescription = stringResource(R.string.action_move_down),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size((12f * sheetS).dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size((19f * sheetS).dp)
                                                .clickable { onDeleteRow(row.id) }
                                                .testTag("delete_row_$index"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.action_delete_row),
                                                tint = extra.errorAccent,
                                                modifier = Modifier.size((12f * sheetS).dp)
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

    if (showFullForms) {
        FullFormsDialog(
            dropdowns = state.config.dropdowns,
            onDismiss = { showFullForms = false }
        )
    }

    if (showClearConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.dialog_clear_events_title),
            message = stringResource(R.string.dialog_clear_events_msg),
            confirmLabel = stringResource(R.string.action_clear),
            isDestructive = true,
            onConfirm = {
                showClearConfirm = false
                onClearEvents()
            },
            onDismiss = { showClearConfirm = false }
        )
    }

    if (showSampleConfirm) {
        ConfirmActionDialog(
            title = "Load Sample Day?",
            message = "Abhi ke events ki jagah example substation events bhar diye jayenge.",
            confirmLabel = "Load Sample",
            isDestructive = false,
            onConfirm = {
                showSampleConfirm = false
                onLoadSampleDay()
            },
            onDismiss = { showSampleConfirm = false }
        )
    }

    activePicker?.let { req ->
        val ruleLabel = rules.get(req.column).label
        val (choices, emptyMsg) = when (req.column) {
            EventColumnKey.CB_NO -> cbChoices to stringResource(R.string.picker_empty_cb)
            EventColumnKey.JACK_BUS_CB -> jackBusChoices to stringResource(R.string.picker_empty_jb)
            EventColumnKey.FLAG -> flagChoices to ""
            EventColumnKey.TYPE -> typeChoices to ""
            EventColumnKey.SIDE -> sideChoices to ""
            EventColumnKey.REASON -> emptyList<PickerChoice>() to ""
            else -> emptyList<PickerChoice>() to ""
        }
        OptionPickerDialog(
            title = "Row ${req.rowNumber} · $ruleLabel",
            currentValue = req.currentValue,
            choices = choices,
            emptyMessage = emptyMsg,
            allowClear = true,
            onSelect = { selected ->
                onCellChange(req.rowId, req.column, selected)
                activePicker = null
            },
            onDismiss = { activePicker = null }
        )
    }
}

@Composable
private fun DateInputBox(
    date: String,
    onDateChange: (String) -> Unit,
    height: Dp,
    corner: Dp,
    fontSp: TextUnit,
    modifier: Modifier = Modifier
) {
    val extra = LocalToolkitColors.current
    var localDate by remember { mutableStateOf(date) }
    LaunchedEffect(date) {
        if (localDate != date) localDate = date
    }

    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(extra.topBarBg)
            .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(corner))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = localDate,
            onValueChange = {
                localDate = it
                onDateChange(it)
            },
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = JetBrainsMonoFont,
                fontWeight = FontWeight.Medium,
                fontSize = fontSp,
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(extra.activeNavAccent),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("date_input"),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (localDate.isEmpty()) {
                        Text(
                            text = stringResource(R.string.date_placeholder),
                            fontFamily = JetBrainsMonoFont,
                            fontSize = fontSp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    }
                    inner()
                }
            }
        )
    }
}

@Composable
private fun ModeSegmentedToggle(
    mode: String,
    onModeChange: (String) -> Unit,
    height: Dp,
    corner: Dp,
    fontSp: TextUnit,
    horizontalPad: Dp
) {
    val extra = LocalToolkitColors.current
    val isReport = mode == "R"

    Row(
        modifier = Modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(extra.topBarBg)
            .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(corner))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(corner - 2.dp))
                .background(if (!isReport) MaterialTheme.colorScheme.primary else Color.Transparent)
                .clickable { onModeChange("E") }
                .padding(horizontal = horizontalPad)
                .testTag("mode_entry_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "E · Entry",
                fontWeight = if (!isReport) FontWeight.Bold else FontWeight.Medium,
                fontSize = fontSp,
                color = if (!isReport) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(corner - 2.dp))
                .background(if (isReport) MaterialTheme.colorScheme.primary else Color.Transparent)
                .clickable { onModeChange("R") }
                .padding(horizontal = horizontalPad)
                .testTag("mode_report_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "R · Report",
                fontWeight = if (isReport) FontWeight.Bold else FontWeight.Medium,
                fontSize = fontSp,
                color = if (isReport) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EventHeaderCell(
    label: String,
    width: Dp,
    height: Dp,
    fontSp: TextUnit,
    cellPad: Dp,
    tone: ColHeaderTone,
    hairline: Dp,
    textAlign: TextAlign = TextAlign.Start
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(tone.bg)
            .border(hairline, extra.gridBorder)
            .padding(horizontal = cellPad),
        contentAlignment = if (textAlign == TextAlign.Start) Alignment.CenterStart else Alignment.Center
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = fontSp,
            color = tone.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign
        )
    }
}

@Composable
private fun EventPickerOrTextCell(
    rowId: String,
    column: EventColumnKey,
    value: String,
    rule: ColumnRuleConfig,
    width: Dp,
    height: Dp,
    fontSp: TextUnit,
    cellPad: Dp,
    hairline: Dp,
    borderColor: Color,
    numeric: Boolean,
    maxChars: Int = 0,
    maxLines: Int = 1,
    isEditing: Boolean,
    onStartEdit: () -> Unit,
    onStopEdit: () -> Unit,
    onValueChange: (String) -> Unit,
    onOpenPicker: (() -> Unit)?,
    onNextFocus: () -> Unit,
    tag: String
) {
    val isTime = column == EventColumnKey.SE || column == EventColumnKey.TAK
    val extra = LocalToolkitColors.current

    if (rule.disableManualEntry && onOpenPicker != null) {
        Row(
            modifier = Modifier
                .width(width)
                .height(height)
                .border(hairline, borderColor)
                .clickable(onClick = onOpenPicker)
                .padding(horizontal = cellPad)
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFont,
                fontWeight = FontWeight.Medium,
                fontSize = fontSp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.action_pick),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(11.dp)
            )
        }
    } else if (!isEditing) {
        Row(
            modifier = Modifier
                .width(width)
                .height(height)
                .border(hairline, borderColor)
                .clickable(onClick = onStartEdit)
                .padding(start = cellPad, end = if (onOpenPicker != null) 2.dp else cellPad)
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                fontFamily = if (isTime || value.all { it.isDigit() }) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = fontSp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onOpenPicker != null) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onOpenPicker)
                        .testTag("${tag}_picker"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.action_pick),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    } else {
        val requester = remember(rowId, column) { FocusRequester() }
        var localText by remember(rowId, column) { mutableStateOf(value) }
        LaunchedEffect(rowId, column) {
            try { requester.requestFocus() } catch (_: Exception) { }
        }

        Row(
            modifier = Modifier
                .width(width)
                .height(height)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                .border(1.dp, extra.activeNavAccent)
                .padding(start = cellPad, end = if (onOpenPicker != null) 2.dp else cellPad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = localText,
                onValueChange = { raw ->
                    val next = if (maxChars > 0) raw.take(maxChars) else raw
                    localText = next
                    onValueChange(next)
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = if (isTime) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = fontSp,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { onNextFocus() },
                    onDone = { onStopEdit() }
                ),
                cursorBrush = SolidColor(extra.activeNavAccent),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(requester)
                    .testTag(tag)
            )
            if (onOpenPicker != null) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onOpenPicker)
                        .testTag("${tag}_picker"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.action_pick),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}
