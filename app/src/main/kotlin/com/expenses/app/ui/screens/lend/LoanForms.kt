package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.ui.format.formatRupees
import com.expenses.app.ui.screens.payment.amountFieldText
import com.expenses.app.ui.screens.payment.parseAmountMinor
import com.expenses.app.ui.screens.payment.shortDate
import java.time.LocalDate

/**
 * What the forms of part D share (design/spec/screens/03-getting-paid-back 55, 58, 65, 66, 68, 71, 74): reading a typed
 * amount, the words of its errors, and the day as the date row says it.
 */
internal object LoanForms {
    /** The longest amount text kept, as Add expense keeps. */
    private const val MAX_AMOUNT_TEXT = 16

    /** Keeps only digits, commas and one decimal point, so a stray character cannot end up in the amount. */
    fun cleanAmountText(text: String): String {
        val kept = text.filter { it.isDigit() || it == '.' || it == ',' }
        val point = kept.indexOf('.')
        val onePoint = if (point < 0) kept else kept.substring(0, point + 1) + kept.substring(point + 1).replace(".", "")
        return onePoint.take(MAX_AMOUNT_TEXT)
    }

    /**
     * The amount [text] says, in paise, or what is wrong with it: [AmountError.AboveZero] when it is blank or 0,
     * [AmountError.NotRight] when it is not a number or more than the largest amount (₹1,00,00,000).
     */
    fun read(text: String): Result = parseAmountMinor(text)?.let { Result.Amount(it) }
        ?: if (text.none { it in '1'..'9' }) Result.Wrong(AmountError.AboveZero) else Result.Wrong(AmountError.NotRight)

    /** An amount for the Amount field: "3,000" for ₹3,000 (the ₹ is drawn before it), "1,234.50" with paise. */
    fun fieldText(amountMinor: Long): String =
        formatRupees(amountMinor).removePrefix("₹").takeIf { parseAmountMinor(it) == amountMinor } ?: amountFieldText(amountMinor)

    /** What [read] found. */
    sealed interface Result {
        /** A valid amount, in paise. */
        data class Amount(val minor: Long) : Result

        /** What is wrong. */
        data class Wrong(val error: AmountError) : Result
    }
}

/** The words of an amount's error. */
@Composable
internal fun AmountError.text(): String = when (this) {
    AmountError.AboveZero -> stringResource(R.string.lend_form_above_zero)
    AmountError.NotRight -> stringResource(R.string.lend_form_not_right)
    is AmountError.MoreThanOut -> stringResource(R.string.lend_repayment_too_much, formatRupees(outMinor))
    is AmountError.BelowBack -> stringResource(R.string.lend_form_below_back, friend, formatRupees(backMinor))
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
