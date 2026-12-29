package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.FormulaEngine
import com.example.core.engine.formatRangeToken
import com.example.core.model.EngineRulesConfig
import com.example.core.model.RegisterSubColMode
import com.example.core.model.RegisterSubColRule
import com.example.core.model.Report33FieldMode
import com.example.core.model.Report33FieldRule
import com.example.core.model.TokenFormat
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

private val FORMULA_QUICK_CHIPS = listOf(
    "+", "-", "*", "/", "%", "(", ")",
    "IF(", "MIN(", "MAX(", "AVG(", "SUM(", "ABS(",
    "ROUND(", "FLOOR(", "CEIL(", "CLAMP(", "DUR(", "HHMM(", "DOT(", "COALESCE(", "CONCAT("
)

private val REGISTER_EVENT_TYPES = listOf("TR", "BD", "TRBD", "SD", "RO", "OP", "FR")

private val REGISTER_VAR_HINTS =
    "Variables: dayMinutes, outageAll, outageNoRo, tripMins, bdMins, sdMins, roMins, feedMins, tripSe, tripTak, tripDur, tripFlag, bdSe, bdTak, bdDur, bdReason, sdSe, sdTak, sdDur, sdReason, roSe, roTak, roDur, roType, roReason, side (कारण), evRemark (Col G), cbNo, feederName, kv"

private val REMARK_SEP_CHIPS = listOf(" - ", ", ", " / ", " | ", " · ", " ")

private val REPORT33_VAR_HINTS =
    "Variables: dayMinutes, supplyMins, outageMins, ownMins, feedMins, jackMins, scheduledSupply, actualSupply, compensated, reason, remarks, cbNo, feederName, kv"

