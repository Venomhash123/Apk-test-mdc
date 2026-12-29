package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import com.example.R
import com.example.core.config.DefaultConfig
import com.example.core.engine.HealthInspector
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.DropdownOptionItem
import com.example.core.model.EngineRulesConfig
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.ManualInputType
import com.example.core.model.RemarksTemplateConfig
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

private enum class DropdownGroup(val key: String) { FLAG("flag"), TYPE("type"), SIDE("side") }

@Composable
fun DropdownsEditor(
    dropdowns: DropdownConfig,
    events: List<EventRow> = emptyList(),
    remarks: RemarksTemplateConfig = DefaultConfig.defaultRemarksTemplates(),
    customRegisterCols: List<CustomRegisterColumnConfig> = emptyList(),
    onUpdate: (DropdownConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    var selectedGroup by remember { mutableStateOf(DropdownGroup.FLAG) }
    var pendingDelete by remember { mutableStateOf<Triple<Int, DropdownOptionItem, List<String>>?>(null) }

    val items = when (selectedGroup) {
        DropdownGroup.FLAG -> dropdowns.flag
        DropdownGroup.TYPE -> dropdowns.type
        DropdownGroup.SIDE -> dropdowns.side
    }

    fun updateCurrentList(next: List<DropdownOptionItem>) {
        val updated = when (selectedGroup) {
            DropdownGroup.FLAG -> dropdowns.copy(flag = next)
            DropdownGroup.TYPE -> dropdowns.copy(type = next)
            DropdownGroup.SIDE -> dropdowns.copy(side = next)
        }
        onUpdate(updated)
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val groupTitle = when (selectedGroup) {
        DropdownGroup.FLAG -> "Flag"
        DropdownGroup.TYPE -> "Type"
        DropdownGroup.SIDE -> "कारण (Reason)"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedGroup == DropdownGroup.FLAG,
                onClick = { selectedGroup = DropdownGroup.FLAG },
                label = { Text("Flag (${dropdowns.flag.size})", fontSize = 11.5.sp) },
                modifier = Modifier.testTag("cust_dd_flag")
            )
            FilterChip(
                selected = selectedGroup == DropdownGroup.TYPE,
                onClick = { selectedGroup = DropdownGroup.TYPE },
                label = { Text("Type (${dropdowns.type.size})", fontSize = 11.5.sp) },
                modifier = Modifier.testTag("cust_dd_type")
            )
            FilterChip(
                selected = selectedGroup == DropdownGroup.SIDE,
                onClick = { selectedGroup = DropdownGroup.SIDE },
                label = { Text("कारण (${dropdowns.side.size})", fontSize = 11.5.sp) },
                modifier = Modifier.testTag("cust_dd_side")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$groupTitle options (${items.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            androidx.compose.material3.Button(
                onClick = {
                    val nextIdx = items.size
                    updateCurrentList(items + DropdownOptionItem(code = "", fullForm = ""))
                    scope.launch { listState.animateScrollToItem(nextIdx) }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("cust_dd_add_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add $groupTitle",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add $groupTitle", fontSize = 12.sp)
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 140.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(items) { idx, item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, extra.gridBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = item.code,
                            onValueChange = { newCode ->
                                val next = items.toMutableList()
                                next[idx] = item.copy(code = newCode)
                                updateCurrentList(next)
                            },
                            label = { Text(stringResource(R.string.label_code), fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.38f)
                                .testTag("cust_dd_code_$idx")
                        )
                        OutlinedTextField(
                            value = item.fullForm,
                            onValueChange = { newFull ->
                                val next = items.toMutableList()
                                next[idx] = item.copy(fullForm = newFull)
                                updateCurrentList(next)
                            },
                            label = { Text(stringResource(R.string.label_full_form), fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.62f)
                                .testTag("cust_dd_full_$idx")
                        )
                        IconButton(
                            onClick = {
                                val usages = HealthInspector.findDropdownCodeUsages(
                                    category = selectedGroup.key,
                                    code = item.code,
                                    events = events,
                                    remarks = remarks,
                                    customRegisterCols = customRegisterCols
                                )
                                pendingDelete = Triple(idx, item, usages)
                            },
                            modifier = Modifier.testTag("cust_dd_del_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { (idx, item, usages) ->
        val codeLabel = item.code.ifBlank { "(khali)" }
        val msg = if (usages.isEmpty()) {
            "Code \"$codeLabel\" ko dropdown list se delete karein?"
        } else {
            "Code \"$codeLabel\" abhi yahan use ho raha hai:\n• ${usages.joinToString("\n• ")}\nDelete karne par ye code invalid ya missing dikhega. Phir bhi delete karein?"
        }
        ConfirmActionDialog(
            title = "Dropdown code delete karein?",
            message = msg,
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                pendingDelete = null
                if (idx in items.indices) {
                    val next = items.toMutableList()
                    next.removeAt(idx)
                    updateCurrentList(next)
                }
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

private enum class RulesSubTab(val label: String, val tag: String) {
    COLUMNS("Column Rules", "rules_tab_columns"),
    ENGINE("Engine & Range", "rules_tab_engine"),
    REGISTER("Register Calc", "rules_tab_reg_calc"),
    REPORT33("33kV Calc", "rules_tab_r33_calc")
}

private fun dropdownValuesForColumn(
    rule: ColumnRuleConfig,
    dropdowns: DropdownConfig,
    feeders: List<FeederRow>
): List<String> {
    val builtIn = when (rule.key) {
        EventColumnKey.FLAG -> dropdowns.flag.map { it.code.trim() }
        EventColumnKey.TYPE -> dropdowns.type.map { it.code.trim() }
        EventColumnKey.SIDE -> dropdowns.side.map { it.code.trim() }
        EventColumnKey.CB_NO -> feeders.map { it.cbNo.trim() }
        EventColumnKey.JACK_BUS_CB -> feeders.filter { it.isJackBus.equals("Y", ignoreCase = true) }.map { it.cbNo.trim() }
        else -> emptyList()
    }
    return (builtIn + rule.options.map { it.trim() })
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnRulesEditor(
    rules: ColumnRulesConfig,
    onUpdate: (ColumnRulesConfig) -> Unit,
    engineRules: EngineRulesConfig = EngineRulesConfig(),
    onUpdateEngineRules: (EngineRulesConfig) -> Unit = {},
    dropdowns: DropdownConfig = DefaultConfig.defaultDropdowns(),
    feeders: List<FeederRow> = emptyList()
) {
    val extra = LocalToolkitColors.current
    var activeSubTab by remember { mutableStateOf(RulesSubTab.COLUMNS) }
    val allRules = rules.orderedList()
    var selectedKey by remember { mutableStateOf(EventColumnKey.CB_NO) }
    val activeRule = rules.get(selectedKey)
    var sampleInput by remember(selectedKey) { mutableStateOf("") }

    fun saveRule(updated: ColumnRuleConfig) {
        val next = when (updated.key) {
            EventColumnKey.CB_NO -> rules.copy(cbNo = updated)
            EventColumnKey.SE -> rules.copy(se = updated)
            EventColumnKey.FLAG -> rules.copy(flag = updated)
            EventColumnKey.TAK -> rules.copy(tak = updated)
            EventColumnKey.TYPE -> rules.copy(type = updated)
            EventColumnKey.SIDE -> rules.copy(side = updated)
            EventColumnKey.REASON -> rules.copy(reason = updated)
            EventColumnKey.JACK_BUS_CB -> rules.copy(jackBusCb = updated)
        }
        onUpdate(next)
    }

    var modeMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RulesSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeSubTab == tab,
                    onClick = { activeSubTab = tab },
                    label = { Text(tab.label, fontSize = 11.sp, maxLines = 1) },
                    modifier = Modifier.testTag(tab.tag)
                )
            }
        }

        HorizontalDivider(color = extra.gridBorder)

        when (activeSubTab) {
            RulesSubTab.ENGINE -> {
                EngineWorkingAndRangeSection(
                    engineRules = engineRules,
                    onUpdate = onUpdateEngineRules,
                    modifier = Modifier.weight(1f, fill = false)
                )
                return@Column
            }
            RulesSubTab.REGISTER -> {
                RegisterCalcRulesSection(
                    engineRules = engineRules,
                    onUpdate = onUpdateEngineRules,
                    modifier = Modifier.weight(1f, fill = false)
                )
                return@Column
            }
            RulesSubTab.REPORT33 -> {
                Report33CalcRulesSection(
                    engineRules = engineRules,
                    onUpdate = onUpdateEngineRules,
                    modifier = Modifier.weight(1f, fill = false)
                )
                return@Column
            }
            RulesSubTab.COLUMNS -> Unit
        }

        // Horizontal column selector chips (wrapped cleanly across 2 rows via LazyColumn or simple flow)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            allRules.chunked(4).forEach { chunk ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    chunk.forEach { rule ->
                        FilterChip(
                            selected = rule.key == selectedKey,
                            onClick = { selectedKey = rule.key },
                            label = {
                                Text(
                                    text = rule.key.key,
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("cust_rule_chip_${rule.key.key}")
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = extra.gridBorder)

        LazyColumn(
            contentPadding = PaddingValues(bottom = 140.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = activeRule.label,
                    onValueChange = { saveRule(activeRule.copy(label = it)) },
                    label = { Text(stringResource(R.string.label_col_header)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cust_rule_label")
                )
            }

            item {
                var optionsCsv by remember(selectedKey, activeRule.options) {
                    mutableStateOf(activeRule.options.joinToString(", "))
                }
                DataTypeAndValidationSection(
                    inputType = activeRule.inputType,
                    onInputTypeChange = { saveRule(activeRule.copy(inputType = it)) },
                    optionsCsv = optionsCsv,
                    onOptionsCsvChange = { raw ->
                        optionsCsv = raw
                        val parsed = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        saveRule(activeRule.copy(options = parsed))
                    },
                    minNumber = activeRule.minNumber,
                    onMinNumberChange = { saveRule(activeRule.copy(minNumber = it)) },
                    maxNumber = activeRule.maxNumber,
                    onMaxNumberChange = { saveRule(activeRule.copy(maxNumber = it)) },
                    minLength = activeRule.minLength,
                    onMinLengthChange = { saveRule(activeRule.copy(minLength = it)) },
                    maxLength = activeRule.maxLength,
                    onMaxLengthChange = { saveRule(activeRule.copy(maxLength = it)) },
                    customRegex = activeRule.customRegex,
                    onCustomRegexChange = { saveRule(activeRule.copy(customRegex = it)) },
                    required = activeRule.required,
                    onRequiredChange = { saveRule(activeRule.copy(required = it)) },
                    customErrorMsg = activeRule.customErrorMsg,
                    onCustomErrorMsgChange = { saveRule(activeRule.copy(customErrorMsg = it)) },
                    showRequiredToggle = false,
                    showLengthAndRegex = false,
                    showCustomErrorMsg = false,
                    title = "Data Type & Range (${activeRule.key.key})",
                    testTagPrefix = "cust_rule_dtype"
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.label_allowed_mode), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.foundation.layout.Box {
                        OutlinedButton(
                            onClick = { modeMenuOpen = true },
                            modifier = Modifier.testTag("cust_rule_mode_button")
                        ) {
                            Text(
                                text = activeRule.allowedMode.raw,
                                fontFamily = JetBrainsMonoFont,
                                fontSize = 12.sp
                            )
                        }
                        DropdownMenu(
                            expanded = modeMenuOpen,
                            onDismissRequest = { modeMenuOpen = false }
                        ) {
                            ColumnAllowedMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.raw,
                                            fontFamily = JetBrainsMonoFont,
                                            fontWeight = if (mode == activeRule.allowedMode) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        modeMenuOpen = false
                                        saveRule(activeRule.copy(allowedMode = mode))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                RuleSwitchRow(
                    label = stringResource(R.string.label_required),
                    checked = activeRule.required,
                    onCheckedChange = { saveRule(activeRule.copy(required = it)) },
                    testTag = "cust_rule_required"
                )
            }

            item {
                RuleSwitchRow(
                    label = stringResource(R.string.label_check_outside),
                    checked = activeRule.checkOutsideDropdown,
                    onCheckedChange = { saveRule(activeRule.copy(checkOutsideDropdown = it)) },
                    testTag = "cust_rule_outside"
                )
            }

            item {
                RuleSwitchRow(
                    label = stringResource(R.string.label_disable_manual),
                    checked = activeRule.disableManualEntry,
                    onCheckedChange = { saveRule(activeRule.copy(disableManualEntry = it)) },
                    testTag = "cust_rule_disable_manual"
                )
            }

            item {
                val triggerOptions = remember(activeRule.key, activeRule.options, dropdowns, feeders) {
                    dropdownValuesForColumn(activeRule, dropdowns, feeders)
                }
                val staleSelected = remember(activeRule.requiredWhenValues, triggerOptions) {
                    activeRule.requiredWhenValues.filter { saved ->
                        saved.isNotBlank() && triggerOptions.none { it.equals(saved.trim(), ignoreCase = true) }
                    }
                }
                val allDisplayTriggerOptions = remember(triggerOptions, staleSelected) {
                    triggerOptions + staleSelected
                }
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
                            text = "Agar \"${activeRule.label}\" me data ho to ye columns zaroori hon:",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Selected columns khali hone par Events me CHECK error flag aayega.",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (allDisplayTriggerOptions.isNotEmpty()) {
                            HorizontalDivider(color = extra.gridBorder.copy(alpha = 0.6f))
                            Text(
                                text = "Trigger dropdown values (kis value par check lage?):",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Any chunein to sabhi current + future dropdown values auto-sync rahenge. Ya single / multiple options select karein.",
                                fontSize = 9.5.sp,
                                lineHeight = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = activeRule.requiredWhenValues.isEmpty(),
                                    onClick = { saveRule(activeRule.copy(requiredWhenValues = emptyList())) },
                                    label = { Text("Any (All auto-sync)", fontSize = 10.sp) },
                                    modifier = Modifier.testTag("cust_rule_when_any_${activeRule.key.key}")
                                )
                                if (triggerOptions.size > 1) {
                                    val allSelected = triggerOptions.isNotEmpty() && triggerOptions.all { opt ->
                                        activeRule.requiredWhenValues.any { it.equals(opt, ignoreCase = true) }
                                    }
                                    FilterChip(
                                        selected = allSelected,
                                        onClick = {
                                            val next = if (allSelected) emptyList() else triggerOptions
                                            saveRule(activeRule.copy(requiredWhenValues = next))
                                        },
                                        label = { Text("Select All (${triggerOptions.size})", fontSize = 10.sp) },
                                        modifier = Modifier.testTag("cust_rule_when_all_${activeRule.key.key}")
                                    )
                                }
                                allDisplayTriggerOptions.forEach { opt ->
                                    val isSel = activeRule.requiredWhenValues.any { it.equals(opt, ignoreCase = true) }
                                    val isStale = staleSelected.any { it.equals(opt, ignoreCase = true) }
                                    FilterChip(
                                        selected = isSel,
                                        onClick = {
                                            val nextVals = if (isSel) {
                                                activeRule.requiredWhenValues.filterNot { it.equals(opt, ignoreCase = true) }
                                            } else {
                                                activeRule.requiredWhenValues + opt
                                            }
                                            saveRule(activeRule.copy(requiredWhenValues = nextVals))
                                        },
                                        label = {
                                            Text(
                                                text = if (isStale) "$opt (removed)" else opt,
                                                fontFamily = JetBrainsMonoFont,
                                                fontSize = 10.sp
                                            )
                                        },
                                        modifier = Modifier.testTag("cust_rule_when_${activeRule.key.key}_${opt.lowercase()}")
                                    )
                                }
                            }
                            HorizontalDivider(color = extra.gridBorder.copy(alpha = 0.6f))
                            Text(
                                text = "Tab ye columns zaroori hon:",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            allRules.filter { it.key != activeRule.key }.forEach { other ->
                                val isReq = activeRule.requiredWithColumns.any {
                                    it.equals(other.key.key, ignoreCase = true)
                                }
                                FilterChip(
                                    selected = isReq,
                                    onClick = {
                                        val nextList = if (isReq) {
                                            activeRule.requiredWithColumns.filterNot {
                                                it.equals(other.key.key, ignoreCase = true)
                                            }
                                        } else {
                                            activeRule.requiredWithColumns + other.key.key
                                        }
                                        saveRule(activeRule.copy(requiredWithColumns = nextList))
                                    },
                                    label = {
                                        Text(
                                            text = other.key.key,
                                            fontFamily = JetBrainsMonoFont,
                                            fontSize = 10.5.sp
                                        )
                                    },
                                    modifier = Modifier.testTag("cust_rule_req_with_${activeRule.key.key}_${other.key.key}")
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = activeRule.minLength.toString(),
                        onValueChange = { raw ->
                            val parsed = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                            saveRule(activeRule.copy(minLength = parsed))
                        },
                        label = { Text(stringResource(R.string.label_min_len)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cust_rule_minlen")
                    )
                    OutlinedTextField(
                        value = activeRule.maxLength.toString(),
                        onValueChange = { raw ->
                            val parsed = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                            saveRule(activeRule.copy(maxLength = parsed))
                        },
                        label = { Text(stringResource(R.string.label_max_len)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cust_rule_maxlen")
                    )
                }
            }

            item {
                val regexFeedback = remember(activeRule.customRegex, sampleInput, activeRule.allowedMode, activeRule.minLength, activeRule.maxLength) {
                    val fb = HealthInspector.validateCustomRegex(activeRule.customRegex, sampleInput)
                    val extraErrs = mutableListOf<String>()
                    extraErrs.addAll(fb.errors)
                    if (activeRule.maxLength > 0 && activeRule.minLength > activeRule.maxLength) {
                        extraErrs.add("Min len (${activeRule.minLength}) Max len (${activeRule.maxLength}) se bada nahi ho sakta.")
                    }
                    if (activeRule.allowedMode == ColumnAllowedMode.REGEX && activeRule.customRegex.isBlank()) {
                        extraErrs.add("Allowed Mode 'REGEX' chuna hai par Custom Regex khali hai.")
                    }
                    fb.copy(
                        isSuccess = extraErrs.isEmpty(),
                        errors = extraErrs
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = activeRule.customRegex,
                        onValueChange = { saveRule(activeRule.copy(customRegex = it)) },
                        label = { Text(stringResource(R.string.label_custom_regex)) },
                        singleLine = true,
                        isError = regexFeedback.errors.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cust_rule_regex")
                    )
                    if (activeRule.customRegex.isNotBlank() || regexFeedback.errors.isNotEmpty()) {
                        OutlinedTextField(
                            value = sampleInput,
                            onValueChange = { sampleInput = it },
                            label = { Text("Sample text se regex test karein (optional)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_rule_regex_sample")
                        )
                        LivePreviewFeedbackCard(
                            feedback = regexFeedback,
                            title = "Regex Live Check"
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = activeRule.customErrorMsg,
                    onValueChange = { saveRule(activeRule.copy(customErrorMsg = it)) },
                    label = { Text(stringResource(R.string.label_custom_error)) },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(min = 120.dp)
                        .testTag("cust_rule_errmsg")
                )
            }
        }
    }
}

@Composable
private fun RuleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
