package com.expenses.app.ui.screens.lend

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.ExpenseRow
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.screens.payment.AmountField
import com.expenses.app.ui.screens.payment.PaymentLoading
import com.expenses.app.ui.screens.payment.PaymentPage
import com.expenses.app.ui.screens.payment.SystemDatePicker
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.screens.payment.sourceText
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate

/**
 * Add a loan (design/spec/screens/03-getting-paid-back 65, 66, 68), a modal: "AMOUNT" with the big "₹0" (the number
 * keyboard comes up with it), "Who did you lend it to?" with the Name field and the people, DATE ("Today, 16 Nov" /
 * "Tap to change the date", the phone's date picker, no day after today), "Note (optional)", the caption that a loan is
 * not spending, and "Add loan". Errors show under the amount and under the people, each with the alert icon (C 75).
 *
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 142, E 143): first the Lent | Borrowed toggle, full width. On
 * Borrowed the heading is "Who did you borrow it from?", the people's lines say what is still to give back, and the
 * caption reads "Giving it back is not counted as spending. …"; while money in could be the loan, the card "Came into
 * your bank?" sits under the toggle and opens the sheet that lists it (E 143).
 *
 * @param state what to show; [AddLoanUiState.Added] and [AddLoanUiState.OpenBorrow] keep the last form drawn while the
 * caller moves on.
 * @param onEvent what the person did.
 * @param modifier outer modifier.
 * @param focusAmount true opens the screen with the amount focused and the keyboard up; previews pass false.
 */
@Composable
fun AddLoanScreen(state: AddLoanUiState, onEvent: (LoanFormEvent) -> Unit, modifier: Modifier = Modifier, focusAmount: Boolean = true) {
    val last = remember { KeptPage<AddLoanUiState.Form>() }
    if (state is AddLoanUiState.Form) last.value = state
    val leaving = state is AddLoanUiState.Added || state is AddLoanUiState.OpenBorrow
    val shown = if (leaving) last.value?.copy(pickingMoneyIn = false) else state as? AddLoanUiState.Form
    val events: (LoanFormEvent) -> Unit = if (leaving) ({}) else onEvent
    val form = shown?.form
    if (shown == null || form == null) {
        PaymentLoading()
        return
    }
    PaymentPage(
        title = stringResource(R.string.lend_form_add_title),
        onBack = { events(LoanFormEvent.Back) },
        // While the money in sheet is open, screen readers see only the sheet.
        modifier = if (shown.pickingMoneyIn) modifier.clearAndSetSemantics {} else modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_form_add),
                onClick = { events(LoanFormEvent.Submit) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Primary,
                size = ButtonSize.Large,
                enabled = !form.saving,
            )
        },
    ) {
        LoanSide(form, events)
        if (shown.showsMoneyIn) CameIntoYourBank(onOpen = { events(LoanFormEvent.OpenMoneyIn) })
        // The sheet opens without the keyboard, so the amount is not focused while it is up (E 143).
        LoanAmountField(form, events, focusAmount && !shown.pickingMoneyIn)
        LoanPersonAndDate(form, events, nameInput = true, withDate = true)
        LoanNote(form, events)
        NotSpendingCaption(form.borrowed)
    }
    LoanDatePicker(form, events)
    if (shown.pickingMoneyIn) BackHandler { events(LoanFormEvent.CloseMoneyIn) }
    AnimatedOverlay(shown.takeIf { it.pickingMoneyIn }) { open ->
        MoneyInSheet(open.moneyIn, form.today, events, this)
    }
}

/**
 * 1.0.0 part E3 (E 142, E 144): the Lent | Borrowed toggle at the top of the form, or nothing when the loan follows its
 * payment; locked, the line under it says why (read with the toggle, so not again on its own).
 */
