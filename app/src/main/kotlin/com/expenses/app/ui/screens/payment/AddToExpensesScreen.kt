package com.expenses.app.ui.screens.payment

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
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.AppSwitch
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.GhostButtonPair
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.upiIdLineBreaks
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.screens.lend.payBackHintText
import com.expenses.app.ui.theme.Space

/**
 * Add to expenses (design 02-everyday/05-add-to-expenses): the person confirms a payment read from SMS. The amount,
 * when and from which account are shown; "Paid to", the category (guessed) and the note can be changed, and Just me
 * or Family chosen. "Add to <month>" counts it in its month; "Split it instead" opens Split it for the payment
 * (signed out, Sign in first); "Lent to a friend" beside it opens Lent to a friend (design/spec/screens/02-everyday
 * 05). A card bill payment (v0.3.3 102) counts for nobody and is never split nor lent: it has no Count it in, no "Split
 * it instead" and no "Lent to a friend", and its button says "Add".
 *
 * @param state what to show; see [AddToExpensesUiState]. [AddToExpensesUiState.Added] keeps the last form drawn, with
 * its taps ignored, so it fades out under Expense added as the caller moves on ("Result arrival").
 * @param onEvent called with what the person did; see [AddToExpensesEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun AddToExpensesScreen(
    state: AddToExpensesUiState,
    onEvent: (AddToExpensesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Added: the form stays drawn (the same composition, so its Add press finishes) while Expense added arrives.
    val last = remember { LastForm() }
    if (state is AddToExpensesUiState.Form) last.form = state
    val added = state is AddToExpensesUiState.Added
    val shown = if (added) last.form ?: state else state
    val events: (AddToExpensesEvent) -> Unit = if (added) ({}) else onEvent
    when (shown) {
        AddToExpensesUiState.Loading, is AddToExpensesUiState.Added -> PaymentLoading()
        AddToExpensesUiState.Gone -> PaymentGone(onBack = { events(AddToExpensesEvent.Back) })
        is AddToExpensesUiState.AlreadySorted -> AlreadySorted(shown, events, modifier)
        is AddToExpensesUiState.Form -> AddToExpensesForm(shown, events, modifier)
    }
}

/** The last form drawn, kept for the frames of leaving. Not state: it never redraws anything. */
private class LastForm {
    var form: AddToExpensesUiState.Form? = null
}

