package com.expenses.app.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.screens.stats.StatsBuilder
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A payment marked as paying back money borrowed (GAVE_BACK, 1.0.0; build/keep/v1.0.0/plan-1.0.md 1.4) is not spending
 * anywhere: the twin of [LentIsNotSpendingTest] over the same totals and lists, and [MovedIsNotSpendingTest]'s twin.
 */
@RunWith(RobolectricTestRunner::class)
class GaveBackIsNotSpendingTest {
    private val test = TestDatabase()
    private val expenses = test.expenses
    private val november = YearMonth.of(2026, 11)
    private var nextSms = 1L
    private var borrowedLoan: Long? = null

    @After fun close() = test.close()

    private suspend fun payment(
        amount: Long,
        at: Instant,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        scope: ExpenseScope = ExpenseScope.ME,
        accountId: Long? = null,
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = "Sneha Rao", category = Category.FOOD, occurredAt = at,
            source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsId = nextSms++, smsReceivedAt = at, scope = scope,
            accountId = accountId,
        ),
    )

    /** Marks payment [id] as paying back a large loan borrowed from Sneha by hand. */
    private suspend fun payBack(id: Long) {
        val loan = borrowedLoan ?: test.loans.addLoan(
            PersonChoice.Typed("Sneha Rao"), 10_000_000, LocalDate.of(2026, 10, 1), null, LoanDirection.BORROWED,
        )!!.also { borrowedLoan = it }
        assertTrue(test.loans.repayFromDebit(id, loan, extra = null) is PayBackResult.Done)
    }

    @Test fun aPaymentPayingBackCountsInNoTotalOfTheMonth() = runTest {
        payment(10_000, nov(10))
        payBack(payment(250_000, nov(16), status = ExpenseStatus.ADDED, scope = ExpenseScope.FAMILY))
        payBack(payment(500_000, nov(12), status = ExpenseStatus.DETECTED))

        assertEquals(10_000L, expenses.observeMonthTotal(november).first())
        assertEquals(listOf(10_000L), expenses.observeCategoryTotals(november).first().map { it.totalMinor })
        assertTrue(expenses.observeNotCountedTotals(november).first().isEmpty())
        assertEquals(listOf(10_000L), expenses.observeByDay(november).first().map { it.spentMinor })
        val (from, to) = nov(1) to nov(30)
        assertEquals(0, test.db.expenseDao().observeShareableFamilyCount(LendMath.MAX_AMOUNT_MINOR, from, to).first())
        assertTrue(test.db.expenseDao().findUnlinkedPayments(250_000, nov(1), nov(30)).isEmpty())
    }

    @Test fun aPaymentPayingBackIsInNoListOfSpendingAndOnlyInTheSetAsideLists() = runTest {
        val added = payment(10_000, nov(10))
        val fromWaiting = payment(500_000, nov(12), status = ExpenseStatus.DETECTED)
        val fromIgnored = payment(70_000, nov(13), status = ExpenseStatus.IGNORED)
        val fromAdded = payment(250_000, nov(16), status = ExpenseStatus.ADDED)
        val october = payment(30_000, LocalDate.of(2026, 10, 20).atStartOfDay(test.clock.zone).toInstant().plusSeconds(3_600))
        listOf(fromWaiting, fromIgnored, fromAdded, october).forEach { payBack(it) }
        fun List<ExpenseWithAccount>.ids() = map { it.expense.id }

        assertEquals(listOf(added), expenses.observeMonth(november).first().ids())
        assertEquals(listOf(added), expenses.observeAddedBetween(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 30)).first().ids())
        assertEquals(listOf(added), expenses.observeLatest(10).first().ids())
        assertTrue(expenses.observeWaiting().first().isEmpty())
        assertTrue(expenses.observeDetected().first().isEmpty())
        assertTrue(expenses.observeIgnored(10).first().isEmpty())
        val later = payment(5_000, nov(20))
        expenses.add(later, Category.FOOD)
        assertEquals(listOf(added), expenses.olderToSamePayee(expenses.get(later)!!).map { it.id })

        assertEquals(listOf(fromAdded, fromIgnored, fromWaiting), expenses.observeSetAsideMonth(november).first().ids())
        assertEquals(listOf(october), expenses.observeSetAsideMonth(YearMonth.of(2026, 10)).first().ids())
        assertEquals(listOf(fromAdded, fromIgnored, fromWaiting, october), expenses.observeLatestSetAside(10).first().ids())
    }

    @Test fun aMonthWithOnlyAPaymentPayingBackHasNoFirstAddedDay() = runTest {
        payBack(payment(250_000, nov(16)))
        assertNull(expenses.observeFirstAddedDay().first())
        assertNull(expenses.observeFirstAddedMonth().first())
    }

    @Test fun aCardPaymentPayingBackStaysInItsCardsBillView() = runTest {
        val card = test.accounts.findOrCreate("HDFC Bank", AccountType.CREDIT_CARD, "4521").account
        val id = payment(250_000, nov(16), accountId = card.id)
        payBack(id)
        assertEquals(listOf(id), expenses.observeOnAccount(card.id, nov(1), nov(30)).first().map { it.id })
    }

    @Test fun notARepaymentCountsAnAddedPaymentAgain() = runTest {
        val id = payment(250_000, nov(16))
        payBack(id)
        assertEquals(0L, expenses.observeMonthTotal(november).first())
        assertTrue(test.loans.unmarkDebit(id))
        assertEquals(ExpenseStatus.ADDED, expenses.get(id)!!.status)
        assertEquals(250_000L, expenses.observeMonthTotal(november).first())
        assertTrue(expenses.observeLatestSetAside(10).first().isEmpty())
    }

    @Test fun statisticsAndLendingCountNothingPayingBack() {
        val gaveBack = Expense(
            amountMinor = 250_000, direction = Direction.DEBIT, counterparty = "Sneha Rao", category = Category.FOOD,
            occurredAt = nov(16), source = ExpenseSource.SMS, status = ExpenseStatus.GAVE_BACK,
        )
        assertFalse(StatsBuilder.counts(gaveBack))
        assertEquals(CannotLend.PAYING_BACK, LendMath.whyNotLend(gaveBack))
        assertEquals(PayBackRefusal.ALREADY, LendMath.whyNotPayBack(gaveBack, openBorrowedInCurrency = true))
    }
}
