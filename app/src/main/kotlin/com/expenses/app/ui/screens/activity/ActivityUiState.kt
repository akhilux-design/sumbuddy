package com.expenses.app.ui.screens.activity

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.icons.AppIcon
import java.time.LocalDate
import java.time.YearMonth

/**
 * Everything the Activity tab shows: the two numbers for the month at the top and, under them, either the list of
 * payments grouped by day or the empty state. While the person searches, the Search field takes the numbers' place.
 *
 * @param month the month the numbers are for; the tiles read "Spent in Nov".
 * @param spentPaise what the user spent this month, in paise. Only the user's own share of a split counts.
 * @param fromSplitsPaise the part of [spentPaise] that came from split payments, in paise: the person's share of the
 * month's payments linked to a group expense.
 * @param content the list of payments, or [ActivityContent.Empty] when there is nothing to list yet. While searching,
 * only the payments that match both the filter and the search.
 * @param search the Search field and what it found, or null while search is closed.
 * @param currency 1.0.0: the open currency (an ISO 4217 code) the tiles and the search total are in; another than rupees
 * shows its Tag after the title (build/keep/v1.0.0/plan-1.0.md 2.7). 1.0.0 part G5 (spec-G.md b7; design/spec/v1.0.0
 * G 206 to G 208): in another currency the tab has one tile, "SPENT IN NOV" (splits are in rupees), the chips All, Me
 * and Ignored ([filters]), no Needs review rows (they are rupees), and the empty and search-empty words name it.
 * @param incomePaise 1.0.0 part I (build/keep/v1.0.0/spec-I.md b12; design/spec/v1.0.0 I 276): what counted as income
 * this month, in minor units of [currency]: "INCOME IN NOV", the one tile while the Income chip is on ([showsIncome]).
 */
@Immutable
data class ActivityUiState(
    val month: YearMonth,
    val spentPaise: Long,
    val fromSplitsPaise: Long,
    val content: ActivityContent,
    val search: ActivitySearch? = null,
    val currency: String = Expense.INR,
    val incomePaise: Long = 0,
) {
    /** 1.0.0 part G5: whether "From splits" shows beside "Spent in Nov": only in rupees (G 206). */
    val showsFromSplits: Boolean get() = currency == Expense.INR

    /** 1.0.0 part I (I 276, I 277): whether the tiles give way to "Income in Nov": while the Income chip is on. */
    val showsIncome: Boolean get() = (content as? ActivityContent.Days)?.selectedFilter == ActivityFilter.Income

    /**
     * 1.0.0 part G5: the chips, in order: every filter in rupees; All, Me, Income and Ignored in another currency (G 206,
     * I 277).
     */
    val filters: List<ActivityFilter> get() = ActivityFilter.shownIn(currency)

    /**
     * 1.0.0 part G (W9 review, BW9-17): whether this state was read for another currency than [openCurrency], the one open
     * now (null: not read yet). The tab's state is kept while it is away and stops being read 5 s after it left, so after
     * a switch made meanwhile the first state it gets back is the old currency's: the tab waits for the new one instead
     * of drawing it, as Home does.
     */
    fun readForAnotherCurrency(openCurrency: String?): Boolean = openCurrency != null && currency != openCurrency
}

/**
 * Search in Activity (v0.3.3 suggestion 2, 72 to 75): the field in the tiles' place and the line under the chips.
 *
 * @param query what is typed in the field.
 * @param found how many payments match and what they count for the person, or null while the field is blank (every
 * payment of the filter is listed and no line is shown).
 */
@Immutable
data class ActivitySearch(
    val query: String,
    val found: ActivityFound? = null,
)

/**
 * What a search found: "3 expenses match · ₹750 in all" (72).
 *
 * @param count how many rows match.
 * @param countedPaise what they add up to for the person, in paise: their share of the added rupee payments that
 * count as spending, as the month counts them. Money in, card bill payments, ignored payments and messages that
 * could not be read add nothing. Zero leaves the total out of the line. 1.0.0 part I: under the Income chip it is what
 * the income rows found add up to; under every other chip income adds to [count], never to this.
 * @param income 1.0.0 part I (I 278): found under the Income chip: "1 income payment matches · +₹85,000 in all".
 */
