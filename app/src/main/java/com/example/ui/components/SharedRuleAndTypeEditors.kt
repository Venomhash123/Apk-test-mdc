package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.ConditionalTokenEvaluator
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEvalContext
import com.example.core.model.ConditionalTokenBranch
import com.example.core.model.CustomTokenConfig
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.ManualInputType
import com.example.core.model.TokenConditionClause
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

/**
 * Helper label/placeholder hint for the value field of a [HighlightOp] condition.
 */
fun highlightOpValueHint(op: HighlightOp): String = when (op) {
    HighlightOp.BETWEEN -> "Min,Max (e.g. 10,50 ya 0800,1800)"
    HighlightOp.IN_LIST, HighlightOp.NOT_IN_LIST -> "Comma list (e.g. TR, BD, SD)"
    HighlightOp.REGEX_MATCH -> "Regex (e.g. ^CB-\\d+$)"
    HighlightOp.STARTS_WITH -> "Starting text"
    HighlightOp.ENDS_WITH -> "Ending text"
    HighlightOp.NOT_CONTAINS -> "Text jo nahi hona chahiye"
    HighlightOp.GT, HighlightOp.GTE, HighlightOp.LT, HighlightOp.LTE -> "Number ya HHMM (e.g. 1200)"
    else -> "Value"
}

@Composable
fun ExpandableEditorToggle(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalToolkitColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (expanded) MaterialTheme.colorScheme.primary else extra.gridBorder),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Shared Data Type & Validation editor used across Rules (Events), Reg Cols,
 * 33 kV Cols, Extra Cols (Events/Feeders/33 kV), and Custom Tab Columns.
 */
