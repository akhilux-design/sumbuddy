package com.expenses.app.ui.screens.month

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityDate
import com.expenses.app.ui.screens.activity.ActivityDay
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.category.SamplePets
import com.expenses.app.ui.screens.income.IncomeSamples
import java.time.LocalDate
import java.time.YearMonth

/** Sample Month view states with the numbers of the v0.3.3 design (group 01 Month view), current month November 2026. */
object MonthSamples {
    /** The two payments the design lists under each month's last day: Swiggy split in Flat 302, Blinkit by UPI. */
    private val lastDayRows: List<ActivityItem> = listOf(
        ActivityItem(
            id = ActivityItemId.Expense(1),
            title = "Swiggy",
            icon = AppIcon.Food,
            amountPaise = 15_000,
            detail = ActivityItemDetail.Split(category = Category.FOOD, totalPaise = 45_000, groupName = "Flat 302"),
        ),
        ActivityItem(
            id = ActivityItemId.Expense(2),
            title = "Blinkit",
            icon = AppIcon.Cart,
            amountPaise = 31_200,
            detail = ActivityItemDetail.Personal(category = Category.GROCERIES, paidWith = PaidWithLabel.Method(PaidWith.UPI)),
        ),
    )

    /** v0.3.3 00 "Month view": November 2026, this month, so Next is a flat ring; five categories and today's rows. */
    val default: MonthUiState = MonthUiState(
        month = YearMonth.of(2026, 11),
        spentMinor = 1_824_000,
        categories = listOf(
            MonthCategory(Category.RENT_AND_BILLS, count = 2, totalMinor = 800_000, percent = 44),
            MonthCategory(Category.FOOD, count = 14, totalMinor = 426_000, percent = 23),
            MonthCategory(Category.GROCERIES, count = 9, totalMinor = 312_000, percent = 17),
            MonthCategory(Category.TRAVEL, count = 11, totalMinor = 186_000, percent = 10),
            MonthCategory(Category.OTHER, count = 6, totalMinor = 100_000, percent = 6),
        ),
        days = listOf(ActivityDay(ActivityDate.Today, lastDayRows)),
        canGoPrevious = true,
        canGoNext = false,
        hint = MonthHint.ThisMonth,
    )

    /** v0.3.3 01 "Month view (earlier month)": October 2026, last month, both buttons filled. */
    val earlier: MonthUiState = MonthUiState(
        month = YearMonth.of(2026, 10),
        spentMinor = 2_190_000,
        categories = listOf(
            MonthCategory(Category.RENT_AND_BILLS, count = 2, totalMinor = 800_000, percent = 36),
            MonthCategory(Category.FOOD, count = 17, totalMinor = 548_000, percent = 25),
            MonthCategory(Category.GROCERIES, count = 11, totalMinor = 394_000, percent = 18),
            MonthCategory(Category.TRAVEL, count = 13, totalMinor = 298_000, percent = 14),
            MonthCategory(Category.OTHER, count = 8, totalMinor = 150_000, percent = 7),
        ),
        days = listOf(ActivityDay(ActivityDate.Earlier(LocalDate.of(2026, 10, 31), showYear = false), lastDayRows)),
        canGoPrevious = true,
        canGoNext = true,
        hint = MonthHint.LastMonth,
    )

    /** v0.3.3 02 "Month view (first month)": August 2026, the first month with data, so Previous is a flat ring. */
    val first: MonthUiState = MonthUiState(
        month = YearMonth.of(2026, 8),
        spentMinor = 946_000,
        categories = listOf(
            MonthCategory(Category.RENT_AND_BILLS, count = 1, totalMinor = 400_000, percent = 42),
            MonthCategory(Category.FOOD, count = 9, totalMinor = 231_000, percent = 25),
            MonthCategory(Category.GROCERIES, count = 5, totalMinor = 164_000, percent = 17),
            MonthCategory(Category.TRAVEL, count = 6, totalMinor = 96_000, percent = 10),
            MonthCategory(Category.OTHER, count = 2, totalMinor = 55_000, percent = 6),
        ),
        days = listOf(ActivityDay(ActivityDate.Earlier(LocalDate.of(2026, 8, 31), showYear = false), lastDayRows)),
        canGoPrevious = false,
        canGoNext = true,
        hint = MonthHint.None,
    )

    /**
     * v0.3.3 31 "Month view (your own category and Card bill)": the person's own Pets ranked with the built-in
     * categories, Medical among them, and Card bill's ₹24,300 under "Not counted in spending", left out of the ₹18,240
     * and the percentages.
     */
    val cardBill: MonthUiState = MonthUiState(
        month = YearMonth.of(2026, 11),
        spentMinor = 1_824_000,
        categories = listOf(
            MonthCategory(Category.RENT_AND_BILLS, count = 2, totalMinor = 800_000, percent = 44),
            MonthCategory(Category.FOOD, count = 14, totalMinor = 426_000, percent = 23),
            MonthCategory(Category.GROCERIES, count = 9, totalMinor = 312_000, percent = 17),
            MonthCategory(Category.TRAVEL, count = 11, totalMinor = 186_000, percent = 10),
            MonthCategory(Category.OTHER, count = 3, totalMinor = 54_000, percent = 3, custom = SamplePets),
            MonthCategory(Category.MEDICAL, count = 3, totalMinor = 46_000, percent = 3),
        ),
        notCounted = listOf(MonthCategory(Category.CARD_BILL, count = 1, totalMinor = 2_430_000, percent = 0)),
        days = listOf(ActivityDay(ActivityDate.Today, lastDayRows)),
        canGoPrevious = true,
        canGoNext = false,
        hint = MonthHint.ThisMonth,
    )

    /** 1.0.0 part I (S24; I 279, I 280): November's income: Bluepeak's salary, ₹85,000, and Mom's ₹2,000 pocket money. */
    val novemberIncome: List<MonthIncome> = listOf(
        MonthIncome(Category.SALARY, count = 1, totalMinor = IncomeSamples.bluepeak.amountMinor),
        MonthIncome(Category.POCKET_MONEY, count = 1, totalMinor = IncomeSamples.momToday.amountMinor),
    )

    /** 1.0.0 part I (E 127, G 226): November's income before Mom's: the salary alone. */
    val novemberSalary: List<MonthIncome> = novemberIncome.take(1)

    /** 1.0.0 part I (I 282, G 210): November's income in US dollars: Harbor Labs' $1,200.00. */
    val dollarIncome: List<MonthIncome> =
        listOf(MonthIncome(Category.OTHER_INCOME, count = 1, totalMinor = IncomeSamples.harborLabs.amountMinor))

    /** v0.3.3 04 "Month view (nothing added)": September 2026, empty between two months with data. */
    val empty: MonthUiState = MonthUiState(
        month = YearMonth.of(2026, 9),
        spentMinor = 0,
        categories = emptyList(),
        days = emptyList(),
        canGoPrevious = true,
        canGoNext = true,
        hint = MonthHint.None,
    )
}
