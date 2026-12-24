package com.expenses.app.groups.match

import android.app.Application
import android.app.Notification
import android.app.Person
import android.os.Process
import android.service.notification.StatusBarNotification
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.CardBillRepository
import com.expenses.app.data.repository.ReadNotificationRepository
import com.expenses.app.data.repository.ReadSmsRepository
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.AppSettings
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.data.SettlementEntity
import com.expenses.app.ingest.NewPaymentsFollowUp
import com.expenses.app.notify.PaymentNotificationReader
import com.expenses.app.sms.SmsIngestPipeline
import com.expenses.parser.SmsParser
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A payment app's notification from the shade to a settled balance, through the listener's reader, the parser, the
 * ingest and the matcher (W14 review, BW14a-3 and BW14a-4): only a finished payment may settle, never a chat and never a
 * payment that failed. Every name and number is made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SettleFromNotificationTest {
    private val clock = MovingClock(nov(16, 9, 0), TestClock.zone)
    private val env = GroupsTestEnv(clock)
    private val app: Application = RuntimeEnvironment.getApplication()
    private val matcher = SettlementMatcher(app, env.groups, env.expenses, env.db.groupExtrasDao(), env.signedIn, clock)
    private val pipeline = SmsIngestPipeline(
        parser = SmsParser(),
        transactions = env.transactions,
        expenses = env.expenses,
        accounts = AccountRepository(env.db.accountDao(), env.transactions, clock),
        cardBills = CardBillRepository(env.db.cardBillDao(), env.transactions),
        reviews = ReviewRepository(env.db.reviewDao()),
        readSms = ReadSmsRepository(env.db.readSmsDao()),
        clock = clock,
        parsing = Dispatchers.Unconfined,
        readNotifications = ReadNotificationRepository(env.db.readNotificationDao()),
    )
    private val announced = ArrayList<Long>()
    private val reader = PaymentNotificationReader(
        settings = flowOf(AppSettings(onboardingDone = true, paymentNotificationsOn = true, paymentNotificationsSince = nov(16, 8))),
        ingest = pipeline,
        followUp = NewPaymentsFollowUp(listOf(matcher), {}, { null }) { expense, _ -> announced += expense.id },
        clock = clock,
        scope = TestScope(),
        isFound = { true },
    )
    private var nextId = 1

    @After fun close() = env.close()

    private suspend fun settlements(): List<SettlementEntity> = env.groups.observeGroup(G1).first()!!.settlements

    private suspend fun posted(notification: Notification) {
        @Suppress("DEPRECATION") // The only public constructor; Android builds these itself.
        val sbn = StatusBarNotification(
            GPAY, GPAY, nextId++, null, Process.myUid(), 0, 0, notification, Process.myUserHandle(), clock.instant().toEpochMilli(),
        )
        reader.read(sbn)
    }

    private fun alert(title: String, text: String = ""): Notification =
        Notification.Builder(app, CHANNEL).setContentTitle(title).setContentText(text).build()

    /** Rahul owes the person ₹1,200 in Flat 302. */
    private suspend fun rahulOwes() {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
    }

    @Test fun aChatThatSaysPaidYouSettlesNothingAndTheAlertDoes() = runTest {
        rahulOwes()
        val rahul = Person.Builder().setName("Rahul").build()
        val chat = Notification.MessagingStyle(Person.Builder().setName("Arjun").build())
            .addMessage("paid you ₹1,200", clock.instant().toEpochMilli(), rahul)

        posted(Notification.Builder(app, CHANNEL).setContentTitle("Rahul").setContentText("paid you ₹1,200").setStyle(chat).build())
        // The same words from an app that marks its chats as nothing: the name and "paid you" are not one line.
        posted(alert("Rahul", "paid you ₹1,200"))

        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, env.groups.observeGroup(G1).first()!!.members.single { it.member.id == M_RAHUL }.pairMinor)

        clock.advance(Duration.ofMinutes(20))
        posted(alert("Rahul paid you ₹1,200.00"))

        assertEquals(120_000L, settlements().single().amountMinor)
        assertEquals(M_RAHUL, settlements().single().fromMemberId)
    }

    @Test fun aFailedPaymentSettlesNothingAndTheOneThatGoesThroughDoes() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_RAHUL, 240_000, listOf(M_ME, M_RAHUL))
        matcher.startUpiPayment(G1, M_RAHUL, 120_000)
        clock.advance(Duration.ofMinutes(2))

        posted(alert("Google Pay", "Your payment of ₹1,200 to Rahul wasn't successful"))
        posted(alert("Google Pay", "Your payment of ₹1,200 to Rahul couldn’t be completed. Try again."))

        assertTrue(settlements().isEmpty())
        assertTrue(waiting().isEmpty())
        assertEquals(1, env.db.groupExtrasDao().allPendingUpi().size)

        clock.advance(Duration.ofMinutes(3))
        posted(alert("You paid ₹1,200.00 to Rahul"))

        assertEquals(M_ME, settlements().single().fromMemberId)
        assertTrue(waiting().isEmpty())
    }

    private suspend fun waiting() = env.expenses.observeDetected().first()

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val CHANNEL = "made-up"
    }
}
