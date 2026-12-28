package com.example.core.engine

import com.example.core.model.CalcOperandMode
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.ToolkitConfig

/**
 * Automatically propagates renames (token key rename, feeder CB no. rename) across
 * every connected template, rule, column override, conditional token, and custom tab.
 */
object ReferenceSyncEngine {

    fun renameTokenKeyInText(text: String, oldKey: String, newKey: String): String {
        if (text.isEmpty() || oldKey.isBlank() || oldKey.equals(newKey, ignoreCase = false)) return text
        val escaped = Regex.escape(oldKey.trim())
        val plainPattern = Regex("\\{\\s*$escaped\\s*\\}", RegexOption.IGNORE_CASE)
        val callPattern = Regex("\\{\\s*$escaped(\\s*\\([^}]*\\))\\s*\\}", RegexOption.IGNORE_CASE)
        val withPlain = plainPattern.replace(text, "{$newKey}")
        return callPattern.replace(withPlain) { "{$newKey${it.groupValues[1]}}" }
    }

    private fun renameTokenRefKey(raw: String, oldKey: String, newKey: String): String {
        val trimmed = raw.trim()
        val unwrapped = trimmed.removePrefix("{").removeSuffix("}").trim()
        return if (unwrapped.equals(oldKey.trim(), ignoreCase = true)) {
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) "{$newKey}" else newKey
        } else {
            raw
        }
    }

    private fun renameInExtraCols(cols: List<ExtraColumnConfig>, oldKey: String, newKey: String): List<ExtraColumnConfig> =
        cols.map { c ->
            val calc = c.calc ?: return@map c
            if (calc.operandBMode == CalcOperandMode.TOKEN) {
                val updated = renameTokenRefKey(calc.tokenKeyB, oldKey, newKey)
                if (updated != calc.tokenKeyB) c.copy(calc = calc.copy(tokenKeyB = updated)) else c
            } else {
                c
            }
        }

    fun propagateTokenRename(
        config: ToolkitConfig,
        customTabData: Map<String, List<CustomTabRow>>,
        oldKey: String,
        newKey: String
    ): Pair<ToolkitConfig, Map<String, List<CustomTabRow>>> {
        val oldClean = oldKey.trim()
        val newClean = newKey.trim()
        if (oldClean.isEmpty() || newClean.isEmpty() || oldClean == newClean) {
            return config to customTabData
        }

        fun renameInTextTemplate(tpl: TextTemplateConfig): TextTemplateConfig = tpl.copy(
            headerTemplate = renameTokenKeyInText(tpl.headerTemplate, oldClean, newClean),
            itemTemplate = renameTokenKeyInText(tpl.itemTemplate, oldClean, newClean),
            simpleTextTemplate = renameTokenKeyInText(tpl.simpleTextTemplate, oldClean, newClean),
            footerTemplate = renameTokenKeyInText(tpl.footerTemplate, oldClean, newClean),
            skipCondition = renameTokenKeyInText(tpl.skipCondition, oldClean, newClean),
            skipValue = renameTokenKeyInText(tpl.skipValue, oldClean, newClean),
            extraSections = tpl.extraSections.map { sec ->
                sec.copy(
                    title = renameTokenKeyInText(sec.title, oldClean, newClean),
                    itemTemplate = renameTokenKeyInText(sec.itemTemplate, oldClean, newClean),
                    filterValue = renameTokenKeyInText(sec.filterValue, oldClean, newClean),
                    skipValue = renameTokenKeyInText(sec.skipValue, oldClean, newClean)
                )
            },
            blocks = tpl.blocks.map { blk ->
                blk.copy(
                    title = renameTokenKeyInText(blk.title, oldClean, newClean),
                    text = renameTokenKeyInText(blk.text, oldClean, newClean),
                    itemTemplate = renameTokenKeyInText(blk.itemTemplate, oldClean, newClean),
                    filterValue = renameTokenKeyInText(blk.filterValue, oldClean, newClean),
                    skipValue = renameTokenKeyInText(blk.skipValue, oldClean, newClean)
                )
            }
        )
        val updatedActiveTpl = renameInTextTemplate(config.textTemplate)
        val updatedTextTemplates = config.textTemplates.map { renameInTextTemplate(it) }
        val rt = config.remarksTemplates
        val updatedRemarks = rt.copy(
            tr = renameTokenKeyInText(rt.tr, oldClean, newClean),
            bd = renameTokenKeyInText(rt.bd, oldClean, newClean),
            trbd = renameTokenKeyInText(rt.trbd, oldClean, newClean),
            sd = renameTokenKeyInText(rt.sd, oldClean, newClean),
            ro = renameTokenKeyInText(rt.ro, oldClean, newClean),
            op = renameTokenKeyInText(rt.op, oldClean, newClean),
            fr = renameTokenKeyInText(rt.fr, oldClean, newClean),
            trAndBdMerged = renameTokenKeyInText(rt.trAndBdMerged, oldClean, newClean),
            customRules = rt.customRules.map { r ->
                r.copy(template = renameTokenKeyInText(r.template, oldClean, newClean))
            },
            customPlaceholders = rt.customPlaceholders.map { p ->
                p.copy(value = renameTokenKeyInText(p.value, oldClean, newClean))
            },
            universalPrefixTemplate = renameTokenKeyInText(rt.universalPrefixTemplate, oldClean, newClean),
            kv132LineTemplate = renameTokenKeyInText(rt.kv132LineTemplate, oldClean, newClean),
            kv33LineTemplate = renameTokenKeyInText(rt.kv33LineTemplate, oldClean, newClean),
            otherKvLineTemplate = renameTokenKeyInText(rt.otherKvLineTemplate, oldClean, newClean)
        )
        val updatedRegCols = config.customRegisterColumns.map { c ->
            c.copy(staticText = renameTokenKeyInText(c.staticText, oldClean, newClean))
        }
        val updatedRegHeaders = config.registerHeaders.map { h ->
            h.copy(staticOverride = renameTokenKeyInText(h.staticOverride, oldClean, newClean))
        }
        val updatedR33Headers = config.report33Headers.map { h ->
            h.copy(
                overrideExpr = renameTokenKeyInText(h.overrideExpr, oldClean, newClean),
                conditionalRules = h.conditionalRules.map { br ->
                    br.copy(
                        resultValue = renameTokenKeyInText(br.resultValue, oldClean, newClean),
                        resultColumn = if (br.resultSource.equals("TOKEN", true)) renameTokenRefKey(br.resultColumn, oldClean, newClean) else br.resultColumn,
                        clauses = br.clauses.map { cl ->
                            cl.copy(
                                column = if (cl.source.equals("TOKEN", true)) renameTokenRefKey(cl.column, oldClean, newClean) else cl.column,
                                compareColumn = if (cl.compareSource.equals("TOKEN", true)) renameTokenRefKey(cl.compareColumn, oldClean, newClean) else cl.compareColumn,
                                compareValue = renameTokenKeyInText(cl.compareValue, oldClean, newClean)
                            )
                        }
                    )
                }
            )
        }
        val updatedTokens = config.customTokens.map { tok ->
            val newVal = renameTokenKeyInText(tok.value, oldClean, newClean)
            val newSpec = tok.spec?.let { sp ->
                sp.copy(
                    fallbackText = renameTokenKeyInText(sp.fallbackText, oldClean, newClean),
                    lineTemplate = renameTokenKeyInText(sp.lineTemplate, oldClean, newClean)
                )
            }
            val newCond = tok.conditionalSpec?.let { cs ->
                cs.copy(
                    branches = cs.branches.map { br ->
                        br.copy(
                            resultValue = renameTokenKeyInText(br.resultValue, oldClean, newClean),
                            resultColumn = if (br.resultSource.equals("TOKEN", true)) renameTokenRefKey(br.resultColumn, oldClean, newClean) else br.resultColumn,
                            clauses = br.clauses.map { cl ->
                                cl.copy(
                                    column = if (cl.source.equals("TOKEN", true)) renameTokenRefKey(cl.column, oldClean, newClean) else cl.column,
                                    compareColumn = if (cl.compareSource.equals("TOKEN", true)) renameTokenRefKey(cl.compareColumn, oldClean, newClean) else cl.compareColumn,
                                    compareValue = renameTokenKeyInText(cl.compareValue, oldClean, newClean)
                                )
                            }
                        )
                    },
                    elseValue = renameTokenKeyInText(cs.elseValue, oldClean, newClean),
                    elseColumn = if (cs.elseSource.equals("TOKEN", true)) renameTokenRefKey(cs.elseColumn, oldClean, newClean) else cs.elseColumn
                )
            }
            val newScript = tok.scriptSpec?.let { ss ->
                val renamedRefs = renameTokenKeyInText(ss.code, oldClean, newClean)
                val rxSub = Regex("(tokens\\s*\\[\\s*['\"])${Regex.escape(oldClean)}(['\"]\\s*\\])", RegexOption.IGNORE_CASE)
                val rxGet = Regex("(tokens\\.get\\s*\\(\\s*['\"])${Regex.escape(oldClean)}(['\"])", RegexOption.IGNORE_CASE)
                ss.copy(
                    code = rxGet.replace(rxSub.replace(renamedRefs, "$1$newClean$2"), "$1$newClean$2")
                )
            }
            tok.copy(value = newVal, spec = newSpec, conditionalSpec = newCond, scriptSpec = newScript)
        }
        val updatedCustomTabs = config.customTabs.map { tab ->
            tab.copy(
                columns = tab.columns.map { c ->
                    val calc = c.calc ?: return@map c
                    if (calc.operandBMode == CalcOperandMode.TOKEN) {
                        c.copy(calc = calc.copy(tokenKeyB = renameTokenRefKey(calc.tokenKeyB, oldClean, newClean)))
                    } else c
                },
                buttons = tab.buttons.map { btn ->
                    btn.copy(fillValue = renameTokenKeyInText(btn.fillValue, oldClean, newClean))
                },
                exportHeader = renameTokenKeyInText(tab.exportHeader, oldClean, newClean),
                exportItemTemplate = renameTokenKeyInText(tab.exportItemTemplate, oldClean, newClean)
            )
        }
        val updatedTabData = customTabData.mapValues { (_, rows) ->
            rows.map { r ->
                r.copy(cells = r.cells.mapValues { (_, v) -> renameTokenKeyInText(v, oldClean, newClean) })
            }
        }
        val updatedRegLayout = config.registerLayout.copy(
            pdfSummaryTitle = renameTokenKeyInText(config.registerLayout.pdfSummaryTitle, oldClean, newClean),
            pdfSummaryTemplate = renameTokenKeyInText(config.registerLayout.pdfSummaryTemplate, oldClean, newClean),
            pdfSummaryFilterValue = renameTokenKeyInText(config.registerLayout.pdfSummaryFilterValue, oldClean, newClean)
        )
        val updatedR33Layout = config.report33Layout.copy(
            pdfSummaryTitle = renameTokenKeyInText(config.report33Layout.pdfSummaryTitle, oldClean, newClean),
            pdfSummaryTemplate = renameTokenKeyInText(config.report33Layout.pdfSummaryTemplate, oldClean, newClean),
            pdfSummaryFilterValue = renameTokenKeyInText(config.report33Layout.pdfSummaryFilterValue, oldClean, newClean)
        )

        val er = config.engineRules
        val updatedEngineRules = er.copy(
            rangeFormat = er.rangeFormat.copy(
                template = renameTokenKeyInText(er.rangeFormat.template, oldClean, newClean),
                onlySeTemplate = renameTokenKeyInText(er.rangeFormat.onlySeTemplate, oldClean, newClean),
                onlyTakTemplate = renameTokenKeyInText(er.rangeFormat.onlyTakTemplate, oldClean, newClean),
                durationTemplate = renameTokenKeyInText(er.rangeFormat.durationTemplate, oldClean, newClean)
            ),
            registerSubColumnRules = er.registerSubColumnRules.mapValues { (_, r) ->
                r.copy(
                    formula = renameTokenKeyInText(r.formula, oldClean, newClean),
                    staticValue = renameTokenKeyInText(r.staticValue, oldClean, newClean)
                )
            },
            report33FieldRules = er.report33FieldRules.mapValues { (_, r) ->
                r.copy(
                    formula = renameTokenKeyInText(r.formula, oldClean, newClean),
                    staticValue = renameTokenKeyInText(r.staticValue, oldClean, newClean)
                )
            }
        )

        val updatedConfig = config.copy(
            textTemplate = updatedActiveTpl,
            textTemplates = updatedTextTemplates,
            remarksTemplates = updatedRemarks,
            customRegisterColumns = updatedRegCols,
            registerHeaders = updatedRegHeaders,
            report33Headers = updatedR33Headers,
            customTokens = updatedTokens,
            eventsExtraColumns = renameInExtraCols(config.eventsExtraColumns, oldClean, newClean),
            feedersExtraColumns = renameInExtraCols(config.feedersExtraColumns, oldClean, newClean),
            report33ExtraColumns = renameInExtraCols(config.report33ExtraColumns, oldClean, newClean),
            customTabs = updatedCustomTabs,
            registerLayout = updatedRegLayout,
            report33Layout = updatedR33Layout,
            engineRules = updatedEngineRules
        )
        return updatedConfig to updatedTabData
    }

    fun propagateFeederCbRename(
        events: List<EventRow>,
        report33CustomCells: Map<String, Map<String, String>>,
        customTokens: List<CustomTokenConfig>,
        oldCb: String,
        newCb: String
    ): Triple<List<EventRow>, Map<String, Map<String, String>>, List<CustomTokenConfig>> {
        val o = oldCb.trim()
        val n = newCb.trim()
        if (o.isEmpty() || n.isEmpty() || o == n) {
            return Triple(events, report33CustomCells, customTokens)
        }
        val newEvents = events.map { ev ->
            val cbMatch = ev.cbNo.trim().equals(o, ignoreCase = true)
            val jbMatch = ev.jackBusCb.trim().equals(o, ignoreCase = true)
            if (cbMatch || jbMatch) {
                ev.copy(
                    cbNo = if (cbMatch) n else ev.cbNo,
                    jackBusCb = if (jbMatch) n else ev.jackBusCb
                )
            } else ev
        }
        val newR33Cells = if (report33CustomCells.containsKey(o) && !report33CustomCells.containsKey(n)) {
            report33CustomCells.toMutableMap().apply {
                val moved = remove(o)
                if (moved != null) put(n, moved)
            }
        } else {
            report33CustomCells
        }
        val newTokens = customTokens.map { tok ->
            val newSpec = tok.spec?.let { sp ->
                if (sp.fallbackCb.trim().equals(o, ignoreCase = true)) sp.copy(fallbackCb = n) else sp
            }
            val newCond = tok.conditionalSpec?.let { cs ->
                cs.copy(
                    branches = cs.branches.map { br ->
                        br.copy(
                            resultFallbackCb = if (br.resultFallbackCb.trim().equals(o, ignoreCase = true)) n else br.resultFallbackCb,
                            clauses = br.clauses.map { cl ->
                                cl.copy(
                                    fallbackCb = if (cl.fallbackCb.trim().equals(o, ignoreCase = true)) n else cl.fallbackCb,
                                    compareFallbackCb = if (cl.compareFallbackCb.trim().equals(o, ignoreCase = true)) n else cl.compareFallbackCb
                                )
                            }
                        )
                    },
                    elseFallbackCb = if (cs.elseFallbackCb.trim().equals(o, ignoreCase = true)) n else cs.elseFallbackCb
                )
            }
            tok.copy(spec = newSpec, conditionalSpec = newCond)
        }
        return Triple(newEvents, newR33Cells, newTokens)
    }
}
