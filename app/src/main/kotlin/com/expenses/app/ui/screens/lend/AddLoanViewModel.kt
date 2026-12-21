package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PickerPerson
import com.expenses.app.ui.components.AvatarColors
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
 * @param personId the person to choose at first, or null for nobody.
 * @param loans where the loan is written and the people are read.
 * @param clock for today.
 * @param groupColors the avatar colours of the person's groups.
 * @param openCurrency 1.0.0: the open currency (`SettingsRepository.openCurrency`; rupees until part G): the loan is in
 * it, and so is what the picker says is still out on each person.
 */
class AddLoanViewModel(
    personId: Long?,
    private val loans: LendRepository,
    private val clock: Clock,
    savedState: SavedStateHandle = SavedStateHandle(),
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
    private val openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
) : ViewModel() {
    private val input = MutableStateFlow(
        LoanFormInput.restore(savedState, today())
            ?: LoanFormInput(date = today(), chosenKey = personId?.let(PickerChoices::keyOfPerson)),
    )

    /** The people the picker lists, read once; null until read. */
    private val people = MutableStateFlow<List<PickerPerson>?>(null)

    /** The loan's currency: the open one, read once with [people] (1.0.0, spec-G.md b10). */
    private val currency = MutableStateFlow(Expense.INR)

    /** The new loan, once written. */
    private val added = MutableStateFlow<Long?>(null)

    init {
        savedState.keepForm(viewModelScope, input) { it.saveTo(this) }
        // What is still out on each person is in the open currency, the one the loan is written in (plan-1.0.md 1.3).
        viewModelScope.launch {
            val code = openCurrency.first().code
            currency.value = code
            people.value = loans.pickerPeople(payee = null, vpa = null, currency = code)
        }
    }

    /** The screen's state. */
    val state: StateFlow<AddLoanUiState> = combine(input, people, added, loans.observePeopleByFirstLent(), groupColors) { input, listed, added, lentTo, colors ->
        when {
            added != null -> AddLoanUiState.Added(added)
            listed == null -> AddLoanUiState.Loading
            else -> AddLoanUiState.Form(input.form(listed, lentTo, colors, today(), currency.value))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AddLoanUiState.Loading)

    /** Handles what the person did. Back is handled by the caller; Delete does not apply here. */
    fun onEvent(event: LoanFormEvent) {
        if (event == LoanFormEvent.Submit) {
            add()
            return
        }
        val listed = people.value.orEmpty()
        input.update { it.after(event, listed, today(), currency.value) }
    }

    private fun add() {
        val now = input.value
        val listed = people.value ?: return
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
        input.update { it.copy(saving = true, amountError = null, showPersonError = false) }
        viewModelScope.launch {
            // A loan typed by hand is in the open currency (1.0.0, spec-G.md b10), read with the people.
            val loanId = loans.addLoan(who, amount, minOf(now.date, today()), now.note, LoanDirection.LENT, code)
            if (loanId != null) {
                added.value = loanId
            } else {
                // Refused by the repository (a name that is blank or too long once cleaned): say nobody is chosen.
                input.update { it.copy(saving = false, showPersonError = true, refused = it.refused + 1) }
            }
        }
    }

    private fun today(): LocalDate = LocalDate.now(clock)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
