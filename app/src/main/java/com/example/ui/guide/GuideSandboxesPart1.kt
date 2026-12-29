package com.example.ui.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.config.DefaultConfig
import com.example.core.engine.formatRemarkTemplate
import com.example.core.engine.matchesSkipRowCondition
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.RemarkCustomPlaceholder
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
internal fun GuideCard(
    title: String,
    whereLabel: String,
    howToUse: String,
    effectText: String,
    badge: String? = null,
    content: @Composable () -> Unit
) {
    val extra = LocalToolkitColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extra.gridBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (!badge.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = badge,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = "Kahan milta hai: $whereLabel",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = "Kaise use karein: $howToUse",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Kya asar hoga: $effectText",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = extra.gridBorder)
            content()
        }
    }
}

@Composable
internal fun LiveResultBox(
    label: String,
    result: String,
    isError: Boolean = false,
    note: String? = null
) {
    val extra = LocalToolkitColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isError) extra.errorRowBg else extra.validBadgeBg.copy(alpha = 0.65f),
        border = BorderStroke(
            1.dp,
            if (isError) MaterialTheme.colorScheme.error else extra.validBadgeText.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (isError) MaterialTheme.colorScheme.error else extra.validBadgeText
            )
            Text(
                text = result,
                fontFamily = JetBrainsMonoFont,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!note.isNullOrBlank()) {
                Text(
                    text = note,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemarksGuideSection() {
    val dropdowns = remember { DefaultConfig.defaultDropdowns() }

    // 1. Custom Conditional Rule live tester
    var sampleType by remember { mutableStateOf("TR") }
    var sampleFlag by remember { mutableStateOf("oc,86") }
    var sampleSide by remember { mutableStateOf("D") }
    var sampleCb by remember { mutableStateOf("1") }
    var sampleDurMin by remember { mutableStateOf(45) }
    var ruleType by remember { mutableStateOf("TR") }
    var ruleFlag by remember { mutableStateOf("oc,86") }
    var ruleSide by remember { mutableStateOf("ANY") }
    var ruleCb by remember { mutableStateOf("") }
    var ruleMinDur by remember { mutableStateOf(10) }
    var ruleMaxDur by remember { mutableStateOf(120) }
    var ruleTemplate by remember { mutableStateOf("{range} heavy {flagFull} trip ({dur})") }
    var ruleEnabled by remember { mutableStateOf(true) }

    val defaultTpl = when (sampleType) {
        "BD" -> "{range} b/d {sideEnd}"
        "TRBD" -> "{range} trip and b/d {sideEnd}"
        "SD" -> "{range} s/d {sideEnd}"
        "RO" -> "{range} roster"
        "OP" -> "{range} cb open"
        "FR" -> "{range} free"
        else -> "{range} trip"
    }

    val ruleMatches = ruleEnabled &&
        (ruleType == "ALL" || ruleType.equals(sampleType, true)) &&
        (ruleFlag == "ANY" || ruleFlag.equals(sampleFlag, true)) &&
        (ruleSide == "ANY" || ruleSide.equals(sampleSide, true)) &&
        (ruleCb.isBlank() || ruleCb.trim() == sampleCb) &&
        sampleDurMin in ruleMinDur..ruleMaxDur

    val seMin = 5 * 60
    val takMin = seMin + sampleDurMin
    val takHHMM = "%02d%02d".format((takMin / 60) % 24, takMin % 60)
    val chosenTpl = if (ruleMatches) ruleTemplate else defaultTpl
    val renderedRemark = remember(chosenTpl, sampleType, sampleFlag, sampleSide, sampleCb, sampleDurMin) {
        formatRemarkTemplate(
            template = chosenTpl,
            seHHMM = "0500",
            takHHMM = takHHMM,
            seMin = seMin,
            takMin = takMin,
            flag = sampleFlag,
            side = when (sampleSide.uppercase()) {
                "T" -> com.example.core.model.SideCode.T
                "D" -> com.example.core.model.SideCode.D
                else -> com.example.core.model.SideCode.NONE
            },
            rawSide = sampleSide,
            typeCode = sampleType,
            cbNo = sampleCb,
            feederName = if (sampleCb == "1") "Civil Line" else "Ladies Park",
            kv = "33",
            dropdowns = dropdowns
        )
    }

    GuideCard(
        title = "1. Remarks · Custom Conditional Rules",
        whereLabel = "Customize > Remarks > Custom Conditional Rules",
        howToUse = "Rule me Type, Flag, Side, CB, aur Min/Max Duration (minutes) set karein aur apna custom template likhein. App upar se neeche check karta hai—jo pehla rule match hota hai wahi jeetta hai.",
        effectText = "33 kV Report table ke Remarks column, Text Report, PDF aur Excel Remarks cell sab jagah yahi wording automatic dikhegi.",
        badge = "Live Simulator"
    ) {
        Text("Sample Event (Test Input):", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("TR", "BD", "TRBD", "SD", "RO", "OP", "FR").forEach { t ->
                FilterChip(selected = sampleType == t, onClick = { sampleType = t }, label = { Text(t, fontSize = 10.sp) })
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("oc", "ef", "86", "oc,86", "ef,86").forEach { f ->
                FilterChip(selected = sampleFlag == f, onClick = { sampleFlag = f }, label = { Text("Flag: $f", fontSize = 10.sp) })
            }
            listOf("D", "T").forEach { s ->
                FilterChip(selected = sampleSide == s, onClick = { sampleSide = s }, label = { Text("Side: $s", fontSize = 10.sp) })
            }
            listOf("1", "2").forEach { cb ->
                FilterChip(selected = sampleCb == cb, onClick = { sampleCb = cb }, label = { Text("CB-$cb", fontSize = 10.sp) })
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(5, 20, 45, 90, 150).forEach { m ->
                FilterChip(selected = sampleDurMin == m, onClick = { sampleDurMin = m }, label = { Text("${m}m", fontSize = 10.sp) })
            }
        }

        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Custom Rule Filter (Match conditions):", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Enabled", fontSize = 10.sp)
                Switch(checked = ruleEnabled, onCheckedChange = { ruleEnabled = it })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("ALL", "TR", "BD", "SD", "RO").forEach { t ->
                FilterChip(selected = ruleType == t, onClick = { ruleType = t }, label = { Text("Match $t", fontSize = 10.sp) })
            }
            listOf("ANY", "oc,86", "oc", "ef").forEach { f ->
                FilterChip(selected = ruleFlag == f, onClick = { ruleFlag = f }, label = { Text("Flag=$f", fontSize = 10.sp) })
            }
            listOf("ANY", "D", "T").forEach { s ->
                FilterChip(selected = ruleSide == s, onClick = { ruleSide = s }, label = { Text("Side=$s", fontSize = 10.sp) })
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("" to "Any CB", "1" to "Sirf CB-1", "2" to "Sirf CB-2").forEach { (v, lbl) ->
                FilterChip(selected = ruleCb == v, onClick = { ruleCb = v }, label = { Text(lbl, fontSize = 10.sp) })
            }
            listOf(0 to "Min 0m", 10 to "Min 10m", 60 to "Min 60m").forEach { (v, lbl) ->
                FilterChip(selected = ruleMinDur == v, onClick = { ruleMinDur = v }, label = { Text(lbl, fontSize = 10.sp) })
            }
            listOf(30 to "Max 30m", 120 to "Max 120m", 1440 to "Max 24h").forEach { (v, lbl) ->
                FilterChip(selected = ruleMaxDur == v, onClick = { ruleMaxDur = v }, label = { Text(lbl, fontSize = 10.sp) })
            }
        }
        OutlinedTextField(
            value = ruleTemplate,
            onValueChange = { ruleTemplate = it },
            label = { Text("Rule Template (when matched)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LiveResultBox(
            label = if (ruleMatches) "CUSTOM RULE MATCH HUA -> Custom template laga" else "Rule match NAHI hua -> Default template laga",
            result = renderedRemark,
            isError = false,
            note = "Used template: $chosenTpl"
        )
    }

    // 2. Custom Placeholder + Built-in Placeholder Guide
    var phKey by remember { mutableStateOf("shiftTag") }
    var phValue by remember { mutableStateOf("Night Shift") }
    var hideFlagFull by remember { mutableStateOf(false) }

    val phOut = remember(phKey, phValue, hideFlagFull) {
        val raw = "{range} trip {flagFull} [$phKey={$phKey}]"
        val afterHide = if (hideFlagFull) raw.replace("{flagFull}", "") else raw
        formatRemarkTemplate(
            template = afterHide,
            seHHMM = "0500",
            takHHMM = "0545",
            seMin = 300,
            takMin = 345,
            flag = "oc",
            side = com.example.core.model.SideCode.D,
            rawSide = "D",
            typeCode = "TR",
            cbNo = "1",
            feederName = "Civil Line",
            kv = "33",
            dropdowns = dropdowns,
            customPlaceholders = listOf(RemarkCustomPlaceholder(phKey.trim(), phValue))
        )
    }

    GuideCard(
        title = "2. Remarks · Custom Placeholder & Hide Built-in",
        whereLabel = "Customize > Remarks > Custom Placeholders",
        howToUse = "Naya key-value banayein (e.g. key = shiftTag, value = Night Shift) aur template me {shiftTag} likhein. Built-in key ({flagFull}, {se}, {dur}) jaisa same naam rakhne par Health duplicate error dega.",
        effectText = "Repeated words (jaise substation label, shift tag, remark prefix) ek jagah badalne se sabhi remark templates me update ho jate hain. Kisi built-in placeholder ko hide karne par wo output me blank ho jata hai."
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = phKey,
                onValueChange = { phKey = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' } },
                label = { Text("Key") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = phValue,
                onValueChange = { phValue = it },
                label = { Text("Value") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Hide built-in {flagFull}?", fontSize = 11.sp)
            Switch(checked = hideFlagFull, onCheckedChange = { hideFlagFull = it })
        }
        LiveResultBox(
            label = "Live Placeholder Output",
            result = phOut,
            note = "Built-in keys: {range}, {remarkSe}/{se}, {remarkTak}/{tak}, {remarkDur}/{dur}, {remarkReason}, {flagFull}, {remarkFlag}/{flag}, {sideEnd}, {remarkSide}/{side}, {typeFull}, {remarkType}/{type}, {cb}, {feeder}, {remarkKv}/{kv}"
        )
    }

    // 3. Separator & TR+BD Merge Guide
    var sep by remember { mutableStateOf(", ") }
    val eventsJoined = listOf("0500 to 0630 trip and b/d 'd' end", "1000 to 1100 s/d 't' end")
    GuideCard(
        title = "3. Remarks · Separator & TR+BD Merge",
        whereLabel = "Customize > Remarks > Separator / TR+BD",
        howToUse = "Separator box me batayein ki ek hi feeder ke 2 events ke beech kya lage (comma, pipe, ya slash). Jab same time par TR aur BD dono entry hoti hain to app automatic unhe 'TR+BD' merge template se jodta hai.",
        effectText = "33 kV table ke Remarks cell me saare events isi separator se judte hain, aur Text Tpl me {=REPLACE(remarks, \", \", \"\\n\")} ise alag-alag line me tod deta hai."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(", " to "Comma (, )", " | " to "Pipe ( | )", " ; " to "Semicolon (;)", " / " to "Slash ( / )", "\n" to "New Line").forEach { (v, lbl) ->
                FilterChip(selected = sep == v, onClick = { sep = v }, label = { Text(lbl, fontSize = 10.sp) })
            }
        }
        LiveResultBox(
            label = "2 Events ek saath Remarks me",
            result = eventsJoined.joinToString(sep)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextTplGuideSection() {
    // 1. Skip Row If live tester using REAL engine function matchesSkipRowCondition
    val sampleRows = remember {
        listOf(
            linkedMapOf("cbNo" to "1", "feederDisplay" to "Civil Line", "kv" to "33", "actualSupply" to "22.30", "remarks" to "0500 to 0630 trip"),
            linkedMapOf("cbNo" to "2", "feederDisplay" to "Ladies Park", "kv" to "33", "actualSupply" to "24", "remarks" to ""),
            linkedMapOf("cbNo" to "72", "feederDisplay" to "Jagritivihar", "kv" to "132", "actualSupply" to "24", "remarks" to ""),
            linkedMapOf("cbNo" to "3", "feederDisplay" to "Shastrinagar", "kv" to "33", "actualSupply" to "18.15", "remarks" to "1000 to 1545 s/d 'd' end")
        )
    }
    var skipField by remember { mutableStateOf("actualSupply") }
    var skipOp by remember { mutableStateOf("eq") }
    var skipValue by remember { mutableStateOf("24") }

    GuideCard(
        title = "1. Text Tpl · Skip Row If (Real Engine Tester)",
        whereLabel = "Customize > Text Tpl > Skip row if",
        howToUse = "Field chunein (jaise actualSupply, remarks, kv), Operator chunein (=, not =, >, <, contains, empty, not_empty), aur Value likhein. Jis row par ye condition TRUE hogi, wo row text report se chhup (skip) jayegi.",
        effectText = "Clean WhatsApp/summary reports banate waqt full-supply (24 hrs) ya khali remarks wale feeders automatically hat jate hain. Isse sirf kaam ki lines dikhti hain.",
        badge = "Real Engine"
    ) {
        Text("Field chunein:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("actualSupply", "remarks", "kv", "cbNo", "feederDisplay").forEach { f ->
                FilterChip(
                    selected = skipField == f,
                    onClick = {
                        skipField = f
                        when (f) {
                            "actualSupply" -> { skipOp = "eq"; skipValue = "24" }
                            "remarks" -> { skipOp = "empty"; skipValue = "" }
                            "kv" -> { skipOp = "neq"; skipValue = "132" }
                            "cbNo" -> { skipOp = "eq"; skipValue = "2" }
                            "feederDisplay" -> { skipOp = "contains"; skipValue = "Line" }
                        }
                    },
                    label = { Text(f, fontSize = 10.sp, fontFamily = JetBrainsMonoFont) }
                )
            }
        }
        Text("Operator chunein:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                "eq" to "= equal",
                "neq" to "not =",
                "gt" to "> greater",
                "lt" to "< less",
                "contains" to "contains",
                "empty" to "empty",
                "not_empty" to "not empty"
            ).forEach { (op, lbl) ->
                FilterChip(selected = skipOp == op, onClick = { skipOp = op }, label = { Text(lbl, fontSize = 10.sp) })
            }
        }
        if (skipOp != "empty" && skipOp != "not_empty") {
            OutlinedTextField(
                value = skipValue,
                onValueChange = { skipValue = it },
                label = { Text("Compare Value") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        val extra = LocalToolkitColors.current
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            sampleRows.forEach { row ->
                val skipped = matchesSkipRowCondition(row, skipField, skipOp, skipValue)
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (skipped) extra.errorRowBg else extra.validBadgeBg.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CB-${row["cbNo"]} ${row["feederDisplay"]} (${row["kv"]}kV) · Sup:${row["actualSupply"]}",
                            fontSize = 10.5.sp,
                            fontFamily = JetBrainsMonoFont,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (skipped) "SKIP" else "DIKHEGA",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (skipped) MaterialTheme.colorScheme.error else extra.validBadgeText
                        )
                    }
                }
            }
        }
    }

    // 2. Multi-source Text Tpl preview
    var srcSet by remember { mutableStateOf(setOf("report33", "register", "events")) }
    val allSrc = listOf(
        "report33" to "33 kV",
        "register" to "Register",
        "events" to "Events",
        "feeders" to "Feeders",
        "inputs" to "Inputs",
        "tokens" to "Tokens",
        "meta" to "Meta"
    )
    val previewParts = buildList {
        if ("report33" in srcSet) add("Civil Line (CB-1): 22.30 hrs")
        if ("register" in srcSet) add("Useful={usefulSupply}:2230")
        if ("events" in srcSet) add("Event={flag}:oc {se}-{tak}:0500-0630")
        if ("feeders" in srcSet) add("kV={kv}:33")
        if ("inputs" in srcSet) add("ShiftLead={shift_lead}:Amit")
        if ("tokens" in srcSet) add("TF1={usefulsupply_40mva1}:2400")
        if ("meta" in srcSet) add("Valid={validCount}:3")
    }

    GuideCard(
        title = "2. Text Tpl · Multi-Source & Item Separator",
        whereLabel = "Customize > Text Tpl > Data Sources",
        howToUse = "Ek se zyada source chip select karein! Pehla source rows decide karta hai (primary), baaki sources CB number ke hisaab se automatic jud jate hain (secondary).",
        effectText = "Ek hi template line me 33 kV supply, Register usefulSupply, Events flag, Feeders kV, Manual Inputs aur Custom Tabs ka data ek saath dikhaya ja sakta hai."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            allSrc.forEach { (code, lbl) ->
                val on = code in srcSet
                FilterChip(
                    selected = on,
                    onClick = {
                        srcSet = if (on && srcSet.size > 1) srcSet - code else srcSet + code
                    },
                    label = { Text(lbl, fontSize = 10.sp) }
                )
            }
        }
        LiveResultBox(
            label = "Rendered Multi-Source Row Preview (${srcSet.size} sources)",
            result = previewParts.joinToString(" | "),
            note = "Har built-in source ke apne unique token keys hote hain (e.g. cbNo, regCbNo, evCbNo, fdCbNo) — clash kabhi nahi hota!"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DropdownsRulesGuideSection() {
    var allowedMode by remember { mutableStateOf(ColumnAllowedMode.HHMM) }
    var required by remember { mutableStateOf(true) }
    var sampleVal by remember { mutableStateOf("0930") }
    var customErr by remember { mutableStateOf("Keval 4 digit time bharein (e.g. 0930)") }
    val checkDropdown = allowedMode == ColumnAllowedMode.DROPDOWN_ONLY
    val valid = remember(allowedMode, required, sampleVal) {
        val t = sampleVal.trim()
        when {
            t.isEmpty() -> !required
            allowedMode == ColumnAllowedMode.ANY -> true
            allowedMode == ColumnAllowedMode.DIGITS_ONLY -> t.all { it.isDigit() }
            allowedMode == ColumnAllowedMode.HHMM -> t.length == 4 && t.all { it.isDigit() } && t.take(2).toInt() in 0..24 && t.drop(2).toInt() in 0..59
            allowedMode == ColumnAllowedMode.LETTERS_ONLY -> t.all { it.isLetter() }
            allowedMode == ColumnAllowedMode.DROPDOWN_ONLY -> t.uppercase() in setOf("TR", "BD", "SD", "RO", "OC", "EF", "D", "T")
            else -> t.matches(Regex("^[A-Za-z0-9,]+$"))
        }
    }

    GuideCard(
        title = "1. Dropdowns (Flag / Type / Side)",
        whereLabel = "Customize > Dropdowns (Add button top bar me)",
        howToUse = "Flag, Type, ya Side chunein aur upar 'Add Flag/Type/Side' button dabakar Code aur Full Form likhein.",
        effectText = "Naya code turant Events sheet ke Picker list, Full Forms dialog, validation check, aur Remarks ke {flagFull}/{typeFull} me kaam karne lagta hai."
    ) {
        LiveResultBox(
            label = "Example",
            result = "Code: oc,86  ->  Full Form: Over Current,Master Trip / Lockout Relay",
            note = "Tip: Duplicate code daalne par Health tab turant error aur solution dikhata hai."
        )
    }

    GuideCard(
        title = "2. Column Rules (Events Validation)",
        whereLabel = "Customize > Rules",
        howToUse = "Har Events column (CB, Se, Flag, Tak, Type, Side, Remark, Jack Bus) ke liye Allowed Mode, Required, Required-With Dependencies (dropdown value filter sahit), Min/Max length, Custom Regex aur Hindi Error Message set karein. Upar sub-tabs se Engine & Range ({range} format), Register Calc aur 33kV Calc formulas bhi badal sakte hain.",
        effectText = "Galat entry karte hi H·Check column laal (error) ho jata hai aur aapka likha custom Hindi message dikhata hai."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                ColumnAllowedMode.HHMM to "HHMM",
                ColumnAllowedMode.DIGITS_ONLY to "Digits",
                ColumnAllowedMode.LETTERS_ONLY to "Letters",
                ColumnAllowedMode.DROPDOWN_ONLY to "Dropdown",
                ColumnAllowedMode.ANY to "Any"
            ).forEach { (m, lbl) ->
                FilterChip(
                    selected = allowedMode == m,
                    onClick = {
                        allowedMode = m
                        sampleVal = when (m) {
                            ColumnAllowedMode.HHMM -> "0930"
                            ColumnAllowedMode.DIGITS_ONLY -> "72"
                            ColumnAllowedMode.LETTERS_ONLY -> "AB"
                            ColumnAllowedMode.DROPDOWN_ONLY -> "TR"
                            else -> "Note 1"
                        }
                    },
                    label = { Text(lbl, fontSize = 10.sp) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Required (khali hone par error)", fontSize = 11.sp)
            Switch(checked = required, onCheckedChange = { required = it })
        }
        OutlinedTextField(
            value = sampleVal,
            onValueChange = { sampleVal = it },
            label = { Text("Sample value type karke test karein") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LiveResultBox(
            label = if (valid) "VALID (OK)" else "ERROR — Check column me dikhega",
            result = if (valid) "Accepted: \"$sampleVal\"" else customErr,
            isError = !valid,
            note = if (checkDropdown) "Allowed dropdown codes demo: TR, BD, SD, RO, OC, EF, D, T" else "Disable manual typing ON karne par user sirf picker se chun sakta hai."
        )
    }
}
