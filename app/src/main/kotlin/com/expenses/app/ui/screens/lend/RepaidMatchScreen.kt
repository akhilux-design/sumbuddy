package com.expenses.app.ui.screens.lend

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.lend.MatchReason
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.BalanceRow
import com.expenses.app.ui.components.BalanceRowDirection
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.LoanStatusPill
import com.expenses.app.ui.components.OptionCard
import com.expenses.app.ui.components.PageFrame
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.screens.settle.MoneyReceivedHeader
import com.expenses.app.ui.screens.settle.OwedFor
import com.expenses.app.ui.screens.settle.sameNameText
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate

/**
 * Money received for a loan (design/spec/screens/03-getting-paid-back 77, 81 to 84, 87, 89, 90): the money in at the
 * top ("From SMS", "+₹2,000", "HDFC Bank ••4521 · just now"; "From a notification" and the app for money read from one),
 * then the question of the step:
 * - "Was this Rahul paying you back?" (B 31 to B 34): MONEY YOU LENT with the loan's Balance Row, "Another loan or
 *   person", why ("Same name" or "Same amount"), and above "Yes, mark as repaid" / "No, something else" the Loan Status
 *   pill of what the loan becomes with its line;
 * - "What was this ₹1,200 from Rahul?" (B 35): "Paying back a loan" or "Settling up in Flat 302", "Two things match",
 *   Continue;
 * - "Who paid you back?" (B 36): one card per open loan, "Mark as repaid", and "Choose a loan." above the buttons when
 *   none is chosen (B 38).
 * Nothing to mark (B 37) when there is nothing to mark.
 *
 * @param state what to show; see [RepaidMatchUiState]. [RepaidMatchUiState.Marked] and [RepaidMatchUiState.OpenGroup]
 * keep the last page drawn, with its taps ignored, while the caller moves on.
 * @param onEvent called with what the person did; see [RepaidMatchEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun RepaidMatchScreen(state: RepaidMatchUiState, onEvent: (RepaidMatchEvent) -> Unit, modifier: Modifier = Modifier) {
    val last = remember { LastShown() }
    if (state is RepaidMatchUiState.Shown) last.shown = state
    val leaving = state == RepaidMatchUiState.Marked || state == RepaidMatchUiState.OpenGroup || state is RepaidMatchUiState.OpenBorrow
    val drawn = if (leaving) last.shown ?: state else state
    val events: (RepaidMatchEvent) -> Unit = if (leaving) ({}) else onEvent
    val title = stringResource(R.string.settle_match_title)
    when (drawn) {
        RepaidMatchUiState.Loading, RepaidMatchUiState.Marked, RepaidMatchUiState.OpenGroup, is RepaidMatchUiState.OpenBorrow ->
            PageFrame(title = title, onBack = { events(RepaidMatchEvent.Back) }, modifier = modifier) {}
        RepaidMatchUiState.NothingToMark -> NothingToMarkPage(title, onBack = { events(RepaidMatchEvent.Back) }, modifier)
        is RepaidMatchUiState.Shown -> RepaidPage(drawn, title, events, modifier)
    }
}

/** The last page drawn, kept for the frames of leaving. Not state: it never redraws anything. */
private class LastShown {
    var shown: RepaidMatchUiState.Shown? = null
}

