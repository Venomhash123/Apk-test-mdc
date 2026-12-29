package com.example.core.engine

import com.example.core.config.DefaultConfig
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.EventRow
import com.example.core.model.EventTypeCode
import com.example.core.model.FeederRow
import com.example.core.model.Interval
import com.example.core.model.ParsedTimeResult
import com.example.core.model.SideCode
import com.example.core.model.ToolkitConfig
import com.example.core.model.ValidatedEvent
import com.example.core.model.ValidationSummary
import kotlin.math.roundToInt

private val FOUR_DIGITS_REGEX = Regex("^\\d{4}$")
private val DIGITS_ONLY_REGEX = Regex("^\\d+$")
private val LETTERS_ONLY_REGEX = Regex("^[A-Za-z\\s]+$")
private val TIME_STRIP_REGEX = Regex("[:\\s]")
private val FLAG_ALL_DIGITS_REGEX = Regex("^\\d{3,}$")
private val FLAG_WORD_DIGITS_REGEX = Regex("(?:^|\\s)\\d{3,}(?:\\s|$)")

fun compareCb(a: String, b: String): Int {
    val ta = a.trim()
    val tb = b.trim()
    val na = ta.toDoubleOrNull()
    val nb = tb.toDoubleOrNull()
    if (ta.isNotEmpty() && tb.isNotEmpty() && na != null && nb != null && !na.isNaN() && !nb.isNaN()) {
        if (na != nb) return if (na < nb) -1 else 1
    }
    return naturalCompareIgnoreCase(ta, tb)
}

private fun naturalCompareIgnoreCase(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            var iEnd = i
            while (iEnd < a.length && a[iEnd].isDigit()) iEnd++
            var jEnd = j
            while (jEnd < b.length && b[jEnd].isDigit()) jEnd++

            val numA = a.substring(i, iEnd).trimStart('0').ifEmpty { "0" }
            val numB = b.substring(j, jEnd).trimStart('0').ifEmpty { "0" }
            if (numA.length != numB.length) return numA.length - numB.length
            val cmpNum = numA.compareTo(numB)
            if (cmpNum != 0) return cmpNum
            i = iEnd
            j = jEnd
        } else {
            val cmpChar = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (cmpChar != 0) return cmpChar
            i++
            j++
        }
    }
    return a.length - b.length
}

fun minutesToHHMM(mins: Int): String {
    val clamped = mins.coerceIn(0, 1440)
    val h = clamped / 60
    val m = clamped % 60
    return h.toString().padStart(2, '0') + m.toString().padStart(2, '0')
}

fun formatSupplyHoursDotMinutes(mins: Double): String {
    val clamped = mins.roundToInt().coerceIn(0, 1440)
    val h = clamped / 60
    val m = clamped % 60
    if (h == 24 && m == 0) return "24"
    if (h == 0 && m == 0) return "0"
    return "$h.${m.toString().padStart(2, '0')}"
}

fun formatSupplyHoursDotMinutes(mins: Int): String = formatSupplyHoursDotMinutes(mins.toDouble())

fun parseSeTime(raw: String): ParsedTimeResult {
    val cleaned = raw.replace(TIME_STRIP_REGEX, "")
    if (!FOUR_DIGITS_REGEX.matches(cleaned)) {
        return ParsedTimeResult(valid = false, is2400 = false, minutes = 0, hhmm = "")
    }
    val hh = cleaned.substring(0, 2).toInt()
    val mm = cleaned.substring(2, 4).toInt()
    if (mm > 59 || hh > 24 || (hh == 24 && mm > 0)) {
        return ParsedTimeResult(valid = false, is2400 = false, minutes = 0, hhmm = "")
    }
    if (cleaned == "2400") {
        return ParsedTimeResult(valid = true, is2400 = true, minutes = 1440, hhmm = "2400")
    }
    return ParsedTimeResult(valid = true, is2400 = false, minutes = hh * 60 + mm, hhmm = cleaned)
}

fun parseTakTime(raw: String, treat0000As2400: Boolean = true, dayMinutes: Int = 1440): ParsedTimeResult {
    val cleaned = raw.replace(TIME_STRIP_REGEX, "")
    if (!FOUR_DIGITS_REGEX.matches(cleaned)) {
        return ParsedTimeResult(valid = false, is2400 = false, minutes = 0, hhmm = "")
    }
    val hh = cleaned.substring(0, 2).toInt()
    val mm = cleaned.substring(2, 4).toInt()
    if (mm > 59 || hh > 24 || (hh == 24 && mm > 0)) {
        return ParsedTimeResult(valid = false, is2400 = false, minutes = 0, hhmm = "")
    }
    if (cleaned == "2400" || (treat0000As2400 && cleaned == "0000")) {
        return ParsedTimeResult(valid = true, is2400 = true, minutes = dayMinutes.coerceAtLeast(1), hhmm = "2400")
    }
    return ParsedTimeResult(valid = true, is2400 = false, minutes = hh * 60 + mm, hhmm = cleaned)
}

