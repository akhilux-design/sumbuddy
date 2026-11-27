package com.expenses.app.sms

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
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
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A bank's debit that names the credit card it pays (docs/card-bills.md D27): stored as a Card bill payment with the
 * card's digits, named after the card when the card is known, and the digits survive Ignore.
 */
@RunWith(RobolectricTestRunner::class)
class CardBillPaymentIngestTest {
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

    private fun sms(id: Long, body: String, at: Instant) =
        InboxSms(providerId = id, message = SmsMessage(sender = "VM-HDFCBK", body = body, receivedAtMillis = at.toEpochMilli()))

    @Test fun aDebitThatNamesTheCardIsACardBillPaymentNamedAfterTheCard() = runTest {
        test.db.accountDao().insert(
            Account(bank = "HDFC Bank", type = AccountType.CREDIT_CARD, last4 = "2217", displayName = "HDFC Millennia", firstSeenAt = nov(1)),
        )
        val stored = pipeline.ingest(listOf(sms(1, PAYS_CARD, nov(18, 10, 5)))).detected.single()

        assertEquals(Category.CARD_BILL, stored.category)
        assertEquals("2217", stored.paysCardLast4)
        assertEquals("HDFC Millennia ••2217", stored.counterparty)
        assertEquals(ExpenseStatus.DETECTED, stored.status)

        // Ignore drops the SMS text but keeps the digits: an ignored payment still closes its bill.
        test.expenses.ignore(stored.id)
        val ignored = test.expenses.get(stored.id)!!
        assertNull(ignored.originalMessage)
        assertEquals("2217", ignored.paysCardLast4)
    }

    @Test fun anUnknownCardLeavesThePayeeUnnamed() = runTest {
        val stored = pipeline.ingest(listOf(sms(1, PAYS_CARD, nov(18, 10, 5)))).detected.single()
        assertEquals(Category.CARD_BILL, stored.category)
        assertEquals("2217", stored.paysCardLast4)
        assertNull(stored.counterparty)
    }

    @Test fun aCredPaymentIsGuessedAsACardBillWithoutDigits() = runTest {
        val stored = pipeline.ingest(listOf(sms(1, CRED, nov(18, 10, 5)))).detected.single()
        assertEquals(Category.CARD_BILL, stored.category)
        assertNull(stored.paysCardLast4)
    }

    @Test fun anOrdinarySpendNamesNoCard() = runTest {
        val stored = pipeline.ingest(listOf(sms(1, SPEND, nov(18, 10, 5)))).detected.single()
        assertNull(stored.paysCardLast4)
        assertEquals(Category.FOOD, stored.category)
    }

    private companion object {
        const val PAYS_CARD = "Rs 24,300.00 debited from A/c XX4521 towards credit card payment of card XX2217 on 18-11-26"
        const val CRED = "Rs 12,000.00 debited from A/c XX4521 to VPA cred.club@axisb on 18-11-26"
        const val SPEND = "Rs.450.00 debited from A/c XX4521 to VPA swiggy@icici on 18-11-26. UPI Ref 632045671234"
    }
}
