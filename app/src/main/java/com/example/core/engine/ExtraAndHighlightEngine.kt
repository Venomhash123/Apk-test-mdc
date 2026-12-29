package com.example.core.engine

import com.example.core.model.CalcOp
import com.example.core.model.CalcOperandMode
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.FeederRow
import com.example.core.model.HighlightColor
import com.example.core.model.HighlightCondition
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightResult
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.Report33Row
import com.example.core.model.ValidatedEvent
import kotlin.math.abs

/**
 * Pure Kotlin engine for Phase 9 extra columns (including visual calculated columns)
 * and row highlight rules (without formulas). Zero Android imports, minSdk 24 safe.
 */
object ExtraAndHighlightEngine {

    private val HHMM_FOUR = Regex("^(\\d{2})(\\d{2})$")
    private val DECIMAL_NUM = Regex("^-?\\d+(\\.\\d+)?$")

    data class FieldOption(val key: String, val label: String)

    fun builtInFieldsForEvents(): List<FieldOption> = listOf(
        FieldOption("cbNo", "CB no."),
        FieldOption("se", "Se (hhmm)"),
        FieldOption("flag", "Flag"),
        FieldOption("tak", "Tak (hhmm)"),
        FieldOption("type", "Type"),
        FieldOption("side", "कारण (Reason)"),
        FieldOption("reason", "Remark (Col G)"),
        FieldOption("jackBusCb", "Jack Bus CB"),
        FieldOption("checkMessage", "Check message"),
        FieldOption("isValid", "Is Valid (Y/N)")
    )

    fun builtInFieldsForFeeders(): List<FieldOption> = listOf(
        FieldOption("cbNo", "CB no."),
        FieldOption("kv", "kV"),
        FieldOption("name", "Name"),
        FieldOption("hideIn33kV", "Show in 33 kV (Y/N)"),
        FieldOption("isJackBus", "Jack Bus (Y/N)")
    )

    fun builtInFieldsForReport33(): List<FieldOption> = listOf(
        FieldOption("cbNo", "CB no."),
        FieldOption("substation", "Substation"),
        FieldOption("feederDisplay", "Feeder Name"),
        FieldOption("scheduledSupply", "Scheduled Supply"),
        FieldOption("actualSupply", "Actual Supply"),
        FieldOption("compensated", "Compensated"),
        FieldOption("reason", "Reason"),
        FieldOption("remarks", "Remarks")
    )

    fun builtInFieldsForRegister(): List<FieldOption> = listOf(
        FieldOption("cbNo", "CB no."),
        FieldOption("feederName", "Feeder Name"),
        FieldOption("heading", "Block Heading"),
        FieldOption("note", "Block Note"),
        FieldOption("tripSe", "Trip Se"),
        FieldOption("tripTak", "Trip Tak"),
        FieldOption("tripDur", "Trip Avadhi"),
        FieldOption("tripFlag", "Trip Flag"),
        FieldOption("bdSe", "BD Se"),
        FieldOption("bdTak", "BD Tak"),
        FieldOption("bdDur", "BD Avadhi"),
        FieldOption("bdReason", "BD कारण (Reason)"),
        FieldOption("sdSe", "SD Se"),
        FieldOption("sdTak", "SD Tak"),
        FieldOption("sdDur", "SD Avadhi"),
        FieldOption("sdReason", "SD Reason"),
        FieldOption("roSe", "R/O Se"),
        FieldOption("roTak", "R/O Tak"),
        FieldOption("roDur", "R/O Avadhi"),
        FieldOption("roType", "R/O Type"),
        FieldOption("roReason", "R/O कारण (Reason)"),
        FieldOption("totalWithRo", "Kul (R/O sahit)"),
        FieldOption("totalWithoutRo", "Kul (bina R/O)"),
        FieldOption("usefulSupply", "Upyogi Supply")
    )

    fun registerRowHighlightKey(cbNo: String, rowIndex: Int): String = "${cbNo.trim()}#$rowIndex"

