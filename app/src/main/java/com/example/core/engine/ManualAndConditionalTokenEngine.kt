package com.example.core.engine

import com.example.core.model.ConditionalTokenSpec
import com.example.core.model.CustomTokenConfig
import com.example.core.model.HighlightJoin
import com.example.core.model.ManualInputType
import com.example.core.model.ManualTokenSpec
import com.example.core.model.TokenConditionClause
import com.example.core.model.TokenEvalResult
import com.example.core.model.TokenStatus
import java.util.Locale

data class ManualValidationResult(
    val isValid: Boolean,
    val error: String = "",
    val cause: String = "",
    val solution: String = ""
)

data class DefaultTokenInfo(
    val key: String,
    val token: String,
    val category: String,
    val label: String,
    val sourceDescription: String,
    val whereUsed: String,
    val liveSample: String = "",
    val returnType: String = "Text",
    val returnExample: String = ""
)

/**
 * Pure Kotlin validation engine for Manual-Entry Global Tokens.
 * Zero Android imports; safe on minSdk 24.
 */
object ManualTokenValidator {
    private val INT_REGEX = Regex("^-?\\d+$")
    private val DEC_REGEX = Regex("^-?\\d+(\\.\\d+)?$")
    private val LETTERS_REGEX = Regex("^[A-Za-z\\s\\u0900-\\u097F]+$")
    private val ALNUM_REGEX = Regex("^[A-Za-z0-9\\s\\-_/.]+$")
    private val HHMM_REGEX = Regex("^(\\d{2})(\\d{2})$")
    private val HHMM_COLON_REGEX = Regex("^(\\d{1,2}):(\\d{2})$")
    private val DATE_DMY_REGEX = Regex("^(\\d{2})/(\\d{2})/(\\d{4})$")
    private val DATE_MDY_REGEX = Regex("^(\\d{2})/(\\d{2})/(\\d{4})$")
    private val PHONE_REGEX = Regex("^\\+?[0-9\\s\\-]{6,18}$")
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun typeHint(spec: ManualTokenSpec): String {
        val base = spec.helperHint.ifBlank { spec.inputType.hint }
        val extras = ArrayList<String>()
        if (spec.required) extras.add("Required")
        if (spec.minLength > 0) extras.add("Min ${spec.minLength} char")
        if (spec.maxLength > 0) extras.add("Max ${spec.maxLength} char")
        if (spec.minNumber.isNotBlank()) extras.add("≥ ${spec.minNumber}")
        if (spec.maxNumber.isNotBlank()) extras.add("≤ ${spec.maxNumber}")
        if (spec.unit.isNotBlank()) extras.add("Unit: ${spec.unit}")
        return if (extras.isEmpty()) base else "$base · ${extras.joinToString(", ")}"
    }

