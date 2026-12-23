package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.generateTextReport
import com.example.core.model.EventRow
import com.example.core.model.RegisterBlock
import com.example.core.model.Report33Row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsPhase2Test {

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

    private fun formatRegisterBlock(block: RegisterBlock): String {
        val sb = StringBuilder()
        sb.append(block.heading)
        if (block.note.isNotEmpty()) {
            sb.append('\n').append("NOTE: ").append(block.note)
        }
        for (row in block.rows) {
            val trip = row.trip?.let { "${it.se},${it.tak},${it.dur}" }.orEmpty()
            val bd = row.bd?.let { "${it.se},${it.tak},${it.dur},${it.flag}" }.orEmpty()
            val sd = row.sd?.let { "${it.se},${it.tak},${it.dur},${it.reason}" }.orEmpty()
            val ro = row.ro?.let { "${it.se},${it.tak},${it.dur},${it.type}" }.orEmpty()
            sb.append('\n')
                .append(listOf(row.cbDisplay, trip, bd, sd, ro, row.totalWithRo, row.totalWithoutRo, row.usefulSupply).joinToString(" | "))
        }
        return sb.toString()
    }

    private fun formatReport33(rows: List<Report33Row>): String =
        rows.joinToString("\n") { r ->
            listOf(r.substation, r.feederDisplay, r.scheduledSupply, r.actualSupply, r.reason, r.remarks)
                .joinToString(" | ")
        }

    @Test
    fun t1_basicTripBreakdownShutdown() {
        val config = DefaultConfig.create()
        val input = listOf(
            ev(1, "1", "0915", "oc", "1045", "TR", "D"),
            ev(2, "2", "1000", "ef", "1130", "BD", "T"),
            ev(3, "3", "2300", "86", "2400", "TRBD", "D"),
            ev(4, "4", "0000", "", "2400", "SD", "")
        )

        val out = evaluateWorkbook("R", input, config.feeders, config)
        assertTrue(out.validatedEvents.all { it.isValid })
        assertEquals(4, out.validCount)
        assertEquals(0, out.errorCount)

        val expectedRegister = """
            ► CB-1 Civil Line
            CB-1 | 0915,1045,0130 | ,,,oc |  |  | 0130 | 0130 | 2230
            ► CB-2 Ladies Park
            CB-2 |  | 1000,1130,0130,ef, t end |  |  | 0130 | 0130 | 2230
            ► CB-3 Shastrinagar
            CB-3 | 2300,-,- | 2300,2400,0100,86, d end |  |  | 0100 | 0100 | 2300
            ► CB-4 Jagritivihar
            CB-4 |  |  | 0000,2400,2400, |  | 2400 | 2400 | NIL
        """.trimIndent()
        assertEquals(expectedRegister, out.registerBlocks.joinToString("\n", transform = ::formatRegisterBlock))

        val expected33 = """
            Substation | Civil Line, (CB-1) | 24 | 22.30 | distribution | 0915 to 1045 trip
             | Ladies Park, (CB-2) | 24 | 22.30 | transmission | 1000 to 1130 b/d 't' end
             | Shastrinagar, (CB-3) | 24 | 23.00 | distribution | 2300 to 2400 trip and b/d 'd' end
             | Jagritivihar, (CB-4) | 24 | 0 | distribution | 0000 to 2400 s/d
             | University, (CB-5) | 24 | 24 |  | 
             | Rangoli, (CB-6) | 24 | 24 |  | 
             | Nauchandi, (CB-7) | 24 | 24 |  | 
             | Distric Hospital, (CB-9) | 24 | 24 |  | 
             | Medical College, (CB-10) | 24 | 24 |  | 
        """.trimIndent()
        assertEquals(expected33, formatReport33(out.report33Rows))

        val expectedText = """
            *Good morning sir,*
            *Supply report of 132 Kv s/s Medical College Meerut*
            *Date: 12/22/2026*
            Civil Line, (CB-1): 22.30 hrs
            0915 to 1045 trip

            Ladies Park, (CB-2): 22.30 hrs
            1000 to 1130 b/d 't' end

            Shastrinagar, (CB-3): 23.00 hrs
            2300 to 2400 trip and b/d 'd' end

            Jagritivihar, (CB-4): 0 hrs
            0000 to 2400 s/d

            University, (CB-5): 24 hrs


            Rangoli, (CB-6): 24 hrs


            Nauchandi, (CB-7): 24 hrs


            Distric Hospital, (CB-9): 24 hrs


            Medical College, (CB-10): 24 hrs
        """.trimIndent()
        val legacyTpl = config.textTemplate.copy(
            itemTemplate = config.textTemplate.itemTemplate.trimStart('\n'),
            footerTemplate = ""
        )
        assertEquals(expectedText, generateTextReport(legacyTpl, "12/22/2026", out.report33Rows))
    }

    @Test
    fun t2_sameTimeMergeRosterOverlap() {
        val base = DefaultConfig.create()
        val config = base.copy(
            dropdowns = base.dropdowns.copy(
                flag = base.dropdowns.flag + com.example.core.model.DropdownOptionItem("oc,ef", "Over Current,Earth Fault")
            )
        )
        val input = listOf(
            ev(1, "1", "0500", "oc", "0630", "TR", "D"),
            ev(2, "1", "0500", "ef", "0630", "BD", "D"),
            ev(3, "1", "0600", "", "0800", "RO", ""),
            ev(4, "1", "0900", "", "0930", "OP", ""),
            ev(5, "1", "1000", "", "1015", "FR", ""),
            ev(6, "1", "1400", "oc,ef", "1500", "TR", "T"),
            ev(7, "1", "1430", "", "1600", "SD", "D")
        )

        val out = evaluateWorkbook("R", input, config.feeders, config)
        assertTrue(out.validatedEvents.all { it.isValid })

        val expectedRegister = """
            ► CB-1 Civil Line
            CB-1 | 0500,0630,0130 | 0500,0630,0130,oc, ef, d end |  | 0600,0800,0200,RO | 0545 | 0330 | 1815
             |  |  |  | 0900,0930,0030,OP |  |  | 
             | 1400,1500,0100 | ,,,oc,ef | 1430,1600,0130,d end | 1000,1015,0015,FR |  |  | 
        """.trimIndent()
        assertEquals(expectedRegister, out.registerBlocks.joinToString("\n", transform = ::formatRegisterBlock))

        val expected33 = """
            Substation | Civil Line, (CB-1) | 24 | 18.15 | distribution/transmission | 0500 to 0630 trip and b/d 'd' end, 0600 to 0800 roster, 0900 to 0930 cb open, 1000 to 1015 free, 1400 to 1500 trip, 1430 to 1600 s/d 'd' end
             | Ladies Park, (CB-2) | 24 | 24 |  | 
             | Shastrinagar, (CB-3) | 24 | 24 |  | 
             | Jagritivihar, (CB-4) | 24 | 24 |  | 
             | University, (CB-5) | 24 | 24 |  | 
             | Rangoli, (CB-6) | 24 | 24 |  | 
             | Nauchandi, (CB-7) | 24 | 24 |  | 
             | Distric Hospital, (CB-9) | 24 | 24 |  | 
             | Medical College, (CB-10) | 24 | 24 |  | 
        """.trimIndent()
        assertEquals(expected33, formatReport33(out.report33Rows))

        val expectedText = """
            *Good morning sir,*
            *Supply report of 132 Kv s/s Medical College Meerut*
            *Date: 12/22/2026*
            Civil Line, (CB-1): 18.15 hrs
            0500 to 0630 trip and b/d 'd' end
            0600 to 0800 roster
            0900 to 0930 cb open
            1000 to 1015 free
            1400 to 1500 trip
            1430 to 1600 s/d 'd' end

            Ladies Park, (CB-2): 24 hrs


            Shastrinagar, (CB-3): 24 hrs


            Jagritivihar, (CB-4): 24 hrs


            University, (CB-5): 24 hrs


            Rangoli, (CB-6): 24 hrs


            Nauchandi, (CB-7): 24 hrs


            Distric Hospital, (CB-9): 24 hrs


            Medical College, (CB-10): 24 hrs
        """.trimIndent()
        val legacyTpl = config.textTemplate.copy(
            itemTemplate = config.textTemplate.itemTemplate.trimStart('\n'),
            footerTemplate = ""
        )
        assertEquals(expectedText, generateTextReport(legacyTpl, "12/22/2026", out.report33Rows))
    }

    @Test
    fun t3_jackBusFeeding() {
        val config = DefaultConfig.create()
        val input = listOf(
            ev(1, "5", "1000", "86", "1400", "BD", "D"),
            ev(2, "5", "1030", "", "1330", "JB", "", "8"),
            ev(3, "8", "1200", "oc", "1230", "TR", "D"),
            ev(4, "6", "1500", "", "2400", "JB", "", ""),
            ev(5, "6", "1600", "ef", "1700", "TR", "T")
        )

        val out = evaluateWorkbook("R", input, config.feeders, config)
        assertTrue(out.validatedEvents.all { it.isValid })

        val expectedRegister = """
            ► CB-5 University
            NOTE: fed from jack bus 1030 to 1330
            CB-5 |  | 1000,1400,0400,86, d end |  |  | 0400 | 0400 | 2000
            ► CB-6 Rangoli
            NOTE: at 1500hrs start feeding from jack bus
            CB-6 | 1600,1700,0100 | ,,,ef |  |  | 0100 | 0100 | 2300
            ► CB-8 Jack Bus
            NOTE: Jack Bus ne feed kiya: University (CB-5) fed 1030 to 1330, Rangoli (CB-6) start feeding from 1500hrs
            CB-8 | 1200,1230,0030 | ,,,oc |  |  | 0030 | 0030 | 1130
        """.trimIndent()
        assertEquals(expectedRegister, out.registerBlocks.joinToString("\n", transform = ::formatRegisterBlock))

        val expected33 = """
            Substation | Civil Line, (CB-1) | 24 | 24 |  | 
             | Ladies Park, (CB-2) | 24 | 24 |  | 
             | Shastrinagar, (CB-3) | 24 | 24 |  | 
             | Jagritivihar, (CB-4) | 24 | 24 |  | 
             | University, (CB-5) | 24 | 22.30 | distribution | 1000 to 1400 b/d 'd' end, 1200 to 1230 trip (fed from jack bus 1030 to 1330)
             | Rangoli, (CB-6) | 24 | 24 |  | (at 1500hrs start feeding from jack bus)
             | Nauchandi, (CB-7) | 24 | 24 |  | 
             | Distric Hospital, (CB-9) | 24 | 24 |  | 
             | Medical College, (CB-10) | 24 | 24 |  | 
        """.trimIndent()
        assertEquals(expected33, formatReport33(out.report33Rows))

        val expectedText = """
            *Good morning sir,*
            *Supply report of 132 Kv s/s Medical College Meerut*
            *Date: 12/22/2026*
            Civil Line, (CB-1): 24 hrs


            Ladies Park, (CB-2): 24 hrs


            Shastrinagar, (CB-3): 24 hrs


            Jagritivihar, (CB-4): 24 hrs


            University, (CB-5): 22.30 hrs
            1000 to 1400 b/d 'd' end
            1200 to 1230 trip (fed from jack bus 1030 to 1330)

            Rangoli, (CB-6): 24 hrs
            (at 1500hrs start feeding from jack bus)

            Nauchandi, (CB-7): 24 hrs


            Distric Hospital, (CB-9): 24 hrs


            Medical College, (CB-10): 24 hrs
        """.trimIndent()
        val legacyTpl = config.textTemplate.copy(
            itemTemplate = config.textTemplate.itemTemplate.trimStart('\n'),
            footerTemplate = ""
        )
        assertEquals(expectedText, generateTextReport(legacyTpl, "12/22/2026", out.report33Rows))
    }

    @Test
    fun t5_noEventsAndModeEPaused() {
        val config = DefaultConfig.create()
        val out = evaluateWorkbook("R", emptyList(), config.feeders, config)
        assertTrue(out.registerBlocks.isEmpty())

        val expected33 = """
            Civil Line, (CB-1) | 24 |  | 
            Ladies Park, (CB-2) | 24 |  | 
            Shastrinagar, (CB-3) | 24 |  | 
            Jagritivihar, (CB-4) | 24 |  | 
            University, (CB-5) | 24 |  | 
            Rangoli, (CB-6) | 24 |  | 
            Nauchandi, (CB-7) | 24 |  | 
            Distric Hospital, (CB-9) | 24 |  | 
            Medical College, (CB-10) | 24 |  | 
        """.trimIndent()
        val actual33 = out.report33Rows.joinToString("\n") {
            listOf(it.feederDisplay, it.actualSupply, it.reason, it.remarks).joinToString(" | ")
        }
        assertEquals(expected33, actual33)

        // Mode E must pause reports calculation
        val paused = evaluateWorkbook("E", listOf(ev(1, "1", "0900", "oc", "1000", "TR", "D")), config.feeders, config)
        assertEquals(1, paused.validCount)
        assertTrue(paused.registerBlocks.isEmpty())
        assertTrue(paused.report33Rows.isEmpty())
    }
}
