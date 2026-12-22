package com.expenses.app.notify

import android.app.Application
import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.AppSettings
import com.expenses.app.ingest.IngestResult
import com.expenses.app.ingest.NewPaymentsFollowUp
import com.expenses.app.ingest.NotificationIngest
import com.expenses.app.ingest.NotificationPost
import com.expenses.parser.AppKind
import com.expenses.parser.Banks
import com.expenses.parser.Direction
import java.time.Clock
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/**
 * Which notifications the payment notification listener reads (1.0.0, part A; build/keep/v1.0.0/spec.md b2), gate by
 * gate in their order, and that nothing of a notification reaches a log. Every notification here is made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PaymentNotificationGateTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val since = nov(12, 9, 0)
    private val settings = MutableStateFlow(
        AppSettings(onboardingDone = true, paymentNotificationsOn = true, paymentNotificationsSince = since),
    )
    private val stored = ArrayList<NotificationPost>()
    private val ingest = NotificationIngest { post ->
        stored += post
        IngestResult(detected = listOf(waiting(id = stored.size.toLong())))
    }
    private val announced = ArrayList<Long>()
    private val followUp = NewPaymentsFollowUp(emptyList(), {}, { null }) { expense, _ -> announced += expense.id }
    private val reader = PaymentNotificationReader(settings, ingest, followUp, Clock.fixed(nov(16, 9, 13), ZoneOffset.UTC), TestScope())

    @Before fun logs() {
        ShadowLog.clear()
        ShadowLog.stream = null
    }

    @After fun noTextWasLogged() {
        val logged = ShadowLog.getLogs().joinToString("\n") { "${it.tag} ${it.msg} ${it.throwable}" }
        for (secret in listOf("Swiggy", "4521", "632045671234", "Rahul")) assertTrue(logged, secret !in logged)
    }

    @Test fun aListedAppsNotificationIsReadWithItsTextInMemory() = runTest {
        val post = reader.postOf(sbn(GPAY, title = "Paid ₹180 to Swiggy", text = "From HDFC Bank a/c XX4521."))

        assertNotNull(post)
        assertEquals(GPAY, post!!.packageName)
        assertEquals(AppKind.PAYMENT_APP, post.notification.kind)
        assertEquals("Paid ₹180 to Swiggy", post.notification.title)
        assertEquals("From HDFC Bank a/c XX4521.", post.notification.text)
        assertEquals(nov(16, 9, 12).toEpochMilli(), post.notification.postedAtMillis)
        // Neither the key nor the text shows when the post is printed.
        assertTrue("Swiggy" !in post.toString() && GPAY_KEY_PART !in post.toString())
    }

    @Test fun aBankAppsNotificationCarriesItsBank() = runTest {
        val post = reader.postOf(sbn("com.csam.icici.bank.imobile", title = "iMobile", text = "₹180 debited from a/c XX4521."))

        assertEquals(AppKind.BANK_APP, post!!.notification.kind)
        assertEquals(Banks.ICICI, post.notification.bankHint)
    }

    @Test fun theBigTextAndTheLinesAreReadInPlaceOfTheText() = runTest {
        val email = Notification.Builder(app, CHANNEL)
            .setContentTitle("HDFC Bank InstaAlerts")
            .setContentText("You have done a UPI txn.")
            .setStyle(Notification.BigTextStyle().bigText("You have done a UPI txn.\nRs.250.00 debited from account **4521."))
            .build()
        val inbox = Notification.Builder(app, CHANNEL)
            .setContentTitle("2 new messages")
            .setStyle(Notification.InboxStyle().addLine("HDFC Bank: Rs.250.00 debited").addLine("Rahul: Dinner?"))
            .build()

        assertEquals(
            "You have done a UPI txn.\nRs.250.00 debited from account **4521.",
            reader.postOf(sbn(GMAIL, notification = email))!!.notification.text,
        )
        assertEquals("HDFC Bank: Rs.250.00 debited\nRahul: Dinner?", reader.postOf(sbn(GMAIL, notification = inbox))!!.notification.text)
    }

    @Test fun anAppNotListedIsNeverRead() = runTest {
        for (other in listOf("com.whatsapp", "com.akhilux.xpense", "com.akhilux.xpense.debug", "com.google.android.apps.messaging")) {
            assertNull(other, reader.postOf(sbn(other)))
        }
    }

    @Test fun nothingIsReadWhileTheFeatureIsOffOrOnboardingIsNotDone() = runTest {
        settings.value = settings.value.copy(paymentNotificationsOn = false)
        assertNull(reader.postOf(sbn(GPAY)))

        settings.value = settings.value.copy(paymentNotificationsOn = true, onboardingDone = false)
        assertNull(reader.postOf(sbn(GPAY)))
    }

    @Test fun anAppSwitchedOffIsNotRead() = runTest {
        settings.value = settings.value.copy(paymentNotificationsAppsOff = setOf(GPAY))

        assertNull(reader.postOf(sbn(GPAY)))
        assertNotNull(reader.postOf(sbn(PHONEPE)))
    }

    @Test fun summariesOngoingAndForegroundNotificationsAreNotRead() = runTest {
        for (flag in listOf(Notification.FLAG_GROUP_SUMMARY, Notification.FLAG_ONGOING_EVENT, Notification.FLAG_FOREGROUND_SERVICE)) {
            assertNull("flag $flag", reader.postOf(sbn(GPAY, flags = flag)))
        }
    }

    @Test fun aNotificationPostedBeforeTheFeatureWasTurnedOnIsNotRead() = runTest {
        assertNull(reader.postOf(sbn(GPAY, postedAt = since.toEpochMilli() - 1)))
        assertNotNull(reader.postOf(sbn(GPAY, postedAt = since.toEpochMilli())))
    }

    @Test fun readStoresThePostAndRunsTheFollowUp() = runTest {
        reader.read(sbn(GPAY))
        reader.read(sbn("com.whatsapp"))

        assertEquals(listOf(GPAY), stored.map { it.packageName })
        assertEquals(listOf(1L), announced)
    }

    @Test fun theListenerReturnsAtOnceForAnAppNotListed() {
        // The test application has no AppContainer: reading anything past the package filter would fail here.
        val listener = Robolectric.buildService(PaymentNotificationListener::class.java).create().get()

        listener.onNotificationPosted(sbn("com.whatsapp"))
        listener.onNotificationPosted(sbn(app.packageName))
        listener.onNotificationPosted(null)
    }

    private fun sbn(
        packageName: String,
        title: String = "Paid ₹180 to Swiggy",
        text: String = "",
        flags: Int = 0,
        postedAt: Long = nov(16, 9, 12).toEpochMilli(),
        notification: Notification? = null,
    ): StatusBarNotification {
        val shown = notification ?: Notification.Builder(app, CHANNEL).setContentTitle(title).setContentText(text).build()
        shown.flags = shown.flags or flags
        @Suppress("DEPRECATION") // The only public constructor; Android builds these itself.
        return StatusBarNotification(packageName, packageName, 1, GPAY_KEY_PART, Process.myUid(), 0, 0, shown, Process.myUserHandle(), postedAt)
    }

    private fun waiting(id: Long) = Expense(
        id = id,
        amountMinor = 18_000,
        direction = Direction.DEBIT,
        counterparty = null,
        category = Category.FOOD,
        occurredAt = nov(16, 9, 12),
        source = ExpenseSource.SMS,
        status = ExpenseStatus.DETECTED,
        smsReceivedAt = nov(16, 9, 12),
    )

    private companion object {
        const val CHANNEL = "made-up"
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PHONEPE = "com.phonepe.app"
        const val GMAIL = "com.google.android.gm"
        const val GPAY_KEY_PART = "arjun-tag"
    }
}
