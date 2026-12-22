package com.example.core.engine

import com.example.core.config.DefaultConfig
import com.example.core.model.BackupPayload
import com.example.core.model.BackupPreview
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.DropdownOptionItem
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.HistoryEntry
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenCombine
import com.example.core.model.TokenFallback
import com.example.core.model.TokenFormat
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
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
            config = parsedConfig.copy(feeders = feeders),
            history = history,
            askSaveHistory = askSaveHistory,
            preservedRawJson = preservedRaw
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

        if (!root.containsKey("customTabData")) {
            root["customTabData"] = JsonVal.Obj(LinkedHashMap())
        }
        if (!root.containsKey("report33CustomCells")) {
            root["report33CustomCells"] = JsonVal.Obj(LinkedHashMap())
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
                jackBusCb = obj.entries["jackBusCb"]?.asStr().orEmpty()
            )
        }

    private fun serializeEvents(events: List<EventRow>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(events.map { ev ->
            JsonVal.Obj(linkedMapOf(
                "id" to JsonVal.Str(ev.id),
                "cbNo" to JsonVal.Str(ev.cbNo),
                "se" to JsonVal.Str(ev.se),
                "flag" to JsonVal.Str(ev.flag),
                "tak" to JsonVal.Str(ev.tak),
                "type" to JsonVal.Str(ev.type),
                "side" to JsonVal.Str(ev.side),
                "jackBusCb" to JsonVal.Str(ev.jackBusCb)
            ))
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
                isJackBus = obj.entries["isJackBus"]?.asStr().orEmpty()
            )
        }

    private fun serializeFeeders(feeders: List<FeederRow>): JsonVal.Arr =
        JsonVal.Arr(ArrayList(feeders.map { fd ->
            JsonVal.Obj(linkedMapOf(
                "id" to JsonVal.Str(fd.id),
                "cbNo" to JsonVal.Str(fd.cbNo),
                "kv" to JsonVal.Str(fd.kv),
                "name" to JsonVal.Str(fd.name),
                "hideIn33kV" to JsonVal.Str(fd.hideIn33kV),
                "isJackBus" to JsonVal.Str(fd.isJackBus)
            ))
        }))

    private fun parseHistory(arr: JsonVal.Arr): List<HistoryEntry> =
        arr.items.mapIndexedNotNull { idx, item ->
            val obj = item.asObj() ?: return@mapIndexedNotNull null
            val events = obj.entries["events"]?.asArr()?.let { parseEvents(it) } ?: emptyList()
            val feeders = obj.entries["feeders"]?.asArr()?.let { parseFeeders(it) } ?: emptyList()
            val knownKeys = setOf("id", "date", "savedAt", "mode", "eventCount", "validEventCount", "events", "feeders")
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
                eventCount = obj.entries["eventCount"]?.asInt() ?: events.count { !it.isCompletelyBlank() },
                validEventCount = obj.entries["validEventCount"]?.asInt() ?: 0,
                events = events,
                feeders = feeders,
                extraJson = extras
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
            if (!map.containsKey("customTabData")) {
                map["customTabData"] = JsonVal.Obj(LinkedHashMap())
            }
            if (!map.containsKey("report33CustomCells")) {
                map["report33CustomCells"] = JsonVal.Obj(LinkedHashMap())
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
        return ColumnRuleConfig(
            key = fallback.key,
            label = obj.entries["label"]?.asStr()?.takeIf { it.isNotBlank() } ?: fallback.label,
            required = obj.entries["required"]?.asBool() ?: fallback.required,
            allowedMode = obj.entries["allowedMode"]?.asStr()?.let { ColumnAllowedMode.fromRaw(it) } ?: fallback.allowedMode,
            minLength = obj.entries["minLength"]?.asInt() ?: fallback.minLength,
            maxLength = obj.entries["maxLength"]?.asInt() ?: fallback.maxLength,
            customRegex = obj.entries["customRegex"]?.asStr() ?: fallback.customRegex,
            checkOutsideDropdown = obj.entries["checkOutsideDropdown"]?.asBool() ?: fallback.checkOutsideDropdown,
            customErrorMsg = obj.entries["customErrorMsg"]?.asStr() ?: fallback.customErrorMsg,
            disableManualEntry = obj.entries["disableManualEntry"]?.asBool() ?: fallback.disableManualEntry
        )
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
                separator = rtObj.entries["separator"]?.asStr() ?: defaults.remarksTemplates.separator
            )
        } else {
            defaults.remarksTemplates
        }

        val studioObj = cust.entries["studio"]?.asObj()
        val tplObj = studioObj?.entries?.get("textTemplates")?.asArr()?.items?.firstOrNull()?.asObj()
        val textTpl = if (tplObj != null) {
            TextTemplateConfig(
                id = tplObj.entries["id"]?.asStr() ?: defaults.textTemplate.id,
                name = tplObj.entries["name"]?.asStr() ?: defaults.textTemplate.name,
                source = tplObj.entries["source"]?.asStr() ?: defaults.textTemplate.source,
                headerTemplate = tplObj.entries["headerTemplate"]?.asStr() ?: defaults.textTemplate.headerTemplate,
                itemTemplate = tplObj.entries["itemTemplate"]?.asStr() ?: defaults.textTemplate.itemTemplate,
                skipCondition = tplObj.entries["skipCondition"]?.asStr() ?: defaults.textTemplate.skipCondition,
                itemSeparator = tplObj.entries["itemSeparator"]?.asStr() ?: defaults.textTemplate.itemSeparator,
                footerTemplate = tplObj.entries["footerTemplate"]?.asStr() ?: defaults.textTemplate.footerTemplate
            )
        } else {
            defaults.textTemplate
        }

        val headersArr = studioObj?.entries?.get("report33BuiltInHeaders")?.asArr()
        val headers = if (headersArr != null && headersArr.items.isNotEmpty()) {
            headersArr.items.mapNotNull { item ->
                val obj = item.asObj() ?: return@mapNotNull null
                val id = obj.entries["id"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Report33HeaderConfig(
                    id = id,
                    label = obj.entries["label"]?.asStr().orEmpty(),
                    visible = obj.entries["visible"]?.asBool() ?: true
                )
            }.ifEmpty { defaults.report33Headers }
        } else {
            defaults.report33Headers
        }

        val defaultRows = studioObj?.entries?.get("eventsDefaultRows")?.asInt()?.coerceAtLeast(1) ?: defaults.eventsDefaultRows
        val maxEvents = studioObj?.entries?.get("eventsMaxRows")?.asInt()?.coerceAtLeast(12) ?: defaults.eventsMaxRows
        val maxFeeders = studioObj?.entries?.get("feedersMaxRows")?.asInt()?.coerceAtLeast(1) ?: defaults.feedersMaxRows
        val customTokens = parseCustomTokens(studioObj?.entries?.get("customTokens")?.asArr())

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
            customTokens = customTokens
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
        rulesMap[EventColumnKey.JACK_BUS_CB.key] = mergeRule(existingRules["jackBusCb"]?.asObj(), config.columnRules.jackBusCb)
        cust["columnRules"] = JsonVal.Obj(rulesMap)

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
        if (!rtMap.containsKey("customPlaceholders")) rtMap["customPlaceholders"] = JsonVal.Arr(ArrayList())
        if (!rtMap.containsKey("hiddenPlaceholders")) rtMap["hiddenPlaceholders"] = JsonVal.Arr(ArrayList())
        if (!rtMap.containsKey("customRules")) rtMap["customRules"] = JsonVal.Arr(ArrayList())
        cust["remarksTemplates"] = JsonVal.Obj(rtMap)

        val existingStudio = existing.entries["studio"]?.asObj()?.entries ?: emptyMap()
        val studioMap = LinkedHashMap<String, JsonVal>(existingStudio)
        val existingTemplates = existingStudio["textTemplates"]?.asArr()?.items?.toMutableList() ?: mutableListOf()
        val newTplObj = JsonVal.Obj(linkedMapOf(
            "id" to JsonVal.Str(config.textTemplate.id),
            "name" to JsonVal.Str(config.textTemplate.name),
            "source" to JsonVal.Str(config.textTemplate.source),
            "headerTemplate" to JsonVal.Str(config.textTemplate.headerTemplate),
            "itemTemplate" to JsonVal.Str(config.textTemplate.itemTemplate),
            "skipCondition" to JsonVal.Str(config.textTemplate.skipCondition),
            "itemSeparator" to JsonVal.Str(config.textTemplate.itemSeparator),
            "footerTemplate" to JsonVal.Str(config.textTemplate.footerTemplate)
        ))
        if (existingTemplates.isEmpty()) {
            existingTemplates.add(newTplObj)
        } else {
            existingTemplates[0] = newTplObj
        }
        studioMap["textTemplates"] = JsonVal.Arr(ArrayList(existingTemplates))
        studioMap["eventsDefaultRows"] = JsonVal.Num(config.eventsDefaultRows.toString())
        studioMap["eventsMaxRows"] = JsonVal.Num(config.eventsMaxRows.toString())
        studioMap["feedersMaxRows"] = JsonVal.Num(config.feedersMaxRows.toString())
        studioMap["report33BuiltInHeaders"] = JsonVal.Arr(ArrayList(config.report33Headers.map { h ->
            JsonVal.Obj(linkedMapOf(
                "id" to JsonVal.Str(h.id),
                "label" to JsonVal.Str(h.label),
                "visible" to JsonVal.Bool(h.visible)
            ))
        }))
        studioMap["customTokens"] = serializeCustomTokens(config.customTokens)
        cust["studio"] = JsonVal.Obj(studioMap)

        return JsonVal.Obj(cust)
    }

    private fun parseCustomTokens(arr: JsonVal.Arr?): List<CustomTokenConfig> {
        if (arr == null) return emptyList()
        val knownTokenKeys = setOf("id", "key", "value", "description", "spec")
        val knownSpecKeys = setOf(
            "source", "column", "rowIdentity", "fallbackCb",
            "scope", "types", "pick", "format", "combine", "fallback", "fallbackText"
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
                    extraJson = specExtras
                )
            } else {
                null
            }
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
                extraJson = tokenExtras
            )
        }
    }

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
                for ((k, rawVal) in s.extraJson) {
                    try {
                        specMap[k] = PureJson.parse(rawVal)
                    } catch (_: Exception) {
                        // ignore corrupt extra fragment
                    }
                }
                map["spec"] = JsonVal.Obj(specMap)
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
        return JsonVal.Obj(map)
    }
}
