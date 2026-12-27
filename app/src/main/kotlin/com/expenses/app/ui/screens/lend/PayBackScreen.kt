package com.expenses.app.ui.screens.lend

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.expenses.app.R
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.MatchReason
import com.expenses.app.lend.PayBackRefusal
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.LoanStatusPill
import com.expenses.app.ui.components.OptionCard
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.motion.keptWhileLeaving
import com.expenses.app.ui.screens.payment.PaymentPage
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.screens.payment.whenSourceAndAppText
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate

/**
 * Lent or paid back (1.0.0, spec-E.md E 115 to E 118): the payment at the top ("FROM SMS", "₹3,000",
 * "Today 9:12 · HDFC Bank ••4521"), then the question of the step:
 * - "What was this ₹3,000 to Sneha Rao?" (E 115, E 116): "Lent to Sneha" or "Paying Sneha back" ("… a friend" when no
 *   one lender is suggested); while paying back a suggested lender is chosen, "Another loan or person", and above
 *   Continue / Cancel the Loan Status pill of what the loan becomes with its line; the reason row ("Matches what you
 *   borrowed" or "Same amount") whenever a lender is suggested;
 * - "Who did you pay back?" (E 117): one card per open borrowed loan, the chosen loan's pill and line, "Choose a loan."
 *   in their place when "Mark as repaid" finds none chosen;
 * - "You owed Sneha ₹3,000. What was the other ₹1,000?" (E 118): "Paid to Sneha Rao" in the header, where the ₹3,000
 *   goes, "Lent to Sneha" or "Not a loan", and "Choose one." when none is chosen.
 * Nothing to mark here (E 107) when the payment cannot pay back money borrowed.
 *
 * @param state what to show; see [PayBackUiState]. [PayBackUiState.Marked] and [PayBackUiState.OpenLend] keep the last
 * page drawn, with its taps ignored, while the caller moves on.
 * @param onEvent called with what the person did; see [PayBackEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun PayBackScreen(state: PayBackUiState, onEvent: (PayBackEvent) -> Unit, modifier: Modifier = Modifier) {
    val leaving = state == PayBackUiState.Marked || state is PayBackUiState.OpenLend
    val events: (PayBackEvent) -> Unit = if (leaving) ({}) else onEvent
    val title = stringResource(R.string.lend_payback_title)
    when (val drawn = keptWhileLeaving(state, leaving) { it is PayBackUiState.Shown }) {
        PayBackUiState.Loading, PayBackUiState.Marked, is PayBackUiState.OpenLend ->
            PaymentPage(title = title, onBack = { events(PayBackEvent.Back) }, modifier = modifier) {}
        is PayBackUiState.Cannot -> NothingToMarkPage(title, cannotWords(drawn), onBack = { events(PayBackEvent.Back) }, modifier)
        is PayBackUiState.Shown -> PayBackPage(drawn, title, events, modifier)
    }
}

@Composable
private fun PayBackPage(state: PayBackUiState.Shown, title: String, onEvent: (PayBackEvent) -> Unit, modifier: Modifier) {
    // A step opened inside the screen: Back returns to the one before, not out of the screen.
    BackHandler(enabled = state.canStepBack) { onEvent(PayBackEvent.StepBack) }
    val step = state.step
    val header = state.header
    val today = header.time.today
    PaymentPage(
        title = title,
        onBack = { onEvent(if (state.canStepBack) PayBackEvent.StepBack else PayBackEvent.Back) },
        modifier = modifier,
        footer = { PayBackFooter(step, state.saving, today, header.currency, onEvent) },
    ) {
        PayBackHeaderBlock(header, paidTo = step is PayBackStep.Extra)
        when (step) {
            is PayBackStep.Choose -> ChooseBody(step, header, onEvent)
            is PayBackStep.Who -> WhoBody(step, today, header.currency, onEvent)
            is PayBackStep.Extra -> ExtraBody(step, today, header.currency, onEvent)
        }
    }
}

/**
 * "FROM SMS", "₹3,000" in `Amount/XL`, "Today 9:12 · HDFC Bank ••4521" and, on E 118 ([paidTo]), "Paid to Sneha Rao":
 * centred, 8dp apart, 8dp above and below, read as one. A payment read from a notification reads "FROM A NOTIFICATION"
 * and names the app at the end of the line, as Lent to a friend does (1.0.0 part A, A 16).
 */
