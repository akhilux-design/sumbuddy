package com.expenses.app.data.income

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.format.PayeeKinds
import com.expenses.parser.Banks
import com.expenses.parser.Channel
import com.expenses.parser.Direction
import com.expenses.parser.MoneyInKind
import com.expenses.parser.ParsedPayment
import java.time.Duration
import java.time.Instant

/** Where money in was read from, as far as income cares. */
enum class MoneyInSource {
    /** A bank's own SMS that names the bank, read with confidence. */
    BANK_SMS,

    /** Any other SMS: a sender that is not a bank, no bank named, or low confidence (an HR team's "VM-ACMEHR"). */
    OTHER_SMS,

    /** A payment app's notification (Google Pay, PhonePe): UPI, names no bank. */
    PAYMENT_APP,

    /** A bank app's notification. */
    BANK_APP,

    /** An email app's notification: anyone can send an email that says "salary", so it never counts or asks by itself. */
    EMAIL,
}

/**
 * Money in as it was just read, with what the income rules ask about it (spec-I.md b3). Made by the SMS reader at
 * insert and by the update pass for a kept SMS; nothing of it is stored but what the rules decide.
 *
 * @param parsed what the parser read, with its hint ([ParsedPayment.moneyIn]); the hint is never stored.
 * @param source where it was read from.
 * @param accountType the type of the account it came into, or null for none.
 * @param currencyAdded true when its currency is rupees or one the person added.
 * @param payerRule the person's payer rule for its payer (`IncomeRules.incomeRuleFor`): an income category,
 * [Category.OTHER] for "never by itself", or null for none.
 * @param typedTwin true when an income of the same amount and currency was typed by hand within 3 days of it: this is
 * the bank's copy of money already typed.
 * @param salaryTwin true when it counts by its salary words only (no payer rule names an income category) and a Salary
 * of the same amount and currency is counted within 3 days of it: another report of a salary already counted, that came
 * too late or without a reference to be read as one payment (W10 review, BW10-11).
 * @param ownAccount true when its payer looks like the person's own account ([OwnAccount.looksLike]).
 * @param settledUp true when a friend's settle-up of this money is recorded already
 * (`ExpenseRepository.settledAlready`, W10 review, BW10-10); read only when [payerRule] names an income category.
 */
class MoneyInRead(
    val parsed: ParsedPayment,
    val source: MoneyInSource,
    val accountType: AccountType?,
    val currencyAdded: Boolean,
    val payerRule: Category?,
    val typedTwin: Boolean,
    val salaryTwin: Boolean,
    val ownAccount: Boolean,
    val settledUp: Boolean,
)

/**
 * What money in does by itself when it is read (1.0.0 part I, spec-I.md b3): whether it counts as income, and whether
 * Home asks about it. Pure Kotlin, no Android and no database, so each line of the rule is tested alone. The never-income
 * kinds of spec-I.md b2 are kept out here: a refund, a reversal, cashback, a bank loan paid out, money into a card or a
 * wallet, an email, a currency not added, the bank's copy of money already typed.
 */
object IncomeAsk {
    /** The least Home asks about: ₹1,000, in paise. */
    const val MIN_ASK_MINOR = 100_000L

    /** How long a question waits, and how old money in may be when it is read and still be asked about: 30 days. */
    val KEEP: Duration = Duration.ofDays(30)

    /** The hints that are never income (b3 point 5). */
    private val NEVER = setOf(MoneyInKind.REFUND, MoneyInKind.REVERSAL, MoneyInKind.CASHBACK, MoneyInKind.LOAN)

    /**
     * Points 1 to 6 of spec-I.md b3, shared by counting and asking: money in, not from an email; from a bank's SMS or a
     * payment app's or bank app's notification; in rupees or an added currency; not into a credit card or a wallet and
     * not paid by card or wallet; not hinted as a refund, a reversal, cashback or a loan; and not the bank's copy of an
     * income typed by hand, nor another report of a salary already counted ([MoneyInRead.salaryTwin]: asking about it
     * would invite counting it twice).
     */
    fun mayCountByItself(read: MoneyInRead): Boolean {
        val paidWith = PaidWith.from(read.parsed.channel)
        return read.parsed.direction == Direction.CREDIT && read.parsed.amountMinor > 0 &&
            read.source != MoneyInSource.EMAIL && read.source != MoneyInSource.OTHER_SMS &&
            read.currencyAdded &&
            read.accountType != AccountType.CREDIT_CARD && read.accountType != AccountType.WALLET &&
            paidWith != PaidWith.CARD && paidWith != PaidWith.WALLET &&
            read.parsed.moneyIn !in NEVER &&
            !read.typedTwin && !read.salaryTwin
    }

