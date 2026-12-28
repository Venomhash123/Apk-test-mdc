package com.example.core.engine

import com.example.core.model.Report33Row
import com.example.core.model.TextTemplateBlock
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TextTemplateSection

private val REPLACE_EXPR_REGEX = Regex("\\{=\\s*REPLACE\\s*\\(([\\s\\S]*?)\\)\\s*\\}", RegexOption.IGNORE_CASE)
private val SIMPLE_TOKEN_REGEX = Regex("\\{([A-Za-z_][A-Za-z0-9_]*)\\}")

val TEXT_BUILT_IN_KEYS = setOf(
    "rowindex", "date", "totalrows", "mode", "validcount", "errorcount", "historycount",
    "cbno", "substation", "feederdisplay", "scheduledsupply", "actualsupply",
    "compensated", "reason", "remarks",
    "regcbno", "feedername", "heading", "note", "tripse", "triptak", "tripdur", "tripflag",
    "bdse", "bdtak", "bddur", "bdreason", "sdse", "sdtak", "sddur", "sdreason",
    "rose", "rotak", "rodur", "rotype", "roreason", "totalwithro", "totalwithoutro", "usefulsupply",
    "evcbno", "se", "flag", "tak", "type", "side", "evreason", "jackbuscb", "dur",
    "fdcbno", "kv", "name", "hidein33kv", "isjackbus",
    "inputkey", "inputlabel", "inputvalue", "inputunit",
    "tokenkey", "tokenlabel", "tokenvalue", "tokensource",
    "evremark", "fdremark", "allremarks", "kv132remarks", "kv33remarks", "otherkvremarks"
)

val TEXT_ROOT_META_KEYS = setOf(
    "date", "totalrows", "mode", "validcount", "errorcount", "historycount",
    "allremarks", "kv132remarks", "kv33remarks", "otherkvremarks"
)

val ROW_FILTER_OPS: List<Pair<String, String>> = listOf(
    "" to "None / Sabhi",
    "eq" to "=",
    "neq" to "!=",
    "gt" to ">",
    "gte" to ">=",
    "lt" to "<",
    "lte" to "<=",
    "between" to "between",
    "not_between" to "not between",
    "contains" to "contains",
    "not_contains" to "not contains",
    "starts_with" to "starts with",
    "ends_with" to "ends with",
    "in_list" to "in list",
    "not_in_list" to "not in list",
    "regex" to "regex",
    "empty" to "empty",
    "not_empty" to "not empty",
    "is_zero" to "0 / NIL",
    "not_zero" to "not 0 / NIL",
    "is_number" to "is number",
    "not_number" to "not number"
)

fun matchesSkipRowCondition(
    fields: Map<String, String>,
    skipField: String,
    skipOp: String,
    skipValue: String
): Boolean {
    val fieldKey = skipField.trim()
    val op = skipOp.trim().lowercase()
    if (fieldKey.isEmpty() || op.isEmpty()) return false
    val rawVal = fields.entries.firstOrNull { it.key.equals(fieldKey, ignoreCase = true) }?.value.orEmpty().trim()
    val target = skipValue.trim()
    val isZeroLike = rawVal.isEmpty() ||
        rawVal.equals("0", true) ||
        rawVal.equals("0.0", true) ||
        rawVal.equals("0000", true) ||
        rawVal.equals("nil", true) ||
        rawVal == "-" ||
        rawVal.equals("free", true)

    fun parseRange(spec: String): Pair<Double, Double>? {
        val parts = if (spec.contains("..")) spec.split("..") else spec.split(",")
        if (parts.size < 2) return null
        val a = parseComparableNumber(parts[0]) ?: return null
        val b = parseComparableNumber(parts[1]) ?: return null
        return minOf(a, b) to maxOf(a, b)
    }

    return when (op) {
        "empty" -> rawVal.isEmpty()
        "not_empty", "notempty" -> rawVal.isNotEmpty()
        "is_zero", "zero_or_nil" -> isZeroLike
        "not_zero", "nonzero" -> !isZeroLike
        "is_number" -> parseComparableNumber(rawVal) != null
        "not_number" -> rawVal.isNotEmpty() && parseComparableNumber(rawVal) == null
        "eq", "=", "==" -> rawVal.equals(target, ignoreCase = true)
        "neq", "!=", "<>" -> !rawVal.equals(target, ignoreCase = true)
        "gt", ">" -> {
            val a = parseComparableNumber(rawVal) ?: return false
            val b = parseComparableNumber(target) ?: return false
            a > b
        }
        "gte", ">=" -> {
            val a = parseComparableNumber(rawVal) ?: return false
            val b = parseComparableNumber(target) ?: return false
            a >= b
        }
        "lt", "<" -> {
            val a = parseComparableNumber(rawVal) ?: return false
            val b = parseComparableNumber(target) ?: return false
            a < b
        }
        "lte", "<=" -> {
            val a = parseComparableNumber(rawVal) ?: return false
            val b = parseComparableNumber(target) ?: return false
            a <= b
        }
        "between" -> {
            val a = parseComparableNumber(rawVal) ?: return false
            val (lo, hi) = parseRange(target) ?: return false
            a in lo..hi
        }
        "not_between" -> {
            val a = parseComparableNumber(rawVal) ?: return false
            val (lo, hi) = parseRange(target) ?: return false
            a !in lo..hi
        }
        "contains" -> target.isNotEmpty() && rawVal.contains(target, ignoreCase = true)
        "not_contains" -> target.isEmpty() || !rawVal.contains(target, ignoreCase = true)
        "starts_with" -> target.isNotEmpty() && rawVal.startsWith(target, ignoreCase = true)
        "ends_with" -> target.isNotEmpty() && rawVal.endsWith(target, ignoreCase = true)
        "in_list" -> target.split(",").map { it.trim() }.filter { it.isNotEmpty() }.any { rawVal.equals(it, ignoreCase = true) }
        "not_in_list" -> target.split(",").map { it.trim() }.filter { it.isNotEmpty() }.none { rawVal.equals(it, ignoreCase = true) }
        "regex" -> target.isNotEmpty() && runCatching {
            Regex(target, RegexOption.IGNORE_CASE).containsMatchIn(rawVal)
        }.getOrDefault(false)
        else -> false
    }
}

