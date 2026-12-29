package com.example.core.engine

import com.example.core.model.CustomTokenConfig
import com.example.core.model.ScriptTokenSpec
import java.math.BigDecimal
import java.math.RoundingMode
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

    internal data class EvalOutcome(
        val runResult: RunResult,
        val rawValue: PyVal? = null
    )

    fun evaluate(
        spec: ScriptTokenSpec,
        context: TokenEvalContext?,
        allTokensByKey: Map<String, CustomTokenConfig> = emptyMap(),
        callArgs: List<String>? = null,
        visiting: MutableSet<String> = HashSet(),
        selfKeyLower: String? = null
    ): RunResult = evaluateValue(
        spec = spec,
        context = context,
        allTokensByKey = allTokensByKey,
        callArgs = callArgs,
        visiting = visiting,
        selfKeyLower = selfKeyLower
    ).runResult

    internal fun evaluateValue(
        spec: ScriptTokenSpec,
        context: TokenEvalContext?,
        allTokensByKey: Map<String, CustomTokenConfig> = emptyMap(),
        callArgs: List<String>? = null,
        visiting: MutableSet<String> = HashSet(),
        selfKeyLower: String? = null
    ): EvalOutcome {
        if (spec.code.isBlank()) {
            return EvalOutcome(RunResult(ok = false, output = "", error = "Script code khali hai"))
        }
        val maxSteps = clampMaxSteps(spec.maxSteps)
        return try {
            val toks = PyLexer(spec.code).tokenize()
            val stmts = PyParser(toks).parseProgram()
            val rootVars = HashMap<String, PyVal>()
            registerBuiltins(rootVars)
            if (context != null) {
                val needed = detectReferencedSources(spec.code)
                populateContextSources(rootVars, context, allTokensByKey, visiting, selfKeyLower, needed)
            } else {
                rootVars["register"] = PyVal.ListVal(mutableListOf())
                rootVars["report33"] = PyVal.ListVal(mutableListOf())
                rootVars["events"] = PyVal.ListVal(mutableListOf())
                rootVars["feeders"] = PyVal.ListVal(mutableListOf())
                rootVars["tabs"] = PyVal.DictVal(linkedMapOf())
                rootVars["tokens"] = PyVal.DictVal(linkedMapOf())
                rootVars["remarks"] = PyVal.DictVal(linkedMapOf())
                rootVars["meta"] = PyVal.DictVal(linkedMapOf())
            }

            // Bind parameters (for function tokens or test args preview)
            spec.params.forEachIndexed { idx, paramName ->
                val clean = paramName.trim()
                if (clean.isNotEmpty()) {
                    val argRaw = callArgs?.getOrNull(idx) ?: spec.testArgs.getOrNull(idx).orEmpty()
                    rootVars[clean] = PyVal.StrVal(argRaw)
                }
            }

            val rootScope = EnvScope(rootVars, parent = null, isRoot = true)
            val interp = PyInterpreter(maxSteps, rootScope)
            val result = interp.execProgram(stmts, rootScope)
            val hasPrinted = !interp.hasExplicitReturn && result is PyVal.NoneVal && interp.printBuffer.isNotEmpty()
            val finalStr = when {
                interp.hasExplicitReturn -> result.toDisplayString()
                result !is PyVal.NoneVal -> result.toDisplayString()
                hasPrinted -> interp.printBuffer.toString().removeSuffix("\n")
                else -> ""
            }
            val rawOut = when {
                interp.hasExplicitReturn -> result
                result !is PyVal.NoneVal -> result
                hasPrinted -> PyVal.StrVal(finalStr)
                else -> PyVal.StrVal("")
            }
            EvalOutcome(
                runResult = RunResult(ok = true, output = finalStr, stepsUsed = interp.steps),
                rawValue = rawOut
            )
        } catch (e: ScriptError) {
            EvalOutcome(RunResult(ok = false, output = "", error = e.message ?: "Script error"))
        } catch (e: Exception) {
            EvalOutcome(RunResult(ok = false, output = "", error = e.message ?: "Runtime error"))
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
                val map = (valObj as? PyVal.DictVal)?.entries.orEmpty()
                val tabKeys = map.keys.map { it.value.toDisplayString() }
                val fullText = if (tabKeys.isEmpty()) {
                    "{\n  # \"tab_id\": [ { \"col_key\": \"\" } ]\n}"
                } else {
                    val sb = StringBuilder("{\n")
                    val entryList = map.entries.toList()
                    entryList.forEachIndexed { idx, (tkKey, tabVal) ->
                        val tk = tkKey.value.toDisplayString()
                        val tabList = tabVal as? PyVal.ListVal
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
                        if (idx < entryList.lastIndex) sb.append(",")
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
                val dict = valObj as? PyVal.DictVal
                val map = dict?.entries.orEmpty()
                val tKeys = dict?.keysAsStrings().orEmpty()
                val fullText = if (map.isEmpty()) {
                    "{}   # len = 0 (abhi koi custom token nahi hai)"
                } else {
                    formatCompletePyVal(PyVal.DictVal(LinkedHashMap(map)), indent = 0)
                }
                val tokensPreview = buildSchemaDictPreview(
                    sourceName = "tokens",
                    typeLabel = "dict[tokenKey -> value]",
                    keys = if (tKeys.isEmpty()) listOf("my_token", "peak_load") else tKeys
                )
                DataSourcePreview(
                    sourceName = "tokens",
                    structureLabel = if (map.isEmpty()) "dict[tokenKey -> value] · empty" else "dict[tokenKey -> value]",
                    countLabel = "${tKeys.size}",
                    keys = tKeys,
                    sampleText = fullText,
                    loopSnippet = "return tokens.get(\"${tKeys.firstOrNull() ?: "my_token"}\", \"\")",
                    previewText = tokensPreview,
                    previewStructureLabel = "dict[tokenKey -> value]"
                )
            }
            "remarks" -> {
                val dict = valObj as? PyVal.DictVal
                val map = dict?.entries.orEmpty()
                val fallback = defaultKeysMap["remarks"].orEmpty()
                val fullText = if (map.isEmpty()) {
                    buildEmptyDictPreview(fallback)
                } else {
                    formatCompletePyVal(PyVal.DictVal(LinkedHashMap(map)), indent = 0)
                }
                val effectiveKeys = if (map.isEmpty()) fallback else dict?.keysAsStrings().orEmpty()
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
                val dict = valObj as? PyVal.DictVal
                val map = dict?.entries.orEmpty()
                val fallback = defaultKeysMap["meta"].orEmpty()
                val fullText = if (map.isEmpty()) {
                    buildEmptyDictPreview(fallback)
                } else {
                    formatCompletePyVal(PyVal.DictVal(LinkedHashMap(map)), indent = 0)
                }
                val effectiveKeys = if (map.isEmpty()) fallback else dict?.keysAsStrings().orEmpty()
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
            if (item is PyVal.DictVal) keys.addAll(item.keysAsStrings())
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
            is PyVal.TupleVal -> v.toRepr()
            is PyVal.SetVal -> v.toRepr()
            is PyVal.DictVal -> {
                if (v.entries.isEmpty()) "{}"
                else buildString {
                    append("{\n")
                    val entries = v.entries.entries.toList()
                    entries.forEachIndexed { idx, (k, value) ->
                        append(childPad).append(formatCompletePyVal(k.value, indent + 2)).append(": ")
                            .append(formatCompletePyVal(value, indent + 2))
                        if (idx < entries.lastIndex) append(",")
                        append("\n")
                    }
                    append(pad).append("}")
                }
            }
            is PyVal.UserFunc -> "<def ${v.name}>"
            is PyVal.LambdaFunc -> "<lambda>"
            is PyVal.BuiltinFunc -> "<fn ${v.name}>"
            is PyVal.ExceptionVal -> v.toRepr()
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
            val tabsMap = linkedMapOf<PyDictKey, PyVal>()
            for (tab in context.customTabs) {
                val rows = buildCustomTabRowMaps(tab.id, context, allTokensList)
                    .mapTo(mutableListOf<PyVal>()) { (_, m) -> strMapToPyDict(m) }
                tabsMap[PyDictKey(PyVal.StrVal(tab.id))] = PyVal.ListVal(rows)
            }
            env["tabs"] = PyVal.DictVal(tabsMap)
        } else {
            env["tabs"] = PyVal.DictVal(linkedMapOf())
        }

        if ("remarks" in neededSources) {
            val summary = context.universalSummaryTokens
            val remarksMap = linkedMapOf<PyDictKey, PyVal>(
                PyDictKey(PyVal.StrVal("allRemarks")) to PyVal.StrVal(summary["allRemarks"].orEmpty()),
                PyDictKey(PyVal.StrVal("kv132Remarks")) to PyVal.StrVal(summary["kv132Remarks"].orEmpty()),
                PyDictKey(PyVal.StrVal("kv33Remarks")) to PyVal.StrVal(summary["kv33Remarks"].orEmpty()),
                PyDictKey(PyVal.StrVal("otherKvRemarks")) to PyVal.StrVal(summary["otherKvRemarks"].orEmpty())
            )
            env["remarks"] = PyVal.DictVal(remarksMap)
        } else {
            env["remarks"] = PyVal.DictVal(linkedMapOf())
        }

        if ("meta" in neededSources) {
            val metaMap = linkedMapOf<PyDictKey, PyVal>()
            for ((k, v) in buildMetaMap(context.date, context, context.report33Rows.size)) {
                metaMap[PyDictKey(PyVal.StrVal(k))] = PyVal.StrVal(v)
            }
            env["meta"] = PyVal.DictVal(metaMap)
        } else {
            env["meta"] = PyVal.DictVal(linkedMapOf())
        }

        if ("tokens" in neededSources) {
            val tokMap = linkedMapOf<PyDictKey, PyVal>()
            for ((kLower, tok) in allTokensByKey) {
                if (selfKeyLower != null && kLower == selfKeyLower) continue
                if (kLower in visiting) continue
                val scSpec = tok.scriptSpec
                if (scSpec != null) {
                    if (scSpec.params.isNotEmpty()) continue
                    visiting.add(kLower)
                    val outcome = try {
                        evaluateValue(
                            spec = scSpec,
                            context = context,
                            allTokensByKey = allTokensByKey,
                            callArgs = null,
                            visiting = visiting,
                            selfKeyLower = kLower
                        )
                    } finally {
                        visiting.remove(kLower)
                    }
                    tokMap[PyDictKey(PyVal.StrVal(tok.key))] =
                        if (outcome.runResult.ok && outcome.rawValue != null) outcome.rawValue else PyVal.StrVal("")
                } else {
                    val res = TokenEngine.evaluateToken(tok, context, allTokensByKey, null, null, visiting)
                    tokMap[PyDictKey(PyVal.StrVal(tok.key))] = PyVal.StrVal(res.resolvedValue)
                }
            }
            env["tokens"] = PyVal.DictVal(tokMap)
        } else {
            env["tokens"] = PyVal.DictVal(linkedMapOf())
        }
    }

    private fun strMapToPyDict(m: Map<String, String>): PyVal.DictVal {
        val d = linkedMapOf<PyDictKey, PyVal>()
        for ((k, v) in m) d[PyDictKey(PyVal.StrVal(k))] = PyVal.StrVal(v)
        return PyVal.DictVal(d)
    }
}

private fun quotePyStr(raw: String): String {
    val escaped = buildString(raw.length + 4) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
    return "\"$escaped\""
}

internal class PyDictKey(val value: PyVal) {
    init {
        validateHashable(value)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PyDictKey) return false
        return pyKeysEqual(value, other.value)
    }

    override fun hashCode(): Int = pyKeyHash(value)

    companion object {
        fun validateHashable(v: PyVal) {
            when (v) {
                PyVal.NoneVal, is PyVal.BoolVal, is PyVal.NumVal, is PyVal.StrVal,
                is PyVal.UserFunc, is PyVal.LambdaFunc, is PyVal.BuiltinFunc, is PyVal.ExceptionVal -> Unit
                is PyVal.TupleVal -> v.items.forEach { validateHashable(it) }
                is PyVal.SetVal -> if (!v.isFrozen) throw ScriptError("Unhashable type: 'set'", errorType = "TypeError")
                is PyVal.ListVal -> throw ScriptError("Unhashable type: 'list'", errorType = "TypeError")
                is PyVal.DictVal -> throw ScriptError("Unhashable type: 'dict'", errorType = "TypeError")
            }
        }

        private fun numericCanonicalHash(d: Double): Int {
            return if (floor(d) == d && abs(d) < 9e18) d.roundToLong().hashCode()
            else d.hashCode()
        }

        fun pyKeyHash(v: PyVal): Int = when (v) {
            PyVal.NoneVal -> 0
            is PyVal.BoolVal -> if (v.v) 1 else 0
            is PyVal.NumVal -> numericCanonicalHash(v.v)
            is PyVal.StrVal -> v.v.hashCode()
            is PyVal.TupleVal -> {
                var h = 1
                for (it in v.items) h = 31 * h + pyKeyHash(it)
                h
            }
            is PyVal.SetVal -> {
                var h = 0
                for (it in v.items) h += it.hashCode()
                h
            }
            else -> System.identityHashCode(v)
        }

        fun pyKeysEqual(a: PyVal, b: PyVal): Boolean = when {
            a === b -> true
            a is PyVal.NoneVal && b is PyVal.NoneVal -> true
            a is PyVal.BoolVal && b is PyVal.BoolVal -> a.v == b.v
            a is PyVal.BoolVal && b is PyVal.NumVal -> (if (a.v) 1.0 else 0.0) == b.v
            a is PyVal.NumVal && b is PyVal.BoolVal -> a.v == (if (b.v) 1.0 else 0.0)
            a is PyVal.NumVal && b is PyVal.NumVal -> a.v == b.v
            a is PyVal.StrVal && b is PyVal.StrVal -> a.v == b.v
            a is PyVal.TupleVal && b is PyVal.TupleVal ->
                a.items.size == b.items.size && a.items.indices.all { pyKeysEqual(a.items[it], b.items[it]) }
            a is PyVal.SetVal && b is PyVal.SetVal ->
                a.items.size == b.items.size && a.items.all { it in b.items }
            else -> false
        }
    }
}

internal class EnvScope(
    val vars: MutableMap<String, PyVal> = HashMap(),
    val parent: EnvScope? = null,
    val isRoot: Boolean = false
) {
    val globalsDeclared = HashSet<String>()
    val nonlocalsDeclared = HashSet<String>()

    fun root(): EnvScope {
        var cur = this
        while (true) {
            val p = cur.parent ?: break
            cur = p
        }
        return cur
    }

    fun get(name: String): PyVal? {
        if (name in globalsDeclared) return root().vars[name]
        var cur: EnvScope? = this
        while (cur != null) {
            cur.vars[name]?.let { return it }
            cur = cur.parent
        }
        return null
    }

    fun set(name: String, value: PyVal) {
        when {
            name in globalsDeclared -> root().vars[name] = value
            name in nonlocalsDeclared -> {
                var cur = parent
                while (cur != null && !cur.isRoot) {
                    if (name in cur.vars) {
                        cur.vars[name] = value
                        return
                    }
                    cur = cur.parent
                }
                throw ScriptError("nonlocal variable '$name' enclosing function me nahi mila", errorType = "NameError")
            }
            else -> vars[name] = value
        }
    }

    fun delete(name: String, line: Int) {
        val removed = when {
            name in globalsDeclared -> root().vars.remove(name) != null
            name in nonlocalsDeclared -> {
                var cur = parent
                var ok = false
                while (cur != null && !cur.isRoot) {
                    if (cur.vars.remove(name) != null) { ok = true; break }
                    cur = cur.parent
                }
                ok
            }
            else -> vars.remove(name) != null
        }
        if (!removed) throw ScriptError("Variable '$name' defined nahi hai", line, errorType = "NameError")
    }
}

