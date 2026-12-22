package com.example.core.config

import com.example.core.model.ColumnAllowedMode
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.DropdownOptionItem
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TextTemplateConfig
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
            DropdownOptionItem("oc", "Over Current"),
            DropdownOptionItem("ef", "Earth Fault"),
            DropdownOptionItem("86", "Master Trip / Lockout Relay"),
            DropdownOptionItem("oc,ef", "Over Current,Earth Fault"),
            DropdownOptionItem("oc,ef,86", "Over Current,Earth Fault,Master Trip / Lockout Relay"),
            DropdownOptionItem("oc,86", "Overcurrent,Master Trip / Lockout Relay"),
            DropdownOptionItem("ef,86", "Earth fault,Master Trip / Lockout Relay")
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
        headerTemplate = "*Good morning sir,*\n*Supply report of 132 Kv s/s Medical College Meerut*\n*Date: {date}*",
        itemTemplate = "{feederDisplay}: {actualSupply} hrs\n{=REPLACE(remarks, \", \", \"\\n\")}",
        skipCondition = "",
        itemSeparator = "\\n\\n",
        footerTemplate = ""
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

    fun create(): ToolkitConfig = ToolkitConfig(
        feeders = defaultFeeders(),
        dropdowns = defaultDropdowns(),
        columnRules = defaultColumnRules(),
        remarksTemplates = defaultRemarksTemplates(),
        textTemplate = defaultTextTemplate(),
        report33Headers = defaultReport33Headers(),
        eventsDefaultRows = 12,
        eventsMaxRows = 150,
        feedersMaxRows = 30
    )
}
