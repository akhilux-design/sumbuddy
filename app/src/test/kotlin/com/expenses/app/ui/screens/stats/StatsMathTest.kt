package com.expenses.app.ui.screens.stats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** The arithmetic of Statistics (v0.3.3 item 9): bars, percentages and "A day". */
class StatsMathTest {
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    @Test fun barsAreDaysUpTo31DaysWeeksUpToAbout4MonthsAndMonthsBeyond() {
        assertEquals(BucketSize.DAY, StatsMath.bucketSizeOf(nov(1), nov(1)))
        assertEquals(BucketSize.DAY, StatsMath.bucketSizeOf(nov(1), nov(30)))
        assertEquals(BucketSize.DAY, StatsMath.bucketSizeOf(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        assertEquals(BucketSize.WEEK, StatsMath.bucketSizeOf(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1)))
        // Last 3 months on the 27th: 88 days.
        assertEquals(BucketSize.WEEK, StatsMath.bucketSizeOf(LocalDate.of(2026, 9, 1), nov(27)))
        assertEquals(BucketSize.WEEK, StatsMath.bucketSizeOf(LocalDate.of(2026, 8, 1), nov(30)))
        assertEquals(BucketSize.WEEK, StatsMath.bucketSizeOf(LocalDate.of(2026, 7, 30), nov(30)))
        assertEquals(BucketSize.MONTH, StatsMath.bucketSizeOf(LocalDate.of(2026, 7, 29), nov(30)))
        assertEquals(BucketSize.MONTH, StatsMath.bucketSizeOf(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
    }

    @Test fun dayBarsCoverEveryDayWithZerosAndLeaveOutAmountsOutsideTheRange() {
        val bars = StatsMath.buckets(
            nov(1), nov(30), BucketSize.DAY,
            listOf(nov(1) to 100L, nov(1) to 50L, nov(30) to 7L, LocalDate.of(2026, 10, 31) to 999L, LocalDate.of(2026, 12, 1) to 999L),
        )
        assertEquals(30, bars.size)
        assertEquals(150L, bars.first().totalMinor)
        assertEquals(7L, bars.last().totalMinor)
        assertEquals(157L, bars.sumOf { it.totalMinor })
        assertEquals(0L, bars[1].totalMinor)
        bars.forEachIndexed { i, bar ->
            assertEquals(nov(i + 1), bar.start)
            assertEquals(nov(i + 1), bar.end)
        }
    }

    @Test fun weeksStartOnMondayAndTheFirstAndLastAreCutToTheRange() {
        // 1 Sep 2026 is a Tuesday; the 27th of November a Friday (47: thirteen weeks, "1 Sep", "12 Oct", "23 Nov").
        val bars = StatsMath.buckets(
            LocalDate.of(2026, 9, 1), nov(27), BucketSize.WEEK,
            listOf(LocalDate.of(2026, 9, 6) to 1L, LocalDate.of(2026, 9, 7) to 2L, LocalDate.of(2026, 11, 1) to 4L, nov(27) to 8L),
        )
        assertEquals(13, bars.size)
        assertEquals(LocalDate.of(2026, 9, 1), bars.first().start)
        assertEquals(LocalDate.of(2026, 9, 6), bars.first().end)
        assertEquals(1L, bars[0].totalMinor)
        assertEquals(LocalDate.of(2026, 9, 7), bars[1].start)
        assertEquals(2L, bars[1].totalMinor)
        // The week of 26 Oct holds 1 Nov, a Sunday.
        val week = bars.first { it.start == LocalDate.of(2026, 10, 26) }
        assertEquals(LocalDate.of(2026, 11, 1), week.end)
        assertEquals(4L, week.totalMinor)
        assertEquals(nov(23), bars.last().start)
        assertEquals(nov(27), bars.last().end)
        assertEquals(8L, bars.last().totalMinor)
        assertEquals(listOf(0, 6, 12), StatsMath.axisLabelIndices(bars.size))
        assertEquals(LocalDate.of(2026, 10, 12), bars[6].start)
    }

    @Test fun monthsAcrossAYearAreCalendarMonthsCutToTheRange() {
        val bars = StatsMath.buckets(
            LocalDate.of(2025, 11, 15), LocalDate.of(2026, 2, 10), BucketSize.MONTH,
            listOf(LocalDate.of(2025, 12, 31) to 5L, LocalDate.of(2026, 1, 1) to 6L, LocalDate.of(2026, 2, 10) to 7L),
        )
        assertEquals(listOf(LocalDate.of(2025, 11, 15), LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1)), bars.map { it.start })
        assertEquals(listOf(LocalDate.of(2025, 11, 30), LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 10)), bars.map { it.end })
        assertEquals(listOf(0L, 5L, 6L, 7L), bars.map { it.totalMinor })
        // This year: twelve bars, January to December.
        assertEquals(12, StatsMath.buckets(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), BucketSize.MONTH, emptyList()).size)
    }