internal sealed class PyVal {
    data object NoneVal : PyVal()
    data class BoolVal(val v: Boolean) : PyVal()
    data class NumVal(val v: Double, val isInt: Boolean) : PyVal()
    data class StrVal(val v: String) : PyVal()
    data class ListVal(val items: MutableList<PyVal>) : PyVal()
    data class TupleVal(val items: List<PyVal>) : PyVal()
    data class SetVal(val items: LinkedHashSet<PyDictKey>, val isFrozen: Boolean = false) : PyVal()
    data class DictVal(val entries: LinkedHashMap<PyDictKey, PyVal>) : PyVal() {
        fun getByStr(k: String): PyVal? = entries[PyDictKey(StrVal(k))]
        fun putByStr(k: String, v: PyVal) { entries[PyDictKey(StrVal(k))] = v }
        fun keysAsStrings(): List<String> = entries.keys.map { it.value.toDisplayString() }
    }
    data class UserFunc(
        val name: String,
        val params: List<PyParam>,
        val defaultValues: Map<String, PyVal>,
        val body: List<PyStmt>,
        val closure: EnvScope
    ) : PyVal()
    data class LambdaFunc(
        val params: List<PyParam>,
        val defaultValues: Map<String, PyVal>,
        val body: PyExpr,
        val closure: EnvScope
    ) : PyVal()
    data class BuiltinFunc(
        val name: String,
        val fn: (posArgs: List<PyVal>, kwArgs: Map<String, PyVal>, interp: PyInterpreter) -> PyVal
    ) : PyVal()
    data class ExceptionVal(val excType: String, val message: String) : PyVal()

    fun isTruthy(): Boolean = when (this) {
        NoneVal -> false
        is BoolVal -> v
        is NumVal -> v != 0.0
        is StrVal -> v.isNotEmpty()
        is ListVal -> items.isNotEmpty()
        is TupleVal -> items.isNotEmpty()
        is SetVal -> items.isNotEmpty()
        is DictVal -> entries.isNotEmpty()
        else -> true
    }

    fun typeName(): String = when (this) {
        NoneVal -> "NoneType"
        is BoolVal -> "bool"
        is NumVal -> if (isInt) "int" else "float"
        is StrVal -> "str"
        is ListVal -> "list"
        is TupleVal -> "tuple"
        is SetVal -> if (isFrozen) "frozenset" else "set"
        is DictVal -> "dict"
        is UserFunc, is LambdaFunc, is BuiltinFunc -> "function"
        is ExceptionVal -> excType
    }

    fun toDisplayString(): String = when (this) {
        NoneVal -> "None"
        is BoolVal -> if (v) "True" else "False"
        is NumVal -> when {
            v.isNaN() -> "nan"
            v == Double.POSITIVE_INFINITY -> "inf"
            v == Double.NEGATIVE_INFINITY -> "-inf"
            !isInt && v == 0.0 && java.lang.Double.doubleToRawLongBits(v) < 0L -> "-0.0"
            isInt && v.isFinite() && abs(v) < 1e15 -> v.roundToLong().toString()
            else -> {
                val s = v.toString()
                if (s.endsWith(".0")) {
                    if (isInt) s.dropLast(2) else s
                } else s
            }
        }
        is StrVal -> v
        is ListVal -> toRepr()
        is TupleVal -> toRepr()
        is SetVal -> toRepr()
        is DictVal -> toRepr()
        is UserFunc -> "<def $name>"
        is LambdaFunc -> "<lambda>"
        is BuiltinFunc -> "<fn $name>"
        is ExceptionVal -> message
    }

    fun toRepr(): String = when (this) {
        NoneVal -> "None"
        is BoolVal -> if (v) "True" else "False"
        is NumVal -> toDisplayString()
        is StrVal -> quotePyStr(v)
        is ListVal -> "[${items.joinToString(", ") { it.toRepr() }}]"
        is TupleVal -> when (items.size) {
            0 -> "()"
            1 -> "(${items[0].toRepr()},)"
            else -> "(${items.joinToString(", ") { it.toRepr() }})"
        }
        is SetVal -> {
            val inner = items.joinToString(", ") { it.value.toRepr() }
            if (isFrozen) {
                if (items.isEmpty()) "frozenset()" else "frozenset({$inner})"
            } else {
                if (items.isEmpty()) "set()" else "{$inner}"
            }
        }
        is DictVal -> {
            val inner = entries.entries.joinToString(", ") { "${it.key.value.toRepr()}: ${it.value.toRepr()}" }
            "{$inner}"
        }
        is UserFunc -> "<def $name>"
        is LambdaFunc -> "<lambda>"
        is BuiltinFunc -> "<fn $name>"
        is ExceptionVal -> "$excType(${quotePyStr(message)})"
    }

    fun toAsciiRepr(): String {
        val raw = toRepr()
        return buildString(raw.length) {
            var i = 0
            while (i < raw.length) {
                val cp = raw.codePointAt(i)
                when {
                    cp in 0x20..0x7E -> appendCodePoint(cp)
                    cp < 0x100 -> append("\\x%02x".format(Locale.US, cp))
                    cp <= 0xFFFF -> append("\\u%04x".format(Locale.US, cp))
                    else -> append("\\U%08x".format(Locale.US, cp))
                }
                i += Character.charCount(cp)
            }
        }
    }

    fun asDouble(): Double = when (this) {
        is NumVal -> v
        is BoolVal -> if (v) 1.0 else 0.0
        is StrVal -> v.trim().toDoubleOrNull() ?: throw ScriptError("Number nahi ban saka: '$v'", errorType = "ValueError")
        else -> throw ScriptError("Number expected, mila: ${toRepr()}", errorType = "TypeError")
    }

    fun asInt(): Int = asLong().toInt()

    fun asLong(): Long = when (this) {
        is NumVal -> v.toLong()
        is BoolVal -> if (v) 1L else 0L
        is StrVal -> v.trim().toDoubleOrNull()?.toLong() ?: throw ScriptError("Int nahi ban saka: '$v'", errorType = "ValueError")
        else -> throw ScriptError("Int expected, mila: ${toRepr()}", errorType = "TypeError")
    }
}

private class ReturnSignal(val value: PyVal) : RuntimeException(null, null, false, false)
private object BreakSignal : RuntimeException(null, null, false, false)
private object ContinueSignal : RuntimeException(null, null, false, false)

