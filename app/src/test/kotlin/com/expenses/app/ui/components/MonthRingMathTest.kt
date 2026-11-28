package com.expenses.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shape of the month ring on Home's spent card (v0.3.3 91 to 93). */
class MonthRingMathTest {
    private val gap = MonthRingMath.GAP_DEGREES

    @Test fun nothingSpentIsNoRing() {
        assertTrue(MonthRingMath.arcs(emptyList()).isEmpty())
        assertTrue(MonthRingMath.arcs(listOf(0, -500)).isEmpty())
    }

    @Test fun oneCategoryIsAWholeRingWithNoGap() {
        assertEquals(listOf(MonthRingArc(0f, 360f)), MonthRingMath.arcs(listOf(45_000)))
        assertEquals(listOf(MonthRingArc(0f, 360f)), MonthRingMath.arcs(listOf(0, 45_000)))
    }

    @Test fun partsAreLargestFirstAndLeaveOutNothingSpent() {
        assertEquals(listOf(300L, 200L, 100L), MonthRingMath.parts(listOf(100, 0, 300, -50, 200)))
    }

    @Test fun moreThanFiveCategoriesKeepTheFourLargestAndTheRestTogether() {
        assertEquals(
            listOf(900L, 800L, 700L, 600L, 500L + 400L + 300L),
            MonthRingMath.parts(listOf(300, 900, 400, 800, 500, 700, 600)),
        )
        // Exactly five stay five.
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), MonthRingMath.parts(listOf(1, 2, 3, 4, 5)))
    }

    @Test fun theDesignsRingStartsAtTwelveAndCutsAtEachShare() {
        // v0.3.3 91: ₹18,240 at 44, 23, 17, 10 and 6 percent.
        val arcs = MonthRingMath.arcs(listOf(802_600, 419_500, 310_100, 182_400, 109_400))
        assertEquals(5, arcs.size)
        val bounds = listOf(0f, 158.4f, 241.2f, 302.4f, 338.4f, 360f)
        arcs.forEachIndexed { i, arc ->
            assertEquals(bounds[i] + gap / 2, arc.startDegrees, 0.01f)
            assertEquals(bounds[i + 1] - bounds[i] - gap, arc.sweepDegrees, 0.01f)
        }
    }

    @Test fun slicesAndGapsFillTheCircle() {
        val arcs = MonthRingMath.arcs(listOf(2_400_000, 984_000, 465_300, 253_800, 126_900, 50_000, 7_000))
        assertEquals(5, arcs.size)
        assertEquals(360f, arcs.sumOf { (it.sweepDegrees + gap).toDouble() }.toFloat(), 0.01f)
        // Each starts half a gap after the one before ends.
        arcs.zipWithNext { a, b -> assertEquals(a.startDegrees + a.sweepDegrees + gap, b.startDegrees, 0.01f) }
    }

    @Test fun aTinyCategoryStillShowsAsASlice() {
        // ₹10 next to ₹10,000: its share (0.36 degrees) is smaller than the gap.
        val arcs = MonthRingMath.arcs(listOf(1_000_000, 1_000))
        assertEquals(2, arcs.size)
        assertEquals(MonthRingMath.MIN_SWEEP_DEGREES, arcs[1].sweepDegrees, 0.01f)
        assertEquals(360f - 2 * gap - MonthRingMath.MIN_SWEEP_DEGREES, arcs[0].sweepDegrees, 0.01f)
        assertTrue(arcs.all { it.sweepDegrees > 0f })
    }

    @Test fun severalTinyCategoriesAllShow() {
        val arcs = MonthRingMath.arcs(listOf(10_000_000, 900, 800, 700, 600))
        assertEquals(5, arcs.size)
        arcs.drop(1).forEach { assertEquals(MonthRingMath.MIN_SWEEP_DEGREES, it.sweepDegrees, 0.01f) }
        assertEquals(360f, arcs.sumOf { (it.sweepDegrees + gap).toDouble() }.toFloat(), 0.01f)
    }
}
