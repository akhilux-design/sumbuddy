package com.expenses.app.data.income

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.IncomeRules
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.rupeesWithDollars
import com.expenses.app.data.income.IncomeFixtures.salarySms
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.CardBillRepository
import com.expenses.app.data.repository.ReadNotificationRepository
import com.expenses.app.data.repository.ReadSmsRepository
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.match.CreditMatching
import com.expenses.app.groups.match.SettlementMatcher
import com.expenses.app.groups.match.groupExpense
import com.expenses.app.groups.match.observeGroupDetails
import com.expenses.app.ingest.InboxSms
import com.expenses.app.ingest.NotificationPost
import com.expenses.app.lend.IncomeRefusal
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.PersonChoice
import com.expenses.app.sms.SmsIngestPipeline
import com.expenses.parser.AppKind
import com.expenses.parser.AppNotification
import com.expenses.parser.KnownApp
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser
import java.time.Instant
import java.time.LocalDate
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
import org.robolectric.RuntimeEnvironment

/**
 * The money in that is never income (1.0.0 part I, build/keep/v1.0.0/spec-I.md b2), each made to want to count: its
 * payer has an "Every time from …" rule, or its words say salary, or it is in an income category already. The month's
 * income stays 0 every time. Take one guard out of `IncomeAsk.mayCountByItself`, `LendMath.whyNotIncome` or
 * `COUNTED_INCOME_E` and the kind it keeps out fails here. Every name and message is made up.
 */
@RunWith(RobolectricTestRunner::class)
class NotIncomeKindsTest {
    private val env = GroupsTestEnv()
    private val expenses get() = env.expenses
    private val accounts = AccountRepository(env.db.accountDao(), env.transactions, env.clock)
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val pipeline = SmsIngestPipeline(
        parser = SmsParser(),
        transactions = RoomTransactionRunner(env.db),
        expenses = env.expenses,
        accounts = accounts,
        cardBills = CardBillRepository(env.db.cardBillDao(), env.transactions),
        reviews = ReviewRepository(env.db.reviewDao()),
        readSms = ReadSmsRepository(env.db.readSmsDao()),
        clock = env.clock,
        parsing = Dispatchers.Unconfined,
        readNotifications = ReadNotificationRepository(env.db.readNotificationDao()),
    )

    @After fun close() = env.close()

    /** "Every time from [payer]" as Salary, as a tap on another payment of theirs would have written it. */
    private suspend fun everyTimeFrom(payer: String) =
        IncomeRules.incomeKeys(payer, null).forEach { env.db.categoryRuleDao().upsert(CategoryRule(it, Category.SALARY)) }

    /** Reads [text] and checks that it is money in, and that it is not income: neither counted nor asked about. */
    private suspend fun readsAsPlainMoneyIn(sender: String, text: String, at: Instant = nov(13), payer: String? = null): Expense {
        val result = pipeline.ingest(listOf(InboxSms(1, SmsMessage(sender, text, at.toEpochMilli()))))
        val credit = result.credits.single()
        assertEquals(payer, credit.counterparty)
        assertTrue("${credit.category}", !credit.category.isIncome)
        assertTrue(result.incomeAsks.isEmpty())
        assertEquals(0L, expenses.income())
        return credit
    }

    @Test fun aRefund() = runTest {
        everyTimeFrom("Zomato")
        readsAsPlainMoneyIn(
            "VM-INDUSB", "Refund of Rs 3,490.00 from ZOMATO credited to your IndusInd Bank A/c XX3307 on 13/11/26. Ref No 631756781234.", payer = "Zomato",
        )
    }

    @Test fun aReversal() = runTest {
        everyTimeFrom("swiggy@icici")
        val credit = readsAsPlainMoneyIn(
            "VM-FEDBNK",
            "Rs 850.00 credited to your A/c XX7745 on 13-11-2026 towards reversal of failed UPI transaction to swiggy@icici. Avl Bal Rs 6,120.35 -Federal Bank",
        )
        assertEquals("swiggy@icici", credit.counterpartyVpa)
    }

    @Test fun aRefundToACard() = runTest {
        everyTimeFrom("Myntra")
        val credit = readsAsPlainMoneyIn(
            "VK-ICICIB-S", "Dear Customer, refund of INR 899.00 from MYNTRA has been credited to your ICICI Bank Credit Card XX9012 on 13-Nov-26.", payer = "Myntra",
        )
        // Nor by a tap: a card's money in is a refund or a bill paid.
        assertEquals(IncomeRefusal.REFUND, expenses.incomeRefusal(credit.id))
        assertNull(expenses.countAsIncome(credit.id, Category.OTHER_INCOME, everyTime = false))
        assertEquals(0L, expenses.income())
    }

