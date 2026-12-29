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
    val format: TokenFormat = TokenFormat.RAW,
    val attachRemark: Boolean = false,
    val remarkSeparator: String = " - "
) {
    /** True when the user modified either calculation mode or remark-attachment option. */
    val isCustomized: Boolean
        get() = mode != RegisterSubColMode.DEFAULT || attachRemark
}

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
        /** Register sub-columns that represent "कारण" and support attaching Events Remark (Col G). */
        val REASON_SUB_COLUMNS: Set<String> = setOf("bdReason", "sdReason", "roReason")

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
            "side" to "कारण (Reason / Col F)",
            "reason" to "Remark (Col G)",
            "side_and_reason" to "कारण + Remark (Col F + G)",
            "type" to "प्रकार (type)",
            "cbNo" to "CB No",
            "jackBusCb" to "Jack Bus CB"
        )

        /**
         * Returns a live, accurate description of the built-in DEFAULT calculation currently
         * applied for a Register sub-column, reflecting active [engineRules] settings.
         */
        fun defaultRegisterSubColDescription(
            colKey: String,
            engineRules: EngineRulesConfig,
            rule: RegisterSubColRule? = null
        ): String {
            val dayMins = engineRules.dayMinutes.coerceAtLeast(60)
            val nilText = engineRules.nilLabel.ifBlank { "NIL" }
            val remarkSuffix = if (rule?.attachRemark == true) {
                val sep = rule.remarkSeparator
                " + '$sep' + Events Col G 'Remark'"
            } else {
                ""
            }
            return when (colKey) {
                "tripSe" -> "TRBD event ka 'se', warna TR event ka 'se' (HHMM)"
                "tripTak" -> "TRBD event par '-', warna TR event ka 'tak' (HHMM)"
                "tripDur" -> "TRBD event par '-', warna TR ki avadhi: HHMM(tak - se)"
                "tripFlag" -> "Events Col C 'Flag' (TRBD ya TR row se)"
                "bdSe" -> "BD ya TRBD event ka 'se' (HHMM)"
                "bdTak" -> "BD ya TRBD event ka 'tak' (HHMM)"
                "bdDur" -> "BD ya TRBD ki avadhi: HHMM(tak - se)"
                "bdReason" -> "Events Col F 'कारण (Reason)' (BD/TRBD row se)$remarkSuffix"
                "sdSe" -> "SD event ka 'se' (HHMM)"
                "sdTak" -> "SD event ka 'tak' (HHMM)"
                "sdDur" -> "SD ki avadhi: HHMM(tak - se)"
                "sdReason" -> "Events Col F 'कारण (Reason)' (SD row se)$remarkSuffix"
                "roSe" -> "RO / OP / FR event ka 'se' (HHMM)"
                "roTak" -> "RO / OP / FR event ka 'tak' (HHMM)"
                "roDur" -> "RO / OP / FR ki avadhi: HHMM(tak - se)"
                "roType" -> "RO / OP / FR event ka Type code (RO / OP / FR)"
                "roReason" -> "Events Col F 'कारण (Reason)' (RO/OP/FR row se)$remarkSuffix"
                "totalWithRo" -> "Sabhi own events ke merged intervals ka total samay (HHMM)"
                "totalWithoutRo" -> "RO/OP/FR chhodkar own events ke merged intervals ka total (HHMM)"
                "usefulSupply" -> {
                    val deductSrc = if (engineRules.includeRosterInUsefulSupply) "RO sahit outage" else "RO chhodkar outage"
                    val jbMode = if (engineRules.jackBusUsesFeedEvents) "ON (feed - own)" else "OFF"
                    "Normal: ${dayMins}m - $deductSrc · Jack Bus: $jbMode · <=0 par '$nilText' (HHMM)"
                }
                else -> "Built-in default substation logic"
            }
        }

        /**
         * Returns a live, accurate description of the built-in DEFAULT calculation currently
         * applied for a 33 kV Report field, reflecting active [engineRules] settings.
         */
        fun defaultReport33FieldDescription(
            fieldKey: String,
            engineRules: EngineRulesConfig
        ): String {
            val dayMins = engineRules.dayMinutes.coerceAtLeast(60)
            val sched = engineRules.defaultScheduledSupply.ifBlank { "24" }
            val minClamp = engineRules.supplyMinClamp.coerceAtLeast(0)
            val maxClamp = engineRules.supplyMaxClamp.coerceAtLeast(minClamp)
            val distLbl = engineRules.distReasonLabel.ifBlank { "distribution" }
            val transLbl = engineRules.transReasonLabel.ifBlank { "transmission" }
            val bothLbl = engineRules.bothReasonLabel.ifBlank { "distribution/transmission" }
            return when (fieldKey) {
                "scheduledSupply" -> "Core Engine setting 'Default Sched (hr)' = \"$sched\""
                "actualSupply" -> {
                    val jbLogic = if (engineRules.includeJbEventsIn33Kv) "JB formula: ${dayMins}m - (u1 - u2 + u3)" else "sirf own events: ${dayMins}m - outage"
                    "$jbLogic · clamp [${minClamp}..${maxClamp}]m · dot format (H.MM)"
                }
                "compensated" -> "Khali (\"\") — manual entry ya custom formula/static se set karein"
                "reason" -> "Non-RO events ke 'कारण (Reason)' se: sirf D → '$distLbl', sirf T → '$transLbl', dono → '$bothLbl', warna khali"
                "remarks" -> "Remarks tab ke templates/rules se bana text (TR+BD merge: ${if (engineRules.mergeTrBdIn33Kv) "ON" else "OFF"}, JB events: ${if (engineRules.includeJbEventsIn33Kv) "ON" else "OFF"}) + JB feed note"
                else -> "Built-in 33 kV report logic"
            }
        }
    }
}
