package com.expenses.app.ui.screens.payment

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.expenses.app.R
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.ExpenseRow
import com.expenses.app.ui.components.StatTile
import com.expenses.app.ui.components.StickerTile
import com.expenses.app.ui.components.StickerTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.categoryIcon
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.format.ReadAmountsIn
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.readAs
import com.expenses.app.ui.format.upiIdLineBreaks
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.keptWhileLeaving
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Expense added (design 02-everyday/07-expense-added): a success page with the tick, "Added to <month>", what the
 * month adds up to now and the expense as a row. "Done" goes back to Home; "Undo" takes the Add back.
 *
 * 1.0.0 part F4 (build/keep/v1.0.0/spec-F.md b9; S15; not drawn): when Keep this photo was on but the photo could not be
 * kept, a Caption under the row says so: "The photo could not be kept: this phone is full.", or for any other reason
 * "The photo could not be kept."
 *
 * @param state what to show; see [ExpenseAddedUiState]. [ExpenseAddedUiState.Undone] keeps the last page drawn,
 * without acting on taps, as the caller leaves the screen.
 * @param onEvent called with what the person did; see [ExpenseAddedEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun ExpenseAddedScreen(
    state: ExpenseAddedUiState,
    onEvent: (ExpenseAddedEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val leaving = state is ExpenseAddedUiState.Undone
    when (val drawn = keptWhileLeaving(state, leaving) { it is ExpenseAddedUiState.Shown }) {
        ExpenseAddedUiState.Loading, is ExpenseAddedUiState.Undone -> PaymentLoading()
        ExpenseAddedUiState.Gone -> PaymentGone(onBack = { onEvent(ExpenseAddedEvent.Done) })
        // Its amounts are read by the payment's currency's name, as Expense detail's are: since S18's chips it can be
        // saved in another currency than the open one (W9 review, BW9-10; spec-G.md "Accessibility names").
        is ExpenseAddedUiState.Shown -> ReadAmountsIn(drawn.currency) {
            ExpenseAddedContent(drawn, if (leaving) ({ }) else onEvent, modifier)
        }
    }
}

@Composable
private fun ExpenseAddedContent(
    state: ExpenseAddedUiState.Shown,
    onEvent: (ExpenseAddedEvent) -> Unit,
    modifier: Modifier,
) {
    val month = monthName(state.month)
    val amount = formatMoney(state.amountMinor, state.currency)
    val merchant = state.merchant?.takeIf(String::isNotBlank)
    val category = categoryName(state.category, state.custom)
    PaymentPage(
        title = null,
        onBack = null,
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.payment_added_done),
                onClick = { onEvent(ExpenseAddedEvent.Done) },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.payment_added_undo),
                onClick = { onEvent(ExpenseAddedEvent.Undo) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        // The design's tile starts 40dp below the status bar: 8 from the page, 20 here and the 12dp gap.
        Spacer(Modifier.height(Space.s20))
        StickerTile(icon = AppIcon.CheckCircle, tone = StickerTone.Brand, arrival = true)
        AppText(
            text = stringResource(R.string.payment_added_title, month),
            style = AppTheme.type.displayL,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        // A payee known only by its UPI ID is shown whole and breaks only after its "@", never in the middle; screen
        // readers read the plain sentence.
        val body = addedBody(state, amount, merchant)
        val shownBody = addedBody(state, amount, merchant?.let(::upiIdLineBreaks))
        AppText(
            text = shownBody,
            style = AppTheme.type.bodyL,
            modifier = Modifier.fillMaxWidth().then(if (shownBody != body) Modifier.readAs(body) else Modifier),
            color = AppTheme.colors.textSecondary,
        )
        StatTile(
            label = stringResource(R.string.payment_added_month_so_far, month),
            value = formatMoney(state.monthTotalMinor, state.currency),
            modifier = Modifier.fillMaxWidth(),
        )
        ExpenseRow(
            title = merchant ?: category,
            subtitle = stringResource(R.string.payment_row_subtitle, category, sourceText(state.account, state.paidWith, state.app)),
            amount = amount,
            meta = stringResource(
                when {
                    // A card bill payment is listed but not counted, as on Home and Activity (v0.3.3 17).
                    !state.category.countsAsSpending -> R.string.activity_row_not_counted
                    state.scope == ExpenseScope.FAMILY -> R.string.payment_added_meta_family
                    else -> R.string.payment_added_meta_me
                },
            ),
            icon = categoryIcon(state.category, state.custom),
            onClick = { onEvent(ExpenseAddedEvent.OpenExpense) },
        )
        if (state.photoNotKept) {
            AppText(
                text = stringResource(if (state.phoneFull) R.string.photo_not_kept_full else R.string.photo_not_kept),
                style = AppTheme.type.caption,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * "₹450 at Swiggy is in your expenses."; only the amount when the payment names nobody.
 *
 * @param amount the amount as shown.
 * @param merchant the payee as it is to be written, or null for none.
 */
@Composable
private fun addedBody(state: ExpenseAddedUiState.Shown, amount: String, merchant: String?): String {
    val what = if (merchant != null) stringResource(state.payeeWording.amountAndPayee, amount, merchant) else amount
    // 1.0.0 part G (S18, G 218): saved in another currency than the open one, the words say which: "₹180 is in your
    // expenses in rupees."
    return if (state.currency != LocalOpenCurrency.current) {
        stringResource(R.string.payment_added_body_in, what, currencyWords(state.currency))
    } else {
        stringResource(R.string.payment_added_body, what)
    }
}
