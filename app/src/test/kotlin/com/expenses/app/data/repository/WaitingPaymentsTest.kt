package com.expenses.app.data.repository

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.parser.Direction
import java.time.Instant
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

/** The Review payments side of [ExpenseRepository]: the waiting stack, Add all, Ignore and Undo. */
@RunWith(RobolectricTestRunner::class)
class WaitingPaymentsTest {
    private val test = TestDatabase()
    private val repo = test.expenses
    private val november = YearMonth.of(2026, 11)

    @After fun close() = test.close()

    private fun sms(
        amountMinor: Long,
        at: Instant = nov(10),
        direction: Direction = Direction.DEBIT,
        status: ExpenseStatus = ExpenseStatus.DETECTED,
        category: Category = Category.FOOD,
        accountId: Long? = null,
        smsId: Long? = null,
    ) = Expense(
        amountMinor = amountMinor,
        direction = direction,
        counterparty = "Swiggy",
        category = category,
        occurredAt = at,
        source = ExpenseSource.SMS,
        status = status,
        paidWith = PaidWith.UPI,
        accountId = accountId,
        smsId = smsId,
        smsReceivedAt = at,
        originalMessage = "Rs.$amountMinor debited",
    )

    @Test fun waitingIsOldestFirstDebitsOfTrackedAccountsOnly() = runTest {
        val tracked = test.accounts.findOrCreate("HDFC Bank", AccountType.CREDIT_CARD, "4521").account
        val off = test.accounts.findOrCreate("SBI", AccountType.BANK_ACCOUNT, "0034").account
        test.accounts.setTracked(off.id, false)
        val newest = repo.insert(sms(300, at = nov(12)))
        val oldest = repo.insert(sms(100, at = nov(9), accountId = tracked.id))
        val middle = repo.insert(sms(200, at = nov(10)))
        repo.insert(sms(400, at = nov(8), direction = Direction.CREDIT))
        repo.insert(sms(500, at = nov(8), accountId = off.id))
        repo.insert(sms(600, at = nov(8), status = ExpenseStatus.ADDED))
        repo.insert(sms(700, at = nov(8), status = ExpenseStatus.IGNORED))

        val waiting = repo.observeWaiting().first()
        assertEquals(listOf(oldest, middle, newest), waiting.map { it.expense.id })
        assertEquals("HDFC Bank", waiting[0].account?.bank)
    }

    @Test fun addWaitingAddsEachWithItsCategoryInOneGo() = runTest {
        val food = repo.insert(sms(100, category = Category.FOOD))
        val travel = repo.insert(sms(200, at = nov(11), category = Category.TRAVEL))
        val credit = repo.insert(sms(400, direction = Direction.CREDIT))
        val ignored = repo.insert(sms(800, status = ExpenseStatus.IGNORED))

        val added = repo.addWaiting(listOf(food, travel, credit, ignored, 999))

        assertEquals(setOf(food, travel), added.toSet())
        assertEquals(ExpenseStatus.ADDED, repo.get(food)!!.status)
        assertEquals(Category.FOOD, repo.get(food)!!.category)
        assertEquals(Category.TRAVEL, repo.get(travel)!!.category)
        assertEquals(ExpenseStatus.IGNORED, repo.get(ignored)!!.status)
        assertEquals(300L, repo.observeMonthTotal(november).first())
        assertTrue(repo.observeWaiting().first().isEmpty())
        // Added payments keep their SMS text for Expense detail.
        assertEquals("Rs.100 debited", repo.get(food)!!.originalMessage)
    }

    @Test fun undoOfAddAllPutsEveryPaymentBackAsItWas() = runTest {
        val first = repo.insert(sms(100, category = Category.GROCERIES))
        val second = repo.insert(sms(200, at = nov(11)))
        val added = repo.addWaiting(listOf(first, second))

        val back = repo.backToWaiting(added)

        assertEquals(added.toSet(), back.toSet())
        assertEquals(listOf(first, second), repo.observeWaiting().first().map { it.expense.id })
        assertEquals(Category.GROCERIES, repo.get(first)!!.category)
        assertEquals(0L, repo.observeMonthTotal(november).first())
    }

    @Test fun ignoreWaitingDropsTextAndUndoDoesNotBringItBack() = runTest {
        val id = repo.insert(sms(100))

        assertEquals(listOf(id), repo.ignoreWaiting(listOf(id)))
        assertEquals(ExpenseStatus.IGNORED, repo.get(id)!!.status)
        assertNull(repo.get(id)!!.originalMessage)

        repo.backToWaiting(listOf(id))
        assertEquals(ExpenseStatus.DETECTED, repo.get(id)!!.status)
        assertNull(repo.get(id)!!.originalMessage)
    }

