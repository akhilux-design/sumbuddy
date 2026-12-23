package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.format.payeeWording
import com.expenses.parser.Direction
import java.time.Clock
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Expense added (design 02-everyday/07-expense-added) shows. */
sealed interface ExpenseAddedUiState {
    /** The expense is being read. */
    data object Loading : ExpenseAddedUiState

    /** No expense has this id. */
    data object Gone : ExpenseAddedUiState

    /**
     * Undo was done; the caller leaves the screen.
     *
     * @param expenseId the expense.
     * @param backToForm true for a payment from SMS, which waits for a decision again: the caller reopens Add to
     * expenses. False for an expense typed by hand, which was removed: the caller goes back.
     */
    data class Undone(val expenseId: Long, val backToForm: Boolean) : ExpenseAddedUiState

    /**
     * The expense that was added and the month's new total.
     *
     * @param expenseId the expense.
     * @param merchant who was paid, or null.
     * @param payeeWording how the amount and [merchant] read together ("at", "to" or "for").
     * @param amountMinor the amount, in paise.
     * @param category its category.
     * @param account the account it came from, or null.
     * @param paidWith how it was paid, shown when there is no account.
     * @param scope Just me or Family.
     * @param month the month it counts in.
     * @param monthTotalMinor what is spent in that month so far, this expense included, in paise.
     * @param custom the person's own category it is in, shown in place of [category]; null for a built-in one.
     * @param currency 1.0.0: the saved row's currency (spec-G.md R6): the amount and the month's total are in it.
     * @param app 1.0.0 part A: the listed app whose notification it was read from, named in the row when no account is
     * known ("Food · Google Pay"), as on Home.
     * @param photoNotKept 1.0.0 part F4 (S15, spec-F.md b9): Keep this photo was on but the photo could not be kept; a
     * Caption under the row says so.
     * @param phoneFull with [photoNotKept]: because the phone is full, which the Caption names.
     * @param income 1.0.0 part I (S22, I 274): it is money in counted as income: [merchant] is who it came from and
     * [monthTotalMinor] the income of that month so far, never what is spent.
     */
    @Immutable
    data class Shown(
        val expenseId: Long,
        val merchant: String?,
        val payeeWording: PayeeWording = PayeeWording.AT,
        val amountMinor: Long,
        val category: Category,
        val account: PaymentAccount?,
        val paidWith: PaidWith,
        val scope: ExpenseScope,
        val month: YearMonth,
        val monthTotalMinor: Long,
        val custom: CustomCategory? = null,
        val currency: String = Expense.INR,
        val app: PaymentApp? = null,
        val photoNotKept: Boolean = false,
        val phoneFull: Boolean = false,
        val income: Boolean = false,
    ) : ExpenseAddedUiState
}

/** Everything the person can do on Expense added. */
sealed interface ExpenseAddedEvent {
    /** "Done": back to Home. */
    data object Done : ExpenseAddedEvent

    /** "Undo": take the Add back. */
    data object Undo : ExpenseAddedEvent

    /** The expense row was tapped: open Expense detail. */
    data object OpenExpense : ExpenseAddedEvent
}

/**
 * Expense added for [expenseId]: the success screen after Add to expenses or Add expense.
 *
 * @param expenseId the expense just added.
 * @param expenses where the expense and the month total are read.
 * @param clock for the time zone of the month.
 * @param photoNotKept 1.0.0 part F4: Add expense could not keep the photo although Keep this photo was on, as it is by
 * default (the route's flag).
 * @param phoneFull with [photoNotKept]: because the phone is full.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseAddedViewModel(
    private val expenseId: Long,
    private val expenses: ExpenseRepository,
    private val clock: Clock,
    private val photoNotKept: Boolean = false,
    private val phoneFull: Boolean = false,
) : ViewModel() {
    private val undone = MutableStateFlow<ExpenseAddedUiState.Undone?>(null)

    /** True while Undo writes; the expense may vanish first, and the screen keeps showing it until Undo is done. */
    private val undoing = MutableStateFlow(false)

    /** The expense as last shown, kept for the moment [undoing] is true. */
    private var lastShown: ExpenseAddedUiState.Shown? = null

    private val shown = expenses.observe(expenseId).flatMapLatest { row ->
        val expense = row?.expense
        // 1.0.0 part I (S22): "Add income" stores money in with an income category.
        val income = expense != null && expense.direction == Direction.CREDIT && expense.category.isIncome
        if (expense == null || (income && expense.status != ExpenseStatus.ADDED)) {
            // An income deleted on its page stays as a row that is not counted: it is in no month's income any more.
            flowOf(ExpenseAddedUiState.Gone)
        } else {
            val month = YearMonth.from(expense.occurredAt.atZone(clock.zone))
            // The saved row's own currency (1.0.0, spec-G.md R6), not the open one: what it adds to is in its currency.
            val currency = OpenCurrency.of(expense.currency, setOf(expense.currency))
            (if (income) expenses.observeMonthIncome(month, currency) else expenses.observeMonthTotal(month, currency)).map { total ->
                ExpenseAddedUiState.Shown(
                    expenseId = expense.id,
                    merchant = expense.payee,
                    payeeWording = expense.payeeWording(),
                    amountMinor = expense.amountMinor,
                    category = expense.category,
                    account = PaymentAccount.from(row.account),
                    paidWith = expense.paidWith,
                    scope = expense.scope,
                    month = month,
                    monthTotalMinor = total,
                    custom = row.customCategory,
                    currency = expense.currency,
                    app = PaymentApps.of(expense.notificationApp),
                    photoNotKept = photoNotKept,
                    phoneFull = photoNotKept && phoneFull,
                    income = income,
                )
            }
        }
    }

    /** The screen's state. */
    val state: StateFlow<ExpenseAddedUiState> = combine(shown, undone, undoing) { shown, undone, undoing ->
        when {
            undone != null -> undone
            undoing && shown !is ExpenseAddedUiState.Shown -> lastShown ?: shown
            else -> shown.also { if (it is ExpenseAddedUiState.Shown) lastShown = it }
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ExpenseAddedUiState.Loading)

    /** Handles what the person did. Done and OpenExpense are handled by the caller and ignored here. */
    fun onEvent(event: ExpenseAddedEvent) {
        when (event) {
            ExpenseAddedEvent.Undo -> undo()
            ExpenseAddedEvent.Done, ExpenseAddedEvent.OpenExpense -> Unit
        }
    }

    private fun undo() {
        if (undone.value != null || undoing.value) return
        undoing.value = true
        viewModelScope.launch {
            val expense = expenses.get(expenseId)
            if (expense == null) {
                undoing.value = false
                return@launch
            }
            val fromSms = expense.source == ExpenseSource.SMS
            when {
                fromSms && expense.status == ExpenseStatus.ADDED -> expenses.undoAdd(expenseId)
                !fromSms -> expenses.delete(expenseId)
            }
            undone.value = ExpenseAddedUiState.Undone(expenseId, backToForm = fromSms)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
