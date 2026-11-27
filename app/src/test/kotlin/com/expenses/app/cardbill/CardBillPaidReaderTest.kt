package com.expenses.app.cardbill

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CardBill
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.AppSettings
import com.expenses.app.data.settings.TrackingMode
import com.expenses.parser.Direction
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Card bills closed from stored data (docs/card-bills.md D27 to D30): a bank's Card bill payment closes the matching
 * bill whatever its status, a category changed away opens it again, Mark as paid and Not paid yet, Home's message and
 * its Undo, and which bill Expense detail names.
 */
@RunWith(RobolectricTestRunner::class)
class CardBillPaidReaderTest {
    private val test = TestDatabase()
    private val settings = MutableStateFlow(AppSettings(onboardingDone = true, trackingMode = TrackingMode.SMS))
    private val reader = CardBillReader(
        test.cardBills, test.accounts, test.expenses, { flowOf(emptyList()) }, flowOf(false), settings, TestZone,
    )
    private val today = flowOf(LocalDate.of(2026, 11, 19))

    @After fun close() = test.close()

    private suspend fun card(last4: String, name: String): Long = test.db.accountDao().insert(
        Account(bank = "HDFC Bank", type = AccountType.CREDIT_CARD, last4 = last4, displayName = name, firstSeenAt = nov(1)),
    )