    @Test fun cardCashback() = runTest {
        val credit = readsAsPlainMoneyIn("VM-SBICRD-S", "Dear Cardholder, cashback of Rs.250.00 has been credited to your SBI Credit Card ending 6190 on 08/11/26.")
        assertNull(expenses.countAsIncome(credit.id, Category.OTHER_INCOME, everyTime = false))
        assertEquals(0L, expenses.income())
    }

    @Test fun cashbackByBankTransfer() = runTest {
        // A company, by NEFT, over ₹1,000: it would be asked about, and its rule would count it, but for the word.
        everyTimeFrom("Orbit Logistics")
        readsAsPlainMoneyIn(
            "VM-HDFCBK", "Rs 1,075.00 cashback credited to your HDFC Bank A/c XX4521 on 13-11-26 by NEFT from ORBIT LOGISTICS. -HDFC Bank", payer = "Orbit Logistics",
        )
    }

    @Test fun moneyIntoAWallet() = runTest {
        everyTimeFrom("Sunita Sharma")
        val credit = readsAsPlainMoneyIn(
            "JD-PAYTM", "Rs 1,500.00 received from SUNITA SHARMA in your Paytm Wallet. Updated Balance: Paytm Wallet- Rs 1,875.50", payer = "Sunita Sharma",
        )
        assertNull(expenses.countAsIncome(credit.id, Category.POCKET_MONEY, everyTime = false))
        assertEquals(0L, expenses.income())
    }

    @Test fun aCardBillsPaymentReceived() = runTest {
        val credit = readsAsPlainMoneyIn("VM-HDFCBK", "Payment of Rs 24,300.00 has been received on your HDFC Bank Credit Card ending 2217 on 13-11-26.")
        assertNull(expenses.countAsIncome(credit.id, Category.OTHER_INCOME, everyTime = false))
        assertEquals(0L, expenses.income())
    }

    @Test fun aLoanPaidOut() = runTest {
        everyTimeFrom("Quicklend Finance")
        readsAsPlainMoneyIn(
            "VM-HDFCBK", "Rs 20,000.00 credited to HDFC Bank A/c XX4521 on 13-11-26 by NEFT from QUICKLEND FINANCE. Loan disbursed. -HDFC Bank", payer = "Quicklend Finance",
        )
    }

    @Test fun moneyBetweenThePersonsOwnAccounts() = runTest {
        // The bank names another bank account, not a payer: nothing to follow a rule for, and nothing to ask.
        readsAsPlainMoneyIn("VM-HDFCBK", "Rs 5,000.00 credited to HDFC Bank A/c XX4521 on 13-11-26 by IMPS from ANITA RAO HDFC Bank XX7788. -HDFC Bank")
    }

    @Test fun anEmailThatSaysSalary() = runTest {
        everyTimeFrom("Bluepeak Software")
        val text = "Credit alert\nDear Customer,\n\nSalary of Rs.85,000.00 has been credited to your HDFC Bank account **4521 on 02-11-26 by NEFT from " +
            "BLUEPEAK SOFTWARE.\n\nWarm Regards,\nHDFC Bank"
        val result = pipeline.ingestNotification(
            NotificationPost(
                "com.google.android.gm", "m1", nov(2).toEpochMilli(),
                AppNotification(AppKind.EMAIL, null, "HDFC Bank InstaAlerts", text, nov(2).toEpochMilli()),
            ),
        )
        assertEquals("Bluepeak Software", result.credits.single().counterparty)
        assertTrue(result.incomeAsks.isEmpty())
        assertEquals(0L, expenses.income())
    }

    @Test fun aCurrencyNotAdded() = runTest {
        everyTimeFrom("Harbor Labs")
        val credit = readsAsPlainMoneyIn(
            "VM-HDFCBK", "USD 1,200.00 credited to HDFC Bank A/c XX4521 on 13-11-26 by transfer from HARBOR LABS. -HDFC Bank", payer = "Harbor Labs",
        )
        assertEquals(IncomeRefusal.CURRENCY, expenses.incomeRefusal(credit.id))
        assertNull(expenses.countAsIncome(credit.id, Category.OTHER_INCOME, everyTime = false))
        // An income in a currency that was removed since is not rupee income either.
        expenses.moneyIn(120_000, nov(12), payer = "Harbor Labs", category = Category.OTHER_INCOME, currency = "USD")
        assertEquals(0L, expenses.income())
        assertEquals(0L, expenses.income(rupeesWithDollars))
    }

    @Test fun moneyBorrowedFromAFriend() = runTest {
        val credit = expenses.moneyIn(300_000, nov(12), payer = "Sneha Rao", category = Category.GIFT, paidWith = PaidWith.UPI)
        assertNotNull(loans.borrowPayment(credit, PersonChoice.Typed("Sneha Rao"), null))
        assertEquals(0L, expenses.income())
        // Nor by a tap while it is linked.
        expenses.notIncome(credit, dontCountByItself = false)
        assertEquals(IncomeRefusal.BORROWED, expenses.incomeRefusal(credit))
        assertNull(expenses.countAsIncome(credit, Category.GIFT, everyTime = false))
    }

