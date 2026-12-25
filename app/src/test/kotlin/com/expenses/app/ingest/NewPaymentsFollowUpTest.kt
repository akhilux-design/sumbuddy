package com.expenses.app.ingest

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CardBill
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.parser.Direction
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The step both readers share after storing new payments (1.0.0, build/keep/v1.0.0/spec.md b5): the hooks first, then
 * the card bill reminders, then "Payment detected" for what is left, at most a day old.
 */
class NewPaymentsFollowUpTest {
    private val now: Instant = Instant.parse("2026-11-16T06:30:00Z")
    private val events = ArrayList<String>()
    private val notified = ArrayList<Pair<Long, Long?>>()
    private val account = Account(id = 7, bank = "ICICI Bank", type = AccountType.CREDIT_CARD, last4 = "8890", firstSeenAt = now)

    private fun followUp(vararg hooks: NewPaymentsHook) = NewPaymentsFollowUp(
        hooks = hooks.toList(),
        planCardBillReminders = { events += "reminders" },
        account = { id -> account.takeIf { it.id == id } },
        notify = { expense, account ->
            events += "notify ${expense.id}"
            notified += expense.id to account?.id
        },
    )

    @Test fun hooksRunFirstAndWhatTheyHandleIsNotAnnounced() = runTest {
        val splitter = NewPaymentsHook { result ->
            events += "hook ${result.detected.map { it.id }}"
            setOf(1L)
        }

        followUp(splitter).run(IngestResult(detected = listOf(payment(1), payment(2, accountId = 7))), now)

        assertEquals(listOf("hook [1, 2]", "notify 2"), events)
        assertEquals(listOf(2L to 7L), notified)
    }

    @Test fun aNotificationPaymentIsAnnouncedAsAnSmsPaymentIs() = runTest {
        val fromApp = payment(3, app = "com.google.android.gm", accountId = 7)

        followUp().run(IngestResult(detected = listOf(fromApp)), now)

        assertEquals(listOf(3L to 7L), notified)
    }

    @Test fun aPaymentMoreThanADayOldIsNotAnnounced() = runTest {
        val old = payment(4, at = now.minus(Duration.ofDays(1)).minusSeconds(1))
        val recent = payment(5, at = now.minus(Duration.ofHours(23)))

        followUp().run(IngestResult(detected = listOf(old, recent)), now)

        assertEquals(listOf(5L to null), notified)
    }

    @Test fun aCardBillOrMoneyInPlansTheRemindersAgainBeforeAnnouncing() = runTest {
        val bill = CardBill(id = 1, accountId = 7, bank = "ICICI Bank", cardLast4 = "8890", totalDueMinor = 100, minimumDueMinor = null, dueDate = null, receivedAt = now, smsId = 1)

        followUp().run(IngestResult(detected = listOf(payment(6)), cardBills = listOf(bill)), now)
        followUp().run(IngestResult(credits = listOf(payment(8, direction = Direction.CREDIT))), now)
        followUp().run(IngestResult(takenOver = listOf(payment(9, direction = Direction.CREDIT))), now)
        followUp().run(IngestResult(takenOver = listOf(payment(10))), now)

        assertEquals(listOf("reminders", "notify 6", "reminders", "reminders"), events)
    }

    // ---- 1.0.0 part I: Home's question (build/keep/v1.0.0/spec-I.md b3) ----

    private val asked = ArrayList<Pair<Long, Instant>>()

    private fun asking(vararg hooks: NewPaymentsHook) = NewPaymentsFollowUp(
        hooks = hooks.toList(),
        planCardBillReminders = {},
        account = { null },
        askAboutIncome = { id, arrivedAt ->
            events += "ask $id"
            asked += id to arrivedAt
        },
        notify = { _, _ -> },
    )

    @Test fun onlyMoneyInReadLiveIsPutBeforeTheQuestion() = runTest {
        val lastRead = now.minus(Duration.ofHours(2))
        val live = payment(1, direction = Direction.CREDIT, at = now.minusSeconds(60))
        val fromHistory = payment(2, direction = Direction.CREDIT, at = lastRead.minusSeconds(1))
        val both = IngestResult(credits = listOf(live, fromHistory), incomeAsks = listOf(live, fromHistory))

        asking().run(both, now, liveFrom = lastRead)
        assertEquals(listOf(1L to live.smsReceivedAt!!), asked)

        // The first scan of all: no read has finished yet, so nothing is live.
        asked.clear()
        asking().run(both, now, liveFrom = Instant.MAX)
        assertTrue(asked.isEmpty())
    }

    @Test fun moneyInOlderThanThirtyDaysIsNotPutBeforeTheQuestion() = runTest {
        val old = payment(1, direction = Direction.CREDIT, at = now.minus(Duration.ofDays(30)).minusSeconds(1))
        val recent = payment(2, direction = Direction.CREDIT, at = now.minus(Duration.ofDays(30)))

        asking().run(IngestResult(credits = listOf(old, recent), incomeAsks = listOf(old, recent)), now)

        assertEquals(listOf(2L), asked.map { it.first })
    }

    @Test fun theQuestionIsPutBeforeTheHooksSoASettleUpCanTakeItBack() = runTest {
        val credit = payment(1, direction = Direction.CREDIT)
        val settling = NewPaymentsHook { result ->
            events += "hook"
            result.credits.mapTo(mutableSetOf()) { it.id }
        }

        asking(settling).run(IngestResult(credits = listOf(credit), incomeAsks = listOf(credit)), now)

        assertEquals(listOf("ask 1", "hook"), events)
    }

    @Test fun nothingNewDoesNothing() = runTest {
        followUp().run(IngestResult(alreadyRead = 1), now)
        assertTrue(events.isEmpty())
    }

    private fun payment(
        id: Long,
        accountId: Long? = null,
        app: String? = null,
        at: Instant = now.minusSeconds(60),
        direction: Direction = Direction.DEBIT,
    ) = Expense(
        id = id,
        amountMinor = 18_000,
        direction = direction,
        counterparty = "Swiggy",
        category = Category.FOOD,
        occurredAt = at,
        source = ExpenseSource.SMS,
        status = if (direction == Direction.DEBIT) ExpenseStatus.DETECTED else ExpenseStatus.ADDED,
        accountId = accountId,
        smsSender = app ?: "VM-HDFCBK",
        smsReceivedAt = at,
        notificationApp = app,
    )
}
