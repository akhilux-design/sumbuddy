package com.expenses.app.ui.screens.lend

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.expenses.app.R
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.Avatar
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.GhostButtonPair
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.LoanStatusPill
import com.expenses.app.ui.components.PageFrame
import com.expenses.app.ui.components.PlaceholderCard
import com.expenses.app.ui.components.PlaceholderRow
import com.expenses.app.ui.components.RepaymentRow
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.motion.FadeThroughContent
import com.expenses.app.ui.screens.payment.SystemDatePicker
import com.expenses.app.ui.screens.payment.accountText
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** "16 Nov 2026": the day a loan was lent, always with its year (C 62). */
private val LentOnDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * A loan's page (design/spec/screens/03-getting-paid-back 47, 48, 50 to 52): a push screen with "Loan" and "Edit" in
 * the top bar. At the top, centred: the friend's avatar, "Lent to Priya", the amount and the Loan Status pill. One
 * card: what is still to come back ("Nothing back yet", "₹2,000 of ₹5,000 is back"; once repaid "Paid back in full" /
 * "On 1 Nov"), the day it was lent, the note, and the payment it came from, which opens its Expense detail ("Added by
 * hand" / "No payment behind it", or "Payment no longer on this phone", neither of which opens anything). PAID BACK
 * lists the repayments, each with "Remove", or "Nothing back yet.". While something is still out the footer has "Mark
 * as repaid", then "Add a repayment" and "Remind" side by side; a repaid loan has no footer.
 *
 * Over the page (part D): the questions "Mark as repaid?" (C 67) and "Remove this repayment?" (C 70), and the sheets
 * "Add a repayment" (C 68, C 69, with the phone's date picker) and "Remind Rahul" (C 71). While a sheet is open, Back
 * closes it and screen readers see only the sheet.
 *
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 136 to E 141, E 149): a borrowed loan reads "Borrowed from Sneha",
 * "₹3,000 still to give back" / "Nothing given back yet", "Borrowed on", and names its money in ("₹3,000 from Sneha Rao"
 * / "The money in · HDFC Bank ••4521"); its footer is "Mark as repaid" and one full-width "Add a repayment" (no Remind).
 * The lent loan made from what a paying-back payment paid over names that payment ("₹4,000 to Sneha Rao" / "Paid back
 * more than you owed · HDFC Bank ••4521", E 149).
 *
 * @param state what to show.
 * @param onEvent what the person did.
 * @param modifier layout changes from the caller.
 */
@Composable
fun LoanScreen(state: LoanUiState, onEvent: (LoanEvent) -> Unit, modifier: Modifier = Modifier) {
    // Gone: keep drawing the last shown page while the screen leaves, instead of sliding out an empty frame.
    val last = remember { KeptPage<LoanUiState.Shown>() }
    if (state is LoanUiState.Shown) last.value = state
    val drawn = if (state == LoanUiState.Gone) last.value ?: state else state
    FadeThroughContent(targetState = drawn, contentKey = { it::class }, isLoading = { it is LoanUiState.Loading }) { shown ->
        when (shown) {
            is LoanUiState.Shown -> Box(modifier = modifier.fillMaxSize()) {
                LoanPage(shown, onEvent, if (shown.sheet != null) Modifier.clearAndSetSemantics {} else Modifier)
                LoanOverlays(shown, onEvent)
            }
            else -> PageFrame(title = stringResource(R.string.lend_loan_title), onBack = { onEvent(LoanEvent.Back) }, modifier = modifier) {
                if (shown == LoanUiState.Loading) {
                    PlaceholderCard(description = stringResource(R.string.lend_loan_loading))
                    PlaceholderRow()
                }
            }
        }
    }
}

@Composable
private fun LoanPage(state: LoanUiState.Shown, onEvent: (LoanEvent) -> Unit, modifier: Modifier) {
    PageFrame(
        title = stringResource(R.string.lend_loan_title),
        onBack = { onEvent(LoanEvent.Back) },
        modifier = modifier,
        actionLabel = stringResource(R.string.lend_loan_edit),
        onAction = { onEvent(LoanEvent.Edit) },
        footer = if (state.open) ({ LoanFooter(state.borrowed, onEvent) }) else null,
    ) {
        LoanHeader(state)
        SurfaceCard {
            LoanStateRow(state)
            InfoRow(
                title = state.lentOn.format(LentOnDate),
                subtitle = stringResource(if (state.borrowed) R.string.lend_loan_borrowed_on else R.string.lend_loan_lent_on),
                icon = AppIcon.Calendar,
            )
            InfoRow(
                title = state.note ?: stringResource(R.string.lend_loan_no_note),
                subtitle = stringResource(R.string.lend_loan_note),
                icon = AppIcon.Edit,
            )
            LoanSourceRow(state.amountMinor, state.currency, state.source, state.borrowed, onEvent)
        }
        SectionLabel(text = stringResource(R.string.lend_loan_paid_back))
        if (state.repayments.isEmpty()) {
            AppText(
                text = stringResource(if (state.borrowed) R.string.lend_loan_nothing_given_back_line else R.string.lend_loan_nothing_back_line),
                style = AppTheme.type.bodyM,
                color = AppTheme.colors.textSecondary,
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
                state.repayments.forEach { paid ->
                    key(paid.repaymentId) { Repayment(paid, state.today, state.currency, state.borrowed, onEvent) }
                }
            }
        }
    }
}

/** The question or the sheet open over the page, and the phone's date picker of "Add a repayment". */
@Composable
private fun LoanOverlays(state: LoanUiState.Shown, onEvent: (LoanEvent) -> Unit) {
    if (state.sheet != null) BackHandler { onEvent(LoanEvent.CloseSheet) }
    AnimatedOverlay(state.sheet?.let { it to state }) { (sheet, shown) ->
        when (sheet) {
            is LoanSheet.AddRepayment -> AddRepaymentSheet(
                sheet = sheet,
                friend = shown.shortName,
                outMinor = shown.outMinor,
                today = shown.today,
                onEvent = onEvent,
                overlay = this,
                currency = shown.currency,
                borrowed = shown.borrowed,
            )
            LoanSheet.Remind -> RemindSheet(
                reminder = shown.reminder(),
                onShare = { onEvent(LoanEvent.ShareReminder(it)) },
                onDismiss = { onEvent(LoanEvent.CloseSheet) },
                overlay = this,
            )
        }
    }
    AnimatedOverlay(state.asking?.let { it to state }) { (asking, shown) ->
        when (asking) {
            LoanQuestion.MarkRepaid -> MarkRepaidDialog(
                friend = shown.shortName,
                outMinor = shown.outMinor,
                onConfirm = { onEvent(LoanEvent.ConfirmMarkRepaid) },
                onDismiss = { onEvent(LoanEvent.DismissQuestion) },
                overlay = this,
                currency = shown.currency,
                borrowed = shown.borrowed,
            )
            is LoanQuestion.RemoveRepayment -> RemoveRepaymentDialog(
                question = asking,
                onConfirm = { onEvent(LoanEvent.ConfirmRemove) },
                onDismiss = { onEvent(LoanEvent.DismissQuestion) },
                overlay = this,
                currency = shown.currency,
                borrowed = shown.borrowed,
                friend = shown.shortName,
                payment = shown.repayments.firstOrNull { it.repaymentId == asking.repaymentId }?.payment,
                today = shown.today,
            )
        }
    }
    val picking = (state.sheet as? LoanSheet.AddRepayment)?.takeIf { it.pickingDate }
    if (picking != null) {
        SystemDatePicker(
            initial = picking.date,
            latest = state.today,
            onPicked = { onEvent(LoanEvent.RepaymentDatePicked(it)) },
            onDismiss = { onEvent(LoanEvent.RepaymentDatePickerClosed) },
        )
    }
}

/**
 * The avatar, "Lent to Priya" (Heading/M, secondary), the amount (Amount/XL) and the Loan Status pill, centred, 8dp
 * apart, 16dp above the card. Screen readers read it as one item ("Lent to Priya, ₹2,500, Not repaid").
 */
@Composable
private fun LoanHeader(state: LoanUiState.Shown) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(bottom = Space.s16),
        verticalArrangement = Arrangement.spacedBy(Space.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Avatar(initial = state.initial, color = state.avatarColor)
        AppText(
            text = stringResource(if (state.borrowed) R.string.lend_loan_borrowed_from else R.string.lend_loan_lent_to, state.shortName),
            style = AppTheme.type.headingM,
            color = AppTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        AppText(text = formatMoney(state.amountMinor, state.currency), style = AppTheme.type.amountXL, color = AppTheme.colors.textPrimary, maxLines = 1)
        LoanStatusPill(status = state.status)
    }
}

/**
 * "₹2,500 still to come back" / "Nothing back yet" or "₹2,000 of ₹5,000 is back" (clock); repaid: "Paid back in full" /
 * "On 1 Nov" (tick). 1.0.0, borrowed (E 136 to E 138): "₹3,000 still to give back" / "Nothing given back yet" or "₹2,000
 * of ₹3,000 is given back"; repaid: "Given back in full" / "On 1 Nov".
 */
@Composable
private fun LoanStateRow(state: LoanUiState.Shown) {
    val borrowed = state.borrowed
    if (state.status == LoanStatus.REPAID) {
        InfoRow(
            title = stringResource(if (borrowed) R.string.lend_loan_given_back_title else R.string.lend_loan_repaid_title),
            subtitle = stringResource(R.string.lend_loan_repaid_on, state.repaidOn?.let { shortDate(it, state.today) }.orEmpty()),
            icon = AppIcon.CheckCircle,
        )
    } else {
        val out = formatMoney(state.outMinor, state.currency)
        InfoRow(
            title = if (borrowed) stringResource(R.string.lend_borrow_still_out, out) else stringResource(R.string.lend_loan_still_out, out),
            subtitle = if (state.backMinor > 0) {
                stringResource(
                    if (borrowed) R.string.lend_loan_part_given_back else R.string.lend_loan_part_back,
                    formatMoney(state.backMinor, state.currency),
                    formatMoney(state.amountMinor, state.currency),
                )
            } else {
                stringResource(if (borrowed) R.string.lend_loan_nothing_given_back else R.string.lend_loan_nothing_back)
            },
            icon = AppIcon.Clock,
        )
    }
}

/**
 * The payment the loan came from: "₹2,500 to Priya Nair" / "The payment · HDFC ••4521" with a chevron, which opens
 * its Expense detail; "Added by hand" / "No payment behind it" (cash); "Payment no longer on this phone" / "The loan
 * stays as it is" (receipt). The last two open nothing. 1.0.0, borrowed (E 136, E 138): "₹3,000 from Sneha Rao" / "The
 * money in · HDFC Bank ••4521"; "Added by hand" / "No money in behind it"; "Money in no longer on this phone". The lent
 * loan from a paying-back payment's extra (E 149): "₹4,000 to Sneha Rao" / "Paid back more than you owed · HDFC Bank
 * ••4521", which opens that payment.
 */
@Composable
private fun LoanSourceRow(amountMinor: Long, currency: String, source: LoanSource, borrowed: Boolean, onEvent: (LoanEvent) -> Unit) {
    when (source) {
        is LoanSource.Payment -> {
            val amount = formatMoney(amountMinor, currency)
            // 1.0.0 part A: with no account, a payment read from a notification names its app.
            val account = source.account?.let { accountText(it) } ?: source.app?.let { stringResource(it.name) }
            InfoRow(
                title = source.payee?.let {
                    if (borrowed) stringResource(R.string.lend_loan_amount_from, amount, it) else stringResource(source.payeeWording.amountAndPayee, amount, it)
                } ?: amount,
                subtitle = when {
                    borrowed && account != null -> stringResource(R.string.lend_loan_money_in_from, account)
                    borrowed -> stringResource(R.string.lend_loan_money_in)
                    account != null -> stringResource(R.string.lend_loan_payment_from, account)
                    else -> stringResource(R.string.lend_loan_payment)
                },
                icon = AppIcon.Receipt,
                onClick = { onEvent(LoanEvent.OpenPayment(source.expenseId)) },
                opens = true,
            )
        }
        is LoanSource.PaidBackRest -> {
            val payment = source.payment
            val amount = formatMoney(source.paymentMinor, currency)
            val account = payment.account?.let { accountText(it) } ?: payment.app?.let { stringResource(it.name) }
            InfoRow(
                title = payment.payee?.let { stringResource(payment.payeeWording.amountAndPayee, amount, it) } ?: amount,
                subtitle = account?.let { stringResource(R.string.lend_loan_paid_back_more_from, it) } ?: stringResource(R.string.lend_loan_paid_back_more),
                icon = AppIcon.Receipt,
                onClick = { onEvent(LoanEvent.OpenPayment(payment.expenseId)) },
                opens = true,
            )
        }
        LoanSource.ByHand -> InfoRow(
            title = stringResource(R.string.lend_loan_by_hand_title),
            subtitle = stringResource(if (borrowed) R.string.lend_loan_by_hand_no_money_in else R.string.lend_loan_by_hand_body),
            icon = AppIcon.Cash,
        )
        LoanSource.PaymentGone -> InfoRow(
            title = stringResource(if (borrowed) R.string.lend_loan_money_in_gone_title else R.string.lend_loan_payment_gone_title),
            subtitle = stringResource(R.string.lend_loan_payment_gone_body),
            icon = AppIcon.Receipt,
        )
    }
}

/**
 * "₹2,000" / "16 Nov · from SMS · HDFC ••4521" (or "1 Nov · by hand", or "16 Nov · from a Google Pay notification")
 * with "Remove".
 */
@Composable
private fun Repayment(paid: LoanRepaymentRow, today: LocalDate, currency: String, borrowed: Boolean, onEvent: (LoanEvent) -> Unit) {
    val amount = formatMoney(paid.amountMinor, currency)
    val day = shortDate(paid.paidOn, today)
    val account = paid.account?.let { accountText(it) }
    // 1.0.0 part A: money in read from a notification says which ("from a Google Pay notification").
    val from = paid.app?.let { stringResource(it.from) }
    val subtitle = when {
        !paid.fromSms -> stringResource(R.string.lend_person_by_hand, day)
        from != null && account != null -> stringResource(R.string.paynotif_loan_from_app_account, day, from, account)
        from != null -> stringResource(R.string.paynotif_loan_from_app, day, from)
        account != null -> stringResource(R.string.lend_loan_from_sms_account, day, account)
        else -> stringResource(R.string.lend_loan_from_sms, day)
    }
    val description = when {
        !paid.fromSms -> stringResource(R.string.lend_loan_read_by_hand, amount, day)
        // 1.0.0 (spec-E.md accessibility): a part of a borrowed loan given back by a payment.
        borrowed -> stringResource(R.string.lend_loan_read_from_payment, amount, day)
        from != null -> stringResource(R.string.paynotif_loan_read_from_app, amount, day, from)
        else -> stringResource(R.string.lend_loan_read_from_sms, amount, day)
    }
    RepaymentRow(
        amount = amount,
        subtitle = subtitle,
        description = description,
        actionLabel = stringResource(R.string.lend_loan_remove),
        actionDescription = stringResource(R.string.lend_loan_remove_read),
        onAction = { onEvent(LoanEvent.RemoveRepayment(paid.repaymentId)) },
    )
}

/**
 * "Mark as repaid" (Primary Large), then "Add a repayment" and "Remind" (Ghost Medium) in one row, 12dp apart. 1.0.0, a
 * borrowed loan (E 136): "Add a repayment" alone, full width; nobody is reminded of money the user owes.
 */
@Composable
private fun LoanFooter(borrowed: Boolean, onEvent: (LoanEvent) -> Unit) {
    AppButton(
        label = stringResource(R.string.lend_loan_mark_repaid),
        onClick = { onEvent(LoanEvent.MarkRepaid) },
        modifier = Modifier.fillMaxWidth(),
        style = ButtonStyle.Primary,
        size = ButtonSize.Large,
    )
    if (borrowed) {
        AppButton(
            label = stringResource(R.string.lend_loan_add_repayment),
            onClick = { onEvent(LoanEvent.AddRepayment) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
        return
    }
    // Each takes half the width; a label that does not fit its half takes its own width, so neither wraps.
    GhostButtonPair(
        first = stringResource(R.string.lend_loan_add_repayment),
        onFirst = { onEvent(LoanEvent.AddRepayment) },
        second = stringResource(R.string.lend_loan_remind),
        onSecond = { onEvent(LoanEvent.Remind) },
        divider = false,
    )
}
