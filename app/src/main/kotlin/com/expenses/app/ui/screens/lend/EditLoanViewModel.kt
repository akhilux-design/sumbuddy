package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDetail
import com.expenses.app.lend.PickerPerson
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.state.keepForm
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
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
 * Edit loan for [loanId] (design/spec/screens/03-getting-paid-back 71, 74, 76; spec b4, b8). Who and the note can
 * always change; moving a loan to another person moves its repayments too. A loan made from a payment keeps the
 * payment's amount and day, shown read-only (C 76), and its picker has no Name field; a loan added by hand has every
 * field of Add a loan (C 77), and its amount cannot be less than what is already back ("Rahul has already paid back
 * ₹2,000. The loan cannot be less."). "Save changes" writes ([LendRepository.editLoan]) and goes back to the loan.
 *
 * "Delete loan" asks first: "Delete this loan?" for a loan by hand or one whose payment is no longer on this phone
 * (C 78); "Not lent after all?" for a loan from a payment still here (A 15), which goes back to the status it had. Then
 * the loan and its repayments go ([LendRepository.deleteLoan]) and the screen leaves past the loan's page.
 *
 * @param loans where the loan is read and written and the people are read.
 * @param clock for today.
 * @param savedState where the form is kept while Android stops the app.
 * @param groupColors the avatar colours of the person's groups.
 */
class EditLoanViewModel(
    private val loanId: Long,
    private val loans: LendRepository,
    private val clock: Clock,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    /** What the screen reads once when it opens: the loan as it was, and the people. */
    private data class Opened(val detail: LoanDetail, val people: List<PickerPerson>)

    /** How the screen ends: saved, or deleted (from the moment the delete is written). */
    private enum class Outcome { SAVED, DELETING }

    private val opened = MutableStateFlow<Opened?>(null)
    private val input = MutableStateFlow<LoanFormInput?>(null)
    private val deleting = MutableStateFlow(false)
    private val outcome = MutableStateFlow<Outcome?>(null)

    /** True when the loan was already gone when the screen opened. */
    private val goneAtOpen = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            val detail = loans.observeLoan(loanId).first()
            if (detail == null) {
                goneAtOpen.value = true
                return@launch
            }
            val loan = detail.loan
            // The picker reads the loan's own side and currency: what is still out on each person, in the loan's money.
            val people = loans.pickerPeople(payee = null, vpa = null, direction = loan.direction, currency = loan.currency)
            input.value = LoanFormInput.restore(savedState, today()) ?: LoanFormInput(
                amountText = LoanForms.fieldText(loan.amountMinor, loan.currency),
                chosenKey = PickerChoices.keyOfPerson(detail.person.id),
                date = loan.lentOn,
                note = loan.note.orEmpty(),
            )
            opened.value = Opened(detail, people)
            savedState.keepForm(viewModelScope, input) { it?.saveTo(this) }
        }
    }

    /** The screen's state. */
    val state: StateFlow<EditLoanUiState> = combine(
        combine(opened, input, ::Pair),
        loans.observeLoan(loanId),
        combine(deleting, outcome, goneAtOpen, ::Triple),
        loans.observePeopleByFirstLent(),
        groupColors,
    ) { (opened, input), now, (deleting, outcome, goneAtOpen), lentTo, colors ->
        when {
            outcome == Outcome.SAVED -> EditLoanUiState.Saved
            outcome == Outcome.DELETING && now == null -> EditLoanUiState.Deleted
            goneAtOpen -> EditLoanUiState.Gone
            opened == null || input == null -> EditLoanUiState.Loading
            now == null -> EditLoanUiState.Gone
            else -> EditLoanUiState.Form(
                form = input.form(opened.people, lentTo, colors, today(), opened.detail.loan.currency),
                fromPayment = if (now.view.byHand) null else FromPayment(now.loan.amountMinor, now.loan.lentOn, now.view.sourceOf()),
                deleting = if (deleting) questionOf(now) else null,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), EditLoanUiState.Loading)

    /** Handles what the person did. Back is handled by the caller. */
    fun onEvent(event: LoanFormEvent) {
        when (event) {
            LoanFormEvent.Submit -> save()
            LoanFormEvent.Delete -> if (state.value is EditLoanUiState.Form) deleting.value = true
            LoanFormEvent.DismissDelete -> deleting.value = false
            LoanFormEvent.ConfirmDelete -> delete()
            else -> {
                val opened = opened.value ?: return
                input.update { it?.after(event, opened.people, today(), opened.detail.loan.currency) }
            }
        }
    }

    private fun save() {
        val now = input.value ?: return
        val shown = state.value as? EditLoanUiState.Form ?: return
        val listed = opened.value?.people ?: return
        val friend = opened.value?.detail?.shortName ?: return
        if (now.saving || outcome.value != null) return
        val byHand = shown.fromPayment == null
        val who = now.choice(listed)
        val read = if (byHand) LoanForms.read(now.amountText, shown.form.currency) else null
        val amount = (read as? LoanForms.Result.Amount)?.minor
        input.update { it?.copy(saving = true) }
        viewModelScope.launch {
            val back = loans.observeLoan(loanId).first()?.view?.backMinor ?: 0
            val error = (read as? LoanForms.Result.Wrong)?.error
                ?: if (amount != null && amount < back) AmountError.BelowBack(friend, back) else null
            if (error != null || who == null) {
                input.update { it?.copy(saving = false, amountError = error, showPersonError = who == null, refused = it.refused + 1) }
                return@launch
            }
            input.update { it?.copy(amountError = null, showPersonError = false) }
            val saved = loans.editLoan(loanId, who, amount, if (byHand) minOf(now.date, today()) else null, now.note)
            if (saved) {
                outcome.value = Outcome.SAVED
            } else {
                input.update { it?.copy(saving = false, refused = it.refused + 1) }
            }
        }
    }

    private fun delete() {
        if (!deleting.value || outcome.value != null) return
        // Set first, so the moment the loan is gone the screen leaves past its page (not just back to it).
        outcome.value = Outcome.DELETING
        deleting.value = false
        viewModelScope.launch { loans.deleteLoan(loanId) }
    }

    /** The question of "Delete loan" for the loan as it is now. */
    private fun questionOf(now: LoanDetail): DeleteQuestion {
        val loan = now.loan
        val before = loan.priorStatus
        return if (before == null || now.view.payment == null) {
            DeleteQuestion.ByHand(now.shortName, loan.amountMinor, loan.lentOn, now.repayments.size)
        } else {
            DeleteQuestion.NotLent(now.shortName, loan.amountMinor, YearMonth.from(loan.lentOn), before, now.repayments.size)
        }
    }

    private fun today(): LocalDate = LocalDate.now(clock)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
