package com.expenses.app.data.repository

import com.expenses.app.data.model.CardBill
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Storing card bills: a later SMS of the same bill keeps when the bill first came, whether it was reminded and whether
 * the person marked it paid (docs/card-bills.md D7, D28).
 */
@RunWith(RobolectricTestRunner::class)
class CardBillRepositoryTest {
    private val test = TestDatabase()

    @After fun close() = test.close()

    private fun statement(total: Long = 2_430_000, smsId: Long = 10, day: Int = 1) = CardBill(
        accountId = null, bank = "HDFC Bank", cardLast4 = "2217", totalDueMinor = total, minimumDueMinor = 121_500,
        dueDate = LocalDate.of(2026, 11, 21), receivedAt = nov(day), smsId = smsId,
    )

    @Test fun aReminderAfterTheStatementKeepsTheFirstSmsAndTakesTheNewAmount() = runTest {
        val id = test.cardBills.upsert(statement())
        test.cardBills.setRemindedAt(id, nov(18, 9))
        val again = test.cardBills.upsert(statement(total = 2_000_000, smsId = 11, day = 15))
        assertEquals(id, again)
        val stored = test.cardBills.get(id)!!
        assertEquals(2_000_000L, stored.totalDueMinor)
        assertEquals(nov(1), stored.receivedAt)
        assertEquals(10L, stored.smsId)
        assertEquals(nov(18, 9), stored.remindedAt)
        assertEquals(1, test.cardBills.all().size)
    }

    @Test fun aNewBillIsNotReminded() = runTest {
        val id = test.cardBills.upsert(statement())
        assertNull(test.cardBills.get(id)!!.remindedAt)
        assertNull(test.cardBills.get(id)!!.markedPaidOn)
    }

    @Test fun aBanksReminderAfterMarkAsPaidKeepsTheBillPaid() = runTest {
        val id = test.cardBills.upsert(statement())
        test.cardBills.setMarkedPaid(id, LocalDate.of(2026, 11, 16))
        test.cardBills.upsert(statement(smsId = 11, day = 18))
        assertEquals(LocalDate.of(2026, 11, 16), test.cardBills.get(id)!!.markedPaidOn)
        // An older SMS read later ("add older payments") keeps it too.
        test.cardBills.upsert(statement(smsId = 9, day = 1).copy(receivedAt = nov(1).minusSeconds(3600)))
        assertEquals(LocalDate.of(2026, 11, 16), test.cardBills.get(id)!!.markedPaidOn)
        // Not paid yet clears it.
        test.cardBills.setMarkedPaid(id, null)
        assertNull(test.cardBills.get(id)!!.markedPaidOn)
    }
}
