package com.example.core.engine

import com.example.core.model.CustomTokenConfig
import com.example.core.model.ManualInputType
import com.example.core.model.ManualTokenSpec
import com.example.core.model.TokenCombine
import com.example.core.model.TokenFallback
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.core.model.TokenStatus
import java.util.Locale

enum class ComboSeverity {
    ERROR,
    WARNING
}

data class TokenComboIssue(
    val severity: ComboSeverity,
    val title: String,
    val reason: String,
    val solution: String
)

/**
 * Unified validator for ALL token types across the entire APK:
 * - List / Screen-Pick / Static tokens (`TokenSpec` / static)
 * - Manual Entry Global tokens (`ManualTokenSpec`)
 * - Cross-Tab / Conditional Rule tokens (`ConditionalTokenSpec`)
 * - Python-Style Script tokens (`ScriptTokenSpec`)
 *
 * Every issue clearly explains BOTH *why* the combination fails (`reason`) and
 * *how* to fix it (`solution`).
 */
object TokenCombinationValidator {

    private val BRACED_EXPR_REGEX = Regex("\\{([^{}]+)\\}")
    private val VALID_PARAM_REGEX = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    private val PYTHON_KEYWORDS = setOf(
        "False", "None", "True", "and", "as", "assert", "async", "await",
        "break", "class", "continue", "def", "del", "elif", "else", "except",
        "finally", "for", "from", "global", "if", "import", "in", "is",
        "lambda", "nonlocal", "not", "or", "pass", "raise", "return", "try",
        "while", "with", "yield"
    )
    private val SCRIPT_RESERVED_GLOBALS = setOf(
        "register", "report33", "events", "feeders", "tabs", "tokens", "remarks", "meta"
    )
    private val ALLOWED_LINE_TEMPLATE_KEYS = setOf(
        "feederdisplay", "name", "feeder", "cbno", "cb", "kv", "value"
    )
    private val CLOCK_TIME_COLUMNS = setOf(
        "tripse", "triptak", "bdse", "bdtak", "sdse", "sdtak", "rose", "rotak", "se", "tak"
    )
    private val DURATION_OR_NUMERIC_REGISTER_COLS = setOf(
        "usefulsupply", "upyogi", "totalwithro", "totalwithoutro",
        "tripdur", "bddur", "sddur", "rodur"
    )
    private val DURATION_OR_NUMERIC_REPORT33_COLS = setOf(
        "actualsupply", "scheduledsupply", "compensated"
    )
    private val DURATION_OR_NUMERIC_EVENTS_COLS = setOf(
        "count", "duration"
    )
    private val EVENTS_TEXT_ONLY_COLS = setOf(
        "flag", "type", "side", "evreason", "reason", "evremark", "cbno", "jackbuscb"
    )

