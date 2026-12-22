package com.example.core.engine

import com.example.core.model.Report33Row
import com.example.core.model.TextTemplateConfig

private val REPLACE_EXPR_REGEX = Regex("\\{=\\s*REPLACE\\s*\\(([\\s\\S]*?)\\)\\s*\\}", RegexOption.IGNORE_CASE)
private val SIMPLE_TOKEN_REGEX = Regex("\\{([A-Za-z_][A-Za-z0-9_]*)\\}")

val TEXT_BUILT_IN_KEYS = setOf(
    "rowindex", "date", "totalrows", "cbno", "substation",
    "feederdisplay", "scheduledsupply", "actualsupply",
    "compensated", "reason", "remarks",
    "feedername", "heading", "note", "tripse", "triptak", "tripdur",
    "bdse", "bdtak", "bddur", "bdflag", "sdse", "sdtak", "sddur", "sdreason",
    "rose", "rotak", "rodur", "rotype", "totalwithro", "totalwithoutro", "usefulsupply",
    "se", "flag", "tak", "type", "side", "jackbuscb", "dur",
    "kv", "name", "hidein33kv", "isjackbus"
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
    return when (op) {
        "empty" -> rawVal.isEmpty()
        "not_empty", "notempty" -> rawVal.isNotEmpty()
        "eq", "=", "==" -> rawVal.equals(target, ignoreCase = true)
        "neq", "!=", "<>" -> !rawVal.equals(target, ignoreCase = true)
        "gt", ">" -> {
            val a = parseComparableNumber(rawVal) ?: return false
            val b = parseComparableNumber(target) ?: return false
            a > b
        }
        "lt", "<" -> {
            val a = parseComparableNumber(rawVal) ?: return false
            val b = parseComparableNumber(target) ?: return false
            a < b
        }
        "contains" -> target.isNotEmpty() && rawVal.contains(target, ignoreCase = true)
        else -> false
    }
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

fun generateTextReportForSource(
    template: TextTemplateConfig,
    date: String,
    context: TokenEvalContext,
    customTokens: List<com.example.core.model.CustomTokenConfig> = emptyList()
): String {
    val src = template.source.trim().lowercase()
    if (src.isEmpty() || src == "report33") {
        return generateTextReport(template, date, context.report33Rows, customTokens, context)
    }

    val rowMaps: List<Pair<String?, Map<String, String>>> = when (src) {
        "register" -> buildList {
            for (block in context.registerBlocks) {
                for (row in block.rows) {
                    val m = LinkedHashMap<String, String>()
                    m["cbNo"] = block.cbNo
                    m["feederName"] = block.feederName
                    m["heading"] = block.heading
                    m["note"] = block.note
                    m["tripSe"] = row.trip?.se.orEmpty()
                    m["tripTak"] = row.trip?.tak.orEmpty()
                    m["tripDur"] = row.trip?.dur.orEmpty()
                    m["bdSe"] = row.bd?.se.orEmpty()
                    m["bdTak"] = row.bd?.tak.orEmpty()
                    m["bdDur"] = row.bd?.dur.orEmpty()
                    m["bdFlag"] = row.bd?.flag.orEmpty()
                    m["sdSe"] = row.sd?.se.orEmpty()
                    m["sdTak"] = row.sd?.tak.orEmpty()
                    m["sdDur"] = row.sd?.dur.orEmpty()
                    m["sdReason"] = row.sd?.reason.orEmpty()
                    m["roSe"] = row.ro?.se.orEmpty()
                    m["roTak"] = row.ro?.tak.orEmpty()
                    m["roDur"] = row.ro?.dur.orEmpty()
                    m["roType"] = row.ro?.type.orEmpty()
                    m["totalWithRo"] = row.totalWithRo
                    m["totalWithoutRo"] = row.totalWithoutRo
                    m["usefulSupply"] = row.usefulSupply
                    row.customValues.forEach { (k, v) -> m[k] = v }
                    add(block.cbNo to m)
                }
            }
        }
        "events" -> context.parsedValidEvents.map { ev ->
            val m = LinkedHashMap<String, String>()
            m["cbNo"] = ev.cbNo
            m["se"] = ev.seHHMM
            m["flag"] = ev.flag
            m["tak"] = ev.takHHMM
            m["type"] = ev.customTypeCode ?: ev.normalizedType.name
            m["side"] = if (ev.side != com.example.core.model.SideCode.NONE) ev.side.code else ev.rawSide
            m["jackBusCb"] = ev.resolvedJbCb.orEmpty()
            m["dur"] = minutesToHHMM((ev.takMin - ev.seMin).coerceAtLeast(0))
            ev.cbNo to m
        }
        "feeders" -> context.feeders.filter { it.cbNo.isNotBlank() }.map { fd ->
            val m = LinkedHashMap<String, String>()
            m["cbNo"] = fd.cbNo
            m["kv"] = fd.kv
            m["name"] = fd.name
            m["hideIn33kV"] = fd.hideIn33kV
            m["isJackBus"] = fd.isJackBus
            fd.cbNo to m
        }
        else -> return generateTextReport(template, date, context.report33Rows, customTokens, context)
    }

    val rootFields = mapOf(
        "date" to date,
        "totalRows" to rowMaps.size.toString()
    )
    val lines = ArrayList<String>()
    val headerTpl = if (customTokens.isNotEmpty()) {
        TokenEngine.interpolateWithTokens(template.headerTemplate, customTokens, context, builtInKeysLower = TEXT_BUILT_IN_KEYS)
    } else template.headerTemplate
    val header = interpolateTemplate(headerTpl, rootFields).trim()
    if (header.isNotEmpty()) lines.add(header)

    val renderedItems = ArrayList<String>(rowMaps.size)
    for ((index, pair) in rowMaps.withIndex()) {
        val (cbNo, rowFields) = pair
        val fields = LinkedHashMap<String, String>(rowFields.size + 3)
        fields["rowIndex"] = (index + 1).toString()
        fields["date"] = date
        fields["totalRows"] = rowMaps.size.toString()
        fields.putAll(rowFields)

        if (matchesSkipRowCondition(fields, template.skipField, template.skipOp, template.skipValue)) {
            continue
        }

        val itemTpl = if (customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = template.itemTemplate,
                tokens = customTokens,
                context = context,
                rowCbNo = cbNo,
                builtInKeysLower = TEXT_BUILT_IN_KEYS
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

    val footerTpl = if (customTokens.isNotEmpty()) {
        TokenEngine.interpolateWithTokens(template.footerTemplate, customTokens, context, builtInKeysLower = TEXT_BUILT_IN_KEYS)
    } else template.footerTemplate
    val footer = interpolateTemplate(footerTpl, rootFields).trim()
    if (footer.isNotEmpty()) lines.add(footer)

    return lines.joinToString("\n").trim()
}

fun generateTextReport(
    template: TextTemplateConfig,
    date: String,
    report33Rows: List<Report33Row>,
    customTokens: List<com.example.core.model.CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null
): String {
    val rootFields = mapOf(
        "date" to date,
        "totalRows" to report33Rows.size.toString()
    )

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
        val fields = mapOf(
            "rowIndex" to (index + 1).toString(),
            "date" to date,
            "totalRows" to report33Rows.size.toString(),
            "cbNo" to row.cbNo,
            "substation" to row.substation,
            "feederDisplay" to row.feederDisplay,
            "scheduledSupply" to row.scheduledSupply,
            "actualSupply" to row.actualSupply,
            "compensated" to row.compensated,
            "reason" to row.reason,
            "remarks" to row.remarks
        )
        if (matchesSkipRowCondition(fields, template.skipField, template.skipOp, template.skipValue)) {
            continue
        }
        val itemTpl = if (tokenContext != null && customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = template.itemTemplate,
                tokens = customTokens,
                context = tokenContext,
                rowCbNo = row.cbNo,
                builtInKeysLower = TEXT_BUILT_IN_KEYS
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

private fun interpolateTemplate(template: String, fields: Map<String, String>): String {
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
