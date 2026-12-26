package com.expenses.app.ui.screens.payment

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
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
import com.expenses.app.ui.components.incomeLineAmount
import com.expenses.app.ui.format.categoryIcon
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.format.ReadAmountsIn
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.readAs
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.format.upiIdLineBreaks
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.keptWhileLeaving
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Expense added (design 02-everyday/07-expense-added): a success page with the tick, "Added to <month>", what the
 * month adds up to now and the expense as a row. "Done" goes back to Home; "Undo" takes the Add back.
 *
 * 1.0.0 part F4 (spec-F.md b9; S15; not drawn): when Keep this photo was on but the photo could not be
 * kept, a Caption under the row says so: "The photo could not be kept: this phone is full.", or for any other reason
 * "The photo could not be kept."
 *
 * 1.0.0 part I (S22; spec-I.md b5; I 274): after "Add income" the same page speaks of income: "₹2,000 from
 * Mom is in your income.", the tile "November income so far" with that month's income in the saved row's currency, and the
 * row's "+₹2,000" with "Income" under it. Saved in another currency than the open one, the words say which ("... is in your
 * income in rupees.", G 218's rule). An income that names nobody is titled with its category and says only how it came in
 * under it, as on Home and Activity. Screen readers hear "plus ₹2,000" on the row and no plus on the tile.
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
        val body = if (state.income) incomeBody(state, amount, merchant) else addedBody(state, amount, merchant)
        val brokenMerchant = merchant?.let(::upiIdLineBreaks)
        val shownBody = if (state.income) incomeBody(state, amount, brokenMerchant) else addedBody(state, amount, brokenMerchant)
        AppText(
            text = shownBody,
            style = AppTheme.type.bodyL,
            modifier = Modifier.fillMaxWidth().then(if (shownBody != body) Modifier.readAs(body) else Modifier),
            color = AppTheme.colors.textSecondary,
        )
        val total = formatMoney(state.monthTotalMinor, state.currency)
        if (state.income) {
            // The label says what the amount is, so it is read without its plus.
            val spokenTile = stringResource(R.string.income_added_tile_spoken, month, spokenMoneyText(total))
            StatTile(
                label = stringResource(R.string.income_added_tile, month),
                value = incomeLineAmount(state.monthTotalMinor, state.currency),
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spokenTile },
            )
        } else {
            StatTile(
                label = stringResource(R.string.payment_added_month_so_far, month),
                value = total,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val open = { onEvent(ExpenseAddedEvent.OpenExpense) }
        val source = sourceText(state.account, state.paidWith, state.app)
        ExpenseRow(
            title = merchant ?: category,
            // An income that names nobody has its category as its title: it is not said twice (W11 review, BW11-5).
            subtitle = if (state.income && merchant == null) source else stringResource(R.string.payment_row_subtitle, category, source),
            amount = if (state.income) stringResource(R.string.income_amount_plus, amount) else amount,
            modifier = if (state.income) Modifier.incomeRowSpoken(merchant, category, source, amount, open) else Modifier,
            meta = stringResource(
                when {
                    // An income is no spending category either, but it does count: in the month's income (I 274).
                    state.income -> R.string.income_row_meta
                    // A card bill payment is listed but not counted, as on Home and Activity (v0.3.3 17).
                    !state.category.countsAsSpending -> R.string.activity_row_not_counted
                    state.scope == ExpenseScope.FAMILY -> R.string.payment_added_meta_family
                    else -> R.string.payment_added_meta_me
                },
            ),
            icon = categoryIcon(state.category, state.custom),
            onClick = open,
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
 * What screen readers say for an income's row, still a button: "Mom, pocket money, UPI, plus ₹2,000, income" (spec-I.md
 * "Accessibility names": never "plus sign"); without a payer, "Pocket money, UPI, plus ₹2,000, income". [open] is the row's
 * own tap.
 */
@Composable
private fun Modifier.incomeRowSpoken(payer: String?, category: String, source: String, amount: String, open: () -> Unit): Modifier {
    val spokenAmount = spokenMoneyText(amount)
    val locale = LocalConfiguration.current.locales[0]
    val spoken = if (payer != null) {
        stringResource(
            R.string.income_row_spoken,
            payer,
            category.replaceFirstChar { it.lowercase(locale) },
            source,
            spokenAmount,
        )
    } else {
        stringResource(R.string.activity_row_income_spoken_untitled, category, source, spokenAmount)
    }
    return clearAndSetSemantics {
        contentDescription = spoken
        role = Role.Button
        onClick {
            open()
            true
        }
    }
}

/**
 * 1.0.0 part I (I 274): "₹2,000 from Mom is in your income."; without a payer, "₹2,000 is in your income." Saved in another
 * currency than the open one, the words say which, as [addedBody] does (spec-I.md b5, G 218's rule; W11 review, BW11-4):
 * "₹2,000 from Mom is in your income in rupees."
 */
@Composable
private fun incomeBody(state: ExpenseAddedUiState.Shown, amount: String, payer: String?): String {
    val currency = if (state.currency != LocalOpenCurrency.current) currencyWords(state.currency) else null
    return when {
        payer != null && currency != null -> stringResource(R.string.income_added_body_in, amount, payer, currency)
        payer != null -> stringResource(R.string.income_added_body, amount, payer)
        currency != null -> stringResource(R.string.income_added_body_in_no_payer, amount, currency)
        else -> stringResource(R.string.income_added_body_no_payer, amount)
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
