package com.example.core.engine

import com.example.core.model.CustomTokenConfig
import com.example.core.model.ScriptTokenSpec
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong

private const val MAX_CALL_DEPTH = 64

object PythonMiniScriptEngine {
    const val DEFAULT_MAX_STEPS = 50_000
    const val MIN_MAX_STEPS = 100
    const val MAX_MAX_STEPS = 200_000

    val SOURCE_NAMES: List<Pair<String, String>> = listOf(
        "register" to "Register",
        "report33" to "33 kV Report",
        "events" to "Events",
        "feeders" to "Feeders",
        "tabs" to "My Tabs",
        "tokens" to "Tokens",
        "remarks" to "Remarks",
        "meta" to "Meta"
    )

    data class RunResult(
        val ok: Boolean,
        val output: String,
        val error: String = "",
        val stepsUsed: Int = 0
    )

    data class DataSourcePreview(
        val sourceName: String,
        val structureLabel: String,
        val countLabel: String,
        val keys: List<String>,
        val sampleText: String,
        val loopSnippet: String,
        val previewText: String = "",
        val previewStructureLabel: String = structureLabel
    )

    fun clampMaxSteps(raw: Int): Int = raw.coerceIn(MIN_MAX_STEPS, MAX_MAX_STEPS)

    fun validateSyntax(code: String): String? =
        PythonSyntaxChecker.firstErrorMessage(code)

    fun checkSyntaxDetailed(
        code: String,
        selectedSources: List<String> = emptyList(),
        params: List<String> = emptyList()
    ): List<PythonSyntaxChecker.Diagnostic> =
        PythonSyntaxChecker.check(code, selectedSources, params)

    fun evaluate(
        spec: ScriptTokenSpec,
        context: TokenEvalContext?,
        allTokensByKey: Map<String, CustomTokenConfig> = emptyMap(),
        callArgs: List<String>? = null,
        visiting: MutableSet<String> = HashSet(),
        selfKeyLower: String? = null
    ): RunResult {
        if (spec.code.isBlank()) return RunResult(ok = false, output = "", error = "Script code khali hai")
        val maxSteps = clampMaxSteps(spec.maxSteps)
        return try {
            val toks = PyLexer(spec.code).tokenize()
            val stmts = PyParser(toks).parseProgram()
            val rootEnv = HashMap<String, PyVal>()
            registerBuiltins(rootEnv)
            if (context != null) {
                val needed = detectReferencedSources(spec.code)
                populateContextSources(rootEnv, context, allTokensByKey, visiting, selfKeyLower, needed)
            } else {
                rootEnv["register"] = PyVal.ListVal(mutableListOf())
                rootEnv["report33"] = PyVal.ListVal(mutableListOf())
                rootEnv["events"] = PyVal.ListVal(mutableListOf())
                rootEnv["feeders"] = PyVal.ListVal(mutableListOf())
                rootEnv["tabs"] = PyVal.DictVal(linkedMapOf())
                rootEnv["tokens"] = PyVal.DictVal(linkedMapOf())
                rootEnv["remarks"] = PyVal.DictVal(linkedMapOf())
                rootEnv["meta"] = PyVal.DictVal(linkedMapOf())
            }

            // Bind parameters (for function tokens or test args preview)
            spec.params.forEachIndexed { idx, paramName ->
                val clean = paramName.trim()
                if (clean.isNotEmpty()) {
                    val argRaw = callArgs?.getOrNull(idx) ?: spec.testArgs.getOrNull(idx).orEmpty()
                    rootEnv[clean] = PyVal.StrVal(argRaw)
                }
            }

            val interp = PyInterpreter(maxSteps)
            val result = interp.execProgram(stmts, rootEnv)
            val finalStr = if (result is PyVal.NoneVal) "" else result.toDisplayString()
            RunResult(ok = true, output = finalStr, stepsUsed = interp.steps)
        } catch (e: ScriptError) {
            RunResult(ok = false, output = "", error = e.message ?: "Script error")
        } catch (e: Exception) {
            RunResult(ok = false, output = "", error = e.message ?: "Runtime error")
        }
    }

