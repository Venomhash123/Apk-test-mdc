package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.App33KvEntry
import com.example.core.engine.BackupCodec
import com.example.core.engine.ColumnMapping
import com.example.core.engine.CustomizeFixTarget
import com.example.core.engine.HealthInspector
import com.example.core.engine.HealthSeverity
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.engine.XlsxEngine
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.previewRemarkPhrase
import com.example.core.engine.validateRemarkTemplate
import com.example.core.model.BackupPayload
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.CustomRegOp
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTabActionType
import com.example.core.model.CustomTabButtonConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColCalcSpec
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.HighlightCondition
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.RemarkCustomPlaceholder
import com.example.core.model.RemarkCustomRule
import com.example.core.model.TableLayoutConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenFormat
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.core.model.TokenSpec
import com.example.core.model.ToolkitConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Phase11FeaturesTest {

    private fun buildContext(
        config: ToolkitConfig,
        events: List<EventRow>,
        mode: String = "R"
    ): TokenEvalContext {
        val eval = evaluateWorkbook(mode = mode, events = events, feeders = config.feeders, config = config)
        return TokenEvalContext(
            date = "22/12/2026",
            mode = mode,
            feeders = config.feeders,
            validatedEvents = eval.validatedEvents,
            registerBlocks = eval.registerBlocks,
            report33Rows = eval.report33Rows,
            historyCount = 0,
            errorCount = eval.errorCount
        )
    }

    @Test
    fun healthInspectorDetectsBrokenTokensStaleDropdownRegexRemarksTextExtraHighlightAndTabs() {
        val base = DefaultConfig.create()
        val brokenToken = CustomTokenConfig(
            id = "tok1",
            key = "badTok",
            spec = TokenSpec(
                source = TokenSources.FEEDERS,
                column = "name",
                scope = TokenScope.SINGLE,
                fallbackCb = "9999",
                pick = TokenPick.FIRST,
                format = TokenFormat.RAW
            )
        )
        val brokenStaticToken = CustomTokenConfig(
            id = "tok2",
            key = "loopTok",
            value = "{loopTok}"
        )
        val badRegexRule = base.columnRules.flag.copy(
            allowedMode = ColumnAllowedMode.REGEX,
            customRegex = "[unclosed"
        )
        val badRemarks = base.remarksTemplates.copy(
            tr = "T-{unknownPh}",
            customPlaceholders = listOf(RemarkCustomPlaceholder(key = "site", value = "{missingTok}"))
        )
        val badTextTpl = TextTemplateConfig(
            id = "txt1",
            name = "Broken Text",
            source = "report33",
            headerTemplate = "H {feederDisplay}",
            itemTemplate = "{notInReport33}",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = ""
        )
        val badRegCol = CustomRegisterColumnConfig(
            id = "rc1",
            header = "",
            operation = CustomRegOp.COUNT,
            types = emptyList()
        )
        val badExtraCol = ExtraColumnConfig(
            id = "ec1",
            label = "Calc",
            kind = ExtraColKind.CALCULATED,
            calc = ExtraColCalcSpec(colA = "missingCol")
        )
        val badHighlight = HighlightRuleConfig(
            id = "hl1",
            name = "Bad HL",
            conditions = listOf(HighlightCondition(field = "deletedCol", op = HighlightOp.EQ, value = "1"))
        )
        val badTab = CustomTabConfig(
            id = "ct1",
            name = "Bad Tab",
            buttons = listOf(
                CustomTabButtonConfig(
                    id = "b1",
                    label = "Open Missing",
                    action = CustomTabActionType.OPEN_TAB,
                    targetTabId = "gone_tab"
                )
            )
        )

        val cfg = base.copy(
            columnRules = base.columnRules.copy(flag = badRegexRule),
            remarksTemplates = badRemarks,
            textTemplate = badTextTpl,
            textTemplates = listOf(badTextTpl),
            customRegisterColumns = listOf(badRegCol),
            eventsExtraColumns = listOf(badExtraCol),
            eventsHighlightRules = listOf(badHighlight),
            customTokens = listOf(brokenToken, brokenStaticToken),
            customTabs = listOf(badTab)
        )
        val events = listOf(
            EventRow(id = "e1", cbNo = "1", se = "0900", flag = "NONEXISTENT_FLAG", tak = "0930", type = "TR", side = "D", jackBusCb = "")
        )
        val ctx = buildContext(cfg, events, mode = "R")

        val issues = HealthInspector.inspectAll(cfg, events, ctx)
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.TOKENS && it.severity == HealthSeverity.ERROR })
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.DROPDOWNS && it.title.contains("NONEXISTENT_FLAG") })
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.RULES && it.severity == HealthSeverity.ERROR })
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.REMARKS && it.reason.contains("unknownPh") })
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.TEXT_TEMPLATE })
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.REG_COLS })
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.EXTRA_COLS })
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.HIGHLIGHTS })
        assertTrue(issues.any { it.fixTarget == CustomizeFixTarget.CUSTOM_TABS })
    }

    @Test
    fun deleteUsageFindersListImpactedTemplatesTokensAndRules() {
        val base = DefaultConfig.create()
        val remarks = base.remarksTemplates.copy(
            tr = "TR-{flagText}-{site}",
            customPlaceholders = listOf(RemarkCustomPlaceholder(key = "site", value = "North")),
            customRules = listOf(RemarkCustomRule(id = "r1", name = "OC Rule", flags = listOf("oc"), template = "{site} trip"))
        )
        val regCol = CustomRegisterColumnConfig(
            id = "col_tr_cnt",
            header = "TR Cnt",
            types = listOf("TR"),
            operation = CustomRegOp.STATIC,
            staticText = "oc"
        )
        val ev = EventRow(id = "e1", cbNo = "1", se = "0900", flag = "oc", tak = "0930", type = "TR", side = "D", jackBusCb = "")

        val ddUsages = HealthInspector.findDropdownCodeUsages("flag", "oc", listOf(ev), remarks, listOf(regCol))
        assertTrue(ddUsages.any { it.contains("Events sheet") })
        assertTrue(ddUsages.any { it.contains("OC Rule") })

        val phUsages = HealthInspector.findPlaceholderUsages("site", remarks)
        assertTrue(phUsages.size >= 2)

        val tok = CustomTokenConfig(
            id = "t1",
            key = "trRegCnt",
            spec = TokenSpec(source = TokenSources.REGISTER, column = "custom:col_tr_cnt")
        )
        val tpl = TextTemplateConfig(
            id = "tpl1",
            name = "Main",
            source = "report33",
            headerTemplate = "",
            itemTemplate = "{col_tr_cnt}",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = ""
        )
        val regUsages = HealthInspector.findCustomRegColUsages(regCol, listOf(tok), listOf(tpl))
        assertEquals(2, regUsages.size)

        val cTab = CustomTabConfig(
            id = "ct1",
            name = "Panel",
            buttons = listOf(CustomTabButtonConfig(id = "b1", label = "Share", action = CustomTabActionType.OPEN_TEXT_REPORT))
        )
        val tplUsages = HealthInspector.findTextTemplateUsages(tpl, listOf(cTab), isActive = true)
        assertTrue(tplUsages.any { it.contains("Panel") })
    }

    @Test
    fun remarkPreviewAndValidationReportsUnknownPlaceholdersAndCycles() {
        val base = DefaultConfig.create()
        val cycTok = CustomTokenConfig(id = "t1", key = "cyc", value = "{cyc}")
        val tpl = base.remarksTemplates.copy(
            tr = "Trip {unknownKey} {cyc}",
            customPlaceholders = listOf(RemarkCustomPlaceholder(key = "zone", value = "East")),
            hiddenPlaceholders = listOf("sideWord")
        )
        val issues = validateRemarkTemplate(
            template = tpl.tr,
            remarksTemplates = tpl,
            customTokens = listOf(cycTok),
            tokenContext = buildContext(base.copy(customTokens = listOf(cycTok)), emptyList())
        )
        assertEquals(2, issues.size)

        val preview = previewRemarkPhrase(
            sampleTypeCode = "TR",
            sampleFlag = "oc",
            sampleSide = "D",
            sampleDurationMin = 30,
            sampleCbNo = "1",
            remarksTemplates = base.remarksTemplates.copy(
                tr = "T-{flagFull}-{dur}-{zone}",
                customPlaceholders = tpl.customPlaceholders
            ),
            dropdowns = base.dropdowns,
            feeders = base.feeders,
            customTokens = emptyList(),
            tokenContext = null
        )
        assertTrue(preview.output.contains("East"))
        assertTrue(preview.issues.isEmpty())
    }

    @Test
    fun backupCodecClampsRowLimitsAllowsAutoHeightAndRoundTripsHiddenPlaceholders() {
        val base = DefaultConfig.create()
        val customCfg = base.copy(
            eventsDefaultRows = 999,
            eventsMaxRows = 999,
            feedersMaxRows = 500,
            eventsLayout = TableLayoutConfig(rowHeightDp = 0, fontSizeSp = 12f, wrapText = true),
            remarksTemplates = base.remarksTemplates.copy(hiddenPlaceholders = listOf("cbNo", "sideWord"))
        )
        val payload = BackupPayload(
            exportedAt = "2026-12-22T10:00:00Z",
            date = "22/12/2026",
            mode = "R",
            isDarkTheme = true,
            events = emptyList(),
            feeders = base.feeders,
            config = customCfg,
            history = emptyList(),
            askSaveHistory = true
        )
        val json = BackupCodec.exportBackup(payload, "2026-12-22T10:00:00Z")
        val parsed = BackupCodec.importBackup(json).getOrThrow().payload

        assertEquals(500, parsed.config.eventsMaxRows)
        assertEquals(500, parsed.config.eventsDefaultRows)
        assertEquals(100, parsed.config.feedersMaxRows)
        assertEquals(0, parsed.config.eventsLayout.rowHeightDp)
        assertEquals(listOf("cbNo", "sideWord"), parsed.config.remarksTemplates.hiddenPlaceholders)
    }

    @Test
    fun xlsxAnalyzePopulatesAppFeederNameForFourColumnPreview() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
