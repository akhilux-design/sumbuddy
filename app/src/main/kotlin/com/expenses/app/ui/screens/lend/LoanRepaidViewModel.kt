package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.lend.CreditRepayment
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Paid back (result) (design/spec/screens/03-getting-paid-back 91, 92, 94, 95) shows. */
sealed interface LoanRepaidUiState {
    /** The repayment is being read. */
    data object Loading : LoanRepaidUiState

    /** The money in is no repayment any more (taken back elsewhere): the screen offers to go back. */
    data object Gone : LoanRepaidUiState

    /** Undo took the repayment back: the caller goes back. */
    data object Undone : LoanRepaidUiState

    /**
     * "Priya paid you back" (every loan it went to is repaid: the tick) or "₹2,000 back from Rahul" (the half-filled
     * circle), what it did to the loans, what is left as plain money in, and the friend's row with what they still owe.
     *
     * @param friend the friend's short name.
     * @param initial the letter in the avatar.
     * @param avatarColor the avatar's colour.
     * @param placedMinor what went to loans.
     * @param allRepaid true when every loan it went to is repaid now.
     * @param line what it did to the loans.
     * @param leftoverMinor what stays plain money in ("The other ₹500 stays as money in."), 0 for none.
     * @param stillOutMinor everything the friend still owes now: 0 shows the Settled row "nothing still out".
     * @param today the day today, for the years of the loans' days.
     * @param currency 1.0.0: the money in's currency, the one of its loans (spec-G.md b10).
     */
    @Immutable
    data class Shown(
        val friend: String,
        val initial: String,
        val avatarColor: AvatarColor,
        val placedMinor: Long,
        val allRepaid: Boolean,
        val line: RepaidLine,
        val leftoverMinor: Long,
        val stillOutMinor: Long,
        val today: LocalDate,
        val currency: String = Expense.INR,
    ) : LoanRepaidUiState
}

/** What money in did to the loans, as Paid back (result) says it. */
@Immutable
sealed interface RepaidLine {
    /** One loan, now repaid: "The ₹2,500 lent on 16 Nov is repaid in full." (B 39). */
    data class InFull(val loanMinor: Long, val lentOn: LocalDate) : RepaidLine

    /** One loan, part of it back: "₹3,000 of the ₹5,000 lent on 12 Nov is still to come back." (B 40). */
    data class StillOut(val outMinor: Long, val loanMinor: Long, val lentOn: LocalDate) : RepaidLine

    /** Several loans: "₹5,000 repays the loan of 12 Nov. ₹1,000 goes to the loan of 14 Nov." (B 44, B 45). */
    data class Spread(val parts: List<PartFace>) : RepaidLine
}

/** Everything the person can do on Paid back (result). */
sealed interface LoanRepaidEvent {
    /** "Done": back to where the person came from. Handled by the caller. */
    data object Done : LoanRepaidEvent

    /** "Undo": the money in is plain money in again ([LendRepository.unmarkCredit]). */
    data object Undo : LoanRepaidEvent

    /** "See everything you lent": open the Lent section. Handled by the caller. */
    data object SeeLent : LoanRepaidEvent
}

/**
 * Paid back (result) for the money in [creditId] (B 39, B 40, B 44, B 45): what it repaid, read from its repayments
 * (spec b5), and Undo, which removes every part made from it (the money in is plain money in again).
 *
 * @param expenses where the money in is read, for what was left over.
 * @param loans the repayments, and Undo.
 * @param clock for today's year.
 * @param groupColors the avatar colours of the person's groups, so a group friend has the colour they have there.
 */
class LoanRepaidViewModel(
    private val creditId: Long,
    expenses: ExpenseRepository,
    private val loans: LendRepository,
    private val clock: Clock,
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    /** Undo was tapped: once the repayment is gone the screen is [LoanRepaidUiState.Undone], never Gone. */
    private val undoing = MutableStateFlow(false)

    private val colors = combine(loans.observePeopleByFirstLent(), groupColors) { people, groups -> lendAvatarColors(people, groups) }

    /** The screen's state. */
    val state: StateFlow<LoanRepaidUiState> = combine(
        loans.observeCreditRepayment(creditId),
        expenses.observe(creditId),
        colors,
        undoing,
    ) { repaid, credit, avatars, undoing ->
        when {
            repaid == null && undoing -> LoanRepaidUiState.Undone
            repaid == null -> LoanRepaidUiState.Gone
            else -> shownOf(repaid, credit?.expense?.amountMinor ?: repaid.placedMinor, avatars[repaid.person.id] ?: AvatarColor.Green)
                .copy(currency = credit?.expense?.currency ?: repaid.parts.first().view.loan.currency)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LoanRepaidUiState.Loading)

    /** Handles Undo. Done and See everything you lent are handled by the caller. */
    fun onEvent(event: LoanRepaidEvent) {
        if (event != LoanRepaidEvent.Undo || undoing.value) return
        undoing.value = true
        viewModelScope.launch { loans.unmarkCredit(creditId) }
    }

    private fun shownOf(repaid: CreditRepayment, creditMinor: Long, avatar: AvatarColor): LoanRepaidUiState.Shown {
        val single = repaid.parts.singleOrNull()
        val line = when {
            single == null -> RepaidLine.Spread(repaid.parts.map { PartFace(it.amountMinor, it.view.loan.lentOn) })
            single.view.status == LoanStatus.REPAID -> RepaidLine.InFull(single.view.loan.amountMinor, single.view.loan.lentOn)
            else -> RepaidLine.StillOut(single.view.outMinor, single.view.loan.amountMinor, single.view.loan.lentOn)
        }
        return LoanRepaidUiState.Shown(
            friend = repaid.shortName,
            initial = initialOf(repaid.person.name),
            avatarColor = avatar,
            placedMinor = repaid.placedMinor,
            allRepaid = repaid.allRepaid,
            line = line,
            leftoverMinor = (creditMinor - repaid.placedMinor).coerceAtLeast(0),
            stillOutMinor = repaid.personOutMinor,
            today = LocalDate.now(clock),
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
