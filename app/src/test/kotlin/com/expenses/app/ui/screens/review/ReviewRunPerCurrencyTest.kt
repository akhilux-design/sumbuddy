package com.expenses.app.ui.screens.review

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.ReviewSession
import com.expenses.app.data.settings.ReviewSessionDecision
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (W9 review, BW9-1; build/keep/v1.0.0/spec-G.md b7): a Review payments run is of one currency. A run made in
 * rupees ends when US dollars are opened, whether the screen was kept on Home's stack (a tab switch) or opened again
 * (Back, then Review payments in dollars): "N of M", Undo and All sorted count only the dollar payments, and Undo never
 * brings a rupee card back under the dollar Tag. Rupees and US dollars are added; Swiggy ₹180 and Zomato ₹300, Netflix
 * $12.99 and Starbucks $6.40 wait.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewRunPerCurrencyTest {
    private val test = TestDatabase()
    private val repo = test.expenses
    private val viewModels = ClearedViewModels()
    private val folder: File = Files.createTempDirectory("review-run-currency").toFile()
    private val rupees = OpenCurrency(Expense.INR, setOf(Expense.INR, "USD"))
    private val dollars = OpenCurrency("USD", setOf(Expense.INR, "USD"))

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    private fun debit(amountMinor: Long, currency: String, payee: String, at: Instant) = Expense(
        amountMinor = amountMinor, currency = currency, direction = Direction.DEBIT, counterparty = payee,
        category = Category.FOOD, occurredAt = at, source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED,
        paidWith = PaidWith.CARD, smsReceivedAt = at,
    )

    private lateinit var store: ReviewSessionStore

    private fun TestScope.keptRun(): ReviewSessionStore {
        if (!::store.isInitialized) {
            store = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })
        }
        return store
    }

    /** Review payments on [open], watched until [watching] is cancelled (the screen left). */
    private fun TestScope.review(open: Flow<OpenCurrency>, watching: Job = Job()): ReviewPaymentsViewModel {
        val store = keptRun()
        val vm = viewModels.keep { ReviewPaymentsViewModel(repo, test.clock, store, backgroundScope, openCurrency = open) }
        backgroundScope.launch(watching) { vm.state.collect {} }
        return vm
    }

    private suspend fun ReviewPaymentsViewModel.reviewing(check: (ReviewPaymentsUiState.Reviewing) -> Boolean) =
        state.first { it is ReviewPaymentsUiState.Reviewing && check(it) } as ReviewPaymentsUiState.Reviewing

    private suspend fun waiting(): Map<String, Long> = mapOf(
        "Swiggy" to repo.insert(debit(18_000, Expense.INR, "Swiggy", nov(9))),
        "Zomato" to repo.insert(debit(30_000, Expense.INR, "Zomato", nov(10))),
        "Netflix" to repo.insert(debit(1_299, "USD", "Netflix", nov(11))),
        "Starbucks" to repo.insert(debit(640, "USD", "Starbucks", nov(12))),
    )

    /** The screen kept on Home's stack while US dollars are opened on You: the rupee run is not carried over. */
    @Test fun aRunEndsWhenAnotherCurrencyIsOpenedWhileTheScreenIsKept() = runTest {
        val ids = waiting()
        val open = MutableStateFlow(rupees)
        val vm = review(open)
        vm.reviewing { it.card.payee == "Swiggy" }
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Swiggy"), ReviewDecision.Add))
        val second = vm.reviewing { it.position == 2 }
        assertEquals(2, second.total)
        assertTrue(second.canUndo)

        open.value = dollars
        val usd = vm.reviewing { it.currency == "USD" && it.card.currency == "USD" }
        assertEquals("Netflix", usd.card.payee)
        assertEquals(1, usd.position)
        assertEquals(2, usd.total)
        assertFalse(usd.canUndo)

        // Undo has nothing to take back: Swiggy never comes back under the dollar Tag.
        vm.onEvent(ReviewPaymentsEvent.Undo)
        repo.insert(debit(999, "USD", "Uber", nov(13)))
        val later = vm.reviewing { it.total == 3 }
        assertEquals("Netflix", later.card.payee)
        assertEquals(1, later.position)
        assertEquals(ExpenseStatus.ADDED, repo.get(ids.getValue("Swiggy"))!!.status)

        // All sorted counts only dollar payments.
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Netflix"), ReviewDecision.Add))
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Starbucks"), ReviewDecision.Ignore))
        val uber = vm.reviewing { it.card.payee == "Uber" }
        vm.onEvent(ReviewPaymentsEvent.Decide(uber.card.id, ReviewDecision.Ignore))
        val sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals("USD", sorted.currency)
        assertEquals(1, sorted.addedCount)
        assertEquals(1_299L, sorted.addedMinor)
        assertEquals(2, sorted.ignoredCount)
        assertEquals("USD", store.session.first { it.decisions.size == 3 }.currency)

        // Back in rupees, the rupee run is not back either: Zomato is the first of one.
        open.value = rupees
        val zomato = vm.reviewing { it.currency == Expense.INR }
        assertEquals("Zomato", zomato.card.payee)
        assertEquals(1, zomato.position)
        assertEquals(1, zomato.total)
        assertFalse(zomato.canUndo)
    }

    /** Back, then Review payments opened again in US dollars: the rupee run kept on disk ends. */
    @Test fun aRunKeptOnDiskEndsWhenTheScreenOpensInAnotherCurrency() = runTest {
        val ids = waiting()
        val left = Job()
        val first = review(flowOf(rupees), left)
        first.reviewing { it.card.payee == "Swiggy" }
        first.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Swiggy"), ReviewDecision.Add))
        first.reviewing { it.position == 2 }
        assertEquals(Expense.INR, store.session.first { it.decisions.isNotEmpty() }.currency)
        left.cancel()

        val again = review(flowOf(dollars))
        val usd = again.reviewing { it.currency == "USD" }
        assertEquals("Netflix", usd.card.payee)
        assertEquals(1, usd.position)
        assertEquals(2, usd.total)
        assertFalse(usd.canUndo)
        again.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Netflix"), ReviewDecision.Add))
        again.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Starbucks"), ReviewDecision.Add))
        val sorted = again.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(2, sorted.addedCount)
        assertEquals(1_939L, sorted.addedMinor)
    }

    /** A run kept by a build before 1.0.0's fix names no currency: it was in rupees, so it goes on in rupees only. */
    @Test fun aRunKeptBeforeItNamedItsCurrencyIsARupeeRun() = runTest {
        val ids = waiting()
        keptRun().update { ReviewSession(decisions = listOf(ReviewSessionDecision(added = false, ids = listOf(ids.getValue("Swiggy"))))) }
        repo.ignoreWaiting(listOf(ids.getValue("Swiggy")))

        val left = Job()
        val inRupees = review(flowOf(rupees), left)
        val rupeeCard = inRupees.reviewing { it.card.payee == "Zomato" }
        assertEquals(2, rupeeCard.position)
        assertTrue(rupeeCard.canUndo)
        left.cancel()

        val inDollars = review(flowOf(dollars))
        val usd = inDollars.reviewing { it.currency == "USD" }
        assertEquals(1, usd.position)
        assertFalse(usd.canUndo)
        assertNull(store.session.first().decisions.firstOrNull())
    }
}
