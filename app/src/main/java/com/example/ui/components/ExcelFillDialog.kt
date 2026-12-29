package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.core.engine.ColumnMapping
import com.example.core.engine.SheetAnalysis
import com.example.core.engine.SheetInfo
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.XlsxEngine
import com.example.core.model.TokenIssue
import com.example.data.ExcelTemplateStore
import com.example.data.SavedTemplateMeta
import com.example.ui.ToolkitUiState
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

private fun resolveDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "template.xlsx"
    } catch (_: Exception) {
        "template.xlsx"
    }
}

@Composable
fun ExcelFillDialog(
    state: ToolkitUiState,
    tokenContext: TokenEvalContext? = null,
    onCheckExportIssues: (List<String>) -> List<TokenIssue> = { emptyList() },
    onOpenTokensFix: () -> Unit = {},
    onOpenRemarksFix: () -> Unit = {},
    onExcelActionCompleted: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extra = LocalToolkitColors.current
    val store = remember { ExcelTemplateStore(context) }

    val appEntries = remember(state.report33Rows, state.feeders) {
        XlsxEngine.buildApp33KvEntries(state.report33Rows, state.feeders)
    }

    var savedMeta by remember { mutableStateOf<SavedTemplateMeta?>(null) }
    var busy by remember { mutableStateOf(false) }

    var loadedFileName by remember { mutableStateOf("") }
    var loadedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var sheets by remember { mutableStateOf<List<SheetInfo>>(emptyList()) }
    var selectedSheet by remember { mutableStateOf<SheetInfo?>(null) }
    var analysis by remember { mutableStateOf<SheetAnalysis?>(null) }
    var mapping by remember { mutableStateOf(ColumnMapping()) }
    var tokenMappingRows by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val tokenRowSelections = remember { androidx.compose.runtime.mutableStateMapOf<Int, TextRange>() }
    var outputFileName by remember { mutableStateOf("") }
    var pendingWarningIssues by remember { mutableStateOf<List<TokenIssue>?>(null) }
    var pendingWarningAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val tplSavedMsg = stringResource(R.string.msg_tpl_saved)
    val tplRemovedMsg = stringResource(R.string.msg_tpl_removed)

    fun tokenMappingMap(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((cell, expr) in tokenMappingRows) {
            val cleanCell = cell.trim().uppercase()
            val cleanExpr = expr.trim()
            if (cleanCell.isNotEmpty() && cleanExpr.isNotEmpty()) {
                out[cleanCell] = cleanExpr
            }
        }
        return out
    }

    fun resolveExtraCells(): Map<String, String> {
        val ctx = tokenContext ?: return emptyMap()
        val rawMap = tokenMappingMap()
        if (rawMap.isEmpty()) return emptyMap()
        return TokenEngine.resolveExcelTokenCells(rawMap, state.config.customTokens, ctx)
    }

    fun guardExport(action: () -> Unit) {
        val exprs = tokenMappingRows.map { it.second }.filter { it.isNotBlank() }
        val issues = onCheckExportIssues(exprs)
        if (issues.isEmpty()) {
            action()
        } else {
            pendingWarningIssues = issues
            pendingWarningAction = action
        }
    }

    LaunchedEffect(Unit) {
        savedMeta = store.loadSavedTemplateMeta()
    }

    suspend fun analyzeWorkbook(
        fileName: String,
        bytes: ByteArray,
        targetSheet: SheetInfo,
        override: ColumnMapping?
    ) {
        val savedMap = override ?: store.loadMapping(fileName, targetSheet.name)
        val savedTokenMap = store.loadTokenMappings(fileName, targetSheet.name)
        val result = withContext(Dispatchers.Default) {
            runCatching { XlsxEngine.analyzeSheetFor33Kv(bytes, targetSheet, appEntries, savedMap) }
        }
        result.fold(
            onSuccess = { res ->
                analysis = res
                mapping = res.detectedMapping
                if (override == null) {
                    tokenMappingRows = savedTokenMap.entries.map { it.key to it.value }
                }
            },
            onFailure = { err ->
                Toast.makeText(
                    context,
                    context.getString(R.string.msg_xlsx_failed, err.message ?: "Analyze error"),
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    suspend fun openWorkbookBytes(fileName: String, bytes: ByteArray, preferredSheetName: String = "") {
        busy = true
        val sheetsRes = withContext(Dispatchers.Default) {
            runCatching { XlsxEngine.readWorkbookSheets(bytes) }
        }
        sheetsRes.fold(
            onSuccess = { list ->
                loadedFileName = fileName
                loadedBytes = bytes
                sheets = list
                val picked = list.firstOrNull { it.name.equals(preferredSheetName, ignoreCase = true) }
                    ?: list.first()
                selectedSheet = picked
                outputFileName = XlsxEngine.outputExcelFileName(fileName, state.date)
                analyzeWorkbook(fileName, bytes, picked, null)
            },
            onFailure = { err ->
                Toast.makeText(
                    context,
                    context.getString(R.string.msg_xlsx_failed, err.message ?: "Invalid .xlsx"),
                    Toast.LENGTH_LONG
                ).show()
            }
        )
        busy = false
    }

    // Use */* so Android 7 does not grey out .xlsx files
    val pickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val readRes = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = resolveDisplayName(context, uri)
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("File open nahi ho saki.")
                        name to bytes
                    }
                }
                busy = false
                readRes.fold(
                    onSuccess = { (name, bytes) -> openWorkbookBytes(name, bytes) },
                    onFailure = { err ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.msg_xlsx_failed, err.message ?: "Read error"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(XLSX_MIME)
    ) { uri ->
        val bytes = loadedBytes
        val curAnalysis = analysis
        if (uri != null && bytes != null && curAnalysis != null) {
            scope.launch {
                busy = true
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        store.saveMapping(loadedFileName, curAnalysis.sheetName, mapping)
                        store.saveTokenMappings(loadedFileName, curAnalysis.sheetName, tokenMappingMap())
                        val filled = XlsxEngine.generateFilledWorkbook(
                            originalBytes = bytes,
                            analysis = curAnalysis,
                            mapping = mapping,
                            dateValue = state.date,
                            extraTokenCells = resolveExtraCells()
                        )
                        context.contentResolver.openOutputStream(uri)?.use { it.write(filled.bytes) }
                            ?: throw IllegalStateException("Output stream unavailable")
                        filled.updatedCellCount
                    }
                }
                busy = false
                res.fold(
                    onSuccess = { count ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.msg_xlsx_saved, count),
                            Toast.LENGTH_SHORT
                        ).show()
                        onExcelActionCompleted()
                    },
                    onFailure = { err ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.msg_xlsx_failed, err.message ?: "Save error"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    fun shareFilledWorkbook() {
        val bytes = loadedBytes ?: return
        val curAnalysis = analysis ?: return
        scope.launch {
            busy = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    store.saveMapping(loadedFileName, curAnalysis.sheetName, mapping)
                    store.saveTokenMappings(loadedFileName, curAnalysis.sheetName, tokenMappingMap())
                    val filled = XlsxEngine.generateFilledWorkbook(
                        originalBytes = bytes,
                        analysis = curAnalysis,
                        mapping = mapping,
                        dateValue = state.date,
                        extraTokenCells = resolveExtraCells()
                    )
                    val dir = File(context.cacheDir, "xlsx").apply { mkdirs() }
                    val safeName = outputFileName.trim().ifEmpty { XlsxEngine.outputExcelFileName(loadedFileName, state.date) }
                        .let { if (it.endsWith(".xlsx", ignoreCase = true)) it else "$it.xlsx" }
                    val file = File(dir, safeName)
                    file.writeBytes(filled.bytes)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
            }
            busy = false
            res.fold(
                onSuccess = { uri ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = XLSX_MIME
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share Filled Excel"))
                    onExcelActionCompleted()
                },
                onFailure = { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.msg_xlsx_failed, err.message ?: "Share error"),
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
            .widthIn(max = 620.dp)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TableView,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.dialog_excel_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // File picker + Saved template controls
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { pickLauncher.launch(arrayOf("*/*")) },
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("excel_pick_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.btn_pick_xlsx), maxLines = 1)
                        }

                        if (savedMeta != null) {
                            OutlinedButton(
                                onClick = {
                                    val meta = savedMeta ?: return@OutlinedButton
                                    scope.launch {
                                        val bytes = store.loadSavedTemplateBytes()
                                        if (bytes != null) {
                                            openWorkbookBytes(meta.fileName, bytes, meta.selectedSheetName)
                                        }
                                    }
                                },
                                enabled = !busy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("excel_use_template_button")
                            ) {
                                Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.btn_use_saved_tpl), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Saved template status line
                savedMeta?.let { meta ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, extra.gridBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Saved: ${meta.fileName}" + if (meta.selectedSheetName.isNotBlank()) " · ${meta.selectedSheetName}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            store.clearSavedTemplate()
                                            savedMeta = null
                                            Toast.makeText(context, tplRemovedMsg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("excel_remove_template_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.btn_remove_tpl),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (busy) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Processing .xlsx…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (loadedBytes == null) {
                    item {
                        Text(
                            text = stringResource(R.string.excel_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                } else {
                    // Sheet selector
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${stringResource(R.string.label_excel_sheet)} · $loadedFileName",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        val bytes = loadedBytes ?: return@TextButton
                                        val sheet = selectedSheet ?: return@TextButton
                                        scope.launch {
                                            savedMeta = store.saveTemplate(loadedFileName, bytes, sheet.name, sheet.path)
                                            Toast.makeText(context, tplSavedMsg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("excel_save_template_button")
                                ) {
                                    Text(stringResource(R.string.btn_save_as_tpl), fontSize = 11.sp)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                sheets.forEach { sheet ->
                                    FilterChip(
                                        selected = sheet.path == selectedSheet?.path,
                                        onClick = {
                                            val bytes = loadedBytes ?: return@FilterChip
                                            selectedSheet = sheet
                                            scope.launch {
                                                analyzeWorkbook(loadedFileName, bytes, sheet, null)
                                            }
                                        },
                                        label = { Text(sheet.name, maxLines = 1) },
                                        modifier = Modifier.testTag("excel_sheet_${sheet.name}")
                                    )
                                }
                            }
                        }
                    }

                    // Mapping overrides
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, extra.gridBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.label_excel_mapping),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MappingField(stringResource(R.string.label_excel_feeder_col), mapping.feederCol, Modifier.weight(1f)) {
                                        mapping = mapping.copy(feederCol = it.uppercase())
                                    }
                                    MappingField(stringResource(R.string.label_excel_actual_col), mapping.actualSupplyCol, Modifier.weight(1f)) {
                                        mapping = mapping.copy(actualSupplyCol = it.uppercase())
                                    }
                                    MappingField(stringResource(R.string.label_excel_date_cell), mapping.dateCell, Modifier.weight(1f)) {
                                        mapping = mapping.copy(dateCell = it.uppercase())
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MappingField(stringResource(R.string.label_excel_reason_col), mapping.reasonCol, Modifier.weight(1f)) {
                                        mapping = mapping.copy(reasonCol = it.uppercase())
                                    }
                                    MappingField(stringResource(R.string.label_excel_remarks_col), mapping.remarksCol, Modifier.weight(1f)) {
                                        mapping = mapping.copy(remarksCol = it.uppercase())
                                    }
                                    TextButton(
                                        onClick = {
                                            val bytes = loadedBytes ?: return@TextButton
                                            val sheet = selectedSheet ?: return@TextButton
                                            scope.launch {
                                                store.saveMapping(loadedFileName, sheet.name, mapping)
                                                store.saveTokenMappings(loadedFileName, sheet.name, tokenMappingMap())
                                                analyzeWorkbook(loadedFileName, bytes, sheet, mapping)
                                            }
                                        },
                                        modifier = Modifier.align(Alignment.CenterVertically).testTag("excel_reanalyze_button")
                                    ) {
                                        Text("Apply")
                                    }
                                }
                            }
                        }
                    }

                    // Extra token cells (per template + sheet)
                    if (tokenContext != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, extra.gridBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Extra token cells (jaise D7 → {token})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { tokenMappingRows = tokenMappingRows + ("" to "") },
                                            modifier = Modifier.testTag("excel_add_token_cell_btn")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(2.dp))
                                            Text("Cell jodo", fontSize = 11.sp)
                                        }
                                    }
                                    if (tokenMappingRows.isEmpty()) {
                                        Text(
                                            text = "Koi extra token cell map nahi hai. Zaroorat ho to upar se jodein.",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        tokenMappingRows.forEachIndexed { idx, (cellAddr, expr) ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedTextField(
                                                    value = cellAddr,
                                                    onValueChange = { v ->
                                                        tokenMappingRows = tokenMappingRows.toMutableList().also {
                                                            it[idx] = v.uppercase().filter { ch -> ch.isLetterOrDigit() } to expr
                                                        }
                                                    },
                                                    label = { Text("Cell", fontSize = 9.5.sp) },
                                                    placeholder = { Text("D7", fontSize = 10.sp) },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFont),
                                                    modifier = Modifier.width(68.dp).testTag("excel_token_cell_$idx")
                                                )
                                                val safeExprSel = tokenRowSelections[idx]?.let {
                                                    TextRange(it.start.coerceIn(0, expr.length), it.end.coerceIn(0, expr.length))
                                                } ?: TextRange(expr.length)
                                                OutlinedTextField(
                                                    value = TextFieldValue(expr, safeExprSel),
                                                    onValueChange = { fv ->
                                                        tokenRowSelections[idx] = fv.selection
                                                        if (fv.text != expr) {
                                                            tokenMappingRows = tokenMappingRows.toMutableList().also {
                                                                it[idx] = cellAddr to fv.text
                                                            }
                                                        }
                                                    },
                                                    label = { Text("Token", fontSize = 9.5.sp) },
                                                    placeholder = { Text("{tok}", fontSize = 10.sp) },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFont),
                                                    modifier = Modifier.weight(1f).testTag("excel_token_expr_$idx")
                                                )
                                                IconButton(
                                                    onClick = {
                                                        tokenMappingRows = tokenMappingRows.toMutableList().also { it.removeAt(idx) }
                                                        tokenRowSelections.clear()
                                                    },
                                                    modifier = Modifier.testTag("excel_remove_token_cell_$idx")
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Remove",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            InsertTokenButton(
                                                tokens = state.config.customTokens,
                                                tokenContext = tokenContext,
                                                onInsert = { inserted ->
                                                    val (updated, newSel) = insertStringAtSelection(expr, tokenRowSelections[idx], inserted)
                                                    tokenRowSelections[idx] = newSel
                                                    tokenMappingRows = tokenMappingRows.toMutableList().also {
                                                        it[idx] = cellAddr to updated
                                                    }
                                                },
                                                label = "Insert token"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Warnings
                    val curAnalysis = analysis
                    if (curAnalysis != null && curAnalysis.warnings.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = extra.errorRowBg,
                                border = BorderStroke(1.dp, extra.errorAccent.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    curAnalysis.warnings.forEach { warn ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.WarningAmber,
                                                contentDescription = null,
                                                tint = extra.errorAccent,
                                                modifier = Modifier.size(15.dp).padding(top = 2.dp)
                                            )
                                            Text(
                                                text = warn,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Output file name + Save / Share
                    item {
                        OutlinedTextField(
                            value = outputFileName,
                            onValueChange = { outputFileName = it },
                            label = { Text(stringResource(R.string.label_excel_output_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("excel_output_name_input")
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val canExport = !busy && curAnalysis != null
                            Button(
                                onClick = {
                                    guardExport {
                                        val name = outputFileName.trim().ifEmpty { XlsxEngine.outputExcelFileName(loadedFileName, state.date) }
                                            .let { if (it.endsWith(".xlsx", ignoreCase = true)) it else "$it.xlsx" }
                                        saveLauncher.launch(name)
                                    }
                                },
                                enabled = canExport,
                                modifier = Modifier.weight(1f).testTag("excel_save_button")
                            ) {
                                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.btn_save_xlsx))
                            }
                            OutlinedButton(
                                onClick = { guardExport { shareFilledWorkbook() } },
                                enabled = canExport,
                                modifier = Modifier.weight(1f).testTag("excel_share_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.btn_share))
                            }
                        }
                    }

                    // Matched preview rows (4-column table: CB | Row | Template Name | App Name)
                    if (curAnalysis != null) {
                        item {
                            HorizontalDivider(color = extra.gridBorder)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.label_excel_preview, curAnalysis.matchedRows.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = onOpenRemarksFix,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("excel_edit_remarks_button")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Remarks wording edit karein", fontSize = 10.5.sp)
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, extra.gridBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("CB", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f))
                                    Text("Row", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f))
                                    Text("Template Name", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.45f))
                                    Text("App Name", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.45f))
                                }
                            }
                        }
                        items(curAnalysis.matchedRows, key = { "${it.cbNo}-${it.sheetRowNum}" }) { row ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, extra.gridBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = row.cbNo,
                                            fontFamily = JetBrainsMonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            modifier = Modifier.weight(0.55f)
                                        )
                                        Text(
                                            text = "${row.sheetRowNum}",
                                            fontFamily = JetBrainsMonoFont,
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            modifier = Modifier.weight(0.55f)
                                        )
                                        Text(
                                            text = row.templateFeederText.ifBlank { "—" },
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1.45f)
                                        )
                                        Text(
                                            text = row.appFeederName.ifBlank { "—" },
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1.45f)
                                        )
                                    }
                                    val detailParts = buildList {
                                        if (row.actualSupply.isNotBlank()) add("Actual: ${row.actualSupply}")
                                        if (row.reason.isNotBlank()) add("Reason: ${row.reason}")
                                        if (row.remarks.isNotBlank()) add("Remarks: ${row.remarks}")
                                    }
                                    if (detailParts.isNotEmpty()) {
                                        UniversalScrollBox(
                                            maxHeight = 64.dp,
                                            enableVertical = true,
                                            enableHorizontal = true,
                                            selectable = true,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = detailParts.joinToString(" · "),
                                                fontSize = 10.sp,
                                                softWrap = false,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.testTag("excel_dialog_close_button")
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
private fun MappingField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 9.5.sp, maxLines = 1) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFont),
        modifier = modifier
    )
}
