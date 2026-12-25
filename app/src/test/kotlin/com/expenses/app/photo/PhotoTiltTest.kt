package com.expenses.app.photo

import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** A bill in a photo held askew: its rows are read as they stand on the paper, not as they stand in the photo. */
class PhotoTiltTest {
    private suspend fun amountOf(lines: List<PhotoLine>): Long? =
        ReceiptRules.read(PhotoText(lines), LocalDate.of(2026, 11, 16)).amountMinor

    /** A restaurant's bill, 1,080 wide, turned by [turn] degrees; with [measured] the reader says so on each line. */
    private fun restaurant(turn: Double, measured: Boolean): List<PhotoLine> {
        val rows = listOf(
            "SPICE COURT" to null,
            "Paneer Tikka" to "320.00",
            "Butter Naan" to "140.00",
            "Lime Soda" to "100.00",
            "Sub Total" to "560.00",
            "CGST 2.5%" to "14.00",
            "SGST 2.5%" to "14.00",
            "Grand Total" to "588.00",
            "THANK YOU" to null,
        )
        val angle = turn.toFloat().takeIf { measured }
        return rows.flatMapIndexed { i, (label, amount) ->
            val top = 300.0 + i * 52
            listOfNotNull(
                turnedLine(label, 60.0, top, 60.0 + label.length * 20, top + 38, turn, angle),
                amount?.let { turnedLine(it, 1140.0 - it.length * 20, top, 1140.0, top + 38, turn, angle) },
            )
        }
    }

    /** At this turn "672.00" is level with the row below "TOTAL", and "152.00" with "TOTAL" itself. */
    @Test fun aReceiptTwoAndAHalfDegreesAskewFillsItsTotal() = runTest {
        val lines = listOf(
            PhotoLine("SRI LAKSHMI STORES", 49, 202, 455, 258),
            PhotoLine("Rice 10kg", 47, 258, 251, 305),
            PhotoLine("520.00", 991, 299, 1127, 343),
            PhotoLine("Dal 1kg", 44, 314, 203, 359),
            PhotoLine("152.00", 988, 355, 1125, 399),
            PhotoLine("TOTAL", 42, 370, 156, 413),
            PhotoLine("672.00", 986, 411, 1122, 455),
            PhotoLine("THANK YOU", 39, 426, 243, 473),
        )
        assertEquals(67_200L, amountOf(lines))
        assertEquals(67_200L, amountOf(lines.shuffled(kotlin.random.Random(1))))
    }

    @Test fun aBillTurnedEitherWayFillsItsTotal() = runTest {
        for (turn in listOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 6.0)) for (way in listOf(1, -1)) for (measured in listOf(true, false)) {
            assertEquals("turned ${turn * way}, measured $measured", 58_800L, amountOf(restaurant(turn * way, measured)))
        }
    }

    @Test fun aPhotoFarAskewIsReadWhenItsTurnWasMeasured() = runTest {
        for (turn in listOf(12.0, -20.0, 30.0, -35.0)) assertEquals("turned $turn", 58_800L, amountOf(restaurant(turn, measured = true)))
    }

    @Test fun theLinesStandStraightAfterwards() {
        for (line in PhotoTilt.straight(restaurant(3.0, measured = true)).filter { it.text.endsWith(".00") }) {
            assertTrue("${line.text}: ${line.height} high", abs(line.height - 38) <= 2)
        }
        val rows = PhotoTilt.straight(restaurant(3.0, measured = false)).filter { it.text == "Grand Total" || it.text == "588.00" }
        assertTrue(abs(rows[0].top - rows[1].top) <= 4)
    }

    @Test fun aStraightPhotoIsLeftAsItIs() {
        val lines = restaurant(0.0, measured = false)
        assertSame(lines, PhotoTilt.straight(lines))
        val measured = restaurant(0.0, measured = true)
        assertSame(measured, PhotoTilt.straight(measured))
    }

    /** One line the reader took for a slanted one (a logo, a stamp) does not turn the whole bill. */
    @Test fun oneSlantedLineTurnsNothing() = runTest {
        val lines = restaurant(0.0, measured = true) + PhotoLine("PAID", 500, 600, 700, 760, angle = -30f)
        assertEquals(58_800L, amountOf(lines))
        assertSame(lines, PhotoTilt.straight(lines))
    }

    @Test fun aPhotoWithNoLinesOrOneIsLeftAsItIs() {
        assertEquals(emptyList<PhotoLine>(), PhotoTilt.straight(emptyList()))
        val one = listOf(PhotoLine("Total 450.00", 10, 10, 400, 50))
        assertSame(one, PhotoTilt.straight(one))
    }
}
