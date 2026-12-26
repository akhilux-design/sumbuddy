package com.expenses.app.sms

import com.expenses.app.data.category.Category
import com.expenses.app.data.income.IncomeFixtures.HR_SENDER
import com.expenses.app.data.income.IncomeFixtures.HR_SMS
import com.expenses.app.data.income.IncomeFixtures.NEFT_SENDER
import com.expenses.app.data.income.IncomeFixtures.SALARY_SENDER
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.neftSms
import com.expenses.app.data.income.IncomeFixtures.november
import com.expenses.app.data.income.IncomeFixtures.salarySms
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ingest.InboxSms
import com.expenses.app.ingest.NotificationPost
import com.expenses.app.notify.PaymentApps
import com.expenses.app.lend.IncomeRefusal
import com.expenses.app.lend.PersonChoice
import com.expenses.parser.AppKind
import com.expenses.parser.AppNotification
import com.expenses.parser.Banks
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Money in read from the bank or a payment app that counts as income by itself, and money in that does not (1.0.0),
 * through the reader itself. Every name, number and message is made up.
 */
@RunWith(RobolectricTestRunner::class)
class SmsIngestIncomeTest {
    private val test = TestDatabase()
    private var added = setOf(Expense.INR)
    private var firstName: String? = null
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
        added = { added },
        firstName = { firstName },
    )

    @After fun close() = test.close()

    private suspend fun read(sender: String, text: String, at: Instant, id: Long = 1): Expense =
        pipeline.ingest(listOf(sms(id, sender, text, at))).credits.single().also { assertEquals(it, test.expenses.get(it.id)) }

    // ---- salary words ----

    @Test fun aSalaryIntoASavingsAccountCountsAsSalaryJustMe() = runTest {
        val credit = read(SALARY_SENDER, salarySms(), nov(1, 10, 2))

        assertEquals(Category.SALARY, credit.category)
        assertEquals(ExpenseStatus.ADDED, credit.status)
        assertEquals(ExpenseScope.ME, credit.scope)
        assertNull(credit.customCategoryId)
        assertEquals(8_500_000L, test.expenses.income())
        // Not spending: the month's total is still nothing.
        assertEquals(0L, test.expenses.observeMonthTotal(november).first())
    }

    /** ICICI prints a salary with stars and names no payer: Home would not ask, so it counts by itself or is missing without a word. */
    @Test fun aSalaryInABanksNarrationCountsAndAMaidsDoesNot() = runTest {
        val salary = read("VM-ICICIB", ICICI_SALARY, nov(15))
        val maid = read("VM-ICICIB", ICICI_SALARY.replace("72,000.00", "2,000.00").replace("SALARY NOV 2026", "MAID SALARY"), nov(16), id = 2)

        assertEquals(Category.SALARY, salary.category)
        assertEquals(Category.OTHER, maid.category)
        assertEquals(7_200_000L, test.expenses.income())
    }

    @Test fun aSalaryIntoACreditCardDoesNotCount() = runTest {
        val credit = read("VM-HDFCBK", CARD_SALARY, nov(2))

        assertEquals(AccountType.CREDIT_CARD, test.accounts.get(credit.accountId!!)!!.type)
        assertEquals(Category.OTHER, credit.category)
        assertEquals(0L, test.expenses.income())
    }

    @Test fun anHrTeamsMessageDoesNotCount() = runTest {
        val credit = read(HR_SENDER, HR_SMS, nov(1))

        assertEquals(7_250_000L, credit.amountMinor)
        assertEquals(Category.OTHER, credit.category)
        assertEquals(0L, test.expenses.income())
    }

    @Test fun aSalaryAdvancePaidOutByTheBankIsALoanNotASalary() = runTest {
        val credit = read("VM-HDFCBK", SALARY_ADVANCE, nov(3))

        assertEquals(2_000_000L, credit.amountMinor)
        assertTrue(!credit.category.isIncome)
        assertEquals(0L, test.expenses.income())
    }

    /** W14 review (BW14a-7): a salary the person paid to someone, and an advert for salary accounts, are not their income. */
    @Test fun aSalaryPaidToSomeoneAndASalaryAdvertAreNotIncome() = runTest {
        val driver = read("VM-HDFCBK", SALARY_PAID_OUT, nov(10))
        val advert = read("VM-HDFCBK", SALARY_ADVERT, nov(11), id = 2)

        assertEquals(Category.OTHER, driver.category)
        assertEquals(Category.OTHER, advert.category)
        assertEquals(0L, test.expenses.income())
    }

    @Test fun aHistoryScanCountsAnEarlierMonthsSalary() = runTest {
        // The scan reads four months in one go: each salary counts in its own month.
        pipeline.ingest(
            listOf(
                sms(1, SALARY_SENDER, salarySms(date = "01/09/2026"), Instant.parse("2026-09-01T04:32:00Z")),
                sms(2, SALARY_SENDER, salarySms(date = "01/10/2026").replace("987654", "987655"), Instant.parse("2026-10-01T04:32:00Z")),
            ),
        )

        assertEquals(8_500_000L, test.expenses.income(month = YearMonth.of(2026, 9)))
        assertEquals(8_500_000L, test.expenses.income(month = YearMonth.of(2026, 10)))
        assertEquals(0L, test.expenses.income())
    }

    // ---- the person's payer rule ----

    @Test fun aPayerWithARuleCountsByItself() = runTest {
        val first = read(NEFT_SENDER, neftSms(), nov(9))
        assertEquals(Category.OTHER, first.category)
        assertNotNull(test.expenses.countAsIncome(first.id, Category.OTHER_INCOME, everyTime = true))

        val next = read(NEFT_SENDER, neftSms(amount = "9,000.00").replace("26305123456", "26305123457"), nov(16, 9), id = 2)

        assertEquals(Category.OTHER_INCOME, next.category)
        assertEquals(2_100_000L, test.expenses.income())
    }

    @Test fun neverByItselfStopsTheSalaryWords() = runTest {
        val first = read(SALARY_SENDER, salarySms(), nov(1, 10, 2))
        assertNotNull(test.expenses.notIncome(first.id, dontCountByItself = true))

        val next = read(SALARY_SENDER, salarySms(amount = "86,000.00", date = "15/11/2026").replace("987654", "987655"), nov(15), id = 2)

        assertTrue(!next.category.isIncome)
        assertEquals(0L, test.expenses.income())
    }

    @Test fun googlePaysPaidYouFromAPayerWithARuleCounts() = runTest {
        val first = pipeline.ingestNotification(post(GPAY, "k1", "Sunita Sharma paid you ₹2,000.00", "Tap to view.", nov(9, 8, 40))).credits.single()
        assertNotNull(test.expenses.countAsIncome(first.id, Category.POCKET_MONEY, everyTime = true))

        val next = pipeline.ingestNotification(post(GPAY, "k2", "Sunita Sharma paid you ₹3,000.00", "Tap to view.", nov(16, 8, 40))).credits.single()

        assertEquals(Category.POCKET_MONEY, next.category)
        assertEquals(500_000L, test.expenses.income())
    }

    @Test fun anEmailCountsNeitherByWordsNorByARule() = runTest {
        // Anyone can send an email that says salary.
        val worded = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", SALARY_EMAIL, nov(2), AppKind.EMAIL)).credits.single()
        assertEquals(Category.OTHER, worded.category)
        // A tap counts it and every later one, but an email is still never counted by itself.
        assertNotNull(test.expenses.countAsIncome(worded.id, Category.SALARY, everyTime = true))
        val byRule = pipeline.ingestNotification(
            post(GMAIL, "m2", "HDFC Bank InstaAlerts", SALARY_EMAIL.replace("85,000.00", "86,000.00"), nov(9), AppKind.EMAIL),
        ).credits.single()

        assertEquals(Category.SALARY, test.expenses.incomeRuleFor(byRule.counterparty, byRule.counterpartyVpa))
        assertEquals(Category.OTHER, byRule.category)
        assertEquals(8_500_000L, test.expenses.income())
    }

    @Test fun theBanksSmsCountsWhatItsEmailCouldNot() = runTest {
        // The email came first and could not count; the bank's own SMS of the same money rewrites the row and counts it.
        val email = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", SALARY_EMAIL, nov(2, 10, 0), AppKind.EMAIL)).credits.single()

        val result = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 1))))

        assertTrue(result.credits.isEmpty())
        val row = test.expenses.get(email.id)!!
        assertNull(row.notificationApp)
        assertEquals(Category.SALARY, row.category)
        assertEquals(8_500_000L, test.expenses.income())
    }

    /** The bank app's alert says salary in words nobody knows for sure: it counts nothing, alone or after an email; the SMS does. */
    @Test fun theBanksAppCountsNothingAndItsSmsDoes() = runTest {
        val email = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", SALARY_EMAIL, nov(2, 10, 0), AppKind.EMAIL)).credits.single()
        val alert = pipeline.ingestNotification(bankPost("k1", SALARY_APP, nov(2, 10, 1)))
        assertEquals(1, alert.duplicates)
        assertEquals(GMAIL, test.expenses.get(email.id)!!.notificationApp)
        assertEquals(0L, test.expenses.income())

        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 2))))
        assertEquals(8_500_000L, test.expenses.income())
        assertEquals("VM-HDFCBK", test.expenses.get(email.id)!!.smsSender)

        // Alone, a month's worth later: Home asks about it, once, and the SMS answers the question.
        val app = pipeline.ingestNotification(bankPost("k2", SALARY_APP.replace("02-11-26", "12-11-26").replace("85,000", "86,000"), nov(12, 10, 0)))
        assertEquals(Category.OTHER, app.credits.single().category)
        assertEquals(app.credits, app.incomeAsks)
        val sms = pipeline.ingest(listOf(sms(2, "VM-HDFCBK", SALARY_HDFC.replace("02-11-26", "12-11-26").replace("85,000", "86,000"), nov(12, 10, 1))))
        assertTrue(sms.incomeAsks.isEmpty())
        assertEquals(17_100_000L, test.expenses.income())
        assertTrue(!test.expenses.incomeAskStands(app.credits.single().id))
    }

    /** A plain alert counts by the payer's rule what the email of the same money could not; the SMS after both counts nothing more. */
    @Test fun aPlainAlertCountsWhatTheEmailCouldNot() = runTest {
        test.expenses.moneyIn(100, nov(1), payer = "Sunita Sharma").let { test.expenses.countAsIncome(it, Category.POCKET_MONEY, everyTime = true) }
        val email = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", UPI_EMAIL, nov(9, 8, 40), AppKind.EMAIL)).credits.single()
        assertEquals(100L, test.expenses.income())

        val result = pipeline.ingestNotification(post(GPAY, "k1", "Sunita Sharma paid you ₹2,000.00", "Tap to view.", nov(9, 8, 41)))

        assertTrue(result.credits.isEmpty())
        assertEquals(GPAY, test.expenses.get(email.id)!!.notificationApp)
        assertEquals(Category.POCKET_MONEY, test.expenses.get(email.id)!!.category)
        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", UPI_FROM_SUNITA, nov(9, 8, 42))))
        assertEquals(200_100L, test.expenses.income())
    }

    /** The bank's SMS of money an alert told of more than 15 minutes before counts it only when nothing did, and nobody said no. */
    @Test fun aLateSmsCountsNoMoneyASecondTime() = runTest {
        test.expenses.moneyIn(100, nov(1), payer = "Sunita Sharma").let { test.expenses.countAsIncome(it, Category.POCKET_MONEY, everyTime = true) }
        fun ofDay(day: Int, text: String = UPI_FROM_SUNITA) = text.replace("09-11-26", "%02d-11-26".format(day)).replace("6320123400", "63201234%02d".format(day))

        // Counted by the payer's rule with the alert.
        pipeline.ingestNotification(post(GPAY, "k1", "Sunita Sharma paid you ₹2,000.00", "Tap to view.", nov(9, 8, 40)))
        assertEquals(200_100L, test.expenses.income())
        val late = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", ofDay(9), nov(9, 9, 0))))
        assertEquals(Category.OTHER, late.credits.single().category)
        assertTrue(late.incomeAsks.isEmpty())

        // Taken out of income by the person.
        val out = pipeline.ingestNotification(post(GPAY, "k2", "Sunita Sharma paid you ₹2,000.00", "Tap to view.", nov(11, 8, 40))).credits.single()
        test.expenses.notIncome(out.id, dontCountByItself = false)
        pipeline.ingest(listOf(sms(2, "VM-HDFCBK", ofDay(11), nov(11, 9, 0))))
        assertEquals(200_100L, test.expenses.income())

        // The first report could not count it: the SMS does.
        pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", ofDay(13, UPI_EMAIL), nov(13, 8, 40), AppKind.EMAIL))
        pipeline.ingest(listOf(sms(3, "VM-HDFCBK", ofDay(13), nov(13, 9, 0))))
        assertEquals(400_100L, test.expenses.income())
    }

    /** The same words with one more are not the known alert: listed, not counted, until the bank's SMS. */
    @Test fun aPayersRuleDoesNotCountAnAlertThatIsNotPlain() = runTest {
        test.expenses.moneyIn(100, nov(1), payer = "Sunita Sharma").let { test.expenses.countAsIncome(it, Category.POCKET_MONEY, everyTime = true) }

        val alert = pipeline.ingestNotification(post(GPAY, "k1", "Sunita Sharma paid you ₹2,000.00 for the trip", "Tap to view.", nov(9, 8, 40))).credits.single()
        assertEquals(Category.OTHER, alert.category)
        assertEquals(100L, test.expenses.income())

        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", UPI_FROM_SUNITA, nov(9, 8, 41))))
        assertEquals(Category.POCKET_MONEY, test.expenses.get(alert.id)!!.category)
        assertEquals(200_100L, test.expenses.income())
    }

    /** Taken out of income on the email: a plain alert does not count it again, and nor does the SMS after it. */
    @Test fun moneyTakenOutOfIncomeStaysOutAfterTheAppsAlertToo() = runTest {
        test.expenses.moneyIn(100, nov(1), payer = "Sunita Sharma").let { test.expenses.countAsIncome(it, Category.POCKET_MONEY, everyTime = true) }
        val email = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", UPI_EMAIL, nov(9, 8, 40), AppKind.EMAIL)).credits.single()
        assertNotNull(test.expenses.countAsIncome(email.id, Category.GIFT, everyTime = false))
        assertNotNull(test.expenses.notIncome(email.id, dontCountByItself = false))

        pipeline.ingestNotification(post(GPAY, "k1", "Sunita Sharma paid you ₹2,000.00", "Tap to view.", nov(9, 8, 41)))
        assertEquals(GPAY, test.expenses.get(email.id)!!.notificationApp)
        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", UPI_FROM_SUNITA, nov(9, 8, 42))))

        assertEquals(Category.OTHER, test.expenses.get(email.id)!!.category)
        assertEquals(100L, test.expenses.income())
    }

    /** "Not income" on money the bank's own SMS gave, or took over, is for every later alert of it too. */
    @Test fun moneyTakenOutOfIncomeStaysOutForALateAlert() = runTest {
        everyTime("Asha Rao")
        val fromSms = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", UPI_FROM_ASHA, nov(9, 8, 40)))).credits.single()
        assertEquals(1_500_100L, test.expenses.income())
        assertNotNull(test.expenses.notIncome(fromSms.id, dontCountByItself = false))
        for ((index, minutes) in listOf(16, 40).withIndex()) {
            pipeline.ingestNotification(post(GPAY, "k$index", "Asha Rao paid you ₹15,000.00", "Tap to view.", nov(9, 8, 40).plusSeconds(minutes * 60L)))
            assertEquals("$minutes minutes later", 100L, test.expenses.income())
        }

        // Counted with the alert, taken out, then the bank's SMS and one more alert.
        val alert = pipeline.ingestNotification(post(GPAY, "k3", "Asha Rao paid you ₹15,000.00", "Tap to view.", nov(11, 8, 40))).credits.single()
        assertEquals(1_500_100L, test.expenses.income())
        assertNotNull(test.expenses.notIncome(alert.id, dontCountByItself = false))
        pipeline.ingest(listOf(sms(2, "VM-HDFCBK", UPI_FROM_ASHA.replace("09-11", "11-11").replace("0009", "0011"), nov(11, 8, 41))))
        assertNull(test.expenses.get(alert.id)!!.notificationApp)
        pipeline.ingestNotification(post(PHONEPE, "k4", "Money received", "ASHA RAO has sent ₹15,000 to your bank account HDFC Bank-4521", nov(11, 8, 57)))
        assertEquals(100L, test.expenses.income())
    }

    /**
     * An email, the known alert 16 minutes after it, and the bank's SMS with the email's reference: two rows of one payment. The alert
     * counts it by "Every time", so the SMS counts nothing, also when the person took the alert's money out of income meanwhile. Nor
     * does it when the SMS is the first that may count and the person said so of the other row.
     */
    @Test fun oneMoneyInTwoRowsCountsOnce() = runTest {
        everyTime("Suresh Kumar")
        for ((index, notIncome) in listOf(false, true).withIndex()) {
            val day = 9 + index * 3
            val ref = "6320123400%02d".format(day)
            val at = nov(day, 9, 0)
            val before = test.expenses.income()
            val email = pipeline.ingestNotification(
                post(
                    GMAIL, "m$index", "HDFC Bank InstaAlerts",
                    "Dear Customer,\n\nRs.1200.00 is successfully credited to your account **4521 by VPA suresh@okaxis SURESH KUMAR on %02d-11-26.\n\n".format(day) +
                        "Your UPI transaction reference number is $ref.",
                    at, AppKind.EMAIL,
                ),
            ).credits.single()
            assertEquals(before, test.expenses.income())
            val alert = pipeline.ingestNotification(post(GPAY, "g$index", "Suresh Kumar paid you ₹1,200.00", "Tap to view.", at.plusSeconds(16 * 60))).credits.single()
            assertEquals(before + 120_000L, test.expenses.income())
            if (notIncome) assertNotNull(test.expenses.notIncome(alert.id, dontCountByItself = false))

            val sms = "Rs 1,200.00 credited to HDFC Bank A/c XX4521 on %02d-11-26 by UPI from SURESH KUMAR. UPI Ref $ref. -HDFC Bank".format(day)
            val result = pipeline.ingest(listOf(sms(index + 1L, "VM-HDFCBK", sms, at.plusSeconds(21 * 60))))

            assertEquals("not income $notIncome", before + if (notIncome) 0L else 120_000L, test.expenses.income())
            assertTrue(result.incomeAsks.isEmpty())
            assertEquals("VM-HDFCBK", test.expenses.get(email.id)!!.smsSender)
        }
    }

    /** What the person typed over money whose SMS named nobody is theirs: an alert that names a payer with a rule counts nothing. */
    @Test fun moneyThePersonNamedIsNotCountedByALaterAlert() = runTest {
        everyTime("Asha Rao")
        for ((index, minutes) in listOf(1, 16).withIndex()) {
            val at = nov(9 + index, 8, 40)
            val credit = pipeline.ingest(listOf(sms(index + 1L, "VM-HDFCBK", fromNobody(9 + index), at))).credits.single()
            assertNull(credit.counterparty)
            test.expenses.updateEdited(credit.copy(counterparty = "Deposit back"))
            pipeline.ingestNotification(post(GPAY, "k$index", "Asha Rao paid you ₹15,000.00", "Tap to view.", at.plusSeconds(minutes * 60L)))
            assertEquals("$minutes minutes later", 100L, test.expenses.income())
            assertEquals("Deposit back", test.expenses.get(credit.id)!!.counterparty)
        }
    }

    /** An email may only ask, so the name it gave does not make the bank's SMS, which names nobody, count by that payer's rule. */
    @Test fun anSmsThatNamesNobodyCountsNothingByAnEmailsName() = runTest {
        everyTime("Asha Rao")
        val email = pipeline.ingestNotification(
            post(GMAIL, "m1", "HDFC Bank InstaAlerts", UPI_EMAIL.replace("2000.00", "15000.00").replace("sunita@okhdfc SUNITA SHARMA", "asha@okhdfc ASHA RAO"), nov(9, 8, 40), AppKind.EMAIL),
        ).credits.single()

        val result = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", fromNobody(9), nov(9, 8, 41))))

        val row = test.expenses.get(email.id)!!
        assertNull(row.notificationApp)
        // The name is still shown.
        assertEquals("Asha Rao", row.counterparty)
        assertNull(result.takenOver.single().counterparty)
        assertEquals(100L, test.expenses.income())
    }

    /** A known alert names the payer the bank's SMS did not, a minute before it: "Every time" counts the money, once. */
    @Test fun aKnownAlertCountsTheMoneyTheSmsNamedNobodyFor() = runTest {
        everyTime("Asha Rao")
        val credit = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", fromNobody(9), nov(9, 8, 40)))).credits.single()
        assertEquals(100L, test.expenses.income())

        val result = pipeline.ingestNotification(post(GPAY, "k1", "Asha Rao paid you ₹15,000.00", "Tap to view.", nov(9, 8, 41)))

        val row = test.expenses.get(credit.id)!!
        assertEquals("Asha Rao", row.counterparty)
        assertEquals(Category.POCKET_MONEY, row.category)
        // Still the SMS's row, and nothing is new.
        assertEquals("VM-HDFCBK", row.smsSender)
        assertNull(row.notificationApp)
        assertTrue(result.credits.isEmpty())
        pipeline.ingestNotification(post(PHONEPE, "k2", "Money received", "ASHA RAO has sent ₹15,000 to your bank account HDFC Bank-4521", nov(9, 8, 42)))
        assertEquals(1_500_100L, test.expenses.income())
    }

    @Test fun theBanksSmsNeverCountsMoneyMarkedAsBorrowed() = runTest {
        val email = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", SALARY_EMAIL, nov(2, 10, 0), AppKind.EMAIL)).credits.single()
        assertNotNull(test.loans.borrowPayment(email.id, PersonChoice.Typed("Sneha Rao"), null))

        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 1))))

        assertTrue(!test.expenses.get(email.id)!!.category.isIncome)
        assertEquals(0L, test.expenses.income())
        assertEquals(IncomeRefusal.BORROWED, test.expenses.incomeRefusal(email.id))
    }

    // ---- the same money twice ----

    @Test fun anIncomeTypedTwoDaysBeforeStopsTheBanksCopy() = runTest {
        test.expenses.moneyIn(8_500_000, nov(1, 9, 0), payer = "Salary", category = Category.SALARY, source = ExpenseSource.MANUAL)

        val credit = read(SALARY_SENDER, salarySms(date = "03/11/2026"), nov(3, 10, 2))

        assertEquals(Category.OTHER, credit.category)
        assertEquals(8_500_000L, test.expenses.income())
        // Five days apart is another payment.
        read(SALARY_SENDER, salarySms(date = "06/11/2026").replace("987654", "987655"), nov(6, 10, 2), id = 2)
        assertEquals(17_000_000L, test.expenses.income())
    }

    @Test fun aBanksRewriteKeepsTheIncomeOfAPaymentAppsRow() = runTest {
        val first = pipeline.ingestNotification(post(GPAY, "k1", "Sunita Sharma paid you ₹2,000.00", "Tap to view.", nov(9, 8, 40))).credits.single()
        assertNotNull(test.expenses.countAsIncome(first.id, Category.GIFT, everyTime = false))

        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", UPI_FROM_SUNITA, nov(9, 8, 41))))

        val row = test.expenses.get(first.id)!!
        assertNull(row.notificationApp)
        assertEquals(UPI_FROM_SUNITA, row.originalMessage)
        assertEquals(Category.GIFT, row.category)
        assertEquals(200_000L, test.expenses.income())
    }

    @Test fun oneSalaryReadByTwoSendersIsCountedOnce() = runTest {
        read(SALARY_SENDER, salarySms(), nov(1, 10, 2))
        // The same message (its UTR says so) by another route of the bank.
        val again = pipeline.ingest(listOf(sms(2, "AD-CBSSBI", salarySms(), nov(1, 10, 3))))

        assertEquals(1, again.duplicates)
        assertTrue(again.credits.isEmpty())
        assertEquals(8_500_000L, test.expenses.income())
    }

    @Test fun theBanksSmsNeverCountsAgainWhatThePersonTookOutOfIncome() = runTest {
        test.expenses.moneyIn(100, nov(1), payer = "Sunita Sharma").let { test.expenses.countAsIncome(it, Category.POCKET_MONEY, everyTime = true) }
        // Google Pay says it first and the rule counts it; the person taps Not income, for this one only.
        val first = pipeline.ingestNotification(post(GPAY, "k1", "Sunita Sharma paid you ₹2,000.00", "Tap to view.", nov(9, 8, 40))).credits.single()
        assertEquals(Category.POCKET_MONEY, first.category)
        assertNotNull(test.expenses.notIncome(first.id, dontCountByItself = false))

        // The bank's own SMS of it a minute later rewrites the row; the rule is still there.
        val result = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", UPI_FROM_SUNITA, nov(9, 8, 41))))

        val row = test.expenses.get(first.id)!!
        assertNull(row.notificationApp)
        assertEquals(Category.OTHER, row.category)
        assertTrue(result.incomeAsks.isEmpty())
        assertEquals(100L, test.expenses.income())
    }

    // ---- W10 review, BW10-1: what the person took out before the bank's SMS stays out ----

    @Test fun aBankAppsSalaryTakenOutIsNotCountedAgainByTheBanksSms() = runTest {
        val app = bankAppCounted("k1", SALARY_APP, nov(2, 10, 0))
        val before = test.expenses.notIncome(app.id, dontCountByItself = false)
        assertNotNull(before)
        // The page's bar says nothing about a rule: none was written.
        assertTrue(!before!!.wroteRule)

        val result = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 1))))

        val row = test.expenses.get(app.id)!!
        assertNull(row.notificationApp)
        assertEquals(Category.OTHER, row.category)
        assertTrue(result.incomeAsks.isEmpty())
        assertEquals(0L, test.expenses.income())
        // The mark is for this money only: December's salary counts.
        assertTrue(test.expenses.wasTakenOut(app.id))
        read("VM-HDFCBK", SALARY_HDFC.replace("02-11-26", "02-12-26"), Instant.parse("2026-12-02T04:30:00Z"), id = 2)
        assertEquals(8_500_000L, test.expenses.income(month = YearMonth.of(2026, 12)))
    }

    @Test fun anEmailCountedByATapAndTakenOutIsNotCountedAgainByTheBanksSms() = runTest {
        val email = pipeline.ingestNotification(post(GMAIL, "m1", "HDFC Bank InstaAlerts", SALARY_EMAIL, nov(2, 10, 0), AppKind.EMAIL)).credits.single()
        assertNotNull(test.expenses.countAsIncome(email.id, Category.SALARY, everyTime = false))
        assertNotNull(test.expenses.notIncome(email.id, dontCountByItself = false))

        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 1))))

        assertEquals(Category.OTHER, test.expenses.get(email.id)!!.category)
        assertEquals(0L, test.expenses.income())
    }

    @Test fun undoOfNotIncomeBeforeTheBanksSmsKeepsItCounted() = runTest {
        val app = bankAppCounted("k1", SALARY_APP, nov(2, 10, 0))
        test.expenses.undoIncome(test.expenses.notIncome(app.id, dontCountByItself = false)!!)
        assertTrue(!test.expenses.wasTakenOut(app.id))

        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 1))))

        assertEquals(Category.SALARY, test.expenses.get(app.id)!!.category)
        assertEquals(8_500_000L, test.expenses.income())
    }

    @Test fun moneyInCountedAgainAfterNotIncomeIsNoLongerTakenOut() = runTest {
        val app = bankAppCounted("k1", SALARY_APP, nov(2, 10, 0))
        assertNotNull(test.expenses.notIncome(app.id, dontCountByItself = false))
        val counted = test.expenses.countAsIncome(app.id, Category.GIFT, everyTime = false)!!
        assertTrue(!test.expenses.wasTakenOut(app.id))
        // Undo of that count puts it back where it was: taken out, so the bank's SMS leaves it.
        test.expenses.undoIncome(counted)
        assertTrue(test.expenses.wasTakenOut(app.id))

        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 1))))

        assertEquals(Category.OTHER, test.expenses.get(app.id)!!.category)
    }

    // ---- W10 review, BW10-2: "never by itself" holds whatever name the bank's SMS prints ----

    @Test fun aPayerNeverCountedStaysOutWhenTheBanksSmsNamesNobody() = runTest {
        test.expenses.moneyIn(100, nov(1), payer = "Bluepeak Software").let { assertNotNull(test.expenses.answerNotIncome(it)) }
        val app = bankApp("k1", SALARY_APP, nov(9, 10, 0))
        assertEquals("Bluepeak Software", app.counterparty)
        assertEquals(Category.OTHER, app.category)

        val result = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_NO_PAYER, nov(9, 10, 1))))

        val row = test.expenses.get(app.id)!!
        assertNull(row.notificationApp)
        assertEquals("Bluepeak Software", row.counterparty)
        assertEquals(Category.OTHER, row.category)
        assertTrue(result.incomeAsks.isEmpty())
        assertEquals(0L, test.expenses.income())
    }

    @Test fun aQuestionAnsweredNotIncomeIsNotAskedAgainUnderAnotherSpelling() = runTest {
        val first = pipeline.ingestNotification(bankPost("k1", LUMEN_APP, nov(16, 9, 0)))
        assertEquals(1, first.incomeAsks.size)
        val row = first.credits.single()
        assertEquals("Lumen Design Studio LLP", row.counterparty)
        assertNotNull(test.expenses.answerNotIncome(row.id))

        val result = pipeline.ingest(listOf(sms(1, NEFT_SENDER, neftSms(amount = "18,000.00", payer = "LUMEN DESIGN STUDIO"), nov(16, 9, 1))))

        assertNull(test.expenses.get(row.id)!!.notificationApp)
        assertEquals("Lumen Design Studio", test.expenses.get(row.id)!!.counterparty)
        assertTrue(result.incomeAsks.isEmpty())
        assertEquals(0L, test.expenses.income())
    }

    @Test fun aPayerNeverCountedIsNotAskedAboutUnderAnotherSpellingOfTheSms() = runTest {
        // Said of an earlier payment, so this one has no mark of its own: only the rule of its stored payer says it. The
        // earlier one was read before "LLP" kept its capitals (W11 review, BW11-9): its rule still matches.
        test.expenses.moneyIn(100, nov(1), payer = "Lumen Design Studio Llp").let { assertNotNull(test.expenses.answerNotIncome(it)) }
        val first = pipeline.ingestNotification(bankPost("k1", LUMEN_APP, nov(16, 9, 0)))
        assertTrue(first.incomeAsks.isEmpty())

        val result = pipeline.ingest(listOf(sms(1, NEFT_SENDER, neftSms(amount = "18,000.00", payer = "LUMEN DESIGN STUDIO"), nov(16, 9, 1))))

        assertNull(test.expenses.get(first.credits.single().id)!!.notificationApp)
        assertTrue(result.incomeAsks.isEmpty())
    }

    // ---- W10 review, BW10-7: a payer rule holds under the name the bank sends ----

    @Test fun everyTimeAfterTheNameWasChangedCountsTheBanksNextMessage() = runTest {
        val first = read(NEFT_SENDER, neftSms(), nov(9))
        test.expenses.updateEdited(first.copy(counterparty = "Freelance work"))
        assertNotNull(test.expenses.countAsIncome(first.id, Category.OTHER_INCOME, everyTime = true))

        val next = read(NEFT_SENDER, neftSms(amount = "9,000.00").replace("26305123456", "26305123457"), nov(16, 9), id = 2)

        assertEquals("Orbit Logistics", next.counterparty)
        assertEquals(Category.OTHER_INCOME, next.category)
        assertEquals(2_100_000L, test.expenses.income())
    }

    @Test fun neverByItselfAfterTheNameWasChangedStopsTheBanksNextMessage() = runTest {
        val first = bankAppCounted("k1", SALARY_APP, nov(2, 10, 0))
        // A notification keeps no text: the name it was read with is kept when Edit changes it.
        test.expenses.updateEdited(first.copy(counterparty = "Office"))
        assertNotNull(test.expenses.notIncome(first.id, dontCountByItself = true))

        val next = read("VM-HDFCBK", SALARY_HDFC.replace("02-11-26", "12-11-26").replace("85,000", "86,000"), nov(12, 10, 0))

        assertEquals("Bluepeak Software", next.counterparty)
        assertEquals(Category.OTHER, next.category)
        assertEquals(0L, test.expenses.income())
    }

    // ---- W10 review, BW10-9: money from the person's own account is no salary ----

    @Test fun aSalaryMovedOnFromThePersonsOwnAccountIsCountedOnce() = runTest {
        firstName = "Arjun"
        read("VM-HDFCBK", SALARY_HDFC, nov(2, 10, 0))
        val moved = read(SALARY_SENDER, salarySms(amount = "80,000.00", date = "02/11/2026", payer = "ARJUN SHARMA"), nov(2, 12, 0), id = 2)

        assertEquals("Arjun Sharma", moved.counterparty)
        assertEquals(Category.OTHER, moved.category)
        assertEquals(8_500_000L, test.expenses.income())
    }

    @Test fun withoutANameOrFromACompanyThatHoldsItTheSalaryStillCounts() = runTest {
        // No name set: nothing to know the person's own account by.
        assertEquals(Category.SALARY, read(SALARY_SENDER, salarySms(payer = "ARJUN SHARMA"), nov(1, 10, 2)).category)
        firstName = "Arjun"
        val company = salarySms(amount = "72,000.00", date = "09/11/2026", payer = "ARJUN INFOTECH PVT LTD").replace("987654", "987655")
        assertEquals(Category.SALARY, read(SALARY_SENDER, company, nov(9), id = 2).category)
        assertEquals(15_700_000L, test.expenses.income())
    }

    @Test fun everyTimeFromThePersonsOwnAccountStillCounts() = runTest {
        firstName = "Arjun"
        val first = read(SALARY_SENDER, salarySms(payer = "ARJUN SHARMA"), nov(1, 10, 2))
        assertEquals(Category.OTHER, first.category)
        // The sheet warned them, and they said every time.
        assertNotNull(test.expenses.countAsIncome(first.id, Category.OTHER_INCOME, everyTime = true))

        val next = read(SALARY_SENDER, salarySms(date = "12/11/2026", payer = "ARJUN SHARMA").replace("987654", "987655"), nov(12), id = 2)

        assertEquals(Category.OTHER_INCOME, next.category)
    }

    // ---- W10 review, BW10-11: one salary, two reports the reader cannot join ----

    @Test fun aSalaryTheBankAppSaidFirstIsCountedOnceByALateSms() = runTest {
        val app = pipeline.ingestNotification(bankPost("k1", SALARY_APP, nov(2, 10, 0)))
        assertEquals(1, app.incomeAsks.size)

        // Twenty minutes later: past the time two reports are joined in.
        val result = pipeline.ingest(listOf(sms(1, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 20))))

        assertEquals(Category.SALARY, result.credits.single().category)
        assertEquals(8_500_000L, test.expenses.income())
        // Home's question about the first report goes: a yes would count the salary twice.
        assertTrue(!test.expenses.incomeAskStands(app.credits.single().id))

        // Counted by a tap before the SMS came: the SMS counts nothing more.
        bankAppCounted("k2", SALARY_APP.replace("02-11-26", "12-11-26").replace("85,000", "86,000"), nov(12, 10, 0))
        val late = pipeline.ingest(listOf(sms(2, "VM-HDFCBK", SALARY_HDFC.replace("02-11-26", "12-11-26").replace("85,000", "86,000"), nov(12, 10, 20))))
        assertEquals(Category.OTHER, late.credits.single().category)
        assertTrue(late.incomeAsks.isEmpty())
        assertEquals(17_100_000L, test.expenses.income())
    }

    @Test fun aSalarySmsDeliveredTwiceWithoutAReferenceCountsOnce() = runTest {
        read("VM-HDFCBK", SALARY_HDFC, nov(2, 10, 0))
        val again = pipeline.ingest(listOf(sms(2, "VM-HDFCBK", SALARY_HDFC, nov(2, 10, 1))))

        assertTrue(again.incomeAsks.isEmpty())
        assertEquals(8_500_000L, test.expenses.income())
        // The same salary next month is another one.
        read("VM-HDFCBK", SALARY_HDFC.replace("02-11-26", "02-12-26"), Instant.parse("2026-12-02T04:30:00Z"), id = 3)
        assertEquals(8_500_000L, test.expenses.income(month = YearMonth.of(2026, 12)))
    }

    @Test fun aSalaryOfTheAmountOfAnotherKindOfIncomeStillCounts() = runTest {
        val gift = read(NEFT_SENDER, neftSms(amount = "85,000.00", date = "01-Nov-26"), nov(1))
        assertNotNull(test.expenses.countAsIncome(gift.id, Category.GIFT, everyTime = false))

        assertEquals(Category.SALARY, read("VM-HDFCBK", SALARY_HDFC, nov(2, 10, 0), id = 2).category)
        assertEquals(17_000_000L, test.expenses.income())
    }

    @Test fun twoEqualTransfersFromAPayerWithARuleBothCount() = runTest {
        test.expenses.moneyIn(100, nov(1), payer = "Sunita Sharma").let { test.expenses.countAsIncome(it, Category.POCKET_MONEY, everyTime = true) }

        val first = read("VM-HDFCBK", UPI_FROM_SUNITA, nov(9, 8, 41))
        val second = read("VM-HDFCBK", UPI_FROM_SUNITA.replace("632012340001", "632012340002"), nov(9, 8, 51), id = 2)

        assertEquals(listOf(Category.POCKET_MONEY, Category.POCKET_MONEY), listOf(first.category, second.category))
        assertEquals(400_100L, test.expenses.income())
    }

    // ---- W10 review, BW10-15: a salary notification's payer is the employer ----

    @Test fun neverByItselfOnABankAppsSalaryStopsNextMonthsReports() = runTest {
        val november = bankAppCounted("k1", SALARY_APP_INFO, nov(2, 10, 0))
        assertEquals("Bluepeak Software", november.counterparty)
        assertNotNull(test.expenses.notIncome(november.id, dontCountByItself = true))

        val december = bankApp(
            "k2", SALARY_APP_INFO.replace("02-11-26", "02-12-26").replace("NOV", "DEC"), Instant.parse("2026-12-02T04:30:00Z"),
        )

        assertEquals("Bluepeak Software", december.counterparty)
        assertEquals(Category.OTHER, december.category)
        assertTrue(!test.expenses.incomeAskStands(december.id))
        val sms = SALARY_HDFC.replace("02-11-26", "02-12-26").replace("NOV", "DEC")
        pipeline.ingest(listOf(sms(1, "VM-HDFCBK", sms, Instant.parse("2026-12-02T04:31:00Z"))))
        assertEquals(0L, test.expenses.income(month = YearMonth.of(2026, 12)))
    }

    // ---- currency ----

    @Test fun aRuleCountsAnotherCurrencyOnlyOnceItIsAdded() = runTest {
        val rule = test.expenses.moneyIn(100, nov(1), payer = "Harbor Labs")
        assertNotNull(test.expenses.countAsIncome(rule, Category.OTHER_INCOME, everyTime = true))
        test.db.openHelper.writableDatabase.execSQL("DELETE FROM expenses WHERE id = $rule")

        val notAdded = read("VM-HDFCBK", USD_FROM_HARBOR, nov(2))
        assertEquals("USD", notAdded.currency)
        assertEquals("Harbor Labs", notAdded.counterparty)
        assertEquals(Category.OTHER, notAdded.category)

        added = setOf(Expense.INR, "USD")
        val after = read("VM-HDFCBK", USD_FROM_HARBOR.replace("1,200.00", "1,300.00").replace("02-11-26", "09-11-26"), nov(9), id = 2)
        assertEquals(Category.OTHER_INCOME, after.category)
        // A dollar income is never rupee income.
        assertEquals(0L, test.expenses.income())
    }

    // ---- Home's question ----

    @Test fun aCompanysTransferIsGivenToTheQuestionAndNothingElseIs() = runTest {
        val company = pipeline.ingest(listOf(sms(1, NEFT_SENDER, neftSms(), nov(16, 9))))
        assertEquals(company.credits.map { it.id }, company.incomeAsks.map { it.id })
        assertEquals(1, company.incomeAsks.size)

        val others = pipeline.ingest(
            listOf(
                // Counts by itself, a person, a refund, under a thousand rupees.
                sms(2, SALARY_SENDER, salarySms(), nov(1, 10, 2)),
                sms(3, "VM-HDFCBK", UPI_FROM_SUNITA, nov(9, 8, 41)),
                sms(4, "VM-INDUSB", REFUND, nov(13)),
                sms(5, NEFT_SENDER, neftSms(amount = "900.00").replace("26305123456", "26305123459"), nov(16, 9)),
            ),
        )
        assertEquals(4, others.credits.size)
        assertTrue(others.incomeAsks.isEmpty())
    }

    @Test fun aSwitchedOffAccountsMoneyInIsNeverAskedAboutAndNotIncome() = runTest {
        val account = pipeline.ingest(listOf(sms(1, NEFT_SENDER, neftSms(), nov(9)))).newAccounts.single()
        test.accounts.setTracked(account.id, false)

        val result = pipeline.ingest(listOf(sms(2, NEFT_SENDER, neftSms(amount = "15,000.00").replace("26305123456", "26305123458"), nov(16, 9))))

        assertTrue(result.incomeAsks.isEmpty())
        assertEquals(0L, test.expenses.income())
    }

    /** Money from [payer] counts as Pocket money every time, said of ₹1 on 1 November. */
    private suspend fun everyTime(payer: String) {
        val id = test.expenses.moneyIn(100, nov(1), payer = payer)
        assertNotNull(test.expenses.countAsIncome(id, Category.POCKET_MONEY, everyTime = true))
    }

    /** ₹15,000 in on [day] November from a UPI ID that is a phone number: the SMS names nobody. */
    private fun fromNobody(day: Int) =
        "Rs.15000.00 credited to HDFC Bank A/c XX4521 on %02d-11-26 from VPA 9876543210@ybl (UPI 6320123401%02d)".format(day, day)

    private fun post(packageName: String, key: String, title: String, text: String, at: Instant, kind: AppKind = AppKind.PAYMENT_APP) =
        NotificationPost(
            packageName = packageName, notificationKey = key, whenMillis = at.toEpochMilli(),
            notification = AppNotification(
                kind = kind, bankHint = null, title = title, text = text, postedAtMillis = at.toEpochMilli(),
                knownAs = PaymentApps.of(packageName)!!.knownAs,
            ),
        )

    /** A bank app's notification, as the listener gives it. */
    private fun bankPost(key: String, text: String, at: Instant) = NotificationPost(
        packageName = BANK_APP, notificationKey = key, whenMillis = at.toEpochMilli(),
        notification = AppNotification(
            kind = AppKind.BANK_APP, bankHint = Banks.HDFC, title = "HDFC Bank", text = text, postedAtMillis = at.toEpochMilli(),
        ),
    )

    private suspend fun bankApp(key: String, text: String, at: Instant): Expense =
        pipeline.ingestNotification(bankPost(key, text, at)).credits.single()

    /** A bank app's salary, which counts by a tap only. */
    private suspend fun bankAppCounted(key: String, text: String, at: Instant): Expense {
        val app = bankApp(key, text, at)
        assertEquals(Category.OTHER, app.category)
        assertNotNull(test.expenses.countAsIncome(app.id, Category.SALARY, everyTime = false))
        return test.expenses.get(app.id)!!
    }

    private fun sms(id: Long, sender: String, body: String, at: Instant) =
        InboxSms(providerId = id, message = SmsMessage(sender = sender, body = body, receivedAtMillis = at.toEpochMilli()))

    private companion object {
        const val SALARY_PAID_OUT =
            "NEFT of Rs.15,000.00 for SALARY NOV to RAMESH K has been credited to the beneficiary account on 10-11-26. Ref 632011112222"
        const val ICICI_SALARY =
            "ICICI Bank Account XX901 credited:Rs. 72,000.00 on 15-Nov-26. Info INF*000012345678*SALARY NOV 2026. Available Balance is Rs. 81,200.00."
        const val SALARY_ADVERT = "Move your salary to HDFC Bank and get Rs 5,000 credited to your A/c. T&C apply."
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PHONEPE = "com.phonepe.app"
        const val GMAIL = "com.google.android.gm"
        const val BANK_APP = "com.snapwork.hdfc"
        const val SALARY_APP = "Rs 85,000.00 credited to A/c XX4521 on 02-11-26 by NEFT from BLUEPEAK SOFTWARE for SALARY."
        const val SALARY_APP_INFO = "Rs 85,000.00 credited to A/c XX4521 on 02-11-26 by NEFT from BLUEPEAK SOFTWARE. Info: SALARY NOV 2026"
        const val SALARY_NO_PAYER = "Update! INR 85,000.00 deposited in HDFC Bank A/c XX4521 on 09-NOV-26 for SALARY NOV 2026.Avl bal INR 1,46,118.00."
        const val LUMEN_APP = "Rs 18,000.00 credited to A/c XX521 on 16-11-26 by NEFT from LUMEN DESIGN STUDIO LLP."
        const val CARD_SALARY = "Rs.85,000.00 has been credited to your HDFC Bank Credit Card ending 4521 on 02/11/2026 towards salary from BLUEPEAK SOFTWARE."
        const val SALARY_ADVANCE = "Rs 20,000.00 credited to HDFC Bank A/c XX4521 on 03-11-26. Your salary advance has been disbursed."
        const val SALARY_HDFC = "Rs 85,000.00 credited to HDFC Bank A/c XX4521 on 02-11-26 by NEFT from BLUEPEAK SOFTWARE. Info: SALARY NOV 2026. -HDFC Bank"
        const val SALARY_EMAIL = "Credit alert\nDear Customer,\n\nRs.85,000.00 has been credited to your HDFC Bank account **4521 on 02-11-26 " +
            "by NEFT from BLUEPEAK SOFTWARE. Info: SALARY NOV 2026.\n\nWarm Regards,\nHDFC Bank"
        const val UPI_EMAIL = "Dear Customer,\n\nRs.2000.00 is successfully credited to your account **4521 by VPA sunita@okhdfc SUNITA SHARMA on 09-11-26."
        const val UPI_FROM_SUNITA = "Rs 2,000.00 credited to HDFC Bank A/c XX4521 on 09-11-26 by UPI from SUNITA SHARMA. UPI Ref 632012340001. -HDFC Bank"
        const val UPI_FROM_ASHA = "Rs 15,000.00 credited to HDFC Bank A/c XX4521 on 09-11-26 by UPI from ASHA RAO. UPI Ref 632012340009. -HDFC Bank"
        const val USD_FROM_HARBOR = "USD 1,200.00 credited to HDFC Bank A/c XX4521 on 02-11-26 by transfer from HARBOR LABS. -HDFC Bank"
        const val REFUND = "Refund of Rs 3,490.00 from ZOMATO credited to your IndusInd Bank A/c XX3307 on 13/11/26. Ref No 631756781234."
    }
}
