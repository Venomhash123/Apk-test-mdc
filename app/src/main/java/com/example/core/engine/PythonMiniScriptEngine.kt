package com.example.core.engine

import com.example.core.model.CustomTokenConfig
import com.example.core.model.ScriptTokenSpec

/**
 * Pure-Kotlin offline Python-style Mini-Script Engine.
 *
 * Prepares Substation Toolkit data sources (`register`, `report33`, `events`, `feeders`,
 * `tabs`, `tokens`, `remarks`, `meta`) and executes scripts inside a lightweight,
 * zero-native-binary sandbox with step-count and recursion-depth guards.
 */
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
        val interpreter = PyInterpreter(maxSteps)
        return try {
            val lexTokens = PyLexer(spec.code).tokenize()
            val stmts = PyParser(lexTokens).parseProgram()

            val envVars = HashMap<String, PyVal>()
            if (context != null) {
                val needed = detectReferencedSources(spec.code)
                populateContextSources(envVars, context, allTokensByKey, visiting, selfKeyLower, needed)
            } else {
                envVars["register"] = PyVal.ListVal(ArrayList())
                envVars["report33"] = PyVal.ListVal(ArrayList())
                envVars["events"] = PyVal.ListVal(ArrayList())
                envVars["feeders"] = PyVal.ListVal(ArrayList())
                envVars["tabs"] = PyVal.DictVal(LinkedHashMap())
                envVars["tokens"] = PyVal.DictVal(LinkedHashMap())
                envVars["remarks"] = PyVal.DictVal(LinkedHashMap())
                envVars["meta"] = PyVal.DictVal(LinkedHashMap())
            }

            val cleanParams = spec.params.map { it.trim() }.filter { it.isNotEmpty() }
            cleanParams.forEachIndexed { idx, pName ->
                val v = callArgs?.getOrNull(idx) ?: spec.testArgs.getOrNull(idx).orEmpty()
                envVars[pName] = PyVal.StrVal(v)
            }

            val (outStr, rawVal) = interpreter.execute(stmts, envVars)
            EvalOutcome(
                runResult = RunResult(ok = true, output = outStr, stepsUsed = interpreter.stepsUsed),
                rawValue = rawVal
            )
        } catch (se: ScriptError) {
            val locPrefix = if (se.line > 0) "Line ${se.line}: " else ""
            val typePrefix = if (se.errorType == "SyntaxError" || se.errorType == "IndentationError") {
                "${se.errorType}: "
            } else ""
            val msg = if (se.message?.startsWith(se.errorType) == true) {
                "$locPrefix${se.message}"
            } else {
                "$locPrefix$typePrefix${se.message ?: se.errorType}"
            }
            EvalOutcome(RunResult(ok = false, output = "", error = msg, stepsUsed = interpreter.stepsUsed))
        } catch (e: Exception) {
            EvalOutcome(
                RunResult(
                    ok = false,
                    output = "",
                    error = e.message ?: "Runtime error",
                    stepsUsed = interpreter.stepsUsed
                )
            )
        }
    }

    private fun populateContextSources(
        target: MutableMap<String, PyVal>,
        context: TokenEvalContext,
        allTokensByKey: Map<String, CustomTokenConfig>,
        visiting: MutableSet<String>,
        selfKeyLower: String?,
        neededSources: Set<String>
    ) {
        target["register"] = if ("register" in neededSources) {
            val arr = ArrayList<PyVal>()
            for (block in context.registerBlocks) {
                for ((_, map) in buildRegisterBlockRowMaps(block)) {
                    arr.add(strMapToPyDict(map))
                }
            }
            PyVal.ListVal(arr)
        } else PyVal.ListVal(ArrayList())

        target["report33"] = if ("report33" in neededSources) {
            PyVal.ListVal(context.report33Rows.mapTo(ArrayList()) { strMapToPyDict(buildReport33RowMap(it)) })
        } else PyVal.ListVal(ArrayList())

        target["events"] = if ("events" in neededSources) {
            PyVal.ListVal(context.parsedValidEvents.mapTo(ArrayList()) { strMapToPyDict(buildEventRowMap(it, context = context)) })
        } else PyVal.ListVal(ArrayList())

        target["feeders"] = if ("feeders" in neededSources) {
            PyVal.ListVal(
                context.feeders.filter { it.cbNo.isNotBlank() }
                    .mapTo(ArrayList()) { strMapToPyDict(buildFeederRowMap(it, context = context)) }
            )
        } else PyVal.ListVal(ArrayList())

        target["tabs"] = if ("tabs" in neededSources) {
            val allTokensList = allTokensByKey.values.toList()
            val tabsMap = LinkedHashMap<PyDictKey, PyVal>()
            for (tab in context.customTabs) {
                val rows = buildCustomTabRowMaps(tab.id, context, allTokensList)
                    .mapTo(ArrayList<PyVal>()) { (_, m) -> strMapToPyDict(m) }
                tabsMap[PyDictKey(PyVal.StrVal(tab.id))] = PyVal.ListVal(rows)
            }
            PyVal.DictVal(tabsMap)
        } else PyVal.DictVal(LinkedHashMap())

        target["remarks"] = if ("remarks" in neededSources) {
            val summary = context.universalSummaryTokens
            PyVal.DictVal(
                linkedMapOf(
                    PyDictKey(PyVal.StrVal("allRemarks")) to PyVal.StrVal(summary["allRemarks"].orEmpty()),
                    PyDictKey(PyVal.StrVal("kv132Remarks")) to PyVal.StrVal(summary["kv132Remarks"].orEmpty()),
                    PyDictKey(PyVal.StrVal("kv33Remarks")) to PyVal.StrVal(summary["kv33Remarks"].orEmpty()),
                    PyDictKey(PyVal.StrVal("otherKvRemarks")) to PyVal.StrVal(summary["otherKvRemarks"].orEmpty())
                )
            )
        } else PyVal.DictVal(LinkedHashMap())

        target["meta"] = if ("meta" in neededSources) {
            strMapToPyDict(buildMetaMap(context.date, context, context.report33Rows.size))
        } else PyVal.DictVal(LinkedHashMap())

        target["tokens"] = if ("tokens" in neededSources) {
            val tokMap = LinkedHashMap<PyDictKey, PyVal>()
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
                    tokMap[PyDictKey(PyVal.StrVal(tok.key))] = if (outcome.runResult.ok && outcome.rawValue != null) {
                        outcome.rawValue
                    } else {
                        PyVal.StrVal("")
                    }
                } else {
                    val res = TokenEngine.evaluateToken(tok, context, allTokensByKey, null, null, visiting)
                    tokMap[PyDictKey(PyVal.StrVal(tok.key))] = PyVal.StrVal(res.resolvedValue)
                }
            }
            PyVal.DictVal(tokMap)
        } else PyVal.DictVal(LinkedHashMap())
    }

    private fun strMapToPyDict(m: Map<String, String>): PyVal.DictVal {
        val entries = LinkedHashMap<PyDictKey, PyVal>()
        for ((k, v) in m) entries[PyDictKey(PyVal.StrVal(k))] = PyVal.StrVal(v)
        return PyVal.DictVal(entries)
    }

    // -----------------------------------------------------------------------
    // Data Source Previews (UI Inspection & Schema)
    // -----------------------------------------------------------------------

    fun buildDataSourcePreview(
        sourceName: String,
        context: TokenEvalContext?,
        allTokens: List<CustomTokenConfig> = emptyList()
    ): DataSourcePreview {
        val byKey = allTokens.associateBy { it.key.lowercase() }
        val key = sourceName.trim()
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
                val rows: List<Map<String, String>> = if (context == null) emptyList() else when (key) {
                    "register" -> context.registerBlocks.flatMap { block ->
                        buildRegisterBlockRowMaps(block).map { it.second }
                    }
                    "report33" -> context.report33Rows.map { buildReport33RowMap(it) }
                    "events" -> context.parsedValidEvents.map { buildEventRowMap(it, context = context) }
                    else -> context.feeders.filter { it.cbNo.isNotBlank() }
                        .map { buildFeederRowMap(it, context = context) }
                }
                val fallbackKeys = defaultKeysMap[key].orEmpty()
                val keys = collectDictKeys(rows, fallbackKeys)
                val fullText = if (rows.isEmpty()) {
                    buildEmptyListPreview(key, keys, context)
                } else {
                    formatListOfStrMaps(rows, indent = 0)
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
                val tabsRowsMap = linkedMapOf<String, List<Map<String, String>>>()
                if (context != null) {
                    for (tab in context.customTabs) {
                        val rows = buildCustomTabRowMaps(tab.id, context, allTokens).map { it.second }
                        tabsRowsMap[tab.id] = rows
                    }
                }
                val tabKeys = tabsRowsMap.keys.toList()
                val fullText = if (tabKeys.isEmpty()) {
                    "{\n  # \"tab_id\": [ { \"col_key\": \"\" } ]\n}"
                } else {
                    val sb = StringBuilder("{\n")
                    val entryList = tabsRowsMap.entries.toList()
                    entryList.forEachIndexed { idx, (tk, rows) ->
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
                            sb.append(formatListOfStrMaps(rows, indent = 2))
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
                val tokOutMap = linkedMapOf<String, String>()
                if (context != null) {
                    val visiting = HashSet<String>()
                    for ((kLower, tok) in byKey) {
                        val scSpec = tok.scriptSpec
                        if (scSpec != null) {
                            if (scSpec.params.isNotEmpty()) continue
                            visiting.add(kLower)
                            val outcome = try {
                                evaluateValue(scSpec, context, byKey, null, visiting, kLower)
                            } finally {
                                visiting.remove(kLower)
                            }
                            tokOutMap[tok.key] = if (outcome.runResult.ok) outcome.runResult.output else ""
                        } else {
                            tokOutMap[tok.key] = TokenEngine.evaluateToken(tok, context, byKey, null, null, visiting).resolvedValue
                        }
                    }
                }
                val tKeys = tokOutMap.keys.toList()
                val fullText = if (tokOutMap.isEmpty()) {
                    "{}   # len = 0 (abhi koi custom token nahi hai)"
                } else {
                    formatStrMap(tokOutMap, indent = 0)
                }
                val tokensPreview = buildSchemaDictPreview(
                    sourceName = "tokens",
                    typeLabel = "dict[tokenKey -> value]",
                    keys = if (tKeys.isEmpty()) listOf("my_token", "peak_load") else tKeys
                )
                DataSourcePreview(
                    sourceName = "tokens",
                    structureLabel = if (tokOutMap.isEmpty()) "dict[tokenKey -> value] · empty" else "dict[tokenKey -> value]",
                    countLabel = "${tKeys.size}",
                    keys = tKeys,
                    sampleText = fullText,
                    loopSnippet = "return tokens.get(\"${tKeys.firstOrNull() ?: "my_token"}\", \"\")",
                    previewText = tokensPreview,
                    previewStructureLabel = "dict[tokenKey -> value]"
                )
            }
            "remarks" -> {
                val map = if (context == null) emptyMap() else {
                    val summary = context.universalSummaryTokens
                    linkedMapOf(
                        "allRemarks" to summary["allRemarks"].orEmpty(),
                        "kv132Remarks" to summary["kv132Remarks"].orEmpty(),
                        "kv33Remarks" to summary["kv33Remarks"].orEmpty(),
                        "otherKvRemarks" to summary["otherKvRemarks"].orEmpty()
                    )
                }
                val fallback = defaultKeysMap["remarks"].orEmpty()
                val fullText = if (map.isEmpty()) buildEmptyDictPreview(fallback) else formatStrMap(map, indent = 0)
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
                val map = if (context == null) emptyMap() else buildMetaMap(context.date, context, context.report33Rows.size)
                val fallback = defaultKeysMap["meta"].orEmpty()
                val fullText = if (map.isEmpty()) buildEmptyDictPreview(fallback) else formatStrMap(map, indent = 0)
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

    private fun collectDictKeys(rows: List<Map<String, String>>, fallback: List<String>): List<String> {
        val keys = LinkedHashSet<String>()
        rows.forEach { keys.addAll(it.keys) }
        return if (keys.isEmpty()) fallback else keys.toList()
    }

    private fun formatStrMap(map: Map<String, String>, indent: Int): String {
        if (map.isEmpty()) return "{}"
        val pad = " ".repeat(indent)
        val childPad = " ".repeat(indent + 2)
        val entries = map.entries.toList()
        return buildString {
            append("{\n")
            entries.forEachIndexed { idx, (k, v) ->
                append(childPad).append(quotePyStr(k)).append(": ").append(quotePyStr(v))
                if (idx < entries.lastIndex) append(",")
                append("\n")
            }
            append(pad).append("}")
        }
    }

    private fun formatListOfStrMaps(rows: List<Map<String, String>>, indent: Int): String {
        if (rows.isEmpty()) return "[]"
        val pad = " ".repeat(indent)
        val childPad = " ".repeat(indent + 2)
        return buildString {
            append("[\n")
            rows.forEachIndexed { idx, row ->
                append(childPad).append(formatStrMap(row, indent + 2))
                if (idx < rows.lastIndex) append(",")
                append("\n")
            }
            append(pad).append("]")
        }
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

    private val SOURCE_WORD_REGEX: Map<String, Regex> = SOURCE_NAMES.associate { (name, _) ->
        name to Regex("\\b$name\\b")
    }

    fun detectReferencedSources(code: String): Set<String> {
        val needed = HashSet<String>()
        for ((name, rx) in SOURCE_WORD_REGEX) {
            if (rx.containsMatchIn(code)) needed.add(name)
        }
        return needed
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