@Composable
internal fun LoanSide(form: LoanForm, onEvent: (LoanFormEvent) -> Unit) {
    when (form.side) {
        SideSwitch.Hidden -> Unit
        SideSwitch.Open -> LendSideToggle(side = form.direction, onSide = { onEvent(LoanFormEvent.Side(it)) })
        SideSwitch.Locked -> {
            val line = stringResource(R.string.lend_form_side_locked)
            val chosen = stringResource(if (form.borrowed) R.string.lend_side_borrowed else R.string.lend_side_lent)
            LendSideToggle(side = form.direction, onSide = {}, locked = stringResource(R.string.lend_side_locked, chosen, line))
            AppText(
                text = line,
                style = AppTheme.type.caption,
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                color = AppTheme.colors.textSecondary,
            )
        }
    }
}

/**
 * 1.0.0 (E 142): "Came into your bank?" / "Pick the money in, so the loan is linked to it." (Info Row, bank, chevron) on
 * a card; opens the money in sheet (E 143).
 */
@Composable
private fun CameIntoYourBank(onOpen: () -> Unit) {
    SurfaceCard {
        InfoRow(
            title = stringResource(R.string.lend_form_money_in_title),
            subtitle = stringResource(R.string.lend_form_money_in_body),
            icon = AppIcon.Bank,
            onClick = onOpen,
            opens = true,
        )
    }
}

/**
 * 1.0.0 (E 143): the sheet "Came into your bank?": "Money in of the last 30 days, not yet linked to a loan.", the money
 * in as Expense Rows ("Ankit Jain" / "15 Nov · HDFC Bank ••4521", "+₹2,000", "Not spending"), newest first, 4dp apart,
 * and "Close". A row hands that money in to Borrowed from a friend.
 */
@Composable
private fun MoneyInSheet(rows: List<MoneyInRow>, today: LocalDate, onEvent: (LoanFormEvent) -> Unit, overlay: OverlayScope) {
    BottomSheet(
        title = stringResource(R.string.lend_form_money_in_title),
        onDismiss = { onEvent(LoanFormEvent.CloseMoneyIn) },
        overlay = overlay,
    ) {
        AppText(
            text = stringResource(R.string.lend_money_in_sheet_body),
            style = AppTheme.type.bodyM,
            modifier = Modifier.fillMaxWidth(),
            color = AppTheme.colors.textSecondary,
        )
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4)) {
            rows.forEach { row ->
                key(row.expenseId) {
                    ExpenseRow(
                        title = row.payee ?: stringResource(R.string.activity_row_money_in),
                        subtitle = stringResource(
                            R.string.lend_lent_row_detail,
                            shortDate(row.day, today),
                            sourceText(row.account, row.paidWith, row.app),
                        ),
                        amount = "+${formatMoney(row.amountMinor, row.currency)}",
                        meta = stringResource(R.string.activity_row_not_spending),
                        icon = AppIcon.Plus,
                        onClick = overlay.guard { onEvent(LoanFormEvent.MoneyInPicked(row.expenseId)) },
                    )
                }
            }
        }
        AppButton(
            label = stringResource(R.string.lend_money_in_close),
            onClick = overlay.guard { onEvent(LoanFormEvent.CloseMoneyIn) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
    }
}

/** The amount typed in large type (Add expense's field, C 73), with its error under it (C 75). */
@Composable
internal fun LoanAmountField(form: LoanForm, onEvent: (LoanFormEvent) -> Unit, focusOnStart: Boolean) {
    val error = form.amountError?.text(form.currency)
    // The last words stay while the line closes.
    var lastError by remember { mutableStateOf(error.orEmpty()) }
    if (error != null) lastError = error
    AmountField(
        text = form.amountText,
        showError = error != null,
        refusedSubmits = form.refusedSubmits,
        onChange = { onEvent(LoanFormEvent.AmountChanged(it)) },
        focusOnStart = focusOnStart,
        error = lastError,
        compactError = true,
        currency = form.currency,
        // The frames draw it grouped, "₹1,500" (C 73, E 144).
        grouped = true,
    )
}