fun rowFilterOpNeedsValue(op: String): Boolean {
    val clean = op.trim().lowercase()
    return clean.isNotEmpty() && clean !in setOf(
        "empty", "not_empty", "notempty", "is_zero", "zero_or_nil",
        "not_zero", "nonzero", "is_number", "not_number"
    )
}

private fun parseComparableNumber(raw: String): Double? {
    val t = raw.trim()
    if (t.isEmpty()) return null
    t.toDoubleOrNull()?.let { return it }
    if (t.length == 4 && t.all { it.isDigit() }) {
        val hh = t.substring(0, 2).toIntOrNull() ?: return null
        val mm = t.substring(2, 4).toIntOrNull() ?: return null
        return (hh * 60 + mm).toDouble()
    }
    return null
}

private fun sanitizeColumnKeyForText(raw: String): String =
    raw.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_')

internal fun buildReport33RowMap(row: Report33Row): LinkedHashMap<String, String> {
    val m = LinkedHashMap<String, String>()
    m["cbNo"] = row.cbNo
    m["substation"] = row.substation
    m["feederDisplay"] = row.feederDisplay
    m["scheduledSupply"] = row.scheduledSupply
    m["actualSupply"] = row.actualSupply
    m["compensated"] = row.compensated
    m["reason"] = row.reason
    m["remarks"] = row.remarks
    row.customValues.forEach { (k, v) -> m[k] = v }
    return m
}

internal fun buildRegisterBlockRowMaps(
    block: com.example.core.model.RegisterBlock
): List<Pair<String?, LinkedHashMap<String, String>>> = block.rows.map { row ->
    val m = LinkedHashMap<String, String>()
    m["regCbNo"] = block.cbNo
    m["feederName"] = block.feederName
    m["heading"] = block.heading
    m["note"] = block.note
    m["tripSe"] = row.trip?.se.orEmpty()
    m["tripTak"] = row.trip?.tak.orEmpty()
    m["tripDur"] = row.trip?.dur.orEmpty()
    m["tripFlag"] = row.trip?.flag.orEmpty()
    m["bdSe"] = row.bd?.se.orEmpty()
    m["bdTak"] = row.bd?.tak.orEmpty()
    m["bdDur"] = row.bd?.dur.orEmpty()
    m["bdReason"] = row.bd?.reason.orEmpty()
    m["sdSe"] = row.sd?.se.orEmpty()
    m["sdTak"] = row.sd?.tak.orEmpty()
    m["sdDur"] = row.sd?.dur.orEmpty()
    m["sdReason"] = row.sd?.reason.orEmpty()
    m["roSe"] = row.ro?.se.orEmpty()
    m["roTak"] = row.ro?.tak.orEmpty()
    m["roDur"] = row.ro?.dur.orEmpty()
    m["roType"] = row.ro?.type.orEmpty()
    m["roReason"] = row.ro?.reason.orEmpty()
    m["totalWithRo"] = row.totalWithRo
    m["totalWithoutRo"] = row.totalWithoutRo
    m["usefulSupply"] = row.usefulSupply
    row.customValues.forEach { (k, v) -> m[k] = v }
    block.cbNo to m
}

internal fun buildEventRowMap(
    ev: com.example.core.model.ParsedValidEvent,
    context: TokenEvalContext? = null
): LinkedHashMap<String, String> {
    val m = LinkedHashMap<String, String>()
    m["evCbNo"] = ev.cbNo
    m["se"] = ev.seHHMM
    m["flag"] = ev.flag
    m["tak"] = ev.takHHMM
    m["type"] = ev.customTypeCode ?: ev.normalizedType.name
    m["side"] = if (ev.side != com.example.core.model.SideCode.NONE) ev.side.code else ev.rawSide
    m["evReason"] = ev.reason
    m["jackBusCb"] = ev.resolvedJbCb.orEmpty()
    m["dur"] = minutesToHHMM((ev.takMin - ev.seMin).coerceAtLeast(0))
    m["evRemark"] = context?.remarkForEvent(ev).orEmpty()
    return m
}

