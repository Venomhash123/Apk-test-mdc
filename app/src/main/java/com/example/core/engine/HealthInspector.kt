package com.example.core.engine

import com.example.core.model.CalcOp
import com.example.core.model.CalcOperandMode
import com.example.core.model.CustomRegOp
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTabActionType
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.ExtraTarget
import com.example.core.model.FeederRow
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.RegisterBlock
import com.example.core.model.RemarkCustomRule
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33Row
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenEvalResult
import com.example.core.model.TokenScope
import com.example.core.model.TokenStatus
import com.example.core.model.ToolkitConfig
import com.example.core.model.ValidatedEvent
import kotlin.math.abs

enum class HealthSeverity {
    ERROR,
    WARNING
}

enum class CustomizeFixTarget {
    HEALTH,
    DROPDOWNS,
    RULES,
    REMARKS,
    TEXT_TEMPLATE,
    HEADERS,
    REG_COLS,
    REPORT33_COLS,
    EXTRA_COLS,
    HIGHLIGHTS,
    LAYOUT,
    TOKENS,
    CUSTOM_TABS,
    HISTORY,
    MANUAL_INPUTS
}

data class HealthIssue(
    val id: String,
    val severity: HealthSeverity,
    val category: String,
    val title: String,
    val reason: String,
    val fixTarget: CustomizeFixTarget,
    val solution: String = ""
)

data class ValidationFeedback(
    val previewText: String = "",
    val isSuccess: Boolean = true,
    val errors: List<String> = emptyList()
)

data class TextTemplateIssue(
    val message: String,
    val isWarning: Boolean = false
)

object HealthInspector {

    private val BRACED_KEY_REGEX = Regex("\\{([^{}]+)\\}")
    private val VALID_TOKEN_KEY_REGEX = Regex("^[A-Za-z_][A-Za-z0-9_]*$")

