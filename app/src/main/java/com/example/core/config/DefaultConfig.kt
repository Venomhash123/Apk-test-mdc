package com.example.core.config

import com.example.core.model.ColumnAllowedMode
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.DropdownOptionItem
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TableLayoutConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenCombine
import com.example.core.model.TokenFallback
import com.example.core.model.TokenFormat
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.core.model.TokenSpec
import com.example.core.model.ToolkitConfig
import java.util.concurrent.atomic.AtomicLong

object DefaultConfig {
    private val idCounter = AtomicLong(1L)

    fun nextEventId(index: Int = 0): String =
        "ev-${System.nanoTime()}-$index-${idCounter.getAndIncrement()}"

    fun nextFeederId(index: Int = 0): String =
        "fd-${System.nanoTime()}-$index-${idCounter.getAndIncrement()}"

    fun createEmptyEventRow(index: Int = 0): EventRow = EventRow(id = nextEventId(index))

    fun createEmptyEvents(count: Int = 12): List<EventRow> =
        List(count) { i -> createEmptyEventRow(i) }

    fun createEmptyFeederRow(index: Int = 0): FeederRow = FeederRow(
        id = nextFeederId(index),
        cbNo = "",
        kv = "",
        name = "",
        hideIn33kV = "",
        isJackBus = ""
    )

    fun defaultFeeders(): List<FeederRow> = listOf(
        FeederRow("f-1", "72", "132", "Jagritivihar", "N", ""),
        FeederRow("f-2", "74", "132", "Shatabdinagar", "N", ""),
        FeederRow("f-3", "781", "132", "40 mva t/f 1", "N", ""),
        FeederRow("f-4", "782", "132", "40 mva t/f 2", "N", ""),
        FeederRow("f-5", "783", "132", "63 mva t/f 3", "N", ""),
        FeederRow("f-6", "1", "33", "Civil Line", "Y", ""),
        FeederRow("f-7", "2", "33", "Ladies Park", "Y", ""),
        FeederRow("f-8", "3", "33", "Shastrinagar", "Y", ""),
        FeederRow("f-9", "4", "33", "Jagritivihar", "Y", ""),
        FeederRow("f-10", "5", "33", "University", "Y", ""),
        FeederRow("f-11", "6", "33", "Rangoli", "Y", ""),
        FeederRow("f-12", "7", "33", "Nauchandi", "Y", ""),
        FeederRow("f-13", "8", "33", "Jack Bus", "N", "Y"),
        FeederRow("f-14", "9", "33", "Distric Hospital", "Y", ""),
        FeederRow("f-15", "10", "33", "Medical College", "Y", "")
    )

    fun defaultDropdowns(): DropdownConfig = DropdownConfig(
        flag = listOf(
            DropdownOptionItem("oc,86", "Over Current,Master Trip / Lockout Relay"),
            DropdownOptionItem("ef,86", "Earth Fault,Master Trip / Lockout Relay"),
            DropdownOptionItem("oc,ef,86", "Over Current,Earth Fault,Master Trip / Lockout Relay"),
            DropdownOptionItem("oc", "Overcurrent"),
            DropdownOptionItem("ef", "Earth fault"),
            DropdownOptionItem("86", "Master Trip / Lockout Relay")
        ),
        type = listOf(
            DropdownOptionItem("TR", "Tripping"),
            DropdownOptionItem("BD", "Break Down"),
            DropdownOptionItem("TRBD", "Tripping & Break Down"),
            DropdownOptionItem("SD", "Shut Down"),
            DropdownOptionItem("RO", "Rostering"),
            DropdownOptionItem("OP", "CB Open"),
            DropdownOptionItem("FR", "Free"),
            DropdownOptionItem("JB", "Jack Bus Feeding")
        ),
        side = listOf(
            DropdownOptionItem("D", "Distribution End"),
            DropdownOptionItem("T", "Transmission End")
        )
    )

