package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.ui.components.ChoiceDialog
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.screens.payment.monthName
import com.expenses.app.ui.screens.payment.shortDate
import java.time.LocalDate
import java.time.YearMonth

// The confirm dialogs of a loan (design/spec/screens/02-everyday 266; 03-getting-paid-back 54, 61, 76), each the shared
// ChoiceDialog shown in an AnimatedOverlay: Back, a tap on the scrim and the second choice keep things as they are.

/** "Mark as repaid?" (C 67): "Rahul gave back the ₹3,000 still out. You can take this back on the loan." */
@Composable
internal fun MarkRepaidDialog(
    friend: String,
    outMinor: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    overlay: OverlayScope,
    currency: String = Expense.INR,
) {
    ChoiceDialog(
        icon = AppIcon.CheckCircle,
        title = stringResource(R.string.lend_mark_repaid_title),
        body = stringResource(R.string.lend_mark_repaid_body, friend, formatMoney(outMinor, currency)),
        confirmLabel = stringResource(R.string.lend_mark_repaid_confirm),
        dismissLabel = stringResource(R.string.lend_mark_repaid_keep),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        overlay = overlay,
    )
}

/**
 * "Remove this repayment?" (C 70): "₹2,000 goes back to still to come back." and, for one from money in, "The money in
 * stays in Activity."
 */
@Composable
internal fun RemoveRepaymentDialog(
    question: LoanQuestion.RemoveRepayment,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    overlay: OverlayScope,
    currency: String = Expense.INR,
) {
    val back = stringResource(R.string.lend_remove_body, formatMoney(question.amountMinor, currency))
    ChoiceDialog(
        icon = AppIcon.Trash,
        title = stringResource(R.string.lend_remove_title),
        body = if (question.fromSms) "$back ${stringResource(R.string.lend_remove_body_sms)}" else back,
        confirmLabel = stringResource(R.string.lend_remove_confirm),
        dismissLabel = stringResource(R.string.lend_remove_keep),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        overlay = overlay,
    )
}

/**
 * "Delete this loan?" (C 78), for a loan added by hand or one whose payment is no longer on this phone: "The ₹1,500 lent
 * to Rahul on 14 Nov is removed from Lent.", with repayments "Its 1 repayment is removed too.", then "This cannot be
 * undone."
 */
@Composable
internal fun DeleteLoanDialog(
    friend: String,
    amountMinor: Long,
    lentOn: LocalDate,
    today: LocalDate,
    repayments: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    overlay: OverlayScope,
    currency: String = Expense.INR,
) {
    val body = listOfNotNull(
        stringResource(R.string.lend_delete_body, formatMoney(amountMinor, currency), friend, shortDate(lentOn, today)),
        repayments.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.lend_detail_not_lent_repayments, it, it) },
        stringResource(R.string.lend_delete_cannot_undo),
    ).joinToString(" ")
    ChoiceDialog(
        icon = AppIcon.Trash,
        title = stringResource(R.string.lend_delete_title),
        body = body,
        confirmLabel = stringResource(R.string.lend_delete_confirm),
        dismissLabel = stringResource(R.string.lend_delete_keep),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        overlay = overlay,
    )
}

/**
 * "Not lent after all?" (A 15), the question of "Not lent" on a lent payment's Expense detail and of "Delete loan" on a
 * loan from a payment (C 78): what the payment goes back to ([before]: waiting, added in [month], or ignored), and with
 * repayments "Its 1 repayment is removed too."
 */
@Composable
internal fun NotLentDialog(
    friend: String,
    amountMinor: Long,
    month: YearMonth,
    before: ExpenseStatus,
    repayments: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    overlay: OverlayScope,
    currency: String = Expense.INR,
) {
    val amount = formatMoney(amountMinor, currency)
    val what = when (before) {
        ExpenseStatus.ADDED -> stringResource(R.string.lend_detail_not_lent_added, friend, amount, monthName(month))
        ExpenseStatus.IGNORED -> stringResource(R.string.lend_detail_not_lent_ignored, friend, amount)
        // A loan never keeps a set-aside status as its payment's status before; "Not lent" puts such a payment back to
        // waiting ([com.expenses.app.data.repository.ExpenseRepository.unmarkLent]).
        ExpenseStatus.DETECTED, ExpenseStatus.LENT, ExpenseStatus.GAVE_BACK, ExpenseStatus.MOVED ->
            stringResource(R.string.lend_detail_not_lent_waiting, friend, amount)
    }
    val repaid = repayments.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.lend_detail_not_lent_repayments, it, it) }
    ChoiceDialog(
        icon = AppIcon.Cash,
        title = stringResource(R.string.lend_detail_not_lent_title),
        body = listOfNotNull(what, repaid).joinToString(" "),
        confirmLabel = stringResource(R.string.lend_detail_not_lent),
        dismissLabel = stringResource(R.string.lend_detail_not_lent_keep),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        overlay = overlay,
    )
}

/**
 * "Not borrowed after all?" (1.0.0, spec-E.md E 110), the question of "Not borrowed" on money in marked as borrowed (and,
 * from part E3, of "Delete loan" on such a loan, E 145): the loan from [friend] goes and the [amountMinor] stays as money
 * in; with [repayments] typed in by hand "Its 1 repayment is removed too."; with [payments] that gave it back "The
 * payment you gave it back with is put back as it was.".
 */
@Composable
internal fun NotBorrowedDialog(
    friend: String,
    amountMinor: Long,
    repayments: Int,
    payments: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    overlay: OverlayScope,
    currency: String = Expense.INR,
) {
    val what = stringResource(R.string.lend_detail_not_borrowed_body, friend, formatMoney(amountMinor, currency))
    val repaid = repayments.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.lend_detail_not_lent_repayments, it, it) }
    val gaveBack = payments.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.lend_detail_not_borrowed_payments, it, it) }
    ChoiceDialog(
        icon = AppIcon.Cash,
        title = stringResource(R.string.lend_detail_not_borrowed_title),
        body = listOfNotNull(what, repaid, gaveBack).joinToString(" "),
        confirmLabel = stringResource(R.string.lend_detail_not_borrowed),
        dismissLabel = stringResource(R.string.lend_detail_not_lent_keep),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        overlay = overlay,
    )
}