    fun inspectAll(
        config: ToolkitConfig,
        events: List<EventRow>,
        tokenContext: TokenEvalContext
    ): List<HealthIssue> {
        val issues = ArrayList<HealthIssue>()
        val tokenByKey = config.customTokens.associateBy { it.key.trim().lowercase() }
        val tokenEvals = if (config.customTokens.isNotEmpty()) {
            TokenEngine.evaluateAllTokens(config.customTokens, tokenContext)
        } else {
            emptyMap()
        }

        // 1. Custom Tokens (BROKEN, CYCLE, MODE_E, duplicate key across data sources, manual validation, conditional checks)
        val seenKeys = HashSet<String>()
        for (tok in config.customTokens) {
            val kLow = tok.key.trim().lowercase()
            if (kLow.isNotEmpty() && !seenKeys.add(kLow)) {
                issues.add(
                    HealthIssue(
                        id = "tok_dup_${tok.id}",
                        severity = HealthSeverity.ERROR,
                        category = "Tokens",
                        title = "Duplicate token: {${tok.key}}",
                        reason = "{${tok.key}} naam ka token ek se zyada baar bana hua hai.",
                        fixTarget = CustomizeFixTarget.TOKENS,
                        solution = "Customize > Tokens me jaakar duplicate token ka naam badlein ya ek copy delete karein."
                    )
                )
            }
            val reservedSource = TokenEngine.findReservedBuiltInSource(tok.key, config.remarksTemplates.customPlaceholders)
            if (reservedSource != null) {
                issues.add(
                    HealthIssue(
                        id = "tok_res_${tok.id}",
                        severity = HealthSeverity.ERROR,
                        category = "Tokens",
                        title = "Duplicate token across data sources: {${tok.key}}",
                        reason = "{${tok.key}} pehle se \"$reservedSource\" data source me maujood hai. Do alag data source me same token naam allowed nahi hai.",
                        fixTarget = CustomizeFixTarget.TOKENS,
                        solution = "Customize > Tokens me is token ka naam edit karke alag unique naam rakhein (e.g. my_${tok.key.trim().lowercase()})."
                    )
                )
            }
            if (tok.key.trim().isEmpty() || !VALID_TOKEN_KEY_REGEX.matches(tok.key.trim())) {
                issues.add(
                    HealthIssue(
                        id = "tok_key_${tok.id}",
                        severity = HealthSeverity.ERROR,
                        category = "Tokens",
                        title = "Invalid token key: \"${tok.key}\"",
                        reason = "Token naam me space ya special symbol hai — sirf A–Z, 0–9 aur _ allowed hain.",
                        fixTarget = CustomizeFixTarget.TOKENS,
                        solution = "Tokens tab me is token ka naam edit karke bina space wala simple naam rakhein (e.g. peak_load)."
                    )
                )
            }

            // Manual entry global token checks
            val mSpec = tok.manualSpec
            if (mSpec != null) {
                val effective = tok.value.trim().ifBlank { mSpec.defaultValue.trim() }
                val check = ManualTokenValidator.validate(effective, mSpec)
                if (!check.isValid) {
                    issues.add(
                        HealthIssue(
                            id = "tok_man_${tok.id}",
                            severity = HealthSeverity.ERROR,
                            category = "Manual Inputs",
                            title = "Manual token {${tok.key}}: ${check.error}",
                            reason = check.cause,
                            fixTarget = if (effective.isEmpty() || mSpec.customRegex.isBlank()) CustomizeFixTarget.MANUAL_INPUTS else CustomizeFixTarget.TOKENS,
                            solution = check.solution
                        )
                    )
                }
                if (mSpec.inputType == com.example.core.model.ManualInputType.DROPDOWN && mSpec.options.isEmpty()) {
                    issues.add(
                        HealthIssue(
                            id = "tok_man_opts_${tok.id}",
                            severity = HealthSeverity.WARNING,
                            category = "Manual Inputs",
                            title = "Manual token {${tok.key}} dropdown list khali hai",
                            reason = "Dropdown type chuna hai par koi option add nahi kiya gaya.",
                            fixTarget = CustomizeFixTarget.TOKENS,
                            solution = "Customize > Tokens me is token ko edit karke kam se kam ek option add karein."
                        )
                    )
                }
                continue
            }

            // Python-style script token checks
            val scSpec = tok.scriptSpec
            if (scSpec != null) {
                val syntaxErr = PythonMiniScriptEngine.validateSyntax(scSpec.code)
                if (syntaxErr != null) {
                    issues.add(
                        HealthIssue(
                            id = "tok_script_err_${tok.id}",
                            severity = HealthSeverity.ERROR,
                            category = "Tokens",
                            title = "Script token {${tok.key}} me error hai",
                            reason = syntaxErr,
                            fixTarget = CustomizeFixTarget.TOKENS,
                            solution = "Customize > Tokens me is Script token ko kholkar syntax theek karein."
                        )
                    )
                }
                val cycle = TokenEngine.detectCycle(tok, config.customTokens)
                if (cycle != null) {
                    issues.add(
                        HealthIssue(
                            id = "tok_script_cycle_${tok.id}",
                            severity = HealthSeverity.ERROR,
                            category = "Tokens",
                            title = "Circular reference: {${tok.key}}",
                            reason = "Script token khud ko ya loop me kisi token ko call kar raha hai: ${cycle.joinToString(" -> ")}",
                            fixTarget = CustomizeFixTarget.TOKENS,
                            solution = "Is circular reference ko hatayein."
                        )
                    )
                }
                continue
            }

            // Cross-tab conditional token checks
            val cSpec = tok.conditionalSpec
            if (cSpec != null) {
                if (cSpec.branches.isEmpty()) {
                    issues.add(
                        HealthIssue(
                            id = "tok_cond_empty_${tok.id}",
                            severity = HealthSeverity.WARNING,
                            category = "Tokens",
                            title = "Conditional token {${tok.key}} me koi condition nahi hai",
                            reason = "Koi IF branch nahi bani hai, isliye hamesha ELSE value return hogi.",
                            fixTarget = CustomizeFixTarget.TOKENS,
                            solution = "Customize > Tokens me is rule token me kam se kam ek condition branch add karein."
                        )
                    )
                }
                val cycle = TokenEngine.detectCycle(tok, config.customTokens)
                if (cycle != null) {
                    issues.add(
                        HealthIssue(
                            id = "tok_cond_cycle_${tok.id}",
                            severity = HealthSeverity.ERROR,
                            category = "Tokens",
                            title = "Conditional token {${tok.key}} me cycle loop mila",
                            reason = "Reference loop: ${cycle.joinToString(" → ")}",
                            fixTarget = CustomizeFixTarget.TOKENS,
                            solution = "Is condition ya result se apne aap (ya loop wale token) ka reference hatayein."
                        )
                    )
                }
                cSpec.branches.forEachIndexed { bi, br ->
                    if (br.clauses.isEmpty()) {
                        issues.add(
                            HealthIssue(
                                id = "tok_cond_br_${tok.id}_$bi",
                                severity = HealthSeverity.WARNING,
                                category = "Tokens",
                                title = "Conditional {${tok.key}} branch ${bi + 1} me shart nahi hai",
                                reason = "Branch \"${br.name.ifBlank { "Rule ${bi + 1}" }}\" khali hone se ignore ho jayegi.",
                                fixTarget = CustomizeFixTarget.TOKENS,
                                solution = "Is branch me kam se kam ek source condition add karein ya branch delete karein."
                            )
                        )
                    }
                    br.clauses.forEachIndexed { ci, cl ->
                        if (cl.source.equals("TOKEN", true) && cl.column.isNotBlank() && cl.column.trim().lowercase() !in tokenByKey) {
                            issues.add(
                                HealthIssue(
                                    id = "tok_cond_ref_${tok.id}_${bi}_$ci",
                                    severity = HealthSeverity.ERROR,
                                    category = "Tokens",
                                    title = "Conditional {${tok.key}} me missing token {${cl.column}}",
                                    reason = "Condition jis token ko check kar rahi hai wo delete ho chuka hai ya naam galat hai.",
                                    fixTarget = CustomizeFixTarget.TOKENS,
                                    solution = "Branch ${bi + 1} ki condition me valid token chunein ya missing token dobara banayein."
                                )
                            )
                        }
                        if (ConditionalTokenEvaluator.opNeedsSourceB(cl.op) && cl.compareSource.isBlank()) {
                            issues.add(
                                HealthIssue(
                                    id = "tok_cond_srcb_${tok.id}_${bi}_$ci",
                                    severity = HealthSeverity.ERROR,
                                    category = "Tokens",
                                    title = "Conditional {${tok.key}} me doosra source (B) nahi chuna",
                                    reason = "\"${cl.op}\" comparison ke liye Source A aur Source B dono chahiye.",
                                    fixTarget = CustomizeFixTarget.TOKENS,
                                    solution = "Condition me Source B (tab/sheet) aur column select karein."
                                )
                            )
                        }
                    }
                }
            }

            val ev = tokenEvals[kLow]
            if (ev != null) {
                when (ev.status) {
                    TokenStatus.BROKEN, TokenStatus.CYCLE -> {
                        issues.add(
                            HealthIssue(
                                id = "tok_bad_${tok.id}",
                                severity = HealthSeverity.ERROR,
                                category = "Tokens",
                                title = "Token {${tok.key}} kaam nahi kar raha",
                                reason = ev.reason.ifBlank { "Target feeder/column ya linked token delete ho chuka hai." },
                                fixTarget = CustomizeFixTarget.TOKENS,
                                solution = if (ev.status == TokenStatus.CYCLE) {
                                    "Tokens tab me is token ka circular reference ({token} loop) hatayein."
                                } else {
                                    "Tokens tab me is token ko edit karke sahi feeder, sheet column ya tab dobara chunein."
                                }
                            )
                        )
                    }
                    TokenStatus.MODE_E -> {
                        issues.add(
                            HealthIssue(
                                id = "tok_modee_${tok.id}",
                                severity = HealthSeverity.WARNING,
                                category = "Tokens",
                                title = "Token {${tok.key}} abhi Mode E me ruka hai",
                                reason = ev.reason.ifBlank { "Report (R) mode chalu karne par hi iski value niklegi." },
                                fixTarget = CustomizeFixTarget.TOKENS,
                                solution = "Top bar me E/R toggle se Report (R) mode ON karein taki Register/33kV data calculate ho."
                            )
                        )
                    }
                    else -> {}
                }
            }

            // Combination compatibility checks (covers all token types with why + how-to-fix)
            val comboIssues = TokenCombinationValidator.validate(tok, config.customTokens, tokenContext)
            comboIssues.forEachIndexed { idx, ci ->
                if (ci.severity == ComboSeverity.ERROR) {
                    val alreadyListed = issues.any {
                        it.id.startsWith("tok_") && it.id.contains(tok.id) &&
                            (it.reason.equals(ci.reason, true) || it.title.equals(ci.title, true))
                    }
                    if (!alreadyListed) {
                        issues.add(
                            HealthIssue(
                                id = "tok_combo_${tok.id}_$idx",
                                severity = HealthSeverity.ERROR,
                                category = if (tok.manualSpec != null) "Manual Inputs" else "Tokens",
                                title = "{${tok.key}}: ${ci.title}",
                                reason = ci.reason,
                                fixTarget = CustomizeFixTarget.TOKENS,
                                solution = ci.solution
                            )
                        )
                    }
                }
            }
        }

        // 2. Dropdown codes used in Events that are missing from config.dropdowns
        val flagCodes = config.dropdowns.flag.map { it.code.trim().lowercase() }.toSet()
        val typeCodes = config.dropdowns.type.map { it.code.trim().lowercase() }.toSet()
        val sideCodes = config.dropdowns.side.map { it.code.trim().lowercase() }.toSet()

        val staleFlags = LinkedHashMap<String, Int>()
        val staleTypes = LinkedHashMap<String, Int>()
        val staleSides = LinkedHashMap<String, Int>()

        for (ev in events) {
            val f = ev.flag.trim()
            if (f.isNotEmpty() && f.lowercase() !in flagCodes) {
                staleFlags[f] = (staleFlags[f] ?: 0) + 1
            }
            val t = ev.type.trim()
            if (t.isNotEmpty() && t.lowercase() !in typeCodes) {
                staleTypes[t] = (staleTypes[t] ?: 0) + 1
            }
            val s = ev.side.trim()
            if (s.isNotEmpty() && s.lowercase() !in sideCodes) {
                staleSides[s] = (staleSides[s] ?: 0) + 1
            }
        }
        staleFlags.forEach { (code, count) ->
            issues.add(
                HealthIssue(
                    id = "dd_flag_$code",
                    severity = HealthSeverity.WARNING,
                    category = "Dropdowns",
                    title = "Flag \"$code\" dropdown list me nahi hai",
                    reason = "Events me $count jagah \"$code\" likha hai, par Dropdowns list me ye code maujood nahi hai.",
                    fixTarget = CustomizeFixTarget.DROPDOWNS,
                    solution = "Dropdowns tab me \"$code\" flag add karein ya Events sheet me sahi code chunein."
                )
            )
        }
        staleTypes.forEach { (code, count) ->
            issues.add(
                HealthIssue(
                    id = "dd_type_$code",
                    severity = HealthSeverity.WARNING,
                    category = "Dropdowns",
                    title = "Type \"$code\" dropdown list me nahi hai",
                    reason = "Events me $count jagah \"$code\" likha hai, par Type dropdown me ye code nahi hai.",
                    fixTarget = CustomizeFixTarget.DROPDOWNS,
                    solution = "Dropdowns tab me Type \"$code\" add karein ya Events row ko sahi Type se update karein."
                )
            )
        }
        staleSides.forEach { (code, count) ->
            issues.add(
                HealthIssue(
                    id = "dd_side_$code",
                    severity = HealthSeverity.WARNING,
                    category = "Dropdowns",
                    title = "Side \"$code\" dropdown list me nahi hai",
                    reason = "Events me $count jagah \"$code\" likha hai, par Side dropdown me ye code nahi hai.",
                    fixTarget = CustomizeFixTarget.DROPDOWNS,
                    solution = "Dropdowns tab me Side \"$code\" add karein ya Events row me D/T chunein."
                )
            )
        }

        // 3. Column Validation Rules (regex + min/max)
        for (rule in config.columnRules.orderedList()) {
            val pat = rule.customRegex.trim()
            if (pat.isNotEmpty()) {
                val err = validateCustomRegex(pat).errors.firstOrNull()
                if (err != null) {
                    issues.add(
                        HealthIssue(
                            id = "rule_regex_${rule.key.key}",
                            severity = HealthSeverity.ERROR,
                            category = "Column Rules",
                            title = "${rule.label} ka Regex galat hai",
                            reason = err,
                            fixTarget = CustomizeFixTarget.RULES,
                            solution = "Rules tab me ${rule.label} ka Regex pattern sudharein ya khali chhod dein."
                        )
                    )
                }
            }
            if (rule.minLength > 0 && rule.maxLength > 0 && rule.minLength > rule.maxLength) {
                issues.add(
                    HealthIssue(
                        id = "rule_len_${rule.key.key}",
                        severity = HealthSeverity.ERROR,
                        category = "Column Rules",
                        title = "${rule.label} me Min (${rule.minLength}) > Max (${rule.maxLength})",
                        reason = "Minimum length maximum se badi hone par koi bhi entry valid nahi hogi.",
                        fixTarget = CustomizeFixTarget.RULES,
                        solution = "Rules tab me Min length ko Max length ke barabar ya chhota karein."
                    )
                )
            }
        }

        // 4. Remarks Templates & Custom Rules
        val builtInRemarks = listOf(
            "TR" to config.remarksTemplates.tr,
            "BD" to config.remarksTemplates.bd,
            "TRBD" to config.remarksTemplates.trbd,
            "SD" to config.remarksTemplates.sd,
            "RO" to config.remarksTemplates.ro,
            "OP" to config.remarksTemplates.op,
            "FR" to config.remarksTemplates.fr,
            "TR+BD Merged" to config.remarksTemplates.trAndBdMerged,
            "Universal Prefix" to config.remarksTemplates.universalPrefixTemplate,
            "132 kV Line Format" to config.remarksTemplates.kv132LineTemplate.replace(Regex("\\{remark\\}", RegexOption.IGNORE_CASE), ""),
            "33 kV Line Format" to config.remarksTemplates.kv33LineTemplate.replace(Regex("\\{remark\\}", RegexOption.IGNORE_CASE), ""),
            "Other kV Line Format" to config.remarksTemplates.otherKvLineTemplate.replace(Regex("\\{remark\\}", RegexOption.IGNORE_CASE), "")
        )
        for ((lbl, tpl) in builtInRemarks) {
            val rIssues = validateRemarkTemplate(tpl, config.remarksTemplates, config.customTokens, tokenContext)
            for (ri in rIssues) {
                issues.add(
                    HealthIssue(
                        id = "rem_${lbl}_${ri.key}",
                        severity = HealthSeverity.ERROR,
                        category = "Remarks",
                        title = "Remarks ($lbl) me {${ri.key}} error",
                        reason = ri.reason,
                        fixTarget = CustomizeFixTarget.REMARKS,
                        solution = "Remarks tab me ($lbl) template se galat {${ri.key}} hatakar sahi placeholder ya saved token chunein."
                    )
                )
            }
        }
        for (rule in config.remarksTemplates.customRules) {
            val rIssues = validateRemarkTemplate(rule.template, config.remarksTemplates, config.customTokens, tokenContext)
            for (ri in rIssues) {
                issues.add(
                    HealthIssue(
                        id = "rem_rule_${rule.id}_${ri.key}",
                        severity = HealthSeverity.ERROR,
                        category = "Remarks",
                        title = "Remark rule \"${rule.name}\" me {${ri.key}} error",
                        reason = ri.reason,
                        fixTarget = CustomizeFixTarget.REMARKS,
                        solution = "Remarks tab me \"${rule.name}\" rule edit karke valid placeholder dalein."
                    )
                )
            }
            if (rule.template.isBlank()) {
                issues.add(
                    HealthIssue(
                        id = "rem_rule_blank_${rule.id}",
                        severity = HealthSeverity.WARNING,
                        category = "Remarks",
                        title = "Remark rule \"${rule.name}\" ka template khali hai",
                        reason = "Template khali hone se ye rule match hone par bhi koi remark nahi banega.",
                        fixTarget = CustomizeFixTarget.REMARKS,
                        solution = "Remarks tab me template me text/placeholders dalein (e.g. {range} {type})."
                    )
                )
            }
        }

        // 1b. Self-check DefaultTokensCatalog & Remarks Custom Placeholders for cross-source duplicate keys
        val catalogSeen = LinkedHashMap<String, String>()
        for (info in DefaultTokensCatalog.buildCatalog(tokenContext)) {
            val low = info.key.trim().lowercase()
            val prevCat = catalogSeen[low]
            if (prevCat != null && prevCat != info.category) {
                issues.add(
                    HealthIssue(
                        id = "cat_dup_$low",
                        severity = HealthSeverity.ERROR,
                        category = "Tokens",
                        title = "Built-in duplicate token: {${info.key}}",
                        reason = "{${info.key}} token \"$prevCat\" aur \"${info.category}\" dono me defined hai.",
                        fixTarget = CustomizeFixTarget.TOKENS,
                        solution = "Default Tokens list check karein — har data source ke liye alag token naam hona chahiye."
                    )
                )
            } else {
                catalogSeen[low] = info.category
            }
        }
        val seenRemPh = HashSet<String>()
        for (ph in config.remarksTemplates.customPlaceholders) {
            val pk = ph.key.trim()
            val pLow = pk.lowercase()
            if (pLow.isEmpty()) continue
            val builtInSrc = TokenEngine.RESERVED_BUILT_IN_KEYS[pLow]
            if (builtInSrc != null) {
                issues.add(
                    HealthIssue(
                        id = "rem_ph_dup_bi_$pLow",
                        severity = HealthSeverity.ERROR,
                        category = "Remarks",
                        title = "Duplicate placeholder across data sources: {$pk}",
                        reason = "Remarks placeholder {$pk} pehle se \"$builtInSrc\" data source me reserved hai.",
                        fixTarget = CustomizeFixTarget.REMARKS,
                        solution = "Customize > Remarks > Custom Placeholders me {$pk} ka naam badalkar unique naam rakhein."
                    )
                )
            } else if (!seenRemPh.add(pLow)) {
                issues.add(
                    HealthIssue(
                        id = "rem_ph_dup_$pLow",
                        severity = HealthSeverity.ERROR,
                        category = "Remarks",
                        title = "Duplicate Remarks placeholder: {$pk}",
                        reason = "Remarks Custom Placeholders me {$pk} ek se zyada baar defined hai.",
                        fixTarget = CustomizeFixTarget.REMARKS,
                        solution = "Customize > Remarks me duplicate placeholder ka naam badlein ya extra row delete karein."
                    )
                )
            } else if (pLow in tokenByKey) {
                issues.add(
                    HealthIssue(
                        id = "rem_ph_dup_tok_$pLow",
                        severity = HealthSeverity.ERROR,
                        category = "Remarks",
                        title = "Duplicate placeholder vs custom token: {$pk}",
                        reason = "Remarks placeholder {$pk} pehle se Custom Tokens me defined hai.",
                        fixTarget = CustomizeFixTarget.REMARKS,
                        solution = "Remarks placeholder ya Custom Token me se kisi ek ka naam badal kar unique karein."
                    )
                )
            }
        }

        // 5. Text Templates (strict unique keys + iteration-only ERROR rule + unknown placeholders, broken tokens)
        for (tpl in config.effectiveTextTemplates()) {
            val tplIssues = validateTextTemplateDetailed(
                template = tpl,
                customTokens = config.customTokens,
                tokenContext = tokenContext,
                customTabs = config.customTabs,
                eventsExtraColumns = config.eventsExtraColumns,
                feedersExtraColumns = config.feedersExtraColumns,
                report33ExtraColumns = config.report33ExtraColumns
            )
            for (iss in tplIssues) {
                val isIterErr = iss.message.contains("kewal iteration wali jagah", ignoreCase = true)
                issues.add(
                    HealthIssue(
                        id = "txt_${tpl.id}_${iss.message.hashCode()}",
                        severity = if (iss.isWarning) HealthSeverity.WARNING else HealthSeverity.ERROR,
                        category = "Text Templates",
                        title = when {
                            isIterErr -> "Template \"${tpl.name.ifBlank { tpl.id }}\" — iteration-only token error"
                            iss.isWarning -> "Template \"${tpl.name.ifBlank { tpl.id }}\" — warning"
                            else -> "Template \"${tpl.name.ifBlank { tpl.id }}\" me galti"
                        },
                        reason = iss.message,
                        fixTarget = CustomizeFixTarget.TEXT_TEMPLATE,
                        solution = if (isIterErr) {
                            "Iterable/row-relative token kewal iteration wali jagah (Item Box Template, Table Column, PDF Summary Item) me chalega. Simple Box ya Heading me SINGLE / ALL / COUNT / TOTAL / Python Script token use karein."
                        } else {
                            "Text Tpl tab me template kholkar zaroori Data Sources select karein ya sirf valid unique built-in/custom tokens use karein."
                        }
                    )
                )
            }
        }

        // 6a. Built-in Register Columns
        val activeRegHeaders = config.registerHeaders.filter { !it.deleted }
        if (config.registerHeaders.isNotEmpty() && activeRegHeaders.none { it.visible }) {
            issues.add(
                HealthIssue(
                    id = "reg_all_hidden",
                    severity = HealthSeverity.WARNING,
                    category = "Reg Cols",
                    title = "Register ke saare columns hide/delete ho gaye hain",
                    reason = "Ek bhi built-in Register column visible nahi hai, isliye table khali dikhega.",
                    fixTarget = CustomizeFixTarget.REG_COLS,
                    solution = "Reg Cols tab me kam se kam ek column visible karein ya 'Restore Defaults' dabayein."
                )
            )
        }
        for (rh in activeRegHeaders) {
            if (rh.visible && rh.label.isBlank()) {
                issues.add(
                    HealthIssue(
                        id = "reg_hdr_blank_${rh.id}",
                        severity = HealthSeverity.WARNING,
                        category = "Reg Cols",
                        title = "Register column (${rh.id}) ka header khali hai",
                        reason = "Header text khali hone se Register table aur PDF me column bina naam ke dikhega.",
                        fixTarget = CustomizeFixTarget.REG_COLS,
                        solution = "Reg Cols ya Headers tab me is column ke liye ek clear header naam likhein."
                    )
                )
            }
            if (rh.staticOverride.contains('{')) {
                for (k in TokenEngine.extractTokenKeys(rh.staticOverride)) {
                    if (k.lowercase() in REGISTER_OVERRIDE_BUILT_INS) continue
                    val ev = tokenEvals[k.lowercase()]
                    if (k.lowercase() !in tokenByKey) {
                        issues.add(
                            HealthIssue(
                                id = "reg_ov_miss_${rh.id}_$k",
                                severity = HealthSeverity.ERROR,
                                category = "Reg Cols",
                                title = "Register (${rh.label.ifBlank { rh.id }}) override me {$k} nahi mila",
                                reason = "Static override me likha token delete ho chuka hai ya naam galat hai.",
                                fixTarget = CustomizeFixTarget.REG_COLS,
                                solution = "Reg Cols tab me override text sudharein ya Tokens tab me {$k} banayein."
                            )
                        )
                    } else if (ev != null && (ev.status == TokenStatus.BROKEN || ev.status == TokenStatus.CYCLE)) {
                        issues.add(
                            HealthIssue(
                                id = "reg_ov_bad_${rh.id}_$k",
                                severity = HealthSeverity.ERROR,
                                category = "Reg Cols",
                                title = "Register (${rh.label.ifBlank { rh.id }}) override token {$k} broken hai",
                                reason = ev.reason,
                                fixTarget = CustomizeFixTarget.TOKENS,
                                solution = "Tokens tab me {$k} ko theek karein ya Register column ka override hatayein."
                            )
                        )
                    }
                }
            }
        }

        // 6b. Custom Register Columns
        for (col in config.customRegisterColumns) {
            val colErrs = validateCustomRegisterColumn(col, config.customTokens, tokenContext)
            for (err in colErrs) {
                issues.add(
                    HealthIssue(
                        id = "regcol_${col.id}_${err.hashCode()}",
                        severity = HealthSeverity.ERROR,
                        category = "Reg Cols",
                        title = "Register column \"${col.header}\" me samasya",
                        reason = err,
                        fixTarget = CustomizeFixTarget.REG_COLS,
                        solution = "Reg Cols tab me \"${col.header}\" edit karke missing header, types ya broken token sudharein."
                    )
                )
            }
        }

        // 6c. Built-in 33 kV Report Columns
        val activeR33Headers = config.report33Headers.filter { !it.deleted }
        if (config.report33Headers.isNotEmpty() && activeR33Headers.none { it.visible }) {
            issues.add(
                HealthIssue(
                    id = "r33_all_hidden",
                    severity = HealthSeverity.WARNING,
                    category = "33kV Cols",
                    title = "33 kV Report ke saare columns hide/delete ho gaye hain",
                    reason = "Ek bhi 33 kV built-in column visible nahi hai.",
                    fixTarget = CustomizeFixTarget.REPORT33_COLS,
                    solution = "33kV Cols tab me columns show karein ya 'Restore Defaults' dabayein."
                )
            )
        }
        for (h in activeR33Headers) {
            if (h.visible && h.label.isBlank()) {
                issues.add(
                    HealthIssue(
                        id = "r33_hdr_blank_${h.id}",
                        severity = HealthSeverity.WARNING,
                        category = "33kV Cols",
                        title = "33 kV column (${h.id}) ka header khali hai",
                        reason = "Header text khali hone se table aur PDF me column label nahi dikhega.",
                        fixTarget = CustomizeFixTarget.REPORT33_COLS,
                        solution = "33kV Cols ya Headers tab me is column ka naam likhein."
                    )
                )
            }
            if (h.minLength > 0 && h.maxLength > 0 && h.minLength > h.maxLength) {
                issues.add(
                    HealthIssue(
                        id = "r33_len_${h.id}",
                        severity = HealthSeverity.ERROR,
                        category = "33kV Cols",
                        title = "33 kV (${h.label.ifBlank { h.id }}) me Min > Max length",
                        reason = "Min length (${h.minLength}) Max length (${h.maxLength}) se badi hai.",
                        fixTarget = CustomizeFixTarget.REPORT33_COLS,
                        solution = "33kV Cols tab me Min length ko Max ke barabar ya chhota karein."
                    )
                )
            }
            if (h.customRegex.isNotBlank()) {
                val rErr = validateCustomRegex(h.customRegex).errors.firstOrNull()
                if (rErr != null) {
                    issues.add(
                        HealthIssue(
                            id = "r33_regex_${h.id}",
                            severity = HealthSeverity.ERROR,
                            category = "33kV Cols",
                            title = "33 kV (${h.label.ifBlank { h.id }}) ka Regex galat hai",
                            reason = rErr,
                            fixTarget = CustomizeFixTarget.REPORT33_COLS,
                            solution = "33kV Cols tab me valid regex syntax dalein ya field khali chhod dein."
                        )
                    )
                }
            }
            if (h.overrideExpr.contains('{')) {
                val builtInsR33 = validPlaceholdersForSource("report33") + setOf("value", "cb", "feeder", "cbno")
                for (k in TokenEngine.extractTokenKeys(h.overrideExpr)) {
                    val kl = k.lowercase()
                    if (kl !in builtInsR33 && kl !in tokenByKey) {
                        issues.add(
                            HealthIssue(
                                id = "r33_ov_miss_${h.id}_$k",
                                severity = HealthSeverity.ERROR,
                                category = "33kV Cols",
                                title = "33 kV (${h.label.ifBlank { h.id }}) override me {$k} nahi mila",
                                reason = "Override template me likha token/field maujood nahi hai.",
                                fixTarget = CustomizeFixTarget.REPORT33_COLS,
                                solution = "33kV Cols tab me valid token/field chunein ya Tokens tab me {$k} banayein."
                            )
                        )
                    }
                }
            }
            val minN = h.minNumber.trim().toDoubleOrNull()
            val maxN = h.maxNumber.trim().toDoubleOrNull()
            if (minN != null && maxN != null && minN > maxN) {
                issues.add(
                    HealthIssue(
                        id = "r33_num_range_${h.id}",
                        severity = HealthSeverity.ERROR,
                        category = "33kV Cols",
                        title = "33 kV (${h.label.ifBlank { h.id }}) me Min > Max number",
                        reason = "Min number (${h.minNumber}) Max number (${h.maxNumber}) se bada hai.",
                        fixTarget = CustomizeFixTarget.REPORT33_COLS,
                        solution = "33kV Cols tab me is column ke Min number ko Max ke barabar ya chhota karein."
                    )
                )
            }
            if (h.inputType == com.example.core.model.ManualInputType.DROPDOWN && h.options.isEmpty()) {
                issues.add(
                    HealthIssue(
                        id = "r33_dd_empty_${h.id}",
                        severity = HealthSeverity.WARNING,
                        category = "33kV Cols",
                        title = "33 kV (${h.label.ifBlank { h.id }}) Dropdown list khali hai",
                        reason = "Data Type 'Dropdown' chuna hai par options add nahi kiye.",
                        fixTarget = CustomizeFixTarget.REPORT33_COLS,
                        solution = "33kV Cols tab me comma-separated options dalein ya Data Type badlein."
                    )
                )
            }
            for ((bi, br) in h.conditionalRules.withIndex()) {
                for (cl in br.clauses) {
                    if (cl.source.equals("TOKEN", true) && cl.column.isNotBlank() && cl.column.lowercase() !in tokenByKey) {
                        issues.add(
                            HealthIssue(
                                id = "r33_cond_tok_${h.id}_${bi}_${cl.column}",
                                severity = HealthSeverity.ERROR,
                                category = "33kV Cols",
                                title = "33 kV (${h.label.ifBlank { h.id }}) rule #${bi + 1} me token {${cl.column}} nahi mila",
                                reason = "Condition me diya gaya Source A token maujood nahi hai.",
                                fixTarget = CustomizeFixTarget.REPORT33_COLS,
                                solution = "33kV Cols tab me sahi token chunein ya Tokens tab me {${cl.column}} banayein."
                            )
                        )
                    }
                    if (ConditionalTokenEvaluator.opNeedsSourceB(cl.op) &&
                        cl.compareSource.equals("TOKEN", true) &&
                        cl.compareColumn.isNotBlank() &&
                        cl.compareColumn.lowercase() !in tokenByKey
                    ) {
                        issues.add(
                            HealthIssue(
                                id = "r33_cond_tokb_${h.id}_${bi}_${cl.compareColumn}",
                                severity = HealthSeverity.ERROR,
                                category = "33kV Cols",
                                title = "33 kV (${h.label.ifBlank { h.id }}) rule #${bi + 1} me Source B token {${cl.compareColumn}} nahi mila",
                                reason = "Condition me diya gaya Source B token maujood nahi hai.",
                                fixTarget = CustomizeFixTarget.REPORT33_COLS,
                                solution = "33kV Cols tab me sahi Source B token chunein ya Tokens tab me {${cl.compareColumn}} banayein."
                            )
                        )
                    }
                }
            }
        }

        // 7. Extra Columns (Events, Feeders, Report33)
        listOf(
            Triple(ExtraTarget.EVENTS, config.eventsExtraColumns, ExtraAndHighlightEngine.builtInFieldsForEvents()),
            Triple(ExtraTarget.FEEDERS, config.feedersExtraColumns, ExtraAndHighlightEngine.builtInFieldsForFeeders()),
            Triple(ExtraTarget.REPORT33, config.report33ExtraColumns, ExtraAndHighlightEngine.builtInFieldsForReport33())
        ).forEach { (target, cols, builtIns) ->
            val knownFields = builtIns.map { it.key.lowercase() }.toMutableSet()
            for (col in cols) {
                if (col.kind == ExtraColKind.CALCULATED) {
                    val errs = validateCalculatedSpec(
                        col = col,
                        availableFieldKeysLower = knownFields,
                        customTokens = config.customTokens,
                        tokenContext = tokenContext
                    )
                    for (err in errs) {
                        issues.add(
                            HealthIssue(
                                id = "xcol_${target.raw}_${col.id}_${err.hashCode()}",
                                severity = HealthSeverity.ERROR,
                                category = "Extra Cols (${target.label})",
                                title = "Extra column \"${col.label}\" (${target.label})",
                                reason = err,
                                fixTarget = CustomizeFixTarget.EXTRA_COLS,
                                solution = "Extra Cols tab me \"${col.label}\" ka formula/operand dobara set karein."
                            )
                        )
                    }
                }
                knownFields.add(col.id.lowercase())
                knownFields.add("extra:${col.id.lowercase()}")
            }
        }

        // 8. Highlight Rules (Events, Feeders, Register, 33 kV Report)
        val regAllFields = ExtraAndHighlightEngine.builtInFieldsForRegister() +
            config.customRegisterColumns.map { ExtraAndHighlightEngine.FieldOption(it.id, it.header.ifBlank { it.id }) }
        listOf(
            Triple(ExtraTarget.EVENTS, config.eventsHighlightRules, ExtraAndHighlightEngine.allFields(ExtraAndHighlightEngine.builtInFieldsForEvents(), config.eventsExtraColumns)),
            Triple(ExtraTarget.FEEDERS, config.feedersHighlightRules, ExtraAndHighlightEngine.allFields(ExtraAndHighlightEngine.builtInFieldsForFeeders(), config.feedersExtraColumns)),
            Triple(ExtraTarget.REGISTER, config.registerHighlightRules, regAllFields),
            Triple(ExtraTarget.REPORT33, config.report33HighlightRules, ExtraAndHighlightEngine.allFields(ExtraAndHighlightEngine.builtInFieldsForReport33(), config.report33ExtraColumns))
        ).forEach { (target, rules, allFields) ->
            val fieldSet = allFields.map { it.key.lowercase() }.toSet()
            for (rule in rules) {
                val errs = validateHighlightRule(rule, fieldSet)
                for (err in errs) {
                    issues.add(
                        HealthIssue(
                            id = "hl_${target.raw}_${rule.id}_${err.hashCode()}",
                            severity = HealthSeverity.ERROR,
                            category = "Highlights (${target.label})",
                            title = "Highlight rule \"${rule.name}\" (${target.label})",
                            reason = err,
                            fixTarget = CustomizeFixTarget.HIGHLIGHTS,
                            solution = "Highlights tab me \"${rule.name}\" ki shartein (field/value) sudharein."
                        )
                    )
                }
            }
        }

        // 9. Layout sanity checks (Events, Feeders, Register, 33 kV)
        listOf(
            "Events" to config.eventsLayout,
            "Feeders" to config.feedersLayout,
            "Register" to config.registerLayout,
            "33 kV" to config.report33Layout
        ).forEach { (name, layout) ->
            if (layout.fontSizeSp < 6.5f || layout.fontSizeSp > 18f) {
                issues.add(
                    HealthIssue(
                        id = "layout_font_$name",
                        severity = HealthSeverity.WARNING,
                        category = "Layout",
                        title = "$name layout font size unusual (${layout.fontSizeSp} sp)",
                        reason = "Font size bahut chhota ya bada hone se text kat sakta hai.",
                        fixTarget = CustomizeFixTarget.LAYOUT,
                        solution = "Layout tab me $name ka font size 7.5–13 sp ke beech rakhein ya Reset karein."
                    )
                )
            }
            val tinyCols = layout.columnWidths.filterValues { it in 1..27 }
            if (tinyCols.isNotEmpty()) {
                issues.add(
                    HealthIssue(
                        id = "layout_width_$name",
                        severity = HealthSeverity.WARNING,
                        category = "Layout",
                        title = "$name layout me bahut patla column mila",
                        reason = "Columns (${tinyCols.keys.joinToString(", ")}) ki chaudai 28dp se kam hai.",
                        fixTarget = CustomizeFixTarget.LAYOUT,
                        solution = "Layout tab me column width badhayein ya 'Best Fit' / Reset dabayein."
                    )
                )
            }
        }

        // 10. Custom Tabs + non-iterating header checks
        val allTabIds = config.customTabs.map { it.id.lowercase() }.toSet() + setOf("events", "reports", "feeders", "inputs")
        val allTextTplIds = config.effectiveTextTemplates().map { it.id.lowercase() }.toSet()
        val iterableKeysAll = allIterableTableKeys(
            customTabs = config.customTabs,
            eventsExtraColumns = config.eventsExtraColumns,
            feedersExtraColumns = config.feedersExtraColumns,
            report33ExtraColumns = config.report33ExtraColumns
        )
        for (tab in config.customTabs) {
            val errs = validateCustomTab(tab, allTabIds, allTextTplIds, tokenByKey, tokenEvals)
            for (err in errs) {
                issues.add(
                    HealthIssue(
                        id = "ctab_${tab.id}_${err.hashCode()}",
                        severity = HealthSeverity.ERROR,
                        category = "My Tabs",
                        title = "Tab \"${tab.name}\" me error",
                        reason = err,
                        fixTarget = CustomizeFixTarget.CUSTOM_TABS,
                        solution = "My Tabs editor me \"${tab.name}\" kholkar missing column/button target ya formula theek karein."
                    )
                )
            }
            for (iterErr in findIterableRefsInNonIteratingText(tab.exportHeader, "Tab \"${tab.name}\" Export Header", tokenByKey, iterableKeysAll)) {
                issues.add(
                    HealthIssue(
                        id = "ctab_hdr_iter_${tab.id}_${iterErr.hashCode()}",
                        severity = HealthSeverity.ERROR,
                        category = "My Tabs",
                        title = "Tab \"${tab.name}\" Export Header — iteration-only token error",
                        reason = iterErr,
                        fixTarget = CustomizeFixTarget.CUSTOM_TABS,
                        solution = "Export Header me iteration nahi hota. Iterable token/column kewal Export Item Template me rakhein ya fixed/SINGLE/ALL/Script token use karein."
                    )
                )
            }
        }

        // 11. Register PDF Summary Title (non-iterating)
        for (iterErr in findIterableRefsInNonIteratingText(config.registerLayout.pdfSummaryTitle, "PDF Summary Title", tokenByKey, iterableKeysAll)) {
            issues.add(
                HealthIssue(
                    id = "reg_pdf_sum_iter_${iterErr.hashCode()}",
                    severity = HealthSeverity.ERROR,
                    category = "Layout",
                    title = "PDF Summary Title — iteration-only token error",
                    reason = iterErr,
                    fixTarget = CustomizeFixTarget.LAYOUT,
                    solution = "PDF Summary Title me iteration nahi hota. Iterable token/column kewal PDF Summary Item Template me rakhein ya fixed token use karein."
                )
            )
        }

        return issues
    }

