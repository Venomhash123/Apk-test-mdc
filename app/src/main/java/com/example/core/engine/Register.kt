package com.example.core.engine

import com.example.core.model.CustomRegOp
import com.example.core.model.CustomRegScope
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.Interval
import com.example.core.model.ParsedValidEvent
import com.example.core.model.RegisterBdCell
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterRoCell
import com.example.core.model.RegisterRow
import com.example.core.model.RegisterSdCell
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
                val combined = listOf(ev.flag.trim(), sideStr).filter { it.isNotEmpty() }.joinToString(" ")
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

private fun formatFlagAndSide(
    trip: ParsedValidEvent?,
    bd: ParsedValidEvent?,
    trbd: ParsedValidEvent?
): String {
    val parts = ArrayList<String>()
    if (trbd != null) {
        if (trbd.flag.isNotEmpty()) parts.add(trbd.flag)
        if (trbd.side != SideCode.NONE) {
            parts.add(if (trbd.side == SideCode.D) "d end" else "t end")
        }
        return parts.joinToString(", ")
    }

    val trFlag = trip?.flag.orEmpty()
    val bdFlag = bd?.flag.orEmpty()
    if (trFlag.isNotEmpty()) parts.add(trFlag)
    if (bdFlag.isNotEmpty() && !bdFlag.equals(trFlag, ignoreCase = true)) {
        parts.add(bdFlag)
    }
    if (bd != null && bd.side != SideCode.NONE) {
        parts.add(if (bd.side == SideCode.D) "d end" else "t end")
    }
    return parts.joinToString(", ")
}

fun buildRegisterBlocks(
    validEvents: List<ParsedValidEvent>,
    feeders: List<FeederRow>,
    customColumns: List<CustomRegisterColumnConfig> = emptyList(),
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null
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

        // Totals
        val mergedAllOwn = mergeIntervals(ownEvents.map { Interval(it.seMin, it.takMin) })
        val mergedNonRoOwn = mergeIntervals(
            ownEvents
                .filter { it.customTypeCode != null || !isRosterType(it.normalizedType) }
                .map { Interval(it.seMin, it.takMin) }
        )
        val totalOutageWithRoMins = totalMinutes(mergedAllOwn)
        val totalOutageWithoutRoMins = totalMinutes(mergedNonRoOwn)

        val usefulSupplyText = if (isJackBus) {
            if (jbOutEvents.isEmpty()) {
                "NIL"
            } else {
                val feedMerged = mergeIntervals(jbOutEvents.map { Interval(it.seMin, it.takMin) })
                val remMins = totalMinutes(subtractIntervals(feedMerged, mergedAllOwn))
                if (remMins <= 0) "NIL" else minutesToHHMM(remMins)
            }
        } else {
            val remMins = 1440 - totalOutageWithRoMins
            if (remMins <= 0) "NIL" else minutesToHHMM(remMins)
        }

        val totalWithRoStr = minutesToHHMM(totalOutageWithRoMins)
        val totalWithoutRoStr = minutesToHHMM(totalOutageWithoutRoMins)

        val rows = packed.mapIndexed { rowIndex, slot ->
            val tripCell = when {
                slot.trbd != null -> RegisterTripCell(
                    se = slot.trbd!!.seHHMM,
                    tak = "-",
                    dur = "-"
                )
                slot.trip != null -> RegisterTripCell(
                    se = slot.trip!!.seHHMM,
                    tak = slot.trip!!.takHHMM,
                    dur = minutesToHHMM(slot.trip!!.takMin - slot.trip!!.seMin)
                )
                else -> null
            }

            val bdSource = slot.trbd ?: slot.bd
            val flagText = formatFlagAndSide(slot.trip, slot.bd, slot.trbd)
            val bdCell = when {
                bdSource != null -> RegisterBdCell(
                    se = bdSource.seHHMM,
                    tak = bdSource.takHHMM,
                    dur = minutesToHHMM(bdSource.takMin - bdSource.seMin),
                    flag = flagText
                )
                flagText.isNotEmpty() -> RegisterBdCell(
                    se = "",
                    tak = "",
                    dur = "",
                    flag = flagText
                )
                else -> null
            }

            val sdCell = slot.sd?.let { sd ->
                val sideText = when (sd.side) {
                    SideCode.D -> "d end"
                    SideCode.T -> "t end"
                    SideCode.NONE -> sd.rawSide
                }
                val reason = listOf(sd.flag, sideText).filter { it.isNotEmpty() }.joinToString(" ")
                RegisterSdCell(
                    se = sd.seHHMM,
                    tak = sd.takHHMM,
                    dur = minutesToHHMM(sd.takMin - sd.seMin),
                    reason = reason
                )
            }

            val roCell = slot.ro?.let { ro ->
                RegisterRoCell(
                    se = ro.seHHMM,
                    tak = ro.takHHMM,
                    dur = minutesToHHMM(ro.takMin - ro.seMin),
                    type = ro.normalizedType.name
                )
            }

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

            RegisterRow(
                cbDisplay = if (rowIndex == 0) "CB-$cbNo" else "",
                trip = tripCell,
                bd = bdCell,
                sd = sdCell,
                ro = roCell,
                totalWithRo = if (rowIndex == 0) totalWithRoStr else "",
                totalWithoutRo = if (rowIndex == 0) totalWithoutRoStr else "",
                usefulSupply = if (rowIndex == 0) usefulSupplyText else "",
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
