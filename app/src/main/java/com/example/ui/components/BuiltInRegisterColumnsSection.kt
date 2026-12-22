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
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.TokenFormat
import com.example.ui.theme.LocalToolkitColors

@Composable
fun BuiltInRegisterColumnsSection(
    headers: List<RegisterHeaderConfig>,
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = h.label.replace("\n", " ").ifBlank { h.id } + if (h.deleted) " (Deleted)" else "",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (h.deleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = buildString {
                                append("ID: ${h.id}")
                                if (h.groupLabel.isNotBlank()) append(" · Grp: ${h.groupLabel}")
                                if (h.widthDp > 0) append(" · W:${h.widthDp}dp")
                                if (h.staticOverride.isNotBlank()) append(" · Override")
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
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 34.dp)
                        ) { Text("Restore", fontSize = 10.sp) }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = h.visible,
                                onCheckedChange = { c ->
                                    onUpdateHeaders(effective.map { if (it.id == h.id) it.copy(visible = c) else it })
                                },
                                modifier = Modifier.testTag("reg_builtin_vis_${h.id}")
                            )
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val m = effective.toMutableList()
                                    val itm = m.removeAt(idx)
                                    m.add(idx - 1, itm)
                                    onUpdateHeaders(m)
                                }
                            ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(15.dp)) }
                            IconButton(
                                enabled = idx < effective.lastIndex,
                                onClick = {
                                    val m = effective.toMutableList()
                                    val itm = m.removeAt(idx)
                                    m.add(idx + 1, itm)
                                    onUpdateHeaders(m)
                                }
                            ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(15.dp)) }
                            IconButton(onClick = { editing = h }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit Register column", modifier = Modifier.size(15.dp))
                            }
                            IconButton(
                                onClick = {
                                    onUpdateHeaders(effective.map { if (it.id == h.id) it.copy(deleted = true, visible = false) else it })
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete column", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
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
    onDismiss: () -> Unit,
    onSave: (RegisterHeaderConfig) -> Unit
) {
    var label by remember { mutableStateOf(initial.label) }
    var groupLabel by remember { mutableStateOf(initial.groupLabel) }
    var subSe by remember { mutableStateOf(initial.subLabels["se"].orEmpty()) }
    var subTak by remember { mutableStateOf(initial.subLabels["tak"].orEmpty()) }
    var subDur by remember { mutableStateOf(initial.subLabels["dur"].orEmpty()) }
    var widthStr by remember { mutableStateOf(if (initial.widthDp > 0) initial.widthDp.toString() else "") }
    var format by remember { mutableStateOf(initial.format) }
    var staticOverride by remember { mutableStateOf(initial.staticOverride) }
    var customErr by remember { mutableStateOf(initial.customErrorMsg) }
    val isGroup = initial.id in setOf("trip", "bd", "sd", "ro")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Register Col: ${initial.id}", fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TokenFormat.HHMM, TokenFormat.DOT, TokenFormat.MINUTES, TokenFormat.RAW).forEach { f ->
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
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customErr,
                    onValueChange = { customErr = it },
                    label = { Text("Custom validation note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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
                    onSave(
                        initial.copy(
                            label = label,
                            groupLabel = groupLabel.trim(),
                            subLabels = subs,
                            widthDp = widthStr.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            format = format,
                            staticOverride = staticOverride.trim(),
                            customErrorMsg = customErr.trim()
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
