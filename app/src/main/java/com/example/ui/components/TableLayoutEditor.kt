package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.TableLayoutConfig
import com.example.ui.theme.LocalToolkitColors

private val EVENTS_LAYOUT_COLS = listOf(
    "cbNo" to "A · CB no.",
    "se" to "B · Se",
    "flag" to "C · Flag",
    "tak" to "D · Tak",
    "type" to "E · Type",
    "side" to "F · कारण (Reason)",
    "reason" to "G · Remark",
    "jackBusCb" to "H · Jack Bus CB",
    "check" to "I · Check",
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

private val REGISTER_LAYOUT_COLS = listOf(
    "cb" to "CB",
    "tripSe" to "Trip/Time (Se/Tak/Dur)",
    "tripFlag" to "Trip फ्लैग",
    "bdReason" to "BD कारण",
    "sdReason" to "SD Reason",
    "roType" to "RO Type",
    "roReason" to "RO कारण",
    "totalWithRo" to "Totals (RO+/-)",
    "usefulSupply" to "Useful Supply"
)

private val REPORT33_LAYOUT_COLS = listOf(
    "substation" to "Substation",
    "feederDisplay" to "Feeder Name",
    "scheduledSupply" to "Scheduled",
    "actualSupply" to "Actual",
    "compensated" to "Compensated",
    "reason" to "Reason",
    "remarks" to "Remarks"
)

private fun computeBestFitWidths(
    isEvents: Boolean,
    fontSp: Float,
    events: List<EventRow>,
    feeders: List<FeederRow>
): Map<String, Int> {
    val charPx = (fontSp * 0.65f).coerceAtLeast(6f)
    fun fit(samples: List<String>, minDp: Int, maxDp: Int): Int {
        val maxLen = samples.maxOfOrNull { it.length } ?: 0
        return (maxLen * charPx + 20f).toInt().coerceIn(minDp, maxDp)
    }
    return if (isEvents) {
        mapOf(
            "cbNo" to fit(events.map { it.cbNo } + "CB no.", 48, 120),
            "se" to fit(events.map { it.se } + "Se (hhmm)", 62, 110),
            "flag" to fit(events.map { it.flag } + "Flag", 54, 140),
            "tak" to fit(events.map { it.tak } + "Tak", 62, 110),
            "type" to fit(events.map { it.type } + "Type", 54, 110),
            "side" to fit(events.map { it.side } + "कारण (Reason)", 64, 128),
            "jackBusCb" to fit(events.map { it.jackBusCb } + "JB CB", 56, 110),
            "check" to 148,
            "actions" to 64
        )
    } else {
        mapOf(
            "cbNo" to fit(feeders.map { it.cbNo } + "CB no.", 46, 110),
            "kv" to fit(feeders.map { it.kv } + "kV (11/33/132)", 64, 110),
            "name" to fit(feeders.map { it.name } + "Feeder Name", 90, 220),
            "hideIn33kV" to 88,
            "isJackBus" to 66,
            "delete" to 34
        )
    }
}

@Composable
fun TableLayoutEditor(
    eventsLayout: TableLayoutConfig,
    feedersLayout: TableLayoutConfig,
    onUpdateEventsLayout: (TableLayoutConfig) -> Unit,
    onUpdateFeedersLayout: (TableLayoutConfig) -> Unit,
    events: List<EventRow> = emptyList(),
    feeders: List<FeederRow> = emptyList(),
    eventsDefaultRows: Int = 12,
    eventsMaxRows: Int = 150,
    feedersMaxRows: Int = 30,
    onUpdateRowLimits: (defaultRows: Int, maxEvents: Int, maxFeeders: Int) -> Unit = { _, _, _ -> },
    registerLayout: TableLayoutConfig = DefaultConfig.defaultRegisterLayout(),
    report33Layout: TableLayoutConfig = DefaultConfig.defaultReport33Layout(),
    onUpdateRegisterLayout: (TableLayoutConfig) -> Unit = {},
    onUpdateReport33Layout: (TableLayoutConfig) -> Unit = {}
) {
    val extra = LocalToolkitColors.current
    var target by remember { mutableStateOf("events") } // events | feeders | register | report33
    val layout = when (target) {
        "feeders" -> feedersLayout
        "register" -> registerLayout
        "report33" -> report33Layout
        else -> eventsLayout
    }
    val cols = when (target) {
        "feeders" -> FEEDERS_LAYOUT_COLS
        "register" -> REGISTER_LAYOUT_COLS
        "report33" -> REPORT33_LAYOUT_COLS
        else -> EVENTS_LAYOUT_COLS
    }
    val onUpdate: (TableLayoutConfig) -> Unit = when (target) {
        "feeders" -> onUpdateFeedersLayout
        "register" -> onUpdateRegisterLayout
        "report33" -> onUpdateReport33Layout
        else -> onUpdateEventsLayout
    }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 140.dp),
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = target == "events",
                        onClick = { target = "events" },
                        label = { Text("Events", fontSize = 10.5.sp) },
                        modifier = Modifier.testTag("cust_layout_events_chip")
                    )
                    FilterChip(
                        selected = target == "feeders",
                        onClick = { target = "feeders" },
                        label = { Text("Feeders", fontSize = 10.5.sp) },
                        modifier = Modifier.testTag("cust_layout_feeders_chip")
                    )
                    FilterChip(
                        selected = target == "register",
                        onClick = { target = "register" },
                        label = { Text("Register", fontSize = 10.5.sp) },
                        modifier = Modifier.testTag("cust_layout_register_chip")
                    )
                    FilterChip(
                        selected = target == "report33",
                        onClick = { target = "report33" },
                        label = { Text("33 kV", fontSize = 10.5.sp) },
                        modifier = Modifier.testTag("cust_layout_report33_chip")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(
                        onClick = {
                            onUpdate(
                                when (target) {
                                    "feeders" -> DefaultConfig.defaultFeedersLayout()
                                    "register" -> DefaultConfig.defaultRegisterLayout()
                                    "report33" -> DefaultConfig.defaultReport33Layout()
                                    else -> DefaultConfig.defaultEventsLayout()
                                }
                            )
                        },
                        modifier = Modifier.testTag("cust_layout_reset_button")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text("Reset $target", fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
                    }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = layout.rowHeightDp <= 0,
                            onClick = {
                                onUpdate(
                                    layout.copy(rowHeightDp = if (layout.rowHeightDp <= 0) 34 else 0)
                                )
                            },
                            label = { Text("Auto height", fontSize = 10.5.sp) },
                            modifier = Modifier.testTag("cust_layout_auto_height_chip")
                        )
                        Text(
                            text = if (layout.rowHeightDp <= 0) "Text ke hisaab se badhegi" else "${layout.rowHeightDp} dp fixed",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = if (layout.rowHeightDp <= 0) "" else layout.rowHeightDp.toString(),
                            onValueChange = { raw ->
                                val parsed = raw.filter { it.isDigit() }.toIntOrNull()
                                if (parsed != null) {
                                    val nextH = if (parsed == 0) 0 else parsed.coerceIn(22, 96)
                                    onUpdate(layout.copy(rowHeightDp = nextH))
                                } else if (raw.isEmpty()) {
                                    onUpdate(layout.copy(rowHeightDp = 0))
                                }
                            },
                            label = { Text("Row height (0=Auto)") },
                            placeholder = { Text("Auto") },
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
                            Text("Lamba text multiple lines me dikhega", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = layout.wrapText,
                            onCheckedChange = { onUpdate(layout.copy(wrapText = it)) },
                            modifier = Modifier.testTag("cust_layout_wrap_switch")
                        )
                    }
                    if (target == "register" || target == "report33") {
                        OutlinedTextField(
                            value = if (layout.headerHeightDp <= 0) "" else layout.headerHeightDp.toString(),
                            onValueChange = { raw ->
                                val parsed = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                                onUpdate(layout.copy(headerHeightDp = if (parsed == 0) 0 else parsed.coerceIn(22, 90)))
                            },
                            label = { Text("Header height dp (0=Auto)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (target == "register") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Show Feeder Block Heading", fontSize = 11.5.sp)
                            Switch(checked = layout.showBlockHeading, onCheckedChange = { onUpdate(layout.copy(showBlockHeading = it)) })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Show Note Rows (JB / special)", fontSize = 11.5.sp)
                            Switch(checked = layout.showNotes, onCheckedChange = { onUpdate(layout.copy(showNotes = it)) })
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val widths = when (target) {
                                    "events" -> computeBestFitWidths(true, layout.fontSizeSp, events, feeders)
                                    "feeders" -> computeBestFitWidths(false, layout.fontSizeSp, events, feeders)
                                    "register" -> mapOf("cb" to 45, "tripSe" to 40, "tripFlag" to 54, "bdReason" to 68, "sdReason" to 68, "roType" to 40, "roReason" to 64, "totalWithRo" to 52, "usefulSupply" to 52)
                                    else -> mapOf("substation" to 72, "feederDisplay" to 108, "scheduledSupply" to 60, "actualSupply" to 60, "compensated" to 68, "reason" to 100, "remarks" to 210)
                                }
                                onUpdate(layout.copy(columnWidths = widths))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cust_layout_best_fit")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Best fit", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                onUpdateEventsLayout(eventsLayout.copy(rowHeightDp = layout.rowHeightDp, fontSizeSp = layout.fontSizeSp, wrapText = layout.wrapText))
                                onUpdateFeedersLayout(feedersLayout.copy(rowHeightDp = layout.rowHeightDp, fontSizeSp = layout.fontSizeSp, wrapText = layout.wrapText))
                                onUpdateRegisterLayout(registerLayout.copy(rowHeightDp = layout.rowHeightDp, fontSizeSp = layout.fontSizeSp, wrapText = layout.wrapText))
                                onUpdateReport33Layout(report33Layout.copy(rowHeightDp = layout.rowHeightDp, fontSizeSp = layout.fontSizeSp, wrapText = layout.wrapText))
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("cust_layout_apply_all")
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sab par lagayein", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Row Limits Card (#8)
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
                    Text(
                        text = "Row Limits (Clear & Max)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = eventsDefaultRows.toString(),
                            onValueChange = { raw ->
                                val parsed = raw.filter { it.isDigit() }.toIntOrNull()
                                if (parsed != null) {
                                    onUpdateRowLimits(parsed.coerceIn(1, eventsMaxRows), eventsMaxRows, feedersMaxRows)
                                }
                            },
                            label = { Text("Default Ev", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cust_limit_default_events")
                        )
                        OutlinedTextField(
                            value = eventsMaxRows.toString(),
                            onValueChange = { raw ->
                                val parsed = raw.filter { it.isDigit() }.toIntOrNull()
                                if (parsed != null) {
                                    val clampedMax = parsed.coerceIn(1, 500)
                                    onUpdateRowLimits(eventsDefaultRows.coerceIn(1, clampedMax), clampedMax, feedersMaxRows)
                                }
                            },
                            label = { Text("Max Ev (1..500)", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cust_limit_max_events")
                        )
                        OutlinedTextField(
                            value = feedersMaxRows.toString(),
                            onValueChange = { raw ->
                                val parsed = raw.filter { it.isDigit() }.toIntOrNull()
                                if (parsed != null) {
                                    onUpdateRowLimits(eventsDefaultRows, eventsMaxRows, parsed.coerceIn(1, 100))
                                }
                            },
                            label = { Text("Max Fd (1..100)", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cust_limit_max_feeders")
                        )
                    }
                }
            }
        }

        item {
            HorizontalDivider(color = extra.gridBorder)
            Text(
                text = "Column widths (dp, 0 = auto)",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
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

        if (target == "register" || target == "report33") {
            item {
                Spacer(Modifier.size(4.dp))
                HorizontalDivider(color = extra.gridBorder)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, extra.gridBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "PDF Summary Item Block (optional)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "PDF ke end me har event/feeder/row ki formatted summary list print karein (khali = band).",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = layout.pdfSummaryTitle,
                            onValueChange = { onUpdate(layout.copy(pdfSummaryTitle = it)) },
                            label = { Text("Summary heading (e.g. Feeder Trips Summary)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_layout_pdf_sum_title")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf(
                                "events" to "Events",
                                "feeders" to "Feeders",
                                "report33" to "33 kV",
                                "register" to "Register"
                            ).forEach { (k, lbl) ->
                                FilterChip(
                                    selected = layout.pdfSummarySource.ifBlank { "events" }.equals(k, true),
                                    onClick = { onUpdate(layout.copy(pdfSummarySource = k)) },
                                    label = { Text(lbl, fontSize = 10.sp) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = layout.pdfSummaryTemplate,
                            onValueChange = { onUpdate(layout.copy(pdfSummaryTemplate = it)) },
                            label = { Text("Item template (e.g. • CB-{cbNo} {se}-{tak} {type} {evRemark})") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_layout_pdf_sum_tpl")
                        )
                        Text(
                            text = "Include filter (optional — 22 filters):",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = layout.pdfSummaryFilterField,
                            onValueChange = { onUpdate(layout.copy(pdfSummaryFilterField = it)) },
                            label = { Text("Filter field (e.g. kv, type, cbNo, usefulSupply)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            com.example.core.engine.ROW_FILTER_OPS.forEach { (opKey, lbl) ->
                                FilterChip(
                                    selected = layout.pdfSummaryFilterOp.equals(opKey, true),
                                    onClick = { onUpdate(layout.copy(pdfSummaryFilterOp = opKey)) },
                                    label = { Text(lbl, fontSize = 10.sp) }
                                )
                            }
                        }
                        if (com.example.core.engine.rowFilterOpNeedsValue(layout.pdfSummaryFilterOp)) {
                            OutlinedTextField(
                                value = layout.pdfSummaryFilterValue,
                                onValueChange = { onUpdate(layout.copy(pdfSummaryFilterValue = it)) },
                                label = { Text("Filter value (between: 1800..2359 | list: 72,74)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
