package com.expenses.app.data.repository

import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Two reads of `expenses` joined for a screen (questions.md CL-9): each query answers on its own, so a payment that
 * moves from one list to the other is in both for a moment. [listedOnce] keeps it in the list read last, in both
 * directions and whichever list answers first, and never lists a payment twice.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListedOnceTest {
    private val added = MutableSharedFlow<List<ExpenseWithAccount>>(replay = 1)
    private val setAside = MutableSharedFlow<List<ExpenseWithAccount>>(replay = 1)
    private val seen = mutableListOf<ListedOnce>()

    private val swiggy = listedPayment(1, ExpenseStatus.ADDED, "Swiggy", 100_000, nov(12))

    private fun priya(status: ExpenseStatus) = listedPayment(2, status, "Priya Nair", 250_000, nov(16, 9, 12))

    /** Reads both lists from now on; [seen] gets every value. */
    private fun TestScope.join() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { listedOnce(added, setAside).toList(seen) }
    }

    private suspend fun TestScope.addedAnswers(vararg rows: ExpenseWithAccount) {
        added.emit(rows.toList())
        runCurrent()
    }

    private suspend fun TestScope.setAsideAnswers(vararg rows: ExpenseWithAccount) {
        setAside.emit(rows.toList())
        runCurrent()
    }

    @Test fun theFirstValueComesOnceBothListsWereRead() = runTest {
        join()
        addedAnswers(swiggy)
        assertTrue(seen.isEmpty())
        setAsideAnswers()
        assertEquals(listOf(ListedOnce(listOf(swiggy), emptyList())), seen)
    }

    @Test fun aPaymentJustLentIsTheLentOneWhenTheSetAsideListAnswersFirst() = runTest {
        join()
        addedAnswers(swiggy, priya(ExpenseStatus.ADDED))
        setAsideAnswers()

        // The added list still holds it as it was: the set-aside list is the newer one.
        setAsideAnswers(priya(ExpenseStatus.LENT))
        assertEquals(ListedOnce(listOf(swiggy), listOf(priya(ExpenseStatus.LENT))), seen.last())

        addedAnswers(swiggy)
        assertEquals(ListedOnce(listOf(swiggy), listOf(priya(ExpenseStatus.LENT))), seen.last())
    }

    @Test fun aPaymentJustLentIsInNeitherForAMomentWhenTheAddedListAnswersFirst() = runTest {
        join()
        addedAnswers(swiggy, priya(ExpenseStatus.ADDED))
        setAsideAnswers()

        addedAnswers(swiggy)
        assertEquals(ListedOnce(listOf(swiggy), emptyList()), seen.last())

        setAsideAnswers(priya(ExpenseStatus.LENT))
        assertEquals(ListedOnce(listOf(swiggy), listOf(priya(ExpenseStatus.LENT))), seen.last())
    }

    @Test fun aPaymentPutBackIsTheAddedOneWhenTheAddedListAnswersFirst() = runTest {
        join()
        addedAnswers(swiggy)
        setAsideAnswers(priya(ExpenseStatus.LENT))

        // "Not lent": the set-aside list still holds it as lent; the added list is the newer one.
        addedAnswers(swiggy, priya(ExpenseStatus.ADDED))
        assertEquals(ListedOnce(listOf(swiggy, priya(ExpenseStatus.ADDED)), emptyList()), seen.last())

        setAsideAnswers()
        assertEquals(ListedOnce(listOf(swiggy, priya(ExpenseStatus.ADDED)), emptyList()), seen.last())
    }

    @Test fun aPaymentPutBackIsInNeitherForAMomentWhenTheSetAsideListAnswersFirst() = runTest {
        join()
        addedAnswers(swiggy)
        setAsideAnswers(priya(ExpenseStatus.LENT))

        setAsideAnswers()
        assertEquals(ListedOnce(listOf(swiggy), emptyList()), seen.last())

        addedAnswers(swiggy, priya(ExpenseStatus.ADDED))
        assertEquals(ListedOnce(listOf(swiggy, priya(ExpenseStatus.ADDED)), emptyList()), seen.last())
    }

    @Test fun noValueListsAPaymentTwiceThroughEveryMoveAndOrder() = runTest {
        join()
        addedAnswers(swiggy, priya(ExpenseStatus.ADDED))
        setAsideAnswers()
        // Lent, paid back and moved, each undone, with the lists answering in both orders, and two moves before the
        // other list answers at all.
        for (status in listOf(ExpenseStatus.LENT, ExpenseStatus.GAVE_BACK, ExpenseStatus.MOVED)) {
            setAsideAnswers(priya(status))
            addedAnswers(swiggy)
            addedAnswers(swiggy, priya(ExpenseStatus.ADDED))
            setAsideAnswers()
            addedAnswers(swiggy)
            setAsideAnswers(priya(status))
            setAsideAnswers()
            addedAnswers(swiggy, priya(ExpenseStatus.ADDED))
            setAsideAnswers(priya(status))
            setAsideAnswers()
            setAsideAnswers(priya(status))
            addedAnswers(swiggy)
            addedAnswers(swiggy, priya(ExpenseStatus.ADDED))
            setAsideAnswers()
        }
        assertEquals(1 + 3 * 14, seen.size)
        seen.forEach { value ->
            val ids = value.all.map { it.expense.id }
            assertEquals("listed twice in $ids", ids.distinct(), ids)
        }
        assertEquals(ListedOnce(listOf(swiggy, priya(ExpenseStatus.ADDED)), emptyList()), seen.last())
    }

    @Test fun listsThatShareNoPaymentAreHandedOnAsTheyAre() = runTest {
        join()
        val one = listOf(swiggy)
        val two = listOf(priya(ExpenseStatus.LENT))
        added.emit(one)
        setAside.emit(two)
        runCurrent()
        assertSame(one, seen.last().first)
        assertSame(two, seen.last().second)
        assertEquals(listOf(swiggy, priya(ExpenseStatus.LENT)), seen.last().all)
    }
}