fun parseEventType(raw: String): EventTypeCode? = when (raw.trim().uppercase()) {
    "TR" -> EventTypeCode.TR
    "BD" -> EventTypeCode.BD
    "TRBD" -> EventTypeCode.TRBD
    "SD" -> EventTypeCode.SD
    "RO" -> EventTypeCode.RO
    "OP" -> EventTypeCode.OP
    "FR", "FREE" -> EventTypeCode.FR
    "JB" -> EventTypeCode.JB
    else -> null
}

fun mergeIntervals(intervals: List<Interval>): List<Interval> {
    val filtered = intervals
        .filter { it.end > it.start }
        .sortedWith(compareBy<Interval> { it.start }.thenBy { it.end })
    if (filtered.isEmpty()) return emptyList()

    val merged = ArrayList<Interval>(filtered.size)
    var current = filtered[0]
    for (i in 1 until filtered.size) {
        val next = filtered[i]
        if (next.start <= current.end) {
            current = Interval(current.start, maxOf(current.end, next.end))
        } else {
            merged.add(current)
            current = next
        }
    }
    merged.add(current)
    return merged
}

fun totalMinutes(intervals: List<Interval>): Int =
    intervals.sumOf { maxOf(0, it.end - it.start) }

fun subtractIntervals(base: List<Interval>, sub: List<Interval>): List<Interval> {
    val mergedBase = mergeIntervals(base)
    val mergedSub = mergeIntervals(sub)
    if (mergedBase.isEmpty()) return emptyList()
    if (mergedSub.isEmpty()) return mergedBase

    val result = ArrayList<Interval>()
    for (b in mergedBase) {
        var cursor = b.start
        for (s in mergedSub) {
            if (s.end <= cursor) continue
            if (s.start >= b.end) break
            if (s.start > cursor) {
                result.add(Interval(cursor, minOf(s.start, b.end)))
            }
            cursor = maxOf(cursor, s.end)
            if (cursor >= b.end) break
        }
        if (cursor < b.end) {
            result.add(Interval(cursor, b.end))
        }
    }
    return result
}

fun intervalsOverlap(aStart: Int, aEnd: Int, bStart: Int, bEnd: Int): Boolean =
    aStart < bEnd && bStart < aEnd

private fun isFlagTimeLike(flag: String): Boolean {
    val trimmed = flag.trim()
    if (trimmed.isEmpty()) return false
    val stripped = trimmed.replace(TIME_STRIP_REGEX, "")
    if (FLAG_ALL_DIGITS_REGEX.matches(stripped)) return true
    if (FLAG_WORD_DIGITS_REGEX.containsMatchIn(trimmed)) return true
    return false
}

