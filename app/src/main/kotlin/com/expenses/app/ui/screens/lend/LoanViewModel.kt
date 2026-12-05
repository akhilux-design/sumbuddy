package com.expenses.app.ui.screens.lend

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.lend.LendReminder
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDetail
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.screens.payment.PaymentAccount
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A loan's page for [loanId] (design/spec/v0.4.0 C 62 to C 71): who, how much and where it stands, the payment it came
 * from (or that it was added by hand, or that its payment is no longer on this phone), and what came back. Once the
 * loan is deleted it is [LoanUiState.Gone].
 *
 * By hand (part D, spec b5): "Mark as repaid" asks first (C 67), then writes one repayment of what is still out, today;
 * "Add a repayment" opens its sheet (C 68) with what is still out filled in and today, and refuses blank, 0 or more than
 * is out (C 69); "Remove" on a repayment asks (C 70), then removes that row only; "Remind" opens the reminder (C 71).
 *
 * @param loans everything lent.
 * @param clock for today: the days carry a year only when it is not this one, and a repayment is never after today.
 * @param groupColors the avatar colours of the person's groups: a friend from groups has their colour from there.
 */
class LoanViewModel(
    private val loanId: Long,
    private val loans: LendRepository,
    private val clock: Clock,
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    /** What only this screen holds: the question or sheet open, and how many repayments it wrote. */
    private data class Local(val asking: LoanQuestion? = null, val sheet: LoanSheet? = null, val done: Int = 0)

    private val local = MutableStateFlow(Local())

    private val colors = combine(loans.observePeopleByFirstLent(), groupColors) { people, groups -> lendAvatarColors(people, groups) }

    /** The screen's state; [LoanUiState.Loading] until the first read. */
    val state: StateFlow<LoanUiState> = combine(loans.observeLoan(loanId), colors, local) { detail, avatars, local ->
        detail?.let {
            shownOf(it, avatars[it.person.id] ?: AvatarColor.Green).let { shown ->
                // Once nothing is out, the footer and what it opened go (the loan was repaid meanwhile).
                val open = shown.open
                shown.copy(
                    asking = local.asking?.takeIf { asking -> open || asking is LoanQuestion.RemoveRepayment },
                    sheet = local.sheet?.takeIf { open },
                    done = local.done,
                )
            }
        } ?: LoanUiState.Gone
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LoanUiState.Loading)

    /** Handles what the person did. Back, Edit, the payment row and Share reminder's sharing are the caller's. */
    fun onEvent(event: LoanEvent) {
        when (event) {
            LoanEvent.Back, LoanEvent.Edit, is LoanEvent.OpenPayment -> Unit
            LoanEvent.MarkRepaid -> ifOpen { local.update { it.copy(asking = LoanQuestion.MarkRepaid, sheet = null) } }
            LoanEvent.ConfirmMarkRepaid -> confirmMarkRepaid()
            LoanEvent.AddRepayment -> ifOpen { shown ->
                local.update {
                    it.copy(
                        asking = null,
                        sheet = LoanSheet.AddRepayment(amountText = LoanForms.fieldText(shown.outMinor), date = today()),
                    )
                }
            }
            is LoanEvent.RepaymentAmountChanged -> updateRepayment { it.copy(amountText = LoanForms.cleanAmountText(event.text), error = null) }
            LoanEvent.PickRepaymentDate -> updateRepayment { it.copy(pickingDate = true) }
            is LoanEvent.RepaymentDatePicked -> updateRepayment { it.copy(date = minOf(event.date, today()), pickingDate = false) }
            LoanEvent.RepaymentDatePickerClosed -> updateRepayment { it.copy(pickingDate = false) }
            LoanEvent.SaveRepayment -> saveRepayment()
            LoanEvent.Remind -> ifOpen { local.update { it.copy(asking = null, sheet = LoanSheet.Remind) } }
            is LoanEvent.ShareReminder, LoanEvent.CloseSheet -> local.update { it.copy(sheet = null) }
            is LoanEvent.RemoveRepayment -> askRemove(event.repaymentId)
            LoanEvent.ConfirmRemove -> confirmRemove()
            LoanEvent.DismissQuestion -> local.update { it.copy(asking = null) }
        }
    }

    private fun ifOpen(action: (LoanUiState.Shown) -> Unit) {
        (state.value as? LoanUiState.Shown)?.takeIf { it.open }?.let(action)
    }

    private fun updateRepayment(change: (LoanSheet.AddRepayment) -> LoanSheet.AddRepayment) {
        local.update { now -> (now.sheet as? LoanSheet.AddRepayment)?.let { now.copy(sheet = change(it)) } ?: now }
    }

    private fun confirmMarkRepaid() {
        if (local.value.asking != LoanQuestion.MarkRepaid) return
        local.update { it.copy(asking = null) }
        viewModelScope.launch {
            if (loans.markRepaid(loanId)) local.update { it.copy(done = it.done + 1) }
        }
    }

    private fun saveRepayment() {
        val sheet = local.value.sheet as? LoanSheet.AddRepayment ?: return
        val shown = state.value as? LoanUiState.Shown ?: return
        if (sheet.saving) return
        val error = when (val read = LoanForms.read(sheet.amountText)) {
            is LoanForms.Result.Wrong -> read.error
            is LoanForms.Result.Amount -> AmountError.MoreThanOut(shown.outMinor).takeIf { read.minor > shown.outMinor }
        }
        if (error != null) {
            updateRepayment { it.copy(error = error, refusedSubmits = it.refusedSubmits + 1) }
            return
        }
        val amount = (LoanForms.read(sheet.amountText) as LoanForms.Result.Amount).minor
        updateRepayment { it.copy(saving = true) }
        viewModelScope.launch {
            val written = loans.addRepayment(loanId, amount, minOf(sheet.date, today()))
            local.update { now ->
                if (written) {
                    now.copy(sheet = null, done = now.done + 1)
                } else {
                    // What is out changed meanwhile (money in marked elsewhere): say so with today's figure.
                    val out = (state.value as? LoanUiState.Shown)?.outMinor ?: 0
                    val again = (now.sheet as? LoanSheet.AddRepayment)?.copy(
                        saving = false,
                        error = AmountError.MoreThanOut(out),
                        refusedSubmits = sheet.refusedSubmits + 1,
                    )
                    now.copy(sheet = again)
                }
            }
        }
    }

    private fun askRemove(repaymentId: Long) {
        val paid = (state.value as? LoanUiState.Shown)?.repayments?.firstOrNull { it.repaymentId == repaymentId } ?: return
        local.update {
            it.copy(asking = LoanQuestion.RemoveRepayment(paid.repaymentId, paid.amountMinor, paid.fromSms), sheet = null)
        }
    }

    private fun confirmRemove() {
        val asking = local.value.asking as? LoanQuestion.RemoveRepayment ?: return
        local.update { it.copy(asking = null) }
        viewModelScope.launch { loans.removeRepayment(asking.repaymentId) }
    }

    private fun today(): LocalDate = LocalDate.now(clock)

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
            today = today(),
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/** The reminder of a loan's page (C 71): about this loan, with what is still out. */
internal fun LoanUiState.Shown.reminder(): LendReminder =
    LendReminder.OneLoan(shortName, amountMinor, lentOn, outMinor, today)
