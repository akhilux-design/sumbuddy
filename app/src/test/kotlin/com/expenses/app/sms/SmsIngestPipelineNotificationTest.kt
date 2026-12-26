package com.expenses.app.sms

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.ReadOutcome
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ingest.InboxSms
import com.expenses.app.ingest.NotificationPost
import com.expenses.app.notify.PaymentApps
import com.expenses.parser.AppKind
import com.expenses.parser.AppNotification
import com.expenses.parser.Direction
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Payments read from payment notifications (1.0.0, part A; build/keep/v1.0.0/spec.md b4, b5) and how they meet SMS
 * payments. Every notification here is made up.
 */
@RunWith(RobolectricTestRunner::class)
class SmsIngestPipelineNotificationTest {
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
        readNotifications = test.readNotifications,
    )

    @After fun close() = test.close()

    @Test fun aDebitWaitsWithItsAppAndNoText() = runTest {
        val result = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹180 to Swiggy", "", nov(16, 9, 12)))

        val debit = result.detected.single()
        assertEquals(ExpenseStatus.DETECTED, debit.status)
        assertEquals(18_000L, debit.amountMinor)
        assertEquals("Swiggy", debit.counterparty)
        assertEquals(GPAY, debit.notificationApp)
        assertEquals(GPAY, debit.smsSender)
        assertNull(debit.smsId)
        assertNull(debit.originalMessage)
        assertNull(debit.accountId)
        assertEquals(PaidWith.UPI, debit.paidWith)
        assertEquals(nov(16, 9, 12), debit.smsReceivedAt)
        assertEquals(debit, test.expenses.get(debit.id))
        // Listed and waiting, but not one of the known forms: it may do nothing by itself.
        assertFalse(result.actsAlone(debit))
        assertEquals(mapOf(ReadOutcome.PAYMENT_UNSURE to 1), counts())
    }

    @Test fun moneyInIsAddedAsSmsMoneyInIs() = runTest {
        val result = pipeline.ingestNotification(post(GPAY, "k1", "Rahul Menon paid you ₹200.00", "Tap to view.", nov(16, 8, 40)))

        val credit = result.credits.single()
        assertEquals(Direction.CREDIT, credit.direction)
        assertEquals(ExpenseStatus.ADDED, credit.status)
        assertTrue(result.detected.isEmpty())
        // Google Pay's own words, whole: it may act.
        assertTrue(result.actsAlone(credit))
        assertEquals(mapOf(ReadOutcome.PAYMENT to 1), counts())
    }

    @Test fun anUnreadableNotificationIsOnlyCounted() = runTest {
        val result = pipeline.ingestNotification(post(GPAY, "k1", "You received money", "Tap to see who sent it.", nov(16, 8, 30)))

        assertTrue(result.detected.isEmpty() && result.credits.isEmpty() && result.reviewItems.isEmpty())
        assertEquals(0, count("expenses"))
        // A Needs review item would keep the text.
        assertEquals(0, count("review_items"))
        assertEquals(mapOf(ReadOutcome.UNREADABLE to 1), counts())
    }

    @Test fun anOfferIsSkipped() = runTest {
        val result = pipeline.ingestNotification(post(GPAY, "k1", "Win up to ₹1,000 cashback", "Pay any bill this week. T&C apply.", nov(16, 9, 0)))

        assertEquals(1, result.skipped)
        assertEquals(0, count("expenses"))
        assertEquals(mapOf(ReadOutcome.SKIPPED to 1), counts())
    }

    @Test fun theSamePostReadTwiceIsStoredOnce() = runTest {
        val once = post(GPAY, "k1", "Paid ₹180 to Swiggy", "", nov(16, 9, 12))
        pipeline.ingestNotification(once)

        // A listener reconnect reads what is still in the shade again.
        val again = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹180 to Swiggy", "", nov(16, 9, 12)))

        assertEquals(1, again.alreadyRead)
        assertTrue(again.detected.isEmpty())
        assertEquals(1, count("expenses"))
        assertEquals(1, count("read_notifications"))
    }

    /**
     * W3 deep review: the very same post (its place and post time) read again after an update whose parser reads its
     * text otherwise (here the payee, which it did not read before) is still read once.
     */
    @Test fun theSamePostReadAgainWithOtherFactsIsStoredOnce() = runTest {
        pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹180", "", nov(16, 9, 12)))

        val again = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹180 to Swiggy", "", nov(16, 9, 12)))

        assertEquals(1, again.alreadyRead)
        assertTrue(again.detected.isEmpty())
        assertEquals(1, count("expenses"))
        assertEquals(1, count("read_notifications"))
        // The same place posted anew later is not that post: the rules after the read-once check decide.
        val later = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹60 to Chai Point", "", nov(16, 9, 30)))
        assertEquals(1, later.detected.size)
    }

    @Test fun theSameAlertPostedAgainWithinTenMinutesIsADuplicate() = runTest {
        pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹180 to Swiggy", "", nov(16, 9, 12)))

        // The app posts the same alert again in the same place, with a new time.
        val repost = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹180 to Swiggy", "", nov(16, 9, 20)))

        assertEquals(1, repost.duplicates)
        assertEquals(1, count("expenses"))
        assertEquals(mapOf(ReadOutcome.PAYMENT_UNSURE to 1, ReadOutcome.DUPLICATE to 1), counts())
    }

    @Test fun theSamePlaceLaterWithNewFactsIsANewPayment() = runTest {
        pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹180 to Swiggy", "", nov(16, 9, 12)))

        val next = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹60 to Chai Point", "", nov(16, 9, 24)))

        assertEquals(6_000L, next.detected.single().amountMinor)
        assertEquals(2, count("expenses"))
    }

    @Test fun anUnreadableAlertPostedAgainIsCountedOnce() = runTest {
        pipeline.ingestNotification(post(GPAY, "k1", "You received money", "Tap to see who sent it.", nov(16, 8, 30)))
        pipeline.ingestNotification(post(GPAY, "k1", "You received money", "Tap to see who sent it.", nov(16, 8, 32)))

        assertEquals(mapOf(ReadOutcome.UNREADABLE to 1, ReadOutcome.SKIPPED to 1), counts())
    }

    @Test fun twoTeasFromOneAppAreTwoPayments() = runTest {
        pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹20 to Chai Point", "", nov(16, 16, 0)))
        val second = pipeline.ingestNotification(post(GPAY, "k2", "Paid ₹20 to Chai Point", "", nov(16, 16, 3)))

        assertEquals(1, second.detected.size)
        assertEquals(2, count("expenses"))
    }

    @Test fun theSamePaymentFromTwoAppsIsStoredOnce() = runTest {
        pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", HDFC_UPI_EMAIL, nov(16, 14, 20), AppKind.EMAIL))
        val app = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹250 to Rahul Menon", "", nov(16, 14, 21)))
        val another = pipeline.ingestNotification(post(PHONEPE, "k2", "Paid ₹250 to Rahul Menon", "", nov(16, 14, 22)))

        assertEquals(1, app.duplicates)
        assertEquals(1, another.duplicates)
        assertTrue(another.takenOver.isEmpty())
        // None of the three is sure, so the first report keeps the row.
        assertTrue(app.takenOver.isEmpty())
        assertEquals(GMAIL, test.expenses.observeDetected().first().single().expense.notificationApp)
    }

    @Test fun aLaterBankSmsRewritesTheRowAndItBecomesAnSmsPayment() = runTest {
        val read = pipeline.ingestNotification(post(PHONEPE, "k1", "Paid ₹450 to Swiggy", SWIGGY_FROM_HDFC, nov(16, 13, 1))).detected.single()
        test.expenses.add(read.id, Category.FOOD)

        val sms = pipeline.ingest(listOf(sms(1, HDFC, SWIGGY_BANK, nov(16, 13, 2))))

        assertTrue(sms.detected.isEmpty())
        assertEquals(1, count("expenses"))
        val row = test.expenses.get(read.id)!!
        assertNull(row.notificationApp)
        assertEquals(HDFC, row.smsSender)
        assertEquals(1L, row.smsId)
        assertEquals(SWIGGY_BANK, row.originalMessage)
        // The person's decision stays.
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(Category.FOOD, row.category)
        assertEquals(1, count("read_sms", "outcome = 'PAYMENT'"))
    }

    /**
     * W3 deep review: two ₹500 payments from one app (the two-teas rule keeps both); the bank's SMS for the Uber one
     * rewrites the Uber row, by its payee, and the Swiggy row stays as it was with the person's category.
     */
    @Test fun aBankSmsRewritesTheRowOfItsOwnPayee() = runTest {
        val swiggy = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹500 to Swiggy", "", nov(16, 13, 0))).detected.single()
        val uber = pipeline.ingestNotification(post(GPAY, "k2", "Paid ₹500 to Uber", "", nov(16, 13, 5))).detected.single()
        test.expenses.add(swiggy.id, Category.FOOD)
        test.expenses.add(uber.id, Category.TRAVEL)

        pipeline.ingest(listOf(sms(1, HDFC, UBER_BANK, nov(16, 13, 6))))

        assertEquals(2, count("expenses"))
        val uberRow = test.expenses.get(uber.id)!!
        assertNull(uberRow.notificationApp)
        assertEquals(HDFC, uberRow.smsSender)
        assertEquals(Category.TRAVEL, uberRow.category)
        val swiggyRow = test.expenses.get(swiggy.id)!!
        assertEquals(GPAY, swiggyRow.notificationApp)
        assertEquals("Swiggy", swiggyRow.counterparty)
        assertEquals(Category.FOOD, swiggyRow.category)
    }

    /** The payee before the time: the bank's SMS for Swiggy rewrites the Swiggy row, though the Uber one is nearer. */
    @Test fun thePayeeComesBeforeTheNearestTime() = runTest {
        val swiggy = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹500 to Swiggy", "", nov(16, 13, 0))).detected.single()
        val uber = pipeline.ingestNotification(post(GPAY, "k2", "Paid ₹500 to Uber", "", nov(16, 13, 5))).detected.single()

        pipeline.ingest(listOf(sms(1, HDFC, SWIGGY_500_BANK, nov(16, 13, 6))))

        assertNull(test.expenses.get(swiggy.id)!!.notificationApp)
        assertEquals(GPAY, test.expenses.get(uber.id)!!.notificationApp)
    }

    /** With no payee to tell them apart, the nearest in time: the 13:05 row for an SMS of 13:06. */
    @Test fun withNoPayeeTheNearestRowIsRewritten() = runTest {
        val first = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹500", "", nov(16, 13, 0))).detected.single()
        val second = pipeline.ingestNotification(post(GPAY, "k2", "Paid ₹500", "", nov(16, 13, 5))).detected.single()

        pipeline.ingest(listOf(sms(1, HDFC, UBER_BANK, nov(16, 13, 6))))

        assertEquals(GPAY, test.expenses.get(first.id)!!.notificationApp)
        assertNull(test.expenses.get(second.id)!!.notificationApp)
    }

    /**
     * Two HDFC alert emails print their references; the bank's SMS with the second reference rewrites the second row,
     * never the first, and an SMS whose reference no row prints is a payment of its own.
     */
    @Test fun aBankSmsNeverRewritesARowThatPrintsAnotherReference() = runTest {
        val one = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", upiEmail("swiggy@icici", "SWIGGY", REF_1), nov(16, 13, 0), AppKind.EMAIL))
            .detected.single()
        val two = pipeline.ingestNotification(post(GMAIL, "m2", "HDFC Bank InstaAlerts", upiEmail("uber@axis", "UBER", REF_2), nov(16, 13, 4), AppKind.EMAIL))
            .detected.single()
        assertEquals(REF_1, one.referenceId)
        assertEquals(REF_2, two.referenceId)

        pipeline.ingest(listOf(sms(1, HDFC, bankSms("UBER", REF_2), nov(16, 13, 5))))

        assertEquals(GMAIL, test.expenses.get(one.id)!!.notificationApp)
        assertEquals(REF_1, test.expenses.get(one.id)!!.referenceId)
        assertNull(test.expenses.get(two.id)!!.notificationApp)
        assertEquals(REF_2, test.expenses.get(two.id)!!.referenceId)

        // A third payment of ₹500 whose SMS prints a reference no row has: a new row, the first row untouched.
        val third = pipeline.ingest(listOf(sms(2, HDFC, bankSms("CHAAYOS", REF_3), nov(16, 13, 7))))
        assertEquals(1, third.detected.size)
        assertEquals(GMAIL, test.expenses.get(one.id)!!.notificationApp)
        assertEquals(3, count("expenses"))
    }

    // ---- W14 review, BW14a-1: a payee the person changed stays when the bank's SMS comes ----

    private suspend fun rename(id: Long, payee: String) =
        assertTrue(test.expenses.editWaiting(id, payee, Category.FOOD, ExpenseScope.ME, note = null, alwaysThisCategory = false))

    /** The person named the payment while it waited; the bank's SMS, live or read by a later scan, gives the rest only. */
    @Test fun aPayeeThePersonTypedStaysWhenTheBankSmsComes() = runTest {
        val read = pipeline.ingestNotification(post(PHONEPE, "k1", "Paid ₹450 to Swiggy", SWIGGY_FROM_HDFC, nov(16, 13, 1))).detected.single()
        rename(read.id, "Lunch with Asha")

        // Two days later the scan reads the SMS the phone got at 13:02.
        pipeline.ingest(listOf(sms(1, HDFC, SWIGGY_BANK, nov(16, 13, 2)), sms(2, HDFC, TEA_1, nov(18, 9, 0))))

        val row = test.expenses.get(read.id)!!
        assertEquals("Lunch with Asha", row.counterparty)
        assertNull(row.notificationApp)
        assertEquals(HDFC, row.smsSender)
        assertEquals("632045671234", row.referenceId)
        assertEquals("4521", test.accounts.get(row.accountId!!)!!.last4)
        assertEquals(2, count("expenses"))
    }

    @Test fun aNameTypedForAUpiIdStaysAndTheUpiIdComesFromTheBank() = runTest {
        val read = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹500 to rahul.menon@okaxis", "", nov(16, 13, 0))).detected.single()
        assertNull(read.counterparty)
        rename(read.id, "Rahul, rent")

        pipeline.ingest(listOf(sms(1, HDFC, bankSms("RAHUL MENON", REF_1), nov(16, 13, 1))))

        val row = test.expenses.get(read.id)!!
        assertEquals("Rahul, rent", row.counterparty)
        assertEquals("rahul.menon@okaxis", row.counterpartyVpa)
        assertEquals(REF_1, row.referenceId)
    }

    @Test fun aPayeeThePersonTookOffStaysOff() = runTest {
        val read = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹500 to Uber", "", nov(16, 13, 0))).detected.single()
        rename(read.id, "")

        pipeline.ingest(listOf(sms(1, HDFC, UBER_BANK, nov(16, 13, 1))))

        assertNull(test.expenses.get(read.id)!!.counterparty)
    }

    /** Another app's SMS keeps its text, so its payee is read again and compared. */
    @Test fun aPayeeTypedOnAnotherAppsSmsStaysToo() = runTest {
        val typed = pipeline.ingest(listOf(sms(1, APP_SMS, SWIGGY_APP, nov(16, 13, 1)))).detected.single()
        rename(typed.id, "Lunch with Asha")
        val untouched = pipeline.ingest(listOf(sms(2, APP_SMS, CHAI_APP, nov(16, 16, 0)))).detected.single()

        pipeline.ingest(listOf(sms(3, HDFC, SWIGGY_BANK, nov(16, 13, 2)), sms(4, HDFC, CHAI_BANK, nov(16, 16, 1))))

        assertEquals("Lunch with Asha", test.expenses.get(typed.id)!!.counterparty)
        assertEquals("Chai Point Koramangala", test.expenses.get(untouched.id)!!.counterparty)
        assertEquals(HDFC, test.expenses.get(untouched.id)!!.smsSender)
    }

    /** What nobody changed is the bank's to name: a UPI ID alone, another spelling, and a payment named after its card. */
    @Test fun aPayeeNobodyChangedTakesTheBanksName() = runTest {
        test.db.accountDao().insert(
            Account(bank = "HDFC Bank", type = AccountType.CREDIT_CARD, last4 = "2217", displayName = "HDFC Millennia", firstSeenAt = nov(1)),
        )
        val rahul = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹500 to rahul.menon@okaxis", "", nov(16, 13, 0))).detected.single()
        val card = pipeline.ingestNotification(
            post(GPAY, "k2", "Payment successful", "Payment of ₹12,345 towards your HDFC Bank Credit Card XX2217 is successful.", nov(16, 15, 0)),
        ).detected.single()
        assertEquals("HDFC Millennia ••2217", card.counterparty)
        val swiggy = pipeline.ingestNotification(post(PHONEPE, "k3", "Paid ₹450 to Swiggy Limited", "", nov(16, 17, 0))).detected.single()

        pipeline.ingest(
            listOf(
                sms(1, HDFC, bankSms("RAHUL MENON", REF_1), nov(16, 13, 1)),
                sms(2, HDFC, bankSms("CRED CLUB", REF_2).replace("Rs.500.00", "Rs.12345.00"), nov(16, 15, 1)),
                sms(3, HDFC, SWIGGY_BANK, nov(16, 17, 1)),
            ),
        )

        assertEquals("Rahul Menon", test.expenses.get(rahul.id)!!.counterparty)
        assertEquals("Cred Club", test.expenses.get(card.id)!!.counterparty)
        assertEquals("Swiggy", test.expenses.get(swiggy.id)!!.counterparty)
    }

    // ---- W14 review, BW14-5: the category of a payment whose first report named nobody ----

    private suspend fun paidNobody(key: String, at: Instant): Expense =
        pipeline.ingestNotification(post(GPAY, key, "Payment successful", "₹500 paid.", at)).detected.single()

    /** The app's alert named nobody, so it was guessed as Other. The bank's SMS names the payee: the guess is made again. */
    @Test fun aPayeeTheBanksSmsNamesGivesTheRowItsCategory() = runTest {
        test.expenses.rememberCategory("Suresh Kumar", Category.RENT_AND_BILLS, ExpenseScope.FAMILY)
        val food = paidNobody("k1", nov(16, 9, 0))
        val bill = paidNobody("k2", nov(16, 12, 0))
        val rent = paidNobody("k3", nov(16, 15, 0))
        val nobodyKnown = paidNobody("k4", nov(16, 18, 0))
        assertEquals(Category.OTHER, food.category)

        pipeline.ingest(
            listOf(
                sms(1, HDFC, bankSms("SWIGGY", REF_1), nov(16, 9, 1)),
                sms(2, HDFC, bankSms("CRED Club", REF_2), nov(16, 12, 1)),
                sms(3, HDFC, bankSms("SURESH KUMAR", REF_3), nov(16, 15, 1)),
                sms(4, HDFC, bankSms("QWERTY LLP", "632045670004"), nov(16, 18, 1)),
            ),
        )

        assertEquals(4, count("expenses"))
        assertEquals(Category.FOOD, test.expenses.get(food.id)!!.category)
        assertEquals(Category.CARD_BILL, test.expenses.get(bill.id)!!.category)
        // "Do this every time" gives the category and Family, as a payment read from the SMS alone gets them.
        assertEquals(Category.RENT_AND_BILLS, test.expenses.get(rent.id)!!.category)
        assertEquals(ExpenseScope.FAMILY, test.expenses.get(rent.id)!!.scope)
        assertEquals(Category.OTHER, test.expenses.get(nobodyKnown.id)!!.category)
        assertEquals("Qwerty LLP", test.expenses.get(nobodyKnown.id)!!.counterparty)
    }

    /** What the person decided stays: a category they chose, a payee they typed, and a payment they added. */
    @Test fun aCategoryThePersonChoseOrAnAddedPaymentIsNotGuessedAgain() = runTest {
        val chosen = paidNobody("k1", nov(16, 9, 0))
        test.expenses.setCategory(chosen.id, Category.SHOPPING)
        val added = paidNobody("k2", nov(16, 12, 0))
        test.expenses.add(added.id, Category.OTHER)
        val typed = paidNobody("k3", nov(16, 15, 0))
        assertTrue(test.expenses.editWaiting(typed.id, "Asha", Category.OTHER, ExpenseScope.ME, note = null, alwaysThisCategory = false))

        pipeline.ingest(
            listOf(
                sms(1, HDFC, bankSms("SWIGGY", REF_1), nov(16, 9, 1)),
                sms(2, HDFC, bankSms("SWIGGY", REF_2), nov(16, 12, 1)),
                sms(3, HDFC, bankSms("SWIGGY", REF_3), nov(16, 15, 1)),
            ),
        )

        assertEquals(3, count("expenses"))
        assertEquals(Category.SHOPPING, test.expenses.get(chosen.id)!!.category)
        assertEquals(Category.OTHER, test.expenses.get(added.id)!!.category)
        assertEquals(Category.OTHER, test.expenses.get(typed.id)!!.category)
        assertEquals("Asha", test.expenses.get(typed.id)!!.counterparty)
    }

    /** An alert that pays a card's bill but prints no digits is a Card bill payment too, from the first report on. */
    @Test fun aCardBillPaidWithNoDigitsIsACardBillPayment() = runTest {
        val alerts = listOf(
            "Payment successful" to "₹12,345 paid towards your HDFC credit card bill",
            "HDFC Bank" to "Your HDFC Bank credit card bill payment of ₹12,345 is successful",
            "Payment successful" to "₹12,345 paid to HDFC Bank Credit Card",
        )
        for ((index, alert) in alerts.withIndex()) {
            val row = pipeline.ingestNotification(post(CRED, "k$index", alert.first, alert.second, nov(16, 9 + index, 0))).detected.single()
            assertEquals("alert $index", Category.CARD_BILL, row.category)
            assertNull("alert $index", row.paysCardLast4)
        }
        val spent = pipeline.ingestNotification(post(CRED, "k9", "Payment successful", "₹500 paid to Swiggy using HDFC Bank Credit Card", nov(16, 20, 0)))
        assertEquals(Category.FOOD, spent.detected.single().category)
    }

    /** W14 review (BW14-25): one card payment is one waiting row, though the shop's receipt names the bank and prints the sum too. */
    @Test fun aShopsReceiptBesideTheBanksEmailIsNoPayment() = runTest {
        email("m1", "Rs.4500.00 is debited from your HDFC Bank Credit Card ending 4521 towards MAKEMYTRIP on 16 Nov, 2026 at 10:12:33.", nov(16, 10, 13))
        val receipt = "Booking confirmed\n\nYou have paid INR 4,500 using HDFC Bank Credit Card."
        pipeline.ingestNotification(post(GMAIL, "m2", "MakeMyTrip", receipt, nov(16, 10, 14), AppKind.EMAIL))

        assertEquals(1, count("expenses", "status = 'DETECTED'"))
        assertEquals(mapOf(ReadOutcome.PAYMENT_UNSURE to 1, ReadOutcome.SKIPPED to 1), counts())
    }

    // ---- A plain alert takes over what could only ask so far ----

    private suspend fun email(key: String, body: String, at: Instant) =
        pipeline.ingestNotification(post(GMAIL, key, "HDFC Bank InstaAlerts", body, at, AppKind.EMAIL))

    @Test fun aPlainAlertTakesOverAPaymentOnlyAnEmailSaid() = runTest {
        val read = email("m1", upiEmail("swiggy@icici", "SWIGGY", REF_1), nov(16, 13, 0)).detected.single()

        val result = autopay("k1", "Swiggy Limited", nov(16, 13, 1))

        assertEquals(1, result.duplicates)
        assertTrue(result.detected.isEmpty())
        val row = test.expenses.get(read.id)!!
        assertEquals(listOf(row), result.takenOver)
        assertTrue(result.actsAlone(row))
        assertEquals(GPAY, row.notificationApp)
        assertEquals(GPAY, row.smsSender)
        assertEquals(nov(16, 13, 1), row.smsReceivedAt)
        assertEquals("Swiggy Limited", row.counterparty)
        // What only the email said stays: the UPI ID and the reference.
        assertEquals("swiggy@icici", row.counterpartyVpa)
        assertEquals(REF_1, row.referenceId)
        assertEquals(1, count("expenses"))
        assertEquals(mapOf(ReadOutcome.PAYMENT_UNSURE to 1, ReadOutcome.DUPLICATE to 1), counts())

        // The payee nobody changed is the bank's to name when its SMS comes. The alert could act, so the SMS hands nothing on.
        val sms = pipeline.ingest(listOf(sms(1, HDFC, bankSms("SWIGGY LIMITED", REF_1), nov(16, 13, 2))))
        assertTrue(sms.takenOver.isEmpty())
        assertEquals("Swiggy Limited", test.expenses.get(read.id)!!.counterparty)
        assertEquals(HDFC, test.expenses.get(read.id)!!.smsSender)
    }

    /** The same after an alert of an app that is not one of the known forms: a plain one stands for it, once. */
    @Test fun aPlainAlertTakesOverAnAlertThatIsNot() = runTest {
        val read = pipeline.ingestNotification(post(PHONEPE, "k1", "Paid ₹500 to Netflix", "", nov(16, 13, 0))).detected.single()

        val first = autopay("k2", "Netflix", nov(16, 13, 1))
        assertEquals(listOf(read.id), first.takenOver.map { it.id })
        assertTrue(first.actsAlone(first.takenOver.single()))

        // Another report of it, sure or not, changes nothing any more.
        assertEquals(1, pipeline.ingestNotification(post(PHONEPE, "k3", "₹500 paid to Netflix", "", nov(16, 13, 2))).duplicates)
        assertEquals(GPAY, test.expenses.get(read.id)!!.notificationApp)
        assertEquals(1, count("expenses"))
    }

    /** The bank's SMS of a payment whose alert could only ask is looked at by the hooks; only once, and not when it was split before. */
    @Test fun theBanksSmsStandsForAnAlertThatIsNotPlain() = runTest {
        val read = pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹500 to Swiggy", "", nov(16, 13, 0))).detected.single()

        val sms = pipeline.ingest(listOf(sms(1, HDFC, bankSms("SWIGGY", REF_1), nov(16, 13, 1))))
        assertEquals(listOf(read.id), sms.takenOver.map { it.id })
        assertTrue(sms.actsAlone(sms.takenOver.single()))
        assertTrue(sms.detected.isEmpty())
        // The same SMS read again by another reader or under another id: nothing.
        assertTrue(pipeline.ingest(listOf(sms(1, HDFC, bankSms("SWIGGY", REF_1), nov(16, 13, 1)))).takenOver.isEmpty())
        assertTrue(pipeline.ingest(listOf(sms(9, HDFC, bankSms("SWIGGY", REF_1), nov(16, 13, 2)))).takenOver.isEmpty())
        assertEquals(1, count("expenses"))
    }

    @Test fun aPayeeTypedOnAnEmailsPaymentStaysAfterTheAppsAlertAndTheSms() = runTest {
        val read = email("m1", upiEmail("uber@axis", "UBER", REF_1), nov(16, 13, 0)).detected.single()
        rename(read.id, "Taxi with Asha")

        autopay("k1", "Uber", nov(16, 13, 1))
        assertEquals("Taxi with Asha", test.expenses.get(read.id)!!.counterparty)
        assertEquals(GPAY, test.expenses.get(read.id)!!.notificationApp)

        pipeline.ingest(listOf(sms(1, HDFC, bankSms("UBER", REF_1), nov(16, 13, 2))))
        assertEquals("Taxi with Asha", test.expenses.get(read.id)!!.counterparty)
        assertEquals(HDFC, test.expenses.get(read.id)!!.smsSender)
    }

    /** Two payments of one amount to one payee, minutes apart, each with its email and its alert, are two. */
    @Test fun twoPaymentsWithTheirEmailsAreTwo() = runTest {
        email("m1", upiEmail("chaayos@icici", "CHAAYOS", REF_1), nov(16, 13, 0))
        pipeline.ingestNotification(post(GPAY, "k1", "Paid ₹500 to Chaayos", "", nov(16, 13, 1)))
        pipeline.ingestNotification(post(GPAY, "k2", "Paid ₹500 to Chaayos", "", nov(16, 13, 9)))
        email("m2", upiEmail("chaayos@icici", "CHAAYOS", REF_2), nov(16, 13, 10))
        assertEquals(2, count("expenses", "status = 'DETECTED'"))

        // The alerts first, then the emails.
        pipeline.ingestNotification(post(GPAY, "k3", "Paid ₹500 to Chaayos", "", nov(16, 17, 1)))
        pipeline.ingestNotification(post(GPAY, "k4", "Paid ₹500 to Chaayos", "", nov(16, 17, 9)))
        email("m3", upiEmail("chaayos@icici", "CHAAYOS", REF_3), nov(16, 17, 10))
        assertEquals(4, count("expenses", "status = 'DETECTED'"))
    }

    /** Gmail may post one email under two keys. The same words with no reference are one payment; another time or day is another. */
    @Test fun anEmailTheMailAppPostsTwiceIsOnePayment() = runTest {
        // The second prints only the day, the third neither.
        for ((index, body) in listOf(CARD_EMAIL, MONEY_IN_EMAIL, MONEY_IN_EMAIL.replace("1200.00", "1300.00").replace(" on 16-11-26", "")).withIndex()) {
            assertEquals(1, pipeline.ingestNotification(emailPost("a$index", body, nov(16, 9, 3))).let { it.detected.size + it.credits.size })
            val twice = pipeline.ingestNotification(emailPost("b$index", body, nov(16, 9, 4)))
            assertEquals(1, twice.duplicates)
            assertTrue(twice.detected.isEmpty() && twice.credits.isEmpty())
            assertEquals(index + 1, count("expenses"))
        }
        // The next one to the same shop, four minutes later by its own words.
        pipeline.ingestNotification(emailPost("c", CARD_EMAIL.replace("09:02:11", "09:06:40"), nov(16, 9, 7)))
        assertEquals(4, count("expenses"))
        // The same words more than an hour later are asked about, as any late report is.
        val late = pipeline.ingestNotification(emailPost("d", MONEY_IN_EMAIL, nov(16, 10, 30)))
        assertEquals(1, late.credits.size)
        assertFalse(late.actsAlone(late.credits.single()))
    }

    @Test fun whatAPlainAlertDoesNotTakeOver() = runTest {
        // Another payee: the alert is dropped as a copy.
        val swiggy = email("m1", upiEmail("swiggy@icici", "SWIGGY", REF_1), nov(16, 9, 0)).detected.single()
        assertTrue(autopay("k1", "Zomato", nov(16, 9, 1)).takenOver.isEmpty())
        assertEquals(swiggy, test.expenses.get(swiggy.id))

        // One the person ignored: the row stays as it was, and the payment that was made is one of its own.
        val uber = email("m2", upiEmail("uber@axis", "UBER", REF_2), nov(16, 11, 0)).detected.single()
        test.expenses.ignore(uber.id)
        val paid = autopay("k2", "Uber", nov(16, 11, 1))
        assertTrue(paid.takenOver.isEmpty())
        assertEquals(mapOf(paid.detected.single().id to listOf(uber.id)), paid.again)
        assertFalse(paid.actsAlone(paid.detected.single()))
        assertEquals(GMAIL, test.expenses.get(uber.id)!!.notificationApp)
        assertEquals(ExpenseStatus.IGNORED, test.expenses.get(uber.id)!!.status)

        // An email after the plain alert.
        val chai = autopay("k3", "Chaayos", nov(16, 15, 0)).detected.single()
        assertTrue(email("m3", upiEmail("chaayos@icici", "CHAAYOS", REF_3), nov(16, 15, 1)).takenOver.isEmpty())
        assertEquals(chai, test.expenses.get(chai.id))
        assertEquals(4, count("expenses"))
    }

    @Test fun aBankSmsFirstMakesTheNotificationACopy() = runTest {
        pipeline.ingest(listOf(sms(1, HDFC, SWIGGY_BANK, nov(16, 13, 2))))

        val later = pipeline.ingestNotification(post(PHONEPE, "k1", "Paid ₹450 to Swiggy", SWIGGY_FROM_HDFC, nov(16, 13, 3)))

        assertEquals(1, later.duplicates)
        assertEquals(1, count("expenses"))
        assertEquals(1, count("expenses", "notificationApp IS NULL AND smsSender = '$HDFC'"))
        assertEquals(mapOf(ReadOutcome.DUPLICATE to 1), counts())
    }

    @Test fun aNotificationAndAPaymentAppsSmsKeepTheFirst() = runTest {
        // A plain alert first: the app's SMS is the copy, whichever app sent it.
        autopay("k1", "Swiggy", nov(16, 13, 1), amount = "450.00")
        val appSms = pipeline.ingest(listOf(sms(1, APP_SMS, SWIGGY_APP, nov(16, 13, 2))))
        assertEquals(1, appSms.duplicates)

        // The app's SMS first: the notification is the copy.
        pipeline.ingest(listOf(sms(2, APP_SMS, CHAI_APP, nov(16, 15, 0))))
        val notification = pipeline.ingestNotification(post(GPAY, "k2", "Paid ₹60 to Chai Point", "", nov(16, 15, 1)))
        assertEquals(1, notification.duplicates)
        assertEquals(2, count("expenses"))

        // An alert that may only ask first: the SMS stands for it, and the bank's SMS for that one.
        val asks = pipeline.ingestNotification(post(PHONEPE, "k3", "Paid ₹500 to Uber", "", nov(16, 17, 0))).detected.single()
        assertEquals("UPI", asks.paidWith.name)
        val taken = pipeline.ingest(listOf(sms(3, APP_SMS, "Rs.500.00 paid to Uber. Ref no 5567781234. Thank you.", nov(16, 17, 1))))
        assertEquals(listOf(asks.id), taken.takenOver.map { it.id })
        assertTrue(taken.actsAlone(taken.takenOver.single()))
        assertEquals(APP_SMS, test.expenses.get(asks.id)!!.smsSender)
        assertEquals("UPI", test.expenses.get(asks.id)!!.paidWith.name)
        pipeline.ingest(listOf(sms(4, HDFC, UBER_BANK, nov(16, 17, 2))))
        assertEquals(HDFC, test.expenses.get(asks.id)!!.smsSender)
        assertEquals(3, count("expenses"))
    }

    /** An id of the app's or the shop's own beside the bank's UPI reference is one payment, as in 0.4.0. */
    @Test fun anIdOfTheAppsOwnIsNoOtherPayment() = runTest {
        val first = listOf(
            APP_SMS to "Paid Rs.450.00 to Swiggy via UPI. Txn ID 778812349901.",
            "VM-LAZYPY" to "Rs.450.00 paid to Swiggy. Ref no 5567781234. Thank you.",
            "VM-SWIGGY" to "Paid Rs.450.00 for your order. Txn ID SW778812349.",
        )
        for ((index, report) in first.withIndex()) {
            pipeline.ingest(listOf(sms(10L + index, report.first, report.second, nov(16, 9 + index, 0))))
            pipeline.ingest(listOf(sms(20L + index, HDFC, SWIGGY_BANK.replace("71234", "7123$index"), nov(16, 9 + index, 1))))
            assertEquals(report.second, index + 1, count("expenses"))
        }
        pipeline.ingestNotification(post(PHONEPE, "k1", "Paid ₹450 to Swiggy", "Transaction ID: T2511161305123456789012", nov(16, 13, 0)))
        pipeline.ingest(listOf(sms(30, HDFC, SWIGGY_BANK.replace("71234", "71239"), nov(16, 13, 1))))
        assertEquals(4, count("expenses"))
        assertEquals(4, count("expenses", "smsSender = '$HDFC'"))
    }

    /** Two payees, each with an id of its app's own: the bank's SMS finds the row of its payee, whatever the ids. */
    @Test fun thePayeeFindsTheRowWhenTheIdsSayNothing() = runTest {
        pipeline.ingest(listOf(sms(1, APP_SMS, "Paid Rs.500.00 to Uber via UPI. Txn ID 778812349901.", nov(16, 13, 0))))
        pipeline.ingest(listOf(sms(2, HDFC, bankSms("UBER INDIA", REF_1), nov(16, 13, 1))))
        val uber = test.expenses.observeDetected().first().single().expense
        pipeline.ingestNotification(post(PHONEPE, "k1", "Paid ₹500 to Swiggy", "UPI Ref $REF_2", nov(16, 13, 3)))
        assertEquals(2, count("expenses"))
        pipeline.ingest(listOf(sms(3, HDFC, bankSms("SWIGGY", REF_2), nov(16, 13, 4))))
        assertEquals(REF_1, test.expenses.get(uber.id)!!.referenceId)
        assertEquals(2, count("expenses", "smsSender = '$HDFC'"))
    }

    @Test fun noAccountIsEverMadeButAKnownOneIsUsed() = runTest {
        val unknown = pipeline.ingestNotification(post(PHONEPE, "k1", "Paid ₹180 to Swiggy", "From HDFC Bank a/c XX4521.", nov(16, 9, 0)))
        assertNull(unknown.detected.single().accountId)
        assertEquals(0, count("accounts"))

        // An SMS made the account; a later notification of the same account finds it.
        pipeline.ingest(listOf(sms(1, HDFC, TEA_1, nov(16, 10, 0))))
        val account = test.accounts.find("HDFC Bank", AccountType.BANK_ACCOUNT, "4521")!!
        val known = pipeline.ingestNotification(post(PHONEPE, "k2", "Paid ₹90 to Chaayos", "From HDFC Bank a/c XX4521.", nov(16, 12, 0)))
        assertEquals(account.id, known.detected.single().accountId)
        assertEquals(1, count("accounts"))
    }

    @Test fun aSwitchedOffAccountsPaymentIsStoredButDoesNotWait() = runTest {
        pipeline.ingest(listOf(sms(1, HDFC, TEA_1, nov(16, 10, 0))))
        val account = test.accounts.find("HDFC Bank", AccountType.BANK_ACCOUNT, "4521")!!
        test.accounts.setTracked(account.id, false)

        val result = pipeline.ingestNotification(post(PHONEPE, "k1", "Paid ₹90 to Chaayos", "From HDFC Bank a/c XX4521.", nov(16, 12, 0)))

        assertTrue(result.detected.isEmpty())
        assertEquals(1, count("expenses", "notificationApp = '$PHONEPE' AND status = 'DETECTED'"))
        assertEquals(mapOf(ReadOutcome.PAYMENT_UNSURE to 1), counts())
    }

    @Test fun aPaymentInAnotherCurrencyIsAlwaysJustMe() = runTest {
        // "Do this every time" with Family for the merchant: rupee payments would wait as Family.
        test.expenses.rememberCategory("Blue Bottle Coffee", Category.FOOD, ExpenseScope.FAMILY)
        test.expenses.rememberCategory("Blue Bottle", Category.FOOD, ExpenseScope.FAMILY)

        val notification = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", USD_CARD_EMAIL, nov(16, 20, 16), AppKind.EMAIL))
        val fromNotification = notification.detected.single()
        assertEquals("USD", fromNotification.currency)
        assertEquals(ExpenseScope.ME, fromNotification.scope)

        val sms = pipeline.ingest(listOf(sms(1, HDFC, USD_CARD_SMS, nov(17, 9, 0)))).detected.single()
        assertEquals("USD", sms.currency)
        assertEquals(ExpenseScope.ME, sms.scope)
    }

    @Test fun onlyHashesAndTheOutcomeAreRemembered() = runTest {
        val key = "0|com.google.android.gm|7|arjun.mail@example.com|10123"
        pipeline.ingestNotification(post(GMAIL, key, "HDFC Bank InstaAlerts", HDFC_UPI_EMAIL, nov(16, 14, 20), AppKind.EMAIL))

        test.db.query("SELECT * FROM read_notifications", null).use { cursor ->
            assertTrue(cursor.moveToFirst())
            val values = (0 until cursor.columnCount).mapNotNull { if (cursor.getType(it) == android.database.Cursor.FIELD_TYPE_STRING) cursor.getString(it) else null }
            for (value in values) {
                assertFalse(value, "arjun" in value || "InstaAlerts" in value || "632011112222" in value || "rahul" in value.lowercase())
            }
            val hashes = listOf("postKey", "slotKey", "factsKey").map { cursor.getString(cursor.getColumnIndexOrThrow(it)) }
            assertTrue(hashes.all { Regex("[0-9a-f]{32}").matches(it) })
        }
    }

    private fun emailPost(key: String, body: String, at: Instant) = post(GMAIL, key, "HDFC Bank InstaAlerts", body, at, AppKind.EMAIL)

    private fun post(packageName: String, key: String, title: String, text: String, at: Instant, kind: AppKind = AppKind.PAYMENT_APP) =
        NotificationPost(
            packageName = packageName,
            notificationKey = key,
            whenMillis = at.toEpochMilli(),
            notification = AppNotification(
                kind = kind, bankHint = null, title = title, text = text, postedAtMillis = at.toEpochMilli(),
                knownAs = PaymentApps.of(packageName)!!.knownAs,
            ),
        )

    /** Google Pay's alert of an autopay, word for word: the one payment made whose alert is plain. */
    private suspend fun autopay(key: String, payee: String, at: Instant, amount: String = "500.00") =
        pipeline.ingestNotification(post(GPAY, key, "Payment successful", "Payment for Autopay of ₹$amount to $payee was successful. Tap to view.", at))

    private fun sms(id: Long, sender: String, body: String, at: Instant) =
        InboxSms(providerId = id, message = SmsMessage(sender = sender, body = body, receivedAtMillis = at.toEpochMilli()))

    /** An HDFC UPI alert email of ₹500 to [vpa] ([name]) with reference [ref]. */
    private fun upiEmail(vpa: String, name: String, ref: String) = "You have done a UPI txn. Check details!\nDear Customer,\n\n" +
        "Rs.500.00 has been debited from account **4521 to VPA $vpa $name on 16-11-26. Your UPI transaction reference " +
        "number is $ref.\n\nWarm Regards,\nHDFC Bank"

    /** HDFC's SMS of ₹500 sent to [payee] with reference [ref]. */
    private fun bankSms(payee: String, ref: String) = "Sent Rs.500.00\nFrom HDFC Bank A/C *4521\nTo $payee\nOn 16/11/26\nRef $ref\nNot You?"

    private suspend fun counts(): Map<ReadOutcome, Int> = test.readNotifications.observeCounts().first()

    private fun count(table: String, where: String = "1"): Int =
        test.db.query("SELECT COUNT(*) FROM $table WHERE $where", null).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PHONEPE = "com.phonepe.app"
        const val GMAIL = "com.google.android.gm"
        const val CRED = "com.dreamplug.androidapp"
        const val HDFC = "VM-HDFCBK"
        const val APP_SMS = "VM-GPAYIN"
        const val SWIGGY_BANK = "Sent Rs.450.00\nFrom HDFC Bank A/C *4521\nTo SWIGGY\nOn 16/11/26\nRef 632045671234\n" +
            "Not You?\nCall 18002586161/SMS BLOCK UPI to 7308080808"
        const val UBER_BANK = "Sent Rs.500.00\nFrom HDFC Bank A/C *4521\nTo UBER\nOn 16/11/26\nRef 632045671299\n" +
            "Not You?\nCall 18002586161/SMS BLOCK UPI to 7308080808"
        const val SWIGGY_500_BANK = "Sent Rs.500.00\nFrom HDFC Bank A/C *4521\nTo SWIGGY\nOn 16/11/26\nRef 632045671298\n" +
            "Not You?\nCall 18002586161/SMS BLOCK UPI to 7308080808"
        const val REF_1 = "632011110001"
        const val REF_2 = "632011110002"
        const val REF_3 = "632011110003"
        const val SWIGGY_FROM_HDFC = "From HDFC Bank a/c XX4521. UPI Ref 632045671234."
        const val SWIGGY_APP = "Paid Rs.450.00 to Swiggy via UPI. UPI Ref 632045671234."
        const val CHAI_APP = "Paid Rs.60.00 to Chai Point via UPI. UPI Ref 632045670001."
        const val CHAI_BANK = "Sent Rs.60.00\nFrom HDFC Bank A/C *4521\nTo CHAI POINT KORAMANGALA\nOn 16/11/26\nRef 632045670001\nNot You?"
        const val TEA_1 = "Rs.20.00 debited from A/c XX4521 on 16-11-26 to VPA chai@ybl (UPI Ref No 632000000001). -HDFC Bank"
        const val HDFC_UPI_EMAIL = "You have done a UPI txn. Check details!\nDear Customer,\n\nRs.250.00 has been debited from " +
            "account **4521 to VPA rahul.menon@okaxis RAHUL MENON on 16-11-26. Your UPI transaction reference number is " +
            "632011112222.\n\nWarm Regards,\nHDFC Bank"
        const val CARD_EMAIL = "Rs.649.00 is debited from your HDFC Bank Credit Card ending 7788 towards NETFLIX on 16 Nov, 2026 at 09:02:11."
        const val MONEY_IN_EMAIL = "Rs.1200.00 is successfully credited to your account **4521 by VPA rahul@okhdfc RAHUL MENON on 16-11-26."
        const val USD_CARD_EMAIL = "Alert: Card transaction\nUSD 12.50 spent on HDFC Bank Credit Card XX4521 at BLUE BOTTLE COFFEE " +
            "on 2026-11-16:20:15:32."
        const val USD_CARD_SMS = "USD 8.75 spent on HDFC Bank Credit Card XX4521 at BLUE BOTTLE COFFEE on 2026-11-17:08:55:10."
    }
}