/**
 * The read-only amount of a loan from a payment (C 76): "AMOUNT", "₹5,000" in large type, and "12 Nov · HDFC Bank
 * ••4521. The amount and date come from the payment." Read as one item. 1.0.0: from money in, "…come from the money in."
 * (E 145); the lent loan from a paying-back payment's extra adds "This loan came from paying Sneha back. It stays lent."
 * (spec-E.md b10, E 149).
 */
@Composable
internal fun FromPaymentAmount(fromPayment: FromPayment, today: LocalDate, currency: String = Expense.INR) {
    val day = shortDate(fromPayment.lentOn, today)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = Space.s8),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SectionLabel(text = stringResource(R.string.lend_form_amount))
        AppText(
            text = formatMoney(fromPayment.amountMinor, currency),
            style = AppTheme.type.amountXL,
            color = AppTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        AppText(
            text = stringResource(
                if (fromPayment.borrowed) R.string.lend_form_from_money_in else R.string.lend_form_from_payment,
                loanDayAndSource(day, fromPayment.source),
            ),
            style = AppTheme.type.caption,
            modifier = Modifier.fillMaxWidth(),
            color = AppTheme.colors.textSecondary,
        )
        fromPayment.staysLentWith?.let { friend ->
            AppText(
                text = stringResource(R.string.lend_form_side_paid_back, friend),
                style = AppTheme.type.caption,
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.textSecondary,
            )
        }
    }
}

/** "Who did you lend it to?" with the people, then, [withDate], DATE and its row. */
@Composable
internal fun LoanPersonAndDate(form: LoanForm, onEvent: (LoanFormEvent) -> Unit, nameInput: Boolean, withDate: Boolean) {
    PersonPicker(
        state = form.picker,
        showError = form.showPersonError,
        onQueryChange = { onEvent(LoanFormEvent.QueryChanged(it)) },
        onPick = { onEvent(LoanFormEvent.PersonPicked(it)) },
        onPickNew = { onEvent(LoanFormEvent.NewPersonPicked) },
        nameInput = nameInput,
        compactError = true,
        direction = form.direction,
    )
    if (withDate) {
        SectionLabel(text = stringResource(R.string.lend_form_date))
        SettingRow(
            title = loanDayText(form.date, form.today),
            subtitle = stringResource(R.string.lend_form_date_change),
            icon = AppIcon.Calendar,
            onClick = { onEvent(LoanFormEvent.PickDate) },
        )
    }
}

/** "Note (optional)" / "What was it for?". */
@Composable
internal fun LoanNote(form: LoanForm, onEvent: (LoanFormEvent) -> Unit) {
    AppInput(
        value = form.note,
        onValueChange = { onEvent(LoanFormEvent.NoteChanged(it)) },
        label = stringResource(R.string.lend_pick_note),
        modifier = Modifier.fillMaxWidth(),
        placeholder = stringResource(R.string.lend_pick_note_hint),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
    )
}

/**
 * "A loan is not spending. It is not added to your month." (Caption, secondary); 1.0.0, [borrowed] (E 142): "Giving it
 * back is not counted as spending. Spent it in cash? Add that spending by hand."
 */
@Composable
internal fun NotSpendingCaption(borrowed: Boolean = false) {
    AppText(
        text = stringResource(if (borrowed) R.string.lend_form_not_spending_borrowed else R.string.lend_form_not_spending),
        style = AppTheme.type.caption,
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.textSecondary,
    )
}

/** The phone's date picker while [LoanForm.pickingDate]: no day after today. */
@Composable
internal fun LoanDatePicker(form: LoanForm, onEvent: (LoanFormEvent) -> Unit) {
    if (form.pickingDate) {
        SystemDatePicker(
            initial = form.date,
            latest = form.today,
            onPicked = { onEvent(LoanFormEvent.DatePicked(it)) },
            onDismiss = { onEvent(LoanFormEvent.DatePickerClosed) },
        )
    }
}
