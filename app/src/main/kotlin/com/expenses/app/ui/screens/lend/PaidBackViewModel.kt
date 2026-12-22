package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.lend.DebitRepayment
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Paid back (result) of a payment (1.0.0, build/keep/v1.0.0/spec-E.md E 119, E 120) shows. */
sealed interface PaidBackUiState {
    /** What the payment paid back is being read. */
    data object Loading : PaidBackUiState

    /** The payment pays nothing back any more (taken back elsewhere): the screen offers to go back. */
    data object Gone : PaidBackUiState

    /** Undo took the payment back: the caller goes back. */
    data object Undone : PaidBackUiState

    /**
     * "You paid Sneha back" (every loan it went to is given back: the tick) or "₹2,000 given back to Sneha" (the
     * half-filled circle), what it did to the loans, what became of the rest, that the payment is left out of its
     * month's spending, and the lender's row.
     *
     * @param friend the lender's short name.
     * @param initial the letter in the avatar.
     * @param avatarColor the avatar's colour.
     * @param placedMinor what went to borrowed loans.
     * @param allRepaid true when every loan it went to is given back now.
     * @param line what it did to the loans ([RepaidLine]'s three cases, in the borrowed words).
     * @param rest what became of the part above everything owed, or null when there was none.
     * @param stillToGiveMinor everything still to give back to the lender now: 0 shows the Settled row "nothing still to
     * give back".
     * @param lentOutMinor everything the lender still owes the person now (the Lent side), for the row when the rest
     * was lent to them.
     * @param paymentMinor the whole payment ("₹4,000 is left out of your November spending.").
     * @param month the payment's month.
     * @param today the day today, for the years of the loans' days.
     * @param currency the payment's currency, the one of its loans.
     */
    @Immutable
    data class Shown(
        val friend: String,
        val initial: String,
        val avatarColor: AvatarColor,
        val placedMinor: Long,
        val allRepaid: Boolean,
        val line: RepaidLine,
        val rest: PaidBackRest?,
        val stillToGiveMinor: Long,
        val lentOutMinor: Long,
        val paymentMinor: Long,
        val month: YearMonth,
        val today: LocalDate,
        val currency: String = Expense.INR,
    ) : PaidBackUiState
}

/** What became of the part of a payment above everything still to give back (spec-E.md b8 3, E 118). */
@Immutable
sealed interface PaidBackRest {
    /** The rest. */
    val amountMinor: Long

    /** "Lent to Sneha": "The other ₹1,000 is now lent to Sneha.", and the row shows what Sneha owes. */
    data class Lent(override val amountMinor: Long) : PaidBackRest

    /** "Not a loan": "The other ₹1,000 is not counted anywhere.". */
    data class NotCounted(override val amountMinor: Long) : PaidBackRest
}

/** Everything the person can do on Paid back (result) of a payment. */
sealed interface PaidBackEvent {
    /** "Done": back to where the person started. Handled by the caller. */
    data object Done : PaidBackEvent

    /** "Undo": the payment goes back as it was ([LendRepository.unmarkDebit]), without asking. */
    data object Undo : PaidBackEvent

    /** "See everything you lent and borrowed": open the section. Handled by the caller. */
    data object SeeLent : PaidBackEvent
}

/**
 * Paid back (result) for the payment [debitId] (spec-E.md E 119, E 120, b8 7, b9): what it gave back, read from its
 * parts ([LendRepository.observeDebitRepayment]), and Undo, which takes every part and the lent rest back and puts the
 * payment back as it was ([LendRepository.unmarkDebit]).
 *
 * @param expenses where the payment is read, for its amount and month.
 * @param loans the parts, the lender's totals, and Undo.
 * @param clock for today's year and the payment's month.
 * @param groupColors the avatar colours of the person's groups, so a group friend has the colour they have there.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PaidBackViewModel(
    private val debitId: Long,
    expenses: ExpenseRepository,
    private val loans: LendRepository,
    private val clock: Clock,
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    /** Undo was tapped: once the parts are gone the screen is [PaidBackUiState.Undone], never Gone. */
    private val undoing = MutableStateFlow(false)

    private val colors = combine(loans.observePeopleByFirstLent(), groupColors) { people, groups -> lendAvatarColors(people, groups) }

    private val payment = expenses.observe(debitId).map { it?.expense }

    /** What each person still owes the person on the Lent side, in the payment's currency. */
    private val lentOut: Flow<Map<Long, Long>> = payment.map { it?.currency ?: Expense.INR }.distinctUntilChanged()
        .flatMapLatest { currency ->
            loans.observePeople(LoanDirection.LENT, currency).map { rows -> rows.associate { it.person.id to it.outMinor } }
        }

    /** The screen's state. */
    val state: StateFlow<PaidBackUiState> = combine(
        loans.observeDebitRepayment(debitId),
        payment,
        colors,
        lentOut,
        undoing,
    ) { repaid, payment, avatars, lentOut, undoing ->
        when {
            repaid == null && undoing -> PaidBackUiState.Undone
            repaid == null -> PaidBackUiState.Gone
            else -> shownOf(repaid, payment, avatars[repaid.person.id] ?: AvatarColor.Green, lentOut[repaid.person.id] ?: 0)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), PaidBackUiState.Loading)

    /** Handles Undo. Done and See everything you lent and borrowed are handled by the caller. */
    fun onEvent(event: PaidBackEvent) {
        if (event != PaidBackEvent.Undo || undoing.value) return
        undoing.value = true
        viewModelScope.launch { loans.unmarkDebit(debitId) }
    }

    private fun shownOf(repaid: DebitRepayment, payment: Expense?, avatar: AvatarColor, lentOutMinor: Long): PaidBackUiState.Shown {
        val single = repaid.parts.singleOrNull()
        val line = when {
            single == null -> RepaidLine.Spread(repaid.parts.map { PartFace(it.amountMinor, it.view.loan.lentOn) })
            single.view.status == LoanStatus.REPAID -> RepaidLine.InFull(single.view.loan.amountMinor, single.view.loan.lentOn)
            else -> RepaidLine.StillOut(single.view.outMinor, single.view.loan.amountMinor, single.view.loan.lentOn)
        }
        val paymentMinor = payment?.amountMinor ?: (repaid.placedMinor + (repaid.extraLoan?.loan?.amountMinor ?: 0))
        val restMinor = (paymentMinor - repaid.placedMinor).coerceAtLeast(0)
        val first = repaid.parts.first().view.loan
        return PaidBackUiState.Shown(
            friend = repaid.shortName,
            initial = initialOf(repaid.person.name),
            avatarColor = avatar,
            placedMinor = repaid.placedMinor,
            allRepaid = repaid.allRepaid,
            line = line,
            rest = when {
                repaid.extraLoan != null -> PaidBackRest.Lent(repaid.extraLoan.loan.amountMinor)
                restMinor > 0 -> PaidBackRest.NotCounted(restMinor)
                else -> null
            },
            stillToGiveMinor = repaid.personOutMinor,
            lentOutMinor = lentOutMinor,
            paymentMinor = paymentMinor,
            month = payment?.let { YearMonth.from(it.occurredAt.atZone(clock.zone)) } ?: YearMonth.from(first.lentOn),
            today = LocalDate.now(clock),
            currency = payment?.currency ?: first.currency,
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
