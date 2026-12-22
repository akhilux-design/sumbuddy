package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.payee
import com.expenses.app.lend.DebitRepayment
import com.expenses.app.lend.LendReminder
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDetail
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.RepaymentView
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.state.keepForm
import java.time.Clock
import java.time.LocalDate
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A loan's page for [loanId] (design/spec/README.md, "0.4.0 merged": C 62 to C 71): who, how much and where it stands,
 * the payment it came from (or that it was added by hand, or that its payment is no longer on this phone), and what
 * came back. Once the loan is deleted it is [LoanUiState.Gone].
 *
 * By hand (part D, spec b5): "Mark as repaid" asks first (C 67), then writes one repayment of what is still out, today;
 * "Add a repayment" opens its sheet (C 68) with what is still out filled in and today, and refuses blank, 0 or more than
 * is out (C 69); "Remove" on a repayment asks (C 70), then removes that row only; "Remind" opens the reminder (C 71).
 *
 * The question or sheet open, and what was typed in "Add a repayment" (amount, day, the date picker open), are kept in
 * [savedState] while Android stops the app, as the other forms of lending keep theirs; whether a repayment is being
 * written, its error and the count of refused tries are not.
 *
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 136 to E 141, b9, b10): a borrowed loan has no Remind; a part of
 * it paid by a paying-back payment names that payment, and "Remove" on it takes the payment's whole mark back (every
 * part, on every loan, and the lent loan made from its extra), as the question says.
 *
 * @param loans everything lent.
 * @param clock for today: the days carry a year only when it is not this one, and a repayment is never after today.
 * @param savedState where the open question or sheet is kept.
 * @param groupColors the avatar colours of the person's groups: a friend from groups has their colour from there.
 */
class LoanViewModel(
    private val loanId: Long,
    private val loans: LendRepository,
    private val clock: Clock,
    savedState: SavedStateHandle = SavedStateHandle(),
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    /** What only this screen holds: the question or sheet open, and how many repayments it wrote. */
    private data class Local(val asking: LoanQuestion? = null, val sheet: LoanSheet? = null, val done: Int = 0)

    private val local = MutableStateFlow(restore(savedState, today()))

    init {
        savedState.keepForm(viewModelScope, local) { save(it, this) }
    }

    private val colors = combine(loans.observePeopleByFirstLent(), groupColors) { people, groups -> lendAvatarColors(people, groups) }

    /** The loan with (1.0.0, E 141) what each paying-back payment that gave part of it back holds. */
    private val detail: Flow<Pair<LoanDetail?, Map<Long, DebitRepayment?>>> = loans.observeLoanWithPayments(loanId)

    /** The screen's state; [LoanUiState.Loading] until the first read. */
    val state: StateFlow<LoanUiState> = combine(detail, colors, local) { (detail, debits), avatars, local ->
        detail?.let {
            shownOf(it, avatars[it.person.id] ?: AvatarColor.Green, debits).let { shown ->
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
                        sheet = LoanSheet.AddRepayment(amountText = LoanForms.fieldText(shown.outMinor, shown.currency), date = today()),
                    )
                }
            }
            is LoanEvent.RepaymentAmountChanged -> {
                val currency = (state.value as? LoanUiState.Shown)?.currency ?: Expense.INR
                updateRepayment { it.copy(amountText = LoanForms.cleanAmountText(event.text, currency), error = null) }
            }
            LoanEvent.PickRepaymentDate -> updateRepayment { it.copy(pickingDate = true) }
            is LoanEvent.RepaymentDatePicked -> updateRepayment { it.copy(date = minOf(event.date, today()), pickingDate = false) }
            LoanEvent.RepaymentDatePickerClosed -> updateRepayment { it.copy(pickingDate = false) }
            LoanEvent.SaveRepayment -> saveRepayment()
            // 1.0.0: a borrowed loan has no Remind (E 136).
            LoanEvent.Remind -> ifOpen { shown -> if (!shown.borrowed) local.update { it.copy(asking = null, sheet = LoanSheet.Remind) } }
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
        val error = when (val read = LoanForms.read(sheet.amountText, shown.currency)) {
            is LoanForms.Result.Wrong -> read.error
            is LoanForms.Result.Amount -> AmountError.MoreThanOut(shown.outMinor, shown.borrowed).takeIf { read.minor > shown.outMinor }
        }
        if (error != null) {
            updateRepayment { it.copy(error = error, refusedSubmits = it.refusedSubmits + 1) }
            return
        }
        val amount = (LoanForms.read(sheet.amountText, shown.currency) as LoanForms.Result.Amount).minor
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
                        error = AmountError.MoreThanOut(out, shown.borrowed),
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

    private fun save(now: Local, saved: SavedStateHandle) {
        val repayment = now.sheet as? LoanSheet.AddRepayment
        val remove = now.asking as? LoanQuestion.RemoveRepayment
        saved[SHEET_KEY] = when (now.sheet) {
            is LoanSheet.AddRepayment -> SHEET_REPAYMENT
            LoanSheet.Remind -> SHEET_REMIND
            null -> null
        }
        saved[AMOUNT_KEY] = repayment?.amountText
        saved[DAY_KEY] = repayment?.date?.toEpochDay()
        saved[PICKING_KEY] = repayment?.pickingDate ?: false
        saved[ASKING_KEY] = when (now.asking) {
            LoanQuestion.MarkRepaid -> ASKING_MARK_REPAID
            is LoanQuestion.RemoveRepayment -> ASKING_REMOVE
            null -> null
        }
        saved[REMOVE_ID_KEY] = remove?.repaymentId
        saved[REMOVE_AMOUNT_KEY] = remove?.amountMinor
        saved[REMOVE_FROM_SMS_KEY] = remove?.fromSms ?: false
    }

    private fun shownOf(detail: LoanDetail, avatar: AvatarColor, debits: Map<Long, DebitRepayment?>): LoanUiState.Shown {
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
                        app = PaymentApps.of(paid.credit?.expense?.notificationApp),
                        payment = paid.paymentOf(debits, loanId, clock),
                    )
                },
            today = today(),
            currency = detail.loan.currency,
            direction = detail.loan.direction,
        )
    }


    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        const val SHEET_KEY = "loan_page_sheet"
        const val AMOUNT_KEY = "loan_page_amount"
        const val DAY_KEY = "loan_page_day"
        const val PICKING_KEY = "loan_page_picking"
        const val ASKING_KEY = "loan_page_asking"
        const val REMOVE_ID_KEY = "loan_page_remove_id"
        const val REMOVE_AMOUNT_KEY = "loan_page_remove_amount"
        const val REMOVE_FROM_SMS_KEY = "loan_page_remove_sms"

        const val SHEET_REPAYMENT = "repayment"
        const val SHEET_REMIND = "remind"
        const val ASKING_MARK_REPAID = "mark_repaid"
        const val ASKING_REMOVE = "remove"

        /**
         * The question and sheet kept in [saved] before Android stopped the app; nothing open when nothing was kept. A
         * kept day after [today] becomes today. [state] drops what no longer fits (the loan repaid or gone meanwhile).
         */
        fun restore(saved: SavedStateHandle, today: LocalDate): Local {
            val sheet = when (saved.get<String>(SHEET_KEY)) {
                SHEET_REPAYMENT -> LoanSheet.AddRepayment(
                    amountText = saved[AMOUNT_KEY] ?: "",
                    date = saved.get<Long>(DAY_KEY)?.let(LocalDate::ofEpochDay)?.let { minOf(it, today) } ?: today,
                    pickingDate = saved[PICKING_KEY] ?: false,
                )
                SHEET_REMIND -> LoanSheet.Remind
                else -> null
            }
            val removeId = saved.get<Long>(REMOVE_ID_KEY)
            val asking = when (saved.get<String>(ASKING_KEY)) {
                ASKING_MARK_REPAID -> LoanQuestion.MarkRepaid
                ASKING_REMOVE -> removeId?.let {
                    LoanQuestion.RemoveRepayment(it, saved[REMOVE_AMOUNT_KEY] ?: 0L, saved[REMOVE_FROM_SMS_KEY] ?: false)
                }
                else -> null
            }
            return Local(asking = asking, sheet = sheet)
        }
    }
}

