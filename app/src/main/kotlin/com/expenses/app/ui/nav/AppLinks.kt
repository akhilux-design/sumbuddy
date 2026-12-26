package com.expenses.app.ui.nav

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import com.expenses.app.ExpensesApplication
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeView
import kotlinx.serialization.Serializable

/**
 * A screen the app opens from outside the navigation: a notification tap or action, a friend's pay link, or Quick add.
 * Read by `MainActivity` (notification links only through its non-exported `NotificationTarget` alias; pay links from
 * the App Link intent filter; Quick add from its action) and followed by [openLink] once onboarding is done.
 */
@Serializable
sealed interface AppLink {
    /**
     * A detected payment: Add to expenses, or Split it when [split] (the notification's Split button).
     *
     * @param expenseId the payment.
     * @param split true for Split.
     */
    @Serializable
    data class Payment(val expenseId: Long, val split: Boolean = false) : AppLink

    /** A group's page ("Groups" notifications). */
    @Serializable
    data class Group(val groupId: String) : AppLink

    /** Money received that may be a friend paying back: "Was this Rahul paying you back?" (03-getting-paid-back/02). */
    @Serializable
    data class MoneyReceived(val creditExpenseId: Long) : AppLink

    /**
     * Money in that may be a friend paying back a loan: "Was this Rahul paying you back?"
     * (design/spec/screens/02-everyday 251), which opens Money received for the loan (B 31 to B 37).
     */
    @Serializable
    data class Repaid(val creditExpenseId: Long) : AppLink

    /**
     * A balance that closed by itself from an SMS: "All square with Rahul" (03-getting-paid-back/03).
     *
     * @param app 1.0.0 W4 review (part A, questions.md BW4-3): the package of the listed app whose notification the
     * money was read from, or null for an SMS (and for links posted before 1.0.0).
     */
    @Serializable
    data class AllSquare(val groupId: String, val memberId: String, val amountMinor: Long, val app: String? = null) : AppLink

    /** A friend's pay link opened in the app: Join group (02-everyday/32). [token] is never logged. */
    @Serializable
    data class Join(val token: String) : AppLink

    /**
     * A card bill's view (the card bill reminder, docs/card-bills.md 2.5): its tap, or "Remind friends" when [remind].
     *
     * @param billId the bill.
     * @param remind true for "Remind friends": Remind everyone runs once as the view opens.
     */
    @Serializable
    data class CardBill(val billId: Long, val remind: Boolean = false) : AppLink

    /**
     * Home with the Family side of the toggle chosen ("Meera joined Home"; docs/family.md 1.1). [openLink] sets
     * `AppContainer.homeView` to Family before it opens Home.
     */
    @Serializable
    data object Family : AppLink

    /**
     * App update (v0.3.3 54 to 56): "SumBuddy 0.3.4 is ready" and the download's notification, or, when [install],
     * "ready to install", which also asks Android to install the downloaded update at once.
     */
    @Serializable
    data class Update(val install: Boolean = false) : AppLink

    /**
     * Quick add (spec b7; design/spec/README.md B 33): the launcher shortcut or the Quick Settings tile "Add expense" opens
     * Add expense, with the amount focused and the keyboard up: since 1.0.0 part J the Add tab, over Home, with a draft as
     * it was left. When Add expense is already the screen on top, the tab or a page, [openLink] leaves it as it is, with
     * what was typed.
     */
    @Serializable
    data object AddExpense : AppLink
}

/** The screen [link] opens. */
fun AppLink.route(): Any = when (this) {
    is AppLink.Payment -> if (split) SplitPayment(expenseId) else AddToExpenses(expenseId)
    is AppLink.Group -> GroupPage(groupId)
    is AppLink.MoneyReceived -> PaymentMatch(creditExpenseId)
    is AppLink.Repaid -> RepaidMatch(creditExpenseId)
    is AppLink.AllSquare -> BalanceCleared(groupId, memberId, amountMinor, app)
    is AppLink.Join -> JoinGroup(token)
    is AppLink.CardBill -> CardBillView(billId, remind)
    AppLink.Family -> Home
    is AppLink.Update -> AppUpdate(install)
    AppLink.AddExpense -> AddTab
}

