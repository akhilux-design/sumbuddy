package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Lent (result) (design/spec/screens/02-everyday 261) and, 1.0.0, Borrowed (result) (spec-E.md E 108) show. */
sealed interface LoanAddedUiState {
    /** The loan is being read. */
    data object Loading : LoanAddedUiState

    /** The loan is not here (deleted elsewhere): the screen offers to go back. */
    data object Gone : LoanAddedUiState

    /** Undo took the loan back: the caller goes back. */
    data object Undone : LoanAddedUiState

    /**
     * "Lent to Priya", "₹2,500 is left out of your November spending.", and Priya's row with everything she still owes.
     *
     * @param name the friend's short name.
     * @param initial the letter in the avatar.
     * @param avatarColor the avatar's colour.
     * @param amountMinor the loan, in paise.
     * @param month the month the payment is left out of.
     * @param stillOutMinor everything the friend still owes now, this loan included.
     * @param currency 1.0.0: the loan's currency; [stillOutMinor] counts the friend's loans in it only (spec-G.md b10).
     * @param borrowed 1.0.0 (spec-E.md E 108): money in marked as borrowed: "Borrowed from Sneha", that money in is never
     * counted, and [stillOutMinor] is what is still to give back to the friend (the borrowed side only, never netted).
     */
    @Immutable
    data class Shown(
        val name: String,
        val initial: String,
        val avatarColor: AvatarColor,
        val amountMinor: Long,
        val month: YearMonth,
        val stillOutMinor: Long,
        val currency: String = Expense.INR,
        val borrowed: Boolean = false,
    ) : LoanAddedUiState
}

/** Everything the person can do on Lent (result). */
sealed interface LoanAddedEvent {
    /** "Done": back to where lending started. Handled by the caller. */
    data object Done : LoanAddedEvent

    /** "Undo": the payment is not lent after all, without asking ([LendRepository.deleteLoan]). */
    data object Undo : LoanAddedEvent

    /** "See everything you lent" (or, borrowed, "... lent and borrowed"): open the Lent section. Handled by the caller. */
    data object SeeLent : LoanAddedEvent
}

/**
 * Lent (result) for the loan [loanId] (A 13): what was lent, to whom, and what that friend still owes in all. Undo
 * puts the payment back as it was before (spec b3 5): the loan goes, and the payment waits, counts or stays ignored
 * again.
 *
 * 1.0.0 (spec-E.md b4, E 108): for a borrowed loan, Borrowed (result): from whom, and what is still to give back to that
 * friend in the loan's currency (the borrowed side only). Undo deletes the loan without asking; the money in stays plain
 * money in.
 *
 * @param loans where the loan is read and taken back.
 * @param groupColors the avatar colours of the person's groups, so a group friend has the colour they have there.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoanAddedViewModel(
    private val loanId: Long,
    private val loans: LendRepository,
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    /** Undo was tapped: once the loan is gone the screen is [LoanAddedUiState.Undone], never [LoanAddedUiState.Gone]. */
    private val undoing = MutableStateFlow(false)

    /** The loan and what its friend still has out on the loan's side, read again on every change. */
    private val loan = loans.observeLoan(loanId).flatMapLatest { detail ->
        when {
            detail == null -> flowOf(null)
            detail.loan.direction == LoanDirection.BORROWED ->
                loans.observePersonDetail(detail.person.id, detail.loan.currency).map { person -> detail to person?.borrowed?.outMinor }
            else -> loans.observePerson(detail.person.id, detail.loan.currency).map { person -> detail to person?.outMinor }
        }
    }

    private val colors = combine(loans.observePeopleByFirstLent(), groupColors) { people, groups -> lendAvatarColors(people, groups) }

    /** The screen's state. */
    val state: StateFlow<LoanAddedUiState> = combine(loan, colors, undoing) { read, avatars, undoing ->
        when {
            read == null && undoing -> LoanAddedUiState.Undone
            read == null -> LoanAddedUiState.Gone
            else -> {
                val (detail, out) = read
                LoanAddedUiState.Shown(
                    name = detail.shortName,
                    initial = initialOf(detail.person.name),
                    avatarColor = avatars[detail.person.id] ?: AvatarColor.Green,
                    amountMinor = detail.loan.amountMinor,
                    month = YearMonth.from(detail.loan.lentOn),
                    stillOutMinor = out ?: detail.view.outMinor,
                    currency = detail.loan.currency,
                    borrowed = detail.loan.direction == LoanDirection.BORROWED,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LoanAddedUiState.Loading)

    /** Handles Undo. Done and See everything you lent are handled by the caller. */
    fun onEvent(event: LoanAddedEvent) {
        if (event != LoanAddedEvent.Undo || undoing.value) return
        undoing.value = true
        viewModelScope.launch { loans.deleteLoan(loanId) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
