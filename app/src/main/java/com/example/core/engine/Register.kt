package com.example.core.engine

import com.example.core.model.CustomRegOp
import com.example.core.model.CustomRegScope
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EngineRulesConfig
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.Interval
import com.example.core.model.ParsedValidEvent
import com.example.core.model.RegisterBdCell
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterRoCell
import com.example.core.model.RegisterRow
import com.example.core.model.RegisterSdCell
import com.example.core.model.RegisterSubColMode
import com.example.core.model.RegisterSubColRule
import com.example.core.model.RegisterTripCell
import com.example.core.model.SideCode
import com.example.core.model.TokenFormat
import com.example.core.model.ValidatedEvent

internal fun isRosterType(t: EventTypeCode): Boolean =
    t == EventTypeCode.RO || t == EventTypeCode.OP || t == EventTypeCode.FR

internal fun typePriority(t: EventTypeCode): Int = when (t) {
    EventTypeCode.TR, EventTypeCode.TRBD -> 0
    EventTypeCode.BD -> 1
    EventTypeCode.SD -> 2
    EventTypeCode.RO, EventTypeCode.OP, EventTypeCode.FR -> 3
    EventTypeCode.JB -> 4
}

internal fun sortEventsTimeOrder(events: List<ParsedValidEvent>): List<ParsedValidEvent> =
    events.sortedWith(
        compareBy<ParsedValidEvent> { it.seMin }
            .thenBy { typePriority(it.normalizedType) }
            .thenBy { it.entryIndex }
    )

internal fun toParsedValidEvents(validated: List<ValidatedEvent>): List<ParsedValidEvent> =
    validated.filter { it.isValid }.map { v ->
        ParsedValidEvent(
            id = v.id,
            entryIndex = v.entryIndex,
            cbNo = v.cbNo,
            normalizedType = v.normalizedType!!,
            customTypeCode = v.customTypeCode,
            seMin = v.seMin!!,
            takMin = v.takMin!!,
            seHHMM = v.seHHMM!!,
            takHHMM = v.takHHMM!!,
            flag = v.flag,
            side = v.side,
            rawSide = v.rawSide,
            reason = v.reason,
            resolvedJbCb = v.resolvedJbCb
        )
    }

internal fun buildFedFeederNote(feedEvents: List<ParsedValidEvent>): String {
    if (feedEvents.isEmpty()) return ""
    val sorted = feedEvents.sortedWith(
        compareBy<ParsedValidEvent> { it.seMin }.thenBy { it.entryIndex }
    )
    return sorted.joinToString(", ") { ev ->
        when {
            ev.seMin == 0 && ev.takMin == 1440 -> "feeding from jack bus"
            ev.takMin == 1440 -> "at ${ev.seHHMM}hrs start feeding from jack bus"
            else -> "fed from jack bus ${ev.seHHMM} to ${ev.takHHMM}"
        }
    }
}

internal fun buildJackBusNote(
    feedEvents: List<ParsedValidEvent>,
    feederMap: Map<String, FeederRow>
): String {
    if (feedEvents.isEmpty()) return ""
    val sorted = feedEvents.sortedWith(
        compareBy<ParsedValidEvent> { it.seMin }
            .thenBy { it.takMin }
            .thenBy { it.entryIndex }
    )
    val parts = sorted.map { ev ->
        val fName = feederMap[ev.cbNo]?.name?.trim().orEmpty()
        val label = if (fName.isNotEmpty()) "$fName (CB-${ev.cbNo})" else "(CB-${ev.cbNo})"
        when {
            ev.seMin == 0 && ev.takMin == 1440 -> "$label feeding (lagatar)"
            ev.takMin == 1440 -> "$label start feeding from ${ev.seHHMM}hrs"
            else -> "$label fed ${ev.seHHMM} to ${ev.takHHMM}"
        }
    }
    return "Jack Bus ne feed kiya: ${parts.joinToString(", ")}"
}

private class InternalRowSlot(
    var trip: ParsedValidEvent? = null,
    var bd: ParsedValidEvent? = null,
    var trbd: ParsedValidEvent? = null,
    var sd: ParsedValidEvent? = null,
    var ro: ParsedValidEvent? = null,
    val rowEvents: MutableList<ParsedValidEvent> = ArrayList()
)

