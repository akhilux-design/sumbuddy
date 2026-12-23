package com.expenses.app.ui.screens.stats

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.groups.data.FamilyRow
import com.expenses.app.ui.format.shortName
import com.expenses.app.ui.screens.activity.ActivityDate
import com.expenses.app.ui.screens.activity.ActivityDay
import com.expenses.app.ui.screens.activity.activityDateOf
import com.expenses.app.ui.screens.activity.groupByDay
import com.expenses.app.ui.screens.activity.toActivityItem
import com.expenses.app.ui.screens.currency.keptInItsCurrency
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One category's expenses in Statistics (v0.3.3 41): its name in the top bar, whose and when, Spent and Expenses, then
 * the expenses by day, newest first.
 *
 * @param category the built-in category; Other for one of the person's own.
 * @param custom the person's own category, or null.
 * @param scope whose expenses.
 * @param scopeName the group's or friend's name; null for Me and Family.
 * @param from the first day.
 * @param to the last day counted (today at the latest).
 * @param totalMinor what they add up to (the person's share for Me, full amounts otherwise).
 * @param count how many expenses.
 * @param days the expenses by day.
 * @param currency 1.0.0: the currency [totalMinor] is in: the open one for Me, rupees for Family and groups.
 */
@Immutable
data class StatsCategoryUiState(
    val category: Category,
    val custom: CustomCategory?,
    val scope: StatsScope,
    val scopeName: String?,
    val from: LocalDate,
    val to: LocalDate,
    val totalMinor: Long,
    val count: Int,
    val days: StatsCategoryDays,
    val currency: String = Expense.INR,
)

/** The expenses of [StatsCategoryUiState] by day: the person's own rows as Activity draws them, or shared rows. */
@Immutable
sealed interface StatsCategoryDays {
    /**
     * Me: each day with the person's payments as Activity and Month view list them.
     *
     * @param days newest first.
     */
    data class Personal(val days: List<ActivityDay>) : StatsCategoryDays

    /**
     * Family or a group: each day with its shared expenses.
     *
     * @param days newest first.
     */
    data class Shared(val days: List<SharedDay>) : StatsCategoryDays
}

/**
 * One day of a family's or group's expenses in one category.
 *
 * @param date the heading.
 * @param rows newest first.
 */
@Immutable
data class SharedDay(val date: ActivityDate, val rows: List<SharedRow>)

/** One family or group expense of [SharedDay]. */
@Immutable
sealed interface SharedRow {
    /** Keeps the row in place in the list. */
    val key: String

    /**
     * A family expense, drawn as Month view (Family) draws it.
     *
     * @param row the expense.
     */
    data class FamilyItem(val row: FamilyRow) : SharedRow {
        override val key: String get() = "family-${row.groupExpenseId}"
    }

    /**
     * A group expense: "Swiggy" / "Food · Rahul paid" / "₹450" / "Flat 302".
     *
     * @param groupExpenseId the expense.
     * @param title what it was for.
     * @param category its category.
     * @param amountMinor its full amount.
     * @param paidByMe true when the person paid.
     * @param payerName who paid, when not the person.
     * @param groupName the group's or friend's name.
     * @param opensDetail true when the person has a row of their own for it (they paid, or have a share).
     */
    data class GroupItem(
        val groupExpenseId: String,
        val title: String,
        val category: Category,
        val amountMinor: Long,
        val paidByMe: Boolean,
        val payerName: String,
        val groupName: String,
        val opensDetail: Boolean,
    ) : SharedRow {
        override val key: String get() = "group-$groupExpenseId"
    }
}

/**
 * Holds one category's expenses in Statistics (v0.3.3 41) for the scope and days Statistics showed. Counting is
 * [StatsBuilder]'s: the same rows the category's line there counts.
 *
 * @param scope whose expenses.
 * @param from the first day.
 * @param to the last day.
 * @param category the category.
 * @param customId the person's own category's id, or null for a built-in one.
 * @param custom the person's own category ([customId]), read again when it is renamed.
 * @param sources where the expenses come from.
 * @param clock the time zone that decides days.
 * @param today the current day.
 * @param compute where the rows are worked out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsCategoryViewModel(
    scope: StatsScope,
    from: LocalDate,
    to: LocalDate,
    category: Category,
    customId: Long?,
    custom: Flow<CustomCategory?>,
    private val sources: StatsSources,
    clock: Clock,
    today: Flow<LocalDate>,
    compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val effects = Channel<StatsEffect>(Channel.BUFFERED)

    /** One-off requests for the screen around it. */
    val effect: Flow<StatsEffect> = effects.receiveAsFlow()

    /** What the screen shows; null until the first read. */
    val state: StateFlow<StatsCategoryUiState?> = combine(today.distinctUntilChanged(), custom) { day, own -> day to own }
        .flatMapLatest { (day, own) ->
            val last = minOf(to, day)
            fun shown(name: String?, total: Long, count: Int, days: StatsCategoryDays, currency: String = Expense.INR) =
                StatsCategoryUiState(category, own, scope, name, from, last, total, count, days, currency)
            when (scope) {
                // Read for the open currency and counted in it, never the rows of one currency in the other.
                StatsScope.Me -> sources.openCurrency.distinctUntilChanged().flatMapLatest { open ->
                    combine(sources.personal(from, to, open), sources.splitLabels) { rows, labels ->
                        val mine = rows.filter {
                            StatsBuilder.counts(it.expense, open.code) && it.expense.category == category &&
                                it.expense.customCategoryId == customId
                        }
                        shown(
                            name = null,
                            total = mine.sumOf { it.expense.myShareMinor },
                            count = mine.size,
                            days = StatsCategoryDays.Personal(
                                groupByDay(mine.map { it.toActivityItem(labels) to it.expense.occurredAt }, clock.zone, day),
                            ),
                            currency = open.code,
                        )
                    }
                }
                StatsScope.Family -> sources.familyRange(from, to).map { data ->
                    val rows = data?.expenses.orEmpty().map { it.row }.filter { it.category == category && it.category.countsAsSpending }
                    shown(
                        name = null,
                        total = rows.sumOf { it.amountMinor },
                        count = rows.size,
                        days = StatsCategoryDays.Shared(
                            rows.groupBy { it.occurredOn }.toSortedMap(compareByDescending { it })
                                .map { (date, list) -> SharedDay(activityDateOf(date, day), list.map(SharedRow::FamilyItem)) },
                        ),
                    )
                }
                is StatsScope.Group -> sources.group(scope.groupId).map { detail ->
                    val me = detail?.group?.myMemberId
                    val names = detail?.members.orEmpty().map { it.member.name }
                    val namesById = detail?.members.orEmpty().associate { it.member.id to shortName(it.member.name, names) }
                    val rows = detail?.expenses.orEmpty().filter {
                        !it.expense.deleted && it.expense.category == category && it.expense.category.countsAsSpending &&
                            it.expense.occurredOn in from..to
                    }
                    shown(
                        name = detail?.name,
                        total = rows.sumOf { it.expense.amountMinor },
                        count = rows.size,
                        days = StatsCategoryDays.Shared(
                            rows.groupBy { it.expense.occurredOn }.toSortedMap(compareByDescending { it }).map { (date, list) ->
                                SharedDay(
                                    activityDateOf(date, day),
                                    list.map { row ->
                                        val expense = row.expense
                                        val paidByMe = expense.paidByMemberId == me
                                        SharedRow.GroupItem(
                                            groupExpenseId = expense.id,
                                            title = expense.description,
                                            category = expense.category,
                                            amountMinor = expense.amountMinor,
                                            paidByMe = paidByMe,
                                            payerName = namesById[expense.paidByMemberId].orEmpty(),
                                            groupName = detail?.name.orEmpty(),
                                            opensDetail = paidByMe || (row.shares.firstOrNull { it.memberId == me }?.shareMinor ?: 0L) > 0,
                                        )
                                    },
                                )
                            },
                        ),
                    )
                }
            }
        }
        .flowOn(compute)
        // Family and groups are in rupees whatever is open: only Me's list follows the open currency.
        .stateIn(
            viewModelScope,
            keptInItsCurrency(sources.openCurrency, STOP_TIMEOUT_MILLIS) { state.value?.takeIf { it.scope == StatsScope.Me }?.currency },
            null,
        )

    /** A row that opens Expense detail: the person's own payment, or their row of a group expense. */
    fun open(target: StatsTarget) {
        when (target) {
            is StatsTarget.Expense -> effects.trySend(StatsEffect.OpenExpense(target.expenseId))
            is StatsTarget.GroupExpense -> viewModelScope.launch {
                sources.findGroupExpenseRow(target.groupExpenseId)?.let { effects.send(StatsEffect.OpenExpense(it)) }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
