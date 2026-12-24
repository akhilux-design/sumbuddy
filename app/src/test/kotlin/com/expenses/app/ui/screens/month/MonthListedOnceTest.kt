package com.expenses.app.ui.screens.month

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.SteppedLists
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.listedPayment
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.LendLabel
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.time.YearMonth
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Your month while a payment moves between its two reads (questions.md CL-9): the month's ADDED payments and its
 * payments set aside come from two queries, and each answers on its own. Lent, paid back or moved, and each of these
 * undone, with either list answering first: the payment is never listed twice (its row's key twice in the list would
 * throw), its row reads as it is now, and the lines under "Not counted in spending" count what the days list.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MonthListedOnceTest {
    private val db = TestDatabase()
    private val lists = SteppedLists(db.db.expenseDao())
    private val viewModels = ClearedViewModels()
    private val seen = CopyOnWriteArrayList<MonthUiState>()

    private fun priya(status: ExpenseStatus) = listedPayment(PRIYA, status, "Priya Nair", 250_000, nov(16, 9, 12), movedTo = "USD")

    /** What lending says once the payment pays Priya back; it names nothing while the payment is only added. */
    private val labels = mapOf<Long, LendLabel>(PRIYA to LendLabel.GaveBack(1, "Priya Nair", "Priya", listOf(1), 250_000))

    /** One thread, as a phone's Main is: the test's own, so what the lists answer is drawn there, never beside the test. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        db.close()
    }

    @Test fun aLentPaymentIsListedOnceAndCountedAsItsRowReads() = runTest { movesBothWays(ExpenseStatus.LENT) }

    @Test fun aPaymentPayingBackIsListedOnceAndCountedAsItsRowReads() = runTest { movesBothWays(ExpenseStatus.GAVE_BACK) }

    @Test fun aMovedPaymentIsListedOnceAndCountedAsItsRowReads() = runTest { movesBothWays(ExpenseStatus.MOVED) }

    private fun TestScope.month(): MonthViewModel {
        val vm = viewModels.keep {
            MonthViewModel(
                SavedStateHandle(), YearMonth.of(2026, 11), lists.repository(db.db), TestClock,
                trackingStart = flowOf(null), lendLabels = flowOf(labels),
            )
        }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { state -> state?.let(seen::add) } }
        return vm
    }

    private fun MonthUiState.rows(): List<ActivityItem> = days.flatMap { it.items }

    /** The month once it shows the newest answer ([SteppedLists.answered]). */
    private suspend fun MonthViewModel.drawn(): MonthUiState =
        state.first { state -> state?.rows()?.any { it.amountPaise == lists.answered } == true }!!

    private suspend fun TestScope.movesBothWays(status: ExpenseStatus) {
        val vm = month()
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(vm.drawn())

        // Set aside, and its list answers first: the added list still has the payment as it was.
        lists.setAsideAnswers(priya(status))
        assertSetAside(vm.drawn(), status)
        lists.addedAnswers()
        assertSetAside(vm.drawn(), status)

        // Put back ("Not lent"), and the added list answers first: the set-aside list still has it.
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(vm.drawn())
        lists.setAsideAnswers()
        assertAdded(vm.drawn())

        // Set aside again, and the list it left answers first: in neither for that moment.
        lists.addedAnswers()
        assertInNeither(vm.drawn())
        lists.setAsideAnswers(priya(status))
        assertSetAside(vm.drawn(), status)

        // Put back, and the list it left answers first.
        lists.setAsideAnswers()
        assertInNeither(vm.drawn())
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(vm.drawn())

        assertTrue(seen.size >= 9)
        seen.forEach(::assertListedOnceAndCounted)
    }

    private val withPriya = listOf(
        ActivityItemId.Expense(PRIYA),
        ActivityItemId.Expense(SteppedLists.ADDED_TICK_ID),
        ActivityItemId.Expense(SteppedLists.SET_ASIDE_TICK_ID),
    )

    /** Rahul Menon, lent, is in the month all along. */
    private fun MonthUiState.linesButRahul(): Triple<Int, Int?, Int?> = Triple(lent!!.count - 1, paidBack?.count, moved?.count)

    private fun assertAdded(state: MonthUiState) {
        assertEquals(withPriya, state.rows().map { it.id })
        assertTrue("${state.rows().first().detail}", state.rows().first().detail is ActivityItemDetail.Personal)
        assertEquals(Triple(0, null, null), state.linesButRahul())
    }

    private fun assertSetAside(state: MonthUiState, status: ExpenseStatus) {
        assertEquals(withPriya, state.rows().map { it.id })
        val detail = state.rows().first().detail
        when (status) {
            ExpenseStatus.LENT -> assertTrue("$detail", detail is ActivityItemDetail.Lent)
            ExpenseStatus.GAVE_BACK -> assertTrue("$detail", detail is ActivityItemDetail.GaveBack)
            else -> assertEquals(ActivityItemDetail.Moved("USD"), detail)
        }
        val line = MonthLent(count = 1, totalMinor = 250_000)
        assertEquals(if (status == ExpenseStatus.LENT) 1 else 0, state.lent!!.count - 1)
        assertEquals(line.takeIf { status == ExpenseStatus.GAVE_BACK }, state.paidBack)
        assertEquals(line.takeIf { status == ExpenseStatus.MOVED }, state.moved)
    }

    private fun assertInNeither(state: MonthUiState) {
        assertEquals(withPriya.drop(1), state.rows().map { it.id })
        assertEquals(Triple(0, null, null), state.linesButRahul())
        assertNull(state.paidBack)
    }

    /** No payment twice, and each line counts the rows that read that way. */
    private fun assertListedOnceAndCounted(state: MonthUiState) {
        val rows = state.rows()
        assertEquals("a payment is listed twice", rows.map { it.id }.distinct(), rows.map { it.id })
        assertEquals(rows.count { it.detail is ActivityItemDetail.Lent }, state.lent?.count ?: 0)
        assertEquals(rows.count { it.detail is ActivityItemDetail.GaveBack }, state.paidBack?.count ?: 0)
        assertEquals(rows.count { it.detail is ActivityItemDetail.Moved }, state.moved?.count ?: 0)
    }

    private companion object {
        const val PRIYA = 2L
    }
}