    @Test fun aFriendPayingALoanBack() = runTest {
        val loan = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, LocalDate.of(2026, 11, 3), null)!!
        val credit = expenses.moneyIn(200_000, nov(12), payer = "Rahul Menon", category = Category.GIFT, paidWith = PaidWith.UPI)
        assertNotNull(loans.repayFromCredit(credit, loan))
        assertEquals(0L, expenses.income())
        expenses.notIncome(credit, dontCountByItself = false)
        assertEquals(IncomeRefusal.REPAYMENT, expenses.incomeRefusal(credit))
        assertNull(expenses.countAsIncome(credit, Category.GIFT, everyTime = false))
    }

    /**
     * A friend settles a group balance: Google Pay says it, the person's rule for him counts it, the settle-up takes it
     * out, and the bank's own SMS of the same money, a minute later, does not count it again.
     */
    @Test fun aFriendSettlingUpAlsoWhenTheBanksSmsComesAfter() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val matcher = SettlementMatcher(
            RuntimeEnvironment.getApplication(), env.groups, expenses, env.db.groupExtrasDao(), env.signedIn, env.clock,
        )
        everyTimeFrom("Rahul")
        val at = nov(16, 9, 0)
        val read = pipeline.ingestNotification(
            NotificationPost(
                "com.google.android.apps.nbu.paisa.user", "k1", at.toEpochMilli(),
                AppNotification(AppKind.PAYMENT_APP, null, "Rahul paid you ₹1,200.00", "Tap to view.", at.toEpochMilli(), setOf(KnownApp.GOOGLE_PAY)),
            ),
        )
        assertEquals(120_000L, expenses.income())
        matcher.onNewPayments(read)
        assertEquals(1, env.groups.observeGroup(G1).first()!!.settlements.size)
        assertEquals(0L, expenses.income())

        val after = pipeline.ingest(listOf(InboxSms(1, SmsMessage("VM-HDFCBK", RAHUL_SMS, at.plusSeconds(60).toEpochMilli()))))

        assertTrue(after.credits.isEmpty())
        assertEquals(RAHUL_SMS, expenses.get(read.credits.single().id)!!.originalMessage)
        assertEquals(0L, expenses.income())
    }

    /**
     * The same through an email, which no rule counts and nothing settles by itself: the person says "Yes, clear it", and
     * the bank's SMS, the first report a rule may count, does not count it.
     */
    @Test fun aFriendSettlingUpReadFromAnEmailFirst() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        everyTimeFrom("Rahul")
        val at = nov(16, 9, 0)
        val email = "Credit alert\nDear Customer,\n\nRs.1,200.00 has been credited to your HDFC Bank account **4521 on 16-11-26 by UPI from RAHUL.\n\nHDFC Bank"
        val read = pipeline.ingestNotification(
            NotificationPost("com.google.android.gm", "m1", at.toEpochMilli(), AppNotification(AppKind.EMAIL, null, "HDFC Bank InstaAlerts", email, at.toEpochMilli())),
        )
        val friend = CreditMatching.owingFriends(env.groups.observeGroupDetails().first()).single()
        SettlementMatcher.settleCredit(env.groups, friend, read.credits.single(), env.clock.zone, expenses) {}
        assertEquals(1, env.groups.observeGroup(G1).first()!!.settlements.size)

        pipeline.ingest(listOf(InboxSms(1, SmsMessage("VM-HDFCBK", RAHUL_SMS, at.plusSeconds(60).toEpochMilli()))))

        assertEquals(RAHUL_SMS, expenses.get(read.credits.single().id)!!.originalMessage)
        assertEquals(0L, expenses.income())
    }

    @Test fun aDeletedIncome() = runTest {
        val id = expenses.moneyIn(8_500_000, category = Category.SALARY, status = ExpenseStatus.IGNORED)
        assertEquals(0L, expenses.income())
        assertEquals(IncomeRefusal.DELETED, expenses.incomeRefusal(id))
    }

    @Test fun moneyIntoASwitchedOffAccount() = runTest {
        val account = accounts.findOrCreate("State Bank of India", AccountType.BANK_ACCOUNT, "7788").account
        accounts.setTracked(account.id, false)
        val credit = pipeline.ingest(listOf(InboxSms(1, SmsMessage(IncomeFixtures.SALARY_SENDER, salarySms(), nov(1).toEpochMilli())))).credits.single()

        // Counted as Salary for when the account comes back on, but not income while it is off.
        assertEquals(account.id, credit.accountId)
        assertEquals(0L, expenses.income())
        accounts.setTracked(account.id, true)
        assertEquals(8_500_000L, expenses.income())
    }

    private companion object {
        const val RAHUL_SMS = "Rs 1,200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 by UPI from RAHUL. UPI Ref 632012340009. -HDFC Bank"
    }
}