/**
 * Opens [link] the way a notification or a link should: on a fresh stack above Home, so Back from it goes to Home
 * whatever screen was open before (the screens above Home are saved as a tab switch saves them). Before this, a
 * notification's Split opened on top of whatever was open, and Back went there. A finished page is dropped, not saved
 * ([dropFinished]).
 *
 * Quick add ([AppLink.AddExpense]) while Add expense is already the screen on top, as the Add tab or a page, changes
 * nothing: the amount and whatever else was typed stay (spec b7, edge case 19). Otherwise it opens the Add tab as from Home
 * ([openAdd]; 1.0.0 part J, spec-J.md R41), never on Family.
 */
fun NavController.openLink(link: AppLink) {
    endBackSettles()
    if (link == AppLink.AddExpense) {
        if (currentDestination?.hasRoute<AddExpense>() != true) openAdd(from = MainTab.Home)
        return
    }
    dropFinished()
    if (link == AppLink.Family) {
        openFamilyMonth(keepScreens = true)
        return
    }
    navigate(link.route()) {
        popUpTo<Home> { saveState = true }
    }
}

/**
 * 1.0.0 part G (S18, spec-G.md b5 "From outside", R15): sets the open currency [link] needs ([LinkCurrency]) before
 * [openLink] opens it: the payment's own (or rupees when its currency is not added), rupees for groups, card bills and
 * Family, no change for Quick add and App update.
 */
suspend fun NavController.switchCurrencyFor(link: AppLink) {
    val app = context.applicationContext as? ExpensesApplication ?: return
    val links = runCatching { app.container.linkCurrency }.getOrNull() ?: return
    links.switchFor(link)
}

/**
 * Opens Home with the Family side of the toggle chosen ([AppLink.Family], Join Family, Set up Family, Leave Family):
 * the app-scoped `AppContainer.homeView` is set to Family first, then every screen above Home is closed and Home shows.
 *
 * @param keepScreens true for "Meera joined Home" ([openLink]): nothing was finished, so the closed screens are saved
 * as a tab switch saves them and their tab shows them again. False, the default, for a family screen that finished
 * (Set up Family after Invite partner, Family settings after Leave Family, Join Family, a family's Group page): the
 * closed screens are dropped. Saved, the next tap on their tab would bring the finished screen back with its old
 * ViewModel: Set up Family still busy, so Back and Invite partner did nothing, or Family settings still "left", which
 * opened Home again on every tap of You.
 */
fun NavController.openFamilyMonth(keepScreens: Boolean = false) {
    (context.applicationContext as? ExpensesApplication)?.let { app -> runCatching { app.container.homeView.value = HomeView.Family } }
    navigate(Home) {
        popUpTo<Home> { saveState = keepScreens }
        launchSingleTop = true
    }
}

/**
 * [openFamilyMonth] for a family screen that finished (Set up Family, Join Family, Leave Family, a family's Group page):
 * in rupees, switching to them first as the Family link does ([LinkCurrency.openFamily]; W9 review, BW9-15). Before,
 * with another currency open, Home was put back on Me and showed no sign of the family just set up or joined.
 */
suspend fun NavController.openFamilyMonthInRupees() {
    val app = context.applicationContext as? ExpensesApplication
    val links = app?.let { runCatching { it.container.linkCurrency }.getOrNull() }
    if (links == null) openFamilyMonth() else links.openFamily { openFamilyMonth() }
}

/** Reading a friend's pay link (docs/server.md 9.8). */
object PayLinks {
    private val PATH = Regex("^/pay/([A-Za-z0-9_-]{24})$")

    /**
     * The token of a pay link `https://<linkHost>/pay/<token>`, or null for anything else (another scheme or host, a
     * path that is not exactly `/pay/` and a 24 character token). [linkHosts] are the link host and the host links
     * had before (`BuildConfig.LINK_HOST`, `BuildConfig.OLD_LINK_HOST`): a link on either is read.
     */
    fun tokenOf(scheme: String?, host: String?, path: String?, linkHosts: Collection<String>): String? {
        if (scheme != "https" || host == null || linkHosts.none { it.isNotEmpty() && host.equals(it, ignoreCase = true) }) return null
        return PATH.matchEntire(path.orEmpty())?.groupValues?.get(1)
    }
}