    @Test fun decisionsLeaveAlonePaymentsNoLongerWaiting() = runTest {
        val handledElsewhere = repo.insert(sms(100))
        repo.add(handledElsewhere, Category.FUN)

        assertTrue(repo.ignoreWaiting(listOf(handledElsewhere)).isEmpty())
        assertEquals(ExpenseStatus.ADDED, repo.get(handledElsewhere)!!.status)

        // Undo touches only payments read from SMS that were decided, never a manual expense or a waiting one.
        val manual = repo.addManual(500, "Chai", Category.FOOD)
        val waiting = repo.insert(sms(200, at = nov(11)))
        assertEquals(emptyList<Long>(), repo.backToWaiting(listOf(manual, waiting)))
        assertEquals(ExpenseStatus.ADDED, repo.get(manual)!!.status)
    }

    @Test fun duplicateRulesStillSeeDecidedPayments() = runTest {
        val id = repo.insert(sms(45_000, smsId = 7))
        repo.addWaiting(listOf(id))

        val copies = repo.findPossibleCopies(Direction.DEBIT, 45_000, Expense.INR, nov(10).plusSeconds(600), null)
        assertEquals(listOf(id), copies.map { it.id })
    }

    @Test fun manyIdsAreSplitIntoChunks() = runTest {
        val ids = (1..1_000).map { repo.insert(sms(it.toLong(), at = nov(1).plusSeconds(it.toLong()))) }

        assertEquals(1_000, repo.addWaiting(ids).size)
        assertTrue(repo.observeWaiting().first().isEmpty())
        assertEquals(1_000, repo.backToWaiting(ids).size)
        assertEquals(1_000, repo.observeWaiting().first().size)
    }

    @Test fun editWaitingChangesTheDetailsButNotTheDecisionOrWhatTheSmsSaid() = runTest {
        val tracked = test.accounts.findOrCreate("HDFC Bank", AccountType.CREDIT_CARD, "4521").account
        val id = repo.insert(sms(45_000, at = nov(10, 21, 12), accountId = tracked.id, smsId = 9))
        val before = repo.get(id)!!

        assertTrue(repo.editWaiting(id, " Swiggy Instamart ", Category.GROCERIES, ExpenseScope.FAMILY, " Friday dinner ", false))

        val after = repo.get(id)!!
        assertEquals("Swiggy Instamart", after.counterparty)
        assertEquals(Category.GROCERIES, after.category)
        assertEquals(ExpenseScope.FAMILY, after.scope)
        assertEquals("Friday dinner", after.note)
        // Still waiting, with the amount, time, account and SMS as they were.
        assertEquals(ExpenseStatus.DETECTED, after.status)
        assertEquals(before.copy(counterparty = after.counterparty, category = after.category, scope = after.scope, note = after.note), after)
        assertEquals(listOf(id), repo.observeWaiting().first().map { it.expense.id })
        // "Do this every time" was off: no rule (one would remember Family).
        assertEquals(ExpenseScope.ME, repo.guessScope("Swiggy Instamart"))
    }

    @Test fun editWaitingKeepsAnUntouchedPayeeAndClearsABlankNote() = runTest {
        val upiOnly = repo.insert(sms(20_000).copy(counterparty = null, counterpartyVpa = "rahul@okaxis", note = "old"))

        assertTrue(repo.editWaiting(upiOnly, payee = null, Category.TRAVEL, ExpenseScope.ME, note = "  ", alwaysThisCategory = false))

        val row = repo.get(upiOnly)!!
        // The payee was not typed: it is still known only by its UPI ID, not turned into a name.
        assertNull(row.counterparty)
        assertEquals("rahul@okaxis", row.counterpartyVpa)
        assertNull(row.note)
        assertEquals(Category.TRAVEL, row.category)

        // A payee cleared to blank leaves no name either.
        val named = repo.insert(sms(30_000, at = nov(11)))
        assertTrue(repo.editWaiting(named, payee = " ", Category.FOOD, ExpenseScope.ME, note = null, alwaysThisCategory = false))
        assertNull(repo.get(named)!!.counterparty)
    }