    @Test fun percentagesAddUpTo100ByLargestRemainder() {
        // Rounded one by one these are 33, 33, 33 (99): the largest remainder takes the point left, ties to the first.
        assertEquals(listOf(34, 33, 33), StatsMath.percentages(listOf(1L, 1L, 1L)))
        // 66.67 and 33.33: 67 and 33.
        assertEquals(listOf(67, 33), StatsMath.percentages(listOf(100_000L, 50_000L)))
        // Rounded one by one: 13, 13, 13, 13, 13, 13, 13, 13 = 104; here exactly 100.
        val eight = StatsMath.percentages(List(8) { 1L })
        assertEquals(100, eight.sum())
        assertEquals(listOf(13, 13, 13, 13, 12, 12, 12, 12), eight)
        // The design's month: 44, 23, 17, 10, 6.
        assertEquals(listOf(44, 23, 17, 10, 6), StatsMath.percentages(listOf(800_000L, 426_000L, 312_000L, 186_000L, 100_000L)))
        // A tiny part is 0, never pushed over the others; nothing at all is all 0.
        assertEquals(listOf(100, 0), StatsMath.percentages(listOf(1_000_000L, 1L)))
        assertEquals(listOf(0, 0), StatsMath.percentages(listOf(0L, 0L)))
        assertEquals(emptyList<Int>(), StatsMath.percentages(emptyList()))
        for (values in listOf(listOf(7L, 11L, 13L, 17L, 19L, 23L), listOf(999L, 1L, 1L), listOf(3L, 3L, 3L, 3L, 3L, 3L, 3L))) {
            assertEquals(100, StatsMath.percentages(values).sum())
        }
    }

