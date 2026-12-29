package com.example.core.engine

import com.example.core.config.DefaultConfig
import com.example.core.model.BackupPayload
import com.example.core.model.BackupPreview
import com.example.core.model.CalcOp
import com.example.core.model.CalcOperandMode
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.CustomRegOp
import com.example.core.model.CustomRegScope
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTabActionType
import com.example.core.model.CustomTabButtonColor
import com.example.core.model.CustomTabButtonConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabIcon
import com.example.core.model.CustomTabRow
import com.example.core.model.ConditionalTokenBranch
import com.example.core.model.ConditionalTokenSpec
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.DropdownOptionItem
import com.example.core.model.EngineRulesConfig
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.ExtraColCalcSpec
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.FeederRow
import com.example.core.model.HighlightColor
import com.example.core.model.HighlightCondition
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.HistoryEntry
import com.example.core.model.ManualInputType
import com.example.core.model.ManualTokenSpec
import com.example.core.model.RangeFormatRule
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RegisterSubColMode
import com.example.core.model.RegisterSubColRule
import com.example.core.model.RemarkCustomPlaceholder
import com.example.core.model.RemarkCustomRule
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33FieldMode
import com.example.core.model.Report33FieldRule
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.ScriptTokenSpec
import com.example.core.model.TableLayoutConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenCombine
import com.example.core.model.TokenConditionClause
import com.example.core.model.TokenFallback
import com.example.core.model.TokenFormat
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.core.model.TokenSourceRef
import com.example.core.model.TokenSpec
import com.example.core.model.ToolkitConfig

object BackupCodec {
    private const val APP_ID = "substation-toolkit"
    private const val VERSION = 1

    fun sanitizeFilePart(raw: String): String =
        raw.trim().replace(Regex("[\\\\/:*?\"<>|]"), "-").ifEmpty { "backup" }

    fun exportFileName(date: String): String =
        "Toolkit_FullBackup_${sanitizeFilePart(date)}.json"

    fun importBackup(rawJson: String): Result<BackupPreview> = runCatching {
        val rootVal = PureJson.parse(rawJson.removePrefix("\uFEFF"))
        val root = rootVal.asObj() ?: throw IllegalArgumentException("Backup JSON object nahi hai.")

        val defaults = DefaultConfig.create()
        val appTag = root.entries["app"]?.asStr()
        if (appTag != null && appTag != APP_ID) {
            throw IllegalArgumentException("Ye Substation Toolkit ka backup nahi lag raha (app=$appTag).")
        }

        val exportedAt = root.entries["exportedAt"]?.asStr().orEmpty()
        val date = root.entries["date"]?.asStr().orEmpty()
        val modeRaw = root.entries["mode"]?.asStr()?.trim()?.uppercase() ?: "E"
        val mode = if (modeRaw == "R") "R" else "E"
        val isDark = root.entries["theme"]?.asStr()?.lowercase() != "light"
        val askSaveHistory = root.entries["askSaveHistory"]?.asBool() ?: true

        val parsedConfig = root.entries["customization"]?.asObj()
            ?.let { parseCustomization(it, defaults) }
            ?: defaults

        val feeders = root.entries["feeders"]?.asArr()
            ?.let { parseFeeders(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: defaults.feeders

        val rawEvents = root.entries["events"]?.asArr()
            ?.let { parseEvents(it) }
            ?: emptyList()
        val events = HistoryEngine.padEventsForLoad(rawEvents, parsedConfig.eventsDefaultRows)

        val history = root.entries["history"]?.asArr()
            ?.let { parseHistory(it) }
            ?.let { HistoryEngine.sortNewestFirst(it) }
            ?: emptyList()

        val customTabs = parseCustomTabs(root.entries["customTabs"]?.asArr())
        val customTabData = parseCustomTabData(root.entries["customTabData"]?.asObj())
        val report33CustomCells = parseReport33CustomCells(root.entries["report33CustomCells"]?.asObj())

        // Preserve ENTIRE root object (including unknown keys, tableLayout, customTabs,
        // customTabData, report33CustomCells, savedTemplate, etc.) so re-export loses nothing.
        val preservedRaw = PureJson.stringify(root)

        val payload = BackupPayload(
            exportedAt = exportedAt,
            date = date,
            mode = mode,
            isDarkTheme = isDark,
            events = events,
            feeders = feeders,
            config = parsedConfig.copy(feeders = feeders, customTabs = customTabs),
            history = history,
            askSaveHistory = askSaveHistory,
            preservedRawJson = preservedRaw,
            report33CustomCells = report33CustomCells,
            customTabData = customTabData
        )

        BackupPreview(
            exportedAt = exportedAt,
            date = date,
            mode = mode,
            eventCount = rawEvents.count { !it.isCompletelyBlank() },
            feederCount = feeders.size,
            historyCount = history.size,
            payload = payload
        )
    }

    fun exportBackup(payload: BackupPayload, exportedAtIso: String): String {
        val baseObj = try {
            PureJson.parse(payload.preservedRawJson).asObj() ?: JsonVal.Obj(LinkedHashMap())
        } catch (_: Exception) {
            JsonVal.Obj(LinkedHashMap())
        }

        val root = LinkedHashMap<String, JsonVal>(baseObj.entries)
        root["app"] = JsonVal.Str(APP_ID)
        root["version"] = JsonVal.Num(VERSION.toString())
        root["exportedAt"] = JsonVal.Str(exportedAtIso)
        root["date"] = JsonVal.Str(payload.date)
        root["mode"] = JsonVal.Str(if (payload.mode == "R") "R" else "E")
        root["theme"] = JsonVal.Str(if (payload.isDarkTheme) "dark" else "light")
        root["events"] = serializeEvents(payload.events)
        root["feeders"] = serializeFeeders(payload.feeders)

        val existingCust = root["customization"]?.asObj() ?: JsonVal.Obj(LinkedHashMap())
        root["customization"] = mergeCustomization(existingCust, payload.config)

        root["customTabs"] = serializeCustomTabs(payload.config.customTabs)
        root["customTabData"] = mergeCustomTabData(root["customTabData"]?.asObj(), payload.customTabData)
        val existingR33 = root["report33CustomCells"]?.asObj()
        if (payload.report33CustomCells.isNotEmpty() || existingR33 == null) {
            root["report33CustomCells"] = mergeReport33CustomCells(existingR33, payload.report33CustomCells)
        }
        if (!root.containsKey("savedTemplate")) {
            root["savedTemplate"] = JsonVal.Null
        }

        root["history"] = serializeHistory(payload.history)
        root["askSaveHistory"] = JsonVal.Bool(payload.askSaveHistory)

        return PureJson.stringify(JsonVal.Obj(root))
    }

    private fun parseEvents(arr: JsonVal.Arr): List<EventRow> =
        arr.items.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            EventRow(
                id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: DefaultConfig.nextEventId(idx),
                cbNo = obj.entries["cbNo"]?.asStr().orEmpty(),
                se = obj.entries["se"]?.asStr().orEmpty(),
                flag = obj.entries["flag"]?.asStr().orEmpty(),
                tak = obj.entries["tak"]?.asStr().orEmpty(),
                type = obj.entries["type"]?.asStr().orEmpty(),
                side = obj.entries["side"]?.asStr().orEmpty(),
                reason = obj.entries["reason"]?.asStr().orEmpty(),
                jackBusCb = obj.entries["jackBusCb"]?.asStr().orEmpty(),
                customValues = parseStringMap(obj.entries["customValues"]?.asObj())
            )
        }

    private fun serializeEvents(events: List<EventRow>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(events.map { ev ->
            val map = linkedMapOf<String, JsonVal>(
                "id" to JsonVal.Str(ev.id),
                "cbNo" to JsonVal.Str(ev.cbNo),
                "se" to JsonVal.Str(ev.se),
                "flag" to JsonVal.Str(ev.flag),
                "tak" to JsonVal.Str(ev.tak),
                "type" to JsonVal.Str(ev.type),
                "side" to JsonVal.Str(ev.side),
                "reason" to JsonVal.Str(ev.reason),
                "jackBusCb" to JsonVal.Str(ev.jackBusCb)
            )
            if (ev.customValues.isNotEmpty()) {
                map["customValues"] = serializeStringMap(ev.customValues)
            }
            JsonVal.Obj(map)
        }))

    private fun parseFeeders(arr: JsonVal.Arr): List<FeederRow> =
        arr.items.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            FeederRow(
                id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: DefaultConfig.nextFeederId(idx),
                cbNo = obj.entries["cbNo"]?.asStr().orEmpty(),
                kv = obj.entries["kv"]?.asStr().orEmpty(),
                name = obj.entries["name"]?.asStr().orEmpty(),
                hideIn33kV = obj.entries["hideIn33kV"]?.asStr().orEmpty(),
                isJackBus = obj.entries["isJackBus"]?.asStr().orEmpty(),
                customValues = parseStringMap(obj.entries["customValues"]?.asObj())
            )
        }

    private fun serializeFeeders(feeders: List<FeederRow>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(feeders.map { fd ->
            val map = linkedMapOf<String, JsonVal>(
                "id" to JsonVal.Str(fd.id),
                "cbNo" to JsonVal.Str(fd.cbNo),
                "kv" to JsonVal.Str(fd.kv),
                "name" to JsonVal.Str(fd.name),
                "hideIn33kV" to JsonVal.Str(fd.hideIn33kV),
                "isJackBus" to JsonVal.Str(fd.isJackBus)
            )
            if (fd.customValues.isNotEmpty()) {
                map["customValues"] = serializeStringMap(fd.customValues)
            }
            JsonVal.Obj(map)
        }))

