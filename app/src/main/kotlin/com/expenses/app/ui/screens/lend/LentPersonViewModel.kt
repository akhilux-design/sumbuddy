package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.payee
import com.expenses.app.lend.LendReminder
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.LoanView
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.format.payeeWording
import com.expenses.app.ui.screens.payment.PaymentAccount
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What a person's page in Lent (design/spec/screens/03-getting-paid-back 42, 45) shows. */
@Immutable
sealed interface LentPersonUiState {
    /** The person is being read. */
    data object Loading : LentPersonUiState

    /** They have no loan any more (the last one was deleted, or "Not lent"): the caller goes back to Lent. */
    data object Gone : LentPersonUiState

    /**
     * Their card and their loans.
     *
     * @param personId who.
     * @param fullName their whole name, for the top bar ("Rahul Menon").
     * @param shortName their short name, for the card and the footer ("RAHUL STILL OWES YOU", "Remind Rahul").
     * @param outMinor what they still owe: above 0 shows the green card and "Remind Rahul"; 0 the grey card
     * "KIRAN HAS PAID YOU BACK" with no footer.
     * @param lentMinor the sum of their loans.
     * @param backMinor the sum of their repayments.
     * @param loans their loans, newest first (day, then id).
     * @param today today, for the years of the loans' days.
     * @param reminding true while the reminder sheet is open (C 72).
     * @param currency 1.0.0: the open currency, the one of every amount here (an ISO 4217 code).
     */
    @Immutable
    data class Shown(
        val personId: Long,
        val fullName: String,
        val shortName: String,
        val outMinor: Long,
        val lentMinor: Long,
        val backMinor: Long,
        val loans: List<PersonLoan>,
        val today: LocalDate,
        val reminding: Boolean = false,
        val currency: String = Expense.INR,
    ) : LentPersonUiState {
        /** True while something is still to come back: the footer shows "Remind Rahul". */
        val canRemind: Boolean get() = outMinor > 0

        /**
         * The reminder "Remind Rahul" sends (C 72): about the one loan still open, or about everything still out when
         * several are; null when nothing is out.
         */
        val reminder: LendReminder?
            get() = LendReminder.forPerson(
                shortName,
                loans.filter { it.outMinor > 0 }.map { LendReminder.OpenFace(it.amountMinor, it.lentOn, it.outMinor) },
                today,
                currency,
            )
    }
}

/**
 * One loan on a person's page, as Loan Row shows it: the note (or "Loan"), the day and how it was made, the amount and
 * the Loan Status.
 *
 * @param loanId the loan, for its page.
 * @param note the loan's note, or null for "Loan".
 * @param amountMinor the loan's amount.
 * @param lentOn the day it was lent.
 * @param status where it stands.
 * @param outMinor what is still out on it.
 * @param source how it was made: by hand, from a payment (with its account and how it was paid), or from a payment no
 * longer on this phone.
 */
@Immutable
data class PersonLoan(
    val loanId: Long,
    val note: String?,
    val amountMinor: Long,
    val lentOn: LocalDate,
    val status: LoanStatus,
    val outMinor: Long,
    val source: LoanSource,
)

/** Where a loan came from (C 62 to C 66). */
@Immutable
sealed interface LoanSource {
    /** Added by hand: "by hand", "Added by hand" / "No payment behind it". */
    data object ByHand : LoanSource

    /**
     * Marked as lent on a payment still on this phone.
     *
     * @param expenseId the payment, for its Expense detail.
     * @param payee who was paid (the name, else the UPI ID), or null when the payment names nobody.
     * @param payeeWording how the amount and [payee] read together ("₹2,500 to Priya Nair").
     * @param account the account it was paid from, or null.
     * @param paidWith how it was paid, said when there is no account.
     * @param app 1.0.0 part A: the listed app whose notification the payment was read from, or null; named when there
     * is no account ("The payment · Google Pay").
     */
    data class Payment(
        val expenseId: Long,
        val payee: String?,
        val payeeWording: PayeeWording,
        val account: PaymentAccount?,
        val paidWith: PaidWith,
        val app: PaymentApp? = null,
    ) : LoanSource

    /** Made from a payment that is no longer on this phone (C 66). */
    data object PaymentGone : LoanSource
}

