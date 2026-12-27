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
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Lent (result) (design/spec/screens/02-everyday 261): the cash tile, "Lent to Priya", that the amount is left out of
 * the month's spending, the friend's row with everything they still owe, "See everything you lent", and Done and Undo.
 * 1.0.0, Borrowed (result) (spec-E.md E 108): "Borrowed from Sneha", that money in is never counted, the friend's You
 * owe row with what is still to give back ("-₹3,000", read "₹3,000 still to give back"), and "See everything you lent
 * and borrowed". Undo is where "Mark as lent" or "Mark as borrowed" was, so Done and Undo do nothing for the first half
 * second ([buttonsWork]): the second tap of a double tap there took the loan back at once.
 *
 * @param state what to show; [LoanAddedUiState.Undone] keeps the last page drawn, without acting on taps, as the
 * caller leaves.
 * @param onEvent called with what the person did; see [LoanAddedEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 * @param canSeeLent false while the Lent section is not in the app: the row only informs.
 */
@Composable
fun LoanAddedScreen(
    state: LoanAddedUiState,
    onEvent: (LoanAddedEvent) -> Unit,
    modifier: Modifier = Modifier,
    canSeeLent: Boolean = true,
) {
    val leaving = state == LoanAddedUiState.Undone
    when (val drawn = keptWhileLeaving(state, leaving) { it is LoanAddedUiState.Shown }) {
        LoanAddedUiState.Loading, LoanAddedUiState.Undone -> PaymentLoading()
        LoanAddedUiState.Gone -> PaymentGone(onBack = { onEvent(LoanAddedEvent.Done) })
        is LoanAddedUiState.Shown -> LoanAddedContent(drawn, if (leaving) ({}) else onEvent, modifier, canSeeLent)
    }
}

@Composable
private fun LoanAddedContent(state: LoanAddedUiState.Shown, onEvent: (LoanAddedEvent) -> Unit, modifier: Modifier, canSeeLent: Boolean) {
    val buttonsWork = buttonsWork(page = Unit)
    PaymentPage(
        title = null,
        onBack = null,
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_added_done),
                onClick = { if (buttonsWork) onEvent(LoanAddedEvent.Done) },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.lend_added_undo),
                onClick = { if (buttonsWork) onEvent(LoanAddedEvent.Undo) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        // The design's tile starts 40dp below the status bar: 8 from the page, 20 here and the 12dp gap.
        Spacer(Modifier.height(Space.s20))
        StickerTile(icon = AppIcon.Cash, tone = StickerTone.Brand, arrival = true)
        val borrowed = state.borrowed
        AppText(
            text = stringResource(if (borrowed) R.string.lend_borrowed_title else R.string.lend_added_title, state.name),
            style = AppTheme.type.displayL,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        AppText(
            text = if (borrowed) {
                stringResource(R.string.lend_borrowed_body)
            } else {
                stringResource(R.string.lend_added_body, formatMoney(state.amountMinor, state.currency), monthName(state.month))
            },
            style = AppTheme.type.bodyL,
            modifier = Modifier.fillMaxWidth(),
            color = AppTheme.colors.textSecondary,
        )
        val out = formatMoney(state.stillOutMinor, state.currency)
        if (borrowed) {
            // Only the borrowed side, never netted with what the friend owes (E 108); read without "minus".
            BalanceRow(
                name = state.name,
                detail = stringResource(R.string.lend_borrowed_still_out),
                amount = "-$out",
                initial = state.initial,
                direction = BalanceRowDirection.YouOwe,
                avatarColor = state.avatarColor,
                description = stringResource(R.string.lend_borrowed_row_spoken, state.name, out),
            )
        } else {
            BalanceRow(
                name = state.name,
                detail = stringResource(R.string.lend_added_still_out),
                amount = "+$out",
                initial = state.initial,
                direction = BalanceRowDirection.OwesYou,
                avatarColor = state.avatarColor,
            )
        }
        InfoRow(
            title = stringResource(if (borrowed) R.string.lend_borrowed_see_all else R.string.lend_added_see_all),
            subtitle = stringResource(R.string.lend_added_see_all_where),
            icon = AppIcon.Cash,
            onClick = if (canSeeLent) ({ onEvent(LoanAddedEvent.SeeLent) }) else null,
            opens = canSeeLent,
        )
    }
}
