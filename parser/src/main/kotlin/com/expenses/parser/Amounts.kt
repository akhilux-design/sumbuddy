package com.expenses.parser

import java.math.BigDecimal
import java.util.Currency

/** What an amount in the text stands for, judged from the words that govern it. */
internal enum class AmountKind { PLAIN, BALANCE, LIMIT }

internal data class Amount(
    val minor: Long,
    val currency: String,
    val kind: AmountKind,
    val start: Int,
    val end: Int,
)

/**
 * Reads money amounts ("Rs.1,23,456.78", "INR450", "USD 12.99", "Rs:900.00", "Rs.15,000/-", "OMR 4.125", "$12.50",
 * "S$8.20", "€45,00", "12.50 USD"). The signs and codes are [MoneySigns]'s table.
 */
internal object Amounts {
    /**
     * A number: up to 16 digits and commas, up to 3 decimals, and nothing numeric straight after it. A longer number
     * is not cut short and accepted; it simply does not match, so the message becomes Unreadable.
     */
    const val NUMBER = "(\\d[\\d,]{0,15}(?:\\.\\d{1,3})?)(?![\\d])(?!,\\d)(?!\\.\\d)"

    /**
     * A currency token: rupee forms in any case, a sign ("$", "US$", "S$", "€", "£"), or a foreign code in capitals
     * ([MoneySigns.TOKEN]).
     */
    val TOKEN = MoneySigns.TOKEN

    /**
     * An amount: a token and then the number ("USD 12.50", "$12.50"), or the number and then a foreign code ("12.50
     * USD", "45,00 EUR"; never "Rs" or "INR" after the number, as before 1.0.0). The number of the second form does
     * not continue a number, a date or a time ("16-11-26", "10:15"), and its code is not the start of the next amount
     * ("2026 USD 12.50" is USD 12.50).
     */
    private val CURRENCY_AMOUNT = Regex(
        "(?<![A-Za-z])($TOKEN)\\.?\\s?:?\\s?$NUMBER" +
            "|(?<![\\d.,A-Za-z])(?<!\\d[:/-])$NUMBER\\s?(${MoneySigns.CODE})(?![A-Za-z])(?!\\.?\\s?:?\\s?\\d)",
        RegexOption.IGNORE_CASE,
    )

    /** Some banks (SBI UPI) print the amount with no currency: "debited by 320.0", "debited for 850". Group 1 is the word, group 2 the number. */
    private const val BARE = "\\b(debited|credited)\\s+(?:by|with|for)\\s+(\\d[\\d,]{0,15}(?:\\.\\d{1,2})?)(?![\\d/-])(?!\\.\\d)"
    private val BARE_AMOUNT = Regex(BARE, RegexOption.IGNORE_CASE)

    private val KEYWORDS = Regex(
        "(\\blimits?\\b|\\blmt\\b)|(\\bbal\\b|balance|avlbal|शेष)",
        RegexOption.IGNORE_CASE,
    )
    /** An action between a balance word and the amount means the amount is the payment ("balance has been debited by Rs 299"). */
    private val ACTION = Regex(
        "\\b(?:debited|credited|spent|paid|deducted|withdrawn|sent|received|transferred|used|charged|refunded|reversed|added)\\b",
        RegexOption.IGNORE_CASE,
    )
    /** A sentence end followed by a new sentence ("... @ybl. Available balance ..."), but not "Bal. Rs". */
    private val SENTENCE_START = Regex("[.!?;]\\s+(?!(?:Rs|INR)\\b)(?=[A-Z][a-z]{2,})")
    private const val CONTEXT = 60