internal fun buildFeederRowMap(
    fd: com.example.core.model.FeederRow,
    context: TokenEvalContext? = null
): LinkedHashMap<String, String> {
    val m = LinkedHashMap<String, String>()
    m["fdCbNo"] = fd.cbNo
    m["kv"] = fd.kv
    m["name"] = fd.name
    m["hideIn33kV"] = fd.hideIn33kV
    m["isJackBus"] = fd.isJackBus
    m["fdRemark"] = context?.remarkForCb(fd.cbNo).orEmpty()
    fd.customValues.forEach { (k, v) -> m[k] = v }
    return m
}

internal fun buildMetaMap(date: String, context: TokenEvalContext, totalRows: Int): LinkedHashMap<String, String> {
    val summary = context.universalSummaryTokens
    return linkedMapOf(
        "date" to date,
        "totalRows" to totalRows.toString(),
        "mode" to context.mode,
        "validCount" to context.validCount.toString(),
        "errorCount" to context.errorCount.toString(),
        "historyCount" to context.historyCount.toString(),
        "allRemarks" to summary["allRemarks"].orEmpty(),
        "kv132Remarks" to summary["kv132Remarks"].orEmpty(),
        "kv33Remarks" to summary["kv33Remarks"].orEmpty(),
        "otherKvRemarks" to summary["otherKvRemarks"].orEmpty()
    )
}

internal fun buildCustomTabRowMaps(
    tabId: String,
    context: TokenEvalContext,
    customTokens: List<com.example.core.model.CustomTokenConfig>
): List<Pair<String?, LinkedHashMap<String, String>>> {
    val tab = context.customTabs.firstOrNull { it.id.equals(tabId, ignoreCase = true) } ?: return emptyList()
    val rawRows = context.customTabData.entries.firstOrNull { it.key.equals(tab.id, ignoreCase = true) }?.value.orEmpty()
    val evaluated = CustomTabEngine.evaluateTabRows(tab, rawRows, customTokens, null)
        .filter { !it.row.isBlank() }
    val cbCol = tab.columns.firstOrNull {
        it.id.equals("cb", true) || it.id.equals("cbno", true) ||
            it.label.contains("cb", ignoreCase = true)
    }
    return evaluated.map { ev ->
        val m = LinkedHashMap<String, String>()
        for (col in tab.columns) {
            val v = ev.displayCells[col.id].orEmpty()
            m[col.id] = v
            val safeLabel = sanitizeColumnKeyForText(col.label)
            if (safeLabel.isNotEmpty() && !m.containsKey(safeLabel)) {
                m[safeLabel] = v
            }
        }
        val rowCb = cbCol?.let { ev.displayCells[it.id]?.trim()?.takeIf { s -> s.isNotEmpty() } }
        rowCb to m
    }
}

private fun mergeSecondaryFields(
    target: LinkedHashMap<String, String>,
    secondary: Map<String, String>,
    overwriteExisting: Boolean = false
) {
    for ((k, v) in secondary) {
        if (overwriteExisting || !target.containsKey(k) || target[k].isNullOrBlank()) {
            target[k] = v
        }
    }
}

private fun collapseMultiRowMaps(maps: List<Map<String, String>>): LinkedHashMap<String, String> {
    val out = LinkedHashMap<String, String>()
    if (maps.isEmpty()) return out
    val allKeys = LinkedHashSet<String>()
    maps.forEach { allKeys.addAll(it.keys) }
    for (k in allKeys) {
        val vals = maps.mapNotNull { it[k]?.trim()?.takeIf { s -> s.isNotEmpty() } }.distinct()
        out[k] = when {
            vals.isEmpty() -> ""
            vals.size == 1 -> vals.first()
            else -> vals.joinToString(", ")
        }
    }
    return out
}

fun generateSimpleTextReport(
    template: TextTemplateConfig,
    date: String,
    context: TokenEvalContext?,
    customTokens: List<com.example.core.model.CustomTokenConfig> = emptyList(),
    fallbackTotalRows: Int = context?.report33Rows?.size ?: 0
): String {
    val rootFields = if (context != null) {
        buildMetaMap(date, context, fallbackTotalRows)
    } else {
        mapOf(
            "date" to date,
            "totalRows" to fallbackTotalRows.toString()
        )
    }

    fun renderBlock(raw: String): String {
        if (raw.isBlank()) return ""
        val withTokens = if (context != null && customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = raw,
                tokens = customTokens,
                context = context,
                rowCbNo = null,
                builtInKeysLower = TEXT_ROOT_META_KEYS,
                rowFields = emptyMap()
            )
        } else raw
        return interpolateTemplate(withTokens, rootFields).trim()
    }

    val parts = ArrayList<String>(3)
    renderBlock(template.headerTemplate).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
    renderBlock(template.simpleTextTemplate).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
    renderBlock(template.footerTemplate).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
    return parts.joinToString("\n").trim()
}

