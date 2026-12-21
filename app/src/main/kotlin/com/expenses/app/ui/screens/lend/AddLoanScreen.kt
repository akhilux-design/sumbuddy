package com.expenses.app.ui.screens.lend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.payment.AmountField
import com.expenses.app.ui.screens.payment.PaymentLoading
import com.expenses.app.ui.screens.payment.PaymentPage
import com.expenses.app.ui.screens.payment.SystemDatePicker
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate

/**
 * Add a loan (design/spec/screens/03-getting-paid-back 65, 66, 68), a modal: "AMOUNT" with the big "₹0" (the number
 * keyboard comes up with it), "Who did you lend it to?" with the Name field and the people, DATE ("Today, 16 Nov" /
 * "Tap to change the date", the phone's date picker, no day after today), "Note (optional)", the caption that a loan is
 * not spending, and "Add loan". Errors show under the amount and under the people, each with the alert icon (C 75).
 *
 * @param state what to show; [AddLoanUiState.Added] keeps the last form drawn while the caller moves on.
 * @param onEvent what the person did.
 * @param modifier outer modifier.
 * @param focusAmount true opens the screen with the amount focused and the keyboard up; previews pass false.
 */
@Composable
fun AddLoanScreen(state: AddLoanUiState, onEvent: (LoanFormEvent) -> Unit, modifier: Modifier = Modifier, focusAmount: Boolean = true) {
    val last = remember { KeptPage<LoanForm>() }
    if (state is AddLoanUiState.Form) last.value = state.form
    val leaving = state is AddLoanUiState.Added
    val form = if (leaving) last.value else (state as? AddLoanUiState.Form)?.form
    val events: (LoanFormEvent) -> Unit = if (leaving) ({}) else onEvent
    if (form == null) {
        PaymentLoading()
        return
    }
    PaymentPage(
        title = stringResource(R.string.lend_form_add_title),
        onBack = { events(LoanFormEvent.Back) },
        modifier = modifier,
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
        LoanAmountField(form, events, focusAmount)
        LoanPersonAndDate(form, events, nameInput = true, withDate = true)
        LoanNote(form, events)
        NotSpendingCaption()
    }
    LoanDatePicker(form, events)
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
    )
}

/**
 * The read-only amount of a loan from a payment (C 76): "AMOUNT", "₹5,000" in large type, and "12 Nov · HDFC Bank
 * ••4521. The amount and date come from the payment." Read as one item.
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
            text = stringResource(R.string.lend_form_from_payment, loanDayAndSource(day, fromPayment.source)),
            style = AppTheme.type.caption,
            modifier = Modifier.fillMaxWidth(),
            color = AppTheme.colors.textSecondary,
        )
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

/** "A loan is not spending. It is not added to your month." (Caption, secondary). */
@Composable
internal fun NotSpendingCaption() {
    AppText(
        text = stringResource(R.string.lend_form_not_spending),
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
