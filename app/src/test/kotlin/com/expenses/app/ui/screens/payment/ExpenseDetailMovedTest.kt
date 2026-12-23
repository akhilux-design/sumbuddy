package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.lend.LendRepository
import com.expenses.app.ui.screens.currency.KeepApartAsk
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (S18; build/keep/v1.0.0/spec-G.md b9, b10, R7; design/spec/v1.0.0 G 220, G 221, G 224, G 225, G 227) on
 * Expense detail: "Moved to US dollars" on a rupee payment of the person's own when another currency is added, the
 * sheet with more, "Not moved"; a payment in a currency not added offers "Add US dollars" and cannot be lent until it is
 * (questions.md CL-7); one in an added currency can.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExpenseDetailMovedTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(
        env.db.lendDao(), env.expenses, env.transactions, env.clock,
        openCurrency = { added.map { OpenCurrency.of(Expense.INR, it) } },
    )
    private val accounts = AccountRepository(env.db.accountDao(), env.transactions, env.clock)
    private val viewModels = ClearedViewModels()
    private val added = MutableStateFlow(setOf(Expense.INR, "USD"))
    private val addedCodes = mutableListOf<String>()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    private fun TestScope.detail(expenseId: Long): ExpenseDetailViewModel {
        val vm = viewModels.keep {
            ExpenseDetailViewModel(
                expenseId, env.expenses, env.groups, env.clock, SavedStateHandle(),
                loans = loans,
                currencies = added,
                addCurrency = { code ->
                    addedCodes += code
                    added.value = added.value + code
                    true
                },
                fromPhoneIn = { if (it == "USD") 3 else 0 },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpenseDetailViewModel.shown(check: (ExpenseDetailUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpenseDetailUiState.Shown && check(it) } as ExpenseDetailUiState.Shown

    private suspend fun dollars(amountMinor: Long, status: ExpenseStatus = ExpenseStatus.ADDED, currency: String = "USD"): Long =
        env.expenses.insert(
            Expense(
                amountMinor = amountMinor, direction = Direction.DEBIT, counterparty = "Amazon", category = Category.SHOPPING,
                occurredAt = nov(10), source = ExpenseSource.SMS, status = status, paidWith = PaidWith.CARD, currency = currency,
            ),
        )

    @Test fun aRupeePaymentIsOfferedTheOtherCurrencyAndMovesAtOnce() = runTest {
        val payment = env.smsPayment(500_000, "Forex card", status = ExpenseStatus.ADDED)
        val vm = detail(payment)
        assertEquals(listOf("USD"), vm.shown { it.moveTo.isNotEmpty() }.moveTo)

        vm.onEvent(ExpenseDetailEvent.MoveTo)
        val moved = vm.shown { it.details.status == ExpenseStatus.MOVED }
        assertEquals("USD", moved.details.movedTo)
        assertTrue(moved.moveTo.isEmpty())
        assertFalse(moved.lendable)
        val row = env.expenses.get(payment)!!
        assertEquals("USD", row.movedTo)
        assertEquals(ExpenseStatus.ADDED, row.statusBeforeMove)

        // "Not moved" puts it back as it was.
        vm.onEvent(ExpenseDetailEvent.NotMoved)
        val back = vm.shown { it.details.status == ExpenseStatus.ADDED }
        assertNull(back.details.movedTo)
        assertEquals(listOf("USD"), back.moveTo)
    }

    @Test fun nothingIsOfferedInRupeesOnlyOrOnAPaymentThatCannotMove() = runTest {
        added.value = setOf(Expense.INR)
        assertTrue(detail(env.smsPayment(45_000, "Swiggy", status = ExpenseStatus.ADDED)).shown().moveTo.isEmpty())
        added.value = setOf(Expense.INR, "USD")
        // Money in, and a dollar payment, are never moved.
        val moneyIn = env.expenses.insert(
            Expense(
                amountMinor = 200_000, direction = Direction.CREDIT, counterparty = "Rahul Menon", category = Category.OTHER,
                occurredAt = nov(10), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI,
            ),
        )
        assertTrue(detail(moneyIn).shown().moveTo.isEmpty())
        assertTrue(detail(dollars(2_500)).shown().moveTo.isEmpty())
    }

    @Test fun withMoreCurrenciesTheSheetAsksWhich() = runTest {
        added.value = setOf(Expense.INR, "USD", "EUR")
        val payment = env.smsPayment(300_000, "Thomas Cook", status = ExpenseStatus.IGNORED)
        val vm = detail(payment)
        assertEquals(listOf("USD", "EUR"), vm.shown { it.moveTo.size == 2 }.moveTo)

        vm.onEvent(ExpenseDetailEvent.MoveTo)
        assertTrue(vm.shown { it.choosingMoveTo }.choosingMoveTo)
        assertEquals(ExpenseStatus.IGNORED, env.expenses.get(payment)!!.status)
        vm.onEvent(ExpenseDetailEvent.DismissMoveTo)
        assertFalse(vm.shown { !it.choosingMoveTo }.choosingMoveTo)

        vm.onEvent(ExpenseDetailEvent.MoveTo)
        // A currency the sheet does not offer is refused.
        vm.onEvent(ExpenseDetailEvent.MovedToChosen("GBP"))
        assertEquals(ExpenseStatus.IGNORED, env.expenses.get(payment)!!.status)
        vm.onEvent(ExpenseDetailEvent.MoveTo)
        vm.onEvent(ExpenseDetailEvent.MovedToChosen("EUR"))
        val moved = vm.shown { it.details.status == ExpenseStatus.MOVED }
        assertEquals("EUR", moved.details.movedTo)
        assertFalse(moved.choosingMoveTo)
        vm.onEvent(ExpenseDetailEvent.NotMoved)
        vm.shown { it.details.status == ExpenseStatus.IGNORED }
    }

    @Test fun aPaymentInACurrencyNotAddedOffersAddAndIsNotLent() = runTest {
        added.value = setOf(Expense.INR)
        val payment = dollars(2_500)
        val vm = detail(payment)
        val shown = vm.shown()
        assertEquals("USD", shown.notAddedCurrency)
        assertFalse(shown.lendable)

        // "Keep US dollars apart?" first, with the payments read from the phone that move.
        vm.onEvent(ExpenseDetailEvent.AddCurrency)
        assertEquals(KeepApartAsk("USD", 3), vm.shown { it.addingCurrency != null }.addingCurrency)
        vm.onEvent(ExpenseDetailEvent.DismissAddCurrency)
        assertNull(vm.shown { it.addingCurrency == null }.addingCurrency)
        assertTrue(addedCodes.isEmpty())

        vm.onEvent(ExpenseDetailEvent.AddCurrency)
        vm.onEvent(ExpenseDetailEvent.ConfirmAddCurrency)
        val counted = vm.shown { it.notAddedCurrency == null }
        assertEquals(listOf("USD"), addedCodes)
        assertNull(counted.addingCurrency)
        // Now in an added currency, it can be lent (CL-7).
        assertTrue(counted.lendable)
    }

    @Test fun aPaymentInAnAddedCurrencyCanBeLent() = runTest {
        val shown = detail(dollars(4_000)).shown()
        assertNull(shown.notAddedCurrency)
        assertTrue(shown.lendable)
    }

    /**
     * W9 review (BW9-7; spec-G.md b10, plan-1.0.md 2.4): money in, in a currency not added, says so and offers "Add US
     * dollars" in place of "Borrowed from a friend", as a payment does in place of "Lent to a friend" (G 221). Once added,
     * it can be marked as borrowed.
     */
    @Test fun moneyInInACurrencyNotAddedOffersAddThenCanBeBorrowed() = runTest {
        added.value = setOf(Expense.INR)
        val moneyIn = env.expenses.insert(
            Expense(
                amountMinor = 20_000, direction = Direction.CREDIT, counterparty = "Sam Lee", category = Category.OTHER,
                occurredAt = nov(10), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI, currency = "USD",
            ),
        )
        val vm = detail(moneyIn)
        val shown = vm.shown()
        assertEquals("USD", shown.notAddedCurrency)
        assertFalse(shown.borrowable)
        assertTrue(shown.borrowableOnceAdded)

        vm.onEvent(ExpenseDetailEvent.AddCurrency)
        assertEquals(KeepApartAsk("USD", 3), vm.shown { it.addingCurrency != null }.addingCurrency)
        vm.onEvent(ExpenseDetailEvent.ConfirmAddCurrency)
        val counted = vm.shown { it.notAddedCurrency == null && it.borrowable }
        assertEquals(listOf("USD"), addedCodes)
        assertTrue(counted.borrowable)
    }

    /**
     * Money in to a credit card or a wallet is a refund: adding its currency lists it but never offers "Borrowed from a
     * friend", so the page does not promise it (G 221c). The account says so, or how it was paid when no account is known.
     */
    @Test fun aRefundInACurrencyNotAddedIsNotPromisedAsBorrowed() = runTest {
        suspend fun refund(account: AccountType?, paidWith: PaidWith): Long {
            val accountId = account?.let { accounts.findOrCreate("Test Bank", it, it.ordinal.toString().repeat(4)).account.id }
            return env.expenses.insert(
                Expense(
                    amountMinor = 2_499, direction = Direction.CREDIT, counterparty = "Amazon", category = Category.SHOPPING,
                    occurredAt = nov(10), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = paidWith, currency = "USD",
                    accountId = accountId,
                ),
            )
        }
        for ((account, paidWith) in listOf(
            AccountType.CREDIT_CARD to PaidWith.OTHER,
            AccountType.WALLET to PaidWith.OTHER,
            null to PaidWith.CARD,
            null to PaidWith.WALLET,
        )) {
            added.value = setOf(Expense.INR)
            val vm = detail(refund(account, paidWith))
            val shown = vm.shown { it.notAddedCurrency == "USD" }
            assertFalse("$account $paidWith", shown.borrowableOnceAdded)

            // And it is true: with the currency added there is no "Borrowed from a friend".
            added.value = setOf(Expense.INR, "USD")
            assertFalse("$account $paidWith", vm.shown { it.notAddedCurrency == null }.borrowable)
        }
        added.value = setOf(Expense.INR)
        assertTrue(detail(refund(AccountType.BANK_ACCOUNT, PaidWith.UPI)).shown { it.notAddedCurrency == "USD" }.borrowableOnceAdded)
        // A payment is lent, never borrowed.
        assertFalse(detail(dollars(2_500)).shown { it.notAddedCurrency == "USD" }.borrowableOnceAdded)
    }

    /**
     * Money in that counts as income is never offered "Borrowed from a friend" (I 290), so a salary in dollars, with US
     * dollars removed since, is not promised it either. Into an account switched off it does not count as income, and can
     * be marked as borrowed once the currency is added.
     */
    @Test fun anIncomeInACurrencyNotAddedIsNotPromisedAsBorrowed() = runTest {
        suspend fun moneyIn(category: Category, tracked: Boolean = true): Long {
            val account = accounts.findOrCreate("Test Bank", AccountType.BANK_ACCOUNT, if (tracked) "1111" else "2222").account.id
            if (!tracked) accounts.setTracked(account, false)
            return env.expenses.insert(
                Expense(
                    amountMinor = 120_000, direction = Direction.CREDIT, counterparty = "Harbor Labs", category = category,
                    occurredAt = nov(10), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI, currency = "USD",
                    accountId = account,
                ),
            )
        }
        for (category in Category.income) {
            added.value = setOf(Expense.INR)
            val vm = detail(moneyIn(category))
            val shown = vm.shown { it.notAddedCurrency == "USD" }
            assertFalse("$category", shown.borrowableOnceAdded)
            assertNull("$category", shown.income)

            // And it is true: with the currency added it is an income, with no "Borrowed from a friend".
            added.value = setOf(Expense.INR, "USD")
            assertFalse("$category", vm.shown { it.income != null }.borrowable)
        }
        for ((category, tracked) in listOf(Category.OTHER to true, Category.SALARY to false)) {
            added.value = setOf(Expense.INR)
            val vm = detail(moneyIn(category, tracked))
            assertTrue("$category $tracked", vm.shown { it.notAddedCurrency == "USD" }.borrowableOnceAdded)
            added.value = setOf(Expense.INR, "USD")
            assertNull("$category $tracked", vm.shown { it.borrowable }.income)
        }
    }
}
