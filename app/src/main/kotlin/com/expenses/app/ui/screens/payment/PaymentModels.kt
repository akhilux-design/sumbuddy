package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.formatMoney
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The account a payment came from, as the payment screens name it ("HDFC card ••4521").
 *
 * @param name the name the person gave the account, else the bank's name, or null when neither is known.
 * @param type what kind of account it is.
 * @param last4 the last digits as printed in the SMS, or null.
 * @param upiId the person's own UPI ID for a UPI ID account, or null.
 */
@Immutable
data class PaymentAccount(
    val name: String?,
    val type: AccountType,
    val last4: String?,
    val upiId: String?,
) {
    /** Making one from a stored account. */
    companion object {
        /** The account as the payment screens show it, or null for a payment without an account. */
        fun from(account: Account?): PaymentAccount? = account?.let {
            PaymentAccount(
                name = it.displayName?.takeIf(String::isNotBlank) ?: it.bank?.let(::shortBankName),
                type = it.type,
                last4 = it.last4,
                upiId = it.upiId,
            )
        }

        /** "HDFC Bank" becomes "HDFC", as the design writes it; other names stay as they are. */
        private fun shortBankName(bank: String): String = bank.removeSuffix(BANK_SUFFIX).trim().ifEmpty { bank }

        private const val BANK_SUFFIX = " Bank"
    }
}

/**
 * When a payment was made, in the phone's time zone, with today's date so the screen can say "Today" or
 * "Yesterday".
 *
 * @param at the date and time of the payment.
 * @param today today's date.
 */
@Immutable
data class PaymentTime(val at: LocalDateTime, val today: LocalDate) {
    /** Making one from an instant. */
    companion object {
        /** [instant] in the time zone of [clock], with today's date from [clock]. */
        fun of(instant: Instant, clock: Clock): PaymentTime =
            PaymentTime(at = LocalDateTime.ofInstant(instant, clock.zone), today = LocalDate.now(clock))
    }
}

/** Digits with at most two after the point, as typed into a rupee amount field once the rupee sign and commas are gone. */
private val RupeeAmountPattern = Regex("""\d{1,10}(\.\d{0,2})?|\.\d{1,2}""")

/** What "Rs", "Rs." and the rupee sign look like before a typed rupee amount. */
private val RupeePrefixes = listOf(CurrencyInfo.RUPEE_MARK, "Rs.", "Rs")

/** One comma followed by one or two digits at the end of the text: a decimal comma ("12,50") outside rupees. */
private val DecimalComma = Regex(""",(\d{1,2})$""")

/**
 * The amount the person typed, in minor units of [currency] (paise for rupees), or null when it is empty, zero, above
 * the currency's cap ([CurrencyInfo.capMinor]), not a number, or has more decimals than the currency has (1.0.0,
 * build/keep/v1.0.0/spec-G.md b2).
 *
 * - Rupees exactly as before 1.0.0: the rupee sign, "Rs", commas and spaces are allowed, so "₹1,200.50" gives 120050.
 * - Any other currency: its mark or its code may come first ("$12.50", "USD 12.50"), commas group, and with no point
 *   anywhere, one comma followed by one or two digits at the end is the decimal point ("12,50" is 12.50 in euros).
 *   Yen take no decimals, the Kuwaiti dinar three.
 */
fun parseAmountMinor(text: String, currency: String = Expense.INR): Long? {
    val info = CurrencyInfo.of(currency)
    if (info.isRupees) {
        var cleaned = text.trim()
        RupeePrefixes.forEach { cleaned = cleaned.removePrefix(it) }
        cleaned = cleaned.replace(",", "").replace(" ", "")
        if (!RupeeAmountPattern.matches(cleaned)) return null
        val minor = BigDecimal(cleaned).multiply(BigDecimal(info.minorPerMajor)).toLong()
        return minor.takeIf { it in 1..info.capMinor }
    }
    val bare = withoutMark(text.trim(), info).filterNot { it == ' ' || it == '\u00A0' }
    val pointed = if (info.scale > 0 && '.' !in bare) {
        DecimalComma.find(bare)?.let { bare.substring(0, it.range.first) + "." + it.groupValues[1] } ?: bare
    } else {
        bare
    }
    val cleaned = pointed.replace(",", "")
    if (!otherAmountPattern(info.scale).matches(cleaned)) return null
    val minor = runCatching { BigDecimal(cleaned).multiply(BigDecimal(info.minorPerMajor)).longValueExact() }.getOrNull() ?: return null
    return minor.takeIf { it in 1..info.capMinor }
}

/** Digits, then at most [scale] after a point (none for a currency without decimals), for another currency. */
private fun otherAmountPattern(scale: Int): Regex =
    if (scale == 0) Regex("""\d{1,15}""") else Regex("""\d{1,15}(\.\d{0,$scale})?|\.\d{1,$scale}""")