    fun defaultColumnRules(): ColumnRulesConfig = ColumnRulesConfig(
        cbNo = ColumnRuleConfig(
            key = EventColumnKey.CB_NO,
            label = "A · CB no.",
            required = true,
            allowedMode = ColumnAllowedMode.DROPDOWN_ONLY,
            minLength = 0,
            maxLength = 0,
            customRegex = "",
            checkOutsideDropdown = true,
            customErrorMsg = "ऐसा कोई cb no नही है।",
            disableManualEntry = true
        ),
        se = ColumnRuleConfig(
            key = EventColumnKey.SE,
            label = "B · Se (hhmm)",
            required = true,
            allowedMode = ColumnAllowedMode.HHMM,
            minLength = 4,
            maxLength = 4,
            customRegex = "",
            checkOutsideDropdown = false,
            customErrorMsg = "केवल टाइम 4 digit में fill करे।",
            disableManualEntry = false
        ),
        flag = ColumnRuleConfig(
            key = EventColumnKey.FLAG,
            label = "C · Flag",
            required = false,
            allowedMode = ColumnAllowedMode.DROPDOWN_ONLY,
            minLength = 0,
            maxLength = 0,
            customRegex = "",
            checkOutsideDropdown = true,
            customErrorMsg = "ऐसा कोई flag liist में नही है।",
            disableManualEntry = true
        ),
        tak = ColumnRuleConfig(
            key = EventColumnKey.TAK,
            label = "D · Tak (hhmm)",
            required = true,
            allowedMode = ColumnAllowedMode.HHMM,
            minLength = 4,
            maxLength = 4,
            customRegex = "",
            checkOutsideDropdown = false,
            customErrorMsg = "केवल टाइम 4 digit में fill करे।",
            disableManualEntry = false
        ),
        type = ColumnRuleConfig(
            key = EventColumnKey.TYPE,
            label = "E · Type",
            required = true,
            allowedMode = ColumnAllowedMode.DROPDOWN_ONLY,
            minLength = 0,
            maxLength = 0,
            customRegex = "",
            checkOutsideDropdown = true,
            customErrorMsg = "ऐसा कोई events नही होता है।",
            disableManualEntry = true
        ),
        side = ColumnRuleConfig(
            key = EventColumnKey.SIDE,
            label = "F · Side (D/T)",
            required = false,
            allowedMode = ColumnAllowedMode.DROPDOWN_ONLY,
            minLength = 0,
            maxLength = 1,
            customRegex = "",
            checkOutsideDropdown = true,
            customErrorMsg = "",
            disableManualEntry = true
        ),
        jackBusCb = ColumnRuleConfig(
            key = EventColumnKey.JACK_BUS_CB,
            label = "G · Jack Bus CB",
            required = false,
            allowedMode = ColumnAllowedMode.DIGITS_ONLY,
            minLength = 0,
            maxLength = 0,
            customRegex = "",
            checkOutsideDropdown = false,
            customErrorMsg = "यहां पर केवल जैक बस का cb no तब लिखना होता है जब एक से ज्यादा जैक बस हो और एक जैक बस किसी feeder को feed कर रहा हो।",
            disableManualEntry = false
        )
    )

    fun defaultRemarksTemplates(): RemarksTemplateConfig = RemarksTemplateConfig(
        tr = "{range} trip",
        bd = "{range} b/d {sideEnd}",
        trbd = "{range} trip and b/d {sideEnd}",
        sd = "{range} s/d {sideEnd}",
        ro = "{range} roster",
        op = "{range} cb open",
        fr = "{range} free",
        trAndBdMerged = "{range} trip and b/d {sideEnd}",
        separator = ", "
    )

    fun defaultTextTemplate(): TextTemplateConfig = TextTemplateConfig(
        id = "tpl-1797787087239-rd41",
        name = "Report",
        source = "report33",
        sources = listOf("report33"),
        headerTemplate = "*Good morning sir,*\n*Supply report of 132 Kv s/s Medical College Meerut*\n*Date: {date}*",
        itemTemplate = "\n{feederDisplay}: {actualSupply} hrs\n{=REPLACE(remarks, \", \", \"\\n\")}",
        skipCondition = "",
        itemSeparator = "\\n\\n",
        footerTemplate = "40-MVA T/F I- \nMAX LOAD-  0A\n\n40-MVA T/F II- 2400\nMAX. Load -  0A\n\n63-MVA T/F III- 2400\nMAX Load - 0 A\n\nTOWN ROASTING -NIL \nINDUSTRY ROASTING- NIL\n\n132KV BUS losses +0.00%\n33KV BUS losses +0.00%\n\nCBNO 72 PTPJV- 2400\nMax Load -  0A\n\nCB NO 74 STB NAGAR - 2400\nMax Load -  Only line charge from other end"
    )