    fun buildDataSourcePreview(
        sourceName: String,
        context: TokenEvalContext?,
        allTokens: List<CustomTokenConfig> = emptyList()
    ): DataSourcePreview {
        val byKey = allTokens.associateBy { it.key.lowercase() }
        val key = sourceName.trim()
        val env = HashMap<String, PyVal>()
        if (context != null) {
            populateContextSources(env, context, byKey, HashSet(), selfKeyLower = null, neededSources = setOf(key))
        }
        val valObj = env[key]
        val defaultKeysMap = mapOf(
            "register" to listOf(
                "regCbNo", "feederName", "heading", "note",
                "tripSe", "tripTak", "tripDur", "tripFlag",
                "bdSe", "bdTak", "bdDur", "bdReason",
                "sdSe", "sdTak", "sdDur", "sdReason",
                "roSe", "roTak", "roDur", "roType", "roReason",
                "totalWithRo", "totalWithoutRo", "usefulSupply"
            ),
            "report33" to listOf(
                "cbNo", "substation", "feederDisplay", "scheduledSupply",
                "actualSupply", "compensated", "reason", "remarks"
            ),
            "events" to listOf(
                "evCbNo", "se", "flag", "tak", "type", "side", "evReason", "jackBusCb", "dur", "evRemark"
            ),
            "feeders" to listOf(
                "fdCbNo", "kv", "name", "hideIn33kV", "isJackBus", "fdRemark"
            ),
            "remarks" to listOf("allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks"),
            "meta" to listOf("date", "mode", "totalRows", "validCount", "errorCount", "historyCount")
        )
        return when (key) {
            "register", "report33", "events", "feeders" -> {
                val rows = (valObj as? PyVal.ListVal)?.items.orEmpty()
                val fallbackKeys = defaultKeysMap[key].orEmpty()
                val keys = collectDictKeys(rows, fallbackKeys)
                val fullText = if (rows.isEmpty()) {
                    buildEmptyListPreview(key, keys, context)
                } else {
                    formatCompletePyVal(PyVal.ListVal(rows.toMutableList()), indent = 0)
                }
                val struct = if (rows.isEmpty()) "list[dict] · empty" else "list[dict]"
                val snippet = when (key) {
                    "register" -> "out = []\nfor r in register:\n    if r[\"tripSe\"] != \"\":\n        out.append(f\"CB-{r['regCbNo']} {r['feederName']}: {r['tripSe']}-{r['tripTak']} ({r['tripDur']})\")\nreturn \"\\n\".join(out)"
                    "report33" -> "out = []\nfor r in report33:\n    out.append(f\"{r['feederDisplay']}: {r['actualSupply']}\")\nreturn \"\\n\".join(out)"
                    "events" -> "out = []\nfor e in events:\n    if e[\"type\"] == \"TR\":\n        out.append(f\"CB-{e['evCbNo']} {e['se']}-{e['tak']} ({e['dur']})\")\nreturn \"\\n\".join(out)"
                    else -> "out = [f\"CB-{f['fdCbNo']} {f['name']}\" for f in feeders if f[\"kv\"] == \"132\"]\nreturn \", \".join(out)"
                }
                val previewText = buildSchemaListPreview(key, keys)
                DataSourcePreview(
                    sourceName = key,
                    structureLabel = struct,
                    countLabel = "${rows.size}",
                    keys = keys,
                    sampleText = fullText,
                    loopSnippet = snippet,
                    previewText = previewText,
                    previewStructureLabel = "list[dict]"
                )
            }
            "tabs" -> {
                val map = (valObj as? PyVal.DictVal)?.map.orEmpty()
                val tabKeys = map.keys.toList()
                val fullText = if (tabKeys.isEmpty()) {
                    "{\n  # \"tab_id\": [ { \"col_key\": \"\" } ]\n}"
                } else {
                    val sb = StringBuilder("{\n")
                    tabKeys.forEachIndexed { idx, tk ->
                        val tabList = map[tk] as? PyVal.ListVal
                        val rows = tabList?.items.orEmpty()
                        sb.append("  ").append(quotePyStr(tk)).append(": ")
                        if (rows.isEmpty()) {
                            val colKeys = context?.customTabs
                                ?.firstOrNull { it.id == tk }
                                ?.columns
                                ?.map { it.id }
                                .orEmpty()
                            if (colKeys.isEmpty()) sb.append("[]   # len = 0")
                            else sb.append(buildEmptyListPreview("tabs", colKeys, context, baseIndent = 2))
                        } else {
                            sb.append(formatCompletePyVal(PyVal.ListVal(rows.toMutableList()), indent = 2))
                        }
                        if (idx < tabKeys.lastIndex) sb.append(",")
                        sb.append("\n")
                    }
                    sb.append("}")
                    sb.toString()
                }
                val firstId = tabKeys.firstOrNull() ?: "my_tab_id"
                val tabsPreview = buildSchemaTabsPreview(tabKeys, context)
                DataSourcePreview(
                    sourceName = "tabs",
                    structureLabel = if (tabKeys.isEmpty()) "dict[tabId -> list[dict]] · empty" else "dict[tabId -> list[dict]]",
                    countLabel = "${tabKeys.size}",
                    keys = tabKeys,
                    sampleText = fullText,
                    loopSnippet = "rows = tabs.get(\"$firstId\", [])\nreturn \"\\n\".join([str(r) for r in rows])",
                    previewText = tabsPreview,
                    previewStructureLabel = "dict[tabId -> list[dict]]"
                )
            }
            "tokens" -> {
                val map = (valObj as? PyVal.DictVal)?.map.orEmpty()
                val tKeys = map.keys.toList()
                val fullText = if (map.isEmpty()) {
                    "{}   # len = 0 (abhi koi custom token nahi hai)"
                } else {
                    formatCompletePyVal(PyVal.DictVal(LinkedHashMap(map)), indent = 0)
                }
                val tokensPreview = buildSchemaDictPreview(
                    sourceName = "tokens",
                    typeLabel = "dict[tokenKey -> str]",
                    keys = if (tKeys.isEmpty()) listOf("my_token", "peak_load") else tKeys
                )
                DataSourcePreview(
                    sourceName = "tokens",
                    structureLabel = if (map.isEmpty()) "dict[tokenKey -> str] · empty" else "dict[tokenKey -> str]",
                    countLabel = "${tKeys.size}",
                    keys = tKeys,
                    sampleText = fullText,
                    loopSnippet = "return tokens.get(\"${tKeys.firstOrNull() ?: "my_token"}\", \"\")",
                    previewText = tokensPreview,
                    previewStructureLabel = "dict[tokenKey -> str]"
                )
            }
            "remarks" -> {
                val map = (valObj as? PyVal.DictVal)?.map.orEmpty()
                val fallback = defaultKeysMap["remarks"].orEmpty()
                val fullText = if (map.isEmpty()) {
                    buildEmptyDictPreview(fallback)
                } else {
                    formatCompletePyVal(PyVal.DictVal(LinkedHashMap(map)), indent = 0)
                }
                val effectiveKeys = if (map.isEmpty()) fallback else map.keys.toList()
                DataSourcePreview(
                    sourceName = "remarks",
                    structureLabel = if (map.isEmpty()) "dict[key -> str] · empty" else "dict[key -> str]",
                    countLabel = "${map.size}",
                    keys = effectiveKeys,
                    sampleText = fullText,
                    loopSnippet = "return remarks.get(\"kv132Remarks\", \"\")",
                    previewText = buildSchemaDictPreview("remarks", "dict[key -> str]", effectiveKeys),
                    previewStructureLabel = "dict[key -> str]"
                )
            }
            else -> {
                val map = (valObj as? PyVal.DictVal)?.map.orEmpty()
                val fallback = defaultKeysMap["meta"].orEmpty()
                val fullText = if (map.isEmpty()) {
                    buildEmptyDictPreview(fallback)
                } else {
                    formatCompletePyVal(PyVal.DictVal(LinkedHashMap(map)), indent = 0)
                }
                val effectiveKeys = if (map.isEmpty()) fallback else map.keys.toList()
                DataSourcePreview(
                    sourceName = "meta",
                    structureLabel = if (map.isEmpty()) "dict[key -> str] · empty" else "dict[key -> str]",
                    countLabel = "${map.size}",
                    keys = effectiveKeys,
                    sampleText = fullText,
                    loopSnippet = "return f\"Date: {meta['date']} | Events: {meta['validCount']}\"",
                    previewText = buildSchemaDictPreview("meta", "dict[key -> str]", effectiveKeys),
                    previewStructureLabel = "dict[key -> str]"
                )
            }
        }
    }

    private fun collectDictKeys(rows: List<PyVal>, fallback: List<String>): List<String> {
        val keys = LinkedHashSet<String>()
        rows.forEach { item ->
            if (item is PyVal.DictVal) keys.addAll(item.map.keys)
        }
        return if (keys.isEmpty()) fallback else keys.toList()
    }

    private fun buildEmptyListPreview(
        sourceName: String,
        keys: List<String>,
        context: TokenEvalContext?,
        baseIndent: Int = 0
    ): String {
        val p0 = " ".repeat(baseIndent)
        val reason = when {
            context != null && context.mode != "R" && (sourceName == "register" || sourceName == "report33") ->
                "Mode E active hai — live $sourceName rows ke liye top bar se Mode R chunein."
            sourceName == "feeders" ->
                "Abhi koi feeder CB no. nahi mila."
            else ->
                "Abhi koi valid row nahi hai (Events tab me data daalte hi list bhar jayegi)."
        }
        val sb = StringBuilder("[]   # len = 0 (khali list — for loop 0 baar chalega)\n")
        sb.append("$p0# Reason: $reason")
        if (keys.isNotEmpty()) {
            sb.append("\n$p0# Keys schema (jab row hogi to har dict me ye keys milengi):\n")
            sb.append("$p0# {\n")
            keys.forEachIndexed { idx, k ->
                val comma = if (idx < keys.lastIndex) "," else ""
                sb.append("$p0#   ").append(quotePyStr(k)).append(": \"\"$comma\n")
            }
            sb.append("$p0# }")
        }
        return sb.toString()
    }

    private fun buildEmptyDictPreview(keys: List<String>): String {
        val sb = StringBuilder("{}   # len = 0 (abhi data nahi hai)\n")
        if (keys.isNotEmpty()) {
            sb.append("# Keys schema:\n")
            keys.forEachIndexed { idx, k ->
                val comma = if (idx < keys.lastIndex) "," else ""
                sb.append("#   ").append(quotePyStr(k)).append(": \"\"$comma\n")
            }
        }
        return sb.toString().trimEnd()
    }

