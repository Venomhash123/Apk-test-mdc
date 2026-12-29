package com.example.core.model

enum class EventTypeCode {
    TR, BD, TRBD, SD, RO, OP, FR, JB
}

enum class SideCode(val code: String) {
    NONE(""),
    D("D"),
    T("T")
}

enum class EventColumnKey(val key: String) {
    CB_NO("cbNo"),
    SE("se"),
    FLAG("flag"),
    TAK("tak"),
    TYPE("type"),
    SIDE("side"),
    REASON("reason"),
    JACK_BUS_CB("jackBusCb");

    companion object {
        fun fromKey(key: String): EventColumnKey? = entries.firstOrNull { it.key == key }
    }
}

enum class ColumnAllowedMode(val raw: String) {
    ANY("any"),
    DIGITS_ONLY("digits_only"),
    HHMM("hhmm"),
    LETTERS_ONLY("letters_only"),
    DROPDOWN_ONLY("dropdown_only"),
    REGEX("regex");

    companion object {
        fun fromRaw(raw: String): ColumnAllowedMode =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: ANY
    }
}

data class DropdownOptionItem(
    val code: String,
    val fullForm: String
)

data class DropdownConfig(
    val flag: List<DropdownOptionItem>,
    val type: List<DropdownOptionItem>,
    val side: List<DropdownOptionItem>
)

data class ColumnRuleConfig(
    val key: EventColumnKey,
    val label: String,
    val required: Boolean,
    val allowedMode: ColumnAllowedMode,
    val minLength: Int = 0,
    val maxLength: Int = 0,
    val customRegex: String = "",
    val checkOutsideDropdown: Boolean = false,
    val customErrorMsg: String = "",
    val disableManualEntry: Boolean = false,
    val inputType: ManualInputType = ManualInputType.ANY_TEXT,
    val minNumber: String = "",
    val maxNumber: String = "",
    val options: List<String> = emptyList(),
    val requiredWithColumns: List<String> = emptyList(),
    val requiredWhenValues: List<String> = emptyList()
)

data class ColumnRulesConfig(
    val cbNo: ColumnRuleConfig,
    val se: ColumnRuleConfig,
    val flag: ColumnRuleConfig,
    val tak: ColumnRuleConfig,
    val type: ColumnRuleConfig,
    val side: ColumnRuleConfig,
    val reason: ColumnRuleConfig = ColumnRuleConfig(
        key = EventColumnKey.REASON,
        label = "G · Remark",
        required = false,
        allowedMode = ColumnAllowedMode.ANY,
        minLength = 0,
        maxLength = 0,
        customRegex = "",
        checkOutsideDropdown = false,
        customErrorMsg = "",
        disableManualEntry = false
    ),
    val jackBusCb: ColumnRuleConfig
) {
    fun get(key: EventColumnKey): ColumnRuleConfig = when (key) {
        EventColumnKey.CB_NO -> cbNo
        EventColumnKey.SE -> se
        EventColumnKey.FLAG -> flag
        EventColumnKey.TAK -> tak
        EventColumnKey.TYPE -> type
        EventColumnKey.SIDE -> side
        EventColumnKey.REASON -> reason
        EventColumnKey.JACK_BUS_CB -> jackBusCb
    }

    fun orderedList(): List<ColumnRuleConfig> = listOf(cbNo, se, flag, tak, type, side, reason, jackBusCb)
}

data class RemarkCustomRule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val types: List<String> = emptyList(),
    val flags: List<String> = emptyList(),
    val sides: List<String> = emptyList(),
    val cbList: List<String> = emptyList(),
    val minMinutes: Int = 0,
    val template: String = "{range} {type}",
    val kvList: List<String> = emptyList(),
    val maxMinutes: Int = 0,
    val mergeMode: String = "" // "" = inherit, "MERGE" = force TR+BD merge, "SEPARATE" = keep separate
)

data class RemarkCustomPlaceholder(
    val key: String,
    val value: String
)

data class RemarksTemplateConfig(
    val tr: String,
    val bd: String,
    val trbd: String,
    val sd: String,
    val ro: String,
    val op: String,
    val fr: String,
    val trAndBdMerged: String,
    val separator: String,
    val customRules: List<RemarkCustomRule> = emptyList(),
    val customPlaceholders: List<RemarkCustomPlaceholder> = emptyList(),
    val hiddenPlaceholders: List<String> = emptyList(),
    // Universal Remarks settings (132 kV, 33 kV, 11 kV, 220 kV, or any feeder)
    val universalEnabled: Boolean = true,
    val enabledKvLevels: List<String> = emptyList(), // empty = ALL voltage levels
    val universalSeparator: String = ", ",
    val universalMergeTrBd: Boolean = true,
    val universalMergeWindowMin: Int = 0, // 0 = exact same SE & TAK time
    val universalIncludeFeedNote: Boolean = true,
    val universalEmptyText: String = "",
    val universalPrefixTemplate: String = "{feeder} (CB-{cb}): ",
    val universalRowSeparator: String = "\n",
    val universalSkipTypes: List<String> = emptyList(),
    val universalSortOrder: String = "TIME", // "TIME", "REVERSE", "TYPE"
    val kv132LineTemplate: String = "",
    val kv33LineTemplate: String = "",
    val otherKvLineTemplate: String = ""
)

