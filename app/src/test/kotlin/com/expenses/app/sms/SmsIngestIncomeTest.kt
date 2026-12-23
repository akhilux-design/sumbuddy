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
import com.expenses.app.lend.IncomeRefusal
import com.expenses.app.lend.PersonChoice
import com.expenses.parser.AppKind
import com.expenses.parser.AppNotification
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
 * Money in read from the bank or a payment app that counts as income by itself, and money in that does not (1.0.0
 * part I, build/keep/v1.0.0/spec-I.md b3), through the reader itself. Every name, number and message is made up.
 */
@RunWith(RobolectricTestRunner::class)
class SmsIngestIncomeTest {
    private val test = TestDatabase()
    private var added = setOf(Expense.INR)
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

    private fun post(packageName: String, key: String, title: String, text: String, at: Instant, kind: AppKind = AppKind.PAYMENT_APP) =
        NotificationPost(
            packageName = packageName, notificationKey = key, whenMillis = at.toEpochMilli(),
            notification = AppNotification(kind = kind, bankHint = null, title = title, text = text, postedAtMillis = at.toEpochMilli()),
        )

    private fun sms(id: Long, sender: String, body: String, at: Instant) =
        InboxSms(providerId = id, message = SmsMessage(sender = sender, body = body, receivedAtMillis = at.toEpochMilli()))

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val GMAIL = "com.google.android.gm"
        const val CARD_SALARY = "Rs.85,000.00 has been credited to your HDFC Bank Credit Card ending 4521 on 02/11/2026 towards salary from BLUEPEAK SOFTWARE."
        const val SALARY_ADVANCE = "Rs 20,000.00 credited to HDFC Bank A/c XX4521 on 03-11-26. Your salary advance has been disbursed."
        const val SALARY_HDFC = "Rs 85,000.00 credited to HDFC Bank A/c XX4521 on 02-11-26 by NEFT from BLUEPEAK SOFTWARE. Info: SALARY NOV 2026. -HDFC Bank"
        const val SALARY_EMAIL = "Credit alert\nDear Customer,\n\nRs.85,000.00 has been credited to your HDFC Bank account **4521 on 02-11-26 " +
            "by NEFT from BLUEPEAK SOFTWARE. Info: SALARY NOV 2026.\n\nWarm Regards,\nHDFC Bank"
        const val UPI_FROM_SUNITA = "Rs 2,000.00 credited to HDFC Bank A/c XX4521 on 09-11-26 by UPI from SUNITA SHARMA. UPI Ref 632012340001. -HDFC Bank"
        const val USD_FROM_HARBOR = "USD 1,200.00 credited to HDFC Bank A/c XX4521 on 02-11-26 by transfer from HARBOR LABS. -HDFC Bank"
        const val REFUND = "Refund of Rs 3,490.00 from ZOMATO credited to your IndusInd Bank A/c XX3307 on 13/11/26. Ref No 631756781234."
    }
}