internal class PyInterpreter(
    private val maxSteps: Int,
    private val rootScope: EnvScope
) {
    var steps: Int = 0
        private set
    private var depth: Int = 0
    private var activeException: ScriptError? = null

    private fun tick(line: Int = 0) {
        steps++
        if (steps > maxSteps) {
            throw ScriptError(
                "Max steps limit ($maxSteps) cross ho gaya (infinite while/loop ruka)",
                line,
                errorType = "StepLimitError"
            )
        }
    }

    var hasExplicitReturn: Boolean = false
    val printBuffer: StringBuilder = StringBuilder()

    fun execProgram(stmts: List<PyStmt>, env: EnvScope): PyVal {
        var last: PyVal = PyVal.NoneVal
        try {
            for (s in stmts) {
                last = execStmt(s, env)
            }
        } catch (r: ReturnSignal) {
            hasExplicitReturn = true
            return r.value
        }
        return last
    }

    private fun execBlock(stmts: List<PyStmt>, env: EnvScope): PyVal {
        var last: PyVal = PyVal.NoneVal
        for (s in stmts) {
            last = execStmt(s, env)
        }
        return last
    }

    private fun execStmt(stmt: PyStmt, env: EnvScope): PyVal {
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
                var broke = false
                for (item in iterItems) {
                    tick(stmt.line)
                    bindTarget(stmt.target, item, env, stmt.line)
                    try {
                        execBlock(stmt.body, env)
                    } catch (_: BreakSignal) {
                        broke = true
                        break
                    } catch (_: ContinueSignal) {
                        continue
                    }
                }
                if (!broke && stmt.elseBody.isNotEmpty()) execBlock(stmt.elseBody, env) else PyVal.NoneVal
            }
            is PyStmt.WhileStmt -> {
                var broke = false
                while (evalExpr(stmt.cond, env).isTruthy()) {
                    tick(stmt.line)
                    try {
                        execBlock(stmt.body, env)
                    } catch (_: BreakSignal) {
                        broke = true
                        break
                    } catch (_: ContinueSignal) {
                        continue
                    }
                }
                if (!broke && stmt.elseBody.isNotEmpty()) execBlock(stmt.elseBody, env) else PyVal.NoneVal
            }
            is PyStmt.DefStmt -> {
                val defaults = evalParamDefaults(stmt.params, env)
                env.set(stmt.name, PyVal.UserFunc(stmt.name, stmt.params, defaults, stmt.body, env))
                PyVal.NoneVal
            }
            is PyStmt.TryStmt -> execTryStmt(stmt, env)
            is PyStmt.ReturnStmt -> {
                val v = stmt.value?.let { evalExpr(it, env) } ?: PyVal.NoneVal
                throw ReturnSignal(v)
            }
            is PyStmt.RaiseStmt -> {
                if (stmt.expr == null) {
                    throw activeException ?: ScriptError("No active exception to re-raise", stmt.line, errorType = "RuntimeError")
                }
                val raised = evalExpr(stmt.expr, env)
                val (errType, errMsg) = when (raised) {
                    is PyVal.ExceptionVal -> raised.excType to raised.message
                    is PyVal.BuiltinFunc -> raised.name to ""
                    is PyVal.StrVal -> "RuntimeError" to raised.v
                    else -> "RuntimeError" to raised.toDisplayString()
                }
                throw ScriptError(errMsg, stmt.line, errorType = errType)
            }
            is PyStmt.AssertStmt -> {
                val ok = evalExpr(stmt.cond, env).isTruthy()
                if (!ok) {
                    val msg = stmt.msg?.let { evalExpr(it, env).toDisplayString() }.orEmpty()
                    throw ScriptError(msg.ifEmpty { "Assertion failed" }, stmt.line, errorType = "AssertionError")
                }
                PyVal.NoneVal
            }
            is PyStmt.DelStmt -> {
                stmt.targets.forEach { delTarget(it, env, stmt.line) }
                PyVal.NoneVal
            }
            is PyStmt.GlobalStmt -> {
                env.globalsDeclared.addAll(stmt.names)
                PyVal.NoneVal
            }
            is PyStmt.NonlocalStmt -> {
                if (env.isRoot || env.parent == null) {
                    throw ScriptError("Module level par 'nonlocal' allowed nahi hai", stmt.line, errorType = "SyntaxError")
                }
                stmt.names.forEach { n ->
                    var cur = env.parent
                    var found = false
                    while (cur != null && !cur.isRoot) {
                        if (n in cur.vars) { found = true; break }
                        cur = cur.parent
                    }
                    if (!found) throw ScriptError("nonlocal variable '$n' ke liye binding nahi mili", stmt.line, errorType = "SyntaxError")
                    env.nonlocalsDeclared.add(n)
                }
                PyVal.NoneVal
            }
            is PyStmt.BreakStmt -> throw BreakSignal
            is PyStmt.ContinueStmt -> throw ContinueSignal
            is PyStmt.PassStmt -> PyVal.NoneVal
        }
    }

    private fun evalParamDefaults(params: List<PyParam>, env: EnvScope): Map<String, PyVal> {
        val out = HashMap<String, PyVal>()
        for (p in params) {
            if (p.defaultExpr != null) {
                out[p.name] = evalExpr(p.defaultExpr, env)
            }
        }
        return out
    }

    private fun execTryStmt(stmt: PyStmt.TryStmt, env: EnvScope): PyVal {
        var result: PyVal = PyVal.NoneVal
        var stepLimitHit = false
        try {
            var raisedErr: ScriptError? = null
            var handled = false
            try {
                result = execBlock(stmt.tryBody, env)
            } catch (err: ScriptError) {
                if (err.errorType == "StepLimitError") {
                    stepLimitHit = true
                    throw err
                }
                raisedErr = err
                for (h in stmt.handlers) {
                    val matches = h.types.isEmpty() ||
                        h.types.any { it == "Exception" || it == "BaseException" || it == err.errorType }
                    if (matches) {
                        handled = true
                        val prevExc = activeException
                        activeException = err
                        if (h.alias != null) {
                            env.set(h.alias, PyVal.ExceptionVal(err.errorType, err.rawMessage))
                        }
                        try {
                            result = execBlock(h.body, env)
                        } finally {
                            activeException = prevExc
                        }
                        break
                    }
                }
                if (!handled) throw err
            }
            if (raisedErr == null && stmt.elseBody.isNotEmpty()) {
                result = execBlock(stmt.elseBody, env)
            }
        } catch (err: ScriptError) {
            if (err.errorType == "StepLimitError") stepLimitHit = true
            throw err
        } finally {
            if (!stepLimitHit && stmt.finallyBody.isNotEmpty()) {
                execBlock(stmt.finallyBody, env)
            }
        }
        return result
    }

    private fun execAssign(stmt: PyStmt.Assign, env: EnvScope): PyVal {
        val rhs = evalExpr(stmt.value, env)
        if (stmt.op == "=") {
            for (tgt in stmt.targets) {
                bindTarget(tgt, rhs, env, stmt.line)
            }
            return PyVal.NoneVal
        }
        val t = stmt.targets.first()
        val cur = evalTargetCurrent(t, env, stmt.line)
        val binOp = stmt.op.removeSuffix("=")
        // In-place mutation for mutable containers on +=, *=, |=, &=, -=, ^=
        if (stmt.op == "+=" && cur is PyVal.ListVal) {
            cur.items.addAll(toIterableList(rhs, stmt.line))
            return PyVal.NoneVal
        }
        if (stmt.op == "|=" && cur is PyVal.DictVal && rhs is PyVal.DictVal) {
            cur.entries.putAll(rhs.entries)
            return PyVal.NoneVal
        }
        if (cur is PyVal.SetVal && !cur.isFrozen && stmt.op in listOf("|=", "&=", "-=", "^=")) {
            val resSet = evalBinary(cur, binOp, rhs) as PyVal.SetVal
            cur.items.clear()
            cur.items.addAll(resSet.items)
            return PyVal.NoneVal
        }
        val newVal = evalBinary(cur, binOp, rhs)
        bindTarget(t, newVal, env, stmt.line)
        return PyVal.NoneVal
    }

    private fun evalTargetCurrent(t: PyTarget, env: EnvScope, line: Int): PyVal = when (t) {
        is PyTarget.Var -> env.get(t.name) ?: throw ScriptError("Variable '${t.name}' defined nahi hai", line, errorType = "NameError")
        is PyTarget.Index -> evalIndexAccess(evalExpr(t.obj, env), evalExpr(t.index, env), line)
        else -> throw ScriptError("Invalid augmented assignment target", line, errorType = "SyntaxError")
    }

    private fun bindTarget(target: PyTarget, value: PyVal, env: EnvScope, line: Int) {
        when (target) {
            is PyTarget.Var -> env.set(target.name, value)
            is PyTarget.Index -> {
                val obj = evalExpr(target.obj, env)
                val idx = evalExpr(target.index, env)
                when (obj) {
                    is PyVal.DictVal -> obj.entries[PyDictKey(idx)] = value
                    is PyVal.ListVal -> {
                        val i = resolveIndex(idx.asInt(), obj.items.size, line)
                        obj.items[i] = value
                    }
                    else -> throw ScriptError("'${obj.typeName()}' par item assignment supported nahi hai", line, errorType = "TypeError")
                }
            }
            is PyTarget.Slice -> {
                val obj = evalExpr(target.obj, env)
                if (obj !is PyVal.ListVal) {
                    throw ScriptError("'${obj.typeName()}' par slice assignment supported nahi hai", line, errorType = "TypeError")
                }
                val repl = toIterableList(value, line)
                val indices = computeSliceIndices(
                    size = obj.items.size,
                    rawStart = target.start?.let { evalExpr(it, env).asInt() },
                    rawStop = target.stop?.let { evalExpr(it, env).asInt() },
                    rawStep = target.step?.let { evalExpr(it, env).asInt() }
                )
                val step = target.step?.let { evalExpr(it, env).asInt() } ?: 1
                if (step == 1) {
                    val startAt = if (indices.isEmpty()) {
                        (target.start?.let {
                            val r = evalExpr(it, env).asInt()
                            if (r < 0) obj.items.size + r else r
                        } ?: 0).coerceIn(0, obj.items.size)
                    } else indices.first()
                    if (indices.isNotEmpty()) {
                        obj.items.subList(indices.first(), indices.last() + 1).clear()
                    }
                    obj.items.addAll(startAt, repl)
                } else {
                    if (repl.size != indices.size) {
                        throw ScriptError(
                            "Extended slice size (${indices.size}) aur value size (${repl.size}) match nahi karte",
                            line,
                            errorType = "ValueError"
                        )
                    }
                    indices.forEachIndexed { rIdx, listIdx -> obj.items[listIdx] = repl[rIdx] }
                }
            }
            is PyTarget.TupleTarget -> {
                val items = toIterableList(value, line)
                val tCount = target.targets.size
                val starIdx = target.starredIndex
                if (starIdx < 0) {
                    if (items.size != tCount) {
                        throw ScriptError("$tCount variables unpack karne ke liye ${items.size} values mili", line, errorType = "ValueError")
                    }
                    target.targets.forEachIndexed { i, sub -> bindTarget(sub, items[i], env, line) }
                } else {
                    val required = tCount - 1
                    if (items.size < required) {
                        throw ScriptError("Kam se kam $required values chahiye, mili ${items.size}", line, errorType = "ValueError")
                    }
                    val starLen = items.size - required
                    var cursor = 0
                    target.targets.forEachIndexed { i, sub ->
                        if (i == starIdx) {
                            val slice = items.subList(cursor, cursor + starLen).toMutableList()
                            bindTarget(sub, PyVal.ListVal(slice), env, line)
                            cursor += starLen
                        } else {
                            bindTarget(sub, items[cursor], env, line)
                            cursor++
                        }
                    }
                }
            }
        }
    }

    private fun delTarget(target: PyTarget, env: EnvScope, line: Int) {
        when (target) {
            is PyTarget.Var -> env.delete(target.name, line)
            is PyTarget.Index -> {
                val obj = evalExpr(target.obj, env)
                val idx = evalExpr(target.index, env)
                when (obj) {
                    is PyVal.DictVal -> {
                        if (obj.entries.remove(PyDictKey(idx)) == null) {
                            throw ScriptError("Key '${idx.toRepr()}' dict mein nahi mili", line, errorType = "KeyError")
                        }
                    }
                    is PyVal.ListVal -> obj.items.removeAt(resolveIndex(idx.asInt(), obj.items.size, line))
                    else -> throw ScriptError("'${obj.typeName()}' par del item supported nahi hai", line, errorType = "TypeError")
                }
            }
            is PyTarget.Slice -> {
                val obj = evalExpr(target.obj, env)
                if (obj !is PyVal.ListVal) {
                    throw ScriptError("'${obj.typeName()}' par del slice supported nahi hai", line, errorType = "TypeError")
                }
                val indices = computeSliceIndices(
                    size = obj.items.size,
                    rawStart = target.start?.let { evalExpr(it, env).asInt() },
                    rawStop = target.stop?.let { evalExpr(it, env).asInt() },
                    rawStep = target.step?.let { evalExpr(it, env).asInt() }
                )
                indices.sortedDescending().forEach { obj.items.removeAt(it) }
            }
            is PyTarget.TupleTarget -> target.targets.forEach { delTarget(it, env, line) }
        }
    }

    internal fun evalExpr(expr: PyExpr, env: EnvScope): PyVal {
        tick()
        return when (expr) {
            is PyExpr.NumLit -> PyVal.NumVal(expr.value, expr.isInt)
            is PyExpr.StrLit -> PyVal.StrVal(expr.value)
            is PyExpr.FStrLit -> evalFString(expr, env)
            is PyExpr.BoolLit -> PyVal.BoolVal(expr.value)
            PyExpr.NoneLit -> PyVal.NoneVal
            is PyExpr.Var -> env.get(expr.name) ?: throw ScriptError("Variable '${expr.name}' defined nahi hai", errorType = "NameError")
            is PyExpr.ListLit -> PyVal.ListVal(evalSeqElems(expr.elements, env))
            is PyExpr.TupleLit -> PyVal.TupleVal(evalSeqElems(expr.elements, env))
            is PyExpr.SetLit -> {
                val set = LinkedHashSet<PyDictKey>()
                for (item in evalSeqElems(expr.elements, env)) {
                    set.add(PyDictKey(item))
                }
                PyVal.SetVal(set)
            }
            is PyExpr.DictLit -> {
                val map = linkedMapOf<PyDictKey, PyVal>()
                for (entry in expr.entries) {
                    when (entry) {
                        is DictElem.Entry -> map[PyDictKey(evalExpr(entry.key, env))] = evalExpr(entry.value, env)
                        is DictElem.Unpack -> {
                            val d = evalExpr(entry.expr, env)
                            if (d !is PyVal.DictVal) throw ScriptError("Dict unpack '**' ke liye dict chahiye, mila ${d.typeName()}", errorType = "TypeError")
                            map.putAll(d.entries)
                        }
                    }
                }
                PyVal.DictVal(map)
            }
            is PyExpr.ListComp -> {
                val out = mutableListOf<PyVal>()
                evalCompClauses(expr.clauses, 0, EnvScope(parent = env)) { compEnv ->
                    out.add(evalExpr(expr.expr, compEnv))
                }
                PyVal.ListVal(out)
            }
            is PyExpr.SetComp -> {
                val out = LinkedHashSet<PyDictKey>()
                evalCompClauses(expr.clauses, 0, EnvScope(parent = env)) { compEnv ->
                    out.add(PyDictKey(evalExpr(expr.expr, compEnv)))
                }
                PyVal.SetVal(out)
            }
            is PyExpr.DictComp -> {
                val out = linkedMapOf<PyDictKey, PyVal>()
                evalCompClauses(expr.clauses, 0, EnvScope(parent = env)) { compEnv ->
                    val k = PyDictKey(evalExpr(expr.keyExpr, compEnv))
                    out[k] = evalExpr(expr.valExpr, compEnv)
                }
                PyVal.DictVal(out)
            }
            is PyExpr.Lambda -> {
                val defaults = evalParamDefaults(expr.params, env)
                PyVal.LambdaFunc(expr.params, defaults, expr.body, env)
            }
            is PyExpr.Unary -> {
                val v = evalExpr(expr.operand, env)
                when (expr.op) {
                    "not" -> PyVal.BoolVal(!v.isTruthy())
                    "-" -> {
                        val d = v.asDouble()
                        PyVal.NumVal(-d, (v is PyVal.NumVal && v.isInt) || v is PyVal.BoolVal)
                    }
                    "+" -> {
                        val d = v.asDouble()
                        PyVal.NumVal(d, (v is PyVal.NumVal && v.isInt) || v is PyVal.BoolVal)
                    }
                    "~" -> {
                        val iv = v.asLong()
                        PyVal.NumVal((iv.inv()).toDouble(), isInt = true)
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
            is PyExpr.CompareChain -> {
                var left = evalExpr(expr.first, env)
                var ok = true
                for ((op, rightExpr) in expr.comparisons) {
                    val right = evalExpr(rightExpr, env)
                    if (!evalBinary(left, op, right).isTruthy()) {
                        ok = false
                        break
                    }
                    left = right
                }
                PyVal.BoolVal(ok)
            }
            is PyExpr.Ternary -> {
                if (evalExpr(expr.cond, env).isTruthy()) evalExpr(expr.thenExpr, env)
                else evalExpr(expr.elseExpr, env)
            }
            is PyExpr.Index -> evalIndexAccess(evalExpr(expr.obj, env), evalExpr(expr.index, env), 0)
            is PyExpr.Slice -> evalSlice(
                evalExpr(expr.obj, env),
                expr.start?.let { evalExpr(it, env).asInt() },
                expr.stop?.let { evalExpr(it, env).asInt() },
                expr.step?.let { evalExpr(it, env).asInt() }
            )
            is PyExpr.Attr -> throw ScriptError("Attribute '.${expr.name}' direct read supported nahi hai (method ke liye '.${expr.name}(...)' likhein)", errorType = "AttributeError")
            is PyExpr.Call -> evalCall(expr, env)
        }
    }

    private fun evalFString(expr: PyExpr.FStrLit, env: EnvScope): PyVal.StrVal {
        val sb = StringBuilder()
        for (p in expr.parts) {
            when (p) {
                is FStrPart.Text -> sb.append(p.value)
                is FStrPart.Expr -> {
                    val rawVal = evalExpr(p.expr, env)
                    val converted = when (p.conversion) {
                        'r' -> PyVal.StrVal(rawVal.toRepr())
                        'a' -> PyVal.StrVal(rawVal.toAsciiRepr())
                        's' -> PyVal.StrVal(rawVal.toDisplayString())
                        else -> rawVal
                    }
                    val resolvedSpec = when {
                        p.formatSpecExpr != null -> evalFString(p.formatSpecExpr, env).v
                        else -> p.formatSpec.orEmpty()
                    }
                    if (resolvedSpec.isNotEmpty()) {
                        sb.append(formatPyValue(converted, resolvedSpec))
                    } else {
                        sb.append(converted.toDisplayString())
                    }
                }
            }
        }
        return PyVal.StrVal(sb.toString())
    }

    private fun evalSeqElems(elems: List<SeqElem>, env: EnvScope): MutableList<PyVal> {
        val out = mutableListOf<PyVal>()
        for (e in elems) {
            when (e) {
                is SeqElem.Item -> out.add(evalExpr(e.expr, env))
                is SeqElem.Star -> out.addAll(toIterableList(evalExpr(e.expr, env), 0))
            }
        }
        return out
    }

    private fun evalCompClauses(
        clauses: List<CompClause>,
        clauseIdx: Int,
        env: EnvScope,
        onEmit: (EnvScope) -> Unit
    ) {
        if (clauseIdx >= clauses.size) {
            onEmit(env)
            return
        }
        val clause = clauses[clauseIdx]
        val items = toIterableList(evalExpr(clause.iterable, env), 0)
        for (it in items) {
            tick()
            bindTarget(clause.target, it, env, 0)
            var passed = true
            for (flt in clause.filters) {
                if (!evalExpr(flt, env).isTruthy()) {
                    passed = false
                    break
                }
            }
            if (passed) {
                evalCompClauses(clauses, clauseIdx + 1, env, onEmit)
            }
        }
    }

    private fun evalIndexAccess(obj: PyVal, idx: PyVal, line: Int): PyVal = when (obj) {
        is PyVal.DictVal -> {
            obj.entries[PyDictKey(idx)] ?: throw ScriptError("Key '${idx.toRepr()}' dict mein nahi mili", line, errorType = "KeyError")
        }
        is PyVal.ListVal -> obj.items[resolveIndex(idx.asInt(), obj.items.size, line)]
        is PyVal.TupleVal -> obj.items[resolveIndex(idx.asInt(), obj.items.size, line)]
        is PyVal.StrVal -> {
            val i = resolveIndex(idx.asInt(), obj.v.length, line)
            PyVal.StrVal(obj.v[i].toString())
        }
        else -> throw ScriptError("'${obj.typeName()}' par indexing supported nahi hai", line, errorType = "TypeError")
    }

    private fun evalCall(call: PyExpr.Call, env: EnvScope): PyVal {
        val posArgs = ArrayList<PyVal>()
        val kwArgs = LinkedHashMap<String, PyVal>()
        for (arg in call.args) {
            when (arg) {
                is PyCallArg.Positional -> posArgs.add(evalExpr(arg.expr, env))
                is PyCallArg.Star -> posArgs.addAll(toIterableList(evalExpr(arg.expr, env), 0))
                is PyCallArg.Keyword -> {
                    if (arg.name in kwArgs) throw ScriptError("Keyword argument '${arg.name}' do baar diya gaya hai", errorType = "SyntaxError")
                    kwArgs[arg.name] = evalExpr(arg.expr, env)
                }
                is PyCallArg.DoubleStar -> {
                    val m = evalExpr(arg.expr, env)
                    if (m !is PyVal.DictVal) throw ScriptError("'**' unpacking ke liye dict chahiye", errorType = "TypeError")
                    for ((k, v) in m.entries) {
                        if (k.value !is PyVal.StrVal) throw ScriptError("Keyword argument key string honi chahiye", errorType = "TypeError")
                        val keyName = k.value.v
                        if (keyName in kwArgs) throw ScriptError("Keyword argument '$keyName' duplicate hai", errorType = "TypeError")
                        kwArgs[keyName] = v
                    }
                }
            }
        }

        val callee = call.callee
        if (callee is PyExpr.Attr) {
            // Support dict.fromkeys(keys, value=None) static method call
            if (callee.obj is PyExpr.Var && callee.obj.name == "dict" && callee.name == "fromkeys") {
                val keys = toIterableList(posArgs.firstOrNull() ?: kwArgs["iterable"] ?: throw ScriptError("dict.fromkeys() ko iterable chahiye", errorType = "TypeError"), 0)
                val defaultVal = posArgs.getOrNull(1) ?: kwArgs["value"] ?: PyVal.NoneVal
                val map = linkedMapOf<PyDictKey, PyVal>()
                for (k in keys) map[PyDictKey(k)] = defaultVal
                return PyVal.DictVal(map)
            }
            val target = evalExpr(callee.obj, env)
            return callMethod(target, callee.name, posArgs, kwArgs)
        }
        val fn = evalExpr(callee, env)
        return invokeCallable(fn, posArgs, kwArgs)
    }

    internal fun invokeCallable(fn: PyVal, posArgs: List<PyVal>, kwArgs: Map<String, PyVal> = emptyMap()): PyVal = when (fn) {
        is PyVal.BuiltinFunc -> fn.fn(posArgs, kwArgs, this)
        is PyVal.UserFunc -> callFunctionBody(fn.name, fn.params, fn.defaultValues, fn.closure, posArgs, kwArgs) { local ->
            execBlock(fn.body, local)
        }
        is PyVal.LambdaFunc -> callFunctionBody("<lambda>", fn.params, fn.defaultValues, fn.closure, posArgs, kwArgs) { local ->
            evalExpr(fn.body, local)
        }
        else -> throw ScriptError("'${fn.typeName()}' callable function nahi hai", errorType = "TypeError")
    }

    private fun callFunctionBody(
        fnName: String,
        params: List<PyParam>,
        defaultValues: Map<String, PyVal>,
        closure: EnvScope,
        posArgs: List<PyVal>,
        kwArgs: Map<String, PyVal>,
        bodyRunner: (EnvScope) -> PyVal
    ): PyVal {
        depth++
        if (depth > MAX_CALL_DEPTH) {
            depth--
            throw ScriptError("Recursion limit ($MAX_CALL_DEPTH) cross ho gaya ($fnName)", errorType = "RecursionError")
        }
        try {
            val local = EnvScope(HashMap(), parent = closure, isRoot = false)
            val regularPosParams = params.filter { !it.isVarArg && !it.isKwArg && !it.isKwOnly }
            val kwOnlyParams = params.filter { it.isKwOnly }
            val varArgParam = params.firstOrNull { it.isVarArg }
            val kwArgParam = params.firstOrNull { it.isKwArg }

            val bound = HashSet<String>()
            val posConsumeCount = minOf(posArgs.size, regularPosParams.size)
            for (i in 0 until posConsumeCount) {
                val pName = regularPosParams[i].name
                local.vars[pName] = posArgs[i]
                bound.add(pName)
            }
            if (posArgs.size > regularPosParams.size) {
                if (varArgParam != null) {
                    local.vars[varArgParam.name] = PyVal.TupleVal(posArgs.subList(regularPosParams.size, posArgs.size))
                } else {
                    throw ScriptError(
                        "Function '$fnName' ko max ${regularPosParams.size} positional arguments chahiye, mile ${posArgs.size}",
                        errorType = "TypeError"
                    )
                }
            } else if (varArgParam != null) {
                local.vars[varArgParam.name] = PyVal.TupleVal(emptyList())
            }

            val extraKw = linkedMapOf<PyDictKey, PyVal>()
            val allNamedParams = (regularPosParams + kwOnlyParams).associateBy { it.name }
            for ((kName, kVal) in kwArgs) {
                if (kName in allNamedParams) {
                    if (!bound.add(kName)) {
                        throw ScriptError("Function '$fnName' me '$kName' ke liye multiple values mile", errorType = "TypeError")
                    }
                    local.vars[kName] = kVal
                } else if (kwArgParam != null) {
                    extraKw[PyDictKey(PyVal.StrVal(kName))] = kVal
                } else {
                    throw ScriptError("Function '$fnName' me unexpected keyword argument '$kName'", errorType = "TypeError")
                }
            }
            if (kwArgParam != null) {
                local.vars[kwArgParam.name] = PyVal.DictVal(extraKw)
            }

            for (p in regularPosParams + kwOnlyParams) {
                if (p.name !in bound) {
                    val defVal = defaultValues[p.name]
                        ?: throw ScriptError("Function '$fnName' ko parameter '${p.name}' chahiye", errorType = "TypeError")
                    local.vars[p.name] = defVal
                }
            }
            return bodyRunner(local)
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
            l is PyVal.TupleVal && r is PyVal.TupleVal -> PyVal.TupleVal(l.items + r.items)
            else -> numResult(l.asDouble() + r.asDouble(), l, r)
        }
        "-" -> when {
            l is PyVal.SetVal && r is PyVal.SetVal -> {
                val out = LinkedHashSet<PyDictKey>()
                l.items.forEach { if (it !in r.items) out.add(it) }
                PyVal.SetVal(out, isFrozen = l.isFrozen)
            }
            else -> numResult(l.asDouble() - r.asDouble(), l, r)
        }
        "*" -> when {
            l is PyVal.StrVal && (r is PyVal.NumVal || r is PyVal.BoolVal) -> PyVal.StrVal(l.v.repeat(r.asInt().coerceIn(0, 5000)))
            (l is PyVal.NumVal || l is PyVal.BoolVal) && r is PyVal.StrVal -> PyVal.StrVal(r.v.repeat(l.asInt().coerceIn(0, 5000)))
            l is PyVal.ListVal && (r is PyVal.NumVal || r is PyVal.BoolVal) -> {
                val times = r.asInt().coerceIn(0, 5000)
                val out = mutableListOf<PyVal>()
                repeat(times) { out.addAll(l.items) }
                PyVal.ListVal(out)
            }
            (l is PyVal.NumVal || l is PyVal.BoolVal) && r is PyVal.ListVal -> {
                val times = l.asInt().coerceIn(0, 5000)
                val out = mutableListOf<PyVal>()
                repeat(times) { out.addAll(r.items) }
                PyVal.ListVal(out)
            }
            l is PyVal.TupleVal && (r is PyVal.NumVal || r is PyVal.BoolVal) -> {
                val times = r.asInt().coerceIn(0, 5000)
                val out = mutableListOf<PyVal>()
                repeat(times) { out.addAll(l.items) }
                PyVal.TupleVal(out)
            }
            (l is PyVal.NumVal || l is PyVal.BoolVal) && r is PyVal.TupleVal -> {
                val times = l.asInt().coerceIn(0, 5000)
                val out = mutableListOf<PyVal>()
                repeat(times) { out.addAll(r.items) }
                PyVal.TupleVal(out)
            }
            else -> numResult(l.asDouble() * r.asDouble(), l, r)
        }
        "/" -> {
            val d = r.asDouble()
            if (d == 0.0) throw ScriptError("Zero se divide nahi kar sakte", errorType = "ZeroDivisionError")
            PyVal.NumVal(l.asDouble() / d, isInt = false)
        }
        "//" -> {
            val d = r.asDouble()
            if (d == 0.0) throw ScriptError("Zero se divide nahi kar sakte", errorType = "ZeroDivisionError")
            numResult(floor(l.asDouble() / d), l, r)
        }
        "%" -> {
            val a = l.asDouble()
            val b = r.asDouble()
            if (b == 0.0) throw ScriptError("Zero se modulo nahi kar sakte", errorType = "ZeroDivisionError")
            val pyMod = a - floor(a / b) * b
            numResult(if (pyMod == -0.0) 0.0 else pyMod, l, r)
        }
        "**" -> {
            val res = l.asDouble().pow(r.asDouble())
            val bothInt = isIntLike(l) && isIntLike(r)
            val expNonNeg = r.asDouble() >= 0.0
            PyVal.NumVal(res, isInt = bothInt && expNonNeg && floor(res) == res)
        }
        "&" -> when {
            l is PyVal.SetVal && r is PyVal.SetVal -> {
                val out = LinkedHashSet<PyDictKey>()
                l.items.forEach { if (it in r.items) out.add(it) }
                PyVal.SetVal(out, isFrozen = l.isFrozen)
            }
            l is PyVal.BoolVal && r is PyVal.BoolVal -> PyVal.BoolVal(l.v and r.v)
            else -> PyVal.NumVal((l.asLong() and r.asLong()).toDouble(), isInt = true)
        }
        "|" -> when {
            l is PyVal.DictVal && r is PyVal.DictVal -> {
                val merged = LinkedHashMap(l.entries)
                merged.putAll(r.entries)
                PyVal.DictVal(merged)
            }
            l is PyVal.SetVal && r is PyVal.SetVal -> {
                val out = LinkedHashSet(l.items)
                out.addAll(r.items)
                PyVal.SetVal(out, isFrozen = l.isFrozen)
            }
            l is PyVal.BoolVal && r is PyVal.BoolVal -> PyVal.BoolVal(l.v or r.v)
            else -> PyVal.NumVal((l.asLong() or r.asLong()).toDouble(), isInt = true)
        }
        "^" -> when {
            l is PyVal.SetVal && r is PyVal.SetVal -> {
                val out = LinkedHashSet<PyDictKey>()
                l.items.forEach { if (it !in r.items) out.add(it) }
                r.items.forEach { if (it !in l.items) out.add(it) }
                PyVal.SetVal(out, isFrozen = l.isFrozen)
            }
            l is PyVal.BoolVal && r is PyVal.BoolVal -> PyVal.BoolVal(l.v xor r.v)
            else -> PyVal.NumVal((l.asLong() xor r.asLong()).toDouble(), isInt = true)
        }
        "<<" -> {
            val shift = r.asInt()
            if (shift < 0) throw ScriptError("Negative shift count allowed nahi hai", errorType = "ValueError")
            PyVal.NumVal((l.asLong() shl shift).toDouble(), isInt = true)
        }
        ">>" -> {
            val shift = r.asInt()
            if (shift < 0) throw ScriptError("Negative shift count allowed nahi hai", errorType = "ValueError")
            PyVal.NumVal((l.asLong() shr shift).toDouble(), isInt = true)
        }
        "==" -> PyVal.BoolVal(valuesEqual(l, r))
        "!=" -> PyVal.BoolVal(!valuesEqual(l, r))
        "<" -> PyVal.BoolVal(
            if (l is PyVal.SetVal && r is PyVal.SetVal) l.items.size < r.items.size && l.items.all { it in r.items }
            else compareValues(l, r) < 0
        )
        "<=" -> PyVal.BoolVal(
            if (l is PyVal.SetVal && r is PyVal.SetVal) l.items.all { it in r.items }
            else compareValues(l, r) <= 0
        )
        ">" -> PyVal.BoolVal(
            if (l is PyVal.SetVal && r is PyVal.SetVal) l.items.size > r.items.size && r.items.all { it in l.items }
            else compareValues(l, r) > 0
        )
        ">=" -> PyVal.BoolVal(
            if (l is PyVal.SetVal && r is PyVal.SetVal) r.items.all { it in l.items }
            else compareValues(l, r) >= 0
        )
        "in" -> PyVal.BoolVal(containsValue(r, l))
        "not in" -> PyVal.BoolVal(!containsValue(r, l))
        "is" -> PyVal.BoolVal(valuesIdentical(l, r))
        "is not" -> PyVal.BoolVal(!valuesIdentical(l, r))
        else -> throw ScriptError("Unknown operator '$op'", errorType = "SyntaxError")
    }

    private fun isIntLike(v: PyVal): Boolean = (v is PyVal.NumVal && v.isInt) || v is PyVal.BoolVal

    internal fun valuesIdentical(a: PyVal, b: PyVal): Boolean = when {
        a === b -> true
        a is PyVal.NoneVal && b is PyVal.NoneVal -> true
        a is PyVal.BoolVal && b is PyVal.BoolVal -> a.v == b.v
        a is PyVal.NumVal && b is PyVal.NumVal -> a.isInt == b.isInt && a.v == b.v
        a is PyVal.StrVal && b is PyVal.StrVal -> a.v == b.v
        else -> false
    }

    private fun numResult(v: Double, l: PyVal, r: PyVal): PyVal.NumVal {
        val bothInt = isIntLike(l) && isIntLike(r)
        return PyVal.NumVal(v, isInt = bothInt && floor(v) == v)
    }

    internal fun valuesEqual(a: PyVal, b: PyVal): Boolean = when {
        a === b -> true
        a is PyVal.NoneVal && b is PyVal.NoneVal -> true
        a is PyVal.BoolVal && b is PyVal.BoolVal -> a.v == b.v
        a is PyVal.BoolVal && b is PyVal.NumVal -> (if (a.v) 1.0 else 0.0) == b.v
        a is PyVal.NumVal && b is PyVal.BoolVal -> a.v == (if (b.v) 1.0 else 0.0)
        a is PyVal.NumVal && b is PyVal.NumVal -> a.v == b.v
        a is PyVal.StrVal && b is PyVal.StrVal -> a.v == b.v
        a is PyVal.ListVal && b is PyVal.ListVal ->
            a.items.size == b.items.size && a.items.indices.all { valuesEqual(a.items[it], b.items[it]) }
        a is PyVal.TupleVal && b is PyVal.TupleVal ->
            a.items.size == b.items.size && a.items.indices.all { valuesEqual(a.items[it], b.items[it]) }
        a is PyVal.SetVal && b is PyVal.SetVal ->
            a.items.size == b.items.size && a.items.all { it in b.items }
        a is PyVal.DictVal && b is PyVal.DictVal ->
            a.entries.size == b.entries.size && a.entries.all { (k, v) -> b.entries[k]?.let { valuesEqual(v, it) } == true }
        else -> false
    }

    internal fun compareValues(a: PyVal, b: PyVal): Int = when {
        (a is PyVal.NumVal || a is PyVal.BoolVal) && (b is PyVal.NumVal || b is PyVal.BoolVal) ->
            a.asDouble().compareTo(b.asDouble())
        a is PyVal.StrVal && b is PyVal.StrVal -> a.v.compareTo(b.v)
        a is PyVal.ListVal && b is PyVal.ListVal -> compareSequences(a.items, b.items)
        a is PyVal.TupleVal && b is PyVal.TupleVal -> compareSequences(a.items, b.items)
        else -> throw ScriptError("'<'/'<=' comparison '${a.typeName()}' aur '${b.typeName()}' ke beech nahi ho sakta", errorType = "TypeError")
    }

    private fun compareSequences(a: List<PyVal>, b: List<PyVal>): Int {
        val m = minOf(a.size, b.size)
        for (i in 0 until m) {
            if (!valuesEqual(a[i], b[i])) return compareValues(a[i], b[i])
        }
        return a.size.compareTo(b.size)
    }

    private fun containsValue(container: PyVal, item: PyVal): Boolean = when (container) {
        is PyVal.StrVal -> {
            if (item !is PyVal.StrVal) throw ScriptError("'in <string>' ke liye string chahiye", errorType = "TypeError")
            container.v.contains(item.v)
        }
        is PyVal.ListVal -> container.items.any { valuesEqual(it, item) }
        is PyVal.TupleVal -> container.items.any { valuesEqual(it, item) }
        is PyVal.SetVal -> PyDictKey(item) in container.items
        is PyVal.DictVal -> container.entries.containsKey(PyDictKey(item))
        else -> throw ScriptError("'${container.typeName()}' iterable/container nahi hai", errorType = "TypeError")
    }

    private fun resolveIndex(raw: Int, size: Int, line: Int): Int {
        val idx = if (raw < 0) size + raw else raw
        if (idx < 0 || idx >= size) throw ScriptError("Index $raw range se bahar hai (size=$size)", line, errorType = "IndexError")
        return idx
    }

    private fun computeSliceIndices(size: Int, rawStart: Int?, rawStop: Int?, rawStep: Int?): List<Int> {
        val step = rawStep ?: 1
        if (step == 0) throw ScriptError("Slice step 0 nahi ho sakta", errorType = "ValueError")
        val indices = ArrayList<Int>()
        if (step > 0) {
            val s = (rawStart?.let { if (it < 0) size + it else it } ?: 0).coerceIn(0, size)
            val e = (rawStop?.let { if (it < 0) size + it else it } ?: size).coerceIn(0, size)
            var i = s
            while (i < e) { indices.add(i); i += step }
        } else {
            val s = (rawStart?.let { if (it < 0) size + it else it } ?: (size - 1)).coerceIn(-1, size - 1)
            val e = (rawStop?.let { if (it < 0) size + it else it } ?: -1).coerceIn(-1, size - 1)
            var i = s
            while (i > e) { indices.add(i); i += step }
        }
        return indices
    }

    private fun evalSlice(obj: PyVal, rawStart: Int?, rawStop: Int?, rawStep: Int? = null): PyVal {
        val size = when (obj) {
            is PyVal.StrVal -> obj.v.length
            is PyVal.ListVal -> obj.items.size
            is PyVal.TupleVal -> obj.items.size
            else -> throw ScriptError("Slicing sirf list/tuple/string par chalti hai", errorType = "TypeError")
        }
        val indices = computeSliceIndices(size, rawStart, rawStop, rawStep)
        return when (obj) {
            is PyVal.StrVal -> PyVal.StrVal(buildString(indices.size) { indices.forEach { append(obj.v[it]) } })
            is PyVal.ListVal -> PyVal.ListVal(indices.mapTo(mutableListOf()) { obj.items[it] })
            is PyVal.TupleVal -> PyVal.TupleVal(indices.map { obj.items[it] })
        }
    }

    internal fun toIterableList(v: PyVal, line: Int): List<PyVal> = when (v) {
        is PyVal.ListVal -> v.items.toList()
        is PyVal.TupleVal -> v.items
        is PyVal.SetVal -> v.items.map { it.value }
        is PyVal.DictVal -> v.entries.keys.map { it.value }
        is PyVal.StrVal -> v.v.map { PyVal.StrVal(it.toString()) }
        else -> throw ScriptError("Is value par loop nahi chal sakta: ${v.toRepr()}", line, errorType = "TypeError")
    }

    private fun callMethod(target: PyVal, name: String, args: List<PyVal>, kwArgs: Map<String, PyVal>): PyVal = when (target) {
        is PyVal.StrVal -> callStringMethod(target.v, name, args, kwArgs)
        is PyVal.ListVal -> callListMethod(target.items, name, args, kwArgs)
        is PyVal.TupleVal -> callTupleMethod(target.items, name, args)
        is PyVal.SetVal -> callSetMethod(target, name, args)
        is PyVal.DictVal -> callDictMethod(target.entries, name, args, kwArgs)
        else -> throw ScriptError("Method '.$name' '${target.typeName()}' par available nahi hai", errorType = "AttributeError")
    }

    private fun resolveStrBounds(len: Int, startArg: PyVal?, endArg: PyVal?): Pair<Int, Int> {
        val s = (startArg?.takeIf { it !is PyVal.NoneVal }?.asInt()?.let { if (it < 0) len + it else it } ?: 0).coerceIn(0, len)
        val e = (endArg?.takeIf { it !is PyVal.NoneVal }?.asInt()?.let { if (it < 0) len + it else it } ?: len).coerceIn(0, len)
        return s to e
    }

    private fun matchPrefixOrTuple(slice: String, arg: PyVal?, isStart: Boolean): Boolean {
        return when (arg) {
            is PyVal.StrVal -> if (isStart) slice.startsWith(arg.v) else slice.endsWith(arg.v)
            is PyVal.TupleVal -> arg.items.any { item ->
                if (item !is PyVal.StrVal) throw ScriptError("tuple elements strings hone chahiye", errorType = "TypeError")
                if (isStart) slice.startsWith(item.v) else slice.endsWith(item.v)
            }
            null -> false
            else -> throw ScriptError("startswith/endswith ke liye str ya tuple[str] chahiye", errorType = "TypeError")
        }
    }

    private fun callStringMethod(s: String, name: String, args: List<PyVal>, kwArgs: Map<String, PyVal>): PyVal = when (name) {
        "strip" -> {
            val chars = args.getOrNull(0)?.takeIf { it !is PyVal.NoneVal }?.toDisplayString()
            PyVal.StrVal(if (chars == null) s.trim() else s.trim { it in chars })
        }
        "lstrip" -> {
            val chars = args.getOrNull(0)?.takeIf { it !is PyVal.NoneVal }?.toDisplayString()
            PyVal.StrVal(if (chars == null) s.trimStart() else s.trimStart { it in chars })
        }
        "rstrip" -> {
            val chars = args.getOrNull(0)?.takeIf { it !is PyVal.NoneVal }?.toDisplayString()
            PyVal.StrVal(if (chars == null) s.trimEnd() else s.trimEnd { it in chars })
        }
        "upper" -> PyVal.StrVal(s.uppercase(Locale.ROOT))
        "lower" -> PyVal.StrVal(s.lowercase(Locale.ROOT))
        "casefold" -> PyVal.StrVal(s.lowercase(Locale.ROOT).replace("ß", "ss"))
        "title" -> PyVal.StrVal(buildString(s.length) {
            var newWord = true
            for (ch in s) {
                if (ch.isLetter()) {
                    append(if (newWord) ch.uppercaseChar() else ch.lowercaseChar())
                    newWord = false
                } else {
                    append(ch)
                    newWord = true
                }
            }
        })
        "istitle" -> {
            var hasCased = false
            var expectUpper = true
            var ok = true
            for (ch in s) {
                if (ch.isLetter()) {
                    hasCased = true
                    if (expectUpper && !ch.isUpperCase()) { ok = false; break }
                    if (!expectUpper && !ch.isLowerCase()) { ok = false; break }
                    expectUpper = false
                } else {
                    expectUpper = true
                }
            }
            PyVal.BoolVal(hasCased && ok)
        }
        "replace" -> {
            if (args.size < 2) throw ScriptError("replace(old, new, count=-1) ko kam se kam 2 args chahiye", errorType = "TypeError")
            val old = args[0].toDisplayString()
            val newStr = args[1].toDisplayString()
            val count = args.getOrNull(2)?.asInt() ?: -1
            if (count == 0) PyVal.StrVal(s)
            else if (old.isEmpty()) {
                val limit = if (count < 0) Int.MAX_VALUE else count
                val sb = StringBuilder()
                var done = 0
                if (done < limit) { sb.append(newStr); done++ }
                for (ch in s) {
                    sb.append(ch)
                    if (done < limit) { sb.append(newStr); done++ }
                }
                PyVal.StrVal(sb.toString())
            } else if (count < 0) {
                PyVal.StrVal(s.replace(old, newStr))
            } else {
                val sb = StringBuilder()
                var idx = 0
                var done = 0
                while (done < count) {
                    val f = s.indexOf(old, idx)
                    if (f < 0) break
                    sb.append(s, idx, f).append(newStr)
                    idx = f + old.length
                    done++
                }
                sb.append(s, idx, s.length)
                PyVal.StrVal(sb.toString())
            }
        }
        "split" -> {
            val sepArg = args.getOrNull(0) ?: kwArgs["sep"]
            val maxSplit = (args.getOrNull(1) ?: kwArgs["maxsplit"])?.asInt() ?: -1
            val sep = sepArg?.takeIf { it !is PyVal.NoneVal }?.toDisplayString()
            if (sep != null && sep.isEmpty()) throw ScriptError("empty separator", errorType = "ValueError")
            val parts = if (sep == null) {
                splitWhitespace(s, maxSplit, fromRight = false)
            } else {
                if (maxSplit < 0) s.split(sep) else s.split(sep, limit = maxSplit + 1)
            }
            PyVal.ListVal(parts.mapTo(mutableListOf()) { PyVal.StrVal(it) })
        }
        "rsplit" -> {
            val sepArg = args.getOrNull(0) ?: kwArgs["sep"]
            val maxSplit = (args.getOrNull(1) ?: kwArgs["maxsplit"])?.asInt() ?: -1
            val sep = sepArg?.takeIf { it !is PyVal.NoneVal }?.toDisplayString()
            if (sep != null && sep.isEmpty()) throw ScriptError("empty separator", errorType = "ValueError")
            val parts = if (sep == null) {
                splitWhitespace(s, maxSplit, fromRight = true)
            } else {
                splitRightExplicit(s, sep, maxSplit)
            }
            PyVal.ListVal(parts.mapTo(mutableListOf()) { PyVal.StrVal(it) })
        }
        "join" -> {
            if (args.isEmpty()) throw ScriptError("join(iterable) ko 1 arg chahiye", errorType = "TypeError")
            val items = toIterableList(args[0], 0)
            PyVal.StrVal(items.joinToString(s) {
                if (it !is PyVal.StrVal) throw ScriptError("join items strings hone chahiye, mila ${it.typeName()}", errorType = "TypeError")
                it.v
            })
        }
        "find" -> {
            val sub = args.getOrNull(0)?.toDisplayString() ?: throw ScriptError("find() ko substring chahiye", errorType = "TypeError")
            val (st, en) = resolveStrBounds(s.length, args.getOrNull(1), args.getOrNull(2))
            val res = if (st > en) -1 else {
                val idx = s.substring(st, en).indexOf(sub)
                if (idx < 0) -1 else st + idx
            }
            PyVal.NumVal(res.toDouble(), isInt = true)
        }
        "rfind" -> {
            val sub = args.getOrNull(0)?.toDisplayString() ?: throw ScriptError("rfind() ko substring chahiye", errorType = "TypeError")
            val (st, en) = resolveStrBounds(s.length, args.getOrNull(1), args.getOrNull(2))
            val res = if (st > en) -1 else {
                val idx = s.substring(st, en).lastIndexOf(sub)
                if (idx < 0) -1 else st + idx
            }
            PyVal.NumVal(res.toDouble(), isInt = true)
        }
        "index" -> {
            val sub = args.getOrNull(0)?.toDisplayString() ?: throw ScriptError("index() ko substring chahiye", errorType = "TypeError")
            val (st, en) = resolveStrBounds(s.length, args.getOrNull(1), args.getOrNull(2))
            val idx = if (st > en) -1 else s.substring(st, en).indexOf(sub)
            if (idx < 0) throw ScriptError("Substring '$sub' nahi mili", errorType = "ValueError")
            PyVal.NumVal((st + idx).toDouble(), isInt = true)
        }
        "rindex" -> {
            val sub = args.getOrNull(0)?.toDisplayString() ?: throw ScriptError("rindex() ko substring chahiye", errorType = "TypeError")
            val (st, en) = resolveStrBounds(s.length, args.getOrNull(1), args.getOrNull(2))
            val idx = if (st > en) -1 else s.substring(st, en).lastIndexOf(sub)
            if (idx < 0) throw ScriptError("Substring '$sub' nahi mili", errorType = "ValueError")
            PyVal.NumVal((st + idx).toDouble(), isInt = true)
        }
        "startswith" -> {
            val (st, en) = resolveStrBounds(s.length, args.getOrNull(1), args.getOrNull(2))
            val slice = if (st <= en) s.substring(st, en) else ""
            PyVal.BoolVal(st <= en && matchPrefixOrTuple(slice, args.getOrNull(0), isStart = true))
        }
        "endswith" -> {
            val (st, en) = resolveStrBounds(s.length, args.getOrNull(1), args.getOrNull(2))
            val slice = if (st <= en) s.substring(st, en) else ""
            PyVal.BoolVal(st <= en && matchPrefixOrTuple(slice, args.getOrNull(0), isStart = false))
        }
        "count" -> {
            val sub = args.getOrNull(0)?.toDisplayString() ?: throw ScriptError("count() ko substring chahiye", errorType = "TypeError")
            val (st, en) = resolveStrBounds(s.length, args.getOrNull(1), args.getOrNull(2))
            if (st > en) return PyVal.NumVal(0.0, true)
            val region = s.substring(st, en)
            if (sub.isEmpty()) PyVal.NumVal((region.length + 1).toDouble(), true)
            else {
                var idx = 0; var c = 0
                while (true) {
                    val f = region.indexOf(sub, idx)
                    if (f < 0) break
                    c++; idx = f + sub.length
                }
                PyVal.NumVal(c.toDouble(), true)
            }
        }
        "isdigit", "isdecimal" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isDigit() })
        "isalpha" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isLetter() })
        "isalnum" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isLetterOrDigit() })
        "isspace" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isWhitespace() })
        "islower" -> PyVal.BoolVal(s.any { it.isLetter() } && s.filter { it.isLetter() }.all { it.isLowerCase() })
        "isupper" -> PyVal.BoolVal(s.any { it.isLetter() } && s.filter { it.isLetter() }.all { it.isUpperCase() })
        "isnumeric" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isDigit() || Character.getNumericValue(it) >= 0 })
        "capitalize" -> PyVal.StrVal(s.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) })
        "swapcase" -> PyVal.StrVal(buildString(s.length) {
            s.forEach { ch -> append(if (ch.isUpperCase()) ch.lowercaseChar() else if (ch.isLowerCase()) ch.uppercaseChar() else ch) }
        })
        "expandtabs" -> {
            val tabSize = (args.getOrNull(0) ?: kwArgs["tabsize"])?.asInt()?.coerceAtLeast(0) ?: 8
            val sb = StringBuilder()
            var col = 0
            for (ch in s) {
                when (ch) {
                    '\t' -> if (tabSize > 0) {
                        val spaces = tabSize - (col % tabSize)
                        repeat(spaces) { sb.append(' ') }
                        col += spaces
                    }
                    '\n', '\r' -> { sb.append(ch); col = 0 }
                    else -> { sb.append(ch); col++ }
                }
            }
            PyVal.StrVal(sb.toString())
        }
        "zfill" -> {
            val width = args.getOrNull(0)?.asInt() ?: 0
            if (s.length >= width) PyVal.StrVal(s)
            else if (s.startsWith('-') || s.startsWith('+')) {
                PyVal.StrVal(s.first() + "0".repeat(width - s.length) + s.drop(1))
            } else PyVal.StrVal("0".repeat(width - s.length) + s)
        }
        "ljust" -> {
            val width = args.getOrNull(0)?.asInt() ?: 0
            val fill = args.getOrNull(1)?.toDisplayString()?.also {
                if (it.length != 1) throw ScriptError("Fill character length 1 honi chahiye", errorType = "TypeError")
            }?.first() ?: ' '
            PyVal.StrVal(if (s.length >= width) s else s + fill.toString().repeat(width - s.length))
        }
        "rjust" -> {
            val width = args.getOrNull(0)?.asInt() ?: 0
            val fill = args.getOrNull(1)?.toDisplayString()?.also {
                if (it.length != 1) throw ScriptError("Fill character length 1 honi chahiye", errorType = "TypeError")
            }?.first() ?: ' '
            PyVal.StrVal(if (s.length >= width) s else fill.toString().repeat(width - s.length) + s)
        }
        "center" -> {
            val width = args.getOrNull(0)?.asInt() ?: 0
            val fill = args.getOrNull(1)?.toDisplayString()?.also {
                if (it.length != 1) throw ScriptError("Fill character length 1 honi chahiye", errorType = "TypeError")
            }?.first() ?: ' '
            if (s.length >= width) PyVal.StrVal(s)
            else {
                val total = width - s.length
                val left = total / 2
                val right = total - left
                PyVal.StrVal(fill.toString().repeat(left) + s + fill.toString().repeat(right))
            }
        }
        "splitlines" -> {
            val keepEnds = (args.getOrNull(0) ?: kwArgs["keepends"])?.isTruthy() == true
            val out = mutableListOf<PyVal>()
            var i = 0
            var start = 0
            while (i < s.length) {
                if (s[i] == '\r' && i + 1 < s.length && s[i + 1] == '\n') {
                    val end = if (keepEnds) i + 2 else i
                    out.add(PyVal.StrVal(s.substring(start, end)))
                    i += 2; start = i
                } else if (s[i] == '\n' || s[i] == '\r') {
                    val end = if (keepEnds) i + 1 else i
                    out.add(PyVal.StrVal(s.substring(start, end)))
                    i++; start = i
                } else {
                    i++
                }
            }
            if (start < s.length) out.add(PyVal.StrVal(s.substring(start)))
            PyVal.ListVal(out)
        }
        "partition" -> {
            val sep = args.getOrNull(0)?.toDisplayString() ?: throw ScriptError("partition() ko separator chahiye", errorType = "TypeError")
            if (sep.isEmpty()) throw ScriptError("empty separator", errorType = "ValueError")
            val idx = s.indexOf(sep)
            val triple = if (idx < 0) listOf(s, "", "")
            else listOf(s.substring(0, idx), sep, s.substring(idx + sep.length))
            PyVal.TupleVal(triple.map { PyVal.StrVal(it) })
        }
        "rpartition" -> {
            val sep = args.getOrNull(0)?.toDisplayString() ?: throw ScriptError("rpartition() ko separator chahiye", errorType = "TypeError")
            if (sep.isEmpty()) throw ScriptError("empty separator", errorType = "ValueError")
            val idx = s.lastIndexOf(sep)
            val triple = if (idx < 0) listOf("", "", s)
            else listOf(s.substring(0, idx), sep, s.substring(idx + sep.length))
            PyVal.TupleVal(triple.map { PyVal.StrVal(it) })
        }
        "removeprefix" -> PyVal.StrVal(s.removePrefix(args.getOrNull(0)?.toDisplayString().orEmpty()))
        "removesuffix" -> PyVal.StrVal(s.removeSuffix(args.getOrNull(0)?.toDisplayString().orEmpty()))
        "format" -> PyVal.StrVal(formatTemplateString(s, args, kwArgs))
        else -> throw ScriptError("String method '.$name' supported nahi hai", errorType = "AttributeError")
    }

    private fun splitWhitespace(s: String, maxSplit: Int, fromRight: Boolean): List<String> {
        val trimmed = if (fromRight) s.trimEnd { it.isWhitespace() } else s.trimStart { it.isWhitespace() }
        if (trimmed.isEmpty()) return emptyList()
        if (maxSplit == 0) return listOf(trimmed)
        if (!fromRight) {
            val out = mutableListOf<String>()
            var i = 0
            while (i < trimmed.length) {
                while (i < trimmed.length && trimmed[i].isWhitespace()) i++
                if (i >= trimmed.length) break
                if (maxSplit > 0 && out.size >= maxSplit) {
                    out.add(trimmed.substring(i))
                    break
                }
                val start = i
                while (i < trimmed.length && !trimmed[i].isWhitespace()) i++
                out.add(trimmed.substring(start, i))
            }
            return out
        } else {
            val out = mutableListOf<String>()
            var i = trimmed.length - 1
            while (i >= 0) {
                while (i >= 0 && trimmed[i].isWhitespace()) i--
                if (i < 0) break
                if (maxSplit > 0 && out.size >= maxSplit) {
                    out.add(trimmed.substring(0, i + 1))
                    break
                }
                val end = i + 1
                while (i >= 0 && !trimmed[i].isWhitespace()) i--
                out.add(trimmed.substring(i + 1, end))
            }
            return out.reversed()
        }
    }

    private fun splitRightExplicit(s: String, sep: String, maxSplit: Int): List<String> {
        if (maxSplit < 0) return s.split(sep)
        if (maxSplit == 0) return listOf(s)
        val out = mutableListOf<String>()
        var end = s.length
        var splits = 0
        while (splits < maxSplit) {
            val searchFrom = end - sep.length
            val idx = if (searchFrom < 0) -1 else s.lastIndexOf(sep, searchFrom)
            if (idx < 0) break
            out.add(s.substring(idx + sep.length, end))
            end = idx
            splits++
        }
        out.add(s.substring(0, end))
        return out.reversed()
    }

    private fun formatTemplateString(tpl: String, posArgs: List<PyVal>, kwArgs: Map<String, PyVal>): String {
        val sb = StringBuilder()
        var autoIdx = 0
        var usedAuto = false
        var usedManual = false
        var i = 0
        while (i < tpl.length) {
            val c = tpl[i]
            when (c) {
                '{' -> {
                    if (i + 1 < tpl.length && tpl[i + 1] == '{') {
                        sb.append('{'); i += 2; continue
                    }
                    val close = tpl.indexOf('}', i + 1)
                    if (close < 0) throw ScriptError("str.format(): single '{' unclosed", errorType = "ValueError")
                    val inside = tpl.substring(i + 1, close)
                    var fieldSpec = inside
                    var conv: Char? = null
                    var fmtSpec = ""
                    val colon = inside.indexOf(':')
                    if (colon >= 0) {
                        fieldSpec = inside.substring(0, colon)
                        fmtSpec = inside.substring(colon + 1)
                    }
                    val bang = fieldSpec.indexOf('!')
                    if (bang >= 0) {
                        val cStr = fieldSpec.substring(bang + 1)
                        if (cStr !in listOf("s", "r", "a")) throw ScriptError("Invalid conversion '!$cStr'", errorType = "ValueError")
                        conv = cStr[0]
                        fieldSpec = fieldSpec.substring(0, bang)
                    }
                    // Support field name/index + optional [key] lookup like "{0[name]}" or "{row[cb]}"
                    val bracketIdx = fieldSpec.indexOf('[')
                    val rootName = if (bracketIdx >= 0) fieldSpec.substring(0, bracketIdx) else fieldSpec
                    var value: PyVal = when {
                        rootName.isEmpty() -> {
                            if (usedManual) throw ScriptError("Cannot switch from manual to automatic field numbering", errorType = "ValueError")
                            usedAuto = true
                            posArgs.getOrElse(autoIdx++) { throw ScriptError("str.format(): positional arg index out of range", errorType = "IndexError") }
                        }
                        rootName.all { it.isDigit() } -> {
                            if (usedAuto) throw ScriptError("Cannot switch from automatic to manual field numbering", errorType = "ValueError")
                            usedManual = true
                            val idx = rootName.toInt()
                            posArgs.getOrElse(idx) { throw ScriptError("str.format(): arg $idx missing", errorType = "IndexError") }
                        }
                        else -> kwArgs[rootName] ?: throw ScriptError("str.format(): key '$rootName' missing", errorType = "KeyError")
                    }
                    if (bracketIdx >= 0) {
                        var rest = fieldSpec.substring(bracketIdx)
                        while (rest.isNotEmpty()) {
                            if (!rest.startsWith("[")) break
                            val rb = rest.indexOf(']')
                            if (rb < 0) throw ScriptError("str.format(): missing ']'", errorType = "ValueError")
                            val kRaw = rest.substring(1, rb)
                            val keyVal: PyVal = kRaw.toLongOrNull()?.let {
                                if (value is PyVal.ListVal || value is PyVal.TupleVal) PyVal.NumVal(it.toDouble(), true)
                                else PyVal.StrVal(kRaw)
                            } ?: PyVal.StrVal(kRaw)
                            value = evalIndexAccess(value, keyVal, 0)
                            rest = rest.substring(rb + 1)
                        }
                    }
                    val converted = when (conv) {
                        'r' -> PyVal.StrVal(value.toRepr())
                        'a' -> PyVal.StrVal(value.toAsciiRepr())
                        's' -> PyVal.StrVal(value.toDisplayString())
                        else -> value
                    }
                    sb.append(if (fmtSpec.isNotEmpty()) formatPyValue(converted, fmtSpec) else converted.toDisplayString())
                    i = close + 1
                }
                '}' -> {
                    if (i + 1 < tpl.length && tpl[i + 1] == '}') {
                        sb.append('}'); i += 2
                    } else throw ScriptError("str.format(): single '}' found", errorType = "ValueError")
                }
                else -> { sb.append(c); i++ }
            }
        }
        return sb.toString()
    }

    private fun callListMethod(list: MutableList<PyVal>, name: String, args: List<PyVal>, kwArgs: Map<String, PyVal>): PyVal = when (name) {
        "append" -> { list.add(args.getOrNull(0) ?: PyVal.NoneVal); PyVal.NoneVal }
        "extend" -> {
            if (args.isNotEmpty()) list.addAll(toIterableList(args[0], 0))
            PyVal.NoneVal
        }
        "insert" -> {
            val rawIdx = args.getOrNull(0)?.asInt() ?: 0
            val idx = (if (rawIdx < 0) list.size + rawIdx else rawIdx).coerceIn(0, list.size)
            list.add(idx, args.getOrNull(1) ?: PyVal.NoneVal)
            PyVal.NoneVal
        }
        "index" -> {
            val target = args.getOrNull(0) ?: throw ScriptError("list.index() ko 1 arg chahiye", errorType = "TypeError")
            val (st, en) = resolveStrBounds(list.size, args.getOrNull(1), args.getOrNull(2))
            var found = -1
            for (i in st until en) {
                if (valuesEqual(list[i], target)) { found = i; break }
            }
            if (found < 0) throw ScriptError("Value list mein nahi mili", errorType = "ValueError")
            PyVal.NumVal(found.toDouble(), isInt = true)
        }
        "copy" -> PyVal.ListVal(list.toMutableList())
        "pop" -> {
            if (list.isEmpty()) throw ScriptError("Khali list se pop nahi kar sakte", errorType = "IndexError")
            val idx = if (args.isEmpty()) list.lastIndex else resolveIndex(args[0].asInt(), list.size, 0)
            list.removeAt(idx)
        }
        "remove" -> {
            val target = args.getOrNull(0) ?: throw ScriptError("list.remove() ko 1 arg chahiye", errorType = "TypeError")
            val idx = list.indexOfFirst { valuesEqual(it, target) }
            if (idx < 0) throw ScriptError("list.remove(x): value list me nahi hai", errorType = "ValueError")
            list.removeAt(idx)
            PyVal.NoneVal
        }
        "reverse" -> { list.reverse(); PyVal.NoneVal }
        "sort" -> {
            val keyFn = args.getOrNull(0)?.takeIf { it !is PyVal.NoneVal } ?: kwArgs["key"]?.takeIf { it !is PyVal.NoneVal }
            val reverse = (args.getOrNull(1) ?: kwArgs["reverse"])?.isTruthy() == true
            if (keyFn != null) {
                val keyed = list.map { item -> invokeCallable(keyFn, listOf(item)) to item }.toMutableList()
                keyed.sortWith { a, b -> compareValues(a.first, b.first) }
                if (reverse) keyed.reverse()
                list.clear()
                keyed.forEach { list.add(it.second) }
            } else {
                list.sortWith { a, b -> compareValues(a, b) }
                if (reverse) list.reverse()
            }
            PyVal.NoneVal
        }
        "count" -> {
            val target = args.getOrNull(0) ?: PyVal.NoneVal
            PyVal.NumVal(list.count { valuesEqual(it, target) }.toDouble(), true)
        }
        "clear" -> { list.clear(); PyVal.NoneVal }
        else -> throw ScriptError("List method '.$name' supported nahi hai", errorType = "AttributeError")
    }

    private fun callTupleMethod(items: List<PyVal>, name: String, args: List<PyVal>): PyVal = when (name) {
        "count" -> {
            val target = args.getOrNull(0) ?: throw ScriptError("tuple.count() ko 1 arg chahiye", errorType = "TypeError")
            PyVal.NumVal(items.count { valuesEqual(it, target) }.toDouble(), true)
        }
        "index" -> {
            val target = args.getOrNull(0) ?: throw ScriptError("tuple.index() ko 1 arg chahiye", errorType = "TypeError")
            val (st, en) = resolveStrBounds(items.size, args.getOrNull(1), args.getOrNull(2))
            var found = -1
            for (i in st until en) {
                if (valuesEqual(items[i], target)) { found = i; break }
            }
            if (found < 0) throw ScriptError("Value tuple mein nahi mili", errorType = "ValueError")
            PyVal.NumVal(found.toDouble(), isInt = true)
        }
        else -> throw ScriptError("Tuple method '.$name' supported nahi hai", errorType = "AttributeError")
    }

    private fun callSetMethod(target: PyVal.SetVal, name: String, args: List<PyVal>): PyVal {
        fun requireMutable() {
            if (target.isFrozen) throw ScriptError("frozenset par '$name' modify nahi ho sakta", errorType = "AttributeError")
        }
        return when (name) {
            "copy" -> PyVal.SetVal(LinkedHashSet(target.items), isFrozen = target.isFrozen)
            "union" -> {
                val out = LinkedHashSet(target.items)
                args.forEach { arg -> toIterableList(arg, 0).forEach { out.add(PyDictKey(it)) } }
                PyVal.SetVal(out, isFrozen = target.isFrozen)
            }
            "intersection" -> {
                var cur = LinkedHashSet(target.items)
                args.forEach { arg ->
                    val other = toIterableList(arg, 0).mapTo(HashSet()) { PyDictKey(it) }
                    cur = cur.filterTo(LinkedHashSet()) { it in other }
                }
                PyVal.SetVal(cur, isFrozen = target.isFrozen)
            }
            "difference" -> {
                val out = LinkedHashSet(target.items)
                args.forEach { arg -> toIterableList(arg, 0).forEach { out.remove(PyDictKey(it)) } }
                PyVal.SetVal(out, isFrozen = target.isFrozen)
            }
            "symmetric_difference" -> {
                val other = toIterableList(args.firstOrNull() ?: throw ScriptError("1 arg chahiye", errorType = "TypeError"), 0)
                    .mapTo(LinkedHashSet()) { PyDictKey(it) }
                val out = LinkedHashSet<PyDictKey>()
                target.items.forEach { if (it !in other) out.add(it) }
                other.forEach { if (it !in target.items) out.add(it) }
                PyVal.SetVal(out, isFrozen = target.isFrozen)
            }
            "issubset" -> {
                val other = toIterableList(args.firstOrNull() ?: throw ScriptError("1 arg chahiye", errorType = "TypeError"), 0)
                    .mapTo(HashSet()) { PyDictKey(it) }
                PyVal.BoolVal(target.items.all { it in other })
            }
            "issuperset" -> {
                val other = toIterableList(args.firstOrNull() ?: throw ScriptError("1 arg chahiye", errorType = "TypeError"), 0)
                PyVal.BoolVal(other.all { PyDictKey(it) in target.items })
            }
            "isdisjoint" -> {
                val other = toIterableList(args.firstOrNull() ?: throw ScriptError("1 arg chahiye", errorType = "TypeError"), 0)
                PyVal.BoolVal(other.none { PyDictKey(it) in target.items })
            }
            "add" -> {
                requireMutable()
                val item = args.firstOrNull() ?: throw ScriptError("add() ko 1 arg chahiye", errorType = "TypeError")
                target.items.add(PyDictKey(item))
                PyVal.NoneVal
            }
            "remove" -> {
                requireMutable()
                val item = args.firstOrNull() ?: throw ScriptError("remove() ko 1 arg chahiye", errorType = "TypeError")
                if (!target.items.remove(PyDictKey(item))) throw ScriptError("Element set mein nahi mila", errorType = "KeyError")
                PyVal.NoneVal
            }
            "discard" -> {
                requireMutable()
                val item = args.firstOrNull() ?: throw ScriptError("discard() ko 1 arg chahiye", errorType = "TypeError")
                target.items.remove(PyDictKey(item))
                PyVal.NoneVal
            }
            "pop" -> {
                requireMutable()
                val first = target.items.firstOrNull() ?: throw ScriptError("pop from an empty set", errorType = "KeyError")
                target.items.remove(first)
                first.value
            }
            "clear" -> { requireMutable(); target.items.clear(); PyVal.NoneVal }
            "update" -> {
                requireMutable()
                args.forEach { arg -> toIterableList(arg, 0).forEach { target.items.add(PyDictKey(it)) } }
                PyVal.NoneVal
            }
            "intersection_update" -> {
                requireMutable()
                args.forEach { arg ->
                    val other = toIterableList(arg, 0).mapTo(HashSet()) { PyDictKey(it) }
                    target.items.retainAll(other)
                }
                PyVal.NoneVal
            }
            "difference_update" -> {
                requireMutable()
                args.forEach { arg -> toIterableList(arg, 0).forEach { target.items.remove(PyDictKey(it)) } }
                PyVal.NoneVal
            }
            "symmetric_difference_update" -> {
                requireMutable()
                val other = toIterableList(args.firstOrNull() ?: throw ScriptError("1 arg chahiye", errorType = "TypeError"), 0)
                    .mapTo(LinkedHashSet()) { PyDictKey(it) }
                val out = LinkedHashSet<PyDictKey>()
                target.items.forEach { if (it !in other) out.add(it) }
                other.forEach { if (it !in target.items) out.add(it) }
                target.items.clear()
                target.items.addAll(out)
                PyVal.NoneVal
            }
            else -> throw ScriptError("Set method '.$name' supported nahi hai", errorType = "AttributeError")
        }
    }

    private fun callDictMethod(map: LinkedHashMap<PyDictKey, PyVal>, name: String, args: List<PyVal>, kwArgs: Map<String, PyVal>): PyVal = when (name) {
        "get" -> {
            val k = PyDictKey(args.getOrNull(0) ?: throw ScriptError("dict.get() ko key chahiye", errorType = "TypeError"))
            map[k] ?: args.getOrNull(1) ?: kwArgs["default"] ?: PyVal.NoneVal
        }
        "setdefault" -> {
            val k = PyDictKey(args.getOrNull(0) ?: throw ScriptError("dict.setdefault() ko key chahiye", errorType = "TypeError"))
            val def = args.getOrNull(1) ?: PyVal.NoneVal
            map.getOrPut(k) { def }
        }
        "update" -> {
            val other = args.getOrNull(0)
            if (other is PyVal.DictVal) {
                map.putAll(other.entries)
            } else if (other != null) {
                for (pair in toIterableList(other, 0)) {
                    val pairList = toIterableList(pair, 0)
                    if (pairList.size != 2) throw ScriptError("dict.update() pair length 2 honi chahiye", errorType = "ValueError")
                    map[PyDictKey(pairList[0])] = pairList[1]
                }
            }
            kwArgs.forEach { (k, v) -> map[PyDictKey(PyVal.StrVal(k))] = v }
            PyVal.NoneVal
        }
        "copy" -> PyVal.DictVal(LinkedHashMap(map))
        "keys" -> PyVal.ListVal(map.keys.mapTo(mutableListOf()) { it.value })
        "values" -> PyVal.ListVal(map.values.toMutableList())
        "items" -> PyVal.ListVal(map.entries.mapTo(mutableListOf()) { (k, v) ->
            PyVal.TupleVal(listOf(k.value, v))
        })
        "pop" -> {
            val rawK = args.getOrNull(0) ?: throw ScriptError("dict.pop() ko key chahiye", errorType = "TypeError")
            val k = PyDictKey(rawK)
            val removed = map.remove(k)
            when {
                removed != null -> removed
                args.size >= 2 -> args[1]
                else -> throw ScriptError("Key '${rawK.toRepr()}' dict mein nahi mili", errorType = "KeyError")
            }
        }
        "popitem" -> {
            val lastEntry = map.entries.lastOrNull() ?: throw ScriptError("popitem(): dictionary empty hai", errorType = "KeyError")
            val res = PyVal.TupleVal(listOf(lastEntry.key.value, lastEntry.value))
            map.remove(lastEntry.key)
            res
        }
        "clear" -> { map.clear(); PyVal.NoneVal }
        else -> throw ScriptError("Dict method '.$name' supported nahi hai", errorType = "AttributeError")
    }
}

