package com.expenses.app.notify

import android.app.Application
import android.app.Notification
import android.app.Person
import android.os.Process
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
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
import org.junit.Assert.assertFalse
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
    private val notOnThisPhone = HashSet<String>()
    private val reader = PaymentNotificationReader(
        settings, ingest, followUp, Clock.fixed(nov(16, 9, 13), ZoneOffset.UTC), TestScope(), isFound = { it !in notOnThisPhone },
    )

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

    /** What the big text takes the place of, and the small lines, may say what it does not. */
    @Test fun whatTheTextDoesNotRepeatIsGivenBesideIt() = runTest {
        fun alert(shown: Notification.Builder.() -> Unit) =
            Notification.Builder(app, CHANNEL).setContentTitle("Rahul paid you ₹200.00").apply(shown).build()

        val pending = alert { setContentText("This payment is pending").setStyle(Notification.BigTextStyle().bigText("Tap to view.")) }
        assertEquals("Tap to view.", reader.postOf(sbn(GPAY, notification = pending))!!.notification.text)
        assertEquals("This payment is pending", reader.postOf(sbn(GPAY, notification = pending))!!.notification.alsoShown)
        val small = alert { setContentText("Tap to view.").setSubText("Payment request") }
        assertEquals("Payment request", reader.postOf(sbn(GPAY, notification = small))!!.notification.alsoShown)

        // The big text goes on where the text was cut, or says the same: nothing more is shown.
        for (short in listOf("Tap to…", "Tap to view.", "Tap  to view.", "", " ")) {
            val same = alert { setContentText(short).setStyle(Notification.BigTextStyle().bigText("Tap to view.")) }
            assertEquals(short, "", reader.postOf(sbn(GPAY, notification = same))!!.notification.alsoShown)
        }
        // A blank big text shows the text.
        val blank = alert { setContentText("Tap to view.").setStyle(Notification.BigTextStyle().bigText(" ")) }
        assertEquals("Tap to view.", reader.postOf(sbn(GPAY, notification = blank))!!.notification.text)
        // An email's small line is the mail account.
        val email = alert { setContentText("Tap to view.").setSubText("someone@example.com") }
        assertEquals("", reader.postOf(sbn(GMAIL, notification = email))!!.notification.alsoShown)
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

    /**
     * W14 review (BW14a-3): a chat inside Google Pay is a person's own words, so "paid you ₹1,200" in it is no payment
     * alert. A mail app may post its emails as messages, and those are still read: an email settles nothing by itself.
     */
    @Test fun aChatInAPaymentOrBankAppIsNotRead() = runTest {
        val rahul = Person.Builder().setName("Rahul").build()
        val style = Notification.MessagingStyle(Person.Builder().setName("Arjun").build())
            .addMessage("I paid you ₹1,200, check", nov(16, 9, 12).toEpochMilli(), rahul)
        val chat = { Notification.Builder(app, CHANNEL).setStyle(style).build() }
        val compat = NotificationCompat.Builder(app, CHANNEL)
            .setStyle(
                NotificationCompat.MessagingStyle(androidx.core.app.Person.Builder().setName("Arjun").build())
                    .addMessage("paid you ₹1,200", nov(16, 9, 12).toEpochMilli(), androidx.core.app.Person.Builder().setName("Rahul").build()),
            ).build()
        val marked = {
            Notification.Builder(app, CHANNEL).setContentTitle("Rahul").setContentText("paid you ₹1,200")
                .setCategory(Notification.CATEGORY_MESSAGE).build()
        }

        for (packageName in listOf(GPAY, PHONEPE, "com.csam.icici.bank.imobile")) {
            assertNull(packageName, reader.postOf(sbn(packageName, notification = chat())))
            assertNull(packageName, reader.postOf(sbn(packageName, notification = marked())))
        }
        assertNull(reader.postOf(sbn(GPAY, notification = compat)))
        assertNotNull(reader.postOf(sbn(GMAIL, notification = marked())))
        // An alert is not a chat, whatever other kind the app gives it.
        val alert = Notification.Builder(app, CHANNEL).setContentTitle("Rahul paid you ₹1,200")
            .setCategory(Notification.CATEGORY_STATUS).build()
        assertNotNull(reader.postOf(sbn(GPAY, notification = alert)))
    }

    @Test fun aNotificationPostedBeforeTheFeatureWasTurnedOnIsNotRead() = runTest {
        assertNull(reader.postOf(sbn(GPAY, postedAt = since.toEpochMilli() - 1)))
        assertNotNull(reader.postOf(sbn(GPAY, postedAt = since.toEpochMilli())))
    }

    /**
     * spec.md edge case 11 (W3 deep review): Gmail switched off at 10:00 and back on at 11:00. What it posted at 10:30
     * and left in the shade is not read when the listener connects again; what it posts from 11:00 is, and another app's
     * 10:30 post is too.
     */
    @Test fun anAppSwitchedOffThenOnReadsOnlyWhatItPostsAfter() = runTest {
        settings.value = settings.value.copy(paymentNotificationsAppsOnSince = mapOf(GMAIL to nov(16, 11, 0)))

        assertNull(reader.postOf(sbn(GMAIL, postedAt = nov(16, 10, 30).toEpochMilli())))
        assertNotNull(reader.postOf(sbn(GMAIL, postedAt = nov(16, 11, 0).toEpochMilli())))
        assertNotNull(reader.postOf(sbn(GMAIL, postedAt = nov(16, 11, 1).toEpochMilli())))
        assertNotNull(reader.postOf(sbn(PHONEPE, postedAt = nov(16, 10, 30).toEpochMilli())))
        // The reconnect reads the shade through read(): nothing of the 10:30 post is stored.
        reader.read(sbn(GMAIL, postedAt = nov(16, 10, 30).toEpochMilli()))
        assertTrue(stored.isEmpty())
    }

    /**
     * spec.md b1 (W3 deep review): a work profile's Gmail or Outlook, which Android also hands to this listener, is never
     * read, nor a listed app that is not on this phone.
     */
    @Test fun anotherProfilesNotificationAndAnAppNotOnThisPhoneAreNotRead() = runTest {
        val work = UserHandle.getUserHandleForUid(WORK_PROFILE_UID)

        assertNull(reader.postOf(sbn(OUTLOOK, user = work)))
        assertNull(reader.postOf(sbn(GPAY, user = work)))
        reader.read(sbn(GPAY, user = work))
        assertTrue(stored.isEmpty())
        assertFalse(PaymentNotificationReader.isListedAndOwn(sbn(GPAY, user = work)))
        assertTrue(PaymentNotificationReader.isListedAndOwn(sbn(GPAY)))

        notOnThisPhone += OUTLOOK
        assertNull(reader.postOf(sbn(OUTLOOK)))
        assertNotNull(reader.postOf(sbn(GPAY)))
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
        // A listed app of a work profile too.
        listener.onNotificationPosted(sbn(GPAY, user = UserHandle.getUserHandleForUid(WORK_PROFILE_UID)))
    }

    private fun sbn(
        packageName: String,
        title: String = "Paid ₹180 to Swiggy",
        text: String = "",
        flags: Int = 0,
        postedAt: Long = nov(16, 9, 12).toEpochMilli(),
        notification: Notification? = null,
        user: UserHandle = Process.myUserHandle(),
    ): StatusBarNotification {
        val shown = notification ?: Notification.Builder(app, CHANNEL).setContentTitle(title).setContentText(text).build()
        shown.flags = shown.flags or flags
        @Suppress("DEPRECATION") // The only public constructor; Android builds these itself.
        return StatusBarNotification(packageName, packageName, 1, GPAY_KEY_PART, Process.myUid(), 0, 0, shown, user, postedAt)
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
        const val OUTLOOK = "com.microsoft.office.outlook"
        const val GPAY_KEY_PART = "arjun-tag"

        /** An app's uid in user 10, a work profile's usual number (100000 uids per user). */
        const val WORK_PROFILE_UID = 1_010_123
    }
}
