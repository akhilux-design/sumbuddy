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
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.PaymentSamples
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
 * A payment marked as lent is not spending anywhere (spec b1): every total and list that counts or lists spending
 * leaves it out, as it leaves out a waiting or ignored payment, and only the two lent lists show it. Each place of b1
 * that the data layer answers is checked here; the screens' merges are checked with their parts.
 */
@RunWith(RobolectricTestRunner::class)
class LentIsNotSpendingTest {
    private val test = TestDatabase()
    private val expenses = test.expenses
    private val november = YearMonth.of(2026, 11)
    private var nextSms = 1L

    @After fun close() = test.close()

    private suspend fun payment(
        amount: Long,
        at: Instant,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        scope: ExpenseScope = ExpenseScope.ME,
        accountId: Long? = null,
        payee: String = "Swiggy",
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = payee, category = Category.FOOD, occurredAt = at,
            source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsId = nextSms++, smsReceivedAt = at, scope = scope,
            accountId = accountId,
        ),
    )

    private suspend fun lend(id: Long) = test.loans.lendPayment(id, PersonChoice.Typed("Priya"), null)!!

    @Test fun aLentPaymentCountsInNoTotalOfTheMonth() = runTest {
        payment(10_000, nov(10))
        lend(payment(250_000, nov(16), status = ExpenseStatus.ADDED, scope = ExpenseScope.FAMILY))
        lend(payment(500_000, nov(12), status = ExpenseStatus.DETECTED))

        // Home "Spent in November", the ring, Activity's tiles and Month view's total.
        assertEquals(10_000L, expenses.observeMonthTotal(november).first())
        // Month view's categories and its "Not counted in spending" (Card bill only).
        assertEquals(listOf(10_000L), expenses.observeCategoryTotals(november).first().map { it.totalMinor })
        assertTrue(expenses.observeNotCountedTotals(november).first().isEmpty())
        // Each day's spent.
        assertEquals(listOf(10_000L), expenses.observeByDay(november).first().map { it.spentMinor })
        // Family: not shared and not offered to share.
        val (from, to) = nov(1) to nov(30)
        assertEquals(0, test.db.expenseDao().observeShareableFamilyCount(LendMath.MAX_AMOUNT_MINOR, from, to).first())
        // A restored group or family expense never links a lent payment.
        assertTrue(test.db.expenseDao().findUnlinkedPayments(250_000, nov(1), nov(30)).isEmpty())
    }

    @Test fun aLentPaymentIsInNoListOfSpendingAndOnlyInTheLentLists() = runTest {
        val added = payment(10_000, nov(10))
        val fromWaiting = payment(500_000, nov(12), status = ExpenseStatus.DETECTED)
        val fromIgnored = payment(70_000, nov(13), status = ExpenseStatus.IGNORED)
        val fromAdded = payment(250_000, nov(16), status = ExpenseStatus.ADDED)
        val october = payment(30_000, LocalDate.of(2026, 10, 20).atStartOfDay(test.clock.zone).toInstant().plusSeconds(3_600))
        listOf(fromWaiting, fromIgnored, fromAdded, october).forEach { lend(it) }
        fun List<ExpenseWithAccount>.ids() = map { it.expense.id }

        // Month view's days, Activity, Statistics' rows, Home's Latest.
        assertEquals(listOf(added), expenses.observeMonth(november).first().ids())
        assertEquals(listOf(added), expenses.observeAddedBetween(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 30)).first().ids())
        assertEquals(listOf(added), expenses.observeLatest(10).first().ids())
        // Review payments, Home's waiting card and Ignored.
        assertTrue(expenses.observeWaiting().first().isEmpty())
        assertTrue(expenses.observeDetected().first().isEmpty())
        assertTrue(expenses.observeIgnored(10).first().isEmpty())
        // Change the others too? reads added payments only.
        val later = payment(5_000, nov(20))
        expenses.add(later, Category.FOOD)
        assertEquals(listOf(added), expenses.olderToSamePayee(expenses.get(later)!!).map { it.id })

        // The lent lists: newest first, the month's only in its month.
        assertEquals(listOf(fromAdded, fromIgnored, fromWaiting), expenses.observeSetAsideMonth(november).first().ids())
        assertEquals(listOf(october), expenses.observeSetAsideMonth(YearMonth.of(2026, 10)).first().ids())
        assertEquals(listOf(fromAdded, fromIgnored, fromWaiting, october), expenses.observeLatestSetAside(10).first().ids())
        assertEquals(listOf(fromAdded, fromIgnored), expenses.observeLatestSetAside(2).first().ids())
    }

    @Test fun aMonthWithOnlyALentPaymentHasNoFirstAddedDay() = runTest {
        lend(payment(250_000, nov(16)))
        assertNull(expenses.observeFirstAddedDay().first())
        assertNull(expenses.observeFirstAddedMonth().first())
    }

    @Test fun aLentCardPaymentStaysInItsCardsBillView() = runTest {
        val card = test.accounts.findOrCreate("HDFC Bank", AccountType.CREDIT_CARD, "4521").account
        val id = payment(250_000, nov(16), accountId = card.id)
        lend(id)
        assertEquals(listOf(id), expenses.observeOnAccount(card.id, nov(1), nov(30)).first().map { it.id })
    }

    @Test fun notLentCountsAnAddedPaymentAgain() = runTest {
        val id = payment(250_000, nov(16))
        val loan = lend(id)
        assertEquals(0L, expenses.observeMonthTotal(november).first())
        test.loans.deleteLoan(loan)
        assertEquals(250_000L, expenses.observeMonthTotal(november).first())
        assertTrue(expenses.observeLatestSetAside(10).first().isEmpty())
    }

    @Test fun statisticsAndSplitCountNothingLent() {
        val lent = Expense(
            amountMinor = 250_000, direction = Direction.DEBIT, counterparty = "Priya Nair", category = Category.FOOD,
            occurredAt = nov(16), source = ExpenseSource.SMS, status = ExpenseStatus.LENT,
        )
        // Statistics (every view and Export as CSV read rows through this rule).
        assertFalse(StatsBuilder.counts(lent))
        assertTrue(StatsBuilder.counts(lent.copy(status = ExpenseStatus.ADDED)))
        // Expense detail never offers to split a lent payment.
        val shown = PaymentSamples.expenseDetailCardBill as ExpenseDetailUiState.Shown
        val food = shown.copy(details = shown.details.copy(category = Category.FOOD))
        assertTrue(food.canSplit)
        assertFalse(food.copy(details = food.details.copy(status = ExpenseStatus.LENT)).canSplit)
    }
}