private fun enrichRowsWithSecondarySources(
    rowMaps: List<Pair<String?, LinkedHashMap<String, String>>>,
    secondarySources: List<String>,
    date: String,
    context: TokenEvalContext,
    customTokens: List<com.example.core.model.CustomTokenConfig>
) {
    if (secondarySources.isEmpty() || rowMaps.isEmpty()) return
    val regByCb = if (secondarySources.any { it.equals("register", true) }) {
        context.registerBlocks.flatMap { buildRegisterBlockRowMaps(it) }
    } else emptyList()
    val evByCb = if (secondarySources.any { it.equals("events", true) }) {
        context.parsedValidEvents.map { it.cbNo to buildEventRowMap(it, context = context) }
    } else emptyList()
    val fdList = if (secondarySources.any { it.equals("feeders", true) }) {
        context.feeders.filter { it.cbNo.isNotBlank() }
    } else emptyList()
    val tabCache = LinkedHashMap<String, List<Pair<String?, LinkedHashMap<String, String>>>>()
    for (sec in secondarySources) {
        if (sec.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true)) {
            val tabId = sec.substring(CustomTabEngine.SOURCE_PREFIX.length)
            tabCache[sec.lowercase()] = buildCustomTabRowMaps(tabId, context, customTokens)
        }
    }
    val manualTokenMap = if (secondarySources.any { it.equals("inputs", true) }) {
        customTokens.filter { it.manualSpec != null }.associate { tok ->
            tok.key to tok.value.trim().ifBlank { tok.manualSpec?.defaultValue.orEmpty().trim() }
        }
    } else emptyMap()
    val customEvalMap = if (secondarySources.any { it.equals("tokens", true) }) {
        TokenEngine.evaluateAllTokens(customTokens.filter { it.manualSpec == null }, context)
    } else emptyMap()

    for ((idx, pair) in rowMaps.withIndex()) {
        val (cbNo, target) = pair
        for (sec in secondarySources) {
            val secLow = sec.lowercase()
            when {
                secLow == "report33" -> {
                    val match = if (!cbNo.isNullOrBlank()) {
                        context.report33Rows.firstOrNull { compareCb(it.cbNo, cbNo) == 0 }
                    } else context.report33Rows.getOrNull(idx)
                    if (match != null) mergeSecondaryFields(target, buildReport33RowMap(match))
                }
                secLow == "register" -> {
                    val matches = if (!cbNo.isNullOrBlank()) {
                        regByCb.filter { (regCb, _) -> regCb != null && compareCb(regCb, cbNo) == 0 }.map { it.second }
                    } else regByCb.getOrNull(idx)?.second?.let { listOf(it) } ?: emptyList()
                    if (matches.isNotEmpty()) mergeSecondaryFields(target, collapseMultiRowMaps(matches))
                }
                secLow == "events" -> {
                    val matches = if (!cbNo.isNullOrBlank()) {
                        evByCb.filter { (evCb, _) -> compareCb(evCb, cbNo) == 0 }.map { it.second }
                    } else evByCb.getOrNull(idx)?.second?.let { listOf(it) } ?: emptyList()
                    if (matches.isNotEmpty()) mergeSecondaryFields(target, collapseMultiRowMaps(matches))
                }
                secLow == "feeders" -> {
                    val match = if (!cbNo.isNullOrBlank()) {
                        fdList.firstOrNull { compareCb(it.cbNo, cbNo) == 0 }
                    } else fdList.getOrNull(idx)
                    if (match != null) mergeSecondaryFields(target, buildFeederRowMap(match, context = context))
                }
                secLow == "meta" -> mergeSecondaryFields(target, buildMetaMap(date, context, rowMaps.size))
                secLow == "inputs" -> mergeSecondaryFields(target, manualTokenMap)
                secLow == "tokens" -> {
                    for ((k, res) in customEvalMap) {
                        if (!target.containsKey(res.token.key)) {
                            target[res.token.key] = res.resolvedValue
                        }
                        if (!target.containsKey(k)) {
                            target[k] = res.resolvedValue
                        }
                    }
                }
                secLow.startsWith(CustomTabEngine.SOURCE_PREFIX.lowercase()) -> {
                    val rows = tabCache[secLow].orEmpty()
                    val match = if (!cbNo.isNullOrBlank()) {
                        rows.firstOrNull { it.first != null && compareCb(it.first!!, cbNo) == 0 }?.second
                            ?: rows.getOrNull(idx)?.second
                    } else {
                        rows.getOrNull(idx)?.second
                    }
                    if (match != null) mergeSecondaryFields(target, match)
                }
            }
        }
    }
}

