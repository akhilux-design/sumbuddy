package com.expenses.app.ui.screens.month

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.income.IncomeFixtures.dollars
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.rupeesWithDollars
import com.expenses.app.data.income.IncomeFixtures.spent
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.theme.AppTheme
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Your month and income (1.0.0 part I4, step S24; build/keep/v1.0.0/spec-I.md b12, design I 279 to I 282): the card's Income
 * line and the INCOME section say the same, in the open currency only and never as spending; "+ Add income" starts on a day
 * of the month shown; every row of the days is listed once. Today is Monday 16 Nov 2026 in India (TestClock).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MonthViewIncomeTest {
    private val test = TestDatabase()
    private val expenses = test.expenses
    private val viewModels = ClearedViewModels()
    private val seen = CopyOnWriteArrayList<MonthUiState>()
    private val november = YearMonth.of(2026, 11)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.month(month: YearMonth = november, clock: Clock = test.clock): MonthViewModel {
        val vm = viewModels.keep {
            MonthViewModel(
                SavedStateHandle(), month, expenses, clock, trackingStart = flowOf(null),
                lendLabels = test.loans.observePaymentLabels(), openCurrency = test.openCurrency,
            )
        }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { state -> state?.let(seen::add) } }
        return vm
    }

    private suspend fun MonthViewModel.until(check: (MonthUiState) -> Boolean): MonthUiState = state.first { it != null && check(it) }!!

    @Test fun theLineIsWhatTheSectionAddsUpToAndNothingIsSpending() = runTest {
        expenses.moneyIn(200_000, nov(16, 9, 30), "Mom", Category.POCKET_MONEY, source = ExpenseSource.MANUAL)
        expenses.moneyIn(8_500_000, category = Category.SALARY)
        expenses.moneyIn(100_000, nov(5), "Sunita Sharma", Category.POCKET_MONEY)
        // Plain money in is listed, not income; October's salary is October's.
        expenses.moneyIn(80_000, nov(14, 19, 5), "Priya Nair")
        expenses.moneyIn(6_000_000, nov(1).minusSeconds(86_400 * 3), category = Category.SALARY)
        expenses.spent(45_000)

        val state = month().until { it.income.size == 2 && it.spentMinor == 45_000L && it.days.sumOf { day -> day.items.size } == 5 }
        assertEquals(
            listOf(MonthIncome(Category.SALARY, 1, 8_500_000), MonthIncome(Category.POCKET_MONEY, 2, 300_000)),
            state.income,
        )
        assertEquals(8_800_000L, state.incomeMinor)
        // Never spending, never a category or a line of what is not counted.
        assertEquals(1, state.count)
        assertEquals(listOf(Category.FOOD), state.categories.map { it.category })
        assertTrue(state.notCounted.isEmpty())
        assertNull(state.lent)
        // Its rows are among the days, each once, looking like income.
        val rows = state.days.flatMap { it.items }
        assertEquals(3, rows.count { it.detail is ActivityItemDetail.Income })
        assertEquals(1, rows.count { it.detail is ActivityItemDetail.MoneyIn })
        seen.forEach { s -> s.days.flatMap { it.items }.map { it.id }.let { ids -> assertEquals(ids.distinct(), ids) } }
        seen.forEach { s -> assertEquals(s.income.sumOf { it.totalMinor }, s.incomeMinor) }
    }

    @Test fun eachCurrencysMonthHasItsOwnIncomeOnly() = runTest {
        test.openCurrency.value = rupeesWithDollars
        expenses.moneyIn(8_500_000, category = Category.SALARY)
        expenses.moneyIn(120_000, nov(12), "Harbor Labs", Category.OTHER_INCOME, currency = "USD", source = ExpenseSource.MANUAL)
        val vm = month()
        assertEquals(8_500_000L, vm.until { it.income.isNotEmpty() }.incomeMinor)
        test.openCurrency.value = dollars
        val inDollars = vm.until { it.currency == "USD" && it.income.isNotEmpty() }
        assertEquals(listOf(MonthIncome(Category.OTHER_INCOME, 1, 120_000)), inDollars.income)
        // No state on the way shows one currency's income as the other's.
        seen.forEach { state ->
            val own = if (state.currency == "USD") Category.OTHER_INCOME else Category.SALARY
            assertTrue("${state.currency} ${state.income}", state.income.all { it.category == own })
        }
    }

    @Test fun aMonthsEdgesAreIndiasMidnights() = runTest {
        fun at(month: Int, day: Int, hour: Int, minute: Int) = LocalDateTime.of(2026, month, day, hour, minute).atZone(TestZone).toInstant()
        expenses.moneyIn(100, at(10, 31, 23, 59), category = Category.GIFT)
        expenses.moneyIn(1_000, at(11, 1, 0, 0), category = Category.SALARY)
        val vm = month()
        assertEquals(1_000L, vm.until { it.income.isNotEmpty() }.incomeMinor)
        vm.onEvent(MonthEvent.PreviousMonth)
        assertEquals(100L, vm.until { it.month == YearMonth.of(2026, 10) && it.income.isNotEmpty() }.incomeMinor)
    }

    /** The day "+ Add income" starts on: today in this month, else the month's last day, by India's date. */
    @Test fun addIncomeStartsInTheMonthShown() = runTest {
        val today = LocalDate.of(2026, 11, 16)
        assertNull(incomeDayIn(november, today))
        assertEquals(LocalDate.of(2026, 10, 31).toEpochDay(), incomeDayIn(YearMonth.of(2026, 10), today))
        assertEquals(LocalDate.of(2026, 2, 28).toEpochDay(), incomeDayIn(YearMonth.of(2026, 2), today))
        assertEquals(LocalDate.of(2025, 12, 31).toEpochDay(), incomeDayIn(YearMonth.of(2025, 12), today))
        // Never a day to come.
        assertNull(incomeDayIn(YearMonth.of(2026, 12), today))

        // 00:10 on 1 Dec in India is still 30 Nov in UTC: November is a past month there.
        val vm = month(clock = Clock.fixed(Instant.parse("2026-11-30T18:40:00Z"), TestZone))
        assertEquals(LocalDate.of(2026, 11, 30).toEpochDay(), vm.dayToAddIncome(november))
        assertNull(vm.dayToAddIncome(YearMonth.of(2026, 12)))
    }

    @Test fun familyIncomeRowsStayThePersonsOwn() = runTest {
        // A row stored as Family before it counted: income all the same, and it never reads "Family".
        expenses.moneyIn(8_500_000, category = Category.SALARY, scope = ExpenseScope.FAMILY)
        val state = month().until { it.income.isNotEmpty() && it.days.isNotEmpty() }
        assertEquals(8_500_000L, state.incomeMinor)
        assertEquals(0L, state.spentMinor)
        assertTrue(state.days.single().items.single().detail is ActivityItemDetail.Income)
    }
}

