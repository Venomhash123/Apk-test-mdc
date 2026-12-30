package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.core.engine.ComboSeverity
import com.example.core.engine.TokenComboIssue
import com.example.core.engine.TokenCombinationValidator
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.model.CustomTokenConfig
import com.example.core.model.FeederRow
import com.example.core.model.TokenCombine
import com.example.core.model.TokenFallback
import com.example.core.model.TokenFormat
import com.example.core.model.TokenIssue
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.core.model.TokenSourceRef
import com.example.core.model.TokenSpec
import com.example.core.model.TokenStatus
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Immutable
data class TokenDataAddress(
    val source: String,
    val column: String,
    val rowIdentity: String = "",
    val fallbackCb: String = "",
    val displayLabel: String,
    val liveValue: String = "",
    val isTimeValue: Boolean = false,
    val isColumnHeader: Boolean = false,
    val eventTypesHint: List<String> = emptyList(),
    val isMultiRow: Boolean = false
)

@Stable
class TokenPickController {
    var isPicking by mutableStateOf(false)
        private set
    var reselectTokenId by mutableStateOf<String?>(null)
        private set
    private var callback: ((TokenDataAddress) -> Unit)? = null

    fun startPick(reselectId: String? = null, onPicked: (TokenDataAddress) -> Unit) {
        reselectTokenId = reselectId
        callback = onPicked
        isPicking = true
    }

    fun cancel() {
        isPicking = false
        reselectTokenId = null
        callback = null
    }

    fun pick(address: TokenDataAddress) {
        val cb = callback
        isPicking = false
        reselectTokenId = null
        callback = null
        cb?.invoke(address)
    }
}

val LocalTokenPickController = compositionLocalOf<TokenPickController?> { null }

/**
 * Shared pickable wrapper used everywhere in the app (and future screens in Phases 8–10).
 * When pick mode is OFF, renders content with zero visual overhead.
 * When pick mode is ON, shows a thin dashed border and intercepts taps before inner buttons/inputs.
 */
@Composable
fun PickableValue(
    address: TokenDataAddress,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val controller = LocalTokenPickController.current
    val active = controller?.isPicking == true
    val accent = MaterialTheme.colorScheme.primary
    if (!active) {
        Box(modifier = modifier) { content() }
    } else {
        Box(
            modifier = modifier
                .drawWithContent {
                    drawContent()
                    drawRoundRect(
                        color = accent,
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        style = Stroke(
                            width = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                        )
                    )
                }
        ) {
            content()
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable { controller?.pick(address) }
                    .testTag("pick_${address.source.lowercase()}_${address.column.lowercase()}")
            )
        }
    }
}

