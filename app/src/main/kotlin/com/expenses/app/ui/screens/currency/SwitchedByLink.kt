package com.expenses.app.ui.screens.currency

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Why a link from outside the app opened another currency than the one that was open (1.0.0 part G, spec-G.md b5,
 * R15): the switched bar's body says it (design/spec/README.md G 199).
 */
enum class SwitchedBy {
    /** A payment's link (Payment, MoneyReceived, Repaid): the row's own home currency. "You opened a payment in rupees." */
    Payment,

    /** A group's link (Group, AllSquare, Join): rupees. "Groups are in rupees." */
    Groups,

    /** A card bill's link: rupees. "Card bills are in rupees." */
    CardBills,

    /** The family's link ("Meera joined Home"): rupees. "Family is in rupees." */
    Family,
}

/**
 * The switched bar on Home (G 199): a link opened [shown] while [previous] was open.
 *
 * @param shown the currency the link opened, open now.
 * @param previous the currency that was open before; the bar says where to switch back to it.
 * @param by what the link opened, which the body names.
 */
@Immutable
data class SwitchedBar(val shown: String, val previous: String, val by: SwitchedBy)

/**
 * The switched bar, kept in memory only (spec-G.md b5: "the previous currency is kept in memory only"; app-scoped as
 * `AppContainer.switchedByLink`). The links set it when they change the open currency ([switched], told by S18's
 * `LinkCurrency.switchFor` before `NavController.openLink`); Home shows it in its top slot while [SwitchedBar.shown] is
 * open (part G2: under the offline and bill-paid bars, above "Updated to 1.0.0"). It goes on any other switch ([onOpen],
 * collected by [CurrencySwitch.endSwitchedBarOnAnotherSwitch]) and when Home is left after showing it ([end]). Nothing
 * on Home switches back (owner G1, 21 Dec): the body says where to.
 */
class SwitchedByLink {
    private val bar = MutableStateFlow<SwitchedBar?>(null)

    /** The bar to show, or null for none. */
    val current: StateFlow<SwitchedBar?> = bar.asStateFlow()

    /**
     * A link changed the open currency from [previous] to [shown] because of what it opens ([by]). Nothing is shown
     * when the two are the same: the link changed nothing.
     */
    fun switched(previous: String, shown: String, by: SwitchedBy) {
        bar.value = if (previous == shown) null else SwitchedBar(shown, previous, by)
    }

    /** The open currency is [code] now: a bar about another one goes (any other switch). */
    fun onOpen(code: String) {
        bar.update { shown -> shown?.takeIf { it.shown == code } }
    }

    /** Home was left after showing [shown]: it goes, unless a newer link replaced it meanwhile. */
    fun end(shown: SwitchedBar) {
        bar.compareAndSet(shown, null)
    }
}