    private fun parseHistory(arr: JsonVal.Arr): List<HistoryEntry> =
        arr.items.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val events = obj.entries["events"]?.asArr()?.let { parseEvents(it) } ?: emptyList()
            val feeders = obj.entries["feeders"]?.asArr()?.let { parseFeeders(it) } ?: emptyList()
            val r33Cells = parseReport33CustomCells(obj.entries["report33CustomCells"]?.asObj())
            val histCustomTabData = parseCustomTabData(obj.entries["customTabData"]?.asObj())
            val knownKeys = setOf(
                "id", "date", "savedAt", "mode", "eventCount", "validEventCount",
                "events", "feeders"
            )
            val extras = LinkedHashMap<String, String>()
            for ((k, v) in obj.entries) {
                if (k !in knownKeys) {
                    extras[k] = PureJson.stringify(v)
                }
            }
            HistoryEntry(
                id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: "hist-imp-$idx",
                date = obj.entries["date"]?.asStr().orEmpty(),
                savedAt = obj.entries["savedAt"]?.asStr().orEmpty(),
                mode = obj.entries["mode"]?.asStr()?.trim()?.uppercase()?.let { if (it == "R") "R" else "E" } ?: "E",
                eventCount = obj.entries["eventCount"]?.asInt() ?: events.count { !it.isCompletelyBlank() || it.hasCustomValues() },
                validEventCount = obj.entries["validEventCount"]?.asInt() ?: 0,
                events = events,
                feeders = feeders,
                extraJson = extras,
                report33CustomCells = r33Cells,
                customTabData = histCustomTabData
            )
        }

    private fun serializeHistory(history: List<HistoryEntry>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(history.map { h ->
            val map = LinkedHashMap<String, JsonVal>()
            map["id"] = JsonVal.Str(h.id)
            map["date"] = JsonVal.Str(h.date)
            map["savedAt"] = JsonVal.Str(h.savedAt)
            map["mode"] = JsonVal.Str(h.mode)
            map["eventCount"] = JsonVal.Num(h.eventCount.toString())
            map["validEventCount"] = JsonVal.Num(h.validEventCount.toString())
            map["events"] = serializeEvents(h.events)
            map["feeders"] = serializeFeeders(h.feeders)
            for ((k, rawVal) in h.extraJson) {
                try {
                    map[k] = PureJson.parse(rawVal)
                } catch (_: Exception) {
                    // ignore corrupt extra fragment
                }
            }
            map["customTabData"] = mergeCustomTabData(map["customTabData"]?.asObj(), h.customTabData)
            val existingHistR33 = map["report33CustomCells"]?.asObj()
            if (h.report33CustomCells.isNotEmpty() || existingHistR33 == null) {
                map["report33CustomCells"] = mergeReport33CustomCells(existingHistR33, h.report33CustomCells)
            }
            JsonVal.Obj(map)
        }))

    private fun parseDropdownItems(arr: JsonVal.Arr?, fallback: List<DropdownOptionItem>): List<DropdownOptionItem> {
        if (arr == null) return fallback
        val list = arr.items.mapNotNull { item ->
            val obj = item.asObj() ?: return@mapNotNull null
            val code = obj.entries["code"]?.asStr() ?: return@mapNotNull null
            DropdownOptionItem(code = code, fullForm = obj.entries["fullForm"]?.asStr().orEmpty())
        }
        return list.ifEmpty { fallback }
    }

    private fun parseRule(obj: JsonVal.Obj?, fallback: ColumnRuleConfig): ColumnRuleConfig {
        if (obj == null) return fallback
        val rawLabel = obj.entries["label"]?.asStr()?.takeIf { it.isNotBlank() } ?: fallback.label
        val migratedLabel = when {
            fallback.key == EventColumnKey.REASON &&
                (rawLabel.equals("G · कारण (Reason)", ignoreCase = true) || rawLabel.equals("G · कारण", ignoreCase = true)) ->
                "G · Remark"
            fallback.key == EventColumnKey.SIDE &&
                (rawLabel.equals("F · Side (D/T)", ignoreCase = true) || rawLabel.equals("F · Side", ignoreCase = true)) ->
                "F · कारण (Reason)"
            else -> rawLabel
        }
        return ColumnRuleConfig(
            key = fallback.key,
            label = migratedLabel,
            required = obj.entries["required"]?.asBool() ?: fallback.required,
            allowedMode = obj.entries["allowedMode"]?.asStr()?.let { ColumnAllowedMode.fromRaw(it) } ?: fallback.allowedMode,
            minLength = obj.entries["minLength"]?.asInt() ?: fallback.minLength,
            maxLength = obj.entries["maxLength"]?.asInt() ?: fallback.maxLength,
            customRegex = obj.entries["customRegex"]?.asStr() ?: fallback.customRegex,
            checkOutsideDropdown = obj.entries["checkOutsideDropdown"]?.asBool() ?: fallback.checkOutsideDropdown,
            customErrorMsg = obj.entries["customErrorMsg"]?.asStr() ?: fallback.customErrorMsg,
            disableManualEntry = obj.entries["disableManualEntry"]?.asBool() ?: fallback.disableManualEntry,
            inputType = ManualInputType.fromRaw(obj.entries["inputType"]?.asStr()),
            minNumber = obj.entries["minNumber"]?.asStr().orEmpty(),
            maxNumber = obj.entries["maxNumber"]?.asStr().orEmpty(),
            options = obj.entries["options"]?.asArr()?.items?.mapNotNull { it.asStr() }.orEmpty(),
            requiredWithColumns = parseStringList(obj.entries["requiredWithColumns"]?.asArr()),
            requiredWhenValues = parseStringList(obj.entries["requiredWhenValues"]?.asArr())
        )
    }

    private fun parseEngineRules(obj: JsonVal.Obj?, fallback: EngineRulesConfig): EngineRulesConfig {
        if (obj == null) return fallback
        val rfObj = obj.entries["rangeFormat"]?.asObj()
        val rf = if (rfObj != null) {
            RangeFormatRule(
                template = rfObj.entries["template"]?.asStr() ?: fallback.rangeFormat.template,
                onlySeTemplate = rfObj.entries["onlySeTemplate"]?.asStr() ?: fallback.rangeFormat.onlySeTemplate,
                onlyTakTemplate = rfObj.entries["onlyTakTemplate"]?.asStr() ?: fallback.rangeFormat.onlyTakTemplate,
                emptyText = rfObj.entries["emptyText"]?.asStr() ?: fallback.rangeFormat.emptyText,
                showDuration = rfObj.entries["showDuration"]?.asBool() ?: fallback.rangeFormat.showDuration,
                durationTemplate = rfObj.entries["durationTemplate"]?.asStr() ?: fallback.rangeFormat.durationTemplate
            )
        } else fallback.rangeFormat

        val regRulesObj = obj.entries["registerSubColumnRules"]?.asObj()
        val regRules = LinkedHashMap<String, RegisterSubColRule>()
        if (regRulesObj != null) {
            for ((k, v) in regRulesObj.entries) {
                val ro = v.asObj() ?: continue
                regRules[k] = RegisterSubColRule(
                    key = k,
                    mode = RegisterSubColMode.fromRaw(ro.entries["mode"]?.asStr().orEmpty()),
                    formula = ro.entries["formula"]?.asStr().orEmpty(),
                    types = parseStringList(ro.entries["types"]?.asArr()),
                    subtractTypes = parseStringList(ro.entries["subtractTypes"]?.asArr()),
                    field = ro.entries["field"]?.asStr().orEmpty(),
                    staticValue = ro.entries["staticValue"]?.asStr().orEmpty(),
                    format = TokenFormat.fromRaw(ro.entries["format"]?.asStr().orEmpty()),
                    attachRemark = ro.entries["attachRemark"]?.asBool() ?: false,
                    remarkSeparator = ro.entries["remarkSeparator"]?.asStr() ?: " - "
                )
            }
        }

        val r33RulesObj = obj.entries["report33FieldRules"]?.asObj()
        val r33Rules = LinkedHashMap<String, Report33FieldRule>()
        if (r33RulesObj != null) {
            for ((k, v) in r33RulesObj.entries) {
                val ro = v.asObj() ?: continue
                r33Rules[k] = Report33FieldRule(
                    key = k,
                    mode = Report33FieldMode.fromRaw(ro.entries["mode"]?.asStr().orEmpty()),
                    formula = ro.entries["formula"]?.asStr().orEmpty(),
                    staticValue = ro.entries["staticValue"]?.asStr().orEmpty(),
                    format = TokenFormat.fromRaw(ro.entries["format"]?.asStr().orEmpty())
                )
            }
        }

        return EngineRulesConfig(
            dayMinutes = (obj.entries["dayMinutes"]?.asInt() ?: fallback.dayMinutes).coerceIn(60, 2880),
            midnightRollover = obj.entries["midnightRollover"]?.asBool() ?: fallback.midnightRollover,
            allowSe2400 = obj.entries["allowSe2400"]?.asBool() ?: fallback.allowSe2400,
            treatTak0000As2400 = obj.entries["treatTak0000As2400"]?.asBool() ?: fallback.treatTak0000As2400,
            defaultScheduledSupply = obj.entries["defaultScheduledSupply"]?.asStr() ?: fallback.defaultScheduledSupply,
            nilLabel = obj.entries["nilLabel"]?.asStr() ?: fallback.nilLabel,
            distReasonLabel = obj.entries["distReasonLabel"]?.asStr() ?: fallback.distReasonLabel,
            transReasonLabel = obj.entries["transReasonLabel"]?.asStr() ?: fallback.transReasonLabel,
            bothReasonLabel = obj.entries["bothReasonLabel"]?.asStr() ?: fallback.bothReasonLabel,
            includeRosterInUsefulSupply = obj.entries["includeRosterInUsefulSupply"]?.asBool() ?: fallback.includeRosterInUsefulSupply,
            jackBusUsesFeedEvents = obj.entries["jackBusUsesFeedEvents"]?.asBool() ?: fallback.jackBusUsesFeedEvents,
            includeJbEventsIn33Kv = obj.entries["includeJbEventsIn33Kv"]?.asBool() ?: fallback.includeJbEventsIn33Kv,
            mergeTrBdIn33Kv = obj.entries["mergeTrBdIn33Kv"]?.asBool() ?: fallback.mergeTrBdIn33Kv,
            supplyMinClamp = (obj.entries["supplyMinClamp"]?.asInt() ?: fallback.supplyMinClamp).coerceAtLeast(0),
            supplyMaxClamp = (obj.entries["supplyMaxClamp"]?.asInt() ?: fallback.supplyMaxClamp).coerceAtLeast(60),
            rangeFormat = rf,
            registerSubColumnRules = regRules,
            report33FieldRules = r33Rules
        )
    }

    private fun serializeEngineRules(er: EngineRulesConfig): JsonVal.Obj {
        val regMap = LinkedHashMap<String, JsonVal>()
        for ((k, r) in er.registerSubColumnRules) {
            if (!r.isCustomized) continue
            regMap[k] = JsonVal.Obj(linkedMapOf(
                "key" to JsonVal.Str(k),
                "mode" to JsonVal.Str(r.mode.raw),
                "formula" to JsonVal.Str(r.formula),
                "types" to JsonVal.Arr(ArrayList(r.types.map { JsonVal.Str(it) })),
                "subtractTypes" to JsonVal.Arr(ArrayList(r.subtractTypes.map { JsonVal.Str(it) })),
                "field" to JsonVal.Str(r.field),
                "staticValue" to JsonVal.Str(r.staticValue),
                "format" to JsonVal.Str(r.format.raw),
                "attachRemark" to JsonVal.Bool(r.attachRemark),
                "remarkSeparator" to JsonVal.Str(r.remarkSeparator)
            ))
        }
        val r33Map = LinkedHashMap<String, JsonVal>()
        for ((k, r) in er.report33FieldRules) {
            if (r.mode == Report33FieldMode.DEFAULT) continue
            r33Map[k] = JsonVal.Obj(linkedMapOf(
                "key" to JsonVal.Str(k),
                "mode" to JsonVal.Str(r.mode.raw),
                "formula" to JsonVal.Str(r.formula),
                "staticValue" to JsonVal.Str(r.staticValue),
                "format" to JsonVal.Str(r.format.raw)
            ))
        }
        return JsonVal.Obj(linkedMapOf(
            "dayMinutes" to JsonVal.Num(er.dayMinutes.toString()),
            "midnightRollover" to JsonVal.Bool(er.midnightRollover),
            "allowSe2400" to JsonVal.Bool(er.allowSe2400),
            "treatTak0000As2400" to JsonVal.Bool(er.treatTak0000As2400),
            "defaultScheduledSupply" to JsonVal.Str(er.defaultScheduledSupply),
            "nilLabel" to JsonVal.Str(er.nilLabel),
            "distReasonLabel" to JsonVal.Str(er.distReasonLabel),
            "transReasonLabel" to JsonVal.Str(er.transReasonLabel),
            "bothReasonLabel" to JsonVal.Str(er.bothReasonLabel),
            "includeRosterInUsefulSupply" to JsonVal.Bool(er.includeRosterInUsefulSupply),
            "jackBusUsesFeedEvents" to JsonVal.Bool(er.jackBusUsesFeedEvents),
            "includeJbEventsIn33Kv" to JsonVal.Bool(er.includeJbEventsIn33Kv),
            "mergeTrBdIn33Kv" to JsonVal.Bool(er.mergeTrBdIn33Kv),
            "supplyMinClamp" to JsonVal.Num(er.supplyMinClamp.toString()),
            "supplyMaxClamp" to JsonVal.Num(er.supplyMaxClamp.toString()),
            "rangeFormat" to JsonVal.Obj(linkedMapOf(
                "template" to JsonVal.Str(er.rangeFormat.template),
                "onlySeTemplate" to JsonVal.Str(er.rangeFormat.onlySeTemplate),
                "onlyTakTemplate" to JsonVal.Str(er.rangeFormat.onlyTakTemplate),
                "emptyText" to JsonVal.Str(er.rangeFormat.emptyText),
                "showDuration" to JsonVal.Bool(er.rangeFormat.showDuration),
                "durationTemplate" to JsonVal.Str(er.rangeFormat.durationTemplate)
            )),
            "registerSubColumnRules" to JsonVal.Obj(regMap),
            "report33FieldRules" to JsonVal.Obj(r33Map)
        ))
    }

    private fun parseCustomization(cust: JsonVal.Obj, defaults: ToolkitConfig): ToolkitConfig {
        val ddObj = cust.entries["dropdowns"]?.asObj()
        val dropdowns = DropdownConfig(
            flag = parseDropdownItems(ddObj?.entries?.get("flag")?.asArr(), defaults.dropdowns.flag),
            type = parseDropdownItems(ddObj?.entries?.get("type")?.asArr(), defaults.dropdowns.type),
            side = parseDropdownItems(ddObj?.entries?.get("side")?.asArr(), defaults.dropdowns.side)
        )

        val crObj = cust.entries["columnRules"]?.asObj()
        val rules = ColumnRulesConfig(
            cbNo = parseRule(crObj?.entries?.get("cbNo")?.asObj(), defaults.columnRules.cbNo),
            se = parseRule(crObj?.entries?.get("se")?.asObj(), defaults.columnRules.se),
            flag = parseRule(crObj?.entries?.get("flag")?.asObj(), defaults.columnRules.flag),
            tak = parseRule(crObj?.entries?.get("tak")?.asObj(), defaults.columnRules.tak),
            type = parseRule(crObj?.entries?.get("type")?.asObj(), defaults.columnRules.type),
            side = parseRule(crObj?.entries?.get("side")?.asObj(), defaults.columnRules.side),
            reason = parseRule(crObj?.entries?.get("reason")?.asObj(), defaults.columnRules.reason),
            jackBusCb = parseRule(crObj?.entries?.get("jackBusCb")?.asObj(), defaults.columnRules.jackBusCb)
        )

        val rtObj = cust.entries["remarksTemplates"]?.asObj()
        val remarks = if (rtObj != null) {
            RemarksTemplateConfig(
                tr = rtObj.entries["TR"]?.asStr() ?: defaults.remarksTemplates.tr,
                bd = rtObj.entries["BD"]?.asStr() ?: defaults.remarksTemplates.bd,
                trbd = rtObj.entries["TRBD"]?.asStr() ?: defaults.remarksTemplates.trbd,
                sd = rtObj.entries["SD"]?.asStr() ?: defaults.remarksTemplates.sd,
                ro = rtObj.entries["RO"]?.asStr() ?: defaults.remarksTemplates.ro,
                op = rtObj.entries["OP"]?.asStr() ?: defaults.remarksTemplates.op,
                fr = rtObj.entries["FR"]?.asStr() ?: defaults.remarksTemplates.fr,
                trAndBdMerged = rtObj.entries["trAndBdMerged"]?.asStr() ?: defaults.remarksTemplates.trAndBdMerged,
                separator = rtObj.entries["separator"]?.asStr() ?: defaults.remarksTemplates.separator,
                customRules = parseRemarkRules(rtObj.entries["customRules"]?.asArr()),
                customPlaceholders = parseRemarkPlaceholders(rtObj.entries["customPlaceholders"]?.asArr()),
                hiddenPlaceholders = parseStringList(rtObj.entries["hiddenPlaceholders"]?.asArr()),
                universalEnabled = rtObj.entries["universalEnabled"]?.asBool() ?: defaults.remarksTemplates.universalEnabled,
                enabledKvLevels = parseStringList(rtObj.entries["enabledKvLevels"]?.asArr()),
                universalSeparator = rtObj.entries["universalSeparator"]?.asStr() ?: defaults.remarksTemplates.universalSeparator,
                universalMergeTrBd = rtObj.entries["universalMergeTrBd"]?.asBool() ?: defaults.remarksTemplates.universalMergeTrBd,
                universalMergeWindowMin = rtObj.entries["universalMergeWindowMin"]?.asInt() ?: defaults.remarksTemplates.universalMergeWindowMin,
                universalIncludeFeedNote = rtObj.entries["universalIncludeFeedNote"]?.asBool() ?: defaults.remarksTemplates.universalIncludeFeedNote,
                universalEmptyText = rtObj.entries["universalEmptyText"]?.asStr() ?: defaults.remarksTemplates.universalEmptyText,
                universalPrefixTemplate = rtObj.entries["universalPrefixTemplate"]?.asStr() ?: defaults.remarksTemplates.universalPrefixTemplate,
                universalRowSeparator = rtObj.entries["universalRowSeparator"]?.asStr() ?: defaults.remarksTemplates.universalRowSeparator,
                universalSkipTypes = parseStringList(rtObj.entries["universalSkipTypes"]?.asArr()),
                universalSortOrder = rtObj.entries["universalSortOrder"]?.asStr() ?: defaults.remarksTemplates.universalSortOrder,
                kv132LineTemplate = rtObj.entries["kv132LineTemplate"]?.asStr().orEmpty(),
                kv33LineTemplate = rtObj.entries["kv33LineTemplate"]?.asStr().orEmpty(),
                otherKvLineTemplate = rtObj.entries["otherKvLineTemplate"]?.asStr().orEmpty()
            )
        } else {
            defaults.remarksTemplates
        }

        val studioObj = cust.entries["studio"]?.asObj()
        val parsedTextTemplates = studioObj?.entries?.get("textTemplates")?.asArr()?.items
            ?.mapNotNull { parseTextTemplate(it.asObj(), defaults.textTemplate) }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(defaults.textTemplate)
        val textTpl = parsedTextTemplates.first()
        val activeTplId = studioObj?.entries?.get("activeTextTemplateId")?.asStr()?.takeIf { it.isNotBlank() }
            ?: textTpl.id

        val headersArr = studioObj?.entries?.get("report33BuiltInHeaders")?.asArr()
        val headers = parseReport33Headers(headersArr, defaults.report33Headers)

        val regHeaders = parseRegisterHeaders(
            studioObj?.entries?.get("registerBuiltInHeaders")?.asArr(),
            defaults.registerHeaders
        )
        val customRegCols = parseCustomRegisterColumns(
            studioObj?.entries?.get("customRegisterColumns")?.asArr()
        )
        val layoutsObj = studioObj?.entries?.get("tableLayouts")?.asObj()
        val eventsLayout = parseTableLayout(layoutsObj?.entries?.get("events")?.asObj(), defaults.eventsLayout)
        val feedersLayout = parseTableLayout(layoutsObj?.entries?.get("feeders")?.asObj(), defaults.feedersLayout)
        val registerLayout = parseTableLayout(layoutsObj?.entries?.get("register")?.asObj(), defaults.registerLayout)
        val report33Layout = parseTableLayout(layoutsObj?.entries?.get("report33")?.asObj(), defaults.report33Layout)

        val maxEvents = (studioObj?.entries?.get("eventsMaxRows")?.asInt() ?: defaults.eventsMaxRows).coerceIn(1, 500)
        val defaultRows = (studioObj?.entries?.get("eventsDefaultRows")?.asInt() ?: defaults.eventsDefaultRows).coerceIn(1, maxEvents)
        val maxFeeders = (studioObj?.entries?.get("feedersMaxRows")?.asInt() ?: defaults.feedersMaxRows).coerceIn(1, 100)
        val customTokens = parseCustomTokens(studioObj?.entries?.get("customTokens")?.asArr())
        val eventsExtraCols = parseExtraColumns(studioObj?.entries?.get("eventsExtraColumns")?.asArr())
        val feedersExtraCols = parseExtraColumns(studioObj?.entries?.get("feedersExtraColumns")?.asArr())
        val report33ExtraCols = parseExtraColumns(studioObj?.entries?.get("report33ExtraColumns")?.asArr())
        val eventsHighlightRules = parseHighlightRules(studioObj?.entries?.get("eventsHighlightRules")?.asArr())
        val feedersHighlightRules = parseHighlightRules(studioObj?.entries?.get("feedersHighlightRules")?.asArr())
        val registerHighlightRules = parseHighlightRules(studioObj?.entries?.get("registerHighlightRules")?.asArr())
        val report33HighlightRules = parseHighlightRules(studioObj?.entries?.get("report33HighlightRules")?.asArr())

        return ToolkitConfig(
            feeders = defaults.feeders,
            dropdowns = dropdowns,
            columnRules = rules,
            remarksTemplates = remarks,
            textTemplate = textTpl,
            report33Headers = headers,
            eventsDefaultRows = defaultRows,
            eventsMaxRows = maxEvents,
            feedersMaxRows = maxFeeders,
            customTokens = customTokens,
            registerHeaders = regHeaders,
            customRegisterColumns = customRegCols,
            textTemplates = parsedTextTemplates,
            activeTextTemplateId = activeTplId,
            eventsLayout = eventsLayout,
            feedersLayout = feedersLayout,
            eventsExtraColumns = eventsExtraCols,
            feedersExtraColumns = feedersExtraCols,
            report33ExtraColumns = report33ExtraCols,
            eventsHighlightRules = eventsHighlightRules,
            feedersHighlightRules = feedersHighlightRules,
            registerHighlightRules = registerHighlightRules,
            report33HighlightRules = report33HighlightRules,
            registerLayout = registerLayout,
            report33Layout = report33Layout,
            engineRules = parseEngineRules(cust.entries["engineRules"]?.asObj(), defaults.engineRules)
        )
    }

    private fun mergeCustomization(existing: JsonVal.Obj, config: ToolkitConfig): JsonVal.Obj {
        val cust = LinkedHashMap<String, JsonVal>(existing.entries)

        cust["dropdowns"] = JsonVal.Obj(linkedMapOf(
            "flag" to serializeDropdown(config.dropdowns.flag),
            "type" to serializeDropdown(config.dropdowns.type),
            "side" to serializeDropdown(config.dropdowns.side)
        ))

        val existingRules = existing.entries["columnRules"]?.asObj()?.entries ?: emptyMap()
        val rulesMap = LinkedHashMap<String, JsonVal>(existingRules)
        rulesMap[EventColumnKey.CB_NO.key] = mergeRule(existingRules["cbNo"]?.asObj(), config.columnRules.cbNo)
        rulesMap[EventColumnKey.SE.key] = mergeRule(existingRules["se"]?.asObj(), config.columnRules.se)
        rulesMap[EventColumnKey.FLAG.key] = mergeRule(existingRules["flag"]?.asObj(), config.columnRules.flag)
        rulesMap[EventColumnKey.TAK.key] = mergeRule(existingRules["tak"]?.asObj(), config.columnRules.tak)
        rulesMap[EventColumnKey.TYPE.key] = mergeRule(existingRules["type"]?.asObj(), config.columnRules.type)
        rulesMap[EventColumnKey.SIDE.key] = mergeRule(existingRules["side"]?.asObj(), config.columnRules.side)
        rulesMap[EventColumnKey.REASON.key] = mergeRule(existingRules["reason"]?.asObj(), config.columnRules.reason)
        rulesMap[EventColumnKey.JACK_BUS_CB.key] = mergeRule(existingRules["jackBusCb"]?.asObj(), config.columnRules.jackBusCb)
        cust["columnRules"] = JsonVal.Obj(rulesMap)
        cust["engineRules"] = serializeEngineRules(config.engineRules)

        val existingRt = existing.entries["remarksTemplates"]?.asObj()?.entries ?: emptyMap()
        val rtMap = LinkedHashMap<String, JsonVal>(existingRt)
        rtMap["TR"] = JsonVal.Str(config.remarksTemplates.tr)
        rtMap["BD"] = JsonVal.Str(config.remarksTemplates.bd)
        rtMap["TRBD"] = JsonVal.Str(config.remarksTemplates.trbd)
        rtMap["SD"] = JsonVal.Str(config.remarksTemplates.sd)
        rtMap["RO"] = JsonVal.Str(config.remarksTemplates.ro)
        rtMap["OP"] = JsonVal.Str(config.remarksTemplates.op)
        rtMap["FR"] = JsonVal.Str(config.remarksTemplates.fr)
        rtMap["trAndBdMerged"] = JsonVal.Str(config.remarksTemplates.trAndBdMerged)
        rtMap["separator"] = JsonVal.Str(config.remarksTemplates.separator)
        rtMap["customPlaceholders"] = serializeRemarkPlaceholders(config.remarksTemplates.customPlaceholders)
        rtMap["hiddenPlaceholders"] = JsonVal.Arr(ArrayList(config.remarksTemplates.hiddenPlaceholders.map { JsonVal.Str(it) }))
        rtMap["customRules"] = serializeRemarkRules(config.remarksTemplates.customRules)
        rtMap["universalEnabled"] = JsonVal.Bool(config.remarksTemplates.universalEnabled)
        rtMap["enabledKvLevels"] = JsonVal.Arr(ArrayList(config.remarksTemplates.enabledKvLevels.map { JsonVal.Str(it) }))
        rtMap["universalSeparator"] = JsonVal.Str(config.remarksTemplates.universalSeparator)
        rtMap["universalMergeTrBd"] = JsonVal.Bool(config.remarksTemplates.universalMergeTrBd)
        rtMap["universalMergeWindowMin"] = JsonVal.Num(config.remarksTemplates.universalMergeWindowMin.toString())
        rtMap["universalIncludeFeedNote"] = JsonVal.Bool(config.remarksTemplates.universalIncludeFeedNote)
        rtMap["universalEmptyText"] = JsonVal.Str(config.remarksTemplates.universalEmptyText)
        rtMap["universalPrefixTemplate"] = JsonVal.Str(config.remarksTemplates.universalPrefixTemplate)
        rtMap["universalRowSeparator"] = JsonVal.Str(config.remarksTemplates.universalRowSeparator)
        rtMap["universalSkipTypes"] = JsonVal.Arr(ArrayList(config.remarksTemplates.universalSkipTypes.map { JsonVal.Str(it) }))
        rtMap["universalSortOrder"] = JsonVal.Str(config.remarksTemplates.universalSortOrder)
        rtMap["kv132LineTemplate"] = JsonVal.Str(config.remarksTemplates.kv132LineTemplate)
        rtMap["kv33LineTemplate"] = JsonVal.Str(config.remarksTemplates.kv33LineTemplate)
        rtMap["otherKvLineTemplate"] = JsonVal.Str(config.remarksTemplates.otherKvLineTemplate)
        cust["remarksTemplates"] = JsonVal.Obj(rtMap)

        val existingStudio = existing.entries["studio"]?.asObj()?.entries ?: emptyMap()
        val studioMap = LinkedHashMap<String, JsonVal>(existingStudio)
        val templatesList = config.effectiveTextTemplates().let { list ->
            val targetId = config.activeTextTemplateId.ifBlank { config.textTemplate.id }
            if (targetId == config.textTemplate.id && list.any { it.id == config.textTemplate.id }) {
                list.map { if (it.id == config.textTemplate.id) config.textTemplate else it }
            } else {
                list
            }
        }
        studioMap["textTemplates"] = JsonVal.Arr(ArrayList(templatesList.map { serializeTextTemplate(it) }))
        studioMap["activeTextTemplateId"] = JsonVal.Str(config.activeTextTemplate().id)
        studioMap["eventsDefaultRows"] = JsonVal.Num(config.eventsDefaultRows.toString())
        studioMap["eventsMaxRows"] = JsonVal.Num(config.eventsMaxRows.toString())
        studioMap["feedersMaxRows"] = JsonVal.Num(config.feedersMaxRows.toString())
        studioMap["report33BuiltInHeaders"] = serializeReport33Headers(config.report33Headers)
        studioMap["registerBuiltInHeaders"] = serializeRegisterHeaders(config.registerHeaders.ifEmpty { DefaultConfig.defaultRegisterHeaders() })
        studioMap["customRegisterColumns"] = serializeCustomRegisterColumns(config.customRegisterColumns)
        studioMap["tableLayouts"] = JsonVal.Obj(linkedMapOf(
            "events" to serializeTableLayout(config.eventsLayout),
            "feeders" to serializeTableLayout(config.feedersLayout),
            "register" to serializeTableLayout(config.registerLayout),
            "report33" to serializeTableLayout(config.report33Layout)
        ))
        studioMap["customTokens"] = serializeCustomTokens(config.customTokens)
        studioMap["eventsExtraColumns"] = serializeExtraColumns(config.eventsExtraColumns)
        studioMap["feedersExtraColumns"] = serializeExtraColumns(config.feedersExtraColumns)
        studioMap["report33ExtraColumns"] = serializeExtraColumns(config.report33ExtraColumns)
        studioMap["eventsHighlightRules"] = serializeHighlightRules(config.eventsHighlightRules)
        studioMap["feedersHighlightRules"] = serializeHighlightRules(config.feedersHighlightRules)
        studioMap["registerHighlightRules"] = serializeHighlightRules(config.registerHighlightRules)
        studioMap["report33HighlightRules"] = serializeHighlightRules(config.report33HighlightRules)
        cust["studio"] = JsonVal.Obj(studioMap)

        return JsonVal.Obj(cust)
    }

    private fun parseTextTemplate(obj: JsonVal.Obj?, fallback: TextTemplateConfig): TextTemplateConfig? {
        if (obj == null) return null
        val src = obj.entries["source"]?.asStr()?.ifBlank { "report33" } ?: fallback.source
        val parsedSources = parseStringList(obj.entries["sources"]?.asArr())
            .distinctBy { it.lowercase() }
        val effectiveSrcs = if (parsedSources.isNotEmpty()) parsedSources else listOf(src)
        return TextTemplateConfig(
            id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: fallback.id,
            name = obj.entries["name"]?.asStr() ?: fallback.name,
            source = effectiveSrcs.first(),
            headerTemplate = obj.entries["headerTemplate"]?.asStr() ?: fallback.headerTemplate,
            itemTemplate = obj.entries["itemTemplate"]?.asStr() ?: fallback.itemTemplate,
            skipCondition = obj.entries["skipCondition"]?.asStr() ?: fallback.skipCondition,
            itemSeparator = obj.entries["itemSeparator"]?.asStr() ?: fallback.itemSeparator,
            footerTemplate = obj.entries["footerTemplate"]?.asStr() ?: fallback.footerTemplate,
            skipField = obj.entries["skipField"]?.asStr().orEmpty(),
            skipOp = obj.entries["skipOp"]?.asStr().orEmpty(),
            skipValue = obj.entries["skipValue"]?.asStr().orEmpty(),
            sources = effectiveSrcs,
            extraSections = obj.entries["extraSections"]?.asArr()?.items?.mapIndexedNotNull { sIdx, sItem ->
                val so = sItem.asObj() ?: return@mapIndexedNotNull null
                com.example.core.model.TextTemplateSection(
                    id = so.entries["id"]?.asStr()?.ifBlank { "sec-$sIdx" } ?: "sec-$sIdx",
                    title = so.entries["title"]?.asStr().orEmpty(),
                    source = so.entries["source"]?.asStr()?.ifBlank { "report33" } ?: "report33",
                    itemTemplate = so.entries["itemTemplate"]?.asStr().orEmpty(),
                    itemSeparator = so.entries["itemSeparator"]?.asStr() ?: "\\n",
                    filterField = so.entries["filterField"]?.asStr().orEmpty(),
                    filterOp = so.entries["filterOp"]?.asStr().orEmpty(),
                    filterValue = so.entries["filterValue"]?.asStr().orEmpty(),
                    skipField = so.entries["skipField"]?.asStr().orEmpty(),
                    skipOp = so.entries["skipOp"]?.asStr().orEmpty(),
                    skipValue = so.entries["skipValue"]?.asStr().orEmpty()
                )
            } ?: emptyList(),
            mode = obj.entries["mode"]?.asStr()?.takeIf { it.isNotBlank() } ?: TextTemplateConfig.MODE_ITEM,
            simpleTextTemplate = obj.entries["simpleTextTemplate"]?.asStr().orEmpty(),
            blocks = obj.entries["blocks"]?.asArr()?.items?.mapIndexedNotNull { bIdx, bItem ->
                val bo = bItem.asObj() ?: return@mapIndexedNotNull null
                val bSrc = bo.entries["source"]?.asStr()?.ifBlank { "report33" } ?: "report33"
                val bSources = parseStringList(bo.entries["sources"]?.asArr()).distinctBy { it.lowercase() }
                val effBSources = if (bSources.isNotEmpty()) bSources else listOf(bSrc)
                com.example.core.model.TextTemplateBlock(
                    id = bo.entries["id"]?.asStr()?.ifBlank { "blk-$bIdx" } ?: "blk-$bIdx",
                    type = bo.entries["type"]?.asStr()?.ifBlank { com.example.core.model.TextBlockType.SIMPLE.raw }
                        ?: com.example.core.model.TextBlockType.SIMPLE.raw,
                    title = bo.entries["title"]?.asStr().orEmpty(),
                    text = bo.entries["text"]?.asStr().orEmpty(),
                    source = effBSources.first(),
                    sources = effBSources,
                    itemTemplate = bo.entries["itemTemplate"]?.asStr().orEmpty(),
                    itemSeparator = bo.entries["itemSeparator"]?.asStr() ?: "\\n",
                    filterField = bo.entries["filterField"]?.asStr().orEmpty(),
                    filterOp = bo.entries["filterOp"]?.asStr().orEmpty(),
                    filterValue = bo.entries["filterValue"]?.asStr().orEmpty(),
                    skipField = bo.entries["skipField"]?.asStr().orEmpty(),
                    skipOp = bo.entries["skipOp"]?.asStr().orEmpty(),
                    skipValue = bo.entries["skipValue"]?.asStr().orEmpty()
                )
            } ?: emptyList()
        )
    }

    private fun serializeTextTemplate(t: TextTemplateConfig): JsonVal.Obj =
        JsonVal.Obj(linkedMapOf(
            "id" to JsonVal.Str(t.id),
            "name" to JsonVal.Str(t.name),
            "source" to JsonVal.Str(t.effectiveSources().first()),
            "sources" to JsonVal.Arr(ArrayList(t.effectiveSources().map { JsonVal.Str(it) })),
            "headerTemplate" to JsonVal.Str(t.headerTemplate),
            "itemTemplate" to JsonVal.Str(t.itemTemplate),
            "skipCondition" to JsonVal.Str(t.skipCondition),
            "itemSeparator" to JsonVal.Str(t.itemSeparator),
            "footerTemplate" to JsonVal.Str(t.footerTemplate),
            "skipField" to JsonVal.Str(t.skipField),
            "skipOp" to JsonVal.Str(t.skipOp),
            "skipValue" to JsonVal.Str(t.skipValue),
            "extraSections" to JsonVal.Arr(ArrayList(t.extraSections.map { sec ->
                JsonVal.Obj(linkedMapOf(
                    "id" to JsonVal.Str(sec.id),
                    "title" to JsonVal.Str(sec.title),
                    "source" to JsonVal.Str(sec.source),
                    "itemTemplate" to JsonVal.Str(sec.itemTemplate),
                    "itemSeparator" to JsonVal.Str(sec.itemSeparator),
                    "filterField" to JsonVal.Str(sec.filterField),
                    "filterOp" to JsonVal.Str(sec.filterOp),
                    "filterValue" to JsonVal.Str(sec.filterValue),
                    "skipField" to JsonVal.Str(sec.skipField),
                    "skipOp" to JsonVal.Str(sec.skipOp),
                    "skipValue" to JsonVal.Str(sec.skipValue)
                ))
            })),
            "mode" to JsonVal.Str(t.mode),
            "simpleTextTemplate" to JsonVal.Str(t.simpleTextTemplate),
            "blocks" to JsonVal.Arr(ArrayList(t.blocks.map { blk ->
                val eff = blk.effectiveSources()
                JsonVal.Obj(linkedMapOf(
                    "id" to JsonVal.Str(blk.id),
                    "type" to JsonVal.Str(blk.type),
                    "title" to JsonVal.Str(blk.title),
                    "text" to JsonVal.Str(blk.text),
                    "source" to JsonVal.Str(eff.first()),
                    "sources" to JsonVal.Arr(ArrayList(eff.map { JsonVal.Str(it) })),
                    "itemTemplate" to JsonVal.Str(blk.itemTemplate),
                    "itemSeparator" to JsonVal.Str(blk.itemSeparator),
                    "filterField" to JsonVal.Str(blk.filterField),
                    "filterOp" to JsonVal.Str(blk.filterOp),
                    "filterValue" to JsonVal.Str(blk.filterValue),
                    "skipField" to JsonVal.Str(blk.skipField),
                    "skipOp" to JsonVal.Str(blk.skipOp),
                    "skipValue" to JsonVal.Str(blk.skipValue)
                ))
            }))
        ))

    private fun parseStringList(arr: JsonVal.Arr?): List<String> =
        arr?.items?.mapNotNull { it.asStr()?.trim()?.takeIf { s -> s.isNotEmpty() } } ?: emptyList()

    private fun parseRemarkRules(arr: JsonVal.Arr?): List<RemarkCustomRule> =
        arr?.items?.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val name = obj.entries["name"]?.asStr().orEmpty()
            RemarkCustomRule(
                id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: "rr-$idx",
                name = name.ifBlank { "Rule ${idx + 1}" },
                enabled = obj.entries["enabled"]?.asBool() ?: true,
                types = parseStringList(obj.entries["types"]?.asArr()),
                flags = parseStringList(obj.entries["flags"]?.asArr()),
                sides = parseStringList(obj.entries["sides"]?.asArr()),
                cbList = parseStringList(obj.entries["cbList"]?.asArr()),
                minMinutes = obj.entries["minMinutes"]?.asInt() ?: 0,
                template = obj.entries["template"]?.asStr().orEmpty(),
                kvList = parseStringList(obj.entries["kvList"]?.asArr()),
                maxMinutes = obj.entries["maxMinutes"]?.asInt() ?: 0,
                mergeMode = obj.entries["mergeMode"]?.asStr().orEmpty()
            )
        } ?: emptyList()

    private fun serializeRemarkRules(rules: List<RemarkCustomRule>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(rules.map { r ->
            JsonVal.Obj(linkedMapOf(
                "id" to JsonVal.Str(r.id),
                "name" to JsonVal.Str(r.name),
                "enabled" to JsonVal.Bool(r.enabled),
                "types" to JsonVal.Arr(ArrayList(r.types.map { JsonVal.Str(it) })),
                "flags" to JsonVal.Arr(ArrayList(r.flags.map { JsonVal.Str(it) })),
                "sides" to JsonVal.Arr(ArrayList(r.sides.map { JsonVal.Str(it) })),
                "cbList" to JsonVal.Arr(ArrayList(r.cbList.map { JsonVal.Str(it) })),
                "minMinutes" to JsonVal.Num(r.minMinutes.toString()),
                "template" to JsonVal.Str(r.template),
                "kvList" to JsonVal.Arr(ArrayList(r.kvList.map { JsonVal.Str(it) })),
                "maxMinutes" to JsonVal.Num(r.maxMinutes.toString()),
                "mergeMode" to JsonVal.Str(r.mergeMode)
            ))
        }))

    private fun parseRemarkPlaceholders(arr: JsonVal.Arr?): List<RemarkCustomPlaceholder> =
        arr?.items?.mapNotNull { item ->
            val obj = item.asObj() ?: return@mapNotNull null
            val key = obj.entries["key"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            RemarkCustomPlaceholder(key = key, value = obj.entries["value"]?.asStr().orEmpty())
        } ?: emptyList()

    private fun serializeRemarkPlaceholders(list: List<RemarkCustomPlaceholder>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(list.map { p ->
            JsonVal.Obj(linkedMapOf(
                "key" to JsonVal.Str(p.key),
                "value" to JsonVal.Str(p.value)
            ))
        }))

    private fun parseReport33Headers(
        arr: JsonVal.Arr?,
        defaults: List<Report33HeaderConfig>
    ): List<Report33HeaderConfig> {
        val base = defaults.ifEmpty { DefaultConfig.defaultReport33Headers() }
        if (arr == null || arr.items.isEmpty()) return base
        val parsed = arr.items.mapNotNull { item ->
            val obj = item.asObj() ?: return@mapNotNull null
            val id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Report33HeaderConfig(
                id = id,
                label = obj.entries["label"]?.asStr().orEmpty(),
                visible = obj.entries["visible"]?.asBool() ?: true,
                widthDp = obj.entries["widthDp"]?.asInt()?.coerceAtLeast(0) ?: 0,
                align = obj.entries["align"]?.asStr()?.takeIf { it.isNotBlank() } ?: "start",
                format = TokenFormat.fromRaw(obj.entries["format"]?.asStr()),
                deleted = obj.entries["deleted"]?.asBool() ?: false,
                defaultValue = obj.entries["defaultValue"]?.asStr().orEmpty(),
                required = obj.entries["required"]?.asBool() ?: false,
                allowedMode = obj.entries["allowedMode"]?.asStr()?.let { ColumnAllowedMode.fromRaw(it) } ?: ColumnAllowedMode.ANY,
                minLength = obj.entries["minLength"]?.asInt()?.coerceAtLeast(0) ?: 0,
                maxLength = obj.entries["maxLength"]?.asInt()?.coerceAtLeast(0) ?: 0,
                customRegex = obj.entries["customRegex"]?.asStr().orEmpty(),
                customErrorMsg = obj.entries["customErrorMsg"]?.asStr().orEmpty(),
                overrideExpr = obj.entries["overrideExpr"]?.asStr().orEmpty(),
                inputType = ManualInputType.fromRaw(obj.entries["inputType"]?.asStr()),
                minNumber = obj.entries["minNumber"]?.asStr().orEmpty(),
                maxNumber = obj.entries["maxNumber"]?.asStr().orEmpty(),
                options = obj.entries["options"]?.asArr()?.items?.mapNotNull { it.asStr() }.orEmpty(),
                conditionalRules = parseConditionalTokenSpec(obj.entries["conditionalSpec"]?.asObj())?.branches.orEmpty()
            )
        }
        if (parsed.isEmpty()) return base
        val byId = parsed.associateBy { it.id }
        val ordered = parsed.toMutableList()
        for (d in base) {
            if (!byId.containsKey(d.id)) ordered.add(d)
        }
        return ordered
    }

    private fun serializeReport33Headers(headers: List<Report33HeaderConfig>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(headers.map { h ->
            val map = linkedMapOf<String, JsonVal>(
                "id" to JsonVal.Str(h.id),
                "label" to JsonVal.Str(h.label),
                "visible" to JsonVal.Bool(h.visible),
                "widthDp" to JsonVal.Num(h.widthDp.toString()),
                "align" to JsonVal.Str(h.align),
                "format" to JsonVal.Str(h.format.raw),
                "deleted" to JsonVal.Bool(h.deleted),
                "defaultValue" to JsonVal.Str(h.defaultValue),
                "required" to JsonVal.Bool(h.required),
                "allowedMode" to JsonVal.Str(h.allowedMode.raw),
                "minLength" to JsonVal.Num(h.minLength.toString()),
                "maxLength" to JsonVal.Num(h.maxLength.toString()),
                "customRegex" to JsonVal.Str(h.customRegex),
                "customErrorMsg" to JsonVal.Str(h.customErrorMsg),
                "overrideExpr" to JsonVal.Str(h.overrideExpr),
                "inputType" to JsonVal.Str(h.inputType.raw),
                "minNumber" to JsonVal.Str(h.minNumber),
                "maxNumber" to JsonVal.Str(h.maxNumber),
                "options" to JsonVal.Arr(ArrayList(h.options.map { JsonVal.Str(it) }))
            )
            if (h.conditionalRules.isNotEmpty()) {
                map["conditionalSpec"] = serializeConditionalTokenSpec(
                    ConditionalTokenSpec(branches = h.conditionalRules)
                )
            }
            JsonVal.Obj(map)
        }))

    private fun parseRegisterHeaders(
        arr: JsonVal.Arr?,
        defaults: List<RegisterHeaderConfig>
    ): List<RegisterHeaderConfig> {
        val base = defaults.ifEmpty { DefaultConfig.defaultRegisterHeaders() }
        if (arr == null || arr.items.isEmpty()) return base
        val parsed = arr.items.mapNotNull { item ->
            val obj = item.asObj() ?: return@mapNotNull null
            val id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            RegisterHeaderConfig(
                id = id,
                label = obj.entries["label"]?.asStr().orEmpty(),
                visible = obj.entries["visible"]?.asBool() ?: true,
                groupLabel = obj.entries["groupLabel"]?.asStr().orEmpty(),
                subLabels = parseStringMap(obj.entries["subLabels"]?.asObj()),
                widthDp = obj.entries["widthDp"]?.asInt()?.coerceAtLeast(0) ?: 0,
                align = obj.entries["align"]?.asStr()?.takeIf { it.isNotBlank() } ?: "center",
                format = TokenFormat.fromRaw(obj.entries["format"]?.asStr() ?: "hhmm"),
                deleted = obj.entries["deleted"]?.asBool() ?: false,
                staticOverride = obj.entries["staticOverride"]?.asStr().orEmpty(),
                required = obj.entries["required"]?.asBool() ?: false,
                customErrorMsg = obj.entries["customErrorMsg"]?.asStr().orEmpty(),
                inputType = ManualInputType.fromRaw(obj.entries["inputType"]?.asStr()),
                minNumber = obj.entries["minNumber"]?.asStr().orEmpty(),
                maxNumber = obj.entries["maxNumber"]?.asStr().orEmpty(),
                minLength = obj.entries["minLength"]?.asInt()?.coerceAtLeast(0) ?: 0,
                maxLength = obj.entries["maxLength"]?.asInt()?.coerceAtLeast(0) ?: 0,
                options = obj.entries["options"]?.asArr()?.items?.mapNotNull { it.asStr() }.orEmpty(),
                customRegex = obj.entries["customRegex"]?.asStr().orEmpty(),
                conditionalRules = parseConditionalTokenSpec(obj.entries["conditionalSpec"]?.asObj())?.branches.orEmpty()
            )
        }
        if (parsed.isEmpty()) return base
        val byId = parsed.associateBy { it.id }
        val ordered = parsed.filter { p -> base.any { it.id == p.id } }.toMutableList()
        for (d in base) {
            if (!byId.containsKey(d.id)) ordered.add(d)
        }
        return ordered
    }

    private fun serializeRegisterHeaders(headers: List<RegisterHeaderConfig>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(headers.map { h ->
            val map = linkedMapOf<String, JsonVal>(
                "id" to JsonVal.Str(h.id),
                "label" to JsonVal.Str(h.label),
                "visible" to JsonVal.Bool(h.visible),
                "groupLabel" to JsonVal.Str(h.groupLabel),
                "subLabels" to serializeStringMap(h.subLabels),
                "widthDp" to JsonVal.Num(h.widthDp.toString()),
                "align" to JsonVal.Str(h.align),
                "format" to JsonVal.Str(h.format.raw),
                "deleted" to JsonVal.Bool(h.deleted),
                "staticOverride" to JsonVal.Str(h.staticOverride),
                "required" to JsonVal.Bool(h.required),
                "customErrorMsg" to JsonVal.Str(h.customErrorMsg),
                "inputType" to JsonVal.Str(h.inputType.raw),
                "minNumber" to JsonVal.Str(h.minNumber),
                "maxNumber" to JsonVal.Str(h.maxNumber),
                "minLength" to JsonVal.Num(h.minLength.toString()),
                "maxLength" to JsonVal.Num(h.maxLength.toString()),
                "options" to JsonVal.Arr(ArrayList(h.options.map { JsonVal.Str(it) })),
                "customRegex" to JsonVal.Str(h.customRegex)
            )
            if (h.conditionalRules.isNotEmpty()) {
                map["conditionalSpec"] = serializeConditionalTokenSpec(
                    ConditionalTokenSpec(branches = h.conditionalRules)
                )
            }
            JsonVal.Obj(map)
        }))

    private fun parseCustomRegisterColumns(arr: JsonVal.Arr?): List<CustomRegisterColumnConfig> =
        arr?.items?.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val header = obj.entries["header"]?.asStr()?.trim().orEmpty()
            val id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: "regcol-$idx"
            CustomRegisterColumnConfig(
                id = id,
                header = header.ifBlank { "Col ${idx + 1}" },
                groupHeader = obj.entries["groupHeader"]?.asStr().orEmpty(),
                scope = CustomRegScope.fromRaw(obj.entries["scope"]?.asStr()),
                types = parseStringList(obj.entries["types"]?.asArr()),
                subtractTypes = parseStringList(obj.entries["subtractTypes"]?.asArr()),
                operation = CustomRegOp.fromRaw(obj.entries["operation"]?.asStr()),
                format = TokenFormat.fromRaw(obj.entries["format"]?.asStr() ?: "hhmm"),
                staticText = obj.entries["staticText"]?.asStr().orEmpty(),
                visible = obj.entries["visible"]?.asBool() ?: true
            )
        } ?: emptyList()

    private fun serializeCustomRegisterColumns(cols: List<CustomRegisterColumnConfig>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(cols.map { c ->
            JsonVal.Obj(linkedMapOf(
                "id" to JsonVal.Str(c.id),
                "header" to JsonVal.Str(c.header),
                "groupHeader" to JsonVal.Str(c.groupHeader),
                "scope" to JsonVal.Str(c.scope.raw),
                "types" to JsonVal.Arr(ArrayList(c.types.map { JsonVal.Str(it) })),
                "subtractTypes" to JsonVal.Arr(ArrayList(c.subtractTypes.map { JsonVal.Str(it) })),
                "operation" to JsonVal.Str(c.operation.raw),
                "format" to JsonVal.Str(c.format.raw),
                "staticText" to JsonVal.Str(c.staticText),
                "visible" to JsonVal.Bool(c.visible)
            ))
        }))

    private fun parseTableLayout(obj: JsonVal.Obj?, fallback: TableLayoutConfig): TableLayoutConfig {
        if (obj == null) return fallback
        val widthsObj = obj.entries["columnWidths"]?.asObj()
        val widths = LinkedHashMap<String, Int>()
        if (widthsObj != null) {
            for ((k, v) in widthsObj.entries) {
                val n = v.asInt()
                if (n != null && n >= 0) widths[k] = n
            }
        }
        val rowH = obj.entries["rowHeightDp"]?.asInt()?.let {
            if (it <= 0) 0 else it.coerceIn(20, 96)
        } ?: fallback.rowHeightDp
        val fontSp = obj.entries["fontSizeSp"]?.asStr()?.toFloatOrNull()
            ?: (obj.entries["fontSizeSp"] as? JsonVal.Num)?.raw?.toFloatOrNull()
            ?: fallback.fontSizeSp
        val wrap = obj.entries["wrapText"]?.asBool() ?: fallback.wrapText
        val headerH = obj.entries["headerHeightDp"]?.asInt()?.let {
            if (it <= 0) 0 else it.coerceIn(22, 90)
        } ?: fallback.headerHeightDp
        val showBlock = obj.entries["showBlockHeading"]?.asBool() ?: fallback.showBlockHeading
        val showNotes = obj.entries["showNotes"]?.asBool() ?: fallback.showNotes
        val showTotals = obj.entries["showTotalsRow"]?.asBool() ?: fallback.showTotalsRow
        val pdfOrient = obj.entries["pdfOrientation"]?.asStr()?.takeIf { it == "portrait" || it == "landscape" }
            ?: fallback.pdfOrientation
        val pdfMargin = obj.entries["pdfMarginPt"]?.asInt()?.coerceIn(8, 72) ?: fallback.pdfMarginPt
        val pdfFont = obj.entries["pdfFontSizeSp"]?.asStr()?.toFloatOrNull()
            ?: (obj.entries["pdfFontSizeSp"] as? JsonVal.Num)?.raw?.toFloatOrNull()
            ?: fallback.pdfFontSizeSp
        val colOrder = parseStringList(obj.entries["columnOrder"]?.asArr())
        return TableLayoutConfig(
            columnWidths = widths,
            rowHeightDp = rowH,
            fontSizeSp = fontSp.coerceIn(6.5f, 18f),
            wrapText = wrap,
            headerHeightDp = headerH,
            showBlockHeading = showBlock,
            showNotes = showNotes,
            showTotalsRow = showTotals,
            pdfOrientation = pdfOrient,
            pdfMarginPt = pdfMargin,
            pdfFontSizeSp = if (pdfFont <= 0f) 0f else pdfFont.coerceIn(5.5f, 16f),
            columnOrder = colOrder,
            pdfSummaryTitle = obj.entries["pdfSummaryTitle"]?.asStr().orEmpty(),
            pdfSummarySource = obj.entries["pdfSummarySource"]?.asStr().orEmpty(),
            pdfSummaryTemplate = obj.entries["pdfSummaryTemplate"]?.asStr().orEmpty(),
            pdfSummaryFilterField = obj.entries["pdfSummaryFilterField"]?.asStr().orEmpty(),
            pdfSummaryFilterOp = obj.entries["pdfSummaryFilterOp"]?.asStr().orEmpty(),
            pdfSummaryFilterValue = obj.entries["pdfSummaryFilterValue"]?.asStr().orEmpty()
        )
    }

    private fun serializeTableLayout(layout: TableLayoutConfig): JsonVal.Obj {
        val widthsMap = LinkedHashMap<String, JsonVal>()
        for ((k, v) in layout.columnWidths) {
            if (v > 0) widthsMap[k] = JsonVal.Num(v.toString())
        }
        return JsonVal.Obj(linkedMapOf(
            "columnWidths" to JsonVal.Obj(widthsMap),
            "rowHeightDp" to JsonVal.Num(layout.rowHeightDp.toString()),
            "fontSizeSp" to JsonVal.Num(layout.fontSizeSp.toString()),
            "wrapText" to JsonVal.Bool(layout.wrapText),
            "headerHeightDp" to JsonVal.Num(layout.headerHeightDp.toString()),
            "showBlockHeading" to JsonVal.Bool(layout.showBlockHeading),
            "showNotes" to JsonVal.Bool(layout.showNotes),
            "showTotalsRow" to JsonVal.Bool(layout.showTotalsRow),
            "pdfOrientation" to JsonVal.Str(layout.pdfOrientation),
            "pdfMarginPt" to JsonVal.Num(layout.pdfMarginPt.toString()),
            "pdfFontSizeSp" to JsonVal.Num(layout.pdfFontSizeSp.toString()),
            "columnOrder" to JsonVal.Arr(ArrayList(layout.columnOrder.map { JsonVal.Str(it) })),
            "pdfSummaryTitle" to JsonVal.Str(layout.pdfSummaryTitle),
            "pdfSummarySource" to JsonVal.Str(layout.pdfSummarySource),
            "pdfSummaryTemplate" to JsonVal.Str(layout.pdfSummaryTemplate),
            "pdfSummaryFilterField" to JsonVal.Str(layout.pdfSummaryFilterField),
            "pdfSummaryFilterOp" to JsonVal.Str(layout.pdfSummaryFilterOp),
            "pdfSummaryFilterValue" to JsonVal.Str(layout.pdfSummaryFilterValue)
        ))
    }

    private fun parseCustomTokens(arr: JsonVal.Arr?): List<CustomTokenConfig> {
        if (arr == null) return emptyList()
        val knownTokenKeys = setOf("id", "key", "value", "description", "spec", "manualSpec", "conditionalSpec", "scriptSpec")
        val knownSpecKeys = setOf(
            "source", "column", "rowIdentity", "fallbackCb",
            "scope", "types", "pick", "format", "combine", "fallback", "fallbackText",
            "extraSources", "combineSources", "sourcesSeparator",
            "lineTemplate", "selectedCbFilter"
        )
        return arr.items.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val key = obj.entries["key"]?.asStr()?.trim().orEmpty()
            if (key.isEmpty()) return@mapIndexedNotNull null
            val id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: "tok-$idx-$key"
            val specObj = obj.entries["spec"]?.asObj()
            val spec = if (specObj != null) {
                val specExtras = LinkedHashMap<String, String>()
                for ((k, v) in specObj.entries) {
                    if (k !in knownSpecKeys) specExtras[k] = PureJson.stringify(v)
                }
                val types = specObj.entries["types"]?.asArr()?.items
                    ?.mapNotNull { it.asStr()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?: emptyList()
                val extraSources = specObj.entries["extraSources"]?.asArr()?.items?.mapNotNull { esItem ->
                    val esObj = esItem.asObj() ?: return@mapNotNull null
                    val esSrc = esObj.entries["source"]?.asStr()?.trim().orEmpty()
                    if (esSrc.isEmpty()) return@mapNotNull null
                    TokenSourceRef(
                        source = esSrc,
                        column = esObj.entries["column"]?.asStr().orEmpty(),
                        rowIdentity = esObj.entries["rowIdentity"]?.asStr().orEmpty(),
                        fallbackCb = esObj.entries["fallbackCb"]?.asStr().orEmpty(),
                        scope = TokenScope.fromRaw(esObj.entries["scope"]?.asStr()),
                        types = parseStringList(esObj.entries["types"]?.asArr()),
                        pick = TokenPick.fromRaw(esObj.entries["pick"]?.asStr()),
                        format = TokenFormat.fromRaw(esObj.entries["format"]?.asStr())
                    )
                } ?: emptyList()
                TokenSpec(
                    source = specObj.entries["source"]?.asStr().orEmpty(),
                    column = specObj.entries["column"]?.asStr().orEmpty(),
                    rowIdentity = specObj.entries["rowIdentity"]?.asStr().orEmpty(),
                    fallbackCb = specObj.entries["fallbackCb"]?.asStr().orEmpty(),
                    scope = TokenScope.fromRaw(specObj.entries["scope"]?.asStr()),
                    types = types,
                    pick = TokenPick.fromRaw(specObj.entries["pick"]?.asStr()),
                    format = TokenFormat.fromRaw(specObj.entries["format"]?.asStr()),
                    combine = TokenCombine.fromRaw(specObj.entries["combine"]?.asStr()),
                    fallback = TokenFallback.fromRaw(specObj.entries["fallback"]?.asStr()),
                    fallbackText = specObj.entries["fallbackText"]?.asStr().orEmpty(),
                    extraJson = specExtras,
                    extraSources = extraSources,
                    combineSources = specObj.entries["combineSources"]?.asStr()?.ifBlank { "fallback" } ?: "fallback",
                    sourcesSeparator = specObj.entries["sourcesSeparator"]?.asStr() ?: ", ",
                    lineTemplate = specObj.entries["lineTemplate"]?.asStr().orEmpty(),
                    selectedCbFilter = parseStringList(specObj.entries["selectedCbFilter"]?.asArr())
                )
            } else {
                null
            }
            val manualSpec = parseManualTokenSpec(obj.entries["manualSpec"]?.asObj())
            val conditionalSpec = parseConditionalTokenSpec(obj.entries["conditionalSpec"]?.asObj())
            val scriptSpec = parseScriptTokenSpec(obj.entries["scriptSpec"]?.asObj())
            val tokenExtras = LinkedHashMap<String, String>()
            for ((k, v) in obj.entries) {
                if (k !in knownTokenKeys) tokenExtras[k] = PureJson.stringify(v)
            }
            CustomTokenConfig(
                id = id,
                key = key,
                value = obj.entries["value"]?.asStr().orEmpty(),
                description = obj.entries["description"]?.asStr().orEmpty(),
                spec = spec,
                extraJson = tokenExtras,
                manualSpec = manualSpec,
                conditionalSpec = conditionalSpec,
                scriptSpec = scriptSpec
            )
        }
    }

    private fun parseScriptTokenSpec(obj: JsonVal.Obj?): ScriptTokenSpec? {
        if (obj == null) return null
        return ScriptTokenSpec(
            code = obj.entries["code"]?.asStr().orEmpty(),
            params = parseStringList(obj.entries["params"]?.asArr()),
            selectedSources = parseStringList(obj.entries["selectedSources"]?.asArr()),
            maxSteps = (obj.entries["maxSteps"]?.asInt() ?: 50_000).coerceIn(100, 200_000),
            testArgs = parseStringList(obj.entries["testArgs"]?.asArr())
        )
    }

    private fun serializeScriptTokenSpec(s: ScriptTokenSpec): JsonVal.Obj = JsonVal.Obj(linkedMapOf(
        "code" to JsonVal.Str(s.code),
        "params" to JsonVal.Arr(ArrayList(s.params.map { JsonVal.Str(it) })),
        "selectedSources" to JsonVal.Arr(ArrayList(s.selectedSources.map { JsonVal.Str(it) })),
        "maxSteps" to JsonVal.Num(s.maxSteps.toString()),
        "testArgs" to JsonVal.Arr(ArrayList(s.testArgs.map { JsonVal.Str(it) }))
    ))

    private fun parseManualTokenSpec(obj: JsonVal.Obj?): ManualTokenSpec? {
        if (obj == null) return null
        return ManualTokenSpec(
            inputType = ManualInputType.fromRaw(obj.entries["inputType"]?.asStr()),
            required = obj.entries["required"]?.asBool() ?: false,
            minLength = obj.entries["minLength"]?.asInt()?.coerceAtLeast(0) ?: 0,
            maxLength = obj.entries["maxLength"]?.asInt()?.coerceAtLeast(0) ?: 0,
            minNumber = obj.entries["minNumber"]?.asStr().orEmpty(),
            maxNumber = obj.entries["maxNumber"]?.asStr().orEmpty(),
            options = parseStringList(obj.entries["options"]?.asArr()),
            customRegex = obj.entries["customRegex"]?.asStr().orEmpty(),
            defaultValue = obj.entries["defaultValue"]?.asStr().orEmpty(),
            helperHint = obj.entries["helperHint"]?.asStr().orEmpty(),
            customErrorMsg = obj.entries["customErrorMsg"]?.asStr().orEmpty(),
            unit = obj.entries["unit"]?.asStr().orEmpty()
        )
    }

    private fun serializeManualTokenSpec(s: ManualTokenSpec): JsonVal.Obj =
        JsonVal.Obj(linkedMapOf(
            "inputType" to JsonVal.Str(s.inputType.raw),
            "required" to JsonVal.Bool(s.required),
            "minLength" to JsonVal.Num(s.minLength.toString()),
            "maxLength" to JsonVal.Num(s.maxLength.toString()),
            "minNumber" to JsonVal.Str(s.minNumber),
            "maxNumber" to JsonVal.Str(s.maxNumber),
            "options" to JsonVal.Arr(ArrayList(s.options.map { JsonVal.Str(it) })),
            "customRegex" to JsonVal.Str(s.customRegex),
            "defaultValue" to JsonVal.Str(s.defaultValue),
            "helperHint" to JsonVal.Str(s.helperHint),
            "customErrorMsg" to JsonVal.Str(s.customErrorMsg),
            "unit" to JsonVal.Str(s.unit)
        ))

    private fun parseConditionalTokenSpec(obj: JsonVal.Obj?): ConditionalTokenSpec? {
        if (obj == null) return null
        val branches = obj.entries["branches"]?.asArr()?.items?.mapNotNull { bItem ->
            val bObj = bItem.asObj() ?: return@mapNotNull null
            val clauses = bObj.entries["clauses"]?.asArr()?.items?.mapNotNull { cItem ->
                val cObj = cItem.asObj() ?: return@mapNotNull null
                TokenConditionClause(
                    source = cObj.entries["source"]?.asStr().orEmpty().ifBlank { "REPORT33" },
                    column = cObj.entries["column"]?.asStr().orEmpty(),
                    rowIdentity = cObj.entries["rowIdentity"]?.asStr().orEmpty(),
                    fallbackCb = cObj.entries["fallbackCb"]?.asStr().orEmpty(),
                    customTabId = cObj.entries["customTabId"]?.asStr().orEmpty(),
                    types = parseStringList(cObj.entries["types"]?.asArr()),
                    op = cObj.entries["op"]?.asStr().orEmpty().ifBlank { "not_empty" },
                    compareValue = cObj.entries["compareValue"]?.asStr().orEmpty(),
                    compareSource = cObj.entries["compareSource"]?.asStr().orEmpty(),
                    compareColumn = cObj.entries["compareColumn"]?.asStr().orEmpty(),
                    compareRowIdentity = cObj.entries["compareRowIdentity"]?.asStr().orEmpty(),
                    compareFallbackCb = cObj.entries["compareFallbackCb"]?.asStr().orEmpty(),
                    compareCustomTabId = cObj.entries["compareCustomTabId"]?.asStr().orEmpty()
                )
            } ?: emptyList()
            ConditionalTokenBranch(
                name = bObj.entries["name"]?.asStr().orEmpty(),
                join = HighlightJoin.fromRaw(bObj.entries["join"]?.asStr()),
                clauses = clauses,
                resultValue = bObj.entries["resultValue"]?.asStr().orEmpty(),
                resultSource = bObj.entries["resultSource"]?.asStr().orEmpty(),
                resultColumn = bObj.entries["resultColumn"]?.asStr().orEmpty(),
                resultRowIdentity = bObj.entries["resultRowIdentity"]?.asStr().orEmpty(),
                resultFallbackCb = bObj.entries["resultFallbackCb"]?.asStr().orEmpty(),
                resultCustomTabId = bObj.entries["resultCustomTabId"]?.asStr().orEmpty()
            )
        } ?: emptyList()
        return ConditionalTokenSpec(
            branches = branches,
            elseValue = obj.entries["elseValue"]?.asStr().orEmpty(),
            elseSource = obj.entries["elseSource"]?.asStr().orEmpty(),
            elseColumn = obj.entries["elseColumn"]?.asStr().orEmpty(),
            elseRowIdentity = obj.entries["elseRowIdentity"]?.asStr().orEmpty(),
            elseFallbackCb = obj.entries["elseFallbackCb"]?.asStr().orEmpty(),
            elseCustomTabId = obj.entries["elseCustomTabId"]?.asStr().orEmpty()
        )
    }

    private fun serializeConditionalTokenSpec(s: ConditionalTokenSpec): JsonVal.Obj =
        JsonVal.Obj(linkedMapOf(
            "branches" to JsonVal.Arr(ArrayList(s.branches.map { b ->
                JsonVal.Obj(linkedMapOf(
                    "name" to JsonVal.Str(b.name),
                    "join" to JsonVal.Str(b.join.raw),
                    "clauses" to JsonVal.Arr(ArrayList(b.clauses.map { c ->
                        JsonVal.Obj(linkedMapOf(
                            "source" to JsonVal.Str(c.source),
                            "column" to JsonVal.Str(c.column),
                            "rowIdentity" to JsonVal.Str(c.rowIdentity),
                            "fallbackCb" to JsonVal.Str(c.fallbackCb),
                            "customTabId" to JsonVal.Str(c.customTabId),
                            "types" to JsonVal.Arr(ArrayList(c.types.map { JsonVal.Str(it) })),
                            "op" to JsonVal.Str(c.op),
                            "compareValue" to JsonVal.Str(c.compareValue),
                            "compareSource" to JsonVal.Str(c.compareSource),
                            "compareColumn" to JsonVal.Str(c.compareColumn),
                            "compareRowIdentity" to JsonVal.Str(c.compareRowIdentity),
                            "compareFallbackCb" to JsonVal.Str(c.compareFallbackCb),
                            "compareCustomTabId" to JsonVal.Str(c.compareCustomTabId)
                        ))
                    })),
                    "resultValue" to JsonVal.Str(b.resultValue),
                    "resultSource" to JsonVal.Str(b.resultSource),
                    "resultColumn" to JsonVal.Str(b.resultColumn),
                    "resultRowIdentity" to JsonVal.Str(b.resultRowIdentity),
                    "resultFallbackCb" to JsonVal.Str(b.resultFallbackCb),
                    "resultCustomTabId" to JsonVal.Str(b.resultCustomTabId)
                ))
            })),
            "elseValue" to JsonVal.Str(s.elseValue),
            "elseSource" to JsonVal.Str(s.elseSource),
            "elseColumn" to JsonVal.Str(s.elseColumn),
            "elseRowIdentity" to JsonVal.Str(s.elseRowIdentity),
            "elseFallbackCb" to JsonVal.Str(s.elseFallbackCb),
            "elseCustomTabId" to JsonVal.Str(s.elseCustomTabId)
        ))

    private fun serializeCustomTokens(tokens: List<CustomTokenConfig>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(tokens.map { t ->
            val map = LinkedHashMap<String, JsonVal>()
            map["id"] = JsonVal.Str(t.id)
            map["key"] = JsonVal.Str(t.key)
            map["value"] = JsonVal.Str(t.value)
            map["description"] = JsonVal.Str(t.description)
            if (t.spec != null) {
                val s = t.spec
                val specMap = LinkedHashMap<String, JsonVal>()
                specMap["source"] = JsonVal.Str(s.source)
                specMap["column"] = JsonVal.Str(s.column)
                specMap["rowIdentity"] = JsonVal.Str(s.rowIdentity)
                specMap["fallbackCb"] = JsonVal.Str(s.fallbackCb)
                specMap["scope"] = JsonVal.Str(s.scope.raw)
                specMap["types"] = JsonVal.Arr(ArrayList(s.types.map { JsonVal.Str(it) }))
                specMap["pick"] = JsonVal.Str(s.pick.raw)
                specMap["format"] = JsonVal.Str(s.format.raw)
                specMap["combine"] = JsonVal.Str(s.combine.raw)
                specMap["fallback"] = JsonVal.Str(s.fallback.raw)
                specMap["fallbackText"] = JsonVal.Str(s.fallbackText)
                if (s.lineTemplate.isNotEmpty()) specMap["lineTemplate"] = JsonVal.Str(s.lineTemplate)
                if (s.selectedCbFilter.isNotEmpty()) {
                    specMap["selectedCbFilter"] = JsonVal.Arr(ArrayList(s.selectedCbFilter.map { JsonVal.Str(it) }))
                }
                if (s.extraSources.isNotEmpty()) {
                    specMap["combineSources"] = JsonVal.Str(s.combineSources)
                    specMap["sourcesSeparator"] = JsonVal.Str(s.sourcesSeparator)
                    specMap["extraSources"] = JsonVal.Arr(ArrayList(s.extraSources.map { ref ->
                        JsonVal.Obj(linkedMapOf(
                            "source" to JsonVal.Str(ref.source),
                            "column" to JsonVal.Str(ref.column),
                            "rowIdentity" to JsonVal.Str(ref.rowIdentity),
                            "fallbackCb" to JsonVal.Str(ref.fallbackCb),
                            "scope" to JsonVal.Str(ref.scope.raw),
                            "types" to JsonVal.Arr(ArrayList(ref.types.map { JsonVal.Str(it) })),
                            "pick" to JsonVal.Str(ref.pick.raw),
                            "format" to JsonVal.Str(ref.format.raw)
                        ))
                    }))
                }
                for ((k, rawVal) in s.extraJson) {
                    try {
                        specMap[k] = PureJson.parse(rawVal)
                    } catch (_: Exception) {
                        // ignore corrupt extra fragment
                    }
                }
                map["spec"] = JsonVal.Obj(specMap)
            }
            if (t.manualSpec != null) {
                map["manualSpec"] = serializeManualTokenSpec(t.manualSpec)
            }
            if (t.conditionalSpec != null) {
                map["conditionalSpec"] = serializeConditionalTokenSpec(t.conditionalSpec)
            }
            if (t.scriptSpec != null) {
                map["scriptSpec"] = serializeScriptTokenSpec(t.scriptSpec)
            }
            for ((k, rawVal) in t.extraJson) {
                try {
                    map[k] = PureJson.parse(rawVal)
                } catch (_: Exception) {
                    // ignore corrupt extra fragment
                }
            }
            JsonVal.Obj(map)
        }))

    private fun serializeDropdown(list: List<DropdownOptionItem>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(list.map { item ->
            JsonVal.Obj(linkedMapOf(
                "code" to JsonVal.Str(item.code),
                "fullForm" to JsonVal.Str(item.fullForm)
            ))
        }))

    private fun mergeRule(existing: JsonVal.Obj?, rule: ColumnRuleConfig): JsonVal.Obj {
        val map = LinkedHashMap<String, JsonVal>(existing?.entries ?: emptyMap())
        map["key"] = JsonVal.Str(rule.key.key)
        map["label"] = JsonVal.Str(rule.label)
        map["required"] = JsonVal.Bool(rule.required)
        map["allowedMode"] = JsonVal.Str(rule.allowedMode.raw)
        map["minLength"] = JsonVal.Num(rule.minLength.toString())
        map["maxLength"] = JsonVal.Num(rule.maxLength.toString())
        map["customRegex"] = JsonVal.Str(rule.customRegex)
        map["checkOutsideDropdown"] = JsonVal.Bool(rule.checkOutsideDropdown)
        map["customErrorMsg"] = JsonVal.Str(rule.customErrorMsg)
        map["disableManualEntry"] = JsonVal.Bool(rule.disableManualEntry)
        map["inputType"] = JsonVal.Str(rule.inputType.raw)
        map["minNumber"] = JsonVal.Str(rule.minNumber)
        map["maxNumber"] = JsonVal.Str(rule.maxNumber)
        map["options"] = JsonVal.Arr(ArrayList(rule.options.map { JsonVal.Str(it) }))
        map["requiredWithColumns"] = JsonVal.Arr(ArrayList(rule.requiredWithColumns.map { JsonVal.Str(it) }))
        map["requiredWhenValues"] = JsonVal.Arr(ArrayList(rule.requiredWhenValues.map { JsonVal.Str(it) }))
        return JsonVal.Obj(map)
    }

    private fun parseStringMap(obj: JsonVal.Obj?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for ((k, v) in obj.entries) {
            val s = v.asStr() ?: continue
            out[k] = s
        }
        return out
    }

    private fun serializeStringMap(map: Map<String, String>): JsonVal.Obj {
        val out = LinkedHashMap<String, JsonVal>()
        for ((k, v) in map) {
            if (v.isNotEmpty()) out[k] = JsonVal.Str(v)
        }
        return JsonVal.Obj(out)
    }

    private fun parseReport33CustomCells(obj: JsonVal.Obj?): Map<String, Map<String, String>> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, Map<String, String>>()
        for ((cb, v) in obj.entries) {
            val inner = parseStringMap(v.asObj())
            if (inner.isNotEmpty()) out[cb] = inner
        }
        return out
    }

    private fun serializeReport33CustomCells(cells: Map<String, Map<String, String>>): JsonVal.Obj {
        val out = LinkedHashMap<String, JsonVal>()
        for ((cb, inner) in cells) {
            val cleaned = inner.filterValues { it.isNotEmpty() }
            if (cleaned.isNotEmpty()) out[cb] = serializeStringMap(cleaned)
        }
        return JsonVal.Obj(out)
    }

    private fun mergeReport33CustomCells(
        existing: JsonVal.Obj?,
        cells: Map<String, Map<String, String>>
    ): JsonVal.Obj {
        val out = LinkedHashMap<String, JsonVal>(existing?.entries ?: emptyMap())
        for ((cb, inner) in cells) {
            val cleaned = inner.filterValues { it.isNotEmpty() }
            if (cleaned.isEmpty()) {
                if (out[cb]?.asObj() != null) out.remove(cb)
            } else {
                out[cb] = serializeStringMap(cleaned)
            }
        }
        return JsonVal.Obj(out)
    }

    private fun parseExtraColumns(arr: JsonVal.Arr?): List<ExtraColumnConfig> =
        arr?.items?.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: "xcol-$idx"
            val label = obj.entries["label"]?.asStr()?.trim().orEmpty().ifBlank { "Extra ${idx + 1}" }
            val kind = ExtraColKind.fromRaw(obj.entries["kind"]?.asStr())
            val options = parseStringList(obj.entries["options"]?.asArr())
            val calcObj = obj.entries["calc"]?.asObj()
            val calc = if (calcObj != null) {
                ExtraColCalcSpec(
                    colA = calcObj.entries["colA"]?.asStr().orEmpty(),
                    op = CalcOp.fromRaw(calcObj.entries["op"]?.asStr()),
                    operandBMode = CalcOperandMode.fromRaw(calcObj.entries["operandBMode"]?.asStr()),
                    colB = calcObj.entries["colB"]?.asStr().orEmpty(),
                    fixedB = calcObj.entries["fixedB"]?.asStr().orEmpty(),
                    tokenKeyB = calcObj.entries["tokenKeyB"]?.asStr().orEmpty(),
                    separator = calcObj.entries["separator"]?.asStr() ?: " "
                )
            } else {
                null
            }
            ExtraColumnConfig(
                id = id,
                label = label,
                kind = kind,
                options = options,
                calc = calc,
                visible = obj.entries["visible"]?.asBool() ?: true,
                inputType = ManualInputType.fromRaw(obj.entries["inputType"]?.asStr()),
                required = obj.entries["required"]?.asBool() ?: false,
                minLength = obj.entries["minLength"]?.asInt()?.coerceAtLeast(0) ?: 0,
                maxLength = obj.entries["maxLength"]?.asInt()?.coerceAtLeast(0) ?: 0,
                minNumber = obj.entries["minNumber"]?.asStr().orEmpty(),
                maxNumber = obj.entries["maxNumber"]?.asStr().orEmpty(),
                customRegex = obj.entries["customRegex"]?.asStr().orEmpty(),
                customErrorMsg = obj.entries["customErrorMsg"]?.asStr().orEmpty(),
                defaultValue = obj.entries["defaultValue"]?.asStr().orEmpty(),
                conditionalRules = parseConditionalTokenSpec(obj.entries["conditionalSpec"]?.asObj())?.branches.orEmpty()
            )
        } ?: emptyList()

    private fun serializeExtraColumns(cols: List<ExtraColumnConfig>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(cols.map { c ->
            val map = LinkedHashMap<String, JsonVal>()
            map["id"] = JsonVal.Str(c.id)
            map["label"] = JsonVal.Str(c.label)
            map["kind"] = JsonVal.Str(c.kind.raw)
            map["options"] = JsonVal.Arr(ArrayList(c.options.map { JsonVal.Str(it) }))
            map["visible"] = JsonVal.Bool(c.visible)
            map["inputType"] = JsonVal.Str(c.inputType.raw)
            map["required"] = JsonVal.Bool(c.required)
            map["minLength"] = JsonVal.Num(c.minLength.toString())
            map["maxLength"] = JsonVal.Num(c.maxLength.toString())
            map["minNumber"] = JsonVal.Str(c.minNumber)
            map["maxNumber"] = JsonVal.Str(c.maxNumber)
            map["customRegex"] = JsonVal.Str(c.customRegex)
            map["customErrorMsg"] = JsonVal.Str(c.customErrorMsg)
            map["defaultValue"] = JsonVal.Str(c.defaultValue)
            if (c.conditionalRules.isNotEmpty()) {
                map["conditionalSpec"] = serializeConditionalTokenSpec(
                    ConditionalTokenSpec(branches = c.conditionalRules)
                )
            }
            if (c.calc != null) {
                map["calc"] = JsonVal.Obj(linkedMapOf(
                    "colA" to JsonVal.Str(c.calc.colA),
                    "op" to JsonVal.Str(c.calc.op.raw),
                    "operandBMode" to JsonVal.Str(c.calc.operandBMode.raw),
                    "colB" to JsonVal.Str(c.calc.colB),
                    "fixedB" to JsonVal.Str(c.calc.fixedB),
                    "tokenKeyB" to JsonVal.Str(c.calc.tokenKeyB),
                    "separator" to JsonVal.Str(c.calc.separator)
                ))
            }
            JsonVal.Obj(map)
        }))

    private fun parseHighlightRules(arr: JsonVal.Arr?): List<HighlightRuleConfig> =
        arr?.items?.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: "hr-$idx"
            val name = obj.entries["name"]?.asStr()?.trim().orEmpty().ifBlank { "Rule ${idx + 1}" }
            val conds = obj.entries["conditions"]?.asArr()?.items?.mapNotNull { cItem ->
                val cObj = cItem.asObj() ?: return@mapNotNull null
                HighlightCondition(
                    field = cObj.entries["field"]?.asStr().orEmpty(),
                    op = HighlightOp.fromRaw(cObj.entries["op"]?.asStr()),
                    value = cObj.entries["value"]?.asStr().orEmpty()
                )
            } ?: emptyList()
            HighlightRuleConfig(
                id = id,
                name = name,
                enabled = obj.entries["enabled"]?.asBool() ?: true,
                join = HighlightJoin.fromRaw(obj.entries["join"]?.asStr()),
                conditions = conds,
                message = obj.entries["message"]?.asStr().orEmpty(),
                color = HighlightColor.fromRaw(obj.entries["color"]?.asStr()),
                countAsError = obj.entries["countAsError"]?.asBool() ?: false
            )
        } ?: emptyList()

    private fun serializeHighlightRules(rules: List<HighlightRuleConfig>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(rules.map { r ->
            JsonVal.Obj(linkedMapOf(
                "id" to JsonVal.Str(r.id),
                "name" to JsonVal.Str(r.name),
                "enabled" to JsonVal.Bool(r.enabled),
                "join" to JsonVal.Str(r.join.raw),
                "conditions" to JsonVal.Arr(ArrayList(r.conditions.map { c ->
                    JsonVal.Obj(linkedMapOf(
                        "field" to JsonVal.Str(c.field),
                        "op" to JsonVal.Str(c.op.raw),
                        "value" to JsonVal.Str(c.value)
                    ))
                })),
                "message" to JsonVal.Str(r.message),
                "color" to JsonVal.Str(r.color.raw),
                "countAsError" to JsonVal.Bool(r.countAsError)
            ))
        }))

    private fun parseCustomTabs(arr: JsonVal.Arr?): List<CustomTabConfig> {
        if (arr == null) return emptyList()
        val knownKeys = setOf(
            "id", "name", "icon", "defaultRows", "maxRows", "allowAddDelete",
            "columns", "highlightRules", "buttons",
            "exportHeader", "exportItemTemplate", "exportSeparator"
        )
        return arr.items.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val id = obj.entries["id"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: "tab-$idx"
            val name = obj.entries["name"]?.asStr()?.trim().orEmpty().ifBlank { id }
            val extras = LinkedHashMap<String, String>()
            for ((k, v) in obj.entries) {
                if (k !in knownKeys) extras[k] = PureJson.stringify(v)
            }
            val maxR = obj.entries["maxRows"]?.asInt()?.coerceIn(1, 300) ?: 50
            val defR = obj.entries["defaultRows"]?.asInt()?.coerceIn(1, maxR) ?: minOf(8, maxR)
            CustomTabConfig(
                id = id,
                name = name,
                icon = CustomTabIcon.fromRaw(obj.entries["icon"]?.asStr()),
                defaultRows = defR,
                maxRows = maxR,
                allowAddDelete = obj.entries["allowAddDelete"]?.asBool() ?: true,
                columns = parseExtraColumns(obj.entries["columns"]?.asArr()),
                highlightRules = parseHighlightRules(obj.entries["highlightRules"]?.asArr()),
                buttons = parseCustomTabButtons(obj.entries["buttons"]?.asArr()),
                extraJson = extras,
                exportHeader = obj.entries["exportHeader"]?.asStr().orEmpty(),
                exportItemTemplate = obj.entries["exportItemTemplate"]?.asStr().orEmpty(),
                exportSeparator = obj.entries["exportSeparator"]?.asStr() ?: "\\n"
            )
        }
    }

    private fun serializeCustomTabs(tabs: List<CustomTabConfig>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(tabs.map { t ->
            val map = LinkedHashMap<String, JsonVal>()
            map["id"] = JsonVal.Str(t.id)
            map["name"] = JsonVal.Str(t.name)
            map["icon"] = JsonVal.Str(t.icon.raw)
            map["defaultRows"] = JsonVal.Num(t.defaultRows.toString())
            map["maxRows"] = JsonVal.Num(t.maxRows.toString())
            map["allowAddDelete"] = JsonVal.Bool(t.allowAddDelete)
            map["columns"] = serializeExtraColumns(t.columns)
            map["highlightRules"] = serializeHighlightRules(t.highlightRules)
            map["buttons"] = serializeCustomTabButtons(t.buttons)
            if (t.exportHeader.isNotEmpty()) map["exportHeader"] = JsonVal.Str(t.exportHeader)
            if (t.exportItemTemplate.isNotEmpty()) map["exportItemTemplate"] = JsonVal.Str(t.exportItemTemplate)
            map["exportSeparator"] = JsonVal.Str(t.exportSeparator)
            for ((k, rawVal) in t.extraJson) {
                try {
                    map[k] = PureJson.parse(rawVal)
                } catch (_: Exception) {
                    // ignore corrupt extra fragment
                }
            }
            JsonVal.Obj(map)
        }))

    private fun parseCustomTabButtons(arr: JsonVal.Arr?): List<CustomTabButtonConfig> =
        arr?.items?.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: "btn-$idx"
            val label = obj.entries["label"]?.asStr()?.trim().orEmpty().ifBlank { "Button ${idx + 1}" }
            CustomTabButtonConfig(
                id = id,
                label = label,
                color = CustomTabButtonColor.fromRaw(obj.entries["color"]?.asStr()),
                action = CustomTabActionType.fromRaw(obj.entries["action"]?.asStr()),
                targetColumnId = obj.entries["targetColumnId"]?.asStr().orEmpty(),
                fillValue = obj.entries["fillValue"]?.asStr().orEmpty(),
                targetTabId = obj.entries["targetTabId"]?.asStr().orEmpty()
            )
        } ?: emptyList()

    private fun serializeCustomTabButtons(buttons: List<CustomTabButtonConfig>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(buttons.map { b ->
            JsonVal.Obj(linkedMapOf(
                "id" to JsonVal.Str(b.id),
                "label" to JsonVal.Str(b.label),
                "color" to JsonVal.Str(b.color.raw),
                "action" to JsonVal.Str(b.action.raw),
                "targetColumnId" to JsonVal.Str(b.targetColumnId),
                "fillValue" to JsonVal.Str(b.fillValue),
                "targetTabId" to JsonVal.Str(b.targetTabId)
            ))
        }))

    private fun parseCustomTabData(obj: JsonVal.Obj?): Map<String, List<CustomTabRow>> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, List<CustomTabRow>>()
        for ((tabId, v) in obj.entries) {
            val tabObj = v.asObj() ?: continue
            val rowsArr = tabObj.entries["rows"]?.asArr() ?: continue
            val rows = rowsArr.items.mapIndexedNotNull { idx, rItem ->
                val rObj = rItem.asObj() ?: return@mapIndexedNotNull null
                val rId = rObj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: "${tabId}_row_${idx + 1}"
                CustomTabRow(
                    id = rId,
                    cells = parseStringMap(rObj.entries["cells"]?.asObj())
                )
            }
            if (rows.isNotEmpty()) out[tabId] = rows
        }
        return out
    }

    private fun mergeCustomTabData(
        existing: JsonVal.Obj?,
        data: Map<String, List<CustomTabRow>>
    ): JsonVal.Obj {
        val out = LinkedHashMap<String, JsonVal>(existing?.entries ?: emptyMap())
        for ((tabId, rows) in data) {
            val inner = LinkedHashMap<String, JsonVal>(out[tabId]?.asObj()?.entries ?: emptyMap())
            if (rows.isEmpty()) {
                inner.remove("rows")
                if (inner.isEmpty()) out.remove(tabId) else out[tabId] = JsonVal.Obj(inner)
            } else {
                inner["rows"] = JsonVal.Arr(ArrayList(rows.map { r ->
                    JsonVal.Obj(linkedMapOf(
                        "id" to JsonVal.Str(r.id),
                        "cells" to serializeStringMap(r.cells)
                    ))
                }))
                out[tabId] = JsonVal.Obj(inner)
            }
        }
        return JsonVal.Obj(out)
    }
}
