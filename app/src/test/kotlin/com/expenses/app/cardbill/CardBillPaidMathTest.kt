package com.expenses.app.cardbill

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CardBill
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Card bills paid by Card bill payments and by the person's mark (docs/card-bills.md D27 to D30), on plain JVM: which
 * bill a payment pays, when the payments reach it, and that the card's own credit and the bank's debit of the same
 * money are never added together.
 */
class CardBillPaidMathTest {
    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    private fun at(month: Int, day: Int, hour: Int = 12): Instant = LocalDateTime.of(2026, month, day, hour, 0).atZone(zone).toInstant()

    private fun nov(day: Int): LocalDate = LocalDate.of(2026, 11, day)

    /** HDFC Millennia ••2217: ₹24,300 due 21 Nov, statement 1 Nov (window 2 Nov to 28 Nov). */
    private val hdfc = CardBill(1, 1, "HDFC Bank", "2217", 2_430_000, 121_500, nov(21), at(11, 1), smsId = 1)

    /** ICICI Amazon Pay ••5566: ₹6,480 due 28 Nov, statement 3 Nov (window 4 Nov to 5 Dec). */
    private val icici = CardBill(2, 2, "ICICI Bank", "5566", 648_000, 32_400, nov(28), at(11, 3), smsId = 2)

    private fun matchable(vararg bills: CardBill) = bills.map { MatchableBill(it, it.cardLast4) }

    private var nextId = 1L

    private fun payment(
        amount: Long,
        day: Int,
        digits: String? = null,
        category: Category = Category.CARD_BILL,
        status: ExpenseStatus = ExpenseStatus.DETECTED,
        direction: Direction = Direction.DEBIT,
        source: ExpenseSource = ExpenseSource.SMS,
        undone: Boolean = false,
    ) = Expense(
        id = nextId++,
        amountMinor = amount,
        direction = direction,
        counterparty = null,
        category = category,
        occurredAt = at(11, day),
        source = source,
        status = status,
        accountId = 9,
        paysCardLast4 = digits,
        billMatchUndone = undone,
    )