private fun renderTextTemplateBlocks(
    blocks: List<TextTemplateBlock>,
    date: String,
    context: TokenEvalContext?,
    customTokens: List<com.example.core.model.CustomTokenConfig>,
    fallbackReport33Rows: List<Report33Row> = emptyList()
): String {
    val effectiveDate = date.ifBlank { context?.date.orEmpty() }
    val fallbackTotal = context?.report33Rows?.size ?: fallbackReport33Rows.size
    val rootFields = if (context != null) {
        buildMetaMap(effectiveDate, context, fallbackTotal)
    } else {
        mapOf(
            "date" to effectiveDate,
            "totalRows" to fallbackTotal.toString()
        )
    }

    fun renderFixedText(raw: String): String {
        if (raw.isBlank()) return ""
        val withTokens = if (context != null && customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = raw,
                tokens = customTokens,
                context = context,
                rowCbNo = null,
                builtInKeysLower = TEXT_ROOT_META_KEYS,
                rowFields = emptyMap()
            )
        } else raw
        return interpolateTemplate(withTokens, rootFields).trim()
    }

    val parts = ArrayList<String>(blocks.size)
    for (block in blocks) {
        if (block.isSimple()) {
            renderFixedText(block.text).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        } else {
            if (block.itemTemplate.isBlank()) continue
            val effSources = block.effectiveSources()
            val primaryRaw = effSources.first()
            val secondarySources = effSources.drop(1).map { it.trim() }
            val rowMaps: List<Pair<String?, LinkedHashMap<String, String>>> = if (context != null) {
                loadPrimaryRowMaps(primaryRaw, effectiveDate, context, customTokens)
            } else {
                val pLow = primaryRaw.trim().lowercase()
                if (pLow.isEmpty() || pLow == "report33") {
                    fallbackReport33Rows.map { row -> row.cbNo to buildReport33RowMap(row) }
                } else emptyList()
            }
            if (context != null && secondarySources.isNotEmpty() && rowMaps.isNotEmpty()) {
                enrichRowsWithSecondarySources(rowMaps, secondarySources, effectiveDate, context, customTokens)
            }
            if (rowMaps.isEmpty()) continue
            val builtInLower = TEXT_BUILT_IN_KEYS +
                rowMaps.flatMap { it.second.keys.map { k -> k.lowercase() } }

            val renderedItems = ArrayList<String>(rowMaps.size)
            for ((index, pair) in rowMaps.withIndex()) {
                val (cbNo, rowFields) = pair
                val fields = LinkedHashMap<String, String>(rowFields.size + rootFields.size + 1)
                fields["rowIndex"] = (index + 1).toString()
                fields.putAll(rootFields)
                fields.putAll(rowFields)
                if (secondarySources.isNotEmpty()) {
                    val presentLow = fields.keys.map { it.lowercase() }.toSet()
                    for (k in builtInLower) {
                        if (k !in presentLow) fields[k] = ""
                    }
                }
                if (block.filterField.isNotBlank() && block.filterOp.isNotBlank()) {
                    if (!matchesSkipRowCondition(fields, block.filterField, block.filterOp, block.filterValue)) {
                        continue
                    }
                }
                if (matchesSkipRowCondition(fields, block.skipField, block.skipOp, block.skipValue)) {
                    continue
                }
                val itemTpl = if (context != null && customTokens.isNotEmpty()) {
                    TokenEngine.interpolateWithTokens(
                        template = block.itemTemplate,
                        tokens = customTokens,
                        context = context,
                        rowCbNo = cbNo,
                        builtInKeysLower = builtInLower,
                        rowFields = fields
                    )
                } else {
                    block.itemTemplate
                }
                val rendered = interpolateTemplate(itemTpl, fields)
                if (rendered.trim().isNotEmpty()) renderedItems.add(rendered)
            }
            if (renderedItems.isEmpty()) continue
            val sep = if (block.itemSeparator.isEmpty()) "\n" else block.itemSeparator.replace("\\n", "\n")
            val body = renderedItems.joinToString(sep)
            val title = renderFixedText(block.title)
            parts.add(if (title.isNotEmpty()) "$title\n$body" else body)
        }
    }
    return parts.joinToString("\n").trim()
}