    private fun sampleExampleValue(key: String): String = when (key) {
        "regCbNo", "cbNo", "evCbNo", "fdCbNo" -> "1"
        "feederName", "name", "feederDisplay" -> "Civil Line"
        "substation" -> "132/33 kV S/S"
        "heading" -> "33 kV Feeders"
        "kv" -> "33"
        "hideIn33kV" -> "N"
        "isJackBus" -> ""
        "se", "tripSe", "bdSe", "sdSe", "roSe" -> "0105"
        "tak", "tripTak", "bdTak", "sdTak", "roTak" -> "0135"
        "dur", "tripDur", "bdDur", "sdDur", "roDur" -> "0030"
        "type", "roType" -> "TR"
        "side" -> "D"
        "flag", "tripFlag" -> "oc"
        "evReason", "bdReason", "sdReason", "roReason", "reason" -> "Insulator burst"
        "scheduledSupply" -> "24"
        "actualSupply" -> "23.30"
        "totalWithRo", "totalWithoutRo" -> "0030"
        "usefulSupply" -> "2330"
        "date" -> "27/12/2026"
        "mode" -> "R"
        "totalRows", "validCount", "historyCount" -> "5"
        "errorCount" -> "0"
        "evRemark", "fdRemark", "remarks", "allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks" ->
            "0105 to 0135 trip oc"
        else -> "sample_value"
    }

    private fun buildSchemaListPreview(sourceName: String, keys: List<String>): String {
        val sb = StringBuilder("# Preview structure: $sourceName = list[dict]\n")
        sb.append("# Code likhne ka base (live output Actual Value se milegi)\n")
        sb.append("[\n  {\n")
        keys.forEachIndexed { idx, k ->
            val comma = if (idx < keys.lastIndex) "," else ""
            sb.append("    ").append(quotePyStr(k)).append(": ").append(quotePyStr(sampleExampleValue(k))).append(comma).append("\n")
        }
        sb.append("  }\n  # ... har row isi dict format me hogi\n]")
        return sb.toString()
    }

    private fun buildSchemaDictPreview(sourceName: String, typeLabel: String, keys: List<String>): String {
        val sb = StringBuilder("# Preview structure: $sourceName = $typeLabel\n")
        sb.append("# Code likhne ka base (live output Actual Value se milegi)\n{\n")
        keys.forEachIndexed { idx, k ->
            val comma = if (idx < keys.lastIndex) "," else ""
            sb.append("  ").append(quotePyStr(k)).append(": ").append(quotePyStr(sampleExampleValue(k))).append(comma).append("\n")
        }
        sb.append("}")
        return sb.toString()
    }

    private fun buildSchemaTabsPreview(tabKeys: List<String>, context: TokenEvalContext?): String {
        val sb = StringBuilder("# Preview structure: tabs = dict[tabId -> list[dict]]\n")
        sb.append("# Code likhne ka base (live output Actual Value se milegi)\n{\n")
        if (tabKeys.isEmpty()) {
            sb.append("  \"tab_id\": [\n    {\n      \"col_id\": \"sample_value\"\n    }\n  ]\n")
        } else {
            tabKeys.forEachIndexed { tIdx, tk ->
                val colKeys = context?.customTabs
                    ?.firstOrNull { it.id == tk }
                    ?.columns
                    ?.map { it.id }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOf("col_id")
                sb.append("  ").append(quotePyStr(tk)).append(": [\n    {\n")
                colKeys.forEachIndexed { cIdx, ck ->
                    val comma = if (cIdx < colKeys.lastIndex) "," else ""
                    sb.append("      ").append(quotePyStr(ck)).append(": ").append(quotePyStr("sample_value")).append(comma).append("\n")
                }
                val tComma = if (tIdx < tabKeys.lastIndex) "," else ""
                sb.append("    }\n  ]").append(tComma).append("\n")
            }
        }
        sb.append("}")
        return sb.toString()
    }

    private fun quotePyStr(raw: String): String {
        val escaped = raw
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
        return "\"$escaped\""
    }

    private fun formatCompletePyVal(v: PyVal, indent: Int = 0): String {
        val pad = " ".repeat(indent)
        val childPad = " ".repeat(indent + 2)
        return when (v) {
            PyVal.NoneVal -> "None"
            is PyVal.BoolVal -> if (v.v) "True" else "False"
            is PyVal.NumVal -> v.toDisplayString()
            is PyVal.StrVal -> quotePyStr(v.v)
            is PyVal.ListVal -> {
                if (v.items.isEmpty()) "[]"
                else buildString {
                    append("[\n")
                    v.items.forEachIndexed { idx, item ->
                        append(childPad).append(formatCompletePyVal(item, indent + 2))
                        if (idx < v.items.lastIndex) append(",")
                        append("\n")
                    }
                    append(pad).append("]")
                }
            }
            is PyVal.DictVal -> {
                if (v.map.isEmpty()) "{}"
                else buildString {
                    append("{\n")
                    val entries = v.map.entries.toList()
                    entries.forEachIndexed { idx, (k, value) ->
                        append(childPad).append(quotePyStr(k)).append(": ")
                            .append(formatCompletePyVal(value, indent + 2))
                        if (idx < entries.lastIndex) append(",")
                        append("\n")
                    }
                    append(pad).append("}")
                }
            }
            is PyVal.UserFunc -> "<def ${v.name}>"
            is PyVal.BuiltinFunc -> "<fn ${v.name}>"
        }
    }

    private val SOURCE_WORD_REGEX: Map<String, Regex> = SOURCE_NAMES.associate { (name, _) ->
        name to Regex("\\b$name\\b")
    }

    private fun detectReferencedSources(code: String): Set<String> {
        val needed = HashSet<String>()
        for ((name, rx) in SOURCE_WORD_REGEX) {
            if (rx.containsMatchIn(code)) needed.add(name)
        }
        return needed
    }

