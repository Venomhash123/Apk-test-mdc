package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import com.example.core.config.DefaultConfig
import com.example.core.engine.HealthInspector
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TokenFormat
import com.example.ui.theme.LocalToolkitColors

@Composable
fun Report33ColumnsEditor(
    headers: List<Report33HeaderConfig>,
    onUpdateHeaders: (List<Report33HeaderConfig>) -> Unit,
    onJumpToExtraCols: () -> Unit = {}
) {
    val extra = LocalToolkitColors.current
    val effective = remember(headers) { headers.ifEmpty { DefaultConfig.defaultReport33Headers() } }
    var editing by remember { mutableStateOf<Report33HeaderConfig?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = extra.validBadgeBg.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Auto-sync: Yahan 33 kV column ka naam, visibility, order, width, rules ya delete badalne se Headers tab, 33 kV Report screen aur PDF sab automatically update ho jayenge.",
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
                text = "33 kV Report Columns (${effective.count { !it.deleted }})",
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

        effective.forEachIndexed { idx, col ->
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
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = col.label.ifBlank { col.id } + if (col.deleted) " (Deleted)" else "",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (col.deleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append("ID: ${col.id}")
                                    if (col.widthDp > 0) append(" · W:${col.widthDp}dp")
                                    append(" · ${col.format.raw.uppercase()}")
                                    if (col.required) append(" · Req")
                                    if (col.overrideExpr.isNotBlank()) append(" · Override")
                                    if (col.customRegex.isNotBlank()) append(" · Regex")
                                },
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (col.deleted) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateHeaders(effective.map { if (it.id == col.id) it.copy(deleted = false, visible = true) else it })
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                Text("Restore", fontSize = 10.5.sp)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = col.visible,
                                    onCheckedChange = { checked ->
                                        onUpdateHeaders(effective.map { if (it.id == col.id) it.copy(visible = checked) else it })
                                    },
                                    modifier = Modifier.testTag("r33_col_vis_${col.id}")
                                )
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val m = effective.toMutableList()
                                        val item = m.removeAt(idx)
                                        m.add(idx - 1, item)
                                        onUpdateHeaders(m)
                                    }
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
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
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { editing = col }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit column", modifier = Modifier.size(16.dp))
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
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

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

    editing?.let { col ->
        Report33ColumnEditDialog(
            initial = col,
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
    onDismiss: () -> Unit,
    onSave: (Report33HeaderConfig) -> Unit
) {
    var label by remember { mutableStateOf(initial.label) }
    var widthStr by remember { mutableStateOf(if (initial.widthDp > 0) initial.widthDp.toString() else "") }
    var align by remember { mutableStateOf(initial.align) }
    var format by remember { mutableStateOf(initial.format) }
    var required by remember { mutableStateOf(initial.required) }
    var allowedMode by remember { mutableStateOf(initial.allowedMode) }
    var minLen by remember { mutableStateOf(if (initial.minLength > 0) initial.minLength.toString() else "") }
    var maxLen by remember { mutableStateOf(if (initial.maxLength > 0) initial.maxLength.toString() else "") }
    var regex by remember { mutableStateOf(initial.customRegex) }
    var errorMsg by remember { mutableStateOf(initial.customErrorMsg) }
    var defaultVal by remember { mutableStateOf(initial.defaultValue) }
    var overrideExpr by remember { mutableStateOf(initial.overrideExpr) }

    val regexFeedback = remember(regex) { HealthInspector.validateCustomRegex(regex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit 33 kV Col: ${initial.id}", fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        label = { Text("Default value") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Alignment", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("start" to "Left", "center" to "Center", "end" to "Right").forEach { (k, l) ->
                        FilterChip(
                            selected = align == k,
                            onClick = { align = k },
                            label = { Text(l, fontSize = 11.sp) }
                        )
                    }
                }
                Text("Format", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TokenFormat.entries.forEach { f ->
                        FilterChip(
                            selected = format == f,
                            onClick = { format = f },
                            label = { Text(f.raw.uppercase(), fontSize = 10.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = overrideExpr,
                    onValueChange = { overrideExpr = it },
                    label = { Text("Override template / token (optional)") },
                    placeholder = { Text("e.g. {custom_token} ya text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Required rule", fontSize = 12.sp)
                    Switch(checked = required, onCheckedChange = { required = it })
                }
                Text("Allowed mode", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ColumnAllowedMode.ANY, ColumnAllowedMode.DIGITS_ONLY, ColumnAllowedMode.HHMM, ColumnAllowedMode.REGEX).forEach { m ->
                        FilterChip(
                            selected = allowedMode == m,
                            onClick = { allowedMode = m },
                            label = { Text(m.raw.replace("_", " "), fontSize = 9.5.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minLen,
                        onValueChange = { minLen = it.filter(Char::isDigit) },
                        label = { Text("Min len") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxLen,
                        onValueChange = { maxLen = it.filter(Char::isDigit) },
                        label = { Text("Max len") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = regex,
                    onValueChange = { regex = it },
                    label = { Text("Custom Regex (optional)") },
                    isError = !regexFeedback.isSuccess,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!regexFeedback.isSuccess) {
                    Text(regexFeedback.errors.firstOrNull().orEmpty(), fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                }
                OutlinedTextField(
                    value = errorMsg,
                    onValueChange = { errorMsg = it },
                    label = { Text("Custom Error Message") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            label = label.trim(),
                            widthDp = widthStr.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            align = align,
                            format = format,
                            required = required,
                            allowedMode = allowedMode,
                            minLength = minLen.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            maxLength = maxLen.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            customRegex = regex.trim(),
                            customErrorMsg = errorMsg.trim(),
                            defaultValue = defaultVal,
                            overrideExpr = overrideExpr.trim()
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