    @Test fun editWaitingWithDoThisEveryTimeRemembersTheCategoryAndScope() = runTest {
        val id = repo.insert(sms(45_000))

        assertTrue(repo.editWaiting(id, payee = null, Category.FUN, ExpenseScope.FAMILY, note = null, alwaysThisCategory = true))

        assertEquals(Category.FUN, repo.guessCategory("SWIGGY"))
        assertEquals(ExpenseScope.FAMILY, repo.guessScope("Swiggy"))
        // No payee, no rule.
        val nameless = repo.insert(sms(10_000, at = nov(11)).copy(counterparty = null))
        assertTrue(repo.editWaiting(nameless, payee = null, Category.TRAVEL, ExpenseScope.ME, note = null, alwaysThisCategory = true))
        assertEquals(Category.FUN, repo.guessCategory("Swiggy"))
    }

    @Test fun doThisEveryTimeOnAPayeeKnownOnlyByItsUpiIdIsKeptForThatUpiId() = runTest {
        // The sheet shows "abc@ybl" in Paid to and "abc@ybl is always Food"; the person leaves Paid to as it is.
        val upiOnly = repo.insert(sms(20_000).copy(counterparty = null, counterpartyVpa = "abc@ybl"))

        assertTrue(repo.editWaiting(upiOnly, payee = null, Category.FUN, ExpenseScope.FAMILY, note = null, alwaysThisCategory = true))

        // The payee stays a UPI ID, not a name, and the rule is kept for that UPI ID.
        assertNull(repo.get(upiOnly)!!.counterparty)
        // A new payment known only by that UPI ID gets the category and waits as Family.
        assertEquals(Category.FUN, repo.guessCategory(null, "abc@ybl"))
        assertEquals(ExpenseScope.FAMILY, repo.guessScope(null, "abc@ybl"))
        // So does one whose SMS also prints a name the person has no rule for.
        assertEquals(Category.FUN, repo.guessCategory("ABC Stores", "abc@ybl"))
        assertEquals(ExpenseScope.FAMILY, repo.guessScope("ABC Stores", "abc@ybl"))
        // A rule for the name comes first.
        repo.rememberCategory("ABC Stores", Category.GROCERIES, ExpenseScope.ME)
        assertEquals(Category.GROCERIES, repo.guessCategory("ABC Stores", "abc@ybl"))
        assertEquals(ExpenseScope.ME, repo.guessScope("ABC Stores", "abc@ybl"))
        // Another UPI ID is not touched.
        assertEquals(Category.OTHER, repo.guessCategory(null, "xyz@ybl"))
        assertEquals(ExpenseScope.ME, repo.guessScope(null, "xyz@ybl"))
    }

    @Test fun doThisEveryTimeAfterClearingTheNameIsKeptForTheUpiIdThePaymentShows() = runTest {
        val named = repo.insert(sms(20_000).copy(counterpartyVpa = "swiggy.food@icici"))

        assertTrue(repo.editWaiting(named, payee = " ", Category.FUN, ExpenseScope.ME, note = null, alwaysThisCategory = true))

        assertNull(repo.get(named)!!.counterparty)
        assertEquals(Category.FUN, repo.guessCategory(null, "swiggy.food@icici"))
        // Nothing was kept for the name that was cleared.
        assertEquals(Category.FOOD, repo.guessCategory("Swiggy"))
    }

    @Test fun editWaitingLeavesAPaymentDecidedElsewhereAlone() = runTest {
        val added = repo.insert(sms(45_000))
        repo.add(added, Category.FOOD)
        val ignored = repo.insert(sms(10_000, at = nov(11)))
        repo.ignore(ignored)
        val moneyIn = repo.insert(sms(5_000, at = nov(12), direction = Direction.CREDIT, status = ExpenseStatus.DETECTED))

        assertFalse(repo.editWaiting(added, "Zomato", Category.FUN, ExpenseScope.FAMILY, "x", alwaysThisCategory = true))
        assertFalse(repo.editWaiting(ignored, "Zomato", Category.FUN, ExpenseScope.FAMILY, "x", alwaysThisCategory = false))
        assertFalse(repo.editWaiting(moneyIn, "Zomato", Category.FUN, ExpenseScope.FAMILY, "x", alwaysThisCategory = false))
        assertFalse(repo.editWaiting(999, "Zomato", Category.FUN, ExpenseScope.FAMILY, "x", alwaysThisCategory = false))

        val row = repo.get(added)!!
        assertEquals("Swiggy", row.counterparty)
        assertEquals(Category.FOOD, row.category)
        assertEquals(ExpenseScope.ME, row.scope)
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(Category.FOOD, repo.get(ignored)!!.category)
        assertEquals(Direction.CREDIT, repo.get(moneyIn)!!.direction)
        assertEquals("Swiggy", repo.get(moneyIn)!!.counterparty)
        // Nothing was remembered for a payment that was not edited.
        assertEquals(ExpenseScope.ME, repo.guessScope("Zomato"))
    }
}