    private val bank = Account(id = 9, bank = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", firstSeenAt = at(10, 1))

    private fun withAccount(vararg rows: Expense) = rows.map { ExpenseWithAccount(it, bank) }

    /** The card's own "payment received" credit. */
    private fun credit(amount: Long, day: Int, accountId: Long = 1) = Expense(
        id = nextId++, amountMinor = amount, direction = Direction.CREDIT, counterparty = null, category = Category.OTHER,
        occurredAt = at(11, day), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, accountId = accountId,
    )

    // ---- Which bill a payment pays ----

    @Test fun cardDigitsPickTheCardEvenWhenAnotherBillIsTheOnlyOpenOne() {
        val p = payment(1_000_000, 18, digits = "2217")
        assertEquals(mapOf(p.id to 1L), CardBillMath.matchPayments(matchable(hdfc, icici), listOf(p), zone))
    }

    @Test fun ofTwoBillsOfOneCardInTimeTheLaterTakesIt() {
        // A second statement of HDFC inside the first bill's days: ₹12,450 due 22 Nov, read on 2 Nov.
        val newer = hdfc.copy(id = 4, totalDueMinor = 1_245_000, dueDate = nov(22), receivedAt = at(11, 2), smsId = 4)
        val withDigits = payment(1_245_000, 18, digits = "2217")
        assertEquals(mapOf(withDigits.id to 4L), CardBillMath.matchPayments(matchable(hdfc, newer), listOf(withDigits), zone))
        // Without digits the older bill is no candidate either: the newer one is the only open bill.
        val plain = payment(500_000, 18)
        assertEquals(mapOf(plain.id to 4L), CardBillMath.matchPayments(matchable(hdfc, newer), listOf(plain), zone))
    }

    @Test fun digitsOfAnUnknownCardMatchNothing() {
        val p = payment(2_430_000, 18, digits = "9012")
        assertTrue(CardBillMath.matchPayments(matchable(hdfc, icici), listOf(p), zone).isEmpty())
    }

    @Test fun digitsOfACardWhoseBillIsNotInTimeMatchNothing() {
        // 30 Nov is past HDFC's 28 Nov: the digits name it, so no other bill takes the payment.
        val p = payment(2_430_000, 30, digits = "2217")
        assertTrue(CardBillMath.matchPayments(matchable(hdfc, icici), listOf(p), zone).isEmpty())
    }

    @Test fun withoutDigitsTheOnlyOpenBillInTimeTakesIt() {
        val p = payment(1_200_000, 18)
        assertEquals(mapOf(p.id to 1L), CardBillMath.matchPayments(matchable(hdfc), listOf(p), zone))
        // On 2 Nov only HDFC's window holds the date (ICICI's starts on 4 Nov).
        val early = payment(1_200_000, 2)
        assertEquals(mapOf(early.id to 1L), CardBillMath.matchPayments(matchable(hdfc, icici), listOf(early), zone))
    }

    @Test fun withTwoOpenBillsOnlyAnExactAmountDecides() {
        val exact = payment(648_000, 18)
        assertEquals(mapOf(exact.id to 2L), CardBillMath.matchPayments(matchable(hdfc, icici), listOf(exact), zone))
        val other = payment(1_200_000, 18)
        assertTrue(CardBillMath.matchPayments(matchable(hdfc, icici), listOf(other), zone).isEmpty())
    }

    @Test fun twoBillsOfTheSameAmountMatchNothing() {
        val twin = icici.copy(id = 3, accountId = 3, cardLast4 = "7788", totalDueMinor = 2_430_000)
        assertTrue(CardBillMath.matchPayments(matchable(hdfc, twin), listOf(payment(2_430_000, 18)), zone).isEmpty())
    }

    @Test fun aBillMarkedPaidOnAnEarlierDayIsNotOpen() {
        val marked = hdfc.copy(markedPaidOn = nov(10))
        val p = payment(1_200_000, 18)
        assertEquals(mapOf(p.id to 2L), CardBillMath.matchPayments(matchable(marked, icici), listOf(p), zone))
        // Marked the same day: the payment may be that very money, so both stay open and nothing is guessed.
        val sameDay = hdfc.copy(markedPaidOn = nov(18))
        assertTrue(CardBillMath.matchPayments(matchable(sameDay, icici), listOf(payment(1_200_000, 18)), zone).isEmpty())
    }

    @Test fun aBillEarlierPaymentsReachedIsNotOpenAfterThatDay() {
        val first = payment(2_430_000, 10, digits = "2217")
        val second = payment(500_000, 18)
        val matched = CardBillMath.matchPayments(matchable(hdfc, icici), listOf(second, first), zone)
        assertEquals(mapOf(first.id to 1L, second.id to 2L), matched)
    }

    @Test fun onlyTheCardBillPaymentsOfThePersonCount() {
        val rows = listOf(
            payment(2_430_000, 18, category = Category.SHOPPING),
            payment(2_430_000, 18, direction = Direction.CREDIT),
            payment(2_430_000, 18, source = ExpenseSource.GROUP),
            payment(2_430_000, 18, undone = true),
        )
        assertTrue(CardBillMath.matchPayments(matchable(hdfc), rows, zone).isEmpty())
        // Waiting, added and ignored all count.
        val statuses = ExpenseStatus.entries.map { payment(2_430_000, 18, status = it) }
        assertEquals(statuses.size, CardBillMath.matchPayments(matchable(hdfc), statuses, zone).size)
    }

    @Test fun aPaymentOnTheStatementDayOrAfterTheWindowPaysNothing() {
        val onStatement = payment(2_430_000, 1)
        val late = payment(2_430_000, 29)
        assertTrue(CardBillMath.matchPayments(matchable(hdfc), listOf(onStatement, late), zone).isEmpty())
    }

    @Test fun aBillWithoutACardIsNeverMatched() {
        assertTrue(CardBillMath.matchPayments(matchable(hdfc.copy(accountId = null)), listOf(payment(2_430_000, 18)), zone).isEmpty())
    }

    // ---- When it is paid ----

    @Test fun partPaymentsCloseTheBillOnTheDayTheyReachIt() {
        val first = payment(1_000_000, 10)
        val second = payment(1_430_000, 18)
        val (on, how) = CardBillMath.paid(hdfc, emptyList(), withAccount(first, second), zone)!!
        assertEquals(nov(18), on)
        assertEquals(listOf(first.id, second.id), (how as PaidHow.ByPayments).payments.map { it.expense.id })
    }

    @Test fun aPartPaymentAloneNeverClosesIt() {
        assertNull(CardBillMath.paid(hdfc, emptyList(), withAccount(payment(121_500, 18)), zone))
    }

    @Test fun theCardsCreditAndTheBanksDebitOfTheSameMoneyAreNotAddedTogether() {
        // Half the bill, seen twice: once as the bank's debit, once as the card's "payment received".
        val paid = CardBillMath.paid(hdfc, listOf(credit(1_215_000, 18)), withAccount(payment(1_215_000, 18)), zone)
        assertNull(paid)
    }

    @Test fun theEarlierWayWinsAndOnTheSameDayThePaymentIsNamed() {
        val sameDay = CardBillMath.paid(hdfc, listOf(credit(2_430_000, 18)), withAccount(payment(2_430_000, 18)), zone)!!
        assertEquals(nov(18), sameDay.first)
        assertTrue(sameDay.second is PaidHow.ByPayments)
        val creditFirst = CardBillMath.paid(hdfc, listOf(credit(2_430_000, 15)), withAccount(payment(2_430_000, 18)), zone)!!
        assertEquals(nov(15) to PaidHow.ByCard, creditFirst)
    }

    @Test fun thePersonsMarkWinsOverEverything() {
        val marked = hdfc.copy(markedPaidOn = nov(20))
        val paid = CardBillMath.paid(marked, listOf(credit(2_430_000, 15)), withAccount(payment(2_430_000, 18)), zone)
        assertEquals(nov(20) to PaidHow.ByYou, paid)
        assertEquals(BillState.Paid(nov(20)), CardBillMath.state(marked, paid?.first, nov(22)))
        assertNull(CardBillMath.reminderAt(marked, live = true, paidOn = paid?.first, remindersOn = true, now = at(11, 18, 10), zone = zone))
    }

    @Test fun theSameMoneySeenTwiceDoesNotPushTheDebitOntoAnotherCard() {
        // CRED pays HDFC: the bank's debit prints no card, and HDFC's own credit arrives the same day. HDFC is still open
        // on that day, so the exact amount tells it, not "the only open bill" (which would have been ICICI).
        val debit = payment(2_430_000, 18)
        assertEquals(mapOf(debit.id to 1L), CardBillMath.matchPayments(matchable(hdfc, icici), listOf(debit), zone))
    }

    // ---- Home's message ----

    @Test fun homeSaysBillMarkedAsPaidOnTheDayAndTheTwoAfter() {
        assertFalse(CardBillMath.showsPaidNotice(nov(18), nov(17)))
        assertTrue(CardBillMath.showsPaidNotice(nov(18), nov(18)))
        assertTrue(CardBillMath.showsPaidNotice(nov(18), nov(20)))
        assertFalse(CardBillMath.showsPaidNotice(nov(18), nov(21)))
    }
}
