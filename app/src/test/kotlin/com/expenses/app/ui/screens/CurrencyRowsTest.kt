package com.expenses.app.ui.screens

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.ui.screens.activity.ActivityContent
import com.expenses.app.ui.screens.activity.ActivityViewModel
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.review.ReviewPaymentsUiState
import com.expenses.app.ui.screens.review.ReviewPaymentsViewModel
import com.expenses.app.ui.screens.you.WhatWeReadViewModel
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 (build/keep/v1.0.0/spec-G.md decision 14): every row knows its own currency, so it is written with its own mark
 * ("$54.10", never "₹54.10"), and every screen knows the open one, for its totals and its Tag: Activity, Review
 * payments and What we've read.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CurrencyRowsTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val folder: File = Files.createTempDirectory("currency-rows").toFile()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    private suspend fun payment(amountMinor: Long, currency: String, status: ExpenseStatus, payee: String, minutesAgo: Long): Long {
        val at = Instant.parse("2026-11-16T06:00:00Z").minusSeconds(minutesAgo * 60)
        return test.expenses.insert(
            Expense(
                amountMinor = amountMinor,
                currency = currency,
                direction = Direction.DEBIT,
                counterparty = payee,
                category = Category.GROCERIES,
                occurredAt = at,
                source = ExpenseSource.SMS,
                status = status,
                paidWith = PaidWith.CARD,
                smsReceivedAt = at,
                originalMessage = "$currency $amountMinor spent on card XX4521 at $payee",
            ),
        )
    }

    @Test fun activityInDollarsCarriesTheOpenCurrencyAndEachRowsOwn() = runTest {
        payment(5_410, "USD", ExpenseStatus.ADDED, "Whole Foods", minutesAgo = 10)
        payment(45_000, Expense.INR, ExpenseStatus.ADDED, "Swiggy", minutesAgo = 20)
        val dollars = OpenCurrency("USD", setOf(Expense.INR, "USD"))
        val vm = viewModels.keep {
            ActivityViewModel(test.expenses, ReviewRepository(test.db.reviewDao()), test.clock, openCurrency = flowOf(dollars))
        }
        backgroundScope.launch { vm.state.collect {} }
        val state = vm.state.first { it?.content is ActivityContent.Days }!!
        assertEquals("USD", state.currency)
        assertEquals(5_410L, state.spentPaise)
        val rows = (state.content as ActivityContent.Days).days.flatMap { it.items }
        assertEquals("USD", rows.single { it.amountPaise == 5_410L }.currency)
        assertTrue(rows.all { it.currency == "USD" })
    }

    @Test fun reviewPaymentsShowsTheCardInItsOwnCurrency() = runTest {
        payment(4_500, "JPY", ExpenseStatus.DETECTED, "Lawson", minutesAgo = 10)
        val yen = OpenCurrency("JPY", setOf(Expense.INR, "JPY"))
        val store = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })
        val vm = viewModels.keep { ReviewPaymentsViewModel(test.expenses, test.clock, store, backgroundScope, openCurrency = flowOf(yen)) }
        backgroundScope.launch { vm.state.collect {} }
        val reviewing = vm.state.first { it is ReviewPaymentsUiState.Reviewing } as ReviewPaymentsUiState.Reviewing
        assertEquals("JPY", reviewing.currency)
        assertEquals(4_500L, reviewing.card.amountMinor)
        assertEquals("JPY", reviewing.card.currency)
    }

    @Test fun whatWeReadListsEveryCurrencyWithItsOwn() = runTest {
        payment(5_410, "USD", ExpenseStatus.ADDED, "Whole Foods", minutesAgo = 10)
        payment(4_500, "JPY", ExpenseStatus.DETECTED, "Lawson", minutesAgo = 20)
        payment(45_000, Expense.INR, ExpenseStatus.ADDED, "Swiggy", minutesAgo = 30)
        val vm = viewModels.keep { WhatWeReadViewModel(test.expenses, test.readSms, test.clock) }
        backgroundScope.launch { vm.state.collect {} }
        val used = vm.state.first { (it?.latestUsed?.size ?: 0) == 3 }!!.latestUsed
        assertEquals(listOf(5_410L to "USD", 4_500L to "JPY", 45_000L to Expense.INR), used.map { it.amountMinor to it.currency })
        assertTrue(used.none { it.currency.isBlank() })
    }
}