@Composable
fun DataTypeAndValidationSection(
    inputType: ManualInputType,
    onInputTypeChange: (ManualInputType) -> Unit,
    optionsCsv: String,
    onOptionsCsvChange: (String) -> Unit,
    minNumber: String,
    onMinNumberChange: (String) -> Unit,
    maxNumber: String,
    onMaxNumberChange: (String) -> Unit,
    minLength: Int,
    onMinLengthChange: (Int) -> Unit,
    maxLength: Int,
    onMaxLengthChange: (Int) -> Unit,
    customRegex: String,
    onCustomRegexChange: (String) -> Unit,
    required: Boolean,
    onRequiredChange: (Boolean) -> Unit,
    customErrorMsg: String,
    onCustomErrorMsgChange: (String) -> Unit,
    showRequiredToggle: Boolean = true,
    showLengthAndRegex: Boolean = true,
    showCustomErrorMsg: Boolean = true,
    title: String = "Data Type & Validation Rules",
    testTagPrefix: String = "shared_dtype"
) {
    val regexFeedback = remember(customRegex) { HealthInspector.validateCustomRegex(customRegex) }
    val showNumberBounds = inputType == ManualInputType.INTEGER ||
        inputType == ManualInputType.DECIMAL ||
        inputType == ManualInputType.PERCENTAGE

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ManualInputType.entries.forEach { t ->
                FilterChip(
                    selected = inputType == t,
                    onClick = { onInputTypeChange(t) },
                    label = { Text(t.label, fontSize = 9.5.sp) },
                    modifier = Modifier.testTag("${testTagPrefix}_${t.raw}")
                )
            }
        }
        Text(
            text = "Hint: ${inputType.hint}",
            fontSize = 9.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (inputType == ManualInputType.DROPDOWN) {
            OutlinedTextField(
                value = optionsCsv,
                onValueChange = onOptionsCsvChange,
                label = { Text("Dropdown options (comma separated)") },
                placeholder = { Text("Option 1, Option 2, Option 3") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_options")
            )
        }

        if (showNumberBounds) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = minNumber,
                    onValueChange = onMinNumberChange,
                    label = { Text("Min number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_min_num")
                )
                OutlinedTextField(
                    value = maxNumber,
                    onValueChange = onMaxNumberChange,
                    label = { Text("Max number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_max_num")
                )
            }
            val minD = minNumber.trim().toDoubleOrNull()
            val maxD = maxNumber.trim().toDoubleOrNull()
            if (minD != null && maxD != null && minD > maxD) {
                Text(
                    text = "Min number ($minNumber) Max number ($maxNumber) se bada nahi ho sakta.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (showRequiredToggle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Required rule (khali nahi chhod sakte)", fontSize = 11.5.sp)
                Switch(
                    checked = required,
                    onCheckedChange = onRequiredChange,
                    modifier = Modifier.testTag("${testTagPrefix}_required")
                )
            }
        }

        if (showLengthAndRegex) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = if (minLength > 0) minLength.toString() else "",
                    onValueChange = { onMinLengthChange(it.filter(Char::isDigit).toIntOrNull() ?: 0) },
                    label = { Text("Min len (0=off)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_min_len")
                )
                OutlinedTextField(
                    value = if (maxLength > 0) maxLength.toString() else "",
                    onValueChange = { onMaxLengthChange(it.filter(Char::isDigit).toIntOrNull() ?: 0) },
                    label = { Text("Max len (0=off)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_max_len")
                )
            }
            if (maxLength > 0 && minLength > maxLength) {
                Text(
                    text = "Min len ($minLength) Max len ($maxLength) se bada nahi ho sakta.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            OutlinedTextField(
                value = customRegex,
                onValueChange = onCustomRegexChange,
                label = {
                    Text(
                        if (inputType == ManualInputType.CUSTOM_REGEX) "Custom Regex (required)"
                        else "Custom Regex (optional)"
                    )
                },
                isError = !regexFeedback.isSuccess || (inputType == ManualInputType.CUSTOM_REGEX && customRegex.isBlank()),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_regex")
            )
            if (!regexFeedback.isSuccess) {
                Text(
                    text = regexFeedback.errors.firstOrNull().orEmpty(),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (inputType == ManualInputType.CUSTOM_REGEX && customRegex.isBlank()) {
                Text(
                    text = "Custom Regex type chuna hai — valid regex pattern likhein.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (showCustomErrorMsg) {
            OutlinedTextField(
                value = customErrorMsg,
                onValueChange = onCustomErrorMsgChange,
                label = { Text("Custom Error Message (optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_errmsg")
            )
        }
    }
}

/**
 * Shared IF / ELSE IF Conditioning Rules builder with:
 * - Move Up / Down / Duplicate / Delete branch
 * - Editable rule name & AND / OR join
 * - All 31 operators + quick source/column suggestion chips
 * - Source A vs Source B cross-tab comparisons
 * - Static text / {token} output OR dynamic live tab source output
 */
@Composable
fun ConditioningRulesSection(
    rules: List<ConditionalTokenBranch>,
    onUpdateRules: (List<ConditionalTokenBranch>) -> Unit,
    defaultSource: String,
    defaultColumn: String,
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    title: String = "Conditioning Rules (IF / ELSE IF)",
    description: String = "Condition match hone par value automatically badal jayegi (pehla matching rule jeetta hai).",
    testTagPrefix: String = "shared_cond"
) {
    val extra = LocalToolkitColors.current
    val tokenKeys = remember(customTokens) { customTokens.map { it.key } }
    val allSources = remember(tokenContext?.customTabs) {
        ConditionalTokenEvaluator.AVAILABLE_SOURCES +
            tokenContext?.customTabs.orEmpty().map { "CTAB:${it.id}" to "Tab: ${it.name}" }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = description,
            fontSize = 9.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        rules.forEachIndexed { bi, br ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_branch_$bi")
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (bi == 0) "IF Rule ${bi + 1}" else "ELSE IF Rule ${bi + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                enabled = bi > 0,
                                onClick = {
                                    val m = rules.toMutableList()
                                    val t = m[bi - 1]; m[bi - 1] = m[bi]; m[bi] = t
                                    onUpdateRules(m)
                                }
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move rule up", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                enabled = bi < rules.lastIndex,
                                onClick = {
                                    val m = rules.toMutableList()
                                    val t = m[bi + 1]; m[bi + 1] = m[bi]; m[bi] = t
                                    onUpdateRules(m)
                                }
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move rule down", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = {
                                    val copy = br.copy(name = "${br.name.ifBlank { "Rule ${bi + 1}" }} (copy)")
                                    val m = rules.toMutableList()
                                    m.add(bi + 1, copy)
                                    onUpdateRules(m)
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate rule", modifier = Modifier.size(15.dp))
                            }
                            IconButton(
                                onClick = { onUpdateRules(rules.filterIndexed { i, _ -> i != bi }) }
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete rule",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = br.name,
                            onValueChange = { nv -> onUpdateRules(rules.mapIndexed { i, b -> if (i == bi) b.copy(name = nv) else b }) },
                            label = { Text("Rule label") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = br.join == HighlightJoin.AND,
                            onClick = { onUpdateRules(rules.mapIndexed { i, b -> if (i == bi) b.copy(join = HighlightJoin.AND) else b }) },
                            label = { Text("AND", fontSize = 9.5.sp) }
                        )
                        FilterChip(
                            selected = br.join == HighlightJoin.OR,
                            onClick = { onUpdateRules(rules.mapIndexed { i, b -> if (i == bi) b.copy(join = HighlightJoin.OR) else b }) },
                            label = { Text("OR", fontSize = 9.5.sp) }
                        )
                    }

                    br.clauses.forEachIndexed { ci, cl ->
                        val suggA = remember(cl.source, tokenKeys, tokenContext?.customTabs) {
                            ConditionalTokenEvaluator.suggestedColumnsForSource(cl.source, tokenKeys, tokenContext?.customTabs.orEmpty())
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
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
                                    Text("Shart ${ci + 1}", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    if (br.clauses.size > 1) {
                                        IconButton(
                                            onClick = {
                                                onUpdateRules(rules.mapIndexed { i, b ->
                                                    if (i == bi) b.copy(clauses = b.clauses.filterIndexed { j, _ -> j != ci }) else b
                                                })
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete clause", modifier = Modifier.size(15.dp))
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
                                                onUpdateRules(rules.mapIndexed { i, b ->
                                                    if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(source = code) else c }) else b
                                                })
                                            },
                                            label = { Text(lbl, fontSize = 9.sp) }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = cl.column,
                                    onValueChange = { nv ->
                                        onUpdateRules(rules.mapIndexed { i, b ->
                                            if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(column = nv) else c }) else b
                                        })
                                    },
                                    label = { Text("Source A Col / Token") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (suggA.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        suggA.forEach { colName ->
                                            FilterChip(
                                                selected = cl.column.equals(colName, true),
                                                onClick = {
                                                    onUpdateRules(rules.mapIndexed { i, b ->
                                                        if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(column = colName) else c }) else b
                                                    })
                                                },
                                                label = { Text(colName, fontSize = 8.5.sp, fontFamily = JetBrainsMonoFont) }
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ConditionalTokenEvaluator.AVAILABLE_OPS.forEach { (opCode, opLbl) ->
                                        FilterChip(
                                            selected = cl.op == opCode,
                                            onClick = {
                                                onUpdateRules(rules.mapIndexed { i, b ->
                                                    if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(op = opCode) else c }) else b
                                                })
                                            },
                                            label = { Text(opLbl, fontSize = 9.sp) }
                                        )
                                    }
                                }

                                if (ConditionalTokenEvaluator.opNeedsCompareValue(cl.op)) {
                                    OutlinedTextField(
                                        value = cl.compareValue,
                                        onValueChange = { nv ->
                                            onUpdateRules(rules.mapIndexed { i, b ->
                                                if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareValue = nv) else c }) else b
                                            })
                                        },
                                        label = { Text(ConditionalTokenEvaluator.opCompareHint(cl.op)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (ConditionalTokenEvaluator.opNeedsSourceB(cl.op)) {
                                    val effB = cl.compareSource.ifBlank { cl.source }
                                    val suggB = remember(effB, tokenKeys, tokenContext?.customTabs) {
                                        ConditionalTokenEvaluator.suggestedColumnsForSource(effB, tokenKeys, tokenContext?.customTabs.orEmpty())
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        allSources.forEach { (code, lbl) ->
                                            FilterChip(
                                                selected = effB.equals(code, true),
                                                onClick = {
                                                    onUpdateRules(rules.mapIndexed { i, b ->
                                                        if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareSource = code) else c }) else b
                                                    })
                                                },
                                                label = { Text(lbl, fontSize = 9.sp) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = cl.compareColumn,
                                        onValueChange = { nv ->
                                            onUpdateRules(rules.mapIndexed { i, b ->
                                                if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareColumn = nv) else c }) else b
                                            })
                                        },
                                        label = { Text("Source B Col / Token") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (suggB.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            suggB.forEach { colName ->
                                                FilterChip(
                                                    selected = cl.compareColumn.equals(colName, true),
                                                    onClick = {
                                                        onUpdateRules(rules.mapIndexed { i, b ->
                                                            if (i == bi) b.copy(clauses = b.clauses.mapIndexed { j, c -> if (j == ci) c.copy(compareColumn = colName) else c }) else b
                                                        })
                                                    },
                                                    label = { Text(colName, fontSize = 8.5.sp, fontFamily = JetBrainsMonoFont) }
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
                            onUpdateRules(rules.mapIndexed { i, b ->
                                if (i == bi) b.copy(clauses = b.clauses + TokenConditionClause(source = defaultSource, column = defaultColumn, op = "eq")) else b
                            })
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 38.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Shart", fontSize = 10.sp)
                    }

                    // Dynamic THEN Output: Static text/{token} OR Live Tab Source
                    val useDynamic = br.resultSource.isNotBlank()
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = !useDynamic,
                            onClick = {
                                onUpdateRules(rules.mapIndexed { i, b ->
                                    if (i == bi) b.copy(resultSource = "", resultColumn = "", resultFallbackCb = "") else b
                                })
                            },
                            label = { Text("THEN: Text / {token}", fontSize = 9.5.sp) }
                        )
                        FilterChip(
                            selected = useDynamic,
                            onClick = {
                                onUpdateRules(rules.mapIndexed { i, b ->
                                    if (i == bi) b.copy(
                                        resultSource = b.resultSource.ifBlank { defaultSource },
                                        resultColumn = b.resultColumn.ifBlank { defaultColumn }
                                    ) else b
                                })
                            },
                            label = { Text("THEN: Live Tab Value", fontSize = 9.5.sp) }
                        )
                    }

                    if (!useDynamic) {
                        OutlinedTextField(
                            value = br.resultValue,
                            onValueChange = { nv ->
                                onUpdateRules(rules.mapIndexed { i, b -> if (i == bi) b.copy(resultValue = nv) else b })
                            },
                            label = { Text("THEN output (text, {value} ya {token})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        val resSugg = remember(br.resultSource, tokenKeys, tokenContext?.customTabs) {
                            ConditionalTokenEvaluator.suggestedColumnsForSource(br.resultSource, tokenKeys, tokenContext?.customTabs.orEmpty())
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            allSources.forEach { (code, lbl) ->
                                FilterChip(
                                    selected = br.resultSource.equals(code, true),
                                    onClick = {
                                        onUpdateRules(rules.mapIndexed { i, b -> if (i == bi) b.copy(resultSource = code) else b })
                                    },
                                    label = { Text(lbl, fontSize = 9.sp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = br.resultColumn,
                                onValueChange = { nv ->
                                    onUpdateRules(rules.mapIndexed { i, b -> if (i == bi) b.copy(resultColumn = nv) else b })
                                },
                                label = { Text("Result Col / Token") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = br.resultFallbackCb,
                                onValueChange = { nv ->
                                    onUpdateRules(rules.mapIndexed { i, b -> if (i == bi) b.copy(resultFallbackCb = nv) else b })
                                },
                                label = { Text("CB (optional)") },
                                singleLine = true,
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                        if (resSugg.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                resSugg.forEach { colName ->
                                    FilterChip(
                                        selected = br.resultColumn.equals(colName, true),
                                        onClick = {
                                            onUpdateRules(rules.mapIndexed { i, b -> if (i == bi) b.copy(resultColumn = colName) else b })
                                        },
                                        label = { Text(colName, fontSize = 8.5.sp, fontFamily = JetBrainsMonoFont) }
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
                onUpdateRules(
                    rules + ConditionalTokenBranch(
                        name = "Rule ${rules.size + 1}",
                        join = HighlightJoin.AND,
                        clauses = listOf(TokenConditionClause(source = defaultSource, column = defaultColumn, op = "not_empty")),
                        resultValue = "{value}"
                    )
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 42.dp)
                .testTag("${testTagPrefix}_add_rule")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Add Conditioning Rule", fontSize = 11.5.sp)
        }
    }
}
