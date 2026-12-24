package com.expenses.app.preview.screens

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.PaidWith
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityContent
import com.expenses.app.ui.screens.activity.ActivityDate
import com.expenses.app.ui.screens.activity.ActivityDay
import com.expenses.app.ui.screens.activity.ActivityFilter
import com.expenses.app.ui.screens.activity.ActivityFound
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivitySamples
import com.expenses.app.ui.screens.activity.ActivityScreen
import com.expenses.app.ui.screens.activity.ActivitySearch
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.month.MonthLent
import com.expenses.app.ui.screens.month.MonthSamples
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.screens.month.MonthUiState
import com.expenses.app.ui.shell.MainScaffold

private fun activity(name: String, state: ActivityUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Activity, onSelect = {}) { padding -> ActivityScreen(state = state, contentPadding = padding) }
}

private fun activityInUsd(name: String, state: ActivityUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    InUsd {
        MainScaffold(active = MainTab.Activity, onSelect = {}) { padding -> ActivityScreen(state = state, contentPadding = padding) }
    }
}

private fun month(name: String, state: MonthUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) { MonthScreen(state = state) }

private fun monthInUsd(name: String, state: MonthUiState): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) { InUsd { MonthScreen(state = state) } }

/** [state] with [rows] listed first under TODAY. */
private fun withToday(state: ActivityUiState, vararg rows: ActivityItem): ActivityUiState {
    val content = state.content as ActivityContent.Days
    val today = content.days.first { it.date == ActivityDate.Today }
    return state.copy(content = content.copy(days = content.days.map { if (it === today) it.copy(items = rows.toList() + it.items) else it }))
}

/** I 275: E 126 with Mom's ₹2,000, typed today, first; the tiles unchanged. */
private val I275: ActivityUiState = withToday(LendSamples.activityGaveBack, ActivitySamples.incomeRow(IncomeSamples.momToday))

/** I 277: US dollars open before Harbor Labs' income: "$0", "No income in US dollars yet". */
private val I277: ActivityUiState =
    UsdActivity.copy(content = ActivityContent.Days(selectedFilter = ActivityFilter.Income, days = emptyList()))

/** E 127: the month with a card bill, money lent and money paid back, and Salary's ₹85,000. */
private val E127: MonthUiState = LendSamples.monthPaidBack.copy(income = MonthSamples.novemberSalary)

/** I 279, I 280: E 127's month with Mom's pocket money too: Income ₹87,000. */
private val I279: MonthUiState = LendSamples.monthPaidBack.copy(income = MonthSamples.novemberIncome)

/** I 282 (and G 210 at its top): November in US dollars, Harbor Labs' $1,200.00. */
private val I282: MonthUiState = UsdMonth.copy(
    income = MonthSamples.dollarIncome,
    days = listOf(
        ActivityDay(
            ActivityDate.Today,
            listOf(
                usdRow(1, "Starbucks", AppIcon.Food, 640, Category.FOOD, PaidWith.CARD),
                usdRow(2, "Whole Foods", AppIcon.Cart, 5_410, Category.GROCERIES, PaidWith.CARD),
            ),
        ),
    ),
)

/** Not drawn: an income that names nobody, titled with its category, among the rows of the Income chip. */
private val incomeWithoutPayer: ActivityUiState = withToday(
    ActivitySamples.incomeOn,
    ActivitySamples.incomeRow(IncomeSamples.momToday.copy(id = 820, category = Category.GIFT, paidWith = PaidWith.CASH, amountMinor = 50_000))
        .copy(title = null),
).copy(incomePaise = IncomeSamples.NOVEMBER_INCOME_AFTER_MOM_MINOR + 50_000)

/** Not drawn: "salary" with Income on, before anything counts: 74's empty state names the chip. */
private val incomeSearchNothing: ActivityUiState = ActivitySamples.incomeSearch.copy(
    content = ActivityContent.Days(selectedFilter = ActivityFilter.Income, days = emptyList()),
    search = ActivitySearch(query = "rent", found = ActivityFound(count = 0, countedPaise = 0, income = true)),
)

/**
 * Your month and Activity with income (1.0.0 part I4, step S24; build/keep/v1.0.0/spec-I.md b12), one entry per drawn state,
 * named after its design number: "activity-i275-activity-with-income-and-the-income-chip" to
 * "month-i282-your-month-in-us-dollars". I 280, I 281 and I 282 are drawn scrolled: scroll to INCOME to compare. The frames
 * of E and G this step changes, with their income: "month-e127-…" and "month-g226-…" (scroll to NOT COUNTED IN SPENDING),
 * "month-g210-…" (its top); E 126, G 206, G 208 and G 222 only gain the Income chip, so their own entries show them
 * ("lend-e126-…", "activity-g206-…", "activity-g208-…", "activity-g222-…").
 *
 * Not drawn (build/keep/v1.0.0/not-drawn.md, "Build S24"): "activity-i277-rupees" ("No income yet"),
 * "activity-i276-no-payer", "activity-i278-nothing-found", "month-i281-nothing-added" (INCOME under "Nothing added") and
 * "month-i280-income-in-the-days" (income rows under their days).
 */
val incomeMonthActivityPreviews: List<PreviewEntry> = listOf(
    activity("activity-i275-activity-with-income-and-the-income-chip", I275),
    // 1.0.0 part J (J 303): the same at Android's 130% text: on a 360 wide phone the bar shows icons alone.
    PreviewEntry(name = "activity-j303-activity-at-larger-text-icons-alone", fullScreen = true) {
        FontScale(1.3f) {
            MainScaffold(active = MainTab.Activity, onSelect = {}) { padding -> ActivityScreen(state = I275, contentPadding = padding) }
        }
    },
    activity("activity-i276-activity-income-on", ActivitySamples.incomeOn),
    activityInUsd("activity-i277-activity-income-on-nothing-yet", I277),
    activity("activity-i278-activity-search-salary", ActivitySamples.incomeSearch),
    month("month-i279-your-month-spent-and-income", I279),
    month("month-i280-your-month-scrolled-to-income", I279),
    month("month-i281-your-month-no-income", MonthSamples.earlier),
    monthInUsd("month-i282-your-month-in-us-dollars", I282),
    // The changed frames of E and G.
    month("month-e127-your-month-with-the-income-section", E127),
    // E 127b: the same at Android's largest text size; scroll to NOT COUNTED IN SPENDING to compare.
    PreviewEntry(name = "month-e127b-your-month-not-counted-in-spending-at-the-largest-text", fullScreen = true) {
        FontScale(LARGEST_FONT_SCALE) { MonthScreen(state = E127) }
    },
    month(
        "month-g226-your-month-with-the-income-section",
        E127.copy(moved = MonthLent(count = 1, totalMinor = 4_000_000)),
    ),
    monthInUsd("month-g210-your-month-us-dollars-with-income", I282),
    // Not drawn.
    activity("activity-i277-rupees", ActivitySamples.incomeNothingYet),
    activity("activity-i276-no-payer", incomeWithoutPayer),
    activity("activity-i278-nothing-found", incomeSearchNothing),
    month("month-i281-nothing-added", MonthSamples.empty),
    month(
        "month-i280-income-in-the-days",
        MonthSamples.default.copy(
            income = MonthSamples.novemberIncome,
            days = listOf(ActivityDay(ActivityDate.Today, listOf(ActivitySamples.incomeRow(IncomeSamples.momToday)) + MonthSamples.default.days.first().items)) +
                (ActivitySamples.incomeOn.content as ActivityContent.Days).days.drop(1),
        ),
    ),
)
