package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.payee
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PickerPerson
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.state.keepForm
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Add a loan (design/spec/screens/03-getting-paid-back 65, 66, 68; spec b8, b9): money lent by hand, with no payment
 * behind it. It is never an expense and never counted. The amount (1 paisa to ₹1,00,00,000), who (the picker of Lent to
 * a friend, with nobody marked as named on a payment), the day (today at first, never after it) and an optional note.
 * "Add loan" refuses a blank or 0 amount ("Type an amount above ₹0.") and nobody chosen ("Choose who you lent it to."),
 * both at once; then it writes the loan ([LendRepository.addLoan]) and the screen moves on to the new loan's page.
 *
 * The people are read once, when the screen opens. With [personId] (Add on a person's page) that person is chosen to
 * start with. The form is kept in [savedState] while Android stops the app.
 *
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md b10, E 142, E 143): the Lent | Borrowed toggle, set to [initialSide]
 * (the side Add was opened from). The people of both sides are read at once, so the toggle moves at once; what was typed
 * and chosen stays. On the Borrowed side, while money in of the last 30 days could be the loan ([LendRepository
 * .recentUnlinkedMoneyIn]), "Came into your bank?" lists it, and a pick hands the money in to "Borrowed from a friend"
 * ([AddLoanUiState.OpenBorrow]), so the loan is linked to it.
 *
 * @param personId the person to choose at first, or null for nobody.
 * @param loans where the loan is written and the people are read.
 * @param clock for today.
 * @param groupColors the avatar colours of the person's groups.
 * @param openCurrency 1.0.0: the open currency (`SettingsRepository.openCurrency`; rupees until part G): the loan is in
 * it, and so is what the picker says is still out on each person.
 * @param initialSide 1.0.0 part E3: the side the form opens on ([com.expenses.app.ui.nav.AddLoan.side]).
 */
