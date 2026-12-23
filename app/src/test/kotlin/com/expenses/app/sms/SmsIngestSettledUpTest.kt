package com.expenses.app.sms

import android.app.Application
import com.expenses.app.data.category.Category
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.model.Expense
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.CardBillRepository
import com.expenses.app.data.repository.ReadNotificationRepository
import com.expenses.app.data.repository.ReadSmsRepository
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.G1
import com.expenses.app.groups.G2
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_ME2
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.M_RAHUL2
import com.expenses.app.groups.data.SettleMethod
import com.expenses.app.groups.data.SettlementEntity
import com.expenses.app.groups.data.SyncState
import com.expenses.app.groups.match.SettlementMatcher
import com.expenses.app.groups.match.groupExpense
import com.expenses.app.groups.match.seedGoaWithRahul
import com.expenses.app.ingest.InboxSms
import com.expenses.app.ingest.IngestResult
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A friend paying back never counts by an "Every time" rule, also when the settle-up was recorded before the bank's SMS
 * of it was read here (W10 review, BW10-10; spec-I.md b10). Every name, number and message is made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SmsIngestSettledUpTest {
    private val env = GroupsTestEnv()
    private val pipeline = SmsIngestPipeline(
        parser = SmsParser(),
        transactions = env.transactions,
        expenses = env.expenses,
        accounts = AccountRepository(env.db.accountDao(), env.transactions, env.clock),
        cardBills = CardBillRepository(env.db.cardBillDao(), env.transactions),
        reviews = ReviewRepository(env.db.reviewDao()),
        readSms = ReadSmsRepository(env.db.readSmsDao()),
        clock = env.clock,
        parsing = Dispatchers.Unconfined,
        readNotifications = ReadNotificationRepository(env.db.readNotificationDao()),
    )
    private var nextSms = 1L

    @After fun close() = env.close()

    private suspend fun alwaysCounts(payer: String) =
        assertNotNull(env.expenses.countAsIncome(env.expenses.moneyIn(100, nov(1), payer = payer), Category.OTHER_INCOME, everyTime = true))

    /** The bank's SMS of [rupees] by UPI from [payer] on [day] November. */
    private suspend fun read(day: Int, payer: String = "RAHUL MENON", rupees: String = "1,200.00", hour: Int = 9): Expense {
        val id = nextSms++
        val text = "Rs $rupees credited to HDFC Bank A/c XX4521 on %02d-11-26 by UPI from $payer. UPI Ref 63201234%04d. -HDFC Bank".format(day, id)
        val sms = InboxSms(id, SmsMessage("VM-HDFCBK", text, nov(day, hour).toEpochMilli()))
        return pipeline.ingest(listOf(sms)).credits.single()
    }

    /** Rahul's settle-up to the person as his own phone recorded it (matched from his bank's SMS), pulled by sync. */
    private suspend fun rahulsPhoneSettled(
        id: String,
        day: Int,
        minor: Long = 120_000,
        group: String = G1,
        from: String = M_RAHUL,
        to: String = M_ME,
        deleted: Boolean = false,
    ) =
        env.db.groupDao().upsertSettlement(
            SettlementEntity(
                id = id, groupId = group, fromMemberId = from, toMemberId = to, amountMinor = minor, method = SettleMethod.UPI,
                matchedFromSms = true, occurredOn = LocalDate.of(2026, 11, day), recordedByMemberId = from, confirmedAt = null,
                deleted = deleted, version = 6, syncState = SyncState.SYNCED,
            ),
        )

    @Test fun aSettleUpTheFriendsPhoneRecordedFirstIsNotIncome() = runTest {
        env.seedGroup()
        alwaysCounts("Rahul Menon")
        rahulsPhoneSettled("f0000000-0000-4000-8000-000000000001", day = 9)

        val credit = read(day = 9)

        assertEquals("Rahul Menon", credit.counterparty)
        assertEquals(Category.OTHER, credit.category)
        assertEquals(100L, env.expenses.income())
        // A second transfer of the same amount is new money from a payer the person counts every time.
        assertEquals(Category.OTHER_INCOME, read(day = 9, hour = 11).category)
        assertEquals(120_100L, env.expenses.income())
    }

    @Test fun aSettleUpMarkedByHandFirstIsNotIncome() = runTest {
        env.seedGroup()
        alwaysCounts("Rahul Menon")
        // Marked on the 16th (today), the bank's SMS says the 15th.
        env.groups.recordSettlement(G1, M_RAHUL, M_ME, 120_000, SettleMethod.CASH, matchedFromSms = false)

        assertEquals(Category.OTHER, read(day = 15).category)
        assertEquals(100L, env.expenses.income())
    }

    @Test fun oneTransferThatClearedTwoGroupsIsNotIncome() = runTest {
        env.seedGroup()
        env.seedGoaWithRahul()
        alwaysCounts("Rahul Menon")
        rahulsPhoneSettled("f0000000-0000-4000-8000-000000000001", day = 9, minor = 80_000)
        rahulsPhoneSettled("f0000000-0000-4000-8000-000000000002", day = 9, minor = 40_000, group = G2, from = M_RAHUL2, to = M_ME2)

        assertEquals(Category.OTHER, read(day = 9).category)
    }

    @Test fun anotherPayersMoneyAnotherAmountAndAnotherDayStillCount() = runTest {
        env.seedGroup()
        alwaysCounts("Rahul Menon")
        alwaysCounts("Orbit Logistics")
        rahulsPhoneSettled("f0000000-0000-4000-8000-000000000001", day = 9)

        // Someone else's money of that very amount, that day.
        assertEquals(Category.OTHER_INCOME, read(day = 9, payer = "ORBIT LOGISTICS").category)
        // Rahul's money of another amount, and of that amount days later.
        assertEquals(Category.OTHER_INCOME, read(day = 9, rupees = "1,250.00").category)
        assertEquals(Category.OTHER_INCOME, read(day = 12).category)
        // A deleted settle-up was no payment.
        rahulsPhoneSettled("f0000000-0000-4000-8000-000000000001", day = 9, deleted = true)
        assertEquals(Category.OTHER_INCOME, read(day = 9, hour = 15).category)
    }

    @Test fun aPaybackThisPhoneMatchedItselfDoesNotStopTheNextTransfer() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val matcher = SettlementMatcher(context, env.groups, env.expenses, env.db.groupExtrasDao(), env.signedIn, env.clock)
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        alwaysCounts("Rahul Menon")
        // Counted, then matched: the settle-up takes it out, and is dated today (the 16th).
        val payback = read(day = 16)
        assertEquals(setOf(payback.id), matcher.onNewPayments(IngestResult(credits = listOf(payback))))
        assertEquals(100L, env.expenses.income())

        // The settle-up is that payback, so equal money after it is income.
        assertEquals(Category.OTHER_INCOME, read(day = 16, hour = 11).category)
    }
}
