package com.expenses.app.data.repository

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.CannotLend
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.PayBackRefusal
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
 * A rupee payment moved to another currency (MOVED, 1.0.0; build/keep/v1.0.0/spec-G.md b9, plan-1.0.md 1.4) is not
 * spending anywhere: the twin of [com.expenses.app.lend.GaveBackIsNotSpendingTest] over the same totals and lists.
 */
@RunWith(RobolectricTestRunner::class)
class MovedIsNotSpendingTest {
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
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = "Airbnb", category = Category.TRAVEL, occurredAt = at,
            source = ExpenseSource.SMS, status = status, paidWith = PaidWith.CARD, smsId = nextSms++, smsReceivedAt = at, scope = scope,
            accountId = accountId,
        ),
    )

    private suspend fun move(id: Long) = assertTrue(expenses.markMoved(id, "USD") != null)

    @Test fun aMovedPaymentCountsInNoTotalOfTheMonth() = runTest {
        payment(10_000, nov(10))
        move(payment(250_000, nov(16), status = ExpenseStatus.ADDED, scope = ExpenseScope.FAMILY))
        move(payment(500_000, nov(12), status = ExpenseStatus.DETECTED))

        assertEquals(10_000L, expenses.observeMonthTotal(november).first())
        assertEquals(listOf(10_000L), expenses.observeCategoryTotals(november).first().map { it.totalMinor })
        assertTrue(expenses.observeNotCountedTotals(november).first().isEmpty())
        assertEquals(listOf(10_000L), expenses.observeByDay(november).first().map { it.spentMinor })
        val (from, to) = nov(1) to nov(30)
        assertEquals(0, test.db.expenseDao().observeShareableFamilyCount(LendMath.MAX_AMOUNT_MINOR, from, to).first())
        assertTrue(test.db.expenseDao().findUnlinkedPayments(250_000, nov(1), nov(30)).isEmpty())
    }

    @Test fun aMovedPaymentIsInNoListOfSpendingAndOnlyInTheSetAsideLists() = runTest {
        val added = payment(10_000, nov(10))
        val fromWaiting = payment(500_000, nov(12), status = ExpenseStatus.DETECTED)
        val fromIgnored = payment(70_000, nov(13), status = ExpenseStatus.IGNORED)
        val fromAdded = payment(250_000, nov(16), status = ExpenseStatus.ADDED)
        val october = payment(30_000, LocalDate.of(2026, 10, 20).atStartOfDay(test.clock.zone).toInstant().plusSeconds(3_600))
        listOf(fromWaiting, fromIgnored, fromAdded, october).forEach { move(it) }
        fun List<ExpenseWithAccount>.ids() = map { it.expense.id }

        assertEquals(listOf(added), expenses.observeMonth(november).first().ids())
        assertEquals(listOf(added), expenses.observeAddedBetween(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 30)).first().ids())
        assertEquals(listOf(added), expenses.observeLatest(10).first().ids())
        assertTrue(expenses.observeWaiting().first().isEmpty())
        assertTrue(expenses.observeDetected().first().isEmpty())
        assertTrue(expenses.observeIgnored(10).first().isEmpty())
        val later = payment(5_000, nov(20))
        expenses.add(later, Category.TRAVEL)
        assertEquals(listOf(added), expenses.olderToSamePayee(expenses.get(later)!!).map { it.id })

        assertEquals(listOf(fromAdded, fromIgnored, fromWaiting), expenses.observeSetAsideMonth(november).first().ids())
        assertEquals(listOf(october), expenses.observeSetAsideMonth(YearMonth.of(2026, 10)).first().ids())
        assertEquals(listOf(fromAdded, fromIgnored, fromWaiting, october), expenses.observeLatestSetAside(10).first().ids())
    }

    @Test fun aMonthWithOnlyAMovedPaymentHasNoFirstAddedDay() = runTest {
        move(payment(250_000, nov(16)))
        assertNull(expenses.observeFirstAddedDay().first())
        assertNull(expenses.observeFirstAddedMonth().first())
    }

    @Test fun aMovedCardPaymentStaysInItsCardsBillView() = runTest {
        val card = test.accounts.findOrCreate("HDFC Bank", AccountType.CREDIT_CARD, "4521").account
        val id = payment(250_000, nov(16), accountId = card.id)
        move(id)
        assertEquals(listOf(id), expenses.observeOnAccount(card.id, nov(1), nov(30)).first().map { it.id })
    }

    @Test fun notMovedPutsBackEachPriorStatus() = runTest {
        val added = payment(250_000, nov(16))
        val waiting = payment(40_000, nov(15), status = ExpenseStatus.DETECTED)
        val ignored = payment(30_000, nov(14), status = ExpenseStatus.IGNORED)
        listOf(added, waiting, ignored).forEach { move(it) }
        val stored = expenses.get(added)!!
        assertEquals(ExpenseStatus.MOVED, stored.status)
        assertEquals("USD", stored.movedTo)
        assertEquals(ExpenseStatus.ADDED, stored.statusBeforeMove)
        assertEquals(0L, expenses.observeMonthTotal(november).first())

        listOf(added, waiting, ignored).forEach { assertTrue(expenses.unmarkMoved(it)) }
        assertEquals(ExpenseStatus.ADDED, expenses.get(added)!!.status)
        assertEquals(ExpenseStatus.DETECTED, expenses.get(waiting)!!.status)
        assertEquals(ExpenseStatus.IGNORED, expenses.get(ignored)!!.status)
        assertNull(expenses.get(added)!!.movedTo)
        assertNull(expenses.get(added)!!.statusBeforeMove)
        assertEquals(250_000L, expenses.observeMonthTotal(november).first())
        assertFalse(expenses.unmarkMoved(added))
    }

    @Test fun onlyAWaitingAddedOrIgnoredRupeeDebitOfTheirOwnMoves() = runTest {
        fun row(currency: String = Expense.INR, direction: Direction = Direction.DEBIT, category: Category = Category.FOOD) = Expense(
            amountMinor = 1_000, currency = currency, direction = direction, counterparty = null, category = category, occurredAt = nov(16),
            source = ExpenseSource.MANUAL, status = ExpenseStatus.ADDED,
        )
        val dollars = expenses.insert(row(currency = "USD"))
        val moneyIn = expenses.insert(row(direction = Direction.CREDIT, category = Category.OTHER))
        val cardBill = expenses.insert(row(category = Category.CARD_BILL))
        val rupees = payment(1_000, nov(16))
        assertNull(expenses.markMoved(dollars, "USD"))
        assertNull(expenses.markMoved(moneyIn, "USD"))
        assertNull(expenses.markMoved(cardBill, "USD"))
        assertNull(expenses.markMoved(rupees, "INR"))
        assertEquals(ExpenseStatus.ADDED, expenses.markMoved(rupees, "USD"))
        // Moved once: not again, and neither lent nor paying back until "Not moved".
        assertNull(expenses.markMoved(rupees, "EUR"))
        assertEquals(CannotLend.MOVED, LendMath.whyNotLend(expenses.get(rupees)))
        assertEquals(PayBackRefusal.MOVED, LendMath.whyNotPayBack(expenses.get(rupees), openBorrowedInCurrency = true))
    }

    @Test fun statisticsCountNothingMoved() {
        val moved = Expense(
            amountMinor = 250_000, direction = Direction.DEBIT, counterparty = "Airbnb", category = Category.TRAVEL,
            occurredAt = nov(16), source = ExpenseSource.SMS, status = ExpenseStatus.MOVED, movedTo = "USD",
        )
        assertFalse(StatsBuilder.counts(moved))
        assertFalse(StatsBuilder.counts(moved, "USD"))
    }
}
