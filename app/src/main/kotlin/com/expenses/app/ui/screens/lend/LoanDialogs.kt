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

/**
 * "Mark as repaid?" (C 67): "Rahul gave back the ₹3,000 still out. You can take this back on the loan." 1.0.0, a borrowed
 * loan (E 139): "You gave Sneha back the ₹3,000 still out. …", then the warning to mark a bank payment instead.
 */
@Composable
internal fun MarkRepaidDialog(
    friend: String,
    outMinor: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    overlay: OverlayScope,
    currency: String = Expense.INR,
    borrowed: Boolean = false,
) {
    ChoiceDialog(
        icon = AppIcon.CheckCircle,
        title = stringResource(R.string.lend_mark_repaid_title),
        body = stringResource(
            if (borrowed) R.string.lend_mark_repaid_borrowed_body else R.string.lend_mark_repaid_body,
            friend,
            formatMoney(outMinor, currency),
        ),
        confirmLabel = stringResource(R.string.lend_mark_repaid_confirm),
        dismissLabel = stringResource(R.string.lend_mark_repaid_keep),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        overlay = overlay,
        note = if (borrowed) stringResource(R.string.lend_by_hand_bank_note) else null,
    )
}

/**
 * "Remove this repayment?" (C 70): "₹2,000 goes back to still to come back." and, for one from money in, "The money in
 * stays in Activity." 1.0.0, a borrowed loan (E 141): "₹2,000 goes back to still to give back.", and for a part paid by
 * a paying-back payment ([payment]) what happens to that payment, the other loans it gave back and its extra lent.
 */
@Composable
internal fun RemoveRepaymentDialog(
    question: LoanQuestion.RemoveRepayment,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    overlay: OverlayScope,
    currency: String = Expense.INR,
    borrowed: Boolean = false,
    friend: String = "",
    payment: RepaymentPayment? = null,
    today: LocalDate = LocalDate.now(),
) {
    val amount = formatMoney(question.amountMinor, currency)
    val body = if (borrowed) {
        listOf(stringResource(R.string.lend_remove_body_borrowed, amount)) + payment?.let { paymentTakenBack(it, friend, today, currency) }.orEmpty()
    } else {
        listOfNotNull(
            stringResource(R.string.lend_remove_body, amount),
            if (question.fromSms) stringResource(R.string.lend_remove_body_sms) else null,
        )
    }
    ChoiceDialog(
        icon = AppIcon.Trash,
        title = stringResource(R.string.lend_remove_title),
        body = body.joinToString(" "),
        confirmLabel = stringResource(R.string.lend_remove_confirm),
        dismissLabel = stringResource(R.string.lend_remove_keep),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        overlay = overlay,
    )
}

/**
 * 1.0.0 (spec-E.md E 141, E 144): what taking a paying-back payment's mark back does, in sentences: "The ₹2,000 payment
 * to Sneha Rao counts in November again." (waiting: "…waits on Home again, to add or ignore."; ignored: "…goes back to
 * Ignored."), "It also comes off the loan of 10 Nov." and "The ₹1,000 lent to Sneha from it is removed too.".
 */
@Composable
internal fun paymentTakenBack(payment: RepaymentPayment, friend: String, today: LocalDate, currency: String): List<String> {
    val whole = formatMoney(payment.paymentMinor, currency)
    val payee = payment.payee
    val status = when (payment.before) {
        ExpenseStatus.ADDED -> if (payee != null) {
            stringResource(R.string.lend_remove_payment_added, whole, payee, monthName(payment.month))
        } else {
            stringResource(R.string.lend_remove_payment_added_no_payee, whole, monthName(payment.month))
        }
        ExpenseStatus.IGNORED -> if (payee != null) {
            stringResource(R.string.lend_remove_payment_ignored, whole, payee)
        } else {
            stringResource(R.string.lend_remove_payment_ignored_no_payee, whole)
        }
        // Taking the mark back puts any other status back to waiting (ExpenseRepository.unmarkGaveBack).
        ExpenseStatus.DETECTED, ExpenseStatus.LENT, ExpenseStatus.GAVE_BACK, ExpenseStatus.MOVED -> if (payee != null) {
            stringResource(R.string.lend_remove_payment_waiting, whole, payee)
        } else {
            stringResource(R.string.lend_remove_payment_waiting_no_payee, whole)
        }
    }
    val others = payment.otherLoanDays
    val otherLoans = when (others.size) {
        0 -> null
        1 -> stringResource(R.string.lend_remove_other_loan, shortDate(others.single(), today))
        else -> pluralStringResource(R.plurals.lend_remove_other_loans, others.size, others.size)
    }
    val rest = payment.restLentMinor?.let { stringResource(R.string.lend_detail_not_gave_back_lent_too, formatMoney(it, currency), friend) }
    return listOfNotNull(status, otherLoans, rest)
}

/**
 * "Delete this loan?" (C 78), for a loan added by hand or one whose payment is no longer on this phone: "The ₹1,500 lent
 * to Rahul on 14 Nov is removed from Lent and borrowed.", with repayments "Its 1 repayment is removed too.", then "This
 * cannot be undone." 1.0.0 (E 144): a borrowed loan says "The ₹1,500 borrowed from Vikram on 25 Oct is removed from Lent
 * and borrowed." and what happens to the payment it was given back with ([payment]; with several, [payments] says they
 * are put back); the lent loan made from a paying-back payment's extra ([paidBackRest], E 149) says the payment stays
 * marked.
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
    borrowed: Boolean = false,
    payment: RepaymentPayment? = null,
    payments: Int = 0,
    paidBackRest: Boolean = false,
) {
    val amount = formatMoney(amountMinor, currency)
    val day = shortDate(lentOn, today)
    val what = when {
        borrowed -> stringResource(R.string.lend_delete_borrowed_body, amount, friend, day)
        paidBackRest -> stringResource(R.string.lend_delete_paid_back_rest_body, amount, friend, day)
        else -> stringResource(R.string.lend_delete_body, amount, friend, day)
    }
    val givenBackWith = when {
        payment != null && payments <= 1 -> paymentTakenBack(payment, friend, today, currency)
        payments > 0 -> listOf(pluralStringResource(R.plurals.lend_detail_not_borrowed_payments, payments, payments))
        else -> emptyList()
    }
    val body = (
        listOfNotNull(what, repayments.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.lend_detail_not_lent_repayments, it, it) }) +
            givenBackWith + stringResource(R.string.lend_delete_cannot_undo)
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
