package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.screens.payment.AMOUNT_TEXT_MAX
import com.expenses.app.ui.screens.payment.amountFieldText
import com.expenses.app.ui.screens.payment.cleanAmountText
import com.expenses.app.ui.screens.payment.parseAmountMinor
import com.expenses.app.ui.screens.payment.shortDate
import java.time.LocalDate

/**
 * What the forms of part D share (design/spec/screens/03-getting-paid-back 55, 58, 65, 66, 68, 71, 74): reading a typed
 * amount, the words of its errors, and the day as the date row says it.
 */
internal object LoanForms {
    /**
     * Keeps only digits, commas and one decimal point, so a stray character cannot end up in the amount, as Add expense
     * keeps: no more decimals than [currency] has outside rupees (1.0.0, spec-G.md b2).
     */
    fun cleanAmountText(text: String, currency: String = Expense.INR): String = cleanAmountText(text, currency, AMOUNT_TEXT_MAX)

    /**
     * The amount [text] says, in minor units of [currency], or what is wrong with it: [AmountError.AboveZero] when it is
     * blank or 0, [AmountError.NotRight] when it is not a number or more than the largest amount (₹1,00,00,000 in
     * rupees; [com.expenses.app.ui.format.MAX_AMOUNT_MINOR_OTHER] in another currency).
     */
    fun read(text: String, currency: String = Expense.INR): Result = parseAmountMinor(text, currency)?.let { Result.Amount(it) }
        ?: if (text.none { it in '1'..'9' }) Result.Wrong(AmountError.AboveZero) else Result.Wrong(AmountError.NotRight)

    /**
     * An amount for the Amount field: "3,000" for ₹3,000 (the mark is drawn before it), "1,234.50" with paise; "4,500"
     * for JP¥4,500. The grouping is the currency's own.
     */
    fun fieldText(amountMinor: Long, currency: String = Expense.INR): String {
        val info = CurrencyInfo.of(currency)
        return formatMoney(amountMinor, info).removePrefix(info.mark).takeIf { parseAmountMinor(it, currency) == amountMinor }
            ?: amountFieldText(amountMinor, currency)
    }

    /** What [read] found. */
    sealed interface Result {
        /** A valid amount, in paise. */
        data class Amount(val minor: Long) : Result

        /** What is wrong. */
        data class Wrong(val error: AmountError) : Result
    }
}

/** The words of an amount's error, its amounts in [currency] (the loan's). */
@Composable
internal fun AmountError.text(currency: String = Expense.INR): String = when (this) {
    AmountError.AboveZero -> stringResource(R.string.lend_form_above_zero, formatMoney(0, currency))
    AmountError.NotRight -> stringResource(R.string.lend_form_not_right)
    is AmountError.MoreThanOut ->
        stringResource(if (borrowed) R.string.lend_repayment_too_much_borrowed else R.string.lend_repayment_too_much, formatMoney(outMinor, currency))
    is AmountError.BelowBack -> if (borrowed) {
        stringResource(R.string.lend_form_below_back_borrowed, formatMoney(backMinor, currency))
    } else {
        stringResource(R.string.lend_form_below_back, friend, formatMoney(backMinor, currency))
    }
}

/** The date row's title (K3): "Today, 16 Nov", "Yesterday, 15 Nov", else "14 Nov" (with the year when not this one). */
@Composable
internal fun loanDayText(date: LocalDate, today: LocalDate): String {
    val day = shortDate(date, today)
    return when (date) {
        today -> stringResource(R.string.lend_form_today, day)
        today.minusDays(1) -> stringResource(R.string.lend_form_yesterday, day)
        else -> day
    }
}