@Composable
private fun RepaidPage(state: RepaidMatchUiState.Shown, title: String, onEvent: (RepaidMatchEvent) -> Unit, modifier: Modifier) {
    val back = { onEvent(if (state.canStepBack) RepaidMatchEvent.StepBack else RepaidMatchEvent.Back) }
    // Who paid you back? opened from the question before: Back returns to it, not out of the screen.
    BackHandler(enabled = state.canStepBack) { onEvent(RepaidMatchEvent.StepBack) }
    val step = state.step
    PageFrame(
        title = title,
        onBack = back,
        modifier = modifier,
        footer = { RepaidFooter(step, state.saving, state.canBorrow, state.header.today, state.header.currency, onEvent) },
    ) {
        val header = state.header
        MoneyReceivedHeader(
            amountMinor = header.amountMinor,
            accountName = header.accountName,
            accountLast4 = header.accountLast4,
            minutesAgo = header.minutesAgo,
            day = header.olderDay?.let { shortDate(it, header.today) },
            currency = header.currency,
            app = header.app,
        )
        when (step) {
            is RepaidStep.Question -> QuestionBody(step, header.today, header.currency, header.app, onEvent)
            is RepaidStep.LoanOrGroup -> LoanOrGroupBody(step, header.amountMinor, onEvent)
            is RepaidStep.Choose -> ChooseBody(step, header.today, header.currency, onEvent)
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

/**
 * B 31 to B 34: the loan suggested, "Another loan or person" and why it was suggested. Money read from a notification
 * ([app]) says the notification named the friend, or that the name in it was unclear (1.0.0 W4 review, BW4-1).
 */
@Composable
private fun QuestionBody(
    step: RepaidStep.Question,
    today: LocalDate,
    currency: String,
    app: PaymentApp?,
    onEvent: (RepaidMatchEvent) -> Unit,
) {
    val loan = step.loan
    StepHeading(stringResource(R.string.lend_repaid_question, loan.friend))
    SectionLabel(text = stringResource(R.string.lend_repaid_money_you_lent))
    BalanceRow(
        name = loan.friend,
        detail = stringResource(R.string.lend_repaid_lent_on, formatMoney(loan.amountMinor, currency), shortDate(loan.lentOn, today)),
        amount = stringResource(R.string.settle_match_amount, formatMoney(loan.outMinor, currency)),
        initial = loan.initial,
        direction = BalanceRowDirection.OwesYou,
        avatarColor = loan.avatarColor,
    )
    AppButton(
        label = stringResource(R.string.lend_repaid_another),
        onClick = { onEvent(RepaidMatchEvent.AnotherLoan) },
        modifier = Modifier.fillMaxWidth(),
        style = ButtonStyle.Ghost,
        size = ButtonSize.Medium,
    )
    when (step.reason) {
        MatchReason.SAME_NAME -> InfoRow(
            title = stringResource(R.string.lend_repaid_same_name),
            subtitle = sameNameText(app, step.smsName),
            icon = AppIcon.User,
        )
        MatchReason.SAME_AMOUNT -> InfoRow(
            title = stringResource(R.string.lend_repaid_same_amount),
            subtitle = stringResource(
                if (app != null) R.string.paynotif_repaid_same_amount_body else R.string.lend_repaid_same_amount_body,
                loan.friend,
            ),
            icon = AppIcon.Target,
        )
    }
}

/** B 35: "Paying back a loan" or "Settling up in Flat 302", and why the app asks. */
@Composable
private fun LoanOrGroupBody(step: RepaidStep.LoanOrGroup, amountMinor: Long, onEvent: (RepaidMatchEvent) -> Unit) {
    // Only money in rupees can settle a group (groups are in rupees only, spec-G.md decision 7): every amount here is in
    // rupees.
    val amount = formatMoney(amountMinor, Expense.INR)
    val groupOwed = formatMoney(step.groupOwedMinor, Expense.INR)
    StepHeading(
        step.sameFriend?.let { stringResource(R.string.lend_repaid_which, amount, it) }
            ?: stringResource(R.string.lend_repaid_which_no_name, amount),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Space.s12),
    ) {
        val loanOwed = formatMoney(step.loanOwedMinor, Expense.INR)
        OptionCard(
            title = stringResource(R.string.lend_repaid_paying_loan),
            subtitle = step.loanFriend?.let { stringResource(R.string.lend_repaid_paying_loan_body, it, loanOwed) }
                ?: pluralStringResource(R.plurals.lend_repaid_paying_loan_friends, step.loanFriends, step.loanFriends, loanOwed),
            icon = AppIcon.Cash,
            selected = step.chosen == RepaidSide.LOAN,
            onClick = { onEvent(RepaidMatchEvent.SidePicked(RepaidSide.LOAN)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OptionCard(
            title = when (val owed = step.owedFor) {
                is OwedFor.Group -> stringResource(R.string.lend_repaid_settling_in, owed.name)
                OwedFor.Direct -> stringResource(R.string.lend_repaid_settling_with, step.groupFriend)
                is OwedFor.Several -> pluralStringResource(R.plurals.lend_repaid_settling_groups, owed.count, owed.count)
            },
            subtitle = stringResource(R.string.lend_repaid_owes_there, step.groupFriend, groupOwed),
            icon = AppIcon.Users,
            selected = step.chosen == RepaidSide.GROUP,
            onClick = { onEvent(RepaidMatchEvent.SidePicked(RepaidSide.GROUP)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    InfoRow(
        title = stringResource(R.string.lend_repaid_two_match),
        subtitle = if (step.sameFriend == null) {
            stringResource(R.string.lend_repaid_two_match_body_other, step.groupFriend, groupOwed)
        } else {
            when (val owed = step.owedFor) {
                is OwedFor.Group -> stringResource(R.string.lend_repaid_two_match_body, step.sameFriend, groupOwed, owed.name)
                OwedFor.Direct -> stringResource(R.string.lend_repaid_two_match_body_direct, step.sameFriend, groupOwed)
                is OwedFor.Several ->
                    pluralStringResource(R.plurals.lend_repaid_two_match_body_groups, owed.count, step.sameFriend, groupOwed, owed.count)
            }
        },
        icon = AppIcon.Target,
    )
}

/** B 36: one card per open loan. */
@Composable
private fun ChooseBody(step: RepaidStep.Choose, today: LocalDate, currency: String, onEvent: (RepaidMatchEvent) -> Unit) {
    StepHeading(stringResource(R.string.lend_repaid_who))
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
                onClick = { onEvent(RepaidMatchEvent.LoanPicked(loan.loanId)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The buttons of each step, and above them what the loan becomes (B 31 to B 34) or "Choose a loan." (B 38). */
@Composable
private fun ColumnScope.RepaidFooter(
    step: RepaidStep,
    saving: Boolean,
    canBorrow: Boolean,
    today: LocalDate,
    currency: String,
    onEvent: (RepaidMatchEvent) -> Unit,
) {
    // A step takes the place of the one before, with its buttons where that one's were.
    val buttonsWork = buttonsWork(page = step::class)
    val (label, event) = when (step) {
        is RepaidStep.Question -> {
            OutcomeBlock(step.outcome, today, currency)
            stringResource(R.string.lend_repaid_yes) to RepaidMatchEvent.Yes
        }
        is RepaidStep.LoanOrGroup -> stringResource(R.string.lend_repaid_continue) to RepaidMatchEvent.Continue
        is RepaidStep.Choose -> {
            if (step.showError) LendErrorLine(stringResource(R.string.lend_repaid_choose_loan), centred = true)
            stringResource(R.string.lend_repaid_mark) to RepaidMatchEvent.MarkChosen
        }
    }
    AppButton(label = label, onClick = { if (buttonsWork) onEvent(event) }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
    AppButton(
        label = stringResource(R.string.lend_repaid_no),
        onClick = { if (buttonsWork) onEvent(RepaidMatchEvent.No) },
        modifier = Modifier.fillMaxWidth(),
        style = ButtonStyle.Secondary,
    )
    // 1.0.0 (spec-E.md b11, E 111): the third answer, on the question and on B 35, never on "Who paid you back?", and
    // only for money in that can be marked as borrowed (b3): a refund into a card or wallet cannot.
    if (!canBorrow) return
    val lender = when (step) {
        is RepaidStep.Question -> step.loan.friend
        is RepaidStep.LoanOrGroup -> step.sameFriend
        is RepaidStep.Choose -> return
    }
    AppButton(
        label = lender?.let { stringResource(R.string.lend_repaid_lent_me, it) } ?: stringResource(R.string.lend_repaid_friend_lent_me),
        onClick = { if (buttonsWork) onEvent(RepaidMatchEvent.FriendLent) },
        modifier = Modifier.fillMaxWidth(),
        style = ButtonStyle.Ghost,
        size = ButtonSize.Medium,
        enabled = !saving,
    )
}

/** The Loan Status pill of what the loan becomes and the line under it, centred, 8dp apart (B 31 to B 34). */
@Composable
private fun OutcomeBlock(outcome: RepaidOutcome, today: LocalDate, currency: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Space.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoanStatusPill(status = outcome.status)
        AppText(
            text = outcomeText(outcome, today, currency),
            style = AppTheme.type.bodyM,
            color = AppTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The line of what marking does: B 31 to B 34. */
@Composable
private fun outcomeText(outcome: RepaidOutcome, today: LocalDate, currency: String): String = when (outcome) {
    is RepaidOutcome.StillOut -> stringResource(R.string.lend_repaid_still_out, formatMoney(outcome.outAfterMinor, currency))
    RepaidOutcome.InFull -> stringResource(R.string.lend_repaid_in_full)
    is RepaidOutcome.Spread -> spreadText(outcome.parts, today, currency)
    is RepaidOutcome.LeftOver -> stringResource(
        R.string.lend_repaid_left_over,
        outcome.friend,
        formatMoney(outcome.owedMinor, currency),
        formatMoney(outcome.leftoverMinor, currency),
    )
}

/** "₹5,000 repays the loan of 12 Nov. ₹1,000 goes to the loan of 14 Nov.": the first loan, then each next one. */
@Composable
internal fun spreadText(parts: List<PartFace>, today: LocalDate, currency: String = Expense.INR): String = parts.mapIndexed { index, part ->
    val day = shortDate(part.lentOn, today)
    val amount = formatMoney(part.amountMinor, currency)
    if (index == 0) {
        stringResource(R.string.lend_repaid_repays_loan_of, amount, day)
    } else {
        stringResource(R.string.lend_repaid_goes_to_loan_of, amount, day)
    }
}.joinToString(" ")

/** Nothing to mark (B 37): the search icon, why, and "Go back", as the group's Nothing to clear. */
@Composable
private fun NothingToMarkPage(title: String, onBack: () -> Unit, modifier: Modifier) {
    PageFrame(title = title, onBack = onBack, modifier = modifier) {
        // Design B 37: the Body's top padding is 24, PageFrame gives 8 of it.
        EmptyState(
            icon = AppIcon.Search,
            title = stringResource(R.string.lend_repaid_nothing_title),
            body = stringResource(R.string.lend_repaid_nothing_body),
            modifier = Modifier.padding(top = Space.s16),
        ) {
            AppButton(
                label = stringResource(R.string.lend_repaid_go_back),
                onClick = onBack,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        }
    }
}