private fun registerBuiltins(env: MutableMap<String, PyVal>) {
    fun reg(name: String, fn: (posArgs: List<PyVal>, kwArgs: Map<String, PyVal>, interp: PyInterpreter) -> PyVal) {
        env[name] = PyVal.BuiltinFunc(name, fn)
    }

    // Standard exception names so `raise ValueError(...)` & `except ValueError as e:` work seamlessly
    for (excName in listOf(
        "Exception", "BaseException", "ValueError", "TypeError", "KeyError",
        "IndexError", "ZeroDivisionError", "AssertionError", "RuntimeError",
        "NameError", "AttributeError", "RecursionError", "SyntaxError"
    )) {
        reg(excName) { args, _, _ ->
            PyVal.ExceptionVal(excName, args.joinToString(", ") { it.toDisplayString() })
        }
    }

    reg("len") { args, _, _ ->
        val a = args.firstOrNull() ?: throw ScriptError("len() ko 1 arg chahiye", errorType = "TypeError")
        val n = when (a) {
            is PyVal.StrVal -> a.v.length
            is PyVal.ListVal -> a.items.size
            is PyVal.TupleVal -> a.items.size
            is PyVal.SetVal -> a.items.size
            is PyVal.DictVal -> a.entries.size
            else -> throw ScriptError("len() '${a.typeName()}' par nahi chalta", errorType = "TypeError")
        }
        PyVal.NumVal(n.toDouble(), isInt = true)
    }
    reg("str") { args, _, _ ->
        val a = args.firstOrNull()
        PyVal.StrVal(
            when (a) {
                null -> ""
                PyVal.NoneVal -> "None"
                is PyVal.TupleVal -> a.toRepr()
                else -> a.toDisplayString()
            }
        )
    }
    reg("int") { args, kwArgs, _ ->
        val a = args.firstOrNull()
        val baseArg = args.getOrNull(1) ?: kwArgs["base"]
        if (a == null) return@reg PyVal.NumVal(0.0, true)
        if (baseArg != null) {
            if (a !is PyVal.StrVal) throw ScriptError("int() me non-string ke saath base convert nahi ho sakta", errorType = "TypeError")
            var b = baseArg.asInt()
            var s = a.v.trim().replace("_", "")
            var neg = false
            if (s.startsWith("-")) { neg = true; s = s.drop(1) }
            else if (s.startsWith("+")) { s = s.drop(1) }
            if (b == 0) {
                when {
                    s.startsWith("0x", true) -> { b = 16; s = s.drop(2) }
                    s.startsWith("0o", true) -> { b = 8; s = s.drop(2) }
                    s.startsWith("0b", true) -> { b = 2; s = s.drop(2) }
                    else -> b = 10
                }
            } else {
                if (b == 16 && s.startsWith("0x", true)) s = s.drop(2)
                if (b == 8 && s.startsWith("0o", true)) s = s.drop(2)
                if (b == 2 && s.startsWith("0b", true)) s = s.drop(2)
            }
            if (b !in 2..36) throw ScriptError("int() base 2..36 ya 0 hona chahiye", errorType = "ValueError")
            val parsed = s.toLongOrNull(b) ?: throw ScriptError("invalid literal for int() with base $b: '${a.v}'", errorType = "ValueError")
            val signed = if (neg) -parsed else parsed
            return@reg PyVal.NumVal(signed.toDouble(), isInt = true)
        }
        val n = when (a) {
            is PyVal.StrVal -> {
                val cleaned = a.v.trim().replace("_", "")
                if (cleaned.isEmpty()) throw ScriptError("invalid literal for int(): ''", errorType = "ValueError")
                cleaned.toLongOrNull()?.toDouble()
                    ?: cleaned.toDoubleOrNull()?.toLong()?.toDouble()
                    ?: throw ScriptError("int('${a.v}') invalid", errorType = "ValueError")
            }
            else -> a.asLong().toDouble()
        }
        PyVal.NumVal(n, isInt = true)
    }
    reg("float") { args, _, _ ->
        val a = args.firstOrNull() ?: return@reg PyVal.NumVal(0.0, false)
        val n = when (a) {
            is PyVal.StrVal -> a.v.trim().replace("_", "").let {
                if (it.isEmpty()) throw ScriptError("could not convert string to float: ''", errorType = "ValueError")
                when (it.lowercase(Locale.US)) {
                    "inf", "+inf", "infinity", "+infinity" -> Double.POSITIVE_INFINITY
                    "-inf", "-infinity" -> Double.NEGATIVE_INFINITY
                    "nan", "+nan", "-nan" -> Double.NaN
                    else -> it.toDoubleOrNull() ?: throw ScriptError("float('${a.v}') invalid", errorType = "ValueError")
                }
            }
            else -> a.asDouble()
        }
        PyVal.NumVal(n, isInt = false)
    }
    reg("bool") { args, _, _ -> PyVal.BoolVal(args.firstOrNull()?.isTruthy() == true) }
    reg("abs") { args, _, _ ->
        val a = args.firstOrNull() ?: throw ScriptError("abs() ko 1 arg chahiye", errorType = "TypeError")
        val d = abs(a.asDouble())
        PyVal.NumVal(d, isInt = (a is PyVal.NumVal && a.isInt) || a is PyVal.BoolVal)
    }
    reg("round") { args, kwArgs, _ ->
        val a = args.firstOrNull() ?: throw ScriptError("round() ko 1 arg chahiye", errorType = "TypeError")
        val x = a.asDouble()
        val ndigitsArg = args.getOrNull(1) ?: kwArgs["ndigits"]
        val bd = BigDecimal.valueOf(x)
        if (ndigitsArg == null || ndigitsArg is PyVal.NoneVal) {
            val rounded = bd.setScale(0, RoundingMode.HALF_EVEN).toDouble()
            PyVal.NumVal(rounded, isInt = true)
        } else {
            val digits = ndigitsArg.asInt()
            val scaled = bd.setScale(digits, RoundingMode.HALF_EVEN).toDouble()
            val keepInt = (a is PyVal.NumVal && a.isInt) || a is PyVal.BoolVal
            PyVal.NumVal(scaled, isInt = keepInt && digits <= 0)
        }
    }
    reg("sum") { args, kwArgs, interp ->
        val list = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("sum() ko iterable chahiye", errorType = "TypeError"), 0)
        val startVal = args.getOrNull(1) ?: kwArgs["start"]
        var acc = startVal?.asDouble() ?: 0.0
        var allInt = startVal == null || (startVal is PyVal.NumVal && startVal.isInt) || startVal is PyVal.BoolVal
        for (item in list) {
            if (item is PyVal.StrVal && item.v.isBlank()) continue
            val d = item.asDouble()
            if (item is PyVal.NumVal && !item.isInt) allInt = false
            acc += d
        }
        PyVal.NumVal(acc, isInt = allInt && floor(acc) == acc)
    }
    reg("min") { args, kwArgs, interp ->
        val keyFn = kwArgs["key"]?.takeIf { it !is PyVal.NoneVal }
        val defaultVal = kwArgs["default"]
        val list = when (args.size) {
            0 -> throw ScriptError("min() ko kam se kam 1 arg chahiye", errorType = "TypeError")
            1 -> interp.toIterableList(args[0], 0)
            else -> args
        }
        if (list.isEmpty()) return@reg defaultVal ?: throw ScriptError("min() iterable khali hai", errorType = "ValueError")
        if (keyFn != null) {
            list.minWith { a, b -> interp.compareValues(interp.invokeCallable(keyFn, listOf(a)), interp.invokeCallable(keyFn, listOf(b))) }
        } else {
            list.minWith { a, b -> interp.compareValues(a, b) }
        }
    }
    reg("max") { args, kwArgs, interp ->
        val keyFn = kwArgs["key"]?.takeIf { it !is PyVal.NoneVal }
        val defaultVal = kwArgs["default"]
        val list = when (args.size) {
            0 -> throw ScriptError("max() ko kam se kam 1 arg chahiye", errorType = "TypeError")
            1 -> interp.toIterableList(args[0], 0)
            else -> args
        }
        if (list.isEmpty()) return@reg defaultVal ?: throw ScriptError("max() iterable khali hai", errorType = "ValueError")
        if (keyFn != null) {
            list.maxWith { a, b -> interp.compareValues(interp.invokeCallable(keyFn, listOf(a)), interp.invokeCallable(keyFn, listOf(b))) }
        } else {
            list.maxWith { a, b -> interp.compareValues(a, b) }
        }
    }
    reg("list") { args, _, interp ->
        if (args.isEmpty()) PyVal.ListVal(mutableListOf())
        else PyVal.ListVal(interp.toIterableList(args[0], 0).toMutableList())
    }
    reg("tuple") { args, _, interp ->
        if (args.isEmpty()) PyVal.TupleVal(emptyList())
        else PyVal.TupleVal(interp.toIterableList(args[0], 0))
    }
    reg("dict") { args, kwArgs, interp ->
        val m = linkedMapOf<PyDictKey, PyVal>()
        val first = args.firstOrNull()
        if (first is PyVal.DictVal) {
            m.putAll(first.entries)
        } else if (first != null) {
            for (pair in interp.toIterableList(first, 0)) {
                val p = interp.toIterableList(pair, 0)
                if (p.size != 2) throw ScriptError("dict() sequence element length 2 honi chahiye", errorType = "ValueError")
                m[PyDictKey(p[0])] = p[1]
            }
        }
        kwArgs.forEach { (k, v) -> m[PyDictKey(PyVal.StrVal(k))] = v }
        PyVal.DictVal(m)
    }
    reg("set") { args, _, interp ->
        val out = LinkedHashSet<PyDictKey>()
        if (args.isNotEmpty()) {
            for (item in interp.toIterableList(args[0], 0)) out.add(PyDictKey(item))
        }
        PyVal.SetVal(out, isFrozen = false)
    }
    reg("frozenset") { args, _, interp ->
        val out = LinkedHashSet<PyDictKey>()
        if (args.isNotEmpty()) {
            for (item in interp.toIterableList(args[0], 0)) out.add(PyDictKey(item))
        }
        PyVal.SetVal(out, isFrozen = true)
    }
    reg("sorted") { args, kwArgs, interp ->
        val items = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("sorted() ko iterable chahiye", errorType = "TypeError"), 0)
        val keyFn = args.getOrNull(1)?.takeIf { it !is PyVal.NoneVal } ?: kwArgs["key"]?.takeIf { it !is PyVal.NoneVal }
        val reverse = (args.getOrNull(2) ?: kwArgs["reverse"])?.isTruthy() == true
        val out = if (keyFn != null) {
            val keyed = items.map { interp.invokeCallable(keyFn, listOf(it)) to it }.toMutableList()
            keyed.sortWith { a, b -> interp.compareValues(a.first, b.first) }
            if (reverse) keyed.reverse()
            keyed.mapTo(mutableListOf()) { it.second }
        } else {
            items.toMutableList().apply {
                sortWith { a, b -> interp.compareValues(a, b) }
                if (reverse) reverse()
            }
        }
        PyVal.ListVal(out)
    }
    reg("reversed") { args, _, interp ->
        val items = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("reversed() ko 1 arg chahiye", errorType = "TypeError"), 0)
        PyVal.ListVal(items.reversed().toMutableList())
    }
    reg("range") { args, _, _ ->
        val start: Int; val stop: Int; val step: Int
        when (args.size) {
            1 -> { start = 0; stop = args[0].asInt(); step = 1 }
            2 -> { start = args[0].asInt(); stop = args[1].asInt(); step = 1 }
            3 -> { start = args[0].asInt(); stop = args[1].asInt(); step = args[2].asInt() }
            else -> throw ScriptError("range() ko 1..3 args chahiye", errorType = "TypeError")
        }
        if (step == 0) throw ScriptError("range() step 0 nahi ho sakta", errorType = "ValueError")
        val out = mutableListOf<PyVal>()
        var i = start
        while (if (step > 0) i < stop else i > stop) {
            out.add(PyVal.NumVal(i.toDouble(), true))
            i += step
            if (out.size > 10_000) throw ScriptError("range() bahut bada hai (max 10000)", errorType = "ValueError")
        }
        PyVal.ListVal(out)
    }
    reg("enumerate") { args, kwArgs, interp ->
        val items = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("enumerate() ko iterable chahiye", errorType = "TypeError"), 0)
        val start = (args.getOrNull(1) ?: kwArgs["start"])?.asInt() ?: 0
        PyVal.ListVal(items.mapIndexedTo(mutableListOf()) { idx, v ->
            PyVal.TupleVal(listOf(PyVal.NumVal((start + idx).toDouble(), true), v))
        })
    }
    reg("zip") { args, _, interp ->
        if (args.isEmpty()) return@reg PyVal.ListVal(mutableListOf())
        val lists = args.map { interp.toIterableList(it, 0) }
        val minLen = lists.minOf { it.size }
        PyVal.ListVal((0 until minLen).mapTo(mutableListOf()) { i ->
            PyVal.TupleVal(lists.map { it[i] })
        })
    }
    reg("any") { args, _, interp ->
        val items = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("any() ko 1 arg chahiye", errorType = "TypeError"), 0)
        PyVal.BoolVal(items.any { it.isTruthy() })
    }
    reg("all") { args, _, interp ->
        val items = interp.toIterableList(args.firstOrNull() ?: throw ScriptError("all() ko 1 arg chahiye", errorType = "TypeError"), 0)
        PyVal.BoolVal(items.all { it.isTruthy() })
    }
    reg("map") { args, _, interp ->
        if (args.size < 2) throw ScriptError("map(fn, *iterables) ko kam se kam 2 args chahiye", errorType = "TypeError")
        val fn = args[0]
        val lists = args.drop(1).map { interp.toIterableList(it, 0) }
        val minLen = lists.minOf { it.size }
        PyVal.ListVal((0 until minLen).mapTo(mutableListOf()) { i ->
            interp.invokeCallable(fn, lists.map { it[i] })
        })
    }
    reg("filter") { args, _, interp ->
        if (args.size < 2) throw ScriptError("filter(fn, iterable) ko 2 args chahiye", errorType = "TypeError")
        val fn = args[0]
        val items = interp.toIterableList(args[1], 0)
        val out = mutableListOf<PyVal>()
        for (it in items) {
            val keep = if (fn is PyVal.NoneVal) it.isTruthy() else interp.invokeCallable(fn, listOf(it)).isTruthy()
            if (keep) out.add(it)
        }
        PyVal.ListVal(out)
    }
    reg("repr") { args, _, _ -> PyVal.StrVal((args.firstOrNull() ?: PyVal.NoneVal).toRepr()) }
    reg("ascii") { args, _, _ -> PyVal.StrVal((args.firstOrNull() ?: PyVal.NoneVal).toAsciiRepr()) }
    reg("ord") { args, _, _ ->
        val s = args.firstOrNull()?.toDisplayString().orEmpty()
        if (s.length != 1) throw ScriptError("ord() ko single character string chahiye", errorType = "TypeError")
        PyVal.NumVal(s[0].code.toDouble(), isInt = true)
    }
    reg("chr") { args, _, _ ->
        val code = args.firstOrNull()?.asInt() ?: throw ScriptError("chr() ko integer chahiye", errorType = "TypeError")
        if (code !in 0..0x10FFFF) throw ScriptError("chr($code) valid Unicode code point nahi hai", errorType = "ValueError")
        PyVal.StrVal(String(Character.toChars(code)))
    }
    reg("bin") { args, _, _ ->
        val v = args.firstOrNull()?.asLong() ?: throw ScriptError("bin() ko integer chahiye", errorType = "TypeError")
        val sign = if (v < 0) "-" else ""
        PyVal.StrVal("${sign}0b${abs(v).toString(2)}")
    }
    reg("oct") { args, _, _ ->
        val v = args.firstOrNull()?.asLong() ?: throw ScriptError("oct() ko integer chahiye", errorType = "TypeError")
        val sign = if (v < 0) "-" else ""
        PyVal.StrVal("${sign}0o${abs(v).toString(8)}")
    }
    reg("hex") { args, _, _ ->
        val v = args.firstOrNull()?.asLong() ?: throw ScriptError("hex() ko integer chahiye", errorType = "TypeError")
        val sign = if (v < 0) "-" else ""
        PyVal.StrVal("${sign}0x${abs(v).toString(16)}")
    }
    reg("callable") { args, _, _ ->
        val v = args.firstOrNull()
        PyVal.BoolVal(v is PyVal.BuiltinFunc || v is PyVal.UserFunc || v is PyVal.LambdaFunc)
    }
    reg("id") { args, _, _ ->
        val v = args.firstOrNull() ?: PyVal.NoneVal
        PyVal.NumVal(System.identityHashCode(v).toDouble(), isInt = true)
    }
    reg("pow") { args, _, _ ->
        if (args.size < 2) throw ScriptError("pow(a, b) ko 2 args chahiye", errorType = "TypeError")
        val a0 = args[0]
        val a1 = args[1]
        val a = a0.asDouble()
        val b = a1.asDouble()
        val mod = args.getOrNull(2)?.asDouble()
        val bothInt = ((a0 is PyVal.NumVal && a0.isInt) || a0 is PyVal.BoolVal) &&
            ((a1 is PyVal.NumVal && a1.isInt) || a1 is PyVal.BoolVal)
        val raw = a.pow(b)
        if (mod != null) {
            if (mod == 0.0) throw ScriptError("Zero se modulo nahi kar sakte", errorType = "ZeroDivisionError")
            val m = ((raw % mod) + mod) % mod
            PyVal.NumVal(m, isInt = bothInt && floor(raw) == raw)
        } else {
            PyVal.NumVal(raw, isInt = bothInt && b >= 0 && floor(raw) == raw)
        }
    }
    reg("divmod") { args, _, _ ->
        if (args.size < 2) throw ScriptError("divmod(a, b) ko 2 args chahiye", errorType = "TypeError")
        val a0 = args[0]
        val a1 = args[1]
        val a = a0.asDouble()
        val b = a1.asDouble()
        if (b == 0.0) throw ScriptError("Zero se divide nahi kar sakte", errorType = "ZeroDivisionError")
        val q = floor(a / b)
        val r = a - q * b
        val bothInt = ((a0 is PyVal.NumVal && a0.isInt) || a0 is PyVal.BoolVal) &&
            ((a1 is PyVal.NumVal && a1.isInt) || a1 is PyVal.BoolVal)
        PyVal.TupleVal(listOf(PyVal.NumVal(q, bothInt), PyVal.NumVal(r, bothInt && floor(r) == r)))
    }
    reg("format") { args, _, _ ->
        val v = args.firstOrNull() ?: PyVal.NoneVal
        val spec = args.getOrNull(1)?.toDisplayString().orEmpty()
        PyVal.StrVal(if (spec.isEmpty()) v.toDisplayString() else formatPyValue(v, spec))
    }
    reg("type") { args, _, _ ->
        val v = args.firstOrNull() ?: PyVal.NoneVal
        PyVal.StrVal(v.typeName())
    }
    reg("isinstance") { args, _, _ ->
        if (args.size < 2) return@reg PyVal.BoolVal(false)
        val v = args[0]
        fun matchesOne(t: PyVal): Boolean {
            val typeName = when (t) {
                is PyVal.BuiltinFunc -> t.name
                is PyVal.StrVal -> t.v
                is PyVal.TupleVal -> return t.items.any { matchesOne(it) }
                else -> ""
            }
            return when (typeName) {
                "str" -> v is PyVal.StrVal
                "int" -> (v is PyVal.NumVal && v.isInt) || v is PyVal.BoolVal
                "float" -> v is PyVal.NumVal && !v.isInt
                "bool" -> v is PyVal.BoolVal
                "list" -> v is PyVal.ListVal
                "tuple" -> v is PyVal.TupleVal
                "set" -> v is PyVal.SetVal && !v.isFrozen
                "frozenset" -> v is PyVal.SetVal && v.isFrozen
                "dict" -> v is PyVal.DictVal
                "None", "NoneType" -> v is PyVal.NoneVal
                "Exception", "BaseException" -> v is PyVal.ExceptionVal
                else -> v is PyVal.ExceptionVal && v.excType == typeName
            }
        }
        PyVal.BoolVal(matchesOne(args[1]))
    }
    reg("print") { args, kwArgs, interp ->
        kwArgs.keys.forEach { k ->
            if (k != "sep" && k != "end") {
                throw ScriptError("print() ko unexpected keyword argument '$k' mila", errorType = "TypeError")
            }
        }
        val sep = kwArgs["sep"]?.let {
            if (it is PyVal.NoneVal) " " else it.toDisplayString()
        } ?: " "
        val end = kwArgs["end"]?.let {
            if (it is PyVal.NoneVal) "\n" else it.toDisplayString()
        } ?: "\n"
        interp.printBuffer.append(args.joinToString(sep) { it.toDisplayString() })
        interp.printBuffer.append(end)
        PyVal.NoneVal
    }
    // Regex helpers
    reg("re_find") { args, _, _ ->
        if (args.size < 2) throw ScriptError("re_find(pattern, text) ko 2 args chahiye", errorType = "TypeError")
        val rx = runCatching { Regex(args[0].toDisplayString()) }.getOrElse { throw ScriptError("Invalid regex: ${it.message}", errorType = "ValueError") }
        PyVal.ListVal(rx.findAll(args[1].toDisplayString()).mapTo(mutableListOf()) { PyVal.StrVal(it.value) })
    }
    reg("re_sub") { args, _, _ ->
        if (args.size < 3) throw ScriptError("re_sub(pattern, repl, text) ko 3 args chahiye", errorType = "TypeError")
        val rx = runCatching { Regex(args[0].toDisplayString()) }.getOrElse { throw ScriptError("Invalid regex: ${it.message}", errorType = "ValueError") }
        PyVal.StrVal(rx.replace(args[2].toDisplayString(), args[1].toDisplayString()))
    }
    reg("re_match") { args, _, _ ->
        if (args.size < 2) throw ScriptError("re_match(pattern, text) ko 2 args chahiye", errorType = "TypeError")
        val rx = runCatching { Regex(args[0].toDisplayString()) }.getOrElse { throw ScriptError("Invalid regex: ${it.message}", errorType = "ValueError") }
        PyVal.BoolVal(rx.containsMatchIn(args[1].toDisplayString()))
    }
    // Substation time helpers
    reg("hhmm_to_min") { args, _, _ ->
        val mins = parseHhmmToMin(args.firstOrNull()?.toDisplayString().orEmpty()) ?: -1
        PyVal.NumVal(mins.toDouble(), isInt = true)
    }
    reg("min_to_hhmm") { args, _, _ ->
        val m = args.firstOrNull()?.asInt()?.coerceAtLeast(0) ?: 0
        PyVal.StrVal(minutesToHHMM(m))
    }
    reg("time_diff") { args, _, _ ->
        if (args.size < 2) throw ScriptError("time_diff(se, tak) ko 2 args chahiye", errorType = "TypeError")
        val s = parseHhmmToMin(args[0].toDisplayString())
        val e = parseHhmmToMin(args[1].toDisplayString())
        if (s == null || e == null) PyVal.StrVal("")
        else {
            val diff = if (e >= s) e - s else (1440 - s + e)
            PyVal.StrVal(minutesToHHMM(diff))
        }
    }
    reg("hhmm") { args, _, _ ->
        val m = args.firstOrNull()?.asInt()?.coerceAtLeast(0) ?: 0
        PyVal.StrVal(minutesToHHMM(m))
    }
    reg("minutes") { args, _, _ ->
        val m = parseHhmmToMin(args.firstOrNull()?.toDisplayString().orEmpty()) ?: 0
        PyVal.NumVal(m.toDouble(), isInt = true)
    }
    reg("fmt_dur") { args, _, _ ->
        val m = args.firstOrNull()?.asInt()?.coerceAtLeast(0) ?: 0
        PyVal.StrVal(minutesToHHMM(m))
    }
    reg("dot_fmt") { args, _, _ ->
        val raw = args.firstOrNull()?.toDisplayString().orEmpty().trim()
        val m = parseHhmmToMin(raw)
        if (m != null) PyVal.StrVal(String.format(Locale.US, "%d.%02d", m / 60, m % 60))
        else PyVal.StrVal(raw)
    }
    reg("safe_int") { args, _, _ ->
        val def = args.getOrNull(1)?.asInt() ?: 0
        val parsed = when (val a = args.firstOrNull()) {
            is PyVal.NumVal -> a.v.toInt()
            is PyVal.BoolVal -> if (a.v) 1 else 0
            is PyVal.StrVal -> a.v.trim().replace(",", "").toDoubleOrNull()?.toInt() ?: def
            else -> def
        }
        PyVal.NumVal(parsed.toDouble(), isInt = true)
    }
    reg("safe_float") { args, _, _ ->
        val def = args.getOrNull(1)?.asDouble() ?: 0.0
        val parsed = when (val a = args.firstOrNull()) {
            is PyVal.NumVal -> a.v
            is PyVal.BoolVal -> if (a.v) 1.0 else 0.0
            is PyVal.StrVal -> a.v.trim().replace(",", "").toDoubleOrNull() ?: def
            else -> def
        }
        PyVal.NumVal(parsed, isInt = false)
    }
    reg("join_non_empty") { args, _, interp ->
        val sep = args.getOrNull(0)?.toDisplayString() ?: ", "
        val items = args.getOrNull(1)?.let { interp.toIterableList(it, 0) }.orEmpty()
        PyVal.StrVal(
            items.filter { it !is PyVal.NoneVal }
                .map { it.toDisplayString().trim() }
                .filter { it.isNotEmpty() }
                .joinToString(sep)
        )
    }
    reg("unique") { args, _, interp ->
        val items = args.getOrNull(0)?.let { interp.toIterableList(it, 0) }.orEmpty()
        val out = mutableListOf<PyVal>()
        for (it in items) {
            if (out.none { ex -> interp.valuesEqual(ex, it) }) out.add(it)
        }
        PyVal.ListVal(out)
    }
    reg("contains") { args, _, interp ->
        if (args.size < 2) PyVal.BoolVal(false)
        else {
            val haystack = args[0]
            val needle = args[1]
            val found = when (haystack) {
                is PyVal.StrVal -> haystack.v.contains(needle.toDisplayString(), ignoreCase = true)
                is PyVal.ListVal -> haystack.items.any { it.toDisplayString().equals(needle.toDisplayString(), ignoreCase = true) }
                is PyVal.TupleVal -> haystack.items.any { it.toDisplayString().equals(needle.toDisplayString(), ignoreCase = true) }
                is PyVal.SetVal -> haystack.items.any { it.value.toDisplayString().equals(needle.toDisplayString(), ignoreCase = true) }
                is PyVal.DictVal -> haystack.entries.keys.any { interp.valuesEqual(it.value, needle) || it.value.toDisplayString() == needle.toDisplayString() }
                else -> false
            }
            PyVal.BoolVal(found)
        }
    }
    reg("to_dict") { args, _, interp ->
        val items = args.getOrNull(0)?.let { interp.toIterableList(it, 0) }.orEmpty()
        val m = linkedMapOf<PyDictKey, PyVal>()
        for (pair in items) {
            val p = interp.toIterableList(pair, 0)
            if (p.size >= 2) {
                m[PyDictKey(p[0])] = p[1]
            }
        }
        PyVal.DictVal(m)
    }
}

