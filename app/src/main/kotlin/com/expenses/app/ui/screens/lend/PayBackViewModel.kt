package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.lend.DebitFacts
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.OpenLoan
import com.expenses.app.lend.PayBackRefusal
import com.expenses.app.lend.PayBackResult
import com.expenses.app.lend.PayBackSuggestion
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.format.shortName
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.state.keepForm
import java.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lent or paid back for the payment [debitId] (1.0.0, build/keep/v1.0.0/spec-E.md b6 to b8, E 115 to E 118, E 107):
 * whether it was lent to a friend or pays back money borrowed, asked, never assumed.
 *
 * It opens on the choice (E 115, E 116), with the card that fits chosen (b7): one lender suggested
 * ([LendMath.suggestPayBack] gives One), "Paying Sneha back", with why and what Continue would do; several, "Paying a
 * friend back"; none, "Lent to a friend". Then:
 * - Continue with "Lent to …" writes nothing and hands over to Lent to a friend ([PayBackUiState.OpenLend]);
 * - Continue with "Paying Sneha back" marks the loan suggested; "Paying a friend back" opens Who did you pay back?
 *   (E 117), as "Another loan or person" does with the suggested loan chosen; Back returns to the choice;
 * - "Mark as repaid" with no loan chosen says "Choose a loan." (E 117);
 * - a payment more than everything still to give back to the lender asks what the rest was (E 118: lent to them, or not
 *   a loan), nothing chosen first, "Choose one." when none is; Back returns to the step before.
 *
 * Marking is [LendRepository.repayFromDebit] (the chosen loan, then the lender's other open borrowed loans, oldest
 * first) and ends in [PayBackUiState.Marked]. A payment that cannot pay back shows Nothing to mark here (E 107), at
 * once or when marking finds it so; a loan closed between the tap and the save returns to Who did you pay back? with no
 * loan chosen. Cancel writes nothing.
 *
 * Only borrowed loans in the payment's own currency are offered (b13). Nothing about the SMS is read here but the payee,
 * its UPI ID and the amount. The step, the card and loan chosen and the answer are kept in [savedState] while Android
 * stops the app, and so is that the payment is being marked: stopped before the result was shown, the app comes back to
 * the result, not to Nothing to mark here because the payment is "already" paid back.
 *
 * @param debitId the payment.
 * @param expenses where the payment is read.
 * @param loans the borrowed loans, the suggestion and the marking.
 * @param clock for "Today 9:12".
 * @param savedState where the step and the choices are kept.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PayBackViewModel(
    private val debitId: Long,
    private val expenses: ExpenseRepository,
    private val loans: LendRepository,
    private val clock: Clock,
    savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    /** What the screen adds to the data. */
    private data class Local(
        val side: PayBackSide? = null,
        val choosing: Boolean = false,
        val chosenLoanId: Long? = null,
        val extraLoanId: Long? = null,
        val extraAnswer: ExtraAnswer? = null,
        val whoError: WhoError? = null,
        val extraError: Boolean = false,
        val refused: Int = 0,
        val saving: Boolean = false,
        val done: PayBackUiState? = null,
    )

    /** The borrowed loans open in the payment's currency, and the lenders' short names. */
    private data class Borrowed(val open: List<OpenLoan>, val names: Map<Long, String>)

    private val local = MutableStateFlow(
        Local(
            side = savedState.get<String>(SIDE_KEY)?.let { name -> PayBackSide.entries.firstOrNull { it.name == name } },
            choosing = savedState[CHOOSING_KEY] ?: false,
            chosenLoanId = savedState[CHOSEN_KEY],
            extraLoanId = savedState[EXTRA_LOAN_KEY],
            extraAnswer = savedState.get<String>(EXTRA_ANSWER_KEY)?.let { name -> ExtraAnswer.entries.firstOrNull { it.name == name } },
            saving = savedState[SAVING_KEY] ?: false,
        ),
    )

    init {
        if (local.value.saving) finishMarking()
        savedState.keepForm(viewModelScope, local) { now ->
            this[SIDE_KEY] = now.side?.name
            this[CHOOSING_KEY] = now.choosing
            this[CHOSEN_KEY] = now.chosenLoanId
            this[EXTRA_LOAN_KEY] = now.extraLoanId
            this[EXTRA_ANSWER_KEY] = now.extraAnswer?.name
            // Still true once it is done: the result may not have been shown yet.
            this[SAVING_KEY] = now.saving
        }
    }

    /** The last page shown, kept while the payment is marked (it then cannot pay back, which would end the page). */
    private var lastShown: PayBackUiState.Shown? = null

    private val row: Flow<ExpenseWithAccount?> = expenses.observe(debitId)

    /** Borrowed loans in the payment's own currency only (spec-E.md b13; b11: never a lent one). */
    private val borrowed: Flow<Borrowed> = row.map { it?.expense?.currency ?: Expense.INR }.distinctUntilChanged()
        .flatMapLatest { currency ->
            combine(
                loans.observeOpenLoans(LoanDirection.BORROWED, currency),
                loans.observePeople(LoanDirection.BORROWED, currency),
            ) { open, people -> Borrowed(open, people.associate { it.person.id to it.shortName }) }
        }

    /** Why the payment cannot pay back now (b6), read again whenever it or the borrowed loans change. */
    private val refusal: Flow<PayBackRefusal?> = combine(row, borrowed) { row, borrowed -> row?.expense to borrowed.open }
        .distinctUntilChanged()
        .mapLatest { loans.payBackRefusalFor(debitId) }

    /** The screen's state. */
    val state: StateFlow<PayBackUiState> = combine(row, borrowed, refusal, local) { row, borrowed, refusal, local ->
        when {
            local.done != null -> local.done
            // While the payment is marked it turns GAVE_BACK a moment before the result comes back.
            local.saving -> lastShown ?: PayBackUiState.Loading
            refusal != null -> PayBackUiState.Cannot(refusal.shown(), row?.expense?.movedTo)
            row == null -> PayBackUiState.Loading
            else -> shownOf(row, borrowed, local).also { lastShown = it }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), PayBackUiState.Loading)

    /** Handles what the person did. Back and Cancel are handled by the caller. */
    fun onEvent(event: PayBackEvent) {
        if (local.value.saving || local.value.done != null) return
        val step = lastShown?.step
        when (event) {
            PayBackEvent.Back, PayBackEvent.Cancel -> Unit
            PayBackEvent.StepBack -> local.update {
                when {
                    it.extraLoanId != null -> it.copy(extraLoanId = null, extraAnswer = null, extraError = false)
                    else -> it.copy(choosing = false, whoError = null)
                }
            }
            is PayBackEvent.SidePicked -> if (step is PayBackStep.Choose) local.update { it.copy(side = event.side) }
            PayBackEvent.AnotherLoan -> (step as? PayBackStep.Choose)?.match?.let { match ->
                local.update { it.copy(choosing = true, chosenLoanId = match.loanId, whoError = null) }
            }
            PayBackEvent.Continue -> (step as? PayBackStep.Choose)?.let(::continueWith)
            is PayBackEvent.LoanPicked -> if (step is PayBackStep.Who) local.update { it.copy(chosenLoanId = event.loanId, whoError = null) }
            is PayBackEvent.ExtraPicked -> if (step is PayBackStep.Extra) local.update { it.copy(extraAnswer = event.answer, extraError = false) }
            PayBackEvent.MarkAsRepaid -> when (step) {
                is PayBackStep.Who -> markChosen(step)
                is PayBackStep.Extra -> markExtra(step)
                else -> Unit
            }
        }
    }

    /** Continue on the choice: Lent to a friend, the loan suggested, or Who did you pay back?. */
    private fun continueWith(step: PayBackStep.Choose) {
        val match = step.match
        when {
            step.chosen == PayBackSide.LENT -> local.update { it.copy(done = PayBackUiState.OpenLend(match?.personId)) }
            match != null -> mark(match.loanId, extra = null)
            else -> local.update { it.copy(choosing = true, chosenLoanId = null, whoError = null) }
        }
    }

    /** "Mark as repaid" on Who did you pay back?: the loan chosen, or "Choose a loan.". */
    private fun markChosen(step: PayBackStep.Who) {
        val chosen = step.chosenLoanId
        if (chosen == null) {
            local.update { it.copy(whoError = WhoError.CHOOSE, refused = it.refused + 1) }
        } else {
            mark(chosen, extra = null)
        }
    }

    /** "Mark as repaid" on More than you owed: with the answer chosen, or "Choose one.". */
    private fun markExtra(step: PayBackStep.Extra) {
        val answer = step.chosen
        val loanId = local.value.extraLoanId
        if (answer == null || loanId == null) {
            local.update { it.copy(extraError = true, refused = it.refused + 1) }
        } else {
            mark(loanId, answer)
        }
    }

    /**
     * Marks the payment as paying back [loanId] ([LendRepository.repayFromDebit]): done, or More than you owed when the
     * rest needs an [extra] answer, or why it cannot be marked.
     */
    private fun mark(loanId: Long, extra: ExtraAnswer?) {
        if (local.value.saving || local.value.done != null) return
        local.update { it.copy(saving = true) }
        viewModelScope.launch {
            when (val result = loans.repayFromDebit(debitId, loanId, extra)) {
                is PayBackResult.Done -> local.update { it.copy(done = PayBackUiState.Marked) }
                is PayBackResult.NeedsAnswer -> local.update {
                    it.copy(saving = false, extraLoanId = loanId, extraAnswer = null, extraError = false)
                }
                is PayBackResult.CannotMark -> if (result.reason == PayBackRefusal.LOAN_CLOSED) {
                    local.update {
                        it.copy(
                            saving = false,
                            choosing = true,
                            chosenLoanId = null,
                            extraLoanId = null,
                            extraAnswer = null,
                            whoError = WhoError.CHANGED,
                            refused = it.refused + 1,
                        )
                    }
                } else {
                    val movedTo = expenses.get(debitId)?.movedTo
                    local.update { it.copy(saving = false, done = PayBackUiState.Cannot(result.reason.shown(), movedTo)) }
                }
            }
        }
    }

    /**
     * Android stopped the app while the payment was being marked. It is stored whole or not at all: marked, this ends as
     * [mark] does; else the page is back as it was left, to tap again.
     */
    private fun finishMarking() {
        viewModelScope.launch {
            val marked = loans.payBackRefusalFor(debitId) == PayBackRefusal.ALREADY
            local.update { if (marked) it.copy(done = PayBackUiState.Marked) else it.copy(saving = false) }
        }
    }

    private fun shownOf(row: ExpenseWithAccount, borrowed: Borrowed, local: Local): PayBackUiState.Shown {
        val debit = row.expense
        val open = borrowed.open
        val suggestion = LendMath.suggestPayBack(DebitFacts(debit.amountMinor, debit.counterparty, debit.counterpartyVpa, debit.paidWith), open)
        val extra = local.extraLoanId?.let { extraStep(debit, it, borrowed, local) }
        val step: PayBackStep = when {
            extra != null -> extra
            local.choosing -> whoStep(debit, suggestion, borrowed, local)
            else -> chooseStep(debit, suggestion, borrowed, local)
        }
        return PayBackUiState.Shown(
            header = PayBackHeader(
                amountMinor = debit.amountMinor,
                time = PaymentTime.of(debit.occurredAt, clock),
                account = PaymentAccount.from(row.account),
                paidWith = debit.paidWith,
                payee = debit.payee?.trim()?.takeIf(String::isNotEmpty),
                typed = debit.source == ExpenseSource.MANUAL,
                currency = debit.currency,
                app = PaymentApps.of(debit.notificationApp),
            ),
            step = step,
            canStepBack = step !is PayBackStep.Choose,
            saving = local.saving,
            refusedSubmits = local.refused,
        )
    }

    /** E 115, E 116: the two cards, the one chosen to start with following b7 until the person picks. */
    private fun chooseStep(debit: Expense, suggestion: PayBackSuggestion, borrowed: Borrowed, local: Local): PayBackStep.Choose {
        val open = borrowed.open
        val match = (suggestion as? PayBackSuggestion.One)?.let { one ->
            val loan = open.first { it.loan.id == one.loanId }
            val theirs = open.filter { it.person.id == one.personId }
            PayBackMatch(
                personId = one.personId,
                friend = nameOf(loan, borrowed),
                loanId = loan.loan.id,
                loanMinor = loan.loan.amountMinor,
                borrowedOn = loan.loan.lentOn,
                lenderOutMinor = theirs.sumOf { it.outMinor },
                lenderLoans = theirs.size,
                reason = one.reason,
                outcome = outcomeOf(debit.amountMinor, loan.loan.id, open),
            )
        }
        val lenders = open.map { it.person.id }.distinct()
        return PayBackStep.Choose(
            match = match,
            owedMinor = open.sumOf { it.outMinor },
            lenders = lenders.size,
            onlyLender = lenders.singleOrNull()?.let { id -> nameOf(open.first { it.person.id == id }, borrowed) },
            chosen = local.side ?: if (suggestion == PayBackSuggestion.None) PayBackSide.LENT else PayBackSide.PAYING_BACK,
        )
    }

    /**
     * E 117: every open borrowed loan, the suggested one first, then the suggested lenders' other loans, then the rest;
     * each by lender, then oldest first.
     */
    private fun whoStep(debit: Expense, suggestion: PayBackSuggestion, borrowed: Borrowed, local: Local): PayBackStep.Who {
        val first = (suggestion as? PayBackSuggestion.One)?.loanId
        val people = when (suggestion) {
            PayBackSuggestion.None -> emptySet()
            is PayBackSuggestion.One -> setOf(suggestion.personId)
            is PayBackSuggestion.Several -> suggestion.personIds.toSet()
        }
        val ordered = borrowed.open.sortedWith(
            compareBy<OpenLoan>(
                { if (it.loan.id == first) 0 else if (it.person.id in people) 1 else 2 },
                { nameOf(it, borrowed).lowercase() },
                { it.loan.lentOn },
                { it.loan.id },
            ),
        )
        val chosen = local.chosenLoanId?.takeIf { id -> ordered.any { it.loan.id == id } }
        return PayBackStep.Who(
            loans = ordered.map { LoanOption(it.loan.id, nameOf(it, borrowed), it.loan.amountMinor, it.loan.lentOn, it.loan.note, it.outMinor) },
            chosenLoanId = chosen,
            outcome = chosen?.let { outcomeOf(debit.amountMinor, it, borrowed.open) },
            error = local.whoError.takeIf { chosen == null },
        )
    }

    /** E 118 for [loanId], while the payment is still more than everything still to give back to its lender. */
    private fun extraStep(debit: Expense, loanId: Long, borrowed: Borrowed, local: Local): PayBackStep.Extra? {
        val loan = borrowed.open.firstOrNull { it.loan.id == loanId } ?: return null
        val allocation = LendMath.allocate(debit.amountMinor, loanId, borrowed.open)
        if (allocation.leftoverMinor <= 0) return null
        val dayOf = borrowed.open.associate { it.loan.id to it.loan.lentOn }
        return PayBackStep.Extra(
            friend = nameOf(loan, borrowed),
            owedMinor = allocation.placedMinor,
            leftoverMinor = allocation.leftoverMinor,
            parts = allocation.parts.map { PartFace(it.amountMinor, dayOf.getValue(it.loanId)) },
            chosen = local.extraAnswer,
            showError = local.extraError && local.extraAnswer == null,
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        const val SIDE_KEY = "payback_side"
        const val CHOOSING_KEY = "payback_choosing"
        const val CHOSEN_KEY = "payback_chosen_loan"
        const val EXTRA_LOAN_KEY = "payback_extra_loan"
        const val EXTRA_ANSWER_KEY = "payback_extra_answer"
        const val SAVING_KEY = "payback_saving"

        /** A payment that is no payment at all says what a gone one says (as A 12 does, questions.md D4). */
        fun PayBackRefusal.shown(): PayBackRefusal = if (this == PayBackRefusal.NOT_A_PAYMENT) PayBackRefusal.GONE else this

        /** The lender's short name as Lent lists them, else made from their name. */
        fun nameOf(loan: OpenLoan, borrowed: Borrowed): String = borrowed.names[loan.person.id] ?: shortName(loan.person.name)

        /**
         * What marking [amountMinor] on [loanId] would do (spec-E.md b8): the chosen loan takes the smaller of the
         * amount and its out, then the lender's other open loans in [open] take the rest, oldest first.
         */
        fun outcomeOf(amountMinor: Long, loanId: Long, open: List<OpenLoan>): PayBackOutcome {
            val chosen = open.first { it.loan.id == loanId }
            val allocation = LendMath.allocate(amountMinor, loanId, open)
            val dayOf = open.associate { it.loan.id to it.loan.lentOn }
            val parts = allocation.parts.map { PartFace(it.amountMinor, dayOf.getValue(it.loanId)) }
            return when {
                allocation.leftoverMinor > 0 -> PayBackOutcome.MoreThanOwed(parts, allocation.leftoverMinor)
                parts.size > 1 -> PayBackOutcome.Spread(parts)
                allocation.placedMinor >= chosen.outMinor -> PayBackOutcome.InFull
                else -> PayBackOutcome.StillOut(chosen.outMinor - allocation.placedMinor)
            }
        }
    }
}
