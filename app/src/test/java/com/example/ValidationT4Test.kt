package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.compareCb
import com.example.core.engine.formatSupplyHoursDotMinutes
import com.example.core.engine.mergeIntervals
import com.example.core.engine.minutesToHHMM
import com.example.core.engine.parseSeTime
import com.example.core.engine.parseTakTime
import com.example.core.engine.subtractIntervals
import com.example.core.engine.validateEvents
import com.example.core.model.ColumnAllowedMode
import com.example.core.model.ColumnRuleConfig
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.Interval
import com.example.core.engine.checkColumnRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationT4Test {

    private fun ev(
        index: Int,
        cbNo: String = "",
        se: String = "",
        flag: String = "",
        tak: String = "",
        type: String = "",
        side: String = "",
        jackBusCb: String = ""
    ) = EventRow(
        id = "r-$index",
        cbNo = cbNo,
        se = se,
        flag = flag,
        tak = tak,
        type = type,
        side = side,
        jackBusCb = jackBusCb
    )

    @Test
    fun t4_exactErrorMessagesAndOrder() {
        val config = DefaultConfig.create()
        val feeders = config.feeders

        val input = listOf(
            ev(1, cbNo = "99", se = "0900", flag = "", tak = "1000", type = "TR"),
            ev(2, cbNo = "1", se = "0900", flag = "", tak = "0900", type = "TR"),
            ev(3, cbNo = "1", se = "2400", flag = "", tak = "2400", type = "TR"),
            ev(4, cbNo = "1", se = "9a", flag = "", tak = "1000", type = "TR"),
            ev(5, cbNo = "1", se = "0900", flag = "", tak = "1000", type = "XX"),
            ev(6, cbNo = "1", se = "0900", flag = "0930", tak = "1000", type = "TR"),
            ev(7, cbNo = "1", se = "0900", flag = "zz", tak = "1000", type = "TR"),
            ev(8, cbNo = "1", se = "0900", flag = "", tak = "1000", type = "TR", side = "X"),
            ev(9, cbNo = "", se = "0900", flag = "", tak = "1000", type = "TR"),
            ev(10, cbNo = "1", se = "", flag = "", tak = "1000", type = "TR"),
            ev(11, cbNo = "1", se = "0900", flag = "", tak = "1000", type = ""),
            ev(12, cbNo = "8", se = "0900", flag = "", tak = "1000", type = "JB"),
            ev(13, cbNo = "5", se = "1100", flag = "", tak = "1200", type = "JB", jackBusCb = "3"),
            ev(14, cbNo = "5", se = "1100", flag = "", tak = "1200", type = "JB"),
            ev(15, cbNo = "6", se = "1130", flag = "", tak = "1230", type = "JB"),
            ev(16, cbNo = "9", se = "09:00", flag = "", tak = "10:00", type = "tr", side = "d"),
            ev(17, cbNo = "10", se = "0900", flag = "", tak = "1000", type = "FREE")
        )

        val expected = listOf(
            "ऐसा कोई cb no नही है।",
            "CHECK: Tak, Se se bada hona chahiye (raat 12 = 2400)",
            "CHECK: Se 2400 nahi ho sakta (0000 se 2359)",
            "केवल टाइम 4 digit में fill करे।",
            "ऐसा कोई events नही होता है।",
            "ऐसा कोई flag liist में नही है।",
            "ऐसा कोई flag liist में नही है।",
            "CHECK: F · कारण (Reason) list (D/T) me se chuno",
            "ऐसा कोई cb no नही है।",
            "केवल टाइम 4 digit में fill करे।",
            "ऐसा कोई events नही होता है।",
            "CHECK: A me jis feeder ko feed kiya wo likho, Jack Bus nahi",
            "CHECK: G me Jack Bus ka CB no. likho",
            "CHECK: Jack Bus ek time par ek hi feeder ko feed kare",
            "CHECK: Jack Bus ek time par ek hi feeder ko feed kare",
            "केवल टाइम 4 digit में fill करे।",
            "OK"
        )

        val results = validateEvents(input, feeders, config)
        assertEquals(expected.size, results.size)

        results.forEachIndexed { idx, res ->
            val actual = if (res.isValid) "OK" else res.checkMessage
            assertEquals("Row ${idx + 1} mismatch", expected[idx], actual)
        }
    }

    @Test
    fun blankRowIsEmptyAndNotCounted() {
        val config = DefaultConfig.create()
        val results = validateEvents(
            listOf(ev(1), ev(2, cbNo = "1", se = "0900", tak = "1000", type = "TR")),
            config.feeders,
            config
        )
        assertTrue(results[0].isEmpty)
        assertFalse(results[0].isValid)
        assertEquals("", results[0].checkMessage)
        assertTrue(results[1].isValid)
    }

    @Test
    fun flagTimeLikeWarningWhenUnrestrictedMode() {
        val base = DefaultConfig.create()
        val unrestrictedFlagConfig = base.copy(
            columnRules = base.columnRules.copy(
                flag = base.columnRules.flag.copy(
                    allowedMode = ColumnAllowedMode.ANY,
                    checkOutsideDropdown = false,
                    customErrorMsg = ""
                )
            )
        )
        val rows = listOf(
            ev(1, cbNo = "1", se = "0900", flag = "0930", tak = "1000", type = "TR"),
            ev(2, cbNo = "1", se = "1000", flag = "oc", tak = "1100", type = "TR")
        )
        val res = validateEvents(rows, unrestrictedFlagConfig.feeders, unrestrictedFlagConfig)
        assertEquals("CHECK: Flag me time nahi, oc/ef/86 jaisa likho", res[0].checkMessage)
        assertTrue(res[1].isValid)
    }

    @Test
    fun sameFeederTwoDifferentJackBusesOverlapError() {
        val base = DefaultConfig.create()
        val feedersWithTwoJb = base.feeders + com.example.core.model.FeederRow(
            id = "f-16",
            cbNo = "11",
            kv = "33",
            name = "Jack Bus 2",
            hideIn33kV = "N",
            isJackBus = "Y"
        )
        val rows = listOf(
            ev(1, cbNo = "5", se = "1000", tak = "1200", type = "JB", jackBusCb = "8"),
            ev(2, cbNo = "5", se = "1100", tak = "1300", type = "JB", jackBusCb = "11")
        )
        val res = validateEvents(rows, feedersWithTwoJb, base)
        assertEquals("CHECK: ye feeder ek time par ek hi Jack Bus se feed ho", res[0].checkMessage)
        assertEquals("CHECK: ye feeder ek time par ek hi Jack Bus se feed ho", res[1].checkMessage)
    }

    @Test
    fun timeAndIntervalHelpers() {
        assertEquals("0130", minutesToHHMM(90))
        assertEquals("2400", minutesToHHMM(1440))
        assertEquals("24", formatSupplyHoursDotMinutes(1440))
        assertEquals("0", formatSupplyHoursDotMinutes(0))
        assertEquals("22.30", formatSupplyHoursDotMinutes(1350))

        assertTrue(parseSeTime("0956").valid)
        assertTrue(parseSeTime("2400").is2400)
        assertFalse(parseSeTime("2401").valid)
        assertFalse(parseSeTime("1260").valid)

        val tak0000 = parseTakTime("0000")
        assertTrue(tak0000.valid && tak0000.minutes == 1440 && tak0000.hhmm == "2400")

        val merged = mergeIntervals(listOf(Interval(100, 200), Interval(200, 300), Interval(50, 120), Interval(400, 350)))
        assertEquals(listOf(Interval(50, 300)), merged)

        val sub = subtractIntervals(listOf(Interval(0, 600)), listOf(Interval(100, 200), Interval(500, 700)))
        assertEquals(listOf(Interval(0, 100), Interval(200, 500)), sub)

        assertTrue(compareCb("2", "10") < 0)
        assertTrue(compareCb("72", "781") < 0)
    }

    @Test
    fun checkColumnRuleDefaults() {
        val reqRule = ColumnRuleConfig(EventColumnKey.CB_NO, "CB", required = true, allowedMode = ColumnAllowedMode.ANY)
        assertEquals("CHECK: CB bharna zaroori hai", checkColumnRule("", reqRule, emptyList()))
        assertNull(checkColumnRule("1", reqRule, emptyList()))

        val minRule = ColumnRuleConfig(EventColumnKey.SE, "Se", required = false, allowedMode = ColumnAllowedMode.ANY, minLength = 4)
        assertEquals("CHECK: Se kam se kam 4 akshar ka ho", checkColumnRule("12", minRule, emptyList()))

        val listRule = ColumnRuleConfig(EventColumnKey.FLAG, "Flag", required = false, allowedMode = ColumnAllowedMode.ANY, checkOutsideDropdown = true)
        assertEquals(
            "CHECK: Flag list (a/b/c/d/e/f...) me se chuno",
            checkColumnRule("z", listRule, listOf("a", "b", "c", "d", "e", "f", "g"))
        )
    }
}