data class TextTemplateSection(
    val id: String,
    val title: String = "",
    val source: String = "report33",
    val itemTemplate: String = "",
    val itemSeparator: String = "\n",
    val filterField: String = "",
    val filterOp: String = "",
    val filterValue: String = "",
    val skipField: String = "",
    val skipOp: String = "",
    val skipValue: String = ""
)

enum class TextBlockType(val raw: String) {
    SIMPLE("simple"),
    ITEM("item");

    companion object {
        fun fromRaw(raw: String?): TextBlockType =
            if (raw.equals(ITEM.raw, ignoreCase = true)) ITEM else SIMPLE
    }
}

data class TextTemplateBlock(
    val id: String,
    val type: String = TextBlockType.SIMPLE.raw,
    val title: String = "",
    val text: String = "",
    val source: String = "report33",
    val sources: List<String> = emptyList(),
    val itemTemplate: String = "",
    val itemSeparator: String = "\\n",
    val filterField: String = "",
    val filterOp: String = "",
    val filterValue: String = "",
    val skipField: String = "",
    val skipOp: String = "",
    val skipValue: String = ""
) {
    fun blockType(): TextBlockType = TextBlockType.fromRaw(type)
    fun isSimple(): Boolean = blockType() == TextBlockType.SIMPLE
    fun isItem(): Boolean = blockType() == TextBlockType.ITEM

    fun effectiveSources(): List<String> {
        val cleaned = sources.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        return if (cleaned.isNotEmpty()) cleaned else listOf(source.trim().ifEmpty { "report33" })
    }
}

data class TextTemplateConfig(
    val id: String,
    val name: String,
    val source: String,
    val headerTemplate: String,
    val itemTemplate: String,
    val skipCondition: String,
    val itemSeparator: String,
    val footerTemplate: String,
    val skipField: String = "",
    val skipOp: String = "",
    val skipValue: String = "",
    val sources: List<String> = emptyList(),
    val extraSections: List<TextTemplateSection> = emptyList(),
    val mode: String = MODE_ITEM,
    val simpleTextTemplate: String = "",
    val blocks: List<TextTemplateBlock> = emptyList()
) {
    fun isSimpleMode(): Boolean = mode.equals(MODE_SIMPLE, ignoreCase = true)

    fun effectiveSources(): List<String> {
        val cleaned = sources.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        return if (cleaned.isNotEmpty()) cleaned else listOf(source.trim().ifEmpty { "report33" })
    }

    fun toEditableBlocks(): List<TextTemplateBlock> {
        if (blocks.isNotEmpty()) return blocks
        val out = ArrayList<TextTemplateBlock>()
        if (headerTemplate.isNotBlank()) {
            out.add(
                TextTemplateBlock(
                    id = "${id}_blk_hdr",
                    type = TextBlockType.SIMPLE.raw,
                    text = headerTemplate
                )
            )
        }
        if (isSimpleMode()) {
            if (simpleTextTemplate.isNotBlank()) {
                out.add(
                    TextTemplateBlock(
                        id = "${id}_blk_simple",
                        type = TextBlockType.SIMPLE.raw,
                        text = simpleTextTemplate
                    )
                )
            }
        } else {
            if (itemTemplate.isNotBlank()) {
                val effSrcs = effectiveSources()
                out.add(
                    TextTemplateBlock(
                        id = "${id}_blk_item",
                        type = TextBlockType.ITEM.raw,
                        source = effSrcs.first(),
                        sources = effSrcs,
                        itemTemplate = itemTemplate,
                        itemSeparator = itemSeparator,
                        skipField = skipField,
                        skipOp = skipOp,
                        skipValue = skipValue
                    )
                )
            }
            extraSections.forEachIndexed { sIdx, sec ->
                out.add(
                    TextTemplateBlock(
                        id = sec.id.ifBlank { "${id}_blk_sec_$sIdx" },
                        type = TextBlockType.ITEM.raw,
                        title = sec.title,
                        source = sec.source.ifBlank { "report33" },
                        sources = listOf(sec.source.ifBlank { "report33" }),
                        itemTemplate = sec.itemTemplate,
                        itemSeparator = sec.itemSeparator,
                        filterField = sec.filterField,
                        filterOp = sec.filterOp,
                        filterValue = sec.filterValue,
                        skipField = sec.skipField,
                        skipOp = sec.skipOp,
                        skipValue = sec.skipValue
                    )
                )
            }
        }
        if (footerTemplate.isNotBlank()) {
            out.add(
                TextTemplateBlock(
                    id = "${id}_blk_ftr",
                    type = TextBlockType.SIMPLE.raw,
                    text = footerTemplate
                )
            )
        }
        if (out.isEmpty()) {
            out.add(
                TextTemplateBlock(
                    id = "${id}_blk_0",
                    type = TextBlockType.SIMPLE.raw,
                    text = ""
                )
            )
        }
        return out
    }

    companion object {
        const val MODE_ITEM = "item"
        const val MODE_SIMPLE = "simple"
    }
}