@Immutable
data class ActivityFound(val count: Int, val countedPaise: Long, val income: Boolean = false)

/** What is shown under the month numbers. */
@Immutable
sealed interface ActivityContent {
    /** Nothing was added or split yet: no filters, only a note and a button to add a payment by hand. */
    data object Empty : ActivityContent

    /**
     * Payments grouped by day, newest day first, under a row of filters.
     *
     * @param selectedFilter the filter that is switched on; the list holds only payments that match it.
     * @param days the days to show, newest first, each with its payments newest first. Empty when nothing matches
     * the filter; a short note then says so.
     */
    @Immutable
    data class Days(
        val selectedFilter: ActivityFilter,
        val days: List<ActivityDay>,
    ) : ActivityContent
}

/** The filters above the list, in the order they are shown. */
enum class ActivityFilter {
    /** Every payment. */
    All,

    /** Only the user's own payments. */
    Me,

    /** Only payments in the Family group. */
    Family,

    /** Only payments split with other people: the rows shown as [ActivityItemDetail.Split]. */
    Splits,

    /**
     * 1.0.0 part I (I 275 to I 277): only money in that counts as income, of every month: the rows shown as
     * [ActivityItemDetail.Income]. A deleted income is under [Ignored].
     */
    Income,

    /** Only payments the user chose to ignore. */
    Ignored,
    ;

    /** The filters and the rule. */
    companion object {
        /**
         * The chips shown while [currency] is open (1.0.0 part G5, spec-G.md b7, G 206): Family and Splits are rupees
         * only (spec-G.md decision 7), so another currency has All, Me, Income (1.0.0 part I, I 277) and Ignored.
         */
        fun shownIn(currency: String): List<ActivityFilter> =
            if (currency == Expense.INR) entries else listOf(All, Me, Income, Ignored)
    }
}

/**
 * One day of payments.
 *
 * @param date which day it is; it gives the heading above the rows.
 * @param items the payments of that day, newest first.
 */
@Immutable
data class ActivityDay(
    val date: ActivityDate,
    val items: List<ActivityItem>,
)

/** The heading of a day in the list. */
@Immutable
sealed interface ActivityDate {
    /** The current day, shown as "Today". */
    data object Today : ActivityDate

    /** The day before, shown as "Yesterday". */
    data object Yesterday : ActivityDate

    /**
     * Any earlier day, shown as "12 Nov", or "12 Nov 2025" when [showYear] is true.
     *
     * @param date the day.
     * @param showYear true when the day is in another year than today.
     */
    data class Earlier(val date: LocalDate, val showYear: Boolean) : ActivityDate
}

/** What a row in the list stands for, sent back when it is tapped. */
@Immutable
sealed interface ActivityItemId {
    /**
     * A stored expense.
     *
     * @param expenseId the expense's id.
     */
    data class Expense(val expenseId: Long) : ActivityItemId

    /**
     * A message waiting in Needs review.
     *
     * @param reviewId the review item's id.
     */
    data class Review(val reviewId: Long) : ActivityItemId
}

/**
 * One payment in the list.
 *
 * @param id what the row stands for; it keeps the row in place while the list changes and is sent back on tap.
 * @param title the merchant or payee, for example "Swiggy", or what the SMS called it when it could not be read.
 * Null when the payment names nobody; the row then says "Payment", "Money in" or an income's category.
 * @param icon the 3D icon of the payment's category.
 * @param amountPaise the amount that counts for the user, in paise: their own share for a split. Null when the
 * amount could not be read.
 * @param detail what sort of payment it is and the facts the row shows about it; see [ActivityItemDetail].
 * @param categoryName the name of the person's own category the payment is in ("Pets"), shown in place of the
 * detail's built-in category (Other); null for a built-in one.
 * @param currency 1.0.0: the payment's own currency (an ISO 4217 code): its amount is written with its mark ("$15.49"
 * on a card payment abroad listed under rupees, spec-G.md decision 14), never with the rupee sign.
 */