    /**
     * A [BARE] number that is money for sure, so it counts beside other amounts too. With decimals ("debited by 320.0") it is, unless a
     * time, a rate or something else that is counted comes after it, or its currency's code ("debited with 45.50 USD"). A whole number
     * ("debited by 850 on date 16Nov26 trf to") is one only before the words these alerts go on with, or at the end: "by 5 pm", "by 17
     * Nov" and "with 250 points" are none.
     */
    private val PRINTED_BARE = Regex(
        "$BARE(?:(?<=\\.\\d{1,2})(?!\\s?(?:%|(?:[ap]\\.?m|hrs?|hours?|percent|p\\.?a|points?|pts|miles|coins?|units?|shares?|gms?|grams?)\\b" +
            "|${MoneySigns.CODE}(?![A-Za-z])(?!\\.?\\s?:?\\s?\\d)))" +
            "|(?<!\\.\\d{1,2})(?=\\s(?:on|to|from|trf|tfr|towards|via|thru|through|and|at)\\b|[.,;](?:\\s|$)|\\s?$))",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Where [text] says that a bare amount was debited or credited (groups as [BARE]), or null. Only when it is the first payment the
     * message speaks of ([Classifier.startsWithPayment]); a shop's name or an offer before it changes nothing ("Your card can pay up
     * to USD 500 abroad").
     */
    fun printedBare(text: String): MatchResult? = PRINTED_BARE.find(text)?.takeIf { bare ->
        Classifier.isDone(text, bare.range.first) && !Classifier.startsWithPayment(text.substring(0, bare.range.first))
    }

    /** Every currency amount in the text, in order, each tagged as plain, balance or limit. */
    fun all(text: String): List<Amount> {
        val result = ArrayList<Amount>()
        var previousEnd = 0
        for (match in CURRENCY_AMOUNT.findAll(text)) {
            // Groups 1 and 2: the token and the number; 3 and 4: the number and the code after it.
            val tokenFirst = match.groups[1] != null
            val currency = currencyCode(if (tokenFirst) match.groupValues[1] else match.groupValues[4])
            val minor = minorOf(if (tokenFirst) match.groupValues[2] else match.groupValues[3], currency) ?: continue
            val start = match.range.first
            val end = match.range.last + 1
            result += Amount(minor, currency, kindOf(text, maxOf(previousEnd, start - CONTEXT), start), start, end)
            previousEnd = end
        }
        return result
    }

    /** Where each currency amount is printed, without reading its value or kind. */
    fun spans(text: String): Sequence<IntRange> = CURRENCY_AMOUNT.findAll(text).map { it.range }

    /** The kind from the nearest limit or balance word in the same line and sentence, unless an action word follows it. */
    private fun kindOf(text: String, from: Int, start: Int): AmountKind {
        var windowStart = start
        while (windowStart > from && text[windowStart - 1] != '\n') windowStart--
        var window = text.substring(windowStart, start)
        SENTENCE_START.findAll(window).lastOrNull()?.let { window = window.substring(it.range.last + 1) }
        val keyword = KEYWORDS.findAll(window).lastOrNull() ?: return AmountKind.PLAIN
        if (ACTION.containsMatchIn(window.substring(keyword.range.last + 1))) return AmountKind.PLAIN
        return if (keyword.groups[1] != null) AmountKind.LIMIT else AmountKind.BALANCE
    }

    /**
     * The payment amount: the first plain amount, preferring a rupee amount when a foreign one is printed with it ("used for USD 45.00
     * at STEAM for INR 3,800.00"), but for one an offer in another sentence promises ("USD 45 debited from your Forex Card ... Earn 5
     * points per Rs 100 spent" is USD 45).
     * Falls back to a bare number after "debited by" when no currency is printed. SBI's "debited by 320.0" and "debited by 850" ([printedBare])
     * come before what is printed after them: a payee's name ("trf to THE $1 STORE", "trf to THE 100 NOK CAFE") or an offer ("Get $5
     * off", "Earn 1 point per Rs 100 spent").
     */
    fun payment(text: String, amounts: List<Amount>): Amount? {
        val plain = amounts.filter { it.kind == AmountKind.PLAIN && it.minor > 0 }
        val first = plain.firstOrNull() ?: return BARE_AMOUNT.find(text)?.let(::amountOf)
        printedBare(text)?.let { bare -> return amountOf(bare) ?: first }
        if (first.currency == MoneySigns.INR) return first
        val sentence = Sentences.around(text, first.start)
        return plain.firstOrNull { it.currency == MoneySigns.INR && (it.start in sentence || !Classifier.isOffersOwn(text, it)) } ?: first
    }

    /** The bare number of [bare] ([BARE]) in rupees, or null. */
    private fun amountOf(bare: MatchResult): Amount? {
        val minor = toMinor(bare.groupValues[2], "INR") ?: return null
        if (minor <= 0) return null
        val group = bare.groups[2]!!.range
        return Amount(minor, "INR", AmountKind.PLAIN, group.first, group.last + 1)
    }

    /**
     * The balance printed beside a payment in [currency]. Beside rupees only one in rupees is a balance: "debited from your Amazon Pay
     * balance for £1 SHOP. Updated balance Rs 500" is Rs 500.
     */
    fun balance(amounts: List<Amount>, currency: String): Long? =
        amounts.firstOrNull { it.kind == AmountKind.BALANCE && (currency != MoneySigns.INR || it.currency == currency) }?.minor

    private fun currencyCode(token: String): String = MoneySigns.currencyOf(token) ?: token.uppercase()

    /** One comma with one or two digits after it at the end, and no dot: "45,00", "12,5". */
    private val DECIMAL_COMMA = Regex("^\\d+,\\d{1,2}$")

    /**
     * [toMinor], with one difference for a currency other than rupees: a decimal comma ([DECIMAL_COMMA]) is read as
     * the decimal point ("45,00 EUR" is 4500 cents; spec-G.md b2 and b8). Every other comma groups digits, and rupees
     * read exactly as before ("Rs 12,50" is still 1,250 rupees).
     */
    fun minorOf(number: String, currency: String): Long? =
        toMinor(if (currency != MoneySigns.INR && DECIMAL_COMMA.matches(number)) number.replace(',', '.') else number, currency)

    /**
     * "1,23,456.78" in INR gives 12345678. Minor units follow ISO 4217 (JPY 0, OMR 3). Null when the number cannot
     * be read, or when it has more decimals than the currency allows and they are not zero ("Rs 4.125").
     */
    fun toMinor(number: String, currency: String): Long? {
        val cleaned = number.trimEnd(',').replace(",", "")
        if (cleaned.isEmpty()) return null
        val digits = runCatching { Currency.getInstance(currency).defaultFractionDigits }.getOrDefault(2)
            .coerceAtLeast(0)
        return runCatching { BigDecimal(cleaned).movePointRight(digits).setScale(0, java.math.RoundingMode.UNNECESSARY).longValueExact() }
            .getOrNull()
    }
}