data class Report33HeaderConfig(
    val id: String,
    val label: String,
    val visible: Boolean,
    val widthDp: Int = 0,
    val align: String = "start",
    val format: TokenFormat = TokenFormat.RAW,
    val deleted: Boolean = false,
    val defaultValue: String = "",
    val required: Boolean = false,
    val allowedMode: ColumnAllowedMode = ColumnAllowedMode.ANY,
    val minLength: Int = 0,
    val maxLength: Int = 0,
    val customRegex: String = "",
    val customErrorMsg: String = "",
    val overrideExpr: String = "",
    val inputType: ManualInputType = ManualInputType.ANY_TEXT,
    val minNumber: String = "",
    val maxNumber: String = "",
    val options: List<String> = emptyList(),
    val conditionalRules: List<ConditionalTokenBranch> = emptyList()
)

data class RegisterHeaderConfig(
    val id: String,
    val label: String,
    val visible: Boolean = true,
    val groupLabel: String = "",
    val subLabels: Map<String, String> = emptyMap(),
    val widthDp: Int = 0,
    val align: String = "center",
    val format: TokenFormat = TokenFormat.HHMM,
    val deleted: Boolean = false,
    val staticOverride: String = "",
    val required: Boolean = false,
    val customErrorMsg: String = "",
    val inputType: ManualInputType = ManualInputType.ANY_TEXT,
    val minNumber: String = "",
    val maxNumber: String = "",
    val minLength: Int = 0,
    val maxLength: Int = 0,
    val options: List<String> = emptyList(),
    val customRegex: String = "",
    val conditionalRules: List<ConditionalTokenBranch> = emptyList()
)

enum class CustomRegScope(val raw: String) {
    PER_ROW("per_row"),
    PER_FEEDER("per_feeder");

    companion object {
        fun fromRaw(raw: String?): CustomRegScope =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: PER_FEEDER
    }
}

enum class CustomRegOp(val raw: String, val label: String) {
    STATIC("static", "Static text / Token"),
    COUNT("count", "Count events"),
    FLAGS_REASONS("flags_reasons", "Show flags / reasons"),
    SUM_DURATION("sum_duration", "Add durations"),
    SUBTRACT_FROM_24H("subtract_from_24h", "Subtract from 24h"),
    SUBTRACT_TYPES("subtract_types", "Subtract types");

    companion object {
        fun fromRaw(raw: String?): CustomRegOp =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: STATIC
    }
}

data class CustomRegisterColumnConfig(
    val id: String,
    val header: String,
    val groupHeader: String = "",
    val scope: CustomRegScope = CustomRegScope.PER_FEEDER,
    val types: List<String> = listOf("ALL"),
    val subtractTypes: List<String> = emptyList(),
    val operation: CustomRegOp = CustomRegOp.SUM_DURATION,
    val format: TokenFormat = TokenFormat.HHMM,
    val staticText: String = "",
    val visible: Boolean = true
)

data class TableLayoutConfig(
    val columnWidths: Map<String, Int> = emptyMap(),
    val rowHeightDp: Int = 34,
    val fontSizeSp: Float = 9.5f,
    val wrapText: Boolean = false,
    val headerHeightDp: Int = 0,
    val showBlockHeading: Boolean = true,
    val showNotes: Boolean = true,
    val showTotalsRow: Boolean = false,
    val pdfOrientation: String = "landscape",
    val pdfMarginPt: Int = 24,
    val pdfFontSizeSp: Float = 0f,
    val columnOrder: List<String> = emptyList(),
    val pdfSummaryTitle: String = "",
    val pdfSummarySource: String = "",
    val pdfSummaryTemplate: String = "",
    val pdfSummaryFilterField: String = "",
    val pdfSummaryFilterOp: String = "",
    val pdfSummaryFilterValue: String = ""
)

