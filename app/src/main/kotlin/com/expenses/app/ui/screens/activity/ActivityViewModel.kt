package com.expenses.app.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.payee
import com.expenses.app.data.model.ReviewItem
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.listedOnce
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.lend.LendLabel
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.time.minuteTicks
import com.expenses.app.ui.time.months
import com.expenses.parser.Direction
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn

/**
 * Holds the Activity tab: this month's spending and every added payment (debits and credits) grouped by day, with
 * the open Needs review messages among them under All.
 *
 * "From splits" is the part of the month's spending that comes from split payments: the person's counted share of
 * the month's rows linked to a group expense. A row whose group expense is in [splitLabels] reads as a split ("Food ·
 * your share of ₹450", the group's name under the amount), and the Splits filter lists exactly those rows. Ignored
 * payments are listed only under the Ignored filter.
 *
 * Search (v0.3.3 suggestion 2) narrows the list of the chosen filter to the payments that match what is typed
 * ([ActivitySearchQuery]: payee, note, category or amount) and says how many match and what they count for the person.
 * While it is open the list reads up to [SEARCH_LIMIT] payments instead of [LIST_LIMIT], so older ones are found too.
 *
 * Income (1.0.0 part I, build/keep/v1.0.0/spec-I.md b12): money in that counts as income in the open currency is one of
 * the added payments, so it is listed once, under All and Me, and alone under the Income chip, which reads up to
 * [SEARCH_LIMIT] payments too (income of every month). It is never under Family or Splits and never spending. Search
 * finds it by its category's name as well; it adds to a search's total only under Income.
 *
 * @param expenses the expenses.
 * @param reviews the Needs review messages.
 * @param clock gives today and the time zone that decides days and the month.
 * @param splitLabels what each split payment is part of (`GroupsRepository.observeSplitLabels()`); empty when the
 * person splits nothing.
 * @param categoryName the name of a built-in category as the person reads it ("Food"), which search matches.
 * @param compute where the list is worked out: off the main thread, as a search reads many payments at each key.
 * @param lendLabels what lending says about each payment (`LendRepository.observePaymentLabels`). Payments marked as
 * lent (design/spec/screens/02-everyday 274) are listed under All and Me as "Lent to Priya · UPI", never under Family,
 * Splits or Ignored, and count for nothing; search finds them by the friend's name and the loan's note too (A 21).
 * 1.0.0 (plan-1.0.md 1.4): payments paying back money borrowed and payments moved to another currency are listed the
 * same way: under All and Me whatever their scope, never counted.
 * @param openCurrency 1.0.0: the open currency (`SettingsRepository.openCurrency`; rupees until part G): the lists and
 * the month's figures are in it. 1.0.0 part G5 (spec-G.md b7, G 206): in another currency than rupees the open Needs
 * review messages are left out (they are rupees, R10) and a chip that is not shown there (Family, Splits) lists as All;
 * in rupees a payment added in a currency not added reads "Not counted" (G 222). Income is counted in exactly it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModel(
    private val expenses: ExpenseRepository,
    private val reviews: ReviewRepository,
    private val clock: Clock,
    private val splitLabels: Flow<Map<String, SplitLabel>> = flowOf(emptyMap()),
    categoryName: (Category) -> String = { it.name },
    compute: CoroutineDispatcher = Dispatchers.Default,
    private val lendLabels: Flow<Map<Long, LendLabel>> = flowOf(emptyMap()),
    openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
) : ViewModel() {
    private val filter = MutableStateFlow(ActivityFilter.All)

    /** The open currency, read once per change. */
    private val open = openCurrency.distinctUntilChanged()

    /** What is typed in the Search field, or null while search is closed. */
    private val search = MutableStateFlow<String?>(null)

    /** The built-in categories' names, read once. */
    private val categoryNames: Map<Category, String> = Category.entries.associateWith(categoryName)

    /** "Now", every minute, so the month and the day labels stay right while the tab stays open. */
    private val now = minuteTicks(clock).shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 1)

    /** The current month in [currency] with its spending and the part of it from splits, read again when the month changes. */
    private fun monthIn(currency: OpenCurrency): Flow<MonthNumbers> = now.months(clock).flatMapLatest { month ->
        combine(
            expenses.observeMonthTotal(month, currency),
            expenses.observeMonth(month, currency),
            expenses.observeMonthIncome(month, currency),
        ) { spent, added, income ->
            MonthNumbers(month, spent, added.sumOf { it.expense.splitShare(currency.code) }, currency.code, income)
        }
    }

    /** How many payments the list reads: more while searching or listing income, so older ones are found too. */
    private val limit = combine(filter, search) { selected, typed ->
        if (typed != null || selected == ActivityFilter.Income) SEARCH_LIMIT else LIST_LIMIT
    }.distinctUntilChanged()

    /** The payments and messages listed in [currency]. */
    private fun listsIn(currency: OpenCurrency): Flow<Lists> = limit.flatMapLatest { limit ->
        combine(
            // Each payment once, as it is now, while it moves between the two reads (questions.md CL-9).
            listedOnce(expenses.observeLatest(limit, currency), expenses.observeLatestSetAside(limit, currency)),
            expenses.observeIgnored(limit, currency),
            // Needs review is rupees (spec-G.md R10): its rows are not in another currency's list.
            if (currency.isRupees) reviews.observeOpen() else flowOf(emptyList<ReviewItem>()),
            splitLabels,
            lendLabels,
        ) { (added, lentRows), ignored, openReviews, labels, lend ->
            Lists(added, ignored, openReviews, labels, lentRows, lend, currency.code)
        }
    }

    /**
     * The month and the lists, both in the open currency. Read apart, each followed it on its own: for a moment after a
     * switch the rows of one currency were drawn under the other's month and tiles, which [openCurrencyNow] cannot tell.
     */
    private val inCurrency: Flow<Pair<MonthNumbers, Lists>> = open.flatMapLatest { currency -> combine(monthIn(currency), listsIn(currency), ::Pair) }

    private val choices = combine(filter, search) { selected, typed -> selected to typed }

    /** The tab without the Search field's text: worked out on [compute], as a search reads many payments at each key. */
    private val shown: Flow<Shown> = combine(now, inCurrency, choices) { instant, (numbers, read), (selected, typed) ->
        val query = typed?.let { ActivitySearchQuery.parse(it, read.currency) }
        // A chip another currency does not show (Family, Splits) lists as All there, and again as itself in rupees.
        val shownFilter = selected.takeIf { it in ActivityFilter.shownIn(read.currency) } ?: ActivityFilter.All
        val (content, found) = content(read, shownFilter, instant.atZone(clock.zone).toLocalDate(), query)
        Shown(numbers, content, found)
    }.flowOn(compute)

    /**
     * What the tab shows; null until the first read from the database. The Search field's text comes straight from
     * what was typed, not through [shown], so the field never shows an older text while the list is worked out (the
     * matches follow a moment later).
     */
    val state: StateFlow<ActivityUiState?> = combine(shown, search) { tab, typed ->
        ActivityUiState(
            month = tab.numbers.month,
            spentPaise = tab.numbers.spentPaise,
            fromSplitsPaise = tab.numbers.fromSplitsPaise,
            content = tab.content,
            search = typed?.let { ActivitySearch(query = it, found = tab.found.takeIf { _ -> it.isNotBlank() }) },
            currency = tab.numbers.currency,
            incomePaise = tab.numbers.incomePaise,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /**
     * 1.0.0 part G (W9 review, BW9-17): the open currency's code, read for as long as this ViewModel lives, so it is the
     * one open now when the tab comes back, while [state] may still hold what was read before the tab left; null until
     * read. The route draws no state read for another currency ([ActivityUiState.readForAnotherCurrency]), as Home's.
     */
    val openCurrencyNow: StateFlow<String?> = open.map { it.code }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Handles the events that change what the tab shows. Navigation events are handled by the caller. */
    fun onEvent(event: ActivityEvent) {
        when (event) {
            is ActivityEvent.FilterSelected -> filter.value = event.filter
            ActivityEvent.SearchClicked -> if (search.value == null) search.value = ""
            is ActivityEvent.SearchChanged -> if (search.value != null) search.value = event.query
            ActivityEvent.SearchCleared -> if (search.value != null) search.value = ""
            ActivityEvent.SearchClosed -> search.value = null
            ActivityEvent.AddClicked, ActivityEvent.AddByHandClicked, ActivityEvent.AddIncomeClicked, ActivityEvent.MonthClicked,
            is ActivityEvent.ItemClicked,
            -> Unit
        }
    }

    /**
     * The list for [selected] and, when [query] is given, only its rows that match, with how many match and what they
     * count for the person ([ActivityFound]; null without a query).
     */
    private fun content(
        lists: Lists,
        selected: ActivityFilter,
        today: LocalDate,
        query: ActivitySearchQuery?,
    ): Pair<ActivityContent, ActivityFound?> {
        if (lists.added.isEmpty() && lists.ignored.isEmpty() && lists.openReviews.isEmpty() && lists.lent.isEmpty()) {
            return ActivityContent.Empty to null
        }
        val listed = when (selected) {
            ActivityFilter.Ignored -> lists.ignored
            // Lent payments are the person's own: under All and Me only (A 16).
            ActivityFilter.All, ActivityFilter.Me -> lists.added + lists.lent
            ActivityFilter.Family, ActivityFilter.Splits -> lists.added
            ActivityFilter.Income -> lists.added.filter { it.expense.direction == Direction.CREDIT }
        }
        val expenseRows = listed
            .map { it to it.toActivityItem(lists.splitLabels, lists.lendLabels, openCurrency = lists.currency) }
            .filter { (row, item) -> matches(row, item, selected) && (query == null || found(row, item, query, lists.lendLabels)) }
        val reviewRows = if (selected == ActivityFilter.All) {
            lists.openReviews.filter { query == null || query.matches(texts = listOf(it.sender), amountsPaise = emptyList()) }
        } else {
            emptyList()
        }
        val rows = expenseRows.map { (row, item) -> item to row.expense.occurredAt } +
            reviewRows.map { it.toActivityItem() to it.receivedAt }
        val content = ActivityContent.Days(selectedFilter = selected, days = groupByDay(rows, clock.zone, today))
        val income = selected == ActivityFilter.Income
        val found = query?.let {
            ActivityFound(
                count = rows.size,
                // Income only under its own chip; under any other it adds to the count, never to the total (b12).
                countedPaise = expenseRows.sumOf { (row, _) -> if (income) row.expense.amountMinor else row.expense.countedShare(lists.currency) },
                income = income,
            )
        }
        return content to found
    }

    /**
     * Whether [query] finds a row: by its payee, its note, the category the row names (money in names none, unless it is
     * income: "salary") or its amounts (the whole payment, the person's share, a split's whole bill). Never by the SMS
     * text.
     */
    private fun found(row: ExpenseWithAccount, item: ActivityItem, query: ActivitySearchQuery, lend: Map<Long, LendLabel>): Boolean {
        val expense = row.expense
        val category = when {
            item.detail is ActivityItemDetail.Income -> categoryNames.getValue(expense.category)
            expense.direction == Direction.CREDIT -> null
            else -> row.customCategory?.name ?: categoryNames.getValue(expense.category)
        }
        val splitTotal = (item.detail as? ActivityItemDetail.Split)?.totalPaise
        // A lent payment is found by its friend's name and the loan's note too (A 21); money in that paid a loan back
        // by its friend's name (spec b1); 1.0.0, money in marked as borrowed by its friend's name and the loan's note, and
        // a payment paying back money borrowed by its lender's name and the loans' notes (E 126).
        val loan = lend[expense.id] as? LendLabel.Lent
        val paidBack = (lend[expense.id] as? LendLabel.PaidBack)?.takeIf { expense.direction == Direction.CREDIT }
        val borrowed = (lend[expense.id] as? LendLabel.Borrowed)?.takeIf { expense.direction == Direction.CREDIT }
        val gaveBack = (lend[expense.id] as? LendLabel.GaveBack)?.takeIf { expense.direction == Direction.DEBIT }
        return query.matches(
            texts = listOf(expense.payee, expense.note, category, loan?.name, loan?.note, paidBack?.name, borrowed?.name, borrowed?.note) +
                listOfNotNull(gaveBack?.name) + gaveBack?.notes.orEmpty(),
            amountsPaise = listOf(expense.amountMinor, expense.myShareMinor, splitTotal),
            currency = expense.currency,
        )
    }

    /** What a row counts as spent for the person, as the month counts it: the share of an added debit in [open]. */
    private fun Expense.countedShare(open: String): Long =
        if (status == ExpenseStatus.ADDED && direction == Direction.DEBIT && category.countsAsSpending && currency == open) {
            myShareMinor
        } else {
            0
        }

    private fun matches(row: ExpenseWithAccount, item: ActivityItem, filter: ActivityFilter): Boolean = when (filter) {
        ActivityFilter.All, ActivityFilter.Ignored -> true
        // Set aside (lent, paying back, moved) is the person's own whatever its scope (plan-1.0.md 1.4, R10).
        ActivityFilter.Me -> row.expense.scope == ExpenseScope.ME || item.detail is ActivityItemDetail.Lent ||
            item.detail is ActivityItemDetail.Income ||
            row.expense.status in ExpenseRepository.SET_ASIDE
        // Income is the person's own (spec-I.md b8), so never here.
        ActivityFilter.Family -> row.expense.scope == ExpenseScope.FAMILY && item.detail !is ActivityItemDetail.Income
        ActivityFilter.Splits -> item.detail is ActivityItemDetail.Split
        ActivityFilter.Income -> item.detail is ActivityItemDetail.Income
    }

    /** What a row of the month adds to "From splits": the counted share of a split debit in [open], else nothing. */
    private fun Expense.splitShare(open: String): Long =
        if (groupExpenseId != null && status == ExpenseStatus.ADDED && direction == Direction.DEBIT && currency == open) {
            myShareMinor
        } else {
            0
        }

    private fun ReviewItem.toActivityItem(): ActivityItem = ActivityItem(
        id = ActivityItemId.Review(id),
        title = sender,
        icon = AppIcon.Help,
        amountPaise = null,
        detail = ActivityItemDetail.NeedsReview,
    )

    /** The tab worked out from the database, the filter and the search: all but the Search field's text. */
    private data class Shown(val numbers: MonthNumbers, val content: ActivityContent, val found: ActivityFound?)

    /**
     * The month, what it counts as spent, the part of that from split payments and what it counts as income, in minor
     * units of [currency].
     */
    private data class MonthNumbers(
        val month: YearMonth,
        val spentPaise: Long,
        val fromSplitsPaise: Long,
        val currency: String,
        val incomePaise: Long,
    )

    /** Everything the list is made from. */
    private data class Lists(
        val added: List<ExpenseWithAccount>,
        val ignored: List<ExpenseWithAccount>,
        val openReviews: List<ReviewItem>,
        val splitLabels: Map<String, SplitLabel>,
        val lent: List<ExpenseWithAccount> = emptyList(),
        val lendLabels: Map<Long, LendLabel> = emptyMap(),
        val currency: String = Expense.INR,
    )

    private companion object {
        /** How many of the newest added payments the list reads. Older ones are in Month view. */
        const val LIST_LIMIT = 500

        /** How many of the newest payments search and the Income chip read: years of a busy account. */
        const val SEARCH_LIMIT = 10_000

        /** How long the reads stay active after the screen stops watching, so a rotation does not restart them. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