fun generateTextReportForSource(
    template: TextTemplateConfig,
    date: String,
    context: TokenEvalContext,
    customTokens: List<com.example.core.model.CustomTokenConfig> = emptyList()
): String {
    if (template.blocks.isNotEmpty()) {
        return renderTextTemplateBlocks(
            blocks = template.blocks,
            date = date,
            context = context,
            customTokens = customTokens,
            fallbackReport33Rows = context.report33Rows
        )
    }
    if (template.isSimpleMode()) {
        return generateSimpleTextReport(template, date, context, customTokens, context.report33Rows.size)
    }
    val effectiveSources = template.effectiveSources()
    val primaryRaw = effectiveSources.first().trim().lowercase()
    val secondarySources = effectiveSources.drop(1).map { it.trim() }
    val rowMaps: List<Pair<String?, LinkedHashMap<String, String>>> = when {
        primaryRaw.isEmpty() || primaryRaw == "report33" ->
            context.report33Rows.map { row -> row.cbNo to buildReport33RowMap(row) }
        primaryRaw == "register" -> buildList {
            for (block in context.registerBlocks) {
                addAll(buildRegisterBlockRowMaps(block))
            }
        }
        primaryRaw == "events" -> context.parsedValidEvents.map { ev ->
            ev.cbNo to buildEventRowMap(ev, context = context)
        }
        primaryRaw == "feeders" -> context.feeders.filter { it.cbNo.isNotBlank() }.map { fd ->
            fd.cbNo to buildFeederRowMap(fd, context = context)
        }
        primaryRaw == "meta" -> listOf(null to buildMetaMap(date, context, context.report33Rows.size))
        primaryRaw == "inputs" -> customTokens.filter { it.manualSpec != null }.map { tok ->
            val v = tok.value.trim().ifBlank { tok.manualSpec?.defaultValue.orEmpty().trim() }
            null to linkedMapOf(
                "inputKey" to tok.key,
                "inputLabel" to tok.description.ifBlank { tok.key },
                "inputValue" to v,
                "inputUnit" to tok.manualSpec?.unit.orEmpty(),
                tok.key to v
            )
        }
        primaryRaw == "tokens" -> {
            val evals = TokenEngine.evaluateAllTokens(customTokens, context)
            customTokens.filter { it.manualSpec == null }.map { tok ->
                val res = evals[tok.key.lowercase()]
                null to linkedMapOf(
                    "tokenKey" to tok.key,
                    "tokenLabel" to tok.description.ifBlank { tok.key },
                    "tokenValue" to (res?.resolvedValue ?: tok.value),
                    "tokenSource" to (res?.sourceLabel ?: ""),
                    tok.key to (res?.resolvedValue ?: tok.value)
                )
            }
        }
        primaryRaw.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true) -> {
            val tabId = effectiveSources.first().trim().substring(CustomTabEngine.SOURCE_PREFIX.length)
            buildCustomTabRowMaps(tabId, context, customTokens)
        }
        else -> context.report33Rows.map { row -> row.cbNo to buildReport33RowMap(row) }
    }

    // Enrich each row with secondary selected sources (joined by CB number or row index)
    enrichRowsWithSecondarySources(rowMaps, secondarySources, date, context, customTokens)

    val builtInLower = TEXT_BUILT_IN_KEYS +
        rowMaps.flatMap { it.second.keys.map { k -> k.lowercase() } }
    val rootFields = buildMetaMap(date, context, rowMaps.size)

    val lines = ArrayList<String>()
    val headerTpl = if (customTokens.isNotEmpty()) {
        TokenEngine.interpolateWithTokens(template.headerTemplate, customTokens, context, builtInKeysLower = builtInLower)
    } else template.headerTemplate
    val header = interpolateTemplate(headerTpl, rootFields).trim()
    if (header.isNotEmpty()) lines.add(header)

    val renderedItems = ArrayList<String>(rowMaps.size)
    for ((index, pair) in rowMaps.withIndex()) {
        val (cbNo, rowFields) = pair
        val fields = LinkedHashMap<String, String>(rowFields.size + rootFields.size + 1)
        fields["rowIndex"] = (index + 1).toString()
        fields.putAll(rootFields)
        fields.putAll(rowFields)
        if (secondarySources.isNotEmpty()) {
            val presentLow = fields.keys.map { it.lowercase() }.toSet()
            for (k in builtInLower) {
                if (k !in presentLow) fields[k] = ""
            }
        }

        if (matchesSkipRowCondition(fields, template.skipField, template.skipOp, template.skipValue)) {
            continue
        }

        val itemTpl = if (customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = template.itemTemplate,
                tokens = customTokens,
                context = context,
                rowCbNo = cbNo,
                builtInKeysLower = builtInLower,
                rowFields = fields
            )
        } else {
            template.itemTemplate
        }
        val rendered = interpolateTemplate(itemTpl, fields)
        if (rendered.trim().isNotEmpty()) renderedItems.add(rendered)
    }

    if (renderedItems.isNotEmpty()) {
        val sep = if (template.itemSeparator.isEmpty()) "\n" else template.itemSeparator.replace("\\n", "\n")
        lines.add(renderedItems.joinToString(sep))
    }

    for (section in template.extraSections) {
        val secBlock = renderTextSectionBlock(section, date, context, customTokens, rootFields)
        if (secBlock.isNotEmpty()) lines.add(secBlock)
    }

    val footerTpl = if (customTokens.isNotEmpty()) {
        TokenEngine.interpolateWithTokens(template.footerTemplate, customTokens, context, builtInKeysLower = builtInLower)
    } else template.footerTemplate
    val footer = interpolateTemplate(footerTpl, rootFields).trim()
    if (footer.isNotEmpty()) lines.add(footer)

    return lines.joinToString("\n").trim()
}