enum class ExtraTarget(val raw: String, val label: String) {
    EVENTS("events", "Events"),
    FEEDERS("feeders", "Feeders"),
    REGISTER("register", "Register"),
    REPORT33("report33", "33 kV Report");

    companion object {
        fun fromRaw(raw: String?): ExtraTarget =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: EVENTS
    }
}

enum class ExtraColKind(val raw: String, val label: String) {
    TEXT("text", "Text"),
    NUMBER("number", "Number"),
    TIME("time", "Time (HHMM)"),
    DROPDOWN("dropdown", "Dropdown"),
    CHECKBOX("checkbox", "Checkbox (Y/N)"),
    CALCULATED("calculated", "Calculated");

    companion object {
        fun fromRaw(raw: String?): ExtraColKind =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: TEXT
    }
}

enum class CalcOp(val raw: String, val label: String) {
    ADD("+", "+ Add"),
    SUB("-", "− Subtract"),
    MUL("*", "× Multiply"),
    DIV("/", "÷ Divide"),
    TIME_DIFF("time_diff", "Time diff"),
    JOIN("join", "Join text");

    companion object {
        fun fromRaw(raw: String?): CalcOp = when (raw?.trim()?.lowercase()) {
            "+", "add" -> ADD
            "-", "sub", "subtract" -> SUB
            "*", "x", "mul", "multiply" -> MUL
            "/", "div", "divide" -> DIV
            "time_diff", "timediff", "time difference" -> TIME_DIFF
            "join", "join_text", "concat" -> JOIN
            else -> ADD
        }
    }
}

enum class CalcOperandMode(val raw: String, val label: String) {
    COLUMN("column", "Column B"),
    FIXED("fixed", "Fixed value"),
    TOKEN("token", "Token");

    companion object {
        fun fromRaw(raw: String?): CalcOperandMode =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: COLUMN
    }
}

data class ExtraColCalcSpec(
    val colA: String = "",
    val op: CalcOp = CalcOp.ADD,
    val operandBMode: CalcOperandMode = CalcOperandMode.COLUMN,
    val colB: String = "",
    val fixedB: String = "",
    val tokenKeyB: String = "",
    val separator: String = " "
)

data class ExtraColumnConfig(
    val id: String,
    val label: String,
    val kind: ExtraColKind = ExtraColKind.TEXT,
    val options: List<String> = emptyList(),
    val calc: ExtraColCalcSpec? = null,
    val visible: Boolean = true,
    val inputType: ManualInputType = ManualInputType.ANY_TEXT,
    val required: Boolean = false,
    val minLength: Int = 0,
    val maxLength: Int = 0,
    val minNumber: String = "",
    val maxNumber: String = "",
    val customRegex: String = "",
    val customErrorMsg: String = "",
    val defaultValue: String = "",
    val conditionalRules: List<ConditionalTokenBranch> = emptyList()
)

enum class HighlightColor(val raw: String, val label: String) {
    RED("red", "Red"),
    AMBER("amber", "Amber"),
    GREEN("green", "Green"),
    BLUE("blue", "Blue");

    companion object {
        fun fromRaw(raw: String?): HighlightColor =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: AMBER
    }
}

enum class HighlightJoin(val raw: String, val label: String) {
    AND("AND", "AND (sab match)"),
    OR("OR", "OR (koi bhi)");

    companion object {
        fun fromRaw(raw: String?): HighlightJoin =
            if (raw?.trim().equals("OR", ignoreCase = true)) OR else AND
    }
}

enum class HighlightOp(val raw: String, val label: String) {
    EQ("=", "="),
    NEQ("!=", "not ="),
    GT(">", ">"),
    GTE(">=", "≥"),
    LT("<", "<"),
    LTE("<=", "≤"),
    BETWEEN("between", "between (min,max)"),
    CONTAINS("contains", "contains"),
    NOT_CONTAINS("not_contains", "not contains"),
    STARTS_WITH("starts_with", "starts with"),
    ENDS_WITH("ends_with", "ends with"),
    REGEX_MATCH("regex_match", "regex"),
    IN_LIST("in_list", "in list (a,b,c)"),
    NOT_IN_LIST("not_in_list", "not in list"),
    EMPTY("empty", "empty"),
    NOT_EMPTY("not_empty", "not empty");

