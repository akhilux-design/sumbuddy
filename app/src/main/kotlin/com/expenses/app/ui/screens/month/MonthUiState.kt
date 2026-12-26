package com.expenses.app.ui.screens.month

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.Expense
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.ui.screens.activity.ActivityDay
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.stats.StatsMath
import java.time.YearMonth

/**
 * Everything Month view shows (v0.3.3 00-month-view): the month card with what was spent in one month, the spending per
 * category, and the month's payments by day.
 *
 * @param month the month shown; the month card reads "November 2026".
 * @param spentMinor what the person spent in [month], in paise (the month rule: added debits, their share).
 * @param categories the spending per category, largest first. Empty when nothing was spent.
 * @param days the month's added payments, debits and credits, newest day first.
 * @param canGoPrevious false at the first month with data (the earlier of the first added expense and the tracking
 * start) and before it: Previous is a flat ring.
 * @param canGoNext false for the current month: there is no later month to show yet, and Next is a flat ring.
 * @param hint the line under the month's name: "This month", "Last month" or none.
 * @param notCounted the payments that are not spending (Card bill), per category, largest first; listed under "Not
 * counted in spending" with no percent (v0.3.3 31). Empty when there are none.
 * @param lent the month's payments marked as lent, as one line "Lent · 2 payments · ₹7,500 · Not counted" under "Not
 * counted in spending" (design/spec/screens/02-everyday 275); null when there are none.
 * @param currency 1.0.0: the open currency the month is counted in (an ISO 4217 code); another than rupees shows its
 * Tag under the title (plan-1.0.md 2.7). Each row of [days] keeps its own.
 * @param paidBack 1.0.0 part E2 (S12, spec-E.md E 127): the month's payments marked as paying back money
 * borrowed, as one line "Paid back · 2 payments · ₹4,500 · Not counted" after [lent]; null when there are none.
 * @param moved 1.0.0 part G5 (spec-G.md b9, design G 226): the month's payments marked as moved to
 * another currency, as one line "Moved to other currencies · 1 payment · ₹40,000 · Not counted" after [paidBack]; null
 * when there are none.
 * @param income 1.0.0 part I (spec-I.md b12, design I 279 to I 282): what counts as income in [month]
 * and [currency], per income category, largest first: the INCOME section, and added up the month card's Income line. Empty
 * when nothing does: the line reads "₹0" and the section says so. Never spending.
 */
@Immutable
data class MonthUiState(
    val month: YearMonth,
    val spentMinor: Long,
    val categories: List<MonthCategory>,
    val days: List<ActivityDay>,
    val canGoPrevious: Boolean,
    val canGoNext: Boolean,
    val hint: MonthHint,
    val notCounted: List<MonthCategory> = emptyList(),
    val lent: MonthLent? = null,
    val currency: String = Expense.INR,
    val paidBack: MonthLent? = null,
    val moved: MonthLent? = null,
    val income: List<MonthIncome> = emptyList(),
) {
    /**
     * How many expenses make up [spentMinor] (the month card's "42 expenses"): those of [categories], so card bill
     * payments and money in are not counted.
     */
    val count: Int get() = categories.sumOf { it.count }

    /** 1.0.0 part I: the month card's Income line, always what the INCOME section adds up to, in minor units of [currency]. */
    val incomeMinor: Long get() = income.sumOf { it.totalMinor }
}

/**
 * One category row: "Food · 14 expenses · ₹4,260 · 23%".
 *
 * @param category the category.
 * @param count how many counted expenses it has.
 * @param totalMinor what they add up to, in paise.
 * @param percent its share of the month's spending, rounded to a whole percent; 0 for a category that is not spending.
 * @param custom the person's own category these are in ("Pets", v0.3.3 31), ranked with the others; null for the
 * built-in [category] (Other for one of the person's own).
 */
@Immutable
data class MonthCategory(
    val category: Category,
    val count: Int,
    val totalMinor: Long,
    val percent: Int,
    val custom: CustomCategory? = null,
)

/**
 * What a month was spent on as its category rows, with the percentages Statistics shows for it one tap away
 * ([StatsMath.percentages]): they add up to 100.
 */
internal fun List<CategoryTotal>.toMonthCategories(): List<MonthCategory> {
    val percents = StatsMath.percentages(map { it.totalMinor })
    return mapIndexed { i, total -> MonthCategory(total.category, total.count, total.totalMinor, percents[i], total.custom) }
}

/**
 * The month's payments marked as lent (design/spec/screens/02-everyday 275), or (1.0.0, E 127) as paying back money
 * borrowed: never counted, listed on one line.
 *
 * @param count how many.
 * @param totalMinor what they add up to, in paise.
 */
@Immutable
data class MonthLent(val count: Int, val totalMinor: Long)

/**
 * 1.0.0 part I (design/spec/README.md I 280): one row of the INCOME section: "Salary · 1 payment · +₹85,000".
 *
 * @param category the income category.
 * @param count how many payments count in it.
 * @param totalMinor what they add up to, in the month's currency's minor units.
 */
@Immutable
data class MonthIncome(val category: Category, val count: Int, val totalMinor: Long)

/** Everything the person can tap on Month view. */
sealed interface MonthEvent {
    /** The back button. */
    data object Back : MonthEvent

    /** Previous on the month card: show the month before. Only offered after the first month with data. */
    data object PreviousMonth : MonthEvent

    /** Next on the month card: show the month after. Only offered before the current month. */
    data object NextMonth : MonthEvent

    /**
     * A payment row.
     *
     * @param id what the row stands for.
     */
    data class ItemClicked(val id: ActivityItemId) : MonthEvent

    /** "Statistics" in the top bar: open Statistics for the person on the month shown (v0.3.3 00). */
    data object OpenStatistics : MonthEvent

    /** 1.0.0 part I: "+ Add income" under INCOME: Add expense on Income, on a day of the month shown ([incomeDayIn]). */
    data object AddIncome : MonthEvent
}
