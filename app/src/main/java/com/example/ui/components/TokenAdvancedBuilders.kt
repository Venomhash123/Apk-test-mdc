package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.core.engine.ComboSeverity
import com.example.core.engine.ConditionalTokenEvaluator
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenCombinationValidator
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.model.ConditionalTokenBranch
import com.example.core.model.ConditionalTokenSpec
import com.example.core.model.CustomTokenConfig
import com.example.core.model.HighlightJoin
import com.example.core.model.ManualInputType
import com.example.core.model.ManualTokenSpec
import com.example.core.model.TokenConditionClause
import com.example.core.model.TokenStatus
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun ManualTokenBuilderDialog(
    existingToken: CustomTokenConfig?,
    allTokens: List<CustomTokenConfig>,
    onDismiss: () -> Unit,
    onSave: (CustomTokenConfig) -> String?
) {
    val initSpec = existingToken?.manualSpec ?: ManualTokenSpec()
    var key by remember { mutableStateOf(existingToken?.key.orEmpty()) }
    var label by remember { mutableStateOf(existingToken?.description.orEmpty()) }
    var inputType by remember { mutableStateOf(initSpec.inputType) }
    var required by remember { mutableStateOf(initSpec.required) }
    var minLen by remember { mutableStateOf(if (initSpec.minLength > 0) initSpec.minLength.toString() else "") }
    var maxLen by remember { mutableStateOf(if (initSpec.maxLength > 0) initSpec.maxLength.toString() else "") }
    var minNum by remember { mutableStateOf(initSpec.minNumber) }
    var maxNum by remember { mutableStateOf(initSpec.maxNumber) }
    var optionsCsv by remember { mutableStateOf(initSpec.options.joinToString(", ")) }
    var customRegex by remember { mutableStateOf(initSpec.customRegex) }
    var defaultValue by remember { mutableStateOf(initSpec.defaultValue) }
    var unit by remember { mutableStateOf(initSpec.unit) }
    var helperHint by remember { mutableStateOf(initSpec.helperHint) }
    var customErr by remember { mutableStateOf(initSpec.customErrorMsg) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val regexFeedback = remember(customRegex) { HealthInspector.validateCustomRegex(customRegex) }
    val liveManualSpec = remember(
        inputType, required, minLen, maxLen, minNum, maxNum,
        optionsCsv, customRegex, defaultValue, helperHint, customErr, unit
    ) {
        val opts = optionsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        ManualTokenSpec(
            inputType = inputType,
            required = required,
            minLength = minLen.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            maxLength = maxLen.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            minNumber = minNum.trim(),
            maxNumber = maxNum.trim(),
            options = opts,
            customRegex = customRegex.trim(),
            defaultValue = defaultValue,
            helperHint = helperHint.trim(),
            customErrorMsg = customErr.trim(),
            unit = unit.trim()
        )
    }
    val liveManualCandidate = remember(existingToken, key, label, defaultValue, liveManualSpec) {
        val resolvedVal = when {
            existingToken == null -> defaultValue
            existingToken.value.isBlank() -> defaultValue
            existingToken.value == initSpec.defaultValue -> defaultValue
            else -> existingToken.value
        }
        CustomTokenConfig(
            id = existingToken?.id ?: "mtok_preview",
            key = key.trim(),
            value = resolvedVal,
            description = label.trim().ifBlank { key.trim() },
            manualSpec = liveManualSpec
        )
    }
    val manualComboIssues = remember(liveManualCandidate, allTokens) {
        TokenCombinationValidator.validate(
            candidate = liveManualCandidate,
            existingTokens = allTokens,
            context = null,
            allowEmptyKeyHint = true
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        ),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .systemBarsPadding()
            .imePadding()
            .padding(vertical = 10.dp),
        title = {
            Text(
                if (existingToken == null) "Naya Manual Entry Global Token" else "Edit Manual Token: {${existingToken.key}}",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            val manualVScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawScrollIndicators(vScroll = manualVScroll)
                    .verticalScroll(manualVScroll)
                    .padding(bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Bahri data (e.g. Operator name, Peak load MW, Rainfall, Remarks) ke liye manual token banayein. Ye bottom bar ke 'Inputs' tab me dikhega.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it.trim().replace(" ", "_") },
                    label = { Text("Token Key (bina space, e.g. peak_load)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_builder_key")
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Display Label (Inputs tab me dikhega)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_builder_label")
                )
                Text("Data Type (Input validation)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ManualInputType.entries.forEach { t ->
                        FilterChip(
                            selected = inputType == t,
                            onClick = { inputType = t },
                            label = { Text(t.label, fontSize = 10.5.sp) }
                        )
                    }
                }
                Text("Hint: ${inputType.hint}", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)

                if (inputType == ManualInputType.DROPDOWN) {
                    OutlinedTextField(
                        value = optionsCsv,
                        onValueChange = { optionsCsv = it },
                        label = { Text("Dropdown options (comma separated)") },
                        placeholder = { Text("Good, Normal, Critical") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (inputType == ManualInputType.CUSTOM_REGEX) {
                    OutlinedTextField(
                        value = customRegex,
                        onValueChange = { customRegex = it },
                        label = { Text("Custom Regex Pattern") },
                        isError = !regexFeedback.isSuccess,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!regexFeedback.isSuccess) {
                        Text(regexFeedback.errors.firstOrNull().orEmpty(), fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = defaultValue,
                        onValueChange = { defaultValue = it },
                        label = { Text("Default value") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit (e.g. MW)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (inputType == ManualInputType.INTEGER || inputType == ManualInputType.DECIMAL || inputType == ManualInputType.PERCENTAGE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minNum,
                            onValueChange = { minNum = it },
                            label = { Text("Min number") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxNum,
                            onValueChange = { maxNum = it },
                            label = { Text("Max number") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else if (inputType != ManualInputType.YES_NO && inputType != ManualInputType.DROPDOWN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minLen,
                            onValueChange = { minLen = it.filter(Char::isDigit) },
                            label = { Text("Min length") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxLen,
                            onValueChange = { maxLen = it.filter(Char::isDigit) },
                            label = { Text("Max length") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = helperHint,
                    onValueChange = { helperHint = it },
                    label = { Text("Helper hint (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customErr,
                    onValueChange = { customErr = it },
                    label = { Text("Custom error message (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Required (khali hone par error)", fontSize = 12.sp)
                    Switch(checked = required, onCheckedChange = { required = it })
                }
                if (manualComboIssues.isNotEmpty()) {
                    TokenComboIssuesCard(issues = manualComboIssues)
                }
                errorMsg?.let {
                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanKey = key.trim()
                    val tok = liveManualCandidate.copy(
                        id = existingToken?.id ?: "mtok-${System.nanoTime()}",
                        key = cleanKey,
                        description = label.trim().ifBlank { cleanKey }
                    )
                    val saveIssues = TokenCombinationValidator.validate(
                        candidate = tok,
                        existingTokens = allTokens,
                        context = null,
                        allowEmptyKeyHint = false
                    )
                    val comboErr = TokenCombinationValidator.firstBlockingErrorText(saveIssues)
                    if (comboErr != null) {
                        errorMsg = comboErr
                        return@Button
                    }
                    val err = onSave(tok)
                    if (err != null) errorMsg = err else onDismiss()
                },
                modifier = Modifier.testTag("manual_builder_save")
            ) {
                Text("Save Token")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ConditionalTokenBuilderDialog(
    existingToken: CustomTokenConfig?,
    allTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext,
    onDismiss: () -> Unit,
    onSave: (CustomTokenConfig) -> String?
) {
    val extra = LocalToolkitColors.current
    val initSpec = existingToken?.conditionalSpec ?: ConditionalTokenSpec(
        branches = listOf(
            ConditionalTokenBranch(
                name = "Rule 1",
                join = HighlightJoin.AND,
                clauses = listOf(TokenConditionClause(source = "REPORT33", column = "actualSupply", op = "not_empty")),
                resultValue = "Available"
            )
        ),
        elseValue = "Pending"
    )
    var key by remember { mutableStateOf(existingToken?.key.orEmpty()) }
    var desc by remember { mutableStateOf(existingToken?.description.orEmpty()) }
    var branches by remember { mutableStateOf(initSpec.branches) }
    var elseValue by remember { mutableStateOf(initSpec.elseValue) }
    var elseSource by remember { mutableStateOf(initSpec.elseSource) }
    var elseColumn by remember { mutableStateOf(initSpec.elseColumn) }
    var elseFallbackCb by remember { mutableStateOf(initSpec.elseFallbackCb) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val allSources = remember(tokenContext.customTabs) {
        ConditionalTokenEvaluator.AVAILABLE_SOURCES + tokenContext.customTabs.map {
            "${com.example.core.engine.CustomTabEngine.SOURCE_PREFIX}${it.id}" to "Tab: ${it.name}"
        }
    }
    val otherTokenKeys = remember(allTokens, existingToken?.id) {
        allTokens.filter { it.id != existingToken?.id }.map { it.key }
    }

    val liveCondCandidate = remember(
        existingToken?.id, key, desc, branches, elseValue, elseSource, elseColumn, elseFallbackCb
    ) {
        CustomTokenConfig(
            id = existingToken?.id ?: "ctok_preview",
            key = key.trim(),
            description = desc.trim().ifBlank { "Cross-tab Rule" },
            conditionalSpec = ConditionalTokenSpec(
                branches = branches,
                elseValue = elseValue,
                elseSource = elseSource,
                elseColumn = elseColumn,
                elseFallbackCb = elseFallbackCb
            )
        )
    }
    val liveEval = remember(liveCondCandidate, tokenContext, allTokens) {
        val evalKey = liveCondCandidate.key.ifBlank { "preview" }
        TokenEngine.evaluateToken(liveCondCandidate.copy(key = evalKey), tokenContext, allTokens)
    }
    val condComboIssues = remember(liveCondCandidate, allTokens, tokenContext) {
        TokenCombinationValidator.validate(
            candidate = liveCondCandidate,
            existingTokens = allTokens,
            context = tokenContext,
            allowEmptyKeyHint = true
        )
    }
    val hasCondError = liveEval.status == TokenStatus.BROKEN ||
        liveEval.status == TokenStatus.CYCLE ||
        condComboIssues.any { it.severity == ComboSeverity.ERROR }
    val hasCondWarn = !hasCondError && (
        liveEval.status == TokenStatus.MODE_E ||
            condComboIssues.any { it.severity == ComboSeverity.WARNING }
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        ),
        modifier = Modifier
            .fillMaxWidth(0.96f)
            .systemBarsPadding()
            .imePadding()
            .padding(vertical = 10.dp),
        title = {
            Text(
                if (existingToken == null) "Cross-Tab / Conditional Token" else "Edit Conditional Token: {${existingToken.key}}",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            val condVScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawScrollIndicators(vScroll = condVScroll)
                    .verticalScroll(condVScroll)
                    .padding(bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Do ya zyada tabs/sheets ke data ko compare karein (e.g. A me data ho aur B me na ho) aur condition match hone par apni custom value return karein.",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                UniversalMonospaceBox(
                    text = "Live Preview: ${liveEval.displayValue} (${liveEval.reason.ifBlank { "OK" }})",
                    minHeight = 32.dp,
                    maxHeight = 140.dp,
                    fontSize = 11.sp,
                    lineHeight = 15.5.sp,
                    textColor = when {
                        hasCondError -> MaterialTheme.colorScheme.error
                        hasCondWarn -> extra.jackBusBadgeText
                        else -> extra.validBadgeText
                    },
                    containerColor = when {
                        hasCondError -> extra.errorRowBg
                        hasCondWarn -> extra.jackBusBadgeBg.copy(alpha = 0.7f)
                        else -> extra.validBadgeBg.copy(alpha = 0.7f)
                    },
                    borderColor = when {
                        hasCondError -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        hasCondWarn -> extra.jackBusBadgeText.copy(alpha = 0.35f)
                        else -> extra.validBadgeText.copy(alpha = 0.25f)
                    },
                    cornerRadius = 8.dp
                )
                if (condComboIssues.isNotEmpty()) {
                    TokenComboIssuesCard(issues = condComboIssues)
                }
                OutlinedTextField(
                    value = key,
                    onValueChange = {
                        key = it.trim().replace(" ", "_")
                        errorMsg = null
                    },
                    label = { Text("Token Key (e.g. status_check)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cond_builder_key")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                branches.forEachIndexed { bi, br ->
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, extra.gridBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (bi == 0) "IF Branch ${bi + 1}" else "ELSE IF Branch ${bi + 1}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (bi > 0) {
                                        IconButton(
                                            onClick = {
                                                val m = branches.toMutableList()
                                                val tmp = m[bi - 1]; m[bi - 1] = m[bi]; m[bi] = tmp
                                                branches = m
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move branch up", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    if (bi < branches.lastIndex) {
                                        IconButton(
                                            onClick = {
                                                val m = branches.toMutableList()
                                                val tmp = m[bi + 1]; m[bi + 1] = m[bi]; m[bi] = tmp
                                                branches = m
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move branch down", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            val copy = br.copy(name = "${br.name} (copy)")
                                            branches = branches.toMutableList().apply { add(bi + 1, copy) }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate branch", modifier = Modifier.size(14.dp))
                                    }
                                    if (branches.size > 1) {
                                        IconButton(
                                            onClick = { branches = branches.filterIndexed { i, _ -> i != bi } },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Remove branch", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = br.name,
                                    onValueChange = { nv ->
                                        branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(name = nv) else b }
                                    },
                                    label = { Text("Rule naam") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = br.join == HighlightJoin.AND,
                                    onClick = {
                                        branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(join = HighlightJoin.AND) else b }
                                    },
                                    label = { Text("AND", fontSize = 9.5.sp) }
                                )
                                FilterChip(
                                    selected = br.join == HighlightJoin.OR,
                                    onClick = {
                                        branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(join = HighlightJoin.OR) else b }
                                    },
                                    label = { Text("OR", fontSize = 9.5.sp) }
                                )
                            }

                            br.clauses.forEachIndexed { ci, cl ->
                                val suggA = remember(cl.source, otherTokenKeys, tokenContext.customTabs) {
                                    ConditionalTokenEvaluator.suggestedColumnsForSource(cl.source, otherTokenKeys, tokenContext.customTabs)
                                }
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, extra.gridBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Shart ${ci + 1} (Source A)", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            if (br.clauses.size > 1) {
                                                IconButton(
                                                    onClick = {
                                                        branches = branches.mapIndexed { i, b ->
                                                            if (i == bi) b.copy(clauses = b.clauses.filterIndexed { j, _ -> j != ci }) else b
                                                        }
                                                    },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete clause", modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            allSources.forEach { (code, lbl) ->
                                                FilterChip(
                                                    selected = cl.source.equals(code, true),
                                                    onClick = {
                                                        branches = branches.mapIndexed { i, b ->
                                                            if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(source = code) else c }) else b
                                                        }
                                                    },
                                                    label = { Text(lbl, fontSize = 9.5.sp) }
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedTextField(
                                                value = cl.column,
                                                onValueChange = { nv ->
                                                    branches = branches.mapIndexed { i, b ->
                                                        if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(column = nv) else c }) else b
                                                    }
                                                },
                                                label = { Text("Col / Token key") },
                                                placeholder = { Text("e.g. actualSupply") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = cl.fallbackCb,
                                                onValueChange = { nv ->
                                                    branches = branches.mapIndexed { i, b ->
                                                        if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(fallbackCb = nv) else c }) else b
                                                    }
                                                },
                                                label = { Text("CB (opt.)") },
                                                singleLine = true,
                                                modifier = Modifier.width(112.dp)
                                            )
                                        }
                                        if (suggA.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                suggA.forEach { colName ->
                                                    FilterChip(
                                                        selected = cl.column.equals(colName, true),
                                                        onClick = {
                                                            branches = branches.mapIndexed { i, b ->
                                                                if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(column = colName) else c }) else b
                                                            }
                                                        },
                                                        label = { Text(colName, fontSize = 9.sp, fontFamily = JetBrainsMonoFont) }
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            "Condition (${ConditionalTokenEvaluator.AVAILABLE_OPS.size} rules) ← swipe → (B rules / Value rules):",
                                            fontSize = 9.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            ConditionalTokenEvaluator.AVAILABLE_OPS.forEach { (opCode, opLbl) ->
                                                FilterChip(
                                                    selected = cl.op == opCode,
                                                    onClick = {
                                                        branches = branches.mapIndexed { i, b ->
                                                            if (i == bi) {
                                                                b.copy(
                                                                    clauses = b.clauses.mapIndexed { j, c ->
                                                                        if (j == ci) {
                                                                            val nextSrcB = if (ConditionalTokenEvaluator.opNeedsSourceB(opCode) && c.compareSource.isBlank()) {
                                                                                c.source
                                                                            } else {
                                                                                c.compareSource
                                                                            }
                                                                            c.copy(op = opCode, compareSource = nextSrcB)
                                                                        } else c
                                                                    }
                                                                )
                                                            } else b
                                                        }
                                                        errorMsg = null
                                                    },
                                                    label = { Text(opLbl, fontSize = 9.5.sp) }
                                                )
                                            }
                                        }
                                        if (ConditionalTokenEvaluator.opNeedsCompareValue(cl.op)) {
                                            OutlinedTextField(
                                                value = cl.compareValue,
                                                onValueChange = { nv ->
                                                    branches = branches.mapIndexed { i, b ->
                                                        if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareValue = nv) else c }) else b
                                                    }
                                                },
                                                label = { Text(ConditionalTokenEvaluator.opCompareHint(cl.op)) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (ConditionalTokenEvaluator.opNeedsSourceB(cl.op)) {
                                            val effSrcB = cl.compareSource.ifBlank { cl.source }
                                            val suggB = remember(effSrcB, otherTokenKeys, tokenContext.customTabs) {
                                                ConditionalTokenEvaluator.suggestedColumnsForSource(effSrcB, otherTokenKeys, tokenContext.customTabs)
                                            }
                                            Text("Source B (doosri tab/sheet):", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                allSources.forEach { (code, lbl) ->
                                                    FilterChip(
                                                        selected = effSrcB.equals(code, true),
                                                        onClick = {
                                                            branches = branches.mapIndexed { i, b ->
                                                                if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareSource = code) else c }) else b
                                                            }
                                                        },
                                                        label = { Text(lbl, fontSize = 9.5.sp) }
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedTextField(
                                                    value = cl.compareColumn,
                                                    onValueChange = { nv ->
                                                        branches = branches.mapIndexed { i, b ->
                                                            if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareColumn = nv) else c }) else b
                                                        }
                                                    },
                                                    label = { Text("Col B / Token") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = cl.compareFallbackCb,
                                                    onValueChange = { nv ->
                                                        branches = branches.mapIndexed { i, b ->
                                                            if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareFallbackCb = nv) else c }) else b
                                                        }
                                                    },
                                                    label = { Text("CB B") },
                                                    singleLine = true,
                                                    modifier = Modifier.width(88.dp)
                                                )
                                            }
                                            if (suggB.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    suggB.forEach { colName ->
                                                        FilterChip(
                                                            selected = cl.compareColumn.equals(colName, true),
                                                            onClick = {
                                                                branches = branches.mapIndexed { i, b ->
                                                                    if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareColumn = colName) else c }) else b
                                                                }
                                                            },
                                                            label = { Text(colName, fontSize = 9.sp, fontFamily = JetBrainsMonoFont) }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    branches = branches.mapIndexed { i, b ->
                                        if (i == bi) b.copy(clauses = b.clauses + TokenConditionClause()) else b
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Shart", fontSize = 10.5.sp)
                            }

                            val useDynamicThen = br.resultSource.isNotBlank()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("THEN output:", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                FilterChip(
                                    selected = !useDynamicThen,
                                    onClick = {
                                        branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(resultSource = "") else b }
                                    },
                                    label = { Text("Text / {token}", fontSize = 9.5.sp) }
                                )
                                FilterChip(
                                    selected = useDynamicThen,
                                    onClick = {
                                        branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(resultSource = b.resultSource.ifBlank { "REPORT33" }) else b }
                                    },
                                    label = { Text("Tab se live value", fontSize = 9.5.sp) }
                                )
                            }
                            if (!useDynamicThen) {
                                OutlinedTextField(
                                    value = br.resultValue,
                                    onValueChange = { nv ->
                                        branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(resultValue = nv) else b }
                                    },
                                    label = { Text("THEN value (text ya {token})") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                val suggThen = remember(br.resultSource, otherTokenKeys, tokenContext.customTabs) {
                                    ConditionalTokenEvaluator.suggestedColumnsForSource(br.resultSource, otherTokenKeys, tokenContext.customTabs)
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    allSources.forEach { (code, lbl) ->
                                        FilterChip(
                                            selected = br.resultSource.equals(code, true),
                                            onClick = {
                                                branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(resultSource = code) else b }
                                            },
                                            label = { Text(lbl, fontSize = 9.5.sp) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = br.resultColumn,
                                        onValueChange = { nv ->
                                            branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(resultColumn = nv) else b }
                                        },
                                        label = { Text("Output Col / Token") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = br.resultFallbackCb,
                                        onValueChange = { nv ->
                                            branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(resultFallbackCb = nv) else b }
                                        },
                                        label = { Text("CB") },
                                        singleLine = true,
                                        modifier = Modifier.width(88.dp)
                                    )
                                }
                                if (suggThen.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        suggThen.forEach { colName ->
                                            FilterChip(
                                                selected = br.resultColumn.equals(colName, true),
                                                onClick = {
                                                    branches = branches.mapIndexed { i, b -> if (i == bi) b.copy(resultColumn = colName) else b }
                                                },
                                                label = { Text(colName, fontSize = 9.sp, fontFamily = JetBrainsMonoFont) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        branches = branches + ConditionalTokenBranch(
                            name = "Rule ${branches.size + 1}",
                            join = HighlightJoin.AND,
                            clauses = listOf(TokenConditionClause()),
                            resultValue = ""
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add ELSE IF Branch", fontSize = 11.sp)
                }

                val useDynamicElse = elseSource.isNotBlank()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ELSE output:", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    FilterChip(
                        selected = !useDynamicElse,
                        onClick = { elseSource = "" },
                        label = { Text("Text / {token}", fontSize = 9.5.sp) }
                    )
                    FilterChip(
                        selected = useDynamicElse,
                        onClick = { elseSource = elseSource.ifBlank { "REPORT33" } },
                        label = { Text("Tab se live value", fontSize = 9.5.sp) }
                    )
                }
                if (!useDynamicElse) {
                    OutlinedTextField(
                        value = elseValue,
                        onValueChange = { elseValue = it },
                        label = { Text("ELSE value (agar koi shart match na ho)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    val suggElse = remember(elseSource, otherTokenKeys, tokenContext.customTabs) {
                        ConditionalTokenEvaluator.suggestedColumnsForSource(elseSource, otherTokenKeys, tokenContext.customTabs)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        allSources.forEach { (code, lbl) ->
                            FilterChip(
                                selected = elseSource.equals(code, true),
                                onClick = { elseSource = code },
                                label = { Text(lbl, fontSize = 9.5.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = elseColumn,
                            onValueChange = { elseColumn = it },
                            label = { Text("ELSE Col / Token") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = elseFallbackCb,
                            onValueChange = { elseFallbackCb = it },
                            label = { Text("CB") },
                            singleLine = true,
                            modifier = Modifier.width(88.dp)
                        )
                    }
                    if (suggElse.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            suggElse.forEach { colName ->
                                FilterChip(
                                    selected = elseColumn.equals(colName, true),
                                    onClick = { elseColumn = colName },
                                    label = { Text(colName, fontSize = 9.sp, fontFamily = JetBrainsMonoFont) }
                                )
                            }
                        }
                    }
                }
                errorMsg?.let {
                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanKey = key.trim()
                    val tok = CustomTokenConfig(
                        id = existingToken?.id ?: "ctok-${System.nanoTime()}",
                        key = cleanKey,
                        description = desc.trim().ifBlank { "Cross-tab Rule" },
                        conditionalSpec = ConditionalTokenSpec(
                            branches = branches,
                            elseValue = elseValue,
                            elseSource = elseSource,
                            elseColumn = elseColumn,
                            elseFallbackCb = elseFallbackCb
                        )
                    )
                    val saveIssues = TokenCombinationValidator.validate(
                        candidate = tok,
                        existingTokens = allTokens,
                        context = tokenContext,
                        allowEmptyKeyHint = false
                    )
                    val comboErr = TokenCombinationValidator.firstBlockingErrorText(saveIssues)
                    if (comboErr != null) {
                        errorMsg = comboErr
                        return@Button
                    }
                    val err = onSave(tok)
                    if (err != null) errorMsg = err else onDismiss()
                },
                modifier = Modifier.testTag("cond_builder_save")
            ) {
                Text("Save Rule Token")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
