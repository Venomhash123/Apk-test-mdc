package com.example.core.engine

import com.example.core.model.Report33Row
import com.example.core.model.TextTemplateConfig

private val REPLACE_EXPR_REGEX = Regex("\\{=\\s*REPLACE\\s*\\(([\\s\\S]*?)\\)\\s*\\}", RegexOption.IGNORE_CASE)
private val SIMPLE_TOKEN_REGEX = Regex("\\{([A-Za-z_][A-Za-z0-9_]*)\\}")

private val TEXT_BUILT_IN_KEYS = setOf(
    "rowindex", "date", "totalrows", "cbno", "substation",
    "feederdisplay", "scheduledsupply", "actualsupply",
    "compensated", "reason", "remarks"
)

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
