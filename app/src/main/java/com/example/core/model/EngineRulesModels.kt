package com.example.core.model

/**
 * Controls how the `{range}` token (e.g. "05:00 to 06:30") is built inside Remarks and tokens.
 * Default matches legacy behavior: `"{se} to {tak}"`.
 */
data class RangeFormatRule(
    val template: String = "{se} to {tak}",
    val onlySeTemplate: String = "{se}",
    val onlyTakTemplate: String = "{tak}",
    val emptyText: String = "",
    val showDuration: Boolean = false,
    val durationTemplate: String = " ({dur})"
)

/**
 * Calculation mode for each Register sub-column.
 * DEFAULT preserves the built-in substation calculation logic exactly.
 */
enum class RegisterSubColMode(val raw: String, val label: String) {
    DEFAULT("default", "Default (Built-in)"),
    FORMULA("formula", "Formula Expression"),
    EVENT_FIELD("event_field", "Pick Event Field"),
    STATIC("static", "Static Text / Token"),
    SUM_TYPES("sum_types", "Sum Event Types"),
    SUBTRACT_TYPES("subtract_types", "Subtract Types (A - B)"),
    SUBTRACT_FROM_DAY("subtract_from_day", "Day Minutes - Types");

    companion object {
        fun fromRaw(raw: String): RegisterSubColMode =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * Custom calculation rule for a single Register sub-column (e.g. `tripFlag`, `bdReason`,
 * `totalWithRo`, `totalWithoutRo`, `usefulSupply`, etc.).
 */
data class RegisterSubColRule(
    val key: String,
    val mode: RegisterSubColMode = RegisterSubColMode.DEFAULT,
    val formula: String = "",
    val types: List<String> = emptyList(),
    val subtractTypes: List<String> = emptyList(),
    val field: String = "",
    val staticValue: String = "",
    val format: TokenFormat = TokenFormat.RAW
)

/**
 * Calculation mode for a 33 kV Report calculated column.
 * DEFAULT preserves the built-in 33 kV report logic exactly.
 */
enum class Report33FieldMode(val raw: String, val label: String) {
    DEFAULT("default", "Default (Built-in)"),
    FORMULA("formula", "Formula Expression"),
    STATIC("static", "Static Text / Token");

    companion object {
        fun fromRaw(raw: String): Report33FieldMode =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * Custom calculation rule for a single 33 kV Report field (`scheduledSupply`, `actualSupply`,
 * `compensated`, `reason`, `remarks`).
 */
data class Report33FieldRule(
    val key: String,
    val mode: Report33FieldMode = Report33FieldMode.DEFAULT,
    val formula: String = "",
    val staticValue: String = "",
    val format: TokenFormat = TokenFormat.RAW
)

/**
 * Central engine working rules editable from the Rules tab.
 * Every default value reproduces the exact existing app behavior.
 */
data class EngineRulesConfig(
    val dayMinutes: Int = 1440,
    val midnightRollover: Boolean = false,
    val allowSe2400: Boolean = false,
    val treatTak0000As2400: Boolean = true,
    val defaultScheduledSupply: String = "24",
    val nilLabel: String = "NIL",
    val distReasonLabel: String = "distribution",
    val transReasonLabel: String = "transmission",
    val bothReasonLabel: String = "distribution/transmission",
    val includeRosterInUsefulSupply: Boolean = true,
    val jackBusUsesFeedEvents: Boolean = true,
    val includeJbEventsIn33Kv: Boolean = true,
    val mergeTrBdIn33Kv: Boolean = true,
    val supplyMinClamp: Int = 0,
    val supplyMaxClamp: Int = 1440,
    val rangeFormat: RangeFormatRule = RangeFormatRule(),
    val registerSubColumnRules: Map<String, RegisterSubColRule> = emptyMap(),
    val report33FieldRules: Map<String, Report33FieldRule> = emptyMap()
) {
    companion object {
        /** Ordered list of all Register sub-columns exposed in Rules customization. */
        val REGISTER_SUB_COLUMNS: List<Pair<String, String>> = listOf(
            "tripSe" to "ट्रिपिंग · से",
            "tripTak" to "ट्रिपिंग · तक",
            "tripDur" to "ट्रिपिंग · अवधि",
            "tripFlag" to "ट्रिपिंग · फ्लैग",
            "bdSe" to "ब्रेक डाउन · से",
            "bdTak" to "ब्रेक डाउन · तक",
            "bdDur" to "ब्रेक डाउन · अवधि",
            "bdReason" to "ब्रेक डाउन · कारण",
            "sdSe" to "शट डाउन · से",
            "sdTak" to "शट डाउन · तक",
            "sdDur" to "शट डाउन · अवधि",
            "sdReason" to "शट डाउन · कारण",
            "roSe" to "रोस्टिंग · से",
            "roTak" to "रोस्टिंग · तक",
            "roDur" to "रोस्टिंग · अवधि",
            "roType" to "रोस्टिंग · प्रकार",
            "roReason" to "रोस्टिंग · कारण",
            "totalWithRo" to "कुल व्यवधान (RO सहित)",
            "totalWithoutRo" to "कुल व्यवधान (RO छोड़कर)",
            "usefulSupply" to "उपयोगी आपूर्ति"
        )

        /** Ordered list of all 33 kV Report calculated fields exposed in Rules customization. */
        val REPORT33_CALC_FIELDS: List<Pair<String, String>> = listOf(
            "scheduledSupply" to "Scheduled Supply",
            "actualSupply" to "Actual Supply",
            "compensated" to "Compensated",
            "reason" to "Reason",
            "remarks" to "Remarks"
        )

        /** Valid event field names available for EVENT_FIELD mode in Register sub-column rules. */
        val EVENT_FIELD_OPTIONS: List<Pair<String, String>> = listOf(
            "" to "None (Default)",
            "se" to "से (se)",
            "tak" to "तक (tak)",
            "dur" to "अवधि (dur)",
            "flag" to "फ्लैग (flag)",
            "reason" to "Remark (reason)",
            "side" to "Side (D/T)",
            "type" to "प्रकार (type)",
            "cbNo" to "CB No",
            "jackBusCb" to "Jack Bus CB"
        )
    }
}
