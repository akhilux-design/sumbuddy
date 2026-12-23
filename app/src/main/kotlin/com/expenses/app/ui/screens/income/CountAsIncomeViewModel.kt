package com.expenses.app.ui.screens.income

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.IncomeRules
import com.expenses.app.data.income.OwnAccount
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.format.PayeeKinds
import com.expenses.parser.Banks
import com.expenses.parser.MoneyInKind
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Count as income sheet for money in [expenseId] (1.0.0 part I, build/keep/v1.0.0/spec-I.md b4; design/spec/v1.0.0
 * I 284 to I 287, I 295). Opened from money in's page and from Home's question; both get the same sheet.
 *
 * - **It checks first.** When it opens (also after Android stopped the app) and again on "Count as income", the money
 *   in must still be countable ([ExpenseRepository.incomeRefusal]): one gone, deleted, linked to a loan or counted
 *   meanwhile closes the sheet and nothing is written ([CountAsIncomeUiState.Closed]).
 * - **Where it starts.** Salary when the bank's words say salary, or when the money in is a bank transfer from a payer
 *   whose name reads as a company's and is not a bank's (the shape Home asks about); Interest when the words say
 *   interest; otherwise nothing is chosen. Words that say refund, reversal, cashback or a loan never start on a
 *   category. The words are read again in memory from the kept SMS ([hintOf]); a row read from a notification keeps no
 *   text and has none.
 * - **Every time.** Shown only when the money in has a payer name or a UPI ID and was not read from an email. On for
 *   Salary and Pocket money, off for Gift, Interest and Other income; it follows the chosen chip until the person
 *   touches the switch.
 * - **Nothing chosen.** "Count as income" then shows "Choose what kind of income it is." and writes nothing.
 * - **Counting** is one transaction ([ExpenseRepository.countAsIncome]): the category, Just me, and with Every time the
 *   payer rule. The money in leaves Home's question list ([forgetAsk]); what was there before goes to the screen below
 *   as text ([CountAsIncomeUiState.Counted]) for its Undo, with the time Home was asking since ([askedAt]) so Undo can
 *   put the question back.
 *
 * @param expenseId the money in.
 * @param expenses where it is read and counted.
 * @param clock for today's date and the time zone.
 * @param savedState where the chosen chip and a touched switch are kept while Android stops the app.
 * @param added the currencies the person added, rupees among them (`SettingsRepository.openCurrency`).
 * @param hintOf what the bank's words say the money in is, read again in memory (`MoneyInHints.of`, off the main
 * thread); never stored or logged.
 * @param payerOf the payer its kept SMS names, read again the same way (`MoneyInHints.payer`): "Every time" is kept under
 * that name too, so it holds for the payer's later money when the person changed "From" (W10 review, BW10-7).
 * @param firstName the person's first name from their profile, or null: a payer whose name holds it looks like their
 * own account.
 * @param askedAt when the money in arrived, while it is on Home's question list (`SettingsRepository.incomeAsks`); null
 * when it is not.
 * @param forgetAsk takes it off that list (`SettingsRepository.removeIncomeAsk`).
 */