private fun loadPrimaryRowMaps(
    sourceRaw: String,
    date: String,
    context: TokenEvalContext,
    customTokens: List<com.example.core.model.CustomTokenConfig>
): List<Pair<String?, LinkedHashMap<String, String>>> {
    val clean = sourceRaw.trim()
    val low = clean.lowercase()
    return when {
        low.isEmpty() || low == "report33" ->
            context.report33Rows.map { row -> row.cbNo to buildReport33RowMap(row) }
        low == "register" -> buildList {
            for (block in context.registerBlocks) {
                addAll(buildRegisterBlockRowMaps(block))
            }
        }
        low == "events" -> context.parsedValidEvents.map { ev ->
            ev.cbNo to buildEventRowMap(ev, context = context)
        }
        low == "feeders" -> context.feeders.filter { it.cbNo.isNotBlank() }.map { fd ->
            fd.cbNo to buildFeederRowMap(fd, context = context)
        }
        low == "meta" -> listOf(null to buildMetaMap(date, context, context.report33Rows.size))
        low == "inputs" -> customTokens.filter { it.manualSpec != null }.map { tok ->
            val v = tok.value.trim().ifBlank { tok.manualSpec?.defaultValue.orEmpty().trim() }
            null to linkedMapOf(
                "inputKey" to tok.key,
                "inputLabel" to tok.description.ifBlank { tok.key },
                "inputValue" to v,
                "inputUnit" to tok.manualSpec?.unit.orEmpty(),
                tok.key to v
            )
        }
        low == "tokens" -> {
            val evals = TokenEngine.evaluateAllTokens(customTokens, context)
            customTokens.filter { it.manualSpec == null }.map { tok ->
                val res = evals[tok.key.lowercase()]
                null to linkedMapOf(
                    "tokenKey" to tok.key,
                    "tokenLabel" to tok.description.ifBlank { tok.key },
                    "tokenValue" to (res?.resolvedValue ?: tok.value),
                    "tokenSource" to (res?.sourceLabel ?: ""),
                    tok.key to (res?.resolvedValue ?: tok.value)
                )
            }
        }
        low.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true) -> {
            val tabId = clean.substring(CustomTabEngine.SOURCE_PREFIX.length)
            buildCustomTabRowMaps(tabId, context, customTokens)
        }
        else -> context.report33Rows.map { row -> row.cbNo to buildReport33RowMap(row) }
    }
}

fun renderTextSectionBlock(
    section: TextTemplateSection,
    date: String,
    context: TokenEvalContext,
    customTokens: List<com.example.core.model.CustomTokenConfig> = emptyList(),
    baseRootFields: Map<String, String>? = null
): String {
    if (section.itemTemplate.isBlank()) return ""
    val effectiveDate = date.ifBlank { context.date }
    val rowMaps = loadPrimaryRowMaps(section.source, effectiveDate, context, customTokens)
    if (rowMaps.isEmpty()) return ""
    val builtInLower = TEXT_BUILT_IN_KEYS +
        rowMaps.flatMap { it.second.keys.map { k -> k.lowercase() } }
    val rootFields = baseRootFields ?: buildMetaMap(effectiveDate, context, rowMaps.size)

    val out = ArrayList<String>(rowMaps.size)
    for ((index, pair) in rowMaps.withIndex()) {
        val (cbNo, rowFields) = pair
        val fields = LinkedHashMap<String, String>(rowFields.size + rootFields.size + 1)
        fields["rowIndex"] = (index + 1).toString()
        fields.putAll(rootFields)
        fields.putAll(rowFields)

        if (section.filterField.isNotBlank() && section.filterOp.isNotBlank()) {
            if (!matchesSkipRowCondition(fields, section.filterField, section.filterOp, section.filterValue)) {
                continue
            }
        }
        if (matchesSkipRowCondition(fields, section.skipField, section.skipOp, section.skipValue)) {
            continue
        }

        val itemTpl = if (customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = section.itemTemplate,
                tokens = customTokens,
                context = context,
                rowCbNo = cbNo,
                builtInKeysLower = builtInLower,
                rowFields = fields
            )
        } else {
            section.itemTemplate
        }
        val rendered = interpolateTemplate(itemTpl, fields)
        if (rendered.trim().isNotEmpty()) out.add(rendered)
    }
    if (out.isEmpty()) return ""
    val sep = if (section.itemSeparator.isEmpty()) "\n" else section.itemSeparator.replace("\\n", "\n")
    val body = out.joinToString(sep)
    val title = if (section.title.isNotBlank()) {
        val titleTpl = if (customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(section.title, customTokens, context, builtInKeysLower = builtInLower)
        } else section.title
        interpolateTemplate(titleTpl, rootFields).trim()
    } else ""
    return if (title.isNotEmpty()) "$title\n$body" else body
}

