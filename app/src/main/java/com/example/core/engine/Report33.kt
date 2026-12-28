package com.example.core.engine

import com.example.core.config.DefaultConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.EngineRulesConfig
import com.example.core.model.EventRow
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.Interval
import com.example.core.model.ParsedValidEvent
import com.example.core.model.RemarkCustomPlaceholder
import com.example.core.model.RemarkCustomRule
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33FieldMode
import com.example.core.model.Report33FieldRule
import com.example.core.model.Report33Row
import com.example.core.model.SideCode
import com.example.core.model.TokenFormat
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
private val PLACEHOLDER_REMARK_SE = Regex("\\{remarkSe\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_REMARK_TAK = Regex("\\{remarkTak\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_REMARK_DUR = Regex("\\{remarkDur\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_REMARK_FLAG = Regex("\\{remarkFlag\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_REMARK_SIDE = Regex("\\{remarkSide\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_REMARK_TYPE = Regex("\\{remarkType\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_REMARK_REASON = Regex("\\{remarkReason\\}", RegexOption.IGNORE_CASE)
private val PLACEHOLDER_REMARK_KV = Regex("\\{remarkKv\\}", RegexOption.IGNORE_CASE)

/**
 * Formats `{range}` token according to the user's RangeFormatRule inside EngineRulesConfig.
 * Default matches legacy behavior: `"$seHHMM to $takHHMM"`.
 */
fun formatRangeToken(
    seHHMM: String,
    takHHMM: String,
    seMin: Int,
    takMin: Int,
    engineRules: EngineRulesConfig = EngineRulesConfig()
): String {
    val rf = engineRules.rangeFormat
    val se = seHHMM.trim()
    val tak = takHHMM.trim()
    val dur = minutesToHHMM((takMin - seMin).coerceAtLeast(0))
    val base = when {
        se.isEmpty() && tak.isEmpty() -> rf.emptyText
        se.isNotEmpty() && tak.isEmpty() -> rf.onlySeTemplate
            .replace("{se}", se, ignoreCase = true)
            .replace("{dur}", dur, ignoreCase = true)
        se.isEmpty() && tak.isNotEmpty() -> rf.onlyTakTemplate
            .replace("{tak}", tak, ignoreCase = true)
            .replace("{dur}", dur, ignoreCase = true)
        else -> rf.template
            .replace("{se}", se, ignoreCase = true)
            .replace("{tak}", tak, ignoreCase = true)
            .replace("{dur}", dur, ignoreCase = true)
    }
    return if (rf.showDuration && base.isNotBlank() && se.isNotEmpty() && tak.isNotEmpty() && !rf.template.contains("{dur}", ignoreCase = true)) {
        base + rf.durationTemplate.replace("{dur}", dur, ignoreCase = true)
    } else {
        base
    }
}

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
    customPlaceholders: List<RemarkCustomPlaceholder> = emptyList(),
    reason: String = "",
    engineRules: EngineRulesConfig = EngineRulesConfig()
): String {
    val range = formatRangeToken(seHHMM, takHHMM, seMin, takMin, engineRules)
    val dur = minutesToHHMM((takMin - seMin).coerceAtLeast(0))
    val sideEnd = if (side != SideCode.NONE) "'${side.code.lowercase()}' end" else rawSide

    val flagFull = dropdowns.flag
        .firstOrNull { it.code.trim().equals(flag.trim(), ignoreCase = true) }
        ?.fullForm ?: flag
    val typeFull = dropdowns.type
        .firstOrNull { it.code.trim().equals(typeCode.trim(), ignoreCase = true) }
        ?.fullForm ?: typeCode

    var out = template
        .replace(PLACEHOLDER_RANGE) { range }
        .replace(PLACEHOLDER_REMARK_SE) { seHHMM }
        .replace(PLACEHOLDER_SE) { seHHMM }
        .replace(PLACEHOLDER_REMARK_TAK) { takHHMM }
        .replace(PLACEHOLDER_TAK) { takHHMM }
        .replace(PLACEHOLDER_REMARK_DUR) { dur }
        .replace(PLACEHOLDER_DUR) { dur }
        .replace(PLACEHOLDER_FLAG_FULL) { flagFull }
        .replace(PLACEHOLDER_REMARK_FLAG) { flag }
        .replace(PLACEHOLDER_FLAG) { flag }
        .replace(PLACEHOLDER_SIDE_END) { sideEnd }
        .replace(PLACEHOLDER_REMARK_SIDE) { if (side != SideCode.NONE) side.code else rawSide }
        .replace(PLACEHOLDER_SIDE) { if (side != SideCode.NONE) side.code else rawSide }
        .replace(PLACEHOLDER_TYPE_FULL) { typeFull }
        .replace(PLACEHOLDER_REMARK_TYPE) { typeCode }
        .replace(PLACEHOLDER_TYPE) { typeCode }
        .replace(PLACEHOLDER_REMARK_REASON) { reason }
        .replace(PLACEHOLDER_CB) { cbNo }
        .replace(PLACEHOLDER_FEEDER) { feederName }
        .replace(PLACEHOLDER_REMARK_KV) { kv }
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
    kv: String = "33",
    flag: String = ev.flag,
    side: SideCode = ev.side,
    rawSide: String = ev.rawSide
): Boolean = UniversalRemarksEngine.matchesRule(
    rule = rule,
    ev = ev,
    typeCode = typeCode,
    kv = kv,
    flag = flag,
    side = side,
    rawSide = rawSide
)

private fun buildRemarkPhrase(
    ev: ParsedValidEvent,
    remarksTemplates: RemarksTemplateConfig,
    feederName: String,
    kv: String,
    dropdowns: DropdownConfig,
    engineRules: EngineRulesConfig = EngineRulesConfig()
): String {
    val typeCode = ev.customTypeCode ?: ev.normalizedType.name
    val matchedRule = remarksTemplates.customRules.firstOrNull {
        matchesCustomRemarkRule(it, ev, typeCode, kv = kv)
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
        customPlaceholders = remarksTemplates.customPlaceholders,
        reason = ev.reason,
        engineRules = engineRules
    )
}

val BUILTIN_REMARK_PLACEHOLDERS = listOf(
    "{range}", "{remarkSe}", "{remarkTak}", "{remarkDur}",
    "{remarkFlag}", "{flagFull}",
    "{remarkSide}", "{sideEnd}",
    "{remarkType}", "{typeFull}",
    "{remarkReason}",
    "{cb}", "{feeder}", "{remarkKv}"
)

private val REMARK_BUILT_IN_KEYS_LOWER = setOf(
    "range", "remarkse", "remarktak", "remarkdur", "remarkflag", "flagfull",
    "remarkside", "sideend", "remarktype", "typefull", "remarkreason", "cb", "feeder", "remarkkv",
    // Legacy aliases preserved for existing saved templates
    "se", "tak", "dur", "flag", "side", "type", "kv"
)

private val BRACED_KEY_REGEX = Regex("\\{([^{}]+)\\}")

data class RemarkValidationIssue(
    val key: String,
    val reason: String
)

data class RemarkPreviewResult(
    val output: String,
    val usedRuleName: String?,
    val templateSource: String,
    val issues: List<RemarkValidationIssue>
)

fun validateRemarkTemplate(
    template: String,
    remarksTemplates: RemarksTemplateConfig,
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null
): List<RemarkValidationIssue> {
    if (template.isBlank()) return emptyList()
    val customPhKeys = remarksTemplates.customPlaceholders.map { it.key.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    val tokenByKey = customTokens.associateBy { it.key.trim().lowercase() }
    val evalMap = if (tokenContext != null && customTokens.isNotEmpty() && template.contains('{')) {
        val referenced = BRACED_KEY_REGEX.findAll(template)
            .map { it.groupValues[1].trim().lowercase() }
            .filter { it in tokenByKey }
            .toSet()
        referenced.associateWith { k ->
            TokenEngine.evaluateToken(tokenByKey[k]!!, tokenContext, customTokens)
        }
    } else {
        emptyMap()
    }
    val out = ArrayList<RemarkValidationIssue>()
    val seen = HashSet<String>()
    for (m in BRACED_KEY_REGEX.findAll(template)) {
        val rawKey = m.groupValues[1].trim()
        val low = rawKey.lowercase()
        if (!seen.add(low)) continue
        if (low in REMARK_BUILT_IN_KEYS_LOWER || low in customPhKeys) continue
        val tok = tokenByKey[low]
        if (tok == null) {
            out.add(
                RemarkValidationIssue(
                    key = rawKey,
                    reason = "{$rawKey} built-in placeholder, custom placeholder, ya saved token nahi hai."
                )
            )
        } else if (TokenEngine.isReasonOrRemarksToken(tok)) {
            out.add(
                RemarkValidationIssue(
                    key = rawKey,
                    reason = "{$rawKey} Reason/Remarks se juda token hai; Remarks me iska upyog loop banata hai."
                )
            )
        } else {
            val ev = evalMap[low]
            if (ev != null && (ev.status == com.example.core.model.TokenStatus.BROKEN || ev.status == com.example.core.model.TokenStatus.CYCLE)) {
                out.add(
                    RemarkValidationIssue(
                        key = rawKey,
                        reason = ev.reason.ifBlank { "{$rawKey} token toot chuka hai (broken/cycle)." }
                    )
                )
            }
        }
    }
    return out
}

fun previewRemarkPhrase(
    sampleTypeCode: String,
    sampleFlag: String,
    sampleSide: String,
    sampleDurationMin: Int,
    sampleCbNo: String,
    remarksTemplates: RemarksTemplateConfig,
    dropdowns: DropdownConfig,
    feeders: List<FeederRow>,
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    explicitTemplate: String? = null,
    sampleKv: String = "",
    sampleReason: String = "",
    engineRules: EngineRulesConfig = EngineRulesConfig()
): RemarkPreviewResult {
    val dur = sampleDurationMin.coerceIn(1, 1440)
    val seMin = 600 // 10:00
    val takMin = (seMin + dur).coerceAtMost(1440)
    val seHHMM = minutesToHHMM(seMin)
    val takHHMM = minutesToHHMM(takMin)
    val typeUpper = sampleTypeCode.trim().uppercase().ifEmpty { "TR" }
    val normalizedType = EventTypeCode.entries.firstOrNull { it.name.equals(typeUpper, true) } ?: EventTypeCode.TR
    val customType = if (EventTypeCode.entries.any { it.name.equals(typeUpper, true) }) null else typeUpper
    val sideObj = when (sampleSide.trim().uppercase()) {
        "T" -> SideCode.T
        "D" -> SideCode.D
        else -> SideCode.NONE
    }
    val feeder = feeders.firstOrNull {
        compareCb(it.cbNo, sampleCbNo) == 0 && (sampleKv.isBlank() || it.kv.trim().equals(sampleKv.trim(), true))
    } ?: feeders.firstOrNull { compareCb(it.cbNo, sampleCbNo) == 0 }
        ?: (if (sampleKv.isNotBlank()) feeders.firstOrNull { it.kv.trim().equals(sampleKv.trim(), true) } else null)
        ?: feeders.firstOrNull { it.kv.trim() == "33" }
        ?: feeders.firstOrNull()
    val cb = sampleCbNo.trim().ifEmpty { feeder?.cbNo ?: "1" }
    val fName = feeder?.name?.trim().orEmpty().ifEmpty { "Feeder $cb" }
    val kv = sampleKv.trim().ifEmpty { feeder?.kv?.trim().orEmpty().ifEmpty { "33" } }

    val dummyEvent = ParsedValidEvent(
        id = "preview",
        entryIndex = 0,
        cbNo = cb,
        normalizedType = normalizedType,
        customTypeCode = customType,
        seMin = seMin,
        takMin = takMin,
        seHHMM = seHHMM,
        takHHMM = takHHMM,
        flag = sampleFlag.trim(),
        side = sideObj,
        rawSide = sampleSide.trim(),
        reason = sampleReason.trim(),
        resolvedJbCb = null
    )

    val matchedRule = if (explicitTemplate == null) {
        remarksTemplates.customRules.firstOrNull { matchesCustomRemarkRule(it, dummyEvent, typeUpper, kv = kv) }
    } else null

    val tpl = explicitTemplate ?: matchedRule?.template ?: when (typeUpper) {
        "TR" -> remarksTemplates.tr
        "BD" -> remarksTemplates.bd
        "TRBD" -> remarksTemplates.trbd
        "SD" -> remarksTemplates.sd
        "RO" -> remarksTemplates.ro
        "OP" -> remarksTemplates.op
        "FR" -> remarksTemplates.fr
        "TR+BD", "MERGED" -> remarksTemplates.trAndBdMerged
        else -> "{range} ${typeUpper.lowercase()} {sideEnd}"
    }

    val issues = validateRemarkTemplate(tpl, remarksTemplates, customTokens, tokenContext)
    val tokenizedTpl = if (tokenContext != null && customTokens.isNotEmpty() && tpl.contains('{')) {
        TokenEngine.interpolateWithTokens(
            template = tpl,
            tokens = customTokens,
            context = tokenContext,
            rowFeederId = feeder?.id,
            rowCbNo = cb,
            builtInKeysLower = REMARK_BUILT_IN_KEYS_LOWER,
            blockReasonOrRemarks = true
        )
    } else {
        tpl
    }
    val formatted = formatRemarkTemplate(
        template = tokenizedTpl,
        seHHMM = seHHMM,
        takHHMM = takHHMM,
        seMin = seMin,
        takMin = takMin,
        flag = sampleFlag.trim(),
        side = sideObj,
        rawSide = sampleSide.trim(),
        typeCode = typeUpper,
        cbNo = cb,
        feederName = fName,
        kv = kv,
        dropdowns = dropdowns,
        customPlaceholders = remarksTemplates.customPlaceholders,
        reason = sampleReason.trim(),
        engineRules = engineRules
    )
    return RemarkPreviewResult(
        output = formatted,
        usedRuleName = matchedRule?.name,
        templateSource = matchedRule?.let { "Custom Rule: ${it.name}" } ?: if (explicitTemplate != null) "Edited Template" else "Default ($typeUpper)",
        issues = issues
    )
}

private fun evalReport33FieldRule(
    rule: Report33FieldRule?,
    defaultVal: String,
    vars: Map<String, String>
): String {
    if (rule == null || rule.mode == Report33FieldMode.DEFAULT) return defaultVal
    return when (rule.mode) {
        Report33FieldMode.DEFAULT -> defaultVal
        Report33FieldMode.STATIC -> {
            var out = rule.staticValue
            vars.forEach { (k, v) -> out = out.replace("{$k}", v, ignoreCase = true) }
            out
        }
        Report33FieldMode.FORMULA -> {
            if (rule.formula.isBlank()) defaultVal
            else {
                val res = FormulaEngine.evaluate(rule.formula, vars)
                if (res.error != null) defaultVal
                else if (rule.format != TokenFormat.RAW && res.number != null) {
                    val m = res.number.toInt().coerceAtLeast(0)
                    when (rule.format) {
                        TokenFormat.HHMM -> minutesToHHMM(m)
                        TokenFormat.DOT -> formatSupplyHoursDotMinutes(m)
                        TokenFormat.MINUTES -> m.toString()
                        TokenFormat.RAW -> res.text
                    }
                } else res.text
            }
        }
    }
}

fun build33KvReport(
    validEvents: List<ParsedValidEvent>,
    feeders: List<FeederRow>,
    remarksTemplates: RemarksTemplateConfig,
    dropdowns: DropdownConfig,
    customTokens: List<CustomTokenConfig> = emptyList(),
    engineRules: EngineRulesConfig = EngineRulesConfig()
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

    val remarksBuiltInKeys = REMARK_BUILT_IN_KEYS_LOWER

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
                    reason = ev.reason,
                    resolvedJbCb = ev.resolvedJbCb
                )
            },
            registerBlocks = registerBlocksForTokens,
            report33Rows = emptyList(),
            errorCount = 0,
            remarksTemplates = remarksTemplates,
            dropdowns = dropdowns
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

        val dayMins = engineRules.dayMinutes.coerceAtLeast(60)
        // Supply calculation (exact B8 rule, configurable via EngineRulesConfig)
        val rawSupplyMinutes = if (!engineRules.includeJbEventsIn33Kv || feedEvents.isEmpty()) {
            val offMins = totalMinutes(mergeIntervals(ownIntervals))
            dayMins - offMins
        } else {
            val u1 = totalMinutes(mergeIntervals(ownIntervals + feedIntervals + jackIntervals))
            val u2 = totalMinutes(mergeIntervals(feedIntervals + jackIntervals))
            val u3 = totalMinutes(mergeIntervals(jackIntervals))
            dayMins - (u1 - u2 + u3)
        }
        val minClamp = engineRules.supplyMinClamp.coerceAtLeast(0)
        val maxClamp = engineRules.supplyMaxClamp.coerceAtLeast(minClamp)
        val supplyMinutes = rawSupplyMinutes.coerceIn(minClamp, maxClamp)

        // Own events outside JB feed (skip own events completely inside feed)
        val effectiveOwnEvents = if (!engineRules.includeJbEventsIn33Kv) ownEvents else ownEvents.filter { ev ->
            subtractIntervals(listOf(Interval(ev.seMin, ev.takMin)), feedIntervals).isNotEmpty()
        }
        val combinedEvents = sortEventsTimeOrder(
            if (engineRules.includeJbEventsIn33Kv) effectiveOwnEvents + jackEventsDuringFeed else effectiveOwnEvents
        )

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
        val distLbl = engineRules.distReasonLabel.ifBlank { "distribution" }
        val transLbl = engineRules.transReasonLabel.ifBlank { "transmission" }
        val bothLbl = engineRules.bothReasonLabel.ifBlank { "distribution/transmission" }
        val defaultReason = when {
            hasDist && hasTrans -> bothLbl
            hasTrans -> transLbl
            hasDist -> distLbl
            else -> ""
        }

        // Remarks: merge exact same-time TR + BD pairs of same CB (configurable via EngineRulesConfig)
        val consumedBdIndices = HashSet<Int>()
        val remarkPhrases = ArrayList<String>()

        for (ev in combinedEvents) {
            if (consumedBdIndices.contains(ev.entryIndex)) continue

            if (engineRules.mergeTrBdIn33Kv && ev.customTypeCode == null && ev.normalizedType == EventTypeCode.TR) {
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
                    val mergedReason = matchingBd.reason.ifEmpty { ev.reason }
                    val mergedRule = remarksTemplates.customRules.firstOrNull {
                        matchesCustomRemarkRule(it, matchingBd, "TRBD", kv = kv, flag = mergedFlag, side = matchingBd.side, rawSide = matchingBd.rawSide)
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
                        customPlaceholders = remarksTemplates.customPlaceholders,
                        reason = mergedReason,
                        engineRules = engineRules
                    )
                    if (mergedPhrase.isNotEmpty()) remarkPhrases.add(mergedPhrase)
                    continue
                }
            }

            val phrase = buildRemarkPhrase(ev, remarksTemplates, feederName, kv, dropdowns, engineRules = engineRules)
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
        val defaultRemarks = listOf(eventsRemark, feedNote).filter { it.isNotEmpty() }.joinToString(" ")
        val defaultSched = engineRules.defaultScheduledSupply.ifBlank { "24" }
        val defaultActual = formatSupplyHoursDotMinutes(supplyMinutes)

        val fRules = engineRules.report33FieldRules
        val offMinsTotal = (dayMins - supplyMinutes).coerceAtLeast(0)
        val r33Vars = linkedMapOf(
            "dayMinutes" to dayMins.toString(),
            "supplyMins" to supplyMinutes.toString(),
            "outageMins" to offMinsTotal.toString(),
            "ownMins" to totalMinutes(mergeIntervals(ownIntervals)).toString(),
            "feedMins" to totalMinutes(feedIntervals).toString(),
            "jackMins" to totalMinutes(mergeIntervals(jackIntervals)).toString(),
            "scheduledSupply" to defaultSched,
            "actualSupply" to defaultActual,
            "compensated" to "",
            "reason" to defaultReason,
            "remarks" to defaultRemarks,
            "cbNo" to cbNo,
            "feederName" to feederName,
            "count" to combinedEvents.size.toString()
        )

        val schedVal = evalReport33FieldRule(fRules["scheduledSupply"], defaultSched, r33Vars)
        val actualVal = evalReport33FieldRule(fRules["actualSupply"], defaultActual, r33Vars)
        val compVal = evalReport33FieldRule(fRules["compensated"], "", r33Vars)
        val reasonVal = evalReport33FieldRule(fRules["reason"], defaultReason, r33Vars)
        val remarksVal = evalReport33FieldRule(fRules["remarks"], defaultRemarks, r33Vars)

        Report33Row(
            cbNo = cbNo,
            substation = if (idx == 0) "Substation" else "",
            feederDisplay = "$feederName, (CB-$cbNo)",
            scheduledSupply = schedVal,
            actualSupply = actualVal,
            compensated = compVal,
            reason = reasonVal,
            remarks = remarksVal
        )
    }
}

fun evaluateWorkbook(
    mode: String,
    events: List<EventRow>,
    feeders: List<FeederRow>,
    config: ToolkitConfig = DefaultConfig.create(),
    report33CustomCells: Map<String, Map<String, String>> = emptyMap()
): WorkbookOutput {
    val isReportMode = mode.trim().equals("R", ignoreCase = true)
    val baseValidated = validateEvents(events, feeders, config)
    val eventsById = events.associateBy { it.id }

    // Evaluate Events extra columns & highlight rules AFTER built-in validation
    val needsEventTokenCtx = config.eventsExtraColumns.any {
        it.kind == com.example.core.model.ExtraColKind.CALCULATED &&
            it.calc?.operandBMode == com.example.core.model.CalcOperandMode.TOKEN
    } && config.customTokens.isNotEmpty()
    val preTokenCtx = if (needsEventTokenCtx) {
        TokenEvalContext(
            date = "",
            mode = if (isReportMode) "R" else "E",
            feeders = feeders,
            validatedEvents = baseValidated,
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            errorCount = baseValidated.count { !it.isEmpty && !it.isValid },
            remarksTemplates = config.remarksTemplates,
            dropdowns = config.dropdowns
        )
    } else {
        null
    }

    val eventHighlights = LinkedHashMap<String, com.example.core.model.HighlightResult>()
    val eventExtraValues = LinkedHashMap<String, Map<String, String>>()
    val finalValidated = if (config.eventsExtraColumns.isEmpty() && config.eventsHighlightRules.isEmpty()) {
        baseValidated
    } else {
        baseValidated.map { ve ->
            val row = eventsById[ve.id] ?: return@map ve
            if (row.isCompletelyBlank() && !row.hasCustomValues()) return@map ve
            val (fields, extraMap) = ExtraAndHighlightEngine.computeEventExtraValues(
                row = row,
                validation = ve,
                extraCols = config.eventsExtraColumns,
                customTokens = config.customTokens,
                tokenContext = preTokenCtx
            )
            if (extraMap.isNotEmpty()) {
                eventExtraValues[row.id] = extraMap
            }
            val hl = ExtraAndHighlightEngine.evaluateHighlightRules(
                rules = config.eventsHighlightRules,
                fields = fields,
                allowCountAsError = true
            )
            if (hl != null) {
                eventHighlights[row.id] = hl
                if (hl.countAsError) {
                    val combinedMsg = ExtraAndHighlightEngine.joinMessages(
                        ve.checkMessage,
                        hl.message.ifBlank { "Highlight error" }
                    )
                    return@map ve.copy(
                        isValid = false,
                        checkMessage = combinedMsg
                    )
                }
            }
            ve
        }
    }

    val validEvents = toParsedValidEvents(finalValidated)
    val errorCount = finalValidated.count { !it.isEmpty && !it.isValid }

    // Evaluate Feeders extra columns & highlight rules
    val feederHighlights = LinkedHashMap<String, com.example.core.model.HighlightResult>()
    val feederExtraValues = LinkedHashMap<String, Map<String, String>>()
    val needsFeederTokenCtx = config.feedersExtraColumns.any {
        it.kind == com.example.core.model.ExtraColKind.CALCULATED &&
            it.calc?.operandBMode == com.example.core.model.CalcOperandMode.TOKEN
    } && config.customTokens.isNotEmpty()
    val feederPreTokenCtx = if (needsFeederTokenCtx) {
        preTokenCtx ?: TokenEvalContext(
            date = "",
            mode = if (isReportMode) "R" else "E",
            feeders = feeders,
            validatedEvents = finalValidated,
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            errorCount = errorCount,
            remarksTemplates = config.remarksTemplates,
            dropdowns = config.dropdowns
        )
    } else {
        null
    }

    if (config.feedersExtraColumns.isNotEmpty() || config.feedersHighlightRules.isNotEmpty()) {
        for (feeder in feeders) {
            val (fields, extraMap) = ExtraAndHighlightEngine.computeFeederExtraValues(
                feeder = feeder,
                extraCols = config.feedersExtraColumns,
                customTokens = config.customTokens,
                tokenContext = feederPreTokenCtx
            )
            if (extraMap.isNotEmpty()) {
                feederExtraValues[feeder.id] = extraMap
            }
            val hl = ExtraAndHighlightEngine.evaluateHighlightRules(
                rules = config.feedersHighlightRules,
                fields = fields,
                allowCountAsError = false
            )
            if (hl != null) {
                feederHighlights[feeder.id] = hl
            }
        }
    }

    if (!isReportMode) {
        return WorkbookOutput(
            isReportMode = false,
            validatedEvents = finalValidated,
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            validCount = validEvents.size,
            errorCount = errorCount,
            eventHighlights = eventHighlights,
            feederHighlights = feederHighlights,
            report33Highlights = emptyMap(),
            eventExtraValues = eventExtraValues,
            feederExtraValues = feederExtraValues
        )
    }

    val baseBlocks = buildRegisterBlocks(
        validEvents = validEvents,
        feeders = feeders,
        customColumns = config.customRegisterColumns,
        engineRules = config.engineRules
    )
    val baseReport33Rows = build33KvReport(
        validEvents = validEvents,
        feeders = feeders,
        remarksTemplates = config.remarksTemplates,
        dropdowns = config.dropdowns,
        customTokens = config.customTokens,
        engineRules = config.engineRules
    )

    val hasR33ColRules = config.report33Headers.any { h ->
        !h.deleted && (
            h.defaultValue.isNotBlank() ||
                h.overrideExpr.isNotBlank() ||
                h.conditionalRules.isNotEmpty() ||
                h.format != com.example.core.model.TokenFormat.RAW
            )
    }
    val rulesReport33Rows = if (!hasR33ColRules) {
        baseReport33Rows
    } else {
        val rulesTokenCtx = TokenEvalContext(
            date = "",
            mode = "R",
            feeders = feeders,
            validatedEvents = finalValidated,
            registerBlocks = baseBlocks,
            report33Rows = baseReport33Rows,
            errorCount = errorCount,
            remarksTemplates = config.remarksTemplates,
            dropdowns = config.dropdowns
        )
        applyReport33ColumnRules(
            rows = baseReport33Rows,
            headers = config.report33Headers,
            feeders = feeders,
            customTokens = config.customTokens,
            tokenContext = rulesTokenCtx
        )
    }

    val hasStaticTokens = config.customRegisterColumns.any {
        it.visible && it.operation == com.example.core.model.CustomRegOp.STATIC && it.staticText.contains('{')
    }
    val needsReport33TokenCtx = config.report33ExtraColumns.any {
        it.kind == com.example.core.model.ExtraColKind.CALCULATED &&
            it.calc?.operandBMode == com.example.core.model.CalcOperandMode.TOKEN
    }
    val reportTokenCtx = if ((hasStaticTokens || needsReport33TokenCtx) && config.customTokens.isNotEmpty()) {
        TokenEvalContext(
            date = "",
            mode = "R",
            feeders = feeders,
            validatedEvents = finalValidated,
            registerBlocks = baseBlocks,
            report33Rows = rulesReport33Rows,
            errorCount = errorCount,
            remarksTemplates = config.remarksTemplates,
            dropdowns = config.dropdowns
        )
    } else {
        null
    }

    val report33Highlights = LinkedHashMap<String, com.example.core.model.HighlightResult>()
    val finalReport33Rows = if (
        config.report33ExtraColumns.isEmpty() &&
        config.report33HighlightRules.isEmpty() &&
        report33CustomCells.isEmpty()
    ) {
        rulesReport33Rows
    } else {
        val feederByCb = feeders.associateBy { it.cbNo.trim() }
        rulesReport33Rows.map { row ->
            val rawCells = report33CustomCells[row.cbNo]
                ?: report33CustomCells.entries.firstOrNull { compareCb(it.key, row.cbNo) == 0 }?.value
                ?: emptyMap()
            val (fields, extraMap) = ExtraAndHighlightEngine.computeReport33ExtraValues(
                row = row,
                rawCellsForCb = rawCells,
                extraCols = config.report33ExtraColumns,
                customTokens = config.customTokens,
                tokenContext = reportTokenCtx,
                rowFeederId = feederByCb[row.cbNo.trim()]?.id
            )
            val hl = ExtraAndHighlightEngine.evaluateHighlightRules(
                rules = config.report33HighlightRules,
                fields = fields,
                allowCountAsError = false
            )
            if (hl != null) {
                report33Highlights[row.cbNo] = hl
            }
            if (extraMap.isEmpty()) row else row.copy(customValues = extraMap)
        }
    }

    val rawFinalBlocks = if (hasStaticTokens && reportTokenCtx != null) {
        buildRegisterBlocks(
            validEvents = validEvents,
            feeders = feeders,
            customColumns = config.customRegisterColumns,
            customTokens = config.customTokens,
            tokenContext = reportTokenCtx,
            engineRules = config.engineRules
        )
    } else {
        baseBlocks
    }

    val hasRegColRules = config.registerHeaders.any { h ->
        !h.deleted && (
            h.staticOverride.isNotBlank() ||
                h.conditionalRules.isNotEmpty() ||
                (h.id != "cb" && h.format != com.example.core.model.TokenFormat.RAW && h.format != com.example.core.model.TokenFormat.HHMM)
            )
    }
    val finalBlocks = if (!hasRegColRules) {
        rawFinalBlocks
    } else {
        val regRulesCtx = TokenEvalContext(
            date = "",
            mode = "R",
            feeders = feeders,
            validatedEvents = finalValidated,
            registerBlocks = rawFinalBlocks,
            report33Rows = finalReport33Rows,
            errorCount = errorCount,
            remarksTemplates = config.remarksTemplates,
            dropdowns = config.dropdowns
        )
        applyRegisterColumnRules(
            blocks = rawFinalBlocks,
            headers = config.registerHeaders,
            feeders = feeders,
            customTokens = config.customTokens,
            tokenContext = regRulesCtx
        )
    }

    val registerHighlights = LinkedHashMap<String, com.example.core.model.HighlightResult>()
    if (config.registerHighlightRules.isNotEmpty()) {
        for (block in finalBlocks) {
            block.rows.forEachIndexed { rIdx, row ->
                val fields = ExtraAndHighlightEngine.buildRegisterRowFields(block, row)
                val hl = ExtraAndHighlightEngine.evaluateHighlightRules(
                    rules = config.registerHighlightRules,
                    fields = fields,
                    allowCountAsError = false
                )
                if (hl != null) {
                    registerHighlights[ExtraAndHighlightEngine.registerRowHighlightKey(block.cbNo, rIdx)] = hl
                }
            }
        }
    }

    return WorkbookOutput(
        isReportMode = true,
        validatedEvents = finalValidated,
        registerBlocks = finalBlocks,
        report33Rows = finalReport33Rows,
        validCount = validEvents.size,
        errorCount = errorCount,
        eventHighlights = eventHighlights,
        feederHighlights = feederHighlights,
        registerHighlights = registerHighlights,
        report33Highlights = report33Highlights,
        eventExtraValues = eventExtraValues,
        feederExtraValues = feederExtraValues
    )
}

fun applyReport33ColumnRules(
    rows: List<Report33Row>,
    headers: List<com.example.core.model.Report33HeaderConfig>,
    feeders: List<FeederRow>,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext
): List<Report33Row> {
    val activeById = headers.filter { !it.deleted }.associateBy { it.id }
    val feederByCb = feeders.associateBy { it.cbNo.trim() }
    val allTokensByKey = customTokens.associateBy { it.key.lowercase() }
    val builtInsLower = setOf(
        "value", "cb", "cbno", "feeder", "substation", "feederdisplay",
        "scheduledsupply", "actualsupply", "compensated", "reason", "remarks"
    )

    fun resolveExpr(rawExpr: String, row: Report33Row, currentVal: String, feederId: String?): String {
        val withRow = rawExpr
            .replace(Regex("\\{value\\}", RegexOption.IGNORE_CASE), currentVal)
            .replace(Regex("\\{cb\\}", RegexOption.IGNORE_CASE), row.cbNo)
            .replace(Regex("\\{cbNo\\}", RegexOption.IGNORE_CASE), row.cbNo)
            .replace(Regex("\\{feeder\\}", RegexOption.IGNORE_CASE), row.feederDisplay)
            .replace(Regex("\\{feederDisplay\\}", RegexOption.IGNORE_CASE), row.feederDisplay)
            .replace(Regex("\\{substation\\}", RegexOption.IGNORE_CASE), row.substation)
            .replace(Regex("\\{scheduledSupply\\}", RegexOption.IGNORE_CASE), row.scheduledSupply)
            .replace(Regex("\\{actualSupply\\}", RegexOption.IGNORE_CASE), row.actualSupply)
            .replace(Regex("\\{compensated\\}", RegexOption.IGNORE_CASE), row.compensated)
            .replace(Regex("\\{reason\\}", RegexOption.IGNORE_CASE), row.reason)
            .replace(Regex("\\{remarks\\}", RegexOption.IGNORE_CASE), row.remarks)
        return if (withRow.contains('{') && customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = withRow,
                tokens = customTokens,
                context = tokenContext,
                rowFeederId = feederId,
                rowCbNo = row.cbNo,
                builtInKeysLower = builtInsLower
            )
        } else {
            withRow
        }
    }

    fun formatValue(value: String, fmt: com.example.core.model.TokenFormat): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty() || fmt == com.example.core.model.TokenFormat.RAW) return value
        val mins = parseReport33DurationMinutes(trimmed) ?: return value
        return when (fmt) {
            com.example.core.model.TokenFormat.HHMM -> minutesToHHMM(mins)
            com.example.core.model.TokenFormat.DOT -> formatSupplyHoursDotMinutes(mins)
            com.example.core.model.TokenFormat.MINUTES -> mins.toString()
            com.example.core.model.TokenFormat.RAW -> value
        }
    }

    fun applyForCol(colId: String, currentVal: String, row: Report33Row, feederId: String?): String {
        val h = activeById[colId] ?: return currentVal
        var out = currentVal
        if (h.overrideExpr.isNotBlank()) {
            out = resolveExpr(h.overrideExpr, row, out, feederId)
        }
        if (h.conditionalRules.isNotEmpty()) {
            val spec = com.example.core.model.ConditionalTokenSpec(
                branches = h.conditionalRules,
                elseValue = out
            )
            val synthetic = CustomTokenConfig(
                id = "r33_col_${colId}",
                key = "r33_col_${colId}",
                description = h.label.ifBlank { colId },
                conditionalSpec = spec
            )
            val res = ConditionalTokenEvaluator.evaluate(
                token = synthetic,
                spec = spec,
                context = tokenContext,
                allTokensByKey = allTokensByKey,
                rowFeederId = feederId,
                rowCbNo = row.cbNo,
                visiting = mutableSetOf("r33_col_${colId.lowercase()}"),
                resolveNested = { resolveExpr(it, row, out, feederId) }
            )
            out = res.resolvedValue
        }
        if (out.isBlank() && h.defaultValue.isNotBlank()) {
            out = h.defaultValue
        }
        if (h.format != com.example.core.model.TokenFormat.RAW) {
            out = formatValue(out, h.format)
        }
        return out
    }

    return rows.map { row ->
        val feederId = feederByCb[row.cbNo.trim()]?.id
        row.copy(
            substation = applyForCol("substation", row.substation, row, feederId),
            feederDisplay = applyForCol("feederDisplay", row.feederDisplay, row, feederId),
            scheduledSupply = applyForCol("scheduledSupply", row.scheduledSupply, row, feederId),
            actualSupply = applyForCol("actualSupply", row.actualSupply, row, feederId),
            compensated = applyForCol("compensated", row.compensated, row, feederId),
            reason = applyForCol("reason", row.reason, row, feederId),
            remarks = applyForCol("remarks", row.remarks, row, feederId)
        )
    }
}

