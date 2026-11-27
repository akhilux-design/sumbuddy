package com.expenses.app.ui.screens.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// How Statistics writes days and ranges, in the phone's language.

/** Date patterns, made once per locale. */
internal class StatsDates(locale: Locale) {
    /** "1". */
    val day: DateTimeFormatter = DateTimeFormatter.ofPattern("d", locale)

    /** "1 Nov". */
    val dayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", locale)

    /** "1 Nov 2026". */
    val full: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", locale)

    /** "Sun 1 Nov". */
    val weekday: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", locale)

    /** "October". */
    val month: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", locale)

    /** "October 2025". */
    val monthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)

    /** "O", one letter a month under the bars. */
    val monthLetter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMMM", locale)

    /** "Oct 25", under the bars of a range longer than a year. */
    val shortMonthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yy", locale)
}

/** [StatsDates] for the phone's language. */
@Composable
internal fun rememberStatsDates(): StatsDates {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { StatsDates(locale) }
}

/**
 * The days [from] to [to] as words ("1 to 27 Nov 2026", "10 Oct to 24 Nov 2026", "10 Dec 2025 to 24 Jan 2026"; one day
 * "24 Nov 2026"): the empty state's body and the one-category line.
 */
@Composable
internal fun datesText(from: LocalDate, to: LocalDate): String {
    val dates = rememberStatsDates()
    return when {
        from == to -> to.format(dates.full)
        from.year == to.year && from.month == to.month ->
            stringResource(R.string.stats_dates, from.format(dates.day), to.format(dates.full))
        from.year == to.year -> stringResource(R.string.stats_dates, from.format(dates.dayMonth), to.format(dates.full))
        else -> stringResource(R.string.stats_dates, from.format(dates.full), to.format(dates.full))
    }
}

/**
 * The Custom chip once dates are chosen (v0.3.3 50): "10 – 24 Nov", "10 Oct – 24 Nov", with the year when it is not
 * [today]'s ("1 – 30 Sep 2025"); one day is "24 Nov".
 */
@Composable
internal fun customChipText(from: LocalDate, to: LocalDate, today: LocalDate): String {
    val dates = rememberStatsDates()
    val end = if (to.year == today.year && from.year == today.year) dates.dayMonth else dates.full
    return when {
        from == to -> to.format(end)
        from.year == to.year && from.month == to.month -> stringResource(R.string.stats_custom_range, from.format(dates.day), to.format(end))
        from.year == to.year -> stringResource(R.string.stats_custom_range, from.format(dates.dayMonth), to.format(end))
        else -> stringResource(R.string.stats_custom_range, from.format(dates.full), to.format(dates.full))
    }
}

/** A day in a row's second line: "1 Nov", with the year when it is not [today]'s. */
@Composable
internal fun rowDate(date: LocalDate, today: LocalDate): String {
    val dates = rememberStatsDates()
    return date.format(if (date.year == today.year) dates.dayMonth else dates.full)
}
