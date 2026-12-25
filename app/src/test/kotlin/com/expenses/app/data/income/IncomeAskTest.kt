package com.expenses.app.data.income

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.parser.Channel
import com.expenses.parser.Confidence
import com.expenses.parser.Direction
import com.expenses.parser.InstrumentType
import com.expenses.parser.MoneyInKind
import com.expenses.parser.ParsedPayment
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What money in does by itself when it is read (1.0.0 part I, build/keep/v1.0.0/spec-I.md b3): [IncomeAsk.countsAs]
 * (the first list) and [IncomeAsk.asks] (Home's question, the second list), one line of the rule at a time. Every name
 * is made up.
 */
class IncomeAskTest {
    private val now: Instant = Instant.parse("2026-11-16T06:30:00Z")

    private fun parsed(
        payer: String? = "Orbit Logistics",
        amountMinor: Long = 1_200_000,
        channel: Channel = Channel.NEFT,
        hint: MoneyInKind? = null,
        direction: Direction = Direction.CREDIT,
        currency: String = "INR",
        vpa: String? = null,
        plain: Boolean = true,
    ) = ParsedPayment(
        direction = direction, amountMinor = amountMinor, currency = currency, counterparty = payer, vpa = vpa, bank = "HDFC Bank",
        instrumentType = InstrumentType.BANK_ACCOUNT, instrumentLast4 = "4521", channel = channel, referenceId = null,
        balanceMinor = null, occurredAtMillis = null, confidence = Confidence.HIGH, moneyIn = hint, plain = plain,
    )

    private fun read(
        parsed: ParsedPayment = parsed(),
        source: MoneyInSource = MoneyInSource.BANK_SMS,
        accountType: AccountType? = AccountType.BANK_ACCOUNT,
        currencyAdded: Boolean = true,
        payerRule: Category? = null,
        typedTwin: Boolean = false,
        salaryTwin: Boolean = false,
        ownAccount: Boolean = false,
        settledUp: Boolean = false,
    ) = MoneyInRead(parsed, source, accountType, currencyAdded, payerRule, typedTwin, salaryTwin, ownAccount, settledUp)

    private fun asks(read: MoneyInRead, live: Boolean = true, arrivedAt: Instant = now) = IncomeAsk.asks(read, live, arrivedAt, now)

    /** An alert that is not one of the known forms counts nothing, by a rule or by its words; a bank app's may be asked about. */
    @Test fun anAlertThatIsNotPlainCountsNothingAndIsAskedAbout() {
        for (source in listOf(MoneyInSource.BANK_APP, MoneyInSource.PAYMENT_APP)) {
            assertNull(IncomeAsk.countsAs(read(parsed(plain = false), source, payerRule = Category.GIFT)))
            assertNull(IncomeAsk.countsAs(read(parsed(plain = false, hint = MoneyInKind.SALARY), source)))
            assertEquals(Category.GIFT, IncomeAsk.countsAs(read(parsed(), source, payerRule = Category.GIFT)))
        }
        assertTrue(asks(read(parsed(plain = false, hint = MoneyInKind.SALARY), MoneyInSource.BANK_APP)))
        assertTrue(asks(read(parsed(plain = false), MoneyInSource.BANK_APP)))
    }

    // ---- Home's question ----

    @Test fun aCompanysBankTransferOfAThousandRupeesOrMoreAsks() {
        assertTrue(asks(read()))
        assertTrue(asks(read(parsed(amountMinor = IncomeAsk.MIN_ASK_MINOR))))
        assertTrue(asks(read(parsed(channel = Channel.IMPS))))
        assertTrue(asks(read(parsed(channel = Channel.RTGS))))
        assertTrue(asks(read(source = MoneyInSource.BANK_APP)))
        // It asks, it never counts by itself.
        assertNull(IncomeAsk.countsAs(read()))
    }

    // ---- W10 review: salary words and payer rules that do not count ----

    @Test fun salaryWordsFromThePersonsOwnAccountDoNotCountButTheirRuleDoes() {
        val salary = parsed(hint = MoneyInKind.SALARY)
        assertEquals(Category.SALARY, IncomeAsk.countsAs(read(salary)))
        assertNull(IncomeAsk.countsAs(read(salary, ownAccount = true)))
        assertEquals(Category.GIFT, IncomeAsk.countsAs(read(salary, ownAccount = true, payerRule = Category.GIFT)))
    }

    @Test fun anotherReportOfACountedSalaryNeitherCountsNorAsks() {
        assertNull(IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.SALARY), salaryTwin = true)))
        assertFalse(asks(read(salaryTwin = true)))
    }

    @Test fun aRecordedSettleUpStopsThePayersRuleOnly() {
        assertEquals(Category.GIFT, IncomeAsk.countsAs(read(payerRule = Category.GIFT)))
        assertNull(IncomeAsk.countsAs(read(payerRule = Category.GIFT, settledUp = true)))
        assertEquals(Category.SALARY, IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.SALARY), settledUp = true)))
    }

    @Test fun theOwnAccountIsKnownByTheWholeFirstNameAndNeverForACompany() {
        assertTrue(OwnAccount.looksLike("ARJUN SHARMA", null, "Arjun"))
        assertTrue(OwnAccount.looksLike("Sharma, Arjun", null, " arjun "))
        assertFalse(OwnAccount.looksLike("Arjunan Pillai", null, "Arjun"))
        assertFalse(OwnAccount.looksLike("ARJUN INFOTECH PVT LTD", null, "Arjun"))
        assertFalse(OwnAccount.looksLike("ARJUN SHARMA", null, null))
        assertFalse(OwnAccount.looksLike(null, "arjun@okaxis", "Arjun"))
        assertFalse(OwnAccount.looksLike("A SHARMA", null, "A"))
        assertEquals("Arjun", OwnAccount.firstNameOf("  Arjun Sharma "))
        assertNull(OwnAccount.firstNameOf("  "))
    }

    @Test fun aPersonUpiABankAndASmallAmountNeverAsk() {
        assertFalse(asks(read(parsed(payer = "Deepak Joshi"))))
        assertFalse(asks(read(parsed(payer = null))))
        assertFalse(asks(read(parsed(channel = Channel.UPI))))
        assertFalse(asks(read(parsed(channel = Channel.UNKNOWN))))
        assertFalse(asks(read(parsed(payer = "HDFC Bank"))))
        assertFalse(asks(read(parsed(amountMinor = IncomeAsk.MIN_ASK_MINOR - 1))))
        assertFalse(asks(read(parsed(direction = Direction.DEBIT))))
    }

    @Test fun salaryWordsCountSoTheyDoNotAsk() {
        val salary = read(parsed(hint = MoneyInKind.SALARY))
        assertEquals(Category.SALARY, IncomeAsk.countsAs(salary))
        assertFalse(asks(salary))
    }

    @Test fun anEmailAPaymentAppAndAnHrTeamsMessageNeverAsk() {
        assertFalse(asks(read(source = MoneyInSource.EMAIL)))
        assertFalse(asks(read(source = MoneyInSource.PAYMENT_APP)))
        assertFalse(asks(read(source = MoneyInSource.OTHER_SMS)))
    }

    @Test fun moneyIntoACardOrAWalletOrARefundNeverAsks() {
        assertFalse(asks(read(accountType = AccountType.CREDIT_CARD)))
        assertFalse(asks(read(accountType = AccountType.WALLET)))
        assertFalse(asks(read(parsed(channel = Channel.CARD))))
        for (hint in listOf(MoneyInKind.REFUND, MoneyInKind.REVERSAL, MoneyInKind.CASHBACK, MoneyInKind.LOAN)) {
            assertFalse("$hint", asks(read(parsed(hint = hint))))
        }
    }

    @Test fun aPayerWithARuleEitherWayNeverAsks() {
        assertFalse(asks(read(payerRule = Category.SALARY)))
        assertFalse(asks(read(payerRule = Category.OTHER)))
    }

    @Test fun aHistoryScanAndMoneyInOlderThanThirtyDaysNeverAsk() {
        assertFalse(asks(read(), live = false))
        assertFalse(asks(read(), arrivedAt = now.minus(IncomeAsk.KEEP).minusSeconds(1)))
        assertTrue(asks(read(), arrivedAt = now.minus(IncomeAsk.KEEP)))
        assertEquals(Duration.ofDays(30), IncomeAsk.KEEP)
    }

    @Test fun theBanksCopyOfAnIncomeTypedByHandNeitherCountsNorAsks() {
        assertFalse(asks(read(typedTwin = true)))
        assertNull(IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.SALARY), typedTwin = true)))
        assertNull(IncomeAsk.countsAs(read(payerRule = Category.POCKET_MONEY, typedTwin = true)))
    }

    @Test fun aCurrencyNotAddedNeitherCountsNorAsks() {
        assertFalse(asks(read(currencyAdded = false)))
        assertNull(IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.SALARY, currency = "USD"), currencyAdded = false)))
        // An added currency counts by a rule; the question is for rupee bank transfers only.
        val dollars = read(parsed(currency = "USD"), payerRule = Category.OTHER_INCOME)
        assertEquals(Category.OTHER_INCOME, IncomeAsk.countsAs(dollars))
        assertFalse(asks(read(parsed(currency = "USD"))))
    }

    // ---- counting by itself ----

    @Test fun aPayerRuleCountsAndWinsOverTheWords() {
        assertEquals(Category.POCKET_MONEY, IncomeAsk.countsAs(read(parsed(payer = "Sunita Sharma", channel = Channel.UPI), payerRule = Category.POCKET_MONEY)))
        assertEquals(Category.OTHER_INCOME, IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.SALARY), payerRule = Category.OTHER_INCOME)))
        // "Never by itself" stops the salary words too.
        assertNull(IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.SALARY), payerRule = Category.OTHER)))
        // A payment app's "paid you" follows a rule; it has no bank to say salary.
        assertEquals(
            Category.POCKET_MONEY,
            IncomeAsk.countsAs(read(parsed(payer = "Sunita Sharma", channel = Channel.UPI), source = MoneyInSource.PAYMENT_APP, accountType = null, payerRule = Category.POCKET_MONEY)),
        )
    }

    @Test fun anEmailAnHrTeamACardAWalletAndTheNeverKindsDoNotCount() {
        val salary = parsed(hint = MoneyInKind.SALARY)
        assertNull(IncomeAsk.countsAs(read(salary, source = MoneyInSource.EMAIL)))
        assertNull(IncomeAsk.countsAs(read(salary, source = MoneyInSource.EMAIL, payerRule = Category.SALARY)))
        assertNull(IncomeAsk.countsAs(read(salary, source = MoneyInSource.OTHER_SMS)))
        assertNull(IncomeAsk.countsAs(read(salary, accountType = AccountType.CREDIT_CARD)))
        assertNull(IncomeAsk.countsAs(read(salary, accountType = AccountType.WALLET)))
        assertNull(IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.SALARY, channel = Channel.WALLET))))
        for (hint in listOf(MoneyInKind.REFUND, MoneyInKind.REVERSAL, MoneyInKind.CASHBACK, MoneyInKind.LOAN)) {
            assertNull("$hint", IncomeAsk.countsAs(read(parsed(hint = hint), payerRule = Category.SALARY)))
        }
        // Interest words do not count by themselves: a tap counts them.
        assertNull(IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.INTEREST))))
        assertNull(IncomeAsk.countsAs(read(parsed(hint = MoneyInKind.SALARY, direction = Direction.DEBIT))))
    }

    @Test fun anEntryIsKeptAsItsIdAndArrivalTimeOnly() {
        val entry = IncomeAskEntry(42, Instant.ofEpochMilli(1_794_000_000_000))
        assertEquals("42:1794000000000", entry.encode())
        assertEquals(entry, IncomeAskEntry.decode(entry.encode()))
        assertNull(IncomeAskEntry.decode("nonsense"))
        assertNull(IncomeAskEntry.decode("42"))
    }
}
