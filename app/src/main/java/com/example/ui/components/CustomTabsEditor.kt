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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.CustomTabEngine
import com.example.core.engine.ExtraAndHighlightEngine
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CalcOp
import com.example.core.model.CalcOperandMode
import com.example.core.model.CustomTabActionType
import com.example.core.model.CustomTabButtonColor
import com.example.core.model.CustomTabButtonConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabIcon
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.ExtraColCalcSpec
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.HighlightColor
import com.example.core.model.HighlightCondition
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.TextTemplateConfig
import com.example.ui.theme.LocalToolkitColors

fun customTabIconVector(icon: CustomTabIcon): ImageVector = when (icon) {
    CustomTabIcon.TABLE -> Icons.Rounded.TableChart
    CustomTabIcon.LIST -> Icons.Rounded.FormatListBulleted
    CustomTabIcon.BOLT -> Icons.Rounded.Bolt
    CustomTabIcon.NOTES -> Icons.Rounded.Notes
    CustomTabIcon.CHECKLIST -> Icons.Rounded.Checklist
    CustomTabIcon.BUILD -> Icons.Rounded.Build
    CustomTabIcon.CALENDAR -> Icons.Rounded.CalendarToday
    CustomTabIcon.STAR -> Icons.Rounded.Star
}

@Composable
fun customTabButtonBgColor(color: CustomTabButtonColor): Color {
    val extra = LocalToolkitColors.current
    return when (color) {
        CustomTabButtonColor.PRIMARY -> MaterialTheme.colorScheme.primary
        CustomTabButtonColor.BLUE -> extra.activeNavAccent
        CustomTabButtonColor.GREEN -> extra.validBadgeText
        CustomTabButtonColor.AMBER -> extra.jackBusBadgeText
        CustomTabButtonColor.RED -> extra.errorAccent
    }
}

