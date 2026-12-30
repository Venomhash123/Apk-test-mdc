package com.example.core.engine

import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.Interval
import com.example.core.model.ParsedValidEvent
import com.example.core.model.RegisterBlock
import com.example.core.model.Report33Row
import com.example.core.model.TokenCombine
import com.example.core.model.TokenEvalResult
import com.example.core.model.TokenFallback
import com.example.core.model.TokenFormat
import com.example.core.model.TokenIssue
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.core.model.TokenSpec
import com.example.core.model.TokenStatus
import com.example.core.model.ValidatedEvent

data class TokenEvalContext(
    val date: String,
    val mode: String,
    val feeders: List<FeederRow>,
    val validatedEvents: List<ValidatedEvent>,
    val registerBlocks: List<RegisterBlock>,
    val report33Rows: List<Report33Row>,
    val historyCount: Int = 0,
    val errorCount: Int = validatedEvents.count { !it.isEmpty && !it.isValid },
    val customTabs: List<CustomTabConfig> = emptyList(),
    val customTabData: Map<String, List<CustomTabRow>> = emptyMap(),
    val remarksTemplates: com.example.core.model.RemarksTemplateConfig = com.example.core.config.DefaultConfig.defaultRemarksTemplates(),
    val dropdowns: com.example.core.model.DropdownConfig = com.example.core.config.DefaultConfig.defaultDropdowns()
) {
    val validCount: Int get() = validatedEvents.count { !it.isEmpty && it.isValid }
    val isReportMode: Boolean get() = mode.trim().equals("R", ignoreCase = true)
    val parsedValidEvents: List<ParsedValidEvent> by lazy { toParsedValidEvents(validatedEvents) }
    val universalRemarkEntries: List<FeederRemarkEntry> by lazy {
        UniversalRemarksEngine.buildFeedersRemarks(
            validEvents = parsedValidEvents,
            feeders = feeders,
            remarksTemplates = remarksTemplates,
            dropdowns = dropdowns
        )
    }
    val universalSummaryTokens: Map<String, String> by lazy {
        UniversalRemarksEngine.buildSummaryTokens(universalRemarkEntries, remarksTemplates)
    }
    fun remarkForCb(cbNo: String): String =
        universalRemarkEntries.firstOrNull { compareCb(it.cbNo, cbNo) == 0 }?.remark.orEmpty()
    fun remarkForEvent(ev: ParsedValidEvent): String {
        val feeder = feeders.firstOrNull { compareCb(it.cbNo, ev.cbNo) == 0 }
        return UniversalRemarksEngine.buildEventRemark(ev, feeder, remarksTemplates, dropdowns)
    }
}

private val TOKEN_REF_REGEX = Regex("\\{([A-Za-z_][A-Za-z0-9_]*)\\}")
private val TOKEN_CALL_REGEX = Regex("\\{([A-Za-z_][A-Za-z0-9_]*)\\(([^}]*)\\)\\}")
private val VALID_KEY_REGEX = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
private val HHMM_REGEX = Regex("^(\\d{2})(\\d{2})$")

object TokenSources {
    const val REGISTER = "REGISTER"
    const val REPORT33 = "REPORT33"
    const val EVENTS = "EVENTS"
    const val FEEDERS = "FEEDERS"
    const val META = "META"
    const val STATIC = "STATIC"
    const val MANUAL = "MANUAL"
    const val CONDITIONAL = "CONDITIONAL"
}

object TokenEngine {

    /**
     * Canonical built-in token key (lowercase) -> owning data source name.
     * Every built-in data source owns strictly unique canonical token keys so
     * no two data sources define the same token name.
     */
    val RESERVED_BUILT_IN_KEYS: Map<String, String> = mapOf(
        // Summary (Meta)
        "date" to "Summary (Meta)",
        "mode" to "Summary (Meta)",
        "validcount" to "Summary (Meta)",
        "errorcount" to "Summary (Meta)",
        "historycount" to "Summary (Meta)",
        "totalrows" to "Summary (Meta)",
        "rowindex" to "Summary (Meta)",
        // 33 kV Report
        "cbno" to "33 kV Report",
        "substation" to "33 kV Report",
        "feederdisplay" to "33 kV Report",
        "scheduledsupply" to "33 kV Report",
        "actualsupply" to "33 kV Report",
        "compensated" to "33 kV Report",
        "reason" to "33 kV Report",
        "remarks" to "33 kV Report",
        // Register
        "regcbno" to "Register",
        "feedername" to "Register",
        "heading" to "Register",
        "note" to "Register",
        "tripse" to "Register",
        "triptak" to "Register",
        "tripdur" to "Register",
        "tripflag" to "Register",
        "bdse" to "Register",
        "bdtak" to "Register",
        "bddur" to "Register",
        "bdreason" to "Register",
        "sdse" to "Register",
        "sdtak" to "Register",
        "sddur" to "Register",
        "sdreason" to "Register",
        "rose" to "Register",
        "rotak" to "Register",
        "rodur" to "Register",
        "rotype" to "Register",
        "roreason" to "Register",
        "totalwithro" to "Register",
        "totalwithoutro" to "Register",
        "usefulsupply" to "Register",
        // Events
        "evcbno" to "Events",
        "se" to "Events",
        "tak" to "Events",
        "dur" to "Events",
        "flag" to "Events",
        "type" to "Events",
        "side" to "Events",
        "evreason" to "Events",
        "jackbuscb" to "Events",
        // Feeders
        "fdcbno" to "Feeders",
        "kv" to "Feeders",
        "name" to "Feeders",
        "hidein33kv" to "Feeders",
        "isjackbus" to "Feeders",
        // Remarks Template
        "range" to "Remarks Template",
        "sideend" to "Remarks Template",
        "duration" to "Remarks Template",
        "cb" to "Remarks Template",
        "flagfull" to "Remarks Template",
        "typefull" to "Remarks Template",
        "feeder" to "Remarks Template",
        "remarkse" to "Remarks Template",
        "remarktak" to "Remarks Template",
        "remarkdur" to "Remarks Template",
        "remarkflag" to "Remarks Template",
        "remarkside" to "Remarks Template",
        "remarktype" to "Remarks Template",
        "remarkreason" to "Remarks Template",
        "remarkkv" to "Remarks Template",
        // Universal Remarks (132 kV, 33 kV & All Feeders)
        "allremarks" to "Universal Remarks",
        "kv132remarks" to "Universal Remarks",
        "kv33remarks" to "Universal Remarks",
        "otherkvremarks" to "Universal Remarks",
        "evremark" to "Events",
        "fdremark" to "Feeders"
    )

    fun findReservedBuiltInSource(
        key: String,
        remarkCustomPlaceholders: List<com.example.core.model.RemarkCustomPlaceholder> = emptyList()
    ): String? {
        val low = key.trim().lowercase()
        if (low.isEmpty()) return null
        RESERVED_BUILT_IN_KEYS[low]?.let { return it }
        if (remarkCustomPlaceholders.any { it.key.trim().equals(low, ignoreCase = true) }) {
            return "Remarks Custom Placeholder"
        }
        return null
    }

    fun isValidKey(key: String): Boolean = VALID_KEY_REGEX.matches(key.trim())