    fun allFields(
        builtIns: List<FieldOption>,
        extraCols: List<ExtraColumnConfig>
    ): List<FieldOption> = builtIns + extraCols.map { FieldOption(it.id, it.label.ifBlank { it.id }) }

    /**
     * Evaluates all extra columns in order so later calculated columns can reference earlier ones.
     * Mutates a copy of [baseFields] and returns both the full field map (built-in + extra) and
     * the extra-only map (keyed by column id).
     */
    fun evaluateExtraColumns(
        baseFields: Map<String, String>,
        extraCols: List<ExtraColumnConfig>,
        rawCustomValues: Map<String, String>,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null,
        rowFeederId: String? = null,
        rowCbNo: String? = null
    ): Pair<Map<String, String>, Map<String, String>> {
        val fields = LinkedHashMap<String, String>(baseFields)
        val extraOut = LinkedHashMap<String, String>()
        // Seed raw stored values first (for non-calculated columns)
        for ((k, v) in rawCustomValues) {
            fields[k] = v
            fields["extra:$k"] = v
            extraOut[k] = v
        }
        // Evaluate in definition order so calculated cols can chain cleanly
        for (col in extraCols) {
            val baseValue = if (col.kind == ExtraColKind.CALCULATED) {
                evaluateCalculatedColumn(
                    col = col,
                    fields = fields,
                    customTokens = customTokens,
                    tokenContext = tokenContext,
                    rowFeederId = rowFeederId,
                    rowCbNo = rowCbNo
                )
            } else {
                rawCustomValues[col.id].orEmpty().ifBlank { col.defaultValue }
            }
            val value = if (col.conditionalRules.isNotEmpty() && tokenContext != null) {
                val synthetic = CustomTokenConfig(
                    id = "__xcol_${col.id}",
                    key = "__xcol_${col.id}",
                    conditionalSpec = com.example.core.model.ConditionalTokenSpec(
                        branches = col.conditionalRules,
                        elseValue = baseValue
                    )
                )
                val out = TokenEngine.evaluateToken(
                    token = synthetic,
                    context = tokenContext,
                    allTokensByKey = customTokens.associateBy { it.key.lowercase() },
                    rowFeederId = rowFeederId,
                    rowCbNo = rowCbNo,
                    visiting = mutableSetOf()
                ).resolvedValue
                out.replace("{value}", baseValue)
            } else {
                baseValue
            }
            fields[col.id] = value
            fields["extra:${col.id}"] = value
            extraOut[col.id] = value
        }
        return fields to extraOut
    }

    fun evaluateCalculatedColumn(
        col: ExtraColumnConfig,
        fields: Map<String, String>,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null,
        rowFeederId: String? = null,
        rowCbNo: String? = null
    ): String {
        val spec = col.calc ?: return ""
        val rawA = resolveFieldValue(fields, spec.colA)
        val rawB = when (spec.operandBMode) {
            CalcOperandMode.COLUMN -> resolveFieldValue(fields, spec.colB)
            CalcOperandMode.FIXED -> spec.fixedB
            CalcOperandMode.TOKEN -> resolveTokenOperand(
                tokenKey = spec.tokenKeyB,
                customTokens = customTokens,
                tokenContext = tokenContext,
                rowFeederId = rowFeederId,
                rowCbNo = rowCbNo
            )
        }

        return when (spec.op) {
            CalcOp.JOIN -> {
                val sep = spec.separator.ifEmpty { " " }
                listOf(rawA.trim(), rawB.trim()).filter { it.isNotEmpty() }.joinToString(sep)
            }
            CalcOp.TIME_DIFF -> {
                val minA = parseTimeMinutes(rawA) ?: return ""
                val minB = parseTimeMinutes(rawB) ?: return ""
                if (minB < minA) "" else minutesToHHMM(minB - minA)
            }
            CalcOp.ADD, CalcOp.SUB, CalcOp.MUL, CalcOp.DIV -> {
                val numA = parseNumericValue(rawA) ?: return ""
                val numB = parseNumericValue(rawB) ?: return ""
                val res = when (spec.op) {
                    CalcOp.ADD -> numA + numB
                    CalcOp.SUB -> numA - numB
                    CalcOp.MUL -> numA * numB
                    CalcOp.DIV -> if (abs(numB) < 1e-12) return "" else numA / numB
                    else -> return ""
                }
                if (res.isNaN() || res.isInfinite()) "" else formatNumber(res)
            }
        }
    }

