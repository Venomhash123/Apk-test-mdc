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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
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
import com.example.core.config.DefaultConfig
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.CustomTokenConfig
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TokenFormat
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun Report33ColumnsEditor(
    headers: List<Report33HeaderConfig>,
    extraColumns: List<ExtraColumnConfig> = emptyList(),
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    onUpdateHeaders: (List<Report33HeaderConfig>) -> Unit,
    onJumpToExtraCols: () -> Unit = {}
) {
    val extra = LocalToolkitColors.current
    val effective = remember(headers) {
        val baseDefaults = DefaultConfig.defaultReport33Headers()
        if (headers.isEmpty()) {
            baseDefaults
        } else {
            val presentIds = headers.map { it.id }.toSet()
            headers + baseDefaults.filter { it.id !in presentIds }
        }
    }
    var editing by remember { mutableStateOf<Report33HeaderConfig?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("r33_cols_list"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        item(key = "banner") {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = extra.validBadgeBg.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Auto-sync: Yahan 33 kV column ka naam, visibility, order, width, data type, value override, conditioning rules ya delete badalne se Headers tab, 33 kV Report screen, Text/Excel aur PDF sab automatically update ho jayenge.",
                    fontSize = 10.5.sp,
                    color = extra.validBadgeText,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        item(key = "header_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "33 kV Report Columns (${effective.count { !it.deleted }}/${effective.size} built-in" +
                        if (extraColumns.isNotEmpty()) " + ${extraColumns.size} extra)" else ")",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedButton(
                    onClick = { onUpdateHeaders(DefaultConfig.defaultReport33Headers()) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("r33_cols_restore_defaults")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = "Restore 33kV defaults", modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Restore Defaults", fontSize = 10.5.sp)
                }
            }
        }

        itemsIndexed(effective, key = { _, c -> "r33_${c.id}" }) { idx, col ->
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (col.deleted) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (col.deleted) MaterialTheme.colorScheme.outlineVariant else extra.gridBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("r33_col_card_${col.id}")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. " + col.label.ifBlank { col.id } + if (col.deleted) " (Deleted)" else "",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (col.deleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append("ID: ${col.id}")
                                    append(" · ${col.inputType.label}")
                                    if (col.widthDp > 0) append(" · W:${col.widthDp}dp")
                                    if (col.format != TokenFormat.RAW) append(" · ${col.format.raw.uppercase()}")
                                    if (col.required) append(" · Req")
                                    if (col.overrideExpr.isNotBlank()) append(" · Override")
                                    if (col.defaultValue.isNotBlank()) append(" · Default")
                                    if (col.conditionalRules.isNotEmpty()) append(" · ${col.conditionalRules.size} Rule(s)")
                                    if (col.customRegex.isNotBlank()) append(" · Regex")
                                },
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (col.deleted) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateHeaders(effective.map { if (it.id == col.id) it.copy(deleted = false, visible = true) else it })
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 38.dp)
                            ) {
                                Text("Restore", fontSize = 10.5.sp)
                            }
                        } else {
                            Switch(
                                checked = col.visible,
                                onCheckedChange = { checked ->
                                    onUpdateHeaders(effective.map { if (it.id == col.id) it.copy(visible = checked) else it })
                                },
                                modifier = Modifier.testTag("r33_col_vis_${col.id}")
                            )
                        }
                    }
                    if (!col.deleted) {
                        HorizontalDivider(color = extra.gridBorder.copy(alpha = 0.55f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val m = effective.toMutableList()
                                    val item = m.removeAt(idx)
                                    m.add(idx - 1, item)
                                    onUpdateHeaders(m)
                                }
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                enabled = idx < effective.lastIndex,
                                onClick = {
                                    val m = effective.toMutableList()
                                    val item = m.removeAt(idx)
                                    m.add(idx + 1, item)
                                    onUpdateHeaders(m)
                                }
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { editing = col },
                                modifier = Modifier.testTag("r33_col_edit_${col.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit column", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    onUpdateHeaders(effective.map { if (it.id == col.id) it.copy(deleted = true, visible = false) else it })
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete column",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (extraColumns.isNotEmpty()) {
            item(key = "extra_header") {
                Text(
                    text = "33 kV Extra / Calculated Columns (${extraColumns.size})",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            itemsIndexed(extraColumns, key = { _, e -> "r33_extra_${e.id}" }) { _, ec ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extra.gridBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ec.label.ifBlank { ec.id }, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Kind: ${ec.kind.name} · ${if (ec.visible) "Visible" else "Hidden"}",
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onJumpToExtraCols) {
                            Text("Edit in Extra Cols", fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        item(key = "add_extra_btn") {
            OutlinedButton(
                onClick = onJumpToExtraCols,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("r33_cols_open_extra")
            ) {
                Text("Naya 33 kV Extra / Calculated Column jodein (Extra Cols)", fontSize = 11.5.sp)
            }
        }
    }

    editing?.let { col ->
        Report33ColumnEditDialog(
            initial = col,
            customTokens = customTokens,
            tokenContext = tokenContext,
            onDismiss = { editing = null },
            onSave = { updated ->
                onUpdateHeaders(effective.map { if (it.id == updated.id) updated else it })
                editing = null
            }
        )
    }
}

@Composable
private fun Report33ColumnEditDialog(
    initial: Report33HeaderConfig,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    onDismiss: () -> Unit,
    onSave: (Report33HeaderConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    var label by remember { mutableStateOf(initial.label) }
    var widthStr by remember { mutableStateOf(if (initial.widthDp > 0) initial.widthDp.toString() else "") }
    var align by remember { mutableStateOf(initial.align) }
    var format by remember { mutableStateOf(initial.format) }
    var inputType by remember { mutableStateOf(initial.inputType) }
    var minNum by remember { mutableStateOf(initial.minNumber) }
    var maxNum by remember { mutableStateOf(initial.maxNumber) }
    var optionsCsv by remember { mutableStateOf(initial.options.joinToString(", ")) }
    var required by remember { mutableStateOf(initial.required) }
    var allowedMode by remember { mutableStateOf(initial.allowedMode) }
    var minLen by remember { mutableStateOf(if (initial.minLength > 0) initial.minLength.toString() else "") }
    var maxLen by remember { mutableStateOf(if (initial.maxLength > 0) initial.maxLength.toString() else "") }
    var regex by remember { mutableStateOf(initial.customRegex) }
    var errorMsg by remember { mutableStateOf(initial.customErrorMsg) }
    var defaultVal by remember { mutableStateOf(initial.defaultValue) }
    var overrideExpr by remember { mutableStateOf(initial.overrideExpr) }
    var conditionalRules by remember { mutableStateOf(initial.conditionalRules) }

    val tokenKeys = remember(customTokens) { customTokens.map { it.key } }
    val rowPlaceholders = remember {
        listOf("{value}", "{cb}", "{feeder}", "{substation}", "{scheduledSupply}", "{actualSupply}", "{compensated}", "{reason}", "{remarks}")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        modifier = Modifier
            .fillMaxWidth(0.96f)
            .systemBarsPadding()
            .imePadding()
            .padding(vertical = 8.dp),
        title = { Text("Edit 33 kV Col: ${initial.label.ifBlank { initial.id }} (${initial.id})", fontSize = 14.5.sp, fontWeight = FontWeight.Bold) },
        text = {
            val r33EditVScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawScrollIndicators(vScroll = r33EditVScroll)
                    .verticalScroll(r33EditVScroll)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Header Label (Headers tab ke sath synced)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthStr,
                        onValueChange = { widthStr = it.filter(Char::isDigit) },
                        label = { Text("Width dp (0=auto)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = defaultVal,
                        onValueChange = { defaultVal = it },
                        label = { Text("Default value (khali par)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Alignment", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("start" to "Left", "center" to "Center", "end" to "Right").forEach { (k, l) ->
                        FilterChip(
                            selected = align == k,
                            onClick = { align = k },
                            label = { Text(l, fontSize = 10.5.sp) }
                        )
                    }
                }

                Text("Display Format", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TokenFormat.entries.forEach { f ->
                        FilterChip(
                            selected = format == f,
                            onClick = { format = f },
                            label = { Text(f.raw.uppercase(), fontSize = 10.sp) }
                        )
                    }
                }

                HorizontalDivider(color = extra.gridBorder)
                Text("Value Override / Template", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(
                    value = overrideExpr,
                    onValueChange = { overrideExpr = it },
                    label = { Text("Override template / {token} (optional)") },
                    placeholder = { Text("e.g. {value} hrs ya {custom_token}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (rowPlaceholders + tokenKeys.map { "{$it}" }).forEach { ph ->
                        FilterChip(
                            selected = false,
                            onClick = { overrideExpr = if (overrideExpr.isBlank()) ph else "$overrideExpr $ph" },
                            label = { Text(ph, fontSize = 9.sp, fontFamily = JetBrainsMonoFont) }
                        )
                    }
                }

                HorizontalDivider(color = extra.gridBorder)
                Text("Allowed mode", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ColumnAllowedMode.entries.forEach { m ->
                        FilterChip(
                            selected = allowedMode == m,
                            onClick = { allowedMode = m },
                            label = { Text(m.raw.replace("_", " "), fontSize = 9.5.sp) }
                        )
                    }
                }
                DataTypeAndValidationSection(
                    inputType = inputType,
                    onInputTypeChange = { inputType = it },
                    optionsCsv = optionsCsv,
                    onOptionsCsvChange = { optionsCsv = it },
                    minNumber = minNum,
                    onMinNumberChange = { minNum = it },
                    maxNumber = maxNum,
                    onMaxNumberChange = { maxNum = it },
                    minLength = minLen.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                    onMinLengthChange = { minLen = if (it > 0) it.toString() else "" },
                    maxLength = maxLen.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                    onMaxLengthChange = { maxLen = if (it > 0) it.toString() else "" },
                    customRegex = regex,
                    onCustomRegexChange = { regex = it },
                    required = required,
                    onRequiredChange = { required = it },
                    customErrorMsg = errorMsg,
                    onCustomErrorMsgChange = { errorMsg = it },
                    testTagPrefix = "r33_col_dtype"
                )

                HorizontalDivider(color = extra.gridBorder)
                ConditioningRulesSection(
                    rules = conditionalRules,
                    onUpdateRules = { conditionalRules = it },
                    defaultSource = TokenSources.REPORT33,
                    defaultColumn = initial.id,
                    customTokens = customTokens,
                    tokenContext = tokenContext,
                    title = "Conditioning Rules (live 33 kV cell output)",
                    description = "Condition match hone par is column ki value automatically badal jayegi (first matching rule jeetta hai). Koi match na ho to default/calculated value rahegi.",
                    testTagPrefix = "r33_col_cond"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val opts = optionsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        initial.copy(
                            label = label.trim(),
                            widthDp = widthStr.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            align = align,
                            format = format,
                            inputType = inputType,
                            minNumber = minNum.trim(),
                            maxNumber = maxNum.trim(),
                            options = opts,
                            required = required,
                            allowedMode = allowedMode,
                            minLength = minLen.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            maxLength = maxLen.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            customRegex = regex.trim(),
                            customErrorMsg = errorMsg.trim(),
                            defaultValue = defaultVal,
                            overrideExpr = overrideExpr.trim(),
                            conditionalRules = conditionalRules
                        )
                    )
                },
                modifier = Modifier.testTag("r33_col_save_btn")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
