package com.example.core.engine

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
    var ro: ParsedValidEvent? = null
)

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
    feeders: List<FeederRow>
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
                ev.customTypeCode != null -> packed.add(InternalRowSlot())
                ev.normalizedType == EventTypeCode.TR -> {
                    if (last != null && last.trip == null && last.trbd == null) {
                        last.trip = ev
                    } else {
                        packed.add(InternalRowSlot(trip = ev))
                    }
                }
                ev.normalizedType == EventTypeCode.BD -> {
                    if (last != null && last.bd == null && last.trbd == null) {
                        last.bd = ev
                    } else {
                        packed.add(InternalRowSlot(bd = ev))
                    }
                }
                ev.normalizedType == EventTypeCode.TRBD -> {
                    if (last != null && last.trip == null && last.bd == null && last.trbd == null) {
                        last.trbd = ev
                    } else {
                        packed.add(InternalRowSlot(trbd = ev))
                    }
                }
                ev.normalizedType == EventTypeCode.SD -> {
                    if (last != null && last.sd == null) {
                        last.sd = ev
                    } else {
                        packed.add(InternalRowSlot(sd = ev))
                    }
                }
                isRosterType(ev.normalizedType) -> {
                    if (last != null && last.ro == null) {
                        last.ro = ev
                    } else {
                        packed.add(InternalRowSlot(ro = ev))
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

            RegisterRow(
                cbDisplay = if (rowIndex == 0) "CB-$cbNo" else "",
                trip = tripCell,
                bd = bdCell,
                sd = sdCell,
                ro = roCell,
                totalWithRo = if (rowIndex == 0) totalWithRoStr else "",
                totalWithoutRo = if (rowIndex == 0) totalWithoutRoStr else "",
                usefulSupply = if (rowIndex == 0) usefulSupplyText else ""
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