    @Test fun aDayCountsFromTheLaterOfRangeStartAndTrackingStartToTheEarlierOfRangeEndAndToday() {
        // This month on the 27th: 27 days, not 30.
        assertEquals(27L, StatsMath.countedDays(nov(1), nov(30), countFrom = null, today = nov(27)))
        // Tracking started on the 10th: 18 days.
        assertEquals(18L, StatsMath.countedDays(nov(1), nov(30), countFrom = nov(10), today = nov(27)))
        // Tracking started before the range: the range start.
        assertEquals(27L, StatsMath.countedDays(nov(1), nov(30), countFrom = LocalDate.of(2026, 9, 1), today = nov(27)))
        // A past range ends on its own last day.
        assertEquals(31L, StatsMath.countedDays(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), null, nov(27)))
        // A range wholly before tracking started (expenses added by hand) counts from its own start.
        assertEquals(31L, StatsMath.countedDays(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), nov(10), nov(27)))
        // At least one day.
        assertEquals(1L, StatsMath.countedDays(nov(28), nov(30), null, nov(27)))
    }

    @Test fun averagesAreRoundedHalfUpToWholeRupees() {
        // ₹18,240 over 27 days is ₹675.56: ₹676 (40).
        assertEquals(67_600L, StatsMath.perDay(1_824_000, 27))
        // ₹4,282 over 15 days is ₹285.47: ₹285 (50).
        assertEquals(28_500L, StatsMath.perDay(428_200, 15))
        // ₹56,620 over 88 days: ₹643 a day, ₹4,504 a week (47, from the exact average, not 643 x 7).
        assertEquals(64_300L, StatsMath.perDay(5_662_000, 88))
        assertEquals(450_400L, StatsMath.perBucket(5_662_000, 88, BucketSize.WEEK))
        assertEquals(67_600L, StatsMath.perBucket(1_824_000, 27, BucketSize.DAY))
        assertEquals(30 * 10_000L, StatsMath.perBucket(300_000, 30, BucketSize.MONTH))
        // Exactly half a rupee goes up.
        assertEquals(100L, StatsMath.perDay(50, 1))
        assertEquals(0L, StatsMath.perDay(49, 1))
        assertEquals(0L, StatsMath.perDay(0, 27))
    }

    @Test fun averagesAreRoundedToWholeUnitsOfTheirCurrency() {
        // 1.0.0 (spec-G.md b2): $412.50 over 27 days is $15.28: $15, in cents.
        assertEquals(1_500L, StatsMath.perDay(41_250, 27, minorPerMajor = 100))
        // Yen have no smaller unit: ¥4,500 over 4 days is ¥1,125, not rounded to hundreds.
        assertEquals(1_125L, StatsMath.perDay(4_500, 4, minorPerMajor = 1))
        // Kuwaiti dinars round to whole dinars (1,000 fils): KWD 7.5 over 3 days is KWD 2.5, so KWD 3.
        assertEquals(3_000L, StatsMath.perDay(7_500, 3, minorPerMajor = 1_000))
        assertEquals(7_000L, StatsMath.perBucket(3_000, 3, BucketSize.WEEK, minorPerMajor = 1_000))
    }

    @Test fun theTallestBarIsChosenTheLatestOfEquals() {
        val bars = listOf(
            StatsBucket(nov(1), nov(1), 5),
            StatsBucket(nov(2), nov(2), 9),
            StatsBucket(nov(3), nov(3), 9),
            StatsBucket(nov(4), nov(4), 0),
        )
        assertEquals(2, StatsMath.tallest(bars))
        assertEquals(-1, StatsMath.tallest(listOf(StatsBucket(nov(1), nov(1), 0))))
        assertEquals(listOf(0), StatsMath.axisLabelIndices(1))
        assertEquals(listOf(0, 1), StatsMath.axisLabelIndices(2))
        assertEquals(listOf(0, 14, 29), StatsMath.axisLabelIndices(30))
    }

    @Test fun rangesFollowTheirPresetAndAnOlderMonthOpensAsItsOwnDates() {
        val today = nov(27)
        assertEquals(StatsRange(StatsPreset.THIS_MONTH, nov(1), nov(30)), StatsRange.of(StatsPreset.THIS_MONTH, today))
        assertEquals(
            StatsRange(StatsPreset.LAST_MONTH, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
            StatsRange.of(StatsPreset.LAST_MONTH, today),
        )
        assertEquals(StatsRange(StatsPreset.LAST_3_MONTHS, LocalDate.of(2026, 9, 1), today), StatsRange.of(StatsPreset.LAST_3_MONTHS, today))
        assertEquals(
            StatsRange(StatsPreset.THIS_YEAR, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
            StatsRange.of(StatsPreset.THIS_YEAR, today),
        )
        assertEquals(StatsPreset.THIS_MONTH, StatsRange.forMonth(java.time.YearMonth.of(2026, 11), today).preset)
        assertEquals(StatsPreset.LAST_MONTH, StatsRange.forMonth(java.time.YearMonth.of(2026, 10), today).preset)
        assertEquals(
            StatsRange(StatsPreset.CUSTOM, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30)),
            StatsRange.forMonth(java.time.YearMonth.of(2026, 9), today),
        )
        // January opens Last month in a new year.
        assertEquals(StatsPreset.LAST_MONTH, StatsRange.forMonth(java.time.YearMonth.of(2026, 12), LocalDate.of(2027, 1, 3)).preset)
    }
}