    fun sanitizeKey(raw: String): String {
        val cleaned = raw.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9_]+"), "_")
            .trim('_')
        return when {
            cleaned.isEmpty() -> "token"
            cleaned.first().isDigit() -> "t_$cleaned"
            else -> cleaned
        }
    }

    fun makeUniqueKey(base: String, existing: Collection<String>, excludeKey: String? = null): String {
        val normalized = sanitizeKey(base)
        val taken = existing
            .filter { excludeKey == null || !it.equals(excludeKey, ignoreCase = true) }
            .map { it.lowercase() }
            .toSet()
        if (normalized.lowercase() !in taken) return normalized
        var n = 2
        while ("${normalized}_$n" in taken) n++
        return "${normalized}_$n"
    }

    fun extractTokenKeys(text: String): List<String> {
        if (text.isEmpty() || !text.contains('{')) return emptyList()
        val out = LinkedHashSet<String>()
        for (m in TOKEN_CALL_REGEX.findAll(text)) {
            out.add(m.groupValues[1])
        }
        for (m in TOKEN_REF_REGEX.findAll(text)) {
            out.add(m.groupValues[1])
        }
        return out.toList()
    }

    fun isReasonOrRemarksToken(token: CustomTokenConfig): Boolean {
        val spec = token.spec ?: return false
        val col = spec.column.lowercase()
        val src = spec.source.uppercase()
        if (src == TokenSources.REPORT33 && (col == "reason" || col == "remarks")) return true
        if (src == TokenSources.FEEDERS && col == "fdremark") return true
        if (src == TokenSources.EVENTS && col == "evremark") return true
        if (src == TokenSources.META && col in UniversalRemarksEngine.BUILT_IN_SUMMARY_KEYS) return true
        return false
    }

    fun findTokensUsingFeeder(tokens: List<CustomTokenConfig>, feeder: FeederRow): List<CustomTokenConfig> {
        val fId = feeder.id.trim()
        val fCb = feeder.cbNo.trim()
        return tokens.filter { t ->
            val s = t.spec ?: return@filter false
            s.scope == TokenScope.SINGLE && (
                (s.rowIdentity.isNotBlank() && s.rowIdentity == fId) ||
                    (s.rowIdentity.isBlank() && fCb.isNotEmpty() && s.fallbackCb.trim() == fCb)
                )
        }
    }

    fun detectCycle(
        candidate: CustomTokenConfig,
        existingTokens: List<CustomTokenConfig>
    ): List<String>? {
        val byKey = LinkedHashMap<String, CustomTokenConfig>()
        for (t in existingTokens) {
            if (!t.id.equals(candidate.id, ignoreCase = true)) {
                byKey[t.key.lowercase()] = t
            }
        }
        byKey[candidate.key.lowercase()] = candidate

        fun directDeps(tok: CustomTokenConfig): List<String> {
            val refs = ArrayList<String>()
            refs.addAll(extractTokenKeys(tok.value))
            tok.spec?.fallbackText?.let { refs.addAll(extractTokenKeys(it)) }
            tok.spec?.let { s ->
                if (s.source.equals("TOKEN", true) || s.source.equals("INPUTS", true) || s.source.equals("TOKENS", true)) {
                    if (s.column.isNotBlank()) refs.add(s.column.trim())
                }
                s.extraSources.forEach { es ->
                    if (es.source.equals("TOKEN", true) || es.source.equals("INPUTS", true) || es.source.equals("TOKENS", true)) {
                        if (es.column.isNotBlank()) refs.add(es.column.trim())
                    }
                }
            }
            tok.conditionalSpec?.let { cs ->
                refs.addAll(extractTokenKeys(cs.elseValue))
                if (cs.elseSource.equals("TOKEN", true) && cs.elseColumn.isNotBlank()) refs.add(cs.elseColumn.trim())
                cs.branches.forEach { b ->
                    refs.addAll(extractTokenKeys(b.resultValue))
                    if (b.resultSource.equals("TOKEN", true) && b.resultColumn.isNotBlank()) refs.add(b.resultColumn.trim())
                    b.clauses.forEach { c ->
                        if (c.source.equals("TOKEN", true) && c.column.isNotBlank()) refs.add(c.column.trim())
                        if (c.compareSource.equals("TOKEN", true) && c.compareColumn.isNotBlank()) refs.add(c.compareColumn.trim())
                    }
                }
            }
            tok.scriptSpec?.let { ss ->
                refs.addAll(extractTokenKeys(ss.code))
                Regex("tokens\\s*(?:\\[\\s*['\"]|\\.get\\s*\\(\\s*['\"])([A-Za-z_][A-Za-z0-9_]*)['\"]")
                    .findAll(ss.code)
                    .forEach { refs.add(it.groupValues[1]) }
            }
            return refs.map { it.lowercase() }.filter { it in byKey }
        }

        val path = ArrayList<String>()
        val visiting = HashSet<String>()

        fun dfs(keyLower: String): List<String>? {
            if (keyLower in visiting) {
                val start = path.indexOfFirst { it.equals(keyLower, ignoreCase = true) }
                return if (start >= 0) path.subList(start, path.size) + (byKey[keyLower]?.key ?: keyLower)
                else listOf(byKey[keyLower]?.key ?: keyLower)
            }
            val tok = byKey[keyLower] ?: return null
            visiting.add(keyLower)
            path.add(tok.key)
            for (dep in directDeps(tok)) {
                val hit = dfs(dep)
                if (hit != null) return hit
            }
            path.removeAt(path.lastIndex)
            visiting.remove(keyLower)
            return null
        }

        return dfs(candidate.key.lowercase())
    }

    fun buildPlainSourceLabel(
        spec: TokenSpec?,
        feeders: List<FeederRow>,
        customTabs: List<CustomTabConfig> = emptyList()
    ): String {
        if (spec == null) return "Static text"
        if (spec.source.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true)) {
            val tabId = spec.source.substring(CustomTabEngine.SOURCE_PREFIX.length)
            val tab = customTabs.firstOrNull { it.id.equals(tabId, ignoreCase = true) }
            val tabName = tab?.name ?: "Deleted tab"
            val colName = tab?.columns?.firstOrNull { it.id.equals(spec.column, ignoreCase = true) }?.label
                ?: spec.column.ifBlank { "Value" }
            val scopePart = when (spec.scope) {
                TokenScope.ALL -> "Sabhi rows"
                TokenScope.ROW -> "Row"
                TokenScope.SINGLE -> spec.rowIdentity.ifBlank { "Row" }
            }
            return listOf(tabName, scopePart, colName).filter { it.isNotBlank() }.joinToString(" > ")
        }
        val sourceName = when (spec.source.uppercase()) {
            TokenSources.REGISTER -> "Register"
            TokenSources.REPORT33 -> "33 kV Report"
            TokenSources.EVENTS -> "Events"
            TokenSources.FEEDERS -> "Feeders"
            TokenSources.META -> "Summary"
            else -> spec.source.ifBlank { "Custom" }
        }
        val colName = friendlyColumnLabel(spec.source, spec.column)
        val scopePart = when (spec.scope) {
            TokenScope.ALL -> "Sabhi"
            TokenScope.ROW -> "Har line ka feeder"
            TokenScope.SINGLE -> {
                if (spec.source.equals(TokenSources.META, ignoreCase = true)) {
                    ""
                } else {
                    val f = matchFeeder(spec.rowIdentity, spec.fallbackCb, feeders)
                    f?.let { it.name.trim().ifEmpty { "CB-${it.cbNo.trim()}" } }
                        ?: spec.fallbackCb.trim().takeIf { it.isNotEmpty() }?.let { "CB-$it (deleted)" }
                        ?: "Deleted feeder"
                }
            }
        }
        val typePart = if (spec.source.equals(TokenSources.EVENTS, ignoreCase = true) && spec.types.isNotEmpty()) {
            spec.types.joinToString("/")
        } else {
            ""
        }
        val baseLabel = listOf(sourceName, scopePart, colName, typePart)
            .filter { it.isNotBlank() }
            .joinToString(" > ")
        return if (spec.extraSources.isNotEmpty()) {
            val modeLbl = if (spec.combineSources.equals("join", true)) "join" else "fallback"
            "$baseLabel (+${spec.extraSources.size} source · $modeLbl)"
        } else {
            baseLabel
        }
    }

    fun friendlyColumnLabel(source: String, column: String): String = when (column.lowercase()) {
        "usefulsupply", "upyogi" -> "Upyogi supply"
        "totalwithro" -> "Total (RO sahit)"
        "totalwithoutro" -> "Total (RO chhodkar)"
        "tripse" -> "Trip Se"
        "triptak" -> "Trip Tak"
        "tripdur" -> "Trip Avadhi"
        "tripflag" -> "Trip Flag"
        "bdse" -> "BD Se"
        "bdtak" -> "BD Tak"
        "bddur" -> "BD Avadhi"
        "bdreason" -> "BD कारण (Reason)"
        "sdse" -> "SD Se"
        "sdtak" -> "SD Tak"
        "sddur" -> "SD Avadhi"
        "sdreason" -> "SD Reason"
        "rose" -> "RO Se"
        "rotak" -> "RO Tak"
        "rodur" -> "RO Avadhi"
        "rotype" -> "RO Type"
        "roreason" -> "RO कारण (Reason)"
        "heading" -> "Heading"
        "note" -> "Note"
        "actualsupply" -> "Actual supply"
        "scheduledsupply" -> "Scheduled supply"
        "compensated" -> "Compensated"
        "reason" -> "Reason"
        "remarks" -> "Remarks"
        "feederdisplay" -> "Feeder name"
        "substation" -> "Substation"
        "count" -> "Count"
        "duration" -> "Duration"
        "timings" -> "Timings"
        "cbno" -> "CB no."
        "se" -> "Se"
        "tak" -> "Tak"
        "flag" -> "Flag"
        "type" -> "Type"
        "side" -> "कारण (Reason / Col F)"
        "evreason" -> "Events Remark (Col G)"
        "remarkreason" -> "Event Remark ({remarkReason})"
        "jackbuscb" -> "Jack Bus CB"
        "kv" -> "kV"
        "name" -> "Name"
        "hidein33kv" -> "33 kV me dikhaye"
        "isjackbus" -> "Jack Bus"
        "date" -> "Date"
        "mode" -> "Mode"
        "validcount" -> "Valid count"
        "errorcount" -> "Error count"
        "historycount" -> "History count"
        "fdremark" -> "Feeder Remark"
        "evremark" -> "Event Remark"
        "allremarks" -> "All Feeders Remarks"
        "kv132remarks" -> "132 kV Remarks"
        "kv33remarks" -> "33 kV Remarks"
        "otherkvremarks" -> "Other kV Remarks"
        else -> column.ifBlank { "Value" }
    }

    fun evaluateAllTokens(
        tokens: List<CustomTokenConfig>,
        context: TokenEvalContext,
        rowFeederId: String? = null,
        rowCbNo: String? = null
    ): Map<String, TokenEvalResult> {
        val byKey = tokens.associateBy { it.key.lowercase() }
        val results = LinkedHashMap<String, TokenEvalResult>()
        for (tok in tokens) {
            results[tok.key.lowercase()] = evaluateToken(
                token = tok,
                context = context,
                allTokensByKey = byKey,
                rowFeederId = rowFeederId,
                rowCbNo = rowCbNo,
                visiting = HashSet()
            )
        }
        return results
    }

    fun evaluateToken(
        token: CustomTokenConfig,
        context: TokenEvalContext,
        allTokens: List<CustomTokenConfig> = emptyList(),
        rowFeederId: String? = null,
        rowCbNo: String? = null
    ): TokenEvalResult = evaluateToken(
        token = token,
        context = context,
        allTokensByKey = allTokens.associateBy { it.key.lowercase() },
        rowFeederId = rowFeederId,
        rowCbNo = rowCbNo,
        visiting = HashSet()
    )

    internal fun evaluateToken(
        token: CustomTokenConfig,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): TokenEvalResult {
        val keyLower = token.key.lowercase()
        val label = token.description.ifBlank {
            when {
                token.manualSpec != null -> "Manual Input (${token.manualSpec.inputType.label})"
                token.conditionalSpec != null -> "Cross-tab Rule (${token.conditionalSpec.branches.size} branch)"
                token.scriptSpec != null -> if (token.scriptSpec.params.isNotEmpty()) {
                    "Python Script fn(${token.scriptSpec.params.joinToString(", ")})"
                } else {
                    "Python Script"
                }
                else -> buildPlainSourceLabel(token.spec, context.feeders, context.customTabs)
            }
        }
        val spec = token.spec

        if (keyLower in visiting) {
            return TokenEvalResult(
                token = token,
                status = TokenStatus.CYCLE,
                displayValue = "Cycle error",
                resolvedValue = "",
                reason = "Circular reference mila (${token.key})",
                sourceLabel = label
            )
        }
        visiting.add(keyLower)
        try {
            // Manual Entry Global Token
            val mSpec = token.manualSpec
            if (mSpec != null) {
                val effective = token.value.trim().ifBlank { mSpec.defaultValue.trim() }
                val check = ManualTokenValidator.validate(effective, mSpec)
                val formatted = if (effective.isNotBlank() && mSpec.unit.isNotBlank() && !effective.endsWith(mSpec.unit)) {
                    "$effective ${mSpec.unit}"
                } else effective
                return if (!check.isValid) {
                    TokenEvalResult(
                        token = token,
                        status = TokenStatus.BROKEN,
                        displayValue = effective.ifBlank { "Value chahiye" },
                        resolvedValue = effective,
                        reason = check.error,
                        sourceLabel = label
                    )
                } else {
                    TokenEvalResult(
                        token = token,
                        status = TokenStatus.OK,
                        displayValue = formatted.ifBlank { "-" },
                        resolvedValue = effective,
                        sourceLabel = label
                    )
                }
            }

            // Cross-Tab Conditional Token
            val cSpec = token.conditionalSpec
            if (cSpec != null) {
                return ConditionalTokenEvaluator.evaluate(
                    token = token,
                    spec = cSpec,
                    context = context,
                    allTokensByKey = allTokensByKey,
                    rowFeederId = rowFeederId,
                    rowCbNo = rowCbNo,
                    visiting = visiting,
                    resolveNested = { raw ->
                        expandNestedTokens(
                            text = raw,
                            context = context,
                            allTokensByKey = allTokensByKey,
                            rowFeederId = rowFeederId,
                            rowCbNo = rowCbNo,
                            visiting = visiting,
                            onCycle = {}
                        )
                    }
                )
            }

            // Python-Style Script Token
            val scSpec = token.scriptSpec
            if (scSpec != null) {
                val run = PythonMiniScriptEngine.evaluate(
                    spec = scSpec,
                    context = context,
                    allTokensByKey = allTokensByKey,
                    callArgs = null,
                    visiting = visiting,
                    selfKeyLower = keyLower
                )
                return if (!run.ok) {
                    TokenEvalResult(
                        token = token,
                        status = TokenStatus.BROKEN,
                        displayValue = "Script error",
                        resolvedValue = "",
                        reason = run.error,
                        sourceLabel = label
                    )
                } else if (scSpec.params.isNotEmpty()) {
                    TokenEvalResult(
                        token = token,
                        status = TokenStatus.OK,
                        displayValue = run.output.ifEmpty { "(call as {${token.key}(...)})" },
                        resolvedValue = run.output,
                        sourceLabel = label
                    )
                } else {
                    TokenEvalResult(
                        token = token,
                        status = TokenStatus.OK,
                        displayValue = run.output.ifEmpty { "-" },
                        resolvedValue = run.output,
                        sourceLabel = label
                    )
                }
            }

            // Static text token
            if (spec == null || spec.source.equals(TokenSources.STATIC, ignoreCase = true)) {
                var cycleReason: String? = null
                val expanded = expandNestedTokens(
                    text = token.value,
                    context = context,
                    allTokensByKey = allTokensByKey,
                    rowFeederId = rowFeederId,
                    rowCbNo = rowCbNo,
                    visiting = visiting,
                    onCycle = { reason -> if (cycleReason == null) cycleReason = reason }
                )
                val detectedCycle = cycleReason
                if (detectedCycle != null) {
                    return TokenEvalResult(
                        token = token,
                        status = TokenStatus.CYCLE,
                        displayValue = "Cycle error",
                        resolvedValue = "",
                        reason = detectedCycle.ifBlank { "Circular reference mila (${token.key})" },
                        sourceLabel = label
                    )
                }
                return TokenEvalResult(
                    token = token,
                    status = TokenStatus.OK,
                    displayValue = expanded,
                    resolvedValue = expanded,
                    sourceLabel = label
                )
            }

            val invalidNote = if (context.errorCount > 0) "${context.errorCount} galat entry chhodi gayi" else ""
            val primaryRes = evaluateSingleSpec(token, spec, context, label, invalidNote, allTokensByKey, rowFeederId, rowCbNo, visiting)
            if (spec.extraSources.isEmpty()) return primaryRes

            val joinMode = spec.combineSources.equals("join", ignoreCase = true)
            val sep = spec.sourcesSeparator.replace("\\n", "\n").ifEmpty { ", " }
            val extraSpecs = spec.extraSources.map { ref ->
                TokenSpec(
                    source = ref.source,
                    column = ref.column,
                    rowIdentity = ref.rowIdentity,
                    fallbackCb = ref.fallbackCb,
                    scope = ref.scope,
                    types = ref.types,
                    pick = ref.pick,
                    format = ref.format,
                    combine = spec.combine,
                    fallback = TokenFallback.BLANK,
                    fallbackText = ""
                )
            }
            val collected = ArrayList<String>()
            if (primaryRes.status == TokenStatus.OK && primaryRes.resolvedValue.isNotBlank()) {
                if (!joinMode) {
                    return primaryRes.copy(sourceLabel = label)
                }
                collected.add(primaryRes.resolvedValue)
            }
            var firstNonOk: TokenEvalResult? = if (primaryRes.status != TokenStatus.OK) primaryRes else null
            for (es in extraSpecs) {
                val eRes = evaluateSingleSpec(token, es, context, label, invalidNote, allTokensByKey, rowFeederId, rowCbNo, visiting)
                if (eRes.status == TokenStatus.OK && eRes.resolvedValue.isNotBlank()) {
                    if (!joinMode) {
                        return eRes.copy(sourceLabel = label)
                    }
                    if (eRes.resolvedValue !in collected) collected.add(eRes.resolvedValue)
                } else if (firstNonOk == null) {
                    firstNonOk = eRes
                }
            }
            return if (collected.isNotEmpty()) {
                val combined = collected.joinToString(sep)
                TokenEvalResult(
                    token = token,
                    status = TokenStatus.OK,
                    displayValue = combined,
                    resolvedValue = combined,
                    reason = invalidNote,
                    sourceLabel = label
                )
            } else {
                val fb = resolveFallback(spec, context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                TokenEvalResult(
                    token = token,
                    status = firstNonOk?.status ?: TokenStatus.MISSING,
                    displayValue = fb.first.ifBlank { firstNonOk?.displayValue ?: "-" },
                    resolvedValue = fb.first,
                    reason = firstNonOk?.reason.orEmpty().ifBlank { "Kisi bhi selected data source se value nahi mili" },
                    shouldRemoveLine = fb.second,
                    sourceLabel = label
                )
            }
        } finally {
            visiting.remove(keyLower)
        }
    }

    private fun evaluateSingleSpec(
        token: CustomTokenConfig,
        spec: TokenSpec,
        context: TokenEvalContext,
        label: String,
        invalidNote: String,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): TokenEvalResult {
        val src = spec.source.uppercase()
        // Allow referencing another manual/custom token directly as a source
        if (src == "TOKEN" || src == "INPUTS" || src == "TOKENS") {
            val target = allTokensByKey[spec.column.trim().lowercase()]
                ?: return broken(token, spec, label, "Referenced token {${spec.column}} nahi mila")
            return evaluateToken(target, context, allTokensByKey, rowFeederId, rowCbNo, visiting).copy(
                token = token,
                sourceLabel = label
            )
        }
        // Meta tokens work in both E and R mode
        if (src == TokenSources.META) {
            val valStr = when (spec.column.lowercase()) {
                "date" -> context.date
                "mode" -> context.mode
                "validcount" -> context.validCount.toString()
                "errorcount" -> context.errorCount.toString()
                "historycount" -> context.historyCount.toString()
                "allremarks" -> context.universalSummaryTokens["allRemarks"].orEmpty()
                "kv132remarks" -> context.universalSummaryTokens["kv132Remarks"].orEmpty()
                "kv33remarks" -> context.universalSummaryTokens["kv33Remarks"].orEmpty()
                "otherkvremarks" -> context.universalSummaryTokens["otherKvRemarks"].orEmpty()
                else -> return broken(token, spec, label, "Unknown summary field: ${spec.column}")
            }
            return TokenEvalResult(
                token = token,
                status = TokenStatus.OK,
                displayValue = valStr,
                resolvedValue = valStr,
                reason = invalidNote,
                sourceLabel = label
            )
        }
        // Custom tab tokens work in both E and R mode
        if (spec.source.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true)) {
            return evaluateCustomTabToken(token, spec, context, label, invalidNote, allTokensByKey, rowFeederId, rowCbNo, visiting)
        }
        // Report-derived sources require R mode
        if ((src == TokenSources.REGISTER || src == TokenSources.REPORT33) && !context.isReportMode) {
            val fb = resolveFallback(spec, context, allTokensByKey, rowFeederId, rowCbNo, visiting)
            return TokenEvalResult(
                token = token,
                status = TokenStatus.MODE_E,
                displayValue = "R mode on karein",
                resolvedValue = fb.first,
                reason = "R mode on karein",
                shouldRemoveLine = fb.second,
                sourceLabel = label
            )
        }
        // Scope handling
        return when (spec.scope) {
            TokenScope.ALL -> evaluateAllScope(token, spec, context, label, invalidNote, allTokensByKey, rowFeederId, rowCbNo, visiting)
            TokenScope.ROW -> {
                val targetFeeder = resolveRowFeeder(rowFeederId, rowCbNo, context.feeders)
                if (targetFeeder == null) {
                    TokenEvalResult(
                        token = token,
                        status = TokenStatus.MISSING,
                        displayValue = "-",
                        resolvedValue = "-",
                        reason = "Header/footer me feeder row nahi hai",
                        sourceLabel = label
                    )
                } else {
                    evaluateSingleFeeder(token, spec, targetFeeder, context, label, invalidNote, allTokensByKey, rowFeederId, rowCbNo, visiting)
                }
            }
            TokenScope.SINGLE -> {
                val targetFeeder = matchFeeder(spec.rowIdentity, spec.fallbackCb, context.feeders)
                if (targetFeeder == null) {
                    val fb = resolveFallback(spec, context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                    TokenEvalResult(
                        token = token,
                        status = TokenStatus.BROKEN,
                        displayValue = "Broken: Feeder nahi mila",
                        resolvedValue = fb.first,
                        reason = "Feeder delete ho gaya hai — dobara chuno",
                        shouldRemoveLine = fb.second,
                        sourceLabel = label
                    )
                } else {
                    evaluateSingleFeeder(token, spec, targetFeeder, context, label, invalidNote, allTokensByKey, rowFeederId, rowCbNo, visiting)
                }
            }
        }
    }

    private fun evaluateCustomTabToken(
        token: CustomTokenConfig,
        spec: TokenSpec,
        context: TokenEvalContext,
        label: String,
        invalidNote: String,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): TokenEvalResult {
        val tabId = spec.source.substring(CustomTabEngine.SOURCE_PREFIX.length)
        val tab = context.customTabs.firstOrNull { it.id.equals(tabId, ignoreCase = true) }
            ?: return broken(token, spec, label, "Custom tab delete ho gaya hai")
        val col = tab.columns.firstOrNull { it.id.equals(spec.column, ignoreCase = true) }
            ?: return broken(token, spec, label, "Column delete ho gaya hai")
        val rows = context.customTabData.entries
            .firstOrNull { it.key.equals(tab.id, ignoreCase = true) }
            ?.value
            ?: emptyList()
        val evaluated = CustomTabEngine.evaluateTabRows(
            tab = tab,
            rows = rows,
            customTokens = allTokensByKey.values.toList(),
            tokenContext = null // avoid recursive token loops during tab cell read
        )

        return if (spec.scope == TokenScope.ALL) {
            val nonBlank = evaluated.mapIndexedNotNull { idx, ev ->
                val v = ev.displayCells[col.id].orEmpty().trim()
                if (v.isEmpty()) null else idx to v
            }
            val output = when (spec.combine) {
                TokenCombine.COUNT -> nonBlank.size.toString()
                TokenCombine.TOTAL -> {
                    var sum = 0.0
                    var anyNum = false
                    for ((_, v) in nonBlank) {
                        v.toDoubleOrNull()?.let {
                            sum += it
                            anyNum = true
                        }
                    }
                    if (!anyNum) {
                        return missing(token, spec, label, "Total ke liye number value nahi mili", context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                    }
                    if (sum % 1.0 == 0.0) sum.toInt().toString() else sum.toString()
                }
                TokenCombine.PER_LINE -> {
                    if (nonBlank.isEmpty()) {
                        return missing(token, spec, label, "Koi value nahi mili", context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                    }
                    nonBlank.joinToString("\n") { (idx, v) -> "Row ${idx + 1}: $v" }
                }
            }
            TokenEvalResult(token, TokenStatus.OK, output, output, invalidNote, false, label)
        } else {
            val targetRow = evaluated.firstOrNull { it.row.id == spec.rowIdentity }
                ?: return missing(token, spec, label, "Row nahi mili", context, allTokensByKey, rowFeederId, rowCbNo, visiting)
            val v = targetRow.displayCells[col.id].orEmpty().trim()
            if (v.isEmpty()) {
                missing(token, spec, label, "Value khali hai", context, allTokensByKey, rowFeederId, rowCbNo, visiting)
            } else {
                TokenEvalResult(token, TokenStatus.OK, v, v, invalidNote, false, label)
            }
        }
    }

    private fun evaluateSingleFeeder(
        token: CustomTokenConfig,
        spec: TokenSpec,
        feeder: FeederRow,
        context: TokenEvalContext,
        label: String,
        invalidNote: String,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): TokenEvalResult {
        val cb = feeder.cbNo.trim()
        val src = spec.source.uppercase()
        val col = spec.column.lowercase()

        return when (src) {
            TokenSources.FEEDERS -> {
                val raw = when {
                    col == "cbno" -> feeder.cbNo.trim()
                    col == "kv" -> feeder.kv.trim()
                    col == "name" -> feeder.name.trim()
                    col == "hidein33kv" -> feeder.hideIn33kV.trim()
                    col == "isjackbus" -> feeder.isJackBus.trim()
                    col == "fdremark" -> context.remarkForCb(feeder.cbNo)
                    col.startsWith("extra:") -> {
                        val cid = spec.column.substringAfter(":")
                        feeder.customValues.entries.firstOrNull { it.key.equals(cid, ignoreCase = true) }?.value.orEmpty().trim()
                    }
                    else -> return broken(token, spec, label, "Unknown feeder column: ${spec.column}")
                }
                if (raw.isEmpty()) missing(token, spec, label, "Value khali hai", context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                else TokenEvalResult(token, TokenStatus.OK, raw, raw, invalidNote, false, label)
            }

            TokenSources.REGISTER -> {
                val block = context.registerBlocks.firstOrNull { compareCb(it.cbNo, cb) == 0 }
                val isJackBus = feeder.isJackBus.trim().equals("Y", ignoreCase = true)
                val rawResult = extractRegisterValue(block, col, spec.pick, isJackBus)
                    ?: return missing(
                        token,
                        spec,
                        label,
                        "Is feeder me aaj yeh Register value nahi hai",
                        context,
                        allTokensByKey,
                        rowFeederId,
                        rowCbNo,
                        visiting
                    )
                val formatted = if (isTimeColumn(src, col)) formatValue(rawResult, spec.format) else rawResult
                TokenEvalResult(token, TokenStatus.OK, formatted, formatted, invalidNote, false, label)
            }

            TokenSources.REPORT33 -> {
                val row = context.report33Rows.firstOrNull { compareCb(it.cbNo, cb) == 0 }
                    ?: return missing(
                        token,
                        spec,
                        label,
                        "Yeh feeder 33 kV report me nahi hai",
                        context,
                        allTokensByKey,
                        rowFeederId,
                        rowCbNo,
                        visiting
                    )
                val raw = when {
                    col == "substation" -> row.substation
                    col == "feederdisplay" -> row.feederDisplay
                    col == "scheduledsupply" -> row.scheduledSupply
                    col == "actualsupply" -> row.actualSupply
                    col == "compensated" -> row.compensated
                    col == "reason" -> row.reason
                    col == "remarks" -> row.remarks
                    col.startsWith("extra:") -> {
                        val cid = spec.column.substringAfter(":")
                        row.customValues.entries.firstOrNull { it.key.equals(cid, ignoreCase = true) }?.value.orEmpty().trim()
                    }
                    else -> return broken(token, spec, label, "Unknown 33 kV column: ${spec.column}")
                }
                if (raw.isEmpty()) {
                    val reason = if (invalidNote.isNotEmpty()) invalidNote else "Value khali hai"
                    missing(token, spec, label, reason, context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                } else {
                    val formatted = if (col == "actualsupply") formatActualSupply(raw, spec.format) else raw
                    TokenEvalResult(token, TokenStatus.OK, formatted, formatted, invalidNote, false, label)
                }
            }

            TokenSources.EVENTS -> {
                val matching = filterOwnEvents(context.parsedValidEvents, cb, spec.types)
                val valStr = evaluateEventValue(matching, col, spec.pick, spec.format, context)
                if (valStr == null) {
                    missing(token, spec, label, "Matching event nahi mila", context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                } else {
                    TokenEvalResult(token, TokenStatus.OK, valStr, valStr, invalidNote, false, label)
                }
            }

            else -> broken(token, spec, label, "Unknown source: ${spec.source}")
        }
    }

    private fun evaluateAllScope(
        token: CustomTokenConfig,
        spec: TokenSpec,
        context: TokenEvalContext,
        label: String,
        invalidNote: String,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): TokenEvalResult {
        val sortedFeeders = context.feeders
            .filter { it.cbNo.trim().isNotEmpty() }
            .sortedWith { a, b -> compareCb(a.cbNo, b.cbNo) }

        val src = spec.source.uppercase()
        val cbFiltered = if (spec.selectedCbFilter.isNotEmpty()) {
            sortedFeeders.filter { f ->
                spec.selectedCbFilter.any { filt ->
                    filt.equals(f.id, ignoreCase = true) || compareCb(filt, f.cbNo) == 0
                }
            }
        } else {
            sortedFeeders
        }
        val targetFeeders = if (src == TokenSources.REPORT33) {
            cbFiltered.filter { f -> context.report33Rows.any { compareCb(it.cbNo, f.cbNo) == 0 } }
        } else {
            cbFiltered
        }

        val perFeederValues = ArrayList<Pair<FeederRow, String>>()
        for (f in targetFeeders) {
            val singleRes = evaluateSingleFeeder(
                token = token,
                spec = spec.copy(scope = TokenScope.SINGLE),
                feeder = f,
                context = context,
                label = label,
                invalidNote = "",
                allTokensByKey = allTokensByKey,
                rowFeederId = rowFeederId,
                rowCbNo = rowCbNo,
                visiting = visiting
            )
            if (singleRes.status == TokenStatus.OK) {
                perFeederValues.add(f to singleRes.resolvedValue)
            }
        }

        val output = when (spec.combine) {
            TokenCombine.COUNT -> perFeederValues.size.toString()
            TokenCombine.TOTAL -> {
                if (isTimeColumn(src, spec.column.lowercase()) ||
                    (src == TokenSources.EVENTS && spec.column.lowercase() == "duration")
                ) {
                    var sumMinutes = 0
                    for ((_, v) in perFeederValues) {
                        parseDurationMinutes(v, spec.format)?.let { sumMinutes += it }
                    }
                    formatMinutes(sumMinutes, if (spec.format == TokenFormat.RAW) TokenFormat.HHMM else spec.format)
                } else {
                    var sumDouble = 0.0
                    var anyNum = false
                    for ((_, v) in perFeederValues) {
                        v.toDoubleOrNull()?.let {
                            sumDouble += it
                            anyNum = true
                        }
                    }
                    if (!anyNum) {
                        return missing(token, spec, label, "Total ke liye number value nahi mili", context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                    }
                    if (sumDouble % 1.0 == 0.0) sumDouble.toInt().toString() else sumDouble.toString()
                }
            }
            TokenCombine.PER_LINE -> {
                if (perFeederValues.isEmpty()) {
                    return missing(token, spec, label, "Koi matching value nahi mili", context, allTokensByKey, rowFeederId, rowCbNo, visiting)
                }
                val tpl = spec.lineTemplate.trim()
                perFeederValues.joinToString("\n") { (f, v) ->
                    val name = f.name.trim().ifEmpty { "CB-${f.cbNo.trim()}" }
                    val cb = f.cbNo.trim()
                    val kv = f.kv.trim()
                    if (tpl.isEmpty()) {
                        "$name: $v"
                    } else {
                        tpl
                            .replace("{feederDisplay}", "$name, (CB-$cb)", ignoreCase = true)
                            .replace("{name}", name, ignoreCase = true)
                            .replace("{feeder}", name, ignoreCase = true)
                            .replace("{cbNo}", cb, ignoreCase = true)
                            .replace("{cb}", cb, ignoreCase = true)
                            .replace("{kv}", kv, ignoreCase = true)
                            .replace("{value}", v, ignoreCase = true)
                    }
                }
            }
        }

        return TokenEvalResult(
            token = token,
            status = TokenStatus.OK,
            displayValue = output,
            resolvedValue = output,
            reason = invalidNote,
            sourceLabel = label
        )
    }

    private fun extractRegisterValue(
        block: RegisterBlock?,
        col: String,
        pick: TokenPick,
        isJackBus: Boolean
    ): String? {
        if (col == "usefulsupply" || col == "upyogi") {
            if (isJackBus) return "NIL"
            if (block == null) return "2400"
            return block.rows.lastOrNull { it.usefulSupply.isNotBlank() }?.usefulSupply?.trim()
                ?: "2400"
        }
        if (col == "totalwithro") {
            if (block == null) return "0000"
            return block.rows.lastOrNull { it.totalWithRo.isNotBlank() }?.totalWithRo?.trim()
                ?: "0000"
        }
        if (col == "totalwithoutro") {
            if (block == null) return "0000"
            return block.rows.lastOrNull { it.totalWithoutRo.isNotBlank() }?.totalWithoutRo?.trim()
                ?: "0000"
        }
        if (col == "heading") return block?.heading?.takeIf { it.isNotBlank() }
        if (col == "note") return block?.note?.takeIf { it.isNotBlank() }
        if (block == null) return null

        val values = if (col.startsWith("custom:")) {
            val colId = col.removePrefix("custom:")
            block.rows.mapNotNull { row ->
                row.customValues.entries.firstOrNull { it.key.equals(colId, ignoreCase = true) }?.value?.trim()?.takeIf { it.isNotEmpty() }
            }
        } else {
            block.rows.mapNotNull { row ->
                when (col) {
                    "tripse" -> row.trip?.se
                    "triptak" -> row.trip?.tak
                    "tripdur" -> row.trip?.dur
                    "tripflag" -> row.trip?.flag
                    "bdse" -> row.bd?.se
                    "bdtak" -> row.bd?.tak
                    "bddur" -> row.bd?.dur
                    "bdreason" -> row.bd?.reason
                    "sdse" -> row.sd?.se
                    "sdtak" -> row.sd?.tak
                    "sddur" -> row.sd?.dur
                    "sdreason" -> row.sd?.reason
                    "rose" -> row.ro?.se
                    "rotak" -> row.ro?.tak
                    "rodur" -> row.ro?.dur
                    "rotype" -> row.ro?.type
                    "roreason" -> row.ro?.reason
                    else -> null
                }?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        if (values.isEmpty()) return null
        return when (pick) {
            TokenPick.LAST -> values.last()
            TokenPick.ALL_COMMA -> values.joinToString(", ")
            TokenPick.COUNT -> values.size.toString()
            else -> values.first()
        }
    }

    private fun filterOwnEvents(
        validEvents: List<ParsedValidEvent>,
        cbNo: String,
        types: List<String>
    ): List<ParsedValidEvent> {
        val typeFilter = types.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()
        val own = validEvents.filter { ev ->
            compareCb(ev.cbNo, cbNo) == 0 &&
                !(ev.customTypeCode == null && ev.normalizedType == EventTypeCode.JB)
        }
        val filtered = if (typeFilter.isEmpty()) {
            own
        } else {
            own.filter { ev ->
                val code = (ev.customTypeCode ?: ev.normalizedType.name).uppercase()
                code in typeFilter
            }
        }
        return sortEventsTimeOrder(filtered)
    }

    private fun evaluateEventValue(
        events: List<ParsedValidEvent>,
        col: String,
        pick: TokenPick,
        format: TokenFormat,
        context: TokenEvalContext? = null
    ): String? {
        val effectivePick = when (col) {
            "count" -> TokenPick.COUNT
            "duration" -> TokenPick.DURATION
            "timings" -> TokenPick.TIMINGS
            else -> pick
        }
        return when (effectivePick) {
            TokenPick.COUNT -> events.size.toString()
            TokenPick.DURATION -> {
                val mins = totalMinutes(mergeIntervals(events.map { Interval(it.seMin, it.takMin) }))
                val fmt = if (format == TokenFormat.RAW) TokenFormat.HHMM else format
                formatMinutes(mins, fmt)
            }
            TokenPick.TIMINGS -> {
                if (events.isEmpty()) return null
                events.joinToString(", ") { "${it.seHHMM} to ${it.takHHMM}" }
            }
            else -> {
                val values = events.mapNotNull { ev ->
                    when (col) {
                        "se" -> ev.seHHMM
                        "tak" -> ev.takHHMM
                        "flag" -> ev.flag
                        "type" -> ev.customTypeCode ?: ev.normalizedType.name
                        "side" -> ev.rawSide.ifBlank { ev.side.code }
                        "evreason", "reason" -> ev.reason
                        "cbno" -> ev.cbNo
                        "jackbuscb" -> ev.resolvedJbCb.orEmpty()
                        "evremark" -> context?.remarkForEvent(ev).orEmpty()
                        else -> ev.seHHMM
                    }.trim().takeIf { it.isNotEmpty() }
                }
                if (values.isEmpty()) return null
                when (effectivePick) {
                    TokenPick.LAST -> values.last()
                    TokenPick.ALL_COMMA -> values.joinToString(", ")
                    else -> values.first()
                }
            }
        }
    }

    private fun matchFeeder(rowIdentity: String, fallbackCb: String, feeders: List<FeederRow>): FeederRow? {
        val id = rowIdentity.trim()
        if (id.isNotEmpty()) {
            feeders.firstOrNull { it.id == id }?.let { return it }
        }
        val cb = fallbackCb.trim()
        if (cb.isNotEmpty()) {
            feeders.firstOrNull { compareCb(it.cbNo, cb) == 0 }?.let { return it }
        }
        return null
    }

    private fun resolveRowFeeder(rowFeederId: String?, rowCbNo: String?, feeders: List<FeederRow>): FeederRow? {
        if (!rowFeederId.isNullOrBlank()) {
            feeders.firstOrNull { it.id == rowFeederId }?.let { return it }
        }
        if (!rowCbNo.isNullOrBlank()) {
            feeders.firstOrNull { compareCb(it.cbNo, rowCbNo) == 0 }?.let { return it }
        }
        return null
    }

    private fun resolveFallback(
        spec: TokenSpec,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): Pair<String, Boolean> = when (spec.fallback) {
        TokenFallback.DASH -> "-" to false
        TokenFallback.BLANK -> "" to false
        TokenFallback.CUSTOM -> expandNestedTokens(spec.fallbackText, context, allTokensByKey, rowFeederId, rowCbNo, visiting) to false
        TokenFallback.REMOVE_LINE -> "" to true
    }

    private fun missing(
        token: CustomTokenConfig,
        spec: TokenSpec,
        label: String,
        reason: String,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>
    ): TokenEvalResult {
        val fb = resolveFallback(spec, context, allTokensByKey, rowFeederId, rowCbNo, visiting)
        return TokenEvalResult(
            token = token,
            status = TokenStatus.MISSING,
            displayValue = if (fb.second) "(line hategi)" else fb.first.ifEmpty { "(khali)" },
            resolvedValue = fb.first,
            reason = reason,
            shouldRemoveLine = fb.second,
            sourceLabel = label
        )
    }

    private fun broken(
        token: CustomTokenConfig,
        spec: TokenSpec,
        label: String,
        reason: String
    ): TokenEvalResult {
        val fb = when (spec.fallback) {
            TokenFallback.BLANK -> ""
            TokenFallback.CUSTOM -> spec.fallbackText
            TokenFallback.REMOVE_LINE -> ""
            TokenFallback.DASH -> "-"
        }
        return TokenEvalResult(
            token = token,
            status = TokenStatus.BROKEN,
            displayValue = "Broken",
            resolvedValue = fb,
            reason = reason,
            shouldRemoveLine = spec.fallback == TokenFallback.REMOVE_LINE,
            sourceLabel = label
        )
    }

    private fun expandNestedTokens(
        text: String,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        rowFeederId: String?,
        rowCbNo: String?,
        visiting: MutableSet<String>,
        onCycle: ((String) -> Unit)? = null
    ): String {
        if (text.isEmpty() || !text.contains('{')) return text
        return TOKEN_REF_REGEX.replace(text) { match ->
            val target = allTokensByKey[match.groupValues[1].lowercase()] ?: return@replace match.value
            val res = evaluateToken(target, context, allTokensByKey, rowFeederId, rowCbNo, visiting)
            if (res.status == TokenStatus.CYCLE) {
                onCycle?.invoke(res.reason)
            }
            res.resolvedValue
        }
    }

    fun isTimeColumn(source: String, col: String): Boolean {
        val s = source.uppercase()
        val c = col.lowercase()
        return when (s) {
            TokenSources.REGISTER -> c in setOf(
                "usefulsupply", "upyogi", "totalwithro", "totalwithoutro",
                "tripdur", "bddur", "sddur", "rodur",
                "tripse", "triptak", "bdse", "bdtak", "sdse", "sdtak", "rose", "rotak"
            )
            TokenSources.REPORT33 -> c == "actualsupply"
            TokenSources.EVENTS -> c == "duration" || c == "se" || c == "tak"
            else -> false
        }
    }

    fun formatValue(raw: String, format: TokenFormat): String {
        val trimmed = raw.trim()
        if (trimmed.equals("NIL", ignoreCase = true) || trimmed == "-" || trimmed.isEmpty()) return trimmed
        if (format == TokenFormat.RAW) return trimmed
        val match = HHMM_REGEX.matchEntire(trimmed) ?: return trimmed
        val hh = match.groupValues[1].toIntOrNull() ?: return trimmed
        val mm = match.groupValues[2].toIntOrNull() ?: return trimmed
        val mins = hh * 60 + mm
        return formatMinutes(mins, format)
    }

    fun formatActualSupply(raw: String, format: TokenFormat): String {
        val trimmed = raw.trim()
        if (format == TokenFormat.RAW || format == TokenFormat.DOT) return trimmed
        val parts = trimmed.split('.')
        val hh = parts.getOrNull(0)?.toIntOrNull() ?: return trimmed
        val mm = parts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toIntOrNull() ?: 0
        return formatMinutes(hh * 60 + mm, format)
    }

    fun formatMinutes(mins: Int, format: TokenFormat): String = when (format) {
        TokenFormat.HHMM, TokenFormat.RAW -> minutesToHHMM(mins)
        TokenFormat.DOT -> formatSupplyHoursDotMinutes(mins)
        TokenFormat.MINUTES -> "$mins minutes"
    }

    private fun parseDurationMinutes(raw: String, format: TokenFormat): Int? {
        val t = raw.trim()
        if (t.isEmpty() || t.equals("NIL", ignoreCase = true) || t == "-") return null
        if (t.endsWith("minutes", ignoreCase = true)) {
            return t.substringBefore(' ').trim().toIntOrNull()
        }
        if (format == TokenFormat.DOT && t.contains('.')) {
            val parts = t.split('.')
            val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val m = parts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toIntOrNull() ?: 0
            return h * 60 + m
        }
        val m = HHMM_REGEX.matchEntire(t) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        return h * 60 + min
    }

    /**
     * Replaces `{key}` references belonging to custom tokens in a template string.
     * Built-in placeholders not in [tokens] are left untouched.
     * Lines containing a token whose fallback is [TokenFallback.REMOVE_LINE] and value is missing/broken are removed.
     * Never writes an error message into the output.
     */
    fun interpolateWithTokens(
        template: String,
        tokens: List<CustomTokenConfig>,
        context: TokenEvalContext,
        rowFeederId: String? = null,
        rowCbNo: String? = null,
        builtInKeysLower: Set<String> = emptySet(),
        blockReasonOrRemarks: Boolean = false,
        rowFields: Map<String, String> = emptyMap()
    ): String {
        if (template.isEmpty() || tokens.isEmpty() || !template.contains('{')) return template
        val byKey = tokens.associateBy { it.key.lowercase() }
        val rowFieldsLower = if (rowFields.isNotEmpty()) {
            rowFields.entries.associate { (k, v) -> k.lowercase() to v }
        } else emptyMap()
        val lines = template.split('\n')
        val outLines = ArrayList<String>(lines.size)

        for (line in lines) {
            var removeThisLine = false
            // First resolve function-token calls like {short_name(feederName)} or {fmt("40 mva")}
            val withCalls = if (line.contains('(')) {
                TOKEN_CALL_REGEX.replace(line) { match ->
                    val rawKey = match.groupValues[1]
                    val tok = byKey[rawKey.lowercase()] ?: return@replace match.value
                    val scSpec = tok.scriptSpec ?: return@replace match.value
                    val rawArgs = splitCallArgs(match.groupValues[2])
                    val resolvedArgs = rawArgs.map { arg ->
                        val trimmed = arg.trim()
                        when {
                            (trimmed.startsWith('"') && trimmed.endsWith('"') && trimmed.length >= 2) ||
                                (trimmed.startsWith('\'') && trimmed.endsWith('\'') && trimmed.length >= 2) ->
                                trimmed.substring(1, trimmed.length - 1)
                            trimmed.toDoubleOrNull() != null -> trimmed
                            rowFieldsLower.containsKey(trimmed.lowercase()) ->
                                rowFieldsLower[trimmed.lowercase()].orEmpty()
                            byKey[trimmed.lowercase()] != null -> {
                                val argTok = byKey[trimmed.lowercase()]
                                if (argTok == null || argTok.scriptSpec?.params?.isNotEmpty() == true) trimmed
                                else evaluateToken(argTok, context, byKey, rowFeederId, rowCbNo, HashSet()).resolvedValue
                            }
                            else -> trimmed
                        }
                    }
                    val run = PythonMiniScriptEngine.evaluate(
                        spec = scSpec,
                        context = context,
                        allTokensByKey = byKey,
                        callArgs = resolvedArgs,
                        visiting = HashSet(),
                        selfKeyLower = tok.key.lowercase()
                    )
                    if (run.ok) run.output else ""
                }
            } else line

            val replaced = TOKEN_REF_REGEX.replace(withCalls) { match ->
                val rawKey = match.groupValues[1]
                val keyLower = rawKey.lowercase()
                if (keyLower in builtInKeysLower) return@replace match.value
                val tok = byKey[keyLower] ?: return@replace match.value
                if (blockReasonOrRemarks && isReasonOrRemarksToken(tok)) return@replace ""
                val res = evaluateToken(tok, context, byKey, rowFeederId, rowCbNo, HashSet())
                if (res.shouldRemoveLine) {
                    removeThisLine = true
                    ""
                } else {
                    res.resolvedValue
                }
            }
            if (!removeThisLine) {
                outLines.add(replaced)
            }
        }
        return outLines.joinToString("\n")
    }

    private fun splitCallArgs(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val out = ArrayList<String>()
        val buf = StringBuilder()
        var inQuote: Char? = null
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (inQuote != null) {
                if (c == '\\' && i + 1 < raw.length) {
                    buf.append(raw[i + 1]); i += 2; continue
                }
                if (c == inQuote) inQuote = null
                buf.append(c)
            } else {
                when (c) {
                    '\'', '"' -> { inQuote = c; buf.append(c) }
                    ',' -> { out.add(buf.toString().trim()); buf.setLength(0) }
                    else -> buf.append(c)
                }
            }
            i++
        }
        if (buf.isNotEmpty()) out.add(buf.toString().trim())
        return out
    }

    /**
     * Evaluates Excel extra cell mappings (`cell -> expression`, e.g., `D7 -> {upyogi_civil_line}`).
     * Returns only cells that resolved cleanly (broken/missing-blank cells are skipped so Excel leaves them untouched).
     */
    fun resolveExcelTokenCells(
        cellTokenMappings: Map<String, String>,
        tokens: List<CustomTokenConfig>,
        context: TokenEvalContext
    ): Map<String, String> {
        if (cellTokenMappings.isEmpty()) return emptyMap()
        val byKey = tokens.associateBy { it.key.lowercase() }
        val out = LinkedHashMap<String, String>()
        for ((cell, expr) in cellTokenMappings) {
            val cleanCell = cell.trim().uppercase()
            val cleanExpr = expr.trim()
            if (cleanCell.isEmpty() || cleanExpr.isEmpty()) continue
            val refs = extractTokenKeys(cleanExpr)
            if (refs.isEmpty()) {
                out[cleanCell] = cleanExpr
                continue
            }
            var hasBrokenOrRemove = false
            val resolved = TOKEN_REF_REGEX.replace(cleanExpr) { match ->
                val tok = byKey[match.groupValues[1].lowercase()]
                if (tok == null) {
                    hasBrokenOrRemove = true
                    return@replace ""
                }
                val res = evaluateToken(tok, context, byKey, null, null, HashSet())
                if (res.status == TokenStatus.BROKEN || res.status == TokenStatus.CYCLE || res.status == TokenStatus.MODE_E || res.shouldRemoveLine) {
                    hasBrokenOrRemove = true
                    ""
                } else {
                    res.resolvedValue
                }
            }
            if (!hasBrokenOrRemove) {
                out[cleanCell] = resolved
            }
        }
        return out
    }

    /**
     * Pre-export check: collects warnings for broken/missing/cycle/mode-E tokens used in the given texts,
     * plus invalid event rows (`Check errors`).
     */
    fun validateBeforeExport(
        textsToScan: List<String>,
        tokens: List<CustomTokenConfig>,
        context: TokenEvalContext,
        builtInKeysLower: Set<String> = emptySet()
    ): List<TokenIssue> {
        val issues = ArrayList<TokenIssue>()
        if (context.errorCount > 0) {
            issues.add(
                TokenIssue(
                    key = "Check errors",
                    message = "${context.errorCount} galat event entry chhodi gayi hai (report me shamil nahi hogi)."
                )
            )
        }
        val usedKeys = LinkedHashSet<String>()
        for (txt in textsToScan) {
            for (k in extractTokenKeys(txt)) {
                if (k.lowercase() !in builtInKeysLower) usedKeys.add(k)
            }
        }
        val byKey = tokens.associateBy { it.key.lowercase() }
        for (k in usedKeys) {
            val tok = byKey[k.lowercase()]
            if (tok == null) {
                issues.add(TokenIssue(k, "{$k} token nahi mila (delete ho chuka hai)."))
                continue
            }
            val scSpec = tok.scriptSpec
            if (scSpec != null && scSpec.params.isNotEmpty()) {
                val synErr = PythonMiniScriptEngine.validateSyntax(scSpec.code)
                if (synErr != null) {
                    issues.add(TokenIssue(k, "{$k}: Script syntax error — $synErr"))
                }
                continue
            }
            val res = evaluateToken(tok, context, byKey, null, null, HashSet())
            when (res.status) {
                TokenStatus.BROKEN -> issues.add(TokenIssue(k, "{$k}: ${res.reason.ifBlank { "Broken token" }}"))
                TokenStatus.CYCLE -> issues.add(TokenIssue(k, "{$k}: ${res.reason.ifBlank { "Circular reference" }}"))
                TokenStatus.MODE_E -> issues.add(TokenIssue(k, "{$k}: R mode on karein"))
                TokenStatus.MISSING -> {
                    if (tok.spec?.scope != TokenScope.ROW && res.reason.isNotBlank()) {
                        issues.add(TokenIssue(k, "{$k}: ${res.reason}"))
                    }
                }
                TokenStatus.OK -> Unit
            }
        }
        return issues
    }
}
