package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.zIndex
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.CustomTabEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CustomTabActionType
import com.example.core.model.CustomTabButtonColor
import com.example.core.model.CustomTabButtonConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.ExtraColKind
import com.example.ui.components.CompactActionButton
import com.example.ui.components.ExtraColumnTableCell
import com.example.ui.components.InsertTokenButton
import com.example.ui.components.insertStringAtSelection
import com.example.ui.components.PickableValue
import com.example.ui.components.TokenDataAddress
import com.example.ui.components.customTabButtonBgColor
import com.example.ui.components.customTabIconVector
import com.example.ui.components.highlightAccentColor
import com.example.ui.components.highlightRowBgColor
import com.example.ui.components.SheetKeyboardAutoScroller
import com.example.ui.components.pinchToZoom
import com.example.ui.components.rememberHairlineDp
import com.example.ui.components.rememberSheetBottomClearance
import com.example.ui.components.syncedHorizontalOffset
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import com.example.ui.theme.LocalToolkitScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomTabScreen(
    tab: CustomTabConfig,
    rows: List<CustomTabRow>,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext,
    onCellChange: (rowId: String, colId: String, value: String) -> Unit,
    onAddRow: () -> Unit,
    onClearRows: () -> Unit,
    onDeleteRow: (rowId: String) -> Unit,
    onFillColumn: (colId: String, valueOrTemplate: String) -> Unit,
    onOpenTextReport: () -> Unit,
    onOpenTabTarget: (targetTabId: String) -> Unit,
    onZoomChange: (Float) -> Unit
) {
    val extra = LocalToolkitColors.current
    val scale = LocalToolkitScale.current
    val s = scale.sheet
    val hairline = rememberHairlineDp()
    val hScroll = rememberScrollState()

    val paddedRows = remember(rows, tab.id, tab.defaultRows, tab.maxRows) {
        CustomTabEngine.padRows(rows, tab)
    }
    val evaluatedRows = remember(paddedRows, tab, customTokens, tokenContext) {
        CustomTabEngine.evaluateTabRows(
            tab = tab,
            rows = paddedRows,
            customTokens = customTokens,
            tokenContext = tokenContext
        )
    }
    val visibleCols = remember(tab.columns) { tab.columns.filter { it.visible } }
    val showNoteCol = remember(evaluatedRows) {
        evaluatedRows.any { !it.highlight?.message.isNullOrBlank() }
    }

    var editingKey by remember(tab.id) { mutableStateOf<String?>(null) }
    var editingMeta by remember(tab.id) { mutableStateOf<Pair<String, String>?>(null) } // rowId to colId
    val cellSelections = remember(tab.id) { androidx.compose.runtime.mutableStateMapOf<String, TextRange>() }
    var showExportDialog by remember(tab.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    val sheetBottomClearance = rememberSheetBottomClearance()
    val activeRowIndex = remember(editingMeta, evaluatedRows) {
        val rId = editingMeta?.first ?: return@remember null
        evaluatedRows.indexOfFirst { it.row.id == rId }.takeIf { it >= 0 }
    }
    SheetKeyboardAutoScroller(listState = listState, activeRowIndex = activeRowIndex)

    val numColW = (30f * s).dp
    val dataColW = (96f * s).dp
    val noteColW = (118f * s).dp
    val delColW = (30f * s).dp
    val headerH = (26f * s).dp
    val rowH = (26f * s).dp
    val cellPad = (4f * s).dp
    val fontSp = (8.5f * s).sp
    val headerFontSp = (8f * s).sp

    val headerTones = remember(extra) {
        listOf(
            extra.colSe,
            extra.colTak,
            extra.colFlag,
            extra.colSide,
            extra.colType
        )
    }

    val sourceKey = CustomTabEngine.sourceKey(tab.id)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pinchToZoom(currentZoom = scale.sheetZoom, onZoomChange = onZoomChange)
            .padding(horizontal = (8f * scale.app).dp, vertical = (6f * scale.app).dp),
        verticalArrangement = Arrangement.spacedBy((6f * scale.app).dp)
    ) {
        // Header card matching Phase 6 compact style
        Surface(
            shape = RoundedCornerShape((8f * scale.app).dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extra.gridBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding((8f * scale.app).dp),
                verticalArrangement = Arrangement.spacedBy((6f * scale.app).dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((8f * scale.app).dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size((28f * scale.app).dp)
                            .clip(RoundedCornerShape((6f * scale.app).dp))
                            .background(extra.activeNavAccent.copy(alpha = 0.16f))
                            .border(1.dp, extra.activeNavAccent.copy(alpha = 0.35f), RoundedCornerShape((6f * scale.app).dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = customTabIconVector(tab.icon),
                            contentDescription = null,
                            tint = extra.activeNavAccent,
                            modifier = Modifier.size((15f * scale.app).dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tab.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = (11.5f * scale.app).sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Rows: ${paddedRows.size}/${tab.maxRows} • Columns: ${visibleCols.size}",
                            fontSize = (8.5f * scale.app).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    CompactActionButton(
                        onClick = { showExportDialog = true },
                        bgColor = MaterialTheme.colorScheme.secondaryContainer,
                        borderColor = extra.gridBorder,
                        height = (24f * scale.app).dp,
                        cornerRadius = (6f * scale.app).dp,
                        modifier = Modifier.testTag("custom_tab_copy_list")
                    ) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy list as text",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size((11f * scale.app).dp)
                        )
                        Text(
                            "Text",
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontSize = (8.5f * scale.app).sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (tab.allowAddDelete && paddedRows.size < tab.maxRows) {
                        CompactActionButton(
                            onClick = onAddRow,
                            bgColor = MaterialTheme.colorScheme.primary,
                            borderColor = null,
                            height = (24f * scale.app).dp,
                            cornerRadius = (6f * scale.app).dp,
                            modifier = Modifier.testTag("custom_tab_quick_add_row")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size((11f * scale.app).dp))
                            Text("Row", color = Color.White, fontSize = (8.5f * scale.app).sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Configured action buttons
                if (tab.buttons.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy((5f * scale.app).dp),
                        verticalArrangement = Arrangement.spacedBy((5f * scale.app).dp)
                    ) {
                        tab.buttons.forEach { btn ->
                            val bg = customTabButtonBgColor(btn.color)
                            val txtColor = if (btn.color == CustomTabButtonColor.AMBER) Color(0xFF1A1200) else Color.White
                            CompactActionButton(
                                onClick = { handleButtonAction(btn, onAddRow, onClearRows, onFillColumn, onOpenTextReport, onOpenTabTarget) },
                                bgColor = bg,
                                borderColor = null,
                                height = (24f * scale.app).dp,
                                cornerRadius = (6f * scale.app).dp,
                                modifier = Modifier.testTag("custom_tab_btn_${btn.id}")
                            ) {
                                Text(
                                    text = btn.label,
                                    color = txtColor,
                                    fontSize = (8.5f * scale.app).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Token insertion helper bar when editing a text cell
                editingMeta?.let { (rId, cId) ->
                    val col = visibleCols.firstOrNull { it.id == cId }
                    if (col != null && col.kind == ExtraColKind.TEXT) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Editing: ${col.label}",
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            InsertTokenButton(
                                tokens = customTokens,
                                tokenContext = tokenContext,
                                label = "Insert token",
                                onInsert = { tok ->
                                    val ck = "${tab.id}:$rId:$cId"
                                    val cur = paddedRows.firstOrNull { it.id == rId }?.cells?.get(cId).orEmpty()
                                    val (updated, newSel) = insertStringAtSelection(cur, cellSelections[ck], tok)
                                    cellSelections[ck] = newSel
                                    onCellChange(rId, cId, updated)
                                }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Done",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        editingKey = null
                                        editingMeta = null
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Data table
        if (visibleCols.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Is tab me koi column nahi hai. Customize > My Tabs me columns jodein.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape((8f * scale.app).dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Frozen header row synced with hScroll
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(headerH)
                            .zIndex(2f)
                            .background(extra.frozenColBg)
                            .horizontalScroll(hScroll)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(numColW)
                                .fillMaxHeight()
                                .background(extra.frozenColBg)
                                .border(hairline, extra.gridBorder),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("#", fontFamily = JetBrainsMonoFont, fontWeight = FontWeight.Bold, fontSize = headerFontSp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        visibleCols.forEachIndexed { idx, col ->
                            val tone = headerTones[idx % headerTones.size]
                            PickableValue(
                                address = TokenDataAddress(
                                    source = sourceKey,
                                    column = col.id,
                                    displayLabel = "${tab.name} > ${col.label} (Sabhi rows)",
                                    liveValue = "${evaluatedRows.count { !it.displayCells[col.id].isNullOrBlank() }} rows",
                                    isColumnHeader = true,
                                    isMultiRow = true
                                )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(dataColW)
                                        .fillMaxHeight()
                                        .background(tone.bg)
                                        .border(hairline, extra.gridBorder)
                                        .padding(horizontal = cellPad),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = col.label,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = headerFontSp,
                                        color = tone.text,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (showNoteCol) {
                            Box(
                                modifier = Modifier
                                    .width(noteColW)
                                    .fillMaxHeight()
                                    .background(extra.colFlag.bg)
                                    .border(hairline, extra.gridBorder)
                                    .padding(horizontal = cellPad),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text("Note", fontWeight = FontWeight.Bold, fontSize = headerFontSp, color = extra.colFlag.text)
                            }
                        }
                        if (tab.allowAddDelete) {
                            Box(
                                modifier = Modifier
                                    .width(delColW)
                                    .fillMaxHeight()
                                    .background(extra.frozenColBg)
                                    .border(hairline, extra.gridBorder)
                            )
                        }
                    }

                    HorizontalDivider(thickness = hairline, color = extra.gridBorder, modifier = Modifier.zIndex(2f))

                    // Body rows (free-slide under sticky header + persistent keyboard cushion)
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = sheetBottomClearance),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clipToBounds()
                    ) {
                        itemsIndexed(evaluatedRows, key = { _, ev -> ev.row.id }) { rowIdx, ev ->
                            val hl = ev.highlight
                            val rowBg = hl?.let { highlightRowBgColor(it.color) } ?: Color.Transparent
                            val accentColor = hl?.let { highlightAccentColor(it.color) }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowH)
                                    .background(rowBg)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .syncedHorizontalOffset(hScroll),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(numColW)
                                            .fillMaxHeight()
                                            .background(extra.frozenColBg.copy(alpha = if (hl != null) 0.55f else 1f))
                                            .border(hairline, extra.gridBorder),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${rowIdx + 1}",
                                            fontFamily = JetBrainsMonoFont,
                                            fontSize = fontSp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    visibleCols.forEach { col ->
                                        val ck = "${tab.id}:${ev.row.id}:${col.id}"
                                        val displayVal = ev.displayCells[col.id].orEmpty()
                                        val rawVal = ev.row.cells[col.id].orEmpty()
                                        val isEdit = editingKey == ck
                                        PickableValue(
                                            address = TokenDataAddress(
                                                source = sourceKey,
                                                column = col.id,
                                                rowIdentity = ev.row.id,
                                                displayLabel = "${tab.name} > Row ${rowIdx + 1} > ${col.label}",
                                                liveValue = displayVal
                                            )
                                        ) {
                                            ExtraColumnTableCell(
                                                cellKey = ck,
                                                column = col,
                                                value = if (isEdit) rawVal else displayVal,
                                                width = dataColW,
                                                height = rowH,
                                                fontSp = fontSp,
                                                cellPad = cellPad,
                                                hairline = hairline,
                                                borderColor = extra.gridBorder,
                                                maxLines = 1,
                                                isEditing = isEdit,
                                                onStartEdit = {
                                                    editingKey = ck
                                                    editingMeta = ev.row.id to col.id
                                                },
                                                onStopEdit = {
                                                    if (editingKey == ck) {
                                                        editingKey = null
                                                        editingMeta = null
                                                    }
                                                },
                                                onValueChange = { v -> onCellChange(ev.row.id, col.id, v) },
                                                selection = cellSelections[ck],
                                                onSelectionChange = { sel -> cellSelections[ck] = sel }
                                            )
                                        }
                                    }
                                    if (showNoteCol) {
                                        Box(
                                            modifier = Modifier
                                                .width(noteColW)
                                                .fillMaxHeight()
                                                .border(hairline, extra.gridBorder)
                                                .padding(horizontal = cellPad),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = hl?.message.orEmpty(),
                                                fontSize = fontSp,
                                                color = accentColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (tab.allowAddDelete) {
                                        Box(
                                            modifier = Modifier
                                                .width(delColW)
                                                .fillMaxHeight()
                                                .border(hairline, extra.gridBorder)
                                                .clickable(enabled = paddedRows.size > 1) {
                                                    onDeleteRow(ev.row.id)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete row",
                                                tint = if (paddedRows.size > 1) extra.errorAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                                modifier = Modifier.size((12f * s).dp)
                                            )
                                        }
                                    }
                                }
                                if (accentColor != null) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .fillMaxHeight()
                                            .background(accentColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        val exportText = remember(tab, evaluatedRows, customTokens, tokenContext) {
            val defaultItemTpl = visibleCols.joinToString(" | ") { col ->
                val k = col.label.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_').ifEmpty { col.id }
                "${col.label}: {$k}"
            }
            val effectiveItem = tab.exportItemTemplate.trim().ifEmpty { defaultItemTpl }
            com.example.core.engine.renderTextSectionBlock(
                section = com.example.core.model.TextTemplateSection(
                    id = "tab_export_${tab.id}",
                    title = tab.exportHeader.trim().ifEmpty { "*${tab.name}*" },
                    source = sourceKey,
                    itemTemplate = effectiveItem,
                    itemSeparator = tab.exportSeparator.ifEmpty { "\\n" }
                ),
                date = tokenContext.date,
                context = tokenContext,
                customTokens = customTokens
            ).ifBlank { "(Abhi koi data row nahi hai)" }
        }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("${tab.name} — WhatsApp Text") },
            text = {
                Text(
                    text = exportText,
                    fontSize = 12.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(exportText))
                        Toast.makeText(context, "Text copied!", Toast.LENGTH_SHORT).show()
                        showExportDialog = false
                    },
                    modifier = Modifier.testTag("custom_tab_export_copy_confirm")
                ) {
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

private fun handleButtonAction(
    btn: CustomTabButtonConfig,
    onAddRow: () -> Unit,
    onClearRows: () -> Unit,
    onFillColumn: (String, String) -> Unit,
    onOpenTextReport: () -> Unit,
    onOpenTabTarget: (String) -> Unit
) {
    when (btn.action) {
        CustomTabActionType.ADD_ROW -> onAddRow()
        CustomTabActionType.CLEAR_ROWS -> onClearRows()
        CustomTabActionType.FILL_COLUMN -> {
            if (btn.targetColumnId.isNotBlank()) onFillColumn(btn.targetColumnId, btn.fillValue)
        }
        CustomTabActionType.OPEN_TEXT_REPORT -> onOpenTextReport()
        CustomTabActionType.OPEN_TAB -> {
            if (btn.targetTabId.isNotBlank()) onOpenTabTarget(btn.targetTabId)
        }
    }
}