private enum class CustomTabSection(val label: String) {
    GENERAL("Setup"),
    COLUMNS("Columns"),
    HIGHLIGHTS("Highlights"),
    BUTTONS("Buttons")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomTabsEditor(
    tabs: List<CustomTabConfig>,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext,
    customTabData: Map<String, List<CustomTabRow>> = emptyMap(),
    textTemplates: List<TextTemplateConfig> = emptyList(),
    onUpdateTabs: (List<CustomTabConfig>) -> Unit
) {
    val extra = LocalToolkitColors.current
    var expandedTabId by remember { mutableStateOf<String?>(tabs.firstOrNull()?.id) }
    var activeSection by remember { mutableStateOf(CustomTabSection.GENERAL) }
    var pendingDeleteTab by remember { mutableStateOf<Pair<CustomTabConfig, List<CustomTokenConfig>>?>(null) }
    var pendingDeleteCol by remember { mutableStateOf<Triple<CustomTabConfig, ExtraColumnConfig, List<String>>?>(null) }
    var pendingDeleteRule by remember { mutableStateOf<Pair<CustomTabConfig, HighlightRuleConfig>?>(null) }
    var pendingDeleteButton by remember { mutableStateOf<Pair<CustomTabConfig, CustomTabButtonConfig>?>(null) }

    fun updateTab(tabId: String, transform: (CustomTabConfig) -> CustomTabConfig) {
        onUpdateTabs(tabs.map { if (it.id == tabId) transform(it) else it })
    }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 140.dp),
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Apne naye tabs (${tabs.size})",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Button(
                    onClick = {
                        val id = "ctab_${System.currentTimeMillis()}"
                        val newTab = CustomTabConfig(
                            id = id,
                            name = "Tab ${tabs.size + 1}",
                            icon = CustomTabIcon.TABLE,
                            defaultRows = 8,
                            maxRows = 50,
                            allowAddDelete = true,
                            columns = listOf(
                                ExtraColumnConfig(id = "col_1", label = "Item", kind = ExtraColKind.TEXT),
                                ExtraColumnConfig(id = "col_2", label = "Value", kind = ExtraColKind.NUMBER)
                            ),
                            buttons = listOf(
                                CustomTabButtonConfig(
                                    id = "btn_${System.currentTimeMillis()}_add",
                                    label = "Add Row",
                                    color = CustomTabButtonColor.PRIMARY,
                                    action = CustomTabActionType.ADD_ROW
                                )
                            )
                        )
                        onUpdateTabs(tabs + newTab)
                        expandedTabId = id
                        activeSection = CustomTabSection.GENERAL
                    },
                    modifier = Modifier.testTag("custom_tab_add_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Naya Tab", modifier = Modifier.padding(start = 4.dp), fontSize = 12.sp)
                }
            }
        }

        if (tabs.isEmpty()) {
            item {
                Text(
                    text = "Abhi koi custom tab nahi hai. \"Naya Tab\" dabayein.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }

        itemsIndexed(tabs, key = { _, t -> t.id }) { idx, tab ->
            val isExpanded = expandedTabId == tab.id
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, if (isExpanded) MaterialTheme.colorScheme.primary else extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedTabId = if (isExpanded) null else tab.id },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = customTabIconVector(tab.icon),
                            contentDescription = null,
                            tint = extra.activeNavAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tab.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                text = "${tab.columns.size} cols • ${tab.buttons.size} buttons • ${tab.defaultRows}/${tab.maxRows} rows",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    val m = tabs.toMutableList()
                                    val it = m.removeAt(idx)
                                    m.add(idx - 1, it)
                                    onUpdateTabs(m)
                                }
                            },
                            enabled = idx > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                if (idx < tabs.lastIndex) {
                                    val m = tabs.toMutableList()
                                    val it = m.removeAt(idx)
                                    m.add(idx + 1, it)
                                    onUpdateTabs(m)
                                }
                            },
                            enabled = idx < tabs.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                val usedTokens = CustomTabEngine.findTokensUsingTab(tab.id, customTokens)
                                pendingDeleteTab = tab to usedTokens
                            }
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete tab",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (isExpanded) {
                        val tabFeedback = remember(tab, customTabData, tabs, textTemplates, customTokens, tokenContext) {
                            HealthInspector.inspectCustomTab(
                                tab = tab,
                                rows = customTabData[tab.id].orEmpty(),
                                allTabs = tabs,
                                textTemplates = textTemplates,
                                customTokens = customTokens,
                                tokenContext = tokenContext
                            )
                        }
                        LivePreviewFeedbackCard(
                            feedback = tabFeedback,
                            title = "Tab Live Preview"
                        )
                        HorizontalDivider(color = extra.gridBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CustomTabSection.entries.forEach { sec ->
                                FilterChip(
                                    selected = activeSection == sec,
                                    onClick = { activeSection = sec },
                                    label = { Text(sec.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        when (activeSection) {
                            CustomTabSection.GENERAL -> CustomTabGeneralSection(
                                tab = tab,
                                onChange = { updated -> updateTab(tab.id) { updated } }
                            )
                            CustomTabSection.COLUMNS -> CustomTabColumnsSection(
                                tab = tab,
                                customTokens = customTokens,
                                onUpdateCols = { cols -> updateTab(tab.id) { it.copy(columns = cols) } },
                                onRequestDeleteCol = { col ->
                                    val usages = ArrayList<String>()
                                    CustomTabEngine.findTokensUsingColumn(tab.id, col.id, customTokens).forEach {
                                        usages.add("Token {${it.key}}")
                                    }
                                    tab.columns.filter { it.id != col.id }.forEach { other ->
                                        val calc = other.calc
                                        if (calc != null && (calc.colA == col.id ||
                                                (calc.operandBMode == CalcOperandMode.COLUMN && calc.colB == col.id))
                                        ) {
                                            usages.add("Calc column: ${other.label}")
                                        }
                                    }
                                    tab.highlightRules.forEach { r ->
                                        if (r.conditions.any { it.field == col.id }) {
                                            usages.add("Highlight rule: ${r.name}")
                                        }
                                    }
                                    pendingDeleteCol = Triple(tab, col, usages)
                                }
                            )
                            CustomTabSection.HIGHLIGHTS -> CustomTabHighlightsSection(
                                tab = tab,
                                onUpdateRules = { rules -> updateTab(tab.id) { it.copy(highlightRules = rules) } },
                                onRequestDeleteRule = { r -> pendingDeleteRule = tab to r }
                            )
                            CustomTabSection.BUTTONS -> CustomTabButtonsSection(
                                tab = tab,
                                allTabs = tabs,
                                customTokens = customTokens,
                                tokenContext = tokenContext,
                                onUpdateButtons = { btns -> updateTab(tab.id) { it.copy(buttons = btns) } },
                                onRequestDeleteButton = { b -> pendingDeleteButton = tab to b }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteTab?.let { (tab, toks) ->
        val rowCount = customTabData[tab.id].orEmpty().count { !it.isBlank() }
        val warn = buildString {
            if (rowCount > 0) append("Is tab me $rowCount bhari hui row(s) hain. ")
            if (toks.isNotEmpty()) append("Yeh tab ${toks.size} token me use ho raha hai: ${toks.joinToString { "{${it.key}}" }}. ")
            append("Delete karne par iska saara data aur jude tokens hat/break ho jayenge.")
        }
        ConfirmActionDialog(
            title = "Tab \"${tab.name}\" delete karein?",
            message = warn,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeleteTab = null
                onUpdateTabs(tabs.filterNot { it.id == tab.id })
                if (expandedTabId == tab.id) expandedTabId = null
            },
            onDismiss = { pendingDeleteTab = null }
        )
    }

    pendingDeleteCol?.let { (tab, col, uses) ->
        val msg = if (uses.isEmpty()) {
            "Column \"${col.label}\" ko \"${tab.name}\" se delete karein?"
        } else {
            "Yeh column yahan use ho raha hai:\n${uses.joinToString("\n") { "• $it" }}"
        }
        ConfirmActionDialog(
            title = "Column \"${col.label}\" delete karein?",
            message = msg,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeleteCol = null
                updateTab(tab.id) { t -> t.copy(columns = t.columns.filterNot { it.id == col.id }) }
            },
            onDismiss = { pendingDeleteCol = null }
        )
    }

    pendingDeleteRule?.let { (tab, rule) ->
        ConfirmActionDialog(
            title = "Highlight rule delete karein?",
            message = "Tab \"${tab.name}\" se rule \"${rule.name}\" delete karein?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeleteRule = null
                updateTab(tab.id) { t -> t.copy(highlightRules = t.highlightRules.filterNot { it.id == rule.id }) }
            },
            onDismiss = { pendingDeleteRule = null }
        )
    }

    pendingDeleteButton?.let { (tab, btn) ->
        ConfirmActionDialog(
            title = "Button delete karein?",
            message = "Tab \"${tab.name}\" se button \"${btn.label}\" delete karein?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeleteButton = null
                updateTab(tab.id) { t -> t.copy(buttons = t.buttons.filterNot { it.id == btn.id }) }
            },
            onDismiss = { pendingDeleteButton = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomTabGeneralSection(
    tab: CustomTabConfig,
    onChange: (CustomTabConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = tab.name,
            onValueChange = { onChange(tab.copy(name = it)) },
            label = { Text("Tab name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Icon", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CustomTabIcon.entries.forEach { ic ->
                FilterChip(
                    selected = tab.icon == ic,
                    onClick = { onChange(tab.copy(icon = ic)) },
                    leadingIcon = { Icon(customTabIconVector(ic), contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(ic.label, fontSize = 10.5.sp) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = tab.defaultRows.toString(),
                onValueChange = { s ->
                    val n = s.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, tab.maxRows) ?: 1
                    onChange(tab.copy(defaultRows = n))
                },
                label = { Text("Default rows") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = tab.maxRows.toString(),
                onValueChange = { s ->
                    val n = s.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 300) ?: 1
                    onChange(tab.copy(maxRows = n, defaultRows = tab.defaultRows.coerceAtMost(n)))
                },
                label = { Text("Max rows") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Rows add / delete allow karein", fontSize = 12.sp)
            Switch(checked = tab.allowAddDelete, onCheckedChange = { onChange(tab.copy(allowAddDelete = it)) })
        }
        val colHints = tab.columns.filter { it.visible }.joinToString(", ") {
            val k = it.label.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_').ifEmpty { it.id }
            "{$k}"
        }
        Text(
            text = "WhatsApp Text Export (Item Template, optional)",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        if (colHints.isNotEmpty()) {
            Text(
                text = "Placeholders: {rowIndex}, $colHints",
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedTextField(
            value = tab.exportHeader,
            onValueChange = { onChange(tab.copy(exportHeader = it)) },
            label = { Text("Export header (e.g. *${tab.name}*)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = tab.exportItemTemplate,
            onValueChange = { onChange(tab.copy(exportItemTemplate = it)) },
            label = { Text("Item template (khali = auto columns)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = tab.exportSeparator,
            onValueChange = { onChange(tab.copy(exportSeparator = it)) },
            label = { Text("Row separator (\\n = nayi line)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomTabColumnsSection(
    tab: CustomTabConfig,
    customTokens: List<CustomTokenConfig>,
    onUpdateCols: (List<ExtraColumnConfig>) -> Unit,
    onRequestDeleteCol: (ExtraColumnConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    val fieldPairs = tab.columns.map { it.id to it.label }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tab.columns.forEachIndexed { idx, col ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = col.label,
                            onValueChange = { lbl ->
                                onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(label = lbl) else it })
                            },
                            label = { Text("Col ${idx + 1}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onRequestDeleteCol(col) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete col", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ExtraColKind.entries.forEach { k ->
                            FilterChip(
                                selected = col.kind == k,
                                onClick = {
                                    onUpdateCols(tab.columns.map {
                                        if (it.id == col.id) {
                                            it.copy(
                                                kind = k,
                                                calc = if (k == ExtraColKind.CALCULATED) {
                                                    it.calc ?: ExtraColCalcSpec(colA = fieldPairs.firstOrNull()?.first.orEmpty())
                                                } else it.calc
                                            )
                                        } else it
                                    })
                                },
                                label = { Text(k.label, fontSize = 10.sp) }
                            )
                        }
                    }
                    if (col.kind == ExtraColKind.DROPDOWN) {
                        OutlinedTextField(
                            value = col.options.joinToString(", "),
                            onValueChange = { raw ->
                                val opts = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                                onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(options = opts) else it })
                            },
                            label = { Text("Options (comma se)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = col.defaultValue,
                        onValueChange = { dv ->
                            onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(defaultValue = dv) else it })
                        },
                        label = { Text("Default value (khali hone par)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    var showVal by remember(col.id) { mutableStateOf(false) }
                    var showCond by remember(col.id) { mutableStateOf(false) }
                    var optsCsv by remember(col.id, col.options) { mutableStateOf(col.options.joinToString(", ")) }
                    ExpandableEditorToggle(
                        title = "Data Type & Validation",
                        summary = "${col.inputType.label}" + if (col.required) " · Required" else "",
                        expanded = showVal,
                        onToggle = { showVal = !showVal }
                    )
                    if (showVal) {
                        DataTypeAndValidationSection(
                            inputType = col.inputType,
                            onInputTypeChange = { nt -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(inputType = nt) else it }) },
                            optionsCsv = optsCsv,
                            onOptionsCsvChange = { raw ->
                                optsCsv = raw
                                val opts = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                                onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(options = opts) else it })
                            },
                            minNumber = col.minNumber,
                            onMinNumberChange = { v -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(minNumber = v) else it }) },
                            maxNumber = col.maxNumber,
                            onMaxNumberChange = { v -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(maxNumber = v) else it }) },
                            minLength = col.minLength,
                            onMinLengthChange = { v -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(minLength = v) else it }) },
                            maxLength = col.maxLength,
                            onMaxLengthChange = { v -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(maxLength = v) else it }) },
                            customRegex = col.customRegex,
                            onCustomRegexChange = { v -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(customRegex = v) else it }) },
                            required = col.required,
                            onRequiredChange = { v -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(required = v) else it }) },
                            customErrorMsg = col.customErrorMsg,
                            onCustomErrorMsgChange = { v -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(customErrorMsg = v) else it }) },
                            title = "",
                            testTagPrefix = "ctab_col_dtype_${col.id}"
                        )
                    }
                    ExpandableEditorToggle(
                        title = "Conditioning Rules (${col.conditionalRules.size})",
                        summary = if (col.conditionalRules.isEmpty()) "Tap to add IF / ELSE IF rules" else "${col.conditionalRules.size} rule(s)",
                        expanded = showCond,
                        onToggle = { showCond = !showCond }
                    )
                    if (showCond) {
                        ConditioningRulesSection(
                            rules = col.conditionalRules,
                            onUpdateRules = { nr -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(conditionalRules = nr) else it }) },
                            defaultSource = "CTAB:${tab.id}",
                            defaultColumn = col.id,
                            customTokens = customTokens,
                            title = "",
                            testTagPrefix = "ctab_col_cond_${col.id}"
                        )
                    }
                    if (col.kind == ExtraColKind.CALCULATED) {
                        val calc = col.calc ?: ExtraColCalcSpec()
                        val otherFields = fieldPairs.filter { it.first != col.id }
                            .map { ExtraAndHighlightEngine.FieldOption(it.first, it.second) }
                        FieldPickerButton(
                            label = "Field A",
                            selectedKey = calc.colA,
                            options = otherFields,
                            onSelect = { chosen ->
                                onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(calc = calc.copy(colA = chosen)) else it })
                            }
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            CalcOp.entries.forEach { op ->
                                FilterChip(
                                    selected = calc.op == op,
                                    onClick = { onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(calc = calc.copy(op = op)) else it }) },
                                    label = { Text(op.label, fontSize = 10.sp) }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            CalcOperandMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = calc.operandBMode == mode,
                                    onClick = { onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(calc = calc.copy(operandBMode = mode)) else it }) },
                                    label = { Text(mode.raw, fontSize = 10.sp) }
                                )
                            }
                        }
                        when (calc.operandBMode) {
                            CalcOperandMode.COLUMN -> FieldPickerButton(
                                label = "Field B",
                                selectedKey = calc.colB,
                                options = otherFields,
                                onSelect = { chosen ->
                                    onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(calc = calc.copy(colB = chosen)) else it })
                                }
                            )
                            CalcOperandMode.FIXED -> OutlinedTextField(
                                value = calc.fixedB,
                                onValueChange = { v -> onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(calc = calc.copy(fixedB = v)) else it }) },
                                label = { Text("Fixed value") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            CalcOperandMode.TOKEN -> FieldPickerButton(
                                label = "Token B",
                                selectedKey = calc.tokenKeyB,
                                options = customTokens.map { ExtraAndHighlightEngine.FieldOption(it.key, "{${it.key}}") },
                                onSelect = { chosen ->
                                    onUpdateCols(tab.columns.map { if (it.id == col.id) it.copy(calc = calc.copy(tokenKeyB = chosen)) else it })
                                }
                            )
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = {
                val cid = "col_${System.currentTimeMillis()}"
                onUpdateCols(tab.columns + ExtraColumnConfig(id = cid, label = "Col ${tab.columns.size + 1}", kind = ExtraColKind.TEXT))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
            Text("Column jodein", modifier = Modifier.padding(start = 4.dp), fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomTabHighlightsSection(
    tab: CustomTabConfig,
    onUpdateRules: (List<HighlightRuleConfig>) -> Unit,
    onRequestDeleteRule: (HighlightRuleConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    val fields = tab.columns.map { ExtraAndHighlightEngine.FieldOption(it.id, it.label) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tab.highlightRules.forEachIndexed { idx, rule ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = rule.name,
                            onValueChange = { n -> onUpdateRules(tab.highlightRules.map { if (it.id == rule.id) it.copy(name = n) else it }) },
                            label = { Text("Rule ${idx + 1}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { en -> onUpdateRules(tab.highlightRules.map { if (it.id == rule.id) it.copy(enabled = en) else it }) }
                        )
                        IconButton(onClick = { onRequestDeleteRule(rule) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete rule", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        HighlightJoin.entries.forEach { j ->
                            FilterChip(
                                selected = rule.join == j,
                                onClick = { onUpdateRules(tab.highlightRules.map { if (it.id == rule.id) it.copy(join = j) else it }) },
                                label = { Text(j.label, fontSize = 10.sp) }
                            )
                        }
                        HighlightColor.entries.forEach { hc ->
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(highlightAccentColor(hc).copy(alpha = if (rule.color == hc) 1f else 0.35f))
                                    .clickable { onUpdateRules(tab.highlightRules.map { if (it.id == rule.id) it.copy(color = hc) else it }) }
                            )
                        }
                    }
                    rule.conditions.forEachIndexed { cIdx, cond ->
                        FieldPickerButton(
                            label = "Field",
                            selectedKey = cond.field,
                            options = fields,
                            onSelect = { chosen ->
                                val next = rule.conditions.toMutableList().apply { set(cIdx, cond.copy(field = chosen)) }
                                onUpdateRules(tab.highlightRules.map { if (it.id == rule.id) it.copy(conditions = next) else it })
                            }
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            HighlightOp.entries.forEach { op ->
                                FilterChip(
                                    selected = cond.op == op,
                                    onClick = {
                                        val next = rule.conditions.toMutableList().apply { set(cIdx, cond.copy(op = op)) }
                                        onUpdateRules(tab.highlightRules.map { if (it.id == rule.id) it.copy(conditions = next) else it })
                                    },
                                    label = { Text(op.label, fontSize = 10.sp) }
                                )
                            }
                        }
                        if (cond.op != HighlightOp.EMPTY && cond.op != HighlightOp.NOT_EMPTY) {
                            OutlinedTextField(
                                value = cond.value,
                                onValueChange = { v ->
                                    val next = rule.conditions.toMutableList().apply { set(cIdx, cond.copy(value = v)) }
                                    onUpdateRules(tab.highlightRules.map { if (it.id == rule.id) it.copy(conditions = next) else it })
                                },
                                label = { Text(highlightOpValueHint(cond.op)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = rule.message,
                        onValueChange = { m -> onUpdateRules(tab.highlightRules.map { if (it.id == rule.id) it.copy(message = m) else it }) },
                        label = { Text("Note / Warning message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        OutlinedButton(
            onClick = {
                val firstCol = tab.columns.firstOrNull()?.id.orEmpty()
                val nr = HighlightRuleConfig(
                    id = "hr_${System.currentTimeMillis()}",
                    name = "Rule ${tab.highlightRules.size + 1}",
                    conditions = listOf(HighlightCondition(field = firstCol, op = HighlightOp.EQ, value = ""))
                )
                onUpdateRules(tab.highlightRules + nr)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
            Text("Highlight rule jodein", modifier = Modifier.padding(start = 4.dp), fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomTabButtonsSection(
    tab: CustomTabConfig,
    allTabs: List<CustomTabConfig>,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext,
    onUpdateButtons: (List<CustomTabButtonConfig>) -> Unit,
    onRequestDeleteButton: (CustomTabButtonConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    val editableCols = tab.columns
        .filter { it.kind != ExtraColKind.CALCULATED }
        .map { ExtraAndHighlightEngine.FieldOption(it.id, it.label) }
    val tabTargets = buildList {
        add(ExtraAndHighlightEngine.FieldOption("EVENTS", "Events"))
        add(ExtraAndHighlightEngine.FieldOption("REPORTS", "Reports"))
        add(ExtraAndHighlightEngine.FieldOption("FEEDERS", "Feeders"))
        allTabs.filter { it.id != tab.id }.forEach { add(ExtraAndHighlightEngine.FieldOption(it.id, it.name)) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tab.buttons.forEachIndexed { idx, btn ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = btn.label,
                            onValueChange = { l -> onUpdateButtons(tab.buttons.map { if (it.id == btn.id) it.copy(label = l) else it }) },
                            label = { Text("Button ${idx + 1}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onRequestDeleteButton(btn) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete button", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text("Color", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CustomTabButtonColor.entries.forEach { c ->
                            FilterChip(
                                selected = btn.color == c,
                                onClick = { onUpdateButtons(tab.buttons.map { if (it.id == btn.id) it.copy(color = c) else it }) },
                                label = { Text(c.label, fontSize = 10.sp) }
                            )
                        }
                    }
                    Text("Action", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        CustomTabActionType.entries.forEach { act ->
                            FilterChip(
                                selected = btn.action == act,
                                onClick = { onUpdateButtons(tab.buttons.map { if (it.id == btn.id) it.copy(action = act) else it }) },
                                label = { Text(act.label, fontSize = 10.sp) }
                            )
                        }
                    }
                    if (btn.action == CustomTabActionType.FILL_COLUMN) {
                        FieldPickerButton(
                            label = "Column",
                            selectedKey = btn.targetColumnId,
                            options = editableCols,
                            onSelect = { chosen ->
                                onUpdateButtons(tab.buttons.map { if (it.id == btn.id) it.copy(targetColumnId = chosen) else it })
                            }
                        )
                        var fillField by remember(btn.id) {
                            mutableStateOf(TextFieldValue(btn.fillValue, TextRange(btn.fillValue.length)))
                        }
                        val syncedFill = syncTextFieldValue(fillField, btn.fillValue)
                        if (syncedFill !== fillField) {
                            fillField = syncedFill
                        }
                        OutlinedTextField(
                            value = fillField,
                            onValueChange = { fv ->
                                fillField = fv
                                if (fv.text != btn.fillValue) {
                                    onUpdateButtons(tab.buttons.map { if (it.id == btn.id) it.copy(fillValue = fv.text) else it })
                                }
                            },
                            label = { Text("Fill value / {token}") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        InsertTokenButton(
                            tokens = customTokens,
                            tokenContext = tokenContext,
                            onInsert = { tok ->
                                val inserted = insertTextAtCursor(fillField, tok)
                                fillField = inserted
                                onUpdateButtons(tab.buttons.map { if (it.id == btn.id) it.copy(fillValue = inserted.text) else it })
                            }
                        )
                    }
                    if (btn.action == CustomTabActionType.OPEN_TAB) {
                        FieldPickerButton(
                            label = "Target tab",
                            selectedKey = btn.targetTabId,
                            options = tabTargets,
                            onSelect = { chosen ->
                                onUpdateButtons(tab.buttons.map { if (it.id == btn.id) it.copy(targetTabId = chosen) else it })
                            }
                        )
                    }
                }
            }
        }
        OutlinedButton(
            onClick = {
                val nb = CustomTabButtonConfig(
                    id = "btn_${System.currentTimeMillis()}",
                    label = "Action ${tab.buttons.size + 1}",
                    color = CustomTabButtonColor.BLUE,
                    action = CustomTabActionType.ADD_ROW
                )
                onUpdateButtons(tab.buttons + nb)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
            Text("Button jodein", modifier = Modifier.padding(start = 4.dp), fontSize = 12.sp)
        }
    }
}