fun checkColumnRule(
    rawValue: String,
    rule: ColumnRuleConfig,
    dropdownCodes: List<String>
): String? {
    val trimmed = rawValue.trim()
    if (rule.required && trimmed.isEmpty()) {
        return rule.customErrorMsg.ifEmpty { "CHECK: ${rule.label} bharna zaroori hai" }
    }
    if (trimmed.isEmpty()) return null

    if (rule.minLength > 0 && trimmed.length < rule.minLength) {
        return rule.customErrorMsg.ifEmpty {
            "CHECK: ${rule.label} kam se kam ${rule.minLength} akshar ka ho"
        }
    }
    if (rule.maxLength > 0 && trimmed.length > rule.maxLength) {
        return rule.customErrorMsg.ifEmpty {
            "CHECK: ${rule.label} zyada se zyada ${rule.maxLength} akshar ka ho"
        }
    }

    when (rule.allowedMode) {
        ColumnAllowedMode.DIGITS_ONLY -> {
            if (!DIGITS_ONLY_REGEX.matches(trimmed)) {
                return rule.customErrorMsg.ifEmpty { "CHECK: ${rule.label} me sirf numbers likho" }
            }
        }
        ColumnAllowedMode.LETTERS_ONLY -> {
            if (!LETTERS_ONLY_REGEX.matches(trimmed)) {
                return rule.customErrorMsg.ifEmpty { "CHECK: ${rule.label} me sirf letters likho" }
            }
        }
        ColumnAllowedMode.REGEX -> {
            val regexStr = rule.customRegex.trim()
            if (regexStr.isNotEmpty()) {
                try {
                    val re = Regex(regexStr)
                    if (!re.containsMatchIn(trimmed)) {
                        return rule.customErrorMsg.ifEmpty {
                            "CHECK: ${rule.label} sahi format me nahi hai"
                        }
                    }
                } catch (_: Exception) {
                    // Ignore invalid regex configured by user
                }
            }
        }
        else -> Unit
    }

    if (rule.checkOutsideDropdown && dropdownCodes.isNotEmpty()) {
        val upper = trimmed.uppercase()
        val matched = dropdownCodes.any { it.trim().uppercase() == upper }
        if (!matched) {
            return rule.customErrorMsg.ifEmpty {
                val preview = dropdownCodes.take(6).joinToString("/")
                val ellipsis = if (dropdownCodes.size > 6) "..." else ""
                "CHECK: ${rule.label} list ($preview$ellipsis) me se chuno"
            }
        }
    }

    if (rule.inputType != com.example.core.model.ManualInputType.ANY_TEXT) {
        val mSpec = com.example.core.model.ManualTokenSpec(
            inputType = rule.inputType,
            required = rule.required,
            minLength = rule.minLength,
            maxLength = rule.maxLength,
            minNumber = rule.minNumber,
            maxNumber = rule.maxNumber,
            options = rule.options.ifEmpty { dropdownCodes },
            customRegex = rule.customRegex,
            customErrorMsg = rule.customErrorMsg
        )
        val mRes = ManualTokenValidator.validate(trimmed, mSpec)
        if (!mRes.isValid) {
            return rule.customErrorMsg.ifEmpty { "CHECK: ${rule.label} — ${mRes.error}" }
        }
    }

    return null
}