fun generateTextReport(
    template: TextTemplateConfig,
    date: String,
    report33Rows: List<Report33Row>,
    customTokens: List<com.example.core.model.CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null
): String {
    if (template.blocks.isNotEmpty()) {
        return renderTextTemplateBlocks(
            blocks = template.blocks,
            date = date,
            context = tokenContext,
            customTokens = customTokens,
            fallbackReport33Rows = report33Rows
        )
    }
    if (template.isSimpleMode()) {
        return generateSimpleTextReport(template, date, tokenContext, customTokens, report33Rows.size)
    }
    val effSources = template.effectiveSources()
    val isNonReport33 = effSources.firstOrNull()?.trim()?.lowercase().let { !it.isNullOrEmpty() && it != "report33" }
    if (tokenContext != null && (isNonReport33 || effSources.size > 1 || template.extraSections.isNotEmpty())) {
        return generateTextReportForSource(template, date, tokenContext, customTokens)
    }
    val rootFields = if (tokenContext != null) {
        buildMetaMap(date, tokenContext, report33Rows.size)
    } else {
        mapOf(
            "date" to date,
            "totalRows" to report33Rows.size.toString()
        )
    }

    val lines = ArrayList<String>()
    val headerTpl = if (tokenContext != null && customTokens.isNotEmpty()) {
        TokenEngine.interpolateWithTokens(
            template = template.headerTemplate,
            tokens = customTokens,
            context = tokenContext,
            builtInKeysLower = TEXT_BUILT_IN_KEYS
        )
    } else {
        template.headerTemplate
    }
    val header = interpolateTemplate(headerTpl, rootFields).trim()
    if (header.isNotEmpty()) lines.add(header)

    val renderedItems = ArrayList<String>(report33Rows.size)
    for ((index, row) in report33Rows.withIndex()) {
        val fields = LinkedHashMap<String, String>()
        fields["rowIndex"] = (index + 1).toString()
        fields.putAll(rootFields)
        fields.putAll(buildReport33RowMap(row))
        if (matchesSkipRowCondition(fields, template.skipField, template.skipOp, template.skipValue)) {
            continue
        }
        val itemTpl = if (tokenContext != null && customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = template.itemTemplate,
                tokens = customTokens,
                context = tokenContext,
                rowCbNo = row.cbNo,
                builtInKeysLower = TEXT_BUILT_IN_KEYS,
                rowFields = fields
            )
        } else {
            template.itemTemplate
        }
        val rendered = interpolateTemplate(itemTpl, fields)
        if (rendered.trim().isNotEmpty()) {
            renderedItems.add(rendered)
        }
    }

    if (renderedItems.isNotEmpty()) {
        val sep = if (template.itemSeparator.isEmpty()) {
            "\n"
        } else {
            template.itemSeparator.replace("\\n", "\n")
        }
        lines.add(renderedItems.joinToString(sep))
    }

    val footerTpl = if (tokenContext != null && customTokens.isNotEmpty()) {
        TokenEngine.interpolateWithTokens(
            template = template.footerTemplate,
            tokens = customTokens,
            context = tokenContext,
            builtInKeysLower = TEXT_BUILT_IN_KEYS
        )
    } else {
        template.footerTemplate
    }
    val footer = interpolateTemplate(footerTpl, rootFields).trim()
    if (footer.isNotEmpty()) lines.add(footer)

    return lines.joinToString("\n").trim()
}

fun interpolateTemplate(template: String, fields: Map<String, String>): String {
    if (template.isEmpty()) return ""
    val lowerMap = fields.entries.associate { (k, v) -> k.lowercase() to v }

    // 1. Expand {=REPLACE(arg1, arg2, arg3)} expressions first
    val afterReplace = REPLACE_EXPR_REGEX.replace(template) { match ->
        val rawArgs = splitTopLevelArgs(match.groupValues[1])
        if (rawArgs.size >= 3) {
            val source = resolveArgValue(rawArgs[0], lowerMap)
            val find = resolveArgValue(rawArgs[1], lowerMap)
            val replacement = resolveArgValue(rawArgs[2], lowerMap)
            if (find.isEmpty()) source else source.replace(find, replacement)
        } else {
            ""
        }
    }

    // 2. Replace simple {fieldName} tokens (case-insensitive)
    return SIMPLE_TOKEN_REGEX.replace(afterReplace) { match ->
        val key = match.groupValues[1].lowercase()
        lowerMap[key] ?: match.value
    }
}

private fun splitTopLevelArgs(argsText: String): List<String> {
    val args = ArrayList<String>()
    val current = StringBuilder()
    var inQuotes = false
    var escaped = false

    for (ch in argsText) {
        if (escaped) {
            current.append(ch)
            escaped = false
            continue
        }
        if (ch == '\\' && inQuotes) {
            current.append(ch)
            escaped = true
            continue
        }
        if (ch == '"') {
            inQuotes = !inQuotes
            current.append(ch)
            continue
        }
        if (ch == ',' && !inQuotes) {
            args.add(current.toString().trim())
            current.setLength(0)
            continue
        }
        current.append(ch)
    }
    if (current.isNotEmpty()) {
        args.add(current.toString().trim())
    }
    return args
}

private fun resolveArgValue(raw: String, lowerMap: Map<String, String>): String {
    val trimmed = raw.trim()
    if (trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')) {
        return unescapeStringLiteral(trimmed.substring(1, trimmed.length - 1))
    }
    val key = trimmed.lowercase()
    return lowerMap[key] ?: ""
}

private fun unescapeStringLiteral(input: String): String {
    val out = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        if (ch == '\\' && i + 1 < input.length) {
            when (val next = input[i + 1]) {
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                't' -> out.append('\t')
                '"' -> out.append('"')
                '\\' -> out.append('\\')
                else -> out.append(next)
            }
            i += 2
        } else {
            out.append(ch)
            i++
        }
    }
    return out.toString()
}
