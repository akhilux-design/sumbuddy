package com.expenses.app.ui.screens.review

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.HeldReads
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.nav.AddTab
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.nav.MainGraph
import com.expenses.app.ui.nav.ReviewPayments
import com.expenses.app.ui.nav.You
import com.expenses.app.ui.nav.openLink
import com.expenses.app.ui.nav.openTab
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Review payments opened again in another currency than it was left in (1.0.0 part G; W14, CL-14), as its route draws it
 * over the app's own navigation: the Add expense tile is tapped while Review payments is open, so its screen is put away
 * with Home's; US dollars are opened on You more than 5 s later, when nothing of it is read any more; the Home tab then
 * brings it back with the ViewModel it had. Nothing of the rupee run is drawn, nor can be tapped, while the dollar
 * payments are read, and the screen does not leave.
 *
 * Swiggy ₹180 and Zomato ₹300, Netflix $12.99 and Starbucks $6.40 wait; Swiggy is added first, so Zomato is "2 of 2".
 */
@RunWith(RobolectricTestRunner::class)
class ReviewReopenedInAnotherCurrencyTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val test = TestDatabase()
    private val reads = HeldReads(test.db.expenseDao())
    private val expenses = reads.repository(test.db)
    private val folder: File = Files.createTempDirectory("review-reopened").toFile()
    private val writes = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val session = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = writes) { File(folder, "review.preferences_pb") })
    private val rupees = OpenCurrency(Expense.INR, setOf(Expense.INR, "USD"))
    private val dollars = OpenCurrency("USD", setOf(Expense.INR, "USD"))
    private val open = MutableStateFlow(rupees)
    private val ids = mutableMapOf<String, Long>()
    private val made = mutableListOf<ReviewPaymentsViewModel>()

    private lateinit var nav: NavHostController

    /** The activity goes first, and its ViewModels with it, then the database they read. */
    @After fun tearDown() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.DESTROYED)
        waitUntil("the ViewModels ended") { made.all { it.viewModelScope.coroutineContext.job.isCompleted } }
        writes.cancel()
        runBlocking { writes.coroutineContext.job.join() }
        test.close()
        folder.deleteRecursively()
    }

    private fun waitUntil(what: String, check: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!check()) {
            assertTrue("$what within 10 s", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(2)
        }
    }

    private suspend fun waiting(amountMinor: Long, currency: String, payee: String, at: Instant) {
        ids[payee] = test.expenses.insert(
            Expense(
                amountMinor = amountMinor, currency = currency, direction = Direction.DEBIT, counterparty = payee, category = Category.FOOD,
                occurredAt = at, source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.CARD, smsReceivedAt = at,
            ),
        )
    }

    private fun status(payee: String): ExpenseStatus = runBlocking { test.expenses.get(ids.getValue(payee))!!.status }

    /**
     * The app's navigation as `AppNavHost` shapes it, with Review payments' own route; opened there from Home. Without
     * [rupeesWait] only the dollar payments wait.
     */
    private fun openReviewPayments(rupeesWait: Boolean = true) {
        runBlocking {
            if (rupeesWait) {
                waiting(18_000, Expense.INR, "Swiggy", nov(9))
                waiting(30_000, Expense.INR, "Zomato", nov(10))
            }
            waiting(1_299, "USD", "Netflix", nov(11))
            waiting(640, "USD", "Starbucks", nov(12))
        }
        compose.setContent {
            AppTheme(dark = false) {
                nav = rememberNavController()
                NavHost(nav, startDestination = MainGraph) {
                    navigation<MainGraph>(startDestination = Home) {
                        composable<Home> {}
                        composable<AddTab> {}
                        composable<You> {}
                    }
                    composable<ReviewPayments> { entry ->
                        val factory = viewModelFactory {
                            initializer {
                                ReviewPaymentsViewModel(expenses, TestClock, session, writes, loans = test.loans, openCurrency = open).also { made += it }
                            }
                        }
                        ReviewPaymentsRoute(nav, entry, viewModel(factory = factory))
                    }
                }
            }
        }
        compose.runOnIdle { nav.navigate(ReviewPayments) }
        shows(if (open.value == rupees) "Swiggy" else "Netflix")
    }

    private fun shows(text: String) = compose.waitUntil("$text shows", 10_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun add(payee: String) {
        shows(payee)
        // The buttons take a card that came in another's place once it has been there for a moment.
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Add").performClick()
        waitUntil("$payee is added") { status(payee) == ExpenseStatus.ADDED }
    }

    /** The Add expense tile over Review payments, Back to Home, then the You tab. */
    private fun leaveForYou() {
        compose.runOnIdle { nav.openLink(AppLink.AddExpense) }
        compose.runOnIdle { nav.popBackStack() }
        compose.runOnIdle { nav.openTab(MainTab.You) }
        compose.waitForIdle()
    }

    /** Longer than the state of a screen that was left is still read. */
    private fun away() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
        compose.waitForIdle()
    }

    private fun open(currency: OpenCurrency) {
        open.value = currency
        compose.waitForIdle()
    }

    /**
     * [away], then dollars. What the screen kept goes once its last read has ended, which can be a moment of real time after
     * the test's clock passed: a person who was away for more than 5 s comes back long after that.
     */
    private fun dollarsOpenedWhileAway() {
        away()
        open(dollars)
        waitUntil("what was kept went") { made.single().state.value == ReviewPaymentsUiState.Loading }
    }

    /** The Home tab brings Review payments back, the one that was left: the same ViewModel. */
    private fun homeTab() {
        compose.runOnIdle { nav.openTab(MainTab.Home) }
        compose.waitForIdle()
    }

    private fun assertOnReviewPayments() {
        compose.runOnIdle { assertTrue("on top: ${nav.currentDestination?.route}", nav.currentDestination!!.hasRoute<ReviewPayments>()) }
        assertEquals(1, made.size)
    }

    /** Only the frame of a screen being read: its title with the dollar Tag, no card and nothing to tap on one. */
    private fun assertOnlyTheLoadingFrame() {
        for (gone in listOf("Zomato", "Netflix", "2 of 2", "All sorted", "Add", "Ignore", "Undo", "Add all", "Done")) {
            compose.onAllNodesWithText(gone).assertCountEquals(0)
        }
        compose.onNodeWithContentDescription("Review payments, US dollars").assertExists()
    }

    private fun assertTheDollarRunIsNew() {
        shows("Netflix")
        compose.onNodeWithText("1 of 2").assertExists()
        compose.onNodeWithText("Undo").assertDoesNotExist()
        assertOnReviewPayments()
        assertEquals(ExpenseStatus.DETECTED, status("Netflix"))
        assertEquals(ExpenseStatus.DETECTED, status("Starbucks"))
    }

    /** CL-14: before, "2 of 2" with Zomato, Undo and Add was drawn again and took taps until the dollar payments came. */
    @Test fun theRupeeCardIsNotDrawnAgainInDollars() {
        openReviewPayments()
        add("Swiggy")
        shows("Zomato")
        compose.onNodeWithText("2 of 2").assertExists()
        leaveForYou()
        dollarsOpenedWhileAway()

        reads.hold(HeldReads.WAITING, "USD")
        homeTab()
        assertOnReviewPayments()
        assertOnlyTheLoadingFrame()

        reads.release()
        assertTheDollarRunIsNew()
        assertEquals(ExpenseStatus.ADDED, status("Swiggy"))
        assertEquals(ExpenseStatus.DETECTED, status("Zomato"))
    }

    /** The same from All sorted: the rupee summary is not drawn under a dollar Home, and the screen stays for the dollar cards. */
    @Test fun allSortedInRupeesIsNotDrawnAgainInDollars() {
        openReviewPayments()
        add("Swiggy")
        add("Zomato")
        shows("All sorted")
        leaveForYou()
        dollarsOpenedWhileAway()

        reads.hold(HeldReads.SPENT, "USD")
        homeTab()
        assertOnReviewPayments()
        assertOnlyTheLoadingFrame()

        reads.release()
        assertTheDollarRunIsNew()
        assertEquals(ExpenseStatus.ADDED, status("Swiggy"))
        assertEquals(ExpenseStatus.ADDED, status("Zomato"))
    }

    /**
     * Left in dollars, and rupees, in which nothing waits, opened while it is still read; dollars again later. "Nothing
     * waiting" closes the screen, so it is not what the screen comes back with: before, it closed at once, over Home, though
     * two dollar payments wait.
     */
    @Test fun nothingWaitingInRupeesDoesNotCloseItInDollars() {
        open.value = dollars
        openReviewPayments(rupeesWait = false)
        leaveForYou()
        open(rupees)
        waitUntil("nothing waits in rupees") { made.single().state.value == ReviewPaymentsUiState.NothingWaiting }
        dollarsOpenedWhileAway()

        reads.hold(HeldReads.WAITING, "USD")
        homeTab()
        assertOnReviewPayments()
        assertOnlyTheLoadingFrame()

        reads.release()
        assertTheDollarRunIsNew()
    }
}