private fun matchesColTypes(ev: ParsedValidEvent, types: List<String>): Boolean {
    if (types.isEmpty()) return false
    if (types.any { it.trim().equals("ALL", ignoreCase = true) }) return true
    val code = (ev.customTypeCode ?: ev.normalizedType.name).uppercase()
    return types.any { it.trim().equals(code, ignoreCase = true) }
}

private fun formatCustomRegMinutes(mins: Int, format: TokenFormat): String {
    val safe = mins.coerceAtLeast(0)
    return when (format) {
        TokenFormat.DOT -> formatSupplyHoursDotMinutes(safe)
        TokenFormat.MINUTES -> "${safe}m"
        TokenFormat.HHMM, TokenFormat.RAW -> minutesToHHMM(safe)
    }
}

private fun computeCustomRegValue(
    col: CustomRegisterColumnConfig,
    rowIndex: Int,
    rowEvents: List<ParsedValidEvent>,
    ownEvents: List<ParsedValidEvent>,
    feederId: String,
    cbNo: String,
    customTokens: List<CustomTokenConfig>,
    tokenCtx: TokenEvalContext?
): String {
    if (col.scope == CustomRegScope.PER_FEEDER && rowIndex > 0) return ""
    val sourceEvents = if (col.scope == CustomRegScope.PER_FEEDER) ownEvents else rowEvents

    if (col.operation == CustomRegOp.STATIC) {
        val raw = col.staticText
        return if (tokenCtx != null && customTokens.isNotEmpty() && raw.contains('{')) {
            TokenEngine.interpolateWithTokens(
                template = raw,
                tokens = customTokens,
                context = tokenCtx,
                rowFeederId = feederId.ifBlank { null },
                rowCbNo = cbNo
            )
        } else {
            raw
        }
    }

    val matched = sourceEvents.filter { matchesColTypes(it, col.types) }

    return when (col.operation) {
        CustomRegOp.STATIC -> col.staticText
        CustomRegOp.COUNT -> {
            if (col.scope == CustomRegScope.PER_ROW && matched.isEmpty()) ""
            else matched.size.toString()
        }
        CustomRegOp.FLAGS_REASONS -> {
            if (matched.isEmpty()) ""
            else matched.mapNotNull { ev ->
                val sideStr = if (ev.side != SideCode.NONE) ev.side.code else ev.rawSide.trim()
                val combined = listOf(ev.flag.trim(), ev.reason.trim(), sideStr).filter { it.isNotEmpty() }.joinToString(" ")
                combined.ifEmpty { null }
            }.distinct().joinToString(", ")
        }
        CustomRegOp.SUM_DURATION -> {
            if (col.scope == CustomRegScope.PER_ROW && matched.isEmpty()) return ""
            val mins = if (col.scope == CustomRegScope.PER_FEEDER) {
                totalMinutes(mergeIntervals(matched.map { Interval(it.seMin, it.takMin) }))
            } else {
                matched.sumOf { (it.takMin - it.seMin).coerceAtLeast(0) }
            }
            formatCustomRegMinutes(mins, col.format)
        }
        CustomRegOp.SUBTRACT_FROM_24H -> {
            if (col.scope == CustomRegScope.PER_ROW && matched.isEmpty()) return ""
            val mins = if (col.scope == CustomRegScope.PER_FEEDER) {
                totalMinutes(mergeIntervals(matched.map { Interval(it.seMin, it.takMin) }))
            } else {
                matched.sumOf { (it.takMin - it.seMin).coerceAtLeast(0) }
            }
            formatCustomRegMinutes((1440 - mins).coerceAtLeast(0), col.format)
        }
        CustomRegOp.SUBTRACT_TYPES -> {
            val matchedSub = sourceEvents.filter { matchesColTypes(it, col.subtractTypes) }
            if (col.scope == CustomRegScope.PER_ROW && matched.isEmpty() && matchedSub.isEmpty()) return ""
            val minsA = if (col.scope == CustomRegScope.PER_FEEDER) {
                totalMinutes(mergeIntervals(matched.map { Interval(it.seMin, it.takMin) }))
            } else {
                matched.sumOf { (it.takMin - it.seMin).coerceAtLeast(0) }
            }
            val minsB = if (col.scope == CustomRegScope.PER_FEEDER) {
                totalMinutes(mergeIntervals(matchedSub.map { Interval(it.seMin, it.takMin) }))
            } else {
                matchedSub.sumOf { (it.takMin - it.seMin).coerceAtLeast(0) }
            }
            formatCustomRegMinutes((minsA - minsB).coerceAtLeast(0), col.format)
        }
    }
}

