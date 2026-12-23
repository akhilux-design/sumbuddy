package com.expenses.app.ui.screens.activity

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.ReviewItem
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Activity and the open currency (1.0.0 part G5, S17; build/keep/v1.0.0/spec-G.md b7): in another currency than rupees
 * the chips are All, Me, Income (part I, S24) and Ignored and the open Needs review messages are not listed (G 206: both are about rupee SMS
 * and Family and splits, rupees only); in rupees a payment in a currency that is not added stays in the list, not
 * counted (G 222). Today is Monday 16 Nov 2026 (TestClock).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ActivityOtherCurrencyTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val reviews = ReviewRepository(env.db.reviewDao())
    private val open = MutableStateFlow(OpenCurrency.Rupees)
    private var nextSms = 500L

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    private fun activityTest(body: suspend TestScope.() -> Unit): TestResult = runTest {
        try {
            body()
        } finally {
            viewModels.clearInTest()
        }
    }

    private fun TestScope.viewModel(): ActivityViewModel {
        val vm = viewModels.keep {
            ActivityViewModel(
                expenses = env.expenses,
                reviews = reviews,
                clock = env.clock,
                compute = StandardTestDispatcher(testScheduler),
                openCurrency = open,
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        return vm
    }

    private suspend fun added(currency: String, amountMinor: Long, payee: String): Long = env.expenses.insert(
        Expense(
            amountMinor = amountMinor, currency = currency, direction = Direction.DEBIT, counterparty = payee,
            category = Category.FUN, occurredAt = nov(16, 9), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED,
            paidWith = PaidWith.CARD, smsId = nextSms++, smsReceivedAt = nov(16, 9), smsSender = "VM-ICICIB",
            originalMessage = "Spent",
        ),
    )

    private fun ActivityUiState.rows(): List<ActivityItem> = (content as? ActivityContent.Days)?.days?.flatMap { it.items }.orEmpty()

    /** G 206: dollars open: All, Me, Income and Ignored; no Needs review row; a Splits chip chosen in rupees falls back to All. */
    @Test fun inDollarsTheChipsAreAllMeIncomeIgnoredAndNeedsReviewIsNotListed() = activityTest {
        added("USD", 1_549, "Netflix")
        reviews.add(ReviewItem(smsId = 1, sender = "VM-HDFCBK", body = "debited", receivedAt = nov(16, 8), hint = "amount"))
        val vm = viewModel()
        assertTrue(vm.state.first { s -> s?.rows()?.any { it.detail == ActivityItemDetail.NeedsReview } == true }!!.filters.contains(ActivityFilter.Splits))
        vm.onEvent(ActivityEvent.FilterSelected(ActivityFilter.Splits))
        runCurrent()

        open.value = OpenCurrency("USD", setOf(Expense.INR, "USD"))
        runCurrent()
        val dollars = vm.state.first { it?.currency == "USD" && it.rows().isNotEmpty() }!!
        assertEquals(listOf(ActivityFilter.All, ActivityFilter.Me, ActivityFilter.Income, ActivityFilter.Ignored), dollars.filters)
        assertFalse(dollars.showsFromSplits)
        assertEquals(ActivityFilter.All, (dollars.content as ActivityContent.Days).selectedFilter)
        assertEquals(listOf("Netflix"), dollars.rows().map { it.title })
        assertFalse(dollars.rows().any { it.detail == ActivityItemDetail.NeedsReview })
    }

    /** G 222: rupees open, a dollar payment read while dollars are not added: listed, "Not counted", not in the month. */
    @Test fun aPaymentInACurrencyNotAddedIsListedNotCountedInRupees() = activityTest {
        added(Expense.INR, 45_000, "Swiggy")
        val netflix = added("USD", 1_549, "Netflix")
        val vm = viewModel()
        val state = vm.state.first { it?.rows()?.size == 2 }!!
        val row = state.rows().single { it.id == ActivityItemId.Expense(netflix) }
        assertTrue(row.detail is ActivityItemDetail.InAnotherCurrency)
        assertEquals("USD", row.currency)
        assertEquals(45_000L, state.spentPaise)
        // The rupee row is unchanged.
        assertTrue(state.rows().single { it.title == "Swiggy" }.detail is ActivityItemDetail.Personal)
    }
}
