package com.example.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.interpolateTemplate
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.ManualInputType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnRulesLiveTesterCard() {
    var mode by remember { mutableStateOf(ColumnAllowedMode.HHMM) }
    var required by remember { mutableStateOf(true) }
    var minLen by remember { mutableStateOf(4) }
    var testInput by remember { mutableStateOf("0530") }
    var allowedDropdown by remember { mutableStateOf(listOf("oc", "ef", "86", "oc,ef")) }
    var customRegex by remember { mutableStateOf("^[A-Z0-9-]{2,6}$") }

    val validationResult = remember(mode, required, minLen, testInput, allowedDropdown, customRegex) {
        val v = testInput.trim()
        when {
            required && v.isEmpty() -> "ERROR: Khali nahi chhod sakte (Required = ON)"
            v.isNotEmpty() && minLen > 0 && v.length < minLen -> "ERROR: Kam se kam $minLen akshar/digits chahiye (abhi ${v.length})"
            v.isEmpty() -> "OK (Blank allowed jab Required = OFF)"
            mode == ColumnAllowedMode.DIGITS_ONLY && !v.all { it.isDigit() } -> "ERROR: Sirf digits (0-9) allowed hain"
            mode == ColumnAllowedMode.HHMM && !(v.length == 4 && v.all { it.isDigit() } && (v.substring(0, 2).toIntOrNull() ?: 99) in 0..23 && (v.substring(2, 4).toIntOrNull() ?: 99) in 0..59) ->
                "ERROR: Sahi HHMM format daalein (0000 se 2359)"
            mode == ColumnAllowedMode.LETTERS_ONLY && !v.all { it.isLetter() || it == ' ' } -> "ERROR: Sirf letters (A-Z) allowed hain"
            mode == ColumnAllowedMode.DROPDOWN_ONLY && allowedDropdown.none { it.equals(v, true) } ->
                "ERROR: Sirf dropdown list me se chunein: ${allowedDropdown.joinToString(", ")}"
            mode == ColumnAllowedMode.REGEX -> {
                try {
                    if (Regex(customRegex).matches(v)) "OK: Regex match hua!" else "ERROR: Regex ($customRegex) se match nahi hua"
                } catch (e: Exception) {
                    "ERROR: Galat Regex pattern — Health tab isko pakad lega!"
                }
            }
            else -> "OK: Value '$v' valid hai!"
        }
    }

    GuideCard(
        title = "3. Live Column Rule Tester (Har Allowed Mode)",
        whereLabel = "Customize > Rules",
        howToUse = "Mode chunein (ANY, DIGITS_ONLY, HHMM, LETTERS_ONLY, DROPDOWN_ONLY, REGEX), Required aur Min Length toggle karein, phir neeche test value type karke dekhein!",
        effectText = "Events sheet me galat entry dalte hi row red error dikhati hai aur export se pehle alert deti hai."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ColumnAllowedMode.entries.forEach { m ->
                FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.name, fontSize = 9.5.sp) })
            }
            FilterChip(selected = required, onClick = { required = !required }, label = { Text("Required: ${if (required) "ON" else "OFF"}", fontSize = 9.5.sp) })
            listOf(0, 2, 4).forEach { ml ->
                FilterChip(selected = minLen == ml, onClick = { minLen = ml }, label = { Text("MinLen: $ml", fontSize = 9.5.sp) })
            }
        }
        if (mode == ColumnAllowedMode.REGEX) {
            OutlinedTextField(
                value = customRegex,
                onValueChange = { customRegex = it },
                label = { Text("Regex Pattern", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            value = testInput,
            onValueChange = { testInput = it },
            label = { Text("Test Value type karein (e.g. 0530, oc, abc, 123)", fontSize = 10.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LiveResultBox(label = "Validation Result", result = validationResult)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextTplReplaceAndUniversalCard() {
    var findText by remember { mutableStateOf("to") }
    var replaceWith by remember { mutableStateOf("-") }
    var include132 by remember { mutableStateOf(true) }
    var include33 by remember { mutableStateOf(false) }

    val sampleFields = remember(include132, include33) {
        mapOf(
            "date" to "23/12/2026",
            "kv132Remarks" to if (include132) "132kV Main (CB-101): 0500 to 0522 oc" else "",
            "kv33Remarks" to if (include33) "Civil Line (CB-1): 0800 to 0815 tr+bd" else "",
            "sampleRemark" to "0500 to 0522 trip oc"
        )
    }
    val formula = "{=REPLACE({sampleRemark}, \"$findText\", \"$replaceWith\")}"
    val replaced = remember(formula, sampleFields) { interpolateTemplate(formula, sampleFields) }
    val combined = remember(sampleFields, include132, include33) {
        buildString {
            append("Report Date: ${sampleFields["date"]}")
            if (include132) append("\n132kV:\n${sampleFields["kv132Remarks"]}")
            if (include33) append("\n33kV:\n${sampleFields["kv33Remarks"]}")
        }
    }

    GuideCard(
        title = "3. Text Tpl · REPLACE() & Universal Remarks Tokens",
        whereLabel = "Customize > Text Tpl (Header / Item / Footer)",
        howToUse = "Text Tpl me {kv132Remarks}, {kv33Remarks}, {otherKvRemarks}, {allRemarks}, {fdRemark}, ya {evRemark} seedha daal sakte hain. Kisi text ke andar shabd badalne ke liye {=REPLACE(...)} use karein!",
        effectText = "Ek hi WhatsApp/Text report me 33 kV table ke neeche 132 kV feeders ke remarks bhi automatically jud jate hain."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = include132, onClick = { include132 = !include132 }, label = { Text("{kv132Remarks}: ${if (include132) "ON" else "OFF"}", fontSize = 10.sp) })
            FilterChip(selected = include33, onClick = { include33 = !include33 }, label = { Text("{kv33Remarks}: ${if (include33) "ON" else "OFF"}", fontSize = 10.sp) })
            listOf("to" to "-", "trip" to "FAULT", "oc" to "O/C").forEach { (f, r) ->
                FilterChip(selected = findText == f, onClick = { findText = f; replaceWith = r }, label = { Text("REPLACE '$f'→'$r'", fontSize = 9.5.sp) })
            }
        }
        LiveResultBox(label = "REPLACE Formula Output", result = "Formula: $formula\nResult:  $replaced")
        LiveResultBox(label = "Multi-Voltage Footer Preview", result = combined)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualAndConditionalTokenGuideCard() {
    var inputType by remember { mutableStateOf(ManualInputType.INTEGER) }
    var sampleVal by remember { mutableStateOf("2400") }
    var op by remember { mutableStateOf("lt") }
    var threshold by remember { mutableStateOf("2300") }

    val inputCheck = remember(inputType, sampleVal) {
        val v = sampleVal.trim()
        when (inputType) {
            ManualInputType.INTEGER -> if (v.isEmpty() || v.all { it.isDigit() }) "OK (Integer)" else "ERROR: Sirf 0-9 allowed"
            ManualInputType.DECIMAL -> if (v.isEmpty() || v.toDoubleOrNull() != null) "OK (Decimal)" else "ERROR: Valid decimal daalein"
            ManualInputType.LETTERS_ONLY -> if (v.isEmpty() || v.all { it.isLetter() || it == ' ' }) "OK (Letters)" else "ERROR: Sirf A-Z allowed"
            ManualInputType.TIME_HHMM -> if (v.length == 4 && v.all { it.isDigit() }) "OK (HHMM)" else "ERROR: 4 digit HHMM e.g. 1430"
            ManualInputType.YES_NO -> if (v.lowercase() in listOf("yes", "no", "y", "n")) "OK (Yes/No)" else "ERROR: Sirf Yes/No allowed"
            else -> "OK (${inputType.label})"
        }
    }

    val condMatch = remember(op, sampleVal, threshold) {
        val a = sampleVal.trim().toDoubleOrNull()
        val b = threshold.trim().toDoubleOrNull()
        when (op) {
            "eq" -> sampleVal.trim().equals(threshold.trim(), true)
            "neq" -> !sampleVal.trim().equals(threshold.trim(), true)
            "lt" -> a != null && b != null && a < b
            "gt" -> a != null && b != null && a > b
            "contains" -> sampleVal.contains(threshold, true)
            "empty" -> sampleVal.isBlank()
            else -> false
        }
    }

    GuideCard(
        title = "3. Manual Input Validation & Conditional Token Tester",
        whereLabel = "Customize > Tokens · Inputs Tab",
        howToUse = "Manual Input Type chunein (Integer, Decimal, Letters, Time HHMM, Yes/No). Conditional Rule Token ke liye operator (==, !=, <, >, contains, empty) chunein aur sample value badalkar dekhein THEN ya ELSE kya return hoga!",
        effectText = "Shift me input galat ho to Inputs tab me turant alert milta hai, aur Conditional Token automatically sahi status ('NORMAL' ya 'LOW SUPPLY') bana deta hai."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                ManualInputType.INTEGER, ManualInputType.DECIMAL, ManualInputType.LETTERS_ONLY,
                ManualInputType.TIME_HHMM, ManualInputType.YES_NO
            ).forEach { t ->
                FilterChip(selected = inputType == t, onClick = { inputType = t }, label = { Text(t.name, fontSize = 9.5.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("eq" to "==", "neq" to "!=", "lt" to "<", "gt" to ">", "contains" to "contains", "empty" to "empty").forEach { (k, lbl) ->
                FilterChip(selected = op == k, onClick = { op = k }, label = { Text(lbl, fontSize = 9.5.sp) })
            }
        }
        OutlinedTextField(
            value = sampleVal,
            onValueChange = { sampleVal = it },
            label = { Text("Sample Value (threshold: $threshold)", fontSize = 10.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LiveResultBox(
            label = "Input Check + Conditional Output",
            result = "Input Validation: $inputCheck\nRule ($sampleVal $op $threshold) → ${if (condMatch) "MATCH → THEN: 'LOW / ALERT'" else "NO MATCH → ELSE: 'NORMAL'"}"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthExcelBackupLiveGuideCards() {
    var scenario by remember { mutableStateOf("DUP") }
    var excelCell by remember { mutableStateOf("D7") }
    var excelToken by remember { mutableStateOf("{usefulsupply_40mva1}") }
    var backupMode by remember { mutableStateOf("EXPORT") }

    val healthText = when (scenario) {
        "DUP" -> "ERROR: Duplicate token {tripDur}\nKaran: 'tripDur' pehle se Register ka built-in token hai.\nSolution: Naya unique naam rakhein jaise {my_trip_dur_132}."
        "BROKEN" -> "ERROR: Unknown placeholder {fedderName}\nKaran: Spelling galat hai ya token delete ho gaya.\nSolution: Sahi token {feederName} chunein ya Token create karein."
        "CYCLE" -> "ERROR: Circular token loop (A → B → A)\nKaran: Token A apne aap ko ya B ke zariye wapas A ko call kar raha hai.\nSolution: Ek side ka reference hata kar simple value ya alag source chunein."
        "REGEX" -> "ERROR: Invalid regex '[0-9+'\nKaran: Bracket band nahi hai.\nSolution: Sahi pattern likhein jaise '^[0-9]+$'."
        else -> "ERROR: Missing Feeder CB-99\nKaran: Token CB-99 par point karta hai jo Feeders list me nahi hai.\nSolution: Feeders tab me CB-99 jodein ya Token ka feeder re-pick karein."
    }

    val backupText = when (backupMode) {
        "EXPORT" -> "{\n  \"app\": \"Toolkit\",\n  \"data\": { \"events\": [...], \"feeders\": [...] },\n  \"customization\": { \"remarksTemplates\": { \"universalEnabled\": true, ... }, \"customTokens\": [...] }\n}"
        "IMPORT" -> "Import Preview:\n• Events, Feeders, History restore honge\n• Saare Universal Remarks rules, Tokens, Text Tpls & Highlights wapas aayenge\n• Apply dabane se pehle preview dikhta hai."
        else -> "Reset Defaults:\n• Default 132/33 kV feeders, deduplicated flags, aur aapka default Report Text Template restore hote hain (custom tokens list empty reset hoti hai)."
    }

    GuideCard(
        title = "3. Health Error Simulator (Error + Karan + Solution)",
        whereLabel = "Customize > Health",
        howToUse = "Neeche koi bhi galti chunein aur dekhein ki Health tab kaise pakadta hai aur solution batata hai.",
        effectText = "Same token naam 2 alg data sources ke liye Health block karta hai — taaki report me kabhi galat value na aaye."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("DUP" to "Duplicate Token", "BROKEN" to "Broken Ref", "CYCLE" to "Loop/Cycle", "REGEX" to "Bad Regex", "FEEDER" to "Missing Feeder").forEach { (k, lbl) ->
                FilterChip(selected = scenario == k, onClick = { scenario = k }, label = { Text(lbl, fontSize = 9.5.sp) })
            }
        }
        LiveResultBox(label = "Health Inspector Output", result = healthText)
    }

    GuideCard(
        title = "4. Excel (.xlsx) Cell Mapping Live Preview",
        whereLabel = "Reports > Excel Export",
        howToUse = "Official Excel template pick karke cell address (jaise D7, B12, E2) ko kisi bhi token se map karein—including Universal Remarks tokens!",
        effectText = "Har export me selected Excel cell me automatically fresh value bhar jati hai bina formula kharab kiye."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("D7", "B12", "E2").forEach { c ->
                FilterChip(selected = excelCell == c, onClick = { excelCell = c }, label = { Text("Cell $c", fontSize = 9.5.sp) })
            }
            listOf("{usefulsupply_40mva1}", "{kv132Remarks}", "{allRemarks}", "{date}").forEach { t ->
                FilterChip(selected = excelToken == t, onClick = { excelToken = t }, label = { Text(t, fontSize = 9.sp) })
            }
        }
        val filled = when (excelToken) {
            "{usefulsupply_40mva1}" -> "2400"
            "{kv132Remarks}" -> "132kV Main (CB-101): 0500 to 0522 oc"
            "{allRemarks}" -> "132kV Main (CB-101): ... | Civil Line (CB-1): ..."
            else -> "23/12/2026"
        }
        LiveResultBox(label = "Sheet Preview", result = "Mapping: $excelCell ← $excelToken\nExcel Cell $excelCell me bhara jayega: \"$filled\"")
    }

    GuideCard(
        title = "5. History & Backup JSON Live Preview",
        whereLabel = "Customize > History & Backup",
        howToUse = "Export, Import, ya Reset mode chunein aur dekhein ki kya save ya restore hota hai.",
        effectText = "100% offline JSON file — doosri device me Share karke 1 click me poora setup clone kar sakte hain."
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("EXPORT" to "Export JSON", "IMPORT" to "Import Preview", "RESET" to "Reset Defaults").forEach { (k, lbl) ->
                FilterChip(selected = backupMode == k, onClick = { backupMode = k }, label = { Text(lbl, fontSize = 10.sp) })
            }
        }
        LiveResultBox(label = "Backup Action Result", result = backupText)
    }
}
