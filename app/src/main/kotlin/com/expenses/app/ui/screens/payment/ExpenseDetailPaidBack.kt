package com.expenses.app.ui.screens.payment

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.ChoiceDialog
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.format.categoryIcon
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.OverlayScope
import java.time.LocalDate

/**
 * A payment marked as paying back money borrowed (1.0.0 part E2, build/keep/v1.0.0/spec-E.md E 121; step S12), in the
 * style of a lent payment (design/spec/screens/02-everyday 263): no Edit; who was paid, "Not counted: paying back a
 * loan", what it paid ("Paid Sneha back" / "₹3,000 of the ₹3,000 borrowed on 2 Nov", which opens the loan, or "₹4,000 for
 * 2 loans", which opens the lender's page), the rest lent from it ("Lent to Sneha" / "₹1,000 · not repaid", which opens
 * that loan) and the note; the original message; and "Not a repayment", which asks first (E 122). No Category and no
 * Just me row: it counts for nobody.
 *
 * @param canOpenLoan true when the loan page is in the app: the one-loan row and the lent row open it and end in a chevron.
 * @param canOpenPerson true when a person's page is in the app: the several-loans row opens it and ends in a chevron.
 * @param photo 1.0.0 part F4 (S15): a kept photo decoded for the Photo section after the list card (not drawn here).
 */
@Composable
internal fun GaveBackView(
    state: ExpenseDetailUiState.Shown,
    onEvent: (ExpenseDetailEvent) -> Unit,
    modifier: Modifier,
    canOpenLoan: Boolean,
    canOpenPerson: Boolean,
    photo: ImageBitmap? = null,
) {
    val details = state.details
    val gaveBack = state.gaveBack
    PaymentPage(
        title = stringResource(R.string.payment_detail_title),
        onBack = { onEvent(ExpenseDetailEvent.Back) },
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_detail_not_repayment),
                onClick = { onEvent(ExpenseDetailEvent.NotGaveBack) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
                enabled = gaveBack != null,
            )
        },
    ) {
        DetailHeader(details, state.split)
        SurfaceCard {
            InfoRow(
                title = merchantText(details.merchant),
                subtitle = stringResource(R.string.payment_detail_paid_to),
                icon = categoryIcon(details.category, details.custom),
            )
            InfoRow(
                title = stringResource(R.string.lend_detail_not_counted_paying_back),
                subtitle = stringResource(R.string.lend_detail_not_counted_paying_back_why),
                icon = AppIcon.Calculator,
            )
            if (gaveBack != null) {
                GaveBackRow(gaveBack, details.time.today, onEvent, canOpenLoan, canOpenPerson)
                gaveBack.extra?.let { extra ->
                    InfoRow(
                        title = stringResource(R.string.lend_detail_lent_to, gaveBack.friend),
                        subtitle = loanLine(extra.status, extra.amountMinor, extra.outMinor, gaveBack.currency),
                        icon = AppIcon.Cash,
                        onClick = if (canOpenLoan) ({ onEvent(ExpenseDetailEvent.OpenLoan(extra.loanId)) }) else null,
                        opens = canOpenLoan,
                    )
                }
            }
            NoteRow(details, hasPhoto = state.photo != null)
        }
        PhotoSection(state, photo, onEvent)
        SourceSection(details)
    }
}

/**
 * "Paid Sneha back" (E 121): "₹3,000 of the ₹3,000 borrowed on 2 Nov", which opens that loan, or "₹4,000 for 2 loans",
 * which opens the lender's page; each only once that page is in the app. A rest left out of every total ends the line:
 * "… The other ₹1,000 is not counted."
 */
@Composable
private fun GaveBackRow(
    gaveBack: GaveBackInfo,
    today: LocalDate,
    onEvent: (ExpenseDetailEvent) -> Unit,
    canOpenLoan: Boolean,
    canOpenPerson: Boolean,
) {
    val placed = formatMoney(gaveBack.placedMinor, gaveBack.currency)
    val one = gaveBack.loans == 1
    val opens = if (one) canOpenLoan else canOpenPerson
    val what = if (one) {
        stringResource(
            R.string.lend_detail_gave_back_one,
            placed,
            formatMoney(gaveBack.loanMinor, gaveBack.currency),
            shortDate(gaveBack.borrowedOn, today),
        )
    } else {
        pluralStringResource(R.plurals.lend_detail_paid_back_several, gaveBack.loans, placed, gaveBack.loans)
    }
    InfoRow(
        title = stringResource(R.string.lend_detail_gave_back, gaveBack.friend),
        subtitle = if (gaveBack.leftOutMinor > 0) {
            stringResource(R.string.lend_detail_gave_back_rest_not_counted, what, formatMoney(gaveBack.leftOutMinor, gaveBack.currency))
        } else {
            what
        },
        icon = AppIcon.Repeat,
        onClick = when {
            !opens -> null
            one -> ({ onEvent(ExpenseDetailEvent.OpenLoan(gaveBack.loanId)) })
            else -> ({ onEvent(ExpenseDetailEvent.OpenPerson(gaveBack.personId)) })
        },
        opens = opens,
    )
}

/**
 * "Not a repayment?" for a payment paying back money borrowed (E 122): what it no longer counts as, then where the
 * payment goes back to by its status before (waiting, added or ignored), and the lent rest that goes too; "Not a
 * repayment" and "Keep it".
 */
@Composable
internal fun NotGaveBackQuestion(
    gaveBack: GaveBackInfo,
    details: ExpenseDetails,
    onEvent: (ExpenseDetailEvent) -> Unit,
    overlay: OverlayScope,
) {
    val placed = formatMoney(gaveBack.placedMinor, gaveBack.currency)
    val back = when (gaveBack.before) {
        ExpenseStatus.ADDED -> stringResource(R.string.lend_detail_not_gave_back_added, placed, gaveBack.friend, monthName(details.month))
        ExpenseStatus.IGNORED -> stringResource(R.string.lend_detail_not_gave_back_ignored, placed, gaveBack.friend)
        // A payment is marked from waiting, added or ignored only; anything else goes back to waiting (b9).
        ExpenseStatus.DETECTED, ExpenseStatus.LENT, ExpenseStatus.GAVE_BACK, ExpenseStatus.MOVED ->
            stringResource(R.string.lend_detail_not_gave_back_waiting, placed, gaveBack.friend)
    }
    val lent = gaveBack.extra?.let {
        stringResource(R.string.lend_detail_not_gave_back_lent_too, formatMoney(it.amountMinor, gaveBack.currency), gaveBack.friend)
    }
    ChoiceDialog(
        icon = AppIcon.Repeat,
        title = stringResource(R.string.lend_detail_not_repayment_title),
        body = listOfNotNull(back, lent).joinToString(" "),
        confirmLabel = stringResource(R.string.lend_detail_not_repayment),
        dismissLabel = stringResource(R.string.lend_detail_not_repayment_keep),
        onConfirm = { onEvent(ExpenseDetailEvent.ConfirmNotGaveBack) },
        onDismiss = { onEvent(ExpenseDetailEvent.DismissNotGaveBack) },
        overlay = overlay,
    )
}