    fun defaultCustomTokens(): List<CustomTokenConfig> = listOf(
        CustomTokenConfig(
            id = "tok-1798032623819--1863108988",
            key = "usefulsupply_jagritivihar",
            value = "",
            description = "Register > Jagritivihar > Upyogi supply",
            spec = TokenSpec(
                source = "REGISTER",
                column = "usefulSupply",
                rowIdentity = "f-1",
                fallbackCb = "72",
                scope = TokenScope.SINGLE,
                types = emptyList(),
                pick = TokenPick.FIRST,
                format = TokenFormat.HHMM,
                combine = TokenCombine.PER_LINE,
                fallback = TokenFallback.CUSTOM,
                fallbackText = "2400"
            )
        ),
        CustomTokenConfig(
            id = "tok-1798032696303-1456230278",
            key = "usefulsupply_shatabdinagr",
            value = "",
            description = "Register > Shatabdinagar > Upyogi supply",
            spec = TokenSpec(
                source = "REGISTER",
                column = "usefulSupply",
                rowIdentity = "f-2",
                fallbackCb = "74",
                scope = TokenScope.SINGLE,
                types = emptyList(),
                pick = TokenPick.FIRST,
                format = TokenFormat.HHMM,
                combine = TokenCombine.PER_LINE,
                fallback = TokenFallback.CUSTOM,
                fallbackText = "2400"
            )
        ),
        CustomTokenConfig(
            id = "tok-1798032763547--1427123633",
            key = "usefulsupply_40mva1",
            value = "",
            description = "Register > 40 mva t/f 1 > Upyogi supply",
            spec = TokenSpec(
                source = "REGISTER",
                column = "usefulSupply",
                rowIdentity = "f-3",
                fallbackCb = "781",
                scope = TokenScope.SINGLE,
                types = emptyList(),
                pick = TokenPick.FIRST,
                format = TokenFormat.HHMM,
                combine = TokenCombine.PER_LINE,
                fallback = TokenFallback.CUSTOM,
                fallbackText = "2400"
            )
        ),
        CustomTokenConfig(
            id = "tok-1798032808928--1427123632",
            key = "usefulsupply_40mva2",
            value = "",
            description = "Register > 40 mva t/f 2 > Upyogi supply",
            spec = TokenSpec(
                source = "REGISTER",
                column = "usefulSupply",
                rowIdentity = "f-4",
                fallbackCb = "782",
                scope = TokenScope.SINGLE,
                types = emptyList(),
                pick = TokenPick.FIRST,
                format = TokenFormat.HHMM,
                combine = TokenCombine.PER_LINE,
                fallback = TokenFallback.CUSTOM,
                fallbackText = "2400"
            )
        ),
        CustomTokenConfig(
            id = "tok-1798032838428--1367094766",
            key = "usefulsupply_63mva3",
            value = "",
            description = "Register > 63 mva t/f 3 > Upyogi supply",
            spec = TokenSpec(
                source = "REGISTER",
                column = "usefulSupply",
                rowIdentity = "f-5",
                fallbackCb = "783",
                scope = TokenScope.SINGLE,
                types = emptyList(),
                pick = TokenPick.FIRST,
                format = TokenFormat.HHMM,
                combine = TokenCombine.PER_LINE,
                fallback = TokenFallback.CUSTOM,
                fallbackText = "2400"
            )
        )
    )

    fun defaultReport33Headers(): List<Report33HeaderConfig> = listOf(
        Report33HeaderConfig("substation", "Substation Name", true),
        Report33HeaderConfig("feederDisplay", "Feeder Name", true),
        Report33HeaderConfig("scheduledSupply", "Scheduled Supply", true),
        Report33HeaderConfig("actualSupply", "Actual Supply", true),
        Report33HeaderConfig("compensated", "Compensated", true),
        Report33HeaderConfig("reason", "Reason", true),
        Report33HeaderConfig("remarks", "Remarks", true)
    )

