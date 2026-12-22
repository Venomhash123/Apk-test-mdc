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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Today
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.ui.ToolkitUiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.FullFormsDialog
import com.example.ui.components.OptionPickerDialog
import com.example.ui.components.PickerChoice
import com.example.ui.theme.DevanagariFallbackFont
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

private data class ActivePickerRequest(
    val rowId: String,
    val rowNumber: Int,
    val column: EventColumnKey,
    val currentValue: String
)

@Composable
fun EventsScreen(
    state: ToolkitUiState,
    onDateChange: (String) -> Unit,
    onTodayClick: () -> Unit,
    onModeChange: (String) -> Unit,
    onCellChange: (String, EventColumnKey, String) -> Unit,
    onAddRow: () -> Unit,
    onClearEvents: () -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onDeleteRow: (String) -> Unit
) {
    val extra = LocalToolkitColors.current
    val zoom = state.zoomScale
    val rules = state.config.columnRules
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val focusRequesters = remember { mutableStateMapOf<String, FocusRequester>() }

    var showFullForms by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var activePicker by remember { mutableStateOf<ActivePickerRequest?>(null) }

    // Precompute column widths scaled by zoom; Check column is strictly fixed width so errors never resize table
    val idxW = (34 * zoom).dp
    val cbW = (92 * zoom).dp
    val seW = (94 * zoom).dp
    val flagW = (100 * zoom).dp
    val takW = (94 * zoom).dp
    val typeW = (92 * zoom).dp
    val sideW = (84 * zoom).dp
    val jbW = (104 * zoom).dp
    val checkW = (244 * zoom).dp
    val actionsW = 148.dp
    val rowMinH = (52 * zoom).coerceAtLeast(50f).dp
    val cellFontSp = (12.5f * zoom).sp
    val headerFontSp = (11f * zoom).sp

    val feederByCb = remember(state.feeders) {
        state.feeders.filter { it.cbNo.isNotBlank() }.associateBy { it.cbNo.trim() }
    }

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

    fun requestFocusSafe(key: String) {
        try {
            focusRequesters[key]?.requestFocus()
        } catch (_: Exception) {
            focusManager.clearFocus()
        }
    }

    fun nextEditableTarget(rowIndex: Int, currentCol: EventColumnKey): String? {
        val order = listOf(
            EventColumnKey.SE,
            EventColumnKey.FLAG,
            EventColumnKey.TAK,
            EventColumnKey.TYPE,
            EventColumnKey.SIDE,
            EventColumnKey.JACK_BUS_CB
        )
        val startPos = order.indexOf(currentCol) + 1
        for (p in startPos until order.size) {
            val col = order[p]
            if (!rules.get(col).disableManualEntry) {
                return "${state.events[rowIndex].id}:${col.key}"
            }
        }
        // Wrap to next row's Se (or first editable)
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Control Header Panel
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Row 1: Date + Today + Mode Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Date editable pill
                    DateInputBox(
                        date = state.date,
                        onDateChange = onDateChange,
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedButton(
                        onClick = onTodayClick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("today_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Today,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.btn_today),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    // Mode toggle: E · Entry / R · Report
                    ModeSegmentedToggle(
                        mode = state.mode,
                        onModeChange = onModeChange
                    )
                }

                // Row 2: Counters + Action buttons (horizontally scrollable on narrow phones)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Valid counter
                    Surface(
                        color = extra.validBadgeBg,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("valid_counter"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = extra.validBadgeText,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.counter_valid, state.validCount),
                                fontFamily = JetBrainsMonoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = extra.validBadgeText
                            )
                        }
                    }

                    // Error counter
                    Surface(
                        color = if (state.errorCount > 0) extra.errorRowBg
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(8.dp),
                        border = if (state.errorCount > 0) BorderStroke(1.dp, extra.errorAccent.copy(alpha = 0.5f)) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("error_counter"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (state.errorCount > 0) extra.errorAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.counter_errors, state.errorCount),
                                fontFamily = JetBrainsMonoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = if (state.errorCount > 0) extra.errorAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { showFullForms = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_forms_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.btn_full_forms),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_events_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.btn_clear_events),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        onClick = onAddRow,
                        enabled = state.events.size < state.config.eventsMaxRows,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("add_event_row_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                R.string.btn_add_row,
                                state.events.size,
                                state.config.eventsMaxRows
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = extra.gridBorder)

        // Frozen Header Row (CB frozen left, columns B..H + Actions scroll horizontally)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.headerBg)
                .border(0.5.dp, extra.gridBorder)
        ) {
            Row(modifier = Modifier.background(extra.headerBg)) {
                EventHeaderCell("#", idxW, headerFontSp)
                EventHeaderCell(rules.cbNo.label, cbW, headerFontSp)
            }
            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                EventHeaderCell(rules.se.label, seW, headerFontSp)
                EventHeaderCell(rules.flag.label, flagW, headerFontSp)
                EventHeaderCell(rules.tak.label, takW, headerFontSp)
                EventHeaderCell(rules.type.label, typeW, headerFontSp)
                EventHeaderCell(rules.side.label, sideW, headerFontSp)
                EventHeaderCell(rules.jackBusCb.label, jbW, headerFontSp)
                EventHeaderCell(stringResource(R.string.col_check), checkW, headerFontSp, TextAlign.Start)
                EventHeaderCell(stringResource(R.string.col_actions), actionsW, headerFontSp)
            }
        }

        // Virtualized Rows
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            itemsIndexed(
                items = state.events,
                key = { _, item -> item.id }
            ) { index, row ->
                val validation = state.validationById[row.id]
                val hasError = validation != null && !validation.isEmpty && !validation.isValid
                val isValid = validation != null && validation.isValid

                val rowBg = when {
                    hasError -> extra.errorRowBg
                    index % 2 == 1 -> extra.rowAlt
                    else -> MaterialTheme.colorScheme.surface
                }
                val frozenBg = when {
                    hasError -> extra.errorRowBg
                    else -> extra.frozenColBg
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowMinH)
                        .background(rowBg)
                        .border(0.5.dp, extra.gridBorder.copy(alpha = 0.7f)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Frozen Left: Row # + A · CB no.
                    Row(modifier = Modifier.background(frozenBg)) {
                        Box(
                            modifier = Modifier
                                .width(idxW)
                                .height(rowMinH)
                                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasError) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(3.dp)
                                        .height(rowMinH)
                                        .background(extra.errorAccent)
                                )
                            } else if (isValid) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(3.dp)
                                        .height(rowMinH)
                                        .background(extra.validBadgeText)
                                )
                            }
                            Text(
                                text = "${index + 1}",
                                fontFamily = JetBrainsMonoFont,
                                fontSize = (11f * zoom).sp,
                                color = if (hasError) extra.errorAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // A · CB no.
                        val feederHint = feederByCb[row.cbNo.trim()]?.name?.trim().orEmpty()
                        EventPickerOrTextCell(
                            rowId = row.id,
                            column = EventColumnKey.CB_NO,
                            value = row.cbNo,
                            subtitle = if (row.cbNo.isNotBlank() && feederHint.isNotEmpty()) feederHint else "",
                            rule = rules.cbNo,
                            width = cbW,
                            height = rowMinH,
                            fontSp = cellFontSp,
                            numeric = false,
                            focusRequesters = focusRequesters,
                            onValueChange = { onCellChange(row.id, EventColumnKey.CB_NO, it) },
                            onOpenPicker = {
                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.CB_NO, row.cbNo)
                            },
                            onNextFocus = {
                                nextEditableTarget(index, EventColumnKey.CB_NO)?.let { requestFocusSafe(it) }
                            },
                            tag = "cell_cb_$index"
                        )
                    }

                    // Scrollable Right: B..H + Row Actions
                    Row(modifier = Modifier.horizontalScroll(hScroll)) {
                        // B · Se
                        EventPickerOrTextCell(
                            rowId = row.id,
                            column = EventColumnKey.SE,
                            value = row.se,
                            rule = rules.se,
                            width = seW,
                            height = rowMinH,
                            fontSp = cellFontSp,
                            numeric = true,
                            maxChars = 4,
                            focusRequesters = focusRequesters,
                            onValueChange = { onCellChange(row.id, EventColumnKey.SE, it) },
                            onOpenPicker = null,
                            onNextFocus = {
                                nextEditableTarget(index, EventColumnKey.SE)?.let { requestFocusSafe(it) }
                            },
                            tag = "cell_se_$index"
                        )

                        // C · Flag
                        EventPickerOrTextCell(
                            rowId = row.id,
                            column = EventColumnKey.FLAG,
                            value = row.flag,
                            rule = rules.flag,
                            width = flagW,
                            height = rowMinH,
                            fontSp = cellFontSp,
                            numeric = false,
                            focusRequesters = focusRequesters,
                            onValueChange = { onCellChange(row.id, EventColumnKey.FLAG, it) },
                            onOpenPicker = {
                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.FLAG, row.flag)
                            },
                            onNextFocus = {
                                nextEditableTarget(index, EventColumnKey.FLAG)?.let { requestFocusSafe(it) }
                            },
                            tag = "cell_flag_$index"
                        )

                        // D · Tak
                        EventPickerOrTextCell(
                            rowId = row.id,
                            column = EventColumnKey.TAK,
                            value = row.tak,
                            rule = rules.tak,
                            width = takW,
                            height = rowMinH,
                            fontSp = cellFontSp,
                            numeric = true,
                            maxChars = 4,
                            focusRequesters = focusRequesters,
                            onValueChange = { onCellChange(row.id, EventColumnKey.TAK, it) },
                            onOpenPicker = null,
                            onNextFocus = {
                                nextEditableTarget(index, EventColumnKey.TAK)?.let { requestFocusSafe(it) }
                            },
                            tag = "cell_tak_$index"
                        )

                        // E · Type
                        EventPickerOrTextCell(
                            rowId = row.id,
                            column = EventColumnKey.TYPE,
                            value = row.type,
                            rule = rules.type,
                            width = typeW,
                            height = rowMinH,
                            fontSp = cellFontSp,
                            numeric = false,
                            focusRequesters = focusRequesters,
                            onValueChange = { onCellChange(row.id, EventColumnKey.TYPE, it) },
                            onOpenPicker = {
                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.TYPE, row.type)
                            },
                            onNextFocus = {
                                nextEditableTarget(index, EventColumnKey.TYPE)?.let { requestFocusSafe(it) }
                            },
                            tag = "cell_type_$index"
                        )

                        // F · Side
                        EventPickerOrTextCell(
                            rowId = row.id,
                            column = EventColumnKey.SIDE,
                            value = row.side,
                            rule = rules.side,
                            width = sideW,
                            height = rowMinH,
                            fontSp = cellFontSp,
                            numeric = false,
                            focusRequesters = focusRequesters,
                            onValueChange = { onCellChange(row.id, EventColumnKey.SIDE, it) },
                            onOpenPicker = {
                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.SIDE, row.side)
                            },
                            onNextFocus = {
                                nextEditableTarget(index, EventColumnKey.SIDE)?.let { requestFocusSafe(it) }
                            },
                            tag = "cell_side_$index"
                        )

                        // G · Jack Bus CB
                        EventPickerOrTextCell(
                            rowId = row.id,
                            column = EventColumnKey.JACK_BUS_CB,
                            value = row.jackBusCb,
                            rule = rules.jackBusCb,
                            width = jbW,
                            height = rowMinH,
                            fontSp = cellFontSp,
                            numeric = true,
                            focusRequesters = focusRequesters,
                            onValueChange = { onCellChange(row.id, EventColumnKey.JACK_BUS_CB, it) },
                            onOpenPicker = {
                                activePicker = ActivePickerRequest(row.id, index + 1, EventColumnKey.JACK_BUS_CB, row.jackBusCb)
                            },
                            onNextFocus = {
                                val nextKey = nextEditableTarget(index, EventColumnKey.JACK_BUS_CB)
                                if (nextKey != null) requestFocusSafe(nextKey) else focusManager.clearFocus()
                            },
                            tag = "cell_jb_$index"
                        )

                        // H · Check (STRICT fixed width so errors never resize table)
                        Box(
                            modifier = Modifier
                                .width(checkW)
                                .height(rowMinH)
                                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("cell_check_$index"),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            when {
                                hasError -> Text(
                                    text = validation.checkMessage,
                                    fontFamily = DevanagariFallbackFont,
                                    fontSize = (11f * zoom).sp,
                                    lineHeight = (14.5f * zoom).sp,
                                    fontWeight = FontWeight.Medium,
                                    color = extra.errorAccent,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                isValid -> Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Valid",
                                        tint = extra.validBadgeText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "OK",
                                        fontFamily = JetBrainsMonoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (11.5f * zoom).sp,
                                        color = extra.validBadgeText
                                    )
                                }
                                else -> Text(
                                    text = "",
                                    fontSize = (11f * zoom).sp
                                )
                            }
                        }

                        // Row actions (move up, move down, delete)
                        Row(
                            modifier = Modifier
                                .width(actionsW)
                                .height(rowMinH),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            IconButton(
                                onClick = { onMoveUp(row.id) },
                                enabled = index > 0,
                                modifier = Modifier.testTag("move_up_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = stringResource(R.string.action_move_up),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onMoveDown(row.id) },
                                enabled = index < state.events.lastIndex,
                                modifier = Modifier.testTag("move_down_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = stringResource(R.string.action_move_down),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteRow(row.id) },
                                modifier = Modifier.testTag("delete_row_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_delete_row),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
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

    // Full Forms reference dialog
    if (showFullForms) {
        FullFormsDialog(
            dropdowns = state.config.dropdowns,
            onDismiss = { showFullForms = false }
        )
    }

    // Clear Events confirmation dialog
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

    // Column Picker dialog
    activePicker?.let { req ->
        val ruleLabel = rules.get(req.column).label
        val (choices, emptyMsg) = when (req.column) {
            EventColumnKey.CB_NO -> cbChoices to stringResource(R.string.picker_empty_cb)
            EventColumnKey.JACK_BUS_CB -> jackBusChoices to stringResource(R.string.picker_empty_jb)
            EventColumnKey.FLAG -> flagChoices to ""
            EventColumnKey.TYPE -> typeChoices to ""
            EventColumnKey.SIDE -> sideChoices to ""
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
    modifier: Modifier = Modifier
) {
    val extra = LocalToolkitColors.current
    var localDate by remember { mutableStateOf(date) }
    LaunchedEffect(date) {
        if (localDate != date) localDate = date
    }

    Surface(
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extra.gridBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarToday,
                contentDescription = stringResource(R.string.date_label),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            BasicTextField(
                value = localDate,
                onValueChange = {
                    localDate = it
                    onDateChange(it)
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("date_input"),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (localDate.isEmpty()) {
                            Text(
                                text = stringResource(R.string.date_placeholder),
                                fontFamily = JetBrainsMonoFont,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                        inner()
                    }
                }
            )
        }
    }
}

@Composable
private fun ModeSegmentedToggle(
    mode: String,
    onModeChange: (String) -> Unit
) {
    val extra = LocalToolkitColors.current
    val isReport = mode == "R"

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extra.gridBorder)
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (!isReport) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { onModeChange("E") }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("mode_entry_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "E",
                    fontFamily = JetBrainsMonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (!isReport) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isReport) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { onModeChange("R") }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("mode_report_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "R",
                    fontFamily = JetBrainsMonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (isReport) MaterialTheme.colorScheme.onTertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EventHeaderCell(
    label: String,
    width: Dp,
    fontSp: TextUnit,
    textAlign: TextAlign = TextAlign.Center
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .width(width)
            .height(42.dp)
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
    numeric: Boolean,
    maxChars: Int = 0,
    subtitle: String = "",
    focusRequesters: MutableMap<String, FocusRequester>,
    onValueChange: (String) -> Unit,
    onOpenPicker: (() -> Unit)?,
    onNextFocus: () -> Unit,
    tag: String
) {
    val extra = LocalToolkitColors.current

    if (rule.disableManualEntry && onOpenPicker != null) {
        // Pure picker cell (no typing allowed when disableManualEntry is true)
        Row(
            modifier = Modifier
                .width(width)
                .height(height)
                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
                .clickable(onClick = onOpenPicker)
                .padding(horizontal = 6.dp)
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value.ifEmpty { "—" },
                    fontFamily = JetBrainsMonoFont,
                    fontWeight = if (value.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = fontSp,
                    color = if (value.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        fontSize = (fontSp.value - 2.5f).coerceAtLeast(8.5f).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = stringResource(R.string.action_pick),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )
        }
    } else {
        // Editable cell (numeric for Se/Tak, optional picker icon for Jack Bus CB or non-strict dropdowns)
        val focusKey = "$rowId:${column.key}"
        val requester = remember(focusKey) {
            focusRequesters.getOrPut(focusKey) { FocusRequester() }
        }
        var localText by remember(rowId, column) { mutableStateOf(value) }
        LaunchedEffect(value) {
            if (localText != value) localText = value
        }

        Row(
            modifier = Modifier
                .width(width)
                .height(height)
                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
                .padding(start = 6.dp, end = if (onOpenPicker != null) 0.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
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
                        fontFamily = JetBrainsMonoFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = fontSp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { onNextFocus() }
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(requester)
                        .testTag(tag),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (localText.isEmpty()) {
                                Text(
                                    text = if (column == EventColumnKey.SE || column == EventColumnKey.TAK) "hhmm" else "—",
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = (fontSp.value - 1f).sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                )
                            }
                            inner()
                        }
                    }
                )
            }
            if (onOpenPicker != null) {
                IconButton(
                    onClick = onOpenPicker,
                    modifier = Modifier.testTag("${tag}_picker")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = stringResource(R.string.action_pick),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
