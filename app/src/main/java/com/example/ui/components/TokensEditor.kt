package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.ComboSeverity
import com.example.core.engine.DefaultTokensCatalog
import com.example.core.engine.TokenCombinationValidator
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CustomTokenConfig
import com.example.core.model.FeederRow
import com.example.core.model.TokenStatus
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Rule

@Composable
fun TokensEditor(
    tokens: List<CustomTokenConfig>,
    feeders: List<FeederRow>,
    tokenContext: TokenEvalContext,
    onStartScreenPick: (reselectTokenId: String?) -> Unit,
    onSaveToken: (CustomTokenConfig) -> String?,
    onDeleteToken: (String) -> Unit,
    onFindTokenUsages: (String) -> List<String>
) {
    val extra = LocalToolkitColors.current
    val hasScriptTokens = remember(tokens) { tokens.any { it.scriptSpec != null } }
    var results by remember {
        mutableStateOf(
            if (!hasScriptTokens) TokenEngine.evaluateAllTokens(tokens, tokenContext)
            else emptyMap()
        )
    }
    var showTokenLoading by remember { mutableStateOf(false) }

    LaunchedEffect(tokens, tokenContext) {
        if (!hasScriptTokens) {
            results = TokenEngine.evaluateAllTokens(tokens, tokenContext)
            showTokenLoading = false
            return@LaunchedEffect
        }
        var active = true
        val spinnerJob = launch {
            delay(160L)
            if (active) showTokenLoading = true
        }
        try {
            val evaluated = withContext(Dispatchers.Default) {
                TokenEngine.evaluateAllTokens(tokens, tokenContext)
            }
            results = evaluated
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Leave previous safe results intact instead of crashing UI
        } finally {
            active = false
            spinnerJob.cancel()
            showTokenLoading = false
        }
    }

    if (showTokenLoading) {
        ScriptLoadingDialog(
            title = "Tokens load ho rahe hain...",
            subtitle = "Script tokens calculate kiye ja rahe hain."
        )
    }

    var showNewModeChooser by remember { mutableStateOf(false) }
    var editingToken by remember { mutableStateOf<CustomTokenConfig?>(null) }
    var editingManualToken by remember { mutableStateOf<CustomTokenConfig?>(null) }
    var editingCondToken by remember { mutableStateOf<CustomTokenConfig?>(null) }
    var editingScriptToken by remember { mutableStateOf<CustomTokenConfig?>(null) }
    var showListBuilder by remember { mutableStateOf(false) }
    var showManualBuilder by remember { mutableStateOf(false) }
    var showCondBuilder by remember { mutableStateOf(false) }
    var showScriptBuilder by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<CustomTokenConfig?>(null) }
    var subTab by remember { mutableStateOf("custom") } // custom | manual | defaults
    var defaultSearch by remember { mutableStateOf("") }

    val defaultCatalog = remember(tokenContext) { DefaultTokensCatalog.buildCatalog(tokenContext) }
    val filteredDefaults = remember(defaultCatalog, defaultSearch) {
        val q = defaultSearch.trim().lowercase()
        if (q.isEmpty()) defaultCatalog else defaultCatalog.filter {
            it.key.lowercase().contains(q) ||
                it.label.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                it.sourceDescription.lowercase().contains(q) ||
                it.whereUsed.lowercase().contains(q)
        }
    }
    val shownTokens = remember(tokens, subTab) {
        when (subTab) {
            "manual" -> tokens.filter { it.manualSpec != null }
            else -> tokens
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tokens (${tokens.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { showNewModeChooser = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .testTag("add_new_token_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Naya Token", fontSize = 11.5.sp)
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = subTab == "custom",
                onClick = { subTab = "custom" },
                label = { Text("All Custom (${tokens.size})", fontSize = 10.5.sp) },
                modifier = Modifier.testTag("tokens_subtab_custom")
            )
            FilterChip(
                selected = subTab == "manual",
                onClick = { subTab = "manual" },
                label = { Text("Manual (${tokens.count { it.manualSpec != null }})", fontSize = 10.5.sp) },
                modifier = Modifier.testTag("tokens_subtab_manual")
            )
            FilterChip(
                selected = subTab == "defaults",
                onClick = { subTab = "defaults" },
                label = { Text("Default Tokens (${defaultCatalog.size})", fontSize = 10.5.sp) },
                modifier = Modifier.testTag("tokens_subtab_defaults")
            )
        }

        if (subTab == "defaults") {
            OutlinedTextField(
                value = defaultSearch,
                onValueChange = { defaultSearch = it },
                label = { Text("Search default token / sheet / source") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tokens_defaults_search")
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredDefaults, key = { "${it.category}_${it.key}" }) { info ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, extra.gridBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${info.token} · ${info.label}",
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    Text(
                                        text = info.category,
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Source (kahan se milta hai): ${info.sourceDescription}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Where used (kahan sthapit hai): ${info.whereUsed}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Returns (data type & example): ${info.returnType}" +
                                    if (info.returnExample.isNotBlank()) " · e.g. ${info.returnExample}" else "",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            if (info.liveSample.isNotBlank()) {
                                Text(
                                    text = "Live value: ${info.liveSample}",
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 9.5.sp,
                                    color = extra.validBadgeText
                                )
                            }
                        }
                    }
                }
            }
        } else if (shownTokens.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Abhi koi custom token nahi hai.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "\"+ Naya Token\" daba kar kisi bhi value par tap karke ya list se apna token banayein (bina formula ke).",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val sampleRowFeeder = remember(feeders) {
                feeders.firstOrNull { it.cbNo.isNotBlank() } ?: feeders.firstOrNull()
            }
            val comboIssuesById = remember(shownTokens, tokens, tokenContext) {
                shownTokens.associate { tok ->
                    tok.id to TokenCombinationValidator.validate(tok, tokens, tokenContext, allowEmptyKeyHint = false)
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(shownTokens, key = { it.id }) { tok ->
                    val rawEval = results[tok.key.lowercase()]
                    val isRowDynamic = tok.spec?.scope == com.example.core.model.TokenScope.ROW &&
                        rawEval?.status == TokenStatus.MISSING &&
                        sampleRowFeeder != null
                    val eval = if (isRowDynamic) {
                        remember(tok, tokenContext, tokens, sampleRowFeeder) {
                            TokenEngine.evaluateToken(
                                token = tok,
                                context = tokenContext,
                                allTokens = tokens,
                                rowFeederId = sampleRowFeeder.id,
                                rowCbNo = sampleRowFeeder.cbNo
                            )
                        }
                    } else {
                        rawEval
                    }
                    val tokComboIssues = comboIssuesById[tok.id].orEmpty()
                    val firstComboErr = tokComboIssues.firstOrNull { it.severity == ComboSeverity.ERROR }
                    val firstComboWarn = tokComboIssues.firstOrNull { it.severity == ComboSeverity.WARNING }
                    val isBroken = eval?.status == TokenStatus.BROKEN || eval?.status == TokenStatus.CYCLE || firstComboErr != null
                    val isModeE = eval?.status == TokenStatus.MODE_E
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isBroken) extra.errorRowBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (isBroken) MaterialTheme.colorScheme.error else extra.gridBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_card_${tok.key}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val paramsSig = tok.scriptSpec?.params?.takeIf { it.isNotEmpty() }?.joinToString(", ")
                                Text(
                                    text = if (paramsSig != null) "{${tok.key}($paramsSig)}" else "{${tok.key}}",
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBroken) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                val statusLabel = when {
                                    isBroken -> "ERR"
                                    isModeE -> "WARN"
                                    isRowDynamic -> "ROW"
                                    else -> "OK"
                                }
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = when {
                                        isBroken -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                        isModeE -> extra.jackBusBadgeBg
                                        else -> extra.validBadgeBg
                                    }
                                ) {
                                    Text(
                                        text = statusLabel,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isBroken -> MaterialTheme.colorScheme.error
                                            isModeE -> extra.jackBusBadgeText
                                            else -> extra.validBadgeText
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            val baseDisplayVal = eval?.displayValue.orEmpty()
                            val displayVal = if (isRowDynamic && sampleRowFeeder != null && baseDisplayVal.isNotEmpty()) {
                                val fLabel = sampleRowFeeder.name.ifBlank { "CB-${sampleRowFeeder.cbNo}" }
                                "e.g. $fLabel: $baseDisplayVal"
                            } else {
                                baseDisplayVal
                            }
                            if (displayVal.isNotEmpty()) {
                                UniversalMonospaceBox(
                                    text = displayVal,
                                    minHeight = 24.dp,
                                    maxHeight = 84.dp,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    textColor = when {
                                        isBroken -> MaterialTheme.colorScheme.error
                                        isModeE -> extra.jackBusBadgeText
                                        else -> extra.validBadgeText
                                    },
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                    borderColor = extra.gridBorder.copy(alpha = 0.6f),
                                    cornerRadius = 6.dp,
                                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp)
                                )
                            }
                            val labelText = eval?.sourceLabel ?: tok.description
                            if (labelText.isNotBlank()) {
                                Text(
                                    text = labelText,
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (firstComboErr != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "${firstComboErr.title} — Error kyo h: ${firstComboErr.reason}",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Text(
                                        text = "Kaise theek karein: ${firstComboErr.solution}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else if (isRowDynamic) {
                                Text(
                                    text = "Har line me apne feeder ke hisab se auto-value dega (Text Tpl Item / Remarks / Table row).",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else if (eval != null && eval.reason.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = if (isBroken) MaterialTheme.colorScheme.error else extra.jackBusBadgeText,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = eval.reason,
                                            fontSize = 10.sp,
                                            color = if (isBroken) MaterialTheme.colorScheme.error else extra.jackBusBadgeText
                                        )
                                    }
                                    if (firstComboWarn != null) {
                                        Text(
                                            text = "Kaise theek karein: ${firstComboWarn.solution}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isBroken) {
                                    OutlinedButton(
                                        onClick = { onStartScreenPick(tok.id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .heightIn(min = 30.dp)
                                            .testTag("token_reselect_${tok.key}")
                                    ) {
                                        Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Dobara chuno", fontSize = 10.5.sp)
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = {
                                        when {
                                            tok.manualSpec != null -> editingManualToken = tok
                                            tok.conditionalSpec != null -> editingCondToken = tok
                                            tok.scriptSpec != null -> editingScriptToken = tok
                                            else -> editingToken = tok
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .heightIn(min = 30.dp)
                                        .testTag("token_edit_${tok.key}")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Edit", fontSize = 10.5.sp)
                                }
                                OutlinedButton(
                                    onClick = { deleteCandidate = tok },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .heightIn(min = 30.dp)
                                        .testTag("token_del_${tok.key}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewModeChooser) {
        AlertDialog(
            onDismissRequest = { showNewModeChooser = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Naya Token kaise banayein?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showNewModeChooser = false
                            onStartScreenPick(null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_mode_screen_pick")
                    ) {
                        Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Screen se chuno (Tap karke)")
                    }
                    OutlinedButton(
                        onClick = {
                            showNewModeChooser = false
                            showListBuilder = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_mode_list_build")
                    ) {
                        Icon(Icons.Rounded.FormatListBulleted, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("List se banao")
                    }
                    OutlinedButton(
                        onClick = {
                            showNewModeChooser = false
                            showManualBuilder = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_mode_manual")
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Manual Entry Global Token (Inputs tab)")
                    }
                    OutlinedButton(
                        onClick = {
                            showNewModeChooser = false
                            showCondBuilder = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_mode_conditional")
                    ) {
                        Icon(Icons.Rounded.Rule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cross-Tab / Conditional Rule Token")
                    }
                    OutlinedButton(
                        onClick = {
                            showNewModeChooser = false
                            showScriptBuilder = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_mode_script")
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Python-Style Script Token")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewModeChooser = false }) { Text("Cancel") }
            }
        )
    }

    if (showListBuilder) {
        TokenCreateDialog(
            feeders = feeders,
            existingTokens = tokens,
            tokenContext = tokenContext,
            onSave = onSaveToken,
            onDismiss = { showListBuilder = false }
        )
    }

    if (showManualBuilder) {
        ManualTokenBuilderDialog(
            existingToken = null,
            allTokens = tokens,
            onDismiss = { showManualBuilder = false },
            onSave = onSaveToken
        )
    }

    if (showCondBuilder) {
        ConditionalTokenBuilderDialog(
            existingToken = null,
            allTokens = tokens,
            tokenContext = tokenContext,
            onDismiss = { showCondBuilder = false },
            onSave = onSaveToken
        )
    }

    editingManualToken?.let { tok ->
        ManualTokenBuilderDialog(
            existingToken = tok,
            allTokens = tokens,
            onDismiss = { editingManualToken = null },
            onSave = onSaveToken
        )
    }

    editingCondToken?.let { tok ->
        ConditionalTokenBuilderDialog(
            existingToken = tok,
            allTokens = tokens,
            tokenContext = tokenContext,
            onDismiss = { editingCondToken = null },
            onSave = onSaveToken
        )
    }

    if (showScriptBuilder) {
        ScriptTokenBuilderDialog(
            existingToken = null,
            allTokens = tokens,
            tokenContext = tokenContext,
            onDismiss = { showScriptBuilder = false },
            onSave = onSaveToken
        )
    }

    editingScriptToken?.let { tok ->
        ScriptTokenBuilderDialog(
            existingToken = tok,
            allTokens = tokens,
            tokenContext = tokenContext,
            onDismiss = { editingScriptToken = null },
            onSave = onSaveToken
        )
    }

    editingToken?.let { tok ->
        TokenCreateDialog(
            feeders = feeders,
            existingTokens = tokens,
            tokenContext = tokenContext,
            initialToken = tok,
            onSave = onSaveToken,
            onDismiss = { editingToken = null }
        )
    }

    deleteCandidate?.let { tok ->
        val usages = onFindTokenUsages(tok.key)
        val msg = if (usages.isEmpty()) {
            "{${tok.key}} token ko delete karein?"
        } else {
            "{${tok.key}} in jagah use ho raha hai: ${usages.joinToString(", ")}. Delete karne par wahan value nahi aayegi. Phir bhi delete karein?"
        }
        ConfirmActionDialog(
            title = "Token delete karein?",
            message = msg,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteToken(tok.id)
                deleteCandidate = null
            },
            onDismiss = { deleteCandidate = null }
        )
    }
}
