package com.expenses.app.ui.screens.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * How long each bar of the Time view is (v0.3.3 Bar Chart, Buckets=Days, Weeks, Months), picked from the length of the
 * range ([StatsMath.bucketSizeOf]) so there are about 4 to 31 bars.
 */
enum class BucketSize {
    /** One bar a day: ranges of up to 31 days. */
    DAY,

    /** One bar a week, Monday to Sunday: ranges of up to about 4 months ([StatsMath.MAX_WEEK_RANGE_DAYS]). */
    WEEK,

    /** One bar a calendar month: longer ranges. */
    MONTH,
}

/**
 * One bar of the Time view: the days from [start] to [end] (both included; the first and last bars are cut to the
 * range) and what was spent in them.
 *
 * @param start the first day of the bar.
 * @param end the last day of the bar.
 * @param totalMinor what was spent in it, in paise; 0 for a day, week or month with nothing.
 */
data class StatsBucket(val start: LocalDate, val end: LocalDate, val totalMinor: Long)

/**
 * The arithmetic of Statistics (v0.3.3 item 9, `docs/product.md` "Statistics"), with no Android types so JVM tests
 * cover it. Money is Long paise; days are India days. Averages and percentages are for display only and are rounded at
 * the end, never added up again.
 */
object StatsMath {
    /** The longest range drawn with a bar a day. */
    const val MAX_DAY_RANGE_DAYS: Long = 31

    /** The longest range drawn with a bar a week ("up to about 4 months": four months of 31 days). */
    const val MAX_WEEK_RANGE_DAYS: Long = 124

    /** The days a week bar's average stands for. */
    private const val DAYS_A_WEEK = 7L

    /** The days a month bar's average stands for. */
    private const val DAYS_A_MONTH = 30L

    private const val PAISE_IN_A_RUPEE = 100L
    private const val PERCENT = 100

    /** How many days [from] to [to] holds, both included; 0 when [to] is before [from]. */
    fun daysIn(from: LocalDate, to: LocalDate): Long = (ChronoUnit.DAYS.between(from, to) + 1).coerceAtLeast(0)

    /** The bar size for the range [from] to [to]: days up to 31 days, weeks up to about 4 months, months beyond. */
    fun bucketSizeOf(from: LocalDate, to: LocalDate): BucketSize {
        val days = daysIn(from, to)
        return when {
            days <= MAX_DAY_RANGE_DAYS -> BucketSize.DAY
            days <= MAX_WEEK_RANGE_DAYS -> BucketSize.WEEK
            else -> BucketSize.MONTH
        }
    }

    /**
     * The bars of the range [from] to [to] in [size], oldest first, each with what [amounts] add up to in it. Every day
     * of the range is in exactly one bar, so the bars add up to what [amounts] hold inside the range; amounts dated
     * outside it are left out. Bars with nothing are kept at 0. Weeks start on Monday; the first and last week and month
     * are cut to the range.
     *
     * @param amounts each amount with its day, in any order.
     */
    fun buckets(from: LocalDate, to: LocalDate, size: BucketSize, amounts: List<Pair<LocalDate, Long>>): List<StatsBucket> {
        if (to < from) return emptyList()
        val starts = ArrayList<LocalDate>()
        var start = from
        while (start <= to) {
            starts.add(start)
            start = nextStart(start, size)
        }
        val totals = LongArray(starts.size)
        for ((day, amount) in amounts) {
            if (day < from || day > to) continue
            // The bars are in order: the last start on or before the day is its bar.
            var index = starts.binarySearch(day)
            if (index < 0) index = -index - 2
            totals[index] += amount
        }
        return starts.mapIndexed { i, first ->
            val last = if (i + 1 < starts.size) starts[i + 1].minusDays(1) else to
            StatsBucket(first, last, totals[i])
        }
    }

