package com.expenses.app.ui.screens.activity

import com.expenses.app.data.category.Category
import com.expenses.app.data.income.IncomeFixtures.dollars
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.rupeesWithDollars
import com.expenses.app.data.income.IncomeFixtures.spent
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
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
 * Activity's Income chip (1.0.0 part I4, step S24; build/keep/v1.0.0/spec-I.md b12, design I 275 to I 278): where it is,
 * what it lists (only what a total counts, of every month), its tile, search by the income category's name and the count
 * line, and that income is never under Family or Splits, never part of a spending total and listed once. Today is Monday 16
 * Nov 2026 in India (TestClock).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ActivityIncomeFilterTest {
    private val test = TestDatabase()
    private val expenses = test.expenses
    private val viewModels = ClearedViewModels()
    private val seen = CopyOnWriteArrayList<ActivityUiState>()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun incomeTest(body: suspend TestScope.() -> Unit): TestResult = runTest {
        try {
            body()
        } finally {
            viewModels.clearInTest()
        }
    }

    private fun TestScope.activity(clock: Clock = test.clock): ActivityViewModel {
        val vm = viewModels.keep {
            ActivityViewModel(
                expenses = expenses,
                reviews = test.reviews,
                clock = clock,
                categoryName = { NAMES[it] ?: it.name },
                compute = StandardTestDispatcher(testScheduler),
                lendLabels = test.loans.observePaymentLabels(),
                openCurrency = test.openCurrency,
            )
        }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { state -> state?.let(seen::add) } }
        return vm
    }

    private fun ActivityUiState.rows(): List<ActivityItem> = (content as? ActivityContent.Days)?.days?.flatMap { it.items }.orEmpty()

    private fun ActivityUiState.selected(): ActivityFilter? = (content as? ActivityContent.Days)?.selectedFilter

    private fun ActivityUiState.ids(): Set<Long> = rows().map { (it.id as ActivityItemId.Expense).expenseId }.toSet()

    /** The tab under [filter] once it lists exactly [ids]; a list that never gets there fails with what it showed last. */
    private suspend fun ActivityViewModel.under(filter: ActivityFilter, vararg ids: Long): ActivityUiState {
        onEvent(ActivityEvent.FilterSelected(filter))
        return state.first { it?.selected() == filter && it.ids() == ids.toSet() }!!
    }

    /** What a search for [typed] finds under the chosen chip, once it says [count] match. */
    private suspend fun ActivityViewModel.search(typed: String, count: Int): ActivityUiState {
        onEvent(ActivityEvent.SearchClicked)
        onEvent(ActivityEvent.SearchChanged(typed))
        return state.first { it?.search?.query == typed && it.search?.found?.count == count }!!
    }

    @Test fun theIncomeChipFollowsSplitsAndComesBeforeIgnoredInBothRows() {
        assertEquals(
            listOf(ActivityFilter.All, ActivityFilter.Me, ActivityFilter.Family, ActivityFilter.Splits, ActivityFilter.Income, ActivityFilter.Ignored),
            ActivityFilter.shownIn("INR"),
        )
        assertEquals(
            listOf(ActivityFilter.All, ActivityFilter.Me, ActivityFilter.Income, ActivityFilter.Ignored),
            ActivityFilter.shownIn("USD"),
        )
    }

    /** I 276: the chip lists what counts, the tile says what this month's adds up to, and spending does not move. */
    @Test fun incomeListsOnlyWhatCountsAndItsTileIsTheMonths() = incomeTest {
        val savings = test.accounts.findOrCreate("HDFC Bank", AccountType.BANK_ACCOUNT, "4521").account
        val off = test.accounts.findOrCreate("ICICI Bank", AccountType.BANK_ACCOUNT, "9001").account
        val salary = expenses.moneyIn(8_500_000, category = Category.SALARY, accountId = savings.id)
        val mom = expenses.moneyIn(200_000, nov(16, 9, 30), "Mom", Category.POCKET_MONEY, source = ExpenseSource.MANUAL, paidWith = PaidWith.UPI)
        val october = expenses.moneyIn(6_000_000, nov(1).minusSeconds(86_400 * 3), category = Category.SALARY)
        // None of these counts: plain money in, a deleted one, one of an account switched off, borrowed, a payment out.
        val plain = expenses.moneyIn(80_000, nov(14, 19, 5), "Priya Nair")
        expenses.moneyIn(1_000, nov(2), category = Category.GIFT, status = ExpenseStatus.IGNORED)
        expenses.moneyIn(2_000, nov(3), category = Category.SALARY, accountId = off.id)
        test.accounts.setTracked(off.id, false)
        val borrowed = expenses.moneyIn(300_000, nov(2), "Sneha Rao", Category.POCKET_MONEY)
        test.loans.borrowPayment(borrowed, PersonChoice.Typed("Sneha Rao"), null)
        val swiggy = expenses.spent(45_000)

        val vm = activity()
        val all = vm.under(ActivityFilter.All, salary, mom, october, plain, borrowed, swiggy)
        assertFalse(all.showsIncome)
        assertEquals(45_000L, all.spentPaise)

        val income = vm.under(ActivityFilter.Income, salary, mom, october)
        assertTrue(income.showsIncome)
        assertEquals(8_700_000L, income.incomePaise)
        assertEquals(45_000L, income.spentPaise)
        assertTrue(income.rows().all { it.detail is ActivityItemDetail.Income })
        assertEquals(listOf("Mom", "Bluepeak Software Pvt Ltd", "Bluepeak Software Pvt Ltd"), income.rows().map { it.title })
        // Nothing is listed twice under any chip, on the way too.
        seen.forEach { state -> assertEquals(state.rows().map { it.id }.distinct(), state.rows().map { it.id }) }
    }

    /** Spec b8: income is the person's own whatever scope its row was stored with, and never a split. */
    @Test fun incomeIsUnderAllAndMeNeverUnderFamilyOrSplits() = incomeTest {
        val salary = expenses.moneyIn(8_500_000, category = Category.SALARY, scope = ExpenseScope.FAMILY)
        val groceries = expenses.spent(23_400, scope = ExpenseScope.FAMILY)
        val vm = activity()
        vm.under(ActivityFilter.All, salary, groceries)
        vm.under(ActivityFilter.Me, salary)
        vm.under(ActivityFilter.Family, groceries)
        vm.under(ActivityFilter.Splits)
        vm.under(ActivityFilter.Income, salary)
        assertTrue(seen.filter { it.selected() == ActivityFilter.Family }.none { state -> state.rows().any { it.detail is ActivityItemDetail.Income } })
    }

    /** I 278: "salary" finds the payment by its category; it adds to "in all" under Income only. */
    @Test fun searchFindsIncomeByItsCategoryAndCountsItOnlyUnderIncome() = incomeTest {
        val salary = expenses.moneyIn(8_500_000, payer = "Bluepeak Software Pvt Ltd", category = Category.SALARY)
        val gift = expenses.moneyIn(50_000, nov(5), "Salary Finance", Category.GIFT)
        val book = expenses.moneyIn(30_000, nov(6), "Salary Book Shop", Category.SHOPPING, direction = Direction.DEBIT)
        // Plain money in has no category to find it by, though its row stores "Other".
        expenses.moneyIn(80_000, nov(14), "Priya Nair")
        val vm = activity()
        vm.state.first { it?.rows()?.size == 4 }

        val all = vm.search("salary", count = 3)
        assertEquals(setOf(salary, gift, book), all.ids())
        // What is spent alone: ₹300 of the book, no income.
        assertEquals(ActivityFound(count = 3, countedPaise = 30_000), all.search?.found)
        assertEquals(emptySet<Long>(), vm.search("other", count = 0).ids())

        vm.under(ActivityFilter.Income)
        val income = vm.search("salary", count = 2)
        assertEquals(setOf(salary, gift), income.ids())
        assertEquals(ActivityFound(count = 2, countedPaise = 8_550_000, income = true), income.search?.found)
        assertEquals(setOf(salary), vm.search("85000", count = 1).ids())
    }

    /** Each currency lists and adds up its own income only; one in a currency that is not added is listed as money in. */
    @Test fun anotherCurrencyShowsOnlyItsOwnIncome() = incomeTest {
        test.openCurrency.value = rupeesWithDollars
        val salary = expenses.moneyIn(8_500_000, category = Category.SALARY)
        val harbor = expenses.moneyIn(120_000, nov(12), "Harbor Labs", Category.OTHER_INCOME, currency = "USD", source = ExpenseSource.MANUAL)
        val vm = activity()
        assertEquals(8_500_000L, vm.under(ActivityFilter.Income, salary).incomePaise)

        test.openCurrency.value = dollars
        val inDollars = vm.state.first { it?.currency == "USD" && it.ids() == setOf(harbor) }!!
        assertEquals(ActivityFilter.Income, inDollars.selected())
        assertEquals(120_000L, inDollars.incomePaise)

        // Dollars removed: its row is listed under rupees again, never as ₹1,200 of income.
        test.openCurrency.value = OpenCurrency.Rupees
        val rupees = vm.state.first { it?.currency == "INR" && it.ids() == setOf(salary) }!!
        assertEquals(8_500_000L, rupees.incomePaise)
        val row = vm.under(ActivityFilter.All, salary, harbor).rows().single { it.title == "Harbor Labs" }
        assertTrue("${row.detail}", row.detail is ActivityItemDetail.MoneyIn)
    }

    /** I 277: nothing counts yet, though there are payments: the chip's list is empty and the tile says 0. */
    @Test fun nothingCountedIsAnEmptyIncomeList() = incomeTest {
        expenses.spent(45_000)
        val vm = activity()
        val state = vm.under(ActivityFilter.Income)
        assertEquals(0L, state.incomePaise)
        assertTrue((state.content as ActivityContent.Days).days.isEmpty())
    }

    /** The chip reads past the newest 500 payments: an old salary under many payments is still listed. */
    @Test fun incomeOlderThanTheNewest500PaymentsIsListed() = incomeTest {
        val old = expenses.moneyIn(6_000_000, nov(1).minusSeconds(86_400L * 200), category = Category.SALARY)
        repeat(501) { expenses.spent(100, nov(10).minusSeconds(it * 60L)) }
        val vm = activity()
        vm.state.first { it?.rows()?.size == 500 }
        assertEquals(setOf(old), vm.under(ActivityFilter.Income, old).ids())
    }

    /** The tile's month is India's: at 00:10 on 1 Dec there (30 Nov in UTC) November's salary is no longer in it. */
    @Test fun theTilesMonthIsIndiasMonth() = incomeTest {
        val lastOfNovember = expenses.moneyIn(100_000, LocalDateTime.of(2026, 11, 30, 23, 59).atZone(TestZone).toInstant(), category = Category.GIFT)
        val firstOfDecember = expenses.moneyIn(8_500_000, LocalDateTime.of(2026, 12, 1, 0, 0).atZone(TestZone).toInstant(), category = Category.SALARY)
        val vm = activity(clock = Clock.fixed(Instant.parse("2026-11-30T18:40:00Z"), TestZone))
        val state = vm.under(ActivityFilter.Income, lastOfNovember, firstOfDecember)
        assertEquals(8_500_000L, state.incomePaise)
        assertEquals(12, state.month.monthValue)
        assertEquals(listOf(ActivityDate.Today, ActivityDate.Yesterday), (state.content as ActivityContent.Days).days.map { it.date })
    }

    /** "Not income" and Undo, and marked as borrowed: the one row changes what it is, and leaves the Income chip. */
    @Test fun aPaymentThatStopsCountingLeavesTheChipAndStaysOnceUnderAll() = incomeTest {
        val mom = expenses.moneyIn(200_000, nov(16, 9, 30), "Mom", Category.POCKET_MONEY)
        val vm = activity()
        vm.under(ActivityFilter.Income, mom)
        test.loans.borrowPayment(mom, PersonChoice.Typed("Mom"), null)
        val gone = vm.state.first { it?.selected() == ActivityFilter.Income && it.rows().isEmpty() && it.incomePaise == 0L }!!
        assertTrue(gone.showsIncome)
        val all = vm.under(ActivityFilter.All, mom)
        assertEquals(1, all.rows().size)
        assertTrue("${all.rows().single().detail}", all.rows().single().detail is ActivityItemDetail.Borrowed)
    }

    private companion object {
        /** The names search matches, as strings_category.xml has them. */
        val NAMES = mapOf(Category.SALARY to "Salary", Category.POCKET_MONEY to "Pocket money", Category.GIFT to "Gift", Category.OTHER to "Other", Category.SHOPPING to "Shopping")
    }
}