class AddLoanViewModel(
    personId: Long?,
    private val loans: LendRepository,
    private val clock: Clock,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
    private val openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
    initialSide: LoanDirection = LoanDirection.LENT,
) : ViewModel() {
    private val input = MutableStateFlow(
        LoanFormInput.restore(savedState, today())
            ?: LoanFormInput(date = today(), chosenKey = personId?.let(PickerChoices::keyOfPerson)),
    )

    /** 1.0.0: the side the form is on, kept while Android stops the app. */
    private val side = savedState.getStateFlow(SIDE_KEY, initialSide.name)

    /** 1.0.0: true while "Came into your bank?" is open. */
    private val pickingMoneyIn = savedState.getStateFlow(MONEY_IN_KEY, false)

    /** The people the picker lists on each side, read once; null until read. */
    private val people = MutableStateFlow<Map<LoanDirection, List<PickerPerson>>?>(null)

    /** 1.0.0: the money in "Came into your bank?" lists, read once with [people]. */
    private val moneyIn = MutableStateFlow<List<MoneyInRow>>(emptyList())

    /** The loan's currency: the open one, read once with [people] (1.0.0, spec-G.md b10). */
    private val currency = MutableStateFlow(Expense.INR)

    /** The new loan, once written; or (1.0.0) the money in picked, once picked. */
    private val added = MutableStateFlow<AddLoanUiState?>(null)

    init {
        savedState.keepForm(viewModelScope, input) { it.saveTo(this) }
        // What is still out on each person is in the open currency, the one the loan is written in (plan-1.0.md 1.3).
        viewModelScope.launch {
            val code = openCurrency.first().code
            currency.value = code
            moneyIn.value = loans.recentUnlinkedMoneyIn(MONEY_IN_DAYS, code).map { it.toMoneyInRow() }
            people.value = LoanDirection.entries.associateWith { loans.pickerPeople(payee = null, vpa = null, direction = it, currency = code) }
        }
    }

    /** The screen's state. */
    val state: StateFlow<AddLoanUiState> = combine(
        combine(input, side, pickingMoneyIn, ::Triple),
        combine(people, moneyIn, ::Pair),
        added,
        loans.observePeopleByFirstLent(),
        groupColors,
    ) { (input, sideName, picking), (listed, moneyIn), added, lentTo, colors ->
        val direction = directionOf(sideName)
        when {
            added != null -> added
            listed == null -> AddLoanUiState.Loading
            else -> AddLoanUiState.Form(
                form = input.form(listed.getValue(direction), lentTo, colors, today(), currency.value, direction, SideSwitch.Open),
                moneyIn = moneyIn,
                pickingMoneyIn = picking && direction == LoanDirection.BORROWED && moneyIn.isNotEmpty(),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AddLoanUiState.Loading)

    /** Handles what the person did. Back is handled by the caller; Delete does not apply here. */
    fun onEvent(event: LoanFormEvent) {
        when (event) {
            LoanFormEvent.Submit -> add()
            is LoanFormEvent.Side -> if (added.value == null) savedState[SIDE_KEY] = event.side.name
            LoanFormEvent.OpenMoneyIn -> if ((state.value as? AddLoanUiState.Form)?.showsMoneyIn == true) savedState[MONEY_IN_KEY] = true
            LoanFormEvent.CloseMoneyIn -> savedState[MONEY_IN_KEY] = false
            is LoanFormEvent.MoneyInPicked -> pickMoneyIn(event.expenseId)
            else -> {
                val listed = listedNow()
                input.update { it.after(event, listed, today(), currency.value) }
            }
        }
    }

    /** 1.0.0 (E 143): hands the picked money in to Borrowed from a friend, once. */
    private fun pickMoneyIn(expenseId: Long) {
        if (added.value != null || input.value.saving) return
        if (moneyIn.value.none { it.expenseId == expenseId }) return
        savedState[MONEY_IN_KEY] = false
        added.value = AddLoanUiState.OpenBorrow(expenseId)
    }

    private fun add() {
        val now = input.value
        val listed = people.value?.get(directionNow()) ?: return
        if (now.saving || added.value != null) return
        val code = currency.value
        val read = LoanForms.read(now.amountText, code)
        val who = now.choice(listed)
        if (read is LoanForms.Result.Wrong || who == null) {
            input.update {
                it.copy(
                    amountError = (read as? LoanForms.Result.Wrong)?.error,
                    showPersonError = who == null,
                    refused = it.refused + 1,
                )
            }
            return
        }
        val amount = (read as LoanForms.Result.Amount).minor
        val direction = directionNow()
        input.update { it.copy(saving = true, amountError = null, showPersonError = false) }
        viewModelScope.launch {
            // A loan typed by hand is in the open currency (1.0.0, spec-G.md b10), read with the people.
            val loanId = loans.addLoan(who, amount, minOf(now.date, today()), now.note, direction, code)
            if (loanId != null) {
                added.value = AddLoanUiState.Added(loanId)
            } else {
                // Refused by the repository (a name that is blank or too long once cleaned): say nobody is chosen.
                input.update { it.copy(saving = false, showPersonError = true, refused = it.refused + 1) }
            }
        }
    }

    private fun listedNow(): List<PickerPerson> = people.value?.get(directionNow()).orEmpty()

    private fun directionNow(): LoanDirection = directionOf(side.value)

    private fun directionOf(name: String): LoanDirection = LoanDirection.entries.firstOrNull { it.name == name } ?: LoanDirection.LENT

    private fun ExpenseWithAccount.toMoneyInRow() = MoneyInRow(
        expenseId = expense.id,
        payee = expense.payee?.takeIf { it.isNotBlank() },
        day = expense.occurredAt.atZone(clock.zone).toLocalDate(),
        amountMinor = expense.amountMinor,
        currency = expense.currency,
        account = PaymentAccount.from(account),
        paidWith = expense.paidWith,
        app = PaymentApps.of(expense.notificationApp),
    )

    private fun today(): LocalDate = LocalDate.now(clock)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val SIDE_KEY = "loan_side"
        const val MONEY_IN_KEY = "loan_money_in_open"

        /** "Money in of the last 30 days" (E 143). */
        const val MONEY_IN_DAYS = 30
    }
}
