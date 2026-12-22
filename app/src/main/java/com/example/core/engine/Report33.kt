package com.example.core.engine

import com.example.core.config.DefaultConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.EventRow
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.Interval
import com.example.core.model.ParsedValidEvent
import com.example.core.model.RemarkCustomPlaceholder
import com.example.core.model.RemarkCustomRule
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33Row
import com.example.core.model.SideCode
import com.example.core.model.ToolkitConfig
import com.example.core.model.WorkbookOutput

private val MULTI_SPACE_REGEX = Regex("\\s+")
private val PLACEHOLDER_RANGE = Regex("\\{range\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_SE = Regex("\\{se\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_TAK = Regex("\\{tak\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_DUR = Regex("\\{dur\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_FLAG_FULL = Regex("\\{flagFull\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_FLAG = Regex("\\{flag\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_SIDE_END = Regex("\\{sideEnd\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_SIDE = Regex("\\{side\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_TYPE_FULL = Regex("\\{typeFull\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_TYPE = Regex("\\{type\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_CB = Regex("\\{cb\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_FEEDER = Regex("\\{feeder\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_KV = Regex("\\{kv\\}", RegexOption.IGNORE_CASE)

fun formatRemarkTemplate(
    template: String,
    seHHMM: String,
    takHHMM: String,
    seMin: Int,
    takMin: Int,
    flag: String,
    side: SideCode,
    rawSide: String,
    typeCode: String,
    cbNo: String,
    feederName: String,
    kv: String,
    dropdowns: DropdownConfig,
    customPlaceholders: List<RemarkCustomPlaceholder> = emptyList()
): String {
    val range = "$seHHMM to $takHHMM"
    val dur = minutesToHHMM(takMin - seMin)
    val sideEnd = if (side != SideCode.NONE) "'${side.code.lowercase()}' end" else rawSide

    val flagFull = dropdowns.flag
        .firstOrNull { it.code.trim().equals(flag.trim(), ignoreCase = true) }
        ?.fullForm ?: flag
    val typeFull = dropdowns.type
        .firstOrNull { it.code.trim().equals(typeCode.trim(), ignoreCase = true) }
        ?.fullForm ?: typeCode

    var out = template
        .replace(PLACEHOLDER_RANGE) { range }
        .replace(PLACEHOLDER_SE) { seHHMM }
        .replace(PLACEHOLDER_TAK) { takHHMM }
        .replace(PLACEHOLDER_DUR) { dur }
        .replace(PLACEHOLDER_FLAG_FULL) { flagFull }
        .replace(PLACEHOLDER_FLAG) { flag }
        .replace(PLACEHOLDER_SIDE_END) { sideEnd }
        .replace(PLACEHOLDER_SIDE) { if (side != SideCode.NONE) side.code else rawSide }
        .replace(PLACEHOLDER_TYPE_FULL) { typeFull }
        .replace(PLACEHOLDER_TYPE) { typeCode }
        .replace(PLACEHOLDER_CB) { cbNo }
        .replace(PLACEHOLDER_FEEDER) { feederName }
        .replace(PLACEHOLDER_KV) { kv }

    for (ph in customPlaceholders) {
        val k = ph.key.trim()
        if (k.isNotEmpty() && out.contains('{')) {
            out = out.replace(Regex("\\{${Regex.escape(k)}\\}", RegexOption.IGNORE_CASE)) { ph.value }
        }
    }

    return out
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
}

private fun matchesCustomRemarkRule(
    rule: RemarkCustomRule,
    ev: ParsedValidEvent,
    typeCode: String,
    flag: String = ev.flag,
    side: SideCode = ev.side,
    rawSide: String = ev.rawSide
): Boolean {
    if (!rule.enabled || rule.template.isBlank()) return false
    if (rule.types.isNotEmpty() && rule.types.none { it.trim().equals("ALL", true) || it.trim().equals(typeCode, true) }) {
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
    return true
}

private fun buildRemarkPhrase(
    ev: ParsedValidEvent,
    remarksTemplates: RemarksTemplateConfig,
    feederName: String,
    kv: String,
    dropdowns: DropdownConfig
): String {
    val typeCode = ev.customTypeCode ?: ev.normalizedType.name
    val matchedRule = remarksTemplates.customRules.firstOrNull {
        matchesCustomRemarkRule(it, ev, typeCode)
    }
    val tpl = if (matchedRule != null) {
        matchedRule.template
    } else if (ev.customTypeCode != null) {
        "{range} ${ev.customTypeCode.lowercase()} {sideEnd}"
    } else {
        when (ev.normalizedType) {
            EventTypeCode.TR -> remarksTemplates.tr
            EventTypeCode.BD -> remarksTemplates.bd
            EventTypeCode.TRBD -> remarksTemplates.trbd
            EventTypeCode.SD -> remarksTemplates.sd
            EventTypeCode.RO -> remarksTemplates.ro
            EventTypeCode.OP -> remarksTemplates.op
            EventTypeCode.FR -> remarksTemplates.fr
            EventTypeCode.JB -> return ""
        }
    }
    return formatRemarkTemplate(
        template = tpl,
        seHHMM = ev.seHHMM,
        takHHMM = ev.takHHMM,
        seMin = ev.seMin,
        takMin = ev.takMin,
        flag = ev.flag,
        side = ev.side,
        rawSide = ev.rawSide,
        typeCode = typeCode,
        cbNo = ev.cbNo,
        feederName = feederName,
        kv = kv,
        dropdowns = dropdowns,
        customPlaceholders = remarksTemplates.customPlaceholders
    )
}

fun build33KvReport(
    validEvents: List<ParsedValidEvent>,
    feeders: List<FeederRow>,
    remarksTemplates: RemarksTemplateConfig,
    dropdowns: DropdownConfig,
    customTokens: List<CustomTokenConfig> = emptyList()
): List<Report33Row> {
    val eligibleFeeders = feeders
        .filter { f ->
            f.cbNo.trim().isNotEmpty() &&
                f.kv.trim() == "33" &&
                f.hideIn33kV.trim().uppercase() != "N" &&
                f.isJackBus.trim().uppercase() != "Y"
        }
        .sortedWith { a, b -> compareCb(a.cbNo, b.cbNo) }
        .take(15)

    val ownEventsByCb = HashMap<String, MutableList<ParsedValidEvent>>()
    val feedEventsByCb = HashMap<String, MutableList<ParsedValidEvent>>()

    for (ev in validEvents) {
        if (ev.customTypeCode == null && ev.normalizedType == EventTypeCode.JB) {
            feedEventsByCb.getOrPut(ev.cbNo) { ArrayList() }.add(ev)
        } else {
            ownEventsByCb.getOrPut(ev.cbNo) { ArrayList() }.add(ev)
        }
    }

    val sep = remarksTemplates.separator.ifEmpty { ", " }

    val remarksBuiltInKeys = setOf(
        "range", "se", "tak", "dur", "flagfull", "flag",
        "sideend", "side", "typefull", "type", "cb", "feeder", "kv"
    )

    val registerBlocksForTokens = if (customTokens.isNotEmpty()) buildRegisterBlocks(validEvents, feeders) else emptyList()
    val tokenCtx = if (customTokens.isNotEmpty()) {
        TokenEvalContext(
            date = "",
            mode = "R",
            feeders = feeders,
            validatedEvents = validEvents.map { ev ->
                com.example.core.model.ValidatedEvent(
                    id = ev.id,
                    entryIndex = ev.entryIndex,
                    isEmpty = false,
                    checkMessage = "OK",
                    isValid = true,
                    cbNo = ev.cbNo,
                    normalizedType = ev.normalizedType,
                    customTypeCode = ev.customTypeCode,
                    seMin = ev.seMin,
                    takMin = ev.takMin,
                    seHHMM = ev.seHHMM,
                    takHHMM = ev.takHHMM,
                    flag = ev.flag,
                    side = ev.side,
                    rawSide = ev.rawSide,
                    resolvedJbCb = ev.resolvedJbCb
                )
            },
            registerBlocks = registerBlocksForTokens,
            report33Rows = emptyList(),
            errorCount = 0
        )
    } else {
        null
    }

    return eligibleFeeders.mapIndexed { idx, feeder ->
        val cbNo = feeder.cbNo.trim()
        val feederName = feeder.name.trim()
        val kv = feeder.kv.trim()
        val ownEvents = ownEventsByCb[cbNo].orEmpty()
        val feedEvents = feedEventsByCb[cbNo].orEmpty()

        val ownIntervals = ownEvents.map { Interval(it.seMin, it.takMin) }
        val feedIntervals = mergeIntervals(feedEvents.map { Interval(it.seMin, it.takMin) })

        // Jack Bus events that started during any feed of this feeder (unique by entryIndex)
        val jackEventMap = LinkedHashMap<Int, ParsedValidEvent>()
        for (fEv in feedEvents) {
            val jbCb = fEv.resolvedJbCb ?: continue
            val jbOwnEvents = ownEventsByCb[jbCb].orEmpty()
            for (jEv in jbOwnEvents) {
                if (jEv.seMin >= fEv.seMin && jEv.seMin < fEv.takMin) {
                    jackEventMap[jEv.entryIndex] = jEv
                }
            }
        }
        val jackEventsDuringFeed = jackEventMap.values.toList()
        val jackIntervals = jackEventsDuringFeed.map { Interval(it.seMin, it.takMin) }

        // Supply calculation (exact B8 rule)
        val supplyMinutes = if (feedEvents.isEmpty()) {
            val offMins = totalMinutes(mergeIntervals(ownIntervals))
            1440 - offMins
        } else {
            val u1 = totalMinutes(mergeIntervals(ownIntervals + feedIntervals + jackIntervals))
            val u2 = totalMinutes(mergeIntervals(feedIntervals + jackIntervals))
            val u3 = totalMinutes(mergeIntervals(jackIntervals))
            1440 - (u1 - u2 + u3)
        }

        // Own events outside JB feed (skip own events completely inside feed)
        val effectiveOwnEvents = ownEvents.filter { ev ->
            subtractIntervals(listOf(Interval(ev.seMin, ev.takMin)), feedIntervals).isNotEmpty()
        }
        val combinedEvents = sortEventsTimeOrder(effectiveOwnEvents + jackEventsDuringFeed)

        // Reason
        var hasDist = false
        var hasTrans = false
        for (ev in combinedEvents) {
            if (ev.customTypeCode == null && isRosterType(ev.normalizedType)) continue
            if (ev.side == SideCode.T) {
                hasTrans = true
            } else {
                hasDist = true
            }
        }
        val reason = when {
            hasDist && hasTrans -> "distribution/transmission"
            hasTrans -> "transmission"
            hasDist -> "distribution"
            else -> ""
        }

        // Remarks: merge exact same-time TR + BD pairs of same CB
        val consumedBdIndices = HashSet<Int>()
        val remarkPhrases = ArrayList<String>()

        for (ev in combinedEvents) {
            if (consumedBdIndices.contains(ev.entryIndex)) continue

            if (ev.customTypeCode == null && ev.normalizedType == EventTypeCode.TR) {
                val matchingBd = combinedEvents.firstOrNull { other ->
                    !consumedBdIndices.contains(other.entryIndex) &&
                        other.customTypeCode == null &&
                        other.normalizedType == EventTypeCode.BD &&
                        other.cbNo == ev.cbNo &&
                        other.seMin == ev.seMin &&
                        other.takMin == ev.takMin
                }
                if (matchingBd != null) {
                    consumedBdIndices.add(matchingBd.entryIndex)
                    val mergedFlag = matchingBd.flag.ifEmpty { ev.flag }
                    val mergedRule = remarksTemplates.customRules.firstOrNull {
                        matchesCustomRemarkRule(it, matchingBd, "TRBD", flag = mergedFlag, side = matchingBd.side, rawSide = matchingBd.rawSide)
                    }
                    val rawMergedTpl = mergedRule?.template ?: remarksTemplates.trAndBdMerged
                    val mergedTpl = if (tokenCtx != null && customTokens.isNotEmpty()) {
                        TokenEngine.interpolateWithTokens(
                            template = rawMergedTpl,
                            tokens = customTokens,
                            context = tokenCtx,
                            rowFeederId = feeder.id,
                            rowCbNo = cbNo,
                            builtInKeysLower = remarksBuiltInKeys,
                            blockReasonOrRemarks = true
                        )
                    } else {
                        rawMergedTpl
                    }
                    val mergedPhrase = formatRemarkTemplate(
                        template = mergedTpl,
                        seHHMM = ev.seHHMM,
                        takHHMM = ev.takHHMM,
                        seMin = ev.seMin,
                        takMin = ev.takMin,
                        flag = mergedFlag,
                        side = matchingBd.side,
                        rawSide = matchingBd.rawSide,
                        typeCode = "TRBD",
                        cbNo = ev.cbNo,
                        feederName = feederName,
                        kv = kv,
                        dropdowns = dropdowns,
                        customPlaceholders = remarksTemplates.customPlaceholders
                    )
                    if (mergedPhrase.isNotEmpty()) remarkPhrases.add(mergedPhrase)
                    continue
                }
            }

            val phrase = buildRemarkPhrase(ev, remarksTemplates, feederName, kv, dropdowns)
            val expandedPhrase = if (tokenCtx != null && customTokens.isNotEmpty() && phrase.contains('{')) {
                TokenEngine.interpolateWithTokens(
                    template = phrase,
                    tokens = customTokens,
                    context = tokenCtx,
                    rowFeederId = feeder.id,
                    rowCbNo = cbNo,
                    builtInKeysLower = remarksBuiltInKeys,
                    blockReasonOrRemarks = true
                ).replace(MULTI_SPACE_REGEX, " ").trim()
            } else {
                phrase
            }
            if (expandedPhrase.isNotEmpty()) remarkPhrases.add(expandedPhrase)
        }

        val eventsRemark = remarkPhrases.joinToString(sep)
        val feedNote = if (feedEvents.isNotEmpty()) "(${buildFedFeederNote(feedEvents)})" else ""
        val remarks = listOf(eventsRemark, feedNote).filter { it.isNotEmpty() }.joinToString(" ")

        Report33Row(
            cbNo = cbNo,
            substation = if (idx == 0) "Substation" else "",
            feederDisplay = "$feederName, (CB-$cbNo)",
            scheduledSupply = "24",
            actualSupply = formatSupplyHoursDotMinutes(supplyMinutes),
            compensated = "",
            reason = reason,
            remarks = remarks
        )
    }
}

fun evaluateWorkbook(
    mode: String,
    events: List<EventRow>,
    feeders: List<FeederRow>,
    config: ToolkitConfig = DefaultConfig.create()
): WorkbookOutput {
    val isReportMode = mode.trim().equals("R", ignoreCase = true)
    val validatedEvents = validateEvents(events, feeders, config)
    val validEvents = toParsedValidEvents(validatedEvents)
    val errorCount = validatedEvents.count { !it.isEmpty && !it.isValid }

    if (!isReportMode) {
        return WorkbookOutput(
            isReportMode = false,
            validatedEvents = validatedEvents,
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            validCount = validEvents.size,
            errorCount = errorCount
        )
    }

    val baseBlocks = buildRegisterBlocks(
        validEvents = validEvents,
        feeders = feeders,
        customColumns = config.customRegisterColumns
    )
    val report33Rows = build33KvReport(
        validEvents = validEvents,
        feeders = feeders,
        remarksTemplates = config.remarksTemplates,
        dropdowns = config.dropdowns,
        customTokens = config.customTokens
    )
    val hasStaticTokens = config.customRegisterColumns.any { it.visible && it.operation == com.example.core.model.CustomRegOp.STATIC && it.staticText.contains('{') }
    val finalBlocks = if (hasStaticTokens && config.customTokens.isNotEmpty()) {
        val ctx = TokenEvalContext(
            date = "",
            mode = "R",
            feeders = feeders,
            validatedEvents = validatedEvents,
            registerBlocks = baseBlocks,
            report33Rows = report33Rows,
            errorCount = errorCount
        )
        buildRegisterBlocks(
            validEvents = validEvents,
            feeders = feeders,
            customColumns = config.customRegisterColumns,
            customTokens = config.customTokens,
            tokenContext = ctx
        )
    } else {
        baseBlocks
    }

    return WorkbookOutput(
        isReportMode = true,
        validatedEvents = validatedEvents,
        registerBlocks = finalBlocks,
        report33Rows = report33Rows,
        validCount = validEvents.size,
        errorCount = errorCount
    )
}