    private fun resolveFieldValue(fields: Map<String, String>, key: String): String {
        val clean = key.trim()
        if (clean.isEmpty()) return ""
        fields[clean]?.let { return it }
        return fields.entries.firstOrNull { it.key.equals(clean, ignoreCase = true) }?.value.orEmpty()
    }

    private fun resolveTokenOperand(
        tokenKey: String,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext?,
        rowFeederId: String?,
        rowCbNo: String?
    ): String {
        val cleanKey = tokenKey.trim().removePrefix("{").removeSuffix("}")
        if (cleanKey.isEmpty() || customTokens.isEmpty()) return ""
        if (tokenContext == null) {
            val tok = customTokens.firstOrNull { it.key.equals(cleanKey, ignoreCase = true) }
            return tok?.value?.ifBlank { tok.manualSpec?.defaultValue.orEmpty() }.orEmpty()
        }
        return TokenEngine.interpolateWithTokens(
            template = "{$cleanKey}",
            tokens = customTokens,
            context = tokenContext,
            rowFeederId = rowFeederId,
            rowCbNo = rowCbNo
        ).trim().let { if (it == "{$cleanKey}") "" else it }
    }

    /**
     * Parses HHMM (`0000`–`2400`) or `HH:MM` or `H.MM` (dot-minutes supply format) into minutes.
     */
    private fun parseTimeMinutes(raw: String): Int? {
        val cleaned = raw.trim().replace(":", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        val m = HHMM_FOUR.matchEntire(cleaned)
        if (m != null) {
            val hh = m.groupValues[1].toIntOrNull() ?: return null
            val mm = m.groupValues[2].toIntOrNull() ?: return null
            if (mm > 59 || hh > 24 || (hh == 24 && mm > 0)) return null
            return hh * 60 + mm
        }
        return null
    }

    private fun parseNumericValue(raw: String): Double? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toDoubleOrNull()?.let { if (!it.isNaN() && !it.isInfinite()) return it }
        return null
    }

    private fun formatNumber(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        return if (abs(rounded - rounded.toLong().toDouble()) < 1e-9) {
            rounded.toLong().toString()
        } else {
            val s = rounded.toString()
            if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
        }
    }

    fun buildEventBaseFields(row: EventRow, validation: ValidatedEvent?): Map<String, String> = linkedMapOf(
        "cbNo" to row.cbNo.trim(),
        "se" to row.se.trim(),
        "flag" to row.flag.trim(),
        "tak" to row.tak.trim(),
        "type" to row.type.trim(),
        "side" to row.side.trim(),
        "reason" to row.reason.trim(),
        "jackBusCb" to row.jackBusCb.trim(),
        "checkMessage" to validation?.checkMessage.orEmpty(),
        "isValid" to if (validation?.isValid == true) "Y" else "N"
    )

    fun buildFeederBaseFields(feeder: FeederRow): Map<String, String> = linkedMapOf(
        "cbNo" to feeder.cbNo.trim(),
        "kv" to feeder.kv.trim(),
        "name" to feeder.name.trim(),
        "hideIn33kV" to feeder.hideIn33kV.trim(),
        "isJackBus" to feeder.isJackBus.trim()
    )

    fun buildReport33BaseFields(row: Report33Row): Map<String, String> = linkedMapOf(
        "cbNo" to row.cbNo.trim(),
        "substation" to row.substation.trim(),
        "feederDisplay" to row.feederDisplay.trim(),
        "scheduledSupply" to row.scheduledSupply.trim(),
        "actualSupply" to row.actualSupply.trim(),
        "compensated" to row.compensated.trim(),
        "reason" to row.reason.trim(),
        "remarks" to row.remarks.trim()
    )

