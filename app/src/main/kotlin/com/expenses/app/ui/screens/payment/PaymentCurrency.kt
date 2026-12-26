package com.expenses.app.ui.screens.payment

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.CurrencyInfo

/**
 * How a sentence of the payment screens names currency [code] after "in" or "like" (1.0.0 part G, S18): "rupees" for
 * rupees ("AMOUNT IN RUPEES", "This bill looks like rupees.", "in your expenses in rupees", design/spec/README.md G 217 to
 * G 219), else its name for many ("US dollars", "Japanese yen").
 */
@Composable
@ReadOnlyComposable
internal fun currencyWords(code: String): String = currencyWords(LocalContext.current.resources, code)

/** [currencyWords] from [resources], outside composition. */
internal fun currencyWords(resources: Resources, code: String): String =
    if (code == Expense.INR) resources.getString(R.string.payment_currency_rupees) else CurrencyInfo.of(code).namePlural

/**
 * The amount's error line after a chip cut decimals (spec-G.md b5, edge case 17): "US dollars have 2 decimals",
 * "Japanese yen have no decimals".
 */
@Composable
@ReadOnlyComposable
internal fun decimalsText(code: String): String {
    val info = CurrencyInfo.of(code)
    return if (info.scale == 0) {
        stringResource(R.string.payment_manual_decimals_none, info.namePlural)
    } else {
        pluralStringResource(R.plurals.payment_manual_decimals, info.scale, info.namePlural, info.scale)
    }
}
