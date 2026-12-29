package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.core.engine.PdfLayoutModel
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.model.TokenIssue
import com.example.pdf.PdfReportGenerator
import com.example.ui.ToolkitUiState
import com.example.ui.theme.LocalToolkitColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PdfKind { REGISTER, REPORT_33 }

@Composable
fun PdfExportDialog(
    state: ToolkitUiState,
    tokenContext: TokenEvalContext? = null,
    onCheckExportIssues: (List<String>) -> List<TokenIssue> = { emptyList() },
    onOpenTokensFix: () -> Unit = {},
    onPdfActionCompleted: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extra = LocalToolkitColors.current
    var busy by remember { mutableStateOf(false) }
    var pendingSaveKind by remember { mutableStateOf<PdfKind?>(null) }
    var registerTitleTpl by remember { mutableStateOf(TextFieldValue("")) }
    var report33TitleTpl by remember { mutableStateOf(TextFieldValue("")) }
    var pendingWarningIssues by remember { mutableStateOf<List<TokenIssue>?>(null) }
    var pendingWarningAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun resolveTitle(raw: String): String {
        if (raw.isBlank() || tokenContext == null || state.config.customTokens.isEmpty()) return raw.trim()
        return TokenEngine.interpolateWithTokens(
            template = raw,
            tokens = state.config.customTokens,
            context = tokenContext
        ).trim()
    }

    fun resolveSummary(layout: com.example.core.model.TableLayoutConfig): String {
        if (tokenContext == null || layout.pdfSummaryTemplate.isBlank()) return ""
        return com.example.core.engine.renderTextSectionBlock(
            section = com.example.core.model.TextTemplateSection(
                id = "pdf_summary",
                title = layout.pdfSummaryTitle,
                source = layout.pdfSummarySource.ifBlank { "events" },
                itemTemplate = layout.pdfSummaryTemplate,
                itemSeparator = "\\n",
                filterField = layout.pdfSummaryFilterField,
                filterOp = layout.pdfSummaryFilterOp,
                filterValue = layout.pdfSummaryFilterValue
            ),
            date = state.date,
            context = tokenContext,
            customTokens = state.config.customTokens
        )
    }

    fun guardAction(kind: PdfKind, titleText: String, action: () -> Unit) {
        val layout = if (kind == PdfKind.REGISTER) state.config.registerLayout else state.config.report33Layout
        val issues = if (tokenContext != null && layout.pdfSummaryTemplate.isNotBlank()) {
            val summaryBuiltIns = com.example.core.engine.HealthInspector.validPlaceholdersForSources(
                sources = listOf(layout.pdfSummarySource.ifBlank { "events" }),
                customTabs = state.config.customTabs,
                eventsExtraColumns = state.config.eventsExtraColumns,
                feedersExtraColumns = state.config.feedersExtraColumns,
                report33ExtraColumns = state.config.report33ExtraColumns
            )
            val titleIssues = if (titleText.isNotBlank()) {
                TokenEngine.validateBeforeExport(
                    textsToScan = listOf(titleText),
                    tokens = state.config.customTokens,
                    context = tokenContext,
                    builtInKeysLower = com.example.core.engine.TEXT_ROOT_META_KEYS
                )
            } else emptyList()
            val summaryIssues = TokenEngine.validateBeforeExport(
                textsToScan = listOf(layout.pdfSummaryTitle, layout.pdfSummaryTemplate).filter { it.isNotBlank() },
                tokens = state.config.customTokens,
                context = tokenContext,
                builtInKeysLower = summaryBuiltIns
            )
            (titleIssues + summaryIssues).distinctBy { it.message }
        } else {
            onCheckExportIssues(listOf(titleText).filter { it.isNotBlank() })
        }
        if (issues.isEmpty()) {
            action()
        } else {
            pendingWarningIssues = issues
            pendingWarningAction = action
        }
    }

    val savedMsg = stringResource(R.string.msg_pdf_saved)

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val kind = pendingSaveKind
        pendingSaveKind = null
        if (uri != null && kind != null) {
            busy = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            when (kind) {
                                PdfKind.REGISTER -> PdfReportGenerator.writeRegisterPdf(
                                    date = state.date,
                                    blocks = state.registerBlocks,
                                    feeders = state.feeders,
                                    output = out,
                                    titleOverride = resolveTitle(registerTitleTpl.text),
                                    registerHeaders = state.config.registerHeaders,
                                    customRegisterColumns = state.config.customRegisterColumns,
                                    layout = state.config.registerLayout,
                                    summaryText = resolveSummary(state.config.registerLayout)
                                )
                                PdfKind.REPORT_33 -> PdfReportGenerator.writeReport33Pdf(
                                    date = state.date,
                                    rows = state.report33Rows,
                                    headers = state.config.report33Headers,
                                    output = out,
                                    titleOverride = resolveTitle(report33TitleTpl.text),
                                    extraColumns = state.config.report33ExtraColumns,
                                    layout = state.config.report33Layout,
                                    summaryText = resolveSummary(state.config.report33Layout)
                                )
                            }
                        } ?: throw IllegalStateException("Output stream unavailable")
                    }
                }
                busy = false
                res.fold(
                    onSuccess = {
                        Toast.makeText(context, savedMsg, Toast.LENGTH_SHORT).show()
                        onPdfActionCompleted()
                    },
                    onFailure = { err ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.msg_pdf_failed, err.message ?: "Error"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    fun sharePdf(kind: PdfKind) {
        busy = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val file = when (kind) {
                        PdfKind.REGISTER -> PdfReportGenerator.writeRegisterPdfToCache(
                            context = context,
                            date = state.date,
                            blocks = state.registerBlocks,
                            feeders = state.feeders,
                            titleOverride = resolveTitle(registerTitleTpl.text),
                            registerHeaders = state.config.registerHeaders,
                            customRegisterColumns = state.config.customRegisterColumns,
                            layout = state.config.registerLayout,
                            summaryText = resolveSummary(state.config.registerLayout)
                        )
                        PdfKind.REPORT_33 -> PdfReportGenerator.writeReport33PdfToCache(
                            context = context,
                            date = state.date,
                            rows = state.report33Rows,
                            headers = state.config.report33Headers,
                            titleOverride = resolveTitle(report33TitleTpl.text),
                            extraColumns = state.config.report33ExtraColumns,
                            layout = state.config.report33Layout,
                            summaryText = resolveSummary(state.config.report33Layout)
                        )
                    }
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }
            }
            busy = false
            res.fold(
                onSuccess = { uri ->
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val title = if (kind == PdfKind.REGISTER) "Share Register PDF" else "Share 33 kV Report PDF"
                    context.startActivity(Intent.createChooser(shareIntent, title))
                    onPdfActionCompleted()
                },
                onFailure = { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.msg_pdf_failed, err.message ?: "Error"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.dialog_pdf_export_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            val pdfVScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawScrollIndicators(vScroll = pdfVScroll)
                    .verticalScroll(pdfVScroll)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PdfOptionCard(
                    title = stringResource(R.string.pdf_register_title),
                    description = stringResource(R.string.pdf_register_desc),
                    fileName = PdfLayoutModel.registerPdfFileName(state.date),
                    enabled = !busy,
                    saveTag = "pdf_register_save_button",
                    shareTag = "pdf_register_share_button",
                    onSave = {
                        guardAction(PdfKind.REGISTER, registerTitleTpl.text) {
                            pendingSaveKind = PdfKind.REGISTER
                            saveLauncher.launch(PdfLayoutModel.registerPdfFileName(state.date))
                        }
                    },
                    onShare = { guardAction(PdfKind.REGISTER, registerTitleTpl.text) { sharePdf(PdfKind.REGISTER) } }
                )

                if (tokenContext != null && state.config.customTokens.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            value = registerTitleTpl,
                            onValueChange = { registerTitleTpl = it },
                            label = { Text("Register PDF title (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        InsertTokenButton(
                            tokens = state.config.customTokens,
                            tokenContext = tokenContext,
                            label = "Token",
                            onInsert = { ref -> registerTitleTpl = insertTextAtCursor(registerTitleTpl, ref) }
                        )
                    }
                }

                PdfOptionCard(
                    title = stringResource(R.string.pdf_report33_title),
                    description = stringResource(R.string.pdf_report33_desc),
                    fileName = PdfLayoutModel.report33PdfFileName(state.date),
                    enabled = !busy,
                    saveTag = "pdf_report33_save_button",
                    shareTag = "pdf_report33_share_button",
                    onSave = {
                        guardAction(PdfKind.REPORT_33, report33TitleTpl.text) {
                            pendingSaveKind = PdfKind.REPORT_33
                            saveLauncher.launch(PdfLayoutModel.report33PdfFileName(state.date))
                        }
                    },
                    onShare = { guardAction(PdfKind.REPORT_33, report33TitleTpl.text) { sharePdf(PdfKind.REPORT_33) } }
                )

                if (tokenContext != null && state.config.customTokens.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            value = report33TitleTpl,
                            onValueChange = { report33TitleTpl = it },
                            label = { Text("33 kV PDF title (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        InsertTokenButton(
                            tokens = state.config.customTokens,
                            tokenContext = tokenContext,
                            label = "Token",
                            onInsert = { ref -> report33TitleTpl = insertTextAtCursor(report33TitleTpl, ref) }
                        )
                    }
                }

                if (busy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Generating PDF…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.testTag("pdf_dialog_close_button")
            ) {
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
                onDismiss()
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

@Composable
private fun PdfOptionCard(
    title: String,
    description: String,
    fileName: String,
    enabled: Boolean,
    saveTag: String,
    shareTag: String,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    val extra = LocalToolkitColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extra.gridBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = fileName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSave,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag(saveTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SaveAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_save_pdf))
                }
                OutlinedButton(
                    onClick = onShare,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag(shareTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_share))
                }
            }
        }
    }
}
