package com.expenses.app.ui.screens.review

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.lend.LendRepository
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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
 * 1.0.0 part G on Review payments: the Add all sheet sums only the open currency, as All sorted and the month do (with
 * rupees open, a payment in a currency not added yet waits on the stack too: added, listed, never counted, spec-G.md
 * b1); and the frame drawn before the stack is read knows the open currency at once, so its Tag never pops in (G 215).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewCurrencyTest {
    private val test = TestDatabase()
    private val repo = test.expenses
    private val viewModels = ClearedViewModels()
    private val folder: File = Files.createTempDirectory("review-currency").toFile()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    private fun TestScope.viewModel(
        openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
        initialCurrency: String = Expense.INR,
        loans: LendRepository? = null,
    ): ReviewPaymentsViewModel {
        val store = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })
        return viewModels.keep {
            ReviewPaymentsViewModel(
                repo, test.clock, store, backgroundScope, openCurrency = openCurrency, initialCurrency = initialCurrency,
                loans = loans,
            )
        }
    }

    private fun debit(amountMinor: Long, currency: String, category: Category, payee: String, at: Instant) = Expense(
        amountMinor = amountMinor,
        currency = currency,
        direction = Direction.DEBIT,
        counterparty = payee,
        category = category,
        occurredAt = at,
        source = ExpenseSource.SMS,
        status = ExpenseStatus.DETECTED,
        paidWith = PaidWith.CARD,
        smsReceivedAt = at,
    )

    private suspend fun ReviewPaymentsViewModel.awaitAddAll(): AddAllSummary =
        (state.first { (it as? ReviewPaymentsUiState.Reviewing)?.addAll != null } as ReviewPaymentsUiState.Reviewing).addAll!!

    @Test fun addAllWithRupeesOpenSumsOnlyTheRupees() = runTest {
        repo.insert(debit(18_000, Expense.INR, Category.FOOD, "Swiggy", nov(9)))
        repo.insert(debit(1_250, "USD", Category.SHOPPING, "AMAZON", nov(10)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.state.first { it is ReviewPaymentsUiState.Reviewing }

        vm.onEvent(ReviewPaymentsEvent.OpenAddAll)
        val sheet = vm.awaitAddAll()
        // Both are added; only the rupee one is in the Total and the lines, and the sheet says the other is not counted.
        assertEquals(2, sheet.count)
        assertEquals(18_000L, sheet.totalMinor)
        assertEquals(listOf(Category.FOOD to 18_000L), sheet.byCategory.map { it.category to it.totalMinor })
        assertEquals(1, sheet.byCategory.single().count)
        assertEquals(1, sheet.otherCurrencyCount)

        // All sorted then says the same figure.
        vm.onEvent(ReviewPaymentsEvent.ConfirmAddAll)
        val sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(2, sorted.addedCount)
        assertEquals(sheet.totalMinor, sorted.addedMinor)
    }

    @Test fun withOnlyTheOpenCurrencyNothingIsLeftOut() = runTest {
        repo.insert(debit(18_000, Expense.INR, Category.FOOD, "Swiggy", nov(9)))
        repo.insert(debit(30_000, Expense.INR, Category.FOOD, "Zomato", nov(10)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.state.first { it is ReviewPaymentsUiState.Reviewing }
        vm.onEvent(ReviewPaymentsEvent.OpenAddAll)
        val sheet = vm.awaitAddAll()
        assertEquals(48_000L, sheet.totalMinor)
        assertEquals(0, sheet.otherCurrencyCount)
    }

    @Test fun theLoadingFrameKnowsTheOpenCurrencyBeforeTheSettingsAreRead() = runTest {
        // Settings not read yet: the currency is the one the app's root already knew, never rupees by default.
        val settings = MutableSharedFlow<OpenCurrency>()
        val dollars = OpenCurrency("USD", setOf(Expense.INR, "USD"))
        val vm = viewModel(openCurrency = settings, initialCurrency = "USD")
        backgroundScope.launch { vm.currency.collect {} }
        assertEquals(ReviewPaymentsUiState.Loading, vm.state.value)
        assertEquals("USD", vm.currency.value)
        settings.subscriptionCount.first { it > 0 }
        settings.emit(dollars)
        assertEquals("USD", vm.currency.value)
        settings.emit(OpenCurrency.Rupees)
        assertEquals(Expense.INR, vm.currency.value)
    }

    /**
     * 1.0.0 part G5 (questions.md CL-2, CL-7): a waiting dollar card offers Lent while dollars are added, as Home's card
     * does; read while dollars are not added it waits with the rupees and cannot be lent.
     */
    @Test fun aDollarCardCanBeLentWhileDollarsAreAdded() = runTest {
        repo.insert(debit(1_299, "USD", Category.FUN, "Netflix", nov(9)))
        val dollars = OpenCurrency("USD", setOf(Expense.INR, "USD"))
        val added = viewModel(openCurrency = flowOf(dollars), initialCurrency = "USD", loans = test.loans)
        backgroundScope.launch { added.state.collect {} }
        assertTrue((added.state.first { it is ReviewPaymentsUiState.Reviewing } as ReviewPaymentsUiState.Reviewing).card.lendable)
    }

    @Test fun aDollarCardReadWhileDollarsAreNotAddedCannotBeLent() = runTest {
        repo.insert(debit(1_299, "USD", Category.FUN, "Netflix", nov(9)))
        val notAdded = viewModel(loans = test.loans)
        backgroundScope.launch { notAdded.state.collect {} }
        val card = (notAdded.state.first { it is ReviewPaymentsUiState.Reviewing } as ReviewPaymentsUiState.Reviewing).card
        assertEquals("USD", card.currency)
        assertFalse(card.lendable)
    }
}