    fun buildRegisterRowFields(
        block: com.example.core.model.RegisterBlock,
        row: com.example.core.model.RegisterRow
    ): Map<String, String> {
        val m = linkedMapOf(
            "cbNo" to block.cbNo.trim(),
            "feederName" to block.feederName.trim(),
            "heading" to block.heading.trim(),
            "note" to block.note.trim(),
            "tripSe" to row.trip?.se.orEmpty().trim(),
            "tripTak" to row.trip?.tak.orEmpty().trim(),
            "tripDur" to row.trip?.dur.orEmpty().trim(),
            "tripFlag" to row.trip?.flag.orEmpty().trim(),
            "bdSe" to row.bd?.se.orEmpty().trim(),
            "bdTak" to row.bd?.tak.orEmpty().trim(),
            "bdDur" to row.bd?.dur.orEmpty().trim(),
            "bdReason" to row.bd?.reason.orEmpty().trim(),
            "sdSe" to row.sd?.se.orEmpty().trim(),
            "sdTak" to row.sd?.tak.orEmpty().trim(),
            "sdDur" to row.sd?.dur.orEmpty().trim(),
            "sdReason" to row.sd?.reason.orEmpty().trim(),
            "roSe" to row.ro?.se.orEmpty().trim(),
            "roTak" to row.ro?.tak.orEmpty().trim(),
            "roDur" to row.ro?.dur.orEmpty().trim(),
            "roType" to row.ro?.type.orEmpty().trim(),
            "roReason" to row.ro?.reason.orEmpty().trim(),
            "totalWithRo" to row.totalWithRo.trim(),
            "totalWithoutRo" to row.totalWithoutRo.trim(),
            "usefulSupply" to row.usefulSupply.trim()
        )
        for ((k, v) in row.customValues) {
            m[k] = v
            m["custom:$k"] = v
        }
        return m
    }

    fun evaluateHighlightRules(
        rules: List<HighlightRuleConfig>,
        fields: Map<String, String>,
        allowCountAsError: Boolean = false
    ): HighlightResult? {
        if (rules.isEmpty()) return null
        val matched = ArrayList<HighlightRuleConfig>()
        for (rule in rules) {
            if (!rule.enabled) continue
            val validConds = rule.conditions.filter { it.field.isNotBlank() }
            if (validConds.isEmpty()) continue
            val isMatch = when (rule.join) {
                HighlightJoin.AND -> validConds.all { evaluateCondition(it, fields) }
                HighlightJoin.OR -> validConds.any { evaluateCondition(it, fields) }
            }
            if (isMatch) matched.add(rule)
        }
        if (matched.isEmpty()) return null

        val hasError = allowCountAsError && matched.any { it.countAsError }
        val chosenColor = when {
            hasError -> matched.firstOrNull { it.countAsError }?.color ?: HighlightColor.RED
            else -> matched.first().color
        }
        val combinedMessage = matched
            .map { it.message.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" · ")

        return HighlightResult(
            color = chosenColor,
            message = combinedMessage,
            countAsError = hasError
        )
    }