/** The form for a payment that waits for a decision. */
@Composable
private fun AddToExpensesForm(
    state: AddToExpensesUiState.Form,
    onEvent: (AddToExpensesEvent) -> Unit,
    modifier: Modifier,
) {
    val category = categoryName(state.category, state.custom)
    // A card bill payment is not spending: it is not counted in the month, for anyone, and never split.
    val counted = state.category.countsAsSpending
    val buttonsWork = buttonsWork(page = Unit)
    PaymentPage(
        title = stringResource(R.string.payment_add_title),
        onBack = { onEvent(AddToExpensesEvent.Back) },
        modifier = modifier,
        footer = {
            AppButton(
                label = if (counted) {
                    stringResource(R.string.payment_add_to_month, monthName(state.month))
                } else {
                    stringResource(R.string.payment_add_not_counted)
                },
                onClick = { if (buttonsWork) onEvent(AddToExpensesEvent.Add) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving,
            )
            // A card bill payment is never split, nor lent: what the card bought is. Lent to a friend sits beside Split
            // it instead (design/spec/screens/02-everyday 05); 1.0.0 part E2 (E 114): "Lent or paid back" for a payment
            // that can be paying back money borrowed.
            // 1.0.0 part G (S18): Split only in rupees (R2), Lent only in rupees or an added currency (CL-2); either
            // alone is a full-width Ghost (not drawn).
            if (counted) {
                val payBack = state.payBack != null
                val split = stringResource(R.string.payment_add_split_instead)
                val lend = stringResource(if (payBack) R.string.lend_payback_title else R.string.lend_action)
                val onSplit = { if (buttonsWork) onEvent(AddToExpensesEvent.Split) }
                val onLend = { if (buttonsWork) onEvent(if (payBack) AddToExpensesEvent.PayBack else AddToExpensesEvent.Lend) }
                when {
                    state.splittable && state.lendable -> GhostButtonPair(
                        first = split,
                        onFirst = onSplit,
                        second = lend,
                        onSecond = onLend,
                    )
                    state.splittable -> AppButton(
                        label = split,
                        onClick = onSplit,
                        modifier = Modifier.fillMaxWidth(),
                        style = ButtonStyle.Ghost,
                        size = ButtonSize.Medium,
                    )
                    state.lendable -> AppButton(
                        label = lend,
                        onClick = onLend,
                        modifier = Modifier.fillMaxWidth(),
                        style = ButtonStyle.Ghost,
                        size = ButtonSize.Medium,
                    )
                }
            }
        },
    ) {
        AmountHeader(
            // 1.0.0 part A (A 16): a payment read from a notification says so, and names its app.
            tag = stringResource(if (state.app != null) R.string.paynotif_tag else R.string.payment_tag_from_sms),
            tagTone = if (state.app != null) TagTone.Purple else TagTone.Blue,
            amount = formatMoney(state.amountMinor, state.currency),
            caption = whenSourceAndAppText(state.time, state.account, state.paidWith, state.app),
            // 1.0.0 part E2 (E 114): who the payment may be paying back, under the account line.
            line = state.payBack?.hint?.let { payBackHintText(it) },
        )
        AppInput(
            value = state.payee,
            onValueChange = { onEvent(AddToExpensesEvent.PayeeChanged(it)) },
            label = stringResource(R.string.payment_input_paid_to),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )
        CategoryPicker(
            selected = CategoryChoice(state.category, state.custom?.id),
            onSelect = { onEvent(AddToExpensesEvent.CategoryChosen(it.category, it.customId)) },
            onMore = { onEvent(AddToExpensesEvent.MoreCategories) },
            customCategories = listOfNotNull(state.custom),
        )
        // Count it in: for spending in rupees only (Family is rupees only, W9 review BW9-2; G 216 hides it outside rupees).
        if (state.choosesScope) {
            ScopePicker(selected = state.scope, onSelect = { onEvent(AddToExpensesEvent.ScopeChosen(it)) })
        }
        AppInput(
            value = state.note,
            onValueChange = { onEvent(AddToExpensesEvent.NoteChanged(it)) },
            label = stringResource(R.string.payment_input_note),
            modifier = Modifier.fillMaxWidth(),
            // A 16 draws the empty note with Add expense's hint.
            placeholder = stringResource(R.string.payment_manual_what_for),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        )
        val payee = state.payee.trim()
        SettingRow(
            title = stringResource(R.string.payment_add_always_title),
            subtitle = if (payee.isEmpty()) {
                stringResource(R.string.payment_add_always_subtitle_no_merchant)
            } else {
                // A payee known only by its UPI ID breaks only after its "@" (the row reads it without the marks). With
                // Family chosen the rule remembers that too: "Swiggy is always Food · Family" (06-family/25); a card
                // bill payment and one in another currency are kept Just me ([countedScope]).
                stringResource(
                    if (state.countedScope == ExpenseScope.FAMILY) {
                        R.string.payment_add_always_subtitle_family
                    } else {
                        R.string.payment_add_always_subtitle
                    },
                    upiIdLineBreaks(payee),
                    category,
                )
            },
            icon = AppIcon.Repeat,
            checked = state.alwaysThisCategory,
            onCheckedChange = { onEvent(AddToExpensesEvent.AlwaysThisCategoryChanged(it)) },
            trailing = { AppSwitch(checked = state.alwaysThisCategory, onCheckedChange = null) },
        )
    }
}

/** The payment was added or ignored before this screen opened, for example from the notification. */
@Composable
private fun AlreadySorted(
    state: AddToExpensesUiState.AlreadySorted,
    onEvent: (AddToExpensesEvent) -> Unit,
    modifier: Modifier,
) {
    PaymentPage(
        title = stringResource(R.string.payment_add_title),
        onBack = { onEvent(AddToExpensesEvent.Back) },
        modifier = modifier,
    ) {
        EmptyState(
            icon = when {
                state.movedTo != null -> AppIcon.Coins
                state.paidBack -> AppIcon.Repeat
                state.lent -> AppIcon.Cash
                else -> AppIcon.CheckCircle
            },
            title = stringResource(R.string.payment_add_sorted_title),
            // 1.0.0 part G (S18, plan-1.0.md 1.4): "You marked this payment as moved to US dollars."
            body = state.movedTo?.let { stringResource(R.string.payment_add_sorted_moved, CurrencyInfo.of(it).namePlural) }
                ?: stringResource(
                    when {
                        // 1.0.0 part E2 (E 124).
                        state.paidBack -> R.string.lend_add_sorted_paid_back
                        state.lent -> R.string.lend_add_sorted_lent
                        state.added -> R.string.payment_add_sorted_body_added
                        else -> R.string.payment_add_sorted_body_ignored
                    },
                ),
            modifier = Modifier.padding(top = Space.s16),
        ) {
            if (state.added || state.lent || state.paidBack || state.movedTo != null) {
                AppButton(
                    label = stringResource(R.string.payment_add_see_expense),
                    onClick = { onEvent(AddToExpensesEvent.SeeExpense) },
                    style = ButtonStyle.Secondary,
                    size = ButtonSize.Medium,
                )
            }
        }
    }
}