    private suspend fun bankAccount(): Long = test.db.accountDao().insert(
        Account(bank = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", firstSeenAt = nov(1)),
    )

    /** A ₹24,300 bill of [card] due on 21 Nov, first read on 1 Nov. */
    private suspend fun bill(card: Long, last4: String, total: Long = 2_430_000, smsId: Long = card): Long = test.cardBills.upsert(
        CardBill(
            accountId = card, bank = "HDFC Bank", cardLast4 = last4, totalDueMinor = total, minimumDueMinor = 121_500,
            dueDate = LocalDate.of(2026, 11, 21), receivedAt = nov(1, 10), smsId = smsId,
        ),
    )

    /** A bank debit of [amount] on [day] November in the Card bill category. */
    private suspend fun payment(
        account: Long,
        amount: Long = 2_430_000,
        day: Int = 18,
        digits: String? = null,
        status: ExpenseStatus = ExpenseStatus.DETECTED,
    ): Long = test.expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = null, category = Category.CARD_BILL,
            occurredAt = nov(day, 10, 5), source = ExpenseSource.SMS, status = status, accountId = account,
            smsId = 7_000L + day * 10 + amount % 7, smsReceivedAt = nov(day, 10, 5), paysCardLast4 = digits,
        ),
    )

    @Test fun aBankPaymentThatNamesTheCardClosesItsBill() = runTest {
        val hdfc = card("2217", "HDFC Millennia")
        val icici = card("5566", "ICICI Amazon Pay")
        val hdfcBill = bill(hdfc, "2217")
        val iciciBill = bill(icici, "5566", total = 648_000)
        val paymentId = payment(bankAccount(), digits = "2217", status = ExpenseStatus.IGNORED)

        val detail = reader.observeBill(hdfcBill).first()!!
        assertEquals(LocalDate.of(2026, 11, 18), detail.paidOn)
        val how = detail.paidHow as PaidHow.ByPayments
        assertEquals(listOf(paymentId), how.payments.map { it.expense.id })
        assertEquals("4521", how.payments.single().account?.last4)
        assertNull(reader.observeBill(iciciBill).first()!!.paidOn)
        assertEquals(hdfcBill, reader.observeBillPaidBy(paymentId).first()?.bill?.id)
        // Paid, it leaves Home's CARD BILLS and Home says so instead.
        assertEquals(listOf(iciciBill), reader.observeHomeBills(today).first().map { it.billId })
        assertEquals(
            listOf(BillPaidNotice(hdfcBill, "HDFC Millennia", listOf(paymentId))),
            reader.observePaidNotices(today).first(),
        )
    }

    @Test fun aSpendOnTheCardItselfInCardBillPaysNoBill() = runTest {
        // Rent through CRED RentPay with the HDFC card, guessed Card bill: inside the window and more than the bill.
        val hdfc = card("2217", "HDFC Millennia")
        val icici = card("5566", "ICICI Amazon Pay")
        val hdfcBill = bill(hdfc, "2217")
        val iciciBill = bill(icici, "5566", total = 648_000)
        val rent = payment(hdfc, amount = 3_000_000, day = 10)

        assertNull(reader.observeBill(hdfcBill).first()!!.paidOn)
        assertNull(reader.observeBill(iciciBill).first()!!.paidOn)
        assertNull(reader.observeBillPaidBy(rent).first())
        assertTrue(reader.observePaidNotices(today).first().isEmpty())
        assertEquals(setOf(hdfcBill, iciciBill), reader.observeHomeBills(today).first().map { it.billId }.toSet())
    }

    @Test fun aSwitchedOffCardsBillTakesNoPayment() = runTest {
        val hdfc = card("2217", "HDFC Millennia")
        val icici = card("5566", "ICICI Amazon Pay")
        bill(hdfc, "2217")
        val iciciBill = bill(icici, "5566", total = 648_000)
        test.accounts.setTracked(hdfc, false)
        val bankId = bankAccount()
        // HDFC's exact amount and its digits: the bill is hidden, so neither pays it (Expense detail: "Not matched").
        val exactlyHdfc = payment(bankId, amount = 2_430_000, day = 16)
        val withDigits = payment(bankId, amount = 1_000_000, day = 17, digits = "2217")
        val exactlyIcici = payment(bankId, amount = 648_000, day = 18)

        assertNull(reader.observeBillPaidBy(exactlyHdfc).first())
        assertNull(reader.observeBillPaidBy(withDigits).first())
        assertEquals(iciciBill, reader.observeBillPaidBy(exactlyIcici).first()?.bill?.id)
    }

    @Test fun aCategoryChangedAwayOpensTheBillAgain() = runTest {
        val hdfc = card("2217", "HDFC Millennia")
        val id = bill(hdfc, "2217")
        val paymentId = payment(bankAccount())
        assertEquals(LocalDate.of(2026, 11, 18), reader.observeBill(id).first()!!.paidOn)

        test.expenses.setCategory(paymentId, Category.SHOPPING)
        assertNull(reader.observeBill(id).first()!!.paidOn)
        assertNull(reader.observeBillPaidBy(paymentId).first())
        assertEquals(listOf(id), reader.observeHomeBills(today).first().map { it.billId })
    }

    @Test fun undoOnHomeSaysThePaymentPaidNoBill() = runTest {
        val hdfc = card("2217", "HDFC Millennia")
        val id = bill(hdfc, "2217")
        val paymentId = payment(bankAccount())
        val notice = reader.observePaidNotices(today).first().single()

        test.expenses.undoBillMatch(notice.paymentIds)
        assertTrue(test.expenses.get(paymentId)!!.billMatchUndone)
        assertNull(reader.observeBill(id).first()!!.paidOn)
        assertTrue(reader.observePaidNotices(today).first().isEmpty())
        assertNull(reader.observeBillPaidBy(paymentId).first())
        assertEquals(listOf(id), reader.observeHomeBills(today).first().map { it.billId })
    }

    @Test fun homeSaysItOnlyForThreeDays() = runTest {
        val hdfc = card("2217", "HDFC Millennia")
        bill(hdfc, "2217")
        payment(bankAccount(), day = 12)
        assertTrue(reader.observePaidNotices(flowOf(LocalDate.of(2026, 11, 14))).first().isNotEmpty())
        assertTrue(reader.observePaidNotices(flowOf(LocalDate.of(2026, 11, 15))).first().isEmpty())
    }

    @Test fun markAsPaidAndNotPaidYet() = runTest {
        val hdfc = card("2217", "HDFC Millennia")
        val id = bill(hdfc, "2217")
        test.cardBills.setMarkedPaid(id, LocalDate.of(2026, 11, 16))
        val marked = reader.observeBill(id).first()!!
        assertEquals(LocalDate.of(2026, 11, 16), marked.paidOn)
        assertEquals(PaidHow.ByYou, marked.paidHow)
        assertTrue(reader.observeHomeBills(today).first().isEmpty())
        // A bill the person marked gets no "Bill marked as paid" message: they did it themselves.
        assertTrue(reader.observePaidNotices(today).first().isEmpty())

        test.cardBills.setMarkedPaid(id, null)
        assertNull(reader.observeBill(id).first()!!.paidOn)
        assertEquals(listOf(id), reader.observeHomeBills(today).first().map { it.billId })
    }

    @Test fun aPaymentWithoutDigitsWithTwoBillsOpenNeedsTheExactAmount() = runTest {
        val bankId = bankAccount()
        val hdfc = card("2217", "HDFC Millennia")
        val icici = card("5566", "ICICI Amazon Pay")
        bill(hdfc, "2217")
        val iciciBill = bill(icici, "5566", total = 648_000)
        // Both bills are open on the 16th: ₹12,000 is neither. On the 17th ₹6,480 is exactly ICICI's.
        val unmatched = payment(bankId, amount = 1_200_000, day = 16)
        val exact = payment(bankId, amount = 648_000, day = 17)

        assertNull(reader.observeBillPaidBy(unmatched).first())
        assertEquals(iciciBill, reader.observeBillPaidBy(exact).first()?.bill?.id)
        assertEquals(LocalDate.of(2026, 11, 17), reader.observeBill(iciciBill).first()!!.paidOn)
    }
}