    private fun populateContextSources(
        env: MutableMap<String, PyVal>,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        visiting: MutableSet<String>,
        selfKeyLower: String?,
        neededSources: Set<String>
    ) {
        if ("register" in neededSources) {
            val regList = mutableListOf<PyVal>()
            for (block in context.registerBlocks) {
                for ((_, map) in buildRegisterBlockRowMaps(block)) {
                    regList.add(strMapToPyDict(map))
                }
            }
            env["register"] = PyVal.ListVal(regList)
        } else {
            env["register"] = PyVal.ListVal(mutableListOf())
        }

        if ("report33" in neededSources) {
            val rep33List = context.report33Rows.mapTo(mutableListOf<PyVal>()) {
                strMapToPyDict(buildReport33RowMap(it))
            }
            env["report33"] = PyVal.ListVal(rep33List)
        } else {
            env["report33"] = PyVal.ListVal(mutableListOf())
        }

        if ("events" in neededSources) {
            val evList = context.parsedValidEvents.mapTo(mutableListOf<PyVal>()) {
                strMapToPyDict(buildEventRowMap(it, context = context))
            }
            env["events"] = PyVal.ListVal(evList)
        } else {
            env["events"] = PyVal.ListVal(mutableListOf())
        }

        if ("feeders" in neededSources) {
            val fdList = context.feeders.filter { it.cbNo.isNotBlank() }.mapTo(mutableListOf<PyVal>()) {
                strMapToPyDict(buildFeederRowMap(it, context = context))
            }
            env["feeders"] = PyVal.ListVal(fdList)
        } else {
            env["feeders"] = PyVal.ListVal(mutableListOf())
        }

        if ("tabs" in neededSources) {
            val allTokensList = allTokensByKey.values.toList()
            val tabsMap = linkedMapOf<String, PyVal>()
            for (tab in context.customTabs) {
                val rows = buildCustomTabRowMaps(tab.id, context, allTokensList)
                    .mapTo(mutableListOf<PyVal>()) { (_, m) -> strMapToPyDict(m) }
                tabsMap[tab.id] = PyVal.ListVal(rows)
            }
            env["tabs"] = PyVal.DictVal(tabsMap)
        } else {
            env["tabs"] = PyVal.DictVal(linkedMapOf())
        }

        if ("remarks" in neededSources) {
            val summary = context.universalSummaryTokens
            val remarksMap = linkedMapOf<String, PyVal>(
                "allRemarks" to PyVal.StrVal(summary["allRemarks"].orEmpty()),
                "kv132Remarks" to PyVal.StrVal(summary["kv132Remarks"].orEmpty()),
                "kv33Remarks" to PyVal.StrVal(summary["kv33Remarks"].orEmpty()),
                "otherKvRemarks" to PyVal.StrVal(summary["otherKvRemarks"].orEmpty())
            )
            env["remarks"] = PyVal.DictVal(remarksMap)
        } else {
            env["remarks"] = PyVal.DictVal(linkedMapOf())
        }

        if ("meta" in neededSources) {
            val metaMap = linkedMapOf<String, PyVal>()
            for ((k, v) in buildMetaMap(context.date, context, context.report33Rows.size)) {
                metaMap[k] = PyVal.StrVal(v)
            }
            env["meta"] = PyVal.DictVal(metaMap)
        } else {
            env["meta"] = PyVal.DictVal(linkedMapOf())
        }

        if ("tokens" in neededSources) {
            val tokMap = linkedMapOf<String, PyVal>()
            for ((kLower, tok) in allTokensByKey) {
                if (selfKeyLower != null && kLower == selfKeyLower) continue
                if (kLower in visiting) continue
                if (tok.scriptSpec != null && tok.scriptSpec.params.isNotEmpty()) continue
                val res = TokenEngine.evaluateToken(tok, context, allTokensByKey, null, null, visiting)
                tokMap[tok.key] = PyVal.StrVal(res.resolvedValue)
            }
            env["tokens"] = PyVal.DictVal(tokMap)
        } else {
            env["tokens"] = PyVal.DictVal(linkedMapOf())
        }
    }

    private fun strMapToPyDict(m: Map<String, String>): PyVal.DictVal {
        val d = linkedMapOf<String, PyVal>()
        for ((k, v) in m) d[k] = PyVal.StrVal(v)
        return PyVal.DictVal(d)
    }
}

internal sealed class PyVal {
    data object NoneVal : PyVal()
    data class BoolVal(val v: Boolean) : PyVal()
    data class NumVal(val v: Double, val isInt: Boolean) : PyVal()
    data class StrVal(val v: String) : PyVal()
    data class ListVal(val items: MutableList<PyVal>) : PyVal()
    data class DictVal(val map: LinkedHashMap<String, PyVal>) : PyVal()
    data class UserFunc(
        val name: String,
        val params: List<Pair<String, PyExpr?>>,
        val body: List<PyStmt>,
        val closure: MutableMap<String, PyVal>
    ) : PyVal()
    data class BuiltinFunc(val name: String, val fn: (List<PyVal>, PyInterpreter) -> PyVal) : PyVal()

    fun isTruthy(): Boolean = when (this) {
        NoneVal -> false
        is BoolVal -> v
        is NumVal -> v != 0.0
        is StrVal -> v.isNotEmpty()
        is ListVal -> items.isNotEmpty()
        is DictVal -> map.isNotEmpty()
        else -> true
    }

    fun toDisplayString(): String = when (this) {
        NoneVal -> ""
        is BoolVal -> if (v) "True" else "False"
        is NumVal -> if (isInt && v.isFinite() && abs(v) < 1e15) v.roundToLong().toString() else {
            val s = v.toString()
            if (s.endsWith(".0")) s.dropLast(2) else s
        }
        is StrVal -> v
        is ListVal -> items.joinToString(", ") { it.toDisplayString() }
        is DictVal -> map.entries.joinToString(", ") { "${it.key}: ${it.value.toDisplayString()}" }
        is UserFunc -> "<def $name>"
        is BuiltinFunc -> "<fn $name>"
    }

    fun toRepr(): String = when (this) {
        NoneVal -> "None"
        is BoolVal -> if (v) "True" else "False"
        is NumVal -> toDisplayString()
        is StrVal -> "\"${v.replace("\n", "\\n").take(40)}\""
        is ListVal -> "[${items.take(5).joinToString(", ") { it.toRepr() }}${if (items.size > 5) ", ..." else ""}]"
        is DictVal -> {
            val inner = map.entries.take(6).joinToString(", ") { "\"${it.key}\": ${it.value.toRepr()}" }
            "{$inner${if (map.size > 6) ", ..." else ""}}"
        }
        is UserFunc -> "<def $name>"
        is BuiltinFunc -> "<fn $name>"
    }

    fun asDouble(): Double = when (this) {
        is NumVal -> v
        is BoolVal -> if (v) 1.0 else 0.0
        is StrVal -> v.trim().toDoubleOrNull() ?: throw ScriptError("Number nahi ban saka: '$v'")
        else -> throw ScriptError("Number expected, mila: ${toRepr()}")
    }

    fun asInt(): Int = when (this) {
        is NumVal -> v.toInt()
        is BoolVal -> if (v) 1 else 0
        is StrVal -> v.trim().toDoubleOrNull()?.toInt() ?: throw ScriptError("Int nahi ban saka: '$v'")
        else -> throw ScriptError("Int expected, mila: ${toRepr()}")
    }
}

private class ReturnSignal(val value: PyVal) : RuntimeException(null, null, false, false)
private object BreakSignal : RuntimeException(null, null, false, false)
private object ContinueSignal : RuntimeException(null, null, false, false)

internal class PyInterpreter(private val maxSteps: Int) {
    var steps: Int = 0
        private set
    private var depth: Int = 0

    private fun tick(line: Int = 0) {
        steps++
        if (steps > maxSteps) {
            throw ScriptError("Max steps limit ($maxSteps) cross ho gaya (infinite while/loop ruka)", line)
        }
    }

    fun execProgram(stmts: List<PyStmt>, env: MutableMap<String, PyVal>): PyVal {
        var last: PyVal = PyVal.NoneVal
        try {
            for (s in stmts) {
                last = execStmt(s, env)
            }
        } catch (r: ReturnSignal) {
            return r.value
        }
        return last
    }

    private fun execBlock(stmts: List<PyStmt>, env: MutableMap<String, PyVal>): PyVal {
        var last: PyVal = PyVal.NoneVal
        for (s in stmts) {
            last = execStmt(s, env)
        }
        return last
    }

