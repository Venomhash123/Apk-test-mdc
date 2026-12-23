package com.example.ui.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.CalcOp
import com.example.core.model.CalcOperandMode
import com.example.core.model.CustomRegOp
import com.example.core.model.CustomRegScope
import com.example.core.model.CustomTabActionType
import com.example.core.model.CustomTabButtonColor
import com.example.core.model.CustomTabIcon
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraTarget
import com.example.core.model.HighlightColor
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.ManualInputType
import com.example.core.model.TokenCombine
import com.example.core.model.TokenFallback
import com.example.core.model.TokenFormat
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.ui.components.highlightAccentColor
import com.example.ui.components.highlightRowBgColor
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

private fun formatGuideMinutes(min: Int, fmt: TokenFormat): String {
    val safe = min.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when (fmt) {
        TokenFormat.HHMM -> "%02d%02d".format(h, m)
        TokenFormat.DOT -> if (m == 0) "$h" else "$h.%02d".format(m)
        TokenFormat.MINUTES -> "$safe min"
        TokenFormat.RAW -> "$safe"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegisterColsGuideSection() {
    data class SampleRegEv(val type: String, val durMin: Int, val flagOrReason: String, val rowIdx: Int)
    val sampleEvs = remember {
        listOf(
            SampleRegEv("TR", 45, "oc", 0),
            SampleRegEv("BD", 90, "ef", 0),
            SampleRegEv("SD", 120, "Line work", 1),
            SampleRegEv("RO", 60, "RO", 1),
            SampleRegEv("TR", 30, "86", 2)
        )
    }

    var scope by remember { mutableStateOf(CustomRegScope.PER_FEEDER) }
    var op by remember { mutableStateOf(CustomRegOp.SUM_DURATION) }
    var selectedTypes by remember { mutableStateOf(setOf("TR", "BD")) }
    var subtractTypes by remember { mutableStateOf(setOf("RO")) }
    var format by remember { mutableStateOf(TokenFormat.HHMM) }
    var staticText by remember { mutableStateOf("Shift A") }

    fun evalList(list: List<SampleRegEv>): String {
        val inc = if ("ALL" in selectedTypes) list else list.filter { it.type in selectedTypes }
        val sub = list.filter { it.type in subtractTypes }
        return when (op) {
            CustomRegOp.STATIC -> staticText
            CustomRegOp.COUNT -> "${inc.size}"
            CustomRegOp.FLAGS_REASONS -> inc.map { it.flagOrReason }.filter { it.isNotBlank() }.joinToString(", ").ifBlank { "-" }
            CustomRegOp.SUM_DURATION -> formatGuideMinutes(inc.sumOf { it.durMin }, format)
            CustomRegOp.SUBTRACT_FROM_24H -> formatGuideMinutes((1440 - inc.sumOf { it.durMin }).coerceAtLeast(0), format)
            CustomRegOp.SUBTRACT_TYPES -> formatGuideMinutes((inc.sumOf { it.durMin } - sub.sumOf { it.durMin }).coerceAtLeast(0), format)
        }
    }

    GuideCard(
        title = "1. Custom Register Columns (All Options Live)",
        whereLabel = "Customize > Reg Cols > Add Custom Column",
        howToUse = "Scope, Operation, Event Types, Subtract Types (zaroorat par), aur Format chun kar dekhein—neeche 3-row wale CB-1 block par real-time effect dikh raha hai.",
        effectText = "Register table, Text Tpl (Register source), aur Register PDF me aapka naya column automatic add ho jata hai.",
        badge = "Live Matrix"
    ) {
        Text("Sample CB-1: Row1=(TR 45m oc, BD 90m ef) | Row2=(SD 120m, RO 60m) | Row3=(TR 30m 86)", fontSize = 9.5.sp, fontFamily = JetBrainsMonoFont, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text("Scope (kahan value dikhe):", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            FilterChip(selected = scope == CustomRegScope.PER_FEEDER, onClick = { scope = CustomRegScope.PER_FEEDER }, label = { Text("Per Feeder (1st row total)", fontSize = 10.sp) })
            FilterChip(selected = scope == CustomRegScope.PER_ROW, onClick = { scope = CustomRegScope.PER_ROW }, label = { Text("Per Row (har line alag)", fontSize = 10.sp) })
        }

        Text("Operation (kya calculation kare):", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CustomRegOp.entries.forEach { o ->
                FilterChip(selected = op == o, onClick = { op = o }, label = { Text(o.label, fontSize = 9.5.sp) })
            }
        }

        if (op == CustomRegOp.STATIC) {
            OutlinedTextField(value = staticText, onValueChange = { staticText = it }, label = { Text("Static text / {token}") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        } else {
            Text("Event Types include karein (multi-select):", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("ALL", "TR", "BD", "SD", "RO").forEach { t ->
                    val on = t in selectedTypes
                    FilterChip(
                        selected = on,
                        onClick = {
                            selectedTypes = if (t == "ALL") setOf("ALL")
                            else {
                                val base = selectedTypes - "ALL"
                                val next = if (on) base - t else base + t
                                next.ifEmpty { setOf("TR") }
                            }
                        },
                        label = { Text(t, fontSize = 10.sp) }
                    )
                }
            }
        }
        if (op == CustomRegOp.SUBTRACT_TYPES) {
            Text("Subtract Types (ghatane wale types):", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("TR", "BD", "SD", "RO").forEach { t ->
                    val on = t in subtractTypes
                    FilterChip(selected = on, onClick = { subtractTypes = if (on) subtractTypes - t else subtractTypes + t }, label = { Text("- $t", fontSize = 10.sp) })
                }
            }
        }
        if (op in setOf(CustomRegOp.SUM_DURATION, CustomRegOp.SUBTRACT_FROM_24H, CustomRegOp.SUBTRACT_TYPES)) {
            Text("Format:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                TokenFormat.entries.forEach { f ->
                    FilterChip(selected = format == f, onClick = { format = f }, label = { Text(f.raw, fontSize = 10.sp) })
                }
            }
        }

        val r0 = if (scope == CustomRegScope.PER_FEEDER) evalList(sampleEvs) else evalList(sampleEvs.filter { it.rowIdx == 0 })
        val r1 = if (scope == CustomRegScope.PER_FEEDER) "" else evalList(sampleEvs.filter { it.rowIdx == 1 })
        val r2 = if (scope == CustomRegScope.PER_FEEDER) "" else evalList(sampleEvs.filter { it.rowIdx == 2 })
        LiveResultBox(
            label = "Live CB-1 Custom Column Preview",
            result = "Row 1: $r0\nRow 2: ${r1.ifBlank { "(blank — per_feeder)" }}\nRow 3: ${r2.ifBlank { "(blank — per_feeder)" }}"
        )
    }

    GuideCard(
        title = "2. Built-in Register Columns (Auto-Sync)",
        whereLabel = "Customize > Reg Cols > Existing Register Columns",
        howToUse = "Switch se column Show/Hide karein, ↑↓ se order badlein, Pencil icon se naam/group label/align/format/static override edit karein, aur Restore button se default wapas laayein.",
        effectText = "Yahan kiya gaya rename/hide/order seedha Headers tab, Register table, aur Register PDF sabme automatic update hota hai."
    ) {
        LiveResultBox(
            label = "Example",
            result = "\"ट्रिपिंग\" ko \"Trip Detail\" rename karne par Table + PDF + Headers sab ek saath \"Trip Detail\" dikhate hain."
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtraColsGuideSection() {
    var target by remember { mutableStateOf(ExtraTarget.EVENTS) }
    var kind by remember { mutableStateOf(ExtraColKind.CALCULATED) }
    var calcOp by remember { mutableStateOf(CalcOp.TIME_DIFF) }
    var opMode by remember { mutableStateOf(CalcOperandMode.COLUMN) }
    var fixedB by remember { mutableStateOf("10") }

    val previewVal = when (kind) {
        ExtraColKind.TEXT -> "Team-A Shift"
        ExtraColKind.NUMBER -> "42.5"
        ExtraColKind.TIME -> "1430"
        ExtraColKind.DROPDOWN -> "OK (options: OK, Pending, Escalated)"
        ExtraColKind.CHECKBOX -> "Y / N toggle"
        ExtraColKind.CALCULATED -> {
            val a = if (target == ExtraTarget.EVENTS) 540 else 22
            val b = when (opMode) {
                CalcOperandMode.COLUMN -> if (target == ExtraTarget.EVENTS) 630 else 24
                CalcOperandMode.FIXED -> fixedB.toIntOrNull() ?: 10
                CalcOperandMode.TOKEN -> 2
            }
            when (calcOp) {
                CalcOp.ADD -> "$a + $b = ${a + b}"
                CalcOp.SUB -> "$a - $b = ${a - b}"
                CalcOp.MUL -> "$a × $b = ${a * b}"
                CalcOp.DIV -> if (b == 0) "Div by 0 -> blank" else "$a ÷ $b = %.2f".format(a.toDouble() / b)
                CalcOp.TIME_DIFF -> "0900 -> 1030 = 0130 (90 min)"
                CalcOp.JOIN -> if (target == ExtraTarget.EVENTS) "CB-1 TR" else "Civil Line | 22.30"
            }
        }
    }

    GuideCard(
        title = "Extra Columns (Events / Feeders / 33 kV Report)",
        whereLabel = "Customize > Extra Cols",
        howToUse = "Target sheet chunein (Events, Feeders, ya 33 kV Report), Phir Kind chunein (Text, Number, Time, Dropdown, Checkbox, ya Calculated). Calculated me Operator aur Operand B mode (Column B / Fixed value / Token) set karein.",
        effectText = "Naya column seedha us sheet me dikhta hai, aur Highlight rules + Text Tpl + PDF me bhi uska data use ho sakta hai.",
        badge = "All 6 Kinds"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(ExtraTarget.EVENTS, ExtraTarget.FEEDERS, ExtraTarget.REPORT33).forEach { t ->
                FilterChip(selected = target == t, onClick = { target = t }, label = { Text(t.label, fontSize = 10.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ExtraColKind.entries.forEach { k ->
                FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label, fontSize = 10.sp) })
            }
        }
        if (kind == ExtraColKind.CALCULATED) {
            Text("Calc Op & Operand B:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CalcOp.entries.forEach { o ->
                    FilterChip(selected = calcOp == o, onClick = { calcOp = o }, label = { Text(o.label, fontSize = 10.sp) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CalcOperandMode.entries.forEach { m ->
                    FilterChip(selected = opMode == m, onClick = { opMode = m }, label = { Text(m.label, fontSize = 10.sp) })
                }
            }
            if (opMode == CalcOperandMode.FIXED) {
                OutlinedTextField(value = fixedB, onValueChange = { fixedB = it }, label = { Text("Fixed B value") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        LiveResultBox(
            label = "Live ${target.label} > ${kind.label} Output",
            result = previewVal
        )
    }

    GuideCard(
        title = "33kV Cols & Headers Sync",
        whereLabel = "Customize > 33kV Cols & Headers",
        howToUse = "33kV Cols me har built-in column ko Hide/Show, Rename, Align, Format, ya Override Expression (e.g. {actualSupply} hrs) se customize karein.",
        effectText = "Headers tab, 33 kV Report table, Text Tpl, aur PDF sab automatic sync rehte hain."
    ) {
        LiveResultBox(
            label = "Override Example",
            result = "overrideExpr = \"{actualSupply} hrs\" -> \"22.30\" ban jayega \"22.30 hrs\""
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HighlightsGuideSection() {
    var target by remember { mutableStateOf(ExtraTarget.REGISTER) }
    var color by remember { mutableStateOf(HighlightColor.RED) }
    var join by remember { mutableStateOf(HighlightJoin.AND) }
    var op by remember { mutableStateOf(HighlightOp.EQ) }
    var ruleMsg by remember { mutableStateOf("Check relay flag") }
    var countAsError by remember { mutableStateOf(false) }

    val cond1Match = when (op) {
        HighlightOp.EQ -> true
        HighlightOp.NEQ -> false
        HighlightOp.GT, HighlightOp.GTE -> true
        HighlightOp.LT, HighlightOp.LTE -> false
        HighlightOp.BETWEEN -> true
        HighlightOp.CONTAINS, HighlightOp.STARTS_WITH, HighlightOp.ENDS_WITH, HighlightOp.REGEX_MATCH -> true
        HighlightOp.NOT_CONTAINS -> false
        HighlightOp.IN_LIST -> true
        HighlightOp.NOT_IN_LIST -> false
        HighlightOp.EMPTY -> false
        HighlightOp.NOT_EMPTY -> true
    }
    val cond2Match = false // sample second condition mismatch to clearly show AND vs OR
    val finalMatch = if (join == HighlightJoin.AND) cond1Match && cond2Match else cond1Match || cond2Match
    val rowBg = if (finalMatch) highlightRowBgColor(color) else Color.Transparent
    val accent = highlightAccentColor(color)

    GuideCard(
        title = "Highlights (Events, Feeders, Register, 33 kV)",
        whereLabel = "Customize > Highlights",
        howToUse = "Target chunein (Events, Feeders, Register, ya 33 kV Report), AND/OR join set karein, 16 operators me se condition chunein, Color aur Rule Note likhein. Events me 'Count as error' ON karne par row error counter me bhi judti hai.",
        effectText = "Condition match hote hi row ka background color highlight hota hai, CB badge accent color me aata hai, aur optional Rule Note column me message dikhta hai.",
        badge = "All 4 Sheets"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ExtraTarget.entries.forEach { t ->
                FilterChip(selected = target == t, onClick = { target = t }, label = { Text(t.label, fontSize = 10.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HighlightJoin.entries.forEach { j ->
                FilterChip(selected = join == j, onClick = { join = j }, label = { Text(j.label, fontSize = 10.sp) })
            }
            HighlightColor.entries.forEach { c ->
                FilterChip(selected = color == c, onClick = { color = c }, label = { Text(c.label, fontSize = 10.sp) })
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            HighlightOp.entries.forEach { o ->
                FilterChip(selected = op == o, onClick = { op = o }, label = { Text(o.label, fontSize = 9.5.sp) })
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Count as Error (sirf Events)", fontSize = 10.5.sp)
            Switch(checked = countAsError, onCheckedChange = { countAsError = it })
        }
        OutlinedTextField(value = ruleMsg, onValueChange = { ruleMsg = it }, label = { Text("Rule Note message") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        // Mini live tinted table row
        val extra = LocalToolkitColors.current
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = rowBg,
            border = BorderStroke(1.dp, if (finalMatch) accent else extra.gridBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.width(4.dp).size(width = 4.dp, height = 28.dp).background(if (finalMatch) accent else extra.gridBorder, RoundedCornerShape(2.dp)))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${target.label} · CB-1 Civil Line (Cond1=${if (cond1Match) "TRUE" else "FALSE"}, Cond2=FALSE)",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (finalMatch) accent else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (finalMatch) "MATCHED ($join) · Rule Note: $ruleMsg" + (if (countAsError && target == ExtraTarget.EVENTS) " · [Error Count +1]" else "")
                        else "NOT MATCHED ($join) — OR chunein ya condition match karein",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyTabsGuideSection() {
    var icon by remember { mutableStateOf(CustomTabIcon.NOTES) }
    var btnAction by remember { mutableStateOf(CustomTabActionType.FILL_COLUMN) }
    var btnColor by remember { mutableStateOf(CustomTabButtonColor.GREEN) }
    var allowAddDel by remember { mutableStateOf(true) }
    var rowCount by remember { mutableStateOf(2) }
    var demoStatus by remember { mutableStateOf("Pending") }

    val iconVec = when (icon) {
        CustomTabIcon.TABLE -> Icons.Rounded.TableChart
        CustomTabIcon.LIST -> Icons.Rounded.FormatListBulleted
        CustomTabIcon.BOLT -> Icons.Rounded.ElectricBolt
        CustomTabIcon.NOTES -> Icons.Rounded.Notes
        CustomTabIcon.CHECKLIST -> Icons.Rounded.CheckCircle
        CustomTabIcon.BUILD -> Icons.Rounded.Build
        CustomTabIcon.CALENDAR -> Icons.Rounded.CalendarMonth
        CustomTabIcon.STAR -> Icons.Rounded.Star
    }
    val btnBg = when (btnColor) {
        CustomTabButtonColor.PRIMARY -> MaterialTheme.colorScheme.primary
        CustomTabButtonColor.BLUE -> Color(0xFF1E64D8)
        CustomTabButtonColor.GREEN -> Color(0xFF15803D)
        CustomTabButtonColor.AMBER -> Color(0xFFB45309)
        CustomTabButtonColor.RED -> MaterialTheme.colorScheme.error
    }

    GuideCard(
        title = "My Tabs (Apna Custom Sheet Tab Banayein)",
        whereLabel = "Customize > My Tabs",
        howToUse = "Tab ka naam & Icon chunein, Columns jodein (Text/Number/Time/Dropdown/Checkbox/Calculated), Allow Add/Delete set karein, Highlights aur Action Buttons (Add row, Clear rows, Fill column, Open text report, Open tab) banayein.",
        effectText = "Footer ke 'More' menu me aapka naya tab dikhta hai. Iska data Text Tpl aur Tokens me source = CUSTOM_TAB:<tabId> se kahin bhi use kar sakte hain.",
        badge = "Interactive Demo"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CustomTabIcon.entries.forEach { ic ->
                FilterChip(selected = icon == ic, onClick = { icon = ic }, label = { Text(ic.label, fontSize = 9.5.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CustomTabActionType.entries.forEach { a ->
                FilterChip(selected = btnAction == a, onClick = { btnAction = a }, label = { Text(a.label, fontSize = 9.5.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            CustomTabButtonColor.entries.forEach { c ->
                FilterChip(selected = btnColor == c, onClick = { btnColor = c }, label = { Text(c.label, fontSize = 9.5.sp) })
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Allow Add / Delete rows", fontSize = 11.sp)
            Switch(checked = allowAddDel, onCheckedChange = { allowAddDel = it })
        }

        // Mini live custom tab preview
        val extra = LocalToolkitColors.current
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extra.gridBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(iconVec, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Shift Logbook (Live Mini Tab)", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(if (allowAddDel) "Add/Del: ON" else "Locked", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = {
                        when (btnAction) {
                            CustomTabActionType.ADD_ROW -> rowCount = (rowCount + 1).coerceAtMost(5)
                            CustomTabActionType.CLEAR_ROWS -> rowCount = 0
                            CustomTabActionType.FILL_COLUMN -> demoStatus = "Verified"
                            CustomTabActionType.OPEN_TEXT_REPORT -> demoStatus = "Opened Text Report"
                            CustomTabActionType.OPEN_TAB -> demoStatus = "Jumped to Events"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = btnBg)
                ) {
                    if (btnAction == CustomTabActionType.ADD_ROW) Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("Action: ${btnAction.label}", fontSize = 11.sp)
                }
                Text(
                    text = "Rows: $rowCount · Status column: \"$demoStatus\"",
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TokensGuideSection() {
    var scope by remember { mutableStateOf(TokenScope.SINGLE) }
    var pick by remember { mutableStateOf(TokenPick.FIRST) }
    var combine by remember { mutableStateOf(TokenCombine.PER_LINE) }
    var format by remember { mutableStateOf(TokenFormat.HHMM) }
    var multiMode by remember { mutableStateOf("fallback") }
    var fallback by remember { mutableStateOf(TokenFallback.CUSTOM) }
    var inputType by remember { mutableStateOf(ManualInputType.DECIMAL) }

    val sampleOut = remember(scope, pick, combine, format, multiMode, fallback) {
        val base = when {
            scope == TokenScope.ALL && combine == TokenCombine.COUNT -> "3 feeders"
            scope == TokenScope.ALL && combine == TokenCombine.TOTAL -> formatGuideMinutes(390, format)
            scope == TokenScope.ALL -> "Civil Line: ${formatGuideMinutes(1350, format)}\nLadies Park: ${formatGuideMinutes(1440, format)}"
            pick == TokenPick.COUNT -> "2"
            pick == TokenPick.DURATION -> formatGuideMinutes(135, format)
            pick == TokenPick.TIMINGS -> "0500-0630, 1000-1045"
            pick == TokenPick.ALL_COMMA -> "oc, ef"
            pick == TokenPick.LAST -> "ef"
            else -> formatGuideMinutes(1350, format)
        }
        val withMulti = if (multiMode == "join") "$base, 33kV" else "$base (empty ho to 2nd source)"
        val fb = when (fallback) {
            TokenFallback.DASH -> "-"
            TokenFallback.BLANK -> "(khali)"
            TokenFallback.CUSTOM -> "2400"
            TokenFallback.REMOVE_LINE -> "(poori line hat jayegi)"
        }
        "$withMulti\nFallback (value missing par): $fb"
    }

    GuideCard(
        title = "1. Picked Tokens (Single / Multi-Source)",
        whereLabel = "Customize > Tokens > + Naya Token",
        howToUse = "Screen par tap karke ya List se token banayein. Scope, Pick, Combine, Time Format, Extra Data Sources (Fallback ya Join), aur Missing Fallback select karein.",
        effectText = "Ek baar token banakar Text Tpl, Remarks, PDF title, Excel cells, aur Custom Tabs—kahin bhi {token_name} likhkar live value dikha sakte hain.",
        badge = "Multi-Source"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            TokenScope.entries.forEach { s ->
                FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text("Scope: ${s.raw}", fontSize = 9.5.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TokenPick.entries.forEach { p ->
                FilterChip(selected = pick == p, onClick = { pick = p }, label = { Text(p.raw, fontSize = 9.5.sp) })
            }
        }
        if (scope == TokenScope.ALL) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                TokenCombine.entries.forEach { c ->
                    FilterChip(selected = combine == c, onClick = { combine = c }, label = { Text("Combine: ${c.raw}", fontSize = 9.5.sp) })
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            TokenFormat.entries.forEach { f ->
                FilterChip(selected = format == f, onClick = { format = f }, label = { Text(f.raw, fontSize = 9.5.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            FilterChip(selected = multiMode == "fallback", onClick = { multiMode = "fallback" }, label = { Text("Multi: Fallback", fontSize = 9.5.sp) })
            FilterChip(selected = multiMode == "join", onClick = { multiMode = "join" }, label = { Text("Multi: Join (, )", fontSize = 9.5.sp) })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            TokenFallback.entries.forEach { fb ->
                FilterChip(selected = fallback == fb, onClick = { fallback = fb }, label = { Text("Missing: ${fb.raw}", fontSize = 9.5.sp) })
            }
        }
        LiveResultBox(label = "Live Token Output", result = sampleOut)
    }

    GuideCard(
        title = "2. Manual Inputs & Conditional Rule Tokens",
        whereLabel = "Customize > Tokens > Manual / Conditional · Bottom 'Inputs' tab",
        howToUse = "Bahari data (Peak Load MW, Operator name, Weather) ke liye Manual Input token banayein. Do tabs ko compare karne (e.g. 'exists_in_a_not_b', 'a_gt_b') ke liye Conditional Rule token banayein.",
        effectText = "Manual inputs bottom 'Inputs' tab me edit hote hain aur live validation dikhate hain. Conditional token automatic IF/ELSE IF/ELSE result return karta hai."
    ) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ManualInputType.entries.take(10).forEach { t ->
                FilterChip(selected = inputType == t, onClick = { inputType = t }, label = { Text(t.label, fontSize = 9.5.sp) })
            }
        }
        LiveResultBox(
            label = "Selected Input Type: ${inputType.label}",
            result = "Validation Hint: ${inputType.hint}",
            note = "Conditional ops: eq, neq, contains, in_list, between, exists_in_a_not_b, matches_other, a_gt_b, count_gt, etc."
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayoutHealthBackupGuideSection() {
    var wrapText by remember { mutableStateOf(true) }
    var showHeading by remember { mutableStateOf(true) }
    var showNotes by remember { mutableStateOf(true) }
    var showTotals by remember { mutableStateOf(false) }
    var orientation by remember { mutableStateOf("landscape") }

    GuideCard(
        title = "1. Table Layout & PDF Settings",
        whereLabel = "Customize > Layout",
        howToUse = "Har sheet (Events, Feeders, Register, 33 kV) ke liye Font size, Row height, Wrap Text, Block Headings, Notes, Totals row, aur PDF Orientation/Margins alag set karein.",
        effectText = "Har sheet ki density aur print layout aapke device aur A4 print ke hisaab se adjust ho jati hai."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = wrapText, onClick = { wrapText = !wrapText }, label = { Text("Wrap: ${if (wrapText) "ON" else "OFF"}", fontSize = 10.sp) })
            FilterChip(selected = showHeading, onClick = { showHeading = !showHeading }, label = { Text("Heading: ${if (showHeading) "ON" else "OFF"}", fontSize = 10.sp) })
            FilterChip(selected = showNotes, onClick = { showNotes = !showNotes }, label = { Text("Notes: ${if (showNotes) "ON" else "OFF"}", fontSize = 10.sp) })
            FilterChip(selected = showTotals, onClick = { showTotals = !showTotals }, label = { Text("Totals: ${if (showTotals) "ON" else "OFF"}", fontSize = 10.sp) })
            FilterChip(
                selected = orientation == "landscape",
                onClick = { orientation = if (orientation == "landscape") "portrait" else "landscape" },
                label = { Text("PDF: $orientation", fontSize = 10.sp) }
            )
        }
        LiveResultBox(
            label = "Preview Effect",
            result = buildString {
                if (showHeading) append("► CB-1 Civil Line\n")
                append(if (wrapText) "Long remarks wrap into\n2 clean lines" else "Long remarks cut with ...")
                if (showNotes) append("\nNote: Relay checked")
                if (showTotals) append("\nTOTAL: 03:30")
                append("\n[PDF: A4 $orientation]")
            }
        )
    }

    GuideCard(
        title = "2. Health, Per-Tab Zoom, Excel & Backup",
        whereLabel = "Customize > Health / History & Backup · Top Zoom bar · Reports > Excel",
        howToUse = "• Health tab: Duplicate token, broken ref, ya wrong rule ko error + reason + solution ke saath dikhata hai.\n• Zoom: Top bar se 'Sheet' chunein to har tab ka alag-alag zoom save hota hai.\n• Excel (.xlsx): Official template pick karke Extra token cells (jaise D7 -> {usefulsupply_40mva1}) map karein.\n• Backup: Poora data aur saari customization 1 JSON file me Export/Share/Import karein.",
        effectText = "100% offline, safe storage. Reset defaults dabane par aapke saved default 132/33 kV feeders, flags, Report Text Template, aur 5 tokens wapas aa jate hain."
    ) {
        LiveResultBox(
            label = "Quick Safety Checklist",
            result = "1) Naya token hamesha unique naam se banayein\n2) Export se pehle Health (0 errors) check karein\n3) Hafte me 1 baar Full Backup JSON share/save karein"
        )
    }
}
