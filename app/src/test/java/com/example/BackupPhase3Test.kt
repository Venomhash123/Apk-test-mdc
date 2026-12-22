package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.HistoryEngine
import com.example.core.engine.PureJson
import com.example.core.model.BackupPayload
import com.example.core.model.EventRow
import com.example.core.model.HistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupPhase3Test {

    @Test
    fun historySaveReplacesSameDateAndSortsNewestFirst() {
        val config = DefaultConfig.create()
        val feeders = config.feeders
        val blankRow = DefaultConfig.createEmptyEventRow(0)
        val validEv = EventRow(
            id = "e1",
            cbNo = "1",
            se = "0900",
            flag = "oc",
            tak = "0930",
            type = "TR",
            side = "D",
            jackBusCb = ""
        )
        val invalidEv = EventRow(
            id = "e2",
            cbNo = "999",
            se = "1000",
            flag = "oc",
            tak = "1030",
            type = "TR",
            side = "D",
            jackBusCb = ""
        )

        var list = HistoryEngine.saveForDate(
            existing = emptyList(),
            date = "20/12/2026",
            mode = "R",
            events = listOf(validEv, blankRow),
            feeders = feeders,
            config = config,
            savedAtIso = "2026-12-20T08:00:00Z",
            newId = "id-20"
        )
        assertEquals(1, list.size)
        assertEquals(1, list[0].eventCount)
        assertEquals(1, list[0].validEventCount)
        assertEquals(feeders.size, list[0].feeders.size)

        list = HistoryEngine.saveForDate(
            existing = list,
            date = "21/12/2026",
            mode = "E",
            events = listOf(validEv, invalidEv, blankRow),
            feeders = feeders,
            config = config,
            savedAtIso = "2026-12-21T09:00:00Z",
            newId = "id-21"
        )
        assertEquals(2, list.size)
        assertEquals("21/12/2026", list[0].date)
        assertEquals(2, list[0].eventCount)
        assertEquals(1, list[0].validEventCount)

        // Saving same date again replaces existing entry and keeps its id while updating timestamp
        list = HistoryEngine.saveForDate(
            existing = list,
            date = "20/12/2026",
            mode = "R",
            events = listOf(validEv, validEv.copy(id = "e3", se = "1100", tak = "1115")),
            feeders = feeders,
            config = config,
            savedAtIso = "2026-12-22T10:00:00Z",
            newId = "id-ignored"
        )
        assertEquals(2, list.size)
        assertEquals("20/12/2026", list[0].date)
        assertEquals("id-20", list[0].id)
        assertEquals(2, list[0].eventCount)
        assertEquals(2, list[0].validEventCount)

        val deleted = HistoryEngine.deleteById(list, "id-21")
        assertEquals(1, deleted.size)
        assertEquals("id-20", deleted[0].id)
    }

    @Test
    fun padEventsForLoadPadsToTwelveRowsAndPreservesLargerLists() {
        val two = listOf(
            DefaultConfig.createEmptyEventRow(0).copy(cbNo = "1"),
            DefaultConfig.createEmptyEventRow(1).copy(cbNo = "2")
        )
        val padded = HistoryEngine.padEventsForLoad(two, minRows = 12)
        assertEquals(12, padded.size)
        assertEquals("1", padded[0].cbNo)
        assertEquals("2", padded[1].cbNo)
        assertTrue(padded.drop(2).all { it.isCompletelyBlank() })

        val fourteen = List(14) { DefaultConfig.createEmptyEventRow(it).copy(cbNo = (it + 1).toString()) }
        val kept = HistoryEngine.padEventsForLoad(fourteen, minRows = 12)
        assertEquals(14, kept.size)
    }

    @Test
    fun importStripsBomAndPreservesAllUnknownKeysOnReExport() {
        val bomWebBackup = "\uFEFF" + """
            {
              "app": "substation-toolkit",
              "version": 1,
              "exportedAt": "2026-12-21T05:00:00.000Z",
              "date": "21/12/2026",
              "mode": "R",
              "theme": "light",
              "askSaveHistory": false,
              "unknownRootFlag": { "nested": [1, 2, true] },
              "tableLayout": { "events": { "colWidths": { "cbNo": 72 } } },
              "customTabs": [{ "id": "tab-1", "title": "Summary" }],
              "customTabData": { "tab-1": { "A1": "hello" } },
              "report33CustomCells": { "R1C1": "note" },
              "savedTemplate": "base64-xlsx-placeholder",
              "events": [
                { "id": "ev1", "cbNo": "1", "se": "0900", "flag": "TR", "tak": "0930", "type": "OP", "side": "132", "jackBusCb": "" }
              ],
              "feeders": [
                { "id": "f1", "cbNo": "1", "kv": "132", "name": "TEST FEEDER", "hideIn33kV": "N", "isJackBus": "" }
              ],
              "customization": {
                "extraCustomizationKey": "keep-me",
                "columnRules": {
                  "cbNo": { "key": "cbNo", "label": "CB", "required": true, "allowedMode": "numeric", "minLength": 1, "maxLength": 4, "customRegex": "", "checkOutsideDropdown": false, "customErrorMsg": "", "disableManualEntry": false, "futureRuleProp": 42 },
                  "extraRuleGroup": { "enabled": true }
                },
                "remarksTemplates": {
                  "TR": "TRIP",
                  "customPlaceholders": [{ "key": "{X}", "val": "1" }],
                  "hiddenPlaceholders": ["{Y}"],
                  "customRules": [{ "id": "cr1" }],
                  "futureRemarkKey": "preserved"
                },
                "studio": {
                  "eventsDefaultRows": 12,
                  "eventsMaxRows": 150,
                  "feedersMaxRows": 30,
                  "futureStudioKey": "stay",
                  "textTemplates": [
                    { "id": "t0", "name": "Main", "source": "report33", "headerTemplate": "H", "itemTemplate": "I", "skipCondition": "none", "itemSeparator": "\n", "footerTemplate": "F" },
                    { "id": "t1", "name": "Extra Template", "source": "register", "headerTemplate": "EH", "itemTemplate": "EI", "skipCondition": "none", "itemSeparator": "\n", "footerTemplate": "EF" }
                  ],
                  "report33BuiltInHeaders": [
                    { "id": "sno", "label": "S.N.", "visible": true }
                  ]
                }
              },
              "history": [
                {
                  "id": "h-old",
                  "date": "19/12/2026",
                  "savedAt": "2026-12-19T12:00:00Z",
                  "mode": "E",
                  "eventCount": 1,
                  "validEventCount": 1,
                  "events": [
                    { "id": "he1", "cbNo": "1", "se": "0800", "flag": "SD", "tak": "0830", "type": "RO", "side": "33", "jackBusCb": "" }
                  ],
                  "feeders": [
                    { "id": "hf1", "cbNo": "1", "kv": "132", "name": "OLD", "hideIn33kV": "N", "isJackBus": "" }
                  ],
                  "customTabData": { "tab-1": { "A1": "hist" } },
                  "report33CustomCells": { "R2C2": "ok" },
                  "historyFutureKey": "kept-per-entry"
                }
              ]
            }
        """.trimIndent()

        val preview = BackupCodec.importBackup(bomWebBackup).getOrThrow()
        assertEquals("21/12/2026", preview.date)
        assertEquals("R", preview.mode)
        assertFalse(preview.payload.isDarkTheme)
        assertFalse(preview.payload.askSaveHistory)
        assertEquals(1, preview.eventCount)
        assertEquals(12, preview.payload.events.size)
        assertEquals(1, preview.feederCount)
        assertEquals(1, preview.historyCount)
        assertEquals("TEST FEEDER", preview.payload.feeders[0].name)

        // Modify a known field and re-export
        val updatedPayload = preview.payload.copy(
            date = "22/12/2026",
            isDarkTheme = true,
            askSaveHistory = true
        )
        val reExported = BackupCodec.exportBackup(updatedPayload, "2026-12-22T00:00:00Z")
        val root = PureJson.parse(reExported).asObj()!!

        // Updated known fields
        assertEquals("substation-toolkit", root.entries["app"]?.asStr())
        assertEquals(1, root.entries["version"]?.asInt())
        assertEquals("22/12/2026", root.entries["date"]?.asStr())
        assertEquals("dark", root.entries["theme"]?.asStr())
        assertEquals(true, root.entries["askSaveHistory"]?.asBool())
        assertEquals("2026-12-22T00:00:00Z", root.entries["exportedAt"]?.asStr())

        // Preserved unknown root keys
        assertNotNull(root.entries["unknownRootFlag"]?.asObj())
        assertEquals("base64-xlsx-placeholder", root.entries["savedTemplate"]?.asStr())
        assertEquals(72, root.entries["tableLayout"]?.asObj()?.entries?.get("events")?.asObj()?.entries?.get("colWidths")?.asObj()?.entries?.get("cbNo")?.asInt())
        assertEquals("hello", root.entries["customTabData"]?.asObj()?.entries?.get("tab-1")?.asObj()?.entries?.get("A1")?.asStr())
        assertEquals("note", root.entries["report33CustomCells"]?.asObj()?.entries?.get("R1C1")?.asStr())
        assertEquals(1, root.entries["customTabs"]?.asArr()?.items?.size)

        // Preserved nested unknown customization keys & extra textTemplates[1]
        val cust = root.entries["customization"]?.asObj()!!
        assertEquals("keep-me", cust.entries["extraCustomizationKey"]?.asStr())
        assertEquals(42, cust.entries["columnRules"]?.asObj()?.entries?.get("cbNo")?.asObj()?.entries?.get("futureRuleProp")?.asInt())
        assertEquals(true, cust.entries["columnRules"]?.asObj()?.entries?.get("extraRuleGroup")?.asObj()?.entries?.get("enabled")?.asBool())
        val rt = cust.entries["remarksTemplates"]?.asObj()!!
        assertEquals("preserved", rt.entries["futureRemarkKey"]?.asStr())
        assertEquals(1, rt.entries["customPlaceholders"]?.asArr()?.items?.size)
        assertEquals(1, rt.entries["hiddenPlaceholders"]?.asArr()?.items?.size)
        assertEquals(1, rt.entries["customRules"]?.asArr()?.items?.size)
        val studio = cust.entries["studio"]?.asObj()!!
        assertEquals("stay", studio.entries["futureStudioKey"]?.asStr())
        val templates = studio.entries["textTemplates"]?.asArr()?.items!!
        assertEquals(2, templates.size)
        assertEquals("t1", templates[1].asObj()?.entries?.get("id")?.asStr())

        // Preserved per-history unknown keys
        val h0 = root.entries["history"]?.asArr()?.items?.get(0)?.asObj()!!
        assertEquals("kept-per-entry", h0.entries["historyFutureKey"]?.asStr())
        assertEquals("hist", h0.entries["customTabData"]?.asObj()?.entries?.get("tab-1")?.asObj()?.entries?.get("A1")?.asStr())
        assertEquals("ok", h0.entries["report33CustomCells"]?.asObj()?.entries?.get("R2C2")?.asStr())
    }

    @Test
    fun exportFileNameSanitizesSlashesAndRejectsWrongAppTag() {
        assertEquals("Toolkit_FullBackup_12-22-2026.json", BackupCodec.exportFileName("12/22/2026"))
        assertEquals("Toolkit_FullBackup_backup.json", BackupCodec.exportFileName("   "))

        val wrongApp = """{"app":"other-app","version":1}"""
        val res = BackupCodec.importBackup(wrongApp)
        assertTrue(res.isFailure)

        val defaultExport = BackupCodec.exportBackup(
            payload = BackupPayload(
                exportedAt = "",
                date = "22/12/2026",
                mode = "E",
                isDarkTheme = true,
                events = emptyList(),
                feeders = DefaultConfig.create().feeders,
                config = DefaultConfig.create(),
                history = listOf(
                    HistoryEntry(
                        id = "h1",
                        date = "21/12/2026",
                        savedAt = "2026-12-21T00:00:00Z",
                        mode = "R",
                        eventCount = 0,
                        validEventCount = 0,
                        events = emptyList(),
                        feeders = emptyList()
                    )
                ),
                askSaveHistory = true
            ),
            exportedAtIso = "2026-12-22T01:02:03Z"
        )
        val parsed = BackupCodec.importBackup(defaultExport).getOrThrow()
        assertEquals("22/12/2026", parsed.date)
        assertEquals(1, parsed.historyCount)
        assertTrue(parsed.payload.askSaveHistory)
    }
}
