package com.expenses.app.cardbill

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CardBill
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.AppSettings
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.ingest.InboxSms
import com.expenses.app.ingest.NotificationPost
import com.expenses.app.sms.SmsIngestPipeline
import com.expenses.parser.AppKind
import com.expenses.parser.AppNotification
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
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
 * What a payment notification does to a card bill (1.0.0, docs/card-bills.md D13, D27): nothing by itself. The bill of
 * ₹12,345 on the HDFC card 5566, due 21 Nov, stays open and is reminded about until the person adds the payment or the
 * bank's SMS comes.
 */
@RunWith(RobolectricTestRunner::class)
class CardBillFromNotificationTest {
    private val test = TestDatabase()
    private val settings = MutableStateFlow(AppSettings(onboardingDone = true, trackingMode = TrackingMode.SMS))
    private val pipeline = SmsIngestPipeline(
        parser = SmsParser(),
        transactions = RoomTransactionRunner(test.db),
        expenses = test.expenses,
        accounts = test.accounts,
        cardBills = test.cardBills,
        reviews = test.reviews,
        readSms = test.readSms,
        clock = test.clock,
        parsing = Dispatchers.Unconfined,
        readNotifications = test.readNotifications,
    )
    private val reader = CardBillReader(
        test.cardBills, test.accounts, test.expenses, { flowOf(emptyList()) }, flowOf(false), settings, TestZone,
    )

    @After fun close() = test.close()

    private suspend fun bill(): Long {
        val card = test.db.accountDao().insert(
            Account(bank = "HDFC Bank", type = AccountType.CREDIT_CARD, last4 = "5566", firstSeenAt = nov(1)),
        )
        return test.cardBills.upsert(
            CardBill(
                accountId = card, bank = "HDFC Bank", cardLast4 = "5566", totalDueMinor = 1_234_500, minimumDueMinor = 62_000,
                dueDate = LocalDate.of(2026, 11, 21), receivedAt = nov(1, 10), smsId = 1,
            ),
        )
    }

    private suspend fun paidOn(bill: Long): LocalDate? = reader.observeBill(bill).first()!!.paidOn

    private suspend fun posted(app: String, key: String, title: String, text: String, at: Instant, kind: AppKind): List<Expense> {
        val result = pipeline.ingestNotification(NotificationPost(app, key, at.toEpochMilli(), AppNotification(kind, null, title, text, at.toEpochMilli())))
        return result.detected + result.credits
    }

    private suspend fun bankSms(body: String, at: Instant) =
        pipeline.ingest(listOf(InboxSms(at.toEpochMilli(), SmsMessage("VM-HDFCBK", body, at.toEpochMilli()))))

    @Test fun aWaitingOrIgnoredPaymentOfAnAlertClosesNoBill() = runTest {
        val bill = bill()
        val offer = "Rs.12,345 paid towards your HDFC Bank Credit Card XX5566 earns 500 points\nPay your bill in full today"
        val email = posted(GMAIL, "m1", "HDFC Bank", offer, nov(16, 9, 0), AppKind.EMAIL).single()
        assertEquals(Category.CARD_BILL, email.category)
        assertEquals("5566", email.paysCardLast4)
        assertNull(paidOn(bill))
        test.expenses.ignore(email.id)
        assertNull(paidOn(bill))

        val cred = posted(CRED, "k1", "₹12,345 paid towards your HDFC Bank credit card", "", nov(17, 9, 0), AppKind.PAYMENT_APP).single()
        assertNull(paidOn(bill))
        assertNull(reader.observeBillPaidBy(cred.id).first())
        assertTrue(test.expenses.observeCardBillPayments(nov(1), nov(30)).first().isEmpty())
        assertEquals(listOf(bill), reader.observeHomeBills(flowOf(LocalDate.of(2026, 11, 17))).first().map { it.billId })

        // The person says it was paid.
        test.expenses.add(cred.id, Category.CARD_BILL)
        assertEquals(LocalDate.of(2026, 11, 17), paidOn(bill))
        assertEquals(bill, reader.observeBillPaidBy(cred.id).first()?.bill?.id)
    }

    @Test fun theBanksSmsOfItClosesTheBill() = runTest {
        val bill = bill()
        val cred = posted(CRED, "k1", "₹12,345 paid towards your HDFC Bank credit card", "", nov(17, 9, 0), AppKind.PAYMENT_APP).single()

        bankSms("Rs 12,345.00 debited from A/c XX4521 towards credit card payment of card XX5566 on 17-11-26", nov(17, 9, 1))

        assertEquals(ExpenseStatus.DETECTED, test.expenses.get(cred.id)!!.status)
        assertEquals("VM-HDFCBK", test.expenses.get(cred.id)!!.smsSender)
        assertEquals(LocalDate.of(2026, 11, 17), paidOn(bill))
    }

    /** The card's own "payment received" the same: an email, which anyone can send, closes nothing; the bank's SMS does. */
    @Test fun aReceivedPaymentCountsOnlyFromAnSms() = runTest {
        val bill = bill()
        val text = "Dear Customer,\n\nPayment of Rs.12,345.00 has been received on your HDFC Bank Credit Card ending 5566 on 17-11-26."
        val email = posted(GMAIL, "m1", "HDFC Bank InstaAlerts", text, nov(17, 9, 0), AppKind.EMAIL).single()
        assertNull(paidOn(bill))

        bankSms("Payment of Rs 12,345.00 has been received on your HDFC Bank Credit Card ending 5566 on 17-11-26. -HDFC Bank", nov(17, 9, 1))

        assertEquals("VM-HDFCBK", test.expenses.get(email.id)!!.smsSender)
        assertEquals(LocalDate.of(2026, 11, 17), paidOn(bill))
    }

    private companion object {
        const val GMAIL = "com.google.android.gm"
        const val CRED = "com.dreamplug.androidapp"
    }
}
