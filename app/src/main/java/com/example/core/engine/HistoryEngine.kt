package com.example.core.engine

import com.example.core.config.DefaultConfig
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.HistoryEntry
import com.example.core.model.ToolkitConfig

object HistoryEngine {
    fun saveForDate(
        existing: List<HistoryEntry>,
        date: String,
        mode: String,
        events: List<EventRow>,
        feeders: List<FeederRow>,
        config: ToolkitConfig,
        savedAtIso: String,
        newId: String = "hist-${System.nanoTime()}",
        report33CustomCells: Map<String, Map<String, String>> = emptyMap(),
        customTabData: Map<String, List<com.example.core.model.CustomTabRow>> = emptyMap()
    ): List<HistoryEntry> {
        val cleanDate = date.trim()
        val nonEmptyEvents = events.filter { !it.isCompletelyBlank() || it.hasCustomValues() }
        val validationSummary = summarizeValidation(nonEmptyEvents.filter { !it.isCompletelyBlank() }, feeders, config)
        val normalizedMode = if (mode.trim().equals("R", ignoreCase = true)) "R" else "E"

        val existingForDate = existing.firstOrNull { it.date.trim() == cleanDate }
        val entry = HistoryEntry(
            id = existingForDate?.id ?: newId,
            date = cleanDate,
            savedAt = savedAtIso,
            mode = normalizedMode,
            eventCount = nonEmptyEvents.size,
            validEventCount = validationSummary.validCount,
            events = nonEmptyEvents,
            feeders = feeders,
            extraJson = existingForDate?.extraJson.orEmpty(),
            report33CustomCells = report33CustomCells,
            customTabData = customTabData
        )

        val withoutSameDate = existing.filterNot { it.date.trim() == cleanDate }
        return sortNewestFirst(listOf(entry) + withoutSameDate)
    }

    fun sortNewestFirst(entries: List<HistoryEntry>): List<HistoryEntry> =
        entries.sortedByDescending { it.savedAt }

    fun padEventsForLoad(events: List<EventRow>, minRows: Int = 12): List<EventRow> {
        val target = maxOf(minRows, 1)
        if (events.size >= target) return events
        val needed = target - events.size
        val padding = List(needed) { idx -> DefaultConfig.createEmptyEventRow(events.size + idx) }
        return events + padding
    }

    fun deleteById(existing: List<HistoryEntry>, id: String): List<HistoryEntry> =
        existing.filterNot { it.id == id }
}