/** The reminder of a loan's page (C 71): about this loan, with what is still out. */
internal fun LoanUiState.Shown.reminder(): LendReminder =
    LendReminder.OneLoan(shortName, amountMinor, lentOn, outMinor, today, currency)

/**
 * 1.0.0 part E3 (spec-E.md E 141, E 144): loan [loanId] with, for a borrowed loan, what each paying-back payment that
 * gave part of it back holds, by the payment's id (null while that payment is not marked any more); empty for a lent
 * loan, whose repayments are money in.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun LendRepository.observeLoanWithPayments(loanId: Long): Flow<Pair<LoanDetail?, Map<Long, DebitRepayment?>>> =
    observeLoan(loanId).flatMapLatest { detail ->
        val debits = detail?.takeIf { it.loan.direction == LoanDirection.BORROWED }?.repayments
            ?.mapNotNull { it.repayment.creditExpenseId }?.distinct().orEmpty()
        if (debits.isEmpty()) {
            flowOf(detail to emptyMap())
        } else {
            combine(debits.map { id -> observeDebitRepayment(id).map { id to it } }) { paid -> detail to paid.toMap() }
        }
    }

/**
 * 1.0.0 (E 141, E 144): the paying-back payment this part of borrowed loan [loanId] came from, with what else its mark
 * holds ([debits], from [observeLoanWithPayments]); null for money in (a lent loan), by hand, or a payment no longer
 * here or no longer marked.
 */
internal fun RepaymentView.paymentOf(debits: Map<Long, DebitRepayment?>, loanId: Long, clock: Clock): RepaymentPayment? {
    val payment = credit ?: return null
    val paid = debits[payment.expense.id] ?: return null
    return RepaymentPayment(
        paymentMinor = payment.expense.amountMinor,
        payee = payment.expense.payee?.takeIf { it.isNotBlank() },
        month = YearMonth.from(payment.expense.occurredAt.atZone(clock.zone)),
        before = repayment.priorStatus ?: paid.priorStatus,
        // One day per other loan, two loans of one day counted twice ("It also comes off 2 other loans."; W6 review, BW6-4).
        otherLoanDays = paid.parts.map { it.view.loan }.filter { it.id != loanId }.distinctBy { it.id }.map { it.lentOn },
        restLentMinor = paid.extraLoan?.loan?.amountMinor,
    )
}
