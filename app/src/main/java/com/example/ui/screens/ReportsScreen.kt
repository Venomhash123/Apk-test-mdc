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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.engine.compareCb
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.FeederRow
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.Report33Row
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenIssue
import com.example.ui.ReportSubTab
import com.example.ui.ToolkitUiState
import com.example.ui.components.CompactActionButton
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.ExcelFillDialog
import com.example.ui.components.PdfExportDialog
import com.example.ui.components.PickableValue
import com.example.ui.components.PreExportWarningDialog
import com.example.ui.components.TokenDataAddress
import com.example.ui.components.UniversalMonospaceBox
import com.example.ui.components.drawScrollIndicators
import com.example.ui.components.pinchToZoom
import com.example.ui.components.ExtraColumnTableCell
import com.example.ui.components.highlightAccentColor
import com.example.ui.components.highlightRowBgColor
import com.example.ui.components.rememberHairlineDp
import com.example.ui.components.syncedHorizontalOffset
import com.example.ui.theme.ColHeaderTone
import com.example.ui.theme.DevanagariFallbackFont
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import com.example.ui.theme.LocalToolkitScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    state: ToolkitUiState,
    tokenContext: TokenEvalContext,
    onSelectReportTab: (ReportSubTab) -> Unit,
    onSwitchToReportMode: () -> Unit,
    onGenerateText: () -> String,
    onGenerateTextForTemplate: (String) -> String = { onGenerateText() },
    onCheckTextExportIssues: () -> List<TokenIssue>,
    onCheckTextExportIssuesForTemplate: (String) -> List<TokenIssue> = { onCheckTextExportIssues() },
    onCheckExportIssues: (List<String>) -> List<TokenIssue>,
    onOpenTokensFix: () -> Unit,
    onOpenRemarksFix: () -> Unit = {},
    onSaveHistory: () -> Unit,
    onReport33CustomCellChange: (String, String, String) -> Unit = { _, _, _ -> },
    onZoomChange: (Float) -> Unit,
    registerZoom: Float = state.zoomForKey("register"),
    report33Zoom: Float = state.zoomForKey("report33"),
    onRegisterZoomChange: (Float) -> Unit = onZoomChange,
    onReport33ZoomChange: (Float) -> Unit = onZoomChange
) {
    val extra = LocalToolkitColors.current
    val scale = LocalToolkitScale.current
    val appS = scale.app
    val sheetS = scale.sheet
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

    val activeBaseWidthDp = remember(
        state.activeReportTab,
        state.config.report33Headers,
        state.config.registerHeaders,
        state.config.customRegisterColumns
    ) {
        if (state.activeReportTab == ReportSubTab.REGISTER) {
            val map = state.config.registerHeaders.associateBy { it.id }
            var sum = 0f
            if (map["cb"]?.visible ?: true) sum += 45f
            if (map["trip"]?.visible ?: true) sum += 120f
            if (map["bd"]?.visible ?: true) sum += 182f
            if (map["sd"]?.visible ?: true) sum += 188f
            if (map["ro"]?.visible ?: true) sum += 158f
            if (map["totalWithRo"]?.visible ?: true) sum += 50f
            if (map["totalWithoutRo"]?.visible ?: true) sum += 50f
            if (map["usefulSupply"]?.visible ?: true) sum += 52f
            val customCount = state.config.customRegisterColumns.count { it.visible }
            sum += customCount * 62f
            sum.coerceAtLeast(100f)
        } else {
            val map = state.config.report33Headers.associateBy { it.id }
            var sum = 0f
            if (map["substation"]?.visible ?: true) sum += 68f
            if (map["feederDisplay"]?.visible ?: true) sum += 102f
            if (map["scheduledSupply"]?.visible ?: true) sum += 58f
            if (map["actualSupply"]?.visible ?: true) sum += 58f
            if (map["compensated"]?.visible ?: true) sum += 66f
            if (map["reason"]?.visible ?: true) sum += 96f
            if (map["remarks"]?.visible ?: true) sum += 190f
            val extraCount = state.config.report33ExtraColumns.count { it.visible }
            sum += extraCount * 76f
            if (state.report33Highlights.values.any { it.message.isNotBlank() }) sum += 110f
            sum.coerceAtLeast(102f)
        }
    }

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
        val fitZoom = remember(maxWidth.value, activeBaseWidthDp, scale.screenScale) {
            ((maxWidth.value - 2f) / (activeBaseWidthDp * scale.screenScale)).coerceIn(0.7f, 1.6f)
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(cardGap)
        ) {
            // Top Controls Card (exact match to 2_register / 3_report33 screenshots)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardCorner))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(cardCorner))
                    .padding(cardPad),
                verticalArrangement = Arrangement.spacedBy((6f * appS).dp)
            ) {
                // Segmented pill: 1. Register | 2. 33 kV Report
                Row(
                    modifier = Modifier
                        .height(btnH)
                        .clip(RoundedCornerShape(btnCorner))
                        .background(extra.topBarBg)
                        .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(btnCorner))
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReportSubTab.entries.forEach { tab ->
                        val selected = state.activeReportTab == tab
                        val label = if (tab == ReportSubTab.REGISTER) {
                            stringResource(R.string.report_tab_register)
                        } else {
                            stringResource(R.string.report_tab_33kv)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(btnCorner - 2.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.surfaceVariant
                                    else Color.Transparent
                                )
                                .clickable { onSelectReportTab(tab) }
                                .padding(horizontal = (10f * appS).dp)
                                .testTag(
                                    if (tab == ReportSubTab.REGISTER) "report_subtab_register"
                                    else "report_subtab_33kv"
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = btnFont,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Date + Mode + Generate Text button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((6f * appS).dp)
                ) {
                    Text(
                        text = "Date: ${state.date} · Mode: ${state.mode}",
                        fontFamily = JetBrainsMonoFont,
                        fontSize = (8.5f * appS).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CompactActionButton(
                        onClick = { textDialogValue = onGenerateText() },
                        bgColor = if (extra.isDark) Color(0xFF1F2745) else Color(0xFFEEF2FF),
                        borderColor = if (extra.isDark) Color(0xFF394978) else Color(0xFFC7D2FE),
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (8f * appS).dp,
                        modifier = Modifier.testTag("generate_text_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = if (extra.isDark) Color(0xFFDBEAFE) else Color(0xFF1E3A8A),
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = stringResource(R.string.btn_generate_text),
                            fontSize = btnFont,
                            fontWeight = FontWeight.SemiBold,
                            color = if (extra.isDark) Color(0xFFF1F5F9) else Color(0xFF1E3A8A)
                        )
                    }
                }

                // Action buttons row (Excel, PDF, History, Fit)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy((5f * appS).dp),
                    verticalArrangement = Arrangement.spacedBy((5f * appS).dp)
                ) {
                    CompactActionButton(
                        onClick = { showExcelDialog = true },
                        bgColor = extra.excelBtnBg,
                        borderColor = extra.excelBtnBorder,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (8f * appS).dp,
                        modifier = Modifier.testTag("export_excel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TableView,
                            contentDescription = null,
                            tint = extra.excelBtnText,
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = stringResource(R.string.btn_excel_fill_long),
                            fontSize = btnFont,
                            fontWeight = FontWeight.SemiBold,
                            color = extra.excelBtnText
                        )
                    }

                    CompactActionButton(
                        onClick = { showPdfDialog = true },
                        bgColor = MaterialTheme.colorScheme.primary,
                        borderColor = null,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (9f * appS).dp,
                        modifier = Modifier.testTag("export_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(btnIcon)
                        )
                        Text(
                            text = stringResource(R.string.btn_pdf_save_long),
                            fontSize = btnFont,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }

                    CompactActionButton(
                        onClick = { onZoomChange(fitZoom) },
                        bgColor = MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = extra.gridBorder,
                        height = btnH,
                        cornerRadius = btnCorner,
                        horizontalPadding = (7f * appS).dp,
                        modifier = Modifier.testTag("fit_reports_button")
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
                }
            }

            // Active Report Table Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(cardCorner))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(cardCorner))
            ) {
                when (state.activeReportTab) {
                    ReportSubTab.REGISTER -> RegisterTableView(
                        date = state.date,
                        blocks = state.registerBlocks,
                        feeders = state.feeders,
                        registerHeaders = state.config.registerHeaders,
                        customColumns = state.config.customRegisterColumns,
                        highlights = state.registerHighlights,
                        layout = state.config.registerLayout,
                        appS = appS,
                        sheetS = (scale.screenScale * registerZoom).coerceIn(0.65f, 1.9f),
                        rawSheetZoom = registerZoom,
                        onZoomChange = onRegisterZoomChange
                    )
                    ReportSubTab.REPORT_33KV -> Report33TableView(
                        date = state.date,
                        rows = state.report33Rows,
                        feeders = state.feeders,
                        headers = state.config.report33Headers,
                        extraColumns = state.config.report33ExtraColumns,
                        rawCustomCells = state.report33CustomCells,
                        highlights = state.report33Highlights,
                        layout = state.config.report33Layout,
                        onCustomCellChange = onReport33CustomCellChange,
                        appS = appS,
                        sheetS = (scale.screenScale * report33Zoom).coerceIn(0.65f, 1.9f),
                        rawSheetZoom = report33Zoom,
                        onZoomChange = onReport33ZoomChange
                    )
                }
            }
        }
    }

    textDialogValue?.let { initialText ->
        TextReportDialog(
            date = state.date,
            initialText = initialText,
            templates = state.config.effectiveTextTemplates(),
            activeTemplateId = state.config.activeTextTemplate().id,
            onGenerateTextForTemplate = onGenerateTextForTemplate,
            onCheckIssuesForTemplate = onCheckTextExportIssuesForTemplate,
            onOpenTokensFix = {
                textDialogValue = null
                onOpenTokensFix()
            },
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
            tokenContext = tokenContext,
            onCheckExportIssues = onCheckExportIssues,
            onOpenTokensFix = {
                showPdfDialog = false
                onOpenTokensFix()
            },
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
            tokenContext = tokenContext,
            onCheckExportIssues = onCheckExportIssues,
            onOpenTokensFix = {
                showExcelDialog = false
                onOpenTokensFix()
            },
            onOpenRemarksFix = {
                showExcelDialog = false
                onOpenRemarksFix()
            },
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
        ConfirmActionDialog(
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
    val appS = LocalToolkitScale.current.app
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding((12f * appS).dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape((8f * appS).dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extra.gridBorder)
        ) {
            Column(
                modifier = Modifier.padding((16f * appS).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((8f * appS).dp)
            ) {
                Box(
                    modifier = Modifier
                        .size((36f * appS).dp)
                        .clip(RoundedCornerShape((8f * appS).dp))
                        .background(extra.jackBusBadgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PauseCircleOutline,
                        contentDescription = null,
                        tint = extra.jackBusBadgeText,
                        modifier = Modifier.size((20f * appS).dp)
                    )
                }
                Text(
                    text = stringResource(R.string.reports_paused_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = (11f * appS).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.reports_paused_desc),
                    fontSize = (9f * appS).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Valid: $validCount · Check errors: $errorCount",
                    fontFamily = JetBrainsMonoFont,
                    fontSize = (8.5f * appS).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CompactActionButton(
                    onClick = onSwitchToReportMode,
                    bgColor = MaterialTheme.colorScheme.primary,
                    borderColor = null,
                    height = (26f * appS).dp,
                    cornerRadius = (6f * appS).dp,
                    horizontalPadding = (12f * appS).dp,
                    modifier = Modifier.testTag("switch_to_report_mode_button")
                ) {
                    Text(
                        text = stringResource(R.string.mode_report),
                        fontSize = (8.5f * appS).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportCardHeader(
    iconBg: Color,
    iconTint: Color,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    date: String,
    countLabel: String,
    countBg: Color,
    countBorder: Color,
    countText: Color,
    appS: Float
) {
    val extra = LocalToolkitColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(extra.topBarBg)
            .padding((8f * appS).dp),
        verticalArrangement = Arrangement.spacedBy((6f * appS).dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((8f * appS).dp)
        ) {
            Box(
                modifier = Modifier
                    .size((24f * appS).dp)
                    .clip(RoundedCornerShape((6f * appS).dp))
                    .background(iconBg)
                    .border(BorderStroke(1.dp, iconTint.copy(alpha = 0.35f)), RoundedCornerShape((6f * appS).dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size((13f * appS).dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = (9.5f * appS).sp,
                    lineHeight = (12f * appS).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = (7.8f * appS).sp,
                    lineHeight = (10f * appS).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy((5f * appS).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape((4f * appS).dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape((4f * appS).dp))
                    .padding(horizontal = (6f * appS).dp, vertical = (2.5f * appS).dp)
            ) {
                Text(
                    text = "Dated: $date",
                    fontFamily = JetBrainsMonoFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (7.5f * appS).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape((4f * appS).dp))
                    .background(countBg)
                    .border(BorderStroke(1.dp, countBorder), RoundedCornerShape((4f * appS).dp))
                    .padding(horizontal = (6f * appS).dp, vertical = (2.5f * appS).dp)
            ) {
                Text(
                    text = countLabel,
                    fontFamily = JetBrainsMonoFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (7.5f * appS).sp,
                    color = countText
                )
            }
        }
    }
}

@Composable
private fun RegisterTableView(
    date: String,
    blocks: List<RegisterBlock>,
    feeders: List<FeederRow>,
    registerHeaders: List<RegisterHeaderConfig>,
    customColumns: List<CustomRegisterColumnConfig>,
    highlights: Map<String, com.example.core.model.HighlightResult> = emptyMap(),
    layout: com.example.core.model.TableLayoutConfig = com.example.core.model.TableLayoutConfig(),
    appS: Float,
    sheetS: Float,
    rawSheetZoom: Float,
    onZoomChange: (Float) -> Unit
) {
    val extra = LocalToolkitColors.current
    val hairline = rememberHairlineDp()

    Column(modifier = Modifier.fillMaxSize()) {
        ReportCardHeader(
            iconBg = if (extra.isDark) Color(0xFF172554) else Color(0xFFDBEAFE),
            iconTint = extra.activeNavAccent,
            iconVector = Icons.Rounded.Assignment,
            title = stringResource(R.string.reg_card_title),
            subtitle = stringResource(R.string.reg_card_subtitle),
            date = date,
            countLabel = "Feeders: ${blocks.size}",
            countBg = if (extra.isDark) Color(0xFF172554) else Color(0xFFDBEAFE),
            countBorder = if (extra.isDark) Color(0xFF1D4ED8) else Color(0xFF93C5FD),
            countText = if (extra.isDark) Color(0xFF93C5FD) else Color(0xFF1E40AF),
            appS = appS
        )

        if (blocks.isEmpty()) {
            EmptyReportState(
                title = stringResource(R.string.register_empty_title),
                description = stringResource(R.string.register_empty_desc)
            )
            return
        }

        val hScroll = rememberScrollState()
        val regHdrMap = remember(registerHeaders) { registerHeaders.associateBy { it.id } }
        fun regColW(key: String, hdrId: String?, base: Float): Dp {
            val lw = layout.columnWidths[key]?.takeIf { it > 0 }?.toFloat()
            val hw = hdrId?.let { regHdrMap[it]?.widthDp }?.takeIf { it > 0 }?.toFloat()
            return ((lw ?: hw ?: base) * sheetS).dp
        }
        val cbW = regColW("cb", "cb", 45f)
        val timeW = regColW("tripSe", null, 40f)
        val tripFlagW = regColW("tripFlag", null, 52f)
        val bdReasonW = regColW("bdReason", "bd", 68f)
        val reasonW = regColW("sdReason", "sd", 68f)
        val roTypeW = regColW("roType", "ro", 38f)
        val roReasonW = regColW("roReason", null, 60f)
        val totalW = regColW("totalWithRo", "totalWithRo", 50f)
        val usefulW = regColW("usefulSupply", "usefulSupply", 52f)
        val groupH = ((if (layout.headerHeightDp > 0) layout.headerHeightDp / 2f else 19f) * sheetS).dp
        val subH = ((if (layout.headerHeightDp > 0) layout.headerHeightDp / 2f else 19f) * sheetS).dp
        val headingH = (24f * sheetS).dp
        val dataRowH = ((if (layout.rowHeightDp > 0) layout.rowHeightDp.toFloat() else 25f) * sheetS).dp
        val baseCellSp = if (layout.fontSizeSp > 0f) layout.fontSizeSp else 9f
        val hdrFont = ((baseCellSp - 1.2f).coerceAtLeast(6.5f) * sheetS).sp
        val cellFont = (baseCellSp * sheetS).sp
        val headingFont = ((baseCellSp - 0.5f).coerceAtLeast(7f) * sheetS).sp

        // Repeating block accent bar colors: blue, green, amber, rose, violet, cyan
        val darkBlockPalette = remember {
            listOf(
                Triple(Color(0xFF172A4D), Color(0xFF3B82F6), Color(0xFFDBEAFE)),
                Triple(Color(0xFF0A3229), Color(0xFF10B981), Color(0xFFD1FAE5)),
                Triple(Color(0xFF3B2809), Color(0xFFF59E0B), Color(0xFFFEF3C7)),
                Triple(Color(0xFF3D1221), Color(0xFFF43F5E), Color(0xFFFFE4E6)),
                Triple(Color(0xFF28184A), Color(0xFF8B5CF6), Color(0xFFEDE9FE)),
                Triple(Color(0xFF082E3B), Color(0xFF06B6D4), Color(0xFFCFFAFE))
            )
        }
        val lightBlockPalette = remember {
            listOf(
                Triple(Color(0xFFDBEAFE), Color(0xFF2563EB), Color(0xFF1E3A8A)),
                Triple(Color(0xFFD1FAE5), Color(0xFF059669), Color(0xFF065F46)),
                Triple(Color(0xFFFEF3C7), Color(0xFFD97706), Color(0xFF92400E)),
                Triple(Color(0xFFFFE4E6), Color(0xFFE11D48), Color(0xFF9F1239)),
                Triple(Color(0xFFEDE9FE), Color(0xFF7C3AED), Color(0xFF5B21B6)),
                Triple(Color(0xFFCFFAFE), Color(0xFF0891B2), Color(0xFF155E75))
            )
        }

        val tripTone = extra.colFlag
        val bdTone = extra.colType
        val sdTone = extra.colSe
        val roTone = extra.colSide
        val sumTone = extra.colTak

        val showCb = regHdrMap["cb"]?.let { it.visible && !it.deleted } ?: true
        val showTrip = regHdrMap["trip"]?.let { it.visible && !it.deleted } ?: true
        val showBd = regHdrMap["bd"]?.let { it.visible && !it.deleted } ?: true
        val showSd = regHdrMap["sd"]?.let { it.visible && !it.deleted } ?: true
        val showRo = regHdrMap["ro"]?.let { it.visible && !it.deleted } ?: true
        val showTwr = regHdrMap["totalWithRo"]?.let { it.visible && !it.deleted } ?: true
        val showTwor = regHdrMap["totalWithoutRo"]?.let { it.visible && !it.deleted } ?: true
        val showUseful = regHdrMap["usefulSupply"]?.let { it.visible && !it.deleted } ?: true
        val visibleCustomCols = remember(customColumns) { customColumns.filter { it.visible } }
        val customColW = (62f * sheetS).dp
        val hasHlNote = remember(highlights) { highlights.values.any { it.message.isNotBlank() } }
        val hlNoteW = (110f * sheetS).dp

        val cbLabel = regHdrMap["cb"]?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_cb)
        val tripLabel = regHdrMap["trip"]?.let { it.groupLabel.ifBlank { it.label } }?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_group_trip)
        val bdLabel = regHdrMap["bd"]?.let { it.groupLabel.ifBlank { it.label } }?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_group_bd)
        val sdLabel = regHdrMap["sd"]?.let { it.groupLabel.ifBlank { it.label } }?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_group_sd)
        val roLabel = regHdrMap["ro"]?.let { it.groupLabel.ifBlank { it.label } }?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_group_ro)
        val twrLabel = regHdrMap["totalWithRo"]?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_total_with_ro)
        val tworLabel = regHdrMap["totalWithoutRo"]?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_total_without_ro)
        val usefulLabel = regHdrMap["usefulSupply"]?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_useful_supply)

        val seLabel = regHdrMap["trip"]?.subLabels?.get("se")?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_sub_se)
        val takLabel = regHdrMap["trip"]?.subLabels?.get("tak")?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_sub_tak)
        val durLabel = regHdrMap["trip"]?.subLabels?.get("dur")?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_sub_dur)

        // Two-level frozen colored header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.colCb.bg)
        ) {
            if (showCb) {
                Box(
                    modifier = Modifier
                        .width(cbW)
                        .height(groupH + subH)
                        .background(extra.colCb.bg)
                        .border(hairline, extra.gridBorder),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cbLabel,
                        fontWeight = FontWeight.Bold,
                        fontSize = hdrFont,
                        color = extra.colCb.text
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(hScroll)
            ) {
                if (showTrip) {
                    RegGroupHeader(
                        title = tripLabel,
                        groupH = groupH,
                        subH = subH,
                        fontSp = hdrFont,
                        tone = tripTone,
                        hairline = hairline,
                        subs = listOf(
                            Triple(seLabel, timeW, "tripSe"),
                            Triple(takLabel, timeW, "tripTak"),
                            Triple(durLabel, timeW, "tripDur"),
                            Triple(regHdrMap["trip"]?.subLabels?.get("flag")?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_sub_flag), tripFlagW, "tripFlag")
                        ),
                        groupHint = "Tripping"
                    )
                }
                if (showBd) {
                    RegGroupHeader(
                        title = bdLabel,
                        groupH = groupH,
                        subH = subH,
                        fontSp = hdrFont,
                        tone = bdTone,
                        hairline = hairline,
                        subs = listOf(
                            Triple(seLabel, timeW, "bdSe"),
                            Triple(takLabel, timeW, "bdTak"),
                            Triple(durLabel, timeW, "bdDur"),
                            Triple(regHdrMap["bd"]?.subLabels?.get("reason")?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_sub_reason), bdReasonW, "bdReason")
                        ),
                        groupHint = "Break Down"
                    )
                }
                if (showSd) {
                    RegGroupHeader(
                        title = sdLabel,
                        groupH = groupH,
                        subH = subH,
                        fontSp = hdrFont,
                        tone = sdTone,
                        hairline = hairline,
                        subs = listOf(
                            Triple(seLabel, timeW, "sdSe"),
                            Triple(takLabel, timeW, "sdTak"),
                            Triple(durLabel, timeW, "sdDur"),
                            Triple(stringResource(R.string.reg_sub_reason), reasonW, "sdReason")
                        ),
                        groupHint = "Shut Down"
                    )
                }
                if (showRo) {
                    RegGroupHeader(
                        title = roLabel,
                        groupH = groupH,
                        subH = subH,
                        fontSp = hdrFont,
                        tone = roTone,
                        hairline = hairline,
                        subs = listOf(
                            Triple(seLabel, timeW, "roSe"),
                            Triple(takLabel, timeW, "roTak"),
                            Triple(durLabel, timeW, "roDur"),
                            Triple(stringResource(R.string.reg_sub_type), roTypeW, "roType"),
                            Triple(regHdrMap["ro"]?.subLabels?.get("reason")?.takeIf { it.isNotBlank() } ?: stringResource(R.string.reg_sub_reason), roReasonW, "roReason")
                        ),
                        groupHint = "Rostering"
                    )
                }
                if (showTwr) {
                    PickableValue(
                        address = TokenDataAddress(
                            source = TokenSources.REGISTER,
                            column = "totalWithRo",
                            displayLabel = "Register > Kul (R/O sahit)",
                            isTimeValue = true,
                            isColumnHeader = true
                        )
                    ) {
                        RegSingleTallHeader(twrLabel, totalW, groupH + subH, hdrFont, sumTone, hairline)
                    }
                }
                if (showTwor) {
                    PickableValue(
                        address = TokenDataAddress(
                            source = TokenSources.REGISTER,
                            column = "totalWithoutRo",
                            displayLabel = "Register > Kul (bina R/O)",
                            isTimeValue = true,
                            isColumnHeader = true
                        )
                    ) {
                        RegSingleTallHeader(tworLabel, totalW, groupH + subH, hdrFont, sumTone, hairline)
                    }
                }
                if (showUseful) {
                    PickableValue(
                        address = TokenDataAddress(
                            source = TokenSources.REGISTER,
                            column = "usefulSupply",
                            displayLabel = "Register > Upyogi supply",
                            isTimeValue = true,
                            isColumnHeader = true
                        )
                    ) {
                        RegSingleTallHeader(usefulLabel, usefulW, groupH + subH, hdrFont, sumTone, hairline)
                    }
                }
                // Custom Register columns (grouping adjacent columns sharing groupHeader)
                var ci = 0
                while (ci < visibleCustomCols.size) {
                    val col = visibleCustomCols[ci]
                    val grp = col.groupHeader.trim()
                    if (grp.isEmpty()) {
                        PickableValue(
                            address = TokenDataAddress(
                                source = TokenSources.REGISTER,
                                column = "custom:${col.id}",
                                displayLabel = "Register > ${col.header}",
                                isColumnHeader = true
                            )
                        ) {
                            RegSingleTallHeader(col.header.ifBlank { "Custom" }, customColW, groupH + subH, hdrFont, extra.colCheck, hairline)
                        }
                        ci++
                    } else {
                        val grpSubs = mutableListOf<Triple<String, Dp, String>>()
                        while (ci < visibleCustomCols.size && visibleCustomCols[ci].groupHeader.trim().equals(grp, ignoreCase = true)) {
                            val gc = visibleCustomCols[ci]
                            grpSubs.add(Triple(gc.header.ifBlank { "Custom" }, customColW, "custom:${gc.id}"))
                            ci++
                        }
                        RegGroupHeader(
                            title = grp,
                            groupH = groupH,
                            subH = subH,
                            fontSp = hdrFont,
                            tone = extra.colCheck,
                            hairline = hairline,
                            subs = grpSubs,
                            groupHint = grp
                        )
                    }
                }
                if (hasHlNote) {
                    RegSingleTallHeader("Rule Note", hlNoteW, groupH + subH, hdrFont, extra.colCheck, hairline)
                }
            }
        }

        val borderColor = extra.gridBorder
        val regBottomClearance = com.example.ui.components.rememberSheetBottomClearance(minFreeScroll = 260.dp)
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = regBottomClearance),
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
                    currentZoom = rawSheetZoom,
                    onZoomChange = onZoomChange
                )
        ) {
            itemsIndexed(
                items = blocks,
                key = { _, b -> b.cbNo },
                contentType = { _, _ -> "register_block" }
            ) { blockIdx, block ->
                val palette = if (extra.isDark) darkBlockPalette else lightBlockPalette
                val (headingBg, accentBar, headingText) = palette[blockIdx % palette.size]
                val matchedFeeder = feeders.firstOrNull { compareCb(it.cbNo, block.cbNo) == 0 }
                val feederId = matchedFeeder?.id.orEmpty()
                val feederName = matchedFeeder?.name?.takeIf { it.isNotBlank() } ?: "CB-${block.cbNo}"
                val isMultiRow = block.rows.size > 1

                Column(modifier = Modifier.fillMaxWidth()) {
                    // Heading row: 24dp with colored left bar + play arrow
                    if (layout.showBlockHeading) PickableValue(
                        address = TokenDataAddress(
                            source = TokenSources.REGISTER,
                            column = "heading",
                            rowIdentity = feederId,
                            fallbackCb = block.cbNo,
                            displayLabel = "Register > $feederName > Heading",
                            liveValue = block.heading
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(headingH)
                                .background(headingBg)
                                .border(hairline, borderColor),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width((4f * sheetS).dp)
                                    .fillMaxHeight()
                                    .background(accentBar)
                            )
                            Spacer(modifier = Modifier.width((5f * sheetS).dp))
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = headingText,
                                modifier = Modifier.size((11f * sheetS).dp)
                            )
                            Spacer(modifier = Modifier.width((3f * sheetS).dp))
                            Text(
                                text = block.heading,
                                fontFamily = DevanagariFallbackFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = headingFont,
                                color = headingText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Optional Note row
                    if (layout.showNotes && block.note.isNotEmpty()) {
                        PickableValue(
                            address = TokenDataAddress(
                                source = TokenSources.REGISTER,
                                column = "note",
                                rowIdentity = feederId,
                                fallbackCb = block.cbNo,
                                displayLabel = "Register > $feederName > Note",
                                liveValue = block.note
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(extra.jackBusBadgeBg.copy(alpha = 0.7f))
                                    .border(hairline, borderColor)
                                    .padding(horizontal = (8f * sheetS).dp, vertical = (3f * sheetS).dp)
                            ) {
                                Text(
                                    text = block.note,
                                    fontFamily = DevanagariFallbackFont,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = (7.8f * sheetS).sp,
                                    color = extra.jackBusBadgeText
                                )
                            }
                        }
                    }

                    // Data rows (25dp)
                    block.rows.forEachIndexed { rIdx, r ->
                        val hl = highlights[com.example.core.engine.ExtraAndHighlightEngine.registerRowHighlightKey(block.cbNo, rIdx)]
                        val rowBg = if (hl != null) highlightRowBgColor(hl.color) else MaterialTheme.colorScheme.surface
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(dataRowH)
                                .background(rowBg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showCb) {
                                Box(
                                    modifier = Modifier
                                        .width(cbW)
                                        .height(dataRowH)
                                        .background(if (hl != null) rowBg else extra.frozenColBg)
                                        .border(hairline, borderColor)
                                        .padding(horizontal = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = r.cbDisplay,
                                        fontFamily = JetBrainsMonoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = cellFont,
                                        color = if (hl != null) highlightAccentColor(hl.color) else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clipToBounds()
                            ) {
                                Row(modifier = Modifier.syncedHorizontalOffset(hScroll)) {
                                    if (showTrip) {
                                        PickableRegCell(r.trip?.se.orEmpty(), "tripSe", "Trip Se", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.trip?.tak.orEmpty(), "tripTak", "Trip Tak", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.trip?.dur.orEmpty(), "tripDur", "Trip Avadhi", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.trip?.flag.orEmpty(), "tripFlag", "Trip Flag", feederId, block.cbNo, feederName, isTime = false, isMultiRow = isMultiRow, tripFlagW, dataRowH, cellFont, mono = false, borderColor = borderColor, hairline = hairline)
                                    }

                                    if (showBd) {
                                        PickableRegCell(r.bd?.se.orEmpty(), "bdSe", "BD Se", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.bd?.tak.orEmpty(), "bdTak", "BD Tak", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.bd?.dur.orEmpty(), "bdDur", "BD Avadhi", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.bd?.reason.orEmpty(), "bdReason", "BD कारण", feederId, block.cbNo, feederName, isTime = false, isMultiRow = isMultiRow, bdReasonW, dataRowH, cellFont, mono = false, borderColor = borderColor, hairline = hairline)
                                    }

                                    if (showSd) {
                                        PickableRegCell(r.sd?.se.orEmpty(), "sdSe", "SD Se", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.sd?.tak.orEmpty(), "sdTak", "SD Tak", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.sd?.dur.orEmpty(), "sdDur", "SD Avadhi", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.sd?.reason.orEmpty(), "sdReason", "SD Reason", feederId, block.cbNo, feederName, isTime = false, isMultiRow = isMultiRow, reasonW, dataRowH, cellFont, mono = false, borderColor = borderColor, hairline = hairline)
                                    }

                                    if (showRo) {
                                        PickableRegCell(r.ro?.se.orEmpty(), "roSe", "R/O Se", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.ro?.tak.orEmpty(), "roTak", "R/O Tak", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.ro?.dur.orEmpty(), "roDur", "R/O Avadhi", feederId, block.cbNo, feederName, isTime = true, isMultiRow = isMultiRow, timeW, dataRowH, cellFont, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.ro?.type.orEmpty(), "roType", "R/O Type", feederId, block.cbNo, feederName, isTime = false, isMultiRow = isMultiRow, roTypeW, dataRowH, cellFont, bold = true, borderColor = borderColor, hairline = hairline)
                                        PickableRegCell(r.ro?.reason.orEmpty(), "roReason", "R/O कारण", feederId, block.cbNo, feederName, isTime = false, isMultiRow = isMultiRow, roReasonW, dataRowH, cellFont, mono = false, borderColor = borderColor, hairline = hairline)
                                    }

                                    if (showTwr) {
                                        PickableRegCell(r.totalWithRo, "totalWithRo", "Kul (R/O sahit)", feederId, block.cbNo, feederName, isTime = true, isMultiRow = false, totalW, dataRowH, cellFont, bold = true, borderColor = borderColor, hairline = hairline)
                                    }
                                    if (showTwor) {
                                        PickableRegCell(r.totalWithoutRo, "totalWithoutRo", "Kul (bina R/O)", feederId, block.cbNo, feederName, isTime = true, isMultiRow = false, totalW, dataRowH, cellFont, bold = true, borderColor = borderColor, hairline = hairline)
                                    }
                                    if (showUseful) {
                                        PickableRegCell(
                                            text = r.usefulSupply,
                                            column = "usefulSupply",
                                            colLabel = "Upyogi supply",
                                            feederId = feederId,
                                            cbNo = block.cbNo,
                                            feederName = feederName,
                                            isTime = true,
                                            isMultiRow = false,
                                            width = usefulW,
                                            height = dataRowH,
                                            fontSp = cellFont,
                                            bold = true,
                                            textColor = if (r.usefulSupply == "NIL") extra.errorAccent else extra.validBadgeText,
                                            borderColor = borderColor,
                                            hairline = hairline
                                        )
                                    }
                                    visibleCustomCols.forEach { col ->
                                        val cv = r.customValues[col.id].orEmpty()
                                        PickableRegCell(
                                            text = cv,
                                            column = "custom:${col.id}",
                                            colLabel = col.header.ifBlank { col.id },
                                            feederId = feederId,
                                            cbNo = block.cbNo,
                                            feederName = feederName,
                                            isTime = false,
                                            isMultiRow = isMultiRow,
                                            width = customColW,
                                            height = dataRowH,
                                            fontSp = cellFont,
                                            mono = true,
                                            borderColor = borderColor,
                                            hairline = hairline
                                        )
                                    }
                                    if (hasHlNote) {
                                        Box(
                                            modifier = Modifier
                                                .width(hlNoteW)
                                                .height(dataRowH)
                                                .border(hairline, borderColor)
                                                .padding(horizontal = 4.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (hl != null && hl.message.isNotBlank()) {
                                                Text(
                                                    text = hl.message,
                                                    fontSize = (7.8f * sheetS).sp,
                                                    color = highlightAccentColor(hl.color),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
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
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun RegGroupHeader(
    title: String,
    groupH: Dp,
    subH: Dp,
    fontSp: TextUnit,
    tone: ColHeaderTone,
    hairline: Dp,
    subs: List<Triple<String, Dp, String>>,
    groupHint: String
) {
    val extra = LocalToolkitColors.current
    val totalW = subs.fold(0.dp) { acc, triple -> acc + triple.second }
    Column(modifier = Modifier.width(totalW)) {
        Box(
            modifier = Modifier
                .width(totalW)
                .height(groupH)
                .background(tone.bg)
                .border(hairline, extra.gridBorder),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                fontFamily = DevanagariFallbackFont,
                fontWeight = FontWeight.Bold,
                fontSize = fontSp,
                color = tone.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row {
            subs.forEach { (label, w, colKey) ->
                val isTime = colKey.endsWith("Se") || colKey.endsWith("Tak") || colKey.endsWith("Dur")
                PickableValue(
                    address = TokenDataAddress(
                        source = TokenSources.REGISTER,
                        column = colKey,
                        displayLabel = "Register > $groupHint $label",
                        isTimeValue = isTime,
                        isColumnHeader = true
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .width(w)
                            .height(subH)
                            .background(tone.bg)
                            .border(hairline, extra.gridBorder),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = DevanagariFallbackFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = fontSp,
                            color = tone.text,
                            maxLines = 1
                        )
                    }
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
    fontSp: TextUnit,
    tone: ColHeaderTone,
    hairline: Dp,
    alignStart: Boolean = false
) {
    val extra = LocalToolkitColors.current
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(tone.bg)
            .border(hairline, extra.gridBorder)
            .padding(horizontal = 4.dp),
        contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = DevanagariFallbackFont,
            fontWeight = FontWeight.Bold,
            fontSize = fontSp,
            lineHeight = (fontSp.value + 1.8f).sp,
            color = tone.text,
            textAlign = if (alignStart) TextAlign.Start else TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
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
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color,
    hairline: Dp
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .border(hairline, borderColor)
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PickableRegCell(
    text: String,
    column: String,
    colLabel: String,
    feederId: String,
    cbNo: String,
    feederName: String,
    isTime: Boolean,
    isMultiRow: Boolean,
    width: Dp,
    height: Dp,
    fontSp: TextUnit,
    mono: Boolean = true,
    bold: Boolean = false,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color,
    hairline: Dp
) {
    PickableValue(
        address = TokenDataAddress(
            source = TokenSources.REGISTER,
            column = column,
            rowIdentity = feederId,
            fallbackCb = cbNo,
            displayLabel = "Register > $feederName > $colLabel",
            liveValue = text,
            isTimeValue = isTime,
            isMultiRow = isMultiRow
        )
    ) {
        RegDataCell(
            text = text,
            width = width,
            height = height,
            fontSp = fontSp,
            mono = mono,
            bold = bold,
            textColor = textColor,
            borderColor = borderColor,
            hairline = hairline
        )
    }
}

@Composable
private fun Report33TableView(
    date: String,
    rows: List<Report33Row>,
    feeders: List<FeederRow>,
    headers: List<Report33HeaderConfig>,
    extraColumns: List<com.example.core.model.ExtraColumnConfig> = emptyList(),
    rawCustomCells: Map<String, Map<String, String>> = emptyMap(),
    highlights: Map<String, com.example.core.model.HighlightResult> = emptyMap(),
    layout: com.example.core.model.TableLayoutConfig = com.example.core.model.TableLayoutConfig(),
    onCustomCellChange: (String, String, String) -> Unit = { _, _, _ -> },
    appS: Float,
    sheetS: Float,
    rawSheetZoom: Float,
    onZoomChange: (Float) -> Unit
) {
    val extra = LocalToolkitColors.current
    val hairline = rememberHairlineDp()
    var activeEditKey by remember { mutableStateOf<String?>(null) }
    val visibleExtraCols = remember(extraColumns) { extraColumns.filter { it.visible } }
    val hasHlNote = highlights.values.any { it.message.isNotBlank() }

    Column(modifier = Modifier.fillMaxSize()) {
        ReportCardHeader(
            iconBg = extra.validBadgeBg,
            iconTint = extra.validBadgeText,
            iconVector = Icons.Rounded.Bolt,
            title = stringResource(R.string.r33_card_title),
            subtitle = stringResource(R.string.r33_card_subtitle),
            date = date,
            countLabel = "33 kV Feeders: ${rows.size}",
            countBg = extra.validBadgeBg,
            countBorder = if (extra.isDark) Color(0xFF047857) else Color(0xFF6EE7B7),
            countText = extra.validBadgeText,
            appS = appS
        )

        if (rows.isEmpty()) {
            EmptyReportState(
                title = stringResource(R.string.report33_empty_title),
                description = stringResource(R.string.report33_empty_desc)
            )
            return
        }

        val headerMap = remember(headers) { headers.associateBy { it.id } }
        val showSub = headerMap["substation"]?.let { it.visible && !it.deleted } ?: true
        val showFeeder = headerMap["feederDisplay"]?.let { it.visible && !it.deleted } ?: true
        val showSched = headerMap["scheduledSupply"]?.let { it.visible && !it.deleted } ?: true
        val showActual = headerMap["actualSupply"]?.let { it.visible && !it.deleted } ?: true
        val showComp = headerMap["compensated"]?.let { it.visible && !it.deleted } ?: true
        val showReason = headerMap["reason"]?.let { it.visible && !it.deleted } ?: true
        val showRemarks = headerMap["remarks"]?.let { it.visible && !it.deleted } ?: true
        val headerLabels = remember(headers) { headers.associate { it.id to it.label } }

        fun r33ColW(id: String, base: Float): Dp {
            val lw = layout.columnWidths[id]?.takeIf { it > 0 }?.toFloat()
            val hw = headerMap[id]?.widthDp?.takeIf { it > 0 }?.toFloat()
            return ((lw ?: hw ?: base) * sheetS).dp
        }
        val hScroll = rememberScrollState()
        val subW = r33ColW("substation", 68f)
        val feederW = r33ColW("feederDisplay", 102f)
        val schedW = r33ColW("scheduledSupply", 58f)
        val actualW = r33ColW("actualSupply", 58f)
        val compW = r33ColW("compensated", 66f)
        val reasonW = r33ColW("reason", 96f)
        val remarksW = r33ColW("remarks", 190f)
        val extraColW = (76f * sheetS).dp
        val hlNoteW = (110f * sheetS).dp
        val hdrH = ((if (layout.headerHeightDp > 0) layout.headerHeightDp.toFloat() else 30f) * sheetS).dp
        val minRowH = ((if (layout.rowHeightDp > 0) layout.rowHeightDp.toFloat() else 30f) * sheetS).dp
        val baseCellSp = if (layout.fontSizeSp > 0f) layout.fontSizeSp else 9f
        val hdrFont = ((baseCellSp - 1.0f).coerceAtLeast(6.5f) * sheetS).sp
        val cellFont = (baseCellSp * sheetS).sp
        val borderColor = extra.gridBorder

        // Frozen colored header matching screenshot 3_report33
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.colCb.bg)
        ) {
            if (showSub) {
                PickableValue(
                    address = TokenDataAddress(
                        source = TokenSources.REPORT33,
                        column = "substation",
                        displayLabel = "33 kV Report > Substation",
                        isColumnHeader = true
                    )
                ) {
                    RegSingleTallHeader(
                        label = headerLabels["substation"]?.ifBlank { "Substation Name" } ?: "Substation Name",
                        width = subW,
                        height = hdrH,
                        fontSp = hdrFont,
                        tone = extra.colCb,
                        hairline = hairline,
                        alignStart = true
                    )
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(hScroll)
            ) {
                if (showFeeder) PickableValue(TokenDataAddress(TokenSources.REPORT33, "feederDisplay", displayLabel = "33 kV Report > Feeder Name", isColumnHeader = true)) {
                    RegSingleTallHeader(headerLabels["feederDisplay"]?.ifBlank { "Feeder Name" } ?: "Feeder Name", feederW, hdrH, hdrFont, extra.colSe, hairline, alignStart = true)
                }
                if (showSched) PickableValue(TokenDataAddress(TokenSources.REPORT33, "scheduledSupply", displayLabel = "33 kV Report > Scheduled Supply", isColumnHeader = true)) {
                    RegSingleTallHeader(headerLabels["scheduledSupply"]?.ifBlank { "Scheduled Supply" } ?: "Scheduled Supply", schedW, hdrH, hdrFont, extra.colSide, hairline)
                }
                if (showActual) PickableValue(TokenDataAddress(TokenSources.REPORT33, "actualSupply", displayLabel = "33 kV Report > Actual Supply", isTimeValue = true, isColumnHeader = true)) {
                    RegSingleTallHeader(headerLabels["actualSupply"]?.ifBlank { "Actual Supply" } ?: "Actual Supply", actualW, hdrH, hdrFont, extra.colTak, hairline)
                }
                if (showComp) PickableValue(TokenDataAddress(TokenSources.REPORT33, "compensated", displayLabel = "33 kV Report > Compensated", isColumnHeader = true)) {
                    RegSingleTallHeader(headerLabels["compensated"]?.ifBlank { "Compensated" } ?: "Compensated", compW, hdrH, hdrFont, extra.colSide, hairline)
                }
                if (showReason) PickableValue(TokenDataAddress(TokenSources.REPORT33, "reason", displayLabel = "33 kV Report > Reason", isColumnHeader = true)) {
                    RegSingleTallHeader(headerLabels["reason"]?.ifBlank { "Reason" } ?: "Reason", reasonW, hdrH, hdrFont, extra.colFlag, hairline, alignStart = true)
                }
                if (showRemarks) PickableValue(TokenDataAddress(TokenSources.REPORT33, "remarks", displayLabel = "33 kV Report > Remarks", isColumnHeader = true)) {
                    RegSingleTallHeader(headerLabels["remarks"]?.ifBlank { "Remarks" } ?: "Remarks", remarksW, hdrH, hdrFont, extra.colCheck, hairline, alignStart = true)
                }
                visibleExtraCols.forEach { col ->
                    PickableValue(TokenDataAddress(TokenSources.REPORT33, "extra:${col.id}", displayLabel = "33 kV Report > ${col.label}", isColumnHeader = true)) {
                        RegSingleTallHeader(col.label, extraColW, hdrH, hdrFont, extra.colSe, hairline, alignStart = true)
                    }
                }
                if (hasHlNote) {
                    RegSingleTallHeader("Note", hlNoteW, hdrH, hdrFont, extra.colFlag, hairline, alignStart = true)
                }
            }
        }

        val r33BottomClearance = com.example.ui.components.rememberSheetBottomClearance(minFreeScroll = 260.dp)
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = r33BottomClearance),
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
                    currentZoom = rawSheetZoom,
                    onZoomChange = onZoomChange
                )
        ) {
            itemsIndexed(
                items = rows,
                key = { _, r -> r.cbNo },
                contentType = { _, _ -> "report33_row" }
            ) { _, row ->
                val isFull = row.actualSupply == "24"
                val isZero = row.actualSupply == "0"
                val hl = highlights[row.cbNo]
                val matchedFeeder = feeders.firstOrNull { compareCb(it.cbNo, row.cbNo) == 0 }
                val feederId = matchedFeeder?.id.orEmpty()
                val feederName = matchedFeeder?.name?.takeIf { it.isNotBlank() } ?: row.feederDisplay.ifBlank { "CB-${row.cbNo}" }
                val rowBg = if (hl != null) highlightRowBgColor(hl.color) else MaterialTheme.colorScheme.surface

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minRowH)
                        .background(rowBg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showSub) {
                        PickableValue(
                            address = TokenDataAddress(
                                source = TokenSources.REPORT33,
                                column = "substation",
                                rowIdentity = feederId,
                                fallbackCb = row.cbNo,
                                displayLabel = "33 kV Report > $feederName > Substation",
                                liveValue = row.substation
                            )
                        ) {
                            Report33Cell(
                                text = row.substation,
                                width = subW,
                                minH = minRowH,
                                fontSp = cellFont,
                                bold = row.substation.isNotEmpty(),
                                alignStart = true,
                                borderColor = borderColor,
                                hairline = hairline
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clipToBounds()
                    ) {
                        Row(
                            modifier = Modifier.syncedHorizontalOffset(hScroll),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showFeeder) PickableValue(TokenDataAddress(TokenSources.REPORT33, "feederDisplay", feederId, row.cbNo, "33 kV Report > $feederName > Feeder Name", row.feederDisplay)) {
                                Report33Cell(row.feederDisplay, feederW, minRowH, cellFont, bold = true, alignStart = true, borderColor = borderColor, hairline = hairline)
                            }
                            if (showSched) PickableValue(TokenDataAddress(TokenSources.REPORT33, "scheduledSupply", feederId, row.cbNo, "33 kV Report > $feederName > Scheduled Supply", row.scheduledSupply)) {
                                Report33Cell(row.scheduledSupply, schedW, minRowH, cellFont, mono = true, alignEnd = true, color = MaterialTheme.colorScheme.onSurfaceVariant, borderColor = borderColor, hairline = hairline)
                            }
                            if (showActual) {
                                PickableValue(TokenDataAddress(TokenSources.REPORT33, "actualSupply", feederId, row.cbNo, "33 kV Report > $feederName > Actual Supply", row.actualSupply, isTimeValue = true)) {
                                    Report33Cell(
                                        text = row.actualSupply,
                                        width = actualW,
                                        minH = minRowH,
                                        fontSp = cellFont,
                                        mono = true,
                                        bold = true,
                                        alignEnd = true,
                                        color = when {
                                            isFull -> extra.validBadgeText
                                            isZero -> extra.errorAccent
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        borderColor = borderColor,
                                        hairline = hairline
                                    )
                                }
                            }
                            if (showComp) PickableValue(TokenDataAddress(TokenSources.REPORT33, "compensated", feederId, row.cbNo, "33 kV Report > $feederName > Compensated", row.compensated)) {
                                Report33Cell(row.compensated, compW, minRowH, cellFont, borderColor = borderColor, hairline = hairline)
                            }
                            if (showReason) PickableValue(TokenDataAddress(TokenSources.REPORT33, "reason", feederId, row.cbNo, "33 kV Report > $feederName > Reason", row.reason)) {
                                Report33Cell(row.reason, reasonW, minRowH, cellFont, alignStart = true, borderColor = borderColor, hairline = hairline)
                            }
                            if (showRemarks) {
                                PickableValue(TokenDataAddress(TokenSources.REPORT33, "remarks", feederId, row.cbNo, "33 kV Report > $feederName > Remarks", row.remarks)) {
                                    Box(
                                        modifier = Modifier
                                            .width(remarksW)
                                            .heightIn(min = minRowH)
                                            .border(hairline, borderColor)
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = row.remarks,
                                            fontFamily = DevanagariFallbackFont,
                                            fontSize = cellFont,
                                            lineHeight = (cellFont.value + 3f).sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            visibleExtraCols.forEach { col ->
                                val rawVal = rawCustomCells[row.cbNo]?.get(col.id).orEmpty()
                                val displayVal = row.customValues[col.id] ?: rawVal
                                val eKey = "r33:${row.cbNo}:x:${col.id}"
                                PickableValue(TokenDataAddress(TokenSources.REPORT33, "extra:${col.id}", feederId, row.cbNo, "33 kV Report > $feederName > ${col.label}", displayVal)) {
                                    ExtraColumnTableCell(
                                        cellKey = eKey,
                                        column = col,
                                        value = if (col.kind == com.example.core.model.ExtraColKind.CALCULATED) displayVal else rawVal,
                                        width = extraColW,
                                        height = minRowH,
                                        fontSp = cellFont,
                                        cellPad = (6f * sheetS).dp,
                                        hairline = hairline,
                                        borderColor = borderColor,
                                        maxLines = 2,
                                        isEditing = activeEditKey == eKey,
                                        onStartEdit = { activeEditKey = eKey },
                                        onStopEdit = { if (activeEditKey == eKey) activeEditKey = null },
                                        onValueChange = { onCustomCellChange(row.cbNo, col.id, it) }
                                    )
                                }
                            }
                            if (hasHlNote) {
                                Box(
                                    modifier = Modifier
                                        .width(hlNoteW)
                                        .heightIn(min = minRowH)
                                        .border(hairline, borderColor)
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (hl != null && hl.message.isNotBlank()) {
                                        Text(
                                            text = hl.message,
                                            fontSize = (8f * sheetS).sp,
                                            color = highlightAccentColor(hl.color),
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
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
    alignEnd: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color,
    hairline: Dp
) {
    Box(
        modifier = Modifier
            .width(width)
            .heightIn(min = minH)
            .border(hairline, borderColor)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = when {
            alignStart -> Alignment.CenterStart
            alignEnd -> Alignment.CenterEnd
            else -> Alignment.Center
        }
    ) {
        if (text.isNotEmpty()) {
            Text(
                text = text,
                fontFamily = if (mono) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                fontSize = fontSp,
                color = color,
                textAlign = when {
                    alignStart -> TextAlign.Start
                    alignEnd -> TextAlign.End
                    else -> TextAlign.Center
                }
            )
        }
    }
}

@Composable
private fun EmptyReportState(
    title: String,
    description: String
) {
    val appS = LocalToolkitScale.current.app
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding((16f * appS).dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Assessment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size((32f * appS).dp)
            )
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = (10f * appS).sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                fontSize = (8.5f * appS).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun TextReportDialog(
    date: String,
    initialText: String,
    templates: List<TextTemplateConfig>,
    activeTemplateId: String,
    onGenerateTextForTemplate: (String) -> String,
    onCheckIssuesForTemplate: (String) -> List<TokenIssue>,
    onOpenTokensFix: () -> Unit,
    onReportActionCompleted: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTplId by remember(activeTemplateId) { mutableStateOf(activeTemplateId) }
    var editableText by remember(initialText) { mutableStateOf(initialText) }
    var pendingWarningIssues by remember { mutableStateOf<List<TokenIssue>?>(null) }
    var pendingWarningAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val safeDate = remember(date) { date.replace(Regex("[\\\\/:*?\"<>|]"), "-").ifBlank { "report" } }
    val copiedMsg = stringResource(R.string.msg_copied)
    val savedMsg = stringResource(R.string.msg_saved_txt)
    val saveFailedMsg = stringResource(R.string.msg_save_failed)

    fun guardAction(action: () -> Unit) {
        val issues = onCheckIssuesForTemplate(selectedTplId)
        if (issues.isEmpty()) {
            action()
        } else {
            pendingWarningIssues = issues
            pendingWarningAction = action
        }
    }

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
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.dialog_text_report_title),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        },
        text = {
            val reportDialogVScroll = rememberScrollState()
            var isEditMode by remember(initialText) { mutableStateOf(false) }
            val editorFocusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawScrollIndicators(vScroll = reportDialogVScroll)
                    .verticalScroll(reportDialogVScroll),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (templates.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        templates.forEach { tpl ->
                            val isSel = tpl.id == selectedTplId
                            CompactActionButton(
                                onClick = {
                                    selectedTplId = tpl.id
                                    editableText = onGenerateTextForTemplate(tpl.id)
                                },
                                bgColor = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                borderColor = null,
                                height = 26.dp,
                                cornerRadius = 6.dp,
                                horizontalPadding = 8.dp
                            ) {
                                val baseName = tpl.name.ifBlank { tpl.id }
                                Text(
                                    text = baseName,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactActionButton(
                        onClick = {
                            isEditMode = false
                            keyboardController?.hide()
                        },
                        bgColor = if (!isEditMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = null,
                        height = 28.dp,
                        cornerRadius = 6.dp,
                        horizontalPadding = 10.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("text_report_scroll_toggle")
                    ) {
                        Text(
                            text = "View Mode",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!isEditMode) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    CompactActionButton(
                        onClick = { isEditMode = true },
                        bgColor = if (isEditMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = null,
                        height = 28.dp,
                        cornerRadius = 6.dp,
                        horizontalPadding = 10.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("text_report_edit_toggle")
                    ) {
                        Text(
                            text = "Edit Mode",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isEditMode) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (!isEditMode) {
                    Text(
                        text = "Scroll normal • Edit karne ke liye single tap karein",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    UniversalMonospaceBox(
                        text = editableText.ifBlank { "(khali report)" },
                        minHeight = 160.dp,
                        maxHeight = 320.dp,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        cornerRadius = 8.dp,
                        contentPadding = PaddingValues(10.dp),
                        selectable = false,
                        modifier = Modifier
                            .testTag("text_report_4way_box")
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { isEditMode = true })
                            }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        runCatching {
                            editorFocusRequester.requestFocus()
                            keyboardController?.show()
                        }
                    }
                    OutlinedTextField(
                        value = editableText,
                        onValueChange = { editableText = it },
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFont,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp)
                            .focusRequester(editorFocusRequester)
                            .testTag("text_report_editor")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            guardAction {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Substation Report", editableText))
                                Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                onReportActionCompleted()
                            }
                        },
                        modifier = Modifier.testTag("text_report_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_copy), fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            guardAction {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, editableText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Report"))
                                onReportActionCompleted()
                            }
                        },
                        modifier = Modifier.testTag("text_report_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_share), fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = { guardAction { saveLauncher.launch("Report_${safeDate}.txt") } },
                        modifier = Modifier.testTag("text_report_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SaveAlt,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_save_txt), fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )

    pendingWarningIssues?.let { issues ->
        PreExportWarningDialog(
            issues = issues,
            onFix = {
                pendingWarningIssues = null
                pendingWarningAction = null
                onOpenTokensFix()
            },
            onContinueAnyway = {
                val act = pendingWarningAction
                pendingWarningIssues = null
                pendingWarningAction = null
                act?.invoke()
            },
            onDismiss = {
                pendingWarningIssues = null
                pendingWarningAction = null
            }
        )
    }
}
