package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.example.core.config.DefaultConfig
import com.example.core.model.TableLayoutConfig
import com.example.ui.theme.LocalToolkitColors

private val EVENTS_LAYOUT_COLS = listOf(
    "cbNo" to "A · CB no.",
    "se" to "B · Se",
    "flag" to "C · Flag",
    "tak" to "D · Tak",
    "type" to "E · Type",
    "side" to "F · Side",
    "jackBusCb" to "G · Jack Bus CB",
    "check" to "H · Check",
    "actions" to "Actions"
)

private val FEEDERS_LAYOUT_COLS = listOf(
    "cbNo" to "A · CB no.",
    "kv" to "B · kV",
    "name" to "C · Name",
    "hideIn33kV" to "D · 33 kV Hide",
    "isJackBus" to "E · Jack Bus",
    "delete" to "Delete"
)

@Composable
fun TableLayoutEditor(
    eventsLayout: TableLayoutConfig,
    feedersLayout: TableLayoutConfig,
    onUpdateEventsLayout: (TableLayoutConfig) -> Unit,
    onUpdateFeedersLayout: (TableLayoutConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    var editingEvents by remember { mutableStateOf(true) }
    val layout = if (editingEvents) eventsLayout else feedersLayout
    val cols = if (editingEvents) EVENTS_LAYOUT_COLS else FEEDERS_LAYOUT_COLS
    val onUpdate = if (editingEvents) onUpdateEventsLayout else onUpdateFeedersLayout

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = editingEvents,
                        onClick = { editingEvents = true },
                        label = { Text("Events", fontSize = 11.sp) },
                        modifier = Modifier.testTag("cust_layout_events_chip")
                    )
                    FilterChip(
                        selected = !editingEvents,
                        onClick = { editingEvents = false },
                        label = { Text("Feeders", fontSize = 11.sp) },
                        modifier = Modifier.testTag("cust_layout_feeders_chip")
                    )
                }
                OutlinedButton(
                    onClick = {
                        onUpdate(
                            if (editingEvents) DefaultConfig.defaultEventsLayout()
                            else DefaultConfig.defaultFeedersLayout()
                        )
                    },
                    modifier = Modifier.testTag("cust_layout_reset_button")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text("Reset", fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = layout.rowHeightDp.toString(),
                            onValueChange = { raw ->
                                val parsed = raw.filter { it.isDigit() }.toIntOrNull()
                                if (parsed != null) {
                                    onUpdate(layout.copy(rowHeightDp = parsed.coerceIn(22, 96)))
                                } else if (raw.isEmpty()) {
                                    onUpdate(layout.copy(rowHeightDp = 34))
                                }
                            },
                            label = { Text("Row height (dp)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = if (layout.fontSizeSp % 1f == 0f) layout.fontSizeSp.toInt().toString() else layout.fontSizeSp.toString(),
                            onValueChange = { raw ->
                                val parsed = raw.toFloatOrNull()
                                if (parsed != null) {
                                    onUpdate(layout.copy(fontSizeSp = parsed.coerceIn(7f, 18f)))
                                }
                            },
                            label = { Text("Font size (sp)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wrap cell text", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Lamba text 2 lines me dikhega", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = layout.wrapText,
                            onCheckedChange = { onUpdate(layout.copy(wrapText = it)) },
                            modifier = Modifier.testTag("cust_layout_wrap_switch")
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Column widths (dp, 0 = auto)",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(cols, key = { it.first }) { (key, label) ->
            val current = layout.columnWidths[key] ?: 0
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = if (current == 0) "0" else current.toString(),
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        val num = digits.toIntOrNull() ?: 0
                        val nextMap = layout.columnWidths.toMutableMap()
                        if (num <= 0) nextMap.remove(key) else nextMap[key] = num.coerceIn(28, 280)
                        onUpdate(layout.copy(columnWidths = nextMap))
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("dp", fontSize = 10.sp) },
                    modifier = Modifier
                        .weight(0.6f)
                        .testTag("cust_layout_w_$key")
                )
            }
        }
    }
}
