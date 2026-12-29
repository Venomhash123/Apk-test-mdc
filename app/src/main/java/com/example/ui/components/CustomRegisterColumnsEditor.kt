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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CustomRegOp
import com.example.core.model.CustomRegScope
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.FeederRow
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenFormat
import com.example.ui.theme.LocalToolkitColors

private val REG_COL_EVENT_TYPES = listOf("ALL", "TR", "BD", "TRBD", "SD", "RO", "OP", "FR", "JB")
private val REG_COL_FORMATS = listOf(
    TokenFormat.HHMM to "0000",
    TokenFormat.DOT to "2.30",
    TokenFormat.MINUTES to "150m"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomRegisterColumnsEditor(
    columns: List<CustomRegisterColumnConfig>,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    registerBlocks: List<RegisterBlock> = emptyList(),
    feeders: List<FeederRow> = emptyList(),
    textTemplates: List<TextTemplateConfig> = emptyList(),
    onUpdate: (List<CustomRegisterColumnConfig>) -> Unit,
    registerHeaders: List<RegisterHeaderConfig> = emptyList(),
    onUpdateRegisterHeaders: ((List<RegisterHeaderConfig>) -> Unit)? = null
) {
    val extra = LocalToolkitColors.current
    var expandedId by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Pair<CustomRegisterColumnConfig, List<String>>?>(null) }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 140.dp),
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onUpdateRegisterHeaders != null) {
            item {
                BuiltInRegisterColumnsSection(
                    headers = registerHeaders,
                    customTokens = customTokens,
                    tokenContext = tokenContext,
                    onUpdateHeaders = onUpdateRegisterHeaders
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Custom Register Columns (${columns.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Button(
                    onClick = {
                        val id = "crc-${System.currentTimeMillis()}"
                        val next = CustomRegisterColumnConfig(
                            id = id,
                            header = "Col ${columns.size + 1}",
                            scope = CustomRegScope.PER_FEEDER,
                            types = listOf("ALL"),
                            operation = CustomRegOp.SUM_DURATION,
                            format = TokenFormat.HHMM
                        )
                        onUpdate(columns + next)
                        expandedId = id
                    },
                    modifier = Modifier.testTag("cust_regcol_add")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Add", fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }

        if (columns.isEmpty()) {
            item {
                Text(
                    text = "Abhi koi custom Register column nahi hai. Add dabakar static text, count, flags, duration ya 24h subtraction column banayein.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        itemsIndexed(columns, key = { _, c -> c.id }) { idx, col ->
            val isExpanded = expandedId == col.id
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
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
                            .clickable { expandedId = if (isExpanded) null else col.id },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = col.header.ifBlank { "Untitled" } +
                                    if (col.groupHeader.isNotBlank()) " · [${col.groupHeader}]" else "",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${col.operation.label} · ${if (col.scope == CustomRegScope.PER_FEEDER) "Per feeder" else "Per row"}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = col.visible,
                            onCheckedChange = { vis ->
                                val next = columns.toMutableList()
                                next[idx] = col.copy(visible = vis)
                                onUpdate(next)
                            },
                            modifier = Modifier.testTag("cust_regcol_vis_${col.id}")
                        )
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    val next = columns.toMutableList()
                                    val moved = next.removeAt(idx)
                                    next.add(idx - 1, moved)
                                    onUpdate(next)
                                }
                            },
                            enabled = idx > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                if (idx < columns.lastIndex) {
                                    val next = columns.toMutableList()
                                    val moved = next.removeAt(idx)
                                    next.add(idx + 1, moved)
                                    onUpdate(next)
                                }
                            },
                            enabled = idx < columns.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                val usages = HealthInspector.findCustomRegColUsages(col, customTokens, textTemplates)
                                pendingDelete = col to usages
                            }
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete column",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (isExpanded) {
                        val regFeedback = remember(col, registerBlocks, feeders, customTokens, tokenContext) {
                            HealthInspector.previewCustomRegisterColumn(
                                col = col,
                                registerBlocks = registerBlocks,
                                feeders = feeders,
                                customTokens = customTokens,
                                tokenContext = tokenContext
                            )
                        }
                        LivePreviewFeedbackCard(
                            feedback = regFeedback,
                            title = "Live Column Preview"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = col.header,
                                onValueChange = { v ->
                                    val next = columns.toMutableList()
                                    next[idx] = col.copy(header = v)
                                    onUpdate(next)
                                },
                                label = { Text("Header") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = col.groupHeader,
                                onValueChange = { v ->
                                    val next = columns.toMutableList()
                                    next[idx] = col.copy(groupHeader = v)
                                    onUpdate(next)
                                },
                                label = { Text("Group (optional)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("Scope", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(CustomRegScope.PER_FEEDER to "Per feeder", CustomRegScope.PER_ROW to "Per row").forEach { (sc, lbl) ->
                                FilterChip(
                                    selected = col.scope == sc,
                                    onClick = {
                                        val next = columns.toMutableList()
                                        next[idx] = col.copy(scope = sc)
                                        onUpdate(next)
                                    },
                                    label = { Text(lbl, fontSize = 11.sp) }
                                )
                            }
                        }

                        Text("Operation", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CustomRegOp.entries.forEach { op ->
                                FilterChip(
                                    selected = col.operation == op,
                                    onClick = {
                                        val next = columns.toMutableList()
                                        next[idx] = col.copy(operation = op)
                                        onUpdate(next)
                                    },
                                    label = { Text(op.label, fontSize = 10.5.sp) }
                                )
                            }
                        }

                        if (col.operation == CustomRegOp.STATIC) {
                            var staticField by remember(col.id) {
                                mutableStateOf(TextFieldValue(col.staticText, TextRange(col.staticText.length)))
                            }
                            val syncedStatic = syncTextFieldValue(staticField, col.staticText)
                            if (syncedStatic !== staticField) {
                                staticField = syncedStatic
                            }
                            OutlinedTextField(
                                value = staticField,
                                onValueChange = { fv ->
                                    staticField = fv
                                    if (fv.text != col.staticText) {
                                        val next = columns.toMutableList()
                                        next[idx] = col.copy(staticText = fv.text)
                                        onUpdate(next)
                                    }
                                },
                                label = { Text("Static text (tokens supported)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (tokenContext != null && customTokens.isNotEmpty()) {
                                InsertTokenButton(
                                    tokens = customTokens,
                                    tokenContext = tokenContext,
                                    onInsert = { ref ->
                                        val inserted = insertTextAtCursor(staticField, ref)
                                        staticField = inserted
                                        val next = columns.toMutableList()
                                        next[idx] = col.copy(staticText = inserted.text)
                                        onUpdate(next)
                                    }
                                )
                            }
                        } else {
                            Text(
                                "Types (empty = match nothing)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                REG_COL_EVENT_TYPES.forEach { t ->
                                    val selected = col.types.any { it.equals(t, ignoreCase = true) }
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            val updatedTypes = toggleTypeSelection(col.types, t)
                                            val next = columns.toMutableList()
                                            next[idx] = col.copy(types = updatedTypes)
                                            onUpdate(next)
                                        },
                                        label = { Text(t, fontSize = 10.5.sp) }
                                    )
                                }
                            }

                            if (col.operation == CustomRegOp.SUBTRACT_TYPES) {
                                Text(
                                    "Subtract types",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    REG_COL_EVENT_TYPES.forEach { t ->
                                        val selected = col.subtractTypes.any { it.equals(t, ignoreCase = true) }
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                val updatedTypes = toggleTypeSelection(col.subtractTypes, t)
                                                val next = columns.toMutableList()
                                                next[idx] = col.copy(subtractTypes = updatedTypes)
                                                onUpdate(next)
                                            },
                                            label = { Text(t, fontSize = 10.5.sp) }
                                        )
                                    }
                                }
                            }

                            if (col.operation in listOf(
                                    CustomRegOp.SUM_DURATION,
                                    CustomRegOp.SUBTRACT_FROM_24H,
                                    CustomRegOp.SUBTRACT_TYPES
                                )
                            ) {
                                Text("Format", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    REG_COL_FORMATS.forEach { (fmt, lbl) ->
                                        FilterChip(
                                            selected = col.format == fmt,
                                            onClick = {
                                                val next = columns.toMutableList()
                                                next[idx] = col.copy(format = fmt)
                                                onUpdate(next)
                                            },
                                            label = { Text(lbl, fontSize = 11.sp) }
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

    pendingDelete?.let { (col, usages) ->
        val msg = if (usages.isEmpty()) {
            "Register column \"${col.header}\" ko delete karein?"
        } else {
            "\"${col.header}\" yahan use ho raha hai:\n• ${usages.joinToString("\n• ")}\nDelete karne par wahan value nahi aayegi. Phir bhi delete karein?"
        }
        ConfirmActionDialog(
            title = "Register column delete karein?",
            message = msg,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDelete = null
                onUpdate(columns.filterNot { it.id == col.id })
                if (expandedId == col.id) expandedId = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

private fun toggleTypeSelection(current: List<String>, clicked: String): List<String> {
    if (clicked == "ALL") {
        return if (current.any { it.equals("ALL", ignoreCase = true) }) emptyList() else listOf("ALL")
    }
    val withoutAll = current.filterNot { it.equals("ALL", ignoreCase = true) }.toMutableList()
    val existing = withoutAll.indexOfFirst { it.equals(clicked, ignoreCase = true) }
    if (existing >= 0) withoutAll.removeAt(existing) else withoutAll.add(clicked)
    return withoutAll
}
