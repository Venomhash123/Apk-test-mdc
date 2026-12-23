package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.ExtraAndHighlightEngine
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CalcOp
import com.example.core.model.CalcOperandMode
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColCalcSpec
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.ExtraTarget
import com.example.core.model.FeederRow
import com.example.core.model.HighlightRuleConfig
import com.example.core.engine.TokenSources
import com.example.core.model.Report33Row
import com.example.core.model.ValidatedEvent
import com.example.ui.theme.LocalToolkitColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtraColumnsEditor(
    eventsColumns: List<ExtraColumnConfig>,
    feedersColumns: List<ExtraColumnConfig>,
    report33Columns: List<ExtraColumnConfig>,
    eventsRules: List<HighlightRuleConfig>,
    feedersRules: List<HighlightRuleConfig>,
    report33Rules: List<HighlightRuleConfig>,
    customTokens: List<CustomTokenConfig>,
    events: List<EventRow> = emptyList(),
    feeders: List<FeederRow> = emptyList(),
    validationById: Map<String, ValidatedEvent> = emptyMap(),
    report33Rows: List<Report33Row> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    onUpdateColumns: (ExtraTarget, List<ExtraColumnConfig>) -> Unit
) {
    val extra = LocalToolkitColors.current
    var target by remember { mutableStateOf(ExtraTarget.EVENTS) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Pair<ExtraColumnConfig, List<String>>?>(null) }

    val columns = when (target) {
        ExtraTarget.EVENTS -> eventsColumns
        ExtraTarget.FEEDERS -> feedersColumns
        ExtraTarget.REGISTER -> emptyList()
        ExtraTarget.REPORT33 -> report33Columns
    }
    val builtInFields = when (target) {
        ExtraTarget.EVENTS -> ExtraAndHighlightEngine.builtInFieldsForEvents()
        ExtraTarget.FEEDERS -> ExtraAndHighlightEngine.builtInFieldsForFeeders()
        ExtraTarget.REGISTER -> ExtraAndHighlightEngine.builtInFieldsForRegister()
        ExtraTarget.REPORT33 -> ExtraAndHighlightEngine.builtInFieldsForReport33()
    }
    val rulesForTarget = when (target) {
        ExtraTarget.EVENTS -> eventsRules
        ExtraTarget.FEEDERS -> feedersRules
        ExtraTarget.REGISTER -> emptyList()
        ExtraTarget.REPORT33 -> report33Rules
    }

    fun findColumnUsages(col: ExtraColumnConfig): List<String> {
        val uses = ArrayList<String>()
        val extraRef = "extra:${col.id}"
        for (tok in customTokens) {
            if (tok.spec?.column?.equals(extraRef, ignoreCase = true) == true) {
                uses.add("Token {${tok.key}}")
            }
        }
        for (other in columns) {
            if (other.id == col.id) continue
            val calc = other.calc ?: continue
            if (calc.colA.equals(col.id, ignoreCase = true) ||
                (calc.operandBMode == CalcOperandMode.COLUMN && calc.colB.equals(col.id, ignoreCase = true))
            ) {
                uses.add("Calculated column: ${other.label}")
            }
        }
        for (rule in rulesForTarget) {
            if (rule.conditions.any { it.field.equals(col.id, ignoreCase = true) }) {
                uses.add("Highlight rule: ${rule.name}")
            }
        }
        return uses
    }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 140.dp),
        modifier = Modifier
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(ExtraTarget.EVENTS, ExtraTarget.FEEDERS, ExtraTarget.REPORT33).forEach { t ->
                        FilterChip(
                            selected = target == t,
                            onClick = {
                                target = t
                                expandedId = null
                            },
                            label = { Text(t.label, fontSize = 11.5.sp) },
                            modifier = Modifier.testTag("cust_xcol_target_${t.raw}")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${target.label} Extra Columns (${columns.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        onClick = {
                            val id = "xcol_${System.currentTimeMillis()}"
                            val next = ExtraColumnConfig(
                                id = id,
                                label = "Extra ${columns.size + 1}",
                                kind = ExtraColKind.TEXT
                            )
                            onUpdateColumns(target, columns + next)
                            expandedId = id
                        },
                        modifier = Modifier.testTag("cust_xcol_add")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Add", fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }

        if (columns.isEmpty()) {
            item {
                Text(
                    text = "Abhi ${target.label} me koi extra column nahi hai. Add dabakar Text, Number, Time, Dropdown, Checkbox ya Calculated column banayein.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        itemsIndexed(columns, key = { _, c -> c.id }) { idx, col ->
            val expanded = expandedId == col.id
            val candidateFields = ExtraAndHighlightEngine.allFields(
                builtInFields,
                columns.filter { it.id != col.id }
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (expanded) MaterialTheme.colorScheme.primary else extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedId = if (expanded) null else col.id },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = col.label.ifBlank { col.id },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (col.visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = buildString {
                                    append(col.kind.label)
                                    append(" · ${col.inputType.label}")
                                    if (!col.visible) append(" · Hidden")
                                    if (col.required) append(" · Req")
                                    if (col.conditionalRules.isNotEmpty()) append(" · ${col.conditionalRules.size} Rule(s)")
                                    if (col.kind == ExtraColKind.CALCULATED && col.calc != null) {
                                        append(" · ${col.calc.colA.ifBlank { "?" }} ${col.calc.op.raw}")
                                    }
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val m = columns.toMutableList()
                                        val item = m.removeAt(idx)
                                        m.add(idx - 1, item)
                                        onUpdateColumns(target, m)
                                    }
                                },
                                enabled = idx > 0
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (idx < columns.lastIndex) {
                                        val m = columns.toMutableList()
                                        val item = m.removeAt(idx)
                                        m.add(idx + 1, item)
                                        onUpdateColumns(target, m)
                                    }
                                },
                                enabled = idx < columns.lastIndex
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    val uses = findColumnUsages(col)
                                    if (uses.isNotEmpty()) {
                                        pendingDelete = col to uses
                                    } else {
                                        onUpdateColumns(target, columns.filterNot { it.id == col.id })
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete column",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (expanded) {
                        val xcolFeedback = remember(
                            col, target, columns, events, feeders, validationById, report33Rows, customTokens, tokenContext
                        ) {
                            when (col.kind) {
                                ExtraColKind.CALCULATED -> HealthInspector.previewExtraCalculatedColumn(
                                    col = col,
                                    target = target,
                                    events = events,
                                    feeders = feeders,
                                    validationById = validationById,
                                    report33Rows = report33Rows,
                                    allExtraCols = columns,
                                    customTokens = customTokens,
                                    tokenContext = tokenContext
                                )
                                ExtraColKind.DROPDOWN -> {
                                    val errs = buildList {
                                        if (col.label.isBlank()) add("Column naam khali hai.")
                                        if (col.options.isEmpty()) add("Dropdown options khali hain — comma se kam se kam 1 option likhein.")
                                    }
                                    com.example.core.engine.ValidationFeedback(
                                        previewText = if (col.options.isEmpty()) "Koi option nahi" else "Options: ${col.options.joinToString(", ")}",
                                        isSuccess = errs.isEmpty(),
                                        errors = errs
                                    )
                                }
                                else -> {
                                    val errs = if (col.label.isBlank()) listOf("Column naam khali hai.") else emptyList()
                                    com.example.core.engine.ValidationFeedback(
                                        previewText = "${col.kind.label} column ready (${if (col.visible) "Visible" else "Hidden"})",
                                        isSuccess = errs.isEmpty(),
                                        errors = errs
                                    )
                                }
                            }
                        }
                        LivePreviewFeedbackCard(
                            feedback = xcolFeedback,
                            title = "Live Column Preview"
                        )
                        fun updateThis(newCol: ExtraColumnConfig) {
                            onUpdateColumns(target, columns.map { if (it.id == col.id) newCol else it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = col.label,
                                onValueChange = { updateThis(col.copy(label = it)) },
                                label = { Text("Column naam") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Show", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Switch(
                                    checked = col.visible,
                                    onCheckedChange = { updateThis(col.copy(visible = it)) }
                                )
                            }
                        }

                        Text("Kind", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExtraColKind.entries.forEach { k ->
                                FilterChip(
                                    selected = col.kind == k,
                                    onClick = {
                                        val nextCalc = if (k == ExtraColKind.CALCULATED) {
                                            col.calc ?: ExtraColCalcSpec(
                                                colA = candidateFields.firstOrNull()?.key.orEmpty(),
                                                op = CalcOp.ADD,
                                                operandBMode = CalcOperandMode.COLUMN,
                                                colB = candidateFields.getOrNull(1)?.key ?: candidateFields.firstOrNull()?.key.orEmpty()
                                            )
                                        } else {
                                            col.calc
                                        }
                                        updateThis(col.copy(kind = k, calc = nextCalc))
                                    },
                                    label = { Text(k.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        if (col.kind == ExtraColKind.DROPDOWN) {
                            var optsText by remember(col.id) { mutableStateOf(col.options.joinToString(", ")) }
                            OutlinedTextField(
                                value = optsText,
                                onValueChange = { raw ->
                                    optsText = raw
                                    val parsed = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                    updateThis(col.copy(options = parsed))
                                },
                                label = { Text("Dropdown options (comma se alag karein)") },
                                placeholder = { Text("OK, Hold, Done") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (col.kind == ExtraColKind.CALCULATED) {
                            val spec = col.calc ?: ExtraColCalcSpec()
                            FieldPickerButton(
                                label = "Column A",
                                selectedKey = spec.colA,
                                options = candidateFields,
                                onSelect = { updateThis(col.copy(calc = spec.copy(colA = it))) }
                            )

                            Text("Operation", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CalcOp.entries.forEach { op ->
                                    FilterChip(
                                        selected = spec.op == op,
                                        onClick = { updateThis(col.copy(calc = spec.copy(op = op))) },
                                        label = { Text(op.label, fontSize = 11.sp) }
                                    )
                                }
                            }

                            Text("Second Value (B)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CalcOperandMode.entries.forEach { m ->
                                    FilterChip(
                                        selected = spec.operandBMode == m,
                                        onClick = { updateThis(col.copy(calc = spec.copy(operandBMode = m))) },
                                        label = { Text(m.label, fontSize = 11.sp) }
                                    )
                                }
                            }

                            when (spec.operandBMode) {
                                CalcOperandMode.COLUMN -> FieldPickerButton(
                                    label = "Column B",
                                    selectedKey = spec.colB,
                                    options = candidateFields,
                                    onSelect = { updateThis(col.copy(calc = spec.copy(colB = it))) }
                                )
                                CalcOperandMode.FIXED -> OutlinedTextField(
                                    value = spec.fixedB,
                                    onValueChange = { updateThis(col.copy(calc = spec.copy(fixedB = it))) },
                                    label = { Text("Fixed value (jaise 24, 1200, ya text)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                CalcOperandMode.TOKEN -> {
                                    val tokenOpts = customTokens.map { ExtraAndHighlightEngine.FieldOption(it.key, "{${it.key}}") }
                                    if (tokenOpts.isEmpty()) {
                                        Text(
                                            text = "Pehle Tokens tab me koi token banayein.",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    } else {
                                        FieldPickerButton(
                                            label = "Token",
                                            selectedKey = spec.tokenKeyB,
                                            options = tokenOpts,
                                            onSelect = { updateThis(col.copy(calc = spec.copy(tokenKeyB = it))) }
                                        )
                                    }
                                }
                            }

                            if (spec.op == CalcOp.JOIN) {
                                OutlinedTextField(
                                    value = spec.separator,
                                    onValueChange = { updateThis(col.copy(calc = spec.copy(separator = it))) },
                                    label = { Text("Join separator (default space)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        OutlinedTextField(
                            value = col.defaultValue,
                            onValueChange = { updateThis(col.copy(defaultValue = it)) },
                            label = { Text("Default value (khali hone par)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_xcol_default_${col.id}")
                        )

                        var showValidation by remember(col.id) { mutableStateOf(false) }
                        var showConditions by remember(col.id) { mutableStateOf(false) }
                        var optionsCsv by remember(col.id, col.options) {
                            mutableStateOf(col.options.joinToString(", "))
                        }
                        val defaultSource = when (target) {
                            ExtraTarget.EVENTS -> TokenSources.EVENTS
                            ExtraTarget.FEEDERS -> TokenSources.FEEDERS
                            ExtraTarget.REGISTER -> TokenSources.REGISTER
                            ExtraTarget.REPORT33 -> TokenSources.REPORT33
                        }

                        ExpandableEditorToggle(
                            title = "Data Type & Validation Rules",
                            summary = buildString {
                                append(col.inputType.label)
                                if (col.required) append(" · Required")
                                if (col.minLength > 0 || col.maxLength > 0) append(" · Len:${col.minLength}-${col.maxLength}")
                                if (col.customRegex.isNotBlank()) append(" · Regex")
                            },
                            expanded = showValidation,
                            onToggle = { showValidation = !showValidation },
                            modifier = Modifier.testTag("cust_xcol_toggle_val_${col.id}")
                        )
                        if (showValidation) {
                            DataTypeAndValidationSection(
                                inputType = col.inputType,
                                onInputTypeChange = { updateThis(col.copy(inputType = it)) },
                                optionsCsv = optionsCsv,
                                onOptionsCsvChange = { raw ->
                                    optionsCsv = raw
                                    val parsed = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                    updateThis(col.copy(options = parsed))
                                },
                                minNumber = col.minNumber,
                                onMinNumberChange = { updateThis(col.copy(minNumber = it)) },
                                maxNumber = col.maxNumber,
                                onMaxNumberChange = { updateThis(col.copy(maxNumber = it)) },
                                minLength = col.minLength,
                                onMinLengthChange = { updateThis(col.copy(minLength = it)) },
                                maxLength = col.maxLength,
                                onMaxLengthChange = { updateThis(col.copy(maxLength = it)) },
                                customRegex = col.customRegex,
                                onCustomRegexChange = { updateThis(col.copy(customRegex = it)) },
                                required = col.required,
                                onRequiredChange = { updateThis(col.copy(required = it)) },
                                customErrorMsg = col.customErrorMsg,
                                onCustomErrorMsgChange = { updateThis(col.copy(customErrorMsg = it)) },
                                title = "",
                                testTagPrefix = "cust_xcol_dtype_${col.id}"
                            )
                        }

                        ExpandableEditorToggle(
                            title = "Conditioning Rules (${col.conditionalRules.size})",
                            summary = if (col.conditionalRules.isEmpty()) "Tap to add IF / ELSE IF dynamic value rules" else "${col.conditionalRules.size} rule(s) active",
                            expanded = showConditions,
                            onToggle = { showConditions = !showConditions },
                            modifier = Modifier.testTag("cust_xcol_toggle_cond_${col.id}")
                        )
                        if (showConditions) {
                            ConditioningRulesSection(
                                rules = col.conditionalRules,
                                onUpdateRules = { updateThis(col.copy(conditionalRules = it)) },
                                defaultSource = defaultSource,
                                defaultColumn = col.id,
                                customTokens = customTokens,
                                tokenContext = tokenContext,
                                title = "",
                                description = "Match hone par extra column ki value automatically badal jayegi (pehla matching rule jeetta hai).",
                                testTagPrefix = "cust_xcol_cond_${col.id}"
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { (col, uses) ->
        ConfirmActionDialog(
            title = "Column hatayein?",
            message = "\"${col.label}\" yahan use ho raha hai:\n• ${uses.joinToString("\n• ")}\nPhir bhi hatana hai?",
            confirmLabel = "Hatao",
            isDestructive = true,
            onConfirm = {
                pendingDelete = null
                onUpdateColumns(target, columns.filterNot { it.id == col.id })
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
internal fun FieldPickerButton(
    label: String,
    selectedKey: String,
    options: List<ExtraAndHighlightEngine.FieldOption>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    val currentLabel = options.firstOrNull { it.key.equals(selectedKey, ignoreCase = true) }?.label
        ?: selectedKey.ifBlank { "Select..." }
    Column(modifier = modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "$label: $currentLabel",
                fontSize = 11.5.sp,
                maxLines = 1
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text("${opt.label} (${opt.key})", fontSize = 12.sp) },
                    onClick = {
                        open = false
                        onSelect(opt.key)
                    }
                )
            }
        }
    }
}