    private fun execStmt(stmt: PyStmt, env: MutableMap<String, PyVal>): PyVal {
        tick(stmt.line)
        return when (stmt) {
            is PyStmt.ExprStmt -> evalExpr(stmt.expr, env)
            is PyStmt.Assign -> execAssign(stmt, env)
            is PyStmt.IfStmt -> {
                for ((cond, body) in stmt.branches) {
                    if (evalExpr(cond, env).isTruthy()) {
                        return execBlock(body, env)
                    }
                }
                if (stmt.elseBody.isNotEmpty()) execBlock(stmt.elseBody, env) else PyVal.NoneVal
            }
            is PyStmt.ForStmt -> {
                val iterItems = toIterableList(evalExpr(stmt.iterable, env), stmt.line)
                for (item in iterItems) {
                    tick(stmt.line)
                    bindTargets(stmt.targets, item, env, stmt.line)
                    try {
                        execBlock(stmt.body, env)
                    } catch (_: BreakSignal) {
                        break
                    } catch (_: ContinueSignal) {
                        continue
                    }
                }
                PyVal.NoneVal
            }
            is PyStmt.WhileStmt -> {
                while (evalExpr(stmt.cond, env).isTruthy()) {
                    tick(stmt.line)
                    try {
                        execBlock(stmt.body, env)
                    } catch (_: BreakSignal) {
                        break
                    } catch (_: ContinueSignal) {
                        continue
                    }
                }
                PyVal.NoneVal
            }
            is PyStmt.DefStmt -> {
                env[stmt.name] = PyVal.UserFunc(stmt.name, stmt.params, stmt.body, env)
                PyVal.NoneVal
            }
            is PyStmt.ReturnStmt -> {
                val v = stmt.value?.let { evalExpr(it, env) } ?: PyVal.NoneVal
                throw ReturnSignal(v)
            }
            is PyStmt.BreakStmt -> throw BreakSignal
            is PyStmt.ContinueStmt -> throw ContinueSignal
            is PyStmt.PassStmt -> PyVal.NoneVal
        }
    }

    private fun execAssign(stmt: PyStmt.Assign, env: MutableMap<String, PyVal>): PyVal {
        val rhs = evalExpr(stmt.value, env)
        val newVal = if (stmt.op == "=") {
            rhs
        } else {
            val cur = evalExpr(stmt.target, env)
            when (stmt.op) {
                "+=" -> evalBinary(cur, "+", rhs)
                "-=" -> evalBinary(cur, "-", rhs)
                "*=" -> evalBinary(cur, "*", rhs)
                "/=" -> evalBinary(cur, "/", rhs)
                else -> rhs
            }
        }
        when (val t = stmt.target) {
            is PyExpr.Var -> env[t.name] = newVal
            is PyExpr.Index -> {
                val obj = evalExpr(t.obj, env)
                val idx = evalExpr(t.index, env)
                when (obj) {
                    is PyVal.DictVal -> obj.map[idx.toDisplayString()] = newVal
                    is PyVal.ListVal -> {
                        val i = resolveIndex(idx.asInt(), obj.items.size, stmt.line)
                        obj.items[i] = newVal
                    }
                    else -> throw ScriptError("Is object par index assign nahi ho sakta", stmt.line)
                }
            }
            else -> throw ScriptError("Invalid assignment target", stmt.line)
        }
        return newVal
    }

    private fun bindTargets(targets: List<String>, item: PyVal, env: MutableMap<String, PyVal>, line: Int) {
        if (targets.size == 1) {
            env[targets[0]] = item
            return
        }
        if (item !is PyVal.ListVal || item.items.size != targets.size) {
            throw ScriptError("${targets.size} variables unpack karne ke liye barabar items nahi mile", line)
        }
        targets.forEachIndexed { i, name -> env[name] = item.items[i] }
    }

    internal fun evalExpr(expr: PyExpr, env: MutableMap<String, PyVal>): PyVal {
        tick()
        return when (expr) {
            is PyExpr.NumLit -> PyVal.NumVal(expr.value, expr.isInt)
            is PyExpr.StrLit -> PyVal.StrVal(expr.value)
            is PyExpr.FStrLit -> {
                val sb = StringBuilder()
                for (p in expr.parts) {
                    when (p) {
                        is FStrPart.Text -> sb.append(p.value)
                        is FStrPart.Expr -> sb.append(evalExpr(p.expr, env).toDisplayString())
                    }
                }
                PyVal.StrVal(sb.toString())
            }
            is PyExpr.BoolLit -> PyVal.BoolVal(expr.value)
            PyExpr.NoneLit -> PyVal.NoneVal
            is PyExpr.Var -> env[expr.name] ?: throw ScriptError("Variable '${expr.name}' defined nahi hai")
            is PyExpr.ListLit -> PyVal.ListVal(expr.items.mapTo(mutableListOf()) { evalExpr(it, env) })
            is PyExpr.DictLit -> {
                val map = linkedMapOf<String, PyVal>()
                for ((k, v) in expr.entries) {
                    map[evalExpr(k, env).toDisplayString()] = evalExpr(v, env)
                }
                PyVal.DictVal(map)
            }
            is PyExpr.ListComp -> {
                val out = mutableListOf<PyVal>()
                val items = toIterableList(evalExpr(expr.iterable, env), 0)
                val local = HashMap(env)
                for (it in items) {
                    tick()
                    bindTargets(expr.targets, it, local, 0)
                    if (expr.filter == null || evalExpr(expr.filter, local).isTruthy()) {
                        out.add(evalExpr(expr.expr, local))
                    }
                }
                PyVal.ListVal(out)
            }
            is PyExpr.DictComp -> {
                val out = linkedMapOf<String, PyVal>()
                val items = toIterableList(evalExpr(expr.iterable, env), 0)
                val local = HashMap(env)
                for (it in items) {
                    tick()
                    bindTargets(expr.targets, it, local, 0)
                    if (expr.filter == null || evalExpr(expr.filter, local).isTruthy()) {
                        val k = evalExpr(expr.keyExpr, local).toDisplayString()
                        out[k] = evalExpr(expr.valExpr, local)
                    }
                }
                PyVal.DictVal(out)
            }
            is PyExpr.Unary -> {
                val v = evalExpr(expr.operand, env)
                when (expr.op) {
                    "not" -> PyVal.BoolVal(!v.isTruthy())
                    "-" -> {
                        val d = v.asDouble()
                        PyVal.NumVal(-d, v is PyVal.NumVal && v.isInt)
                    }
                    "+" -> {
                        val d = v.asDouble()
                        PyVal.NumVal(d, v is PyVal.NumVal && v.isInt)
                    }
                    else -> v
                }
            }
            is PyExpr.Binary -> when (expr.op) {
                "and" -> {
                    val l = evalExpr(expr.left, env)
                    if (!l.isTruthy()) l else evalExpr(expr.right, env)
                }
                "or" -> {
                    val l = evalExpr(expr.left, env)
                    if (l.isTruthy()) l else evalExpr(expr.right, env)
                }
                else -> evalBinary(evalExpr(expr.left, env), expr.op, evalExpr(expr.right, env))
            }
            is PyExpr.Ternary -> {
                if (evalExpr(expr.cond, env).isTruthy()) evalExpr(expr.thenExpr, env)
                else evalExpr(expr.elseExpr, env)
            }
            is PyExpr.Index -> {
                val obj = evalExpr(expr.obj, env)
                val idx = evalExpr(expr.index, env)
                when (obj) {
                    is PyVal.DictVal -> {
                        val k = idx.toDisplayString()
                        obj.map[k] ?: throw ScriptError("Key '$k' dict mein nahi mili")
                    }
                    is PyVal.ListVal -> obj.items[resolveIndex(idx.asInt(), obj.items.size, 0)]
                    is PyVal.StrVal -> {
                        val i = resolveIndex(idx.asInt(), obj.v.length, 0)
                        PyVal.StrVal(obj.v[i].toString())
                    }
                    else -> throw ScriptError("Index sirf list/dict/string par chalta hai")
                }
            }
            is PyExpr.Slice -> evalSlice(
                evalExpr(expr.obj, env),
                expr.start?.let { evalExpr(it, env).asInt() },
                expr.stop?.let { evalExpr(it, env).asInt() }
            )
            is PyExpr.Attr -> throw ScriptError("Sirf methods (.${expr.name}(...)) supported hain")
            is PyExpr.Call -> evalCall(expr, env)
        }
    }