/** [text] without the currency's mark or its code in front ("$12.50", "usd 12.50", "AED 1,240"). */
private fun withoutMark(text: String, info: CurrencyInfo): String {
    val mark = info.mark.trim()
    return when {
        mark.isNotEmpty() && text.startsWith(mark, ignoreCase = true) -> text.substring(mark.length)
        text.startsWith(info.code, ignoreCase = true) -> text.substring(info.code.length)
        else -> text
    }
}

/**
 * The amount in minor units of [currency] as plain text for an amount field: 120000 is "1200" and 120050 is "1200.50"
 * in rupees; 4500 is "4500" in yen; 1250 is "1.250" in Kuwaiti dinars. Decimals only when they are not zero.
 */
fun amountFieldText(amountMinor: Long, currency: String = Expense.INR): String {
    val info = CurrencyInfo.of(currency)
    val major = amountMinor / info.minorPerMajor
    val minor = amountMinor % info.minorPerMajor
    return if (minor == 0L) major.toString() else "$major.${minor.toString().padStart(info.scale, '0')}"
}

/**
 * The amount in minor units of [currency] for an amount field the app fills, grouped as the app writes money without
 * its mark (the field draws the mark before it): "1,299" for ₹1,299, "1,23,456.50" with paise, "4,500" for JP¥4,500.
 * Text that would not read back as the same amount falls back to [amountFieldText]. Used by Add expense's photo (F 168)
 * and the lending forms (E 140, E 144).
 */
fun groupedAmountFieldText(amountMinor: Long, currency: String = Expense.INR): String {
    val info = CurrencyInfo.of(currency)
    return formatMoney(amountMinor, info).removePrefix(info.mark).takeIf { parseAmountMinor(it, currency) == amountMinor }
        ?: amountFieldText(amountMinor, currency)
}

/**
 * Keeps only digits, commas and one decimal point of a typed amount, so a stray character cannot end up in it, and at
 * most [maxLength] characters (1.0.0, spec-G.md b2: [AMOUNT_TEXT_MAX] fits the longest amount allowed with 0, 2 and 3
 * decimals, commas included). Outside rupees a currency without decimals takes no point (the point and the digits after
 * it are dropped), and no more decimals than [currency] has can be typed; rupees keep what they did before 1.0.0 (the
 * extra decimals are refused on save).
 */
fun cleanAmountText(text: String, currency: String = Expense.INR, maxLength: Int = AMOUNT_TEXT_MAX): String {
    val info = CurrencyInfo.of(currency)
    val kept = text.filter { it.isDigit() || it == '.' || it == ',' }
    val point = kept.indexOf('.')
    val onePoint = if (point < 0) kept else kept.substring(0, point + 1) + kept.substring(point + 1).replace(".", "")
    val scaled = when {
        info.isRupees || point < 0 -> onePoint
        // No decimals: the point and every digit after it go, so "4,500.00" pasted in yen stays 4,500, never 450,000.
        info.scale == 0 -> onePoint.substring(0, point)
        else -> onePoint.substring(0, point + 1) + onePoint.substring(point + 1).filter { it.isDigit() }.take(info.scale)
    }
    return scaled.take(maxLength)
}

/**
 * The longest amount text kept on Add expense and the lending forms: "9,999,999,999.99", the longest amount allowed
 * (999,999,999,999 cents) with its commas; "1,00,00,000.00" in rupees, "999,999,999,999" in yen and "999,999,999.999"
 * in Kuwaiti dinars fit too.
 */
const val AMOUNT_TEXT_MAX: Int = 16

/** A rupee amount written in an SMS: "Rs 1200.00", "Rs.1,200", "INR 450" or "₹450". */
private val SmsAmountPattern = Regex("""(?:Rs\.?|INR|${Regex.escape(CurrencyInfo.RUPEE_MARK)})\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

/**
 * The first rupee amount written in an SMS the parser could not read, to fill in the amount on Needs review, or null
 * when there is none. The person still checks it before saving.
 */
fun amountInMessage(body: String): Long? =
    SmsAmountPattern.find(body)?.groupValues?.get(1)?.let { parseAmountMinor(it) }

/**
 * Whether a bank message that could not be read reports money in: it says "credited" (or "received") and never
 * "debited", "spent", "paid" or "sent". Anything else is taken as money out.
 */
fun isMoneyInMessage(body: String): Boolean {
    val text = body.lowercase()
    return MoneyInWords.any { it in text } && MoneyOutWords.none { it in text }
}

private val MoneyInWords = listOf("credited", "received")
private val MoneyOutWords = listOf("debited", "spent", "paid", "sent", "withdrawn")

/**
 * Who a payment in [category] is added for: [scope] while it is spending; Just me for a card bill payment, which counts
 * for nobody (it is not spending and never goes to the family month). Add to expenses and the Edit payment sheet hide
 * Count it in for one (as Expense detail's edit does, v0.3.3 103), so they never keep a Family they no longer show, in
 * the payment or in the "Do this every time" rule.
 */
fun countedScope(category: Category, scope: ExpenseScope): ExpenseScope =
    if (category.countsAsSpending) scope else ExpenseScope.ME
