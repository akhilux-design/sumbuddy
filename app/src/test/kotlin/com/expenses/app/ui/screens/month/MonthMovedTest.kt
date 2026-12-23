package com.expenses.app.ui.screens.month

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemRow
import com.expenses.app.ui.screens.activity.toActivityItem
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Money moved to another currency in rupees (1.0.0 part G5, build/keep/v1.0.0/spec-G.md b9, design G 226): Your month
 * lists the month's moved payments as one line "Moved to other currencies" under "Not counted in spending", whole and
 * never in the total, and the note says why; each moved payment is a row "Moved to US dollars", "Not spending", with
 * the coins icon.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class MonthMovedTest {
    @get:Rule
    val compose = createComposeRule()

    private val db = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val november = YearMonth.of(2026, 11)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** The database closes only once the ViewModel's reads have ended: one cut off by it failed the next test. */
    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        db.close()
    }

    @Test fun movedPaymentsAreOneLineNotCountedAndListedInTheirDays() = runTest {
        db.expenses.addManual(100_000, "Swiggy", Category.FOOD, occurredAt = nov(12))
        val forex = db.expenses.addManual(4_000_000, "BookMyForex", Category.OTHER, occurredAt = nov(14, 11))
        val vm = viewModels.keep { MonthViewModel(SavedStateHandle(), november, db.expenses, TestClock, trackingStart = flowOf(null)) }
        backgroundScope.launch { vm.state.collect {} }
        val before = vm.state.first { it != null && it.spentMinor == 4_100_000L }!!
        assertNull(before.moved)

        assertEquals(ExpenseStatus.ADDED, db.expenses.markMoved(forex, "USD"))

        // The month's added rows, its set-aside rows, its total and its categories are read apart: wait until each has the
        // move, whichever comes last.
        val after = vm.state.first { state ->
            state?.moved != null && state.spentMinor == 100_000L && state.categories.none { it.category == Category.OTHER } &&
                state.days.flatMap { day -> day.items }.count { row -> row.title == "BookMyForex" } == 1
        }!!
        assertEquals(MonthLent(count = 1, totalMinor = 4_000_000), after.moved)
        assertNull(after.lent)
        assertNull(after.paidBack)
        assertEquals(100_000L, after.spentMinor)
        assertEquals(listOf(Category.FOOD), after.categories.map { it.category })
        val row = after.days.flatMap { it.items }.single { it.title == "BookMyForex" }
        assertEquals(ActivityItemDetail.Moved("USD"), row.detail)
        assertEquals(AppIcon.Coins, row.icon)
        assertEquals(4_000_000L, row.amountPaise)
    }

    @Test fun theMovedLineAndTheNoteNameEachReason226() {
        val state = MonthSamples.default.copy(
            notCounted = listOf(MonthCategory(Category.CARD_BILL, count = 1, totalMinor = 2_430_000, percent = 0)),
            lent = MonthLent(count = 2, totalMinor = 750_000),
            paidBack = MonthLent(count = 2, totalMinor = 450_000),
            moved = MonthLent(count = 1, totalMinor = 4_000_000),
        )
        compose.setContent { AppTheme(dark = false) { MonthScreen(state = state, onEvent = {}) } }
        compose.onNodeWithText("Moved to other currencies", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹40,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "Left out of the month's total: a card bill is already counted, lent money comes back, paying back a loan " +
                "is not spending, and money moved to another currency is spent there.",
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test fun movedAloneSaysOnlyWhyMovedMoneyIsLeftOut() {
        val state = MonthSamples.default.copy(notCounted = emptyList(), moved = MonthLent(count = 1, totalMinor = 4_000_000))
        compose.setContent { AppTheme(dark = false) { MonthScreen(state = state, onEvent = {}) } }
        compose.onNodeWithText("NOT COUNTED IN SPENDING", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "Left out of the month's total: money moved to another currency is spent there.",
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test fun aMovedPaymentReadsMovedToUsDollarsAndNotSpending() {
        val moved = ExpenseWithAccount(
            expense = Expense(
                id = 9, amountMinor = 4_000_000, direction = Direction.DEBIT, counterparty = "BookMyForex",
                category = Category.OTHER, occurredAt = nov(14, 11), source = ExpenseSource.SMS, status = ExpenseStatus.MOVED,
                paidWith = PaidWith.BANK_TRANSFER, myShareMinor = 4_000_000, movedTo = "USD",
            ),
            account = null,
        )
        val item = moved.toActivityItem(openCurrency = Expense.INR)
        assertNotNull(item.detail as? ActivityItemDetail.Moved)
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Moved to US dollars", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not spending", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹40,000", useUnmergedTree = true).assertExists()
    }
}
