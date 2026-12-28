package com.example.core.engine

import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.EngineRulesConfig
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.Interval
import com.example.core.model.ParsedValidEvent
import com.example.core.model.RemarkCustomRule
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.SideCode

data class FeederRemarkEntry(
    val cbNo: String,
    val feederId: String,
    val feederName: String,
    val kv: String,
    val remark: String,
    val eventCount: Int,
    val line: String
)

object UniversalRemarksEngine {

    val BUILT_IN_SUMMARY_KEYS = setOf(
        "allremarks", "kv132remarks", "kv33remarks", "otherkvremarks"
    )

    private val REMARK_KEYS_LOWER = setOf(
        "range", "remarkse", "remarktak", "remarkdur", "remarkflag", "flagfull",
        "remarkside", "sideend", "remarktype", "typefull", "remarkreason", "cb", "feeder", "remarkkv",
        "se", "tak", "dur", "flag", "side", "type", "kv"
    )

    private val MULTI_SPACE = Regex("\\s+")

    fun isKvEnabled(kv: String, remarksTemplates: RemarksTemplateConfig): Boolean {
        if (!remarksTemplates.universalEnabled) return false
        val clean = kv.trim()
        if (remarksTemplates.enabledKvLevels.isEmpty()) return true
        return remarksTemplates.enabledKvLevels.any {
            it.trim().equals("ALL", ignoreCase = true) ||
                it.trim().equals(clean, ignoreCase = true)
        }
    }

    fun matchesRule(
        rule: RemarkCustomRule,
        ev: ParsedValidEvent,
        typeCode: String,
        kv: String,
        flag: String = ev.flag,
        side: SideCode = ev.side,
        rawSide: String = ev.rawSide
    ): Boolean {
        if (!rule.enabled || rule.template.isBlank()) return false
        if (rule.kvList.isNotEmpty() && rule.kvList.none {
                it.trim().equals("ALL", true) || it.trim().equals(kv.trim(), true)
            }
        ) {
            return false
        }
        if (rule.types.isNotEmpty() && rule.types.none {
                it.trim().equals("ALL", true) || it.trim().equals(typeCode, true)
            }
        ) {
            return false
        }
        if (rule.flags.isNotEmpty() && rule.flags.none { it.trim().equals(flag.trim(), true) }) {
            return false
        }
        val sideStr = if (side != SideCode.NONE) side.code else rawSide.trim()
        if (rule.sides.isNotEmpty() && rule.sides.none { it.trim().equals(sideStr, true) }) {
            return false
        }
        if (rule.cbList.isNotEmpty() && rule.cbList.none { compareCb(it.trim(), ev.cbNo) == 0 }) {
            return false
        }
        val durMins = (ev.takMin - ev.seMin).coerceAtLeast(0)
        if (rule.minMinutes > 0 && durMins < rule.minMinutes) {
            return false
        }
        if (rule.maxMinutes > 0 && durMins > rule.maxMinutes) {
            return false
        }
        return true
    }

    private fun defaultTemplateForType(
        typeCode: String,
        normalized: EventTypeCode,
        customTypeCode: String?,
        remarksTemplates: RemarksTemplateConfig
    ): String {
        if (customTypeCode != null) {
            return "{range} ${customTypeCode.lowercase()} {sideEnd}"
        }
        return when (normalized) {
            EventTypeCode.TR -> remarksTemplates.tr
            EventTypeCode.BD -> remarksTemplates.bd
            EventTypeCode.TRBD -> remarksTemplates.trbd
            EventTypeCode.SD -> remarksTemplates.sd
            EventTypeCode.RO -> remarksTemplates.ro
            EventTypeCode.OP -> remarksTemplates.op
            EventTypeCode.FR -> remarksTemplates.fr
            EventTypeCode.JB -> ""
        }
    }

    private fun shouldSkipType(typeCode: String, remarksTemplates: RemarksTemplateConfig): Boolean {
        if (remarksTemplates.universalSkipTypes.isEmpty()) return false
        return remarksTemplates.universalSkipTypes.any { it.trim().equals(typeCode.trim(), ignoreCase = true) }
    }