    // ---------------- Delete Usage Finders (#1) ----------------

    fun findDropdownCodeUsages(
        category: String,
        code: String,
        events: List<EventRow>,
        remarks: RemarksTemplateConfig,
        customRegisterCols: List<CustomRegisterColumnConfig>
    ): List<String> {
        val clean = code.trim()
        if (clean.isEmpty()) return emptyList()
        val usages = ArrayList<String>()

        val eventHits = when (category.lowercase()) {
            "flag" -> events.count { it.flag.trim().equals(clean, ignoreCase = true) }
            "type" -> events.count { it.type.trim().equals(clean, ignoreCase = true) }
            "side" -> events.count { it.side.trim().equals(clean, ignoreCase = true) }
            else -> 0
        }
        if (eventHits > 0) {
            usages.add("Events sheet me $eventHits row(s) is code ko use kar rahi hain")
        }

        for (rule in remarks.customRules) {
            val usedInRule = when (category.lowercase()) {
                "flag" -> rule.flags.any { it.trim().equals(clean, ignoreCase = true) }
                "type" -> rule.types.any { it.trim().equals(clean, ignoreCase = true) }
                "side" -> rule.sides.any { it.trim().equals(clean, ignoreCase = true) }
                else -> false
            }
            if (usedInRule) {
                usages.add("Remark rule \"${rule.name}\" me use ho raha hai")
            }
        }

        if (category.equals("type", ignoreCase = true)) {
            for (col in customRegisterCols) {
                if (col.types.any { it.trim().equals(clean, ignoreCase = true) } ||
                    col.subtractTypes.any { it.trim().equals(clean, ignoreCase = true) }
                ) {
                    usages.add("Custom Register column \"${col.header}\" me use ho raha hai")
                }
            }
        }

        return usages
    }

