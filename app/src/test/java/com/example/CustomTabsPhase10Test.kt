package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.CustomTabEngine
import com.example.core.engine.HistoryEngine
import com.example.core.engine.PureJson
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.model.BackupPayload
import com.example.core.model.CalcOp
import com.example.core.model.CalcOperandMode
import com.example.core.model.CustomTabActionType
import com.example.core.model.CustomTabButtonColor
import com.example.core.model.CustomTabButtonConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabIcon
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.ExtraColCalcSpec
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.HighlightColor
import com.example.core.model.HighlightCondition
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.TokenCombine
import com.example.core.model.TokenScope
import com.example.core.model.TokenSpec
import com.example.core.model.TokenStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomTabsPhase10Test {

    private fun sampleTab(): CustomTabConfig = CustomTabConfig(
        id = "tab_log",
        name = "Patrol Log",
        icon = CustomTabIcon.CHECKLIST,
        defaultRows = 3,
        maxRows = 5,
        allowAddDelete = true,
        columns = listOf(
            ExtraColumnConfig(id = "item", label = "Item", kind = ExtraColKind.TEXT),
            ExtraColumnConfig(id = "qty", label = "Qty", kind = ExtraColKind.NUMBER),
            ExtraColumnConfig(
                id = "double_qty",
                label = "Double",
                kind = ExtraColKind.CALCULATED,
                calc = ExtraColCalcSpec(
                    colA = "qty",
                    op = CalcOp.MUL,
                    operandBMode = CalcOperandMode.FIXED,
                    fixedB = "2"
                )
            )
        ),
        highlightRules = listOf(
            HighlightRuleConfig(
                id = "hr_high",
                name = "High qty",
                enabled = true,
                join = HighlightJoin.AND,
                conditions = listOf(
                    HighlightCondition(field = "qty", op = HighlightOp.GT, value = "10")
                ),
                message = "Check stock",
                color = HighlightColor.AMBER
            )
        ),
        buttons = listOf(
            CustomTabButtonConfig(
                id = "b_add",
                label = "Add",
                color = CustomTabButtonColor.GREEN,
                action = CustomTabActionType.ADD_ROW
            ),
            CustomTabButtonConfig(
                id = "b_fill",
                label = "Fill Date",
                color = CustomTabButtonColor.BLUE,
                action = CustomTabActionType.FILL_COLUMN,
                targetColumnId = "item",
                fillValue = "Log {sub_name}"
            ),
            CustomTabButtonConfig(
                id = "b_open",
                label = "Go Feeders",
                color = CustomTabButtonColor.RED,
                action = CustomTabActionType.OPEN_TAB,
                targetTabId = "FEEDERS"
            )
        )
    )

    private fun emptyContext(
        tabs: List<CustomTabConfig> = emptyList(),
        data: Map<String, List<CustomTabRow>> = emptyMap()
    ): TokenEvalContext = TokenEvalContext(
        date = "12/22/2026",
        mode = "E",
        feeders = DefaultConfig.defaultFeeders(),
        validatedEvents = emptyList(),
        registerBlocks = emptyList(),
        report33Rows = emptyList(),
        customTabs = tabs,
        customTabData = data
    )

    @Test
    fun padAddDeleteClearRowsRespectBounds() {
        val tab = sampleTab()
        val padded = CustomTabEngine.padRows(emptyList(), tab)
        assertEquals(3, padded.size)

        val r4 = CustomTabEngine.addRow(padded, tab, "r4")
        val r5 = CustomTabEngine.addRow(r4, tab, "r5")
        val r6 = CustomTabEngine.addRow(r5, tab, "r6")
        assertEquals(5, r5.size)
        assertEquals(5, r6.size) // capped at maxRows

        val deleted = CustomTabEngine.deleteRow(r5, "r4")
        assertEquals(4, deleted.size)
        assertTrue(deleted.none { it.id == "r4" })

        val cleared = CustomTabEngine.clearRows(tab)
        assertEquals(3, cleared.size)
        assertTrue(cleared.all { it.isBlank() })
    }

    @Test
    fun fillColumnAndEvaluateCalculatedAndHighlightAndTokenInterpolation() {
        val tab = sampleTab()
        val tokens = listOf(
            CustomTokenConfig(id = "t1", key = "sub_name", value = "Civil132")
        )
        val rows = listOf(
            CustomTabRow(id = "r1", cells = mapOf("item" to "Oil {sub_name}", "qty" to "12")),
            CustomTabRow(id = "r2", cells = mapOf("item" to "Fuse", "qty" to "4"))
        )
        val ctx = emptyContext(listOf(tab), mapOf(tab.id to rows))

        val evaluated = CustomTabEngine.evaluateTabRows(tab, rows, tokens, ctx)
        assertEquals("Oil Civil132", evaluated[0].displayCells["item"])
        assertEquals("24", evaluated[0].displayCells["double_qty"])
        assertEquals("Check stock", evaluated[0].highlight?.message)
        assertEquals(HighlightColor.AMBER, evaluated[0].highlight?.color)
        assertEquals("8", evaluated[1].displayCells["double_qty"])
        assertEquals(null, evaluated[1].highlight)

        val filled = CustomTabEngine.fillColumn(rows, tab, "item", "Note {sub_name}", tokens, ctx)
        assertEquals("Note Civil132", filled[0].cells["item"])
        assertEquals("Note Civil132", filled[1].cells["item"])

        // Calculated columns cannot be overwritten by fillColumn
        val filledCalc = CustomTabEngine.fillColumn(rows, tab, "double_qty", "999", tokens, ctx)
        assertEquals(null, filledCalc[0].cells["double_qty"])
    }

    @Test
    fun tokenEngineReadsCustomTabCellsAndMarksDeletedTabOrColBroken() {
        val tab = sampleTab()
        val rows = listOf(
            CustomTabRow(id = "r1", cells = mapOf("item" to "Oil", "qty" to "12")),
            CustomTabRow(id = "r2", cells = mapOf("item" to "Fuse", "qty" to "8"))
        )
        val ctx = emptyContext(listOf(tab), mapOf(tab.id to rows))

        val singleTok = CustomTokenConfig(
            id = "ts",
            key = "row1_item",
            spec = TokenSpec(
                source = CustomTabEngine.sourceKey(tab.id),
                column = "item",
                rowIdentity = "r1",
                scope = TokenScope.SINGLE
            )
        )
        val totalTok = CustomTokenConfig(
            id = "tt",
            key = "total_qty",
            spec = TokenSpec(
                source = CustomTabEngine.sourceKey(tab.id),
                column = "qty",
                scope = TokenScope.ALL,
                combine = TokenCombine.TOTAL
            )
        )
        val countTok = CustomTokenConfig(
            id = "tc",
            key = "count_item",
            spec = TokenSpec(
                source = CustomTabEngine.sourceKey(tab.id),
                column = "item",
                scope = TokenScope.ALL,
                combine = TokenCombine.COUNT
            )
        )
        val perLineTok = CustomTokenConfig(
            id = "tp",
            key = "all_items",
            spec = TokenSpec(
                source = CustomTabEngine.sourceKey(tab.id),
                column = "item",
                scope = TokenScope.ALL,
                combine = TokenCombine.PER_LINE
            )
        )

        // Works even in Mode E
        val rSingle = TokenEngine.evaluateToken(singleTok, ctx)
        assertEquals(TokenStatus.OK, rSingle.status)
        assertEquals("Oil", rSingle.resolvedValue)

        val rTotal = TokenEngine.evaluateToken(totalTok, ctx)
        assertEquals(TokenStatus.OK, rTotal.status)
        assertEquals("20", rTotal.resolvedValue)

        val rCount = TokenEngine.evaluateToken(countTok, ctx)
        assertEquals(TokenStatus.OK, rCount.status)
        assertEquals("2", rCount.resolvedValue)

        val rLines = TokenEngine.evaluateToken(perLineTok, ctx)
        assertEquals(TokenStatus.OK, rLines.status)
        assertEquals("Row 1: Oil\nRow 2: Fuse", rLines.resolvedValue)

        // Usage finder detects tab and column references
        assertEquals(4, CustomTabEngine.findTokensUsingTab(tab.id, listOf(singleTok, totalTok, countTok, perLineTok)).size)
        assertEquals(1, CustomTabEngine.findTokensUsingColumn(tab.id, "qty", listOf(singleTok, totalTok, countTok, perLineTok)).size)

        // Deleted tab / column must report BROKEN (never 0)
        val brokenTabRes = TokenEngine.evaluateToken(singleTok, emptyContext(emptyList(), emptyMap()))
        assertEquals(TokenStatus.BROKEN, brokenTabRes.status)

        val brokenColTok = singleTok.copy(spec = singleTok.spec!!.copy(column = "deleted_col"))
        val brokenColRes = TokenEngine.evaluateToken(brokenColTok, ctx)
        assertEquals(TokenStatus.BROKEN, brokenColRes.status)
    }

    @Test
    fun backupAndHistoryRoundTripCustomTabsAndPreserveLegacyFlatKeys() {
        val tab = sampleTab()
        val rows = listOf(CustomTabRow(id = "r1", cells = mapOf("item" to "Relay", "qty" to "5")))
        val config = DefaultConfig.create().copy(customTabs = listOf(tab))
        val history = HistoryEngine.saveForDate(
            existing = emptyList(),
            date = "12/22/2026",
            mode = "E",
            events = DefaultConfig.createEmptyEvents(2),
            feeders = DefaultConfig.defaultFeeders(),
            config = config,
            savedAtIso = "2026-12-22T10:00:00Z",
            customTabData = mapOf(tab.id to rows)
        )

        val payload = BackupPayload(
            exportedAt = "2026-12-22T10:00:00Z",
            date = "12/22/2026",
            mode = "E",
            isDarkTheme = true,
            events = DefaultConfig.createEmptyEvents(2),
            feeders = DefaultConfig.defaultFeeders(),
            config = config,
            history = history,
            askSaveHistory = true,
            preservedRawJson = """{"customTabData":{"tab_log":{"A1":"legacy-root"}},"history":[]}""",
            customTabData = mapOf(tab.id to rows)
        )

        val json = BackupCodec.exportBackup(payload, "2026-12-22T10:05:00Z")
        val rawRoot = PureJson.parse(json).asObj()!!
        // Legacy flat key stays intact alongside structured rows
        assertEquals(
            "legacy-root",
            rawRoot.entries["customTabData"]?.asObj()?.entries?.get("tab_log")?.asObj()?.entries?.get("A1")?.asStr()
        )
        assertNotNull(
            rawRoot.entries["customTabData"]?.asObj()?.entries?.get("tab_log")?.asObj()?.entries?.get("rows")?.asArr()
        )

        val imported = BackupCodec.importBackup(json).getOrThrow().payload
        assertEquals(1, imported.config.customTabs.size)
        val impTab = imported.config.customTabs[0]
        assertEquals("Patrol Log", impTab.name)
        assertEquals(CustomTabIcon.CHECKLIST, impTab.icon)
        assertEquals(3, impTab.columns.size)
        assertEquals(1, impTab.highlightRules.size)
        assertEquals(3, impTab.buttons.size)
        assertEquals(CustomTabButtonColor.BLUE, impTab.buttons[1].color)
        assertEquals(CustomTabActionType.FILL_COLUMN, impTab.buttons[1].action)
        assertEquals("Relay", imported.customTabData[tab.id]?.firstOrNull()?.cells?.get("item"))
        assertEquals("Relay", imported.history.firstOrNull()?.customTabData?.get(tab.id)?.firstOrNull()?.cells?.get("item"))
    }
}
