package com.example.core.engine

import com.example.core.model.FeederRow
import com.example.core.model.Report33Row
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.io.StringWriter
import java.math.BigDecimal
import java.util.LinkedHashMap
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

data class SheetInfo(
    val name: String,
    val path: String
)

data class ColumnMapping(
    val feederCol: String = "",
    val scheduledCol: String = "",
    val actualSupplyCol: String = "",
    val reasonCol: String = "",
    val remarksCol: String = "",
    val dateCell: String = ""
)

data class SheetFeederRowInfo(
    val rowNum: Int,
    val cbNo: String,
    val feederCellText: String,
    val feederCellRef: String
)

data class App33KvEntry(
    val cbNo: String,
    val feederName: String,
    val actualSupply: String,
    val reason: String,
    val remarks: String
)

data class PreviewRowItem(
    val cbNo: String,
    val sheetRowNum: Int,
    val templateFeederText: String,
    val appFeederName: String = "",
    val actualSupply: String,
    val reason: String,
    val remarks: String
)

data class SheetAnalysis(
    val sheetName: String,
    val sheetPath: String,
    val detectedMapping: ColumnMapping,
    val missingFields: List<String>,
    val availableColumns: List<String>,
    val headerBottomRow: Int,
    val sheetFeederRows: List<SheetFeederRowInfo>,
    val matchedRows: List<PreviewRowItem>,
    val missingInSheet: List<App33KvEntry>,
    val extraInSheet: List<SheetFeederRowInfo>,
    val warnings: List<String>
)

data class FillExcelResult(
    val bytes: ByteArray,
    val updatedCellCount: Int,
    val removedFormulaCount: Int
)

data class ParsedCellRef(
    val col: String,
    val colIndex: Int,
    val row: Int
)

private data class MergeRange(
    val top: Int,
    val bottom: Int,
    val left: Int,
    val right: Int
)

/**
 * Pure Kotlin .xlsx ZIP + XML surgical filler (zero Android imports).
 * Preserves all original formatting, styles, drawings, and untouched sheets byte-for-byte.
 */
object XlsxEngine {
    private const val SPREADSHEET_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL_ATTR_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val XML_NS = "http://www.w3.org/XML/1998/namespace"