    private fun expandAndFormat(
        rawTemplate: String,
        seHHMM: String,
        takHHMM: String,
        seMin: Int,
        takMin: Int,
        flag: String,
        side: SideCode,
        rawSide: String,
        typeCode: String,
        cbNo: String,
        feederId: String?,
        feederName: String,
        kv: String,
        remarksTemplates: RemarksTemplateConfig,
        dropdowns: DropdownConfig,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext?,
        reason: String = "",
        engineRules: EngineRulesConfig = EngineRulesConfig()
    ): String {
        val withTokens = if (tokenContext != null && customTokens.isNotEmpty() && rawTemplate.contains('{')) {
            TokenEngine.interpolateWithTokens(
                template = rawTemplate,
                tokens = customTokens,
                context = tokenContext,
                rowFeederId = feederId,
                rowCbNo = cbNo,
                builtInKeysLower = REMARK_KEYS_LOWER,
                blockReasonOrRemarks = true
            )
        } else {
            rawTemplate
        }
        return formatRemarkTemplate(
            template = withTokens,
            seHHMM = seHHMM,
            takHHMM = takHHMM,
            seMin = seMin,
            takMin = takMin,
            flag = flag,
            side = side,
            rawSide = rawSide,
            typeCode = typeCode,
            cbNo = cbNo,
            feederName = feederName,
            kv = kv,
            dropdowns = dropdowns,
            customPlaceholders = remarksTemplates.customPlaceholders,
            reason = reason,
            engineRules = engineRules
        ).replace(MULTI_SPACE, " ").trim()
    }

    fun buildEventRemark(
        ev: ParsedValidEvent,
        feeder: FeederRow?,
        remarksTemplates: RemarksTemplateConfig,
        dropdowns: DropdownConfig,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null,
        engineRules: EngineRulesConfig = EngineRulesConfig()
    ): String {
        val kv = feeder?.kv?.trim().orEmpty()
        if (!isKvEnabled(kv, remarksTemplates)) return ""
        val typeCode = ev.customTypeCode ?: ev.normalizedType.name
        if (shouldSkipType(typeCode, remarksTemplates)) return ""
        val matchedRule = remarksTemplates.customRules.firstOrNull {
            matchesRule(it, ev, typeCode, kv)
        }
        val tpl = matchedRule?.template ?: defaultTemplateForType(
            typeCode = typeCode,
            normalized = ev.normalizedType,
            customTypeCode = ev.customTypeCode,
            remarksTemplates = remarksTemplates
        )
        if (tpl.isBlank()) return ""
        return expandAndFormat(
            rawTemplate = tpl,
            seHHMM = ev.seHHMM,
            takHHMM = ev.takHHMM,
            seMin = ev.seMin,
            takMin = ev.takMin,
            flag = ev.flag,
            side = ev.side,
            rawSide = ev.rawSide,
            typeCode = typeCode,
            cbNo = ev.cbNo,
            feederId = feeder?.id,
            feederName = feeder?.name?.trim().orEmpty().ifEmpty { "Feeder ${ev.cbNo}" },
            kv = kv,
            remarksTemplates = remarksTemplates,
            dropdowns = dropdowns,
            customTokens = customTokens,
            tokenContext = tokenContext,
            reason = ev.reason,
            engineRules = engineRules
        )
    }

