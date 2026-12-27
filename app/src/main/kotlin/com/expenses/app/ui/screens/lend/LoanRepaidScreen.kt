package com.expenses.app.ui.screens.lend

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.BalanceRow
import com.expenses.app.ui.components.BalanceRowDirection
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.StickerTile
import com.expenses.app.ui.components.StickerTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.motion.keptWhileLeaving
import com.expenses.app.ui.screens.payment.PaymentGone
import com.expenses.app.ui.screens.payment.PaymentLoading
import com.expenses.app.ui.screens.payment.PaymentPage
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Paid back (result) (design/spec/screens/03-getting-paid-back 91, 92, 94, 95): the tick when every loan the money went
 * to is repaid ("Priya paid you back"), else the half-filled circle ("₹2,000 back from Rahul"); what it did to the
 * loans, what stays as money in, the friend's row with what they still owe (Settled, "nothing still out", ₹0, once they
 * owe nothing), "See everything you lent", and Done and Undo.
 *
 * @param state what to show; [LoanRepaidUiState.Undone] keeps the last page drawn, without acting on taps, as the caller
 * leaves.
 * @param onEvent called with what the person did; see [LoanRepaidEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 * @param canSeeLent false while the Lent section is not in the app: the row only informs.
 */
@Composable
fun LoanRepaidScreen(
    state: LoanRepaidUiState,
    onEvent: (LoanRepaidEvent) -> Unit,
    modifier: Modifier = Modifier,
    canSeeLent: Boolean = true,
) {
    val leaving = state == LoanRepaidUiState.Undone
    when (val drawn = keptWhileLeaving(state, leaving) { it is LoanRepaidUiState.Shown }) {
        LoanRepaidUiState.Loading, LoanRepaidUiState.Undone -> PaymentLoading()
        LoanRepaidUiState.Gone -> PaymentGone(onBack = { onEvent(LoanRepaidEvent.Done) })
        is LoanRepaidUiState.Shown -> LoanRepaidContent(drawn, if (leaving) ({}) else onEvent, modifier, canSeeLent)
    }
}

@Composable
private fun LoanRepaidContent(state: LoanRepaidUiState.Shown, onEvent: (LoanRepaidEvent) -> Unit, modifier: Modifier, canSeeLent: Boolean) {
    val buttonsWork = buttonsWork(page = Unit)
    PaymentPage(
        title = null,
        onBack = null,
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_added_done),
                onClick = { if (buttonsWork) onEvent(LoanRepaidEvent.Done) },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.lend_added_undo),
                onClick = { if (buttonsWork) onEvent(LoanRepaidEvent.Undo) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        // The design's tile starts 40dp below the status bar: 8 from the page, 20 here and the 12dp gap (as A 13).
        Spacer(Modifier.height(Space.s20))
        StickerTile(icon = if (state.allRepaid) AppIcon.CheckCircle else AppIcon.Half, tone = StickerTone.Brand, arrival = true)
        AppText(
            text = if (state.allRepaid) {
                stringResource(R.string.lend_paid_back_title, state.friend)
            } else {
                stringResource(R.string.lend_paid_back_part_title, formatMoney(state.placedMinor, state.currency), state.friend)
            },
            style = AppTheme.type.displayL,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        BodyLine(lineText(state.line, state))
        if (state.leftoverMinor > 0) BodyLine(stringResource(R.string.lend_paid_back_left_over, formatMoney(state.leftoverMinor, state.currency)))
        val settled = state.stillOutMinor <= 0
        BalanceRow(
            name = state.friend,
            detail = stringResource(if (settled) R.string.lend_paid_back_nothing_out else R.string.lend_paid_back_still_to_come),
            amount = if (settled) formatMoney(0, state.currency) else "+" + formatMoney(state.stillOutMinor, state.currency),
            initial = state.initial,
            direction = if (settled) BalanceRowDirection.Settled else BalanceRowDirection.OwesYou,
            avatarColor = state.avatarColor,
        )
        InfoRow(
            title = stringResource(R.string.lend_added_see_all),
            subtitle = stringResource(R.string.lend_added_see_all_where),
            icon = AppIcon.Cash,
            onClick = if (canSeeLent) ({ onEvent(LoanRepaidEvent.SeeLent) }) else null,
            opens = canSeeLent,
        )
    }
}

/** A line under the title, in `Body/L`, `color/text/secondary`. */
@Composable
private fun BodyLine(text: String) {
    AppText(text = text, style = AppTheme.type.bodyL, modifier = Modifier.fillMaxWidth(), color = AppTheme.colors.textSecondary)
}

/** What the money did to the loans. */
@Composable
private fun lineText(line: RepaidLine, state: LoanRepaidUiState.Shown): String = when (line) {
    is RepaidLine.InFull -> stringResource(
        R.string.lend_paid_back_in_full,
        formatMoney(line.loanMinor, state.currency),
        shortDate(line.lentOn, state.today),
    )
    is RepaidLine.StillOut -> stringResource(
        R.string.lend_paid_back_still_out,
        formatMoney(line.outMinor, state.currency),
        formatMoney(line.loanMinor, state.currency),
        shortDate(line.lentOn, state.today),
    )
    is RepaidLine.Spread -> spreadText(line.parts, state.today, state.currency)
}
