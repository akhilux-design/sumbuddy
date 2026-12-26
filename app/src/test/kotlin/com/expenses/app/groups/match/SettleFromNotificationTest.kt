package com.expenses.app.groups.match

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.Person
import android.os.Process
import android.service.notification.StatusBarNotification
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseScope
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
import com.expenses.app.groups.M_PRIYA
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.RAHUL_USER
import com.expenses.app.groups.data.MemberEntity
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

    private suspend fun posted(notification: Notification, packageName: String = GPAY, id: Int = nextId++) {
        @Suppress("DEPRECATION") // The only public constructor; Android builds these itself.
        val sbn = StatusBarNotification(
            packageName, packageName, id, null, Process.myUid(), 0, 0, notification, Process.myUserHandle(), clock.instant().toEpochMilli(),
        )
        reader.read(sbn)
    }

    private fun alert(title: String, text: String = ""): Notification =
        Notification.Builder(app, CHANNEL).setContentTitle(title).setContentText(text).build()

    /** Google Pay's alert that Rahul paid the person ₹1,200, word for word. */
    private suspend fun plainFromRahul(name: String = "Rahul") = posted(alert("$name paid you ₹1,200.00", "Tap to view."))

    /** Flat 302 with two friends the person knows by their whole names, as an alert prints them. */
    private suspend fun seedFlat() = env.seedGroup(
        others = listOf(
            MemberEntity(M_RAHUL, G1, RAHUL_USER, "Rahul Menon", null, "rahul@okhdfc", onApp = true, removed = false, version = 1),
            MemberEntity(M_PRIYA, G1, null, "Priya Nair", "+919000000001", null, onApp = false, removed = false, version = 1),
        ),
    )

    /** Rahul owes the person ₹1,200 in Flat 302. */
    private suspend fun rahulOwes() {
        seedFlat()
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
        seedFlat()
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
        seedFlat()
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
        seedFlat()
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

    private suspend fun bankSms(body: String, sender: String = "VM-HDFCBK") {
        val sms = InboxSms(nextId.toLong(), SmsMessage(sender, body, clock.instant().toEpochMilli()))
        followUp.run(pipeline.ingest(listOf(sms)), clock.instant())
        nextId++
    }

    private suspend fun smsFromRahul() =
        bankSms("Rs 1,200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 by UPI from RAHUL MENON. UPI Ref 632012340001. -HDFC Bank")

    private suspend fun theCredit() = env.expenses.observeMonth(YearMonth.of(2026, 11)).first().map { it.expense }.single { it.direction == Direction.CREDIT }

    private suspend fun moneyIn() = env.expenses.observeMonth(YearMonth.of(2026, 11)).first().map { it.expense }.filter { it.direction == Direction.CREDIT }

    private suspend fun rahulsBalance() = env.groups.observeGroup(G1).first()!!.members.single { it.member.id == M_RAHUL }.pairMinor

    /** The question "Was this Rahul paying you back?" is in the shade. */
    private fun asked(title: String = "Was this Rahul paying you back?"): Boolean = shadowOf(app.getSystemService(NotificationManager::class.java)).activeNotifications
        .any { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == title }

    @Test fun payByUpiSettlesWhenTheBankSmsComesAfterTheEmail() = runTest {
        seedFlat()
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
        seedFlat()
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
        seedFlat()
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
        // It stays for one more report: Google Pay's alert minutes later is not asked about either.
        assertTrue(env.expenses.saidNotPaidBack(theCredit().id))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        clock.advance(Duration.ofMinutes(10))
        plainFromRahul("Rahul Menon")
        assertTrue(settlements().isEmpty())
        assertFalse(asked())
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
        seedFlat()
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
        seedFlat()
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
        seedFlat()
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

    // ---- An SMS that comes after an alert that could only ask, or late ----

    /** The person owes Rahul ₹1,200 and tapped Pay by UPI two minutes ago. */
    private suspend fun payingRahul() {
        seedFlat()
        env.groupExpense(G1, M_RAHUL, 240_000, listOf(M_ME, M_RAHUL))
        matcher.startUpiPayment(G1, M_RAHUL, 120_000)
        clock.advance(Duration.ofMinutes(2))
    }

    private suspend fun sentSms(rupees: String, payee: String, ref: String = "632012340002") =
        bankSms("Sent Rs.$rupees\nFrom HDFC Bank A/C *4521\nTo $payee\nOn 16/11/26\nRef $ref\nNot You?")

    private suspend fun creditSms(rupees: String, payer: String, ref: String = "632012340001") =
        bankSms("Rs $rupees credited to HDFC Bank A/c XX4521 on 16-11-26 by UPI from $payer. UPI Ref $ref. -HDFC Bank")

    /** "Do this every time" for [payee]: split equally with Rahul in Flat 302. */
    private suspend fun everyTime(payee: String, minor: Long) {
        val first = env.smsPayment(minor, payee)
        env.groups.splitPayment(first, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null), rememberRule = true, auto = true)
    }

    private suspend fun debitsOf(payee: String) = env.expenses.observeMonth(YearMonth.of(2026, 11)).first().map { it.expense }
        .filter { it.direction == Direction.DEBIT && it.counterparty.equals(payee, ignoreCase = true) }

    /** The app knows this sender for no bank. Its SMS may act all the same, so it is no copy of an alert that may only ask. */
    @Test fun anSmsOfABankTheAppDoesNotKnowSettlesWhatAnAlertCouldOnlyAskAbout() = runTest {
        payingRahul()
        posted(alert("₹1,200 paid to Rahul Menon"), PHONEPE)
        clock.advance(Duration.ofMinutes(1))
        bankSms("Your A/c No XX1234 debited by INR 1,200.00 on 16-11-2026 to RAHUL MENON by UPI. UPI Ref 632012340002. -Bank of Maharashtra", "VM-MAHABK")

        assertEquals(M_ME, settlements().single().fromMemberId)
        assertTrue(waiting().isEmpty())

        // The other way: Rahul owes ₹1,200 and pays it.
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        clock.advance(Duration.ofHours(1))
        posted(alert("Received ₹1,200 from Rahul Menon"), PAYTM)
        clock.advance(Duration.ofMinutes(1))
        bankSms("Your A/c No XX1234 credited by INR 1,200.00 on 16-11-2026 from RAHUL MENON by UPI. UPI Ref 632012340001. -Bank of Maharashtra", "VM-MAHABK")
        assertEquals(2, settlements().size)
        assertEquals(0L, rahulsBalance())
        assertEquals(1, moneyIn().size)
    }

    /** What the person ignored may have been a payment that did not go through: the one that did is a payment of its own. */
    @Test fun thePaymentAfterAnIgnoredAlertSettlesAndWaits() = runTest {
        payingRahul()
        posted(alert("₹1,200 paid to Rahul Menon"), PHONEPE)
        env.expenses.ignore(waiting().single().expense.id)
        clock.advance(Duration.ofMinutes(4))
        sentSms("1200.00", "RAHUL MENON")
        assertEquals(120_000L, settlements().single().amountMinor)

        // Nothing to settle: it waits, and is announced.
        clock.advance(Duration.ofHours(1))
        posted(alert("₹850 paid to Blue Tokai"), PHONEPE)
        env.expenses.ignore(waiting().single().expense.id)
        clock.advance(Duration.ofMinutes(4))
        sentSms("850.00", "BLUE TOKAI", "632012340003")
        assertEquals("VM-HDFCBK", waiting().single().expense.smsSender)
        assertEquals(waiting().single().expense.id, announced.last())

        // An alert that may only ask stays the copy of what was ignored.
        env.expenses.ignore(waiting().single().expense.id)
        clock.advance(Duration.ofHours(1))
        posted(alert("₹649 paid to Netflix"), PHONEPE)
        env.expenses.ignore(waiting().single().expense.id)
        clock.advance(Duration.ofMinutes(1))
        posted(alert("Received payment", "₹649 paid to Netflix"), PAYTM)
        assertTrue(waiting().isEmpty())
        posted(alert("Payment successful", "Payment for Autopay of ₹649.00 to Netflix was successful. Tap to view."))
        assertEquals(GPAY, waiting().single().expense.notificationApp)
    }

    /** The person ignored the alert, so the rule for its payee does not split the payment without a question. */
    @Test fun noRuleSplitsAPaymentWhoseAlertThePersonIgnored() = runTest {
        seedFlat()
        everyTime("Netflix", 64_900)
        posted(alert("₹649 paid to Netflix"), PHONEPE)
        env.expenses.ignore(waiting().single().expense.id)
        clock.advance(Duration.ofMinutes(2))
        sentSms("649.00", "NETFLIX")
        assertEquals("VM-HDFCBK", waiting().single().expense.smsSender)

        // The same app's own alert, one after the other: an autopay under way, ignored, and then done.
        env.expenses.ignore(waiting().single().expense.id)
        clock.advance(Duration.ofDays(1))
        posted(alert("₹649 paid to Netflix"))
        env.expenses.ignore(waiting().single().expense.id)
        clock.advance(Duration.ofMinutes(2))
        posted(alert("Payment successful", "Payment for Autopay of ₹649.00 to Netflix was successful. Tap to view."))
        assertEquals(GPAY, waiting().single().expense.notificationApp)
    }

    /** Who a payment is from or to is the person's to say: after they changed it, no later report settles or splits it. */
    @Test fun aPaymentThePersonRenamedIsLeftToThem() = runTest {
        rahulOwes()
        posted(alert("Received ₹1,200 from Rahul Menon"), PAYTM)
        env.db.expenseDao().update(theCredit().copy(counterparty = "Office refund"))
        clock.advance(Duration.ofMinutes(1))
        bankSms("Rs.1200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 from VPA rahul@okhdfc (UPI 632012340001)")
        assertTrue(settlements().isEmpty())
        assertEquals("Office refund", theCredit().counterparty)

        // A debit renamed after a payee with a rule.
        everyTime("Rent", 2_460_000)
        clock.advance(Duration.ofHours(1))
        posted(alert("₹24,600 paid to Suresh Kumar"), PHONEPE)
        val rent = waiting().single().expense
        env.expenses.editWaiting(rent.id, "Rent", rent.category, ExpenseScope.ME, note = "my own flat", alwaysThisCategory = false)
        clock.advance(Duration.ofMinutes(1))
        sentSms("24600.00", "SURESH KUMAR", "632012340004")
        assertEquals(ExpenseStatus.DETECTED, env.expenses.get(rent.id)!!.status)
    }

    /** Nor does a started Pay by UPI take a payment they renamed, or gave a category or a note. */
    @Test fun aPaymentThePersonEditedPaysNoFriendByItself() = runTest {
        for ((payee, category, note) in listOf(
            Triple("New shoes", Category.SHOPPING, "for running"), Triple("Nike", Category.SHOPPING, null), Triple("Nike", Category.OTHER, "shoes"),
        )) {
            payingRahul()
            posted(alert("₹1,200 paid to Nike"), PHONEPE)
            val shoes = waiting().single().expense
            env.expenses.editWaiting(shoes.id, payee, category, ExpenseScope.ME, note = note, alwaysThisCategory = false)
            clock.advance(Duration.ofMinutes(1))
            sentSms("1200.00", "NIKE", "63201234000$nextId".take(12))
            assertTrue(settlements().isEmpty())
            assertEquals(ExpenseStatus.DETECTED, env.expenses.get(shoes.id)!!.status)
            env.expenses.ignore(shoes.id)
            clock.advance(Duration.ofHours(1))
        }
    }

    /** Priya and Rahul owe ₹450 each and pay within minutes, one with PhonePe, one with Google Pay. */
    @Test fun twoFriendsWhoPayTheSameAmountBothSettle() = runTest {
        seedFlat()
        env.groupExpense(G1, M_ME, 135_000, listOf(M_ME, M_RAHUL, M_PRIYA))
        posted(alert("Money received", "PRIYA NAIR has sent ₹450 to your bank account HDFC Bank-4521"), PHONEPE)
        clock.advance(Duration.ofMinutes(5))
        posted(alert("Rahul Menon paid you ₹450.00", "Tap to view."))

        assertEquals(setOf(M_PRIYA, M_RAHUL), settlements().map { it.fromMemberId }.toSet())
        // Their SMS are copies, each of its own.
        clock.advance(Duration.ofMinutes(1))
        creditSms("450.00", "RAHUL MENON")
        creditSms("450.00", "PRIYA NAIR", "632012340005")
        assertEquals(2, settlements().size)
        assertEquals(setOf("Priya Nair", "Rahul Menon"), moneyIn().map { it.counterparty }.toSet())
        assertEquals(2, moneyIn().size)
    }

    /** Many banks name nobody: Priya's row keeps the name her alert gave it, and Rahul's money is his own all the same. */
    @Test fun anSmsThatNamesNobodyDoesNotHideTheNextFriend() = runTest {
        seedFlat()
        env.groupExpense(G1, M_ME, 135_000, listOf(M_ME, M_RAHUL, M_PRIYA))
        posted(alert("Priya Nair paid you ₹450.00", "Tap to view."))
        clock.advance(Duration.ofMinutes(1))
        bankSms("Rs 450.00 credited to HDFC Bank A/c XX4521 on 16-11-26 by UPI. UPI Ref 632012340005. -HDFC Bank")
        assertEquals("Priya Nair" to "VM-HDFCBK", moneyIn().single().let { it.counterparty to it.smsSender })
        clock.advance(Duration.ofMinutes(4))
        posted(alert("Rahul Menon paid you ₹450.00", "Tap to view."))
        assertEquals(setOf(M_PRIYA, M_RAHUL), settlements().map { it.fromMemberId }.toSet())
        assertEquals(2, moneyIn().size)
    }

    /** The same when Priya's alert could only ask. Her SMS keeps her row; the question about her stands, as ₹450 was settled just now. */
    @Test fun aFriendsMoneyIsNoCopyOfAnothers() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        seedFlat()
        env.groupExpense(G1, M_ME, 135_000, listOf(M_ME, M_RAHUL, M_PRIYA))
        posted(alert("Received ₹450 from Priya Nair"), PAYTM)
        assertTrue(asked("Was this Priya paying you back?"))
        clock.advance(Duration.ofMinutes(5))
        posted(alert("Rahul Menon paid you ₹450.00", "Tap to view."))
        assertEquals(M_RAHUL, settlements().single().fromMemberId)

        clock.advance(Duration.ofMinutes(5))
        creditSms("450.00", "PRIYA NAIR", "632012340005")
        assertEquals(setOf("VM-HDFCBK", GPAY), moneyIn().map { it.smsSender }.toSet())
        assertEquals(M_RAHUL, settlements().single().fromMemberId)
        assertTrue(asked("Was this Priya paying you back?"))
    }

    /** A name both share is no proof either way: the second one asks. */
    @Test fun moneyFromANameHalfTheSameAsks() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        posted(alert("Money received", "SURESH MENON has sent ₹1,200 to your bank account HDFC Bank-4521"), PHONEPE)
        clock.advance(Duration.ofMinutes(2))
        plainFromRahul("Rahul Menon")
        assertTrue(settlements().isEmpty())
        assertTrue(asked())
        assertEquals(2, moneyIn().size)
    }

    /** The bank's SMS comes 16 minutes after the alert that acted: the same money again, or new money. Only the person knows. */
    @Test fun aLateSmsOfWhatAnAlertDidAsksInsteadOfDoingItAgain() = runTest {
        seedFlat()
        everyTime("Netflix", 64_900)
        posted(alert("Payment successful", "Payment for Autopay of ₹649.00 to Netflix was successful. Tap to view."))
        assertEquals(2, debitsOf("Netflix").count { it.status == ExpenseStatus.ADDED })
        clock.advance(Duration.ofMinutes(16))
        sentSms("649.00", "NETFLIX")

        assertEquals(2, debitsOf("Netflix").count { it.status == ExpenseStatus.ADDED })
        val waits = waiting().single().expense
        assertEquals("VM-HDFCBK", waits.smsSender)
        assertEquals(waits.id, announced.last())
        // The next month's is split again.
        clock.advance(Duration.ofDays(9))
        sentSms("649.00", "NETFLIX", "632912340002")
        assertEquals(3, debitsOf("Netflix").count { it.status == ExpenseStatus.ADDED })
    }

    @Test fun aLateSmsOfAFriendsMoneyAsks() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        plainFromRahul("Rahul Menon")
        assertEquals(1, settlements().size)
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        clock.advance(Duration.ofMinutes(16))
        smsFromRahul()

        assertEquals(1, settlements().size)
        assertEquals(120_000L, rahulsBalance())
        assertTrue(asked())
    }

    /** The other way: the phone was offline, so the alert of what the SMS settled comes 20 minutes later. */
    @Test fun aLateAlertOfWhatTheSmsSettledAsks() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        smsFromRahul()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        clock.advance(Duration.ofMinutes(20))
        plainFromRahul()
        assertEquals(1, settlements().size)
        assertTrue(asked())
        // The next day's is new money.
        clock.advance(Duration.ofDays(1))
        plainFromRahul()
        assertEquals(2, settlements().size)
    }

    /** Nothing tells it from new money of Rahul's, so the person is asked once more, and nothing is settled by itself. */
    @Test fun aLateSmsOfMoneyThePersonSaidNoToAsksAndSettlesNothing() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        posted(alert("Received ₹1,200 from Rahul Menon"), PAYTM)
        env.expenses.answerNotPaidBack(theCredit().id)
        app.getSystemService(NotificationManager::class.java).cancelAll()
        clock.advance(Duration.ofMinutes(16))
        smsFromRahul()
        assertTrue(settlements().isEmpty())
        assertEquals(120_000L, rahulsBalance())
        assertTrue(asked())
    }

    /** "No" was about the first ₹1,200. Hours later Rahul pays the same back, and the app may not keep quiet about it. */
    @Test fun aSecondPaymentAfterANoIsAskedAbout() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        val later: List<suspend () -> Unit> = listOf(
            { plainFromRahul("Rahul Menon") },
            { creditSms("1,200.00", "RAHUL MENON", "6320123${40_000 + nextId}") },
        )
        for (hours in listOf(2L, 6L, 11L)) for ((index, report) in later.withIndex()) {
            posted(alert("₹1,200 received from Rahul Menon", "In your HDFC Bank account"), PAYTM)
            assertTrue(asked())
            env.expenses.answerNotPaidBack(moneyIn().maxBy { it.id }.id)
            app.getSystemService(NotificationManager::class.java).cancelAll()
            clock.advance(Duration.ofHours(hours))
            report()
            val case = "$hours hours later, report $index"
            assertTrue(case, settlements().isEmpty())
            assertTrue(case, asked())
            app.getSystemService(NotificationManager::class.java).cancelAll()
            clock.advance(Duration.ofDays(1))
        }
    }

    // ---- One payment in two rows already, and then its SMS ----

    /** Google Pay's, PhonePe's and BHIM's own alert that Rahul Menon paid ₹1,200. */
    private val rahulsAlerts: List<suspend () -> Unit> = listOf(
        { plainFromRahul("Rahul Menon") },
        { posted(alert("Money received", "RAHUL MENON has sent ₹1,200 to your bank account HDFC Bank-4521"), PHONEPE) },
        {
            posted(
                alert(
                    "Bharat Interface for Money",
                    "Received INR 1200 in your HDFC Bank account(XX4521) from RAHUL MENON (rahul@okaxis). For further details, please check the " +
                        "transaction history on your BHIM app.",
                ),
                BHIM,
            )
        },
    )

    /** The bank's email of Rahul's money, with the reference its SMS will print. */
    private suspend fun emailWithReference(ref: String) = posted(
        alert(
            HDFC_MAIL,
            "Dear Customer,\n\nRs.1200.00 is successfully credited to your account **4521 by VPA rahul@okaxis RAHUL MENON on 16-11-26.\n\n" +
                "Your UPI transaction reference number is $ref.",
        ),
        GMAIL,
    )

    /**
     * An email, the app's alert 16 minutes or more after it (two rows, for nothing told that they are one payment), and then the SMS
     * with the email's reference. "No, something else" about either row holds for it; with no answer it settles, once.
     */
    @Test fun theSmsOfTwoRowsSettlesNothingAfterANoAboutEither() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        var day = 0
        for ((first, second) in listOf(16L to 5L, 20L to 1L, 60L to 10L, 120L to 14L)) for ((index, alert) in rahulsAlerts.withIndex()) for (answered in listOf("mail", "alert", null)) {
            if (day++ == 0) rahulOwes()
            val ref = "6320123${10_000 + nextId}"
            suspend fun rows() = env.expenses.findPossibleCopies(Direction.CREDIT, 120_000, "INR", clock.instant(), null, Duration.ofDays(1)).sortedBy { it.id }
            emailWithReference(ref)
            val mail = rows().single()
            clock.advance(Duration.ofMinutes(first))
            alert()
            val rows = rows()
            assertEquals("two rows", 2, rows.size)
            if (answered != null) env.expenses.answerNotPaidBack(if (answered == "mail") mail.id else rows.last().id)
            clock.advance(Duration.ofMinutes(second))
            creditSms("1,200.00", "RAHUL MENON", ref)
            val case = "$first and $second minutes, app $index, no to the $answered"
            assertEquals(case, if (answered == null) 1 else 0, settlements().size)
            assertEquals(case, "VM-HDFCBK", env.expenses.get(mail.id)!!.smsSender)
            settlements().forEach { env.groups.deleteSettlement(it.id) }
            // The next case is a day of its own, and Rahul owes ₹1,200 again.
            clock.advance(Duration.ofDays(3))
        }
    }

    /** The same with a payment under a rule: what the person added, ignored or split by hand is not split by the SMS. */
    @Test fun theSmsOfTwoRowsSplitsNothingThePersonDealtWith() = runTest {
        seedFlat()
        everyTime("Netflix", 64_900)
        for (answer in listOf("added", "ignored", "nothing")) {
            val before = env.expenses.observeMonth(YearMonth.of(2026, 11)).first().count { it.expense.groupExpenseId != null }
            val ref = "6320123${20_000 + nextId}"
            posted(
                alert(HDFC_MAIL, "Dear Customer,\n\nRs.649.00 has been debited from account **4521 to NETFLIX on 16-11-26.\n\nYour UPI transaction reference number is $ref."),
                GMAIL,
            )
            clock.advance(Duration.ofMinutes(16))
            autopay("649.00")
            val rows = waiting().map { it.expense }.sortedBy { it.id }
            assertEquals(2, rows.size)
            when (answer) {
                "added" -> env.expenses.addWaiting(listOf(rows.last().id))
                "ignored" -> env.expenses.ignoreWaiting(listOf(rows.last().id))
            }
            clock.advance(Duration.ofMinutes(5))
            sentSms("649.00", "NETFLIX", ref)
            val split = env.expenses.observeMonth(YearMonth.of(2026, 11)).first().count { it.expense.groupExpenseId != null } - before
            assertEquals(answer, if (answer == "nothing") 1 else 0, split)
            assertEquals(answer, "VM-HDFCBK", env.expenses.get(rows.first().id)!!.smsSender)
            env.expenses.ignoreWaiting(waiting().map { it.expense.id })
            clock.advance(Duration.ofDays(2))
        }
    }

    /**
     * A plain alert that names the payer otherwise than the person does only asks. The bank's SMS of the same money names them as it
     * always did, so it settles it, as it would had no alert come before.
     */
    @Test fun theSmsSettlesWhatAKnownAlertOnlyAskedAbout() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        plainFromRahul("Rahul K Menon Nair")
        assertTrue(settlements().isEmpty())
        assertTrue(asked())
        clock.advance(Duration.ofMinutes(1))
        smsFromRahul()
        assertEquals(M_RAHUL, settlements().single().fromMemberId)
        assertFalse(asked())
        assertEquals(1, moneyIn().size)
    }

    /** A started Pay by UPI is the person's own, so its SMS settles it also when an alert of it came long before. */
    @Test fun aLateSmsStillSettlesAStartedPayment() = runTest {
        payingRahul()
        posted(alert("₹1,200 paid to Rahul Menon"), PHONEPE)
        clock.advance(Duration.ofMinutes(20))
        sentSms("1200.00", "RAHUL MENON")
        assertEquals(120_000L, settlements().single().amountMinor)
    }

    /** What another friend settled the same day says nothing of this money. */
    @Test fun anotherFriendsSettleUpTakesNothingFromTheSms() = runTest {
        seedFlat()
        env.groupExpense(G1, M_ME, 20_000, listOf(M_ME, M_PRIYA))
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        posted(alert("Priya paid you ₹100.00", "Tap to view."))
        assertEquals(M_PRIYA, settlements().single().fromMemberId)
        clock.advance(Duration.ofMinutes(30))
        posted(alert("Received ₹1,200 from Rahul Menon"), PAYTM)
        clock.advance(Duration.ofMinutes(1))
        smsFromRahul()
        assertEquals(setOf(M_PRIYA, M_RAHUL), settlements().map { it.fromMemberId }.toSet())
        assertEquals(0L, rahulsBalance())
    }

    /** Google Pay updates its alert in place: the title first, "Tap to view." a moment later. */
    @Test fun anAlertUpdatedToAKnownFormSettles() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        posted(alert("Rahul paid you ₹1,200.00"), id = 7)
        assertTrue(settlements().isEmpty())
        assertTrue(asked())
        clock.advance(Duration.ofSeconds(5))
        posted(alert("Rahul paid you ₹1,200.00", "Tap to view."), id = 7)

        assertEquals(120_000L, settlements().single().amountMinor)
        assertFalse(asked())
        assertEquals(1, moneyIn().size)
        // Updated once more, and the SMS after it: nothing new.
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        clock.advance(Duration.ofSeconds(5))
        posted(alert("Rahul paid you ₹1,200.00", "Tap to view."), id = 7)
        clock.advance(Duration.ofMinutes(1))
        smsFromRahul()
        assertEquals(1, settlements().size)
        assertEquals(1, moneyIn().size)
    }

    /** The app's SMS prints an id of its own, the bank's the UPI reference: one rent, split once. */
    @Test fun aPaymentWithTwoIdsIsSplitOnce() = runTest {
        seedFlat()
        everyTime("Rent", 2_460_000)
        bankSms("Paid Rs.24600.00 to Rent via UPI. Txn ID 778812349901.", "VM-GPAYIN")
        clock.advance(Duration.ofMinutes(1))
        sentSms("24600.00", "RENT", "632012340003")
        assertEquals(2, debitsOf("Rent").count { it.status == ExpenseStatus.ADDED })
        assertEquals(2, debitsOf("Rent").size)
    }

    // ---- Who named a payment: the report, an alert that may only ask, or the person ----

    /** The bank's SMS of money from someone it does not name. */
    private suspend fun creditFromNobody(rupees: String, vpa: String = "9876543210@ybl", ref: String = "632012340001") =
        bankSms("Rs.$rupees credited to HDFC Bank A/c XX4521 on 16-11-26 from VPA $vpa (UPI $ref)")

    private suspend fun debitToNobody(rupees: String, vpa: String = "9812345678@ybl") =
        bankSms("Rs.$rupees debited from HDFC Bank A/c XX4521 on 16-11-26 to VPA $vpa (UPI ${632_012_340_100L + nextId})")

    private suspend fun autopay(rupees: String, payee: String = "Netflix") =
        posted(alert("Payment successful", "Payment for Autopay of ₹$rupees to $payee was successful. Tap to view."))

    /** Rahul and Priya owe the person the same [minor] each. */
    private suspend fun bothOwe(minor: Long) {
        seedFlat()
        env.groupExpense(G1, M_ME, 3 * minor, listOf(M_ME, M_RAHUL, M_PRIYA))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private suspend fun rename(id: Long, payee: String) = env.expenses.updateEdited(env.expenses.get(id)!!.copy(counterparty = payee))

    /** A payer the person typed says nothing of what the bank meant: the alert of the same money is no other payment. */
    @Test fun aKnownAlertSettlesNothingAfterThePersonNamedTheSms() = runTest {
        for (minutes in listOf(1L, 16L)) {
            for (answeredNo in listOf(false, true)) {
                rahulOwesAgain()
                creditFromNobody("1200.00", ref = "6320123${10_000 + nextId}")
                val sms = moneyIn().maxBy { it.id }
                rename(sms.id, "Concert tickets")
                if (answeredNo) env.expenses.answerNotPaidBack(sms.id)
                val before = moneyIn().size
                clock.advance(Duration.ofMinutes(minutes))
                plainFromRahul("Rahul Menon")
                val case = "$minutes minutes later, answered no $answeredNo"
                assertTrue(case, settlements().isEmpty())
                assertEquals(case, before + if (minutes == 1L) 0 else 1, moneyIn().size)
                assertEquals(case, "Concert tickets", env.expenses.get(sms.id)!!.counterparty)
                clock.advance(Duration.ofDays(1))
            }
        }
    }

    private suspend fun rahulOwesAgain() {
        if (env.groups.observeGroup(G1).first() == null) rahulOwes()
    }

    @Test fun aKnownAlertSplitsNothingAfterThePersonNamedTheSms() = runTest {
        seedFlat()
        everyTime("Netflix", 64_900)
        for (minutes in listOf(1L, 16L)) {
            debitToNobody("649.00")
            val sms = waiting().first().expense
            env.expenses.editWaiting(sms.id, "Phone bill", sms.category, sms.scope, note = null, alwaysThisCategory = false)
            clock.advance(Duration.ofMinutes(minutes))
            autopay("649.00")
            assertEquals("$minutes minutes later", 1, debitsOf("Netflix").count { it.status == ExpenseStatus.ADDED })
            assertTrue(waiting().all { it.expense.status == ExpenseStatus.DETECTED })
            waiting().forEach { env.expenses.ignore(it.expense.id) }
            clock.advance(Duration.ofDays(1))
        }
    }

    /**
     * An alert that may only ask, also one that says it failed, named Rahul. The bank's SMS names nobody: it may be Priya's money, so
     * the name is shown and the question stands.
     */
    @Test fun anSmsThatNamesNobodySettlesNothingByTheNameOfAnUnsureAlert() = runTest {
        bothOwe(120_000)
        val alerts = listOf(
            Triple("Rahul Menon paid you ₹1,200.00", "To your bank account", GPAY),
            Triple("Rahul Menon says they paid you ₹1,200.00", "Did you get it? Confirm", GPAY),
            Triple("₹1,200 received from Rahul Menon", "", PHONEPE),
            Triple(HDFC_MAIL, "Dear Customer,\n\nRs.1200.00 is successfully credited to your account **4521 by VPA rahul@okhdfc RAHUL MENON on 16-11-26.", GMAIL),
        )
        for ((index, alert) in alerts.withIndex()) {
            posted(alert(alert.first, alert.second), alert.third)
            assertTrue("alert $index", asked())
            clock.advance(Duration.ofMinutes(4))
            creditFromNobody("1200.00", ref = "63201234000$index")
            assertEquals("alert $index", index + 1, moneyIn().size)
            assertTrue("alert $index", moneyIn().all { it.counterparty!!.startsWith("Rahul Menon") && it.smsSender == "VM-HDFCBK" })
            assertTrue("alert $index", settlements().isEmpty())
            assertTrue("alert $index", asked())
            clock.advance(Duration.ofHours(1))
        }
        // One that failed is no money, and its name goes nowhere.
        posted(alert("Money not received", "RAHUL MENON has sent ₹1,200 to your bank account HDFC Bank-4521 but the bank returned it"), PHONEPE)
        posted(alert("Rahul Menon paid you ₹1,200.00", "Couldn't be credited to your bank account"))
        clock.advance(Duration.ofMinutes(4))
        creditFromNobody("1200.00", ref = "632012340009")
        assertEquals(null, moneyIn().maxBy { it.id }.counterparty)
        assertTrue(settlements().isEmpty())
    }

    /** The SMS prints Priya's own UPI ID: it is her money, whatever the alert that may only ask said. */
    @Test fun anSmsThatNamesAnotherFriendIsTheirs() = runTest {
        bothOwe(120_000)
        posted(alert("₹1,200 received from Rahul Menon"), PHONEPE)
        assertTrue(asked())
        clock.advance(Duration.ofMinutes(4))
        creditFromNobody("1200.00", vpa = "priya@okaxis")

        assertEquals(M_PRIYA, settlements().single().fromMemberId)
        assertEquals(120_000L, rahulsBalance())
        assertFalse(asked())
        assertEquals(null to "priya@okaxis", theCredit().let { it.counterparty to it.counterpartyVpa })
    }

    @Test fun anSmsThatNamesNobodyIsNotSplitByTheNameOfAnUnsureAlert() = runTest {
        seedFlat()
        everyTime("Rent", 2_460_000)
        for ((index, text) in listOf("", "From HDFC Bank", "UPI Ref 632012340002").withIndex()) {
            posted(alert("₹24,600 paid to Rent", text), PAYTM)
            clock.advance(Duration.ofMinutes(4))
            debitToNobody("24600.00")
            val row = waiting().single().expense
            assertEquals("$index", "Rent" to "VM-HDFCBK", row.counterparty to row.smsSender)
            env.expenses.ignore(row.id)
            clock.advance(Duration.ofDays(1))
        }
        // The same SMS with the name does it.
        posted(alert("₹24,600 paid to Rent"), PAYTM)
        clock.advance(Duration.ofMinutes(4))
        sentSms("24600.00", "RENT", "632012340003")
        assertTrue(waiting().isEmpty())
        assertEquals(2, debitsOf("Rent").count { it.status == ExpenseStatus.ADDED })
    }

    /** Edited with "Do this every time" on or off, a waiting payment is the person's: no Pay by UPI takes it. */
    @Test fun aPaymentEditedForEveryTimePaysNoFriendByItself() = runTest {
        var ref = 632_012_340_010L
        for (everyTime in listOf(true, false)) {
            for (named in listOf(true, false)) {
                payingRahul()
                posted(alert("₹1,200 paid to Nike"), PHONEPE)
                val shoes = waiting().single().expense
                assertTrue(env.expenses.editWaiting(shoes.id, null, Category.SHOPPING, ExpenseScope.ME, note = null, alwaysThisCategory = everyTime))
                clock.advance(Duration.ofMinutes(1))
                if (named) sentSms("1200.00", "NIKE", "${ref++}") else debitToNobody("1200.00")
                val case = "every time $everyTime, named $named"
                assertTrue(case, settlements().isEmpty())
                assertEquals(case, ExpenseStatus.DETECTED, env.expenses.get(shoes.id)!!.status)
                env.expenses.ignore(shoes.id)
                clock.advance(Duration.ofDays(1))
            }
        }
    }

    @Test fun aPaymentEditedForEveryTimeIsNotSplitByARule() = runTest {
        seedFlat()
        everyTime("Netflix", 64_900)
        for ((index, everyTime) in listOf(true, false).withIndex()) {
            posted(alert("₹649 paid to Netflix"), PHONEPE)
            val film = waiting().single().expense
            env.expenses.editWaiting(film.id, null, film.category, ExpenseScope.FAMILY, note = null, alwaysThisCategory = everyTime)
            clock.advance(Duration.ofMinutes(1))
            sentSms("649.00", "NETFLIX", "63201234005$index")
            assertEquals("every time $everyTime", film.id, waiting().single().expense.id)
            env.expenses.ignore(film.id)
            clock.advance(Duration.ofDays(1))
        }
    }

    /** The SMS named nobody and the phone asked about the wrong friend: Google Pay's own alert says who it was. */
    @Test fun aKnownAlertNamesTheMoneyTheSmsDidNot() = runTest {
        bothOwe(45_000)
        creditFromNobody("450.00")
        assertTrue(asked("Was this Priya paying you back?"))
        clock.advance(Duration.ofMinutes(1))
        posted(alert("Rahul Menon paid you ₹450.00", "Tap to view."))

        assertEquals("Rahul Menon" to "VM-HDFCBK", theCredit().let { it.counterparty to it.smsSender })
        assertEquals(M_RAHUL, settlements().single().fromMemberId)
        assertFalse(asked("Was this Priya paying you back?"))
        // Priya's money, a minute later, is her own.
        clock.advance(Duration.ofMinutes(1))
        posted(alert("Priya Nair paid you ₹450.00", "Tap to view."))
        assertEquals(setOf(M_PRIYA, M_RAHUL), settlements().map { it.fromMemberId }.toSet())
        assertEquals(2, moneyIn().size)
        // The SMS of hers names nobody either: one more report, and nothing is settled again.
        env.groupExpense(G1, M_ME, 135_000, listOf(M_ME, M_RAHUL, M_PRIYA))
        clock.advance(Duration.ofMinutes(1))
        creditFromNobody("450.00", vpa = "9812345678@ybl", ref = "632012340005")
        assertEquals(2, settlements().size)
        assertEquals(2, moneyIn().size)
    }

    /** What the person said of the money meanwhile holds. */
    @Test fun aKnownAlertSettlesNoMoneyThePersonAnswered() = runTest {
        bothOwe(45_000)
        creditFromNobody("450.00")
        env.expenses.answerNotPaidBack(theCredit().id)
        app.getSystemService(NotificationManager::class.java).cancelAll()
        clock.advance(Duration.ofMinutes(1))
        posted(alert("Rahul Menon paid you ₹450.00", "Tap to view."))
        assertTrue(settlements().isEmpty())
        assertFalse(asked())
        // One that comes too late to be a copy for sure may be new money: it asks.
        clock.advance(Duration.ofMinutes(20))
        posted(alert("Rahul Menon paid you ₹450.00", "Payment from PhonePe"))
        assertTrue(settlements().isEmpty())
        assertTrue(asked())
    }

    /** A friend who may have a loan too is asked about, by the name the alert gave. */
    @Test fun aQuestionAboutTheWrongFriendIsAskedAgain() = runTest {
        bothOwe(45_000)
        creditFromNobody("450.00")
        assertTrue(asked("Was this Priya paying you back?"))
        clock.advance(Duration.ofMinutes(1))
        // Another surname: near enough to ask about Rahul, not to settle.
        posted(alert("RAHUL SHARMA paid you ₹450.00", "Tap to view."))
        assertTrue(settlements().isEmpty())
        assertTrue(asked())
        assertFalse(asked("Was this Priya paying you back?"))
    }

    @Test fun aKnownAlertGivesTheSmsThePayeeItsRuleIsFor() = runTest {
        seedFlat()
        everyTime("Netflix", 64_900)
        debitToNobody("649.00")
        val waits = waiting().single().expense
        clock.advance(Duration.ofMinutes(1))
        autopay("649.00")
        val row = env.expenses.get(waits.id)!!
        assertEquals("Netflix" to "VM-HDFCBK", row.counterparty to row.smsSender)
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(32_450L, row.myShareMinor)
        assertTrue(waiting().isEmpty())
    }

    /** A sentence can stand where a known alert prints the payer. Any word the friend is not known by costs a tap, never a debt. */
    @Test fun aNameThatIsNotTheFriendsOwnAsks() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        val names = listOf(
            "1 Year Ago Rahul", "Last November Rahul", "How Rahul", "Unpaid Rahul", "3 Friends Rahul", "Rahul & Priya", "Anniversary Rahul", "Rahul Hardly", "Throwback Rahul",
            "Rahul Unsuccessfully", "Rahul Supposedly", "Rahul Falsely", "Rahul Allegedly", "Rahul Partly", "Rahul Reportedly", "Rahul Possibly", "Rahul Attempted",
            "Rahul Offered", "Rahul Via Priya", "Rahul Menon Undone", "Rahul Menon Void", "Rahul Sharma", "Rahul ना", "Rahul Menon न",
        )
        for ((index, name) in names.withIndex()) {
            if (index % 2 == 0) plainFromRahul(name) else posted(alert("Money received", "$name has sent ₹1,200 to your bank account HDFC Bank-4521"), PHONEPE)
            assertTrue(name, settlements().isEmpty())
            assertTrue(name, asked())
            app.getSystemService(NotificationManager::class.java).cancelAll()
            clock.advance(Duration.ofDays(1))
        }
        plainFromRahul("Mr. RAHUL MENON")
        assertEquals(M_RAHUL, settlements().single().fromMemberId)
    }

    // ---- All a notification shows ----

    /** The big text is what the shade shows opened; the ordinary text and the line beside the app's name count as well. */
    @Test fun whatTheBigTextDoesNotRepeatCounts() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rahulOwes()
        val gpay = "Rahul Menon paid you ₹1,200.00"
        val phonePe = "RAHUL MENON has sent ₹1,200 to your bank account HDFC Bank-4521"
        fun shown(title: String, text: String, big: String?, sub: String? = null): Notification = Notification.Builder(app, CHANNEL)
            .setContentTitle(title).setContentText(text).setSubText(sub)
            .apply { if (big != null) setStyle(Notification.BigTextStyle().bigText(big)) }.build()
        posted(shown(gpay, "This payment is pending", "Tap to view."))
        posted(shown(gpay, "Couldn't be credited to your bank account", "Tap to view."))
        posted(shown("Money received", "Pending: the bank has not confirmed", phonePe), PHONEPE)
        posted(shown(gpay, "Tap to view.", null, sub = "Payment pending"))
        assertTrue(moneyIn().isEmpty())
        assertTrue(settlements().isEmpty())
        // Words that say nothing against it: it is listed, and asks.
        posted(shown(gpay, "For the trip", "Tap to view."))
        assertTrue(settlements().isEmpty())
        assertTrue(asked())
        assertEquals(1, moneyIn().size)

        // The same line twice is the known form.
        clock.advance(Duration.ofDays(1))
        posted(shown("Money received", "RAHUL MENON has sent ₹1,200 to your bank…", phonePe), PHONEPE)
        assertEquals(M_RAHUL, settlements().single().fromMemberId)
    }

    private suspend fun waiting() = env.expenses.observeDetected().first()

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PHONEPE = "com.phonepe.app"
        const val PAYTM = "net.one97.paytm"
        const val BHIM = "in.org.npci.upiapp"
        const val GMAIL = "com.google.android.gm"
        const val HDFC_APP = "com.snapwork.hdfc"
        const val HDFC_MAIL = "HDFC Bank InstaAlerts"
        const val CHANNEL = "made-up"
        const val SWIGGY_SMS = "Sent Rs.450.00\nFrom HDFC Bank A/C *4521\nTo SWIGGY\nOn 16/11/26\nRef 632045671234\nNot You?"
    }
}