    private fun evalCall(call: PyExpr.Call, env: MutableMap<String, PyVal>): PyVal {
        val args = call.args.map { evalExpr(it, env) }
        val callee = call.callee
        if (callee is PyExpr.Attr) {
            val target = evalExpr(callee.obj, env)
            return callMethod(target, callee.name, args)
        }
        return when (val fn = evalExpr(callee, env)) {
            is PyVal.BuiltinFunc -> fn.fn(args, this)
            is PyVal.UserFunc -> callUserFunc(fn, args)
            else -> throw ScriptError("Yeh callable function nahi hai")
        }
    }

    private fun callUserFunc(fn: PyVal.UserFunc, args: List<PyVal>): PyVal {
        depth++
        if (depth > MAX_CALL_DEPTH) {
            depth--
            throw ScriptError("Recursion limit ($MAX_CALL_DEPTH) cross ho gaya (${fn.name})")
        }
        try {
            val local = HashMap(fn.closure)
            fn.params.forEachIndexed { idx, (name, defaultExpr) ->
                local[name] = when {
                    idx < args.size -> args[idx]
                    defaultExpr != null -> evalExpr(defaultExpr, fn.closure)
                    else -> throw ScriptError("Function '${fn.name}' ko parameter '$name' chahiye")
                }
            }
            return execBlock(fn.body, local)
        } catch (r: ReturnSignal) {
            return r.value
        } finally {
            depth--
        }
    }

    private fun evalBinary(l: PyVal, op: String, r: PyVal): PyVal = when (op) {
        "+" -> when {
            l is PyVal.StrVal && r is PyVal.StrVal -> PyVal.StrVal(l.v + r.v)
            l is PyVal.ListVal && r is PyVal.ListVal -> PyVal.ListVal((l.items + r.items).toMutableList())
            else -> numResult(l.asDouble() + r.asDouble(), l, r)
        }
        "-" -> numResult(l.asDouble() - r.asDouble(), l, r)
        "*" -> when {
            l is PyVal.StrVal && r is PyVal.NumVal -> PyVal.StrVal(l.v.repeat(r.asInt().coerceIn(0, 500)))
            l is PyVal.ListVal && r is PyVal.NumVal -> {
                val times = r.asInt().coerceIn(0, 500)
                val out = mutableListOf<PyVal>()
                repeat(times) { out.addAll(l.items) }
                PyVal.ListVal(out)
            }
            else -> numResult(l.asDouble() * r.asDouble(), l, r)
        }
        "/" -> {
            val d = r.asDouble()
            if (d == 0.0) throw ScriptError("Zero se divide nahi kar sakte")
            PyVal.NumVal(l.asDouble() / d, isInt = false)
        }
        "//" -> {
            val d = r.asDouble()
            if (d == 0.0) throw ScriptError("Zero se divide nahi kar sakte")
            PyVal.NumVal(floor(l.asDouble() / d), isInt = true)
        }
        "%" -> {
            val d = r.asDouble()
            if (d == 0.0) throw ScriptError("Zero se modulo nahi kar sakte")
            numResult(l.asDouble() % d, l, r)
        }
        "**" -> numResult(l.asDouble().pow(r.asDouble()), l, r)
        "==" -> PyVal.BoolVal(valuesEqual(l, r))
        "!=" -> PyVal.BoolVal(!valuesEqual(l, r))
        "<" -> PyVal.BoolVal(compareValues(l, r) < 0)
        "<=" -> PyVal.BoolVal(compareValues(l, r) <= 0)
        ">" -> PyVal.BoolVal(compareValues(l, r) > 0)
        ">=" -> PyVal.BoolVal(compareValues(l, r) >= 0)
        "in" -> PyVal.BoolVal(containsValue(r, l))
        "not in" -> PyVal.BoolVal(!containsValue(r, l))
        else -> throw ScriptError("Unknown operator '$op'")
    }

    private fun numResult(v: Double, l: PyVal, r: PyVal): PyVal.NumVal {
        val bothInt = (l is PyVal.NumVal && l.isInt) && (r is PyVal.NumVal && r.isInt)
        return PyVal.NumVal(v, isInt = bothInt && floor(v) == v)
    }

    internal fun valuesEqual(a: PyVal, b: PyVal): Boolean = when {
        a is PyVal.NoneVal && b is PyVal.NoneVal -> true
        a is PyVal.BoolVal && b is PyVal.BoolVal -> a.v == b.v
        a is PyVal.NumVal && b is PyVal.NumVal -> a.v == b.v
        a is PyVal.StrVal && b is PyVal.StrVal -> a.v == b.v
        a is PyVal.ListVal && b is PyVal.ListVal ->
            a.items.size == b.items.size && a.items.indices.all { valuesEqual(a.items[it], b.items[it]) }
        a is PyVal.DictVal && b is PyVal.DictVal ->
            a.map.size == b.map.size && a.map.all { (k, v) -> b.map[k]?.let { valuesEqual(v, it) } == true }
        else -> false
    }

    internal fun compareValues(a: PyVal, b: PyVal): Int = when {
        a is PyVal.NumVal && b is PyVal.NumVal -> a.v.compareTo(b.v)
        a is PyVal.StrVal && b is PyVal.StrVal -> a.v.compareTo(b.v)
        else -> a.toDisplayString().compareTo(b.toDisplayString())
    }

    private fun containsValue(container: PyVal, item: PyVal): Boolean = when (container) {
        is PyVal.StrVal -> container.v.contains(item.toDisplayString())
        is PyVal.ListVal -> container.items.any { valuesEqual(it, item) }
        is PyVal.DictVal -> container.map.containsKey(item.toDisplayString())
        else -> false
    }

    private fun resolveIndex(raw: Int, size: Int, line: Int): Int {
        val idx = if (raw < 0) size + raw else raw
        if (idx < 0 || idx >= size) throw ScriptError("Index $raw range se bahar hai (size=$size)", line)
        return idx
    }

    private fun evalSlice(obj: PyVal, rawStart: Int?, rawStop: Int?): PyVal {
        val size = when (obj) {
            is PyVal.StrVal -> obj.v.length
            is PyVal.ListVal -> obj.items.size
            else -> throw ScriptError("Slicing sirf list/string par chalti hai")
        }
        val s = (rawStart?.let { if (it < 0) size + it else it } ?: 0).coerceIn(0, size)
        val e = (rawStop?.let { if (it < 0) size + it else it } ?: size).coerceIn(0, size)
        return when (obj) {
            is PyVal.StrVal -> PyVal.StrVal(if (s >= e) "" else obj.v.substring(s, e))
            is PyVal.ListVal -> PyVal.ListVal(if (s >= e) mutableListOf() else obj.items.subList(s, e).toMutableList())
            else -> PyVal.NoneVal
        }
    }

