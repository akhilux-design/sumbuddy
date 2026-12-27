package com.expenses.app.ui.screens.lend

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.expenses.app.R
import com.expenses.app.lend.BorrowRefusal
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.screens.payment.AmountHeader
import com.expenses.app.ui.screens.payment.PaymentLoading
import com.expenses.app.ui.screens.payment.PaymentPage
import com.expenses.app.ui.screens.payment.whenSourceAndAppText

/**
 * Borrowed from a friend (1.0.0, spec-E.md E 102 to E 106): the money in at the top, "Who did you
 * borrow it from?" with the Name field and the people, an optional note, that it stays on this phone and is never
 * counted, and "Mark as borrowed". Nothing to mark here (E 107) when the money in cannot be marked as borrowed.
 *
 * @param state what to show; see [BorrowPaymentUiState]. [BorrowPaymentUiState.Borrowed] keeps the last form drawn, with
 * its taps ignored, while the caller moves on to the result.
 * @param onEvent called with what the person did; see [BorrowPaymentEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun BorrowPaymentScreen(
    state: BorrowPaymentUiState,
    onEvent: (BorrowPaymentEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val last = remember { LastBorrowForm() }
    if (state is BorrowPaymentUiState.Form) last.form = state
    val leaving = state is BorrowPaymentUiState.Borrowed
    val shown = if (leaving) last.form ?: state else state
    val events: (BorrowPaymentEvent) -> Unit = if (leaving) ({}) else onEvent
    when (shown) {
        BorrowPaymentUiState.Loading, is BorrowPaymentUiState.Borrowed -> PaymentLoading()
        is BorrowPaymentUiState.Cannot -> NothingToMarkPage(
            title = stringResource(R.string.lend_borrow_action),
            body = stringResource(shown.reason.words()),
            onBack = { events(BorrowPaymentEvent.Back) },
            modifier = modifier,
        )
        is BorrowPaymentUiState.Form -> BorrowForm(shown, events, modifier)
    }
}

/** The last form drawn, kept for the frames of leaving. Not state: it never redraws anything. */
private class LastBorrowForm {
    var form: BorrowPaymentUiState.Form? = null
}

@Composable
private fun BorrowForm(state: BorrowPaymentUiState.Form, onEvent: (BorrowPaymentEvent) -> Unit, modifier: Modifier) {
    val buttonsWork = buttonsWork(page = Unit)
    PaymentPage(
        title = stringResource(R.string.lend_borrow_action),
        onBack = { onEvent(BorrowPaymentEvent.Back) },
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_borrow_mark),
                onClick = { if (buttonsWork) onEvent(BorrowPaymentEvent.Mark) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving,
            )
        },
    ) {
        BorrowHeaderBlock(state.header)
        PersonPicker(
            state = state.picker,
            showError = state.showError,
            onQueryChange = { onEvent(BorrowPaymentEvent.QueryChanged(it)) },
            onPick = { onEvent(BorrowPaymentEvent.PersonPicked(it)) },
            onPickNew = { onEvent(BorrowPaymentEvent.NewPersonPicked) },
            direction = LoanDirection.BORROWED,
            nameNote = if (state.upiOnly) stringResource(R.string.lend_borrow_upi_only) else null,
            peopleNote = state.matching.takeIf { it > 1 }?.let { pluralStringResource(R.plurals.lend_borrow_several_match, it, it) },
        )
        AppInput(
            value = state.note,
            onValueChange = { onEvent(BorrowPaymentEvent.NoteChanged(it)) },
            label = stringResource(R.string.lend_pick_note),
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.lend_pick_note_hint),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        InfoRow(
            title = stringResource(R.string.lend_borrow_private_title),
            subtitle = stringResource(R.string.lend_borrow_private_body),
            icon = AppIcon.Lock,
        )
    }
}

/**
 * "FROM SMS", "+₹1,000", "Today 8:15 · HDFC Bank ••4521" and "From Rahul Menon" (E 102). A UPI ID breaks only after its
 * "@" (E 104).
 */
@Composable
private fun BorrowHeaderBlock(header: BorrowHeader) {
    AmountHeader(
        tag = stringResource(
            when {
                header.typed -> R.string.payment_tag_by_hand
                header.app != null -> R.string.paynotif_tag // 1.0.0 part A, as on Lent to a friend.
                else -> R.string.payment_tag_from_sms
            },
        ),
        tagTone = if (header.typed || header.app != null) TagTone.Purple else TagTone.Blue,
        amount = "+" + formatMoney(header.amountMinor, header.currency),
        caption = whenSourceAndAppText(header.time, header.account, header.paidWith, header.app),
        line = header.from?.let { stringResource(R.string.lend_borrow_from, it.replace("@", "@$ZERO_WIDTH_SPACE")) },
    )
}

/** A zero-width space: where a UPI ID may break, after its "@". Screen readers say nothing for it. */
private const val ZERO_WIDTH_SPACE = "\u200B"

/** The reason line of Nothing to mark here (E 107; spec-E.md b3). */
private fun BorrowRefusal.words(): Int = when (this) {
    BorrowRefusal.GONE, BorrowRefusal.NOT_MONEY_IN -> R.string.lend_borrow_cannot_gone
    BorrowRefusal.DELETED -> R.string.lend_borrow_cannot_deleted
    BorrowRefusal.REFUND -> R.string.lend_borrow_cannot_refund
    BorrowRefusal.CURRENCY -> R.string.lend_borrow_cannot_currency
    BorrowRefusal.REPAYMENT -> R.string.lend_borrow_cannot_repayment
    BorrowRefusal.ALREADY -> R.string.lend_borrow_cannot_already
}
