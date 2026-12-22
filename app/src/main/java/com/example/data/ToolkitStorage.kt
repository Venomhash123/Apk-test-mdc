package com.example.data

import android.content.Context
import com.example.core.config.DefaultConfig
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PersistedToolkitState(
    val mode: String = "E",
    val isDarkTheme: Boolean = true,
    val zoomScale: Float = 1.0f,
    val events: List<EventRow> = DefaultConfig.createEmptyEvents(12),
    val feeders: List<FeederRow> = DefaultConfig.defaultFeeders(),
    val config: ToolkitConfig = DefaultConfig.create()
)

class ToolkitStorage(context: Context) {
    private val stateFile = File(context.applicationContext.filesDir, "toolkit_state_v1.json")
    private val tempFile = File(context.applicationContext.filesDir, "toolkit_state_v1.tmp")

    suspend fun load(): PersistedToolkitState = withContext(Dispatchers.IO) {
        if (!stateFile.exists()) {
            return@withContext PersistedToolkitState()
        }
        try {
            val raw = stateFile.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            if (raw.isBlank()) return@withContext PersistedToolkitState()
            val root = JSONObject(raw)
            val defaults = DefaultConfig.create()

            val modeRaw = root.optString("mode", "E").trim().uppercase()
            val mode = if (modeRaw == "R") "R" else "E"
            val isDark = if (root.has("theme")) {
                root.optString("theme", "dark").lowercase() != "light"
            } else {
                root.optBoolean("isDarkTheme", true)
            }
            val zoom = root.optDouble("zoomScale", 1.0).toFloat().coerceIn(0.8f, 1.4f)

            val config = root.optJSONObject("config")?.let { parseConfig(it, defaults) } ?: defaults
            val feeders = root.optJSONArray("feeders")?.let { parseFeeders(it) }
                ?.takeIf { it.isNotEmpty() } ?: config.feeders
            val loadedEvents = root.optJSONArray("events")?.let { parseEvents(it) }
                ?: DefaultConfig.createEmptyEvents(config.eventsDefaultRows)
            val events = if (loadedEvents.isEmpty()) {
                DefaultConfig.createEmptyEvents(config.eventsDefaultRows)
            } else {
                loadedEvents
            }

            PersistedToolkitState(
                mode = mode,
                isDarkTheme = isDark,
                zoomScale = zoom,
                events = events,
                feeders = feeders,
                config = config.copy(feeders = feeders)
            )
        } catch (_: Exception) {
            PersistedToolkitState()
        }
    }