private val FORMAT_SPEC_RX = Regex(
    """^(?:(.)?([<>^=]))?([+\- ])?(#)?(0)?(\d+)?(,|_)?(?:\.(\d+))?([bcdeEfFgGnosxX%])?$"""
)

internal fun formatPyValue(value: PyVal, spec: String): String {
    if (spec.isEmpty()) return value.toDisplayString()
    val m = FORMAT_SPEC_RX.matchEntire(spec)
        ?: throw ScriptError("Invalid f-string format spec ':$spec'", errorType = "ValueError")
    val fillGroup = m.groupValues[1]
    val align = m.groupValues[2]
    val sign = m.groupValues[3]
    val zeroPad = m.groupValues[5] == "0"
    val width = m.groupValues[6].toIntOrNull() ?: 0
    val grouping = m.groupValues[7]
    val precision = m.groupValues[8].toIntOrNull()
    val type = m.groupValues[9]

    val rawStr = when (type) {
        "d" -> {
            val v = value.asDouble().roundToLong()
            val signStr = when {
                v < 0 -> "-"
                sign == "+" -> "+"
                sign == " " -> " "
                else -> ""
            }
            val digits = abs(v).toString()
            val grouped = if (grouping.isNotEmpty()) insertGrouping(digits, grouping[0]) else digits
            if (zeroPad && align.isEmpty() && width > signStr.length + grouped.length) {
                signStr + "0".repeat(width - signStr.length - grouped.length) + grouped
            } else signStr + grouped
        }
        "f", "F", "e", "E", "g", "G", "%" -> {
            val baseVal = if (type == "%") value.asDouble() * 100.0 else value.asDouble()
            val prec = precision ?: 6
            val fmtType = when (type) {
                "%" -> "f"
                "F" -> "f"
                else -> type
            }
            val signStr = when {
                baseVal < 0 -> "-"
                sign == "+" -> "+"
                sign == " " -> " "
                else -> ""
            }
            val formattedAbs = String.format(Locale.US, "%.${prec}${fmtType}", abs(baseVal))
            val parts = formattedAbs.split('.', limit = 2)
            val intPart = if (grouping.isNotEmpty()) insertGrouping(parts[0], grouping[0]) else parts[0]
            val body = if (parts.size == 2) "$intPart.${parts[1]}" else intPart
            val suffix = if (type == "%") "%" else ""
            val upperBody = if (type == "F" || type == "E" || type == "G") body.uppercase(Locale.US) else body
            if (zeroPad && align.isEmpty() && width > signStr.length + upperBody.length + suffix.length) {
                signStr + "0".repeat(width - signStr.length - upperBody.length - suffix.length) + upperBody + suffix
            } else signStr + upperBody + suffix
        }
        "x", "X", "o", "b" -> {
            val v = value.asDouble().roundToLong()
            val signStr = when {
                v < 0 -> "-"
                sign == "+" -> "+"
                sign == " " -> " "
                else -> ""
            }
            val radix = when (type) { "x", "X" -> 16; "o" -> 8; else -> 2 }
            val digits = abs(v).toString(radix).let { if (type == "X") it.uppercase(Locale.US) else it }
            val prefix = if (m.groupValues[4] == "#") when (type) { "x" -> "0x"; "X" -> "0X"; "o" -> "0o"; else -> "0b" } else ""
            if (zeroPad && align.isEmpty() && width > signStr.length + prefix.length + digits.length) {
                signStr + prefix + "0".repeat(width - signStr.length - prefix.length - digits.length) + digits
            } else signStr + prefix + digits
        }
        "c" -> value.asInt().toChar().toString()
        "s" -> {
            val s = value.toDisplayString()
            if (precision != null && s.length > precision) s.substring(0, precision) else s
        }
        else -> {
            if (value is PyVal.NumVal && (precision != null || zeroPad || grouping.isNotEmpty() || sign.isNotEmpty())) {
                val fallbackType = if (value.isInt && precision == null) "d" else "f"
                return formatPyValue(value, spec + fallbackType)
            }
            val s = value.toDisplayString()
            if (precision != null && s.length > precision) s.substring(0, precision) else s
        }
    }

    if (rawStr.length >= width) return rawStr
    val fill = if (fillGroup.isNotEmpty()) fillGroup[0] else if (zeroPad && align.isEmpty()) '0' else ' '
    val padCount = width - rawStr.length
    val effectiveAlign = align.ifEmpty { if (value is PyVal.NumVal) ">" else "<" }
    return when (effectiveAlign) {
        "<" -> rawStr + fill.toString().repeat(padCount)
        "^" -> {
            val left = padCount / 2
            val right = padCount - left
            fill.toString().repeat(left) + rawStr + fill.toString().repeat(right)
        }
        else -> fill.toString().repeat(padCount) + rawStr
    }
}

private fun insertGrouping(digits: String, sep: Char): String {
    if (digits.length <= 3) return digits
    val sb = StringBuilder(digits.length + digits.length / 3)
    var count = 0
    for (i in digits.length - 1 downTo 0) {
        sb.append(digits[i])
        count++
        if (count % 3 == 0 && i > 0) sb.append(sep)
    }
    return sb.reverse().toString()
}

private fun parseHhmmToMin(raw: String): Int? {
    val clean = raw.trim().replace(":", "")
    if (clean.length != 4 || !clean.all { it.isDigit() }) return null
    val h = clean.substring(0, 2).toInt()
    val m = clean.substring(2, 4).toInt()
    if (h !in 0..24 || m !in 0..59 || (h == 24 && m > 0)) return null
    return h * 60 + m
}
