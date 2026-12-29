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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Restore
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.window.DialogProperties
import com.example.core.config.DefaultConfig
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.model.CustomTokenConfig
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.TokenFormat
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun BuiltInRegisterColumnsSection(
    headers: List<RegisterHeaderConfig>,
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    onUpdateHeaders: (List<RegisterHeaderConfig>) -> Unit
) {
    val extra = LocalToolkitColors.current
    val effective = remember(headers) { headers.ifEmpty { DefaultConfig.defaultRegisterHeaders() } }
    var editing by remember { mutableStateOf<RegisterHeaderConfig?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = extra.validBadgeBg.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Auto-sync: Yahan kisi bhi built-in Register column ka header/label badalne se Headers tab, Register table aur PDF sab automatically update ho jayenge.",
                fontSize = 10.5.sp,
                color = extra.validBadgeText,
                modifier = Modifier.padding(8.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Existing Register Columns (${effective.count { !it.deleted }})",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedButton(
                onClick = { onUpdateHeaders(DefaultConfig.defaultRegisterHeaders()) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .testTag("reg_builtin_restore_defaults")
            ) {
                Icon(Icons.Rounded.Restore, contentDescription = "Restore defaults", modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Restore", fontSize = 10.5.sp)
            }
        }

        effective.forEachIndexed { idx, h ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (h.deleted) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reg_builtin_card_${h.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. " + h.label.replace("\n", " ").ifBlank { h.id } + if (h.deleted) " (Deleted)" else "",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (h.deleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append("ID: ${h.id}")
                                    append(" · ${h.inputType.label}")
                                    if (h.groupLabel.isNotBlank()) append(" · Grp: ${h.groupLabel}")
                                    if (h.widthDp > 0) append(" · W:${h.widthDp}dp")
                                    if (h.required) append(" · Req")
                                    if (h.staticOverride.isNotBlank()) append(" · Override")
                                    if (h.conditionalRules.isNotEmpty()) append(" · ${h.conditionalRules.size} Rule(s)")
                                },
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (h.deleted) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateHeaders(effective.map { if (it.id == h.id) it.copy(deleted = false, visible = true) else it })
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 38.dp)
                            ) { Text("Restore", fontSize = 10.5.sp) }
                        } else {
                            Switch(
                                checked = h.visible,
                                onCheckedChange = { c ->
                                    onUpdateHeaders(effective.map { if (it.id == h.id) it.copy(visible = c) else it })
                                },
                                modifier = Modifier.testTag("reg_builtin_vis_${h.id}")
                            )
                        }
                    }
                    if (!h.deleted) {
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
                                    val itm = m.removeAt(idx)
                                    m.add(idx - 1, itm)
                                    onUpdateHeaders(m)
                                }
                            ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp)) }
                            IconButton(
                                enabled = idx < effective.lastIndex,
                                onClick = {
                                    val m = effective.toMutableList()
                                    val itm = m.removeAt(idx)
                                    m.add(idx + 1, itm)
                                    onUpdateHeaders(m)
                                }
                            ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp)) }
                            IconButton(
                                onClick = { editing = h },
                                modifier = Modifier.testTag("reg_builtin_edit_${h.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit Register column", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    onUpdateHeaders(effective.map { if (it.id == h.id) it.copy(deleted = true, visible = false) else it })
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete column", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { col ->
        BuiltInRegisterColEditDialog(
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
private fun BuiltInRegisterColEditDialog(
    initial: RegisterHeaderConfig,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    onDismiss: () -> Unit,
    onSave: (RegisterHeaderConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    var label by remember { mutableStateOf(initial.label) }
    var groupLabel by remember { mutableStateOf(initial.groupLabel) }
    var subSe by remember { mutableStateOf(initial.subLabels["se"].orEmpty()) }
    var subTak by remember { mutableStateOf(initial.subLabels["tak"].orEmpty()) }
    var subDur by remember { mutableStateOf(initial.subLabels["dur"].orEmpty()) }
    var widthStr by remember { mutableStateOf(if (initial.widthDp > 0) initial.widthDp.toString() else "") }
    var format by remember { mutableStateOf(initial.format) }
    var staticOverride by remember { mutableStateOf(initial.staticOverride) }
    var inputType by remember { mutableStateOf(initial.inputType) }
    var optionsCsv by remember { mutableStateOf(initial.options.joinToString(", ")) }
    var minNumber by remember { mutableStateOf(initial.minNumber) }
    var maxNumber by remember { mutableStateOf(initial.maxNumber) }
    var minLength by remember { mutableStateOf(initial.minLength) }
    var maxLength by remember { mutableStateOf(initial.maxLength) }
    var customRegex by remember { mutableStateOf(initial.customRegex) }
    var required by remember { mutableStateOf(initial.required) }
    var customErr by remember { mutableStateOf(initial.customErrorMsg) }
    var conditionalRules by remember { mutableStateOf(initial.conditionalRules) }
    val isGroup = initial.id in setOf("trip", "bd", "sd", "ro")

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        modifier = Modifier
            .fillMaxWidth(0.96f)
            .systemBarsPadding()
            .imePadding()
            .padding(vertical = 8.dp),
        title = { Text("Edit Register Col: ${initial.id}", fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            val editVScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawScrollIndicators(vScroll = editVScroll)
                    .verticalScroll(editVScroll)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Header Label (Headers tab ke sath synced)") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (isGroup) {
                    OutlinedTextField(
                        value = groupLabel,
                        onValueChange = { groupLabel = it },
                        label = { Text("Group Title Override (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (initial.id == "trip") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = subSe, onValueChange = { subSe = it }, label = { Text("Se") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = subTak, onValueChange = { subTak = it }, label = { Text("Tak") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = subDur, onValueChange = { subDur = it }, label = { Text("Dur") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
                OutlinedTextField(
                    value = widthStr,
                    onValueChange = { widthStr = it.filter(Char::isDigit) },
                    label = { Text("Width dp (0 = default/layout)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Format", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (initial.id == "cb") {
                        "Safety: CB number par time format nahi lagta (purani setting me HHMM dikhe tab bhi CB nahi badlega; default RAW rakhein)."
                    } else {
                        "Safety: Sirf duration (dur) aur totals par lagta hai — clock time (se/tak), \"NIL\", \"-\", aur CB number safe rehte hain. Format / Override / Rules ab live table, PDF aur Text Report me chalte hain."
                    },
                    fontSize = 9.5.sp,
                    lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(TokenFormat.RAW, TokenFormat.HHMM, TokenFormat.DOT, TokenFormat.MINUTES).forEach { f ->
                        FilterChip(
                            selected = format == f,
                            onClick = { format = f },
                            label = { Text(f.raw.uppercase(), fontSize = 10.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = staticOverride,
                    onValueChange = { staticOverride = it },
                    label = { Text("Static Override / {token} (optional)") },
                    placeholder = { Text("e.g. {value} ya {custom_token}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val rowPlaceholders = remember {
                    listOf(
                        "{value}", "{cb}", "{feeder}",
                        "{tripDur}", "{bdDur}", "{sdDur}", "{roDur}",
                        "{totalWithRo}", "{totalWithoutRo}", "{usefulSupply}"
                    )
                }
                val tokenKeys = remember(customTokens) { customTokens.map { it.key }.filter { it.isNotBlank() } }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (rowPlaceholders + tokenKeys.map { "{$it}" }).forEach { ph ->
                        FilterChip(
                            selected = false,
                            onClick = { staticOverride = if (staticOverride.isBlank()) ph else "$staticOverride $ph" },
                            label = { Text(ph, fontSize = 9.sp, fontFamily = JetBrainsMonoFont) }
                        )
                    }
                }

                HorizontalDivider(color = extra.gridBorder)
                DataTypeAndValidationSection(
                    inputType = inputType,
                    onInputTypeChange = { inputType = it },
                    optionsCsv = optionsCsv,
                    onOptionsCsvChange = { optionsCsv = it },
                    minNumber = minNumber,
                    onMinNumberChange = { minNumber = it },
                    maxNumber = maxNumber,
                    onMaxNumberChange = { maxNumber = it },
                    minLength = minLength,
                    onMinLengthChange = { minLength = it },
                    maxLength = maxLength,
                    onMaxLengthChange = { maxLength = it },
                    customRegex = customRegex,
                    onCustomRegexChange = { customRegex = it },
                    required = required,
                    onRequiredChange = { required = it },
                    customErrorMsg = customErr,
                    onCustomErrorMsgChange = { customErr = it },
                    testTagPrefix = "reg_col_dtype"
                )

                HorizontalDivider(color = extra.gridBorder)
                ConditioningRulesSection(
                    rules = conditionalRules,
                    onUpdateRules = { conditionalRules = it },
                    defaultSource = TokenSources.REGISTER,
                    defaultColumn = initial.id,
                    customTokens = customTokens,
                    tokenContext = tokenContext,
                    title = "Conditioning Rules (IF / ELSE IF)",
                    description = "Condition match hone par Register column ka output ya validation rule automatically customize karein.",
                    testTagPrefix = "reg_col_cond"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val subs = LinkedHashMap(initial.subLabels)
                    if (subSe.isNotBlank()) subs["se"] = subSe.trim() else subs.remove("se")
                    if (subTak.isNotBlank()) subs["tak"] = subTak.trim() else subs.remove("tak")
                    if (subDur.isNotBlank()) subs["dur"] = subDur.trim() else subs.remove("dur")
                    val opts = optionsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        initial.copy(
                            label = label,
                            groupLabel = groupLabel.trim(),
                            subLabels = subs,
                            widthDp = widthStr.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            format = format,
                            staticOverride = staticOverride.trim(),
                            inputType = inputType,
                            options = opts,
                            minNumber = minNumber.trim(),
                            maxNumber = maxNumber.trim(),
                            minLength = minLength,
                            maxLength = maxLength,
                            customRegex = customRegex.trim(),
                            required = required,
                            customErrorMsg = customErr.trim(),
                            conditionalRules = conditionalRules
                        )
                    )
                },
                modifier = Modifier.testTag("reg_builtin_save_btn")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