    fun validate(rawValue: String, spec: ManualTokenSpec): ManualValidationResult {
        val value = rawValue.trim()

        // Always validate custom regex syntax first if configured
        if (spec.inputType == ManualInputType.CUSTOM_REGEX && spec.customRegex.isNotBlank()) {
            try {
                Regex(spec.customRegex)
            } catch (e: Exception) {
                return ManualValidationResult(
                    isValid = false,
                    error = "Invalid custom regex pattern",
                    cause = "Regex syntax galat hai: ${e.message?.lineSequence()?.firstOrNull().orEmpty()}",
                    solution = "Customize > Tokens me is manual token ka regex pattern sudharein."
                )
            }
        }

        if (value.isEmpty()) {
            return if (spec.required && spec.defaultValue.isBlank()) {
                ManualValidationResult(
                    isValid = false,
                    error = spec.customErrorMsg.ifBlank { "Value zaroori hai (khali nahi rakh sakte)." },
                    cause = "Is manual global token ko Required mark kiya gaya hai aur abhi koi value (ya default) bhara nahi gaya.",
                    solution = "Bottom bar ke Inputs tab me jaakar is token ki value bharein, ya Customize > Tokens me default value set karein."
                )
            } else {
                ManualValidationResult(isValid = true)
            }
        }

        // Length checks (skip for YES_NO/DROPDOWN)
        if (spec.inputType != ManualInputType.YES_NO && spec.inputType != ManualInputType.DROPDOWN) {
            if (spec.minLength > 0 && value.length < spec.minLength) {
                return fail(
                    spec,
                    "Kam se kam ${spec.minLength} akshar/digit chahiye (abhi ${value.length}).",
                    "Likhi gayi value min length rule (${spec.minLength}) se chhoti hai.",
                    "Inputs tab me lambi sahi value dalein ya Tokens settings me Min Length kam karein."
                )
            }
            if (spec.maxLength > 0 && value.length > spec.maxLength) {
                return fail(
                    spec,
                    "Zyada se zyada ${spec.maxLength} akshar/digit hi allowed hain (abhi ${value.length}).",
                    "Likhi gayi value max length rule (${spec.maxLength}) se badi hai.",
                    "Value chhoti karein ya Tokens settings me Max Length badhayein."
                )
            }
        }

        // Type-specific checks
        when (spec.inputType) {
            ManualInputType.ANY_TEXT, ManualInputType.MULTILINE_TEXT -> {}
            ManualInputType.INTEGER -> {
                if (!INT_REGEX.matches(value)) {
                    return fail(
                        spec,
                        "Sirf poornank numbers (e.g. 12, 0, -5) allowed hain.",
                        "\"$value\" me non-numeric character ya decimal mila.",
                        "Inputs tab me sirf digits (0-9) likhein."
                    )
                }
                checkNumberBounds(value.toDoubleOrNull(), spec)?.let { return it }
            }
            ManualInputType.DECIMAL -> {
                if (!DEC_REGEX.matches(value)) {
                    return fail(
                        spec,
                        "Sirf number ya decimal (e.g. 33.5) allowed hai.",
                        "\"$value\" valid decimal number nahi hai.",
                        "Inputs tab me sirf digits aur optional dot (.) dalein."
                    )
                }
                checkNumberBounds(value.toDoubleOrNull(), spec)?.let { return it }
            }
            ManualInputType.PERCENTAGE -> {
                if (!DEC_REGEX.matches(value)) {
                    return fail(
                        spec,
                        "Percentage ke liye 0–100 ke beech number dalein.",
                        "\"$value\" numeric percentage nahi hai.",
                        "Sirf number dalein (e.g. 85 ya 92.5), % sign optional rakhein."
                    )
                }
                val num = value.toDoubleOrNull()
                if (num == null || num < 0.0 || num > 100.0) {
                    return fail(
                        spec,
                        "Percentage 0 se 100 ke beech honi chahiye.",
                        "\"$value\" allowed 0–100 range ke bahar hai.",
                        "0 se 100 ke beech ki value bharein."
                    )
                }
                checkNumberBounds(num, spec)?.let { return it }
            }
            ManualInputType.LETTERS_ONLY -> {
                if (!LETTERS_REGEX.matches(value)) {
                    return fail(
                        spec,
                        "Sirf akshar (A–Z / Hindi) allowed hain.",
                        "\"$value\" me digits ya special symbols mile.",
                        "Digits/symbols hatakar sirf letters likhein."
                    )
                }
            }
            ManualInputType.ALPHANUMERIC -> {
                if (!ALNUM_REGEX.matches(value)) {
                    return fail(
                        spec,
                        "Sirf A–Z, 0–9 aur - _ / . allowed hain.",
                        "\"$value\" me unsupported special symbol mila.",
                        "Special symbols hatakar sirf letters aur numbers dalein."
                    )
                }
            }
            ManualInputType.TIME_HHMM, ManualInputType.DURATION_HHMM -> {
                val m = HHMM_REGEX.matchEntire(value)
                if (m == null) {
                    return fail(
                        spec,
                        "4 digit time/duration HHMM format me likhein (e.g. 0830).",
                        "\"$value\" 4-digit HHMM format me nahi hai.",
                        "24-hour format me 4 digits dalein, jaise 0630 ya 2400."
                    )
                }
                val hh = m.groupValues[1].toIntOrNull() ?: 99
                val mm = m.groupValues[2].toIntOrNull() ?: 99
                val maxHh = if (spec.inputType == ManualInputType.TIME_HHMM) 24 else 99
                if (mm > 59 || hh > maxHh || (spec.inputType == ManualInputType.TIME_HHMM && hh == 24 && mm > 0)) {
                    return fail(
                        spec,
                        "Invalid time/duration: \"$value\".",
                        "Minutes 00–59 (ya time 0000–2400) ke bahar hain.",
                        "Sahi HHMM value dalein (e.g. 1430)."
                    )
                }
            }
            ManualInputType.TIME_COLON -> {
                val m = HHMM_COLON_REGEX.matchEntire(value)
                val hh = m?.groupValues?.get(1)?.toIntOrNull()
                val mm = m?.groupValues?.get(2)?.toIntOrNull()
                if (m == null || hh == null || mm == null || hh > 23 || mm > 59) {
                    return fail(
                        spec,
                        "Time HH:MM format me likhein (e.g. 14:30).",
                        "\"$value\" valid 24-hour HH:MM time nahi hai.",
                        "00:00 se 23:59 ke beech value dalein."
                    )
                }
            }
            ManualInputType.DATE_DDMMYYYY -> {
                val m = DATE_DMY_REGEX.matchEntire(value)
                val dd = m?.groupValues?.get(1)?.toIntOrNull()
                val mm = m?.groupValues?.get(2)?.toIntOrNull()
                if (m == null || dd == null || mm == null || mm !in 1..12 || dd !in 1..31) {
                    return fail(
                        spec,
                        "Date DD/MM/YYYY format me likhein (e.g. 22/12/2026).",
                        "\"$value\" sahi DD/MM/YYYY date nahi hai.",
                        "Din/Mahina/Saal format me date dalein."
                    )
                }
            }
            ManualInputType.DATE_MMDDYYYY -> {
                val m = DATE_MDY_REGEX.matchEntire(value)
                val mm = m?.groupValues?.get(1)?.toIntOrNull()
                val dd = m?.groupValues?.get(2)?.toIntOrNull()
                if (m == null || mm == null || dd == null || mm !in 1..12 || dd !in 1..31) {
                    return fail(
                        spec,
                        "Date MM/DD/YYYY format me likhein (e.g. 12/22/2026).",
                        "\"$value\" sahi MM/DD/YYYY date nahi hai.",
                        "Mahina/Din/Saal format me date dalein."
                    )
                }
            }
            ManualInputType.YES_NO -> {
                val ok = value.lowercase(Locale.ROOT) in setOf("yes", "no", "y", "n", "haan", "nahi", "true", "false")
                if (!ok) {
                    return fail(
                        spec,
                        "Sirf Yes ya No chunein.",
                        "\"$value\" Yes/No option me nahi hai.",
                        "Inputs tab me switch/chip se Yes ya No chunein."
                    )
                }
            }
            ManualInputType.DROPDOWN -> {
                if (spec.options.isNotEmpty() && spec.options.none { it.equals(value, ignoreCase = true) }) {
                    return fail(
                        spec,
                        "\"$value\" dropdown options me nahi hai.",
                        "Allowed options: ${spec.options.joinToString(", ")}.",
                        "Inputs tab se listed option chunein ya Tokens settings me naya option jodein."
                    )
                }
            }
            ManualInputType.PHONE -> {
                if (!PHONE_REGEX.matches(value)) {
                    return fail(
                        spec,
                        "Valid phone number dalein (6–18 digits, optional +).",
                        "\"$value\" me galat characters ya chhoti/badi length hai.",
                        "Sirf numbers aur optional + country code likhein."
                    )
                }
            }
            ManualInputType.EMAIL -> {
                if (!EMAIL_REGEX.matches(value)) {
                    return fail(
                        spec,
                        "Valid email address dalein (e.g. user@domain.com).",
                        "\"$value\" email format me nahi hai.",
                        "Sahi email likhein jisme @ aur domain ho."
                    )
                }
            }
            ManualInputType.CUSTOM_REGEX -> {
                if (spec.customRegex.isNotBlank()) {
                    val ok = Regex(spec.customRegex).matches(value)
                    if (!ok) {
                        return fail(
                            spec,
                            "Pattern match nahi hua (${spec.customRegex}).",
                            "\"$value\" custom regex rule se match nahi karta.",
                            "Pattern ke hisab se sahi value dalein ya Tokens settings me regex badlein."
                        )
                    }
                }
            }
        }
        return ManualValidationResult(isValid = true)
    }

    private fun checkNumberBounds(num: Double?, spec: ManualTokenSpec): ManualValidationResult? {
        if (num == null) return null
        val minN = spec.minNumber.trim().toDoubleOrNull()
        val maxN = spec.maxNumber.trim().toDoubleOrNull()
        if (minN != null && maxN != null && minN > maxN) {
            return ManualValidationResult(
                isValid = false,
                error = "Min limit (${spec.minNumber}) Max limit (${spec.maxNumber}) se badi hai.",
                cause = "Token rule me galat numeric range set hui hai.",
                solution = "Customize > Tokens me Min number ≤ Max number karein."
            )
        }
        if (minN != null && num < minN) {
            return fail(
                spec,
                "Value kam se kam ${spec.minNumber} honi chahiye.",
                "Di gayi sankhya ($num) minimum limit (${spec.minNumber}) se kam hai.",
                "${spec.minNumber} ya usse badi value dalein."
            )
        }
        if (maxN != null && num > maxN) {
            return fail(
                spec,
                "Value zyada se zyada ${spec.maxNumber} ho sakti hai.",
                "Di gayi sankhya ($num) maximum limit (${spec.maxNumber}) se zyada hai.",
                "${spec.maxNumber} ya usse chhoti value dalein."
            )
        }
        return null
    }

    private fun fail(spec: ManualTokenSpec, defaultMsg: String, cause: String, solution: String): ManualValidationResult =
        ManualValidationResult(
            isValid = false,
            error = spec.customErrorMsg.ifBlank { defaultMsg },
            cause = cause,
            solution = solution
        )
}

/**
 * Evaluates cross-tab / multi-source conditional tokens across Events, Register,
 * 33 kV Report, Feeders, Meta, Custom Tabs, and other Custom/Manual tokens.
 */
object ConditionalTokenEvaluator {

    val AVAILABLE_SOURCES: List<Pair<String, String>> = listOf(
        TokenSources.REPORT33 to "33 kV Report",
        TokenSources.REGISTER to "Register",
        TokenSources.EVENTS to "Events",
        TokenSources.FEEDERS to "Feeders",
        TokenSources.META to "Summary (Meta)",
        "TOKEN" to "Custom / Manual Token"
    )

