package com.expenses.app.lend

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.expenses.app.MainActivity
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ingest.IngestResult
import com.expenses.app.ui.nav.AppLink
import com.expenses.parser.Direction
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The lending question after new SMS (spec b7, b10; design/spec/screens/02-everyday 251): which money in is asked about
 * and in what words, and that nothing is ever marked by itself. Today is Monday 16 Nov 2026, 12:00 (TestClock); Rahul
 * owes ₹6,500 (₹5,000 paid to "Rahul Menon" on 12 Nov, ₹1,500 by hand on 14 Nov), Priya ₹2,500.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LendMatcherTest {
    private val test = TestDatabase()
    private val asked = mutableListOf<Pair<Long, RepaidNotice>>()
    private val matcher = LendMatcher(test.expenses, test.loans, test.clock) { id, notice -> asked += id to notice }

    @After fun close() = test.close()

    private suspend fun payment(amount: Long, payee: String, vpa: String?, day: Int): Long = test.expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = payee, counterpartyVpa = vpa, category = Category.OTHER,
            occurredAt = nov(day, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.UPI,
            smsId = amount + day, smsReceivedAt = nov(day, 9, 12), smsSender = "VM-HDFCBK", originalMessage = "Rs debited",
        ),
    )

    private suspend fun credit(
        amount: Long,
        from: String?,
        vpa: String? = null,
        paidWith: PaidWith = PaidWith.UPI,
        at: Instant = test.clock.instant(),
        currency: String = Expense.INR,
        accountId: Long? = null,
        smsId: Long = 900 + amount,
    ): Expense {
        val id = test.expenses.insert(
            Expense(
                amountMinor = amount, direction = Direction.CREDIT, counterparty = from, counterpartyVpa = vpa, category = Category.OTHER,
                occurredAt = at, source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = paidWith, currency = currency,
                accountId = accountId, smsId = smsId, smsReceivedAt = at, smsSender = "VM-HDFCBK", originalMessage = "Rs credited",
            ),
        )
        return test.expenses.get(id)!!
    }

    private suspend fun lendToRahulAndPriya() {
        test.loans.lendPayment(payment(500_000, "Rahul Menon", "rk.menon@okaxis", 12), PersonChoice.Typed("Rahul Menon"), "Bike repair")
        test.loans.addLoan(PersonChoice.Typed("Rahul Menon"), 150_000, LocalDate.of(2026, 11, 14), "Concert tickets")
        test.loans.lendPayment(payment(250_000, "Priya Nair", "priyanair@okaxis", 16), PersonChoice.Typed("Priya Nair"), null)
    }

    private suspend fun run(vararg credits: Expense): Set<Long> = matcher.onNewPayments(IngestResult(credits = credits.toList()))

    @Test fun moneyFromAFriendByNameAsksWithWhatTheyStillOwe() = runTest {
        lendToRahulAndPriya()
        val money = credit(200_000, "RAHUL MENON")

        assertEquals(emptySet<Long>(), run(money))
        assertEquals(listOf(money.id to RepaidNotice.SameName(200_000, "Rahul", 650_000)), asked)
    }

    @Test fun theAmountAFriendStillOwesAsksByAmount() = runTest {
        lendToRahulAndPriya()
        val money = credit(250_000, "XX BANK TRANSFER", paidWith = PaidWith.BANK_TRANSFER)

        run(money)
        assertEquals(listOf(money.id to RepaidNotice.SameAmount(250_000, "Priya")), asked)
    }

    @Test fun severalFriendsWhoMayHaveSentItAskWhoItWasFrom() = runTest {
        lendToRahulAndPriya()
        test.loans.addLoan(PersonChoice.Typed("Kiran"), 150_000, LocalDate.of(2026, 11, 15), null)
        val money = credit(150_000, from = null)

        run(money)
        assertEquals(listOf(money.id to RepaidNotice.Several(150_000)), asked)
    }

    @Test fun withNoLoanOpenNothingIsAskedSignedInOrNot() = runTest {
        // The matcher never asks whether anyone is signed in: with nothing lent there is nothing to ask.
        run(credit(200_000, "RAHUL MENON"))
        assertTrue(asked.isEmpty())

        val loanId = test.loans.addLoan(PersonChoice.Typed("Rahul Menon"), 200_000, LocalDate.of(2026, 11, 14), null)!!
        test.loans.markRepaid(loanId)
        run(credit(200_001, "RAHUL MENON"))
        assertTrue(asked.isEmpty())
    }

    @Test fun anOldSmsASwitchedOffAccountAnotherCurrencyOrACardRefundAreNotAsked() = runTest {
        lendToRahulAndPriya()
        val off = test.db.accountDao().insert(
            Account(bank = "HDFC", type = AccountType.BANK_ACCOUNT, last4 = "4521", tracked = false, firstSeenAt = test.clock.instant()),
        )

        run(
            credit(200_000, "RAHUL MENON", at = test.clock.instant().minus(Duration.ofDays(2))),
            credit(200_002, "RAHUL MENON", accountId = off),
            credit(200_003, "RAHUL MENON", currency = "USD"),
            // A card or wallet credit of exactly what Priya owes is a refund, not Priya.
            credit(250_000, "AMAZON", paidWith = PaidWith.CARD),
        )
        assertTrue(asked.isEmpty())
    }

    @Test fun itNeverWritesARepayment() = runTest {
        lendToRahulAndPriya()
        val money = credit(200_000, "RAHUL MENON")

        run(money)
        assertTrue(test.db.lendDao().repaymentsOfCredit(money.id).isEmpty())
        assertEquals(650_000L, test.loans.openLoans().filter { it.person.name == "Rahul Menon" }.sumOf { it.outMinor })
    }

    @Test fun moneyAlreadyARepaymentIsNotAskedAgain() = runTest {
        lendToRahulAndPriya()
        val money = credit(200_000, "RAHUL MENON")
        val loan = test.loans.openLoans().first { it.person.name == "Rahul Menon" }.loan.id
        test.loans.repayFromCredit(money.id, loan)

        run(money)
        assertTrue(asked.isEmpty())
    }

    @Test fun theNotificationSaysItInWordsAndOpensMoneyReceived() = runTest {
        val context: Application = RuntimeEnvironment.getApplication()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        lendToRahulAndPriya()
        val money = credit(200_000, "RAHUL MENON")

        LendMatcher(context, test.expenses, test.loans, test.clock).onNewPayments(IngestResult(credits = listOf(money)))

        val posted = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Was this Rahul paying you back?", posted.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("₹2,000 arrived. Rahul still owes you ₹6,500.", posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(LendNotifications.CHANNEL_ID, posted.channelId)
        assertTrue(shadowOf(posted.contentIntent).savedIntent.filterEquals(MainActivity.openLinkIntent(context, AppLink.Repaid(money.id))))

        LendNotifications.cancel(context, money.id)
        assertTrue(shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.isEmpty())
    }

    @Test fun theWordsOfEachQuestion() {
        val context: Application = RuntimeEnvironment.getApplication()
        val amount = RepaidNotice.SameAmount(250_000, "Priya")
        val several = RepaidNotice.Several(100_000)
        assertEquals("Was this Priya paying you back?", LendNotifications.title(context, amount))
        assertEquals("₹2,500 arrived. It matches what Priya still owes you.", LendNotifications.body(context, amount))
        assertEquals("Was this a friend paying you back?", LendNotifications.title(context, several))
        assertEquals("₹1,000 arrived. Tap to say who it was from.", LendNotifications.body(context, several))
    }

    /** 1.0.0 (build/keep/v1.0.0/spec-E.md R6): the lent figure only, never what is borrowed from the friend. */
    @Test fun whatAFriendStillOwesIsTheLentFigureNeverNettedWithWhatWasBorrowed() = runTest {
        lendToRahulAndPriya()
        val rahul = test.db.lendDao().people().first { it.name == "Rahul Menon" }
        test.loans.addLoan(PersonChoice.Existing(rahul.id), 300_000, LocalDate.of(2026, 11, 15), null, LoanDirection.BORROWED)
        val money = credit(200_000, "RAHUL MENON")

        run(money)
        assertEquals(listOf(money.id to RepaidNotice.SameName(200_000, "Rahul", 650_000)), asked)
    }

    /** 1.0.0 (spec-E.md R6, b11): money in marked as borrowed is never asked "paying you back?". */
    @Test fun theMoneyInOfABorrowedLoanIsNeverAsked() = runTest {
        lendToRahulAndPriya()
        val lentToMe = credit(250_000, "RAHUL MENON")
        test.loans.borrowPayment(lentToMe.id, PersonChoice.Typed("Rahul Menon"), null)

        run(lentToMe)
        assertTrue(asked.isEmpty())
    }

    /**
     * W8 review (BW8-3; spec-G.md R3, edge cases 13 and 14): with US dollars added and $50 lent to Sam, $50 from Sam is
     * asked about in dollars; ₹50 never matches the dollar loan; and while dollars are not added nothing is asked.
     * Before, only rupee money in was ever asked about.
     */
    @Test fun moneyInAnAddedCurrencyAsksAboutALoanInThatCurrencyOnly() = runTest {
        test.openCurrency.value = OpenCurrency(Expense.INR, setOf(Expense.INR, "USD"))
        test.loans.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, "USD")
        val dollars = credit(5_000, "SAM CARTER", currency = "USD", smsId = 1)
        val rupees = credit(5_000, "SAM CARTER", smsId = 2)

        run(dollars, rupees)
        assertEquals(listOf(dollars.id to RepaidNotice.SameName(5_000, "Sam", 5_000, "USD")), asked)

        asked.clear()
        test.openCurrency.value = OpenCurrency.Rupees
        run(credit(5_000, "SAM CARTER", currency = "USD", smsId = 3))
        assertTrue(asked.isEmpty())
    }
}
