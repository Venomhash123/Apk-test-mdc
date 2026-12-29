package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.ValidationFeedback
import com.example.core.engine.validateRemarkTemplate
import com.example.core.model.CustomTokenConfig
import com.example.core.model.RemarkCustomPlaceholder
import com.example.core.model.RemarkCustomRule
import com.example.core.model.RemarksTemplateConfig
import com.example.ui.theme.LocalToolkitColors

private val RULE_TYPES = listOf("TR", "BD", "TRBD", "SD", "RO", "OP", "FR", "JB")
private val RULE_SIDES = listOf("D", "T")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemarksCustomRulesSection(
    templates: RemarksTemplateConfig,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    onUpdate: (RemarksTemplateConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    var expandedRuleId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteRule by remember { mutableStateOf<Pair<RemarkCustomRule, List<String>>?>(null) }
    var pendingDeletePlaceholder by remember { mutableStateOf<Triple<Int, RemarkCustomPlaceholder, List<String>>?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Custom Conditional Rules (${templates.customRules.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Upar se neeche pehla matching rule jeetega",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = {
                    val id = "rr-${System.currentTimeMillis()}"
                    val newRule = RemarkCustomRule(
                        id = id,
                        name = "Rule ${templates.customRules.size + 1}",
                        enabled = true,
                        template = "{range} trip"
                    )
                    onUpdate(templates.copy(customRules = templates.customRules + newRule))
                    expandedRuleId = id
                },
                modifier = Modifier.testTag("cust_rt_add_rule")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Rule", fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
            }
        }

        templates.customRules.forEachIndexed { idx, rule ->
            val expanded = expandedRuleId == rule.id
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedRuleId = if (expanded) null else rule.id },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. ${rule.name.ifBlank { "Rule" }}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val summary = buildList {
                                if (rule.kvList.isNotEmpty()) add("kV: ${rule.kvList.joinToString("/")}")
                                if (rule.types.isNotEmpty()) add("Type: ${rule.types.joinToString("/")}")
                                if (rule.flags.isNotEmpty()) add("Flag: ${rule.flags.joinToString("/")}")
                                if (rule.sides.isNotEmpty()) add("Side: ${rule.sides.joinToString("/")}")
                                if (rule.cbList.isNotEmpty()) add("CB: ${rule.cbList.joinToString(",")}")
                                if (rule.minMinutes > 0 || rule.maxMinutes > 0) {
                                    add("${rule.minMinutes}–${if (rule.maxMinutes > 0) "${rule.maxMinutes}m" else "∞"}")
                                }
                                if (rule.mergeMode.isNotBlank()) add(rule.mergeMode)
                            }.joinToString(" · ").ifEmpty { "Sab kV & events pe match" }
                            Text(summary, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { en ->
                                val next = templates.customRules.toMutableList()
                                next[idx] = rule.copy(enabled = en)
                                onUpdate(templates.copy(customRules = next))
                            }
                        )
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    val next = templates.customRules.toMutableList()
                                    val item = next.removeAt(idx)
                                    next.add(idx - 1, item)
                                    onUpdate(templates.copy(customRules = next))
                                }
                            },
                            enabled = idx > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                if (idx < templates.customRules.lastIndex) {
                                    val next = templates.customRules.toMutableList()
                                    val item = next.removeAt(idx)
                                    next.add(idx + 1, item)
                                    onUpdate(templates.copy(customRules = next))
                                }
                            },
                            enabled = idx < templates.customRules.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                val usages = HealthInspector.findRemarkRuleUsages(rule)
                                pendingDeleteRule = rule to usages
                            }
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete rule", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        }
                    }

                    if (expanded) {
                        val ruleErrors = remember(rule.template, templates.customPlaceholders, customTokens, tokenContext) {
                            buildList {
                                if (rule.template.isBlank()) add("Template khali hai — is rule se koi text nahi banega.")
                                addAll(validateRemarkTemplate(rule.template, templates, customTokens, tokenContext).map { it.reason })
                            }
                        }
                        LivePreviewFeedbackCard(
                            feedback = ValidationFeedback(
                                previewText = rule.template.ifBlank { "(Khali)" },
                                isSuccess = ruleErrors.isEmpty(),
                                errors = ruleErrors
                            ),
                            title = "Rule Template Check"
                        )
                        OutlinedTextField(
                            value = rule.name,
                            onValueChange = { v ->
                                val next = templates.customRules.toMutableList()
                                next[idx] = rule.copy(name = v)
                                onUpdate(templates.copy(customRules = next))
                            },
                            label = { Text("Rule name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Types (khali = sab)", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            RULE_TYPES.forEach { t ->
                                val sel = rule.types.any { it.equals(t, ignoreCase = true) }
                                FilterChip(
                                    selected = sel,
                                    onClick = {
                                        val nextTypes = if (sel) rule.types.filterNot { it.equals(t, ignoreCase = true) } else rule.types + t
                                        val next = templates.customRules.toMutableList()
                                        next[idx] = rule.copy(types = nextTypes)
                                        onUpdate(templates.copy(customRules = next))
                                    },
                                    label = { Text(t, fontSize = 10.sp) }
                                )
                            }
                        }
                        Text("Sides (khali = sab)", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RULE_SIDES.forEach { sd ->
                                val sel = rule.sides.any { it.equals(sd, ignoreCase = true) }
                                FilterChip(
                                    selected = sel,
                                    onClick = {
                                        val nextSides = if (sel) rule.sides.filterNot { it.equals(sd, ignoreCase = true) } else rule.sides + sd
                                        val next = templates.customRules.toMutableList()
                                        next[idx] = rule.copy(sides = nextSides)
                                        onUpdate(templates.copy(customRules = next))
                                    },
                                    label = { Text(sd, fontSize = 10.sp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = rule.flags.joinToString(","),
                                onValueChange = { raw ->
                                    val list = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                    val next = templates.customRules.toMutableList()
                                    next[idx] = rule.copy(flags = list)
                                    onUpdate(templates.copy(customRules = next))
                                },
                                label = { Text("Flags (oc,ef)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = rule.cbList.joinToString(","),
                                onValueChange = { raw ->
                                    val list = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                    val next = templates.customRules.toMutableList()
                                    next[idx] = rule.copy(cbList = list)
                                    onUpdate(templates.copy(customRules = next))
                                },
                                label = { Text("CB list (1,2)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text("kV Levels (khali = sab kV: 132, 33, 11...)", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("132", "33", "11", "220").forEach { kv ->
                                val sel = rule.kvList.any { it.equals(kv, ignoreCase = true) }
                                FilterChip(
                                    selected = sel,
                                    onClick = {
                                        val nextKvs = if (sel) rule.kvList.filterNot { it.equals(kv, ignoreCase = true) } else rule.kvList + kv
                                        val next = templates.customRules.toMutableList()
                                        next[idx] = rule.copy(kvList = nextKvs)
                                        onUpdate(templates.copy(customRules = next))
                                    },
                                    label = { Text("$kv kV", fontSize = 10.sp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = if (rule.minMinutes <= 0) "" else rule.minMinutes.toString(),
                                onValueChange = { raw ->
                                    val m = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                                    val next = templates.customRules.toMutableList()
                                    next[idx] = rule.copy(minMinutes = m)
                                    onUpdate(templates.copy(customRules = next))
                                },
                                label = { Text("Min min (0=any)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = if (rule.maxMinutes <= 0) "" else rule.maxMinutes.toString(),
                                onValueChange = { raw ->
                                    val m = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                                    val next = templates.customRules.toMutableList()
                                    next[idx] = rule.copy(maxMinutes = m)
                                    onUpdate(templates.copy(customRules = next))
                                },
                                label = { Text("Max min (0=any)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text("TR+BD Merge Mode", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("" to "Default", "MERGE" to "Force Merge", "SEPARATE" to "Keep Separate").forEach { (modeKey, modeLbl) ->
                                FilterChip(
                                    selected = rule.mergeMode.equals(modeKey, ignoreCase = true),
                                    onClick = {
                                        val next = templates.customRules.toMutableList()
                                        next[idx] = rule.copy(mergeMode = modeKey)
                                        onUpdate(templates.copy(customRules = next))
                                    },
                                    label = { Text(modeLbl, fontSize = 10.sp) }
                                )
                            }
                        }
                        var ruleTplField by remember(rule.id) {
                            mutableStateOf(TextFieldValue(rule.template, TextRange(rule.template.length)))
                        }
                        val syncedRuleTplField = syncTextFieldValue(ruleTplField, rule.template)
                        if (syncedRuleTplField !== ruleTplField) {
                            ruleTplField = syncedRuleTplField
                        }
                        OutlinedTextField(
                            value = ruleTplField,
                            onValueChange = { fv ->
                                ruleTplField = fv
                                if (fv.text != rule.template) {
                                    val next = templates.customRules.toMutableList()
                                    next[idx] = rule.copy(template = fv.text)
                                    onUpdate(templates.copy(customRules = next))
                                }
                            },
                            label = { Text("Result template") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (tokenContext != null && customTokens.isNotEmpty()) {
                            InsertTokenButton(
                                tokens = customTokens,
                                tokenContext = tokenContext,
                                disallowReasonRemarks = true,
                                onInsert = { ref ->
                                    val inserted = insertTextAtCursor(ruleTplField, ref)
                                    ruleTplField = inserted
                                    val next = templates.customRules.toMutableList()
                                    next[idx] = rule.copy(template = inserted.text)
                                    onUpdate(templates.copy(customRules = next))
                                }
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Custom Placeholders (${templates.customPlaceholders.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Button(
                onClick = {
                    val next = templates.customPlaceholders + RemarkCustomPlaceholder(
                        key = "tag${templates.customPlaceholders.size + 1}",
                        value = ""
                    )
                    onUpdate(templates.copy(customPlaceholders = next))
                },
                modifier = Modifier.testTag("cust_rt_add_placeholder")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Add", fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
            }
        }

        templates.customPlaceholders.forEachIndexed { idx, ph ->
            val reservedSrc = com.example.core.engine.TokenEngine.findReservedBuiltInSource(ph.key)
            val collidesCustom = ph.key.isNotBlank() && customTokens.any { it.key.trim().equals(ph.key.trim(), ignoreCase = true) }
            val isDupPlaceholder = ph.key.isNotBlank() && templates.customPlaceholders.withIndex().any { (otherIdx, other) ->
                otherIdx != idx && other.key.trim().equals(ph.key.trim(), ignoreCase = true)
            }
            val keyConflict = when {
                reservedSrc != null -> "Reserved in $reservedSrc"
                isDupPlaceholder -> "Duplicate in Custom Placeholders"
                collidesCustom -> "Used in Custom Tokens"
                else -> null
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = ph.key,
                        onValueChange = { k ->
                            val next = templates.customPlaceholders.toMutableList()
                            next[idx] = ph.copy(key = k)
                            onUpdate(templates.copy(customPlaceholders = next))
                        },
                        label = { Text("Key") },
                        isError = keyConflict != null,
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    OutlinedTextField(
                        value = ph.value,
                        onValueChange = { v ->
                            val next = templates.customPlaceholders.toMutableList()
                            next[idx] = ph.copy(value = v)
                            onUpdate(templates.copy(customPlaceholders = next))
                        },
                        label = { Text("Value") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                IconButton(
                    onClick = {
                        val usages = HealthInspector.findPlaceholderUsages(ph.key, templates)
                        pendingDeletePlaceholder = Triple(idx, ph, usages)
                    }
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete placeholder", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                }
                }
                if (keyConflict != null) {
                    Text(
                        text = "{${ph.key}} pehle se maujood hai ($keyConflict) — alag unique naam rakhein.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    pendingDeleteRule?.let { (rule, usages) ->
        val msg = if (usages.isEmpty()) {
            "Remark rule \"${rule.name}\" ko delete karein?"
        } else {
            "\"${rule.name}\" abhi set hai:\n• ${usages.joinToString("\n• ")}\nPhir bhi delete karein?"
        }
        ConfirmActionDialog(
            title = "Remark rule delete karein?",
            message = msg,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeleteRule = null
                onUpdate(templates.copy(customRules = templates.customRules.filterNot { it.id == rule.id }))
                if (expandedRuleId == rule.id) expandedRuleId = null
            },
            onDismiss = { pendingDeleteRule = null }
        )
    }

    pendingDeletePlaceholder?.let { (idx, ph, usages) ->
        val msg = if (usages.isEmpty()) {
            "Custom placeholder {${ph.key}} ko delete karein?"
        } else {
            "{${ph.key}} in jagah use ho raha hai:\n• ${usages.joinToString("\n• ")}\nDelete karne par wahan unknown placeholder error aayega. Phir bhi delete karein?"
        }
        ConfirmActionDialog(
            title = "Placeholder delete karein?",
            message = msg,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeletePlaceholder = null
                if (idx in templates.customPlaceholders.indices) {
                    val next = templates.customPlaceholders.toMutableList()
                    next.removeAt(idx)
                    onUpdate(templates.copy(customPlaceholders = next))
                }
            },
            onDismiss = { pendingDeletePlaceholder = null }
        )
    }
}