    val AVAILABLE_OPS: List<Pair<String, String>> = listOf(
        // Existence & Cross-tab checks
        "not_empty" to "Data hai (not empty)",
        "empty" to "Data nahi hai (empty)",
        "exists_in_a_not_b" to "A me hai, B me NAHI",
        "exists_in_b_not_a" to "B me hai, A me NAHI",
        "exists_in_both" to "A aur B dono me hai",
        "neither_exists" to "A aur B dono khali",
        // Cross-tab value comparisons
        "matches_other" to "A = B (barabar)",
        "not_matches_other" to "A ≠ B (alag)",
        "a_gt_b" to "A > B",
        "a_gte_b" to "A ≥ B",
        "a_lt_b" to "A < B",
        "a_lte_b" to "A ≤ B",
        "a_contains_b" to "A me B hai",
        "b_contains_a" to "B me A hai",
        // Fixed value / text checks
        "eq" to "= value",
        "neq" to "≠ value",
        "contains" to "contains text",
        "not_contains" to "does not contain",
        "starts_with" to "starts with",
        "ends_with" to "ends with",
        "regex_match" to "regex match",
        "in_list" to "in list (a,b,c)",
        "not_in_list" to "not in list",
        // Number / duration / range checks
        "gt" to "> greater than",
        "gte" to "≥ greater/equal",
        "lt" to "< less than",
        "lte" to "≤ less/equal",
        "between" to "between (min,max)",
        // Count checks
        "count_gt" to "Count > N",
        "count_eq" to "Count = N",
        "count_lt" to "Count < N"
    )

    fun opNeedsCompareValue(op: String): Boolean = op in setOf(
        "eq", "neq", "contains", "not_contains", "starts_with", "ends_with",
        "regex_match", "in_list", "not_in_list", "between",
        "gt", "gte", "lt", "lte", "count_gt", "count_eq", "count_lt"
    )

    fun opNeedsSourceB(op: String): Boolean = op in setOf(
        "exists_in_a_not_b", "exists_in_b_not_a", "exists_in_both", "neither_exists",
        "matches_other", "not_matches_other",
        "a_gt_b", "a_gte_b", "a_lt_b", "a_lte_b",
        "a_contains_b", "b_contains_a"
    )

    fun opCompareHint(op: String): String = when (op.lowercase(Locale.ROOT)) {
        "in_list", "not_in_list" -> "Comma separated e.g. TR, BD, SD"
        "between" -> "Min,Max e.g. 10,50 ya 0800,1800"
        "regex_match" -> "Regex e.g. ^CB-\\d+$"
        "count_gt", "count_eq", "count_lt" -> "Number e.g. 0, 1, 5"
        else -> "Value (text ya number)"
    }

    fun suggestedColumnsForSource(
        source: String,
        tokenKeys: List<String> = emptyList(),
        customTabs: List<com.example.core.model.CustomTabConfig> = emptyList()
    ): List<String> {
        val srcUp = source.trim().uppercase(Locale.ROOT)
        if (srcUp.startsWith(CustomTabEngine.SOURCE_PREFIX.uppercase(Locale.ROOT)) || srcUp.startsWith("CTAB:")) {
            val trimmed = source.trim()
            val tabId = if (srcUp.startsWith(CustomTabEngine.SOURCE_PREFIX.uppercase(Locale.ROOT))) {
                trimmed.substring(CustomTabEngine.SOURCE_PREFIX.length)
            } else {
                trimmed.substring(5)
            }
            val tab = customTabs.firstOrNull { it.id.equals(tabId, ignoreCase = true) }
            return listOf("count") + tab?.columns?.map { it.id }.orEmpty()
        }
        return when (srcUp) {
            TokenSources.REPORT33 -> listOf("substation", "feederDisplay", "scheduledSupply", "actualSupply", "compensated", "reason", "remarks", "count")
            TokenSources.REGISTER -> listOf("cb", "tripSe", "tripTak", "tripDur", "tripFlag", "bdSe", "bdTak", "bdDur", "bdReason", "sdSe", "sdTak", "sdDur", "sdReason", "roSe", "roTak", "roDur", "roType", "roReason", "totalWithRo", "totalWithoutRo", "usefulSupply", "count")
            TokenSources.EVENTS -> listOf("cbNo", "se", "flag", "tak", "type", "side", "reason", "jackBusCb", "duration", "evRemark", "count")
            TokenSources.FEEDERS -> listOf("cbNo", "kv", "name", "hideIn33kV", "isJackBus", "fdRemark", "count")
            TokenSources.META -> listOf("date", "mode", "validCount", "errorCount", "historyCount", "allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks")
            "TOKEN" -> tokenKeys
            else -> emptyList()
        }
    }

    fun evaluate(
        token: CustomTokenConfig,
        spec: ConditionalTokenSpec,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>,
        resolveNested: (String) -> String
    ): TokenEvalResult {
        val label = token.description.ifBlank { "Cross-tab Rule (${spec.branches.size} branch)" }
        if (spec.branches.isEmpty()) {
            val out = if (spec.elseSource.isNotBlank()) {
                readSourceValue(
                    source = spec.elseSource,
                    column = spec.elseColumn,
                    rowIdentity = spec.elseRowIdentity,
                    fallbackCb = spec.elseFallbackCb,
                    customTabId = spec.elseCustomTabId,
                    types = emptyList(),
                    context = context,
                    allTokensByKey = allTokensByKey,
                    rowFeederId = rowFeederId,
                    rowCbNo = rowCbNo,
                    visiting = visiting
                )
            } else {
                resolveNested(spec.elseValue)
            }
            return TokenEvalResult(
                token = token,
                status = TokenStatus.OK,
                displayValue = out.ifBlank { "-" },
                resolvedValue = out,
                sourceLabel = label
            )
        }

        for (branch in spec.branches) {
            val validClauses = branch.clauses.filter { it.source.isNotBlank() }
            if (validClauses.isEmpty()) continue
            val matched = when (branch.join) {
                HighlightJoin.AND -> validClauses.all { evalClause(it, context, allTokensByKey, rowFeederId, rowCbNo, visiting) }
                HighlightJoin.OR -> validClauses.any { evalClause(it, context, allTokensByKey, rowFeederId, rowCbNo, visiting) }
            }
            if (matched) {
                val out = if (branch.resultSource.isNotBlank()) {
                    readSourceValue(
                        source = branch.resultSource,
                        column = branch.resultColumn,
                        rowIdentity = branch.resultRowIdentity,
                        fallbackCb = branch.resultFallbackCb,
                        customTabId = branch.resultCustomTabId,
                        types = emptyList(),
                        context = context,
                        allTokensByKey = allTokensByKey,
                        rowFeederId = rowFeederId,
                        rowCbNo = rowCbNo,
                        visiting = visiting
                    )
                } else {
                    resolveNested(branch.resultValue)
                }
                val matchReason = branch.name.ifBlank { "Condition matched" }
                return TokenEvalResult(
                    token = token,
                    status = TokenStatus.OK,
                    displayValue = out.ifBlank { "-" },
                    resolvedValue = out,
                    reason = matchReason,
                    sourceLabel = label
                )
            }
        }

        val elseOut = if (spec.elseSource.isNotBlank()) {
            readSourceValue(
                source = spec.elseSource,
                column = spec.elseColumn,
                rowIdentity = spec.elseRowIdentity,
                fallbackCb = spec.elseFallbackCb,
                customTabId = spec.elseCustomTabId,
                types = emptyList(),
                context = context,
                allTokensByKey = allTokensByKey,
                rowFeederId = rowFeederId,
                rowCbNo = rowCbNo,
                visiting = visiting
            )
        } else {
            resolveNested(spec.elseValue)
        }
        return TokenEvalResult(
            token = token,
            status = TokenStatus.OK,
            displayValue = elseOut.ifBlank { "-" },
            resolvedValue = elseOut,
            reason = "Default (ELSE)",
            sourceLabel = label
        )
    }