    suspend fun save(state: PersistedToolkitState) = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject().apply {
                put("version", 1)
                put("mode", if (state.mode == "R") "R" else "E")
                put("theme", if (state.isDarkTheme) "dark" else "light")
                put("zoomScale", state.zoomScale.toDouble())
                put("events", serializeEvents(state.events))
                put("feeders", serializeFeeders(state.feeders))
                put("config", serializeConfig(state.config))
            }
            val bytes = root.toString().toByteArray(Charsets.UTF_8)
            tempFile.writeBytes(bytes)
            if (!tempFile.renameTo(stateFile)) {
                stateFile.writeBytes(bytes)
                tempFile.delete()
            }
        } catch (_: Exception) {
            // Keep app responsive even if disk write fails temporarily
        }
    }

    private fun serializeEvents(events: List<EventRow>): JSONArray = JSONArray().apply {
        for (ev in events) {
            put(JSONObject().apply {
                put("id", ev.id)
                put("cbNo", ev.cbNo)
                put("se", ev.se)
                put("flag", ev.flag)
                put("tak", ev.tak)
                put("type", ev.type)
                put("side", ev.side)
                put("jackBusCb", ev.jackBusCb)
            })
        }
    }

    private fun parseEvents(arr: JSONArray): List<EventRow> = buildList(arr.length()) {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            add(
                EventRow(
                    id = obj.optString("id").ifBlank { DefaultConfig.nextEventId(i) },
                    cbNo = obj.optString("cbNo", ""),
                    se = obj.optString("se", ""),
                    flag = obj.optString("flag", ""),
                    tak = obj.optString("tak", ""),
                    type = obj.optString("type", ""),
                    side = obj.optString("side", ""),
                    jackBusCb = obj.optString("jackBusCb", "")
                )
            )
        }
    }

    private fun serializeFeeders(feeders: List<FeederRow>): JSONArray = JSONArray().apply {
        for (fd in feeders) {
            put(JSONObject().apply {
                put("id", fd.id)
                put("cbNo", fd.cbNo)
                put("kv", fd.kv)
                put("name", fd.name)
                put("hideIn33kV", fd.hideIn33kV)
                put("isJackBus", fd.isJackBus)
            })
        }
    }

    private fun parseFeeders(arr: JSONArray): List<FeederRow> = buildList(arr.length()) {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            add(
                FeederRow(
                    id = obj.optString("id").ifBlank { DefaultConfig.nextFeederId(i) },
                    cbNo = obj.optString("cbNo", ""),
                    kv = obj.optString("kv", ""),
                    name = obj.optString("name", ""),
                    hideIn33kV = obj.optString("hideIn33kV", ""),
                    isJackBus = obj.optString("isJackBus", "")
                )
            )
        }
    }

    private fun serializeDropdownList(list: List<DropdownOptionItem>): JSONArray = JSONArray().apply {
        for (item in list) {
            put(JSONObject().apply {
                put("code", item.code)
                put("fullForm", item.fullForm)
            })
        }
    }

    private fun parseDropdownList(arr: JSONArray?, fallback: List<DropdownOptionItem>): List<DropdownOptionItem> {
        if (arr == null) return fallback
        val list = buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    DropdownOptionItem(
                        code = obj.optString("code", ""),
                        fullForm = obj.optString("fullForm", "")
                    )
                )
            }
        }
        return list.ifEmpty { fallback }
    }

    private fun serializeRule(rule: ColumnRuleConfig): JSONObject = JSONObject().apply {
        put("key", rule.key.key)
        put("label", rule.label)
        put("required", rule.required)
        put("allowedMode", rule.allowedMode.raw)
        put("minLength", rule.minLength)
        put("maxLength", rule.maxLength)
        put("customRegex", rule.customRegex)
        put("checkOutsideDropdown", rule.checkOutsideDropdown)
        put("customErrorMsg", rule.customErrorMsg)
        put("disableManualEntry", rule.disableManualEntry)
    }

    private fun parseRule(obj: JSONObject?, fallback: ColumnRuleConfig): ColumnRuleConfig {
        if (obj == null) return fallback
        return ColumnRuleConfig(
            key = fallback.key,
            label = obj.optString("label", fallback.label).ifBlank { fallback.label },
            required = obj.optBoolean("required", fallback.required),
            allowedMode = if (obj.has("allowedMode")) {
                ColumnAllowedMode.fromRaw(obj.optString("allowedMode", fallback.allowedMode.raw))
            } else {
                fallback.allowedMode
            },
            minLength = obj.optInt("minLength", fallback.minLength),
            maxLength = obj.optInt("maxLength", fallback.maxLength),
            customRegex = obj.optString("customRegex", fallback.customRegex),
            checkOutsideDropdown = obj.optBoolean("checkOutsideDropdown", fallback.checkOutsideDropdown),
            customErrorMsg = obj.optString("customErrorMsg", fallback.customErrorMsg),
            disableManualEntry = obj.optBoolean("disableManualEntry", fallback.disableManualEntry)
        )
    }

    private fun serializeConfig(config: ToolkitConfig): JSONObject = JSONObject().apply {
        put("dropdowns", JSONObject().apply {
            put("flag", serializeDropdownList(config.dropdowns.flag))
            put("type", serializeDropdownList(config.dropdowns.type))
            put("side", serializeDropdownList(config.dropdowns.side))
        })
        put("columnRules", JSONObject().apply {
            put(EventColumnKey.CB_NO.key, serializeRule(config.columnRules.cbNo))
            put(EventColumnKey.SE.key, serializeRule(config.columnRules.se))
            put(EventColumnKey.FLAG.key, serializeRule(config.columnRules.flag))
            put(EventColumnKey.TAK.key, serializeRule(config.columnRules.tak))
            put(EventColumnKey.TYPE.key, serializeRule(config.columnRules.type))
            put(EventColumnKey.SIDE.key, serializeRule(config.columnRules.side))
            put(EventColumnKey.JACK_BUS_CB.key, serializeRule(config.columnRules.jackBusCb))
        })
        put("remarksTemplates", JSONObject().apply {
            put("TR", config.remarksTemplates.tr)
            put("BD", config.remarksTemplates.bd)
            put("TRBD", config.remarksTemplates.trbd)
            put("SD", config.remarksTemplates.sd)
            put("RO", config.remarksTemplates.ro)
            put("OP", config.remarksTemplates.op)
            put("FR", config.remarksTemplates.fr)
            put("trAndBdMerged", config.remarksTemplates.trAndBdMerged)
            put("separator", config.remarksTemplates.separator)
        })
        put("textTemplate", JSONObject().apply {
            put("id", config.textTemplate.id)
            put("name", config.textTemplate.name)
            put("source", config.textTemplate.source)
            put("headerTemplate", config.textTemplate.headerTemplate)
            put("itemTemplate", config.textTemplate.itemTemplate)
            put("skipCondition", config.textTemplate.skipCondition)
            put("itemSeparator", config.textTemplate.itemSeparator)
            put("footerTemplate", config.textTemplate.footerTemplate)
        })
        put("report33Headers", JSONArray().apply {
            for (h in config.report33Headers) {
                put(JSONObject().apply {
                    put("id", h.id)
                    put("label", h.label)
                    put("visible", h.visible)
                })
            }
        })
        put("eventsDefaultRows", config.eventsDefaultRows)
        put("eventsMaxRows", config.eventsMaxRows)
        put("feedersMaxRows", config.feedersMaxRows)
    }

    private fun parseConfig(obj: JSONObject, defaults: ToolkitConfig): ToolkitConfig {
        val dd = obj.optJSONObject("dropdowns")
        val dropdowns = DropdownConfig(
            flag = parseDropdownList(dd?.optJSONArray("flag"), defaults.dropdowns.flag),
            type = parseDropdownList(dd?.optJSONArray("type"), defaults.dropdowns.type),
            side = parseDropdownList(dd?.optJSONArray("side"), defaults.dropdowns.side)
        )
        val cr = obj.optJSONObject("columnRules")
        val rules = ColumnRulesConfig(
            cbNo = parseRule(cr?.optJSONObject("cbNo"), defaults.columnRules.cbNo),
            se = parseRule(cr?.optJSONObject("se"), defaults.columnRules.se),
            flag = parseRule(cr?.optJSONObject("flag"), defaults.columnRules.flag),
            tak = parseRule(cr?.optJSONObject("tak"), defaults.columnRules.tak),
            type = parseRule(cr?.optJSONObject("type"), defaults.columnRules.type),
            side = parseRule(cr?.optJSONObject("side"), defaults.columnRules.side),
            jackBusCb = parseRule(cr?.optJSONObject("jackBusCb"), defaults.columnRules.jackBusCb)
        )
        val rt = obj.optJSONObject("remarksTemplates")
        val remarks = if (rt != null) {
            RemarksTemplateConfig(
                tr = rt.optString("TR", defaults.remarksTemplates.tr),
                bd = rt.optString("BD", defaults.remarksTemplates.bd),
                trbd = rt.optString("TRBD", defaults.remarksTemplates.trbd),
                sd = rt.optString("SD", defaults.remarksTemplates.sd),
                ro = rt.optString("RO", defaults.remarksTemplates.ro),
                op = rt.optString("OP", defaults.remarksTemplates.op),
                fr = rt.optString("FR", defaults.remarksTemplates.fr),
                trAndBdMerged = rt.optString("trAndBdMerged", defaults.remarksTemplates.trAndBdMerged),
                separator = rt.optString("separator", defaults.remarksTemplates.separator)
            )
        } else {
            defaults.remarksTemplates
        }
        val tt = obj.optJSONObject("textTemplate")
        val textTpl = if (tt != null) {
            TextTemplateConfig(
                id = tt.optString("id", defaults.textTemplate.id),
                name = tt.optString("name", defaults.textTemplate.name),
                source = tt.optString("source", defaults.textTemplate.source),
                headerTemplate = tt.optString("headerTemplate", defaults.textTemplate.headerTemplate),
                itemTemplate = tt.optString("itemTemplate", defaults.textTemplate.itemTemplate),
                skipCondition = tt.optString("skipCondition", defaults.textTemplate.skipCondition),
                itemSeparator = tt.optString("itemSeparator", defaults.textTemplate.itemSeparator),
                footerTemplate = tt.optString("footerTemplate", defaults.textTemplate.footerTemplate)
            )
        } else {
            defaults.textTemplate
        }
        val headersArr = obj.optJSONArray("report33Headers")
        val headers = if (headersArr != null && headersArr.length() > 0) {
            buildList(headersArr.length()) {
                for (i in 0 until headersArr.length()) {
                    val h = headersArr.optJSONObject(i) ?: continue
                    add(
                        Report33HeaderConfig(
                            id = h.optString("id", ""),
                            label = h.optString("label", ""),
                            visible = h.optBoolean("visible", true)
                        )
                    )
                }
            }.ifEmpty { defaults.report33Headers }
        } else {
            defaults.report33Headers
        }

        return ToolkitConfig(
            feeders = defaults.feeders,
            dropdowns = dropdowns,
            columnRules = rules,
            remarksTemplates = remarks,
            textTemplate = textTpl,
            report33Headers = headers,
            eventsDefaultRows = obj.optInt("eventsDefaultRows", defaults.eventsDefaultRows).coerceAtLeast(1),
            eventsMaxRows = obj.optInt("eventsMaxRows", defaults.eventsMaxRows).coerceAtLeast(12),
            feedersMaxRows = obj.optInt("feedersMaxRows", defaults.feedersMaxRows).coerceAtLeast(1)
        )
    }
}