    private val CELL_REF_REGEX = Regex("^([A-Za-z]+)(\\d+)$")
    private val CB_EXTRACT_REGEX = Regex("\\(\\s*CB\\s*-\\s*([A-Za-z0-9]+)\\s*\\)", RegexOption.IGNORE_CASE)
    private val DATED_WORD_REGEX = Regex("\\bDATED\\b", RegexOption.IGNORE_CASE)
    private val DATED_LABEL_REGEX = Regex("^DATED\\s*[:.\\-]?\\s*$", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val XML_DECL_REGEX = Regex("^<\\?xml[^?]*\\?>\\s*")

    fun outputExcelFileName(originalName: String, date: String): String {
        val base = originalName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("\\.xlsx$", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { "Report" }
        val safeBase = BackupCodec.sanitizeFilePart(base)
        val safeDate = BackupCodec.sanitizeFilePart(date).ifBlank { "report" }
        return "${safeBase}_33kV_${safeDate}.xlsx"
    }

    fun colLetterToIndex(col: String): Int {
        val clean = col.trim().uppercase()
        if (clean.isEmpty()) return 0
        var result = 0
        for (ch in clean) {
            if (ch !in 'A'..'Z') return 0
            result = result * 26 + (ch - 'A' + 1)
        }
        return result
    }

    fun indexToColLetter(index: Int): String {
        if (index <= 0) return ""
        var n = index
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    fun parseCellRef(ref: String): ParsedCellRef? {
        val clean = ref.trim().replace("$", "")
        val m = CELL_REF_REGEX.matchEntire(clean) ?: return null
        val col = m.groupValues[1].uppercase()
        val row = m.groupValues[2].toIntOrNull() ?: return null
        if (row <= 0) return null
        val colIdx = colLetterToIndex(col)
        if (colIdx <= 0) return null
        return ParsedCellRef(col = col, colIndex = colIdx, row = row)
    }

    fun buildApp33KvEntries(
        report33Rows: List<Report33Row>,
        feeders: List<FeederRow>
    ): List<App33KvEntry> {
        val eligibleFeeders = feeders
            .filter {
                it.cbNo.trim().isNotEmpty() &&
                    it.kv.trim() == "33" &&
                    !it.hideIn33kV.trim().equals("N", ignoreCase = true) &&
                    !it.isJackBus.trim().equals("Y", ignoreCase = true)
            }
            .sortedWith { a, b -> compareCb(a.cbNo, b.cbNo) }
            .take(15)

        return report33Rows.mapIndexed { idx, row ->
            val feeder = eligibleFeeders.getOrNull(idx)
            val cbFromDisplay = CB_EXTRACT_REGEX.find(row.feederDisplay)?.groupValues?.getOrNull(1).orEmpty()
            val cbNo = feeder?.cbNo?.trim()?.ifEmpty { cbFromDisplay } ?: cbFromDisplay
            App33KvEntry(
                cbNo = cbNo,
                feederName = feeder?.name?.trim()?.ifEmpty { row.feederDisplay } ?: row.feederDisplay,
                actualSupply = row.actualSupply,
                reason = row.reason,
                remarks = row.remarks
            )
        }
    }

    fun readWorkbookSheets(xlsxBytes: ByteArray): List<SheetInfo> {
        val entries = unzipAll(xlsxBytes)
        val wbBytes = findEntry(entries, "xl/workbook.xml")?.value
        val relsBytes = findEntry(entries, "xl/_rels/workbook.xml.rels")?.value
        if (wbBytes == null || relsBytes == null) {
            throw IllegalArgumentException("Ye valid .xlsx workbook nahi hai (workbook.xml ya rels nahi mila).")
        }

        val wbDoc = parseXmlBytes(wbBytes)
        val relsDoc = parseXmlBytes(relsBytes)

        val relMap = HashMap<String, String>()
        val relEls = elementsByLocalName(relsDoc, "Relationship")
        for (el in relEls) {
            val id = el.getAttribute("Id")
            val target = el.getAttribute("Target")
            if (id.isNotBlank() && target.isNotBlank()) {
                relMap[id] = normalizeTargetPath("xl", target)
            }
        }

        val sheets = mutableListOf<SheetInfo>()
        val sheetEls = elementsByLocalName(wbDoc, "sheet")
        sheetEls.forEachIndexed { idx, el ->
            val name = el.getAttribute("name").ifBlank { "Sheet ${idx + 1}" }
            val rId = el.getAttributeNS(REL_ATTR_NS, "id").ifBlank { el.getAttribute("r:id") }
            val path = relMap[rId]
            if (path != null && findEntry(entries, path) != null) {
                sheets.add(SheetInfo(name = name, path = findEntry(entries, path)!!.key))
            }
        }

        if (sheets.isEmpty()) {
            throw IllegalArgumentException("Workbook me koi worksheet nahi mili.")
        }
        return sheets
    }

    fun analyzeSheetFor33Kv(
        xlsxBytes: ByteArray,
        sheet: SheetInfo,
        appEntries: List<App33KvEntry>,
        overrideMapping: ColumnMapping? = null
    ): SheetAnalysis {
        val entries = unzipAll(xlsxBytes)
        val wsEntry = findEntry(entries, sheet.path)
            ?: throw IllegalArgumentException("Sheet file \"${sheet.path}\" zip me nahi mili.")

        val wsDoc = parseXmlBytes(wsEntry.value)
        val sharedStrings = readSharedStrings(entries)
        val merges = parseMerges(wsDoc)

        val cellValues = HashMap<String, String>()
        var maxColIndex = 10
        var maxRow = 0

        for (rowEl in elementsByLocalName(wsDoc, "row")) {
            for (cEl in elementsByLocalName(rowEl, "c")) {
                val parsed = parseCellRef(cEl.getAttribute("r")) ?: continue
                if (parsed.colIndex > maxColIndex) maxColIndex = parsed.colIndex
                if (parsed.row > maxRow) maxRow = parsed.row
                cellValues["${parsed.row}:${parsed.colIndex}"] = readCellText(cEl, sharedStrings)
            }
        }

        data class EffCell(val text: String, val topRow: Int, val leftCol: Int, val rightCol: Int, val bottomRow: Int)

        fun getEffectiveText(r: Int, cIdx: Int): EffCell {
            val merge = findMergeForCell(r, cIdx, merges)
            return if (merge != null) {
                EffCell(
                    text = cellValues["${merge.top}:${merge.left}"].orEmpty(),
                    topRow = merge.top,
                    leftCol = merge.left,
                    rightCol = merge.right,
                    bottomRow = merge.bottom
                )
            } else {
                EffCell(
                    text = cellValues["$r:$cIdx"].orEmpty(),
                    topRow = r,
                    leftCol = cIdx,
                    rightCol = cIdx,
                    bottomRow = r
                )
            }
        }

        var detectedDateCell = ""
        var feederCol = ""
        var feederHeaderBottom = 0
        var scheduledCol = ""
        var scheduledHeaderBottom = 0
        var actualSupplyCol = ""
        var actualHeaderBottom = 0
        var reasonCol = ""
        var reasonHeaderBottom = 0
        var remarksCol = ""
        var remarksHeaderBottom = 0

        val scanMaxRow = minOf(maxOf(maxRow, 25), 30)
        for (r in 1..scanMaxRow) {
            for (c in 1..maxColIndex) {
                val eff = getEffectiveText(r, c)
                if (eff.topRow != r || eff.leftCol != c) continue
                val norm = eff.text.replace(MULTI_SPACE_REGEX, " ").trim().uppercase()
                if (norm.isEmpty()) continue

                if (detectedDateCell.isEmpty() && DATED_WORD_REGEX.containsMatchIn(norm)) {
                    if (DATED_LABEL_REGEX.matches(norm)) {
                        val nextEff = getEffectiveText(r, eff.rightCol + 1)
                        detectedDateCell = "${indexToColLetter(nextEff.leftCol)}${nextEff.topRow}"
                    }
                }
                if (feederCol.isEmpty() && (norm.contains("NAME OF 33 KV FEEDER") || norm.contains("NAME OF 33KV FEEDER"))) {
                    feederCol = indexToColLetter(eff.leftCol)
                    feederHeaderBottom = eff.bottomRow
                }
                if (scheduledCol.isEmpty() && norm.contains("SCHEDULED")) {
                    scheduledCol = indexToColLetter(eff.leftCol)
                    scheduledHeaderBottom = eff.bottomRow
                }
                if (actualSupplyCol.isEmpty() && norm.contains("ACTUAL SUPPLY")) {
                    actualSupplyCol = indexToColLetter(eff.leftCol)
                    actualHeaderBottom = eff.bottomRow
                }
                if (reasonCol.isEmpty() && norm.contains("REASON")) {
                    reasonCol = indexToColLetter(eff.leftCol)
                    reasonHeaderBottom = eff.bottomRow
                }
                if (remarksCol.isEmpty() && norm.contains("REMARKS")) {
                    remarksCol = indexToColLetter(eff.leftCol)
                    remarksHeaderBottom = eff.bottomRow
                }
            }
        }

        val effectiveMapping = if (overrideMapping != null) {
            ColumnMapping(
                feederCol = overrideMapping.feederCol.ifBlank { feederCol },
                scheduledCol = overrideMapping.scheduledCol.ifBlank { scheduledCol },
                actualSupplyCol = overrideMapping.actualSupplyCol.ifBlank { actualSupplyCol },
                reasonCol = overrideMapping.reasonCol.ifBlank { reasonCol },
                remarksCol = overrideMapping.remarksCol.ifBlank { remarksCol },
                dateCell = overrideMapping.dateCell.ifBlank { detectedDateCell }
            )
        } else {
            ColumnMapping(
                feederCol = feederCol,
                scheduledCol = scheduledCol,
                actualSupplyCol = actualSupplyCol,
                reasonCol = reasonCol,
                remarksCol = remarksCol,
                dateCell = detectedDateCell
            )
        }

        val missingFields = mutableListOf<String>()
        if (effectiveMapping.feederCol.isBlank()) missingFields.add("Feeder Name column")
        if (effectiveMapping.actualSupplyCol.isBlank()) missingFields.add("Actual Supply column")
        if (effectiveMapping.reasonCol.isBlank()) missingFields.add("Reason column")
        if (effectiveMapping.remarksCol.isBlank()) missingFields.add("Remarks column")
        if (effectiveMapping.dateCell.isBlank()) missingFields.add("Date cell")

        val headerBottomRow = listOf(
            feederHeaderBottom,
            scheduledHeaderBottom,
            actualHeaderBottom,
            reasonHeaderBottom,
            remarksHeaderBottom
        ).maxOrNull() ?: 0

        val sheetFeederRows = mutableListOf<SheetFeederRowInfo>()
        val feederColIdx = colLetterToIndex(effectiveMapping.feederCol)
        if (feederColIdx > 0) {
            val startRow = if (headerBottomRow > 0) headerBottomRow + 1 else 1
            for (r in startRow..maxRow) {
                val eff = getEffectiveText(r, feederColIdx)
                if (eff.topRow != r || eff.leftCol != feederColIdx) continue
                val cbNo = CB_EXTRACT_REGEX.find(eff.text)?.groupValues?.getOrNull(1)?.trim()
                if (!cbNo.isNullOrEmpty()) {
                    sheetFeederRows.add(
                        SheetFeederRowInfo(
                            rowNum = r,
                            cbNo = cbNo,
                            feederCellText = eff.text.trim(),
                            feederCellRef = "${effectiveMapping.feederCol.uppercase()}$r"
                        )
                    )
                }
            }
        }

        val sheetByCb = LinkedHashMap<String, SheetFeederRowInfo>()
        for (sRow in sheetFeederRows) {
            sheetByCb.putIfAbsent(sRow.cbNo.lowercase(), sRow)
        }
        val appByCb = LinkedHashMap<String, App33KvEntry>()
        for (aEntry in appEntries) {
            if (aEntry.cbNo.isNotBlank()) {
                appByCb.putIfAbsent(aEntry.cbNo.lowercase(), aEntry)
            }
        }

        val matchedRows = mutableListOf<PreviewRowItem>()
        val missingInSheet = mutableListOf<App33KvEntry>()
        for (aEntry in appEntries) {
            val sRow = sheetByCb[aEntry.cbNo.lowercase()]
            if (sRow != null) {
                matchedRows.add(
                    PreviewRowItem(
                        cbNo = aEntry.cbNo,
                        sheetRowNum = sRow.rowNum,
                        templateFeederText = sRow.feederCellText,
                        appFeederName = aEntry.feederName,
                        actualSupply = aEntry.actualSupply,
                        reason = aEntry.reason,
                        remarks = aEntry.remarks
                    )
                )
            } else {
                missingInSheet.add(aEntry)
            }
        }

        val extraInSheet = sheetFeederRows.filter { !appByCb.containsKey(it.cbNo.lowercase()) }

        val warnings = mutableListOf<String>()
        if (missingFields.isNotEmpty()) {
            warnings.add("Ye jagah sheet me auto-detect nahi hui: ${missingFields.joinToString(", ")}. Neeche box se khud chunein.")
        }
        if (effectiveMapping.feederCol.isNotBlank() && sheetFeederRows.isEmpty()) {
            warnings.add("Chuni hui sheet \"${sheet.name}\" me \"(CB-n)\" wale feeder rows nahi mile — galat sheet ho sakti hai.")
        } else if (effectiveMapping.feederCol.isBlank()) {
            warnings.add("Feeder column nahi mila, isliye sheet me CB number rows dhoondi nahi ja sakin.")
        }
        if (missingInSheet.isNotEmpty() && sheetFeederRows.isNotEmpty()) {
            val list = missingInSheet.joinToString(", ") { "CB-${it.cbNo} (${it.feederName})" }
            warnings.add("App ke ye 33 kV feeder is sheet me nahi mile: $list.")
        }
        if (extraInSheet.isNotEmpty()) {
            val list = extraInSheet.joinToString(", ") { "CB-${it.cbNo} (Row ${it.rowNum})" }
            warnings.add("Sheet me ye CB app ki 33 kV report me nahi hain (inhe nahi chheda jayega): $list.")
        }

        val availableCols = (1..maxOf(maxColIndex + 2, 12)).map { indexToColLetter(it) }

        return SheetAnalysis(
            sheetName = sheet.name,
            sheetPath = wsEntry.key,
            detectedMapping = effectiveMapping,
            missingFields = missingFields,
            availableColumns = availableCols,
            headerBottomRow = headerBottomRow,
            sheetFeederRows = sheetFeederRows,
            matchedRows = matchedRows,
            missingInSheet = missingInSheet,
            extraInSheet = extraInSheet,
            warnings = warnings
        )
    }

    fun generateFilledWorkbook(
        originalBytes: ByteArray,
        analysis: SheetAnalysis,
        mapping: ColumnMapping,
        dateValue: String,
        extraTokenCells: Map<String, String> = emptyMap()
    ): FillExcelResult {
        val entries = unzipAll(originalBytes)
        val wsEntry = findEntry(entries, analysis.sheetPath)
            ?: throw IllegalArgumentException("Chuni hui sheet \"${analysis.sheetPath}\" workbook me nahi mili.")

        val originalWsXml = wsEntry.value.toString(Charsets.UTF_8)
        val wsDoc = parseXmlBytes(wsEntry.value)
        val ns = wsDoc.documentElement.namespaceURI ?: SPREADSHEET_NS
        val sheetDataEl = elementsByLocalName(wsDoc, "sheetData").firstOrNull()
            ?: throw IllegalArgumentException("Sheet XML me sheetData nahi mila.")

        var updatedCellCount = 0
        var removedFormulaCount = 0

        // 1. Update Date cell as inlineStr
        if (mapping.dateCell.trim().isNotEmpty()) {
            val parsedDate = parseCellRef(mapping.dateCell)
                ?: throw IllegalArgumentException("Date cell reference \"${mapping.dateCell}\" valid nahi hai (jaise F2 likho).")
            val rowEl = getOrCreateRowElement(wsDoc, sheetDataEl, parsedDate.row, ns)
            val (cellEl, _) = getOrCreateCellElement(wsDoc, rowEl, parsedDate.col, parsedDate.row, ns)
            if (setCellInlineString(wsDoc, cellEl, dateValue, ns)) removedFormulaCount++
            updatedCellCount++
        }

        // 2. Update matched feeder rows (Actual Supply as NUMBER, Reason & Remarks as inlineStr)
        val supplyCol = mapping.actualSupplyCol.trim().uppercase()
        val reasonCol = mapping.reasonCol.trim().uppercase()
        val remarksCol = mapping.remarksCol.trim().uppercase()

        for (item in analysis.matchedRows) {
            val rowEl = getOrCreateRowElement(wsDoc, sheetDataEl, item.sheetRowNum, ns)

            if (supplyCol.isNotEmpty()) {
                val numVal = item.actualSupply.trim().toDoubleOrNull()
                    ?: throw IllegalArgumentException("CB-${item.cbNo} ki supply \"${item.actualSupply}\" valid number nahi hai.")
                val (cellEl, _) = getOrCreateCellElement(wsDoc, rowEl, supplyCol, item.sheetRowNum, ns)
                if (setCellNumericValue(wsDoc, cellEl, numVal, ns)) removedFormulaCount++
                updatedCellCount++
            }

            if (reasonCol.isNotEmpty()) {
                val (cellEl, existed) = getOrCreateCellElement(wsDoc, rowEl, reasonCol, item.sheetRowNum, ns)
                if (item.reason.isNotEmpty() || existed) {
                    if (setCellInlineString(wsDoc, cellEl, item.reason, ns)) removedFormulaCount++
                    updatedCellCount++
                } else {
                    rowEl.removeChild(cellEl)
                }
            }

            if (remarksCol.isNotEmpty()) {
                val (cellEl, existed) = getOrCreateCellElement(wsDoc, rowEl, remarksCol, item.sheetRowNum, ns)
                if (item.remarks.isNotEmpty() || existed) {
                    if (setCellInlineString(wsDoc, cellEl, item.remarks, ns)) removedFormulaCount++
                    updatedCellCount++
                } else {
                    rowEl.removeChild(cellEl)
                }
            }
        }

        // 2b. Optional extra cell writes from custom token mappings
        for ((cellRef, cellValue) in extraTokenCells) {
            val parsed = parseCellRef(cellRef) ?: continue
            val rowEl = getOrCreateRowElement(wsDoc, sheetDataEl, parsed.row, ns)
            val (cellEl, _) = getOrCreateCellElement(wsDoc, rowEl, parsed.col, parsed.row, ns)
            val asNum = cellValue.trim().toDoubleOrNull()
            val overwroteFormula = if (asNum != null && !cellValue.trim().startsWith("0") && !cellValue.contains(' ')) {
                setCellNumericValue(wsDoc, cellEl, asNum, ns)
            } else {
                setCellInlineString(wsDoc, cellEl, cellValue, ns)
            }
            if (overwroteFormula) removedFormulaCount++
            updatedCellCount++
        }

        entries[wsEntry.key] = serializeWithOriginalHeader(originalWsXml, wsDoc).toByteArray(Charsets.UTF_8)

        // 3. Set fullCalcOnLoad="1" in xl/workbook.xml
        val wbEntry = findEntry(entries, "xl/workbook.xml")
        if (wbEntry != null) {
            val origWbXml = wbEntry.value.toString(Charsets.UTF_8)
            entries[wbEntry.key] = setWorkbookFullCalcOnLoad(origWbXml, wbEntry.value).toByteArray(Charsets.UTF_8)
        }

        // 4. Remove calcChain.xml and all references if any formula cell was overwritten
        if (removedFormulaCount > 0) {
            val calcKeys = entries.keys.filter { it.lowercase().endsWith("calcchain.xml") }
            for (k in calcKeys) {
                entries.remove(k)
            }

            val ctEntry = findEntry(entries, "[Content_Types].xml")
            if (ctEntry != null) {
                val origCtXml = ctEntry.value.toString(Charsets.UTF_8)
                val ctDoc = parseXmlBytes(ctEntry.value)
                for (el in elementsByLocalName(ctDoc, "Override").toList()) {
                    val partName = el.getAttribute("PartName").lowercase()
                    if (partName.endsWith("/calcchain.xml") || partName == "/xl/calcchain.xml") {
                        el.parentNode?.removeChild(el)
                    }
                }
                entries[ctEntry.key] = serializeWithOriginalHeader(origCtXml, ctDoc).toByteArray(Charsets.UTF_8)
            }

            val relsEntry = findEntry(entries, "xl/_rels/workbook.xml.rels")
            if (relsEntry != null) {
                val origRelsXml = relsEntry.value.toString(Charsets.UTF_8)
                val relsDoc = parseXmlBytes(relsEntry.value)
                for (el in elementsByLocalName(relsDoc, "Relationship").toList()) {
                    val target = el.getAttribute("Target").lowercase()
                    val type = el.getAttribute("Type").lowercase()
                    if (target.endsWith("calcchain.xml") || type.endsWith("/calcchain")) {
                        el.parentNode?.removeChild(el)
                    }
                }
                entries[relsEntry.key] = serializeWithOriginalHeader(origRelsXml, relsDoc).toByteArray(Charsets.UTF_8)
            }
        }

        return FillExcelResult(
            bytes = zipAll(entries),
            updatedCellCount = updatedCellCount,
            removedFormulaCount = removedFormulaCount
        )
    }

    // ---- ZIP helpers ----

    private fun unzipAll(bytes: ByteArray): LinkedHashMap<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    map[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun zipAll(entries: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            zos.setLevel(Deflater.DEFAULT_COMPRESSION)
            for ((name, data) in entries) {
                val entry = ZipEntry(name)
                zos.putNextEntry(entry)
                zos.write(data)
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private fun findEntry(entries: Map<String, ByteArray>, path: String): Map.Entry<String, ByteArray>? {
        val direct = entries.entries.firstOrNull { it.key == path }
        if (direct != null) return direct
        return entries.entries.firstOrNull { it.key.equals(path, ignoreCase = true) }
    }

    private fun normalizeTargetPath(baseDir: String, target: String): String {
        val t = target.replace("\\", "/").trim()
        val combined = if (t.startsWith("/")) {
            t.removePrefix("/")
        } else {
            "$baseDir/$t"
        }
        val parts = ArrayDeque<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return parts.joinToString("/")
    }

    // ---- XML helpers ----

    private fun newDocumentBuilderFactory(): DocumentBuilderFactory =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            try {
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (_: Exception) {
                // Ignore unsupported features on older Android XML parsers
            }
        }

    private fun parseXmlBytes(bytes: ByteArray): Document {
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val builder = newDocumentBuilderFactory().newDocumentBuilder()
        return builder.parse(InputSource(StringReader(text)))
    }

    private fun serializeWithOriginalHeader(originalXml: String, doc: Document): String {
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.INDENT, "no")
        }
        val sw = StringWriter()
        transformer.transform(DOMSource(doc), StreamResult(sw))
        val body = sw.toString()
        val origDecl = XML_DECL_REGEX.find(originalXml.removePrefix("\uFEFF"))?.value
        val decl = origDecl ?: "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
        return decl + body
    }

    private fun setWorkbookFullCalcOnLoad(originalWbXml: String, wbBytes: ByteArray): String {
        val wbDoc = parseXmlBytes(wbBytes)
        val ns = wbDoc.documentElement.namespaceURI ?: SPREADSHEET_NS
        var calcPr = elementsByLocalName(wbDoc, "calcPr").firstOrNull()
        if (calcPr == null) {
            calcPr = wbDoc.createElementNS(ns, "calcPr")
            val extLst = elementsByLocalName(wbDoc, "extLst").firstOrNull()
            if (extLst != null && extLst.parentNode === wbDoc.documentElement) {
                wbDoc.documentElement.insertBefore(calcPr, extLst)
            } else {
                wbDoc.documentElement.appendChild(calcPr)
            }
        }
        calcPr.setAttribute("fullCalcOnLoad", "1")
        return serializeWithOriginalHeader(originalWbXml, wbDoc)
    }

    private fun elementsByLocalName(root: Document, localName: String): List<Element> {
        val nodes = root.getElementsByTagNameNS("*", localName)
        val source = if (nodes.length > 0) nodes else root.getElementsByTagName(localName)
        return List(source.length) { source.item(it) as Element }
    }

    private fun elementsByLocalName(root: Element, localName: String): List<Element> {
        val nodes = root.getElementsByTagNameNS("*", localName)
        val source = if (nodes.length > 0) nodes else root.getElementsByTagName(localName)
        return List(source.length) { source.item(it) as Element }
    }

    private fun readSharedStrings(entries: Map<String, ByteArray>): List<String> {
        val ssEntry = findEntry(entries, "xl/sharedStrings.xml") ?: return emptyList()
        val doc = parseXmlBytes(ssEntry.value)
        return elementsByLocalName(doc, "si").map { si ->
            elementsByLocalName(si, "t").joinToString("") { it.textContent.orEmpty() }
        }
    }

    private fun readCellText(cEl: Element, sharedStrings: List<String>): String {
        return when (cEl.getAttribute("t")) {
            "s" -> {
                val idx = elementsByLocalName(cEl, "v").firstOrNull()?.textContent?.trim()?.toIntOrNull()
                    ?: return ""
                sharedStrings.getOrElse(idx) { "" }
            }
            "inlineStr" -> {
                val isEl = elementsByLocalName(cEl, "is").firstOrNull() ?: return ""
                elementsByLocalName(isEl, "t").joinToString("") { it.textContent.orEmpty() }
            }
            else -> elementsByLocalName(cEl, "v").firstOrNull()?.textContent.orEmpty()
        }
    }

    private fun parseMerges(wsDoc: Document): List<MergeRange> {
        val merges = mutableListOf<MergeRange>()
        for (el in elementsByLocalName(wsDoc, "mergeCell")) {
            val parts = el.getAttribute("ref").split(':')
            if (parts.size != 2) continue
            val start = parseCellRef(parts[0]) ?: continue
            val end = parseCellRef(parts[1]) ?: continue
            merges.add(
                MergeRange(
                    top = minOf(start.row, end.row),
                    bottom = maxOf(start.row, end.row),
                    left = minOf(start.colIndex, end.colIndex),
                    right = maxOf(start.colIndex, end.colIndex)
                )
            )
        }
        return merges
    }

    private fun findMergeForCell(row: Int, colIndex: Int, merges: List<MergeRange>): MergeRange? =
        merges.firstOrNull { row in it.top..it.bottom && colIndex in it.left..it.right }

    private fun getOrCreateRowElement(wsDoc: Document, sheetDataEl: Element, rowNum: Int, ns: String): Element {
        var insertBeforeEl: Element? = null
        for (rEl in elementsByLocalName(sheetDataEl, "row")) {
            val rAttr = rEl.getAttribute("r").toIntOrNull() ?: 0
            if (rAttr == rowNum) return rEl
            if (rAttr > rowNum && insertBeforeEl == null) {
                insertBeforeEl = rEl
            }
        }
        val newRow = wsDoc.createElementNS(ns, "row")
        newRow.setAttribute("r", rowNum.toString())
        if (insertBeforeEl != null) {
            sheetDataEl.insertBefore(newRow, insertBeforeEl)
        } else {
            sheetDataEl.appendChild(newRow)
        }
        return newRow
    }

    private fun getOrCreateCellElement(
        wsDoc: Document,
        rowEl: Element,
        colLetter: String,
        rowNum: Int,
        ns: String
    ): Pair<Element, Boolean> {
        val targetRef = "${colLetter.uppercase()}$rowNum"
        val targetColIdx = colLetterToIndex(colLetter)
        var insertBeforeEl: Element? = null

        for (cEl in elementsByLocalName(rowEl, "c")) {
            val ref = cEl.getAttribute("r").uppercase()
            if (ref == targetRef) return cEl to true
            val parsed = parseCellRef(ref)
            if (parsed != null && parsed.colIndex > targetColIdx && insertBeforeEl == null) {
                insertBeforeEl = cEl
            }
        }

        val newCell = wsDoc.createElementNS(ns, "c")
        newCell.setAttribute("r", targetRef)
        if (insertBeforeEl != null) {
            rowEl.insertBefore(newCell, insertBeforeEl)
        } else {
            rowEl.appendChild(newCell)
        }
        return newCell to false
    }

    private fun clearCellChildrenAndFormula(cellEl: Element): Boolean {
        var hadFormula = false
        val childList = cellEl.childNodes
        val toRemove = mutableListOf<Node>()
        for (i in 0 until childList.length) {
            val child = childList.item(i)
            if (child.nodeType == Node.ELEMENT_NODE) {
                val local = child.localName ?: child.nodeName.substringAfterLast(':')
                if (local == "f") {
                    hadFormula = true
                    toRemove.add(child)
                } else if (local == "v" || local == "is") {
                    toRemove.add(child)
                }
            }
        }
        for (node in toRemove) {
            cellEl.removeChild(node)
        }
        return hadFormula
    }

    private fun formatExcelNumber(value: Double): String {
        if (value == value.toLong().toDouble()) return value.toLong().toString()
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    }

    private fun setCellNumericValue(wsDoc: Document, cellEl: Element, numValue: Double, ns: String): Boolean {
        val hadFormula = clearCellChildrenAndFormula(cellEl)
        cellEl.removeAttribute("t")
        val vEl = wsDoc.createElementNS(ns, "v")
        vEl.textContent = formatExcelNumber(numValue)
        cellEl.appendChild(vEl)
        return hadFormula
    }

    private fun setCellInlineString(wsDoc: Document, cellEl: Element, text: String, ns: String): Boolean {
        val hadFormula = clearCellChildrenAndFormula(cellEl)
        if (text.isEmpty()) {
            cellEl.removeAttribute("t")
            return hadFormula
        }
        cellEl.setAttribute("t", "inlineStr")
        val isEl = wsDoc.createElementNS(ns, "is")
        val tEl = wsDoc.createElementNS(ns, "t")
        if (text.first().isWhitespace() || text.last().isWhitespace()) {
            tEl.setAttributeNS(XML_NS, "xml:space", "preserve")
        }
        tEl.textContent = text
        isEl.appendChild(tEl)
        cellEl.appendChild(isEl)
        return hadFormula
    }
}
