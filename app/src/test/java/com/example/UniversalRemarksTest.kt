package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.UniversalRemarksEngine
import com.example.core.engine.generateTextReportForSource
import com.example.core.model.BackupPayload
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.ParsedValidEvent
import com.example.core.model.RemarkCustomRule
import com.example.core.model.SideCode
import com.example.core.model.TextTemplateConfig
import com.example.core.model.ValidatedEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalRemarksTest {

    private val dropdowns = DefaultConfig.defaultDropdowns()
    private val feeders = listOf(
        FeederRow(id = "f132", cbNo = "101", kv = "132", name = "132kV Main", hideIn33kV = "Y", isJackBus = "N"),
        FeederRow(id = "f33", cbNo = "1", kv = "33", name = "Civil Line", hideIn33kV = "Y", isJackBus = "N"),
        FeederRow(id = "f11", cbNo = "11", kv = "11", name = "Aux 11kV", hideIn33kV = "N", isJackBus = "N")
    )
    private val events = listOf(
        ParsedValidEvent("e1", 0, "101", EventTypeCode.TR, null, 300, 320, "0500", "0520", "oc", SideCode.T, "T", null),
        ParsedValidEvent("e2", 1, "101", EventTypeCode.BD, null, 303, 322, "0503", "0522", "ef", SideCode.T, "T", null),
        ParsedValidEvent("e3", 2, "101", EventTypeCode.RO, null, 600, 660, "1000", "1100", "ro", SideCode.D, "D", null),
        ParsedValidEvent("e4", 3, "1", EventTypeCode.TR, null, 480, 495, "0800", "0815", "oc", SideCode.D, "D", null),
        ParsedValidEvent("e5", 4, "11", EventTypeCode.SD, null, 720, 780, "1200", "1300", "sd", SideCode.D, "D", null)
    )

    @Test
    fun generatesRemarksForAllVoltageLevelsAndSummaryTokens() {
        val rt = DefaultConfig.defaultRemarksTemplates().copy(
            universalEnabled = true,
            universalPrefixTemplate = "{feeder} ({kv}kV): "
        )
        val entries = UniversalRemarksEngine.buildFeedersRemarks(events, feeders, rt, dropdowns)
        val summary = UniversalRemarksEngine.buildSummaryTokens(entries, rt)

        assertTrue(summary["kv132Remarks"].orEmpty().contains("132kV Main"))
        assertTrue(summary["kv33Remarks"].orEmpty().contains("Civil Line"))
        assertTrue(summary["otherKvRemarks"].orEmpty().contains("Aux 11kV"))
        assertTrue(summary["allRemarks"].orEmpty().contains("132kV Main"))
        assertTrue(summary["allRemarks"].orEmpty().contains("Civil Line"))
        assertTrue(summary["allRemarks"].orEmpty().contains("Aux 11kV"))
    }

    @Test
    fun kvRuleFilterAndMaxMinutesAndMergeWindowWork() {
        val rule132 = RemarkCustomRule(
            id = "r132",
            name = "132 Grid Alert",
            enabled = true,
            kvList = listOf("132"),
            types = listOf("TR", "BD", "TRBD"),
            maxMinutes = 30,
            template = "GRID132 {range}"
        )
        val rtWindow5 = DefaultConfig.defaultRemarksTemplates().copy(
            universalMergeTrBd = true,
            universalMergeWindowMin = 5,
            customRules = listOf(rule132)
        )
        val e5 = UniversalRemarksEngine.buildFeedersRemarks(events, feeders, rtWindow5, dropdowns)
        val r132 = e5.first { it.cbNo == "101" }.remark
        val r33 = e5.first { it.cbNo == "1" }.remark

        assertTrue("132kV rule should apply and merge 3-min gap TR+BD", r132.contains("GRID132 0500 to 0522"))
        assertFalse("132kV-only rule must not fire on 33kV feeder", r33.contains("GRID132"))

        val rtWindow0 = rtWindow5.copy(universalMergeWindowMin = 0)
        val e0 = UniversalRemarksEngine.buildFeedersRemarks(events, feeders, rtWindow0, dropdowns)
        val r132NoMerge = e0.first { it.cbNo == "101" }.remark
        assertTrue(r132NoMerge.contains("0500 to 0520"))
        assertTrue(r132NoMerge.contains("0503 to 0522"))
    }

    @Test
    fun skipTypesSortOrderAndRuleSeparateOverrideWork() {
        val ruleSep = RemarkCustomRule(
            id = "sep",
            name = "Force Separate",
            enabled = true,
            kvList = listOf("132"),
            types = listOf("TR"),
            mergeMode = "SEPARATE",
            template = "TR_ONLY {range}"
        )
        val rt = DefaultConfig.defaultRemarksTemplates().copy(
            universalMergeTrBd = true,
            universalMergeWindowMin = 10,
            universalSkipTypes = listOf("RO"),
            universalSortOrder = "REVERSE",
            customRules = listOf(ruleSep)
        )
        val r132 = UniversalRemarksEngine.buildFeedersRemarks(events, feeders, rt, dropdowns)
            .first { it.cbNo == "101" }.remark

        assertTrue("SEPARATE override should prevent TR+BD merge", r132.contains("TR_ONLY 0500 to 0520"))
        assertFalse("RO should be skipped", r132.contains("1000 to 1100"))
        assertTrue("REVERSE should place 0503 before 0500", r132.indexOf("0503 to 0522") < r132.indexOf("TR_ONLY"))
    }

    @Test
    fun textTemplateAndHealthRecognizeUniversalRemarkTokens() {
        val rt = DefaultConfig.defaultRemarksTemplates().copy(
            universalPrefixTemplate = "{feeder}: "
        )
        val validated = events.map {
            ValidatedEvent(
                id = it.id, entryIndex = it.entryIndex, isEmpty = false, checkMessage = "OK",
                isValid = true, cbNo = it.cbNo, normalizedType = it.normalizedType,
                customTypeCode = it.customTypeCode, seMin = it.seMin, takMin = it.takMin,
                seHHMM = it.seHHMM, takHHMM = it.takHHMM, flag = it.flag,
                side = it.side, rawSide = it.rawSide, resolvedJbCb = it.resolvedJbCb
            )
        }
        val ctx = TokenEvalContext(
            date = "23/12/2026",
            mode = "R",
            feeders = feeders,
            validatedEvents = validated,
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            remarksTemplates = rt,
            dropdowns = dropdowns
        )
        val tpl = TextTemplateConfig(
            id = "t1",
            name = "132kV Summary",
            source = "events",
            sources = listOf("events", "feeders"),
            headerTemplate = "DATE {date}\n132kV: {kv132Remarks}",
            itemTemplate = "{evCbNo}: {evRemark}",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = "ALL: {allRemarks}",
            skipField = "kv",
            skipOp = "neq",
            skipValue = "132"
        )
        val text = generateTextReportForSource(tpl, "23/12/2026", ctx)
        assertTrue(text.contains("132kV: 132kV Main:"))
        assertTrue(text.contains("101:"))
        assertTrue(text.contains("ALL:"))

        val valid = HealthInspector.validPlaceholdersForSources(listOf("events", "feeders"))
        assertTrue("evremark" in valid)
        assertTrue("fdremark" in valid)
        assertTrue("kv132remarks" in valid)
        assertTrue("allremarks" in valid)
        assertTrue(TokenEngine.RESERVED_BUILT_IN_KEYS.containsKey("kv132remarks"))

        val hfTpl = tpl.copy(
            headerTemplate = "DATE {date}\n132kV: {kv132Remarks}\n33kV: {kv33Remarks}",
            footerTemplate = "OTHER: {otherKvRemarks}\nALL: {allRemarks}"
        )
        val issues = HealthInspector.validateTextTemplateIssues(hfTpl, emptyList(), ctx)
        assertTrue("Universal remark summary tokens must not error in Header/Footer: $issues", issues.isEmpty())
    }

    @Test
    fun backupCodecRoundTripsUniversalRemarkFields() {
        val base = DefaultConfig.create()
        val updated = base.copy(
            remarksTemplates = base.remarksTemplates.copy(
                universalEnabled = false,
                enabledKvLevels = listOf("132", "11"),
                universalSeparator = " | ",
                universalMergeTrBd = false,
                universalMergeWindowMin = 7,
                universalIncludeFeedNote = false,
                universalEmptyText = "Nil",
                universalPrefixTemplate = "CB-{cb}: ",
                universalRowSeparator = " || ",
                universalSkipTypes = listOf("RO", "JB"),
                universalSortOrder = "REVERSE",
                customRules = listOf(
                    RemarkCustomRule(
                        id = "u1",
                        name = "Grid",
                        enabled = true,
                        kvList = listOf("132", "220"),
                        minMinutes = 5,
                        maxMinutes = 60,
                        mergeMode = "SEPARATE",
                        template = "{range} {remarkKv}kV"
                    )
                )
            )
        )
        val payload = BackupPayload(
            exportedAt = "2026-12-23T10:00:00.000Z",
            date = "23/12/2026",
            mode = "E",
            isDarkTheme = true,
            events = emptyList(),
            feeders = feeders,
            config = updated,
            history = emptyList(),
            askSaveHistory = true
        )
        val json = BackupCodec.exportBackup(payload, payload.exportedAt)
        val rt = BackupCodec.importBackup(json).getOrThrow().payload.config.remarksTemplates

        assertEquals(false, rt.universalEnabled)
        assertEquals(listOf("132", "11"), rt.enabledKvLevels)
        assertEquals(" | ", rt.universalSeparator)
        assertEquals(false, rt.universalMergeTrBd)
        assertEquals(7, rt.universalMergeWindowMin)
        assertEquals(false, rt.universalIncludeFeedNote)
        assertEquals("Nil", rt.universalEmptyText)
        assertEquals("CB-{cb}: ", rt.universalPrefixTemplate)
        assertEquals(" || ", rt.universalRowSeparator)
        assertEquals(listOf("RO", "JB"), rt.universalSkipTypes)
        assertEquals("REVERSE", rt.universalSortOrder)
        assertEquals(listOf("132", "220"), rt.customRules.first().kvList)
        assertEquals(60, rt.customRules.first().maxMinutes)
        assertEquals("SEPARATE", rt.customRules.first().mergeMode)
    }
}
