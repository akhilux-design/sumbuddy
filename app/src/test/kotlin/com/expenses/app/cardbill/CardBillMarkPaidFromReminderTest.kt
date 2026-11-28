package com.expenses.app.cardbill

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.work.WorkInfo
import com.expenses.app.cardbill.CardBillTestKit.Companion.at
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Mark as paid and Undo on the card bill reminder (v0.3.3 79 and 80, suggestion 4): the reminder changes in place, the
 * bill is closed as marked by you, its other reminders go, and Undo puts both back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class CardBillMarkPaidFromReminderTest {
    private val kit = CardBillTestKit()
    private val manager = kit.context.getSystemService(NotificationManager::class.java)

    @After fun close() = kit.close()

    private val Notification.title: String? get() = extras.getString(Notification.EXTRA_TITLE)
    private val Notification.text: String? get() = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    private val Notification.buttons: List<String> get() = actions.orEmpty().map { it.title.toString() }
    private val Notification.quiet: Boolean get() = flags and Notification.FLAG_ONLY_ALERT_ONCE != 0

    /** The notification of bill [billId], by its tag and id: the one that changes in place. */
    private fun shown(billId: Long): Notification? =
        shadowOf(manager).getNotification(CardBillNotifications.TAG, CardBillNotifications.notificationId(billId))

    /** HDFC Millennia's bill due on 21 Nov, its reminder posted at 09:00 on 18 Nov with the drawn friends. */
    private suspend fun reminded(friends: Boolean = true): Pair<Long, CardBillReminders> {
        val id = kit.bill(kit.card())
        if (friends) kit.drawnFriends()
        kit.now = at(11, 18, 9)
        val reminders = kit.reminders()
        assertEquals(CardBillReminders.Outcome.Posted, reminders.remind(id))
        return id to reminders
    }

    @Test fun theReminderOffersMarkAsPaidToTheReceiver() = runTest {
        val (id, _) = reminded()
        val reminder = shown(id)!!
        assertEquals(listOf("Remind friends", "Mark as paid"), reminder.buttons)
        val sent = shadowOf(reminder.actions[1].actionIntent).savedIntent
        assertEquals(CardBillActionReceiver::class.java.name, sent.component?.className)
        assertEquals(CardBillActionReceiver.ACTION_MARK_PAID to id, CardBillActionReceiver.actionOf(sent))
    }

    @Test fun markAsPaidClosesTheBillAndChangesTheReminderInPlace() = runTest {
        val (id, reminders) = reminded()
        reminders.markPaidFromReminder(id)
        assertEquals(LocalDate.of(2026, 11, 18), kit.database.cardBills.get(id)!!.markedPaidOn)
        val marked = kit.posted().single()
        assertEquals(marked, shown(id))
        assertEquals("HDFC Millennia bill marked as paid", marked.title)
        assertEquals("Friends still owe you ₹8,200 of the ₹24,300.", marked.text)
        assertEquals(listOf("Undo", "Remind friends"), marked.buttons)
        assertTrue("it answers a tap: no sound", marked.quiet)
        assertTrue(CardBillNotifications.isMarkedPaid(marked))
        val undo = shadowOf(marked.actions[0].actionIntent).savedIntent
        assertEquals(CardBillActionReceiver.ACTION_UNDO to id, CardBillActionReceiver.actionOf(undo))
        // A tap opens the Card bill view, which reads the bill as paid, marked by you.
        val bill = kit.reader.detail(id)!!
        assertEquals(PaidHow.ByYou, bill.paidHow)
        assertTrue(bill.state(LocalDate.of(2026, 11, 18)) is BillState.Paid)
    }

    @Test fun itStaysThroughLaterSyncsAndAfterTheAppRestarts() = runTest {
        val (id, reminders) = reminded()
        reminders.markPaidFromReminder(id)
        reminders.sync()
        assertEquals("HDFC Millennia bill marked as paid", shown(id)?.title)
        // A new process knows only what Android lists: the notification's own extra says what it is.
        kit.reminders().sync()
        assertEquals("HDFC Millennia bill marked as paid", shown(id)?.title)
    }

    @Test fun itsOtherRemindersAreCancelled() = runTest {
        val id = kit.bill(kit.card())
        kit.now = at(11, 10, 14)
        val reminders = kit.reminders()
        reminders.sync()
        val planned = kit.workManager.getWorkInfosForUniqueWork(CardBillReminders.uniqueName(id)).get()
        assertEquals(listOf(WorkInfo.State.ENQUEUED), planned.map { it.state })
        reminders.markPaidFromReminder(id)
        val after = kit.workManager.getWorkInfosForUniqueWork(CardBillReminders.uniqueName(id)).get()
        assertTrue(after.all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test fun undoOpensTheBillAgainAndPutsTheReminderBackQuietly() = runTest {
        val (id, reminders) = reminded()
        reminders.markPaidFromReminder(id)
        reminders.undoMarkPaidFromReminder(id)
        assertNull(kit.database.cardBills.get(id)!!.markedPaidOn)
        val back = kit.posted().single()
        assertEquals(back, shown(id))
        assertEquals("HDFC Millennia bill due in 3 days", back.title)
        assertEquals("Friends owe you ₹8,200 of the ₹24,300.", back.text)
        assertEquals(listOf("Remind friends", "Mark as paid"), back.buttons)
        assertTrue(back.quiet)
        assertTrue(!CardBillNotifications.isMarkedPaid(back))
        reminders.sync()
        kit.reminders().sync()
        assertEquals("HDFC Millennia bill due in 3 days", shown(id)?.title)
        // And Mark as paid works again on it.
        reminders.markPaidFromReminder(id)
        assertEquals("HDFC Millennia bill marked as paid", shown(id)?.title)
    }

    @Test fun nobodyOwingSaysNoMoreRemindersWithUndoAlone() = runTest {
        val (id, reminders) = reminded(friends = false)
        assertEquals(listOf("Mark as paid"), shown(id)!!.buttons)
        reminders.markPaidFromReminder(id)
        val marked = shown(id)!!
        assertEquals("No more reminders for this ₹24,300 bill.", marked.text)
        assertEquals(listOf("Undo"), marked.buttons)
    }

    @Test fun oneFriendIsNamed() = runTest {
        val id = kit.bill(kit.card())
        kit.drawnFriends()
        kit.parts.value = kit.parts.value.take(1)
        kit.now = at(11, 18, 9)
        val reminders = kit.reminders()
        reminders.remind(id)
        reminders.markPaidFromReminder(id)
        assertEquals("Rahul still owes you ₹4,100 of the ₹24,300.", shown(id)!!.text)
    }

    @Test fun aSecondTapKeepsTheFirstDay() = runTest {
        val (id, reminders) = reminded()
        reminders.markPaidFromReminder(id)
        kit.now = at(11, 19, 10)
        kit.reminders().markPaidFromReminder(id)
        assertEquals(LocalDate.of(2026, 11, 18), kit.database.cardBills.get(id)!!.markedPaidOn)
        assertEquals("HDFC Millennia bill marked as paid", shown(id)?.title)
    }

    @Test fun notPaidYetInTheAppTakesTheMarkedNotificationAway() = runTest {
        val (id, reminders) = reminded()
        reminders.markPaidFromReminder(id)
        kit.database.cardBills.setMarkedPaid(id, null)
        reminders.sync()
        assertNull(shown(id))
    }

    @Test fun markedPaidInTheAppTakesTheReminderAway() = runTest {
        val (id, reminders) = reminded()
        kit.database.cardBills.setMarkedPaid(id, LocalDate.of(2026, 11, 18))
        reminders.sync()
        assertNull(shown(id))
    }

    @Test fun theReminderOfABillPaidMeanwhileJustGoes() = runTest {
        val card = kit.card()
        val id = kit.bill(card)
        kit.now = at(11, 18, 9)
        val reminders = kit.reminders()
        reminders.remind(id)
        kit.payCard(card, day = 18)
        reminders.markPaidFromReminder(id)
        assertNull(kit.database.cardBills.get(id)!!.markedPaidOn)
        assertNull(shown(id))
    }

    @Test fun theReminderOfAReplacedBillJustGoes() = runTest {
        val card = kit.card()
        val id = kit.bill(card)
        kit.now = at(11, 18, 9)
        val reminders = kit.reminders()
        reminders.remind(id)
        kit.bill(card, due = LocalDate.of(2026, 12, 21), smsId = 901, received = at(11, 18, 10))
        reminders.markPaidFromReminder(id)
        assertNull(kit.database.cardBills.get(id)!!.markedPaidOn)
        assertNull(shown(id))
    }

    @Test fun aBillThatIsGoneOnlyLosesItsNotification() = runTest {
        val (id, reminders) = reminded()
        reminders.markPaidFromReminder(id)
        kit.database.db.cardBillDao().deleteBefore(at(12, 31))
        reminders.undoMarkPaidFromReminder(id)
        assertNull(shown(id))
        reminders.markPaidFromReminder(id)
        assertNull(shown(id))
    }

    @Test fun undoAfterTheDueDateSaysWhenItWasDue() = runTest {
        val (id, reminders) = reminded()
        reminders.markPaidFromReminder(id)
        kit.now = at(11, 23, 10)
        kit.reminders().undoMarkPaidFromReminder(id)
        assertEquals("HDFC Millennia bill was due 21 Nov", shown(id)?.title)
    }

    /** Android may list a notification just changed a moment later: what this process posted is trusted first. */
    @Test fun whatWasJustPostedWinsOverWhatAndroidStillLists() = runTest {
        val id = kit.bill(kit.card())
        val detail = kit.reader.detail(id)!!
        CardBillNotifications.post(kit.context, detail, LocalDate.of(2026, 11, 18))
        // Listed as the reminder, but already posted as "marked as paid": kept while the bill is marked.
        val removed = CardBillNotifications.cancelStale(kit.context, reminders = emptySet(), markedPaid = setOf(id), known = mapOf(id to true))
        assertTrue(removed.isEmpty())
        assertNotNull(shown(id))
        // Without that knowledge the reminder of a bill that is not open is stale.
        assertEquals(setOf(id), CardBillNotifications.cancelStale(kit.context, emptySet(), setOf(id), emptyMap()))
        assertNull(shown(id))
    }

    @Test fun theReceiverReadsOnlyItsTwoButtons() {
        fun intent(action: String?, billId: Long?) = Intent(kit.context, CardBillActionReceiver::class.java).apply {
            this.action = action
            billId?.let { putExtra(CardBillActionReceiver.EXTRA_BILL_ID, it) }
        }
        assertEquals(CardBillActionReceiver.ACTION_MARK_PAID to 7L, CardBillActionReceiver.actionOf(intent(CardBillActionReceiver.ACTION_MARK_PAID, 7)))
        assertEquals(CardBillActionReceiver.ACTION_UNDO to 7L, CardBillActionReceiver.actionOf(intent(CardBillActionReceiver.ACTION_UNDO, 7)))
        assertNull(CardBillActionReceiver.actionOf(intent("other", 7)))
        assertNull(CardBillActionReceiver.actionOf(intent(CardBillActionReceiver.ACTION_UNDO, null)))
        assertNull(CardBillActionReceiver.actionOf(intent(null, 7)))
    }
}