    fun evaluateCondition(cond: HighlightCondition, fields: Map<String, String>): Boolean {
        val actualRaw = resolveFieldValue(fields, cond.field).trim()
        val expectedRaw = cond.value.trim()
        return when (cond.op) {
            HighlightOp.EMPTY -> actualRaw.isEmpty()
            HighlightOp.NOT_EMPTY -> actualRaw.isNotEmpty()
            HighlightOp.EQ -> actualRaw.equals(expectedRaw, ignoreCase = true)
            HighlightOp.NEQ -> !actualRaw.equals(expectedRaw, ignoreCase = true)
            HighlightOp.CONTAINS -> actualRaw.contains(expectedRaw, ignoreCase = true)
            HighlightOp.NOT_CONTAINS -> !actualRaw.contains(expectedRaw, ignoreCase = true)
            HighlightOp.STARTS_WITH -> actualRaw.startsWith(expectedRaw, ignoreCase = true)
            HighlightOp.ENDS_WITH -> actualRaw.endsWith(expectedRaw, ignoreCase = true)
            HighlightOp.REGEX_MATCH -> runCatching { Regex(expectedRaw).containsMatchIn(actualRaw) }.getOrDefault(false)
            HighlightOp.IN_LIST -> expectedRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.any { actualRaw.equals(it, ignoreCase = true) }
            HighlightOp.NOT_IN_LIST -> expectedRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.none { actualRaw.equals(it, ignoreCase = true) }
            HighlightOp.BETWEEN -> {
                val parts = expectedRaw.split(",", "..").map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size == 2) {
                    (compareForOrder(actualRaw, parts[0])?.let { it >= 0 } ?: false) &&
                        (compareForOrder(actualRaw, parts[1])?.let { it <= 0 } ?: false)
                } else false
            }
            HighlightOp.GT -> compareForOrder(actualRaw, expectedRaw)?.let { it > 0 } ?: false
            HighlightOp.GTE -> compareForOrder(actualRaw, expectedRaw)?.let { it >= 0 } ?: false
            HighlightOp.LT -> compareForOrder(actualRaw, expectedRaw)?.let { it < 0 } ?: false
            HighlightOp.LTE -> compareForOrder(actualRaw, expectedRaw)?.let { it <= 0 } ?: false
        }
    }

    private fun compareForOrder(actual: String, expected: String): Int? {
        if (actual.isEmpty() || expected.isEmpty()) return null
        val tA = parseTimeMinutes(actual)
        val tB = parseTimeMinutes(expected)
        if (tA != null && tB != null) return tA.compareTo(tB)
        if (DECIMAL_NUM.matches(actual) && DECIMAL_NUM.matches(expected)) {
            val nA = actual.toDoubleOrNull()
            val nB = expected.toDoubleOrNull()
            if (nA != null && nB != null) return nA.compareTo(nB)
        }
        return actual.compareTo(expected, ignoreCase = true)
    }

    /**
     * Returns a formatted extra cell value map for an event row (including calculated columns).
     */
    fun computeEventExtraValues(
        row: EventRow,
        validation: ValidatedEvent?,
        extraCols: List<ExtraColumnConfig>,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null
    ): Pair<Map<String, String>, Map<String, String>> {
        val base = buildEventBaseFields(row, validation)
        return evaluateExtraColumns(
            baseFields = base,
            extraCols = extraCols,
            rawCustomValues = row.customValues,
            customTokens = customTokens,
            tokenContext = tokenContext,
            rowFeederId = null,
            rowCbNo = row.cbNo.trim().takeIf { it.isNotEmpty() }
        )
    }

    fun computeFeederExtraValues(
        feeder: FeederRow,
        extraCols: List<ExtraColumnConfig>,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null
    ): Pair<Map<String, String>, Map<String, String>> {
        val base = buildFeederBaseFields(feeder)
        return evaluateExtraColumns(
            baseFields = base,
            extraCols = extraCols,
            rawCustomValues = feeder.customValues,
            customTokens = customTokens,
            tokenContext = tokenContext,
            rowFeederId = feeder.id,
            rowCbNo = feeder.cbNo.trim().takeIf { it.isNotEmpty() }
        )
    }

    fun computeReport33ExtraValues(
        row: Report33Row,
        rawCellsForCb: Map<String, String>,
        extraCols: List<ExtraColumnConfig>,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null,
        rowFeederId: String? = null
    ): Pair<Map<String, String>, Map<String, String>> {
        val base = buildReport33BaseFields(row)
        return evaluateExtraColumns(
            baseFields = base,
            extraCols = extraCols,
            rawCustomValues = rawCellsForCb,
            customTokens = customTokens,
            tokenContext = tokenContext,
            rowFeederId = rowFeederId,
            rowCbNo = row.cbNo.trim().takeIf { it.isNotEmpty() }
        )
    }

    /**
     * Collects error-only messages joined cleanly with `" · "`.
     */
    fun joinMessages(vararg parts: String): String =
        parts.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · ")
}