    companion object {
        fun fromRaw(raw: String?): HighlightOp = when (raw?.trim()?.lowercase()) {
            "=", "==", "eq" -> EQ
            "!=", "<>", "neq", "not =", "not=" -> NEQ
            ">", "gt" -> GT
            ">=", "gte", "≥" -> GTE
            "<", "lt" -> LT
            "<=", "lte", "≤" -> LTE
            "between", "range" -> BETWEEN
            "contains", "includes" -> CONTAINS
            "not_contains", "notcontains", "not contains" -> NOT_CONTAINS
            "starts_with", "startswith", "starts with" -> STARTS_WITH
            "ends_with", "endswith", "ends with" -> ENDS_WITH
            "regex_match", "regex", "matches" -> REGEX_MATCH
            "in_list", "inlist", "in list", "in" -> IN_LIST
            "not_in_list", "notinlist", "not in list", "not_in" -> NOT_IN_LIST
            "empty", "blank" -> EMPTY
            "not_empty", "notempty", "not empty" -> NOT_EMPTY
            else -> EQ
        }
    }
}

data class HighlightCondition(
    val field: String = "",
    val op: HighlightOp = HighlightOp.EQ,
    val value: String = ""
)

data class HighlightRuleConfig(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val join: HighlightJoin = HighlightJoin.AND,
    val conditions: List<HighlightCondition> = emptyList(),
    val message: String = "",
    val color: HighlightColor = HighlightColor.AMBER,
    val countAsError: Boolean = false
)

data class HighlightResult(
    val color: HighlightColor,
    val message: String,
    val countAsError: Boolean = false
)

enum class CustomTabIcon(val raw: String, val label: String) {
    TABLE("table", "Table"),
    LIST("list", "List"),
    BOLT("bolt", "Power"),
    NOTES("notes", "Notes"),
    CHECKLIST("checklist", "Checklist"),
    BUILD("build", "Tools"),
    CALENDAR("calendar", "Date"),
    STAR("star", "Star");

    companion object {
        fun fromRaw(raw: String?): CustomTabIcon =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: TABLE
    }
}

enum class CustomTabButtonColor(val raw: String, val label: String) {
    PRIMARY("primary", "Primary"),
    BLUE("blue", "Blue"),
    GREEN("green", "Green"),
    AMBER("amber", "Amber"),
    RED("red", "Red");

    companion object {
        fun fromRaw(raw: String?): CustomTabButtonColor =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: PRIMARY
    }
}

enum class CustomTabActionType(val raw: String, val label: String) {
    ADD_ROW("add_row", "Add row"),
    CLEAR_ROWS("clear_rows", "Clear rows"),
    FILL_COLUMN("fill_column", "Fill column"),
    OPEN_TEXT_REPORT("open_text_report", "Open text report"),
    OPEN_TAB("open_tab", "Open another tab");

    companion object {
        fun fromRaw(raw: String?): CustomTabActionType =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: ADD_ROW
    }
}

data class CustomTabButtonConfig(
    val id: String,
    val label: String,
    val color: CustomTabButtonColor = CustomTabButtonColor.PRIMARY,
    val action: CustomTabActionType = CustomTabActionType.ADD_ROW,
    val targetColumnId: String = "",
    val fillValue: String = "",
    val targetTabId: String = ""
)

data class CustomTabConfig(
    val id: String,
    val name: String,
    val icon: CustomTabIcon = CustomTabIcon.TABLE,
    val defaultRows: Int = 5,
    val maxRows: Int = 100,
    val allowAddDelete: Boolean = true,
    val columns: List<ExtraColumnConfig> = emptyList(),
    val highlightRules: List<HighlightRuleConfig> = emptyList(),
    val buttons: List<CustomTabButtonConfig> = emptyList(),
    val extraJson: Map<String, String> = emptyMap(),
    val exportHeader: String = "",
    val exportItemTemplate: String = "",
    val exportSeparator: String = "\n"
)

data class CustomTabRow(
    val id: String,
    val cells: Map<String, String> = emptyMap()
) {
    fun isBlank(): Boolean = cells.values.all { it.isBlank() }
}

enum class TokenScope(val raw: String) {
    SINGLE("single"),
    ROW("row"),
    ALL("all");

    companion object {
        fun fromRaw(raw: String?): TokenScope =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: SINGLE
    }
}

enum class TokenFallback(val raw: String) {
    DASH("dash"),
    BLANK("blank"),
    CUSTOM("custom"),
    REMOVE_LINE("remove_line");

    companion object {
        fun fromRaw(raw: String?): TokenFallback =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: DASH
    }
}

enum class TokenFormat(val raw: String) {
    HHMM("hhmm"),
    DOT("dot"),
    MINUTES("minutes"),
    RAW("raw");

    companion object {
        fun fromRaw(raw: String?): TokenFormat =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: RAW
    }
}

enum class TokenPick(val raw: String) {
    FIRST("first"),
    LAST("last"),
    ALL_COMMA("all_comma"),
    COUNT("count"),
    DURATION("duration"),
    TIMINGS("timings");