    fun findPlaceholderUsages(
        key: String,
        remarks: RemarksTemplateConfig
    ): List<String> {
        val clean = key.trim()
        if (clean.isEmpty()) return emptyList()
        val target = "{$clean}".lowercase()
        val usages = ArrayList<String>()
        listOf(
            "TR" to remarks.tr,
            "BD" to remarks.bd,
            "TRBD" to remarks.trbd,
            "SD" to remarks.sd,
            "RO" to remarks.ro,
            "OP" to remarks.op,
            "FR" to remarks.fr,
            "TR+BD Merged" to remarks.trAndBdMerged
        ).forEach { (name, tpl) ->
            if (tpl.lowercase().contains(target)) {
                usages.add("Remarks template ($name) me use ho raha hai")
            }
        }
        remarks.customRules.forEach { rule ->
            if (rule.template.lowercase().contains(target)) {
                usages.add("Remark rule \"${rule.name}\" me use ho raha hai")
            }
        }
        if (remarks.universalPrefixTemplate.lowercase().contains(target) ||
            remarks.kv132LineTemplate.lowercase().contains(target) ||
            remarks.kv33LineTemplate.lowercase().contains(target) ||
            remarks.otherKvLineTemplate.lowercase().contains(target)
        ) {
            usages.add("Universal Remarks prefix / per-kV line format me use ho raha hai")
        }
        return usages
    }

    fun findRemarkRuleUsages(rule: RemarkCustomRule): List<String> {
        val list = ArrayList<String>()
        if (rule.enabled) {
            list.add("Ye remark rule abhi ACTIVE hai — delete karne par matched events default remark phrasing par chale jayenge.")
        }
        if (rule.kvList.isNotEmpty()) {
            list.add("kV filter: ${rule.kvList.joinToString(", ")}")
        }
        if (rule.types.isNotEmpty()) {
            list.add("Types filter: ${rule.types.joinToString(", ")}")
        }
        if (rule.cbList.isNotEmpty()) {
            list.add("CB filter: ${rule.cbList.joinToString(", ")}")
        }
        if (rule.minMinutes > 0 || rule.maxMinutes > 0) {
            list.add("Duration: ${rule.minMinutes}–${if (rule.maxMinutes > 0) rule.maxMinutes else "∞"} min")
        }
        return list
    }

    fun findHighlightRuleUsages(rule: HighlightRuleConfig, matchCount: Int = 0): List<String> {
        val list = ArrayList<String>()
        if (rule.enabled) {
            list.add("Ye highlight rule abhi ACTIVE hai (${rule.conditions.size} shart)")
        }
        if (matchCount > 0) {
            list.add("Abhi ke data me $matchCount row(s) is rule se highlight ho rahi hain")
        }
        if (rule.countAsError) {
            list.add("\"Count as error\" chalu hai — hatane par error count badal sakta hai")
        }
        return list
    }

    fun findCustomRegColUsages(
        col: CustomRegisterColumnConfig,
        customTokens: List<CustomTokenConfig>,
        templates: List<TextTemplateConfig>
    ): List<String> {
        val list = ArrayList<String>()
        val refId = col.id.lowercase()
        customTokens.forEach { tok ->
            val s = tok.spec
            if (s != null && s.source.equals(TokenSources.REGISTER, true) &&
                (s.column.equals(refId, true) || s.column.equals("custom:$refId", true))
            ) {
                list.add("Token {${tok.key}} is column se juda hai")
            }
        }
        templates.forEach { tpl ->
            val inExtra = tpl.extraSections.any { sec ->
                sec.title.lowercase().contains("{$refId}") ||
                    sec.itemTemplate.lowercase().contains("{$refId}")
            }
            val inBlocks = tpl.blocks.any { blk ->
                blk.title.lowercase().contains("{$refId}") ||
                    blk.text.lowercase().contains("{$refId}") ||
                    blk.itemTemplate.lowercase().contains("{$refId}")
            }
            if (tpl.itemTemplate.lowercase().contains("{$refId}") ||
                tpl.simpleTextTemplate.lowercase().contains("{$refId}") ||
                tpl.headerTemplate.lowercase().contains("{$refId}") ||
                tpl.footerTemplate.lowercase().contains("{$refId}") ||
                inExtra ||
                inBlocks
            ) {
                list.add("Text template \"${tpl.name}\" me {$refId} use ho raha hai")
            }
        }
        return list
    }

    fun findTextTemplateUsages(
        template: TextTemplateConfig,
        customTabs: List<CustomTabConfig>,
        isActive: Boolean
    ): List<String> {
        val list = ArrayList<String>()
        if (isActive) {
            list.add("Ye abhi active Text Report template hai")
        }
        customTabs.forEach { tab ->
            tab.buttons.forEach { btn ->
                if (btn.action == CustomTabActionType.OPEN_TEXT_REPORT && isActive) {
                    list.add("Custom tab \"${tab.name}\" ka button \"${btn.label}\" active Text Report kholta hai")
                }
            }
        }
        return list
    }

    // ---------------- Regex Validation ----------------