    internal fun toIterableList(v: PyVal, line: Int): List<PyVal> = when (v) {
        is PyVal.ListVal -> v.items.toList()
        is PyVal.DictVal -> v.map.keys.map { PyVal.StrVal(it) }
        is PyVal.StrVal -> v.v.map { PyVal.StrVal(it.toString()) }
        else -> throw ScriptError("Is value par loop nahi chal sakta: ${v.toRepr()}", line)
    }

    private fun callMethod(target: PyVal, name: String, args: List<PyVal>): PyVal = when (target) {
        is PyVal.StrVal -> callStringMethod(target.v, name, args)
        is PyVal.ListVal -> callListMethod(target.items, name, args)
        is PyVal.DictVal -> callDictMethod(target.map, name, args)
        else -> throw ScriptError("Method '.$name' yahan available nahi hai")
    }

    private fun callStringMethod(s: String, name: String, args: List<PyVal>): PyVal = when (name) {
        "strip" -> PyVal.StrVal(s.trim())
        "lstrip" -> PyVal.StrVal(s.trimStart())
        "rstrip" -> PyVal.StrVal(s.trimEnd())
        "upper" -> PyVal.StrVal(s.uppercase(Locale.ROOT))
        "lower" -> PyVal.StrVal(s.lowercase(Locale.ROOT))
        "title" -> PyVal.StrVal(s.split(' ').joinToString(" ") { w ->
            w.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }
        })
        "replace" -> {
            if (args.size < 2) throw ScriptError("replace(old, new) ko 2 args chahiye")
            PyVal.StrVal(s.replace(args[0].toDisplayString(), args[1].toDisplayString()))
        }
        "split" -> {
            val sep = args.getOrNull(0)?.toDisplayString()
            val parts = if (sep == null || sep.isEmpty()) s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            else s.split(sep)
            PyVal.ListVal(parts.mapTo(mutableListOf()) { PyVal.StrVal(it) })
        }
        "join" -> {
            if (args.isEmpty()) throw ScriptError("join(list) ko 1 arg chahiye")
            val items = toIterableList(args[0], 0)
            PyVal.StrVal(items.joinToString(s) { it.toDisplayString() })
        }
        "find" -> PyVal.NumVal(s.indexOf(args.getOrNull(0)?.toDisplayString().orEmpty()).toDouble(), isInt = true)
        "startswith" -> PyVal.BoolVal(s.startsWith(args.getOrNull(0)?.toDisplayString().orEmpty()))
        "endswith" -> PyVal.BoolVal(s.endsWith(args.getOrNull(0)?.toDisplayString().orEmpty()))
        "count" -> {
            val sub = args.getOrNull(0)?.toDisplayString().orEmpty()
            if (sub.isEmpty()) PyVal.NumVal(0.0, true)
            else {
                var idx = 0; var c = 0
                while (true) {
                    val f = s.indexOf(sub, idx)
                    if (f < 0) break
                    c++; idx = f + sub.length
                }
                PyVal.NumVal(c.toDouble(), true)
            }
        }
        "isdigit" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isDigit() })
        else -> throw ScriptError("String method '.$name' supported nahi hai")
    }

    private fun callListMethod(list: MutableList<PyVal>, name: String, args: List<PyVal>): PyVal = when (name) {
        "append" -> { list.add(args.getOrNull(0) ?: PyVal.NoneVal); PyVal.NoneVal }
        "extend" -> {
            if (args.isNotEmpty()) list.addAll(toIterableList(args[0], 0))
            PyVal.NoneVal
        }
        "pop" -> {
            if (list.isEmpty()) throw ScriptError("Khali list se pop nahi kar sakte")
            val idx = if (args.isEmpty()) list.lastIndex else resolveIndex(args[0].asInt(), list.size, 0)
            list.removeAt(idx)
        }
        "remove" -> {
            val target = args.getOrNull(0) ?: PyVal.NoneVal
            val idx = list.indexOfFirst { valuesEqual(it, target) }
            if (idx >= 0) list.removeAt(idx)
            PyVal.NoneVal
        }
        "reverse" -> { list.reverse(); PyVal.NoneVal }
        "sort" -> {
            list.sortWith { a, b -> compareValues(a, b) }
            PyVal.NoneVal
        }
        "count" -> {
            val target = args.getOrNull(0) ?: PyVal.NoneVal
            PyVal.NumVal(list.count { valuesEqual(it, target) }.toDouble(), true)
        }
        "clear" -> { list.clear(); PyVal.NoneVal }
        else -> throw ScriptError("List method '.$name' supported nahi hai")
    }

    private fun callDictMethod(map: LinkedHashMap<String, PyVal>, name: String, args: List<PyVal>): PyVal = when (name) {
        "get" -> {
            val k = args.getOrNull(0)?.toDisplayString().orEmpty()
            map[k] ?: args.getOrNull(1) ?: PyVal.NoneVal
        }
        "keys" -> PyVal.ListVal(map.keys.mapTo(mutableListOf()) { PyVal.StrVal(it) })
        "values" -> PyVal.ListVal(map.values.toMutableList())
        "items" -> PyVal.ListVal(map.entries.mapTo(mutableListOf()) { (k, v) ->
            PyVal.ListVal(mutableListOf(PyVal.StrVal(k), v))
        })
        "pop" -> {
            val k = args.getOrNull(0)?.toDisplayString().orEmpty()
            map.remove(k) ?: args.getOrNull(1) ?: PyVal.NoneVal
        }
        "clear" -> { map.clear(); PyVal.NoneVal }
        else -> throw ScriptError("Dict method '.$name' supported nahi hai")
    }
}