    companion object {
        fun fromRaw(raw: String?): TokenPick =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: FIRST
    }
}

enum class TokenCombine(val raw: String) {
    PER_LINE("per_line"),
    TOTAL("total"),
    COUNT("count");

    companion object {
        fun fromRaw(raw: String?): TokenCombine =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: PER_LINE
    }
}

enum class TokenStatus {
    OK,
    MODE_E,
    MISSING,
    BROKEN,
    CYCLE
}

data class TokenSourceRef(
    val source: String,
    val column: String,
    val rowIdentity: String = "",
    val fallbackCb: String = "",
    val scope: TokenScope = TokenScope.SINGLE,
    val types: List<String> = emptyList(),
    val pick: TokenPick = TokenPick.FIRST,
    val format: TokenFormat = TokenFormat.RAW
)

data class TokenSpec(
    val source: String,
    val column: String,
    val rowIdentity: String = "",
    val fallbackCb: String = "",
    val scope: TokenScope = TokenScope.SINGLE,
    val types: List<String> = emptyList(),
    val pick: TokenPick = TokenPick.FIRST,
    val format: TokenFormat = TokenFormat.RAW,
    val combine: TokenCombine = TokenCombine.PER_LINE,
    val fallback: TokenFallback = TokenFallback.DASH,
    val fallbackText: String = "",
    val extraJson: Map<String, String> = emptyMap(),
    val extraSources: List<TokenSourceRef> = emptyList(),
    val combineSources: String = "fallback",
    val sourcesSeparator: String = ", ",
    val lineTemplate: String = "",
    val selectedCbFilter: List<String> = emptyList()
)

enum class ManualInputType(val raw: String, val label: String, val hint: String) {
    ANY_TEXT("any_text", "Any Text", "Koi bhi text"),
    MULTILINE_TEXT("multiline", "Multi-line Text", "Lamba note / remarks"),
    INTEGER("integer", "Numbers Only (Integer)", "Sirf poornank e.g. 42"),
    DECIMAL("decimal", "Decimal Number", "Dashamlav sankhya e.g. 12.5"),
    LETTERS_ONLY("letters_only", "Letters Only", "Sirf akshar (A-Z)"),
    ALPHANUMERIC("alphanumeric", "Letters + Numbers", "A-Z aur 0-9"),
    TIME_HHMM("time_hhmm", "Time (HHMM)", "4 digit e.g. 1430"),
    TIME_COLON("time_colon", "Time (HH:MM)", "24h e.g. 14:30"),
    DATE_DDMMYYYY("date_ddmmyyyy", "Date (DD/MM/YYYY)", "e.g. 22/12/2026"),
    DATE_MMDDYYYY("date_mmddyyyy", "Date (MM/DD/YYYY)", "e.g. 12/22/2026"),
    DURATION_HHMM("duration_hhmm", "Duration (HHMM)", "e.g. 0230"),
    YES_NO("yes_no", "Yes / No", "Haan ya Nahi"),
    DROPDOWN("dropdown", "Dropdown List", "Options me se chuno"),
    PERCENTAGE("percentage", "Percentage (%)", "0 se 100"),
    PHONE("phone", "Phone / Mobile", "Digits / + code"),
    EMAIL("email", "Email", "name@example.com"),
    CUSTOM_REGEX("custom_regex", "Custom Regex", "Apna pattern");

    companion object {
        fun fromRaw(raw: String?): ManualInputType =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: ANY_TEXT
    }
}

data class ManualTokenSpec(
    val inputType: ManualInputType = ManualInputType.ANY_TEXT,
    val required: Boolean = false,
    val minLength: Int = 0,
    val maxLength: Int = 0,
    val minNumber: String = "",
    val maxNumber: String = "",
    val options: List<String> = emptyList(),
    val customRegex: String = "",
    val defaultValue: String = "",
    val helperHint: String = "",
    val customErrorMsg: String = "",
    val unit: String = ""
)

data class TokenConditionClause(
    val source: String = "REPORT33",
    val column: String = "",
    val rowIdentity: String = "",
    val fallbackCb: String = "",
    val customTabId: String = "",
    val types: List<String> = emptyList(),
    val op: String = "not_empty",
    val compareValue: String = "",
    val compareSource: String = "",
    val compareColumn: String = "",
    val compareRowIdentity: String = "",
    val compareFallbackCb: String = "",
    val compareCustomTabId: String = ""
)

data class ConditionalTokenBranch(
    val name: String = "",
    val join: HighlightJoin = HighlightJoin.AND,
    val clauses: List<TokenConditionClause> = emptyList(),
    val resultValue: String = "",
    val resultSource: String = "",
    val resultColumn: String = "",
    val resultRowIdentity: String = "",
    val resultFallbackCb: String = "",
    val resultCustomTabId: String = ""
)

