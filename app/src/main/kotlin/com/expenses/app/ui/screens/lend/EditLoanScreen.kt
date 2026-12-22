package com.expenses.app.ui.screens.lend

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.screens.payment.PaymentLoading
import com.expenses.app.ui.screens.payment.PaymentPage

/**
 * Edit loan (design/spec/screens/03-getting-paid-back 71, 74, 76), a modal. For a loan made from a payment (C 76): the
 * amount read-only with "12 Nov · HDFC Bank ••4521. The amount and date come from the payment.", "Who did you lend it
 * to?" with the people (no Name field) and the note. For a loan added by hand (C 77): every field of Add a loan,
 * filled, and the caption that a loan is not spending. The footer: "Save changes", then "Delete loan", which asks
 * first: "Delete this loan?" (C 78), or "Not lent after all?" (A 15) for a loan from a payment still on this phone.
 *
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 144, E 145, E 149): a loan typed by hand starts with the Lent |
 * Borrowed toggle (locked, with the line under it, while it has a repayment from a payment); a borrowed loan from money
 * in reads "…The amount and date come from the money in." and its "Delete loan" asks "Not borrowed after all?" (E 110).
 *
 * @param state what to show; [EditLoanUiState.Saved], [EditLoanUiState.Deleted] and [EditLoanUiState.Gone] keep the last
 * form drawn while the caller leaves.
 * @param onEvent what the person did.
 * @param modifier outer modifier.
 */
@Composable
fun EditLoanScreen(state: EditLoanUiState, onEvent: (LoanFormEvent) -> Unit, modifier: Modifier = Modifier) {
    val last = remember { KeptPage<EditLoanUiState.Form>() }
    if (state is EditLoanUiState.Form) last.value = state
    val leaving = state != EditLoanUiState.Loading && state !is EditLoanUiState.Form
    val shown = if (leaving) last.value?.copy(deleting = null) else state as? EditLoanUiState.Form
    val events: (LoanFormEvent) -> Unit = if (leaving) ({}) else onEvent
    if (shown == null) {
        PaymentLoading()
        return
    }
    val form = shown.form
    PaymentPage(
        title = stringResource(R.string.lend_form_edit_title),
        onBack = { events(LoanFormEvent.Back) },
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_form_save),
                onClick = { events(LoanFormEvent.Submit) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Primary,
                size = ButtonSize.Large,
                enabled = !form.saving,
            )
            AppButton(
                label = stringResource(R.string.lend_form_delete),
                onClick = { events(LoanFormEvent.Delete) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        val fromPayment = shown.fromPayment
        if (fromPayment != null) {
            FromPaymentAmount(fromPayment, form.today, form.currency)
            LoanPersonAndDate(form, events, nameInput = false, withDate = false)
            LoanNote(form, events)
        } else {
            LoanSide(form, events)
            LoanAmountField(form, events, focusOnStart = false)
            LoanPersonAndDate(form, events, nameInput = true, withDate = true)
            LoanNote(form, events)
            NotSpendingCaption(form.borrowed)
        }
    }
    LoanDatePicker(form, events)
    AnimatedOverlay(shown.deleting?.let { it to form }) { (question, form) ->
        when (question) {
            is DeleteQuestion.ByHand -> DeleteLoanDialog(
                friend = question.friend,
                amountMinor = question.amountMinor,
                lentOn = question.lentOn,
                today = form.today,
                repayments = question.repayments,
                onConfirm = { events(LoanFormEvent.ConfirmDelete) },
                onDismiss = { events(LoanFormEvent.DismissDelete) },
                overlay = this,
                currency = form.currency,
                borrowed = question.borrowed,
                payment = question.payment,
                payments = question.payments,
                paidBackRest = question.paidBackRest,
            )
            is DeleteQuestion.NotBorrowed -> NotBorrowedDialog(
                friend = question.friend,
                amountMinor = question.amountMinor,
                repayments = question.repayments,
                payments = question.payments,
                onConfirm = { events(LoanFormEvent.ConfirmDelete) },
                onDismiss = { events(LoanFormEvent.DismissDelete) },
                overlay = this,
                currency = form.currency,
            )
            is DeleteQuestion.NotLent -> NotLentDialog(
                friend = question.friend,
                amountMinor = question.amountMinor,
                month = question.month,
                before = question.before,
                repayments = question.repayments,
                onConfirm = { events(LoanFormEvent.ConfirmDelete) },
                onDismiss = { events(LoanFormEvent.DismissDelete) },
                overlay = this,
                currency = form.currency,
            )
        }
    }
}
