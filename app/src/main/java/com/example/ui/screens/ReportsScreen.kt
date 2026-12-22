package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.model.RegisterBlock
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.Report33Row
import com.example.ui.ReportSubTab
import com.example.ui.ToolkitUiState
import com.example.ui.components.ExcelFillDialog
import com.example.ui.components.PdfExportDialog
import com.example.ui.theme.DevanagariFallbackFont
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun ReportsScreen(
    state: ToolkitUiState,
    onSelectReportTab: (ReportSubTab) -> Unit,
    onSwitchToReportMode: () -> Unit,
    onGenerateText: () -> String,
    onSaveHistory: () -> Unit
) {
    val extra = LocalToolkitColors.current
    val context = LocalContext.current
    var textDialogValue by remember { mutableStateOf<String?>(null) }
    var showPdfDialog by remember { mutableStateOf(false) }
    var showExcelDialog by remember { mutableStateOf(false) }
    var showAskSaveDialog by remember { mutableStateOf(false) }

    if (state.mode != "R") {
        PausedReportsView(
            validCount = state.validCount,
            errorCount = state.errorCount,
            onSwitchToReportMode = onSwitchToReportMode
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Sub-tabs + Generate Text button
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${state.date} · Valid: ${state.validCount} · Errors: ${state.errorCount}",
                        fontFamily = JetBrainsMonoFont,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showExcelDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("export_excel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TableView,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.btn_excel),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        OutlinedButton(
                            onClick = { showPdfDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("export_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.btn_pdf),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Button(
                            onClick = { textDialogValue = onGenerateText() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("generate_text_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.btn_generate_text),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = state.activeReportTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = state.activeReportTab == ReportSubTab.REGISTER,
                        onClick = { onSelectReportTab(ReportSubTab.REGISTER) },
                        text = {
                            Text(
                                text = stringResource(R.string.report_tab_register),
                                fontWeight = if (state.activeReportTab == ReportSubTab.REGISTER) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("report_subtab_register")
                    )
                    Tab(
                        selected = state.activeReportTab == ReportSubTab.REPORT_33KV,
                        onClick = { onSelectReportTab(ReportSubTab.REPORT_33KV) },
                        text = {
                            Text(
                                text = stringResource(R.string.report_tab_33kv),
                                fontWeight = if (state.activeReportTab == ReportSubTab.REPORT_33KV) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("report_subtab_33kv")
                    )
                }
            }
        }
        HorizontalDivider(color = extra.gridBorder)

        when (state.activeReportTab) {
            ReportSubTab.REGISTER -> RegisterTableView(
                blocks = state.registerBlocks,
                zoom = state.zoomScale
            )
            ReportSubTab.REPORT_33KV -> Report33TableView(
                rows = state.report33Rows,
                headers = state.config.report33Headers,
                zoom = state.zoomScale
            )
        }
    }

    textDialogValue?.let { initialText ->
        TextReportDialog(
            date = state.date,
            initialText = initialText,
            onReportActionCompleted = {
                if (state.askSaveHistory) {
                    showAskSaveDialog = true
                }
            },
            onDismiss = { textDialogValue = null }
        )
    }

    if (showPdfDialog) {
        PdfExportDialog(
            state = state,
            onPdfActionCompleted = {
                if (state.askSaveHistory) {
                    showAskSaveDialog = true
                }
            },
            onDismiss = { showPdfDialog = false }
        )
    }

    if (showExcelDialog) {
        ExcelFillDialog(
            state = state,
            onExcelActionCompleted = {
                if (state.askSaveHistory) {
                    showAskSaveDialog = true
                }
            },
            onDismiss = { showExcelDialog = false }
        )
    }

    if (showAskSaveDialog) {
        val nonEmptyCount = state.events.count { !it.isCompletelyBlank() }
        com.example.ui.components.ConfirmActionDialog(
            title = stringResource(R.string.dialog_ask_save_title),
            message = stringResource(R.string.dialog_ask_save_msg, state.date, nonEmptyCount),
            confirmLabel = stringResource(R.string.btn_save),
            isDestructive = false,
            onConfirm = {
                showAskSaveDialog = false
                onSaveHistory()
                Toast.makeText(
                    context,
                    context.getString(R.string.msg_history_saved, state.date),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showAskSaveDialog = false }
        )
    }
}

@Composable
private fun PausedReportsView(
    validCount: Int,
    errorCount: Int,
    onSwitchToReportMode: () -> Unit
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extra.gridBorder),
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extra.jackBusBadgeBg,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PauseCircleOutline,
                            contentDescription = null,
                            tint = extra.jackBusBadgeText,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.reports_paused_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.reports_paused_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Valid: $validCount · Check errors: $errorCount",
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onSwitchToReportMode,
                    modifier = Modifier.testTag("switch_to_report_mode_button")
                ) {
                    Text(stringResource(R.string.mode_report))
                }
            }
        }
    }
}

@Composable
private fun RegisterTableView(
    blocks: List<RegisterBlock>,
    zoom: Float
) {
    val extra = LocalToolkitColors.current
    if (blocks.isEmpty()) {
        EmptyReportState(
            title = stringResource(R.string.register_empty_title),
            description = stringResource(R.string.register_empty_desc)
        )
        return
    }

    val hScroll = rememberScrollState()
    val cbW = (76 * zoom).dp
    val timeW = (62 * zoom).dp
    val flagW = (118 * zoom).dp
    val reasonW = (112 * zoom).dp
    val roTypeW = (58 * zoom).dp
    val totalW = (84 * zoom).dp
    val usefulW = (86 * zoom).dp
    val groupH = (32 * zoom).coerceAtLeast(30f).dp
    val subH = (38 * zoom).coerceAtLeast(36f).dp
    val dataRowH = (44 * zoom).coerceAtLeast(42f).dp
    val hdrFont = (10.5f * zoom).sp
    val cellFont = (11.5f * zoom).sp

    val darkBlockBgs = remember {
        listOf(
            Color(0xFF172554) to Color(0xFF93C5FD),
            Color(0xFF064E3B) to Color(0xFF6EE7B7),
            Color(0xFF451A03) to Color(0xFFFCD34D),
            Color(0xFF4C0519) to Color(0xFFFDA4AF),
            Color(0xFF2E1065) to Color(0xFFC4B5FD),
            Color(0xFF083344) to Color(0xFF67E8F9)
        )
    }
    val lightBlockBgs = remember {
        listOf(
            Color(0xFFDBEAFE) to Color(0xFF1E3A8A),
            Color(0xFFD1FAE5) to Color(0xFF065F46),
            Color(0xFFFEF3C7) to Color(0xFF92400E),
            Color(0xFFFFE4E6) to Color(0xFF9F1239),
            Color(0xFFEDE9FE) to Color(0xFF5B21B6),
            Color(0xFFCFFAFE) to Color(0xFF155E75)
        )
    }

    val seLabel = stringResource(R.string.reg_sub_se)
    val takLabel = stringResource(R.string.reg_sub_tak)
    val durLabel = stringResource(R.string.reg_sub_dur)

    Column(modifier = Modifier.fillMaxSize()) {
        // Two-level frozen header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.headerBg)
                .border(0.5.dp, extra.gridBorder)
        ) {
            // Frozen CB header spans both levels
            Box(
                modifier = Modifier
                    .width(cbW)
                    .height(groupH + subH)
                    .background(extra.headerBg)
                    .border(0.5.dp, extra.gridBorder),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.reg_cb),
                    fontWeight = FontWeight.Bold,
                    fontSize = hdrFont,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                // Group: Trip
                RegGroupHeader(
                    title = stringResource(R.string.reg_group_trip),
                    groupH = groupH,
                    subH = subH,
                    fontSp = hdrFont,
                    subs = listOf(seLabel to timeW, takLabel to timeW, durLabel to timeW)
                )
                // Group: BD
                RegGroupHeader(
                    title = stringResource(R.string.reg_group_bd),
                    groupH = groupH,
                    subH = subH,
                    fontSp = hdrFont,
                    subs = listOf(
                        seLabel to timeW,
                        takLabel to timeW,
                        durLabel to timeW,
                        stringResource(R.string.reg_sub_flag) to flagW
                    )
                )
                // Group: SD
                RegGroupHeader(
                    title = stringResource(R.string.reg_group_sd),
                    groupH = groupH,
                    subH = subH,
                    fontSp = hdrFont,
                    subs = listOf(
                        seLabel to timeW,
                        takLabel to timeW,
                        durLabel to timeW,
                        stringResource(R.string.reg_sub_reason) to reasonW
                    )
                )
                // Group: RO/OP/FR
                RegGroupHeader(
                    title = stringResource(R.string.reg_group_ro),
                    groupH = groupH,
                    subH = subH,
                    fontSp = hdrFont,
                    subs = listOf(
                        seLabel to timeW,
                        takLabel to timeW,
                        durLabel to timeW,
                        stringResource(R.string.reg_sub_type) to roTypeW
                    )
                )
                // Summary columns span both levels
                RegSingleTallHeader(stringResource(R.string.reg_total_with_ro), totalW, groupH + subH, hdrFont)
                RegSingleTallHeader(stringResource(R.string.reg_total_without_ro), totalW, groupH + subH, hdrFont)
                RegSingleTallHeader(stringResource(R.string.reg_useful_supply), usefulW, groupH + subH, hdrFont)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            itemsIndexed(
                items = blocks,
                key = { _, b -> b.cbNo }
            ) { blockIdx, block ->
                val palette = if (extra.isDark) darkBlockBgs else lightBlockBgs
                val (headingBg, headingText) = palette[blockIdx % palette.size]

                Column(modifier = Modifier.fillMaxWidth()) {
                    // Heading row
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(headingBg)
                            .border(0.5.dp, extra.gridBorder)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = block.heading,
                            fontFamily = DevanagariFallbackFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = (12.5f * zoom).sp,
                            color = headingText
                        )
                    }

                    // Optional Note row
                    if (block.note.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(extra.jackBusBadgeBg.copy(alpha = if (extra.isDark) 0.5f else 0.7f))
                                .border(0.5.dp, extra.gridBorder)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = block.note,
                                fontFamily = DevanagariFallbackFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = (11f * zoom).sp,
                                color = extra.jackBusBadgeText
                            )
                        }
                    }

                    // Data rows
                    block.rows.forEachIndexed { rIdx, r ->
                        val bg = if (rIdx % 2 == 1) extra.rowAlt else MaterialTheme.colorScheme.surface
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(dataRowH)
                                .background(bg)
                                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.6f)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Frozen CB cell
                            Box(
                                modifier = Modifier
                                    .width(cbW)
                                    .height(dataRowH)
                                    .background(extra.frozenColBg)
                                    .border(0.5.dp, extra.gridBorder.copy(alpha = 0.6f))
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = r.cbDisplay,
                                    fontFamily = JetBrainsMonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = cellFont,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }

                            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                                RegDataCell(r.trip?.se.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.trip?.tak.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.trip?.dur.orEmpty(), timeW, dataRowH, cellFont)

                                RegDataCell(r.bd?.se.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.bd?.tak.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.bd?.dur.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.bd?.flag.orEmpty(), flagW, dataRowH, cellFont, mono = false)

                                RegDataCell(r.sd?.se.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.sd?.tak.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.sd?.dur.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.sd?.reason.orEmpty(), reasonW, dataRowH, cellFont, mono = false)

                                RegDataCell(r.ro?.se.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.ro?.tak.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.ro?.dur.orEmpty(), timeW, dataRowH, cellFont)
                                RegDataCell(r.ro?.type.orEmpty(), roTypeW, dataRowH, cellFont, bold = true)

                                RegDataCell(r.totalWithRo, totalW, dataRowH, cellFont, bold = true)
                                RegDataCell(r.totalWithoutRo, totalW, dataRowH, cellFont, bold = true)
                                RegDataCell(
                                    text = r.usefulSupply,
                                    width = usefulW,
                                    height = dataRowH,
                                    fontSp = cellFont,
                                    bold = true,
                                    textColor = if (r.usefulSupply == "NIL") extra.errorAccent else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun RegGroupHeader(
    title: String,
    groupH: Dp,
    subH: Dp,
    fontSp: TextUnit,
    subs: List<Pair<String, Dp>>
) {
    val extra = LocalToolkitColors.current
    val totalW = subs.fold(0.dp) { acc, pair -> acc + pair.second }
    Column(modifier = Modifier.width(totalW)) {
        Box(
            modifier = Modifier
                .width(totalW)
                .height(groupH)
                .border(0.5.dp, extra.gridBorder),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                fontFamily = DevanagariFallbackFont,
                fontWeight = FontWeight.Bold,
                fontSize = fontSp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row {
            subs.forEach { (label, w) ->
                Box(
                    modifier = Modifier
                        .width(w)
                        .height(subH)
                        .border(0.5.dp, extra.gridBorder),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = DevanagariFallbackFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = fontSp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun RegSingleTallHeader(
    label: String,
    width: Dp,
    height: Dp,
    fontSp: TextUnit
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .border(0.5.dp, extra.gridBorder)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = DevanagariFallbackFont,
            fontWeight = FontWeight.Bold,
            fontSize = fontSp,
            lineHeight = (fontSp.value + 2.5f).sp,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 3
        )
    }
}

@Composable
private fun RegDataCell(
    text: String,
    width: Dp,
    height: Dp,
    fontSp: TextUnit,
    mono: Boolean = true,
    bold: Boolean = false,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (text.isNotEmpty()) {
            Text(
                text = text,
                fontFamily = if (mono) JetBrainsMonoFont else DevanagariFallbackFont,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                fontSize = fontSp,
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Report33TableView(
    rows: List<Report33Row>,
    headers: List<Report33HeaderConfig>,
    zoom: Float
) {
    val extra = LocalToolkitColors.current
    if (rows.isEmpty()) {
        EmptyReportState(
            title = stringResource(R.string.report33_empty_title),
            description = stringResource(R.string.report33_empty_desc)
        )
        return
    }

    val headerMap = remember(headers) { headers.associateBy { it.id } }
    val showFeeder = headerMap["feederDisplay"]?.visible ?: true
    val showSub = headerMap["substation"]?.visible ?: true
    val showSched = headerMap["scheduledSupply"]?.visible ?: true
    val showActual = headerMap["actualSupply"]?.visible ?: true
    val showComp = headerMap["compensated"]?.visible ?: true
    val showReason = headerMap["reason"]?.visible ?: true
    val showRemarks = headerMap["remarks"]?.visible ?: true
    val headerLabels = remember(headers) { headers.associate { it.id to it.label } }

    val hScroll = rememberScrollState()
    val feederW = (150 * zoom).dp
    val subW = (100 * zoom).dp
    val schedW = (84 * zoom).dp
    val actualW = (86 * zoom).dp
    val compW = (92 * zoom).dp
    val reasonW = (146 * zoom).dp
    val remarksW = (300 * zoom).dp
    val hdrH = (48 * zoom).coerceAtLeast(44f).dp
    val hdrFont = (11f * zoom).sp
    val cellFont = (12f * zoom).sp

    Column(modifier = Modifier.fillMaxSize()) {
        // Frozen header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.headerBg)
                .border(0.5.dp, extra.gridBorder)
        ) {
            if (showFeeder) {
                Box(
                    modifier = Modifier
                        .width(feederW)
                        .height(hdrH)
                        .border(0.5.dp, extra.gridBorder)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = headerLabels["feederDisplay"]?.ifBlank { "Feeder Name" } ?: "Feeder Name",
                        fontWeight = FontWeight.Bold,
                        fontSize = hdrFont,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2
                    )
                }
            }

            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                if (showSub) RegSingleTallHeader(headerLabels["substation"]?.ifBlank { "Substation Name" } ?: "Substation Name", subW, hdrH, hdrFont)
                if (showSched) RegSingleTallHeader(headerLabels["scheduledSupply"]?.ifBlank { "Scheduled Supply" } ?: "Scheduled Supply", schedW, hdrH, hdrFont)
                if (showActual) RegSingleTallHeader(headerLabels["actualSupply"]?.ifBlank { "Actual Supply" } ?: "Actual Supply", actualW, hdrH, hdrFont)
                if (showComp) RegSingleTallHeader(headerLabels["compensated"]?.ifBlank { "Compensated" } ?: "Compensated", compW, hdrH, hdrFont)
                if (showReason) RegSingleTallHeader(headerLabels["reason"]?.ifBlank { "Reason" } ?: "Reason", reasonW, hdrH, hdrFont)
                if (showRemarks) {
                    Box(
                        modifier = Modifier
                            .width(remarksW)
                            .height(hdrH)
                            .border(0.5.dp, extra.gridBorder)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = headerLabels["remarks"]?.ifBlank { "Remarks" } ?: "Remarks",
                            fontWeight = FontWeight.Bold,
                            fontSize = hdrFont,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            itemsIndexed(
                items = rows,
                key = { _, r -> r.cbNo }
            ) { idx, row ->
                val bg = if (idx % 2 == 1) extra.rowAlt else MaterialTheme.colorScheme.surface
                val minRowH = (52 * zoom).coerceAtLeast(48f).dp
                val isFull = row.actualSupply == "24"
                val isZero = row.actualSupply == "0"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minRowH)
                        .background(bg)
                        .border(0.5.dp, extra.gridBorder.copy(alpha = 0.6f)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showFeeder) {
                        Box(
                            modifier = Modifier
                                .width(feederW)
                                .heightIn(min = minRowH)
                                .background(extra.frozenColBg)
                                .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = row.feederDisplay,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = cellFont,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(hScroll),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showSub) Report33Cell(row.substation, subW, minRowH, cellFont, bold = row.substation.isNotEmpty())
                        if (showSched) Report33Cell(row.scheduledSupply, schedW, minRowH, cellFont, mono = true)
                        if (showActual) {
                            Report33Cell(
                                text = row.actualSupply,
                                width = actualW,
                                minH = minRowH,
                                fontSp = cellFont,
                                mono = true,
                                bold = true,
                                color = when {
                                    isFull -> extra.validBadgeText
                                    isZero -> extra.errorAccent
                                    else -> MaterialTheme.colorScheme.secondary
                                }
                            )
                        }
                        if (showComp) Report33Cell(row.compensated, compW, minRowH, cellFont)
                        if (showReason) Report33Cell(row.reason, reasonW, minRowH, cellFont, alignStart = true)
                        if (showRemarks) {
                            Box(
                                modifier = Modifier
                                    .width(remarksW)
                                    .heightIn(min = minRowH)
                                    .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = row.remarks,
                                    fontFamily = DevanagariFallbackFont,
                                    fontSize = cellFont,
                                    lineHeight = (cellFont.value + 4f).sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun Report33Cell(
    text: String,
    width: Dp,
    minH: Dp,
    fontSp: TextUnit,
    mono: Boolean = false,
    bold: Boolean = false,
    alignStart: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .width(width)
            .heightIn(min = minH)
            .border(0.5.dp, extra.gridBorder.copy(alpha = 0.55f))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center
    ) {
        if (text.isNotEmpty()) {
            Text(
                text = text,
                fontFamily = if (mono) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                fontSize = fontSp,
                color = color,
                textAlign = if (alignStart) TextAlign.Start else TextAlign.Center
            )
        }
    }
}

@Composable
private fun EmptyReportState(
    title: String,
    description: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Assessment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TextReportDialog(
    date: String,
    initialText: String,
    onReportActionCompleted: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var editableText by remember(initialText) { mutableStateOf(initialText) }
    val safeDate = remember(date) { date.replace(Regex("[\\\\/:*?\"<>|]"), "-").ifBlank { "report" } }
    val copiedMsg = stringResource(R.string.msg_copied)
    val savedMsg = stringResource(R.string.msg_saved_txt)
    val saveFailedMsg = stringResource(R.string.msg_save_failed)

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(editableText.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, savedMsg, Toast.LENGTH_SHORT).show()
                onReportActionCompleted()
            } catch (_: Exception) {
                Toast.makeText(context, saveFailedMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 14.dp, vertical = 20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.dialog_text_report_title),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = editableText,
                    onValueChange = { editableText = it },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFont,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 380.dp)
                        .testTag("text_report_editor")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Substation Report", editableText))
                            Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                            onReportActionCompleted()
                        },
                        modifier = Modifier.testTag("text_report_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(R.string.btn_copy))
                    }

                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, editableText)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Report"))
                            onReportActionCompleted()
                        },
                        modifier = Modifier.testTag("text_report_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(R.string.btn_share))
                    }

                    OutlinedButton(
                        onClick = { saveLauncher.launch("Report_${safeDate}.txt") },
                        modifier = Modifier.testTag("text_report_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SaveAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(R.string.btn_save_txt))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("text_report_close_button")
            ) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}
