package com.expenses.app.ui.screens.currency

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.CurrencyInfo

/**
 * How a sentence names currency [code] for many (1.0.0 part G, spec-G.md b5, b7, b11; design/spec/README.md G 194 to
 * G 214): "rupees" for the Indian rupee, as the design writes it ("2 payments in rupees are waiting", "Showing rupees"),
 * and the currency's name for many otherwise ("US dollars", "Indonesian rupiahs": [CurrencyInfo.namePlural]).
 */
@Composable
fun currencyWords(code: String): String =
    if (code == Expense.INR) stringResource(R.string.currency_words_rupees) else CurrencyInfo.of(code).namePlural