/** Everything the person can do on a person's page. */
sealed interface LentPersonEvent {
    /** The back button. Handled by the caller. */
    data object Back : LentPersonEvent

    /** A loan's row: open its page. Handled by the caller. */
    data class OpenLoan(val loanId: Long) : LentPersonEvent

    /** "Add" in the top bar: Add a loan with this person chosen (C 73). Handled by the caller. */
    data object AddLoan : LentPersonEvent

    /** "Remind Rahul": the reminder sheet for this person (C 72). */
    data object Remind : LentPersonEvent

    /** "Share reminder": the caller opens Android's share sheet with [text]; the sheet closes. */
    data class ShareReminder(val text: String) : LentPersonEvent

    /** "Cancel", Back, a tap on the scrim or a drag down: the reminder sheet closes. */
    data object CloseRemind : LentPersonEvent
}

/**
 * A person's page in Lent for [personId] (C 60, C 61): what they still owe, what was lent and what came back, and their
 * loans, newest first. Once they have no loan left it is [LentPersonUiState.Gone] (spec "Behaviour not drawn": the app
 * goes back to Lent).
 *
 * @param loans everything lent.
 * @param clock for today, so the loans' days carry a year only when it is not this one.
 * @param openCurrency 1.0.0: the open currency (`SettingsRepository.openCurrency`; rupees until part G): the person's
 * lent loans in it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LentPersonViewModel(
    personId: Long,
    loans: LendRepository,
    private val clock: Clock,
    openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
) : ViewModel() {
    /** True while the reminder sheet is open. */
    private val reminding = MutableStateFlow(false)

    /** The person's lent loans in the open currency (1.0.0): what the page and Remind sum (spec-E.md R5). */
    private val person = openCurrency.distinctUntilChanged().flatMapLatest { open ->
        loans.observePerson(personId, open.code).map { open.code to it }
    }

    /** The screen's state; [LentPersonUiState.Loading] until the first read. */
    val state: StateFlow<LentPersonUiState> = combine(person, reminding) { (currency, detail), reminding ->
        if (detail == null) {
            LentPersonUiState.Gone
        } else {
            LentPersonUiState.Shown(
                personId = detail.person.id,
                fullName = detail.person.name,
                shortName = detail.shortName,
                outMinor = detail.outMinor,
                lentMinor = detail.lentMinor,
                backMinor = detail.backMinor,
                loans = detail.loans.map { it.toPersonLoan() },
                today = LocalDate.now(clock),
                // Nothing out (paid back meanwhile): the sheet has nothing to say.
                reminding = reminding && detail.outMinor > 0,
                currency = currency,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LentPersonUiState.Loading)

    /** Handles what the person did. Back, a loan's row, Add and the sharing of the reminder are the caller's. */
    fun onEvent(event: LentPersonEvent) {
        when (event) {
            LentPersonEvent.Remind -> if ((state.value as? LentPersonUiState.Shown)?.canRemind == true) reminding.value = true
            is LentPersonEvent.ShareReminder, LentPersonEvent.CloseRemind -> reminding.value = false
            LentPersonEvent.Back, is LentPersonEvent.OpenLoan, LentPersonEvent.AddLoan -> Unit
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/** This loan as a person's page and the loan page show it. */
internal fun LoanView.toPersonLoan(): PersonLoan = PersonLoan(
    loanId = loan.id,
    note = loan.note,
    amountMinor = loan.amountMinor,
    lentOn = loan.lentOn,
    status = status,
    outMinor = outMinor,
    source = sourceOf(),
)

/** Where this loan came from: by hand, its payment, or a payment no longer on this phone. */
internal fun LoanView.sourceOf(): LoanSource {
    val paid = payment
    return when {
        byHand -> LoanSource.ByHand
        paid == null -> LoanSource.PaymentGone
        else -> LoanSource.Payment(
            expenseId = paid.expense.id,
            payee = paid.expense.payee?.takeIf { it.isNotBlank() },
            payeeWording = paid.expense.payeeWording(),
            account = PaymentAccount.from(paid.account),
            paidWith = paid.expense.paidWith,
            app = PaymentApps.of(paid.expense.notificationApp),
        )
    }
}