/** What Your month draws and says for income (S24; I 279 to I 282): the card's line, the section and its button. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class MonthViewIncomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<MonthEvent>()

    private fun show(state: MonthUiState) {
        compose.setContent {
            CompositionLocalProvider(LocalOpenCurrency provides state.currency) {
                AppTheme(dark = false) { MonthScreen(state = state, onEvent = { events += it }) }
            }
        }
    }

    private fun top(text: String): Float =
        compose.onAllNodesWithText(text, useUnmergedTree = true)[0].getUnclippedBoundsInRoot().top.value

    private fun topOfRow(spoken: String): Float = compose.onNodeWithContentDescription(spoken).getUnclippedBoundsInRoot().top.value

    private val both = LendSamples.monthPaidBack.copy(income = MonthSamples.novemberIncome)

    @Test fun theSectionIsBetweenByCategoryAndNotCounted() {
        show(both)
        val salary = "Salary, 1 payment, plus ₹85,000"
        val pocketMoney = "Pocket money, 1 payment, plus ₹2,000"
        val order = listOf(
            top("BY CATEGORY"), top("INCOME"), topOfRow(salary), topOfRow(pocketMoney), topOfRow("Add income"), top("NOT COUNTED IN SPENDING"), top("TODAY"),
        )
        assertEquals(order.sorted(), order)
        // Nothing opens from a category's row, as from By category's.
        compose.onNodeWithContentDescription(salary).assertHasNoClickAction()
    }

    /** I 280: no note under a category's amount, so the amount is in the middle of its row. */
    @Test fun aCategorysAmountIsInTheMiddleOfItsRow() {
        show(both)
        val row = compose.onNodeWithContentDescription("Salary, 1 payment, plus ₹85,000").getUnclippedBoundsInRoot()
        val amount = compose.onNodeWithText("+₹85,000", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals((row.top + row.bottom).value / 2, (amount.top + amount.bottom).value / 2, 1f)
    }

    @Test fun theCardSaysTheMonthsIncomeAfterWhatWasSpent() {
        show(both)
        compose.onNode(hasContentDescription("Income, ₹87,000"), useUnmergedTree = true).assertExists()
        // Read with "Spent" as one item.
        val card = compose.onNode(hasContentDescription("Spent") and hasContentDescription("Income, ₹87,000"))
        card.assertExists()
    }

    @Test fun addIncomeIsOneButtonReadWithoutItsPlus() {
        show(both)
        compose.onNodeWithContentDescription("Add income").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf<MonthEvent>(MonthEvent.AddIncome), events)
        compose.onAllNodesWithText("+ Add income").assertCountEquals(0)
    }

    /** I 281: a month with none says so, "₹0" on the card, and the button stays. */
    @Test fun aMonthWithNoIncomeSaysSo() {
        show(MonthSamples.earlier)
        compose.onNodeWithText("Nothing counted as income in October.").assertExists()
        compose.onNode(hasContentDescription("Income, ₹0"), useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Add income").assertExists()
    }

    /** Not drawn: a month with nothing added has the section too, so income can be added there. */
    @Test fun aMonthWithNothingAddedCanTakeIncome() {
        show(MonthSamples.empty)
        compose.onNodeWithText("Nothing added", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Add income").performClick()
        assertEquals(listOf<MonthEvent>(MonthEvent.AddIncome), events)
    }

    @Test fun dollarsAreReadByName() {
        show(MonthSamples.earlier.copy(currency = "USD", income = MonthSamples.dollarIncome))
        compose.onNodeWithContentDescription("Other income, 1 payment, plus 1,200 US dollars").assertExists()
        compose.onAllNodesWithContentDescription("Income, 1,200 US dollars", useUnmergedTree = true).assertCountEquals(1)
    }
}