@Composable
private fun PayBackHeaderBlock(header: PayBackHeader, paidTo: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = Space.s8),
        verticalArrangement = Arrangement.spacedBy(Space.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Tag(
            label = stringResource(
                when {
                    header.typed -> R.string.payment_tag_by_hand
                    header.app != null -> R.string.paynotif_tag // 1.0.0 part A, as on Lent to a friend (A 16).
                    else -> R.string.payment_tag_from_sms
                },
            ),
            tone = if (header.typed || header.app != null) TagTone.Purple else TagTone.Blue,
            maxLines = 2,
        )
        AppText(
            text = formatMoney(header.amountMinor, header.currency),
            style = AppTheme.type.amountXL,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        AppText(
            text = whenSourceAndAppText(header.time, header.account, header.paidWith, header.app),
            style = AppTheme.type.caption,
            color = AppTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (paidTo && header.payee != null) {
            AppText(
                text = stringResource(R.string.lend_pick_paid_to, header.payee),
                style = AppTheme.type.bodyM,
                color = AppTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The heading of a step, in `Heading/L`, read as a heading. */
@Composable
private fun StepHeading(text: String) {
    AppText(
        text = text,
        style = AppTheme.type.headingL,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { heading() },
    )
}

/** E 115, E 116: lent or paying back, "Another loan or person" and why a lender is suggested. */
@Composable
private fun ChooseBody(step: PayBackStep.Choose, header: PayBackHeader, onEvent: (PayBackEvent) -> Unit) {
    val currency = header.currency
    val amount = formatMoney(header.amountMinor, currency)
    StepHeading(
        header.payee?.let { stringResource(R.string.lend_payback_question, amount, it) }
            ?: stringResource(R.string.lend_payback_question_no_payee, amount),
    )
    val match = step.match
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Space.s12),
    ) {
        OptionCard(
            title = match?.let { stringResource(R.string.lend_payback_lent_to, it.friend) }
                ?: stringResource(R.string.lend_payback_lent_to_friend),
            subtitle = stringResource(R.string.lend_payback_lent_body),
            icon = AppIcon.Cash,
            selected = step.chosen == PayBackSide.LENT,
            onClick = { onEvent(PayBackEvent.SidePicked(PayBackSide.LENT)) },
            modifier = Modifier.fillMaxWidth(),
        )
        val owed = formatMoney(step.owedMinor, currency)
        OptionCard(
            title = match?.let { stringResource(R.string.lend_payback_paying, it.friend) }
                ?: stringResource(R.string.lend_payback_paying_friend),
            subtitle = when {
                match != null -> stringResource(R.string.lend_borrow_still_out, formatMoney(match.lenderOutMinor, currency))
                step.onlyLender != null -> stringResource(R.string.lend_payback_still_to_give_to, owed, step.onlyLender)
                else -> pluralStringResource(R.plurals.lend_payback_still_to_give_people, step.lenders, owed, step.lenders)
            },
            icon = AppIcon.Repeat,
            selected = step.chosen == PayBackSide.PAYING_BACK,
            onClick = { onEvent(PayBackEvent.SidePicked(PayBackSide.PAYING_BACK)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (match == null) return
    if (step.chosen == PayBackSide.PAYING_BACK) {
        AppButton(
            label = stringResource(R.string.lend_repaid_another),
            onClick = { onEvent(PayBackEvent.AnotherLoan) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
    }
    when (match.reason) {
        MatchReason.SAME_NAME -> {
            val borrowed = if (match.lenderLoans == 1) {
                stringResource(
                    R.string.lend_payback_borrowed_on,
                    formatMoney(match.loanMinor, currency),
                    match.friend,
                    shortDate(match.borrowedOn, header.time.today),
                )
            } else {
                stringResource(R.string.lend_payback_still_to_give_back_to, formatMoney(match.lenderOutMinor, currency), match.friend)
            }
            val goesTo = header.payee?.let { stringResource(R.string.lend_payback_goes_to, it) }
            InfoRow(
                title = stringResource(R.string.lend_payback_matches),
                subtitle = listOfNotNull(borrowed, goesTo).joinToString(" "),
                icon = AppIcon.CheckCircle,
            )
        }
        // 1.0.0 W4 review (BW4-5): the drawn words speak of an SMS; a notification's payment and a typed one say theirs.
        MatchReason.SAME_AMOUNT -> InfoRow(
            title = stringResource(R.string.lend_repaid_same_amount),
            subtitle = stringResource(
                when {
                    header.typed -> R.string.lend_payback_same_amount_body_typed
                    header.app != null -> R.string.paynotif_payback_same_amount_body
                    else -> R.string.lend_payback_same_amount_body
                },
                match.friend,
            ),
            icon = AppIcon.Target,
        )
    }
}

/** E 117: one card per open borrowed loan. */
@Composable
private fun WhoBody(step: PayBackStep.Who, today: LocalDate, currency: String, onEvent: (PayBackEvent) -> Unit) {
    StepHeading(stringResource(R.string.lend_payback_who))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Space.s12),
    ) {
        step.loans.forEach { loan ->
            val day = shortDate(loan.lentOn, today)
            val out = formatMoney(loan.outMinor, currency)
            OptionCard(
                title = stringResource(R.string.lend_repaid_option_title, loan.friend, formatMoney(loan.amountMinor, currency)),
                subtitle = loan.note?.let { stringResource(R.string.lend_repaid_option_note, day, it, out) }
                    ?: stringResource(R.string.lend_repaid_option, day, out),
                icon = AppIcon.Cash,
                selected = loan.loanId == step.chosenLoanId,
                onClick = { onEvent(PayBackEvent.LoanPicked(loan.loanId)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** E 118: where the money owed goes, and what the rest was. */
@Composable
private fun ExtraBody(step: PayBackStep.Extra, today: LocalDate, currency: String, onEvent: (PayBackEvent) -> Unit) {
    AppText(text = givesBackText(step.parts, today, currency), style = AppTheme.type.bodyM, modifier = Modifier.fillMaxWidth())
    val leftover = formatMoney(step.leftoverMinor, currency)
    StepHeading(stringResource(R.string.lend_payback_extra_question, step.friend, formatMoney(step.owedMinor, currency), leftover))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Space.s12),
    ) {
        OptionCard(
            title = stringResource(R.string.lend_payback_lent_to, step.friend),
            subtitle = stringResource(R.string.lend_payback_extra_lent_body, step.friend, leftover),
            icon = AppIcon.Cash,
            selected = step.chosen == ExtraAnswer.LEND_IT,
            onClick = { onEvent(PayBackEvent.ExtraPicked(ExtraAnswer.LEND_IT)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OptionCard(
            title = stringResource(R.string.lend_payback_extra_not_a_loan),
            subtitle = stringResource(R.string.lend_payback_extra_not_a_loan_body),
            icon = AppIcon.Gift,
            selected = step.chosen == ExtraAnswer.LEAVE_OUT,
            onClick = { onEvent(PayBackEvent.ExtraPicked(ExtraAnswer.LEAVE_OUT)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The buttons of each step, and above them what the loan becomes or why "Mark as repaid" did nothing. */
@Composable
private fun ColumnScope.PayBackFooter(
    step: PayBackStep,
    saving: Boolean,
    today: LocalDate,
    currency: String,
    onEvent: (PayBackEvent) -> Unit,
) {
    // A step takes the place of the one before, with its buttons where that one's were.
    val buttonsWork = buttonsWork(page = step::class)
    val (label, event) = when (step) {
        is PayBackStep.Choose -> {
            val match = step.match
            if (match != null && step.chosen == PayBackSide.PAYING_BACK) OutcomeBlock(match.outcome, today, currency)
            stringResource(R.string.lend_repaid_continue) to PayBackEvent.Continue
        }
        is PayBackStep.Who -> {
            when {
                step.outcome != null -> OutcomeBlock(step.outcome, today, currency)
                step.error == WhoError.CHOOSE -> LendErrorLine(stringResource(R.string.lend_repaid_choose_loan), centred = true)
                step.error == WhoError.CHANGED -> LendErrorLine(stringResource(R.string.lend_payback_loan_changed), centred = true)
            }
            stringResource(R.string.lend_repaid_mark) to PayBackEvent.MarkAsRepaid
        }
        is PayBackStep.Extra -> {
            if (step.showError) LendErrorLine(stringResource(R.string.lend_payback_choose_one), centred = true)
            stringResource(R.string.lend_repaid_mark) to PayBackEvent.MarkAsRepaid
        }
    }
    AppButton(label = label, onClick = { if (buttonsWork) onEvent(event) }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
    AppButton(
        label = stringResource(R.string.lend_payback_cancel),
        onClick = { if (buttonsWork) onEvent(PayBackEvent.Cancel) },
        modifier = Modifier.fillMaxWidth(),
        style = ButtonStyle.Secondary,
    )
}

/** The Loan Status pill of what the loan becomes and the line under it, centred, 8dp apart (E 115, E 117). */
@Composable
private fun OutcomeBlock(outcome: PayBackOutcome, today: LocalDate, currency: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Space.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoanStatusPill(status = outcome.status)
        AppText(
            text = when (outcome) {
                PayBackOutcome.InFull -> stringResource(R.string.lend_payback_in_full)
                is PayBackOutcome.StillOut -> stringResource(R.string.lend_repaid_still_out, formatMoney(outcome.outAfterMinor, currency))
                is PayBackOutcome.Spread -> givesBackText(outcome.parts, today, currency)
                is PayBackOutcome.MoreThanOwed -> givesBackText(outcome.parts, today, currency)
            },
            style = AppTheme.type.bodyM,
            color = AppTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** "₹3,000 gives back the loan of 2 Nov. ₹1,000 goes to the loan of 10 Nov.": the first loan, then each next one. */
@Composable
internal fun givesBackText(parts: List<PartFace>, today: LocalDate, currency: String): String = parts.mapIndexed { index, part ->
    val day = shortDate(part.lentOn, today)
    val amount = formatMoney(part.amountMinor, currency)
    if (index == 0) {
        stringResource(R.string.lend_payback_gives_back_loan_of, amount, day)
    } else {
        stringResource(R.string.lend_repaid_goes_to_loan_of, amount, day)
    }
}.joinToString(" ")

/** The reason line of Nothing to mark here (E 107; spec-E.md b6). */
@Composable
private fun cannotWords(state: PayBackUiState.Cannot): String = when (state.reason) {
    PayBackRefusal.GONE, PayBackRefusal.NOT_A_PAYMENT -> stringResource(R.string.lend_cannot_gone)
    PayBackRefusal.SPLIT -> stringResource(R.string.lend_payback_cannot_split)
    PayBackRefusal.CARD_BILL -> stringResource(R.string.lend_payback_cannot_card_bill)
    PayBackRefusal.LENT -> stringResource(R.string.lend_payback_cannot_lent)
    PayBackRefusal.ALREADY -> stringResource(R.string.lend_payback_cannot_already)
    PayBackRefusal.MOVED -> state.movedTo?.let { stringResource(R.string.lend_payback_cannot_moved, CurrencyInfo.of(it).namePlural) }
        ?: stringResource(R.string.lend_cannot_gone)
    PayBackRefusal.CURRENCY -> stringResource(R.string.lend_payback_cannot_currency)
    // The loan chosen closed while others are open: Who did you pay back? says so; never shown here.
    PayBackRefusal.NOTHING_OPEN, PayBackRefusal.LOAN_CLOSED -> stringResource(R.string.lend_payback_cannot_nothing_open)
}