    fun validateCustomRegex(pattern: String, sampleInput: String = ""): ValidationFeedback {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) {
            return ValidationFeedback(previewText = "Koi regex set nahi hai", isSuccess = true)
        }
        return try {
            val regex = Regex(trimmed)
            val preview = if (sampleInput.isEmpty()) {
                "Regex syntax bilkul sahi hai."
            } else {
                val ok = regex.matches(sampleInput)
                if (ok) "Test \"$sampleInput\" → MATCH (Sahi hai)"
                else "Test \"$sampleInput\" → MATCH NAHI hua (Error dikhayega)"
            }
            ValidationFeedback(previewText = preview, isSuccess = true)
        } catch (e: Exception) {
            val reason = e.message?.lineSequence()?.firstOrNull().orEmpty().ifBlank { "Invalid regular expression syntax" }
            ValidationFeedback(
                previewText = "",
                isSuccess = false,
                errors = listOf("Regex syntax galat hai: $reason")
            )
        }
    }

    // ---------------- Custom Register Column Preview & Errors ----------------

    fun validateCustomRegisterColumn(
        col: CustomRegisterColumnConfig,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext?
    ): List<String> {
        val errors = ArrayList<String>()
        if (col.header.isBlank()) {
            errors.add("Column header khali hai.")
        }
        when (col.operation) {
            CustomRegOp.STATIC -> {
                if (col.staticText.contains('{')) {
                    val tokenMap = customTokens.associateBy { it.key.trim().lowercase() }
                    val evalMap = if (tokenContext != null) TokenEngine.evaluateAllTokens(customTokens, tokenContext) else emptyMap()
                    for (m in BRACED_KEY_REGEX.findAll(col.staticText)) {
                        val k = m.groupValues[1].trim()
                        val kLow = k.lowercase()
                        val tok = tokenMap[kLow]
                        if (tok == null) {
                            errors.add("Static text me {$k} token nahi mila (delete ho chuka hai ya galat naam hai).")
                        } else {
                            val ev = evalMap[kLow]
                            if (ev != null && (ev.status == TokenStatus.BROKEN || ev.status == TokenStatus.CYCLE)) {
                                errors.add("Token {$k} kaam nahi kar raha: ${ev.reason}")
                            }
                        }
                    }
                }
            }
            CustomRegOp.SUBTRACT_TYPES -> {
                if (col.types.isEmpty()) errors.add("Main 'Include types' khali hain — kuch ghatane ke liye kam se kam ek type chunein.")
                if (col.subtractTypes.isEmpty()) errors.add("'Subtract types' khali hain — kaunse types ghatane hain wo chunein.")
            }
            else -> {
                if (col.types.isEmpty()) errors.add("Kam se kam ek event type (ya ALL) chunein, warna result hamesha khali/0 aayega.")
            }
        }
        return errors
    }

    fun previewCustomRegisterColumn(
        col: CustomRegisterColumnConfig,
        registerBlocks: List<RegisterBlock>,
        feeders: List<FeederRow>,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext?
    ): ValidationFeedback {
        val errors = validateCustomRegisterColumn(col, customTokens, tokenContext).toMutableList()
        if (tokenContext != null && !tokenContext.mode.equals("R", ignoreCase = true)) {
            val preview = if (col.operation == CustomRegOp.STATIC && !col.staticText.contains('{')) {
                col.staticText
            } else {
                "Mode E me Register band hai — Report (R) mode me live data dikhega."
            }
            return ValidationFeedback(previewText = preview, isSuccess = errors.isEmpty(), errors = errors)
        }
        val blocks = if (tokenContext != null) {
            buildRegisterBlocks(
                validEvents = tokenContext.parsedValidEvents,
                feeders = feeders,
                customColumns = listOf(col),
                customTokens = customTokens,
                tokenContext = tokenContext
            )
        } else {
            registerBlocks
        }
        val firstBlock = blocks.firstOrNull { block ->
            block.rows.any { !it.customValues[col.id].isNullOrBlank() }
        } ?: blocks.firstOrNull()
        val sampleVal = firstBlock?.rows?.firstNotNullOfOrNull { it.customValues[col.id]?.takeIf { v -> v.isNotBlank() } }
            ?: firstBlock?.rows?.firstOrNull()?.customValues?.get(col.id)
            ?: "—"
        val previewLabel = if (firstBlock != null) {
            "CB-${firstBlock.cbNo} (${firstBlock.feederName}): $sampleVal"
        } else {
            "Abhi Register me koi valid event row nahi hai (Sample value: $sampleVal)"
        }
        return ValidationFeedback(previewText = previewLabel, isSuccess = errors.isEmpty(), errors = errors)
    }

    // ---------------- Extra Column Preview & Errors ----------------

    fun validateCalculatedSpec(
        col: ExtraColumnConfig,
        availableFieldKeysLower: Set<String>,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext?
    ): List<String> {
        val errors = ArrayList<String>()
        val spec = col.calc
        if (spec == null) {
            errors.add("Calculated column ka formula settings set nahi hai.")
            return errors
        }
        if (spec.colA.isBlank()) {
            errors.add("Column A chuna nahi gaya.")
        } else if (spec.colA.trim().lowercase() !in availableFieldKeysLower) {
            errors.add("Column A (\"${spec.colA}\") ab maujood nahi hai (shayed delete ho gaya).")
        }

        when (spec.operandBMode) {
            CalcOperandMode.COLUMN -> {
                if (spec.colB.isBlank()) {
                    errors.add("Column B chuna nahi gaya.")
                } else if (spec.colB.trim().lowercase() !in availableFieldKeysLower) {
                    errors.add("Column B (\"${spec.colB}\") ab maujood nahi hai (shayed delete ho gaya).")
                }
            }
            CalcOperandMode.FIXED -> {
                if (spec.op == CalcOp.DIV && spec.fixedB.trim().toDoubleOrNull()?.let { abs(it) < 1e-12 } == true) {
                    errors.add("0 se divide (÷) nahi kar sakte.")
                } else if ((spec.op == CalcOp.ADD || spec.op == CalcOp.SUB || spec.op == CalcOp.MUL || spec.op == CalcOp.DIV) &&
                    spec.fixedB.isNotBlank() && spec.fixedB.trim().toDoubleOrNull() == null
                ) {
                    errors.add("Fixed value \"${spec.fixedB}\" number nahi hai (${spec.op.label} ke liye number chahiye).")
                }
            }
            CalcOperandMode.TOKEN -> {
                val rawKey = spec.tokenKeyB.trim().removePrefix("{").removeSuffix("}")
                if (rawKey.isEmpty()) {
                    errors.add("Token key khali hai.")
                } else {
                    val tok = customTokens.firstOrNull { it.key.equals(rawKey, ignoreCase = true) }
                    if (tok == null) {
                        errors.add("Token {$rawKey} nahi mila (delete ho gaya ya galat naam hai).")
                    } else if (tokenContext != null) {
                        val eval = TokenEngine.evaluateToken(tok, tokenContext, customTokens)
                        if (eval.status == TokenStatus.BROKEN || eval.status == TokenStatus.CYCLE) {
                            errors.add("Token {$rawKey} broken hai: ${eval.reason}")
                        }
                    }
                }
            }
        }
        return errors
    }

    fun previewExtraCalculatedColumn(
        col: ExtraColumnConfig,
        target: ExtraTarget,
        events: List<EventRow>,
        feeders: List<FeederRow>,
        validationById: Map<String, ValidatedEvent>,
        report33Rows: List<Report33Row>,
        allExtraCols: List<ExtraColumnConfig>,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext?
    ): ValidationFeedback {
        val builtIns = when (target) {
            ExtraTarget.EVENTS -> ExtraAndHighlightEngine.builtInFieldsForEvents()
            ExtraTarget.FEEDERS -> ExtraAndHighlightEngine.builtInFieldsForFeeders()
            ExtraTarget.REGISTER -> ExtraAndHighlightEngine.builtInFieldsForRegister()
            ExtraTarget.REPORT33 -> ExtraAndHighlightEngine.builtInFieldsForReport33()
        }
        val knownFields = (builtIns.map { it.key.lowercase() } +
            allExtraCols.filter { it.id != col.id }.flatMap { listOf(it.id.lowercase(), "extra:${it.id.lowercase()}") }).toSet()

        if (col.kind != ExtraColKind.CALCULATED) {
            if (col.kind == ExtraColKind.DROPDOWN && col.options.isEmpty()) {
                return ValidationFeedback(
                    previewText = "Dropdown options khali hain — neeche options add karein.",
                    isSuccess = false,
                    errors = listOf("Dropdown ke liye kam se kam ek option likhna zaroori hai.")
                )
            }
            return ValidationFeedback(
                previewText = "${col.label.ifBlank { "Column" }} (${col.kind.label}) table me dikhne ke liye taiyar hai.",
                isSuccess = true
            )
        }

        val errors = validateCalculatedSpec(col, knownFields, customTokens, tokenContext).toMutableList()

        // Evaluate against first real non-blank row (or first row)
        var rowLabel = "Sample row"
        var fields: Map<String, String> = emptyMap()
        var rowFeederId: String? = null
        var rowCbNo: String? = null
        val colsWithTarget = allExtraCols.filter { it.id != col.id } + col

        when (target) {
            ExtraTarget.EVENTS -> {
                val sampleRow = events.firstOrNull { !it.isCompletelyBlank() } ?: events.firstOrNull()
                if (sampleRow != null) {
                    rowLabel = if (sampleRow.cbNo.isNotBlank()) "Event CB-${sampleRow.cbNo}" else "Row 1"
                    val base = ExtraAndHighlightEngine.buildEventBaseFields(sampleRow, validationById[sampleRow.id])
                    fields = ExtraAndHighlightEngine.evaluateExtraColumns(
                        baseFields = base,
                        extraCols = colsWithTarget.filter { it.id != col.id },
                        rawCustomValues = sampleRow.customValues,
                        customTokens = customTokens,
                        tokenContext = tokenContext,
                        rowCbNo = sampleRow.cbNo
                    ).first
                    rowCbNo = sampleRow.cbNo
                }
            }
            ExtraTarget.FEEDERS -> {
                val fd = feeders.firstOrNull()
                if (fd != null) {
                    rowLabel = "Feeder CB-${fd.cbNo} ${fd.name}"
                    val base = ExtraAndHighlightEngine.buildFeederBaseFields(fd)
                    fields = ExtraAndHighlightEngine.evaluateExtraColumns(
                        baseFields = base,
                        extraCols = colsWithTarget.filter { it.id != col.id },
                        rawCustomValues = fd.customValues,
                        customTokens = customTokens,
                        tokenContext = tokenContext,
                        rowFeederId = fd.id,
                        rowCbNo = fd.cbNo
                    ).first
                    rowFeederId = fd.id
                    rowCbNo = fd.cbNo
                }
            }
            ExtraTarget.REPORT33 -> {
                val r33 = report33Rows.firstOrNull()
                if (r33 != null) {
                    rowLabel = r33.feederDisplay
                    val base = ExtraAndHighlightEngine.buildReport33BaseFields(r33)
                    fields = ExtraAndHighlightEngine.evaluateExtraColumns(
                        baseFields = base,
                        extraCols = colsWithTarget.filter { it.id != col.id },
                        rawCustomValues = r33.customValues,
                        customTokens = customTokens,
                        tokenContext = tokenContext,
                        rowCbNo = r33.cbNo
                    ).first
                    rowCbNo = r33.cbNo
                }
            }
            ExtraTarget.REGISTER -> {
                val block = tokenContext?.registerBlocks?.firstOrNull { it.rows.isNotEmpty() }
                val row = block?.rows?.firstOrNull()
                if (block != null && row != null) {
                    rowLabel = "Register CB-${block.cbNo}"
                    fields = ExtraAndHighlightEngine.buildRegisterRowFields(block, row)
                    rowCbNo = block.cbNo
                }
            }
        }

        val spec = col.calc
        val computed = if (spec != null && fields.isNotEmpty()) {
            ExtraAndHighlightEngine.evaluateCalculatedColumn(col, fields, customTokens, tokenContext, rowFeederId, rowCbNo)
        } else {
            ""
        }

        // Check runtime sample errors (e.g. non-numeric math, TIME_DIFF end < start, div by 0)
        if (errors.isEmpty() && spec != null && fields.isNotEmpty() && computed.isEmpty()) {
            val valA = fields.entries.firstOrNull { it.key.equals(spec.colA, true) }?.value.orEmpty()
            val valB = when (spec.operandBMode) {
                CalcOperandMode.COLUMN -> fields.entries.firstOrNull { it.key.equals(spec.colB, true) }?.value.orEmpty()
                CalcOperandMode.FIXED -> spec.fixedB
                CalcOperandMode.TOKEN -> if (tokenContext != null && spec.tokenKeyB.isNotBlank()) {
                    TokenEngine.interpolateWithTokens("{${spec.tokenKeyB.trim().removePrefix("{").removeSuffix("}")}}", customTokens, tokenContext, rowFeederId, rowCbNo)
                } else ""
            }
            if (valA.isNotBlank() && valB.isNotBlank()) {
                when (spec.op) {
                    CalcOp.ADD, CalcOp.SUB, CalcOp.MUL, CalcOp.DIV -> {
                        if (valA.trim().toDoubleOrNull() == null) errors.add("$rowLabel me \"${spec.colA}\" = \"$valA\" number nahi hai.")
                        if (valB.trim().toDoubleOrNull() == null) errors.add("$rowLabel me doosri value \"$valB\" number nahi hai.")
                        if (spec.op == CalcOp.DIV && valB.trim().toDoubleOrNull()?.let { abs(it) < 1e-12 } == true) {
                            errors.add("$rowLabel me 0 se divide ho raha hai.")
                        }
                    }
                    CalcOp.TIME_DIFF -> {
                        errors.add("$rowLabel me \"$valA\" aur \"$valB\" HHMM format me nahi hain ya Tak < Se hai.")
                    }
                    CalcOp.JOIN -> {}
                }
            }
        }

        val preview = if (fields.isEmpty()) {
            if (target == ExtraTarget.REPORT33) "Report (R) mode me 33 kV data par preview dikhega."
            else "Abhi koi row nahi hai."
        } else {
            "$rowLabel → ${computed.ifEmpty { "(khali)" }}"
        }
        return ValidationFeedback(previewText = preview, isSuccess = errors.isEmpty(), errors = errors)
    }

    // ---------------- Highlight Rule Preview & Errors ----------------

    fun validateHighlightRule(
        rule: HighlightRuleConfig,
        knownFieldKeysLower: Set<String>
    ): List<String> {
        val errors = ArrayList<String>()
        if (rule.name.isBlank()) errors.add("Rule ka naam khali hai.")
        if (rule.conditions.isEmpty()) {
            errors.add("Kam se kam ek shart (condition) add karein.")
            return errors
        }
        rule.conditions.forEachIndexed { idx, cond ->
            val n = idx + 1
            if (cond.field.isBlank()) {
                errors.add("Shart #$n me column chuna nahi gaya.")
            } else if (cond.field.trim().lowercase() !in knownFieldKeysLower) {
                errors.add("Shart #$n ka column \"${cond.field}\" delete ho chuka hai ya galat hai.")
            }
            when (cond.op) {
                HighlightOp.GT, HighlightOp.GTE, HighlightOp.LT, HighlightOp.LTE -> {
                    val v = cond.value.trim()
                    if (v.isEmpty()) errors.add("Shart #$n me ${cond.op.label} ke liye number ya HHMM likhein.")
                    else if (v.toDoubleOrNull() == null && !(v.length == 4 && v.all { it.isDigit() })) {
                        errors.add("Shart #$n ki value \"$v\" number ya 4-digit HHMM nahi hai.")
                    }
                }
                HighlightOp.BETWEEN -> {
                    val parts = cond.value.split(",", "..").map { it.trim() }.filter { it.isNotEmpty() }
                    if (parts.size != 2) errors.add("Shart #$n me 'between' ke liye min,max likhein (e.g. 10,50).")
                }
                HighlightOp.REGEX_MATCH -> {
                    if (cond.value.isBlank()) errors.add("Shart #$n me regex pattern likhein.")
                    else {
                        val rErr = validateCustomRegex(cond.value).errors.firstOrNull()
                        if (rErr != null) errors.add("Shart #$n regex galat hai: $rErr")
                    }
                }
                HighlightOp.IN_LIST, HighlightOp.NOT_IN_LIST -> {
                    if (cond.value.isBlank()) errors.add("Shart #$n me comma-separated list likhein (e.g. TR, BD, SD).")
                }
                HighlightOp.CONTAINS, HighlightOp.NOT_CONTAINS, HighlightOp.STARTS_WITH, HighlightOp.ENDS_WITH -> {
                    if (cond.value.isBlank()) errors.add("Shart #$n me '${cond.op.label}' ke liye text likhein.")
                }
                else -> {}
            }
        }
        return errors
    }

    fun previewHighlightRule(
        rule: HighlightRuleConfig,
        target: ExtraTarget,
        events: List<EventRow>,
        feeders: List<FeederRow>,
        validationById: Map<String, ValidatedEvent>,
        report33Rows: List<Report33Row>,
        extraCols: List<ExtraColumnConfig>,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext?,
        registerBlocks: List<com.example.core.model.RegisterBlock> = tokenContext?.registerBlocks.orEmpty(),
        customRegisterCols: List<CustomRegisterColumnConfig> = emptyList()
    ): ValidationFeedback {
        val builtIns = when (target) {
            ExtraTarget.EVENTS -> ExtraAndHighlightEngine.builtInFieldsForEvents()
            ExtraTarget.FEEDERS -> ExtraAndHighlightEngine.builtInFieldsForFeeders()
            ExtraTarget.REGISTER -> ExtraAndHighlightEngine.builtInFieldsForRegister() +
                customRegisterCols.map { ExtraAndHighlightEngine.FieldOption(it.id, it.header.ifBlank { it.id }) }
            ExtraTarget.REPORT33 -> ExtraAndHighlightEngine.builtInFieldsForReport33()
        }
        val knownFields = if (target == ExtraTarget.REGISTER) {
            builtIns.map { it.key.lowercase() }.toSet()
        } else {
            ExtraAndHighlightEngine.allFields(builtIns, extraCols).map { it.key.lowercase() }.toSet()
        }
        val errors = validateHighlightRule(rule, knownFields)
        if (errors.isNotEmpty()) {
            return ValidationFeedback(previewText = "", isSuccess = false, errors = errors)
        }

        val ruleForEval = rule.copy(enabled = true)
        var total = 0
        var matched = 0
        var firstMatchLabel = ""

        when (target) {
            ExtraTarget.EVENTS -> {
                val activeRows = events.filter { !it.isCompletelyBlank() || it.hasCustomValues() }
                total = activeRows.size
                for (row in activeRows) {
                    val fields = ExtraAndHighlightEngine.computeEventExtraValues(
                        row = row,
                        validation = validationById[row.id],
                        extraCols = extraCols,
                        customTokens = customTokens,
                        tokenContext = tokenContext
                    ).first
                    if (ExtraAndHighlightEngine.evaluateHighlightRules(listOf(ruleForEval), fields, allowCountAsError = true) != null) {
                        matched++
                        if (firstMatchLabel.isEmpty()) firstMatchLabel = "CB-${row.cbNo.ifBlank { "?" }} (${row.type})"
                    }
                }
            }
            ExtraTarget.FEEDERS -> {
                total = feeders.size
                for (fd in feeders) {
                    val fields = ExtraAndHighlightEngine.computeFeederExtraValues(
                        feeder = fd,
                        extraCols = extraCols,
                        customTokens = customTokens,
                        tokenContext = tokenContext
                    ).first
                    if (ExtraAndHighlightEngine.evaluateHighlightRules(listOf(ruleForEval), fields, allowCountAsError = false) != null) {
                        matched++
                        if (firstMatchLabel.isEmpty()) firstMatchLabel = "CB-${fd.cbNo} ${fd.name}"
                    }
                }
            }
            ExtraTarget.REGISTER -> {
                for (block in registerBlocks) {
                    for (r in block.rows) {
                        total++
                        val fields = ExtraAndHighlightEngine.buildRegisterRowFields(block, r)
                        if (ExtraAndHighlightEngine.evaluateHighlightRules(listOf(ruleForEval), fields, allowCountAsError = false) != null) {
                            matched++
                            if (firstMatchLabel.isEmpty()) firstMatchLabel = "CB-${block.cbNo} ${block.feederName}"
                        }
                    }
                }
            }
            ExtraTarget.REPORT33 -> {
                total = report33Rows.size
                for (r33 in report33Rows) {
                    val fields = ExtraAndHighlightEngine.computeReport33ExtraValues(
                        row = r33,
                        rawCellsForCb = r33.customValues,
                        extraCols = extraCols,
                        customTokens = customTokens,
                        tokenContext = tokenContext
                    ).first
                    if (ExtraAndHighlightEngine.evaluateHighlightRules(listOf(ruleForEval), fields, allowCountAsError = false) != null) {
                        matched++
                        if (firstMatchLabel.isEmpty()) firstMatchLabel = r33.feederDisplay
                    }
                }
            }
        }

        val stateTag = if (!rule.enabled) " (Rule abhi OFF hai)" else ""
        val preview = when {
            total == 0 -> if (target == ExtraTarget.REPORT33 || target == ExtraTarget.REGISTER) "Report (R) mode me rows match count dikhega$stateTag" else "Abhi sheet me koi row nahi hai$stateTag"
            matched == 0 -> "Abhi ke $total row(s) me se 0 match hue$stateTag"
            else -> "$matched / $total row(s) match hue · Jaise: $firstMatchLabel$stateTag"
        }
        return ValidationFeedback(previewText = preview, isSuccess = true)
    }

    // ---------------- Text Template Validation & Live Preview ----------------

    fun validPlaceholdersForSource(source: String): Set<String> {
        val raw = source.trim().lowercase()
        return when {
            raw == "register" -> setOf(
                "rowindex", "date", "totalrows", "regcbno", "feedername", "heading", "note",
                "tripse", "triptak", "tripdur", "tripflag", "bdse", "bdtak", "bddur", "bdreason",
                "sdse", "sdtak", "sddur", "sdreason", "rose", "rotak", "rodur", "rotype", "roreason",
                "totalwithro", "totalwithoutro", "usefulsupply"
            )
            raw == "events" -> setOf(
                "rowindex", "date", "totalrows", "evcbno", "se", "flag", "tak", "type", "side", "evreason", "jackbuscb", "dur", "evremark"
            )
            raw == "feeders" -> setOf(
                "rowindex", "date", "totalrows", "fdcbno", "kv", "name", "hidein33kv", "isjackbus", "fdremark"
            )
            raw == "meta" -> setOf(
                "rowindex", "date", "totalrows", "mode", "validcount", "errorcount", "historycount",
                "allremarks", "kv132remarks", "kv33remarks", "otherkvremarks"
            )
            raw == "inputs" -> setOf(
                "rowindex", "date", "totalrows", "inputkey", "inputlabel", "inputvalue", "inputunit"
            )
            raw == "tokens" -> setOf(
                "rowindex", "date", "totalrows", "tokenkey", "tokenlabel", "tokenvalue", "tokensource"
            )
            raw.startsWith(CustomTabEngine.SOURCE_PREFIX.lowercase()) -> setOf("rowindex", "date", "totalrows")
            else -> setOf(
                "rowindex", "date", "totalrows", "cbno", "substation", "feederdisplay",
                "scheduledsupply", "actualsupply", "compensated", "reason", "remarks"
            )
        }
    }

    fun validPlaceholdersForSources(
        sources: List<String>,
        customTabs: List<CustomTabConfig> = emptyList(),
        eventsExtraColumns: List<ExtraColumnConfig> = emptyList(),
        feedersExtraColumns: List<ExtraColumnConfig> = emptyList(),
        report33ExtraColumns: List<ExtraColumnConfig> = emptyList()
    ): Set<String> {
        val out = LinkedHashSet<String>()
        out.addAll(
            setOf(
                "rowindex", "date", "totalrows", "mode", "validcount", "errorcount", "historycount",
                "allremarks", "kv132remarks", "kv33remarks", "otherkvremarks"
            )
        )
        val effective = sources.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("report33") }
        for (src in effective) {
            val low = src.lowercase()
            out.addAll(validPlaceholdersForSource(low))
            when {
                low == "events" -> eventsExtraColumns.forEach { out.add(it.id.lowercase()) }
                low == "feeders" -> feedersExtraColumns.forEach { out.add(it.id.lowercase()) }
                low == "report33" -> report33ExtraColumns.forEach { out.add(it.id.lowercase()) }
                low.startsWith(CustomTabEngine.SOURCE_PREFIX.lowercase()) -> {
                    val tabId = src.substring(CustomTabEngine.SOURCE_PREFIX.length)
                    val tab = customTabs.firstOrNull { it.id.equals(tabId, ignoreCase = true) }
                    tab?.columns?.forEach { col ->
                        out.add(col.id.lowercase())
                        val safe = col.label.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_')
                        if (safe.isNotEmpty()) out.add(safe)
                    }
                }
            }
        }
        return out
    }

    private fun isRowRelativeSource(source: String): Boolean {
        val low = source.trim().lowercase()
        return low.isNotEmpty() && low != "static" && low != "meta"
    }

    /**
     * True when a custom token depends on row iteration (no fixed single row target),
     * so placing it in a non-iterating Simple Text / Header / Footer block is ambiguous.
     */
    fun isTokenIterable(
        token: CustomTokenConfig,
        tokenMap: Map<String, CustomTokenConfig>,
        visiting: MutableSet<String> = HashSet()
    ): Boolean {
        val keyLow = token.key.trim().lowercase()
        if (keyLow.isEmpty() || !visiting.add(keyLow)) return false
        return try {
            when {
                token.manualSpec != null -> false
                token.scriptSpec != null -> false
                token.conditionalSpec != null -> {
                    val cs = token.conditionalSpec
                    fun refIsRowRel(src: String, rowId: String, fbCb: String): Boolean {
                        if (src.equals("TOKEN", ignoreCase = true)) return false
                        return isRowRelativeSource(src) && rowId.isBlank() && fbCb.isBlank()
                    }
                    fun nestedTokenIter(src: String, col: String): Boolean {
                        if (!src.equals("TOKEN", ignoreCase = true)) return false
                        val refTok = tokenMap[col.trim().lowercase()] ?: return false
                        return isTokenIterable(refTok, tokenMap, visiting)
                    }
                    val elseRowRel = (cs.elseSource.isNotBlank() && refIsRowRel(cs.elseSource, cs.elseRowIdentity, cs.elseFallbackCb)) ||
                        nestedTokenIter(cs.elseSource, cs.elseColumn)
                    val branchRowRel = cs.branches.any { b ->
                        (b.resultSource.isNotBlank() && refIsRowRel(b.resultSource, b.resultRowIdentity, b.resultFallbackCb)) ||
                            nestedTokenIter(b.resultSource, b.resultColumn) ||
                            b.clauses.any { c ->
                                refIsRowRel(c.source, c.rowIdentity, c.fallbackCb) ||
                                    nestedTokenIter(c.source, c.column) ||
                                    (c.compareSource.isNotBlank() && refIsRowRel(c.compareSource, c.compareRowIdentity, c.compareFallbackCb)) ||
                                    nestedTokenIter(c.compareSource, c.compareColumn)
                            }
                    }
                    elseRowRel || branchRowRel
                }
                token.spec != null -> {
                    val sp = token.spec
                    when {
                        sp.source.equals(TokenSources.STATIC, ignoreCase = true) -> {
                            hasIterableNestedRef(token.value, tokenMap, visiting)
                        }
                        sp.source.equals(TokenSources.META, ignoreCase = true) -> false
                        sp.scope == TokenScope.ROW -> true
                        sp.extraSources.any { it.scope == TokenScope.ROW } -> true
                        else -> false
                    }
                }
                else -> hasIterableNestedRef(token.value, tokenMap, visiting)
            }
        } finally {
            visiting.remove(keyLow)
        }
    }

    private fun hasIterableNestedRef(
        text: String,
        tokenMap: Map<String, CustomTokenConfig>,
        visiting: MutableSet<String>
    ): Boolean {
        if (!text.contains('{')) return false
        val tableKeys = allIterableTableKeys()
        for (m in BRACED_KEY_REGEX.findAll(text)) {
            val expr = m.groupValues[1].trim()
            val name = expr.substringBefore('(').trim().lowercase()
            val refTok = tokenMap[name]
            if (refTok != null) {
                if (isTokenIterable(refTok, tokenMap, visiting)) return true
            } else if (name in tableKeys) {
                return true
            }
        }
        return false
    }

    /**
     * Finds any iterable/row-relative custom token, iterating built-in table column,
     * or function call passed an iterating argument inside a non-iterating text slot
     * (Simple Text, Header, Footer, Extra Section Title, PDF Summary Title, Custom Tab Export Header).
     */
    fun findIterableRefsInNonIteratingText(
        rawText: String,
        blockLabel: String,
        tokenMap: Map<String, CustomTokenConfig>,
        iterableTableKeys: Set<String>
    ): List<String> {
        if (!rawText.contains('{')) return emptyList()
        val replaceStripRx = Regex("\\{=\\s*REPLACE\\s*\\([\\s\\S]*?\\)\\s*\\}", RegexOption.IGNORE_CASE)
        val clean = rawText.replace(replaceStripRx, "")
        val seen = HashSet<String>()
        val errs = ArrayList<String>()
        for (m in BRACED_KEY_REGEX.findAll(clean)) {
            val rawExpr = m.groupValues[1].trim()
            val parenIdx = rawExpr.indexOf('(')
            val baseName = (if (parenIdx >= 0) rawExpr.substring(0, parenIdx) else rawExpr).trim()
            val low = baseName.lowercase()
            if (low.isEmpty() || !seen.add(rawExpr.lowercase())) continue
            val tok = tokenMap[low]
            if (tok != null) {
                if (isTokenIterable(tok, tokenMap)) {
                    errs.add("$blockLabel me {$rawExpr} iterable/row-relative hai — ise kewal iteration wali jagah (Item Template, Extra Section Item, Table Column, PDF Summary Item) me hi use kar sakte hain. Yahan fixed/SINGLE/ALL/COUNT/TOTAL/Python Script token use karein.")
                } else if (parenIdx >= 0 && rawExpr.endsWith(")")) {
                    val inner = rawExpr.substring(parenIdx + 1, rawExpr.length - 1).trim()
                    if (inner.isNotEmpty()) {
                        inner.split(',').map { it.trim().trim('"', '\'') }.forEach { arg ->
                            val argLow = arg.lowercase()
                            val argTok = tokenMap[argLow]
                            if (argTok != null && isTokenIterable(argTok, tokenMap)) {
                                errs.add("$blockLabel me {$rawExpr} ke andar '$arg' iterable token hai — ise kewal iteration wali jagah me hi use kar sakte hain.")
                            } else if (argLow in iterableTableKeys) {
                                errs.add("$blockLabel me {$rawExpr} ke andar '$arg' iterable table column hai — ise kewal iteration wali jagah me hi use kar sakte hain.")
                            }
                        }
                    }
                }
            } else if (low in iterableTableKeys) {
                errs.add("$blockLabel me {$rawExpr} iterable table column hai — ise kewal iteration wali jagah (Item Template, Extra Section Item, Table Column, PDF Summary Item) me hi use kar sakte hain. Yahan fixed/SINGLE/ALL/COUNT/TOTAL/Python Script token use karein.")
            }
        }
        return errs
    }

    fun allIterableTableKeys(
        customTabs: List<CustomTabConfig> = emptyList(),
        eventsExtraColumns: List<ExtraColumnConfig> = emptyList(),
        feedersExtraColumns: List<ExtraColumnConfig> = emptyList(),
        report33ExtraColumns: List<ExtraColumnConfig> = emptyList()
    ): Set<String> {
        val baseSources = listOf("report33", "register", "events", "feeders", "inputs", "tokens") +
            customTabs.map { "${CustomTabEngine.SOURCE_PREFIX}${it.id}" }
        val all = validPlaceholdersForSources(
            sources = baseSources,
            customTabs = customTabs,
            eventsExtraColumns = eventsExtraColumns,
            feedersExtraColumns = feedersExtraColumns,
            report33ExtraColumns = report33ExtraColumns
        )
        return all - TEXT_ROOT_META_KEYS
    }

    fun validateTextTemplateDetailed(
        template: TextTemplateConfig,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext,
        customTabs: List<CustomTabConfig> = tokenContext.customTabs,
        eventsExtraColumns: List<ExtraColumnConfig> = emptyList(),
        feedersExtraColumns: List<ExtraColumnConfig> = emptyList(),
        report33ExtraColumns: List<ExtraColumnConfig> = emptyList()
    ): List<TextTemplateIssue> {
        val out = ArrayList<TextTemplateIssue>()
        val tokenMap = customTokens.associateBy { it.key.trim().lowercase() }
        val rootKeys = TEXT_ROOT_META_KEYS
        val iterableTableKeys = allIterableTableKeys(
            customTabs = customTabs,
            eventsExtraColumns = eventsExtraColumns,
            feedersExtraColumns = feedersExtraColumns,
            report33ExtraColumns = report33ExtraColumns
        )
        val replaceStripRx = Regex("\\{=\\s*REPLACE\\s*\\([\\s\\S]*?\\)\\s*\\}", RegexOption.IGNORE_CASE)

        fun scanNonIteratingBlock(rawText: String, blockLabel: String) {
            val clean = rawText.replace(replaceStripRx, "")
            val seen = HashSet<String>()
            for (m in BRACED_KEY_REGEX.findAll(clean)) {
                val rawExpr = m.groupValues[1].trim()
                val parenIdx = rawExpr.indexOf('(')
                val baseName = (if (parenIdx >= 0) rawExpr.substring(0, parenIdx) else rawExpr).trim()
                val low = baseName.lowercase()
                if (low.isEmpty() || !seen.add(rawExpr.lowercase())) continue
                val tok = tokenMap[low]
                if (tok != null) {
                    if (isTokenIterable(tok, tokenMap)) {
                        out.add(
                            TextTemplateIssue(
                                message = "$blockLabel me {$rawExpr} iterable/row-relative hai — ise kewal iteration wali jagah (Item Template, Extra Section Item, Table Column, PDF Summary Item) me hi use kar sakte hain. Yahan fixed/SINGLE/ALL/COUNT/TOTAL/Python Script token use karein.",
                                isWarning = false
                            )
                        )
                    } else if (parenIdx >= 0 && rawExpr.endsWith(")")) {
                        val inner = rawExpr.substring(parenIdx + 1, rawExpr.length - 1).trim()
                        if (inner.isNotEmpty()) {
                            inner.split(',').map { it.trim().trim('"', '\'') }.forEach { arg ->
                                val argLow = arg.lowercase()
                                val argTok = tokenMap[argLow]
                                if (argTok != null && isTokenIterable(argTok, tokenMap)) {
                                    out.add(
                                        TextTemplateIssue(
                                            message = "$blockLabel me {$rawExpr} ke andar '$arg' iterable token hai — ise kewal iteration wali jagah me hi use kar sakte hain.",
                                            isWarning = false
                                        )
                                    )
                                } else if (argLow in iterableTableKeys) {
                                    out.add(
                                        TextTemplateIssue(
                                            message = "$blockLabel me {$rawExpr} ke andar '$arg' iterable table column hai — ise kewal iteration wali jagah me hi use kar sakte hain.",
                                            isWarning = false
                                        )
                                    )
                                }
                            }
                        }
                    }
                } else if (low in iterableTableKeys) {
                    out.add(
                        TextTemplateIssue(
                            message = "$blockLabel me {$rawExpr} iterable table column hai — ise kewal iteration wali jagah (Item Template, Extra Section Item, Table Column, PDF Summary Item) me hi use kar sakte hain. Yahan fixed/SINGLE/ALL/COUNT/TOTAL/Python Script token use karein.",
                            isWarning = false
                        )
                    )
                } else if (low !in rootKeys) {
                    out.add(
                        TextTemplateIssue(
                            message = "$blockLabel me {$rawExpr} nahi chalega (yahan {date}, {totalRows}, {mode}, {validCount}, {errorCount}, {historyCount}, {allRemarks}, {kv132Remarks}, {kv33Remarks}, {otherKvRemarks} ya fixed custom token use karein).",
                            isWarning = false
                        )
                    )
                }
            }
        }

        if (template.blocks.isNotEmpty()) {
            template.blocks.forEachIndexed { idx, blk ->
                if (blk.isSimple()) {
                    val blkLabel = "Simple Box ${idx + 1}"
                    if (blk.text.isNotBlank()) {
                        val exportIssues = TokenEngine.validateBeforeExport(
                            textsToScan = listOf(blk.text),
                            tokens = customTokens,
                            context = tokenContext,
                            builtInKeysLower = rootKeys
                        )
                        for (iss in exportIssues) {
                            val kLow = iss.key.trim().lowercase()
                            val tok = tokenMap[kLow]
                            if (tok != null && isTokenIterable(tok, tokenMap) && !iss.isBlocking) continue
                            out.add(TextTemplateIssue("$blkLabel: ${iss.message}", isWarning = false))
                        }
                        scanNonIteratingBlock(blk.text, blkLabel)
                    }
                } else {
                    val blkLabel = "Item Box ${idx + 1}"
                    val blkSources = blk.effectiveSources()
                    val blkBuiltIns = validPlaceholdersForSources(
                        sources = blkSources,
                        customTabs = customTabs,
                        eventsExtraColumns = eventsExtraColumns,
                        feedersExtraColumns = feedersExtraColumns,
                        report33ExtraColumns = report33ExtraColumns
                    )
                    if (blk.title.isNotBlank()) {
                        val titleIssues = TokenEngine.validateBeforeExport(
                            textsToScan = listOf(blk.title),
                            tokens = customTokens,
                            context = tokenContext,
                            builtInKeysLower = rootKeys
                        )
                        for (iss in titleIssues) {
                            val kLow = iss.key.trim().lowercase()
                            val tok = tokenMap[kLow]
                            if (tok != null && isTokenIterable(tok, tokenMap) && !iss.isBlocking) continue
                            out.add(TextTemplateIssue("$blkLabel Title: ${iss.message}", isWarning = false))
                        }
                        scanNonIteratingBlock(blk.title, "$blkLabel Title")
                    }
                    if (blk.itemTemplate.isNotBlank()) {
                        val itemIssues = TokenEngine.validateBeforeExport(
                            textsToScan = listOf(blk.itemTemplate),
                            tokens = customTokens,
                            context = tokenContext,
                            builtInKeysLower = blkBuiltIns
                        )
                        for (iss in itemIssues) {
                            out.add(TextTemplateIssue("$blkLabel: ${iss.message}", isWarning = false))
                        }
                        val cleanBlkItem = blk.itemTemplate.replace(replaceStripRx, "")
                        val seenBlk = HashSet<String>()
                        for (m in BRACED_KEY_REGEX.findAll(cleanBlkItem)) {
                            val rawExpr = m.groupValues[1].trim()
                            val baseName = rawExpr.substringBefore('(').trim()
                            val low = baseName.lowercase()
                            if (low !in blkBuiltIns && low !in tokenMap && seenBlk.add(low)) {
                                out.add(
                                    TextTemplateIssue(
                                        message = "$blkLabel me {$rawExpr} chune hue sources (${blkSources.joinToString(", ")}) me available nahi hai aur koi saved token bhi nahi hai.",
                                        isWarning = false
                                    )
                                )
                            }
                        }
                    }
                }
            }
            return out.distinctBy { it.message }
        }

        if (template.isSimpleMode()) {
            val rawCombined = listOf(template.headerTemplate, template.simpleTextTemplate, template.footerTemplate)
                .filter { it.isNotBlank() }
                .joinToString("\n")
            val exportIssues = TokenEngine.validateBeforeExport(
                textsToScan = listOf(rawCombined),
                tokens = customTokens,
                context = tokenContext,
                builtInKeysLower = rootKeys
            )
            for (iss in exportIssues) {
                val kLow = iss.key.trim().lowercase()
                val tok = tokenMap[kLow]
                // Skip generic missing/row-scope message if we add a clearer iteration warning below
                if (tok != null && isTokenIterable(tok, tokenMap) && !iss.isBlocking) continue
                out.add(TextTemplateIssue(iss.message, isWarning = false))
            }
            scanNonIteratingBlock(template.headerTemplate, "Header")
            scanNonIteratingBlock(template.simpleTextTemplate, "Simple Text")
            scanNonIteratingBlock(template.footerTemplate, "Footer")
            return out.distinctBy { it.message }
        }

        val effectiveSources = template.effectiveSources()
        val builtInsForSrc = validPlaceholdersForSources(
            sources = effectiveSources,
            customTabs = customTabs,
            eventsExtraColumns = eventsExtraColumns,
            feedersExtraColumns = feedersExtraColumns,
            report33ExtraColumns = report33ExtraColumns
        )

        // Check token errors (BROKEN / CYCLE / MODE_E) via TokenEngine
        val rawCombined = listOf(template.headerTemplate, template.itemTemplate, template.footerTemplate)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val exportIssues = TokenEngine.validateBeforeExport(
            textsToScan = listOf(rawCombined),
            tokens = customTokens,
            context = tokenContext,
            builtInKeysLower = builtInsForSrc
        )
        for (iss in exportIssues) {
            out.add(TextTemplateIssue(iss.message, isWarning = false))
        }

        // Header & Footer do not iterate even in Item Template mode
        scanNonIteratingBlock(template.headerTemplate, "Header")
        scanNonIteratingBlock(template.footerTemplate, "Footer")

        // Check itemTemplate unknown placeholders (both iterating and fixed tokens are allowed here!)
        val cleanItem = template.itemTemplate.replace(replaceStripRx, "")
        val seenUnknown = HashSet<String>()
        for (m in BRACED_KEY_REGEX.findAll(cleanItem)) {
            val rawExpr = m.groupValues[1].trim()
            val baseName = rawExpr.substringBefore('(').trim()
            val low = baseName.lowercase()
            if (low !in builtInsForSrc && low !in tokenMap && seenUnknown.add(low)) {
                out.add(
                    TextTemplateIssue(
                        message = "Item line me {$rawExpr} chune hue sources (${effectiveSources.joinToString(", ")}) me available nahi hai aur koi saved token bhi nahi hai.",
                        isWarning = false
                    )
                )
            }
        }

        // Check extraSections placeholders and token health
        template.extraSections.forEachIndexed { idx, sec ->
            val secBuiltIns = validPlaceholdersForSources(
                sources = listOf(sec.source),
                customTabs = customTabs,
                eventsExtraColumns = eventsExtraColumns,
                feedersExtraColumns = feedersExtraColumns,
                report33ExtraColumns = report33ExtraColumns
            )
            val secIssues = TokenEngine.validateBeforeExport(
                textsToScan = listOf(sec.title, sec.itemTemplate),
                tokens = customTokens,
                context = tokenContext,
                builtInKeysLower = secBuiltIns
            )
            for (iss in secIssues) {
                out.add(TextTemplateIssue("Section ${idx + 1}: ${iss.message}", isWarning = false))
            }
            // Extra Section Title does not iterate
            scanNonIteratingBlock(sec.title, "Section ${idx + 1} Title")
            val cleanSecItem = sec.itemTemplate.replace(replaceStripRx, "")
            val seenSec = HashSet<String>()
            for (m in BRACED_KEY_REGEX.findAll(cleanSecItem)) {
                val rawExpr = m.groupValues[1].trim()
                val baseName = rawExpr.substringBefore('(').trim()
                val low = baseName.lowercase()
                if (low !in secBuiltIns && low !in tokenMap && seenSec.add(low)) {
                    out.add(
                        TextTemplateIssue(
                            message = "Section ${idx + 1} me {$rawExpr} source (${sec.source}) me available nahi hai aur koi saved token bhi nahi hai.",
                            isWarning = false
                        )
                    )
                }
            }
        }
        return out.distinctBy { it.message }
    }

    fun validateTextTemplateIssues(
        template: TextTemplateConfig,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext,
        customTabs: List<CustomTabConfig> = tokenContext.customTabs,
        eventsExtraColumns: List<ExtraColumnConfig> = emptyList(),
        feedersExtraColumns: List<ExtraColumnConfig> = emptyList(),
        report33ExtraColumns: List<ExtraColumnConfig> = emptyList()
    ): List<String> = validateTextTemplateDetailed(
        template = template,
        customTokens = customTokens,
        tokenContext = tokenContext,
        customTabs = customTabs,
        eventsExtraColumns = eventsExtraColumns,
        feedersExtraColumns = feedersExtraColumns,
        report33ExtraColumns = report33ExtraColumns
    ).map { it.message }

    fun previewTextTemplate(
        template: TextTemplateConfig,
        date: String,
        context: TokenEvalContext,
        customTokens: List<CustomTokenConfig>,
        customTabs: List<CustomTabConfig> = context.customTabs,
        eventsExtraColumns: List<ExtraColumnConfig> = emptyList(),
        feedersExtraColumns: List<ExtraColumnConfig> = emptyList(),
        report33ExtraColumns: List<ExtraColumnConfig> = emptyList()
    ): ValidationFeedback {
        val errors = validateTextTemplateIssues(
            template = template,
            customTokens = customTokens,
            tokenContext = context,
            customTabs = customTabs,
            eventsExtraColumns = eventsExtraColumns,
            feedersExtraColumns = feedersExtraColumns,
            report33ExtraColumns = report33ExtraColumns
        )
        val rendered = generateTextReportForSource(template, date, context, customTokens)
        val primary = template.effectiveSources().first()
        val previewSnippet = rendered.ifBlank {
            if (template.blocks.isNotEmpty()) {
                val hasItemBlock = template.blocks.any { it.isItem() }
                if (hasItemBlock && !context.mode.equals("R", true)) {
                    "Mode E me report/register rows khali ho sakti hain — Report (R) mode me poora preview dikhega."
                } else {
                    "(Abhi koi output nahi bana — Simple Box ya Item Box me text/tokens likhein)"
                }
            } else if (template.isSimpleMode()) {
                "(Simple Text me abhi koi output nahi bana — Header, Simple Text ya Footer likhein)"
            } else if (!context.mode.equals("R", true) && (primary.equals("report33", true) || primary.equals("register", true))) {
                "Mode E me report data khali hai — Report (R) mode me poora preview dikhega."
            } else {
                "(Abhi koi output line nahi bani)"
            }
        }
        return ValidationFeedback(
            previewText = previewSnippet,
            isSuccess = errors.isEmpty(),
            errors = errors
        )
    }

    // ---------------- Custom Tab Validation & Live Preview ----------------

    fun validateCustomTab(
        tab: CustomTabConfig,
        allTabIdsLower: Set<String>,
        allTextTemplateIdsLower: Set<String>,
        tokenByKey: Map<String, CustomTokenConfig>,
        tokenEvals: Map<String, TokenEvalResult>
    ): List<String> {
        val errors = ArrayList<String>()
        if (tab.name.isBlank()) errors.add("Tab ka naam khali hai.")
        val colKeysLower = mutableSetOf("rowid")
        for (col in tab.columns) {
            if (col.kind == ExtraColKind.CALCULATED) {
                val spec = col.calc
                if (spec == null) {
                    errors.add("Column \"${col.label}\" calculated hai par formula set nahi hai.")
                } else {
                    if (spec.colA.isBlank() || spec.colA.trim().lowercase() !in colKeysLower) {
                        errors.add("Column \"${col.label}\" me Column A (\"${spec.colA.ifBlank { "khali" }}\") missing hai.")
                    }
                    when (spec.operandBMode) {
                        CalcOperandMode.COLUMN -> {
                            if (spec.colB.isBlank() || spec.colB.trim().lowercase() !in colKeysLower) {
                                errors.add("Column \"${col.label}\" me Column B (\"${spec.colB.ifBlank { "khali" }}\") missing hai.")
                            }
                        }
                        CalcOperandMode.TOKEN -> {
                            val k = spec.tokenKeyB.trim().removePrefix("{").removeSuffix("}").lowercase()
                            if (k.isEmpty() || k !in tokenByKey) {
                                errors.add("Column \"${col.label}\" me token {$k} nahi mila.")
                            } else {
                                val ev = tokenEvals[k]
                                if (ev != null && (ev.status == TokenStatus.BROKEN || ev.status == TokenStatus.CYCLE)) {
                                    errors.add("Column \"${col.label}\" ka token {$k} broken hai: ${ev.reason}")
                                }
                            }
                        }
                        CalcOperandMode.FIXED -> {}
                    }
                }
            }
            colKeysLower.add(col.id.lowercase())
            colKeysLower.add("extra:${col.id.lowercase()}")
        }

        for (hl in tab.highlightRules) {
            errors.addAll(validateHighlightRule(hl, colKeysLower))
        }

        val pureColIdsLower = tab.columns.map { it.id.lowercase() }.toSet()
        for (btn in tab.buttons) {
            when (btn.action) {
                CustomTabActionType.OPEN_TAB -> {
                    if (btn.targetTabId.isBlank() || btn.targetTabId.trim().lowercase() !in allTabIdsLower) {
                        errors.add("Button \"${btn.label}\" jis tab ko kholta hai (\"${btn.targetTabId}\") wo delete ho chuka hai.")
                    }
                }
                CustomTabActionType.FILL_COLUMN -> {
                    if (btn.targetColumnId.isBlank() || btn.targetColumnId.trim().lowercase() !in pureColIdsLower) {
                        errors.add("Button \"${btn.label}\" jis column ko bharta hai wo ab is tab me nahi hai.")
                    }
                }
                CustomTabActionType.OPEN_TEXT_REPORT -> {
                    if (allTextTemplateIdsLower.isEmpty()) {
                        errors.add("Button \"${btn.label}\" Text Report kholta hai par koi text template nahi hai.")
                    }
                }
                else -> {}
            }
        }
        return errors.distinct()
    }

    fun inspectCustomTab(
        tab: CustomTabConfig,
        rows: List<CustomTabRow>,
        allTabs: List<CustomTabConfig>,
        textTemplates: List<TextTemplateConfig>,
        customTokens: List<CustomTokenConfig>,
        tokenContext: TokenEvalContext?
    ): ValidationFeedback {
        val tokenByKey = customTokens.associateBy { it.key.trim().lowercase() }
        val tokenEvals = if (tokenContext != null && customTokens.isNotEmpty()) {
            TokenEngine.evaluateAllTokens(customTokens, tokenContext)
        } else emptyMap()
        val tabIds = allTabs.map { it.id.lowercase() }.toSet() + setOf("events", "reports", "feeders")
        val tplIds = textTemplates.map { it.id.lowercase() }.toSet()

        val errors = validateCustomTab(tab, tabIds, tplIds, tokenByKey, tokenEvals)
        val evaluated = CustomTabEngine.evaluateTabRows(tab, rows.take(1), customTokens, tokenContext).firstOrNull()
        val rowPreview = if (tab.columns.isEmpty()) {
            "Abhi is tab me koi column nahi hai."
        } else if (evaluated != null) {
            tab.columns.take(4).joinToString(" | ") { col ->
                val v = evaluated.displayCells[col.id].orEmpty().ifBlank { "—" }
                "${col.label}: $v"
            }
        } else {
            "Columns: ${tab.columns.joinToString(", ") { it.label }} (${tab.defaultRows}/${tab.maxRows} rows)"
        }
        return ValidationFeedback(previewText = rowPreview, isSuccess = errors.isEmpty(), errors = errors)
    }

    // ---------------- Token Static / Fallback Brace Validation ----------------

    fun validateTokenExtras(
        candidateKey: String,
        existingTokens: List<CustomTokenConfig>,
        editingTokenId: String?,
        staticText: String,
        fallbackText: String,
        tokenContext: TokenEvalContext
    ): List<String> {
        val errors = ArrayList<String>()
        val trimmedKey = candidateKey.trim()
        if (trimmedKey.isEmpty()) {
            errors.add("Token ka naam khali nahi ho sakta.")
        } else if (!VALID_TOKEN_KEY_REGEX.matches(trimmedKey)) {
            errors.add("Token naam me sirf English letters, digits aur '_' chalega (pehle digit nahi).")
        } else if (existingTokens.any { it.id != editingTokenId && it.key.equals(trimmedKey, ignoreCase = true) }) {
            errors.add("'{$trimmedKey}' naam ka token pehle se bana hai.")
        } else {
            val reserved = TokenEngine.findReservedBuiltInSource(
                trimmedKey,
                tokenContext.remarksTemplates.customPlaceholders
            )
            if (reserved != null) {
                errors.add("'{$trimmedKey}' token pehle se '$reserved' data source me defined hai — alag naam rakhein.")
            }
        }

        val iterableTableKeys = allIterableTableKeys(customTabs = tokenContext.customTabs)
        val tokenMap = existingTokens.associateBy { it.key.trim().lowercase() }
        val evalMap = TokenEngine.evaluateAllTokens(existingTokens, tokenContext)
        val textToCheck = listOf(staticText, fallbackText).filter { it.contains('{') }.joinToString(" ")
        for (m in BRACED_KEY_REGEX.findAll(textToCheck)) {
            val ref = m.groupValues[1].trim()
            val refBase = ref.substringBefore('(').trim()
            val refLow = refBase.lowercase()
            if (refLow == trimmedKey.lowercase()) {
                errors.add("{$ref} khud ko reference kar raha hai (self-cycle loop banega).")
            } else {
                val target = tokenMap[refLow]
                if (target == null) {
                    if (refLow in iterableTableKeys) {
                        errors.add("{$ref} iterable table column hai — Static/Fallback me kewal fixed token use kar sakte hain (iteration wali jagah par nahi hai).")
                    } else {
                        errors.add("Andar likha token {$ref} abhi maujood nahi hai.")
                    }
                } else {
                    val ev = evalMap[refLow]
                    if (ev != null && (ev.status == TokenStatus.BROKEN || ev.status == TokenStatus.CYCLE)) {
                        errors.add("Andar likha token {$ref} broken hai: ${ev.reason}")
                    }
                }
            }
        }
        return errors.distinct()
    }
}
