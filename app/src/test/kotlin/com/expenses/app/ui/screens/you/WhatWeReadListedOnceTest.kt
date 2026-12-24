package com.expenses.app.ui.screens.you

import com.expenses.app.data.model.ExpenseStatus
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
 * What we've read while a payment moves between its two reads (questions.md CL-9): "Latest messages used" joins the
 * newest ADDED payments and the waiting ones, from two queries that answer on their own. A waiting payment added, or
 * an added one waiting again (Undo), with either list answering first, is one row, never two.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WhatWeReadListedOnceTest {
    private val db = TestDatabase()
    private val lists = SteppedLists(db.db.expenseDao())
    private val viewModels = ClearedViewModels()
    private val seen = CopyOnWriteArrayList<WhatWeReadUiState>()

    private fun priya(status: ExpenseStatus) = listedPayment(PRIYA, status, "Priya Nair", 250_000, nov(16, 9, 12))

    /** One thread, as a phone's Main is: the test's own, so what the lists answer is drawn there, never beside the test. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        db.close()
    }

    private fun TestScope.whatWeRead(): WhatWeReadViewModel {
        val vm = viewModels.keep { WhatWeReadViewModel(lists.repository(db.db), db.readSms, TestClock) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { state -> state?.let(seen::add) } }
        return vm
    }

    /** The messages listed once the screen shows the newest answer ([SteppedLists.answered]), by payment. */
    private suspend fun WhatWeReadViewModel.drawn(): List<Long> =
        state.first { state -> state?.latestUsed?.any { it.amountMinor == lists.answered } == true }!!.latestUsed.map { it.expenseId }

    @Test fun aPaymentAddedOrWaitingAgainIsOneRowWhicheverListAnswersFirst() = runTest {
        val vm = whatWeRead()
        val withPriya = listOf(PRIYA, SteppedLists.ADDED_TICK_ID, SteppedLists.WAITING_TICK_ID)
        lists.waitingAnswers(priya(ExpenseStatus.DETECTED))
        assertEquals(withPriya, vm.drawn())

        // Added from its card, and the added list answers first: the waiting list still has it.
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertEquals(withPriya, vm.drawn())
        lists.waitingAnswers()
        assertEquals(withPriya, vm.drawn())

        // Undo, and the waiting list answers first: the added list still has it.
        lists.waitingAnswers(priya(ExpenseStatus.DETECTED))
        assertEquals(withPriya, vm.drawn())
        lists.addedAnswers()
        assertEquals(withPriya, vm.drawn())

        // Added again, and the list it left answers first: in neither for that moment.
        lists.waitingAnswers()
        assertEquals(withPriya.drop(1), vm.drawn())
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertEquals(withPriya, vm.drawn())

        // Undo, and the list it left answers first.
        lists.addedAnswers()
        assertEquals(withPriya.drop(1), vm.drawn())
        lists.waitingAnswers(priya(ExpenseStatus.DETECTED))
        assertEquals(withPriya, vm.drawn())

        assertTrue(seen.size >= 9)
        seen.forEach { state ->
            val ids = state.latestUsed.map { it.expenseId }
            assertEquals("a message is listed twice", ids.distinct(), ids)
        }
    }

    private companion object {
        const val PRIYA = 2L
    }
}