data class ConditionalTokenSpec(
    val branches: List<ConditionalTokenBranch> = emptyList(),
    val elseValue: String = "",
    val elseSource: String = "",
    val elseColumn: String = "",
    val elseRowIdentity: String = "",
    val elseFallbackCb: String = "",
    val elseCustomTabId: String = ""
)

data class ScriptTokenSpec(
    val code: String = "",
    val params: List<String> = emptyList(),
    val selectedSources: List<String> = emptyList(),
    val maxSteps: Int = 50_000,
    val testArgs: List<String> = emptyList()
)

data class CustomTokenConfig(
    val id: String,
    val key: String,
    val value: String = "",
    val description: String = "",
    val spec: TokenSpec? = null,
    val extraJson: Map<String, String> = emptyMap(),
    val manualSpec: ManualTokenSpec? = null,
    val conditionalSpec: ConditionalTokenSpec? = null,
    val scriptSpec: ScriptTokenSpec? = null
)

data class TokenEvalResult(
    val token: CustomTokenConfig,
    val status: TokenStatus,
    val displayValue: String,
    val resolvedValue: String,
    val reason: String = "",
    val shouldRemoveLine: Boolean = false,
    val sourceLabel: String = ""
)

data class TokenIssue(
    val key: String,
    val message: String,
    val isBlocking: Boolean = false
)

data class ToolkitConfig(
    val feeders: List<FeederRow>,
    val dropdowns: DropdownConfig,
    val columnRules: ColumnRulesConfig,
    val remarksTemplates: RemarksTemplateConfig,
    val textTemplate: TextTemplateConfig,
    val report33Headers: List<Report33HeaderConfig>,
    val eventsDefaultRows: Int = 12,
    val eventsMaxRows: Int = 150,
    val feedersMaxRows: Int = 30,
    val customTokens: List<CustomTokenConfig> = emptyList(),
    val registerHeaders: List<RegisterHeaderConfig> = emptyList(),
    val customRegisterColumns: List<CustomRegisterColumnConfig> = emptyList(),
    val textTemplates: List<TextTemplateConfig> = emptyList(),
    val activeTextTemplateId: String = "",
    val eventsLayout: TableLayoutConfig = TableLayoutConfig(),
    val feedersLayout: TableLayoutConfig = TableLayoutConfig(),
    val eventsExtraColumns: List<ExtraColumnConfig> = emptyList(),
    val feedersExtraColumns: List<ExtraColumnConfig> = emptyList(),
    val report33ExtraColumns: List<ExtraColumnConfig> = emptyList(),
    val eventsHighlightRules: List<HighlightRuleConfig> = emptyList(),
    val feedersHighlightRules: List<HighlightRuleConfig> = emptyList(),
    val registerHighlightRules: List<HighlightRuleConfig> = emptyList(),
    val report33HighlightRules: List<HighlightRuleConfig> = emptyList(),
    val customTabs: List<CustomTabConfig> = emptyList(),
    val registerLayout: TableLayoutConfig = TableLayoutConfig(rowHeightDp = 0, fontSizeSp = 9.0f, wrapText = true),
    val report33Layout: TableLayoutConfig = TableLayoutConfig(rowHeightDp = 0, fontSizeSp = 9.5f, wrapText = true),
    val engineRules: EngineRulesConfig = EngineRulesConfig()
) {
    fun effectiveTextTemplates(): List<TextTemplateConfig> =
        if (textTemplates.isNotEmpty()) textTemplates else listOf(textTemplate)

    fun activeTextTemplate(): TextTemplateConfig {
        val list = effectiveTextTemplates()
        return if (activeTextTemplateId.isNotBlank()) {
            list.firstOrNull { it.id == activeTextTemplateId } ?: list.first()
        } else {
            list.first()
        }
    }
}

data class FeederRow(
    val id: String,
    val cbNo: String,
    val kv: String,
    val name: String,
    val hideIn33kV: String,
    val isJackBus: String,
    val customValues: Map<String, String> = emptyMap()
)

data class EventRow(
    val id: String,
    val cbNo: String = "",
    val se: String = "",
    val flag: String = "",
    val tak: String = "",
    val type: String = "",
    val side: String = "",
    val reason: String = "",
    val jackBusCb: String = "",
    val customValues: Map<String, String> = emptyMap()
) {
    fun isCompletelyBlank(): Boolean =
        cbNo.isBlank() &&
            se.isBlank() &&
            flag.isBlank() &&
            tak.isBlank() &&
            type.isBlank() &&
            side.isBlank() &&
            reason.isBlank() &&
            jackBusCb.isBlank()

    fun hasCustomValues(): Boolean = customValues.values.any { it.isNotBlank() }
}