    private fun evalClause(
        c: TokenConditionClause,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): Boolean {
        val valA = readSourceValue(
            source = c.source,
            column = c.column,
            rowIdentity = c.rowIdentity,
            fallbackCb = c.fallbackCb,
            customTabId = c.customTabId,
            types = c.types,
            context = context,
            allTokensByKey = allTokensByKey,
            rowFeederId = rowFeederId,
            rowCbNo = rowCbNo,
            visiting = visiting
        ).trim()

        val countA = countSourceMatches(
            source = c.source,
            column = c.column,
            rowIdentity = c.rowIdentity,
            fallbackCb = c.fallbackCb,
            customTabId = c.customTabId,
            types = c.types,
            context = context
        )

        val valB by lazy {
            readSourceValue(
                source = c.compareSource.ifBlank { c.source },
                column = c.compareColumn,
                rowIdentity = c.compareRowIdentity,
                fallbackCb = c.compareFallbackCb,
                customTabId = c.compareCustomTabId,
                types = emptyList(),
                context = context,
                allTokensByKey = allTokensByKey,
                rowFeederId = rowFeederId,
                rowCbNo = rowCbNo,
                visiting = visiting
            ).trim()
        }

        val target = c.compareValue.trim()
        val aHas = valA.isNotEmpty() && valA != "-"
        val bHas by lazy { valB.isNotEmpty() && valB != "-" }
        return when (c.op.lowercase(Locale.ROOT)) {
            "empty" -> !aHas
            "not_empty" -> aHas
            "exists_in_a_not_b" -> aHas && !bHas
            "exists_in_b_not_a" -> !aHas && bHas
            "exists_in_both" -> aHas && bHas
            "neither_exists" -> !aHas && !bHas
            "matches_other" -> valA.equals(valB, ignoreCase = true)
            "not_matches_other" -> !valA.equals(valB, ignoreCase = true)
            "a_gt_b" -> compareSmart(valA, valB)?.let { it > 0 } ?: false
            "a_gte_b" -> compareSmart(valA, valB)?.let { it >= 0 } ?: false
            "a_lt_b" -> compareSmart(valA, valB)?.let { it < 0 } ?: false
            "a_lte_b" -> compareSmart(valA, valB)?.let { it <= 0 } ?: false
            "a_contains_b" -> valB.isNotEmpty() && valA.contains(valB, ignoreCase = true)
            "b_contains_a" -> valA.isNotEmpty() && valB.contains(valA, ignoreCase = true)
            "eq" -> valA.equals(target, ignoreCase = true)
            "neq" -> !valA.equals(target, ignoreCase = true)
            "contains" -> valA.contains(target, ignoreCase = true)
            "not_contains" -> !valA.contains(target, ignoreCase = true)
            "starts_with" -> valA.startsWith(target, ignoreCase = true)
            "ends_with" -> valA.endsWith(target, ignoreCase = true)
            "regex_match" -> runCatching { Regex(target).containsMatchIn(valA) }.getOrDefault(false)
            "in_list" -> {
                val items = target.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                items.any { valA.equals(it, ignoreCase = true) }
            }
            "not_in_list" -> {
                val items = target.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                items.none { valA.equals(it, ignoreCase = true) }
            }
            "between" -> {
                val parts = target.split(",", "..").map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size == 2) {
                    val geMin = compareSmart(valA, parts[0])?.let { it >= 0 } ?: false
                    val leMax = compareSmart(valA, parts[1])?.let { it <= 0 } ?: false
                    geMin && leMax
                } else {
                    false
                }
            }
            "gt" -> compareSmart(valA, target)?.let { it > 0 } ?: false
            "gte" -> compareSmart(valA, target)?.let { it >= 0 } ?: false
            "lt" -> compareSmart(valA, target)?.let { it < 0 } ?: false
            "lte" -> compareSmart(valA, target)?.let { it <= 0 } ?: false
            "count_gt" -> target.toIntOrNull()?.let { countA > it } ?: false
            "count_eq" -> target.toIntOrNull()?.let { countA == it } ?: false
            "count_lt" -> target.toIntOrNull()?.let { countA < it } ?: false
            else -> aHas
        }
    }

    fun readSourceValue(
        source: String,
        column: String,
        rowIdentity: String,
        fallbackCb: String,
        customTabId: String,
        types: List<String>,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): String {
        val srcRaw = source.trim()
        if (srcRaw.isEmpty()) return ""
        val srcUp = srcRaw.uppercase(Locale.ROOT)
        val colLow = column.trim().lowercase(Locale.ROOT)

        // TOKEN reference
        if (srcUp == "TOKEN") {
            val kLow = column.trim().removePrefix("{").removeSuffix("}").lowercase(Locale.ROOT)
            val tok = allTokensByKey[kLow] ?: return ""
            if (kLow in visiting) return ""
            return TokenEngine.evaluateToken(
                token = tok,
                context = context,
                allTokensByKey = allTokensByKey,
                rowFeederId = rowFeederId,
                rowCbNo = rowCbNo,
                visiting = visiting
            ).resolvedValue
        }

        // Custom tab source
        val isCtab = srcRaw.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true) ||
            srcRaw.startsWith("CTAB:", ignoreCase = true)
        if (isCtab || customTabId.isNotBlank()) {
            val tabId = when {
                customTabId.isNotBlank() -> customTabId
                srcRaw.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true) -> srcRaw.substring(CustomTabEngine.SOURCE_PREFIX.length)
                else -> srcRaw.substring(5)
            }
            val tab = context.customTabs.firstOrNull { it.id.equals(tabId, ignoreCase = true) } ?: return ""
            val rows = context.customTabData[tab.id].orEmpty().filter { !it.isBlank() }
            if (rows.isEmpty()) return ""
            if (colLow == "count") return rows.size.toString()
            val matchedRow = if (rowIdentity.isNotBlank()) {
                rows.firstOrNull { it.id.equals(rowIdentity, ignoreCase = true) }
            } else rows.firstOrNull()
            return matchedRow?.cells?.entries?.firstOrNull { it.key.equals(column, ignoreCase = true) }?.value.orEmpty()
        }

        val targetFeeder = when {
            rowIdentity.isNotBlank() -> context.feeders.firstOrNull { it.id == rowIdentity }
                ?: fallbackCb.takeIf { it.isNotBlank() }?.let { cb -> context.feeders.firstOrNull { it.cbNo.trim().equals(cb.trim(), true) } }
            fallbackCb.isNotBlank() -> context.feeders.firstOrNull { it.cbNo.trim().equals(fallbackCb.trim(), true) }
            rowFeederId != null -> context.feeders.firstOrNull { it.id == rowFeederId }
            rowCbNo != null -> context.feeders.firstOrNull { it.cbNo.trim().equals(rowCbNo.trim(), true) }
            else -> null
        }
        val cbKey = targetFeeder?.cbNo?.trim().orEmpty().ifBlank { fallbackCb.trim() }

        return when (srcUp) {
            TokenSources.META -> when (colLow) {
                "date" -> context.date
                "mode" -> context.mode
                "validcount" -> context.validCount.toString()
                "errorcount" -> context.errorCount.toString()
                "historycount" -> context.historyCount.toString()
                "allremarks" -> context.universalSummaryTokens["allRemarks"].orEmpty()
                "kv132remarks" -> context.universalSummaryTokens["kv132Remarks"].orEmpty()
                "kv33remarks" -> context.universalSummaryTokens["kv33Remarks"].orEmpty()
                "otherkvremarks" -> context.universalSummaryTokens["otherKvRemarks"].orEmpty()
                else -> ""
            }
            TokenSources.FEEDERS -> {
                val f = targetFeeder ?: context.feeders.firstOrNull() ?: return ""
                when (colLow) {
                    "count" -> context.feeders.size.toString()
                    "cbno" -> f.cbNo
                    "kv" -> f.kv
                    "name" -> f.name
                    "hidein33kv" -> f.hideIn33kV
                    "isjackbus" -> f.isJackBus
                    "fdremark" -> context.remarkForCb(f.cbNo)
                    else -> {
                        val cid = column.substringAfter(":", column)
                        f.customValues.entries.firstOrNull { it.key.equals(cid, true) || it.key.equals(column, true) }?.value.orEmpty()
                    }
                }
            }
            TokenSources.EVENTS -> {
                val evs = context.parsedValidEvents.filter { ev ->
                    val cbOk = cbKey.isEmpty() || ev.cbNo.trim().equals(cbKey, ignoreCase = true)
                    val typeOk = types.isEmpty() || types.any { it.equals("ALL", true) || it.equals(ev.normalizedType.name, true) || it.equals(ev.customTypeCode, true) }
                    cbOk && typeOk
                }
                if (colLow == "count") return evs.size.toString()
                if (colLow == "duration" || colLow == "dur") return minutesToHHMM(evs.sumOf { (it.takMin - it.seMin).coerceAtLeast(0) })
                val first = evs.firstOrNull() ?: return ""
                when (colLow) {
                    "cbno" -> first.cbNo
                    "se" -> first.seHHMM
                    "tak" -> first.takHHMM
                    "flag" -> first.flag
                    "type" -> first.customTypeCode ?: first.normalizedType.name
                    "side" -> first.rawSide.ifBlank { first.side.code }
                    "reason", "evreason" -> first.reason
                    "jackbuscb" -> first.resolvedJbCb.orEmpty()
                    "evremark" -> context.remarkForEvent(first)
                    else -> ""
                }
            }
            TokenSources.REPORT33 -> {
                val rows = context.report33Rows.filter { cbKey.isEmpty() || it.cbNo.trim().equals(cbKey, true) }
                if (colLow == "count") return rows.size.toString()
                val r = rows.firstOrNull() ?: return ""
                when (colLow) {
                    "cbno" -> r.cbNo
                    "substation" -> r.substation
                    "feederdisplay" -> r.feederDisplay
                    "scheduledsupply" -> r.scheduledSupply
                    "actualsupply" -> r.actualSupply
                    "compensated" -> r.compensated
                    "reason" -> r.reason
                    "remarks" -> r.remarks
                    else -> {
                        val cid = column.substringAfter(":", column)
                        r.customValues.entries.firstOrNull { it.key.equals(cid, true) || it.key.equals(column, true) }?.value.orEmpty()
                    }
                }
            }
            TokenSources.REGISTER -> {
                val blocks = context.registerBlocks.filter { cbKey.isEmpty() || it.cbNo.trim().equals(cbKey, true) }
                if (colLow == "count") return blocks.sumOf { it.rows.size }.toString()
                val b = blocks.firstOrNull() ?: return ""
                when (colLow) {
                    "cb", "cbno", "regcbno" -> b.cbNo
                    "feedername" -> b.feederName
                    "heading" -> b.heading
                    "note" -> b.note
                    "totalwithro" -> b.rows.lastOrNull { it.totalWithRo.isNotBlank() }?.totalWithRo.orEmpty()
                    "totalwithoutro" -> b.rows.lastOrNull { it.totalWithoutRo.isNotBlank() }?.totalWithoutRo.orEmpty()
                    "usefulsupply", "upyogi" -> b.rows.lastOrNull { it.usefulSupply.isNotBlank() }?.usefulSupply.orEmpty()
                    "tripse" -> b.rows.firstNotNullOfOrNull { it.trip?.se }.orEmpty()
                    "triptak" -> b.rows.firstNotNullOfOrNull { it.trip?.tak }.orEmpty()
                    "tripdur" -> b.rows.firstNotNullOfOrNull { it.trip?.dur }.orEmpty()
                    "tripflag" -> b.rows.firstNotNullOfOrNull { it.trip?.flag }.orEmpty()
                    "bdse" -> b.rows.firstNotNullOfOrNull { it.bd?.se }.orEmpty()
                    "bdtak" -> b.rows.firstNotNullOfOrNull { it.bd?.tak }.orEmpty()
                    "bddur" -> b.rows.firstNotNullOfOrNull { it.bd?.dur }.orEmpty()
                    "bdreason" -> b.rows.firstNotNullOfOrNull { it.bd?.reason }.orEmpty()
                    "sdse" -> b.rows.firstNotNullOfOrNull { it.sd?.se }.orEmpty()
                    "sdtak" -> b.rows.firstNotNullOfOrNull { it.sd?.tak }.orEmpty()
                    "sddur" -> b.rows.firstNotNullOfOrNull { it.sd?.dur }.orEmpty()
                    "sdreason" -> b.rows.firstNotNullOfOrNull { it.sd?.reason }.orEmpty()
                    "rose" -> b.rows.firstNotNullOfOrNull { it.ro?.se }.orEmpty()
                    "rotak" -> b.rows.firstNotNullOfOrNull { it.ro?.tak }.orEmpty()
                    "rodur" -> b.rows.firstNotNullOfOrNull { it.ro?.dur }.orEmpty()
                    "rotype" -> b.rows.firstNotNullOfOrNull { it.ro?.type }.orEmpty()
                    "roreason" -> b.rows.firstNotNullOfOrNull { it.ro?.reason }.orEmpty()
                    else -> {
                        val cid = column.substringAfter(":", column)
                        b.rows.firstNotNullOfOrNull { row ->
                            row.customValues.entries.firstOrNull {
                                it.key.equals(cid, true) || it.key.equals(column, true)
                            }?.value?.takeIf { v -> v.isNotBlank() }
                        }.orEmpty()
                    }
                }
            }
            else -> ""
        }
    }

    private fun countSourceMatches(
        source: String,
        column: String,
        rowIdentity: String,
        fallbackCb: String,
        customTabId: String,
        types: List<String>,
        context: TokenEvalContext
    ): Int {
        val srcRaw = source.trim()
        val srcUp = srcRaw.uppercase(Locale.ROOT)
        if (srcRaw.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true) || customTabId.isNotBlank()) {
            val tabId = if (customTabId.isNotBlank()) customTabId else srcRaw.substringAfter(CustomTabEngine.SOURCE_PREFIX)
            return context.customTabData[tabId].orEmpty().count { row ->
                !row.isBlank() && (column.isBlank() || row.cells[column]?.isNotBlank() == true)
            }
        }
        val targetFeeder = when {
            rowIdentity.isNotBlank() -> context.feeders.firstOrNull { it.id == rowIdentity }
            fallbackCb.isNotBlank() -> context.feeders.firstOrNull { it.cbNo.trim().equals(fallbackCb.trim(), true) }
            else -> null
        }
        val cbKey = targetFeeder?.cbNo?.trim().orEmpty().ifBlank { fallbackCb.trim() }
        return when (srcUp) {
            TokenSources.EVENTS -> context.parsedValidEvents.count { ev ->
                (cbKey.isEmpty() || ev.cbNo.trim().equals(cbKey, true)) &&
                    (types.isEmpty() || types.any { it.equals("ALL", true) || it.equals(ev.normalizedType.name, true) })
            }
            TokenSources.REPORT33 -> context.report33Rows.count { cbKey.isEmpty() || it.cbNo.trim().equals(cbKey, true) }
            TokenSources.REGISTER -> context.registerBlocks.filter { cbKey.isEmpty() || it.cbNo.trim().equals(cbKey, true) }.sumOf { it.rows.size }
            TokenSources.FEEDERS -> context.feeders.count { it.cbNo.isNotBlank() }
            TokenSources.META -> context.validCount
            else -> 0
        }
    }

    private fun compareSmart(a: String, b: String): Int? {
        if (a.isEmpty() || b.isEmpty()) return null
        val tA = parseMinutes(a)
        val tB = parseMinutes(b)
        if (tA != null && tB != null) return tA.compareTo(tB)
        val nA = a.replace(",", "").toDoubleOrNull()
        val nB = b.replace(",", "").toDoubleOrNull()
        if (nA != null && nB != null) return nA.compareTo(nB)
        return a.compareTo(b, ignoreCase = true)
    }

    private fun parseMinutes(s: String): Int? {
        val c = s.trim().replace(":", "")
        if (c.length != 4 || !c.all { it.isDigit() }) return null
        val hh = c.substring(0, 2).toIntOrNull() ?: return null
        val mm = c.substring(2, 4).toIntOrNull() ?: return null
        return if (mm < 60 && hh <= 24) hh * 60 + mm else null
    }
}