    /** The first day of the bar after the one that holds [day]. */
    private fun nextStart(day: LocalDate, size: BucketSize): LocalDate = when (size) {
        BucketSize.DAY -> day.plusDays(1)
        BucketSize.WEEK -> day.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        BucketSize.MONTH -> YearMonth.from(day).plusMonths(1).atDay(1)
    }

    /**
     * Whole percentages of [values] that add up to exactly 100 (largest remainder): each value gets the whole part of
     * its share, and the points left go to the largest remainders, ties to the earlier value. All 0 when the values add
     * up to 0 or less.
     */
    fun percentages(values: List<Long>): List<Int> {
        val total = values.sumOf { it.coerceAtLeast(0) }
        if (total <= 0) return values.map { 0 }
        val whole = IntArray(values.size)
        val remainders = LongArray(values.size)
        for ((i, value) in values.withIndex()) {
            val scaled = value.coerceAtLeast(0) * PERCENT
            whole[i] = (scaled / total).toInt()
            remainders[i] = scaled % total
        }
        var left = PERCENT - whole.sum()
        val order = values.indices.sortedWith(compareByDescending<Int> { remainders[it] }.thenBy { it })
        for (i in order) {
            if (left <= 0) break
            whole[i] += 1
            left -= 1
        }
        return whole.toList()
    }

    /**
     * The days "A day" divides by: from the later of [from] and [countFrom] (the tracking start, for the person's own
     * expenses; null for none) to the earlier of [to] and [today], both included. Days in the future and days before
     * tracking started have no data, and dividing by them would understate the average. A range wholly before
     * [countFrom] counts from [from] (the expenses in it were added by hand); at least 1.
     */
    fun countedDays(from: LocalDate, to: LocalDate, countFrom: LocalDate?, today: LocalDate): Long {
        val last = minOf(to, today)
        val first = maxOf(from, countFrom ?: from).takeIf { it <= last } ?: from
        return daysIn(first, last).coerceAtLeast(1)
    }

    /**
     * [totalMinor] spread over [days] days, rounded half up to whole rupees ("A day ₹676"); 1.0.0 (spec-G.md b2): to
     * whole units of the currency, which has [minorPerMajor] minor units in one ("A day $26", "A day JP¥1,250").
     */
    fun perDay(totalMinor: Long, days: Long, minorPerMajor: Long = PAISE_IN_A_RUPEE): Long = perDays(totalMinor, days, 1, minorPerMajor)

    /**
     * The average a bar of [size] stands for, for the dashed line and its legend: [totalMinor] over [days] days times the
     * days of one bar (1, 7 or 30), rounded half up to whole rupees ("Average ₹4,504 a week"), or whole units of a
     * currency with [minorPerMajor] minor units in one.
     */
    fun perBucket(totalMinor: Long, days: Long, size: BucketSize, minorPerMajor: Long = PAISE_IN_A_RUPEE): Long = perDays(
        totalMinor,
        days,
        when (size) {
            BucketSize.DAY -> 1
            BucketSize.WEEK -> DAYS_A_WEEK
            BucketSize.MONTH -> DAYS_A_MONTH
        },
        minorPerMajor,
    )

    private fun perDays(totalMinor: Long, days: Long, daysEach: Long, minorPerMajor: Long): Long {
        if (days <= 0 || totalMinor <= 0) return 0
        val unit = days * minorPerMajor
        val scaled = totalMinor * daysEach
        return (scaled + unit / 2) / unit * minorPerMajor
    }

    /** The bar chosen when the Time view opens: the tallest, the latest of equals; -1 when every bar is 0. */
    fun tallest(buckets: List<StatsBucket>): Int {
        var best = -1
        for ((i, bucket) in buckets.withIndex()) {
            if (bucket.totalMinor > 0 && (best < 0 || bucket.totalMinor >= buckets[best].totalMinor)) best = i
        }
        return best
    }

    /** The bars whose day is written under the chart: the first, the middle and the last (each once). */
    fun axisLabelIndices(count: Int): List<Int> = if (count <= 0) emptyList() else listOf(0, (count - 1) / 2, count - 1).distinct()
}