private fun registerBuiltins(env: MutableMap<String, PyVal>) {
    fun reg(name: String, fn: (List<PyVal>, PyInterpreter) -> PyVal) {
        env[name] = PyVal.BuiltinFunc(name, fn)
    }

    reg("len") { args, _ ->
        val a = args.firstOrNull() ?: throw ScriptError("len() ko 1 arg chahiye")
        val n = when (a) {
            is PyVal.StrVal -> a.v.length
            is PyVal.ListVal -> a.items.size
            is PyVal.DictVal -> a.map.size
            else -> throw ScriptError("len() is type par nahi chalta")
        }
        PyVal.NumVal(n.toDouble(), isInt = true)
    }
    reg("str") { args, _ -> PyVal.StrVal(args.firstOrNull()?.toDisplayString().orEmpty()) }
    reg("int") { args, _ ->
        val a = args.firstOrNull() ?: return@reg PyVal.NumVal(0.0, true)
        val n = when (a) {
            is PyVal.StrVal -> a.v.trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() ?: throw ScriptError("int('$it') invalid") }
            else -> a.asDouble()
        }
        PyVal.NumVal(n.toLong().toDouble(), isInt = true)
    }
    reg("float") { args, _ ->
        val a = args.firstOrNull() ?: return@reg PyVal.NumVal(0.0, false)
        val n = when (a) {
            is PyVal.StrVal -> a.v.trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() ?: throw ScriptError("float('$it') invalid") }
            else -> a.asDouble()
        }
        PyVal.NumVal(n, isInt = false)
    }
    reg("bool") { args, _ -> PyVal.BoolVal(args.firstOrNull()?.isTruthy() == true) }
    reg("abs") { args, _ ->
        val a = args.firstOrNull() ?: throw ScriptError("abs() ko 1 arg chahiye")
        val d = abs(a.asDouble())
        PyVal.NumVal(d, isInt = a is PyVal.NumVal && a.isInt)
    }
    reg("round") { args, _ ->
        val x = args.firstOrNull()?.asDouble() ?: throw ScriptError("round() ko 1 arg chahiye")
        val digits = args.getOrNull(1)?.asInt() ?: 0
        if (digits <= 0) PyVal.NumVal(x.roundToLong().toDouble(), isInt = true)
        else {
            val f = 10.0.pow(digits)
            PyVal.NumVal((x * f).roundToLong() / f, isInt = false)
        }
    }
    reg("sum") { args, interp ->
        val list = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("sum() ko list chahiye"), 0)
        var acc = args.getOrNull(1)?.asDouble() ?: 0.0
        var allInt = true
        for (item in list) {
            if (item is PyVal.StrVal && item.v.isBlank()) continue
            val d = item.asDouble()
            if (item is PyVal.NumVal && !item.isInt) allInt = false
            acc += d
        }
        PyVal.NumVal(acc, isInt = allInt && floor(acc) == acc)
    }
    reg("min") { args, interp ->
        val list = if (args.size == 1) interp.toIterableList(args[0], 0) else args
        if (list.isEmpty()) throw ScriptError("min() khali list")
        list.minWith { a, b -> interp.compareValues(a, b) }
    }
    reg("max") { args, interp ->
        val list = if (args.size == 1) interp.toIterableList(args[0], 0) else args
        if (list.isEmpty()) throw ScriptError("max() khali list")
        list.maxWith { a, b -> interp.compareValues(a, b) }
    }
    reg("list") { args, interp ->
        if (args.isEmpty()) PyVal.ListVal(mutableListOf())
        else PyVal.ListVal(interp.toIterableList(args[0], 0).toMutableList())
    }
    reg("dict") { args, _ ->
        val m = linkedMapOf<String, PyVal>()
        if (args.firstOrNull() is PyVal.DictVal) m.putAll((args[0] as PyVal.DictVal).map)
        PyVal.DictVal(m)
    }
    reg("set") { args, interp ->
        val out = mutableListOf<PyVal>()
        if (args.isNotEmpty()) {
            for (item in interp.toIterableList(args[0], 0)) {
                if (out.none { interp.valuesEqual(it, item) }) out.add(item)
            }
        }
        PyVal.ListVal(out)
    }
    reg("sorted") { args, interp ->
        val out = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("sorted() ko list chahiye"), 0).toMutableList()
        out.sortWith { a, b -> interp.compareValues(a, b) }
        PyVal.ListVal(out)
    }
    reg("range") { args, _ ->
        val start: Int; val stop: Int; val step: Int
        when (args.size) {
            1 -> { start = 0; stop = args[0].asInt(); step = 1 }
            2 -> { start = args[0].asInt(); stop = args[1].asInt(); step = 1 }
            else -> { start = args[0].asInt(); stop = args[1].asInt(); step = args[2].asInt() }
        }
        if (step == 0) throw ScriptError("range() step 0 nahi ho sakta")
        val out = mutableListOf<PyVal>()
        var i = start
        while (if (step > 0) i < stop else i > stop) {
            out.add(PyVal.NumVal(i.toDouble(), true))
            i += step
            if (out.size > 10_000) throw ScriptError("range() bahut bada hai (max 10000)")
        }
        PyVal.ListVal(out)
    }
    reg("enumerate") { args, interp ->
        val items = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("enumerate() ko list chahiye"), 0)
        val start = args.getOrNull(1)?.asInt() ?: 0
        PyVal.ListVal(items.mapIndexedTo(mutableListOf()) { idx, v ->
            PyVal.ListVal(mutableListOf(PyVal.NumVal((start + idx).toDouble(), true), v))
        })
    }
    reg("zip") { args, interp ->
        if (args.size < 2) return@reg PyVal.ListVal(mutableListOf())
        val lists = args.map { interp.toIterableList(it, 0) }
        val minLen = lists.minOf { it.size }
        PyVal.ListVal((0 until minLen).mapTo(mutableListOf()) { i ->
            PyVal.ListVal(lists.mapTo(mutableListOf()) { it[i] })
        })
    }
    reg("any") { args, interp ->
        val items = interp.toIterableList(args.firstOrNull() ?: return@reg PyVal.BoolVal(false), 0)
        PyVal.BoolVal(items.any { it.isTruthy() })
    }
    reg("all") { args, interp ->
        val items = interp.toIterableList(args.firstOrNull() ?: return@reg PyVal.BoolVal(true), 0)
        PyVal.BoolVal(items.all { it.isTruthy() })
    }
    // Regex helpers
    reg("re_find") { args, _ ->
        if (args.size < 2) throw ScriptError("re_find(pattern, text) ko 2 args chahiye")
        val rx = runCatching { Regex(args[0].toDisplayString()) }.getOrElse { throw ScriptError("Invalid regex: ${it.message}") }
        PyVal.ListVal(rx.findAll(args[1].toDisplayString()).mapTo(mutableListOf()) { PyVal.StrVal(it.value) })
    }
    reg("re_sub") { args, _ ->
        if (args.size < 3) throw ScriptError("re_sub(pattern, repl, text) ko 3 args chahiye")
        val rx = runCatching { Regex(args[0].toDisplayString()) }.getOrElse { throw ScriptError("Invalid regex: ${it.message}") }
        PyVal.StrVal(rx.replace(args[2].toDisplayString(), args[1].toDisplayString()))
    }
    reg("re_match") { args, _ ->
        if (args.size < 2) throw ScriptError("re_match(pattern, text) ko 2 args chahiye")
        val rx = runCatching { Regex(args[0].toDisplayString()) }.getOrElse { throw ScriptError("Invalid regex: ${it.message}") }
        PyVal.BoolVal(rx.containsMatchIn(args[1].toDisplayString()))
    }
    // Substation time helpers
    reg("hhmm_to_min") { args, _ ->
        val mins = parseHhmmToMin(args.firstOrNull()?.toDisplayString().orEmpty()) ?: -1
        PyVal.NumVal(mins.toDouble(), isInt = true)
    }
    reg("min_to_hhmm") { args, _ ->
        val m = args.firstOrNull()?.asInt()?.coerceAtLeast(0) ?: 0
        PyVal.StrVal(minutesToHHMM(m))
    }
    reg("time_diff") { args, _ ->
        if (args.size < 2) throw ScriptError("time_diff(se, tak) ko 2 args chahiye")
        val s = parseHhmmToMin(args[0].toDisplayString())
        val e = parseHhmmToMin(args[1].toDisplayString())
        if (s == null || e == null) PyVal.StrVal("")
        else {
            val diff = if (e >= s) e - s else (1440 - s + e)
            PyVal.StrVal(minutesToHHMM(diff))
        }
    }
}

private fun parseHhmmToMin(raw: String): Int? {
    val clean = raw.trim().replace(":", "")
    if (clean.length != 4 || !clean.all { it.isDigit() }) return null
    val h = clean.substring(0, 2).toInt()
    val m = clean.substring(2, 4).toInt()
    if (h !in 0..24 || m !in 0..59 || (h == 24 && m > 0)) return null
    return h * 60 + m
}