    fun validate(
        candidate: CustomTokenConfig,
        existingTokens: List<CustomTokenConfig>,
        context: TokenEvalContext?,
        allowEmptyKeyHint: Boolean = false
    ): List<TokenComboIssue> {
        val issues = ArrayList<TokenComboIssue>()
        val cleanKey = candidate.key.trim()
        val keyLow = cleanKey.lowercase(Locale.ROOT)
        val otherTokens = existingTokens.filter { it.id != candidate.id }
        val tokenByKey = otherTokens.associateBy { it.key.trim().lowercase(Locale.ROOT) }

        // 1. Key / Duplicate / Reserved / Cycle checks (apply to all token builders)
        if (cleanKey.isEmpty()) {
            issues.add(
                TokenComboIssue(
                    severity = if (allowEmptyKeyHint) ComboSeverity.WARNING else ComboSeverity.ERROR,
                    title = "Token naam khali hai",
                    reason = "Bina naam ke token save nahi ho sakta aur reports me {token} ki tarah use nahi ho payega.",
                    solution = "Token naam box me English letters, digits ya '_' likhein (jaise civil_upyogi)."
                )
            )
        } else if (!TokenEngine.isValidKey(cleanKey)) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.ERROR,
                    title = "Token naam galat format me hai",
                    reason = "\"$cleanKey\" me space ya special symbol hai, ya naam digit se shuru ho raha hai. Sirf A–Z, 0–9 aur '_' allowed hain.",
                    solution = "Space aur special characters hatakar letter ya '_' se shuru hone wala naam likhein (jaise peak_load)."
                )
            )
        } else {
            val duplicate = otherTokens.firstOrNull { it.key.trim().equals(cleanKey, ignoreCase = true) }
            if (duplicate != null) {
                val dupSource = when {
                    duplicate.manualSpec != null -> "Manual Inputs"
                    duplicate.conditionalSpec != null -> "Conditional Token"
                    duplicate.scriptSpec != null -> "Python Script Token"
                    context != null -> TokenEngine.buildPlainSourceLabel(duplicate.spec, context.feeders, context.customTabs)
                    else -> "Saved Tokens"
                }
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Duplicate token naam: {$cleanKey}",
                        reason = "\"{$cleanKey}\" pehle se '$dupSource' me bana hua hai. Ek hi naam se do token banane par values clash hongi.",
                        solution = "Token naam badal kar naya unique naam rakhein (e.g. ${cleanKey.lowercase(Locale.ROOT)}_2) ya purane token ko edit karein."
                    )
                )
            }
            if (context != null) {
                val reservedSource = TokenEngine.findReservedBuiltInSource(
                    cleanKey,
                    context.remarksTemplates.customPlaceholders
                )
                if (reservedSource != null) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "Built-in reserved token naam: {$cleanKey}",
                            reason = "\"{$cleanKey}\" pehle se '$reservedSource' ka built-in token hai — custom token aur built-in value mix ho jayengi.",
                            solution = "Koi alag unique naam rakhein (jaise my_${cleanKey.lowercase(Locale.ROOT)})."
                        )
                    )
                }
            }
            val cycle = TokenEngine.detectCycle(candidate.copy(key = cleanKey), existingTokens)
            if (cycle != null) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Circular reference loop bana hai",
                        reason = "Yeh token khud ko ya ghoomkar apne aap ko call kar raha hai: ${cycle.joinToString(" -> ")}.",
                        solution = "Loop todne ke liye andar likhe hue ya referenced {token} me se self/circular reference hatayein."
                    )
                )
            }
        }

        // 2. Branch to specific builder rules
        when {
            candidate.manualSpec != null -> validateManual(candidate, candidate.manualSpec, issues)
            candidate.conditionalSpec != null -> validateConditional(candidate, candidate.conditionalSpec, tokenByKey, context, issues)
            candidate.scriptSpec != null -> validateScript(candidate, candidate.scriptSpec, tokenByKey, context, issues)
            else -> validateStandardOrStatic(candidate, tokenByKey, context, issues)
        }

        // De-duplicate identically titled issues while keeping order
        return issues.distinctBy { "${it.severity}:${it.title}:${it.reason}" }
    }

    fun firstBlockingErrorText(issues: List<TokenComboIssue>): String? {
        val err = issues.firstOrNull { it.severity == ComboSeverity.ERROR } ?: return null
        return "${err.title} — Error kyo h: ${err.reason} | Kaise theek karein: ${err.solution}"
    }

    // ---------------- Standard / List / Screen-Pick / Static ----------------

    private fun validateStandardOrStatic(
        candidate: CustomTokenConfig,
        otherTokensByKey: Map<String, CustomTokenConfig>,
        context: TokenEvalContext?,
        issues: MutableList<TokenComboIssue>
    ) {
        val spec = candidate.spec
        val selfKeyLow = candidate.key.trim().lowercase(Locale.ROOT)
        val isStatic = spec == null || spec.source.equals(TokenSources.STATIC, ignoreCase = true)
        if (isStatic) {
            if (candidate.value.isBlank()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Static text khali hai",
                        reason = "Apna text token me koi text ya {token} nahi likha gaya hai, isliye yeh hamesha khali rahega.",
                        solution = "Static text box me apna text ya koi valid {token} likhein."
                    )
                )
            } else {
                validateTextBraces(
                    text = candidate.value,
                    areaLabel = "Static text",
                    selfKeyLow = selfKeyLow,
                    otherTokensByKey = otherTokensByKey,
                    context = context,
                    issues = issues
                )
            }
            return
        }

        val src = spec.source.trim()
        val srcUp = src.uppercase(Locale.ROOT)
        val col = spec.column.trim()
        val colLow = col.lowercase(Locale.ROOT)
        val isCustomTab = src.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true)
        val colLabel = TokenEngine.friendlyColumnLabel(src, col)

        val isCtabPrefix = isCustomTab || src.startsWith("CTAB:", ignoreCase = true)
        val ctabPrefixLen = if (src.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true)) {
            CustomTabEngine.SOURCE_PREFIX.length
        } else 5

        // Source & Column validity
        if (isCtabPrefix) {
            val tabId = src.substring(ctabPrefixLen)
            val tab = context?.customTabs?.firstOrNull { it.id.equals(tabId, ignoreCase = true) }
            if (spec.scope == TokenScope.ROW) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Custom Tab ke saath 'Har line ka feeder' galat hai",
                        reason = "Custom Tab apni alag rows rakhta hai aur feeder-line loop ke hisab se bind nahi hota.",
                        solution = "Kiske liye me 'Sirf yahi cell' ya 'Sabhi rows' chunein."
                    )
                )
            }
            if (context != null && tab == null) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Custom Tab delete ho chuka hai",
                        reason = "Jis Custom Tab se yeh token bana tha wo ab maujood nahi hai.",
                        solution = "List se doosra valid Data Source chunein ya naya Custom Tab banayein."
                    )
                )
            } else if (tab != null) {
                val targetCol = tab.columns.firstOrNull { it.id.equals(col, ignoreCase = true) }
                if (targetCol == null) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "Custom Tab ka column delete ho chuka hai",
                            reason = "'${tab.name}' tab me '$col' column ab nahi hai.",
                            solution = "'${tab.name}' tab se maujooda column dobara select karein."
                        )
                    )
                }
                if (spec.scope == TokenScope.SINGLE) {
                    val rows = context.customTabData.entries
                        .firstOrNull { it.key.equals(tab.id, ignoreCase = true) }
                        ?.value
                        .orEmpty()
                    if (spec.rowIdentity.isBlank() || rows.none { it.id == spec.rowIdentity }) {
                        issues.add(
                            TokenComboIssue(
                                severity = ComboSeverity.ERROR,
                                title = "Custom Tab ki target row nahi mili",
                                reason = "'${tab.name}' me jis cell/row ko select kiya tha wo delete ho chuki hai.",
                                solution = "Screen se cell par dobara tap karke chunein ya 'Sabhi rows' select karein."
                            )
                        )
                    }
                }
            }
        } else {
            validateBuiltInSourceColumn(srcUp, col, colLow, "Primary selection", otherTokensByKey, selfKeyLow, context, issues)
        }

        // Scope checks
        if (srcUp == TokenSources.META && spec.scope != TokenScope.SINGLE) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.ERROR,
                    title = "Summary (Meta) me '${spec.scope.name}' scope nahi chalta",
                    reason = "Summary values (Date, Mode, Valid/Error/History count, Remarks summary) poori report ke liye ek hi hoti hain.",
                    solution = "Summary source ke liye single scope hi rakhein."
                )
            )
        }

        if (!isCustomTab && srcUp != TokenSources.META && srcUp != "TOKEN" && spec.scope == TokenScope.SINGLE && context != null) {
            if (context.feeders.isEmpty()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Feeders list khali hai",
                        reason = "'Sirf yahi feeder' chuna hai par Feeders sheet me ek bhi feeder nahi hai.",
                        solution = "Pehle Feeders tab me feeder add karein ya 'Har line ka apna feeder' chunein."
                    )
                )
            } else {
                val targetFeeder = context.feeders.firstOrNull {
                    (spec.rowIdentity.isNotBlank() && it.id == spec.rowIdentity) ||
                        (spec.fallbackCb.isNotBlank() && compareCb(it.cbNo, spec.fallbackCb) == 0)
                }
                if (targetFeeder == null) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "Chuna gaya feeder nahi mila",
                            reason = "Target feeder delete ho chuka hai ya select nahi kiya gaya, isliye token ki value nahi niklegi.",
                            solution = "'Kis feeder ka' list me se koi maujooda feeder chunein."
                        )
                    )
                } else if (srcUp == TokenSources.REPORT33) {
                    val hidden33 = targetFeeder.hideIn33kV.trim().equals("N", ignoreCase = true)
                    val isJb = targetFeeder.isJackBus.trim().equals("Y", ignoreCase = true)
                    if (hidden33 || isJb) {
                        val whyDetail = if (isJb) "Jack Bus (Y)" else "'33 kV me dikhaye = N'"
                        issues.add(
                            TokenComboIssue(
                                severity = ComboSeverity.ERROR,
                                title = "Yeh feeder 33 kV Report me shamil nahi hota",
                                reason = "'${targetFeeder.name.ifBlank { "CB-${targetFeeder.cbNo}" }}' Feeders sheet me $whyDetail set hai, isliye 33 kV Report me iski row nahi banti.",
                                solution = "33 kV Report ki jagah 'Register' source chunein, ya kisi doosre feeder ko select karein, ya Feeders sheet me setting badlein."
                            )
                        )
                    }
                }
            }
        }

        // Events Pick vs Column compatibility
        if (srcUp == TokenSources.EVENTS) {
            when (colLow) {
                "count" -> if (spec.pick != TokenPick.COUNT && spec.pick != TokenPick.FIRST) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "'Count' column ke saath '${pickLabel(spec.pick)}' galat combination hai",
                            reason = "'Count' column sirf events ki ginti batata hai; is par ${pickLabel(spec.pick)} lagane se aapka pick option ignore ho jata hai.",
                            solution = "'Kaise nikale' me 'Count' chunein, ya agar timings/duration chahiye to column me 'Timings' ya 'Duration' select karein."
                        )
                    )
                }
                "duration" -> if (spec.pick != TokenPick.DURATION && spec.pick != TokenPick.FIRST) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "'Duration' column ke saath '${pickLabel(spec.pick)}' galat combination hai",
                            reason = "'Duration' column hamesha kul avadhi nikalta hai; '${pickLabel(spec.pick)}' is column ke saath match nahi karta.",
                            solution = "'Kaise nikale' me 'Duration' chunein, ya alag event value ke liye 'Se/Tak/Flag' column select karein."
                        )
                    )
                }
                "timings" -> if (spec.pick != TokenPick.TIMINGS && spec.pick != TokenPick.FIRST) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "'Timings' column ke saath '${pickLabel(spec.pick)}' galat combination hai",
                            reason = "'Timings' column hamesha '0500 to 0530' list deta hai; '${pickLabel(spec.pick)}' iske saath kaam nahi karega.",
                            solution = "'Kaise nikale' me 'Timings' chunein, ya column badalkar 'Se' / 'Tak' select karein."
                        )
                    )
                }
                in EVENTS_TEXT_ONLY_COLS -> if (spec.pick == TokenPick.DURATION || spec.pick == TokenPick.TIMINGS) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "'$colLabel' ke saath '${pickLabel(spec.pick)}' galat combination hai",
                            reason = "'$colLabel' ek text/code field hai, samay nahi. '${pickLabel(spec.pick)}' chunnane par '$colLabel' ignore hokar samay nikalne lagta hai.",
                            solution = "'Kaise nikale' me 'Pehli value', 'Aakhiri value', 'Sabhi comma se' ya 'Count' chunein — ya samay ke liye column me 'Duration'/'Timings' chunein."
                        )
                    )
                }
            }
        }

        // Scope ALL + Combine TOTAL compatibility
        if (spec.scope == TokenScope.ALL && spec.combine == TokenCombine.TOTAL) {
            val isEventsTimeDerivedPick = srcUp == TokenSources.EVENTS && (spec.pick == TokenPick.DURATION || spec.pick == TokenPick.COUNT)
            if (colLow in CLOCK_TIME_COLUMNS && !isEventsTimeDerivedPick) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Clock time ($colLabel) par 'Total' galat combination hai",
                        reason = "'$colLabel' ghadi ka samay (jaise 0915, 1430) batata hai, avadhi nahi — sabhi feeders ke clock times ko jodna galat total dega.",
                        solution = "'Sabhi ko kaise dikhaye' me 'Alag line (Name: value)' ya 'Count' chunein — ya Total ke liye Duration/Avadhi/Upyogi Supply column chunein."
                    )
                )
            } else if (!isCustomTab) {
                val canTotal = when {
                    srcUp == TokenSources.REGISTER && (colLow in DURATION_OR_NUMERIC_REGISTER_COLS || colLow.startsWith("custom:")) -> true
                    srcUp == TokenSources.REPORT33 && (colLow in DURATION_OR_NUMERIC_REPORT33_COLS || colLow.startsWith("extra:")) -> true
                    srcUp == TokenSources.EVENTS && (colLow in DURATION_OR_NUMERIC_EVENTS_COLS || isEventsTimeDerivedPick) -> true
                    srcUp == TokenSources.FEEDERS && colLow.startsWith("extra:") -> true
                    else -> false
                }
                if (!canTotal) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "'$colLabel' par 'Total' combination galat hai",
                            reason = "'$colLabel' ek text/code column hai (numbers ya duration nahi), isliye 'Total' sabhi values ko jod nahi payega.",
                            solution = "'Sabhi ko kaise dikhaye' me 'Alag line (Name: value)' ya 'Count' chunein, ya koi Number/Duration column select karein."
                        )
                    )
                }
            }
        }

        // Line template checks when ALL + PER_LINE
        if (spec.scope == TokenScope.ALL && spec.combine == TokenCombine.PER_LINE && spec.lineTemplate.contains('{')) {
            val badPlaceholders = TokenEngine.extractTokenKeys(spec.lineTemplate)
                .filter { it.lowercase(Locale.ROOT) !in ALLOWED_LINE_TEMPLATE_KEYS }
            if (badPlaceholders.isNotEmpty()) {
                val badStr = badPlaceholders.joinToString(", ") { "{$it}" }
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Line format me galat placeholder: $badStr",
                        reason = "'Line format' box me sirf {feederDisplay}, {name}, {cbNo}, {kv}, {value} placeholders hi replace hote hain — $badStr report me jyon ka tyon likha reh jayega.",
                        solution = "Neeche diye gaye valid chips ({name}, {cbNo}, {kv}, {value}, {feederDisplay}) use karein aur $badStr hatayein."
                    )
                )
            }
        }

        // Extra data sources checks
        val seenPrimaryPair = "${src.lowercase(Locale.ROOT)}::$colLow::${spec.scope}::${spec.rowIdentity.ifBlank { spec.fallbackCb }}"
        val seenPairs = hashSetOf(seenPrimaryPair)
        spec.extraSources.forEachIndexed { idx, ref ->
            val n = idx + 2
            val rSrc = ref.source.trim()
            val rSrcUp = rSrc.uppercase(Locale.ROOT)
            val rCol = ref.column.trim()
            val rColLow = rCol.lowercase(Locale.ROOT)
            if (rCol.isBlank()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Source #$n me column/token khali hai",
                        reason = "Source #$n joda gaya hai par uska koi column ya token select nahi hua.",
                        solution = "Source #$n ke column chips me se sahi column/token chunein ya Source #$n Remove karein."
                    )
                )
            } else if (rSrcUp == "TOKEN") {
                if (rColLow == selfKeyLow && selfKeyLow.isNotEmpty()) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "Source #$n me khud ka reference (Loop)",
                            reason = "Source #$n me isi token '{${candidate.key}}' ko dubara select kiya hai.",
                            solution = "Koi doosra token chunein ya Source #$n ko Remove karein."
                        )
                    )
                } else {
                    val target = otherTokensByKey[rColLow]
                    if (target == null) {
                        issues.add(
                            TokenComboIssue(
                                severity = ComboSeverity.ERROR,
                                title = "Source #$n ka token {$rCol} nahi mila",
                                reason = "Referenced token delete ho chuka hai ya naam galat hai.",
                                solution = "Source #$n me maujooda token chunein."
                            )
                        )
                    } else if (context != null) {
                        val ev = TokenEngine.evaluateToken(target, context, otherTokensByKey.values.toList())
                        if (ev.status == TokenStatus.BROKEN || ev.status == TokenStatus.CYCLE) {
                            issues.add(
                                TokenComboIssue(
                                    severity = ComboSeverity.ERROR,
                                    title = "Source #$n ka token {$rCol} broken hai",
                                    reason = ev.reason.ifBlank { "Linked token me error hai." },
                                    solution = "Pehle {$rCol} token ko theek karein ya Source #$n badlein."
                                )
                            )
                        }
                    }
                }
            } else if (rSrc.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true)) {
                val tid = rSrc.substring(CustomTabEngine.SOURCE_PREFIX.length)
                val tab = context?.customTabs?.firstOrNull { it.id.equals(tid, ignoreCase = true) }
                if (context != null && (tab == null || tab.columns.none { it.id.equals(rCol, true) })) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "Source #$n ka Custom Tab/Column nahi mila",
                            reason = "Chuna gaya Custom Tab ya column delete ho chuka hai.",
                            solution = "Source #$n me sahi Custom Tab/column dubara chunein."
                        )
                    )
                }
            } else {
                validateBuiltInSourceColumn(rSrcUp, rCol, rColLow, "Source #$n", otherTokensByKey, selfKeyLow, context, issues)
            }

            if (spec.scope == TokenScope.ALL && rSrcUp == TokenSources.META) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.WARNING,
                        title = "Source #$n ('Meta') aur 'Sabhi' mix hue hain",
                        reason = "Primary source 'Sabhi' feeders ko list/total karta hai jabki 'Meta' ek single report-level summary value hai.",
                        solution = "Agar poori report summary chahiye to single scope ya alag token banayein."
                    )
                )
            }

            val pairKey = "${rSrc.lowercase(Locale.ROOT)}::$rColLow::${ref.scope}::${ref.rowIdentity.ifBlank { ref.fallbackCb }}"
            if (!seenPairs.add(pairKey)) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.WARNING,
                        title = "Source #$n duplicate hai",
                        reason = "Source #$n wahi same source/column padh raha hai jo pehle se selected hai.",
                        solution = "Koi doosra source/column chunein ya Source #$n ko Remove karein."
                    )
                )
            }
        }

        // Fallback checks
        if (spec.fallback == TokenFallback.CUSTOM) {
            if (spec.fallbackText.isBlank()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Fallback 'Apna text' khali hai",
                        reason = "Value na milne par dikhane ke liye 'Apna text' chuna hai par box me kuch nahi likha hai.",
                        solution = "Fallback text box me koi text likhein (jaise 'N/A' ya '0') ya 'Khali' option chunein."
                    )
                )
            } else {
                validateTextBraces(
                    text = spec.fallbackText,
                    areaLabel = "Fallback text",
                    selfKeyLow = selfKeyLow,
                    otherTokensByKey = otherTokensByKey,
                    context = context,
                    issues = issues
                )
            }
        }

        // Mode E informational warning (non-blocking — user can save while in Mode E)
        val usesReportSource = srcUp == TokenSources.REGISTER || srcUp == TokenSources.REPORT33 ||
            spec.extraSources.any { it.source.equals(TokenSources.REGISTER, true) || it.source.equals(TokenSources.REPORT33, true) }
        if (usesReportSource && context != null && !context.isReportMode) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.WARNING,
                    title = "Abhi App Entry (E) Mode me hai",
                    reason = "Register aur 33 kV Report ki calculations sirf Report (R) mode me chalti hain, isliye abhi value ki jagah 'R mode on karein' dikh raha hai.",
                    solution = "Aap token save kar sakte hain; live report value dekhne ke liye upar toolbar me Mode 'R' ON karein."
                )
            )
        }
    }

    private fun validateBuiltInSourceColumn(
        srcUp: String,
        col: String,
        colLow: String,
        where: String,
        otherTokensByKey: Map<String, CustomTokenConfig>,
        selfKeyLow: String,
        context: TokenEvalContext?,
        issues: MutableList<TokenComboIssue>
    ) {
        if (col.isBlank()) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.ERROR,
                    title = "$where me column khali hai",
                    reason = "Source ($srcUp) ke liye kaunsi value nikalni hai wo chuna nahi gaya.",
                    solution = "'Kaunsi value (Column)' me se koi column select karein."
                )
            )
            return
        }
        if (srcUp == "TOKEN" || srcUp == "INPUTS" || srcUp == "TOKENS") {
            if (colLow == selfKeyLow && selfKeyLow.isNotEmpty()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "$where me self-reference loop hai",
                        reason = "Token khud ko refer kar raha hai.",
                        solution = "Koi doosra token chunein."
                    )
                )
            } else if (colLow !in otherTokensByKey) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "$where me token {$col} nahi mila",
                        reason = "Referenced token delete ho chuka hai ya maujood nahi hai.",
                        solution = "Maujooda token chunein ya pehle {$col} banayein."
                    )
                )
            }
            return
        }
        val validCols = validColumnsForSource(srcUp, context)
        if (!isValidColumnForSource(srcUp, colLow, validCols)) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.ERROR,
                    title = "$where: '$col' column $srcUp me nahi hai",
                    reason = "'$col' column '$srcUp' data source me maujood nahi hai (ya custom column delete ho chuka hai).",
                    solution = "$srcUp ke available column chips me se sahi column select karein."
                )
            )
        }
    }

    // ---------------- Manual Entry Token ----------------

    private fun validateManual(
        candidate: CustomTokenConfig,
        spec: ManualTokenSpec,
        issues: MutableList<TokenComboIssue>
    ) {
        if (spec.inputType == ManualInputType.DROPDOWN && spec.options.isEmpty()) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.ERROR,
                    title = "Dropdown list khali hai",
                    reason = "Data Type 'Dropdown' chuna hai par ek bhi option add nahi kiya gaya — Inputs tab me koi choice nahi dikhegi.",
                    solution = "'Dropdown options' box me comma se alag options likhein (jaise: Normal, Faulty, Standby) ya Data Type badlein."
                )
            )
        }
        if (spec.inputType == ManualInputType.CUSTOM_REGEX) {
            if (spec.customRegex.isBlank()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Custom Regex pattern khali hai",
                        reason = "'Custom Regex' validation chuna hai par koi regex pattern nahi likha hai.",
                        solution = "Valid regex pattern likhein (jaise ^[A-Z0-9]+$) ya koi doosra Data Type chunein."
                    )
                )
            } else {
                val rf = HealthInspector.validateCustomRegex(spec.customRegex)
                if (!rf.isSuccess) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "Custom Regex syntax galat hai",
                            reason = rf.errors.firstOrNull().orEmpty().ifBlank { "Likha gaya regex pattern valid nahi hai." },
                            solution = "Brackets/escape characters theek karein (e.g. ^\\d{4}$) ya simpler Data Type chunein."
                        )
                    )
                }
            }
        }

        // Text length limits
        if (spec.inputType != ManualInputType.YES_NO &&
            spec.inputType != ManualInputType.DROPDOWN &&
            spec.inputType != ManualInputType.INTEGER &&
            spec.inputType != ManualInputType.DECIMAL &&
            spec.inputType != ManualInputType.PERCENTAGE
        ) {
            if (spec.minLength > 0 && spec.maxLength > 0 && spec.minLength > spec.maxLength) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Min length (${spec.minLength}) > Max length (${spec.maxLength})",
                        reason = "Minimum length maximum se badi hone par koi bhi text valid nahi maana jayega.",
                        solution = "Min length ko Max length ke barabar ya chhota karein (ya dono 0 chhodein)."
                    )
                )
            }
        }

        // Number limits
        if (spec.inputType == ManualInputType.INTEGER ||
            spec.inputType == ManualInputType.DECIMAL ||
            spec.inputType == ManualInputType.PERCENTAGE
        ) {
            val minRaw = spec.minNumber.trim()
            val maxRaw = spec.maxNumber.trim()
            val minD = if (minRaw.isNotEmpty()) minRaw.toDoubleOrNull() else null
            val maxD = if (maxRaw.isNotEmpty()) maxRaw.toDoubleOrNull() else null
            if (minRaw.isNotEmpty() && minD == null) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Min number galat hai: '$minRaw'",
                        reason = "Min limit me valid number nahi hai, isliye range check kaam nahi karega.",
                        solution = "Min number box me sirf valid number likhein (e.g. 0 ya 10.5)."
                    )
                )
            }
            if (maxRaw.isNotEmpty() && maxD == null) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Max number galat hai: '$maxRaw'",
                        reason = "Max limit me valid number nahi hai, isliye range check kaam nahi karega.",
                        solution = "Max number box me sirf valid number likhein (e.g. 100 ya 50.5)."
                    )
                )
            }
            if (spec.inputType == ManualInputType.INTEGER) {
                if (minRaw.isNotEmpty() && minRaw.toIntOrNull() == null && minD != null) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.WARNING,
                            title = "Integer rule me decimal Min limit ($minRaw)",
                            reason = "Integer type me sirf poornank values aati hain jabki Min limit decimal me hai.",
                            solution = "Poornank number likhein ya Data Type 'Decimal' chunein."
                        )
                    )
                }
                if (maxRaw.isNotEmpty() && maxRaw.toIntOrNull() == null && maxD != null) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.WARNING,
                            title = "Integer rule me decimal Max limit ($maxRaw)",
                            reason = "Integer type me sirf poornank values aati hain jabki Max limit decimal me hai.",
                            solution = "Poornank number likhein ya Data Type 'Decimal' chunein."
                        )
                    )
                }
            }
            if (spec.inputType == ManualInputType.PERCENTAGE) {
                if ((minD != null && minD < 0.0) || (maxD != null && maxD > 100.0)) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "Percentage limit 0–100 se bahar hai",
                            reason = "Percentage rule sirf 0 se 100 ke beech ki value accept karta hai.",
                            solution = "Min number ≥ 0 aur Max number ≤ 100 set karein."
                        )
                    )
                }
            }
            if (minD != null && maxD != null && minD > maxD) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Min number ($minRaw) > Max number ($maxRaw)",
                        reason = "Minimum sankhya maximum se badi hone par koi bhi number accept nahi hoga.",
                        solution = "Min number ko Max number se chhota ya barabar karein."
                    )
                )
            }
        }

        // Validate Default Value against the token's own rules!
        val def = spec.defaultValue.trim()
        if (def.isNotEmpty()) {
            val check = ManualTokenValidator.validate(def, spec)
            if (!check.isValid) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Default value selected rules se match nahi karti",
                        reason = "${check.error} (${check.cause})",
                        solution = "Default value ko '${spec.inputType.label}' / limits ke hisab se sudharein, ya limits/type badlein."
                    )
                )
            }
        }
    }

    // ---------------- Conditional / Cross-Tab Token ----------------

    private fun validateConditional(
        candidate: CustomTokenConfig,
        spec: com.example.core.model.ConditionalTokenSpec,
        otherTokensByKey: Map<String, CustomTokenConfig>,
        context: TokenEvalContext?,
        issues: MutableList<TokenComboIssue>
    ) {
        val selfKeyLow = candidate.key.trim().lowercase(Locale.ROOT)
        var usesReportSource = false

        fun checkRef(
            src: String,
            col: String,
            fbCb: String,
            where: String
        ) {
            val srcTrim = src.trim()
            val srcUp = srcTrim.uppercase(Locale.ROOT)
            val colTrim = col.trim()
            val colLow = colTrim.lowercase(Locale.ROOT)

            if (srcTrim.isBlank()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "$where: Data source nahi chuna",
                        reason = "Bina data source ke condition ya output ki value nahi nikal sakti.",
                        solution = "Chips me se koi data source chunein."
                    )
                )
                return
            }
            if (srcUp == TokenSources.REGISTER || srcUp == TokenSources.REPORT33) {
                usesReportSource = true
            }

            val isCtabPrefix = srcTrim.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true) ||
                srcTrim.startsWith("CTAB:", ignoreCase = true)
            if (isCtabPrefix) {
                val tabId = if (srcTrim.startsWith(CustomTabEngine.SOURCE_PREFIX, ignoreCase = true)) {
                    srcTrim.substring(CustomTabEngine.SOURCE_PREFIX.length)
                } else {
                    srcTrim.substring(5)
                }
                val tab = context?.customTabs?.firstOrNull { it.id.equals(tabId, ignoreCase = true) }
                if (context != null && tab == null) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$where: Custom Tab delete ho chuka hai",
                            reason = "Chuna gaya Custom Tab ab maujood nahi hai.",
                            solution = "Koi maujooda tab/source chunein."
                        )
                    )
                } else if (colTrim.isBlank()) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$where: Column khali hai",
                            reason = "Custom Tab ke kis column ko padhna hai wo nahi likha gaya.",
                            solution = "Suggested column chips me se column select karein (ya 'count')."
                        )
                    )
                } else if (tab != null && colLow != "count" && tab.columns.none { it.id.equals(colTrim, true) }) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$where: '$colTrim' column '${tab.name}' me nahi hai",
                            reason = "Yeh column ID '${tab.name}' tab me maujood nahi hai (ya delete ho chuka hai).",
                            solution = "Suggested chips me se sahi column select karein."
                        )
                    )
                }
                return
            }

            if (srcUp == "TOKEN") {
                if (colTrim.isBlank()) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$where: Token naam khali hai",
                            reason = "'Custom / Manual Token' source chuna hai par kaunsa token check karna hai wo nahi likha.",
                            solution = "Neeche diye token chips me se koi saved token chunein."
                        )
                    )
                } else if (colLow == selfKeyLow && selfKeyLow.isNotEmpty()) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$where: Self-reference loop ({$colTrim})",
                            reason = "Rule khud isi token '{${candidate.key}}' ko refer kar raha hai — infinite loop banega.",
                            solution = "Kisi doosre saved token ka naam chunein."
                        )
                    )
                } else {
                    val target = otherTokensByKey[colLow]
                    if (target == null) {
                        issues.add(
                            TokenComboIssue(
                                severity = ComboSeverity.ERROR,
                                title = "$where: Token {$colTrim} nahi mila",
                                reason = "'{$colTrim}' token maujood nahi hai ya delete ho chuka hai.",
                                solution = "Available token chips me se valid token chunein ya pehle '{$colTrim}' banayein."
                            )
                        )
                    } else if (context != null) {
                        val ev = TokenEngine.evaluateToken(target, context, otherTokensByKey.values.toList())
                        if (ev.status == TokenStatus.BROKEN || ev.status == TokenStatus.CYCLE) {
                            issues.add(
                                TokenComboIssue(
                                    severity = ComboSeverity.ERROR,
                                    title = "$where: Referenced token {$colTrim} broken hai",
                                    reason = ev.reason.ifBlank { "Target token me error hai." },
                                    solution = "Pehle '{$colTrim}' token ko Tokens tab me sudharein."
                                )
                            )
                        }
                    }
                }
                return
            }

            if (colTrim.isBlank()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "$where: Column khali hai",
                        reason = "$srcUp ke kis column ko padhna hai wo khali hone se value hamesha empty milegi.",
                        solution = "Suggested column chips me se column (jaise actualSupply, usefulSupply, count) chunein."
                    )
                )
            } else {
                val allowedCols = validConditionalColumnsForSource(srcUp, context)
                if (!isValidColumnForSource(srcUp, colLow, allowedCols)) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$where: '$colTrim' column $srcUp me galat hai",
                            reason = "'$colTrim' naam ka column $srcUp me nahi milta, isliye yeh rule hamesha khali value padhega.",
                            solution = "Suggested chips me se $srcUp ka sahi column naam chunein."
                        )
                    )
                }
            }

            // Optional CB validation
            val cbClean = fbCb.trim()
            if (cbClean.isNotEmpty() && context != null && srcUp in setOf(
                    TokenSources.EVENTS, TokenSources.FEEDERS, TokenSources.REGISTER, TokenSources.REPORT33
                )
            ) {
                val matched = context.feeders.any { compareCb(it.cbNo, cbClean) == 0 }
                if (!matched) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$where: CB '$cbClean' Feeders list me nahi mila",
                            reason = "CB box me likha number '$cbClean' kisi bhi feeder ke CB no. se match nahi karta.",
                            solution = "Feeders sheet ka sahi CB no. likhein ya sabhi rows check karne ke liye CB box khali chhodein."
                        )
                    )
                }
            }
        }

        if (spec.branches.isEmpty()) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.ERROR,
                    title = "Koi IF Branch nahi bani hai",
                    reason = "Bina kisi condition branch ke rule hamesha sirf ELSE value dega.",
                    solution = "'Add ELSE IF Branch' button dabakar kam se kam ek rule add karein."
                )
            )
        }

        spec.branches.forEachIndexed { bi, br ->
            val bName = if (bi == 0) "IF Branch ${bi + 1}" else "ELSE IF Branch ${bi + 1}"
            if (br.clauses.isEmpty()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "$bName me koi shart nahi hai",
                        reason = "Bina shart ke yeh branch ignore ho jayegi aur kabhi match nahi hogi.",
                        solution = "'Add Shart' dabakar shart jodein ya khali branch delete karein."
                    )
                )
            }
            br.clauses.forEachIndexed { ci, cl ->
                val cWhere = "$bName · Shart ${ci + 1}"
                checkRef(cl.source, cl.column, cl.fallbackCb, "$cWhere (Source A)")

                val op = cl.op.trim().lowercase(Locale.ROOT)
                if (ConditionalTokenEvaluator.opNeedsSourceB(op)) {
                    if (cl.compareSource.isBlank()) {
                        issues.add(
                            TokenComboIssue(
                                severity = ComboSeverity.ERROR,
                                title = "$cWhere: Source B nahi chuna gaya",
                                reason = "'$op' comparison do sources (A aur B) ke beech hota hai, par Source B set nahi hai.",
                                solution = "Source B ke chips me se doosri tab/sheet select karein."
                            )
                        )
                    } else {
                        checkRef(cl.compareSource, cl.compareColumn, cl.compareFallbackCb, "$cWhere (Source B)")
                    }
                }
                if (ConditionalTokenEvaluator.opNeedsCompareValue(op)) {
                    val v = cl.compareValue.trim()
                    if (v.isEmpty()) {
                        issues.add(
                            TokenComboIssue(
                                severity = ComboSeverity.ERROR,
                                title = "$cWhere: Compare value khali hai",
                                reason = "'$op' shart ko check karne ke liye compare value likhna zaroori hai.",
                                solution = "Value box me comparison ke liye value likhein (${ConditionalTokenEvaluator.opCompareHint(op)})."
                            )
                        )
                    } else {
                        when (op) {
                            "regex_match" -> {
                                val rf = HealthInspector.validateCustomRegex(v)
                                if (!rf.isSuccess) {
                                    issues.add(
                                        TokenComboIssue(
                                            severity = ComboSeverity.ERROR,
                                            title = "$cWhere: Regex pattern galat hai",
                                            reason = rf.errors.firstOrNull().orEmpty(),
                                            solution = "Sahi regex pattern likhein (e.g. ^CB-\\d+$)."
                                        )
                                    )
                                }
                            }
                            "between" -> {
                                val parts = v.split(",", "..").map { it.trim() }.filter { it.isNotEmpty() }
                                if (parts.size != 2) {
                                    issues.add(
                                        TokenComboIssue(
                                            severity = ComboSeverity.ERROR,
                                            title = "$cWhere: 'between' ke liye 2 values chahiye",
                                            reason = "'$v' me min aur max do alag values nahi mili — condition hamesha false rahegi.",
                                            solution = "Min aur Max ko comma ya '..' se likhein (jaise 10,50 ya 0800,1800)."
                                        )
                                    )
                                }
                            }
                            "count_gt", "count_eq", "count_lt" -> {
                                if (v.toIntOrNull() == null) {
                                    issues.add(
                                        TokenComboIssue(
                                            severity = ComboSeverity.ERROR,
                                            title = "$cWhere: Count comparison me number chahiye",
                                            reason = "'$v' poornank integer nahi hai, isliye count shart hamesha false rahegi.",
                                            solution = "Value box me sirf integer sankhya likhein (e.g. 0, 1, 5)."
                                        )
                                    )
                                }
                            }
                            "gt", "gte", "lt", "lte" -> {
                                val cleanNum = v.replace(",", "").toDoubleOrNull()
                                val cleanTime = v.replace(":", "").let { it.length == 4 && it.all(Char::isDigit) }
                                if (cleanNum == null && !cleanTime) {
                                    issues.add(
                                        TokenComboIssue(
                                            severity = ComboSeverity.WARNING,
                                            title = "$cWhere: Numeric/Time compare value number nahi hai",
                                            reason = "'$v' number ya HHMM time nahi hai — comparison A–Z dictionary order me hoga, jo numbers me galat natija de sakta hai.",
                                            solution = "Number (e.g. 50) ya 4-digit time (e.g. 0800) likhein, ya text ke liye '= value' / 'contains' chunein."
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                if (op in setOf("count_gt", "count_eq", "count_lt") &&
                    cl.source.equals(TokenSources.META, ignoreCase = true) &&
                    !cl.column.equals("validCount", ignoreCase = true)
                ) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.WARNING,
                            title = "$cWhere: Meta source par Count rule",
                            reason = "Summary (Meta) par Count rules sirf valid events ki ginti dekhte hain — '${cl.column}' ki value nahi.",
                            solution = "Value check karne ke liye 'gt/lt/eq' chunein, ya Events/33kV/Register source select karein."
                        )
                    )
                }
            }

            if (br.resultSource.isNotBlank()) {
                checkRef(br.resultSource, br.resultColumn, br.resultFallbackCb, "$bName THEN output")
            } else {
                validateTextBraces(
                    text = br.resultValue,
                    areaLabel = "$bName THEN value",
                    selfKeyLow = selfKeyLow,
                    otherTokensByKey = otherTokensByKey,
                    context = context,
                    issues = issues
                )
            }
        }

        if (spec.elseSource.isNotBlank()) {
            checkRef(spec.elseSource, spec.elseColumn, spec.elseFallbackCb, "ELSE output")
        } else {
            validateTextBraces(
                text = spec.elseValue,
                areaLabel = "ELSE value",
                selfKeyLow = selfKeyLow,
                otherTokensByKey = otherTokensByKey,
                context = context,
                issues = issues
            )
        }

        if (usesReportSource && context != null && !context.isReportMode) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.WARNING,
                    title = "Abhi App Entry (E) Mode me hai",
                    reason = "Condition/output Register ya 33 kV data padh rahi hai jo sirf Report (R) mode me calculate hota hai.",
                    solution = "Rule save kar sakte hain; sahi result ke liye upar toolbar se Mode 'R' ON karein."
                )
            )
        }
    }

    // ---------------- Python Script Token ----------------

    private fun validateScript(
        candidate: CustomTokenConfig,
        spec: com.example.core.model.ScriptTokenSpec,
        otherTokensByKey: Map<String, CustomTokenConfig>,
        context: TokenEvalContext?,
        issues: MutableList<TokenComboIssue>
    ) {
        if (spec.code.isBlank()) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.ERROR,
                    title = "Script code khali hai",
                    reason = "Bina Python code ke token koi output nahi nikal sakta.",
                    solution = "Code box me kam se kam ek expression ya `return ...` likhein."
                )
            )
        } else {
            val diags = PythonSyntaxChecker.check(spec.code, spec.selectedSources, spec.params)
            val firstErr = diags.firstOrNull { it.severity == PythonSyntaxChecker.Severity.ERROR }
            if (firstErr != null) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Script Syntax Error (Line ${firstErr.line})",
                        reason = firstErr.message,
                        solution = firstErr.hint.ifBlank { "Code editor me Line ${firstErr.line} par syntax (colon, indent, quotes, brackets) sudharein." }
                    )
                )
            }
            // Warn if code accesses a data source that is NOT checked in selectedSources
            val unpickedSources = diags.filter {
                it.severity == PythonSyntaxChecker.Severity.WARNING &&
                    it.hint.contains("Data Sources tab me", ignoreCase = true)
            }
            unpickedSources.forEach { d ->
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.WARNING,
                        title = "Data source / variable selection mismatch (Line ${d.line})",
                        reason = d.message,
                        solution = d.hint.ifBlank { "Upar 'Data Sources chunein' me zaroori chip select karein." }
                    )
                )
            }
        }

        // Validate parameter list
        val seenParams = HashSet<String>()
        spec.params.forEach { rawParam ->
            val p = rawParam.trim()
            if (p.isEmpty()) return@forEach
            val pLow = p.lowercase(Locale.ROOT)
            when {
                !VALID_PARAM_REGEX.matches(p) -> issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Invalid parameter naam: '$p'",
                        reason = "Parameter me space ya symbol hai ya digit se shuru ho raha hai. Python parameter sirf A–Z, 0–9 aur '_' ho sakta hai.",
                        solution = "Parameters box me valid variable naam rakhein (e.g. feeder_cb, limit)."
                    )
                )
                p in PYTHON_KEYWORDS -> issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Parameter Python keyword hai: '$p'",
                        reason = "'$p' ek reserved Python keyword hai, isliye parameter ki tarah use nahi ho sakta.",
                        solution = "Parameter ka naam badlein (jaise val_$p)."
                    )
                )
                pLow in SCRIPT_RESERVED_GLOBALS -> issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Parameter data source se takra raha hai: '$p'",
                        reason = "'$p' pehle se app ke built-in data variable ke liye reserved hai — parameter likhne par '$p' sheet data chhup jayega.",
                        solution = "Parameter ka naam alag rakhein (jaise target_$p)."
                    )
                )
                !seenParams.add(pLow) -> issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "Duplicate parameter: '$p'",
                        reason = "Ek hi parameter naam '$p' do baar likha gaya hai.",
                        solution = "Parameters box me har parameter ka alag naam likhein."
                    )
                )
            }
        }

        // Check tokens['key'] / {key} references inside script code
        val selfKeyLow = candidate.key.trim().lowercase(Locale.ROOT)
        Regex("tokens\\s*(?:\\[\\s*['\"]|\\.get\\s*\\(\\s*['\"])([A-Za-z_][A-Za-z0-9_]*)['\"]")
            .findAll(spec.code)
            .forEach { m ->
                val refKey = m.groupValues[1]
                val refLow = refKey.lowercase(Locale.ROOT)
                if (refLow == selfKeyLow && selfKeyLow.isNotEmpty()) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "Script khud ko call kar rahi hai: tokens['$refKey']",
                            reason = "Script ke andar apne hi token ko padhne se circular loop error aayega.",
                            solution = "tokens['$refKey'] reference ko code se hatayein."
                        )
                    )
                } else if (refLow !in otherTokensByKey && (context == null || TokenEngine.RESERVED_BUILT_IN_KEYS[refLow] == null)) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.WARNING,
                            title = "tokens['$refKey'] saved tokens me nahi mila",
                            reason = "'$refKey' naam ka custom token abhi list me nahi hai, isliye script me iski value nahi milegi.",
                            solution = "Pehle '{$refKey}' token banayein ya Data Sources Inspector se sahi key check karein."
                        )
                    )
                }
            }

        // Mode E warning if register/report33 used
        val needed = runCatching { PythonMiniScriptEngine.detectReferencedSources(spec.code) }.getOrDefault(emptySet())
        val usesReport = ("register" in spec.selectedSources || "report33" in spec.selectedSources ||
            "register" in needed || "report33" in needed)
        if (usesReport && context != null && !context.isReportMode) {
            issues.add(
                TokenComboIssue(
                    severity = ComboSeverity.WARNING,
                    title = "Abhi App Entry (E) Mode me hai",
                    reason = "Script me `register` ya `report33` use ho raha hai, jo Mode E me khali list [] rehte hain (sirf Mode R me calculate hote hain).",
                    solution = "Script save kar sakte hain; real register/33kV rows par test karne ke liye upar toolbar se Mode 'R' ON karein."
                )
            )
        }
    }

    /**
     * Converts a runtime Python script failure message into a plain-language "how to fix" hint.
     */
    fun scriptRuntimeFixHint(errorText: String): String {
        val low = errorText.lowercase(Locale.ROOT)
        return when {
            "keyerror" in low -> "Dictionary me jo key maangi gayi wo nahi mili — neeche Data Sources box me exact spelling/case (jaise 'cbNo', 'tripSe', 'usefulSupply') check karein ya row.get('key', '') use karein."
            "indexerror" in low -> "List khali hai ya index range se bahar hai — index nikalne se pehle `if len(list_var) > 0:` check lagayein."
            "zerodivisionerror" in low -> "Zero (0) se divide ho raha hai — divide karne se pehle `if x != 0:` check zaroor lagayein."
            "nameerror" in low -> "Jo variable use hua wo define nahi hai ya Data Sources chip selected nahi hai — spelling check karein ya upar Data Sources chip ON karein."
            "typeerror" in low -> "Alag data types (jaise String aur Number) mix ho rahe hain — numbers ke liye `safe_int(x)` / `safe_float(x)` aur text ke liye `str(x)` use karein."
            "valueerror" in low -> "String ko number/int me badalte waqt invalid value mili — `safe_int(x, 0)` ya `safe_float(x, 0.0)` use karein."
            "step limit" in low -> "Loop zyada bada hai ya infinite chal raha hai — loop condition check karein ya Max steps badhayein."
            "circular" in low -> "Token loop me khud ko call kar raha hai — self/mutual token reference hatayein."
            else -> "Live preview error line padhkar neeche code me sahi syntax/keys dalein."
        }
    }

    // ---------------- Shared Helpers ----------------

    private fun validateTextBraces(
        text: String,
        areaLabel: String,
        selfKeyLow: String,
        otherTokensByKey: Map<String, CustomTokenConfig>,
        context: TokenEvalContext?,
        issues: MutableList<TokenComboIssue>
    ) {
        if (!text.contains('{')) return
        val iterableTableKeys = context?.let {
            HealthInspector.allIterableTableKeys(customTabs = it.customTabs)
        } ?: emptySet()
        val seen = HashSet<String>()
        for (m in BRACED_EXPR_REGEX.findAll(text)) {
            val rawExpr = m.groupValues[1].trim()
            val parenIdx = rawExpr.indexOf('(')
            val hasCallParens = parenIdx >= 0 && rawExpr.endsWith(")")
            val refBase = (if (parenIdx >= 0) rawExpr.substring(0, parenIdx) else rawExpr).trim()
            val refLow = refBase.lowercase(Locale.ROOT)
            if (refLow.isEmpty() || !seen.add(rawExpr.lowercase(Locale.ROOT))) continue

            if (refLow == selfKeyLow && selfKeyLow.isNotEmpty()) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "$areaLabel me self-reference: {$rawExpr}",
                        reason = "Yeh token apne andar khud ko call kar raha hai — isse infinite cycle loop banega.",
                        solution = "$areaLabel me se {$rawExpr} hatayein."
                    )
                )
                continue
            }

            val target = otherTokensByKey[refLow]
            if (target == null) {
                if (refLow in iterableTableKeys) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$areaLabel me row-table column {$rawExpr} nahi chalega",
                            reason = "{$rawExpr} ek table-row column hai; Static/Fallback box me feeder row loop nahi hota, isliye yeh literal text bankar reh jayega.",
                            solution = "'List se banao' me fixed feeder wala token banayein, ya is column ko seedha Text Tpl Item Line me likhein."
                        )
                    )
                } else {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$areaLabel me token {$rawExpr} nahi mila",
                            reason = "Likha gaya token '$refBase' abhi saved tokens me maujood nahi hai.",
                            solution = "Sahi saved token naam likhein ya pehle '$refBase' token banayein."
                        )
                    )
                }
                continue
            }

            val scParams = target.scriptSpec?.params.orEmpty()
            if (scParams.isNotEmpty()) {
                if (!hasCallParens) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$areaLabel: Function token {$refBase} bina arguments ke likha hai",
                            reason = "{$refBase} ek function script token hai jo ${scParams.size} input maangta hai: (${scParams.joinToString(", ")}).",
                            solution = "Ise parameters ke saath likhein: {$refBase(${scParams.joinToString(", ")})}."
                        )
                    )
                } else {
                    val rawArgs = rawExpr.substring(parenIdx + 1, rawExpr.length - 1).trim()
                    val argCount = if (rawArgs.isEmpty()) 0 else rawArgs.split(',').size
                    if (argCount != scParams.size) {
                        issues.add(
                            TokenComboIssue(
                                severity = ComboSeverity.ERROR,
                                title = "$areaLabel: {$rawExpr} me galat arguments ($argCount / ${scParams.size})",
                                reason = "{$refBase} ko ${scParams.size} inputs (${scParams.joinToString(", ")}) chahiye, par aapne $argCount diya hai.",
                                solution = "Bracket me poore ${scParams.size} inputs comma se alag karke likhein."
                            )
                        )
                    }
                }
            } else if (hasCallParens) {
                issues.add(
                    TokenComboIssue(
                        severity = ComboSeverity.ERROR,
                        title = "$areaLabel: {$rawExpr} ko function () nahi chahiye",
                        reason = "{$refBase} bina parameter wala normal token hai — iske saath '(...)' lagane par token nahi chalega.",
                        solution = "Bracket hata kar seedha {$refBase} likhein."
                    )
                )
            }

            if (context != null) {
                val ev = TokenEngine.evaluateToken(target, context, otherTokensByKey.values.toList())
                if (ev.status == TokenStatus.BROKEN || ev.status == TokenStatus.CYCLE) {
                    issues.add(
                        TokenComboIssue(
                            severity = ComboSeverity.ERROR,
                            title = "$areaLabel me token {$refBase} broken hai",
                            reason = ev.reason.ifBlank { "Target token me error hai." },
                            solution = "Pehle Tokens list me {$refBase} token ko theek karein."
                        )
                    )
                }
            }
        }
    }

    private fun validColumnsForSource(srcUp: String, context: TokenEvalContext?): Set<String>? = when (srcUp) {
        TokenSources.REGISTER -> buildSet {
            addAll(
                listOf(
                    "usefulsupply", "upyogi", "totalwithro", "totalwithoutro",
                    "tripse", "triptak", "tripdur", "tripflag",
                    "bdse", "bdtak", "bddur", "bdreason",
                    "sdse", "sdtak", "sddur", "sdreason",
                    "rose", "rotak", "rodur", "rotype", "roreason",
                    "heading", "note"
                )
            )
            context?.registerBlocks?.forEach { b ->
                b.rows.forEach { r ->
                    r.customValues.keys.forEach { k -> add("custom:${k.lowercase(Locale.ROOT)}") }
                }
            }
        }
        TokenSources.REPORT33 -> buildSet {
            addAll(
                listOf(
                    "actualsupply", "scheduledsupply", "compensated",
                    "reason", "remarks", "feederdisplay", "substation", "cbno"
                )
            )
            context?.report33Rows?.forEach { r ->
                r.customValues.keys.forEach { k ->
                    val kl = k.lowercase(Locale.ROOT)
                    add(kl)
                    add("extra:$kl")
                }
            }
        }
        TokenSources.EVENTS -> setOf(
            "count", "duration", "timings", "se", "tak", "flag",
            "type", "side", "evreason", "evremark", "cbno", "jackbuscb"
        )
        TokenSources.FEEDERS -> buildSet {
            addAll(
                listOf(
                    "name", "cbno", "kv", "hidein33kv", "isjackbus", "fdremark"
                )
            )
            context?.feeders?.forEach { f ->
                f.customValues.keys.forEach { k ->
                    val kl = k.lowercase(Locale.ROOT)
                    add(kl)
                    add("extra:$kl")
                }
            }
        }
        TokenSources.META -> setOf(
            "date", "mode", "validcount", "errorcount", "historycount",
            "allremarks", "kv132remarks", "kv33remarks", "otherkvremarks"
        )
        else -> null
    }

    private fun isValidColumnForSource(srcUp: String, colLow: String, validCols: Set<String>?): Boolean {
        if (validCols == null) return true
        if (colLow in validCols) return true
        if (srcUp == TokenSources.REGISTER && colLow.startsWith("custom:") && colLow.length > 7) return true
        if ((srcUp == TokenSources.REPORT33 || srcUp == TokenSources.FEEDERS) && colLow.startsWith("extra:") && colLow.length > 6) return true
        return false
    }

    private fun validConditionalColumnsForSource(srcUp: String, context: TokenEvalContext?): Set<String>? {
        val base = validColumnsForSource(srcUp, context) ?: return null
        return when (srcUp) {
            TokenSources.REGISTER -> base + setOf("cb", "cbno", "regcbno", "feedername", "count")
            TokenSources.REPORT33 -> base + setOf("count")
            TokenSources.EVENTS -> base + setOf("reason", "dur")
            TokenSources.FEEDERS -> base + setOf("count")
            else -> base
        }
    }

    private fun pickLabel(pick: TokenPick): String = when (pick) {
        TokenPick.FIRST -> "Pehli value"
        TokenPick.LAST -> "Aakhiri value"
        TokenPick.ALL_COMMA -> "Sabhi comma se"
        TokenPick.COUNT -> "Count"
        TokenPick.DURATION -> "Duration"
        TokenPick.TIMINGS -> "Timings"
    }
}
