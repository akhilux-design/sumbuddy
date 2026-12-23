package com.expenses.app.data.income

import com.expenses.app.data.category.Category
import com.expenses.app.data.income.IncomeFixtures.dollars
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.november
import com.expenses.app.data.income.IncomeFixtures.rupeesWithDollars
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What income is (1.0.0 part I, build/keep/v1.0.0/spec-I.md b1, the one rule): money in, ADDED, in an income category,
 * in exactly the open currency, listed, and neither a borrowed loan's money in nor a repayment's. The month is the
 * money in's own, in India time.
 */
@RunWith(RobolectricTestRunner::class)
class IncomeDaoTest {
    private val test = TestDatabase()
    private val expenses = test.expenses

    @After fun close() = test.close()

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        LocalDateTime.of(year, month, day, hour, minute).atZone(test.clock.zone).toInstant()

    @Test fun aMonthsIncomeIsItsCountedMoneyInByCategoryLargestFirst() = runTest {
        expenses.moneyIn(8_500_000, category = Category.SALARY)
        expenses.moneyIn(200_000, nov(16, 9, 30), payer = "Mom", category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)
        expenses.moneyIn(300_000, nov(10, 8, 40), payer = "Sunita Sharma", category = Category.POCKET_MONEY)
        // Plain money in is listed, never income.
        expenses.moneyIn(80_000, nov(14, 19, 5), payer = "Priya Nair")

        assertEquals(9_000_000L, expenses.income())
        val totals = expenses.observeIncomeTotals(november).first()
        assertEquals(listOf(Category.SALARY, Category.POCKET_MONEY), totals.map { it.category })
        assertEquals(listOf(8_500_000L, 500_000L), totals.map { it.totalMinor })
        assertEquals(listOf(1, 2), totals.map { it.count })
        assertTrue(totals.all { it.custom == null })
    }

    @Test fun theMonthsEdgesAreIndiasMidnights() = runTest {
        expenses.moneyIn(100, at(2026, 10, 31, 23, 59), category = Category.SALARY)
        expenses.moneyIn(1_000, at(2026, 11, 1, 0, 0), category = Category.SALARY)
        expenses.moneyIn(10_000, at(2026, 11, 30, 23, 59), category = Category.SALARY)
        expenses.moneyIn(100_000, at(2026, 12, 1, 0, 0), category = Category.SALARY)

        assertEquals(100L, expenses.income(month = YearMonth.of(2026, 10)))
        assertEquals(11_000L, expenses.income())
        assertEquals(100_000L, expenses.income(month = YearMonth.of(2026, 12)))
    }

    @Test fun incomeCountsOnlyInItsOwnCurrency() = runTest {
        expenses.moneyIn(8_500_000, category = Category.SALARY)
        expenses.moneyIn(120_000, nov(12), payer = "Harbor Labs", category = Category.OTHER_INCOME, currency = "USD", source = ExpenseSource.MANUAL)

        assertEquals(8_500_000L, expenses.income(rupeesWithDollars))
        assertEquals(120_000L, expenses.income(dollars))
        assertEquals(listOf(Category.OTHER_INCOME), expenses.observeIncomeTotals(november, dollars).first().map { it.category })
    }

    @Test fun aDollarIncomeWithDollarsNotAddedOrRemovedIsNeverRupeeIncome() = runTest {
        // $500 listed under rupees (its currency is not added) must never count as ₹500.
        val id = expenses.moneyIn(50_000, nov(12), payer = "Harbor Labs", category = Category.OTHER_INCOME, currency = "USD")

        assertEquals(0L, expenses.income(OpenCurrency.Rupees))
        assertTrue(expenses.observeIncomeTotals(november, OpenCurrency.Rupees).first().isEmpty())
        assertFalse(expenses.observeIsIncome(id, "INR").first())
        // In its own currency the row reads as income; its page shows the income look only while dollars are added.
        assertTrue(expenses.observeIsIncome(id, "USD").first())
    }

    @Test fun onlyListedAddedMoneyInCounts() = runTest {
        val savings = test.accounts.findOrCreate("HDFC Bank", AccountType.BANK_ACCOUNT, "4521").account
        val counted = expenses.moneyIn(8_500_000, category = Category.SALARY, accountId = savings.id)
        val deleted = expenses.moneyIn(100, nov(2), category = Category.SALARY, status = ExpenseStatus.IGNORED)
        val waiting = expenses.moneyIn(1_000, nov(3), category = Category.SALARY, status = ExpenseStatus.DETECTED)
        assertEquals(8_500_000L, expenses.income())
        assertTrue(expenses.observeIsIncome(counted, "INR").first())
        assertFalse(expenses.observeIsIncome(deleted, "INR").first())
        assertFalse(expenses.observeIsIncome(waiting, "INR").first())

        // An account switched off hides its money in: it is not income while it is off.
        test.accounts.setTracked(savings.id, false)
        assertEquals(0L, expenses.income())
        assertFalse(expenses.observeIsIncome(counted, "INR").first())
        test.accounts.setTracked(savings.id, true)
        assertEquals(8_500_000L, expenses.income())
    }

    @Test fun moneyInOfALoanOrARepaymentIsNeverIncome() = runTest {
        // Money from Sneha a rule counted as Pocket money, then marked as borrowed: the link takes it out of income.
        val borrowed = expenses.moneyIn(300_000, nov(2), payer = "Sneha Rao", category = Category.POCKET_MONEY)
        assertEquals(300_000L, expenses.income())
        assertNotNull(test.loans.borrowPayment(borrowed, PersonChoice.Typed("Sneha Rao"), null))
        val lent = test.loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, LocalDate.of(2026, 11, 3), null)!!
        val repayment = expenses.moneyIn(200_000, nov(12), payer = "Rahul Menon")
        assertNotNull(test.loans.repayFromCredit(repayment, lent))
        // A repayment in an income category, however it got it, still counts for nothing.
        test.db.openHelper.writableDatabase.execSQL("UPDATE expenses SET category = 'GIFT' WHERE id = $repayment")

        assertEquals(0L, expenses.income())
        assertFalse(expenses.observeIsIncome(borrowed, "INR").first())
        assertFalse(expenses.observeIsIncome(repayment, "INR").first())
    }

    @Test fun aTypedIncomeOfTheSameAmountIsFoundWithinThreeDaysOnly() = runTest {
        val typed = expenses.moneyIn(8_500_000, nov(1, 9, 0), payer = "Bluepeak Software", category = Category.SALARY, source = ExpenseSource.MANUAL)

        assertEquals(typed, expenses.typedIncomeNear(8_500_000, "INR", nov(4, 23, 0))?.id)
        assertNull(expenses.typedIncomeNear(8_500_000, "INR", nov(5, 0, 1)))
        assertNull(expenses.typedIncomeNear(8_500_001, "INR", nov(1)))
        assertNull(expenses.typedIncomeNear(8_500_000, "USD", nov(1)))
        // A read income is not "typed"; Add income's line finds it all the same.
        val read = expenses.moneyIn(300_000, nov(10, 8, 40), payer = "Sunita Sharma", category = Category.POCKET_MONEY)
        assertNull(expenses.typedIncomeNear(300_000, "INR", nov(10)))
        assertEquals(read, expenses.countedIncomeNear(300_000, "INR", LocalDate.of(2026, 11, 12))?.id)
        assertNull(expenses.countedIncomeNear(300_000, "INR", LocalDate.of(2026, 11, 14)))
    }
}
