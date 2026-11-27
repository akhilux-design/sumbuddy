package com.expenses.app.ui.screens.month

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** The line under the month's name on the month card (v0.3.3 Month Card, property Hint). */
enum class MonthHint {
    /** The current month: "This month". */
    ThisMonth,

    /** The month before the current one: "Last month". */
    LastMonth,

    /** Any older month: no line. */
    None,
    ;

    companion object {
        /** The hint for [month] when the current month is [now]. */
        fun of(month: YearMonth, now: YearMonth): MonthHint = when (month) {
            now -> ThisMonth
            now.minusMonths(1) -> LastMonth
            else -> None
        }
    }
}

/**
 * The first month Previous reaches: the earliest of [starts] (the month of the first expense, the tracking start) that
 * is known, and never later than [now]. With none known it is [now]: there is nothing before it to show, so Previous is
 * a flat ring.
 */
fun firstMonthOf(now: YearMonth, vararg starts: YearMonth?): YearMonth = (starts.filterNotNull() + now).min()

/** The words of [hint], or null for [MonthHint.None]. Also Month view (Family)'s. */
@Composable
internal fun monthHintText(hint: MonthHint): String? = when (hint) {
    MonthHint.ThisMonth -> stringResource(R.string.month_this_month)
    MonthHint.LastMonth -> stringResource(R.string.month_last_month)
    MonthHint.None -> null
}

/** The month as the card writes it, for example "November 2026", in the phone's language. Also Month view (Family)'s. */
@Composable
internal fun monthName(month: YearMonth): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    return month.format(formatter)
}