data class Interval(
    val start: Int,
    val end: Int
)

data class ParsedTimeResult(
    val valid: Boolean,
    val is2400: Boolean,
    val minutes: Int,
    val hhmm: String
)

data class ValidatedEvent(
    val id: String,
    val entryIndex: Int,
    val isEmpty: Boolean,
    val checkMessage: String,
    val isValid: Boolean,
    val cbNo: String,
    val normalizedType: EventTypeCode? = null,
    val customTypeCode: String? = null,
    val seMin: Int? = null,
    val takMin: Int? = null,
    val seHHMM: String? = null,
    val takHHMM: String? = null,
    val flag: String = "",
    val side: SideCode = SideCode.NONE,
    val rawSide: String = "",
    val reason: String = "",
    val resolvedJbCb: String? = null
)

data class ValidationSummary(
    val results: List<ValidatedEvent>,
    val validCount: Int,
    val errorCount: Int
)

data class ParsedValidEvent(
    val id: String,
    val entryIndex: Int,
    val cbNo: String,
    val normalizedType: EventTypeCode,
    val customTypeCode: String? = null,
    val seMin: Int,
    val takMin: Int,
    val seHHMM: String,
    val takHHMM: String,
    val flag: String,
    val side: SideCode,
    val rawSide: String,
    val reason: String = "",
    val resolvedJbCb: String? = null
)

data class RegisterTripCell(
    val se: String,
    val tak: String,
    val dur: String,
    val flag: String = ""
)

data class RegisterBdCell(
    val se: String,
    val tak: String,
    val dur: String,
    val reason: String = ""
)

data class RegisterSdCell(
    val se: String,
    val tak: String,
    val dur: String,
    val reason: String
)

data class RegisterRoCell(
    val se: String,
    val tak: String,
    val dur: String,
    val type: String,
    val reason: String = ""
)

data class RegisterRow(
    val cbDisplay: String,
    val trip: RegisterTripCell? = null,
    val bd: RegisterBdCell? = null,
    val sd: RegisterSdCell? = null,
    val ro: RegisterRoCell? = null,
    val totalWithRo: String = "",
    val totalWithoutRo: String = "",
    val usefulSupply: String = "",
    val customValues: Map<String, String> = emptyMap()
)

data class RegisterBlock(
    val cbNo: String,
    val feederName: String,
    val heading: String,
    val note: String,
    val rows: List<RegisterRow>
)

data class Report33Row(
    val cbNo: String,
    val substation: String,
    val feederDisplay: String,
    val scheduledSupply: String,
    val actualSupply: String,
    val compensated: String,
    val reason: String,
    val remarks: String,
    val customValues: Map<String, String> = emptyMap()
)

data class WorkbookOutput(
    val isReportMode: Boolean,
    val validatedEvents: List<ValidatedEvent>,
    val registerBlocks: List<RegisterBlock>,
    val report33Rows: List<Report33Row>,
    val validCount: Int,
    val errorCount: Int,
    val eventHighlights: Map<String, HighlightResult> = emptyMap(),
    val feederHighlights: Map<String, HighlightResult> = emptyMap(),
    val registerHighlights: Map<String, HighlightResult> = emptyMap(),
    val report33Highlights: Map<String, HighlightResult> = emptyMap(),
    val eventExtraValues: Map<String, Map<String, String>> = emptyMap(),
    val feederExtraValues: Map<String, Map<String, String>> = emptyMap()
)

data class HistoryEntry(
    val id: String,
    val date: String,
    val savedAt: String,
    val mode: String,
    val eventCount: Int,
    val validEventCount: Int,
    val events: List<EventRow>,
    val feeders: List<FeederRow>,
    val extraJson: Map<String, String> = emptyMap(),
    val report33CustomCells: Map<String, Map<String, String>> = emptyMap(),
    val customTabData: Map<String, List<CustomTabRow>> = emptyMap()
)

data class BackupPayload(
    val exportedAt: String,
    val date: String,
    val mode: String,
    val isDarkTheme: Boolean,
    val events: List<EventRow>,
    val feeders: List<FeederRow>,
    val config: ToolkitConfig,
    val history: List<HistoryEntry>,
    val askSaveHistory: Boolean,
    val preservedRawJson: String = "{}",
    val report33CustomCells: Map<String, Map<String, String>> = emptyMap(),
    val customTabData: Map<String, List<CustomTabRow>> = emptyMap()
)

data class BackupPreview(
    val exportedAt: String,
    val date: String,
    val mode: String,
    val eventCount: Int,
    val feederCount: Int,
    val historyCount: Int,
    val payload: BackupPayload
)
