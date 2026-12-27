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
import com.expenses.app.ui.screens.payment.monthName
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Paid back (result) of a payment (1.0.0, spec-E.md E 119, E 120): the tick when every loan the payment
 * went to is given back ("You paid Sneha back"), else the half-filled circle ("₹2,000 given back to Sneha"); what it did
 * to the loans, what became of the rest ("The other ₹1,000 is now lent to Sneha." or "… is not counted anywhere."),
 * that the whole payment is left out of its month's spending, the lender's row (Settled "nothing still to give back"
 * ₹0, You owe "still to give back" -₹1,000 read without "minus", or, with the rest lent, Owes you "still to come back"
 * +₹1,000), "See everything you lent and borrowed", and Done and Undo.
 *
 * @param state what to show; [PaidBackUiState.Undone] keeps the last page drawn, without acting on taps, as the caller
 * leaves.
 * @param onEvent called with what the person did; see [PaidBackEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 * @param canSeeLent false while the Lent section is not in the app: the row only informs.
 */
@Composable
fun PaidBackScreen(
    state: PaidBackUiState,
    onEvent: (PaidBackEvent) -> Unit,
    modifier: Modifier = Modifier,
    canSeeLent: Boolean = true,
) {
    val leaving = state == PaidBackUiState.Undone
    when (val drawn = keptWhileLeaving(state, leaving) { it is PaidBackUiState.Shown }) {
        PaidBackUiState.Loading, PaidBackUiState.Undone -> PaymentLoading()
        PaidBackUiState.Gone -> PaymentGone(onBack = { onEvent(PaidBackEvent.Done) })
        is PaidBackUiState.Shown -> PaidBackContent(drawn, if (leaving) ({}) else onEvent, modifier, canSeeLent)
    }
}

@Composable
private fun PaidBackContent(state: PaidBackUiState.Shown, onEvent: (PaidBackEvent) -> Unit, modifier: Modifier, canSeeLent: Boolean) {
    val buttonsWork = buttonsWork(page = Unit)
    PaymentPage(
        title = null,
        onBack = null,
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_added_done),
                onClick = { if (buttonsWork) onEvent(PaidBackEvent.Done) },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.lend_added_undo),
                onClick = { if (buttonsWork) onEvent(PaidBackEvent.Undo) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        val currency = state.currency
        // The design's tile starts 40dp below the status bar: 8 from the page, 20 here and the 12dp gap (as B 39).
        Spacer(Modifier.height(Space.s20))
        StickerTile(icon = if (state.allRepaid) AppIcon.CheckCircle else AppIcon.Half, tone = StickerTone.Brand, arrival = true)
        AppText(
            text = if (state.allRepaid) {
                stringResource(R.string.lend_gave_back_title, state.friend)
            } else {
                stringResource(R.string.lend_gave_back_part_title, formatMoney(state.placedMinor, currency), state.friend)
            },
            style = AppTheme.type.displayL,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        BodyLine(lineText(state))
        when (val rest = state.rest) {
            is PaidBackRest.Lent -> BodyLine(stringResource(R.string.lend_gave_back_rest_lent, formatMoney(rest.amountMinor, currency), state.friend))
            is PaidBackRest.NotCounted -> BodyLine(stringResource(R.string.lend_gave_back_rest_not_counted, formatMoney(rest.amountMinor, currency)))
            null -> Unit
        }
        BodyLine(stringResource(R.string.lend_added_body, formatMoney(state.paymentMinor, currency), monthName(state.month)))
        LenderRow(state)
        InfoRow(
            title = stringResource(R.string.lend_borrowed_see_all),
            subtitle = stringResource(R.string.lend_added_see_all_where),
            icon = AppIcon.Cash,
            onClick = if (canSeeLent) ({ onEvent(PaidBackEvent.SeeLent) }) else null,
            opens = canSeeLent,
        )
    }
}

/**
 * The lender's row: with the rest lent to them, what they owe now (Owes you); else what is still to give back to them
 * (You owe, read without "minus", as E 108), or Settled with nothing. Never netted (spec-E.md b11).
 */
@Composable
private fun LenderRow(state: PaidBackUiState.Shown) {
    val currency = state.currency
    when {
        state.rest is PaidBackRest.Lent && state.lentOutMinor > 0 -> BalanceRow(
            name = state.friend,
            detail = stringResource(R.string.lend_added_still_out),
            amount = "+" + formatMoney(state.lentOutMinor, currency),
            initial = state.initial,
            direction = BalanceRowDirection.OwesYou,
            avatarColor = state.avatarColor,
        )
        state.stillToGiveMinor > 0 -> {
            val out = formatMoney(state.stillToGiveMinor, currency)
            BalanceRow(
                name = state.friend,
                detail = stringResource(R.string.lend_borrowed_still_out),
                amount = "-$out",
                initial = state.initial,
                direction = BalanceRowDirection.YouOwe,
                avatarColor = state.avatarColor,
                description = stringResource(R.string.lend_borrowed_row_spoken, state.friend, out),
            )
        }
        else -> BalanceRow(
            name = state.friend,
            detail = stringResource(R.string.lend_gave_back_nothing_out),
            amount = formatMoney(0, currency),
            initial = state.initial,
            direction = BalanceRowDirection.Settled,
            avatarColor = state.avatarColor,
        )
    }
}

/** A line under the title, in `Body/L`, `color/text/secondary`. */
@Composable
private fun BodyLine(text: String) {
    AppText(text = text, style = AppTheme.type.bodyL, modifier = Modifier.fillMaxWidth(), color = AppTheme.colors.textSecondary)
}

/** What the payment did to the loans. */
@Composable
private fun lineText(state: PaidBackUiState.Shown): String = when (val line = state.line) {
    is RepaidLine.InFull -> stringResource(
        R.string.lend_gave_back_in_full,
        formatMoney(line.loanMinor, state.currency),
        shortDate(line.lentOn, state.today),
    )
    is RepaidLine.StillOut -> stringResource(
        R.string.lend_gave_back_still_out,
        formatMoney(line.outMinor, state.currency),
        formatMoney(line.loanMinor, state.currency),
        shortDate(line.lentOn, state.today),
    )
    is RepaidLine.Spread -> givesBackText(line.parts, state.today, state.currency)
}