fun validateEvents(
    events: List<EventRow>,
    feeders: List<FeederRow>,
    config: ToolkitConfig = DefaultConfig.create()
): List<ValidatedEvent> {
    val feederMap = LinkedHashMap<String, FeederRow>()
    val jackBusFeeders = ArrayList<FeederRow>()

    for (f in feeders) {
        val cb = f.cbNo.trim()
        if (cb.isEmpty()) continue
        if (!feederMap.containsKey(cb)) {
            feederMap[cb] = f
        }
        if (f.isJackBus.trim().uppercase() == "Y") {
            jackBusFeeders.add(f)
        }
    }

    val feederCbList = feederMap.keys.toList()
    val jackBusCbSet = jackBusFeeders.map { it.cbNo.trim() }.toSet()
    val jackBusCbList = jackBusCbSet.toList()
    val flagCodes = config.dropdowns.flag.map { it.code }
    val typeCodes = config.dropdowns.type.map { it.code }
    val typeCodesWithAlias = (typeCodes + "FREE").distinct()
    val sideCodes = config.dropdowns.side.map { it.code }
    val rules = config.columnRules
    val engineRules = config.engineRules
    val dayMinutes = engineRules.dayMinutes.coerceAtLeast(60)

    fun eventCellValue(row: EventRow, colKey: String): String = when (colKey.trim()) {
        "cbNo" -> row.cbNo
        "se" -> row.se
        "flag" -> row.flag
        "tak" -> row.tak
        "type" -> row.type
        "side" -> row.side
        "reason" -> row.reason
        "jackBusCb" -> row.jackBusCb
        else -> row.customValues[colKey].orEmpty()
    }.trim()

    fun colDisplayLabel(colKey: String): String = when (colKey.trim()) {
        "cbNo" -> rules.cbNo.label
        "se" -> rules.se.label
        "flag" -> rules.flag.label
        "tak" -> rules.tak.label
        "type" -> rules.type.label
        "side" -> rules.side.label
        "reason" -> rules.reason.label
        "jackBusCb" -> rules.jackBusCb.label
        else -> colKey
    }

    fun checkRequiredWithDependencies(row: EventRow): String? {
        for (rule in rules.orderedList()) {
            if (rule.requiredWithColumns.isEmpty()) continue
            val triggerVal = eventCellValue(row, rule.key.key)
            if (triggerVal.isEmpty()) continue
            val valueFilter = rule.requiredWhenValues.map { it.trim() }.filter { it.isNotEmpty() }
            if (valueFilter.isNotEmpty() && valueFilter.none { it.equals(triggerVal, ignoreCase = true) }) {
                continue
            }
            val missing = rule.requiredWithColumns
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(rule.key.key, ignoreCase = true) }
                .filter { eventCellValue(row, it).isEmpty() }
            if (missing.isNotEmpty()) {
                val missingLabels = missing.joinToString(", ") { colDisplayLabel(it) }
                return if (valueFilter.isNotEmpty()) {
                    "CHECK: ${rule.label} = \"$triggerVal\" hai to $missingLabels bhi bharna zaroori hai"
                } else {
                    "CHECK: ${rule.label} bhara hai to $missingLabels bhi bharna zaroori hai"
                }
            }
        }
        return null
    }

    val pass1 = MutableList(events.size) { idx ->
        val row = events[idx]
        val isEmpty =
            row.cbNo.trim().isEmpty() &&
                row.se.trim().isEmpty() &&
                row.flag.trim().isEmpty() &&
                row.tak.trim().isEmpty() &&
                row.type.trim().isEmpty() &&
                row.side.trim().isEmpty() &&
                row.reason.trim().isEmpty() &&
                row.jackBusCb.trim().isEmpty()

        if (isEmpty) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = true,
                checkMessage = "",
                isValid = false,
                cbNo = ""
            )
        }

        val cbNo = row.cbNo.trim()
        val rawSideInput = row.side.trim().uppercase()
        val normalizedSide = when (rawSideInput) {
            "D" -> SideCode.D
            "T" -> SideCode.T
            else -> SideCode.NONE
        }
        val rawSide = row.side.trim()
        val flag = row.flag.trim()
        val reason = row.reason.trim()

        // 1. Column rule on cbNo
        val cbRuleErr = checkColumnRule(row.cbNo, rules.cbNo, feederCbList)
        if (cbRuleErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = cbRuleErr,
                isValid = false,
                cbNo = cbNo,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide
            )
        }

        // 2. Feeder existence
        val feeder = feederMap[cbNo]
        if (feeder == null && rules.cbNo.checkOutsideDropdown) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = rules.cbNo.customErrorMsg.ifEmpty {
                    "CHECK: aisa koi feeder (CB no.) nahi hai"
                },
                isValid = false,
                cbNo = cbNo,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide
            )
        }

        // 3. Column rule on type
        val typeRuleErr = checkColumnRule(
            row.type,
            rules.type,
            if (rules.type.checkOutsideDropdown) typeCodesWithAlias else emptyList()
        )
        if (typeRuleErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = typeRuleErr,
                isValid = false,
                cbNo = cbNo,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide
            )
        }

        // 4. Built-in type check
        val parsedBuiltinType = parseEventType(row.type)
        if (parsedBuiltinType == null && rules.type.checkOutsideDropdown) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = rules.type.customErrorMsg.ifEmpty {
                    "CHECK: type (TR/BD/TRBD/SD/RO/OP/FR/JB)"
                },
                isValid = false,
                cbNo = cbNo,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide
            )
        }
        val normalizedType = parsedBuiltinType ?: EventTypeCode.TR
        val customTypeCode = if (parsedBuiltinType == null) row.type.trim().uppercase() else null

        // 5. Column rule on se
        val seRuleErr = checkColumnRule(row.se, rules.se, emptyList())
        if (seRuleErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = seRuleErr,
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide
            )
        }

        // 6. Se parse
        val seParsed = parseSeTime(row.se)
        if (!seParsed.valid) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = rules.se.customErrorMsg.ifEmpty { "CHECK: Se time (jaise 0956)" },
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide
            )
        }

        // 7. Se 2400 invalid (unless allowed by Engine Rules)
        if (seParsed.is2400 && !engineRules.allowSe2400) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = "CHECK: Se 2400 nahi ho sakta (0000 se 2359)",
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide,
                reason = reason
            )
        }

        // 8. Column rule on tak
        val takRuleErr = checkColumnRule(row.tak, rules.tak, emptyList())
        if (takRuleErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = takRuleErr,
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide,
                reason = reason
            )
        }

        // 9. Tak parse
        val takParsed = parseTakTime(
            raw = row.tak,
            treat0000As2400 = engineRules.treatTak0000As2400,
            dayMinutes = dayMinutes
        )
        if (!takParsed.valid) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = rules.tak.customErrorMsg.ifEmpty { "CHECK: Tak time (jaise 1234)" },
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide,
                reason = reason
            )
        }

        // 10. Tak > Se (or midnight rollover when enabled in Engine Rules)
        val effectiveTakMin = if (engineRules.midnightRollover && takParsed.minutes < seParsed.minutes) {
            takParsed.minutes + dayMinutes
        } else {
            takParsed.minutes
        }
        if (effectiveTakMin <= seParsed.minutes) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = "CHECK: Tak, Se se bada hona chahiye (raat 12 = 2400)",
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                takMin = takParsed.minutes,
                takHHMM = takParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide,
                reason = reason
            )
        }

        // 11. Column rule on flag
        val flagRuleErr = checkColumnRule(row.flag, rules.flag, flagCodes)
        if (flagRuleErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = flagRuleErr,
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                takMin = takParsed.minutes,
                takHHMM = takParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide
            )
        }

        // 12. Column rule on jackBusCb
        val jbRuleErr = checkColumnRule(row.jackBusCb, rules.jackBusCb, jackBusCbList)
        if (jbRuleErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = jbRuleErr,
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                takMin = takParsed.minutes,
                takHHMM = takParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide
            )
        }

        // 13-15. JB rules (ignore side)
        if (customTypeCode == null && normalizedType == EventTypeCode.JB) {
            if (jackBusFeeders.isEmpty()) {
                return@MutableList ValidatedEvent(
                    id = row.id,
                    entryIndex = idx,
                    isEmpty = false,
                    checkMessage = "CHECK: Feeders me koi Jack Bus (E=Y) nahi hai",
                    isValid = false,
                    cbNo = cbNo,
                    normalizedType = normalizedType,
                    seMin = seParsed.minutes,
                    seHHMM = seParsed.hhmm,
                    takMin = takParsed.minutes,
                    takHHMM = takParsed.hhmm,
                    flag = flag,
                    side = SideCode.NONE,
                    rawSide = rawSide
                )
            }

            val rawJb = row.jackBusCb.trim()
            val resolvedJbCb: String
            if (rawJb.isEmpty()) {
                if (jackBusFeeders.size == 1) {
                    resolvedJbCb = jackBusFeeders[0].cbNo.trim()
                } else {
                    return@MutableList ValidatedEvent(
                        id = row.id,
                        entryIndex = idx,
                        isEmpty = false,
                        checkMessage = "CHECK: G me Jack Bus ka CB no. likho",
                        isValid = false,
                        cbNo = cbNo,
                        normalizedType = normalizedType,
                        seMin = seParsed.minutes,
                        seHHMM = seParsed.hhmm,
                        takMin = takParsed.minutes,
                        takHHMM = takParsed.hhmm,
                        flag = flag,
                        side = SideCode.NONE,
                        rawSide = rawSide
                    )
                }
            } else {
                if (!jackBusCbSet.contains(rawJb)) {
                    return@MutableList ValidatedEvent(
                        id = row.id,
                        entryIndex = idx,
                        isEmpty = false,
                        checkMessage = "CHECK: G me Jack Bus ka CB no. likho",
                        isValid = false,
                        cbNo = cbNo,
                        normalizedType = normalizedType,
                        seMin = seParsed.minutes,
                        seHHMM = seParsed.hhmm,
                        takMin = takParsed.minutes,
                        takHHMM = takParsed.hhmm,
                        flag = flag,
                        side = SideCode.NONE,
                        rawSide = rawSide
                    )
                }
                resolvedJbCb = rawJb
            }

            if (feeder != null && feeder.isJackBus.trim().uppercase() == "Y") {
                return@MutableList ValidatedEvent(
                    id = row.id,
                    entryIndex = idx,
                    isEmpty = false,
                    checkMessage = "CHECK: A me jis feeder ko feed kiya wo likho, Jack Bus nahi",
                    isValid = false,
                    cbNo = cbNo,
                    normalizedType = normalizedType,
                    seMin = seParsed.minutes,
                    seHHMM = seParsed.hhmm,
                    takMin = takParsed.minutes,
                    takHHMM = takParsed.hhmm,
                    flag = flag,
                    side = SideCode.NONE,
                    rawSide = rawSide,
                    resolvedJbCb = resolvedJbCb
                )
            }

            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = "",
                isValid = true, // provisional
                cbNo = cbNo,
                normalizedType = normalizedType,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                takMin = effectiveTakMin,
                takHHMM = takParsed.hhmm,
                flag = flag,
                side = SideCode.NONE,
                rawSide = rawSide,
                reason = reason,
                resolvedJbCb = resolvedJbCb
            )
        }

        // 16. Column rule on side
        val sideRuleErr = checkColumnRule(row.side, rules.side, sideCodes)
        if (sideRuleErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = sideRuleErr,
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                takMin = effectiveTakMin,
                takHHMM = takParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide,
                reason = reason
            )
        }

        // 16b. Column rule on reason (Events Remark)
        val reasonRuleErr = checkColumnRule(row.reason, rules.reason, emptyList())
        if (reasonRuleErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = reasonRuleErr,
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                takMin = effectiveTakMin,
                takHHMM = takParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide,
                reason = reason
            )
        }

        // 16c. Cross-column presence dependency check (Rules -> requiredWithColumns)
        val depErr = checkRequiredWithDependencies(row)
        if (depErr != null) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = depErr,
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                takMin = effectiveTakMin,
                takHHMM = takParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide,
                reason = reason
            )
        }

        // 17. Flag time-like warning (only if allowedMode == ANY && !checkOutsideDropdown)
        if (
            rules.flag.allowedMode == ColumnAllowedMode.ANY &&
            !rules.flag.checkOutsideDropdown &&
            isFlagTimeLike(row.flag)
        ) {
            return@MutableList ValidatedEvent(
                id = row.id,
                entryIndex = idx,
                isEmpty = false,
                checkMessage = "CHECK: Flag me time nahi, oc/ef/86 jaisa likho",
                isValid = false,
                cbNo = cbNo,
                normalizedType = normalizedType,
                customTypeCode = customTypeCode,
                seMin = seParsed.minutes,
                seHHMM = seParsed.hhmm,
                takMin = effectiveTakMin,
                takHHMM = takParsed.hhmm,
                flag = flag,
                side = normalizedSide,
                rawSide = rawSide,
                reason = reason
            )
        }

        ValidatedEvent(
            id = row.id,
            entryIndex = idx,
            isEmpty = false,
            checkMessage = "",
            isValid = true,
            cbNo = cbNo,
            normalizedType = normalizedType,
            customTypeCode = customTypeCode,
            seMin = seParsed.minutes,
            seHHMM = seParsed.hhmm,
            takMin = effectiveTakMin,
            takHHMM = takParsed.hhmm,
            flag = flag,
            side = normalizedSide,
            rawSide = rawSide,
            reason = reason
        )
    }

    // Pass 2: JB conflict checks (Rules 18 & 19) over provisional JB rows.
    // A row already marked invalid still counts as "other" for later rows.
    val provisionalJbIndices = pass1.indices.filter { idx ->
        val v = pass1[idx]
        v.isValid && v.customTypeCode == null && v.normalizedType == EventTypeCode.JB
    }
    val provisionalSnapshot = provisionalJbIndices.map { pass1[it] }

    for (idx in provisionalJbIndices) {
        val row = pass1[idx]
        val rSe = row.seMin ?: continue
        val rTak = row.takMin ?: continue

        val conflictSameJb = provisionalSnapshot.any { other ->
            other.entryIndex != row.entryIndex &&
                other.resolvedJbCb == row.resolvedJbCb &&
                other.cbNo != row.cbNo &&
                intervalsOverlap(rSe, rTak, other.seMin!!, other.takMin!!)
        }
        if (conflictSameJb) {
            pass1[idx] = row.copy(
                checkMessage = "CHECK: Jack Bus ek time par ek hi feeder ko feed kare",
                isValid = false
            )
            continue
        }

        val conflictSameFeeder = provisionalSnapshot.any { other ->
            other.entryIndex != row.entryIndex &&
                other.cbNo == row.cbNo &&
                other.resolvedJbCb != row.resolvedJbCb &&
                intervalsOverlap(rSe, rTak, other.seMin!!, other.takMin!!)
        }
        if (conflictSameFeeder) {
            pass1[idx] = row.copy(
                checkMessage = "CHECK: ye feeder ek time par ek hi Jack Bus se feed ho",
                isValid = false
            )
        }
    }

    return pass1
}

fun summarizeValidation(
    events: List<EventRow>,
    feeders: List<FeederRow>,
    config: ToolkitConfig = DefaultConfig.create()
): ValidationSummary {
    val results = validateEvents(events, feeders, config)
    var validCount = 0
    var errorCount = 0
    for (r in results) {
        if (r.isEmpty) continue
        if (r.isValid) validCount++ else errorCount++
    }
    return ValidationSummary(
        results = results,
        validCount = validCount,
        errorCount = errorCount
    )
}