    fun defaultRegisterHeaders(): List<RegisterHeaderConfig> = listOf(
        RegisterHeaderConfig("cb", "CB", true, format = TokenFormat.RAW),
        RegisterHeaderConfig("trip", "ट्रिपिंग", true),
        RegisterHeaderConfig("bd", "ब्रेक डाउन", true),
        RegisterHeaderConfig("sd", "शट डाउन", true),
        RegisterHeaderConfig("ro", "रोस्टिंग / CB open / Free", true),
        RegisterHeaderConfig("totalWithRo", "कुल व्यवधान\nRO सहित", true),
        RegisterHeaderConfig("totalWithoutRo", "कुल व्यवधान\nRO छोड़कर", true),
        RegisterHeaderConfig("usefulSupply", "उपयोगी\nआपूर्ति", true)
    )

    fun defaultEventsLayout(): TableLayoutConfig = TableLayoutConfig(
        columnWidths = emptyMap(),
        rowHeightDp = 34,
        fontSizeSp = 9.5f,
        wrapText = false
    )

    fun defaultFeedersLayout(): TableLayoutConfig = TableLayoutConfig(
        columnWidths = emptyMap(),
        rowHeightDp = 34,
        fontSizeSp = 9.5f,
        wrapText = false
    )

    fun defaultRegisterLayout(): TableLayoutConfig = TableLayoutConfig(
        columnWidths = emptyMap(),
        rowHeightDp = 0,
        fontSizeSp = 9.0f,
        wrapText = true,
        headerHeightDp = 0,
        showBlockHeading = true,
        showNotes = true,
        showTotalsRow = false,
        pdfOrientation = "landscape",
        pdfMarginPt = 20,
        pdfFontSizeSp = 0f
    )

    fun defaultReport33Layout(): TableLayoutConfig = TableLayoutConfig(
        columnWidths = emptyMap(),
        rowHeightDp = 0,
        fontSizeSp = 9.5f,
        wrapText = true,
        headerHeightDp = 0,
        showBlockHeading = true,
        showNotes = true,
        showTotalsRow = false,
        pdfOrientation = "landscape",
        pdfMarginPt = 24,
        pdfFontSizeSp = 0f
    )

    fun sampleDayEvents(defaultRows: Int = 12): List<EventRow> {
        val sample = listOf(
            EventRow(nextEventId(0), cbNo = "1", se = "0500", flag = "oc", tak = "0630", type = "TR", side = "D"),
            EventRow(nextEventId(1), cbNo = "1", se = "0500", flag = "ef", tak = "0630", type = "BD", side = "D"),
            EventRow(nextEventId(2), cbNo = "1", se = "0600", flag = "", tak = "0800", type = "RO", side = ""),
            EventRow(nextEventId(3), cbNo = "2", se = "1000", flag = "ef", tak = "1130", type = "BD", side = "T"),
            EventRow(nextEventId(4), cbNo = "3", se = "2300", flag = "86", tak = "2400", type = "TRBD", side = "D"),
            EventRow(nextEventId(5), cbNo = "4", se = "0800", flag = "", tak = "1200", type = "SD", side = "D"),
            EventRow(nextEventId(6), cbNo = "6", se = "1400", flag = "oc", tak = "1445", type = "TR", side = "D")
        )
        val total = maxOf(defaultRows, sample.size)
        return sample + List(total - sample.size) { idx -> createEmptyEventRow(sample.size + idx) }
    }

    fun create(): ToolkitConfig {
        val tpl = defaultTextTemplate()
        return ToolkitConfig(
            feeders = defaultFeeders(),
            dropdowns = defaultDropdowns(),
            columnRules = defaultColumnRules(),
            remarksTemplates = defaultRemarksTemplates(),
            textTemplate = tpl,
            report33Headers = defaultReport33Headers(),
            eventsDefaultRows = 12,
            eventsMaxRows = 150,
            feedersMaxRows = 30,
            registerHeaders = defaultRegisterHeaders(),
            textTemplates = listOf(tpl),
            activeTextTemplateId = tpl.id,
            eventsLayout = defaultEventsLayout(),
            feedersLayout = defaultFeedersLayout(),
            registerLayout = defaultRegisterLayout(),
            report33Layout = defaultReport33Layout(),
            customTokens = defaultCustomTokens()
        )
    }
}