    fun buildFeedersRemarks(
        validEvents: List<ParsedValidEvent>,
        feeders: List<FeederRow>,
        remarksTemplates: RemarksTemplateConfig,
        dropdowns: DropdownConfig,
        customTokens: List<CustomTokenConfig> = emptyList(),
        tokenContext: TokenEvalContext? = null,
        kvFilter: String? = null,
        engineRules: EngineRulesConfig = EngineRulesConfig()
    ): List<FeederRemarkEntry> {
        if (!remarksTemplates.universalEnabled) return emptyList()

        val eligibleFeeders = feeders
            .filter { f ->
                val cb = f.cbNo.trim()
                val kv = f.kv.trim()
                cb.isNotEmpty() &&
                    isKvEnabled(kv, remarksTemplates) &&
                    (kvFilter.isNullOrBlank() || kvFilter.equals("ALL", true) || kv.equals(kvFilter.trim(), true))
            }
            .sortedWith { a, b ->
                val kvCmp = (b.kv.toIntOrNull() ?: 0).compareTo(a.kv.toIntOrNull() ?: 0)
                if (kvCmp != 0) kvCmp else compareCb(a.cbNo, b.cbNo)
            }

        val ownEventsByCb = HashMap<String, MutableList<ParsedValidEvent>>()
        val feedEventsByCb = HashMap<String, MutableList<ParsedValidEvent>>()
        for (ev in validEvents) {
            if (ev.customTypeCode == null && ev.normalizedType == EventTypeCode.JB) {
                feedEventsByCb.getOrPut(ev.cbNo) { ArrayList() }.add(ev)
            } else {
                ownEventsByCb.getOrPut(ev.cbNo) { ArrayList() }.add(ev)
            }
        }

        val sep = remarksTemplates.universalSeparator.ifEmpty { remarksTemplates.separator.ifEmpty { ", " } }
            .replace("\\n", "\n")
        val mergeWindow = remarksTemplates.universalMergeWindowMin.coerceAtLeast(0)

        return eligibleFeeders.map { feeder ->
            val cbNo = feeder.cbNo.trim()
            val feederName = feeder.name.trim().ifEmpty { "Feeder $cbNo" }
            val kv = feeder.kv.trim()
            val ownEvents = ownEventsByCb[cbNo].orEmpty()
            val feedEvents = feedEventsByCb[cbNo].orEmpty()
            val feedIntervals = mergeIntervals(feedEvents.map { Interval(it.seMin, it.takMin) })

            val jackEventMap = LinkedHashMap<Int, ParsedValidEvent>()
            for (fEv in feedEvents) {
                val jbCb = fEv.resolvedJbCb ?: continue
                for (jEv in ownEventsByCb[jbCb].orEmpty()) {
                    if (jEv.seMin >= fEv.seMin && jEv.seMin < fEv.takMin) {
                        jackEventMap[jEv.entryIndex] = jEv
                    }
                }
            }
            val effectiveOwn = ownEvents.filter { ev ->
                feedIntervals.isEmpty() || subtractIntervals(listOf(Interval(ev.seMin, ev.takMin)), feedIntervals).isNotEmpty()
            }
            val baseSorted = sortEventsTimeOrder(effectiveOwn + jackEventMap.values.toList())
            val orderedEvents = when (remarksTemplates.universalSortOrder.trim().uppercase()) {
                "REVERSE" -> baseSorted.reversed()
                "TYPE" -> baseSorted.sortedWith(compareBy({ it.customTypeCode ?: it.normalizedType.name }, { it.seMin }, { it.entryIndex }))
                else -> baseSorted
            }

            val consumedBd = HashSet<Int>()
            val phrases = ArrayList<String>()

            for (ev in orderedEvents) {
                if (consumedBd.contains(ev.entryIndex)) continue
                val typeCode = ev.customTypeCode ?: ev.normalizedType.name
                if (shouldSkipType(typeCode, remarksTemplates)) continue

                // Check rule-level mergeMode override
                val evRule = remarksTemplates.customRules.firstOrNull {
                    matchesRule(it, ev, typeCode, kv)
                }
                val allowMergeForEv = when (evRule?.mergeMode?.trim()?.uppercase()) {
                    "MERGE" -> true
                    "SEPARATE" -> false
                    else -> remarksTemplates.universalMergeTrBd
                }

                if (allowMergeForEv && ev.customTypeCode == null && ev.normalizedType == EventTypeCode.TR && !shouldSkipType("TRBD", remarksTemplates)) {
                    val matchingBd = orderedEvents.firstOrNull { other ->
                        if (consumedBd.contains(other.entryIndex)) return@firstOrNull false
                        if (other.customTypeCode != null || other.normalizedType != EventTypeCode.BD) return@firstOrNull false
                        if (other.cbNo != ev.cbNo) return@firstOrNull false
                        val otherRule = remarksTemplates.customRules.firstOrNull {
                            matchesRule(it, other, "BD", kv)
                        }
                        if (otherRule?.mergeMode?.equals("SEPARATE", true) == true) return@firstOrNull false
                        if (mergeWindow <= 0) {
                            other.seMin == ev.seMin && other.takMin == ev.takMin
                        } else {
                            kotlin.math.abs(other.seMin - ev.seMin) <= mergeWindow &&
                                kotlin.math.abs(other.takMin - ev.takMin) <= mergeWindow
                        }
                    }
                    if (matchingBd != null) {
                        consumedBd.add(matchingBd.entryIndex)
                        val mergedFlag = matchingBd.flag.ifEmpty { ev.flag }
                        val mergedRule = remarksTemplates.customRules.firstOrNull {
                            matchesRule(it, matchingBd, "TRBD", kv, flag = mergedFlag, side = matchingBd.side, rawSide = matchingBd.rawSide)
                        }
                        val rawTpl = mergedRule?.template ?: remarksTemplates.trAndBdMerged
                        if (rawTpl.isNotBlank()) {
                            val startMin = minOf(ev.seMin, matchingBd.seMin)
                            val endMin = maxOf(ev.takMin, matchingBd.takMin)
                            val phrase = expandAndFormat(
                                rawTemplate = rawTpl,
                                seHHMM = minutesToHHMM(startMin),
                                takHHMM = minutesToHHMM(endMin),
                                seMin = startMin,
                                takMin = endMin,
                                flag = mergedFlag,
                                side = matchingBd.side,
                                rawSide = matchingBd.rawSide,
                                typeCode = "TRBD",
                                cbNo = ev.cbNo,
                                feederId = feeder.id,
                                feederName = feederName,
                                kv = kv,
                                remarksTemplates = remarksTemplates,
                                dropdowns = dropdowns,
                                customTokens = customTokens,
                                tokenContext = tokenContext,
                                reason = matchingBd.reason.ifEmpty { ev.reason },
                                engineRules = engineRules
                            )
                            if (phrase.isNotEmpty()) phrases.add(phrase)
                        }
                        continue
                    }
                }

                val rawTpl = evRule?.template ?: defaultTemplateForType(
                    typeCode = typeCode,
                    normalized = ev.normalizedType,
                    customTypeCode = ev.customTypeCode,
                    remarksTemplates = remarksTemplates
                )
                if (rawTpl.isBlank()) continue
                val phrase = expandAndFormat(
                    rawTemplate = rawTpl,
                    seHHMM = ev.seHHMM,
                    takHHMM = ev.takHHMM,
                    seMin = ev.seMin,
                    takMin = ev.takMin,
                    flag = ev.flag,
                    side = ev.side,
                    rawSide = ev.rawSide,
                    typeCode = typeCode,
                    cbNo = ev.cbNo,
                    feederId = feeder.id,
                    feederName = feederName,
                    kv = kv,
                    remarksTemplates = remarksTemplates,
                    dropdowns = dropdowns,
                    customTokens = customTokens,
                    tokenContext = tokenContext,
                    reason = ev.reason,
                    engineRules = engineRules
                )
                if (phrase.isNotEmpty()) phrases.add(phrase)
            }

            val eventsText = phrases.joinToString(sep)
            val feedNote = if (remarksTemplates.universalIncludeFeedNote && feedEvents.isNotEmpty() && !shouldSkipType("JB", remarksTemplates)) {
                "(${buildFedFeederNote(feedEvents)})"
            } else ""
            val combined = listOf(eventsText, feedNote).filter { it.isNotEmpty() }.joinToString(" ")
            val finalRemark = combined.ifEmpty { remarksTemplates.universalEmptyText.trim() }

            val perKvTpl = when (kv) {
                "132" -> remarksTemplates.kv132LineTemplate.trim()
                "33" -> remarksTemplates.kv33LineTemplate.trim()
                else -> remarksTemplates.otherKvLineTemplate.trim()
            }
            val line = if (finalRemark.isEmpty()) {
                ""
            } else if (perKvTpl.isNotEmpty()) {
                val withRemark = perKvTpl.replace(Regex("\\{remark\\}", RegexOption.IGNORE_CASE), finalRemark)
                val formatted = formatRemarkTemplate(
                    template = withRemark,
                    seHHMM = "",
                    takHHMM = "",
                    seMin = 0,
                    takMin = 0,
                    flag = "",
                    side = SideCode.NONE,
                    rawSide = "",
                    typeCode = "",
                    cbNo = cbNo,
                    feederName = feederName,
                    kv = kv,
                    dropdowns = dropdowns,
                    customPlaceholders = remarksTemplates.customPlaceholders
                )
                if (perKvTpl.contains("{remark}", ignoreCase = true)) formatted
                else if (formatted.isEmpty()) finalRemark else "$formatted $finalRemark"
            } else if (remarksTemplates.universalPrefixTemplate.isBlank()) {
                finalRemark
            } else {
                val prefix = formatRemarkTemplate(
                    template = remarksTemplates.universalPrefixTemplate,
                    seHHMM = "",
                    takHHMM = "",
                    seMin = 0,
                    takMin = 0,
                    flag = "",
                    side = SideCode.NONE,
                    rawSide = "",
                    typeCode = "",
                    cbNo = cbNo,
                    feederName = feederName,
                    kv = kv,
                    dropdowns = dropdowns,
                    customPlaceholders = remarksTemplates.customPlaceholders
                )
                if (prefix.isEmpty()) finalRemark else "$prefix $finalRemark"
            }

            FeederRemarkEntry(
                cbNo = cbNo,
                feederId = feeder.id,
                feederName = feederName,
                kv = kv,
                remark = finalRemark,
                eventCount = orderedEvents.size,
                line = line
            )
        }
    }

    fun buildSummaryTokens(
        entries: List<FeederRemarkEntry>,
        remarksTemplates: RemarksTemplateConfig
    ): Map<String, String> {
        val rowSep = remarksTemplates.universalRowSeparator.ifEmpty { "\n" }.replace("\\n", "\n")
        val allLines = entries.filter { it.line.isNotBlank() }.joinToString(rowSep) { it.line }
        val kv132 = entries.filter { it.kv == "132" && it.line.isNotBlank() }.joinToString(rowSep) { it.line }
        val kv33 = entries.filter { it.kv == "33" && it.line.isNotBlank() }.joinToString(rowSep) { it.line }
        val otherKv = entries.filter { it.kv != "132" && it.kv != "33" && it.line.isNotBlank() }.joinToString(rowSep) { it.line }
        return linkedMapOf(
            "allRemarks" to allLines,
            "kv132Remarks" to kv132,
            "kv33Remarks" to kv33,
            "otherKvRemarks" to otherKv
        )
    }
}
