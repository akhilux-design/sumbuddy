package com.expenses.app.ui.screens.month

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Month view and paying back money borrowed (1.0.0 part E2, spec-E.md E 127; step S12): the month's
 * payments that paid back make one "Paid back" line under "Not counted in spending", whole (a rest left out included),
 * are listed in their days, and the month's total does not move; the caption under the lines names each kind there.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MonthPaidBackTest {
    private val db = TestDatabase()
    private val november = YearMonth.of(2026, 11)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** The database first: its last reads go on into Main, which must not be taken back meanwhile. */
    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test fun paidBackPaymentsAreOneLineNotCountedAndListedInTheirDays() = runTest {
        db.expenses.addManual(100_000, "Swiggy", Category.FOOD, occurredAt = nov(12))
        val toSneha = db.expenses.addManual(300_000, "Sneha Rao", Category.OTHER, occurredAt = nov(16, 9, 12))
        val toRahul = db.expenses.addManual(150_000, "Rahul Menon", Category.OTHER, occurredAt = nov(12, 18))
        val sneha = db.loans.addLoan(PersonChoice.Typed("Sneha Rao"), 300_000, LocalDate.of(2026, 11, 2), null, LoanDirection.BORROWED)!!
        val rahul = db.loans.addLoan(PersonChoice.Typed("Rahul Menon"), 100_000, LocalDate.of(2026, 11, 3), null, LoanDirection.BORROWED)!!
        val vm = MonthViewModel(
            SavedStateHandle(), november, db.expenses, TestClock, trackingStart = flowOf(null), lendLabels = db.loans.observePaymentLabels(),
        )
        // Every state the screen is given on the way, to check none lists a payment twice (questions.md CL-9).
        val seen = CopyOnWriteArrayList<MonthUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { state -> state?.let(seen::add) } }
        val before = vm.state.first { it != null && it.spentMinor == 550_000L && it.days.sumOf { day -> day.items.size } == 3 }!!
        assertEquals(550_000L, before.spentMinor)
        assertNull(before.paidBack)

        db.loans.repayFromDebit(toSneha, sneha, null)
        // ₹1,500 to Rahul gives back his ₹1,000; the other ₹500 is left out, and the line still counts the payment whole.
        db.loans.repayFromDebit(toRahul, rahul, ExtraAnswer.LEAVE_OUT)

        // The total, the categories, the rows and the lenders' names are read apart: wait until each has both payments.
        // How many rows the days list is not waited for: it must be right in every state.
        val after = vm.state.first { state ->
            state?.paidBack?.count == 2 && state.spentMinor == 100_000L && state.categories.size == 1 &&
                state.days.flatMap { day -> day.items }.count { row -> row.detail is ActivityItemDetail.GaveBack } == 2
        }!!
        assertEquals(MonthLent(count = 2, totalMinor = 450_000), after.paidBack)
        assertNull(after.lent)
        assertEquals(100_000L, after.spentMinor)
        assertEquals(listOf(Category.FOOD), after.categories.map { it.category })
        assertEquals(3, after.days.sumOf { it.items.size })
        // On the way a payment is in the added list or in the set-aside list, never in both: no row is there twice.
        seen.forEach { state ->
            val rows = state.days.flatMap { it.items }
            assertEquals("a payment is listed twice", rows.map { it.id }.distinct(), rows.map { it.id })
        }
    }

    @Test fun theCaptionNamesEachKindLeftOut() {
        // E 127: card bill, lent and paid back; each pair; paid back alone. Without paying back, 0.3.3 and 0.4.0's.
        assertEquals(R.string.lend_month_note_all, notCountedNote(cardBills = true, lent = true, paidBack = true))
        assertEquals(R.string.lend_month_note_lent_paid_back, notCountedNote(cardBills = false, lent = true, paidBack = true))
        assertEquals(R.string.lend_month_note_card_bill_paid_back, notCountedNote(cardBills = true, lent = false, paidBack = true))
        assertEquals(R.string.lend_month_note_paid_back, notCountedNote(cardBills = false, lent = false, paidBack = true))
        assertEquals(R.string.lend_month_note_both, notCountedNote(cardBills = true, lent = true, paidBack = false))
        assertEquals(R.string.lend_month_note_lent, notCountedNote(cardBills = false, lent = true, paidBack = false))
        assertEquals(R.string.month_not_counted_note, notCountedNote(cardBills = true, lent = false, paidBack = false))
    }
}
