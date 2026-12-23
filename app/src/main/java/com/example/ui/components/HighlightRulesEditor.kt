package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.ExtraAndHighlightEngine
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.ExtraTarget
import com.example.core.model.FeederRow
import com.example.core.model.HighlightColor
import com.example.core.model.HighlightCondition
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.Report33Row
import com.example.core.model.ValidatedEvent
import com.example.ui.theme.LocalToolkitColors

@Composable
fun highlightAccentColor(color: HighlightColor): Color {
    val extra = LocalToolkitColors.current
    return when (color) {
        HighlightColor.RED -> extra.errorAccent
        HighlightColor.AMBER -> extra.jackBusBadgeText
        HighlightColor.GREEN -> extra.validBadgeText
        HighlightColor.BLUE -> extra.activeNavAccent
    }
}

@Composable
fun highlightRowBgColor(color: HighlightColor): Color =
    highlightAccentColor(color).copy(alpha = 0.16f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HighlightRulesEditor(
    eventsRules: List<HighlightRuleConfig>,
    feedersRules: List<HighlightRuleConfig>,
    report33Rules: List<HighlightRuleConfig>,
    eventsExtraCols: List<ExtraColumnConfig>,
    feedersExtraCols: List<ExtraColumnConfig>,
    report33ExtraCols: List<ExtraColumnConfig>,
    registerRules: List<HighlightRuleConfig> = emptyList(),
    registerBlocks: List<com.example.core.model.RegisterBlock> = emptyList(),
    customRegisterCols: List<com.example.core.model.CustomRegisterColumnConfig> = emptyList(),
    events: List<EventRow> = emptyList(),
    feeders: List<FeederRow> = emptyList(),
    validationById: Map<String, ValidatedEvent> = emptyMap(),
    report33Rows: List<Report33Row> = emptyList(),
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    onUpdateRules: (ExtraTarget, List<HighlightRuleConfig>) -> Unit
) {
    val extra = LocalToolkitColors.current
    var target by remember { mutableStateOf(ExtraTarget.EVENTS) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Pair<HighlightRuleConfig, List<String>>?>(null) }

    val rules = when (target) {
        ExtraTarget.EVENTS -> eventsRules
        ExtraTarget.FEEDERS -> feedersRules
        ExtraTarget.REGISTER -> registerRules
        ExtraTarget.REPORT33 -> report33Rules
    }
    val builtInFields = when (target) {
        ExtraTarget.EVENTS -> ExtraAndHighlightEngine.builtInFieldsForEvents()
        ExtraTarget.FEEDERS -> ExtraAndHighlightEngine.builtInFieldsForFeeders()
        ExtraTarget.REGISTER -> ExtraAndHighlightEngine.builtInFieldsForRegister()
        ExtraTarget.REPORT33 -> ExtraAndHighlightEngine.builtInFieldsForReport33()
    }
    val extraCols = when (target) {
        ExtraTarget.EVENTS -> eventsExtraCols
        ExtraTarget.FEEDERS -> feedersExtraCols
        ExtraTarget.REGISTER -> emptyList()
        ExtraTarget.REPORT33 -> report33ExtraCols
    }
    val fieldOptions = if (target == ExtraTarget.REGISTER) {
        builtInFields + customRegisterCols.map {
            ExtraAndHighlightEngine.FieldOption(it.id, it.header.ifBlank { it.id })
        }
    } else {
        ExtraAndHighlightEngine.allFields(builtInFields, extraCols)
    }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 140.dp),
        modifier = Modifier.fillMaxWidth(),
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
                    ExtraTarget.entries.forEach { t ->
                        FilterChip(
                            selected = target == t,
                            onClick = {
                                target = t
                                expandedId = null
                            },
                            label = { Text(t.label, fontSize = 11.5.sp) },
                            modifier = Modifier.testTag("cust_hl_target_${t.raw}")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${target.label} Highlight Rules (${rules.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        onClick = {
                            val id = "hr_${System.currentTimeMillis()}"
                            val next = HighlightRuleConfig(
                                id = id,
                                name = "Rule ${rules.size + 1}",
                                enabled = true,
                                join = HighlightJoin.AND,
                                conditions = listOf(
                                    HighlightCondition(
                                        field = fieldOptions.firstOrNull()?.key.orEmpty(),
                                        op = HighlightOp.EQ,
                                        value = ""
                                    )
                                ),
                                message = "",
                                color = HighlightColor.AMBER,
                                countAsError = false
                            )
                            onUpdateRules(target, rules + next)
                            expandedId = id
                        },
                        modifier = Modifier.testTag("cust_hl_add")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Add", fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                    }
                }
                Text(
                    text = "Built-in validation ke baad chalte hain. Kai message match hone par \" · \" se judte hain.",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (rules.isEmpty()) {
            item {
                Text(
                    text = "Abhi ${target.label} me koi highlight rule nahi hai. Add dabakar condition (field, = / not = / > / < / contains / empty) aur color chunein.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        itemsIndexed(rules, key = { _, r -> r.id }) { idx, rule ->
            val expanded = expandedId == rule.id
            val accent = highlightAccentColor(rule.color)

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (expanded) accent else extra.gridBorder),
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
                            .clickable { expandedId = if (expanded) null else rule.id },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.name.ifBlank { rule.id },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (rule.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = buildString {
                                    append(rule.color.label)
                                    append(" · ${rule.conditions.size} cond (${rule.join.raw})")
                                    if (target == ExtraTarget.EVENTS && rule.countAsError) append(" · Check error")
                                    if (!rule.enabled) append(" · Off")
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    val m = rules.toMutableList()
                                    val item = m.removeAt(idx)
                                    m.add(idx - 1, item)
                                    onUpdateRules(target, m)
                                }
                            },
                            enabled = idx > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                if (idx < rules.lastIndex) {
                                    val m = rules.toMutableList()
                                    val item = m.removeAt(idx)
                                    m.add(idx + 1, item)
                                    onUpdateRules(target, m)
                                }
                            },
                            enabled = idx < rules.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                val usages = HealthInspector.findHighlightRuleUsages(rule)
                                pendingDelete = rule to usages
                            }
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete rule",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (expanded) {
                        val hlFeedback = remember(
                            rule, target, extraCols, events, feeders, validationById, report33Rows, registerBlocks, customRegisterCols, customTokens, tokenContext
                        ) {
                            HealthInspector.previewHighlightRule(
                                rule = rule,
                                target = target,
                                extraCols = extraCols,
                                events = events,
                                feeders = feeders,
                                validationById = validationById,
                                report33Rows = report33Rows,
                                customTokens = customTokens,
                                tokenContext = tokenContext,
                                registerBlocks = registerBlocks,
                                customRegisterCols = customRegisterCols
                            )
                        }
                        LivePreviewFeedbackCard(
                            feedback = hlFeedback,
                            title = "Live Match Preview"
                        )
                        fun updateThis(newRule: HighlightRuleConfig) {
                            onUpdateRules(target, rules.map { if (it.id == rule.id) newRule else it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = rule.name,
                                onValueChange = { updateThis(rule.copy(name = it)) },
                                label = { Text("Rule naam") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("On", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { updateThis(rule.copy(enabled = it)) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = rule.message,
                            onValueChange = { updateThis(rule.copy(message = it)) },
                            label = { Text("Message (row par dikhane ke liye)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Color", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HighlightColor.entries.forEach { c ->
                                FilterChip(
                                    selected = rule.color == c,
                                    onClick = { updateThis(rule.copy(color = c)) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(highlightAccentColor(c))
                                        )
                                    },
                                    label = { Text(c.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        if (target == ExtraTarget.EVENTS) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Count as Check error", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "On karne par aisi row Register aur 33 kV report se bahar rahegi.",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = rule.countAsError,
                                    onCheckedChange = { updateThis(rule.copy(countAsError = it)) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Join:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HighlightJoin.entries.forEach { j ->
                                FilterChip(
                                    selected = rule.join == j,
                                    onClick = { updateThis(rule.copy(join = j)) },
                                    label = { Text(j.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        rule.conditions.forEachIndexed { cIdx, cond ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, extra.gridBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Condition ${cIdx + 1}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        if (rule.conditions.size > 1) {
                                            IconButton(
                                                onClick = {
                                                    val next = rule.conditions.toMutableList().apply { removeAt(cIdx) }
                                                    updateThis(rule.copy(conditions = next))
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Remove condition",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                    FieldPickerButton(
                                        label = "Field",
                                        selectedKey = cond.field,
                                        options = fieldOptions,
                                        onSelect = { newField ->
                                            val next = rule.conditions.toMutableList().apply {
                                                set(cIdx, cond.copy(field = newField))
                                            }
                                            updateThis(rule.copy(conditions = next))
                                        }
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        HighlightOp.entries.forEach { op ->
                                            FilterChip(
                                                selected = cond.op == op,
                                                onClick = {
                                                    val next = rule.conditions.toMutableList().apply {
                                                        set(cIdx, cond.copy(op = op))
                                                    }
                                                    updateThis(rule.copy(conditions = next))
                                                },
                                                label = { Text(op.label, fontSize = 10.5.sp) }
                                            )
                                        }
                                    }
                                    if (cond.op != HighlightOp.EMPTY && cond.op != HighlightOp.NOT_EMPTY) {
                                        val hint = highlightOpValueHint(cond.op)
                                        OutlinedTextField(
                                            value = cond.value,
                                            onValueChange = { newVal ->
                                                val next = rule.conditions.toMutableList().apply {
                                                    set(cIdx, cond.copy(value = newVal))
                                                }
                                                updateThis(rule.copy(conditions = next))
                                            },
                                            label = { Text(hint) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val added = HighlightCondition(
                                    field = fieldOptions.firstOrNull()?.key.orEmpty(),
                                    op = HighlightOp.EQ,
                                    value = ""
                                )
                                updateThis(rule.copy(conditions = rule.conditions + added))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Condition jodein", fontSize = 11.5.sp, modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { (rule, usages) ->
        val msg = if (usages.isEmpty()) {
            "Highlight rule \"${rule.name}\" ko delete karein?"
        } else {
            "\"${rule.name}\" abhi lagoo hai:\n• ${usages.joinToString("\n• ")}\nPhir bhi delete karein?"
        }
        ConfirmActionDialog(
            title = "Highlight rule delete karein?",
            message = msg,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDelete = null
                onUpdateRules(target, rules.filterNot { it.id == rule.id })
                if (expandedId == rule.id) expandedId = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}