val REGISTER_OVERRIDE_BUILT_INS: Set<String> = setOf(
    "value", "cb", "cbno", "feeder", "feedername", "heading", "note",
    "tripse", "triptak", "tripdur", "tripflag",
    "bdse", "bdtak", "bddur", "bdreason",
    "sdse", "sdtak", "sddur", "sdreason",
    "rose", "rotak", "rodur", "rotype", "roreason",
    "totalwithro", "totalwithoutro", "usefulsupply"
)

fun applyRegisterColumnRules(
    blocks: List<com.example.core.model.RegisterBlock>,
    headers: List<com.example.core.model.RegisterHeaderConfig>,
    feeders: List<FeederRow>,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext
): List<com.example.core.model.RegisterBlock> {
    val activeById = headers.filter { !it.deleted }.associateBy { it.id }
    val feederByCb = feeders.associateBy { it.cbNo.trim() }
    val allTokensByKey = customTokens.associateBy { it.key.lowercase() }

    fun resolveExpr(
        rawExpr: String,
        block: com.example.core.model.RegisterBlock,
        row: com.example.core.model.RegisterRow,
        currentVal: String,
        feederId: String?
    ): String {
        val withRow = rawExpr
            .replace(Regex("\\{value\\}", RegexOption.IGNORE_CASE), currentVal)
            .replace(Regex("\\{cb\\}", RegexOption.IGNORE_CASE), block.cbNo)
            .replace(Regex("\\{cbNo\\}", RegexOption.IGNORE_CASE), block.cbNo)
            .replace(Regex("\\{feeder\\}", RegexOption.IGNORE_CASE), block.feederName)
            .replace(Regex("\\{feederName\\}", RegexOption.IGNORE_CASE), block.feederName)
            .replace(Regex("\\{heading\\}", RegexOption.IGNORE_CASE), block.heading)
            .replace(Regex("\\{note\\}", RegexOption.IGNORE_CASE), block.note)
            .replace(Regex("\\{tripSe\\}", RegexOption.IGNORE_CASE), row.trip?.se.orEmpty())
            .replace(Regex("\\{tripTak\\}", RegexOption.IGNORE_CASE), row.trip?.tak.orEmpty())
            .replace(Regex("\\{tripDur\\}", RegexOption.IGNORE_CASE), row.trip?.dur.orEmpty())
            .replace(Regex("\\{tripFlag\\}", RegexOption.IGNORE_CASE), row.trip?.flag.orEmpty())
            .replace(Regex("\\{bdSe\\}", RegexOption.IGNORE_CASE), row.bd?.se.orEmpty())
            .replace(Regex("\\{bdTak\\}", RegexOption.IGNORE_CASE), row.bd?.tak.orEmpty())
            .replace(Regex("\\{bdDur\\}", RegexOption.IGNORE_CASE), row.bd?.dur.orEmpty())
            .replace(Regex("\\{bdReason\\}", RegexOption.IGNORE_CASE), row.bd?.reason.orEmpty())
            .replace(Regex("\\{sdSe\\}", RegexOption.IGNORE_CASE), row.sd?.se.orEmpty())
            .replace(Regex("\\{sdTak\\}", RegexOption.IGNORE_CASE), row.sd?.tak.orEmpty())
            .replace(Regex("\\{sdDur\\}", RegexOption.IGNORE_CASE), row.sd?.dur.orEmpty())
            .replace(Regex("\\{sdReason\\}", RegexOption.IGNORE_CASE), row.sd?.reason.orEmpty())
            .replace(Regex("\\{roSe\\}", RegexOption.IGNORE_CASE), row.ro?.se.orEmpty())
            .replace(Regex("\\{roTak\\}", RegexOption.IGNORE_CASE), row.ro?.tak.orEmpty())
            .replace(Regex("\\{roDur\\}", RegexOption.IGNORE_CASE), row.ro?.dur.orEmpty())
            .replace(Regex("\\{roType\\}", RegexOption.IGNORE_CASE), row.ro?.type.orEmpty())
            .replace(Regex("\\{roReason\\}", RegexOption.IGNORE_CASE), row.ro?.reason.orEmpty())
            .replace(Regex("\\{totalWithRo\\}", RegexOption.IGNORE_CASE), row.totalWithRo)
            .replace(Regex("\\{totalWithoutRo\\}", RegexOption.IGNORE_CASE), row.totalWithoutRo)
            .replace(Regex("\\{usefulSupply\\}", RegexOption.IGNORE_CASE), row.usefulSupply)
        return if (withRow.contains('{') && customTokens.isNotEmpty()) {
            TokenEngine.interpolateWithTokens(
                template = withRow,
                tokens = customTokens,
                context = tokenContext,
                rowFeederId = feederId,
                rowCbNo = block.cbNo,
                builtInKeysLower = REGISTER_OVERRIDE_BUILT_INS
            )
        } else {
            withRow
        }
    }

    fun formatValue(value: String, fmt: com.example.core.model.TokenFormat): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty() || trimmed == "-" || trimmed.equals("NIL", ignoreCase = true) || fmt == com.example.core.model.TokenFormat.RAW) {
            return value
        }
        val mins = parseReport33DurationMinutes(trimmed) ?: return value
        return when (fmt) {
            com.example.core.model.TokenFormat.HHMM -> minutesToHHMM(mins)
            com.example.core.model.TokenFormat.DOT -> formatSupplyHoursDotMinutes(mins)
            com.example.core.model.TokenFormat.MINUTES -> mins.toString()
            com.example.core.model.TokenFormat.RAW -> value
        }
    }

    fun applyForCol(
        colId: String,
        currentVal: String,
        block: com.example.core.model.RegisterBlock,
        row: com.example.core.model.RegisterRow,
        feederId: String?
    ): String {
        val h = activeById[colId] ?: return currentVal
        var out = currentVal
        if (h.staticOverride.isNotBlank()) {
            out = resolveExpr(h.staticOverride, block, row, out, feederId)
        }
        if (h.conditionalRules.isNotEmpty()) {
            val spec = com.example.core.model.ConditionalTokenSpec(
                branches = h.conditionalRules,
                elseValue = out
            )
            val synthetic = CustomTokenConfig(
                id = "reg_col_${colId}",
                key = "reg_col_${colId}",
                description = h.label.ifBlank { colId },
                conditionalSpec = spec
            )
            val res = ConditionalTokenEvaluator.evaluate(
                token = synthetic,
                spec = spec,
                context = tokenContext,
                allTokensByKey = allTokensByKey,
                rowFeederId = feederId,
                rowCbNo = block.cbNo,
                visiting = mutableSetOf("reg_col_${colId.lowercase()}"),
                resolveNested = { resolveExpr(it, block, row, out, feederId) }
            )
            out = res.resolvedValue
        }
        if (colId != "cb" && h.format != com.example.core.model.TokenFormat.RAW) {
            out = formatValue(out, h.format)
        }
        return out
    }

    return blocks.map { block ->
        val feederId = feederByCb[block.cbNo.trim()]?.id
        val updatedRows = block.rows.mapIndexed { rIdx, row ->
            val newCb = if (rIdx == 0) applyForCol("cb", row.cbDisplay, block, row, feederId) else row.cbDisplay
            val newTrip = row.trip?.let { it.copy(dur = applyForCol("trip", it.dur, block, row, feederId)) }
            val newBd = row.bd?.let { it.copy(dur = applyForCol("bd", it.dur, block, row, feederId)) }
            val newSd = row.sd?.let { it.copy(dur = applyForCol("sd", it.dur, block, row, feederId)) }
            val newRo = row.ro?.let { it.copy(dur = applyForCol("ro", it.dur, block, row, feederId)) }
            val newWithRo = if (rIdx == 0) applyForCol("totalWithRo", row.totalWithRo, block, row, feederId) else row.totalWithRo
            val newWithoutRo = if (rIdx == 0) applyForCol("totalWithoutRo", row.totalWithoutRo, block, row, feederId) else row.totalWithoutRo
            val newUseful = if (rIdx == 0) applyForCol("usefulSupply", row.usefulSupply, block, row, feederId) else row.usefulSupply
            row.copy(
                cbDisplay = newCb,
                trip = newTrip,
                bd = newBd,
                sd = newSd,
                ro = newRo,
                totalWithRo = newWithRo,
                totalWithoutRo = newWithoutRo,
                usefulSupply = newUseful
            )
        }
        block.copy(rows = updatedRows)
    }
}

private fun parseReport33DurationMinutes(raw: String): Int? {
    val s = raw.trim()
    if (s.isEmpty()) return null
    if (s.contains(':')) {
        val parts = s.split(':')
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return h * 60 + m
    }
    if (s.contains('.')) {
        val parts = s.split('.')
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val mStr = parts.getOrNull(1).orEmpty().padEnd(2, '0').take(2)
        val m = mStr.toIntOrNull() ?: return null
        return h * 60 + m
    }
    val n = s.toIntOrNull() ?: return null
    if (s.length == 4 && n >= 0) {
        val hh = n / 100
        val mm = n % 100
        return if (hh in 0..24 && mm in 0..59 && !(hh == 24 && mm > 0)) hh * 60 + mm else null
    }
    return n * 60
}
