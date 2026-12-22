package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.lend.DebitRepayment
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDetail
import com.expenses.app.lend.LoanDirection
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
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md b10, E 144, E 145, E 149): a loan typed by hand has the Lent |
 * Borrowed toggle, which moves it to the other side while it has no repayment from a payment or money in; otherwise
 * the toggle is locked with the line that says why. A loan from money in or a payment, and the lent loan made from what
 * a paying-back payment paid over, have no toggle and a read-only amount and day. The people list the loan's person
 * first (a b5 addition, as C 77 lists Rahul first). "Delete loan" on a borrowed loan from money in asks "Not borrowed
 * after all?" (E 110); by hand, "Delete this loan?" says what happens to the payment it was given back with.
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
    /** What the screen reads once when it opens: the loan as it was, and the people of each side. */
    private data class Opened(val detail: LoanDetail, val people: Map<LoanDirection, List<PickerPerson>>)

    /** How the screen ends: saved, or deleted (from the moment the delete is written). */
    private enum class Outcome { SAVED, DELETING }

    private val opened = MutableStateFlow<Opened?>(null)
    private val input = MutableStateFlow<LoanFormInput?>(null)
    private val deleting = MutableStateFlow(false)
    private val outcome = MutableStateFlow<Outcome?>(null)

    /** 1.0.0: the side chosen on the toggle; null until the loan is read (then its own side). */
    private val side = MutableStateFlow<LoanDirection?>(null)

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
            val own = PickerChoices.keyOfPerson(detail.person.id)
            // The picker reads each side in the loan's currency: what is still out on each person, in the loan's money. The
            // loan's person comes first (spec-E.md E 144, a b5 addition).
            val people = LoanDirection.entries.associateWith { direction ->
                val listed = loans.pickerPeople(payee = null, vpa = null, direction = direction, currency = loan.currency)
                listed.filter { PickerChoices.pickerKeyOf(it) == own } + listed.filterNot { PickerChoices.pickerKeyOf(it) == own }
            }
            input.value = LoanFormInput.restore(savedState, today()) ?: LoanFormInput(
                amountText = LoanForms.fieldText(loan.amountMinor, loan.currency),
                chosenKey = own,
                date = loan.lentOn,
                note = loan.note.orEmpty(),
            )
            side.value = savedState.get<String>(SIDE_KEY)?.let { name -> LoanDirection.entries.firstOrNull { it.name == name } } ?: loan.direction
            opened.value = Opened(detail, people)
            savedState.keepForm(viewModelScope, input) { it?.saveTo(this) }
        }
    }

    /** The screen's state. */
    val state: StateFlow<EditLoanUiState> = combine(
        combine(opened, input, side, ::Triple),
        loans.observeLoanWithPayments(loanId),
        combine(deleting, outcome, goneAtOpen, ::Triple),
        loans.observePeopleByFirstLent(),
        groupColors,
    ) { (opened, input, chosenSide), (now, debits), (deleting, outcome, goneAtOpen), lentTo, colors ->
        when {
            outcome == Outcome.SAVED -> EditLoanUiState.Saved
            outcome == Outcome.DELETING && now == null -> EditLoanUiState.Deleted
            goneAtOpen -> EditLoanUiState.Gone
            opened == null || input == null || chosenSide == null -> EditLoanUiState.Loading
            now == null -> EditLoanUiState.Gone
            else -> {
                val switch = sideSwitchOf(now)
                // A loan that cannot move shows its own side, whatever was chosen before it got a payment's repayment.
                val direction = if (switch == SideSwitch.Open) chosenSide else now.loan.direction
                EditLoanUiState.Form(
                    form = input.form(opened.people.getValue(direction), lentTo, colors, today(), opened.detail.loan.currency, direction, switch),
                    fromPayment = fromPaymentOf(now),
                    deleting = if (deleting) questionOf(now, debits) else null,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), EditLoanUiState.Loading)

    /** Handles what the person did. Back is handled by the caller. */
    fun onEvent(event: LoanFormEvent) {
        when (event) {
            LoanFormEvent.Submit -> save()
            LoanFormEvent.Delete -> if (state.value is EditLoanUiState.Form) deleting.value = true
            LoanFormEvent.DismissDelete -> deleting.value = false
            LoanFormEvent.ConfirmDelete -> delete()
            is LoanFormEvent.Side -> {
                val shown = state.value as? EditLoanUiState.Form ?: return
                if (shown.form.side != SideSwitch.Open || outcome.value != null) return
                side.value = event.side
                savedState[SIDE_KEY] = event.side.name
                // An amount below what is back is worded by the side: say it again on the next save.
                input.update { it?.copy(amountError = null) }
            }
            else -> {
                val opened = opened.value ?: return
                val direction = (state.value as? EditLoanUiState.Form)?.form?.direction ?: opened.detail.loan.direction
                input.update { it?.after(event, opened.people.getValue(direction), today(), opened.detail.loan.currency) }
            }
        }
    }

    private fun save() {
        val now = input.value ?: return
        val shown = state.value as? EditLoanUiState.Form ?: return
        val listed = opened.value?.people?.get(shown.form.direction) ?: return
        val friend = opened.value?.detail?.shortName ?: return
        if (now.saving || outcome.value != null) return
        val byHand = shown.fromPayment == null
        val who = now.choice(listed)
        val read = if (byHand) LoanForms.read(now.amountText, shown.form.currency) else null
        val amount = (read as? LoanForms.Result.Amount)?.minor
        val direction = shown.form.direction.takeIf { shown.form.side == SideSwitch.Open }
        input.update { it?.copy(saving = true) }
        viewModelScope.launch {
            val back = loans.observeLoan(loanId).first()?.view?.backMinor ?: 0
            val error = (read as? LoanForms.Result.Wrong)?.error
                ?: if (amount != null && amount < back) AmountError.BelowBack(friend, back, shown.form.borrowed) else null
            if (error != null || who == null) {
                input.update { it?.copy(saving = false, amountError = error, showPersonError = who == null, refused = it.refused + 1) }
                return@launch
            }
            input.update { it?.copy(amountError = null, showPersonError = false) }
            val saved = loans.editLoan(loanId, who, amount, if (byHand) minOf(now.date, today()) else null, now.note, direction)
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

    /**
     * 1.0.0 (spec-E.md b10): no toggle for a loan from a payment or money in, nor for the lent loan made from a
     * paying-back payment's extra; by hand, open while it has no repayment from a payment or money in (as
     * [LendRepository.canChangeSide] decides), else locked.
     */
    private fun sideSwitchOf(now: LoanDetail): SideSwitch {
        val loan = now.loan
        return when {
            loan.priorStatus != null || loan.expenseId != null || loan.fromDebitId != null -> SideSwitch.Hidden
            now.repayments.any { it.repayment.creditExpenseId != null } -> SideSwitch.Locked
            else -> SideSwitch.Open
        }
    }

    /** The read-only amount of a loan from a payment or money in (C 76, E 145), or of a paying-back extra (E 149). */
    private fun fromPaymentOf(now: LoanDetail): FromPayment? {
        val loan = now.loan
        return when {
            !now.view.byHand -> FromPayment(loan.amountMinor, loan.lentOn, now.view.sourceOf(), borrowed = loan.direction == LoanDirection.BORROWED)
            loan.fromDebitId != null -> FromPayment(loan.amountMinor, loan.lentOn, now.view.sourceOf(), staysLentWith = now.shortName)
            else -> null
        }
    }

    /** The question of "Delete loan" for the loan as it is now. */
    private fun questionOf(now: LoanDetail, debits: Map<Long, DebitRepayment?>): DeleteQuestion {
        val loan = now.loan
        val before = loan.priorStatus
        val fromPayments = now.repayments.filter { it.repayment.creditExpenseId != null }
        val payments = fromPayments.mapNotNull { it.repayment.creditExpenseId }.distinct().size
        return when {
            // 1.0.0 (E 145): borrowed from money in still here: "Not borrowed after all?" (E 110).
            loan.direction == LoanDirection.BORROWED && before != null && now.view.payment != null ->
                DeleteQuestion.NotBorrowed(now.shortName, loan.amountMinor, now.repayments.size - fromPayments.size, payments)
            loan.direction == LoanDirection.BORROWED -> DeleteQuestion.ByHand(
                friend = now.shortName,
                amountMinor = loan.amountMinor,
                lentOn = loan.lentOn,
                repayments = now.repayments.size,
                borrowed = true,
                payment = fromPayments.firstNotNullOfOrNull { it.paymentOf(debits, loanId, clock) }.takeIf { payments == 1 },
                payments = payments,
            )
            before == null || now.view.payment == null -> DeleteQuestion.ByHand(
                friend = now.shortName,
                amountMinor = loan.amountMinor,
                lentOn = loan.lentOn,
                repayments = now.repayments.size,
                paidBackRest = loan.fromDebitId != null,
            )
            else -> DeleteQuestion.NotLent(now.shortName, loan.amountMinor, YearMonth.from(loan.lentOn), before, now.repayments.size)
        }
    }

    private fun today(): LocalDate = LocalDate.now(clock)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val SIDE_KEY = "loan_side"
    }
}