private fun eventReasonColValue(ev: ParsedValidEvent?): String {
    if (ev == null) return ""
    return ev.rawSide.trim().ifBlank { if (ev.side != SideCode.NONE) ev.side.code else "" }
}

private fun combineReasonWithRemark(
    base: String,
    remark: String,
    attachRemark: Boolean,
    separator: String
): String {
    val cleanBase = base.trim()
    if (!attachRemark) return cleanBase
    val cleanRemark = remark.trim()
    if (cleanRemark.isEmpty()) return cleanBase
    if (cleanBase.isEmpty()) return cleanRemark
    return "$cleanBase$separator$cleanRemark"
}

private fun pickEventField(ev: ParsedValidEvent?, field: String, separator: String = " - "): String {
    if (ev == null) return ""
    return when (field.trim().lowercase()) {
        "se" -> ev.seHHMM
        "tak" -> ev.takHHMM
        "dur" -> minutesToHHMM((ev.takMin - ev.seMin).coerceAtLeast(0))
        "flag" -> ev.flag
        "reason" -> ev.reason
        "side" -> eventReasonColValue(ev)
        "side_and_reason" -> combineReasonWithRemark(
            base = eventReasonColValue(ev),
            remark = ev.reason,
            attachRemark = true,
            separator = separator
        )
        "type" -> ev.customTypeCode ?: ev.normalizedType.name
        "cbno", "cb" -> ev.cbNo
        "jackbuscb" -> ev.resolvedJbCb.orEmpty()
        else -> ""
    }
}

private fun evalRegisterSubColRule(
    rule: RegisterSubColRule?,
    defaultVal: String,
    primaryEvent: ParsedValidEvent?,
    rowEvents: List<ParsedValidEvent>,
    ownEvents: List<ParsedValidEvent>,
    vars: Map<String, String>,
    dayMinutes: Int
): String {
    val sep = rule?.remarkSeparator ?: " - "
    val baseResult = if (rule == null || rule.mode == RegisterSubColMode.DEFAULT) {
        defaultVal
    } else {
        when (rule.mode) {
            RegisterSubColMode.DEFAULT -> defaultVal
            RegisterSubColMode.STATIC -> rule.staticValue
            RegisterSubColMode.EVENT_FIELD -> {
                if (rule.field.isBlank()) defaultVal else pickEventField(primaryEvent, rule.field, sep)
            }
            RegisterSubColMode.FORMULA -> {
                if (rule.formula.isBlank()) defaultVal
                else {
                    val evalVars = if (primaryEvent != null) {
                        vars + mapOf(
                            "side" to eventReasonColValue(primaryEvent),
                            "evRemark" to primaryEvent.reason
                        )
                    } else vars
                    val res = FormulaEngine.evaluate(rule.formula, evalVars)
                    if (res.error != null) defaultVal
                    else if (rule.format != TokenFormat.RAW && res.number != null) {
                        formatCustomRegMinutes(res.number.toInt(), rule.format)
                    } else res.text
                }
            }
            RegisterSubColMode.SUM_TYPES -> {
                val matched = ownEvents.filter { matchesColTypes(it, rule.types) }
                val mins = totalMinutes(mergeIntervals(matched.map { Interval(it.seMin, it.takMin) }))
                formatCustomRegMinutes(mins, if (rule.format == TokenFormat.RAW) TokenFormat.HHMM else rule.format)
            }
            RegisterSubColMode.SUBTRACT_TYPES -> {
            val minsA = totalMinutes(mergeIntervals(ownEvents.filter { matchesColTypes(it, rule.types) }.map { Interval(it.seMin, it.takMin) }))
            val minsB = totalMinutes(mergeIntervals(ownEvents.filter { matchesColTypes(it, rule.subtractTypes) }.map { Interval(it.seMin, it.takMin) }))
            formatCustomRegMinutes((minsA - minsB).coerceAtLeast(0), if (rule.format == TokenFormat.RAW) TokenFormat.HHMM else rule.format)
        }
        RegisterSubColMode.SUBTRACT_FROM_DAY -> {
            val matched = ownEvents.filter { matchesColTypes(it, rule.types) }
            val mins = totalMinutes(mergeIntervals(matched.map { Interval(it.seMin, it.takMin) }))
            formatCustomRegMinutes((dayMinutes - mins).coerceAtLeast(0), if (rule.format == TokenFormat.RAW) TokenFormat.HHMM else rule.format)
        }
        }
    }
    return if (rule?.attachRemark == true && primaryEvent != null &&
        !(rule.mode == RegisterSubColMode.EVENT_FIELD &&
            (rule.field.equals("side_and_reason", ignoreCase = true) || rule.field.equals("reason", ignoreCase = true)))
    ) {
        combineReasonWithRemark(baseResult, primaryEvent.reason, attachRemark = true, separator = sep)
    } else {
        baseResult
    }
}

