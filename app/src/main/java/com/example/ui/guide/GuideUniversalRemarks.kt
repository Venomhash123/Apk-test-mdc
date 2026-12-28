package com.example.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.config.DefaultConfig
import com.example.core.engine.UniversalRemarksEngine
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.ParsedValidEvent
import com.example.core.model.RemarkCustomPlaceholder
import com.example.core.model.RemarkCustomRule
import com.example.core.model.SideCode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UniversalRemarksGuideSection() {
    val dropdowns = remember { DefaultConfig.defaultDropdowns() }
    val baseTemplates = remember { DefaultConfig.defaultRemarksTemplates() }

    val sampleFeeders = remember {
        listOf(
            FeederRow(id = "f132", cbNo = "101", kv = "132", name = "132kV Main Line", hideIn33kV = "Y", isJackBus = "N"),
            FeederRow(id = "f33", cbNo = "1", kv = "33", name = "Civil Line", hideIn33kV = "Y", isJackBus = "N"),
            FeederRow(id = "f11", cbNo = "11", kv = "11", name = "Station Aux", hideIn33kV = "N", isJackBus = "N"),
            FeederRow(id = "f33e", cbNo = "2", kv = "33", name = "Ladies Park", hideIn33kV = "Y", isJackBus = "N")
        )
    }
    val sampleEvents = remember {
        listOf(
            ParsedValidEvent("e1", 0, "101", EventTypeCode.TR, null, 300, 320, "0500", "0520", "oc", SideCode.T, "T", resolvedJbCb = null),
            ParsedValidEvent("e2", 1, "101", EventTypeCode.BD, null, 303, 322, "0503", "0522", "ef", SideCode.T, "T", resolvedJbCb = null),
            ParsedValidEvent("e3", 2, "101", EventTypeCode.RO, null, 600, 660, "1000", "1100", "ro", SideCode.D, "D", resolvedJbCb = null),
            ParsedValidEvent("e4", 3, "1", EventTypeCode.TR, null, 480, 495, "0800", "0815", "oc", SideCode.D, "D", resolvedJbCb = null),
            ParsedValidEvent("e5", 4, "1", EventTypeCode.BD, null, 480, 495, "0800", "0815", "oc", SideCode.D, "D", resolvedJbCb = null),
            ParsedValidEvent("e6", 5, "11", EventTypeCode.SD, null, 720, 780, "1200", "1300", "sd", SideCode.D, "D", resolvedJbCb = null)
        )
    }

    // Master controls
    var universalEnabled by remember { mutableStateOf(true) }
    var activeKvs by remember { mutableStateOf(setOf<String>()) } // empty = ALL
    var mergeTrBd by remember { mutableStateOf(true) }
    var mergeWindowMin by remember { mutableIntStateOf(5) }
    var skipRo by remember { mutableStateOf(false) }
    var skipSd by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf("TIME") }
    var includeFeedNote by remember { mutableStateOf(true) }
    var prefixMode by remember { mutableStateOf("FULL") } // FULL, CB, NONE
    var phraseSep by remember { mutableStateOf(", ") }
    var rowSep by remember { mutableStateOf("\\n") }
    var emptyText by remember { mutableStateOf("") }
    var outputToken by remember { mutableStateOf("allRemarks") }

    // Rule tester controls
    var rule1Kv by remember { mutableStateOf("132") } // 132, 33, ALL
    var rule1MaxMin by remember { mutableIntStateOf(30) } // 0, 30, 60
    var rule1MergeMode by remember { mutableStateOf("") } // "", MERGE, SEPARATE
    var ruleOrderSwapped by remember { mutableStateOf(false) }
    var useCustomPh by remember { mutableStateOf(false) }

    val ruleA = RemarkCustomRule(
        id = "r1",
        name = "Grid Trip Alert",
        enabled = true,
        kvList = if (rule1Kv == "ALL") emptyList() else listOf(rule1Kv),
        types = listOf("TR", "BD", "TRBD"),
        maxMinutes = rule1MaxMin,
        mergeMode = rule1MergeMode,
        template = if (useCustomPh) "[{tag}] {remarkKv}kV CB-{cb} {range} ({remarkDur}) {flagFull}" else "{remarkKv}kV CB-{cb} {range} ({remarkDur}) {flagFull}"
    )
    val ruleB = RemarkCustomRule(
        id = "r2",
        name = "Long Fault Rule",
        enabled = true,
        types = listOf("TR", "BD", "TRBD"),
        minMinutes = 10,
        template = "LONG FAULT: {feeder} {range} {remarkFlag}"
    )

    val liveConfig = remember(
        universalEnabled, activeKvs, mergeTrBd, mergeWindowMin, skipRo, skipSd,
        sortOrder, includeFeedNote, prefixMode, phraseSep, rowSep, emptyText,
        rule1Kv, rule1MaxMin, rule1MergeMode, ruleOrderSwapped, useCustomPh
    ) {
        val skips = buildList {
            if (skipRo) add("RO")
            if (skipSd) add("SD")
        }
        val prefix = when (prefixMode) {
            "FULL" -> "{feeder} ({kv}kV, CB-{cb}): "
            "CB" -> "CB-{cb}: "
            else -> ""
        }
        val phs = if (useCustomPh) listOf(RemarkCustomPlaceholder("tag", "GRID")) else emptyList()
        baseTemplates.copy(
            universalEnabled = universalEnabled,
            enabledKvLevels = activeKvs.toList(),
            universalMergeTrBd = mergeTrBd,
            universalMergeWindowMin = mergeWindowMin,
            universalIncludeFeedNote = includeFeedNote,
            universalSkipTypes = skips,
            universalSortOrder = sortOrder,
            universalPrefixTemplate = prefix,
            universalSeparator = phraseSep,
            universalRowSeparator = rowSep,
            universalEmptyText = emptyText,
            customPlaceholders = phs,
            customRules = if (ruleOrderSwapped) listOf(ruleB, ruleA) else listOf(ruleA, ruleB)
        )
    }

    val entries = remember(liveConfig) {
        UniversalRemarksEngine.buildFeedersRemarks(sampleEvents, sampleFeeders, liveConfig, dropdowns)
    }
    val summary = remember(entries, liveConfig) {
        UniversalRemarksEngine.buildSummaryTokens(entries, liveConfig)
    }

    val shownOutput = when (outputToken) {
        "kv132Remarks" -> summary["kv132Remarks"].orEmpty()
        "kv33Remarks" -> summary["kv33Remarks"].orEmpty()
        "otherKvRemarks" -> summary["otherKvRemarks"].orEmpty()
        "fdRemark" -> entries.firstOrNull { it.cbNo == "101" }?.remark.orEmpty()
        "evRemark" -> UniversalRemarksEngine.buildEventRemark(sampleEvents.first(), sampleFeeders.first(), liveConfig, dropdowns)
        else -> summary["allRemarks"].orEmpty()
    }

    GuideCard(
        title = "1. Universal Remarks · Master Switch & kV Scope",
        whereLabel = "Customize > Remarks > Universal Remarks",
        howToUse = "Master toggle ON karein aur chunein ki kaunse voltage level ke remarks banenge: ALL kV, sirf 132 kV, 33 kV, 11 kV, ya 220 kV. Koi bhi custom kV (jaise 66, 400) bhi jod sakte hain.",
        effectText = "OFF karne par sirf purani 33 kV Report chalegi. ON karne par 132 kV, 11 kV aur sabhi selected feeders ke remarks auto banenge aur poori APK me token se milenge."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = universalEnabled, onClick = { universalEnabled = !universalEnabled }, label = { Text("Universal: ${if (universalEnabled) "ON" else "OFF"}", fontSize = 10.sp) })
            FilterChip(selected = activeKvs.isEmpty(), onClick = { activeKvs = emptySet() }, label = { Text("ALL kV", fontSize = 10.sp) })
            listOf("132", "33", "11").forEach { kv ->
                val sel = kv in activeKvs
                FilterChip(
                    selected = sel,
                    onClick = { activeKvs = if (sel) activeKvs - kv else activeKvs + kv },
                    label = { Text("$kv kV", fontSize = 10.sp) }
                )
            }
        }
        LiveResultBox(
            label = "Active Feeders Output ({allRemarks})",
            result = summary["allRemarks"].orEmpty().ifBlank { "(Koi remark nahi — Universal OFF hai ya koi kV enabled nahi)" }
        )
    }

    GuideCard(
        title = "2. Rule Filters · kV, Max Duration, Merge Mode & Priority",
        whereLabel = "Customize > Remarks > Custom Conditional Rules",
        howToUse = "Ab har rule me kV Levels (132/33/11/220), Min & Max minutes, aur Merge Mode (Default / Force Merge / Keep Separate) alag set kar sakte hain. ↑/↓ arrow se priority badalte hi jo pehla rule match hoga wahi jeetega!",
        effectText = "Example: Rule A '132 only' rakhne par 33 kV Civil Line par Rule B lagega. 'Swap Order' dabakar dekhein ki order badalne se output kaise turant badalta hai."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("132" to "Rule A kV: 132", "33" to "Rule A kV: 33", "ALL" to "Rule A kV: ALL").forEach { (k, lbl) ->
                FilterChip(selected = rule1Kv == k, onClick = { rule1Kv = k }, label = { Text(lbl, fontSize = 10.sp) })
            }
            listOf(0 to "Max: Any", 30 to "Max: 30m", 10 to "Max: 10m").forEach { (m, lbl) ->
                FilterChip(selected = rule1MaxMin == m, onClick = { rule1MaxMin = m }, label = { Text(lbl, fontSize = 10.sp) })
            }
            listOf("" to "Merge: Default", "MERGE" to "Force Merge", "SEPARATE" to "Keep Separate").forEach { (m, lbl) ->
                FilterChip(selected = rule1MergeMode == m, onClick = { rule1MergeMode = m }, label = { Text(lbl, fontSize = 10.sp) })
            }
            FilterChip(selected = ruleOrderSwapped, onClick = { ruleOrderSwapped = !ruleOrderSwapped }, label = { Text(if (ruleOrderSwapped) "Order: B → A" else "Order: A → B", fontSize = 10.sp) })
            FilterChip(selected = useCustomPh, onClick = { useCustomPh = !useCustomPh }, label = { Text("Custom {tag}: ${if (useCustomPh) "ON" else "OFF"}", fontSize = 10.sp) })
        }
        LiveResultBox(
            label = "132kV CB-101 Live Result (0500-0520 TR + 0503-0522 BD)",
            result = entries.firstOrNull { it.cbNo == "101" }?.line.orEmpty().ifBlank { "(Filtered out)" }
        )
    }

    GuideCard(
        title = "3. TR+BD Merge Window, Skip Types & Sort Order",
        whereLabel = "Customize > Remarks > Universal Remarks",
        howToUse = "Sample 132kV feeder me TR (0500–0520) aur BD (0503–0522) ke beech 3 minute ka gap hai. Merge Window = 0 min par dono alag rahenge, 5 min ya 10 min par merge ho jayenge! Skip Types se RO/SD hata sakte hain aur Sort Order se sequence badal sakte hain.",
        effectText = "Exact same time ho ya thoda gap ho—aapke paas poora control hai ki remarks merge hon, skip hon, ya ulta (latest first) aayein."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = mergeTrBd, onClick = { mergeTrBd = !mergeTrBd }, label = { Text("Merge TR+BD: ${if (mergeTrBd) "ON" else "OFF"}", fontSize = 10.sp) })
            listOf(0, 5, 10).forEach { w ->
                FilterChip(selected = mergeWindowMin == w, onClick = { mergeWindowMin = w }, label = { Text("Window: ${w}m", fontSize = 10.sp) })
            }
            FilterChip(selected = skipRo, onClick = { skipRo = !skipRo }, label = { Text("Skip RO: ${if (skipRo) "ON" else "OFF"}", fontSize = 10.sp) })
            FilterChip(selected = skipSd, onClick = { skipSd = !skipSd }, label = { Text("Skip SD: ${if (skipSd) "ON" else "OFF"}", fontSize = 10.sp) })
            listOf("TIME", "REVERSE", "TYPE").forEach { s ->
                FilterChip(selected = sortOrder == s, onClick = { sortOrder = s }, label = { Text("Sort: $s", fontSize = 10.sp) })
            }
            FilterChip(selected = includeFeedNote, onClick = { includeFeedNote = !includeFeedNote }, label = { Text("JB Note: ${if (includeFeedNote) "ON" else "OFF"}", fontSize = 10.sp) })
        }
        LiveResultBox(
            label = "All Feeders After Merge / Skip / Sort",
            result = summary["allRemarks"].orEmpty().ifBlank { "(Khali)" }
        )
    }

    GuideCard(
        title = "4. Formatting & Where To Use Tokens Everywhere",
        whereLabel = "Text Tpl (Header/Item/Footer) · Tokens · Excel",
        howToUse = "Formula: Events + Feeders + Rules/Templates = Remarks. Prefix, Phrase Separator, Feeder Row Separator, aur No-event fallback ('Nil') chunein. Sirf 1 feeder ka remark chahiye to Tokens tab me Single → Feeders → Feeder Remark banayein!",
        effectText = "• {kv132Remarks}: Sirf 132 kV (Header/Footer/Excel)\n• {kv33Remarks}: Sirf 33 kV (Header/Footer/Excel)\n• {otherKvRemarks}: 11/220/baaki kV (Header/Footer/Excel)\n• {allRemarks}: Sabhi enabled feeders (Header/Footer/Excel)\n• {fdRemark}: Feeders Item line me us row ka remark\n• {evRemark}: Events Item line me us single event ka remark"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("FULL" to "Prefix: Full", "CB" to "Prefix: CB only", "NONE" to "No Prefix").forEach { (k, lbl) ->
                FilterChip(selected = prefixMode == k, onClick = { prefixMode = k }, label = { Text(lbl, fontSize = 10.sp) })
            }
            listOf(", " to "Sep: , ", " | " to "Sep: | ", "; " to "Sep: ; ").forEach { (k, lbl) ->
                FilterChip(selected = phraseSep == k, onClick = { phraseSep = k }, label = { Text(lbl, fontSize = 10.sp) })
            }
            listOf("\\n" to "Row: Newline", " || " to "Row: || ").forEach { (k, lbl) ->
                FilterChip(selected = rowSep == k, onClick = { rowSep = k }, label = { Text(lbl, fontSize = 10.sp) })
            }
            listOf("" to "Empty: Blank", "Nil" to "Empty: Nil", "No fault" to "Empty: No fault").forEach { (k, lbl) ->
                FilterChip(selected = emptyText == k, onClick = { emptyText = k }, label = { Text(lbl, fontSize = 10.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks", "fdRemark", "evRemark").forEach { tok ->
                FilterChip(selected = outputToken == tok, onClick = { outputToken = tok }, label = { Text("{$tok}", fontSize = 9.5.sp) })
            }
        }
        LiveResultBox(
            label = "Live Return Value of {$outputToken}",
            result = shownOutput.ifBlank { "(Khali)" }
        )
    }
}
