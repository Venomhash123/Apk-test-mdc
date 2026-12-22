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
    val disableManualEntry: Boolean = false
)

data class ColumnRulesConfig(
    val cbNo: ColumnRuleConfig,
    val se: ColumnRuleConfig,
    val flag: ColumnRuleConfig,
    val tak: ColumnRuleConfig,
    val type: ColumnRuleConfig,
    val side: ColumnRuleConfig,
    val jackBusCb: ColumnRuleConfig
) {
    fun get(key: EventColumnKey): ColumnRuleConfig = when (key) {
        EventColumnKey.CB_NO -> cbNo
        EventColumnKey.SE -> se
        EventColumnKey.FLAG -> flag
        EventColumnKey.TAK -> tak
        EventColumnKey.TYPE -> type
        EventColumnKey.SIDE -> side
        EventColumnKey.JACK_BUS_CB -> jackBusCb
    }

    fun orderedList(): List<ColumnRuleConfig> = listOf(cbNo, se, flag, tak, type, side, jackBusCb)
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
    val template: String = "{range} {type}"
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
    val customPlaceholders: List<RemarkCustomPlaceholder> = emptyList()
)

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
    val skipValue: String = ""
)

data class Report33HeaderConfig(
    val id: String,
    val label: String,
    val visible: Boolean
)

data class RegisterHeaderConfig(
    val id: String,
    val label: String,
    val visible: Boolean = true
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
    val wrapText: Boolean = false
)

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
    val extraJson: Map<String, String> = emptyMap()
)

data class CustomTokenConfig(
    val id: String,
    val key: String,
    val value: String = "",
    val description: String = "",
    val spec: TokenSpec? = null,
    val extraJson: Map<String, String> = emptyMap()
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
    val feedersLayout: TableLayoutConfig = TableLayoutConfig()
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
    val isJackBus: String
)

data class EventRow(
    val id: String,
    val cbNo: String = "",
    val se: String = "",
    val flag: String = "",
    val tak: String = "",
    val type: String = "",
    val side: String = "",
    val jackBusCb: String = ""
) {
    fun isCompletelyBlank(): Boolean =
        cbNo.isBlank() &&
            se.isBlank() &&
            flag.isBlank() &&
            tak.isBlank() &&
            type.isBlank() &&
            side.isBlank() &&
            jackBusCb.isBlank()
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
    val resolvedJbCb: String? = null
)

data class RegisterTripCell(
    val se: String,
    val tak: String,
    val dur: String
)

data class RegisterBdCell(
    val se: String,
    val tak: String,
    val dur: String,
    val flag: String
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
    val type: String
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
    val remarks: String
)

data class WorkbookOutput(
    val isReportMode: Boolean,
    val validatedEvents: List<ValidatedEvent>,
    val registerBlocks: List<RegisterBlock>,
    val report33Rows: List<Report33Row>,
    val validCount: Int,
    val errorCount: Int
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
    val extraJson: Map<String, String> = emptyMap()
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
    val preservedRawJson: String = "{}"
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