@Immutable
data class ActivityItem(
    val id: ActivityItemId,
    val title: String?,
    val icon: AppIcon,
    val amountPaise: Long?,
    val detail: ActivityItemDetail,
    val categoryName: String? = null,
    val currency: String = Expense.INR,
)

/** How a payment was made, as the second line of a row names it. */
@Immutable
sealed interface PaidWithLabel {
    /**
     * A way of paying, for example "UPI" or "Cash".
     *
     * @param method the way of paying.
     */
    data class Method(val method: PaidWith) : PaidWithLabel

    /**
     * An account or card, for example "HDFC ••4521".
     *
     * @param name the account's name as the person sees it.
     * @param last4 its last digits, or null when unknown.
     */
    data class Account(val name: String, val last4: String?) : PaidWithLabel

    /**
     * 1.0.0 part A: the app whose notification a payment was read from, when no account is named: "Google Pay"
     * (design/spec/v1.0.0 H 231, "Food · Google Pay").
     *
     * @param name the app's name.
     */
    data class App(@StringRes val name: Int) : PaidWithLabel
}

/** What sort of payment an [ActivityItem] is. It decides the second line and the note under the amount. */
@Immutable
sealed interface ActivityItemDetail {
    /**
     * A payment that is only the user's own. The note reads "Just you".
     *
     * @param category the payment's category.
     * @param paidWith how it was paid.
     */
    data class Personal(val category: Category, val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * A payment split with other people. The second line gives the whole bill; the note is the group name.
     *
     * @param category the payment's category.
     * @param totalPaise the whole bill before splitting, in paise.
     * @param groupName the group it was split in, for example "Flat 302".
     */
    data class Split(val category: Category, val totalPaise: Long, val groupName: String) : ActivityItemDetail

    /**
     * A payment in a pooled group such as Family, where nobody owes anybody. The note is the group name.
     *
     * @param category the payment's category.
     * @param paidWith how it was paid.
     * @param groupName the pooled group, for example "Family"; null for the person's own family, shown as "Family".
     */
    data class Pooled(val category: Category, val paidWith: PaidWithLabel, val groupName: String?) :
        ActivityItemDetail

    /**
     * Money that came in: a refund, cashback or money received. It is listed but never counts as spending; the
     * amount is shown with a plus sign and the note says so.
     *
     * @param paidWith the account or way it came in.
     */
    data class MoneyIn(val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * 1.0.0 part I (build/keep/v1.0.0/spec-I.md b12; design/spec/v1.0.0 I 251, I 275, I 276): money in that counts as
     * income in the list's currency: "Salary · HDFC Bank ••4521", "+₹85,000" and "Income" under it, with its category's
     * icon. Listed under All, Me and Income, never under Family or Splits, and never spending. Money in that the one rule
     * does not count keeps the look it had: deleted, linked to a loan, or in a currency not added.
     *
     * @param category the income category it counts in.
     * @param paidWith the account or way it came in.
     */
    data class Income(val category: Category, val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * A payment of a credit card bill (category Card bill): listed, but never counted as spending, since what the card
     * bought is already counted. The note reads "Not counted" (v0.3.3 17-home-card-bill-paid).
     *
     * @param category the payment's category, Card bill.
     * @param paidWith how it was paid.
     */
    data class CardBill(val category: Category, val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * 1.0.0 part G5 (spec-G.md D2; design/spec/v1.0.0 G 222): a payment added in a currency not added, listed under
     * rupees with its own mark and never counted. The second line names only how it was paid ("ICICI card ••4521"); the
     * note says "Not counted" in words.
     *
     * @param paidWith how it was paid.
     */
    data class InAnotherCurrency(val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * 1.0.0 part G5 (build/keep/v1.0.0/spec-G.md b9): a rupee payment the person marked as moved to another currency (a
     * forex card load, cash for a trip): listed with the coins icon, "Moved to US dollars", its whole amount and "Not
     * spending" under it, never counted. Listed under All and Me, never under Family, Splits or Ignored.
     *
     * @param to the currency it was moved to (an ISO 4217 code); the row names it even after it is removed.
     */
    data class Moved(val to: String) : ActivityItemDetail

    /**
     * A payment read from SMS that the user ignored. It is listed only under the Ignored filter, never counts, and
     * the note says "Ignored".
     *
     * @param category the payment's category.
     * @param paidWith how it was paid.
     */
    data class Ignored(val category: Category, val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * A payment the person marked as lent to a friend (design/spec/screens/02-everyday 274): listed with the cash icon,
     * "Lent to Priya · UPI" and "Not spending" under the amount, never counted. Listed under All and Me, never under
     * Family, Splits or Ignored.
     *
     * @param friend the friend's short name, or null while it is not read yet ("Lent to a friend").
     * @param paidWith how it was paid.
     */
    data class Lent(val friend: String?, val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * Money in the person marked as a friend paying back a loan (design/spec/screens/02-everyday 270, 274): listed as
     * money in with the cash icon, "Rahul paid you back · UPI", "+₹2,000" and "Not spending" under it, never counted.
     *
     * @param friend the friend's short name.
     * @param paidWith how it came in.
     */
    data class PaidBack(val friend: String, val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * 1.0.0 (build/keep/v1.0.0/spec-E.md b1, b11): money in the person marked as borrowed from a friend: listed as money in
     * with the cash icon, "Borrowed from Sneha · UPI", "+₹3,000" and "Not spending" under it, never counted.
     *
     * @param friend the friend's short name.
     * @param paidWith how it came in.
     */
    data class Borrowed(val friend: String, val paidWith: PaidWithLabel) : ActivityItemDetail

    /**
     * 1.0.0 part E2 (build/keep/v1.0.0/spec-E.md b1, b11, E 126; step S12): a payment the person marked as paying back
     * money borrowed: listed with the cash icon, "Paid Sneha back · UPI", its whole amount and "Not spending" under it,
     * never counted. Listed under All and Me, never under Family, Splits or Ignored.
     *
     * @param friend the lender's short name.
     * @param paidWith how it was paid.
     */
    data class GaveBack(val friend: String, val paidWith: PaidWithLabel) : ActivityItemDetail

    /** A payment the app could not read fully. The row is outlined and asks the user to check it. */
    data object NeedsReview : ActivityItemDetail
}

/** Everything the user can tap on the Activity tab. */
sealed interface ActivityEvent {
    /** The "+ Add" button next to the title. */
    data object AddClicked : ActivityEvent

    /** The "Add one by hand" button in the empty state. */
    data object AddByHandClicked : ActivityEvent

    /** 1.0.0 part I (I 277): "Add income" under "No income yet": Add expense on Income. */
    data object AddIncomeClicked : ActivityEvent

    /** One of the two month tiles: open Month view for this month. */
    data object MonthClicked : ActivityEvent

    /**
     * A filter chip.
     *
     * @param filter the filter that was tapped.
     */
    data class FilterSelected(val filter: ActivityFilter) : ActivityEvent

    /**
     * A payment row.
     *
     * @param id the [ActivityItem.id] of the row that was tapped.
     */
    data class ItemClicked(val id: ActivityItemId) : ActivityEvent

    /** The round search button beside "+ Add" (73): the Search field takes the tiles' place. */
    data object SearchClicked : ActivityEvent

    /**
     * The person typed in the Search field.
     *
     * @param query the field's new text.
     */
    data class SearchChanged(val query: String) : ActivityEvent

    /** "Clear search" under "No payments match" (74): the field is emptied and every payment shows again. */
    data object SearchCleared : ActivityEvent

    /** Back while searching: search closes and the tiles come back. */
    data object SearchClosed : ActivityEvent
}