@Composable
fun EngineWorkingAndRangeSection(
    engineRules: EngineRulesConfig,
    onUpdate: (EngineRulesConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalToolkitColors.current
    val rf = engineRules.rangeFormat
    val previewBoth = remember(rf) {
        formatRangeToken("05:00", "06:30", 300, 390, engineRules)
    }
    val previewOnlySe = remember(rf) {
        formatRangeToken("05:00", "", 300, 300, engineRules)
    }
    val previewOnlyTak = remember(rf) {
        formatRangeToken("", "06:30", 0, 390, engineRules)
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Core Engine Working Rules",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = { onUpdate(EngineRulesConfig()) },
                    modifier = Modifier.testTag("engine_rules_reset_all")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset engine rules", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Defaults", fontSize = 11.5.sp)
                }
            }
        }

        item {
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
                        text = "{range} Token Format Control",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = rf.template,
                        onValueChange = { onUpdate(engineRules.copy(rangeFormat = rf.copy(template = it))) },
                        label = { Text("Both times template ({se}, {tak}, {dur})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("range_template_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rf.onlySeTemplate,
                            onValueChange = { onUpdate(engineRules.copy(rangeFormat = rf.copy(onlySeTemplate = it))) },
                            label = { Text("Only {se}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("range_only_se_input")
                        )
                        OutlinedTextField(
                            value = rf.onlyTakTemplate,
                            onValueChange = { onUpdate(engineRules.copy(rangeFormat = rf.copy(onlyTakTemplate = it))) },
                            label = { Text("Only {tak}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("range_only_tak_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rf.emptyText,
                            onValueChange = { onUpdate(engineRules.copy(rangeFormat = rf.copy(emptyText = it))) },
                            label = { Text("Empty text") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("range_empty_input")
                        )
                        OutlinedTextField(
                            value = rf.durationTemplate,
                            onValueChange = { onUpdate(engineRules.copy(rangeFormat = rf.copy(durationTemplate = it))) },
                            label = { Text("Duration suffix") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("range_dur_tpl_input")
                        )
                    }
                    EngineSwitchRow(
                        label = "Range me duration jodein ({dur})",
                        checked = rf.showDuration,
                        onCheckedChange = { onUpdate(engineRules.copy(rangeFormat = rf.copy(showDuration = it))) },
                        tag = "range_show_dur_switch"
                    )
                    Text("Live {range} Preview:", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    UniversalMonospaceBox(
                        text = "05:00→06:30: \"$previewBoth\"\nOnly Se: \"$previewOnlySe\"  |  Only Tak: \"$previewOnlyTak\"",
                        minHeight = 36.dp,
                        maxHeight = 120.dp,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        containerColor = MaterialTheme.colorScheme.surface,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        cornerRadius = 8.dp
                    )
                }
            }
        }

        item {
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
                    Text("Time & Supply Engine Settings", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = engineRules.dayMinutes.toString(),
                            onValueChange = { raw ->
                                val v = raw.filter { it.isDigit() }.toIntOrNull()?.coerceIn(60, 2880) ?: return@OutlinedTextField
                                onUpdate(engineRules.copy(dayMinutes = v))
                            },
                            label = { Text("Day minutes") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("engine_day_minutes")
                        )
                        OutlinedTextField(
                            value = engineRules.defaultScheduledSupply,
                            onValueChange = { onUpdate(engineRules.copy(defaultScheduledSupply = it)) },
                            label = { Text("Default Sched (hr)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("engine_default_sched")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = engineRules.supplyMinClamp.toString(),
                            onValueChange = { raw ->
                                val v = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                                onUpdate(engineRules.copy(supplyMinClamp = v))
                            },
                            label = { Text("Supply min (m)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("engine_supply_min")
                        )
                        OutlinedTextField(
                            value = engineRules.supplyMaxClamp.toString(),
                            onValueChange = { raw ->
                                val v = raw.filter { it.isDigit() }.toIntOrNull() ?: 1440
                                onUpdate(engineRules.copy(supplyMaxClamp = v))
                            },
                            label = { Text("Supply max (m)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("engine_supply_max")
                        )
                        OutlinedTextField(
                            value = engineRules.nilLabel,
                            onValueChange = { onUpdate(engineRules.copy(nilLabel = it)) },
                            label = { Text("NIL label") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("engine_nil_label")
                        )
                    }
                    OutlinedTextField(
                        value = engineRules.distReasonLabel,
                        onValueChange = { onUpdate(engineRules.copy(distReasonLabel = it)) },
                        label = { Text("33kV Distribution Reason label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("engine_dist_label")
                    )
                    OutlinedTextField(
                        value = engineRules.transReasonLabel,
                        onValueChange = { onUpdate(engineRules.copy(transReasonLabel = it)) },
                        label = { Text("33kV Transmission Reason label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("engine_trans_label")
                    )
                    OutlinedTextField(
                        value = engineRules.bothReasonLabel,
                        onValueChange = { onUpdate(engineRules.copy(bothReasonLabel = it)) },
                        label = { Text("33kV Both Reason label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("engine_both_label")
                    )

                    HorizontalDivider(color = extra.gridBorder)

                    EngineSwitchRow("Midnight rollover allow (Tak < Se)", engineRules.midnightRollover, { onUpdate(engineRules.copy(midnightRollover = it)) }, "engine_midnight_rollover")
                    EngineSwitchRow("Se me 24:00 allow karein", engineRules.allowSe2400, { onUpdate(engineRules.copy(allowSe2400 = it)) }, "engine_allow_se_2400")
                    EngineSwitchRow("Tak 00:00 ko 24:00 maanein", engineRules.treatTak0000As2400, { onUpdate(engineRules.copy(treatTak0000As2400 = it)) }, "engine_tak_0000_2400")
                    EngineSwitchRow("Useful supply me Rostering ghatayein", engineRules.includeRosterInUsefulSupply, { onUpdate(engineRules.copy(includeRosterInUsefulSupply = it)) }, "engine_ro_useful_supply")
                    EngineSwitchRow("Jack Bus events fed feeders pe apply karein", engineRules.jackBusUsesFeedEvents, { onUpdate(engineRules.copy(jackBusUsesFeedEvents = it)) }, "engine_jb_feed_events")
                    EngineSwitchRow("33kV report me JB events shaamil karein", engineRules.includeJbEventsIn33Kv, { onUpdate(engineRules.copy(includeJbEventsIn33Kv = it)) }, "engine_jb_33kv")
                    EngineSwitchRow("33kV remarks me TR + BD merge karein", engineRules.mergeTrBdIn33Kv, { onUpdate(engineRules.copy(mergeTrBdIn33Kv = it)) }, "engine_merge_tr_bd")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegisterCalcRulesSection(
    engineRules: EngineRulesConfig,
    onUpdate: (EngineRulesConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalToolkitColors.current
    var expandedKey by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        item {
            Text(
                text = "Register Sub-Column Calculation Rules (${engineRules.registerSubColumnRules.count { it.value.isCustomized }} custom)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = REGISTER_VAR_HINTS,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        items(EngineRulesConfig.REGISTER_SUB_COLUMNS, key = { it.first }) { (colKey, colLabel) ->
            val rule = engineRules.registerSubColumnRules[colKey] ?: RegisterSubColRule(key = colKey)
            val isExpanded = expandedKey == colKey
            val isCustom = rule.isCustomized
            val isReasonCol = colKey in EngineRulesConfig.REASON_SUB_COLUMNS
            val defaultDesc = remember(colKey, engineRules, rule.attachRemark, rule.remarkSeparator) {
                EngineRulesConfig.defaultRegisterSubColDescription(colKey, engineRules, rule)
            }
            val formulaErr = remember(rule.mode, rule.formula) {
                if (rule.mode == RegisterSubColMode.FORMULA) FormulaEngine.validate(rule.formula) else null
            }

            fun saveSubRule(updated: RegisterSubColRule) {
                val map = engineRules.registerSubColumnRules.toMutableMap()
                if (!updated.isCustomized) map.remove(colKey) else map[colKey] = updated
                onUpdate(engineRules.copy(registerSubColumnRules = map))
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isCustom) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (formulaErr != null) MaterialTheme.colorScheme.error else if (isCustom) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(colLabel, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(
                                text = buildString {
                                    append("$colKey · ${rule.mode.label}")
                                    if (rule.attachRemark && isReasonCol) append(" + Remark")
                                },
                                fontFamily = JetBrainsMonoFont,
                                fontSize = 10.sp,
                                color = if (isCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (rule.mode == RegisterSubColMode.DEFAULT) {
                                    "Default: $defaultDesc"
                                } else {
                                    "Custom active (Default: $defaultDesc)"
                                },
                                fontSize = 9.5.sp,
                                lineHeight = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        if (formulaErr != null) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = "Formula error", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        } else if (isCustom) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Custom rule active", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { expandedKey = if (isExpanded) null else colKey },
                            modifier = Modifier.testTag("reg_calc_toggle_$colKey")
                        ) {
                            Icon(
                                if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse $colKey" else "Expand $colKey"
                            )
                        }
                    }

                    if (isExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                RegisterSubColMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = rule.mode == mode,
                                        onClick = { saveSubRule(rule.copy(mode = mode)) },
                                        label = { Text(mode.raw, fontSize = 10.sp, fontFamily = JetBrainsMonoFont) },
                                        modifier = Modifier.testTag("reg_calc_mode_${colKey}_${mode.raw}")
                                    )
                                }
                            }

                            when (rule.mode) {
                                RegisterSubColMode.DEFAULT -> {
                                    DefaultRuleInfoBox(
                                        title = "Current Default Rule ($colKey)",
                                        description = defaultDesc
                                    )
                                }
                                RegisterSubColMode.FORMULA -> {
                                    DefaultRuleInfoBox(
                                        title = "Built-in Default Reference ($colKey)",
                                        description = defaultDesc
                                    )
                                    OutlinedTextField(
                                        value = rule.formula,
                                        onValueChange = { saveSubRule(rule.copy(formula = it)) },
                                        label = { Text("Formula (e.g. dayMinutes - outageAll)") },
                                        isError = formulaErr != null,
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth().testTag("reg_calc_formula_$colKey")
                                    )
                                    FormulaStatusLine(formulaErr)
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FORMULA_QUICK_CHIPS.forEach { chip ->
                                            FilterChip(
                                                selected = false,
                                                onClick = { saveSubRule(rule.copy(formula = rule.formula + chip)) },
                                                label = { Text(chip, fontFamily = JetBrainsMonoFont, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    FormatPickerRow(rule.format) { saveSubRule(rule.copy(format = it)) }
                                }
                                RegisterSubColMode.EVENT_FIELD -> {
                                    DefaultRuleInfoBox(
                                        title = "Built-in Default Reference ($colKey)",
                                        description = defaultDesc
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        EngineRulesConfig.EVENT_FIELD_OPTIONS.forEach { (fKey, fLabel) ->
                                            FilterChip(
                                                selected = rule.field.equals(fKey, ignoreCase = true),
                                                onClick = { saveSubRule(rule.copy(field = fKey)) },
                                                label = { Text(fLabel, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    FormatPickerRow(rule.format) { saveSubRule(rule.copy(format = it)) }
                                }
                                RegisterSubColMode.STATIC -> {
                                    DefaultRuleInfoBox(
                                        title = "Built-in Default Reference ($colKey)",
                                        description = defaultDesc
                                    )
                                    OutlinedTextField(
                                        value = rule.staticValue,
                                        onValueChange = { saveSubRule(rule.copy(staticValue = it)) },
                                        label = { Text("Static text / value") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("reg_calc_static_$colKey")
                                    )
                                }
                                RegisterSubColMode.SUM_TYPES, RegisterSubColMode.SUBTRACT_FROM_DAY -> {
                                    DefaultRuleInfoBox(
                                        title = "Built-in Default Reference ($colKey)",
                                        description = defaultDesc
                                    )
                                    Text("Include Types:", fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                                    TypeMultiChips(rule.types) { saveSubRule(rule.copy(types = it)) }
                                    FormatPickerRow(rule.format) { saveSubRule(rule.copy(format = it)) }
                                }
                                RegisterSubColMode.SUBTRACT_TYPES -> {
                                    DefaultRuleInfoBox(
                                        title = "Built-in Default Reference ($colKey)",
                                        description = defaultDesc
                                    )
                                    Text("Group A Types (Add):", fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                                    TypeMultiChips(rule.types) { saveSubRule(rule.copy(types = it)) }
                                    Text("Group B Types (Subtract):", fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                                    TypeMultiChips(rule.subtractTypes) { saveSubRule(rule.copy(subtractTypes = it)) }
                                    FormatPickerRow(rule.format) { saveSubRule(rule.copy(format = it)) }
                                }
                            }

                            if (isReasonCol) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, if (rule.attachRemark) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else extra.gridBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        EngineSwitchRow(
                                            label = "Events Remark (Col G) is 'कारण' ke saath attach karein",
                                            checked = rule.attachRemark,
                                            onCheckedChange = { saveSubRule(rule.copy(attachRemark = it)) },
                                            tag = "reg_calc_attach_remark_$colKey"
                                        )
                                        if (rule.attachRemark) {
                                            OutlinedTextField(
                                                value = rule.remarkSeparator,
                                                onValueChange = { saveSubRule(rule.copy(remarkSeparator = it)) },
                                                label = { Text("Separator (beech ka chinh)") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("reg_calc_remark_sep_$colKey")
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                REMARK_SEP_CHIPS.forEach { sep ->
                                                    val label = when (sep) {
                                                        " " -> "Space"
                                                        else -> "\"$sep\""
                                                    }
                                                    FilterChip(
                                                        selected = rule.remarkSeparator == sep,
                                                        onClick = { saveSubRule(rule.copy(remarkSeparator = sep)) },
                                                        label = { Text(label, fontFamily = JetBrainsMonoFont, fontSize = 10.sp) }
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "Preview: D${rule.remarkSeparator}Jumper cut  (agar Remark khali ho to sirf 'D' dikhega)",
                                                fontSize = 9.5.sp,
                                                fontFamily = JetBrainsMonoFont,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Text(
                                                text = "Abhi sirf Events Col F 'कारण (Reason)' aa raha hai. Extra jaankari jodne ke liye upar switch ON karein.",
                                                fontSize = 9.5.sp,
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
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Report33CalcRulesSection(
    engineRules: EngineRulesConfig,
    onUpdate: (EngineRulesConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalToolkitColors.current
    var expandedKey by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        item {
            Text(
                text = "33 kV Report Calculation Rules (${engineRules.report33FieldRules.count { it.value.mode != Report33FieldMode.DEFAULT }} custom)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = REPORT33_VAR_HINTS,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        items(EngineRulesConfig.REPORT33_CALC_FIELDS, key = { it.first }) { (fKey, fLabel) ->
            val rule = engineRules.report33FieldRules[fKey] ?: Report33FieldRule(key = fKey)
            val isExpanded = expandedKey == fKey
            val isCustom = rule.mode != Report33FieldMode.DEFAULT
            val defaultDesc = remember(fKey, engineRules) {
                EngineRulesConfig.defaultReport33FieldDescription(fKey, engineRules)
            }
            val formulaErr = remember(rule.mode, rule.formula) {
                if (rule.mode == Report33FieldMode.FORMULA) FormulaEngine.validate(rule.formula) else null
            }

            fun saveFieldRule(updated: Report33FieldRule) {
                val map = engineRules.report33FieldRules.toMutableMap()
                if (updated.mode == Report33FieldMode.DEFAULT) map.remove(fKey) else map[fKey] = updated
                onUpdate(engineRules.copy(report33FieldRules = map))
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isCustom) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (formulaErr != null) MaterialTheme.colorScheme.error else if (isCustom) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fLabel, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(
                                text = "$fKey · ${rule.mode.label}",
                                fontFamily = JetBrainsMonoFont,
                                fontSize = 10.sp,
                                color = if (isCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (rule.mode == Report33FieldMode.DEFAULT) {
                                    "Default: $defaultDesc"
                                } else {
                                    "Custom active (Default: $defaultDesc)"
                                },
                                fontSize = 9.5.sp,
                                lineHeight = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        if (formulaErr != null) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = "Formula error", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        } else if (isCustom) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Custom rule active", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { expandedKey = if (isExpanded) null else fKey },
                            modifier = Modifier.testTag("r33_calc_toggle_$fKey")
                        ) {
                            Icon(
                                if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse $fKey" else "Expand $fKey"
                            )
                        }
                    }

                    if (isExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Report33FieldMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = rule.mode == mode,
                                        onClick = { saveFieldRule(rule.copy(mode = mode)) },
                                        label = { Text(mode.raw, fontSize = 10.sp, fontFamily = JetBrainsMonoFont) },
                                        modifier = Modifier.testTag("r33_calc_mode_${fKey}_${mode.raw}")
                                    )
                                }
                            }
                            when (rule.mode) {
                                Report33FieldMode.DEFAULT -> {
                                    DefaultRuleInfoBox(
                                        title = "Current Default Rule ($fKey)",
                                        description = defaultDesc
                                    )
                                }
                                Report33FieldMode.FORMULA -> {
                                    DefaultRuleInfoBox(
                                        title = "Built-in Default Reference ($fKey)",
                                        description = defaultDesc
                                    )
                                    OutlinedTextField(
                                        value = rule.formula,
                                        onValueChange = { saveFieldRule(rule.copy(formula = it)) },
                                        label = { Text("Formula (e.g. CLAMP(dayMinutes - outageMins, 0, dayMinutes))") },
                                        isError = formulaErr != null,
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth().testTag("r33_calc_formula_$fKey")
                                    )
                                    FormulaStatusLine(formulaErr)
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FORMULA_QUICK_CHIPS.forEach { chip ->
                                            FilterChip(
                                                selected = false,
                                                onClick = { saveFieldRule(rule.copy(formula = rule.formula + chip)) },
                                                label = { Text(chip, fontFamily = JetBrainsMonoFont, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    FormatPickerRow(rule.format) { saveFieldRule(rule.copy(format = it)) }
                                }
                                Report33FieldMode.STATIC -> {
                                    DefaultRuleInfoBox(
                                        title = "Built-in Default Reference ($fKey)",
                                        description = defaultDesc
                                    )
                                    OutlinedTextField(
                                        value = rule.staticValue,
                                        onValueChange = { saveFieldRule(rule.copy(staticValue = it)) },
                                        label = { Text("Static text / value") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("r33_calc_static_$fKey")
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

@Composable
private fun EngineSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 11.5.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
    }
}

@Composable
private fun DefaultRuleInfoBox(
    title: String,
    description: String
) {
    val extra = LocalToolkitColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extra.gridBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = description,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun FormulaStatusLine(error: String?) {
    if (error == null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            Text("Formula syntax valid", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
            Text(error, fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeMultiChips(selected: List<String>, onChange: (List<String>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        REGISTER_EVENT_TYPES.forEach { t ->
            val on = selected.any { it.equals(t, ignoreCase = true) }
            FilterChip(
                selected = on,
                onClick = {
                    val next = if (on) selected.filterNot { it.equals(t, ignoreCase = true) } else selected + t
                    onChange(next)
                },
                label = { Text(t, fontFamily = JetBrainsMonoFont, fontSize = 10.sp) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormatPickerRow(selected: TokenFormat, onChange: (TokenFormat) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Format:", fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TokenFormat.entries.forEach { fmt ->
                FilterChip(
                    selected = selected == fmt,
                    onClick = { onChange(fmt) },
                    label = { Text(fmt.raw, fontFamily = JetBrainsMonoFont, fontSize = 10.sp) }
                )
            }
        }
    }
}
