package com.expenses.app.ui.screens.activity

import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.repository.SteppedLists
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.listedPayment
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Activity while a payment moves between its two reads (questions.md CL-9): the newest ADDED payments and the newest
 * set aside come from two queries that answer on their own. Lent or put back, with either list answering first: the
 * payment is never listed twice under All (its row's key twice would throw), its row reads as it is now, it is not
 * under Family as it was before, and a search counts it once, for what it is now.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ActivityListedOnceTest {
    private val db = TestDatabase()
    private val lists = SteppedLists(db.db.expenseDao())
    private val viewModels = ClearedViewModels()
    private val seen = CopyOnWriteArrayList<ActivityUiState>()

    private fun priya(status: ExpenseStatus, scope: ExpenseScope = ExpenseScope.ME): ExpenseWithAccount =
        listedPayment(PRIYA, status, "Priya Nair", 250_000, nov(16, 9, 12)).let { it.copy(expense = it.expense.copy(scope = scope)) }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        db.close()
    }

    private fun listTest(body: suspend TestScope.() -> Unit): TestResult = runTest {
        try {
            body()
        } finally {
            viewModels.clearInTest()
        }
    }

    private fun TestScope.activity(): ActivityViewModel {
        val vm = viewModels.keep {
            ActivityViewModel(
                expenses = lists.repository(db.db), reviews = db.reviews, clock = TestClock,
                compute = StandardTestDispatcher(testScheduler),
            )
        }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { state -> state?.let(seen::add) } }
        return vm
    }

    private fun ActivityUiState.rows(): List<ActivityItem> = (content as? ActivityContent.Days)?.days?.flatMap { it.items }.orEmpty()

    /** The tab once it shows the newest answer ([SteppedLists.answered]). */
    private suspend fun ActivityViewModel.drawn(): ActivityUiState =
        state.first { state -> state?.rows()?.any { it.amountPaise == lists.answered } == true }!!

    private val withPriya = listOf(
        ActivityItemId.Expense(PRIYA),
        ActivityItemId.Expense(SteppedLists.ADDED_TICK_ID),
        ActivityItemId.Expense(SteppedLists.SET_ASIDE_TICK_ID),
    )

    private fun assertLent(state: ActivityUiState) {
        assertEquals(withPriya, state.rows().map { it.id })
        assertTrue("${state.rows().first().detail}", state.rows().first().detail is ActivityItemDetail.Lent)
    }

    private fun assertAdded(state: ActivityUiState) {
        assertEquals(withPriya, state.rows().map { it.id })
        assertTrue("${state.rows().first().detail}", state.rows().first().detail is ActivityItemDetail.Personal)
    }

    @Test fun aPaymentLentOrPutBackIsListedOnceAsItIsNowWhicheverListAnswersFirst() = listTest {
        val vm = activity()
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(vm.drawn())

        // Lent, and the set-aside list answers first: the added list still has the payment as it was.
        lists.setAsideAnswers(priya(ExpenseStatus.LENT))
        assertLent(vm.drawn())
        lists.addedAnswers()
        assertLent(vm.drawn())

        // "Not lent", and the added list answers first: the set-aside list still has it as lent.
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(vm.drawn())
        lists.setAsideAnswers()
        assertAdded(vm.drawn())

        // Lent again, and the list it left answers first: in neither for that moment.
        lists.addedAnswers()
        assertEquals(withPriya.drop(1), vm.drawn().rows().map { it.id })
        lists.setAsideAnswers(priya(ExpenseStatus.LENT))
        assertLent(vm.drawn())

        // "Not lent", and the list it left answers first.
        lists.setAsideAnswers()
        assertEquals(withPriya.drop(1), vm.drawn().rows().map { it.id })
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(vm.drawn())

        assertTrue(seen.size >= 9)
        seen.forEach { state -> assertEquals("a payment is listed twice", state.rows().map { it.id }.distinct(), state.rows().map { it.id }) }
    }

    @Test fun aFamilyPaymentJustLentIsNotUnderFamilyAsItWasBefore() = listTest {
        val vm = activity()
        lists.addedAnswers(priya(ExpenseStatus.ADDED, ExpenseScope.FAMILY))
        vm.drawn()
        // Lent: a lent payment is the person's own, under All and Me only, also while the added list still has it.
        lists.setAsideAnswers(priya(ExpenseStatus.LENT, ExpenseScope.FAMILY))
        assertLent(vm.drawn())

        vm.onEvent(ActivityEvent.FilterSelected(ActivityFilter.Family))
        val family = vm.state.first { (it?.content as? ActivityContent.Days)?.selectedFilter == ActivityFilter.Family }!!
        assertEquals(emptyList<ActivityItemId>(), family.rows().map { it.id })
    }

    @Test fun searchCountsAPaymentThatMovedOnceForWhatItIsNow() = listTest {
        val vm = activity()
        vm.onEvent(ActivityEvent.SearchClicked)
        // Every row here is in Other, so its name finds them all: the payment to Priya, Swiggy and Rahul Menon (lent).
        vm.onEvent(ActivityEvent.SearchChanged("other"))
        vm.state.first { it?.search?.found != null }

        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertFound(vm.drawn(), priyaCounts = true)

        lists.setAsideAnswers(priya(ExpenseStatus.LENT))
        assertFound(vm.drawn(), priyaCounts = false)
        lists.addedAnswers()
        assertFound(vm.drawn(), priyaCounts = false)

        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertFound(vm.drawn(), priyaCounts = true)
        lists.setAsideAnswers()
        assertFound(vm.drawn(), priyaCounts = true)
    }

    /** Three payments match, each once; Swiggy counts, the payment to Priya while it is added, a lent one never. */
    private fun assertFound(state: ActivityUiState, priyaCounts: Boolean) {
        val swiggy = state.rows().first { it.id == ActivityItemId.Expense(SteppedLists.ADDED_TICK_ID) }.amountPaise!!
        assertEquals(ActivityFound(count = 3, countedPaise = (if (priyaCounts) 250_000 else 0) + swiggy), state.search?.found)
    }

    private companion object {
        const val PRIYA = 2L
    }
}
