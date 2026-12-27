package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.ReviewItem
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.screens.family.ClearedViewModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Two quick taps on Skip, on Save or on a folded message in Needs review: another message opens in the same place at once,
 * and there is no Undo, so the second tap must not take a message nobody has read. Made-up messages only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class NeedsReviewDoubleTapTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun NeedsReviewViewModel.does(event: NeedsReviewEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun NeedsReviewViewModel.openMessage(after: Set<Long> = emptySet()): Long =
        (state.first { (it as? NeedsReviewUiState.Shown)?.form?.itemId?.let { id -> id !in after } == true } as NeedsReviewUiState.Shown).form!!.itemId

    /** Lets the database do what a tap started, in real time. */
    private suspend fun settle() = withContext(Dispatchers.Default) { delay(300) }

    /** Needs review over [count] messages of different amounts, a day apart. */
    private suspend fun TestScope.needsReview(count: Int): NeedsReviewViewModel {
        repeat(count) { n ->
            test.reviews.add(
                ReviewItem(smsId = 7L + n, sender = "VM-TESTBK", body = "Rs ${100 + n}.00 used at TEST STORE $n", receivedAt = nov(11 + n), hint = null),
            )
        }
        val vm = viewModels.keep {
            NeedsReviewViewModel(test.reviews, test.expenses, RoomTransactionRunner(test.db), test.clock, SavedStateHandle())
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun waiting(): Int = test.reviews.observeOpen().first().size

    private suspend fun stored(): Int = test.expenses.observeLatest(10).first().size

    @Test fun aDoubleTapOnSkipLeavesOutOneMessage() = runTest {
        val vm = needsReview(4)
        val first = vm.openMessage()

        vm.does(NeedsReviewEvent.Skip)
        val second = vm.openMessage(after = setOf(first))
        vm.does(NeedsReviewEvent.Skip) // the second tap of a double tap, on the message that just opened
        settle()

        assertEquals(3, waiting())
        assertEquals(second, vm.openMessage())

        // Once it has been on screen for a moment, Skip takes it.
        vm.does(NeedsReviewEvent.Skip)
        vm.openMessage(after = setOf(first, second))
        assertEquals(2, test.reviews.observeOpen().first { it.size < 3 }.size)
    }

    /** The next message's amount is filled in from its text, so a second Save would store it as it is. */
    @Test fun aDoubleTapOnSaveAddsOneMessage() = runTest {
        val vm = needsReview(3)
        val first = vm.openMessage()

        vm.does(NeedsReviewEvent.Save)
        val second = vm.openMessage(after = setOf(first))
        vm.does(NeedsReviewEvent.Save) // the second tap of a double tap, on the message that just opened
        settle()

        assertEquals(2, waiting())
        assertEquals(1, stored())
        assertEquals(second, vm.openMessage())

        // Once it has been on screen for a moment, Save takes it.
        vm.does(NeedsReviewEvent.Save)
        vm.openMessage(after = setOf(first, second))
        assertEquals(1, waiting())
        assertEquals(2, stored())
    }

    /** The two buttons are beside each other: a tap on one never takes the message the other has just opened. */
    @Test fun aTapOnTheOtherButtonTakesNothingEither() = runTest {
        val vm = needsReview(4)
        val first = vm.openMessage()

        vm.does(NeedsReviewEvent.Save)
        val second = vm.openMessage(after = setOf(first))
        vm.does(NeedsReviewEvent.Skip)
        settle()
        assertEquals(3, waiting())
        assertEquals(second, vm.openMessage())

        vm.does(NeedsReviewEvent.Skip)
        val third = vm.openMessage(after = setOf(first, second))
        vm.does(NeedsReviewEvent.Save)
        settle()
        assertEquals(2, waiting())
        assertEquals(1, stored())
        assertEquals(third, vm.openMessage())
    }

    /** A tap on a folded message opens it under the finger: the left half of what opens is Save, the right half Skip. */
    @Test fun aDoubleTapOnAFoldedMessageOnlyOpensIt() = runTest {
        val vm = needsReview(3)
        val first = vm.openMessage()
        val other = (vm.state.value as NeedsReviewUiState.Shown).items.first { it.id != first }.id

        vm.does(NeedsReviewEvent.Open(other))
        assertEquals(other, vm.openMessage(after = setOf(first)))
        vm.does(NeedsReviewEvent.Skip)
        vm.does(NeedsReviewEvent.Save)
        settle()
        assertEquals(3, waiting())
        assertEquals(0, stored())
        assertEquals(other, vm.openMessage())

        // Once it has been on screen for a moment, Save takes it.
        vm.does(NeedsReviewEvent.Save)
        vm.openMessage(after = setOf(other))
        assertEquals(2, waiting())
        assertEquals(1, stored())
    }
}
