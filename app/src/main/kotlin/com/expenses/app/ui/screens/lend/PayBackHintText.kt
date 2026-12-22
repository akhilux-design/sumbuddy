package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.lend.PayBackHint
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.screens.payment.shortDate

/**
 * The hint line of a payment that may be paying back money borrowed (1.0.0 part E2, build/keep/v1.0.0/spec-E.md b7,
 * E 112 to E 114; step S12): "You borrowed ₹3,000 from Sneha on 2 Nov." when the lender has one loan open, else "₹4,000
 * still to give back to Sneha.". The same words as the reason row of Lent or paid back (E 115).
 */
@Composable
fun payBackHintText(hint: PayBackHint): String = when (hint) {
    is PayBackHint.BorrowedOn -> stringResource(
        R.string.lend_payback_borrowed_on,
        formatMoney(hint.amountMinor, hint.currency),
        hint.friend,
        shortDate(hint.on, hint.today),
    )
    is PayBackHint.StillToGiveBack -> stringResource(
        R.string.lend_payback_still_to_give_back_to,
        formatMoney(hint.outMinor, hint.currency),
        hint.friend,
    )
}
