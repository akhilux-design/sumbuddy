package com.expenses.app.ui.nav

import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.ui.screens.currency.SwitchedBy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Opens a link in its currency (1.0.0 part G, S18; spec-G.md b5 "From outside", R15). Before [openLink] navigates, the
 * open currency is set: a payment's, money in's and a repayment's to the row's home currency (its own when added, else
 * rupees, D2); groups, balances, friends' pay links, card bills and Family to rupees; Quick add and App update change
 * nothing. When that changes the open currency, [onSwitched] hears from what to what and for which link: Home's
 * switched bar (G 199, S17's `SwitchedByLink`) is set from it.
 *
 * @param open the open currency and the added ones (`CurrencyRepository.open`).
 * @param openCurrency opens a currency (`CurrencyRepository.open`).
 * @param rowCurrency the currency of a stored payment by its id, or null when there is none.
 * @param onSwitched told the currency open before, the one open now and the link, when a link changed it.
 */
class LinkCurrency(
    private val open: Flow<OpenCurrency>,
    private val openCurrency: suspend (String) -> Unit,
    private val rowCurrency: suspend (Long) -> String?,
    private val onSwitched: (previous: String, shown: String, link: AppLink) -> Unit = { _, _, _ -> },
) {
    /** Sets the open currency [link] needs, before it opens. Returns true when it changed. */
    suspend fun switchFor(link: AppLink): Boolean {
        val wanted = wanted(link) ?: return false
        val current = open.first()
        val target = current.homeOf(wanted)
        if (target == current.code) return false
        openCurrency(target)
        onSwitched(current.code, target, link)
        return true
    }

    /**
     * Family from inside the app (Set up Family, Join Family, Leave Family, a family's Group page; W9 review, BW9-15):
     * Family is rupees only (spec-G.md decision 7), so another open currency is switched to rupees first, as the Family
     * link does, and Home's switched bar says "Family is in rupees." Only then does [show] put Home on its Family side,
     * which `CurrencySwitch.keepHomeOnMeOutsideRupees` would otherwise put back on Me.
     */
    suspend fun openFamily(show: () -> Unit) {
        switchFor(AppLink.Family)
        show()
    }

    /** The currency [link] opens in, before its home is found; null for a link that changes nothing. */
    private suspend fun wanted(link: AppLink): String? = when (link) {
        is AppLink.Payment -> rowCurrency(link.expenseId)
        is AppLink.MoneyReceived -> rowCurrency(link.creditExpenseId)
        is AppLink.Repaid -> rowCurrency(link.creditExpenseId)
        is AppLink.Group, is AppLink.AllSquare, is AppLink.Join, is AppLink.CardBill, AppLink.Family -> Expense.INR
        is AppLink.Update, AppLink.AddExpense -> null
    }
}

/**
 * What Home's switched bar (G 199) names when [this] link changed the open currency (questions.md BS18-6, BS17-6): a
 * payment's link (Payment, MoneyReceived, Repaid) the payment, a card bill's card bills, Family's Family, and a group's,
 * a balance's or a pay link's groups. Null for Quick add and App update, which never change it.
 */
fun AppLink.switchedBy(): SwitchedBy? = when (this) {
    is AppLink.Payment, is AppLink.MoneyReceived, is AppLink.Repaid -> SwitchedBy.Payment
    is AppLink.Group, is AppLink.AllSquare, is AppLink.Join -> SwitchedBy.Groups
    is AppLink.CardBill -> SwitchedBy.CardBills
    AppLink.Family -> SwitchedBy.Family
    is AppLink.Update, AppLink.AddExpense -> null
}