@Composable
fun TokenPickBar(
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primary,
        contentColor = Color.White,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.TouchApp,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Jis value ko lena hai us par tap karein",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.White.copy(alpha = 0.2f),
                modifier = Modifier
                    .clickable(onClick = onCancel)
                    .testTag("token_pick_cancel")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel", modifier = Modifier.size(13.dp))
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Inserts [snippet] at the active cursor position (or replaces the active selection).
 */
fun insertTextAtCursor(field: TextFieldValue, snippet: String): TextFieldValue {
    val text = field.text
    val start = field.selection.min.coerceIn(0, text.length)
    val end = field.selection.max.coerceIn(0, text.length)
    val updated = text.substring(0, start) + snippet + text.substring(end)
    val newCursor = (start + snippet.length).coerceIn(0, updated.length)
    return TextFieldValue(
        text = updated,
        selection = TextRange(newCursor)
    )
}

/**
 * Keeps a local [TextFieldValue] cursor/selection intact when text matches, and safely clamps or
 * repositions the cursor to the end when [externalText] changes externally.
 */
fun syncTextFieldValue(current: TextFieldValue, externalText: String): TextFieldValue {
    if (current.text == externalText) {
        val clampedStart = current.selection.start.coerceIn(0, externalText.length)
        val clampedEnd = current.selection.end.coerceIn(0, externalText.length)
        return if (clampedStart == current.selection.start && clampedEnd == current.selection.end) {
            current
        } else {
            current.copy(selection = TextRange(clampedStart, clampedEnd))
        }
    }
    return TextFieldValue(
        text = externalText,
        selection = TextRange(externalText.length)
    )
}

/**
 * Inserts [snippet] inside [text] at [selection] (replacing any selected range) and returns the
 * updated text together with the new cursor [TextRange].
 */
fun insertStringAtSelection(text: String, selection: TextRange?, snippet: String): Pair<String, TextRange> {
    val start = (selection?.min ?: text.length).coerceIn(0, text.length)
    val end = (selection?.max ?: text.length).coerceIn(0, text.length)
    val updated = text.substring(0, start) + snippet + text.substring(end)
    val newCursor = (start + snippet.length).coerceIn(0, updated.length)
    return updated to TextRange(newCursor)
}

@Composable
fun InsertTokenButton(
    tokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext,
    onInsert: (String) -> Unit,
    disallowReasonRemarks: Boolean = false,
    label: String = "Insert token",
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    val filtered = remember(tokens, disallowReasonRemarks) {
        if (disallowReasonRemarks) tokens.filterNot { TokenEngine.isReasonOrRemarksToken(it) }
        else tokens
    }
    OutlinedButton(
        onClick = { showPicker = true },
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = modifier
            .heightIn(min = 32.dp)
            .testTag("insert_token_btn")
    ) {
        Icon(Icons.Rounded.DataObject, contentDescription = null, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 11.sp)
    }

    if (showPicker) {
        TokenInsertPickerDialog(
            tokens = filtered,
            tokenContext = tokenContext,
            disallowReasonRemarks = disallowReasonRemarks,
            onSelect = { tok ->
                showPicker = false
                val fnParams = tok.scriptSpec?.params.orEmpty()
                if (fnParams.isNotEmpty()) {
                    onInsert("{${tok.key}(${fnParams.joinToString(", ")})}")
                } else {
                    onInsert("{${tok.key}}")
                }
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
fun TokenInsertPickerDialog(
    tokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext,
    disallowReasonRemarks: Boolean = false,
    onSelect: (CustomTokenConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val extra = LocalToolkitColors.current
    val hasScriptTokens = remember(tokens) { tokens.any { it.scriptSpec != null } }
    var results by remember {
        mutableStateOf<Map<String, com.example.core.model.TokenEvalResult>>(emptyMap())
    }
    var showLoading by remember { mutableStateOf(false) }

    LaunchedEffect(tokens, tokenContext, hasScriptTokens) {
        if (!hasScriptTokens) {
            showLoading = false
            results = try {
                TokenEngine.evaluateAllTokens(tokens, tokenContext)
            } catch (_: Exception) {
                emptyMap()
            }
            return@LaunchedEffect
        }
        var active = true
        val spinnerJob = launch {
            delay(160L)
            if (active) showLoading = true
        }
        try {
            val evaluated = withContext(Dispatchers.Default) {
                TokenEngine.evaluateAllTokens(tokens, tokenContext)
            }
            results = evaluated
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            results = emptyMap()
        } finally {
            active = false
            spinnerJob.cancel()
            showLoading = false
        }
    }

    if (showLoading) {
        ScriptLoadingDialog(
            title = "Tokens load ho rahe hain...",
            subtitle = "Python script tokens calculate kiye ja rahe hain."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.DataObject, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Token chuno", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (disallowReasonRemarks) {
                    Text(
                        text = "Remarks me Reason/Remarks token allowed nahi hain (loop bachane ke liye).",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (tokens.isEmpty()) {
                    Text(
                        text = "Abhi koi custom token nahi hai. Customize > Tokens se banayein.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(tokens, key = { it.id }) { tok ->
                            val eval = results[tok.key.lowercase()]
                            val isBad = eval?.status == TokenStatus.BROKEN || eval?.status == TokenStatus.CYCLE
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isBad) extra.errorRowBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, if (isBad) MaterialTheme.colorScheme.error else extra.gridBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(tok) }
                                    .testTag("pick_insert_${tok.key}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val fnParams = tok.scriptSpec?.params.orEmpty()
                                    val displayKey = if (fnParams.isNotEmpty()) {
                                        "{${tok.key}(${fnParams.joinToString(", ")})}"
                                    } else {
                                        "{${tok.key}}"
                                    }
                                    Text(
                                        text = displayKey,
                                        fontFamily = JetBrainsMonoFont,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isBad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                    val liveVal = eval?.displayValue.orEmpty()
                                    if (liveVal.isNotBlank()) {
                                        UniversalMonospaceBox(
                                            text = liveVal,
                                            minHeight = 24.dp,
                                            maxHeight = 76.dp,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            textColor = if (isBad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                            borderColor = extra.gridBorder.copy(alpha = 0.5f),
                                            cornerRadius = 6.dp,
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                            selectable = false
                                        )
                                    }
                                    val srcText = eval?.sourceLabel ?: tok.description
                                    if (srcText.isNotBlank()) {
                                        Text(
                                            text = srcText,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Band karo") }
        }
    )
}

@Composable
fun PreExportWarningDialog(
    issues: List<TokenIssue>,
    onFix: () -> Unit,
    onContinueAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text("Export se pehle dhyan dein", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            UniversalScrollBox(
                maxHeight = 360.dp,
                enableVertical = true,
                enableHorizontal = true,
                selectable = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    issues.forEach { issue ->
                        Text(
                            text = "• ${issue.message}",
                            fontSize = 12.sp,
                            softWrap = false,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onFix,
                modifier = Modifier.testTag("export_warn_fix_btn")
            ) {
                Text("Theek karo")
            }
        },
        confirmButton = {
            Button(
                onClick = onContinueAnyway,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("export_warn_continue_btn")
            ) {
                Text("Phir bhi banao")
            }
        }
    )
}

private val LIST_EVENT_TYPES = listOf("TR", "BD", "TRBD", "SD", "RO", "OP", "FR")

private fun columnsForSource(source: String): List<Pair<String, String>> = when (source.uppercase()) {
    TokenSources.REGISTER -> listOf(
        "usefulSupply" to "Upyogi supply",
        "totalWithRo" to "Total (RO sahit)",
        "totalWithoutRo" to "Total (RO chhodkar)",
        "tripSe" to "Trip Se",
        "tripTak" to "Trip Tak",
        "tripDur" to "Trip Avadhi",
        "tripFlag" to "Trip फ्लैग",
        "bdSe" to "BD Se",
        "bdTak" to "BD Tak",
        "bdDur" to "BD Avadhi",
        "bdReason" to "BD कारण",
        "sdSe" to "SD Se",
        "sdTak" to "SD Tak",
        "sdDur" to "SD Avadhi",
        "sdReason" to "SD Reason",
        "roSe" to "RO Se",
        "roTak" to "RO Tak",
        "roDur" to "RO Avadhi",
        "roType" to "RO Type",
        "roReason" to "RO कारण",
        "heading" to "Heading",
        "note" to "Note"
    )
    TokenSources.REPORT33 -> listOf(
        "actualSupply" to "Actual supply",
        "scheduledSupply" to "Scheduled supply",
        "compensated" to "Compensated",
        "reason" to "Reason",
        "remarks" to "Remarks",
        "feederDisplay" to "Feeder name",
        "substation" to "Substation"
    )
    TokenSources.EVENTS -> listOf(
        "count" to "Count",
        "duration" to "Duration",
        "timings" to "Timings",
        "se" to "Se",
        "tak" to "Tak",
        "flag" to "Flag",
        "type" to "Type",
        "side" to "कारण (Reason / Col F)",
        "evReason" to "Event Remark (Col G)",
        "evRemark" to "Auto Event Remark"
    )
    TokenSources.FEEDERS -> listOf(
        "name" to "Name",
        "cbNo" to "CB no.",
        "kv" to "kV",
        "hideIn33kV" to "33 kV me dikhaye",
        "isJackBus" to "Jack Bus",
        "fdRemark" to "Feeder Remark (132/33/All)"
    )
    TokenSources.META -> listOf(
        "date" to "Date",
        "mode" to "Mode",
        "validCount" to "Valid count",
        "errorCount" to "Error count",
        "historyCount" to "History count",
        "allRemarks" to "All Feeders Remarks",
        "kv132Remarks" to "132 kV Remarks",
        "kv33Remarks" to "33 kV Remarks",
        "otherKvRemarks" to "Other kV Remarks"
    )
    else -> emptyList()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TokenCreateDialog(
    feeders: List<FeederRow>,
    existingTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext,
    initialToken: CustomTokenConfig? = null,
    pickedAddress: TokenDataAddress? = null,
    onSave: (CustomTokenConfig) -> String?,
    onDismiss: () -> Unit
) {
    val extra = LocalToolkitColors.current
    val isEditing = initialToken != null

    val initialSource = pickedAddress?.source
        ?: initialToken?.spec?.source
        ?: if (initialToken != null && initialToken.spec == null) TokenSources.STATIC
        else TokenSources.REGISTER

    val initialCol = pickedAddress?.column
        ?: initialToken?.spec?.column
        ?: columnsForSource(initialSource).firstOrNull()?.first.orEmpty()

    val defaultFeeder = remember(feeders, pickedAddress, initialToken) {
        val id = pickedAddress?.rowIdentity?.takeIf { it.isNotBlank() }
            ?: initialToken?.spec?.rowIdentity?.takeIf { it.isNotBlank() }
        val cb = pickedAddress?.fallbackCb?.takeIf { it.isNotBlank() }
            ?: initialToken?.spec?.fallbackCb?.takeIf { it.isNotBlank() }
        feeders.firstOrNull { id != null && it.id == id }
            ?: feeders.firstOrNull { cb != null && it.cbNo.trim() == cb.trim() }
            ?: feeders.firstOrNull()
    }

    val isCustomTabPicked = initialSource.startsWith(com.example.core.engine.CustomTabEngine.SOURCE_PREFIX, ignoreCase = true)
    var source by remember {
        mutableStateOf(if (isCustomTabPicked) initialSource else initialSource.uppercase())
    }
    var column by remember { mutableStateOf(initialCol) }
    var selectedFeederId by remember {
        mutableStateOf(
            if (isCustomTabPicked) pickedAddress?.rowIdentity ?: initialToken?.spec?.rowIdentity.orEmpty()
            else defaultFeeder?.id.orEmpty()
        )
    }
    var selectedFeederCb by remember {
        mutableStateOf(if (isCustomTabPicked) "" else defaultFeeder?.cbNo.orEmpty())
    }
    var scope by remember {
        mutableStateOf(
            when {
                pickedAddress?.isColumnHeader == true -> TokenScope.ALL
                pickedAddress != null -> TokenScope.SINGLE
                else -> initialToken?.spec?.scope ?: TokenScope.SINGLE
            }
        )
    }
    var selectedTypes by remember {
        mutableStateOf(
            pickedAddress?.eventTypesHint?.takeIf { it.isNotEmpty() }?.toSet()
                ?: initialToken?.spec?.types?.toSet()
                ?: emptySet()
        )
    }
    var pick by remember {
        mutableStateOf(initialToken?.spec?.pick ?: TokenPick.FIRST)
    }
    var format by remember {
        mutableStateOf(
            initialToken?.spec?.format ?: if (source == TokenSources.REPORT33 && column.equals("actualSupply", true)) {
                TokenFormat.DOT
            } else if (TokenEngine.isTimeColumn(source, column)) {
                TokenFormat.HHMM
            } else {
                TokenFormat.RAW
            }
        )
    }
    var combine by remember { mutableStateOf(initialToken?.spec?.combine ?: TokenCombine.PER_LINE) }
    var fallback by remember { mutableStateOf(initialToken?.spec?.fallback ?: TokenFallback.DASH) }
    var fallbackText by remember { mutableStateOf(initialToken?.spec?.fallbackText.orEmpty()) }
    var extraSources by remember { mutableStateOf(initialToken?.spec?.extraSources.orEmpty()) }
    var combineSources by remember { mutableStateOf(initialToken?.spec?.combineSources ?: "fallback") }
    var sourcesSeparator by remember { mutableStateOf(initialToken?.spec?.sourcesSeparator ?: ", ") }
    var lineTemplate by remember { mutableStateOf(initialToken?.spec?.lineTemplate.orEmpty()) }
    var selectedCbFilter by remember { mutableStateOf(initialToken?.spec?.selectedCbFilter?.toSet().orEmpty()) }
    var staticValue by remember { mutableStateOf(initialToken?.value.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val suggestedKey = remember(pickedAddress, initialToken, source, column, selectedFeederId) {
        if (initialToken != null) initialToken.key
        else {
            val fName = feeders.firstOrNull { it.id == selectedFeederId }?.name.orEmpty()
            val base = when {
                source == TokenSources.STATIC -> "custom_text"
                source == TokenSources.META -> "my_${column.lowercase()}"
                scope == TokenScope.ALL -> "all_${column.lowercase()}"
                fName.isNotBlank() -> "${column}_${fName}"
                else -> "${source}_${column}"
            }
            val taken = existingTokens.map { it.key } + TokenEngine.RESERVED_BUILT_IN_KEYS.keys
            TokenEngine.makeUniqueKey(base, taken)
        }
    }
    var keyText by remember { mutableStateOf(suggestedKey) }

    val activeFeeder = feeders.firstOrNull { it.id == selectedFeederId }
    val samplePreviewFeeder = if (scope == TokenScope.ROW && !isCustomTabPicked) {
        activeFeeder ?: feeders.firstOrNull { it.cbNo.isNotBlank() } ?: feeders.firstOrNull()
    } else null
    val previewSpec = if (source == TokenSources.STATIC) null else TokenSpec(
        source = source,
        column = column,
        rowIdentity = if (scope == TokenScope.SINGLE && source != TokenSources.META) selectedFeederId else "",
        fallbackCb = if (scope == TokenScope.SINGLE && source != TokenSources.META) (activeFeeder?.cbNo ?: selectedFeederCb) else "",
        scope = if (source == TokenSources.META) TokenScope.SINGLE else scope,
        types = if (source == TokenSources.EVENTS) selectedTypes.toList() else emptyList(),
        pick = pick,
        format = format,
        combine = combine,
        fallback = fallback,
        fallbackText = fallbackText,
        extraSources = extraSources,
        combineSources = combineSources,
        sourcesSeparator = sourcesSeparator,
        lineTemplate = if (scope == TokenScope.ALL && combine == TokenCombine.PER_LINE) lineTemplate else "",
        selectedCbFilter = if (scope == TokenScope.ALL) selectedCbFilter.toList() else emptyList()
    )
    val candidate = CustomTokenConfig(
        id = initialToken?.id ?: "tok-${System.currentTimeMillis()}-${keyText.hashCode()}",
        key = keyText.trim(),
        value = if (source == TokenSources.STATIC) staticValue else "",
        description = TokenEngine.buildPlainSourceLabel(previewSpec, feeders, tokenContext.customTabs),
        spec = previewSpec
    )
    val previewResult = remember(candidate, tokenContext, existingTokens, samplePreviewFeeder) {
        TokenEngine.evaluateToken(
            token = candidate,
            context = tokenContext,
            allTokens = existingTokens,
            rowFeederId = samplePreviewFeeder?.id,
            rowCbNo = samplePreviewFeeder?.cbNo
        )
    }
    val showTimeFormat = source != TokenSources.STATIC && (
        TokenEngine.isTimeColumn(source, column) ||
            (source == TokenSources.EVENTS && (column.equals("duration", true) || pick == TokenPick.DURATION))
        )

    val comboIssues = remember(candidate, existingTokens, tokenContext) {
        TokenCombinationValidator.validate(
            candidate = candidate,
            existingTokens = existingTokens,
            context = tokenContext,
            allowEmptyKeyHint = false
        )
    }
    val hasBlockingComboError = comboIssues.any { it.severity == ComboSeverity.ERROR }
    val hasPreviewIssue = previewResult.status == TokenStatus.BROKEN ||
        previewResult.status == TokenStatus.CYCLE ||
        hasBlockingComboError

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (pickedAddress != null) Icons.Rounded.TouchApp else Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = when {
                        isEditing -> "Token edit karein"
                        pickedAddress != null -> "Chuni hui value ka token"
                        else -> "List se naya token"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            val createVScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawScrollIndicators(vScroll = createVScroll)
                    .verticalScroll(createVScroll)
                    .padding(bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live preview banner
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasPreviewIssue) {
                        extra.errorRowBg
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(1.dp, if (hasPreviewIssue) MaterialTheme.colorScheme.error else extra.gridBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = pickedAddress?.displayLabel ?: previewResult.sourceLabel,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val sampleLabel = samplePreviewFeeder?.let { f ->
                            "Sample preview (${f.name.ifBlank { "CB-${f.cbNo}" }}):"
                        }
                        Text(
                            text = sampleLabel ?: "Aaj ki value:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        UniversalMonospaceBox(
                            text = previewResult.displayValue.ifEmpty { "(khali)" },
                            minHeight = 28.dp,
                            maxHeight = 120.dp,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            textColor = if (!hasPreviewIssue && previewResult.status == TokenStatus.OK) {
                                extra.validBadgeText
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            borderColor = extra.gridBorder.copy(alpha = 0.6f),
                            cornerRadius = 6.dp
                        )
                        if (scope == TokenScope.ROW && !isCustomTabPicked) {
                            Text(
                                text = "Yeh dynamic token hai: Text Tpl Item Line, Remarks ya Table row me har feeder ki apni value dega. (Header/Footer ya single Excel cell ke liye 'Sirf yahi feeder' ya 'Sabhi' chunein.)",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (previewResult.reason.isNotBlank() && comboIssues.none { it.reason == previewResult.reason }) {
                            Text(
                                text = previewResult.reason,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                if (comboIssues.isNotEmpty()) {
                    TokenComboIssuesCard(issues = comboIssues)
                }

                // Token Name
                OutlinedTextField(
                    value = keyText,
                    onValueChange = {
                        keyText = it
                        errorMsg = null
                    },
                    label = { Text("Token naam (sirf letters, digits, _)") },
                    prefix = { Text("{", fontFamily = JetBrainsMonoFont) },
                    suffix = { Text("}", fontFamily = JetBrainsMonoFont) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("token_name_input")
                )

                // Source picker when creating from list (or changing source)
                if (pickedAddress == null) {
                    SectionLabel("Kya chahiye (Source)")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TokenSources.REGISTER to "Register",
                            TokenSources.REPORT33 to "33 kV Report",
                            TokenSources.EVENTS to "Events",
                            TokenSources.FEEDERS to "Feeders",
                            TokenSources.META to "Summary",
                            TokenSources.STATIC to "Apna text"
                        ).forEach { (code, label) ->
                            FilterChip(
                                selected = source == code,
                                onClick = {
                                    source = code
                                    val firstCol = columnsForSource(code).firstOrNull()?.first.orEmpty()
                                    column = firstCol
                                    if (code == TokenSources.META) scope = TokenScope.SINGLE
                                    if (code == TokenSources.EVENTS) {
                                        pick = when (firstCol.lowercase()) {
                                            "count" -> TokenPick.COUNT
                                            "duration" -> TokenPick.DURATION
                                            "timings" -> TokenPick.TIMINGS
                                            else -> TokenPick.FIRST
                                        }
                                    }
                                    errorMsg = null
                                },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }

                    if (source == TokenSources.STATIC) {
                        OutlinedTextField(
                            value = staticValue,
                            onValueChange = {
                                staticValue = it
                                errorMsg = null
                            },
                            label = { Text("Static text (aap doosre {token} bhi daal sakte ho)") },
                            minLines = 2,
                            maxLines = 8,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("token_static_input")
                        )
                    } else {
                        SectionLabel("Kaunsi value (Column)")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            columnsForSource(source).forEach { (colKey, colLabel) ->
                                FilterChip(
                                    selected = column.equals(colKey, true),
                                    onClick = {
                                        column = colKey
                                        if (source == TokenSources.EVENTS) {
                                            when (colKey.lowercase()) {
                                                "count" -> pick = TokenPick.COUNT
                                                "duration" -> pick = TokenPick.DURATION
                                                "timings" -> pick = TokenPick.TIMINGS
                                                else -> if (pick == TokenPick.COUNT || pick == TokenPick.DURATION || pick == TokenPick.TIMINGS) {
                                                    pick = TokenPick.FIRST
                                                }
                                            }
                                        }
                                        format = when {
                                            source == TokenSources.REPORT33 && colKey.equals("actualSupply", true) -> TokenFormat.DOT
                                            TokenEngine.isTimeColumn(source, colKey) -> TokenFormat.HHMM
                                            else -> TokenFormat.RAW
                                        }
                                        errorMsg = null
                                    },
                                    label = { Text(colLabel, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }

                // Scope selection (for per-feeder sources)
                if (source != TokenSources.STATIC && source != TokenSources.META) {
                    SectionLabel("Kiske liye")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = scope == TokenScope.SINGLE,
                            onClick = { scope = TokenScope.SINGLE },
                            label = { Text(if (isCustomTabPicked) "Sirf yahi cell" else "Sirf yahi feeder", fontSize = 11.sp) }
                        )
                        if (!isCustomTabPicked) {
                            FilterChip(
                                selected = scope == TokenScope.ROW,
                                onClick = { scope = TokenScope.ROW },
                                label = { Text("Har line ka apna feeder", fontSize = 11.sp) }
                            )
                        }
                        FilterChip(
                            selected = scope == TokenScope.ALL,
                            onClick = { scope = TokenScope.ALL },
                            label = { Text(if (isCustomTabPicked) "Sabhi rows" else "Sabhi", fontSize = 11.sp) }
                        )
                    }

                    // Feeder picker when SINGLE (actual target) or ROW (sample test feeder for preview)
                    if ((scope == TokenScope.SINGLE || scope == TokenScope.ROW) && pickedAddress == null && !isCustomTabPicked && feeders.isNotEmpty()) {
                        SectionLabel(
                            if (scope == TokenScope.ROW) "Preview test feeder (report me har line ka apna aayega)"
                            else "Kis feeder ka"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            feeders.forEach { fd ->
                                val lbl = "${fd.name.ifBlank { "CB-${fd.cbNo}" }} (${fd.cbNo})"
                                FilterChip(
                                    selected = selectedFeederId == fd.id,
                                    onClick = {
                                        selectedFeederId = fd.id
                                        selectedFeederCb = fd.cbNo
                                    },
                                    label = { Text(lbl, fontSize = 11.sp, maxLines = 1) }
                                )
                            }
                        }
                    }

                    if (scope == TokenScope.ALL) {
                        SectionLabel("Sabhi ko kaise dikhaye")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = combine == TokenCombine.PER_LINE,
                                onClick = { combine = TokenCombine.PER_LINE },
                                label = { Text("Alag line (Name: value)", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = combine == TokenCombine.TOTAL,
                                onClick = { combine = TokenCombine.TOTAL },
                                label = { Text("Total", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = combine == TokenCombine.COUNT,
                                onClick = { combine = TokenCombine.COUNT },
                                label = { Text("Count", fontSize = 11.sp) }
                            )
                        }
                        if (!isCustomTabPicked && feeders.isNotEmpty()) {
                            SectionLabel("Sirf chune hue feeders (khali = sabhi)")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedCbFilter.isEmpty(),
                                    onClick = { selectedCbFilter = emptySet() },
                                    label = { Text("Sabhi", fontSize = 10.5.sp) }
                                )
                                feeders.filter { it.cbNo.isNotBlank() }.forEach { fd ->
                                    val cb = fd.cbNo.trim()
                                    val isOn = selectedCbFilter.any { it.equals(cb, true) || it.equals(fd.id, true) }
                                    val lbl = "${fd.name.ifBlank { "CB-$cb" }} ($cb)"
                                    FilterChip(
                                        selected = isOn,
                                        onClick = {
                                            selectedCbFilter = if (isOn) {
                                                selectedCbFilter.filterNot { it.equals(cb, true) || it.equals(fd.id, true) }.toSet()
                                            } else {
                                                selectedCbFilter + cb
                                            }
                                        },
                                        label = { Text(lbl, fontSize = 10.5.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }
                        if (combine == TokenCombine.PER_LINE) {
                            OutlinedTextField(
                                value = lineTemplate,
                                onValueChange = { lineTemplate = it },
                                label = { Text("Line format (optional, khali = Name: value)") },
                                placeholder = { Text("e.g. CB-{cbNo} {name} {value}") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("token_line_template_input")
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                listOf("{name}", "{cbNo}", "{kv}", "{value}", "{feederDisplay}").forEach { ph ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            lineTemplate = if (lineTemplate.isEmpty()) ph else "$lineTemplate $ph"
                                        },
                                        label = { Text(ph, fontFamily = JetBrainsMonoFont, fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Event type filter & pick options
                if (source == TokenSources.EVENTS) {
                    SectionLabel("Kaunse events (khali = sabhi)")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LIST_EVENT_TYPES.forEach { t ->
                            val isOn = t in selectedTypes
                            FilterChip(
                                selected = isOn,
                                onClick = {
                                    selectedTypes = if (isOn) selectedTypes - t else selectedTypes + t
                                },
                                label = { Text(t, fontSize = 11.sp) }
                            )
                        }
                    }
                    SectionLabel("Kaise nikale")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TokenPick.FIRST to "Pehli value",
                            TokenPick.LAST to "Aakhiri value",
                            TokenPick.ALL_COMMA to "Sabhi comma se",
                            TokenPick.COUNT to "Count",
                            TokenPick.DURATION to "Duration",
                            TokenPick.TIMINGS to "Timings"
                        ).forEach { (p, lbl) ->
                            FilterChip(
                                selected = pick == p,
                                onClick = { pick = p },
                                label = { Text(lbl, fontSize = 11.sp) }
                            )
                        }
                    }
                } else if (source == TokenSources.REGISTER && (pickedAddress?.isMultiRow == true || column.startsWith("trip") || column.startsWith("bd") || column.startsWith("sd") || column.startsWith("ro"))) {
                    SectionLabel("Kai row ho to")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = pick == TokenPick.FIRST,
                            onClick = { pick = TokenPick.FIRST },
                            label = { Text("Pehli value", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = pick == TokenPick.ALL_COMMA,
                            onClick = { pick = TokenPick.ALL_COMMA },
                            label = { Text("Sabhi comma se", fontSize = 11.sp) }
                        )
                    }
                }

                // Time display format
                if (showTimeFormat) {
                    SectionLabel("Time display")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = format == TokenFormat.HHMM,
                            onClick = { format = TokenFormat.HHMM },
                            label = { Text("0230", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = format == TokenFormat.DOT,
                            onClick = { format = TokenFormat.DOT },
                            label = { Text("2.30", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = format == TokenFormat.MINUTES,
                            onClick = { format = TokenFormat.MINUTES },
                            label = { Text("150 minutes", fontSize = 11.sp) }
                        )
                    }
                }

                // Fallback when value missing
                if (source != TokenSources.STATIC) {
                    SectionLabel("Extra Data Sources (multiple source jodein)")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = combineSources == "fallback",
                            onClick = { combineSources = "fallback" },
                            label = { Text("Fallback (pehla non-empty)", fontSize = 10.sp) }
                        )
                        FilterChip(
                            selected = combineSources == "join",
                            onClick = { combineSources = "join" },
                            label = { Text("Join (sab jodein)", fontSize = 10.sp) }
                        )
                    }
                    if (extraSources.isNotEmpty() && combineSources == "join") {
                        OutlinedTextField(
                            value = sourcesSeparator,
                            onValueChange = { sourcesSeparator = it },
                            label = { Text("Separator (e.g. ,  ya  | )") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val allExtraSourceOptions = remember(tokenContext.customTabs) {
                        listOf(
                            TokenSources.REGISTER to "Register",
                            TokenSources.REPORT33 to "33 kV",
                            TokenSources.EVENTS to "Events",
                            TokenSources.FEEDERS to "Feeders",
                            TokenSources.META to "Meta",
                            "TOKEN" to "Token"
                        ) + tokenContext.customTabs.map { t ->
                            "${com.example.core.engine.CustomTabEngine.SOURCE_PREFIX}${t.id}" to t.name.ifBlank { t.id }
                        }
                    }
                    extraSources.forEachIndexed { idx, ref ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, extra.gridBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Source #${idx + 2}",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    TextButton(
                                        onClick = { extraSources = extraSources.filterIndexed { i, _ -> i != idx } }
                                    ) {
                                        Text("Remove", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    allExtraSourceOptions.forEach { (code, lbl) ->
                                        FilterChip(
                                            selected = ref.source.equals(code, true),
                                            onClick = {
                                                val defaultCol = when {
                                                    code.equals("TOKEN", true) -> existingTokens.firstOrNull { it.id != initialToken?.id }?.key.orEmpty()
                                                    code.startsWith(com.example.core.engine.CustomTabEngine.SOURCE_PREFIX, true) -> {
                                                        val tid = code.substringAfter(com.example.core.engine.CustomTabEngine.SOURCE_PREFIX)
                                                        tokenContext.customTabs.firstOrNull { it.id.equals(tid, true) }?.columns?.firstOrNull()?.id.orEmpty()
                                                    }
                                                    else -> columnsForSource(code).firstOrNull()?.first.orEmpty()
                                                }
                                                val updated = ref.copy(
                                                    source = code,
                                                    column = defaultCol,
                                                    rowIdentity = if (code.equals(TokenSources.META, true)) "" else selectedFeederId,
                                                    fallbackCb = if (code.equals(TokenSources.META, true)) "" else (activeFeeder?.cbNo ?: selectedFeederCb),
                                                    scope = if (code.equals(TokenSources.META, true)) TokenScope.SINGLE else scope
                                                )
                                                extraSources = extraSources.toMutableList().also { it[idx] = updated }
                                            },
                                            label = { Text(lbl, fontSize = 10.sp) }
                                        )
                                    }
                                }
                                val colOptions: List<Pair<String, String>> = when {
                                    ref.source.equals("TOKEN", true) -> existingTokens.filter { it.id != initialToken?.id }.map { it.key to "{${it.key}}" }
                                    ref.source.startsWith(com.example.core.engine.CustomTabEngine.SOURCE_PREFIX, true) -> {
                                        val tid = ref.source.substringAfter(com.example.core.engine.CustomTabEngine.SOURCE_PREFIX)
                                        tokenContext.customTabs.firstOrNull { it.id.equals(tid, true) }?.columns?.map { it.id to it.label }.orEmpty()
                                    }
                                    else -> columnsForSource(ref.source)
                                }
                                if (colOptions.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        colOptions.forEach { (ck, cl) ->
                                            FilterChip(
                                                selected = ref.column.equals(ck, true),
                                                onClick = {
                                                    extraSources = extraSources.toMutableList().also { it[idx] = ref.copy(column = ck) }
                                                },
                                                label = { Text(cl, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            extraSources = extraSources + TokenSourceRef(
                                source = TokenSources.REPORT33,
                                column = "actualSupply",
                                rowIdentity = selectedFeederId,
                                fallbackCb = activeFeeder?.cbNo ?: selectedFeederCb,
                                scope = scope
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Data Source", fontSize = 11.sp)
                    }

                    SectionLabel("Value na mile to")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = fallback == TokenFallback.DASH,
                            onClick = { fallback = TokenFallback.DASH },
                            label = { Text("-", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = fallback == TokenFallback.BLANK,
                            onClick = { fallback = TokenFallback.BLANK },
                            label = { Text("Khali", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = fallback == TokenFallback.CUSTOM,
                            onClick = { fallback = TokenFallback.CUSTOM },
                            label = { Text("Apna text", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = fallback == TokenFallback.REMOVE_LINE,
                            onClick = { fallback = TokenFallback.REMOVE_LINE },
                            label = { Text("Poori line hata do", fontSize = 11.sp) }
                        )
                    }
                    if (fallback == TokenFallback.CUSTOM) {
                        OutlinedTextField(
                            value = fallbackText,
                            onValueChange = { fallbackText = it },
                            label = { Text("Fallback text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val blockErr = TokenCombinationValidator.firstBlockingErrorText(comboIssues)
                    if (blockErr != null) {
                        errorMsg = blockErr
                        return@Button
                    }
                    val err = onSave(candidate)
                    if (err != null) {
                        errorMsg = err
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("token_save_btn")
            ) {
                Text("Save Token")
            }
        }
    )
}

@Composable
fun TokenComboIssuesCard(
    issues: List<TokenComboIssue>,
    modifier: Modifier = Modifier
) {
    if (issues.isEmpty()) return
    val extra = LocalToolkitColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("token_combo_issues_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        issues.forEach { issue ->
            val isErr = issue.severity == ComboSeverity.ERROR
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isErr) extra.errorRowBg else extra.jackBusBadgeBg,
                border = BorderStroke(
                    1.dp,
                    if (isErr) MaterialTheme.colorScheme.error else extra.jackBusBadgeText.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isErr) Icons.Rounded.ErrorOutline else Icons.Rounded.Warning,
                            contentDescription = if (isErr) "Error" else "Warning",
                            tint = if (isErr) MaterialTheme.colorScheme.error else extra.jackBusBadgeText,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = issue.title,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isErr) MaterialTheme.colorScheme.error else extra.jackBusBadgeText
                        )
                    }
                    Text(
                        text = "Error kyo h: ${issue.reason}",
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Kaise theek karein: ${issue.solution}",
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
