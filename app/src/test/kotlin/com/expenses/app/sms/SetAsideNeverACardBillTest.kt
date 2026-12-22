package com.expenses.app.sms

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ingest.InboxSms
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A payment the person set aside, paid back to a friend (GAVE_BACK) or moved to another currency (MOVED), never becomes
 * a Card bill payment when the bank's SMS that names the card comes later and rewrites it (build/keep/v1.0.0/plan-1.0.md
 * 1.4), as a payment already added does not. Made-up SMS only.
 */
@RunWith(RobolectricTestRunner::class)
class SetAsideNeverACardBillTest {
    private val test = TestDatabase()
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
    )

    @After fun close() = test.close()

    @Test fun aPaymentGivenBackKeepsItsCategoryAndStatus() = runTest {
        val app = pipeline.ingest(listOf(sms(1, APP, APP_PAID, nov(18, 10, 4)))).detected.single()
        test.expenses.update(test.expenses.get(app.id)!!.copy(status = ExpenseStatus.GAVE_BACK))

        pipeline.ingest(listOf(sms(2, HDFC, PAYS_CARD, nov(18, 10, 5))))

        val row = test.expenses.get(app.id)!!
        assertEquals(Category.OTHER, row.category)
        assertEquals(ExpenseStatus.GAVE_BACK, row.status)
        // The bank's fields still come in.
        assertEquals(HDFC, row.smsSender)
        assertEquals("2217", row.paysCardLast4)
    }

    @Test fun aPaymentMovedToAnotherCurrencyKeepsItsCategoryAndStatus() = runTest {
        val app = pipeline.ingest(listOf(sms(1, APP, APP_PAID, nov(18, 10, 4)))).detected.single()
        test.expenses.update(
            test.expenses.get(app.id)!!.copy(status = ExpenseStatus.MOVED, movedTo = "USD", statusBeforeMove = ExpenseStatus.DETECTED),
        )

        pipeline.ingest(listOf(sms(2, HDFC, PAYS_CARD, nov(18, 10, 5))))

        val row = test.expenses.get(app.id)!!
        assertEquals(Category.OTHER, row.category)
        assertEquals(ExpenseStatus.MOVED, row.status)
        assertEquals(HDFC, row.smsSender)
    }

    @Test fun aWaitingCopyStillBecomesACardBillPayment() = runTest {
        val app = pipeline.ingest(listOf(sms(1, APP, APP_PAID, nov(18, 10, 4)))).detected.single()

        pipeline.ingest(listOf(sms(2, HDFC, PAYS_CARD, nov(18, 10, 5))))

        assertEquals(Category.CARD_BILL, test.expenses.get(app.id)!!.category)
    }

    private fun sms(id: Long, sender: String, body: String, at: Instant) =
        InboxSms(providerId = id, message = SmsMessage(sender = sender, body = body, receivedAtMillis = at.toEpochMilli()))

    private companion object {
        const val APP = "VM-GPAYIN"
        const val HDFC = "VM-HDFCBK"
        const val APP_PAID = "Paid Rs.24,300.00 to HDFC BANK LTD via UPI. UPI Ref 632045679999."
        const val PAYS_CARD = "Rs 24,300.00 debited from A/c XX4521 towards credit card payment of card XX2217 on 18-11-26"
    }
}