    /**
     * The income category money in gets by itself when it is stored, or null for money in that is only listed:
     * [mayCountByItself] holds, its message may act by itself ([ParsedPayment.plain]: any SMS, or an alert of a known
     * form), and either the payer rule names an income category, or the message says salary and no
     * payer rule says "never by itself" ([Category.OTHER]); salary words give [Category.SALARY]. A payer rule wins over
     * the words. Two more never count by themselves (W10 review): by a payer rule, money whose settle-up is recorded
     * already (a friend paying back, BW10-10); by salary words, money from the person's own account (a salary moved on,
     * BW10-9). A rule the person made for their own account still counts: the sheet warned them.
     */
    fun countsAs(read: MoneyInRead): Category? = when {
        !mayCountByItself(read) || !read.parsed.plain -> null
        read.payerRule?.isIncome == true -> read.payerRule.takeUnless { read.settledUp }
        read.payerRule == null && read.parsed.moneyIn == MoneyInKind.SALARY && !read.ownAccount -> Category.SALARY
        else -> null
    }

    /**
     * Whether Home asks "Is this income?" about money in: [mayCountByItself] holds and it did not count by itself (a bank
     * app's alert never does, and may be asked about); it came from a bank's SMS or a bank app's notification (never a
     * payment app's: those are UPI);
     * by NEFT, IMPS or RTGS (so in rupees); of ₹1,000 or more; from a payer whose name reads as a shop's or company's
     * and is not a bank's; with no payer rule either way; read [live] (the receiver or the listener, never a history
     * scan); and it [arrivedAt] within the last 30 days of [now].
     */
    fun asks(read: MoneyInRead, live: Boolean, arrivedAt: Instant, now: Instant): Boolean {
        val payer = read.parsed.counterparty
        return live && mayCountByItself(read) && countsAs(read) == null &&
            (read.source == MoneyInSource.BANK_SMS || read.source == MoneyInSource.BANK_APP) &&
            read.parsed.channel in BANK_TRANSFERS &&
            read.parsed.currency == RUPEES &&
            read.parsed.amountMinor >= MIN_ASK_MINOR &&
            payer != null && PayeeKinds.nameIsShopOrCompany(payer, read.parsed.vpa) && Banks.fromText(payer) == null &&
            read.payerRule == null &&
            !arrivedAt.isBefore(now.minus(KEEP))
    }

    /** The ways a company pays (b3, the question's point 3). */
    private val BANK_TRANSFERS = setOf(Channel.NEFT, Channel.IMPS, Channel.RTGS)

    private const val RUPEES = "INR"
}

/**
 * One entry of Home's question list (`income_asks`, spec-I.md c1): money in the app may ask about, with the moment it
 * arrived. Only ids and times are kept; an entry goes 30 days after it arrived ([IncomeAsk.KEEP]).
 *
 * @param expenseId the money in.
 * @param arrivedAt when it arrived.
 */
data class IncomeAskEntry(val expenseId: Long, val arrivedAt: Instant) {
    /** The entry as the settings keep it: `"<expenseId>:<arrivedAtEpochMs>"`. */
    fun encode(): String = "$expenseId$SEPARATOR${arrivedAt.toEpochMilli()}"

    companion object {
        private const val SEPARATOR = ':'

        /** [text] as [encode] wrote it, or null when it does not read. */
        fun decode(text: String): IncomeAskEntry? {
            val id = text.substringBefore(SEPARATOR).toLongOrNull() ?: return null
            val at = text.substringAfter(SEPARATOR, "").toLongOrNull() ?: return null
            return IncomeAskEntry(id, Instant.ofEpochMilli(at))
        }
    }
}