</Types>""".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/workbook.xml"))
            zip.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="33kV" sheetId="1" r:id="rId1"/></sheets>
</workbook>""".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zip.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
</Relationships>""".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zip.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="6" uniqueCount="6">
  <si><t>Name of 33 KV Feeder</t></si>
  <si><t>Actual Supply</t></si>
  <si><t>Reason</t></si>
  <si><t>Remarks</t></si>
  <si><t>Civil Line Feeder (CB-1)</t></si>
  <si><t>22/12/2026</t></si>
</sst>""".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    <row r="4">
      <c r="B4" t="s"><v>0</v></c>
      <c r="D4" t="s"><v>1</v></c>
      <c r="E4" t="s"><v>2</v></c>
      <c r="F4" t="s"><v>3</v></c>
    </row>
    <row r="6">
      <c r="B6" t="s"><v>4</v></c>
      <c r="D6"><v>24</v></c>
    </row>
  </sheetData>
</worksheet>""".toByteArray())
            zip.closeEntry()
        }

        val bytes = baos.toByteArray()
        val sheets = XlsxEngine.readWorkbookSheets(bytes)
        val appEntries = listOf(
            App33KvEntry(
                cbNo = "1",
                feederName = "Civil Line",
                actualSupply = "22.30",
                reason = "Tripping",
                remarks = "T-30m o/c"
            )
        )
        val analysis = XlsxEngine.analyzeSheetFor33Kv(
            xlsxBytes = bytes,
            sheet = sheets.first(),
            appEntries = appEntries,
            overrideMapping = ColumnMapping(feederCol = "B", actualSupplyCol = "D", reasonCol = "E", remarksCol = "F")
        )
        assertEquals(1, analysis.matchedRows.size)
        val row = analysis.matchedRows.first()
        assertEquals("1", row.cbNo)
        assertEquals(6, row.sheetRowNum)
        assertEquals("Civil Line Feeder (CB-1)", row.templateFeederText)
        assertEquals("Civil Line", row.appFeederName)
    }
}
