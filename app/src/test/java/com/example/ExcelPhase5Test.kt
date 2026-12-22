package com.example

import com.example.core.engine.App33KvEntry
import com.example.core.engine.ColumnMapping
import com.example.core.engine.XlsxEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ExcelPhase5Test {

    private fun buildSampleXlsx(): ByteArray {
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
  <Override PartName="/xl/calcChain.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.calcChain+xml"/>
</Types>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="33kV Daily" sheetId="1" r:id="rId1"/>
    <sheet name="Summary" sheetId="2" r:id="rId2"/>
  </sheets>
  <calcPr calcId="191029"/>
</workbook>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/calcChain" Target="calcChain.xml"/>
</Relationships>"""

        val sharedStrings = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="10" uniqueCount="10">
  <si><t>Dated:</t></si>
  <si><t>Name of 33 KV Feeder</t></si>
  <si><t>Scheduled Supply</t></si>
  <si><t>Actual Supply</t></si>
  <si><t>Reason</t></si>
  <si><t>Remarks</t></si>
  <si><t>Civil Line, (CB-1)</t></si>
  <si><t>Ladies Park, (CB-2)</t></si>
  <si><t>Old Spare, (CB-99)</t></si>
  <si><t>KEEP_UNTOUCHED</t></si>
</sst>"""

        val sheet1 = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    <row r="2">
      <c r="E2" t="s"><v>0</v></c>
      <c r="F2" s="9" t="inlineStr"><is><t>old-date</t></is></c>
    </row>
    <row r="4">
      <c r="B4" t="s"><v>1</v></c>
      <c r="C4" t="s"><v>2</v></c>
      <c r="D4" t="s"><v>3</v></c>
      <c r="E4" t="s"><v>4</v></c>
      <c r="F4" t="s"><v>5</v></c>
    </row>
    <row r="6">
      <c r="B6" t="s"><v>6</v></c>
      <c r="C6"><v>24</v></c>
      <c r="D6" s="5"><f>C6-1</f><v>23</v></c>
      <c r="E6" s="7"/>
      <c r="F6" s="8"/>
    </row>
    <row r="7">
      <c r="B7" t="s"><v>7</v></c>
      <c r="C7"><v>24</v></c>
      <c r="D7" s="5"><v>24</v></c>
    </row>
    <row r="8">
      <c r="B8" t="s"><v>8</v></c>
      <c r="C8"><v>24</v></c>
      <c r="D8" s="5"><v>19.5</v></c>
    </row>
  </sheetData>
  <mergeCells count="1">
    <mergeCell ref="B4:B5"/>
  </mergeCells>
</worksheet>"""

        val sheet2 = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="s"><v>9</v></c></row></sheetData></worksheet>"""

        val calcChain = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<calcChain xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><c r="D6" i="1"/></calcChain>"""

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            listOf(
                "[Content_Types].xml" to contentTypes,
                "xl/workbook.xml" to workbook,
                "xl/_rels/workbook.xml.rels" to rels,
                "xl/sharedStrings.xml" to sharedStrings,
                "xl/worksheets/sheet1.xml" to sheet1,
                "xl/worksheets/sheet2.xml" to sheet2,
                "xl/calcChain.xml" to calcChain
            ).forEach { (name, xml) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private fun unzipToMap(bytes: ByteArray): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                out[e.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        return out
    }

    @Test
    fun outputFileNameSanitizesDateAndBaseName() {
        assertEquals("Daily_33kV_12-22-2026.xlsx", XlsxEngine.outputExcelFileName("Daily.xlsx", "12/22/2026"))
        assertEquals("Substation_33kV_12-22-2026.xlsx", XlsxEngine.outputExcelFileName("path/to/Substation.XLSX", "12/22/2026"))
        assertEquals(1, XlsxEngine.colLetterToIndex("A"))
        assertEquals(27, XlsxEngine.colLetterToIndex("AA"))
        assertEquals("AA", XlsxEngine.indexToColLetter(27))
    }

    @Test
    fun analyzeDetectsMergedHeadersDateCellAndWarnings() {
        val xlsx = buildSampleXlsx()
        val sheets = XlsxEngine.readWorkbookSheets(xlsx)
        assertEquals(2, sheets.size)
        assertEquals("33kV Daily", sheets[0].name)

        val appEntries = listOf(
            App33KvEntry("1", "Civil Line", "22.30", "distribution", "0915 to 1045 trip"),
            App33KvEntry("2", "Ladies Park", "24", "", ""),
            App33KvEntry("5", "University", "0", "transmission", "0000 to 2400 s/d")
        )

        val analysis = XlsxEngine.analyzeSheetFor33Kv(xlsx, sheets[0], appEntries)
        assertEquals("B", analysis.detectedMapping.feederCol)
        assertEquals("C", analysis.detectedMapping.scheduledCol)
        assertEquals("D", analysis.detectedMapping.actualSupplyCol)
        assertEquals("E", analysis.detectedMapping.reasonCol)
        assertEquals("F", analysis.detectedMapping.remarksCol)
        assertEquals("F2", analysis.detectedMapping.dateCell)
        assertTrue(analysis.missingFields.isEmpty())

        // Matched CB-1 & CB-2, missing CB-5, extra CB-99
        assertEquals(2, analysis.matchedRows.size)
        assertEquals(1, analysis.missingInSheet.size)
        assertEquals("5", analysis.missingInSheet[0].cbNo)
        assertEquals(1, analysis.extraInSheet.size)
        assertEquals("99", analysis.extraInSheet[0].cbNo)
        assertTrue(analysis.warnings.any { it.contains("CB-5") })
        assertTrue(analysis.warnings.any { it.contains("CB-99") })
    }

    @Test
    fun fillWritesNumericSupplyPreservesStylesRemovesCalcChainAndSetsFullCalcOnLoad() {
        val xlsx = buildSampleXlsx()
        val sheet = XlsxEngine.readWorkbookSheets(xlsx)[0]
        val appEntries = listOf(
            App33KvEntry("1", "Civil Line", "22.30", "distribution", "0915 to 1045 trip"),
            App33KvEntry("2", "Ladies Park", "24", "", "")
        )
        val analysis = XlsxEngine.analyzeSheetFor33Kv(xlsx, sheet, appEntries)
        val result = XlsxEngine.generateFilledWorkbook(
            originalBytes = xlsx,
            analysis = analysis,
            mapping = analysis.detectedMapping,
            dateValue = "12/22/2026"
        )

        // Formula in D6 was overwritten
        assertEquals(1, result.removedFormulaCount)
        assertTrue(result.updatedCellCount >= 5)

        val outZip = unzipToMap(result.bytes)

        // calcChain removed from zip, Content_Types, and workbook rels
        assertFalse(outZip.containsKey("xl/calcChain.xml"))
        assertFalse(outZip["[Content_Types].xml"]!!.contains("calcChain"))
        assertFalse(outZip["xl/_rels/workbook.xml.rels"]!!.contains("calcChain"))

        // fullCalcOnLoad="1" set in xl/workbook.xml
        assertTrue(outZip["xl/workbook.xml"]!!.contains("fullCalcOnLoad=\"1\""))

        val s1 = outZip["xl/worksheets/sheet1.xml"]!!
        // Date cell updated as inlineStr with preserved style s="9"
        assertTrue(s1.contains("12/22/2026"))
        assertTrue(s1.contains("s=\"9\""))
        // Actual supply D6 written as NUMBER 22.3 (no formula, style s="5" preserved)
        assertTrue(s1.contains("<v>22.3</v>"))
        assertFalse(s1.contains("<f>C6-1</f>"))
        assertTrue(s1.contains("s=\"5\""))
        // Reason & Remarks inlineStr written
        assertTrue(s1.contains("distribution"))
        assertTrue(s1.contains("0915 to 1045 trip"))
        // Extra row CB-99 supply 19.5 untouched
        assertTrue(s1.contains("<v>19.5</v>"))
        // Second sheet untouched
        assertTrue(outZip["xl/worksheets/sheet2.xml"]!!.contains("<v>9</v>"))
    }

    @Test
    fun manualMappingOverrideReplacesDetectedColumns() {
        val xlsx = buildSampleXlsx()
        val sheet = XlsxEngine.readWorkbookSheets(xlsx)[0]
        val override = ColumnMapping(
            feederCol = "B",
            actualSupplyCol = "D",
            reasonCol = "E",
            remarksCol = "F",
            dateCell = "G2"
        )
        val analysis = XlsxEngine.analyzeSheetFor33Kv(xlsx, sheet, emptyList(), override)
        assertEquals("G2", analysis.detectedMapping.dateCell)
    }
}
