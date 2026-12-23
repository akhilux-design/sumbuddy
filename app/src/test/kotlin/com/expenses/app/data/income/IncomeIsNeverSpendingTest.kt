package com.expenses.app.data.income

import com.expenses.app.data.category.Category
import com.expenses.app.data.income.IncomeFixtures.dollars
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.november
import com.expenses.app.data.income.IncomeFixtures.rupeesWithDollars
import com.expenses.app.data.income.IncomeFixtures.spent
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.lend.LendMath
import com.expenses.app.ui.screens.activity.ActivityViewModel
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.stats.StatsBuilder
import com.expenses.app.ui.screens.stats.StatsContent
import com.expenses.app.ui.screens.stats.StatsPreset
import com.expenses.app.ui.screens.stats.StatsRange
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
 * Income is never spending (1.0.0 part I, build/keep/v1.0.0/spec-I.md, the spine; the twin of
 * `GaveBackIsNotSpendingTest`): with income rows present, every spending figure is the same to the paisa as without
 * them: the month's spent, the category totals, what is not counted, each day's spending, Statistics and its export's
 * rows, Family's shareable rows and Activity's tiles. Income counts on its own line only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class IncomeIsNeverSpendingTest {
    private val env = GroupsTestEnv()
    private val expenses get() = env.expenses
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    /** Every spending figure of November, read once. */
    private data class Spending(
        val spent: Long,
        val categories: List<Pair<Category, Long>>,
        val notCounted: List<Pair<Category, Long>>,
        /** Each day with spending; a day whose only row is money in is listed with none, as today. */
        val days: Map<LocalDate, Long>,
        val familyRows: Int,
        /** Statistics whole: every figure, list and the rows its CSV is made of. */
        val stats: StatsContent,
        val dollarsSpent: Long,
    )

    private suspend fun spending(): Spending {
        val rows = expenses.observeAddedBetween(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), rupeesWithDollars).first()
        val stats = StatsBuilder.personal(
            rows = rows, accounts = emptyList(), labels = emptyMap(), groups = emptyList(), hasFamily = false,
            range = StatsRange(StatsPreset.THIS_MONTH, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)), today = LocalDate.of(2026, 11, 16),
            trackingStart = null, zone = env.clock.zone,
        )
        return Spending(
            spent = expenses.observeMonthTotal(november, rupeesWithDollars).first(),
            categories = expenses.observeCategoryTotals(november, rupeesWithDollars).first().map { it.category to it.totalMinor },
            notCounted = expenses.observeNotCountedTotals(november, rupeesWithDollars).first().map { it.category to it.totalMinor },
            days = expenses.observeByDay(november, rupeesWithDollars).first().filter { it.spentMinor != 0L }
                .associate { it.date to it.spentMinor },
            familyRows = env.db.expenseDao().observeShareableFamilyCount(LendMath.MAX_AMOUNT_MINOR, nov(1), nov(30)).first(),
            stats = stats,
            dollarsSpent = expenses.observeMonthTotal(november, dollars).first(),
        )
    }

    private suspend fun spend() {
        expenses.spent(45_000, nov(16, 13, 2))
        expenses.spent(120_000, nov(10), category = Category.GROCERIES, scope = ExpenseScope.FAMILY)
        expenses.spent(2_430_000, nov(12), category = Category.CARD_BILL)
        expenses.spent(4_125, nov(14), currency = "USD")
    }

    @Test fun everySpendingFigureIsTheSameWithIncomeInTheMonth() = runTest {
        spend()
        val before = spending()
        assertEquals(165_000L, before.spent)
        assertEquals(165_000L, before.stats.totalMinor)
        assertEquals(1, before.familyRows)

        // Read, by a rule, typed, in dollars: every way money in becomes income.
        expenses.moneyIn(8_500_000, category = Category.SALARY)
        expenses.moneyIn(300_000, nov(10, 8, 40), payer = "Sunita Sharma", category = Category.POCKET_MONEY, app = "com.google.android.apps.nbu.paisa.user")
        expenses.moneyIn(200_000, nov(16, 9, 30), payer = "Mom", category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)
        expenses.moneyIn(50_000, nov(15), payer = "HDFC Bank", category = Category.INTEREST)
        expenses.moneyIn(700_000, nov(13), payer = "Meera Iyer", category = Category.GIFT)
        expenses.moneyIn(1_500_000, nov(11), payer = "Lumen Design Studio LLP", category = Category.OTHER_INCOME)
        expenses.moneyIn(120_000, nov(12), payer = "Harbor Labs", category = Category.OTHER_INCOME, currency = "USD", source = ExpenseSource.MANUAL)

        assertEquals(before, spending())
        assertEquals(11_250_000L, expenses.income(rupeesWithDollars))
        assertEquals(120_000L, expenses.income(dollars))
    }

    @Test fun anIncomeIsNeverAFamilyRowHoweverItIsTagged() = runTest {
        // Income is on the Me side only; even a row tagged Family by an older write shares nothing.
        val id = expenses.moneyIn(8_500_000, category = Category.SALARY, scope = ExpenseScope.FAMILY)

        assertFalse(env.familyLinker.shareable(expenses.get(id)!!))
        assertEquals(0, env.db.expenseDao().observeShareableFamilyCount(LendMath.MAX_AMOUNT_MINOR, nov(1), nov(30)).first())
        assertFalse(StatsBuilder.counts(expenses.get(id)!!))
    }

    @Test fun activitysTilesCountNoIncome() = runTest {
        spend()
        fun tiles() = viewModels.keep {
            ActivityViewModel(expenses, ReviewRepository(env.db.reviewDao()), env.clock, env.groups.observeSplitLabels())
        }.also { vm -> backgroundScope.launch { vm.state.collect {} } }
        val before = tiles().state.first { it != null && it.spentPaise > 0 }!!

        expenses.moneyIn(8_500_000, category = Category.SALARY)
        expenses.moneyIn(200_000, nov(16, 9, 30), payer = "Mom", category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)
        val after = tiles().state.first { it != null && it.spentPaise > 0 }!!

        assertEquals(165_000L, before.spentPaise)
        assertEquals(before.spentPaise, after.spentPaise)
        assertEquals(before.fromSplitsPaise, after.fromSplitsPaise)
    }

    @Test fun anIncomeCategoryIsOnlyEverWrittenOnMoneyIn() = runTest {
        // A payment asked to take an income category keeps a payment's category: no spending can leave the totals that way.
        val paid = expenses.spent(45_000)
        expenses.setCategory(paid, Category.SALARY)
        assertEquals(Category.FOOD, expenses.get(paid)!!.category)
        expenses.setCategories(mapOf(paid to com.expenses.app.data.category.CategoryChoice(Category.GIFT)))
        assertEquals(Category.FOOD, expenses.get(paid)!!.category)
        expenses.update(expenses.get(paid)!!.copy(category = Category.INTEREST))
        assertEquals(Category.OTHER, expenses.get(paid)!!.category)
        assertEquals(45_000L, expenses.observeMonthTotal(november, OpenCurrency.Rupees).first())
        assertTrue(expenses.countAsIncomeRefused(paid))
        assertEquals(0L, expenses.income())
    }

    /** "Count as income" on a payment writes nothing. */
    private suspend fun com.expenses.app.data.repository.ExpenseRepository.countAsIncomeRefused(id: Long): Boolean =
        countAsIncome(id, Category.SALARY, everyTime = true) == null && get(id)!!.category != Category.SALARY &&
            get(id)!!.currency == Expense.INR
}