/**
 * Complete directory of built-in/default tokens across the entire app,
 * including where each value comes from and where it is used/placed.
 */
object DefaultTokensCatalog {
    fun buildCatalog(context: TokenEvalContext): List<DefaultTokenInfo> {
        val r33 = context.report33Rows.firstOrNull()
        val reg = context.registerBlocks.firstOrNull()
        val regRow = reg?.rows?.firstOrNull()
        val ev = context.parsedValidEvents.firstOrNull()
        val fd = context.feeders.firstOrNull()

        return listOf(
            // Global / Header & Footer
            DefaultTokenInfo("date", "{date}", "Global / Report Header", "Report Date", "Top bar ke Date picker se (MM/dd/yyyy)", "Text Report header/footer, PDF header, Excel export", context.date, "Date (Text)", "23/12/2026"),
            DefaultTokenInfo("totalRows", "{totalRows}", "Global / Report Header", "Total Rows", "Selected primary source ki kul rows gin kar", "Text Report header/footer", context.report33Rows.size.toString(), "Integer (Count)", "12"),
            DefaultTokenInfo("rowIndex", "{rowIndex}", "Global / Loop", "Row Serial Number", "Item line loop ka automatic 1, 2, 3... kram", "Text Report item line template", "1", "Integer (Serial)", "1, 2, 3"),
            DefaultTokenInfo("mode", "{mode}", "Summary (Meta)", "Active Mode", "App toolbar ke E (Entry) / R (Report) toggle se", "Meta tokens, Text Report & conditional rules", context.mode, "Code (1 Letter)", "R ya E"),
            DefaultTokenInfo("validCount", "{validCount}", "Summary (Meta)", "Valid Events Count", "Events Validation Engine ke sahi entries ki ginti", "Meta tokens, Text Report & Health summary", context.validCount.toString(), "Integer (Count)", "8"),
            DefaultTokenInfo("errorCount", "{errorCount}", "Summary (Meta)", "Error Events Count", "Events Validation Engine ki galat entries ki ginti", "Meta tokens, Text Report & Health summary", context.errorCount.toString(), "Integer (Count)", "0"),
            DefaultTokenInfo("historyCount", "{historyCount}", "Summary (Meta)", "Saved History Days", "History & Backup store me saved dino ki sankhya", "Meta tokens, Text Report & conditional rules", context.historyCount.toString(), "Integer (Count)", "15"),

            // 33 kV Report built-in tokens
            DefaultTokenInfo("cbNo", "{cbNo}", "33 kV Report", "CB Number", "33 kV Report row ka CB number", "33 kV Text Report item line, Extra Cols, Highlights", r33?.cbNo.orEmpty(), "Text / Code", "1"),
            DefaultTokenInfo("substation", "{substation}", "33 kV Report", "Substation Name", "Report33 engine (132/33kV station config / header)", "33 kV Text Report item line, 33 kV Table, PDF", r33?.substation.orEmpty(), "Text", "132kV GSS"),
            DefaultTokenInfo("feederDisplay", "{feederDisplay}", "33 kV Report", "Feeder Display Name", "Feeders sheet ke Name + CB merge karke (Report33 engine)", "Default Text Report item template, 33 kV Table, PDF", r33?.feederDisplay.orEmpty(), "Text", "City (CB-1)"),
            DefaultTokenInfo("scheduledSupply", "{scheduledSupply}", "33 kV Report", "Scheduled Supply", "Report33 engine (24:00 − RO duration ya scheduled base)", "33 kV Text Report, 33 kV Table, PDF", r33?.scheduledSupply.orEmpty(), "Time / Duration (HH:MM)", "24:00"),
            DefaultTokenInfo("actualSupply", "{actualSupply}", "33 kV Report", "Actual Supply", "Report33 engine (24:00 − TR/BD/SD/RO net interruption)", "Default Text Report item template, 33 kV Table, PDF", r33?.actualSupply.orEmpty(), "Time / Duration (HH:MM / Dot)", "22:30 ya 22.30"),
            DefaultTokenInfo("compensated", "{compensated}", "33 kV Report", "Compensated Time", "Report33 engine (compensated / JB supply calc)", "33 kV Text Report, 33 kV Table, PDF", r33?.compensated.orEmpty(), "Duration (HH:MM)", "00:30"),
            DefaultTokenInfo("reason", "{reason}", "33 kV Report", "Reason / Fault", "Events ke Flag / Side / Type se auto-generated (Report33 engine)", "33 kV Text Report, 33 kV Table, PDF", r33?.reason.orEmpty(), "Text", "OC / EF"),
            DefaultTokenInfo("remarks", "{remarks}", "33 kV Report", "Formatted Remarks", "Remarks Templates rules + Events se merge karke", "Default Text Report item template ({=REPLACE(remarks...)}), 33 kV Table, PDF", r33?.remarks.orEmpty(), "Text (Multi-event)", "05:00 to 05:30 TR"),

            // Register built-in tokens
            DefaultTokenInfo("regCbNo", "{regCbNo}", "Register", "Register CB Number", "Register block ka CB number", "Register table & Text Report (multi-source / register)", reg?.cbNo.orEmpty(), "Text / Code", "1"),
            DefaultTokenInfo("feederName", "{feederName}", "Register", "Feeder Name", "Feeders master sheet ke Name column se", "Register block heading & Text Report (register source)", reg?.feederName.orEmpty(), "Text", "City"),
            DefaultTokenInfo("heading", "{heading}", "Register", "Block Heading", "Register engine (CB no + Feeder Name)", "Register block title & Text Report (register source)", reg?.heading.orEmpty(), "Text", "CB-1 City"),
            DefaultTokenInfo("note", "{note}", "Register", "Block Note", "Register engine (Jack Bus / special supply notes)", "Register block footer & Text Report (register source)", reg?.note.orEmpty(), "Text", "Supply via JB"),
            DefaultTokenInfo("tripSe", "{tripSe}", "Register", "Trip Se (Start)", "Events sheet ke TR rows (Register engine)", "Register table & Text Report (register source)", regRow?.trip?.se.orEmpty(), "Time (HHMM)", "0500"),
            DefaultTokenInfo("tripTak", "{tripTak}", "Register", "Trip Tak (End)", "Events sheet ke TR rows (Register engine)", "Register table & Text Report (register source)", regRow?.trip?.tak.orEmpty(), "Time (HHMM)", "0530"),
            DefaultTokenInfo("tripDur", "{tripDur}", "Register", "Trip Duration", "TR (Tak − Se) interval calculation", "Register table & Text Report (register source)", regRow?.trip?.dur.orEmpty(), "Duration (HHMM)", "0030"),
            DefaultTokenInfo("tripFlag", "{tripFlag}", "Register", "Trip Flag", "Events sheet ke Flag column se (TR/TRBD rows)", "Register table & Text Report (register source)", regRow?.trip?.flag.orEmpty(), "Text / Code", "OC / EF"),
            DefaultTokenInfo("bdSe", "{bdSe}", "Register", "BD Se", "Events sheet ke BD/TRBD rows (Register engine)", "Register table & Text Report (register source)", regRow?.bd?.se.orEmpty(), "Time (HHMM)", "1015"),
            DefaultTokenInfo("bdTak", "{bdTak}", "Register", "BD Tak", "Events sheet ke BD/TRBD rows (Register engine)", "Register table & Text Report (register source)", regRow?.bd?.tak.orEmpty(), "Time (HHMM)", "1100"),
            DefaultTokenInfo("bdDur", "{bdDur}", "Register", "BD Duration", "BD (Tak − Se) interval calculation", "Register table & Text Report (register source)", regRow?.bd?.dur.orEmpty(), "Duration (HHMM)", "0045"),
            DefaultTokenInfo("bdReason", "{bdReason}", "Register", "BD कारण (Reason)", "Events sheet ke Col F 'कारण (Reason)' column se (+ optional Remark attach)", "Register table & Text Report (register source)", regRow?.bd?.reason.orEmpty(), "Text", "D / Insulator burst"),
            DefaultTokenInfo("sdSe", "{sdSe}", "Register", "SD Se", "Events sheet ke SD rows (Register engine)", "Register table & Text Report (register source)", regRow?.sd?.se.orEmpty(), "Time (HHMM)", "1400"),
            DefaultTokenInfo("sdTak", "{sdTak}", "Register", "SD Tak", "Events sheet ke SD rows (Register engine)", "Register table & Text Report (register source)", regRow?.sd?.tak.orEmpty(), "Time (HHMM)", "1530"),
            DefaultTokenInfo("sdDur", "{sdDur}", "Register", "SD Duration", "SD (Tak − Se) interval calculation", "Register table & Text Report (register source)", regRow?.sd?.dur.orEmpty(), "Duration (HHMM)", "0130"),
            DefaultTokenInfo("sdReason", "{sdReason}", "Register", "SD कारण (Reason)", "Events sheet ke Col F 'कारण (Reason)' column se (+ optional Remark attach)", "Register table & Text Report (register source)", regRow?.sd?.reason.orEmpty(), "Text", "D / Line maintenance"),
            DefaultTokenInfo("roSe", "{roSe}", "Register", "RO/OP/FR Se", "Events sheet ke RO/OP/FR rows", "Register table & Text Report (register source)", regRow?.ro?.se.orEmpty(), "Time (HHMM)", "0600"),
            DefaultTokenInfo("roTak", "{roTak}", "Register", "RO/OP/FR Tak", "Events sheet ke RO/OP/FR rows", "Register table & Text Report (register source)", regRow?.ro?.tak.orEmpty(), "Time (HHMM)", "0630"),
            DefaultTokenInfo("roDur", "{roDur}", "Register", "RO/OP/FR Duration", "RO/OP/FR (Tak − Se) calculation", "Register table & Text Report (register source)", regRow?.ro?.dur.orEmpty(), "Duration (HHMM)", "0030"),
            DefaultTokenInfo("roType", "{roType}", "Register", "RO/OP/FR Type", "Events sheet ke Type column se (RO/OP/FR)", "Register table & Text Report (register source)", regRow?.ro?.type.orEmpty(), "Code", "RO / OP / FR"),
            DefaultTokenInfo("roReason", "{roReason}", "Register", "RO/OP/FR कारण (Reason)", "Events sheet ke Col F 'कारण (Reason)' column se (+ optional Remark attach)", "Register table & Text Report (register source)", regRow?.ro?.reason.orEmpty(), "Text", "D / Grid roster"),
            DefaultTokenInfo("totalWithRo", "{totalWithRo}", "Register", "Total (RO Sahit)", "Register engine (TR+BD+SD+RO merged union)", "Register table, PDF & Text Report", reg?.rows?.lastOrNull()?.totalWithRo.orEmpty(), "Duration (HHMM)", "0230"),
            DefaultTokenInfo("totalWithoutRo", "{totalWithoutRo}", "Register", "Total (RO Chhodkar)", "Register engine (TR+BD+SD merged union)", "Register table, PDF & Text Report", reg?.rows?.lastOrNull()?.totalWithoutRo.orEmpty(), "Duration (HHMM)", "0200"),
            DefaultTokenInfo("usefulSupply", "{usefulSupply}", "Register", "Upyogi Supply", "Register engine (24:00 − Total without RO)", "Register table, PDF & Text Report", reg?.rows?.lastOrNull()?.usefulSupply.orEmpty(), "Duration (HHMM)", "2200"),

            // Events built-in tokens
            DefaultTokenInfo("evCbNo", "{evCbNo}", "Events", "Event CB Number", "Events sheet column A (CB no.)", "Text Report (multi-source / events)", ev?.cbNo.orEmpty(), "Text / Code", "1"),
            DefaultTokenInfo("se", "{se}", "Events", "Start Time (Se)", "Events sheet column B (Se hhmm)", "Text Report (events source), Extra Cols, Highlights", ev?.seHHMM.orEmpty(), "Time (HHMM)", "0500"),
            DefaultTokenInfo("tak", "{tak}", "Events", "End Time (Tak)", "Events sheet column D (Tak hhmm)", "Text Report (events source), Extra Cols, Highlights", ev?.takHHMM.orEmpty(), "Time (HHMM)", "0630"),
            DefaultTokenInfo("flag", "{flag}", "Events", "Relay Flag", "Events sheet column C (Flag)", "Text Report (events source), Highlights", ev?.flag.orEmpty(), "Code", "OC / EF"),
            DefaultTokenInfo("type", "{type}", "Events", "Event Type", "Events sheet column E (TR/BD/SD/RO...)", "Text Report (events source), Highlights", ev?.customTypeCode ?: ev?.normalizedType?.name.orEmpty(), "Code", "TR / BD / SD"),
            DefaultTokenInfo("side", "{side}", "Events", "कारण (Reason / Col F)", "Events sheet column F (कारण / Reason)", "Text Report (events source), Register BD/SD/RO कारण, Highlights", ev?.rawSide.orEmpty(), "Code / Text", "D ya T"),
            DefaultTokenInfo("evReason", "{evReason}", "Events", "Event Remark (Col G)", "Events sheet column G (Remark)", "Text Report (events source), Register, Remarks", ev?.reason.orEmpty(), "Text", "Insulator flashover"),
            DefaultTokenInfo("jackBusCb", "{jackBusCb}", "Events", "Jack Bus CB", "Events sheet column H (Jack Bus CB)", "Text Report (events source), Register", ev?.resolvedJbCb.orEmpty(), "Text / Code", "5"),
            DefaultTokenInfo("dur", "{dur}", "Events", "Event Duration", "Calculated Tak − Se (Events row)", "Text Report (events source)", ev?.let { minutesToHHMM((it.takMin - it.seMin).coerceAtLeast(0)) }.orEmpty(), "Duration (HHMM)", "0130"),

            // Feeders built-in tokens
            DefaultTokenInfo("fdCbNo", "{fdCbNo}", "Feeders", "Feeder CB Number", "Feeders master sheet ke CB column se", "Text Report (multi-source / feeders)", fd?.cbNo.orEmpty(), "Text / Code", "1"),
            DefaultTokenInfo("kv", "{kv}", "Feeders", "Voltage Level (kV)", "Feeders master sheet ke kV column se", "Text Report (feeders source), Highlights", fd?.kv.orEmpty(), "Number / Text", "33"),
            DefaultTokenInfo("name", "{name}", "Feeders", "Feeder Name", "Feeders master sheet ke Name column se", "Text Report (feeders source), Highlights", fd?.name.orEmpty(), "Text", "Industrial Area"),
            DefaultTokenInfo("hideIn33kV", "{hideIn33kV}", "Feeders", "Show in 33 kV (Y/N)", "Feeders master sheet ke 33kV toggle se", "Text Report (feeders source), Report33 filter", fd?.hideIn33kV.orEmpty(), "Boolean (Y/N)", "Y ya N"),
            DefaultTokenInfo("isJackBus", "{isJackBus}", "Feeders", "Jack Bus (Y/N)", "Feeders master sheet ke JB flag se", "Text Report (feeders source), JB logic", fd?.isJackBus.orEmpty(), "Boolean (Y/N)", "Y ya N"),

            // Remarks Templates built-in placeholders (strictly unique names)
            DefaultTokenInfo("range", "{range}", "Remarks Template", "Time Range", "Event se/tak (Rules > Range Format se customizable)", "Customize > Remarks templates & custom rules", "05:00 to 06:30", "Time Range (Text)", "05:00 to 06:30"),
            DefaultTokenInfo("sideEnd", "{sideEnd}", "Remarks Template", "Side End Text", "Side code (D = distribution end, T = transmission end)", "Customize > Remarks templates (BD/SD/TRBD)", "distribution end", "Text", "distribution end"),
            DefaultTokenInfo("duration", "{duration}", "Remarks Template", "Duration (Remarks)", "Event Tak − Se formatted duration", "Customize > Remarks templates & custom rules", "01:30", "Duration (HH:MM)", "01:30"),
            DefaultTokenInfo("cb", "{cb}", "Remarks Template", "Feeder CB (Remarks)", "Event row ka CB number", "Customize > Remarks custom rules", ev?.cbNo.orEmpty(), "Text / Code", "1"),
            DefaultTokenInfo("feeder", "{feeder}", "Remarks Template", "Feeder Name (Remarks)", "Event row ka feeder naam", "Customize > Remarks templates & custom rules", fd?.name.orEmpty(), "Text", "City"),
            DefaultTokenInfo("flagFull", "{flagFull}", "Remarks Template", "Flag Full Form", "Dropdowns me flag ka full form", "Customize > Remarks templates & custom rules", "", "Text", "Over Current"),
            DefaultTokenInfo("typeFull", "{typeFull}", "Remarks Template", "Type Full Form", "Dropdowns me type ka full form", "Customize > Remarks templates & custom rules", "", "Text", "Tripping"),
            DefaultTokenInfo("remarkSe", "{remarkSe}", "Remarks Template", "Remark Start Time", "Event start time formatted (Remarks)", "Customize > Remarks templates", ev?.seHHMM.orEmpty(), "Time (HHMM)", "0500"),
            DefaultTokenInfo("remarkTak", "{remarkTak}", "Remarks Template", "Remark End Time", "Event end time formatted (Remarks)", "Customize > Remarks templates", ev?.takHHMM.orEmpty(), "Time (HHMM)", "0630"),
            DefaultTokenInfo("remarkDur", "{remarkDur}", "Remarks Template", "Remark Duration", "Event duration (Remarks)", "Customize > Remarks templates", ev?.let { minutesToHHMM((it.takMin - it.seMin).coerceAtLeast(0)) }.orEmpty(), "Duration (HHMM)", "0130"),
            DefaultTokenInfo("remarkFlag", "{remarkFlag}", "Remarks Template", "Remark Flag", "Event flag code (Remarks)", "Customize > Remarks templates", ev?.flag.orEmpty(), "Code", "OC"),
            DefaultTokenInfo("remarkSide", "{remarkSide}", "Remarks Template", "Remark Side", "Event side code (Remarks)", "Customize > Remarks templates", ev?.rawSide.orEmpty(), "Code (1 Letter)", "D ya T"),
            DefaultTokenInfo("remarkType", "{remarkType}", "Remarks Template", "Remark Type", "Event type code (Remarks)", "Customize > Remarks templates", ev?.customTypeCode ?: ev?.normalizedType?.name.orEmpty(), "Code", "TR"),
            DefaultTokenInfo("remarkReason", "{remarkReason}", "Remarks Template", "Event Remark (Col G)", "Events sheet ke Remark column se (Remarks)", "Customize > Remarks templates & custom rules", ev?.reason.orEmpty(), "Text", "Insulator burst"),
            DefaultTokenInfo("remarkKv", "{remarkKv}", "Remarks Template", "Remark Voltage (kV)", "Event feeder kV (Remarks)", "Customize > Remarks templates", fd?.kv.orEmpty(), "Number / Text", "33"),

            // Universal Remarks summary & per-row tokens
            DefaultTokenInfo("allRemarks", "{allRemarks}", "Universal Remarks", "All Feeders Remarks", "Events + Feeders + Rules/Templates se merge hokar", "Text Tpl (Header/Item/Footer), Tokens (META), Excel", context.universalSummaryTokens["allRemarks"].orEmpty(), "Text (Multi-feeder)", "Civil Line: 08:00 to 08:15 TR"),
            DefaultTokenInfo("kv132Remarks", "{kv132Remarks}", "Universal Remarks", "132 kV Remarks", "Sirf 132 kV feeders ke Events + Rules se", "Text Tpl (Header/Item/Footer), Tokens (META), Excel", context.universalSummaryTokens["kv132Remarks"].orEmpty(), "Text (Multi-feeder)", "132kV Main: 05:00 to 05:22 TR & BD"),
            DefaultTokenInfo("kv33Remarks", "{kv33Remarks}", "Universal Remarks", "33 kV Remarks", "Sirf 33 kV feeders ke Events + Rules se", "Text Tpl (Header/Item/Footer), Tokens (META), Excel", context.universalSummaryTokens["kv33Remarks"].orEmpty(), "Text (Multi-feeder)", "Civil Line: 08:00 to 08:15 TR"),
            DefaultTokenInfo("otherKvRemarks", "{otherKvRemarks}", "Universal Remarks", "Other kV Remarks", "11/220/baaki kV feeders ke Events + Rules se", "Text Tpl (Header/Item/Footer), Tokens (META), Excel", context.universalSummaryTokens["otherKvRemarks"].orEmpty(), "Text (Multi-feeder)", "Aux 11kV: 12:00 to 13:00 SD"),
            DefaultTokenInfo("evRemark", "{evRemark}", "Events", "Event Remark", "Is single event ka formatted remark (Events + Feeders + Rules)", "Text Tpl item line (Events source), Tokens (EVENTS)", ev?.let { context.remarkForEvent(it) }.orEmpty(), "Text", "05:00 to 05:20 TR"),
            DefaultTokenInfo("fdRemark", "{fdRemark}", "Feeders", "Feeder Remark", "Is feeder ke sabhi events ka formatted remark (Events + Feeders + Rules)", "Text Tpl item line (Feeders source), Single custom token", fd?.let { context.remarkForCb(it.cbNo) }.orEmpty(), "Text", "05:00 to 05:22 TR & BD")
        )
    }
}