fun buildRegisterBlocks(
    validEvents: List<ParsedValidEvent>,
    feeders: List<FeederRow>,
    customColumns: List<CustomRegisterColumnConfig> = emptyList(),
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    engineRules: EngineRulesConfig = EngineRulesConfig()
): List<RegisterBlock> {
    val feederMap = LinkedHashMap<String, FeederRow>()
    for (f in feeders) {
        val cb = f.cbNo.trim()
        if (cb.isNotEmpty() && !feederMap.containsKey(cb)) {
            feederMap[cb] = f
        }
    }

    val ownEventsByCb = HashMap<String, MutableList<ParsedValidEvent>>()
    val fedByJbEventsByCb = HashMap<String, MutableList<ParsedValidEvent>>()
    val jbOutEventsByJbCb = HashMap<String, MutableList<ParsedValidEvent>>()
    val activeCbSet = LinkedHashSet<String>()

    for (ev in validEvents) {
        if (ev.customTypeCode == null && ev.normalizedType == EventTypeCode.JB) {
            activeCbSet.add(ev.cbNo)
            fedByJbEventsByCb.getOrPut(ev.cbNo) { ArrayList() }.add(ev)

            val jbCb = ev.resolvedJbCb
            if (!jbCb.isNullOrEmpty()) {
                activeCbSet.add(jbCb)
                jbOutEventsByJbCb.getOrPut(jbCb) { ArrayList() }.add(ev)
            }
        } else {
            activeCbSet.add(ev.cbNo)
            ownEventsByCb.getOrPut(ev.cbNo) { ArrayList() }.add(ev)
        }
    }

    val sortedCbs = activeCbSet.sortedWith(::compareCb)
    val blocks = ArrayList<RegisterBlock>(sortedCbs.size)

    for (cbNo in sortedCbs) {
        val feeder = feederMap[cbNo]
        val feederName = feeder?.name?.trim().orEmpty()
        val isJackBus = feeder?.isJackBus?.trim()?.uppercase() == "Y"
        val heading = if (feederName.isNotEmpty()) "► CB-$cbNo $feederName" else "► CB-$cbNo"

        val ownEvents = sortEventsTimeOrder(ownEventsByCb[cbNo].orEmpty())
        val fedEvents = fedByJbEventsByCb[cbNo].orEmpty()
        val jbOutEvents = jbOutEventsByJbCb[cbNo].orEmpty()

        val noteParts = ArrayList<String>()
        if (fedEvents.isNotEmpty()) {
            noteParts.add(buildFedFeederNote(fedEvents))
        }
        if (isJackBus && jbOutEvents.isNotEmpty()) {
            noteParts.add(buildJackBusNote(jbOutEvents, feederMap))
        }
        val note = noteParts.joinToString(" | ")

        // Pack own events into rows
        val packed = ArrayList<InternalRowSlot>()
        for (ev in ownEvents) {
            val last = packed.lastOrNull()
            when {
                ev.customTypeCode != null -> packed.add(InternalRowSlot(rowEvents = arrayListOf(ev)))
                ev.normalizedType == EventTypeCode.TR -> {
                    if (last != null && last.trip == null && last.trbd == null) {
                        last.trip = ev
                        last.rowEvents.add(ev)
                    } else {
                        packed.add(InternalRowSlot(trip = ev, rowEvents = arrayListOf(ev)))
                    }
                }
                ev.normalizedType == EventTypeCode.BD -> {
                    if (last != null && last.bd == null && last.trbd == null) {
                        last.bd = ev
                        last.rowEvents.add(ev)
                    } else {
                        packed.add(InternalRowSlot(bd = ev, rowEvents = arrayListOf(ev)))
                    }
                }
                ev.normalizedType == EventTypeCode.TRBD -> {
                    if (last != null && last.trip == null && last.bd == null && last.trbd == null) {
                        last.trbd = ev
                        last.rowEvents.add(ev)
                    } else {
                        packed.add(InternalRowSlot(trbd = ev, rowEvents = arrayListOf(ev)))
                    }
                }
                ev.normalizedType == EventTypeCode.SD -> {
                    if (last != null && last.sd == null) {
                        last.sd = ev
                        last.rowEvents.add(ev)
                    } else {
                        packed.add(InternalRowSlot(sd = ev, rowEvents = arrayListOf(ev)))
                    }
                }
                isRosterType(ev.normalizedType) -> {
                    if (last != null && last.ro == null) {
                        last.ro = ev
                        last.rowEvents.add(ev)
                    } else {
                        packed.add(InternalRowSlot(ro = ev, rowEvents = arrayListOf(ev)))
                    }
                }
            }
        }

        if (packed.isEmpty()) {
            packed.add(InternalRowSlot())
        }

        // Totals driven by EngineRulesConfig (default values match exact legacy logic)
        val dayMins = engineRules.dayMinutes.coerceAtLeast(60)
        val nilText = engineRules.nilLabel.ifBlank { "NIL" }
        val mergedAllOwn = mergeIntervals(ownEvents.map { Interval(it.seMin, it.takMin) })
        val mergedNonRoOwn = mergeIntervals(
            ownEvents
                .filter { it.customTypeCode != null || !isRosterType(it.normalizedType) }
                .map { Interval(it.seMin, it.takMin) }
        )
        val totalOutageWithRoMins = totalMinutes(mergedAllOwn)
        val totalOutageWithoutRoMins = totalMinutes(mergedNonRoOwn)
        val tripMinsTotal = totalMinutes(mergeIntervals(ownEvents.filter { it.normalizedType == EventTypeCode.TR || it.normalizedType == EventTypeCode.TRBD }.map { Interval(it.seMin, it.takMin) }))
        val bdMinsTotal = totalMinutes(mergeIntervals(ownEvents.filter { it.normalizedType == EventTypeCode.BD || it.normalizedType == EventTypeCode.TRBD }.map { Interval(it.seMin, it.takMin) }))
        val sdMinsTotal = totalMinutes(mergeIntervals(ownEvents.filter { it.normalizedType == EventTypeCode.SD }.map { Interval(it.seMin, it.takMin) }))
        val roMinsTotal = totalMinutes(mergeIntervals(ownEvents.filter { isRosterType(it.normalizedType) }.map { Interval(it.seMin, it.takMin) }))
        val feedMinsTotal = totalMinutes(mergeIntervals(jbOutEvents.map { Interval(it.seMin, it.takMin) }))

        val defaultUsefulMins = if (isJackBus && engineRules.jackBusUsesFeedEvents) {
            if (jbOutEvents.isEmpty()) 0
            else {
                val feedMerged = mergeIntervals(jbOutEvents.map { Interval(it.seMin, it.takMin) })
                totalMinutes(subtractIntervals(feedMerged, mergedAllOwn))
            }
        } else {
            val deduct = if (engineRules.includeRosterInUsefulSupply) totalOutageWithRoMins else totalOutageWithoutRoMins
            dayMins - deduct
        }
        val usefulSupplyDefault = if (defaultUsefulMins <= 0) nilText else minutesToHHMM(defaultUsefulMins)

        val totalWithRoDefault = minutesToHHMM(totalOutageWithRoMins)
        val totalWithoutRoDefault = minutesToHHMM(totalOutageWithoutRoMins)
        val subRules = engineRules.registerSubColumnRules

        val rows = packed.mapIndexed { rowIndex, slot ->
            val tripSource = slot.trbd ?: slot.trip
            val bdSource = slot.trbd ?: slot.bd
            val sdSource = slot.sd
            val roSource = slot.ro

            val baseVars = linkedMapOf(
                "dayMinutes" to dayMins.toString(),
                "outageAll" to totalOutageWithRoMins.toString(),
                "outageNoRo" to totalOutageWithoutRoMins.toString(),
                "tripMins" to tripMinsTotal.toString(),
                "bdMins" to bdMinsTotal.toString(),
                "sdMins" to sdMinsTotal.toString(),
                "roMins" to roMinsTotal.toString(),
                "feedMins" to feedMinsTotal.toString(),
                "usefulMins" to defaultUsefulMins.coerceAtLeast(0).toString(),
                "count" to ownEvents.size.toString(),
                "cbNo" to cbNo,
                "feederName" to feederName
            )

            // Default mapping: Flag -> tripFlag, Events Col F (कारण / Reason) -> bdReason / sdReason / roReason
            val tripSeDef = tripSource?.seHHMM.orEmpty()
            val tripTakDef = when { slot.trbd != null -> "-"; slot.trip != null -> slot.trip!!.takHHMM; else -> "" }
            val tripDurDef = when { slot.trbd != null -> "-"; slot.trip != null -> minutesToHHMM(slot.trip!!.takMin - slot.trip!!.seMin); else -> "" }
            val tripFlagDef = tripSource?.flag.orEmpty()

            val bdSeDef = bdSource?.seHHMM.orEmpty()
            val bdTakDef = bdSource?.takHHMM.orEmpty()
            val bdDurDef = bdSource?.let { minutesToHHMM(it.takMin - it.seMin) }.orEmpty()
            val bdReasonDef = eventReasonColValue(bdSource)

            val sdSeDef = sdSource?.seHHMM.orEmpty()
            val sdTakDef = sdSource?.takHHMM.orEmpty()
            val sdDurDef = sdSource?.let { minutesToHHMM(it.takMin - it.seMin) }.orEmpty()
            val sdReasonDef = eventReasonColValue(sdSource)

            val roSeDef = roSource?.seHHMM.orEmpty()
            val roTakDef = roSource?.takHHMM.orEmpty()
            val roDurDef = roSource?.let { minutesToHHMM(it.takMin - it.seMin) }.orEmpty()
            val roTypeDef = roSource?.normalizedType?.name.orEmpty()
            val roReasonDef = eventReasonColValue(roSource)

            baseVars["tripSe"] = tripSeDef
            baseVars["tripTak"] = tripTakDef
            baseVars["tripDur"] = tripDurDef
            baseVars["tripFlag"] = tripFlagDef
            baseVars["bdSe"] = bdSeDef
            baseVars["bdTak"] = bdTakDef
            baseVars["bdDur"] = bdDurDef
            baseVars["bdReason"] = bdReasonDef
            baseVars["sdSe"] = sdSeDef
            baseVars["sdTak"] = sdTakDef
            baseVars["sdDur"] = sdDurDef
            baseVars["sdReason"] = sdReasonDef
            baseVars["roSe"] = roSeDef
            baseVars["roTak"] = roTakDef
            baseVars["roDur"] = roDurDef
            baseVars["roType"] = roTypeDef
            baseVars["roReason"] = roReasonDef

            val tripSe = evalRegisterSubColRule(subRules["tripSe"], tripSeDef, tripSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val tripTak = evalRegisterSubColRule(subRules["tripTak"], tripTakDef, tripSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val tripDur = evalRegisterSubColRule(subRules["tripDur"], tripDurDef, tripSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val tripFlag = evalRegisterSubColRule(subRules["tripFlag"], tripFlagDef, tripSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val tripCell = if (tripSource != null || tripSe.isNotEmpty() || tripTak.isNotEmpty() || tripDur.isNotEmpty() || tripFlag.isNotEmpty()) {
                RegisterTripCell(se = tripSe, tak = tripTak, dur = tripDur, flag = tripFlag)
            } else null

            val bdSe = evalRegisterSubColRule(subRules["bdSe"], bdSeDef, bdSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val bdTak = evalRegisterSubColRule(subRules["bdTak"], bdTakDef, bdSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val bdDur = evalRegisterSubColRule(subRules["bdDur"], bdDurDef, bdSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val bdReason = evalRegisterSubColRule(subRules["bdReason"], bdReasonDef, bdSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val bdCell = if (bdSource != null || bdSe.isNotEmpty() || bdTak.isNotEmpty() || bdDur.isNotEmpty() || bdReason.isNotEmpty()) {
                RegisterBdCell(se = bdSe, tak = bdTak, dur = bdDur, reason = bdReason)
            } else null

            val sdSe = evalRegisterSubColRule(subRules["sdSe"], sdSeDef, sdSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val sdTak = evalRegisterSubColRule(subRules["sdTak"], sdTakDef, sdSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val sdDur = evalRegisterSubColRule(subRules["sdDur"], sdDurDef, sdSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val sdReason = evalRegisterSubColRule(subRules["sdReason"], sdReasonDef, sdSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val sdCell = if (sdSource != null || sdSe.isNotEmpty() || sdTak.isNotEmpty() || sdDur.isNotEmpty() || sdReason.isNotEmpty()) {
                RegisterSdCell(se = sdSe, tak = sdTak, dur = sdDur, reason = sdReason)
            } else null

            val roSe = evalRegisterSubColRule(subRules["roSe"], roSeDef, roSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val roTak = evalRegisterSubColRule(subRules["roTak"], roTakDef, roSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val roDur = evalRegisterSubColRule(subRules["roDur"], roDurDef, roSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val roType = evalRegisterSubColRule(subRules["roType"], roTypeDef, roSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val roReason = evalRegisterSubColRule(subRules["roReason"], roReasonDef, roSource, slot.rowEvents, ownEvents, baseVars, dayMins)
            val roCell = if (roSource != null || roSe.isNotEmpty() || roTak.isNotEmpty() || roDur.isNotEmpty() || roType.isNotEmpty() || roReason.isNotEmpty()) {
                RegisterRoCell(se = roSe, tak = roTak, dur = roDur, type = roType, reason = roReason)
            } else null

            val customVals = if (customColumns.isEmpty()) {
                emptyMap()
            } else {
                val map = LinkedHashMap<String, String>(customColumns.size)
                for (c in customColumns) {
                    if (!c.visible) continue
                    map[c.id] = computeCustomRegValue(
                        col = c,
                        rowIndex = rowIndex,
                        rowEvents = slot.rowEvents,
                        ownEvents = ownEvents,
                        feederId = feeder?.id.orEmpty(),
                        cbNo = cbNo,
                        customTokens = customTokens,
                        tokenCtx = tokenContext
                    )
                }
                map
            }

            val totalWithRoStr = if (rowIndex == 0) {
                evalRegisterSubColRule(subRules["totalWithRo"], totalWithRoDefault, null, slot.rowEvents, ownEvents, baseVars, dayMins)
            } else ""
            val totalWithoutRoStr = if (rowIndex == 0) {
                evalRegisterSubColRule(subRules["totalWithoutRo"], totalWithoutRoDefault, null, slot.rowEvents, ownEvents, baseVars, dayMins)
            } else ""
            val usefulSupplyStr = if (rowIndex == 0) {
                evalRegisterSubColRule(subRules["usefulSupply"], usefulSupplyDefault, null, slot.rowEvents, ownEvents, baseVars, dayMins)
            } else ""

            RegisterRow(
                cbDisplay = if (rowIndex == 0) "CB-$cbNo" else "",
                trip = tripCell,
                bd = bdCell,
                sd = sdCell,
                ro = roCell,
                totalWithRo = totalWithRoStr,
                totalWithoutRo = totalWithoutRoStr,
                usefulSupply = usefulSupplyStr,
                customValues = customVals
            )
        }

        blocks.add(
            RegisterBlock(
                cbNo = cbNo,
                feederName = feederName,
                heading = heading,
                note = note,
                rows = rows
            )
        )
    }

    return blocks
}
