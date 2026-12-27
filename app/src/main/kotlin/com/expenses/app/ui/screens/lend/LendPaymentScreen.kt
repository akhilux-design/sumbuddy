package com.expenses.app.ui.screens.lend

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.expenses.app.R
import com.expenses.app.lend.CannotLend
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.screens.payment.AmountHeader
import com.expenses.app.ui.screens.payment.PaymentLoading
import com.expenses.app.ui.screens.payment.PaymentPage
import com.expenses.app.ui.screens.payment.whenSourceAndAppText
import com.expenses.app.ui.theme.Space

/**
 * Lent to a friend (design/spec/screens/02-everyday 254, 256 to 259): the payment at the top, "Who did you lend it to?"
 * with the Name field and the people, an optional note, why it is not counted, and "Mark as lent". Nothing to mark here
 * (A 12) when the payment cannot be lent.
 *
 * @param state what to show; see [LendPaymentUiState]. [LendPaymentUiState.Lent] keeps the last form drawn, with its
 * taps ignored, while the caller moves on to the result.
 * @param onEvent called with what the person did; see [LendPaymentEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun LendPaymentScreen(
    state: LendPaymentUiState,
    onEvent: (LendPaymentEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val last = remember { LastForm() }
    if (state is LendPaymentUiState.Form) last.form = state
    val leaving = state is LendPaymentUiState.Lent
    val shown = if (leaving) last.form ?: state else state
    val events: (LendPaymentEvent) -> Unit = if (leaving) ({}) else onEvent
    when (shown) {
        LendPaymentUiState.Loading, is LendPaymentUiState.Lent -> PaymentLoading()
        is LendPaymentUiState.Cannot -> NothingToMark(shown.reason, onBack = { events(LendPaymentEvent.Back) }, modifier)
        is LendPaymentUiState.Form -> LendForm(shown, events, modifier)
    }
}

/** The last form drawn, kept for the frames of leaving. Not state: it never redraws anything. */
private class LastForm {
    var form: LendPaymentUiState.Form? = null
}

@Composable
private fun LendForm(state: LendPaymentUiState.Form, onEvent: (LendPaymentEvent) -> Unit, modifier: Modifier) {
    val buttonsWork = buttonsWork(page = Unit)
    val header = state.header
    PaymentPage(
        title = stringResource(R.string.lend_pick_title),
        onBack = { onEvent(LendPaymentEvent.Back) },
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_pick_mark),
                onClick = { if (buttonsWork) onEvent(LendPaymentEvent.Mark) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving,
            )
        },
    ) {
        LendHeaderBlock(header)
        PersonPicker(
            state = state.picker,
            showError = state.showError,
            onQueryChange = { onEvent(LendPaymentEvent.QueryChanged(it)) },
            onPick = { onEvent(LendPaymentEvent.PersonPicked(it)) },
            onPickNew = { onEvent(LendPaymentEvent.NewPersonPicked) },
        )
        AppInput(
            value = state.note,
            onValueChange = { onEvent(LendPaymentEvent.NoteChanged(it)) },
            label = stringResource(R.string.lend_pick_note),
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.lend_pick_note_hint),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        InfoRow(
            title = stringResource(R.string.lend_pick_not_counted_title),
            subtitle = stringResource(R.string.lend_pick_not_counted_body),
            icon = AppIcon.Calculator,
        )
    }
}

/** "FROM SMS", "₹2,500", "Today 9:12 · HDFC Bank ••4521" and "Paid to Priya Nair" (A 06). */
@Composable
private fun LendHeaderBlock(header: LendHeader) {
    AmountHeader(
        tag = stringResource(
            when {
                header.typed -> R.string.payment_tag_by_hand
                header.app != null -> R.string.paynotif_tag // 1.0.0 part A, as on Add to expenses (A 16).
                else -> R.string.payment_tag_from_sms
            },
        ),
        tagTone = if (header.typed || header.app != null) TagTone.Purple else TagTone.Blue,
        amount = formatMoney(header.amountMinor, header.currency),
        caption = whenSourceAndAppText(header.time, header.account, header.paidWith, header.app),
        line = header.payee?.takeIf(String::isNotBlank)?.let { stringResource(R.string.lend_pick_paid_to, it) },
    )
}

/** Nothing to mark here (A 12): why, and "Go back". */
@Composable
internal fun NothingToMark(reason: CannotLend, onBack: () -> Unit, modifier: Modifier = Modifier) {
    NothingToMarkPage(
        title = stringResource(R.string.lend_pick_title),
        body = stringResource(
            when (reason) {
                CannotLend.GONE, CannotLend.NOT_A_PAYMENT -> R.string.lend_cannot_gone
                CannotLend.SPLIT -> R.string.lend_cannot_split
                CannotLend.CARD_BILL -> R.string.lend_cannot_card_bill
                CannotLend.ALREADY_LENT -> R.string.lend_cannot_already
                CannotLend.NOT_RUPEES -> R.string.lend_cannot_not_rupees
                // 1.0.0: a payment paying back money borrowed or moved to another currency. Nothing can mark one
                // so before parts E and G add their screens, which give these their own words (questions.md Build S1).
                CannotLend.PAYING_BACK, CannotLend.MOVED -> R.string.lend_cannot_title
            },
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * Nothing to mark here (A 12; 1.0.0 E 107) under the top bar [title]: the cash tile, "Nothing to mark here", one reason
 * line [body], and "Go back".
 */
@Composable
internal fun NothingToMarkPage(title: String, body: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    PaymentPage(title = title, onBack = onBack, modifier = modifier) {
        EmptyState(
            icon = AppIcon.Cash,
            title = stringResource(R.string.lend_cannot_title),
            body = body,
            modifier = Modifier.padding(top = Space.s16),
        ) {
            AppButton(
                label = stringResource(R.string.lend_cannot_go_back),
                onClick = onBack,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        }
    }
}