class CountAsIncomeViewModel(
    private val expenseId: Long,
    private val expenses: ExpenseRepository,
    private val clock: Clock,
    private val savedState: SavedStateHandle,
    private val added: suspend () -> Set<String> = { setOf(Expense.INR) },
    private val hintOf: suspend (Expense) -> MoneyInKind? = { null },
    private val payerOf: suspend (Expense) -> String? = { null },
    private val firstName: suspend () -> String? = { null },
    private val askedAt: suspend (expenseId: Long) -> Instant? = { null },
    private val forgetAsk: suspend (expenseId: Long) -> Unit = {},
) : ViewModel() {
    private val shown = MutableStateFlow<CountAsIncomeUiState>(CountAsIncomeUiState.Loading)

    /** The sheet's state. */
    val state: StateFlow<CountAsIncomeUiState> = shown.asStateFlow()

    /** True once the person touched the switch: it then stops following the chosen chip. */
    private var everyTimeTouched = savedState.contains(EVERY_TIME_KEY)

    init {
        viewModelScope.launch { shown.value = load() }
    }

    /** Handles what the person did. Cancel is handled by the caller. */
    fun onEvent(event: CountAsIncomeEvent) {
        when (event) {
            is CountAsIncomeEvent.CategoryChosen -> choose(event.category)
            is CountAsIncomeEvent.EveryTimeChanged -> setEveryTime(event.on)
            CountAsIncomeEvent.Count -> count()
            CountAsIncomeEvent.Cancel -> Unit
        }
    }

    private suspend fun load(): CountAsIncomeUiState {
        val row = expenses.getWithAccount(expenseId)
        if (row == null || expenses.incomeRefusal(expenseId, added()) != null) return CountAsIncomeUiState.Closed
        val income = row.expense
        val hint = hintOf(income)
        val email = PaymentApps.readFromEmail(income)
        val zone = clock.zone
        val showsEveryTime = !email && IncomeRules.incomeKeys(income.counterparty, income.counterpartyVpa).isNotEmpty()
        val category = savedCategory() ?: startCategory(income, hint, email)
        val typed = expenses.typedIncomeNear(income.amountMinor, income.currency, income.occurredAt)
        val lines = buildList {
            typed?.let { add(IncomeSheetLine.TypedAlready(it.amountMinor, it.currency, it.occurredAt.atZone(zone).toLocalDate())) }
            if (hint in REFUND_WORDS) add(IncomeSheetLine.Refund)
            if (OwnAccount.looksLike(income.counterparty, income.counterpartyVpa, firstName())) add(IncomeSheetLine.OwnAccount)
            if (email) add(IncomeSheetLine.Email)
        }
        return CountAsIncomeUiState.Shown(
            amountMinor = income.amountMinor,
            currency = income.currency,
            payer = income.payee?.takeIf { it.isNotBlank() },
            day = income.occurredAt.atZone(zone).toLocalDate(),
            today = LocalDate.now(clock),
            category = category,
            showsEveryTime = showsEveryTime,
            everyTime = showsEveryTime && (savedState.get<Boolean>(EVERY_TIME_KEY) ?: CountAsIncomeRules.everyTimeFor(category)),
            lines = lines,
        )
    }

    /** The category the sheet starts on (see the class), or null for nothing chosen. */
    private fun startCategory(income: Expense, hint: MoneyInKind?, email: Boolean): Category? {
        val name = income.counterparty?.takeIf { it.isNotBlank() }
        return when {
            hint == MoneyInKind.SALARY -> Category.SALARY
            hint == MoneyInKind.INTEREST -> Category.INTEREST
            // A refund, a reversal, cashback, a loan paid out: never a guess.
            hint != null -> null
            !email && income.paidWith == PaidWith.BANK_TRANSFER && name != null &&
                PayeeKinds.nameIsShopOrCompany(name, income.counterpartyVpa) && Banks.fromText(name) == null -> Category.SALARY
            else -> null
        }
    }

    private fun savedCategory(): Category? =
        savedState.get<String>(CATEGORY_KEY)?.let { name -> Category.income.firstOrNull { it.name == name } }

    private fun choose(category: Category) {
        if (!category.isIncome) return
        savedState[CATEGORY_KEY] = category.name
        update { state ->
            state.copy(
                category = category,
                error = false,
                everyTime = state.showsEveryTime && if (everyTimeTouched) state.everyTime else CountAsIncomeRules.everyTimeFor(category),
            )
        }
    }

    private fun setEveryTime(on: Boolean) {
        val current = shown.value as? CountAsIncomeUiState.Shown ?: return
        if (!current.showsEveryTime || current.counting) return
        everyTimeTouched = true
        savedState[EVERY_TIME_KEY] = on
        update { it.copy(everyTime = on) }
    }

    private fun count() {
        val current = shown.value as? CountAsIncomeUiState.Shown ?: return
        if (current.counting) return
        val category = current.category
        if (category == null) {
            update { it.copy(error = true, refused = it.refused + 1) }
            return
        }
        update { it.copy(counting = true) }
        viewModelScope.launch {
            val asked = askedAt(expenseId)
            val everyTime = current.showsEveryTime && current.everyTime
            val readPayer = if (everyTime) expenses.get(expenseId)?.let { payerOf(it) } else null
            val before = expenses.countAsIncome(expenseId, category, everyTime, added = added(), readPayer = readPayer)
            shown.value = if (before == null) {
                CountAsIncomeUiState.Closed
            } else {
                forgetAsk(expenseId)
                CountAsIncomeUiState.Counted(before.copy(askedAt = asked).encode())
            }
        }
    }

    private fun update(change: (CountAsIncomeUiState.Shown) -> CountAsIncomeUiState.Shown) {
        shown.update { state -> if (state is CountAsIncomeUiState.Shown) change(state) else state }
    }

    private companion object {
        const val CATEGORY_KEY = "category"
        const val EVERY_TIME_KEY = "every_time"

        /** The words "This looks like a refund." stands for. */
        val REFUND_WORDS = setOf(MoneyInKind.REFUND, MoneyInKind.REVERSAL, MoneyInKind.CASHBACK)
    }
}
