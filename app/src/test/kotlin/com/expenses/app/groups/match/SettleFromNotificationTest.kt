package com.expenses.app.groups.match

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.Person
import android.os.Process
import android.service.notification.StatusBarNotification
import com.expenses.app.data.model.ExpenseStatus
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
import com.expenses.app.groups.split.AutoSplitter
import com.expenses.app.ingest.InboxSms
import com.expenses.app.ingest.NewPaymentsFollowUp
import com.expenses.app.lend.LendMatcher
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.PersonChoice
import com.expenses.app.notify.PaymentNotificationReader
import com.expenses.app.sms.SmsIngestPipeline
import com.expenses.parser.Direction
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser
import com.expenses.splits.SplitMethod
import java.time.Duration
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A notification from the shade to a settled balance, through the listener's reader, the parser, the ingest and the
 * hooks : only a plain alert, one of the forms known word for word, settles or splits anything. An email and every
 * other alert waits or is asked about, and the bank's SMS or a plain alert that comes after it settles and splits, as if it had
 * come first, once and never against what the person said meanwhile. Every name and number is made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SettleFromNotificationTest {
    private val clock = MovingClock(nov(16, 9, 0), TestClock.zone)
    private val env = GroupsTestEnv(clock)
    private val app: Application = RuntimeEnvironment.getApplication()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, clock)
    private val matcher = SettlementMatcher(
        app, env.groups, env.expenses, env.db.groupExtrasDao(), env.signedIn, clock, loans::mayMatch, loans::hasLoansWith,
    )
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
    private val followUp = NewPaymentsFollowUp(
        hooks = listOf(matcher, AutoSplitter(app, env.groups, env.expenses, env.signedIn, clock), LendMatcher(app, env.expenses, loans, clock)),
        planCardBillReminders = {},
        account = { null },
        notify = { expense, _ -> announced += expense.id },
    )
    private val reader = PaymentNotificationReader(
        settings = flowOf(AppSettings(onboardingDone = true, paymentNotificationsOn = true, paymentNotificationsSince = nov(16, 8))),
        ingest = pipeline,
        followUp = followUp,
        clock = clock,
        scope = TestScope(),
        isFound = { true },
    )
    private var nextId = 1

    @After fun close() = env.close()

    private suspend fun settlements(): List<SettlementEntity> = env.groups.observeGroup(G1).first()!!.settlements

    private suspend fun posted(notification: Notification, packageName: String = GPAY) {
        @Suppress("DEPRECATION") // The only public constructor; Android builds these itself.
        val sbn = StatusBarNotification(
            packageName, packageName, nextId++, null, Process.myUid(), 0, 0, notification, Process.myUserHandle(), clock.instant().toEpochMilli(),
        )
        reader.read(sbn)
    }

    private fun alert(title: String, text: String = ""): Notification =
        Notification.Builder(app, CHANNEL).setContentTitle(title).setContentText(text).build()

    /** Google Pay's alert that Rahul paid the person ₹1,200, word for word. */
    private suspend fun plainFromRahul(name: String = "Rahul") = posted(alert("$name paid you ₹1,200.00", "Tap to view."))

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
        plainFromRahul()

        assertEquals(120_000L, settlements().single().amountMinor)
        assertEquals(M_RAHUL, settlements().single().fromMemberId)
    }

    /** A question or a reminder about the money is not the money, and is not listed as money either. */
    @Test fun aQuestionAboutAFriendsPaymentSettlesNothing() = runTest {
        rahulOwes()

        posted(alert("Has Rahul paid you ₹1,200 yet?", "Send a reminder"))
        posted(alert("Has Rahul paid you?", "₹1,200 for Dinner"))
        posted(alert("Waiting for Rahul", "We will tell you when Rahul has paid you ₹1,200"))
        posted(alert("Did you get it?", "Rahul paid you ₹1,200?"))

        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, rahulsBalance())
        assertTrue(moneyIn().isEmpty())

        // The alert with a question of its own after it is money in, asked about.
        clock.advance(Duration.ofMinutes(20))
        posted(alert("Rahul paid you ₹1,200", "Thank them?"))
        assertEquals(1, moneyIn().size)
        assertTrue(settlements().isEmpty())
    }

    /** W14 review (BW14-2): what the person paid a friend, told by who got it, never pays that friend's debt. */
    @Test fun moneyAFriendReceivedFromThePersonSettlesNothing() = runTest {
        rahulOwes()

        posted(alert("₹1,200 received by Rahul", "From your HDFC Bank account 4521"))
        clock.advance(Duration.ofMinutes(20))
        posted(alert("Rahul has received ₹1,200 from you"))
        clock.advance(Duration.ofMinutes(20))
        posted(alert("Your payment is delivered", "₹1,200 credited to Rahul's bank account"))

        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, rahulsBalance())
        assertTrue(moneyIn().isEmpty())
        assertEquals(listOf("Rahul", "Rahul"), waiting().map { it.expense.counterparty })
    }

    /** No source shows a line under a known form, so with one the alert only asks, whatever it says. */
    @Test fun aFriendsMoneyWithANoteAsks() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()

        posted(alert("Rahul paid you ₹1,200.00", "Tap to view.\nNote: food order"))

        assertTrue(settlements().isEmpty())
        assertEquals(1, moneyIn().size)
        assertTrue(asked())
    }

    /** A line that says that the payment failed, is pending or was taken back is said of the payment, whoever wrote it. */
    @Test fun aKnownAlertWhoseNoteSaysThatNothingArrivedSettlesNothing() = runTest {
        rahulOwes()
        posted(alert("Rahul paid you ₹1,200.00", "Tap to view.\nNote: Payment failed. Money was returned to Rahul"))
        clock.advance(Duration.ofMinutes(20))
        posted(alert("Rahul paid you ₹1,200.00", "Tap to view.\nNote: This payment is pending. It may take up to 3 days to reach your bank account"))
        clock.advance(Duration.ofMinutes(20))
        posted(alert("Rahul paid you ₹1,200.00", "Payment from PhonePe\nMessage: The payment was reversed by the bank"))
        clock.advance(Duration.ofMinutes(20))
        val credit = "RAHUL MENON has sent ₹1,200 to your bank account HDFC Bank-4521"
        posted(alert("Money received", "$credit\nNote: This credit is pending with your bank and may be returned"), PHONEPE)

        assertTrue(settlements().isEmpty())
        assertTrue(moneyIn().isEmpty())
        assertEquals(120_000L, rahulsBalance())
    }

    /** A sentence in capitals where the payer's name belongs is no name. */
    @Test fun aSentenceInPlaceOfTheNameSettlesNothing() = runTest {
        rahulOwes()
        for (name in listOf("Rahul Hasn't", "Remind Rahul", "Suppose Rahul", "Everyone Except Rahul")) {
            plainFromRahul(name)
            clock.advance(Duration.ofMinutes(20))
        }
        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, rahulsBalance())
    }

    /**
     * Money the app reads right but in words it does not know for sure: listed, asked about once, and nothing is settled,
     * whatever the app and however clear the name and the amount.
     */
    @Test fun anAlertThatIsNotPlainIsListedAndAskedAboutAndSettlesNothing() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val alerts = listOf(
            Triple("₹1,200 received from Rahul", "Note: food order", GPAY),
            Triple("Rahul paid you ₹1,200.00", "", GPAY),
            Triple("Rahul paid you ₹1,200.00", "Tap to view.\n₹20 cashback for you", GPAY),
            Triple("Rahul paid you ₹1,200.00 for Dinner", "Tap to view.", GPAY),
            // Google Pay's own words, posted by apps that do not write so.
            Triple("Rahul paid you ₹1,200.00", "Tap to view.", PHONEPE),
            Triple("Rahul paid you ₹1,200.00", "Tap to view.", PAYTM),
            Triple("HDFC Bank", "Rs 1,200.00 credited to A/c XX4521 on 16-11-26 by UPI from RAHUL.", HDFC_APP),
        )
        rahulOwes()
        for ((index, alert) in alerts.withIndex()) {
            posted(alert(alert.first, alert.second), alert.third)
            assertEquals("alert $index", index + 1, moneyIn().size)
            assertTrue("alert $index", asked())
            shadowOf(app.getSystemService(NotificationManager::class.java)).activeNotifications.forEach {
                app.getSystemService(NotificationManager::class.java).cancel(it.tag, it.id)
            }
            clock.advance(Duration.ofMinutes(20))
        }
        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, rahulsBalance())
    }

    /** The bank's SMS of a payment whose alert could only ask settles it, once, and takes the question away. */
    @Test fun theBanksSmsSettlesWhatAnAlertCouldOnlyAskAbout() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        posted(alert("₹1,200 received from Rahul Menon"))
        assertTrue(asked())
        clock.advance(Duration.ofMinutes(1))

        smsFromRahul()

        assertEquals(120_000L, settlements().single().amountMinor)
        assertFalse(asked())
        assertEquals("VM-HDFCBK", theCredit().smsSender)
        // Rahul owes the same again: a plain alert of the money that settled it is a copy.
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        clock.advance(Duration.ofMinutes(1))
        plainFromRahul("Rahul Menon")
        assertEquals(1, settlements().size)
        assertEquals(120_000L, rahulsBalance())
    }

    /** So does a plain alert of another app. */
    @Test fun aPlainAlertSettlesWhatAnotherAppsAlertCouldOnlyAskAbout() = runTest {
        rahulOwes()
        posted(alert("Payment received", "₹1,200 from Rahul Menon"), PAYTM)
        clock.advance(Duration.ofMinutes(1))

        plainFromRahul("Rahul Menon")

        assertEquals(120_000L, settlements().single().amountMinor)
        assertEquals(GPAY, theCredit().notificationApp)
        // And the SMS after both settles nothing more.
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        clock.advance(Duration.ofMinutes(1))
        smsFromRahul()
        assertEquals(1, settlements().size)
    }

    /** "No, something else" on the question holds for every later report of the same money. */
    @Test fun whatThePersonSaidNoToStaysSoAfterAnAlert() = runTest {
        rahulOwes()
        posted(alert("Payment received", "₹1,200 from Rahul Menon"), PAYTM)
        env.expenses.answerNotPaidBack(theCredit().id)
        clock.advance(Duration.ofMinutes(1))

        plainFromRahul("Rahul Menon")
        clock.advance(Duration.ofMinutes(1))
        smsFromRahul()

        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, rahulsBalance())
    }

    /**
     * A payment the person split by hand with "Yes, every month", and took back: the bank's SMS of it a minute later may
     * follow that rule for a payment that only waited, but never makes the split the person undid again.
     */
    @Test fun aSplitThePersonUndidIsNotMadeAgainByTheSms() = runTest {
        env.seedGroup()
        posted(alert("Paid ₹24,600 to Rent"))
        val waits = waiting().single().expense.id
        clock.advance(Duration.ofMinutes(1))
        val split = env.groups.splitPayment(waits, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null), rememberRule = true, auto = true)
        env.groups.undoSplit(split)
        assertEquals(ExpenseStatus.DETECTED, env.expenses.get(waits)!!.status)

        bankSms("Sent Rs.24600.00\nFrom HDFC Bank A/C *4521\nTo RENT\nOn 16/11/26\nRef 632012340003\nNot You?")

        val row = env.expenses.get(waits)!!
        assertEquals("VM-HDFCBK", row.smsSender)
        assertEquals(ExpenseStatus.DETECTED, row.status)
    }

    /** Cashback that is still to come takes nothing from the payment that went through: it waits, and its SMS settles it. */
    @Test fun aFinishedPaymentIsReadThoughItsCashbackIsPending() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_RAHUL, 240_000, listOf(M_ME, M_RAHUL))
        matcher.startUpiPayment(G1, M_RAHUL, 120_000)
        clock.advance(Duration.ofMinutes(2))

        posted(alert("Payment of ₹1,200 to Rahul is successful", "₹20 cashback is pending"))
        assertEquals("Rahul", waiting().single().expense.counterparty)
        assertTrue(settlements().isEmpty())

        clock.advance(Duration.ofMinutes(1))
        bankSms("Sent Rs.1200.00\nFrom HDFC Bank A/C *4521\nTo RAHUL MENON\nOn 16/11/26\nRef 632012340002\nNot You?")
        assertEquals(120_000L, settlements().single().amountMinor)
        assertEquals(M_ME, settlements().single().fromMemberId)
        assertTrue(waiting().isEmpty())
    }

    @Test fun aFailedPaymentIsNotListedAndTheOneThatGoesThroughWaits() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_RAHUL, 240_000, listOf(M_ME, M_RAHUL))
        matcher.startUpiPayment(G1, M_RAHUL, 120_000)
        clock.advance(Duration.ofMinutes(2))

        // Under way, then it failed (BW14-23).
        posted(alert("Paying ₹1,200 to Rahul...", "Please wait"))
        posted(alert("Payment failed", "₹1,200 to Rahul"))
        posted(alert("Google Pay", "Your payment of ₹1,200 to Rahul wasn't successful"))
        posted(alert("Google Pay", "Your payment of ₹1,200 to Rahul couldn’t be completed. Try again."))
        posted(alert("Google Pay", "Payment of ₹1,200 to Rahul is being processed. We'll tell you when it's done"))

        assertTrue(settlements().isEmpty())
        assertTrue(waiting().isEmpty())
        assertEquals(1, env.db.groupExtrasDao().allPendingUpi().size)

        clock.advance(Duration.ofMinutes(3))
        posted(alert("You paid ₹1,200.00 to Rahul"))
        // It waits: no alert of a payment to a person is known word for word. The bank's SMS settles it.
        assertEquals(1, waiting().size)
        assertTrue(settlements().isEmpty())
        clock.advance(Duration.ofMinutes(1))
        bankSms("Sent Rs.1200.00\nFrom HDFC Bank A/C *4521\nTo RAHUL MENON\nOn 16/11/26\nRef 632012340002\nNot You?")

        assertEquals(M_ME, settlements().single().fromMemberId)
        assertTrue(waiting().isEmpty())
    }

    // ---- An email first, then the bank's SMS of the same payment ----

    /** HDFC's email that ₹1,200 came from Rahul, a minute before its SMS. */
    private suspend fun emailFromRahul() {
        posted(
            alert(HDFC_MAIL, "Dear Customer,\n\nRs.1200.00 is successfully credited to your account **4521 by VPA rahul@okhdfc RAHUL MENON on 16-11-26."),
            GMAIL,
        )
        clock.advance(Duration.ofMinutes(1))
    }

    private suspend fun bankSms(body: String) {
        val sms = InboxSms(nextId.toLong(), SmsMessage("VM-HDFCBK", body, clock.instant().toEpochMilli()))
        followUp.run(pipeline.ingest(listOf(sms)), clock.instant())
        nextId++
    }

    private suspend fun smsFromRahul() =
        bankSms("Rs 1,200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 by UPI from RAHUL MENON. UPI Ref 632012340001. -HDFC Bank")

    private suspend fun theCredit() = env.expenses.observeMonth(YearMonth.of(2026, 11)).first().map { it.expense }.single { it.direction == Direction.CREDIT }

    private suspend fun moneyIn() = env.expenses.observeMonth(YearMonth.of(2026, 11)).first().map { it.expense }.filter { it.direction == Direction.CREDIT }

    private suspend fun rahulsBalance() = env.groups.observeGroup(G1).first()!!.members.single { it.member.id == M_RAHUL }.pairMinor

    /** The question "Was this Rahul paying you back?" is in the shade. */
    private fun asked(): Boolean = shadowOf(app.getSystemService(NotificationManager::class.java)).activeNotifications
        .any { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "Was this Rahul paying you back?" }

    @Test fun payByUpiSettlesWhenTheBankSmsComesAfterTheEmail() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_RAHUL, 240_000, listOf(M_ME, M_RAHUL))
        matcher.startUpiPayment(G1, M_RAHUL, 120_000)
        clock.advance(Duration.ofMinutes(2))

        posted(alert(HDFC_MAIL, "Dear Customer,\n\nRs.1200.00 has been debited from account **4521 to VPA rahul@okhdfc RAHUL MENON on 16-11-26."), GMAIL)
        val debit = waiting().single().expense.id
        assertTrue(settlements().isEmpty())

        clock.advance(Duration.ofMinutes(1))
        bankSms("Sent Rs.1200.00\nFrom HDFC Bank A/C *4521\nTo RAHUL MENON\nOn 16/11/26\nRef 632012340002\nNot You?")

        assertEquals(120_000L, settlements().single().amountMinor)
        assertEquals(0L, rahulsBalance())
        assertEquals(ExpenseStatus.IGNORED, env.expenses.get(debit)!!.status)
        // "Payment detected" came once, with the email.
        assertEquals(listOf(debit), announced)
    }

    @Test fun anAutomaticSplitIsMadeWhenTheBankSmsComesAfterTheEmail() = runTest {
        env.seedGroup()
        val rent = env.smsPayment(2_400_000, "Rent")
        env.groups.splitPayment(rent, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null), rememberRule = true, auto = true)

        posted(alert(HDFC_MAIL, "Dear Customer,\n\nRs.24600.00 has been debited from account **4521 to VPA rent@ybl RENT on 16-11-26."), GMAIL)
        val waits = waiting().single().expense
        assertEquals("Rent", waits.counterparty)

        clock.advance(Duration.ofMinutes(1))
        bankSms("Sent Rs.24600.00\nFrom HDFC Bank A/C *4521\nTo RENT\nOn 16/11/26\nRef 632012340003\nNot You?")

        val row = env.expenses.get(waits.id)!!
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(1_230_000L, row.myShareMinor)
        assertEquals(listOf(waits.id), announced)
    }

    /**
     * The payee is the shop in every wording of the bank, not a piece of its sentence ("inform you that", "convert to EMI"),
     * so the rule for that payee is found once a sure report comes. The alerts themselves split nothing.
     */
    @Test fun anAutomaticSplitIsMadeWhateverSentenceTheBankWritesAround() = runTest {
        env.seedGroup()
        val rent = env.smsPayment(2_400_000, "Rent")
        env.groups.splitPayment(rent, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null), rememberRule = true, auto = true)

        val mail = "Dear Customer,\n\nWe're writing to inform you that Rs.24600.00 has been debited from your account ending 4521 towards RENT on 16-11-26."
        posted(alert(HDFC_MAIL, mail), GMAIL)
        val waits = waiting().single().expense
        assertEquals("Rent", waits.counterparty)
        clock.advance(Duration.ofMinutes(1))
        posted(alert("You paid ₹24,600.00 to Rent"))
        assertEquals(ExpenseStatus.DETECTED, env.expenses.get(waits.id)!!.status)
        bankSms("Sent Rs.24600.00\nFrom HDFC Bank A/C *4521\nTo RENT\nOn 16/11/26\nRef 632012340003\nNot You?")
        assertEquals(ExpenseStatus.ADDED, env.expenses.get(waits.id)!!.status)
        assertEquals(1_230_000L, env.expenses.get(waits.id)!!.myShareMinor)

        // The bank app's own alert, alone: read right, and it waits.
        clock.advance(Duration.ofHours(1))
        posted(alert("HDFC Bank", "Rs.24600.00 spent on HDFC Bank Card x4521 at RENT on 16-11-26. Tap to convert to EMI"), HDFC_APP)
        assertEquals("Rent", waiting().single().expense.counterparty)
    }

    @Test fun aFriendPayingBackSettlesWhenTheBankSmsComesAfterTheEmail() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()

        emailFromRahul()
        assertTrue(settlements().isEmpty())
        assertTrue(asked())

        smsFromRahul()

        assertEquals(120_000L, settlements().single().amountMinor)
        assertEquals(0L, rahulsBalance())
        // The question is answered: "Rahul paid you ₹1,200" stands in its place.
        assertFalse(asked())
    }

    /** "Yes, clear it" on the email's question cleared ₹1,200. Rahul owes the same again: the SMS is the money he paid. */
    @Test fun moneyBackAlreadyAnsweredYesIsNotSettledAgain() = runTest {
        rahulOwes()
        emailFromRahul()
        val match = CreditMatching.match(120_000, "Rahul Menon", null, CreditMatching.owingFriends(env.groups.observeGroupDetails().first()))
        SettlementMatcher.settleCredit(env.groups, (match as CreditMatch.Clear).friend, theCredit(), clock.zone, env.expenses) {}
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))

        smsFromRahul()

        assertEquals(1, settlements().size)
        assertEquals(120_000L, rahulsBalance())
    }

    /** "No, something else" on the email's question holds for the SMS of the same money. */
    @Test fun moneyThePersonSaidNoToIsNotSettledByTheSms() = runTest {
        rahulOwes()
        emailFromRahul()
        env.expenses.answerNotPaidBack(theCredit().id)

        smsFromRahul()

        assertTrue(settlements().isEmpty())
        assertEquals("VM-HDFCBK", theCredit().smsSender)
        // The mark goes with the row's first report: nothing of it is kept.
        assertFalse(env.expenses.saidNotPaidBack(theCredit().id))
    }

    /** The person borrowed it: the SMS neither settles it nor asks. */
    @Test fun moneyALoanUsesIsNotSettledByTheSms() = runTest {
        rahulOwes()
        emailFromRahul()
        assertNotNull(loans.borrowPayment(theCredit().id, PersonChoice.Typed("Asha"), note = null))

        smsFromRahul()

        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, rahulsBalance())
    }

    // ---- An email first, then the payment app's own alert, with no SMS to come ----

    private suspend fun emailToRahul() {
        posted(alert(HDFC_MAIL, "Dear Customer,\n\nRs.1200.00 has been debited from account **4521 to VPA rahul@okhdfc RAHUL MENON on 16-11-26."), GMAIL)
        clock.advance(Duration.ofMinutes(1))
    }

    /** Neither the email nor an alert that is not plain settles a started Pay by UPI; the bank's SMS after both does, once. */
    @Test fun payByUpiWaitsForTheSmsAfterAnEmailAndAnAlert() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_RAHUL, 240_000, listOf(M_ME, M_RAHUL))
        matcher.startUpiPayment(G1, M_RAHUL, 120_000)
        clock.advance(Duration.ofMinutes(2))
        emailToRahul()
        val debit = waiting().single().expense.id

        posted(alert("You paid ₹1,200.00 to Rahul Menon"))

        assertTrue(settlements().isEmpty())
        assertEquals(debit, waiting().single().expense.id)

        clock.advance(Duration.ofMinutes(1))
        bankSms("Sent Rs.1200.00\nFrom HDFC Bank A/C *4521\nTo RAHUL MENON\nOn 16/11/26\nRef 632012340002\nNot You?")
        assertEquals(120_000L, settlements().single().amountMinor)
        assertEquals(0L, rahulsBalance())
        assertEquals(ExpenseStatus.IGNORED, env.expenses.get(debit)!!.status)
        assertEquals(listOf(debit), announced)
        assertTrue(waiting().isEmpty())
    }

    @Test fun anAutomaticSplitIsMadeWhenAPlainAlertComesAfterTheEmail() = runTest {
        env.seedGroup()
        val netflix = env.smsPayment(64_900, "Netflix")
        env.groups.splitPayment(netflix, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null), rememberRule = true, auto = true)
        posted(alert(HDFC_MAIL, "Dear Customer,\n\nRs.649.00 has been debited from account **4521 to VPA netflix@ybl NETFLIX on 16-11-26."), GMAIL)
        val waits = waiting().single().expense
        clock.advance(Duration.ofMinutes(1))
        // Not plain: the email's row waits on.
        posted(alert("Paid ₹649 to Netflix"), PHONEPE)
        assertEquals(ExpenseStatus.DETECTED, env.expenses.get(waits.id)!!.status)

        posted(alert("Payment successful", "Payment for Autopay of ₹649.00 to Netflix was successful. Tap to view."))

        val row = env.expenses.get(waits.id)!!
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(32_450L, row.myShareMinor)
        assertEquals(GPAY, row.notificationApp)
        assertEquals(listOf(waits.id), announced)
    }

    @Test fun aFriendPayingBackSettlesWhenAPlainAlertComesAfterTheEmail() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        emailFromRahul()
        assertTrue(asked())

        plainFromRahul("Rahul Menon")

        assertEquals(120_000L, settlements().single().amountMinor)
        assertEquals(0L, rahulsBalance())
        assertFalse(asked())

        // Rahul owes the same again: the bank's SMS of the money that settled it settles nothing more.
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        clock.advance(Duration.ofMinutes(1))
        smsFromRahul()
        assertEquals(1, settlements().size)
        assertEquals("VM-HDFCBK", theCredit().smsSender)
    }

    /** "No, something else" on the email's question holds for the app's alert, and for the SMS after it. */
    @Test fun moneyThePersonSaidNoToIsNotSettledByAPlainAlert() = runTest {
        rahulOwes()
        emailFromRahul()
        env.expenses.answerNotPaidBack(theCredit().id)

        plainFromRahul("Rahul Menon")
        clock.advance(Duration.ofMinutes(1))
        smsFromRahul()

        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, rahulsBalance())
    }

    /** A plain alert was looked at when it came: its SMS hands nothing to the hooks again. */
    @Test fun theSmsOfAPlainAlertIsNotLookedAtAgain() = runTest {
        env.seedGroup()
        posted(alert("Payment successful", "Payment for Autopay of ₹450.00 to Swiggy was successful. Tap to view."))
        clock.advance(Duration.ofMinutes(1))
        val sms = InboxSms(90, SmsMessage("VM-HDFCBK", SWIGGY_SMS, clock.instant().toEpochMilli()))

        val result = pipeline.ingest(listOf(sms))

        assertTrue(result.takenOver.isEmpty())
        assertEquals("VM-HDFCBK", waiting().single().expense.smsSender)

        // One that named nobody is: only the SMS says whom a rule may be for.
        posted(alert("You paid ₹90.00"))
        clock.advance(Duration.ofMinutes(1))
        val named = pipeline.ingest(
            listOf(InboxSms(91, SmsMessage("VM-HDFCBK", SWIGGY_SMS.replace("450.00", "90.00").replace("71234", "71235"), clock.instant().toEpochMilli()))),
        )
        assertEquals(listOf("Swiggy"), named.takenOver.map { it.counterparty })
        assertTrue(named.detected.isEmpty())
    }

    private suspend fun waiting() = env.expenses.observeDetected().first()

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PHONEPE = "com.phonepe.app"
        const val PAYTM = "net.one97.paytm"
        const val GMAIL = "com.google.android.gm"
        const val HDFC_APP = "com.snapwork.hdfc"
        const val HDFC_MAIL = "HDFC Bank InstaAlerts"
        const val CHANNEL = "made-up"
        const val SWIGGY_SMS = "Sent Rs.450.00\nFrom HDFC Bank A/C *4521\nTo SWIGGY\nOn 16/11/26\nRef 632045671234\nNot You?"
    }
}
