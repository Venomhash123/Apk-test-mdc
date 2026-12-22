package com.example.core.engine

import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.ExtraColKind
import com.example.core.model.HighlightResult

/**
 * Pure Kotlin engine for Phase 10 custom user-defined tabs.
 * Zero Android imports; minSdk 24 safe.
 */
object CustomTabEngine {

    const val SOURCE_PREFIX = "CUSTOM_TAB:"

    fun sourceKey(tabId: String): String = "$SOURCE_PREFIX$tabId"

    fun nextRowId(tabId: String, index: Int): String = "${tabId}_r${index + 1}_${System.nanoTime()}"

    fun padRows(rows: List<CustomTabRow>, tab: CustomTabConfig): List<CustomTabRow> {
        val target = tab.defaultRows.coerceIn(1, tab.maxRows.coerceAtLeast(1))
        val clamped = rows.take(tab.maxRows.coerceAtLeast(1))
        if (clamped.size >= target) return clamped
        val extra = List(target - clamped.size) { i ->
            CustomTabRow(id = "${tab.id}_row_${clamped.size + i + 1}")
        }
        return clamped + extra
    }

    fun addRow(
        rows: List<CustomTabRow>,
        tab: CustomTabConfig,
        newId: String = nextRowId(tab.id, rows.size)
    ): List<CustomTabRow> {
        if (rows.size >= tab.maxRows.coerceAtLeast(1)) return rows
        return rows + CustomTabRow(id = newId)
    }

    fun clearRows(tab: CustomTabConfig): List<CustomTabRow> {
        val target = tab.defaultRows.coerceIn(1, tab.maxRows.coerceAtLeast(1))
        return List(target) { i -> CustomTabRow(id = "${tab.id}_row_${i + 1}") }
    }

    fun deleteRow(rows: List<CustomTabRow>, rowId: String): List<CustomTabRow> =
        rows.filterNot { it.id == rowId }

    fun fillColumn(
        rows: List<CustomTabRow>,
        tab: CustomTabConfig,
        colId: String,
        valueOrTemplate: String,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null
    ): List<CustomTabRow> {
        if (colId.isBlank()) return rows
        val col = tab.columns.firstOrNull { it.id == colId }
        if (col?.kind == ExtraColKind.CALCULATED) return rows
        val resolved = if (valueOrTemplate.contains('{') && customTokens.isNotEmpty() && tokenContext != null) {
            TokenEngine.interpolateWithTokens(
                template = valueOrTemplate,
                tokens = customTokens,
                context = tokenContext
            )
        } else {
            valueOrTemplate
        }
        return rows.map { row ->
            val next = LinkedHashMap(row.cells)
            if (resolved.isEmpty()) next.remove(colId) else next[colId] = resolved
            row.copy(cells = next)
        }
    }

    data class EvaluatedRow(
        val row: CustomTabRow,
        val displayCells: Map<String, String>,
        val highlight: HighlightResult?
    )

    fun evaluateTabRows(
        tab: CustomTabConfig,
        rows: List<CustomTabRow>,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null
    ): List<EvaluatedRow> = rows.map { row ->
        // Interpolate {token} references in non-calculated display cells if present
        val seeded = LinkedHashMap<String, String>()
        for ((k, v) in row.cells) {
            seeded[k] = if (v.contains('{') && customTokens.isNotEmpty() && tokenContext != null) {
                TokenEngine.interpolateWithTokens(
                    template = v,
                    tokens = customTokens,
                    context = tokenContext
                )
            } else {
                v
            }
        }
        val (fields, evaluatedExtra) = ExtraAndHighlightEngine.evaluateExtraColumns(
            baseFields = mapOf("rowId" to row.id),
            extraCols = tab.columns,
            rawCustomValues = seeded,
            customTokens = customTokens,
            tokenContext = tokenContext
        )
        val hl = if (row.isBlank() && evaluatedExtra.values.all { it.isBlank() }) {
            null
        } else {
            ExtraAndHighlightEngine.evaluateHighlightRules(
                rules = tab.highlightRules,
                fields = fields,
                allowCountAsError = false
            )
        }
        EvaluatedRow(
            row = row,
            displayCells = evaluatedExtra,
            highlight = hl
        )
    }

    fun findTokensUsingTab(tabId: String, tokens: List<CustomTokenConfig>): List<CustomTokenConfig> {
        val targetSrc = sourceKey(tabId)
        return tokens.filter { it.spec?.source?.equals(targetSrc, ignoreCase = true) == true }
    }

    fun findTokensUsingColumn(tabId: String, colId: String, tokens: List<CustomTokenConfig>): List<CustomTokenConfig> {
        val targetSrc = sourceKey(tabId)
        return tokens.filter { t ->
            val s = t.spec ?: return@filter false
            s.source.equals(targetSrc, ignoreCase = true) && s.column.equals(colId, ignoreCase = true)
        }
    }
}
