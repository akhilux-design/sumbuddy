package com.expenses.app.ui.screens.month

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import java.time.YearMonth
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
 * Month view and lending (design/spec/screens/02-everyday 275): the month's lent payments make one "Lent" line under
 * "Not counted in spending" and are listed in their days, and the month's total does not move.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MonthLentTest {
    private val db = TestDatabase()
    private val november = YearMonth.of(2026, 11)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    @Test fun lentPaymentsAreOneLineNotCountedAndListedInTheirDays() = runTest {
        db.expenses.addManual(100_000, "Swiggy", Category.FOOD, occurredAt = nov(12))
        val toPriya = db.expenses.addManual(250_000, "Priya Nair", Category.OTHER, occurredAt = nov(16, 9, 12))
        val toRahul = db.expenses.addManual(500_000, "Rahul Menon", Category.OTHER, occurredAt = nov(12, 18))
        val vm = MonthViewModel(
            SavedStateHandle(), november, db.expenses, TestClock, trackingStart = flowOf(null), lendLabels = db.loans.observePaymentLabels(),
        )
        backgroundScope.launch { vm.state.collect {} }
        val before = vm.state.first { it != null && it.spentMinor > 0 }!!
        assertEquals(850_000L, before.spentMinor)
        assertNull(before.lent)

        db.loans.lendPayment(toPriya, PersonChoice.Typed("Priya"), null)
        db.loans.lendPayment(toRahul, PersonChoice.Typed("Rahul"), null)

        val after = vm.state.first { it?.lent?.count == 2 && it.days.flatMap { day -> day.items }.count { row -> (row.detail as? ActivityItemDetail.Lent)?.friend != null } == 2 }!!
        assertEquals(MonthLent(count = 2, totalMinor = 750_000), after.lent)
        assertEquals(100_000L, after.spentMinor)
        assertEquals(listOf(Category.FOOD), after.categories.map { it.category })
        assertEquals(1, after.count)
        assertEquals(3, after.days.sumOf { it.items.size })
    }
}
