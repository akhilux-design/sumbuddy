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

    /** The HDFC Millennia card itself (bill [hdfc]). */
    private val hdfcCard =
        Account(id = 1, bank = "HDFC Bank", type = AccountType.CREDIT_CARD, last4 = "2217", firstSeenAt = at(10, 1))

    /** [CardBillMath.matchPayments] for [payments] made from [account] (the bank account unless said). */
    private fun match(bills: List<MatchableBill>, payments: List<Expense>, account: Account = bank) =
        CardBillMath.matchPayments(bills, payments.map { ExpenseWithAccount(it, account) }, zone)

    /** The card's own "payment received" credit. */
    private fun credit(amount: Long, day: Int, accountId: Long = 1) = Expense(
        id = nextId++, amountMinor = amount, direction = Direction.CREDIT, counterparty = null, category = Category.OTHER,
        occurredAt = at(11, day), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, accountId = accountId,
    )

    // ---- Which bill a payment pays ----

    @Test fun cardDigitsPickTheCardEvenWhenAnotherBillIsTheOnlyOpenOne() {
        val p = payment(1_000_000, 18, digits = "2217")
        assertEquals(mapOf(p.id to 1L), match(matchable(hdfc, icici), listOf(p)))
    }

    @Test fun ofTwoBillsOfOneCardInTimeTheLaterTakesIt() {
        // A second statement of HDFC inside the first bill's days: ₹12,450 due 22 Nov, read on 2 Nov.
        val newer = hdfc.copy(id = 4, totalDueMinor = 1_245_000, dueDate = nov(22), receivedAt = at(11, 2), smsId = 4)
        val withDigits = payment(1_245_000, 18, digits = "2217")
        assertEquals(mapOf(withDigits.id to 4L), match(matchable(hdfc, newer), listOf(withDigits)))
        // Without digits the older bill is no candidate either: the newer one is the only open bill.
        val plain = payment(500_000, 18)
        assertEquals(mapOf(plain.id to 4L), match(matchable(hdfc, newer), listOf(plain)))
    }

    @Test fun digitsOfAnUnknownCardMatchNothing() {
        val p = payment(2_430_000, 18, digits = "9012")
        assertTrue(match(matchable(hdfc, icici), listOf(p)).isEmpty())
    }

    @Test fun digitsOfACardWhoseBillIsNotInTimeMatchNothing() {
        // 30 Nov is past HDFC's 28 Nov: the digits name it, so no other bill takes the payment.
        val p = payment(2_430_000, 30, digits = "2217")
        assertTrue(match(matchable(hdfc, icici), listOf(p)).isEmpty())
    }

    @Test fun withoutDigitsTheOnlyOpenBillInTimeTakesIt() {
        val p = payment(1_200_000, 18)
        assertEquals(mapOf(p.id to 1L), match(matchable(hdfc), listOf(p)))
        // On 2 Nov only HDFC's window holds the date (ICICI's starts on 4 Nov).
        val early = payment(1_200_000, 2)
        assertEquals(mapOf(early.id to 1L), match(matchable(hdfc, icici), listOf(early)))
    }

    @Test fun withTwoOpenBillsOnlyAnExactAmountDecides() {
        val exact = payment(648_000, 18)
        assertEquals(mapOf(exact.id to 2L), match(matchable(hdfc, icici), listOf(exact)))
        val other = payment(1_200_000, 18)
        assertTrue(match(matchable(hdfc, icici), listOf(other)).isEmpty())
    }

    @Test fun twoBillsOfTheSameAmountMatchNothing() {
        val twin = icici.copy(id = 3, accountId = 3, cardLast4 = "7788", totalDueMinor = 2_430_000)
        assertTrue(match(matchable(hdfc, twin), listOf(payment(2_430_000, 18))).isEmpty())
    }

    @Test fun aBillMarkedPaidOnAnEarlierDayIsNotOpen() {
        val marked = hdfc.copy(markedPaidOn = nov(10))
        val p = payment(1_200_000, 18)
        assertEquals(mapOf(p.id to 2L), match(matchable(marked, icici), listOf(p)))
        // Marked the same day: the payment may be that very money, so both stay open and nothing is guessed.
        val sameDay = hdfc.copy(markedPaidOn = nov(18))
        assertTrue(match(matchable(sameDay, icici), listOf(payment(1_200_000, 18))).isEmpty())
    }

    @Test fun aPaymentOfExactlyABillMarkedEarlierIsUnclearAndPaysNothing() {
        // Marked paid from the reminder on 18 Nov, then the ₹24,300 leaves by UPI to CRED on 19 Nov without digits:
        // it is most likely HDFC's own money, so ICICI, the only open bill, must not be closed by it.
        val marked = hdfc.copy(markedPaidOn = nov(18))
        assertTrue(match(matchable(marked, icici), listOf(payment(2_430_000, 19))).isEmpty())
        // Rule (3) is not used either: another open bill of the same total is no clearer.
        val twin = icici.copy(id = 3, accountId = 3, cardLast4 = "7788", totalDueMinor = 2_430_000)
        assertTrue(match(matchable(marked, twin, icici), listOf(payment(2_430_000, 19))).isEmpty())
        // A bill closed by earlier payments is the same: a second ₹24,300 may be the same money seen twice.
        val first = payment(2_430_000, 10, digits = "2217")
        val again = payment(2_430_000, 18)
        assertEquals(mapOf(first.id to 1L), match(matchable(hdfc, icici), listOf(first, again)))
        // Card digits still decide.
        val withDigits = payment(2_430_000, 19, digits = "5566")
        assertEquals(mapOf(withDigits.id to 2L), match(matchable(marked, icici), listOf(withDigits)))
    }

    @Test fun aBillEarlierPaymentsReachedIsNotOpenAfterThatDay() {
        val first = payment(2_430_000, 10, digits = "2217")
        val second = payment(500_000, 18)
        val matched = match(matchable(hdfc, icici), listOf(second, first))
        assertEquals(mapOf(first.id to 1L, second.id to 2L), matched)
    }

    @Test fun onlyTheCardBillPaymentsOfThePersonCount() {
        val rows = listOf(
            payment(2_430_000, 18, category = Category.SHOPPING),
            payment(2_430_000, 18, direction = Direction.CREDIT),
            payment(2_430_000, 18, source = ExpenseSource.GROUP),
            payment(2_430_000, 18, undone = true),
        )
        assertTrue(match(matchable(hdfc), rows).isEmpty())
        // Waiting, added and ignored all count.
        val statuses = ExpenseStatus.entries.map { payment(2_430_000, 18, status = it) }
        assertEquals(statuses.size, match(matchable(hdfc), statuses).size)
    }

    @Test fun aPaymentOnTheStatementDayOrAfterTheWindowPaysNothing() {
        val onStatement = payment(2_430_000, 1)
        val late = payment(2_430_000, 29)
        assertTrue(match(matchable(hdfc), listOf(onStatement, late)).isEmpty())
    }

    @Test fun aBillWithoutACardIsNeverMatched() {
        assertTrue(match(matchable(hdfc.copy(accountId = null)), listOf(payment(2_430_000, 18))).isEmpty())
    }

    @Test fun aSpendOnACreditCardNeverPaysItsOwnBill() {
        // Rent paid through CRED RentPay with the HDFC card: guessed Card bill, inside the window, more than the bill,
        // and HDFC's is the only open bill. A card's own spend never pays a card.
        val rent = payment(3_000_000, 10).copy(accountId = 1)
        assertFalse(CardBillMath.isBillPayment(rent, hdfcCard))
        assertTrue(match(matchable(hdfc), listOf(rent), account = hdfcCard).isEmpty())
        assertNull(CardBillMath.paid(hdfc, emptyList(), emptyList(), zone))
    }

    @Test fun aSpendOnACreditCardNeverPaysAnotherCardsBillEither() {
        // With two cards, leaving out only the card's own bill would push the spend onto the other one.
        val exactlyIcici = payment(648_000, 10).copy(accountId = 1)
        val onlyIciciOpen = payment(300_000, 29).copy(accountId = 1)
        assertTrue(match(matchable(hdfc, icici), listOf(exactlyIcici, onlyIciciOpen), account = hdfcCard).isEmpty())
        // The same payment from the bank pays ICICI's bill, the only one open on the 29th.
        assertEquals(mapOf(onlyIciciOpen.id to 2L), match(matchable(hdfc, icici), listOf(onlyIciciOpen)))
    }

    @Test fun anUndatedReminderOfADatedBillIsNoBillToPay() {
        // HDFC's "Rs 24,300 is due on your card" came on 17 Nov with no date: stored as a row of its own, it is the
        // dated bill's reminder (D14). On 30 Nov the dated bill's days are over (28 Nov); the reminder's would run to
        // 24 Dec.
        val reminder = CardBill(3, 1, "HDFC Bank", "2217", 2_430_000, null, null, at(11, 17), smsId = 3)
        assertTrue(CardBillMath.isReminderOfDatedBill(reminder, listOf(hdfc, reminder), zone))
        val p = payment(500_000, 30)
        assertTrue(match(matchable(hdfc, reminder), listOf(p)).isEmpty())
        // Nor does it make another card's bill unclear: ICICI's is the only open one.
        assertEquals(mapOf(p.id to 2L), match(matchable(hdfc, reminder, icici), listOf(p)))
        // An undated statement read after the dated bill's due date is a bill of its own.
        val statement = CardBill(4, 1, "HDFC Bank", "2217", 1_000_000, null, null, at(11, 23), smsId = 4)
        assertFalse(CardBillMath.isReminderOfDatedBill(statement, listOf(hdfc, statement), zone))
        val q = payment(1_000_000, 30)
        assertEquals(mapOf(q.id to 4L), match(matchable(hdfc, statement), listOf(q)))
    }

    @Test fun aSwitchedOffCardsBillTakesNoPaymentButStillMakesTheRulesUnclear() {
        val bills = listOf(MatchableBill(hdfc, "2217", shown = false), MatchableBill(icici, "5566"))
        // Its digits, or the only open bill (3 Nov, before ICICI's statement): no match, as Expense detail says.
        val withDigits = payment(2_430_000, 18, digits = "2217")
        val onlyHiddenOpen = payment(1_000_000, 3)
        val exactlyHidden = payment(2_430_000, 18)
        assertTrue(match(bills, listOf(withDigits, onlyHiddenOpen, exactlyHidden)).isEmpty())
        // While open it still makes "the only open bill" unclear; ICICI's exact amount still tells it.
        val unclear = payment(1_000_000, 18)
        val exactlyIcici = payment(648_000, 18)
        assertEquals(mapOf(exactlyIcici.id to 2L), match(bills, listOf(unclear, exactlyIcici)))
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
        assertEquals(mapOf(debit.id to 1L), match(matchable(hdfc, icici), listOf(debit)))
    }

    // ---- Home's message ----

    @Test fun homeSaysBillMarkedAsPaidOnTheDayAndTheTwoAfter() {
        assertFalse(CardBillMath.showsPaidNotice(nov(18), nov(17)))
        assertTrue(CardBillMath.showsPaidNotice(nov(18), nov(18)))
        assertTrue(CardBillMath.showsPaidNotice(nov(18), nov(20)))
        assertFalse(CardBillMath.showsPaidNotice(nov(18), nov(21)))
    }
}
