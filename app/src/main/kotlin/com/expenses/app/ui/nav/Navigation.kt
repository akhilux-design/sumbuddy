package com.expenses.app.ui.nav

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.expenses.app.ExpensesApplication
import com.expenses.app.data.model.Expense
import com.expenses.app.di.AppContainer
import com.expenses.app.photo.PhotoForms
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.screens.home.HomeView
import com.expenses.app.ui.screens.split.isTypedForm
import com.expenses.app.ui.shell.MainScaffold
import java.time.LocalDate
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Opens a main tab the way a bottom navigation should: one copy of each tab on the back stack, Home at the bottom,
 * and each tab's own back stack and scroll position saved and restored when the person comes back to it. A back swipe
 * still settling ends first, so the screen it swiped away is never saved into the tab's stack ([endBackSettles]), and
 * neither is a finished page ([dropFinished]).
 */
fun NavController.openTab(tab: MainTab) {
    endBackSettles()
    dropFinished()
    navigate(tab.route) {
        popUpTo<Home> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** The pages that say something is done, with nothing left to do on them but Done or Undo. [SplitAdded] is one too. */
private val FinishedPages: List<KClass<out Any>> =
    listOf(ExpenseAdded::class, LoanAdded::class, LoanRepaid::class, PaidBack::class, BalanceCleared::class)

/**
 * Drops the page on top when it is a finished one: what it tells is done, so the person has left it, also without Done.
 * Called before the screens above Home are saved with their tab ([openTab], [openLink]). Saved, an old "Added to
 * November" with its Undo came back later in place of the tab, or of the form the plus and quick add open (W12 review,
 * build/keep/v1.0.0/questions.md BW12-1, BW12-2).
 *
 * With Split. Sorted. the form it was typed in goes too, as its Done does: that expense is the split now, and the form
 * would add it a second time. So does an Add to expenses under it, whose payment no longer waits. The page of an import
 * still offers to share the group, so it is not finished.
 */
internal fun NavController.dropFinished() {
    val top = currentDestination ?: return
    if (previousBackStackEntry == null) return
    if (top.hasRoute<SplitAdded>()) {
        popBackStack()
        val form = currentDestination
        if (form != null && (form.hasRoute<AddTab>() || form.hasRoute<AddExpense>() || form.hasRoute<AddToExpenses>())) {
            currentBackStackEntry?.let(::deletePhotoOfSplit)
            popBackStack()
        }
    } else if (FinishedPages.any { top.hasRoute(it) }) {
        popBackStack()
    }
}

/**
 * One opening of the Add tab (1.0.0 part J, S26; build/keep/v1.0.0/spec-J.md R20, R28, R30): what the way in asked for. The
 * form reads it each time the tab opens (`AddExpenseViewModel.shown`): a fresh form does what it says, a kept draft only
 * moves to Income.
 *
 * @param number counts the openings, so the form knows a new one from a turn of the phone.
 * @param from the tab that was showing: Back, Expense added's Done and Undo, and a split's Done lead there.
 * @param family true from Home's Family side in rupees: Count it in starts on Family.
 * @param income true from "Add income": the switch is on Income.
 */
data class AddRequest(
    val number: Int,
    val from: MainTab = MainTab.Home,
    val family: Boolean = false,
    val income: Boolean = false,
) {
    /** The request as text, for saved state. [decode] reads it. */
    fun encode(): String = listOf(number, from.name, family, income).joinToString(SEPARATOR)

    companion object {
        private const val SEPARATOR = ","

        /** The request [encode] wrote, or null for none, or for text that is not one. */
        fun decode(text: String?): AddRequest? {
            val parts = text?.split(SEPARATOR)?.takeIf { it.size == 4 } ?: return null
            val from = MainTab.entries.firstOrNull { it.name == parts[1] } ?: return null
            return AddRequest(parts[0].toIntOrNull() ?: return null, from, parts[2].toBoolean(), parts[3].toBoolean())
        }
    }
}

/**
 * The saved state key under which [Home]'s entry keeps the Add tab's last [AddRequest], as text. Home is on the back stack
 * as long as the tabs are, so the request is saved and dropped together with them, also when Android stops the app.
 */
const val ADD_REQUEST_KEY: String = "add_request"

/**
 * Opens the Add tab from [from], the tab that shows (Home for Quick add): the one way in for a new expense or income
 * (1.0.0 part J, S26; spec-J.md R9, R20, R26 to R33, R37). While the Add tab is on top already nothing happens: a second
 * tap opens nothing, and the tab the person came from stays the one before. A form left in the tab comes back with it;
 * the form itself decides whether it is still a draft, so nothing is read or cleared here.
 *
 * A split of a draft left half done comes back with the tab, on top of the form, for the rest of that day (spec-J.md edge
 * case 32). On another day that draft has ended, so its split goes and the form shows (W12 review, BW12-2).
 *
 * @param from the tab that shows. Never Add itself, which Back would lead to from Add: then the tab before it stays.
 * @param family true to count a fresh form's expense in Family: only for a tap on Home while it shows the Family side in
 * rupees ([homeCountsInFamily]), as Home's side cannot be seen from anywhere else.
 * @param income true for "Add income".
 */
fun NavController.openAdd(from: MainTab, family: Boolean = false, income: Boolean = false) {
    endBackSettles()
    if (currentDestination?.hasRoute<AddTab>() == true) return
    val home = homeEntry()?.savedStateHandle
    val last = AddRequest.decode(home?.get<String>(ADD_REQUEST_KEY))
    val cameFrom = from.takeUnless { it == MainTab.Add } ?: last?.from ?: MainTab.Home
    home?.set(ADD_REQUEST_KEY, AddRequest((last?.number ?: 0) + 1, cameFrom, family, income).encode())
    openTab(MainTab.Add)
    if (currentDestination?.hasRoute<AddTab>() != true) dropSplitOfAnotherDay()
}

/** The saved state key under which the Add tab's entry keeps the day its draft went on to Split it, as an epoch day. */
const val SPLIT_DAY_KEY: String = "split_day"

/**
 * The saved state key under which a form of Add expense, in the Add tab or a page of its own, keeps the name of its photo in
 * the photo cache when it goes on to Split it; null for none.
 */
const val SPLIT_PHOTO_KEY: String = "split_photo"

/**
 * Deletes the photo of [form], a form of Add expense whose expense is a split now, as the form is left for good: a split
 * never keeps its photo (PRIVACY.md, "Photos"). The form's ViewModel does so too when it is cleared; but after Android
 * stopped the app on Split. Sorted. the form under it has none until it shows again, and nothing knew the photo any more
 * (W14 review, BW14-34). Never on Undo or Back, which show the form again. Call it before the form is popped.
 */
internal fun NavController.deletePhotoOfSplit(form: NavBackStackEntry) {
    val photo = form.savedStateHandle.get<String>(SPLIT_PHOTO_KEY) ?: return
    val app = container ?: return
    app.appScope.launch { app.photoFiles.deleteFromCache(photo) }
}

/**
 * Split. Sorted. shows over its form, so the split was added: from here on only its Undo needs the form's photo. Marked, the
 * photo goes at the next start when Android stops the app here and nobody comes back to the page.
 */
internal suspend fun NavController.finishPhotoOfSplit() {
    val photo = photoForUndo() ?: return
    container?.photoFiles?.setFinished(photo, finished = true)
}

/** Undo of the split typed in [form]: the form is not finished any more, and neither is its photo. */
internal fun NavController.keepPhotoOfUndoneSplit(form: NavBackStackEntry) {
    val photo = form.savedStateHandle.get<String>(SPLIT_PHOTO_KEY) ?: return
    val app = container ?: return
    app.appScope.launch { app.photoFiles.setFinished(photo, finished = false) }
}

/** The photo that Undo on the page on top would bring back with its form: Split. Sorted. over a typed form. Else null. */
internal fun NavController.photoForUndo(): String? =
    if (currentDestination?.hasRoute<SplitAdded>() != true) null
    else previousBackStackEntry?.takeIf { it.isTypedForm() }?.savedStateHandle?.get<String>(SPLIT_PHOTO_KEY)

/** Tells the sweep of photo files what the app's pages came back to, once they show ([PhotoForms.pagesShow]). */
internal suspend fun NavController.tellPagesShow() {
    currentBackStackEntryFlow.first()
    container?.photoForms?.pagesShow(photoForUndo())
}

private val NavController.container: AppContainer? get() = (context.applicationContext as? ExpensesApplication)?.container

/** Closes the split pages above the Add tab's form when their draft is of another day than today. */
private fun NavController.dropSplitOfAnotherDay() {
    val day = runCatching { getBackStackEntry<AddTab>() }.getOrNull()?.savedStateHandle?.get<Long>(SPLIT_DAY_KEY) ?: return
    val clock = (context.applicationContext as? ExpensesApplication)?.let { runCatching { it.container.clock }.getOrNull() } ?: return
    if (day != LocalDate.now(clock).toEpochDay()) popBackStack<AddTab>(inclusive = false)
}

/**
 * Back from the Add tab to [tab], the one it was opened from; the draft stays, saved with the Add tab. Home is under the Add
 * tab, so it is simply uncovered: opened as a tab ([openTab]), it brought back a page that a link had closed over it (W12
 * review, BW12-1). System Back on the other tabs goes to Home the same way.
 */
fun NavController.backFromAdd(tab: MainTab) {
    if (tab != MainTab.Home) return openTab(tab)
    endBackSettles()
    popBackStack<Home>(inclusive = false, saveState = true)
}

/**
 * The person tapped [tab] in the bottom navigation of the tab [on]. Add opens with the tab that shows: a fresh form counts
 * in Family only from Home on its Family side, in rupees (spec-J.md R20).
 *
 * The tab that shows is the one on top of the back stack, not always [on]: for about 1/3 second after a tab change the bar
 * of the tab that was left still lies over the new one's, and takes the tap (W12 review, BW12-5).
 *
 * @param openCurrency the open currency's code.
 */
fun NavController.tabTapped(tab: MainTab, on: MainTab, openCurrency: String) {
    if (tab != MainTab.Add) return openTab(tab)
    endBackSettles()
    val showing = currentDestination?.mainTab() ?: on
    openAdd(from = showing, family = showing == MainTab.Home && homeCountsInFamily(openCurrency))
}

/** Home's entry, the bottom of the tabs' back stack; null before onboarding ends. */
internal fun NavController.homeEntry(): NavBackStackEntry? = runCatching { getBackStackEntry<Home>() }.getOrNull()

/**
 * Whether an expense added from Home counts in Family by itself: Home shows its Family side, in rupees (spec-F.md b1,
 * spec-G.md R5). Asked where Home is tapped, never by the form: the side is kept app-wide and stays Family while another
 * tab shows.
 *
 * @param openCurrency the open currency's code.
 */
private fun NavController.homeCountsInFamily(openCurrency: String): Boolean {
    val app = context.applicationContext as? ExpensesApplication ?: return false
    val view = runCatching { app.container.homeView.value }.getOrNull()
    return view == HomeView.Family && openCurrency == Expense.INR
}

/**
 * Leaves the screens above the tabs for [tab], at the place it was left: Expense added and a split typed in the Add tab end
 * where the person came from (1.0.0 part J, spec-J.md R34 to R36). What is left is dropped, never saved with a tab, so no
 * later tap brings it back.
 */
fun NavController.returnToTab(tab: MainTab) {
    endBackSettles()
    if (tab == MainTab.Home) {
        if (!popBackStack<Home>(inclusive = false)) popBackStack()
        return
    }
    navigate(tab.route) {
        popUpTo<Home> { saveState = false }
        launchSingleTop = true
        restoreState = true
    }
}

/** True while [entry] is the screen on top, so a second tap or a late event does not navigate twice. */
fun NavController.isCurrent(entry: NavBackStackEntry): Boolean = currentBackStackEntry?.id == entry.id

/** Goes back from [entry], once, and only while it is the screen on top. */
fun NavController.leave(entry: NavBackStackEntry) {
    if (isCurrent(entry)) popBackStack()
}

/**
 * Whether the screen it is read in may navigate now, for [rememberNavigateOnce]; null where that is "while resumed".
 * A main tab provides it ([mainTab]).
 */
val LocalMayNavigate = staticCompositionLocalOf<(() -> Boolean)?> { null }

/**
 * Returns a function that runs a navigation only while the screen it is called from is resumed. The screen stops
 * being resumed as soon as it navigates, so a double tap opens the next screen once. Use it for every
 * navigate-on-click. A main tab navigates while it is the screen on top instead ([LocalMayNavigate]): a tab is resumed
 * only once the tab it replaced is gone, and a tap is never held up by that (`docs/motion.md` 3.8).
 */
@Composable
fun rememberNavigateOnce(): (navigate: () -> Unit) -> Unit {
    val lifecycleOwner = LocalLifecycleOwner.current
    val mayNavigate = LocalMayNavigate.current
    return remember(lifecycleOwner, mayNavigate) {
        { navigate ->
            // A back swipe still settling ends first: until then the screen it swiped away is still on top (SpringBack).
            endBackSettles()
            val may = mayNavigate?.invoke() ?: lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (may) navigate()
        }
    }
}

/** Leaves onboarding for Home. Onboarding is removed from the back stack, so Back on Home leaves the app. */
fun NavController.finishOnboarding() {
    navigate(MainGraph) {
        popUpTo<OnboardingGraph> { inclusive = true }
        launchSingleTop = true
    }
}

/**
 * Registers the destination of one main tab: [content] drawn inside [MainScaffold] with [tab] active in the bottom
 * navigation. [content] receives the padding to keep clear of the status bar and the bottom navigation.
 *
 * Tab to tab the screens do not move ([Move.Tab], from the NavHost's [NavTransitions]): each tab draws its own dock,
 * the old tab stays drawn while the new one's page covers it, and `MainScaffold` animates the page and the pill. The
 * NavHost resumes the new tab only once the old one is gone, so a tab navigates while it is on top ([LocalMayNavigate]).
 *
 * A tap on Add goes through [openAdd], with the tab it was tapped on ([tabTapped]).
 */
inline fun <reified T : Any> NavGraphBuilder.mainTab(
    tab: MainTab,
    navController: NavController,
    crossinline content: @Composable (PaddingValues) -> Unit,
) {
    composable<T> { entry ->
        val onTop = remember(entry) {
            { navController.isCurrent(entry) && entry.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        }
        CompositionLocalProvider(LocalMayNavigate provides onTop) {
            val openCurrency = LocalOpenCurrency.current
            MainScaffold(active = tab, onSelect = { navController.tabTapped(it, on = tab, openCurrency) }) { padding -> content(padding) }
        }
    }
}
