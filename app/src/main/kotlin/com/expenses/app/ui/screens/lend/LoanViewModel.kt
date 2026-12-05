package com.expenses.app.ui.screens.lend

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDetail
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.screens.payment.PaymentAccount
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/**
 * A loan's page for [loanId] (design/spec/v0.4.0 C 62 to C 66): who, how much and where it stands, the payment it came
 * from (or that it was added by hand, or that its payment is no longer on this phone), and what came back. Once the
 * loan is deleted it is [LoanUiState.Gone]. The footer's actions and Edit belong to part D; this ViewModel only reads.
 *
 * @param loans everything lent.
 * @param clock for today, so the days carry a year only when it is not this one.
 * @param groupColors the avatar colours of the person's groups: a friend from groups has their colour from there.
 */
class LoanViewModel(
    loanId: Long,
    loans: LendRepository,
    private val clock: Clock,
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    private val colors = combine(loans.observePeopleByFirstLent(), groupColors) { people, groups -> lendAvatarColors(people, groups) }

    /** The screen's state; [LoanUiState.Loading] until the first read. */
    val state: StateFlow<LoanUiState> = combine(loans.observeLoan(loanId), colors) { detail, avatars ->
        detail?.let { shownOf(it, avatars[it.person.id] ?: AvatarColor.Green) } ?: LoanUiState.Gone
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LoanUiState.Loading)

    private fun shownOf(detail: LoanDetail, avatar: AvatarColor): LoanUiState.Shown {
        val view = detail.view
        return LoanUiState.Shown(
            loanId = detail.loan.id,
            personId = detail.person.id,
            shortName = detail.shortName,
            initial = initialOf(detail.person.name),
            avatarColor = avatar,
            amountMinor = detail.loan.amountMinor,
            status = view.status,
            outMinor = view.outMinor,
            backMinor = view.backMinor,
            lentOn = detail.loan.lentOn,
            note = detail.loan.note,
            source = view.sourceOf(),
            repaidOn = view.repaidOn,
            repayments = detail.repayments
                .sortedWith(compareBy({ it.repayment.paidOn }, { it.repayment.id }))
                .map { paid ->
                    LoanRepaymentRow(
                        repaymentId = paid.repayment.id,
                        amountMinor = paid.repayment.amountMinor,
                        paidOn = paid.repayment.paidOn,
                        fromSms = paid.fromCredit,
                        account = PaymentAccount.from(paid.credit?.account),
                    )
                },
            today = LocalDate.now(clock),
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
