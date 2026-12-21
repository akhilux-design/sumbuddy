package com.expenses.app.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalResources
import com.expenses.app.data.model.Expense

/**
 * The open currency's code (1.0.0, build/keep/v1.0.0/spec-G.md b1), as the app's root read it with the settings before
 * the first screen was drawn ([com.expenses.app.ui.shell.AppRoot]); rupees by default. A screen whose frame shows the
 * currency Tag before its own data comes (Lent, Review payments) starts from it, so the Tag is there on the first frame.
 */
val LocalOpenCurrency = staticCompositionLocalOf { Expense.INR }

/**
 * The currency of the money the texts below show, for reading amounts by name ([spokenMoneyIn]); null reads them in
 * [LocalOpenCurrency]. A row or a page of one payment in its own currency (a yen payment among rupee rows) provides it
 * with [ReadAmountsIn].
 */
val LocalMoneyCurrency = staticCompositionLocalOf<String?> { null }

/**
 * Says the amounts that [content]'s texts write in [currency] by that currency's name (1.0.0, spec-G.md
 * "Accessibility names"): "JP¥4,500" is read "4,500 Japanese yen". For a row or a page whose money is not in the open
 * currency.
 */
@Composable
fun ReadAmountsIn(currency: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMoneyCurrency provides currency, content = content)
}

/**
 * [text] as a screen reader should say it here: each amount written in the currency of this place ([LocalMoneyCurrency],
 * else the open one) read by name, or null when it is read as written (rupees, or no such amount in it).
 * [com.expenses.app.ui.components.core.AppText] uses it for every text; a component that sets its own description passes
 * that through [spokenMoneyText].
 */
@Composable
fun spokenMoneyOrNull(text: String): String? {
    val currency = LocalMoneyCurrency.current ?: LocalOpenCurrency.current
    if (currency == Expense.INR) return null
    val resources = LocalResources.current
    return remember(text, currency, resources) { spokenMoneyIn(resources, text, currency) }
}

/** [text] with its amounts read by name, as [spokenMoneyOrNull] says; [text] itself when it is read as written. */
@Composable
fun spokenMoneyText(text: String): String = spokenMoneyOrNull(text) ?: text
