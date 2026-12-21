package com.expenses.app.ui.format

import com.expenses.app.data.model.Expense
import kotlin.math.abs

/**
 * Formats an amount held in paise as rupees with Indian digit grouping: 1824000 becomes "₹18,240", 12345678 becomes
 * "₹1,23,456.78". Paise are shown only when they are not zero, unless [alwaysShowPaise] is set.
 *
 * Only for the places that are rupees by rule (1.0.0, build/keep/v1.0.0/spec-G.md b2 and its build rule): groups,
 * splits, settling up, the friends' link, Family, card bills, Needs review and Import from Splitwise. Everything else
 * writes money with [formatMoney] in the currency it belongs to; BuildRulesTest keeps it so.
 */
fun formatRupees(amountMinor: Long, alwaysShowPaise: Boolean = false): String {
    val negative = amountMinor < 0
    val value = abs(amountMinor)
    val rupees = value / 100
    val paise = (value % 100).toInt()
    val sb = StringBuilder()
    if (negative) sb.append('-')
    sb.append('₹').append(groupIndian(rupees))
    if (paise != 0 || alwaysShowPaise) sb.append('.').append(paise.toString().padStart(2, '0'))
    return sb.toString()
}

/**
 * Formats an amount held in minor units of [currency] (an ISO 4217 code) as the app writes money (1.0.0,
 * build/keep/v1.0.0/spec-G.md b2): the currency's mark, the whole part grouped (Indian grouping for rupees, threes for
 * the rest), and the decimals of its scale only when they are not zero, unless [alwaysShowMinor] is set. "$6.40",
 * "$15", "JP¥4,500", "KWD 1.250", "AED 1,240". The decimal point is always "."; a minus sign goes before the mark
 * ("-$12.50"). For rupees it is [formatRupees] for every input.
 */
fun formatMoney(amountMinor: Long, currency: String, alwaysShowMinor: Boolean = false): String =
    formatMoney(amountMinor, CurrencyInfo.of(currency), alwaysShowMinor)

/** [formatMoney] for a currency already looked up. */
fun formatMoney(amountMinor: Long, currency: CurrencyInfo, alwaysShowMinor: Boolean = false): String {
    val negative = amountMinor < 0
    val value = abs(amountMinor)
    val major = value / currency.minorPerMajor
    val minor = value % currency.minorPerMajor
    val sb = StringBuilder()
    if (negative) sb.append('-')
    sb.append(currency.mark).append(group(major, currency.grouping))
    if (currency.scale > 0 && (minor != 0L || alwaysShowMinor)) {
        sb.append('.').append(minor.toString().padStart(currency.scale, '0'))
    }
    return sb.toString()
}

/** Formats a count with Indian digit grouping, the same as amounts: 1902 becomes "1,902", 123456 "1,23,456". */
fun formatCount(count: Int): String = (if (count < 0) "-" else "") + groupIndian(abs(count.toLong()))

/** The most a typed rupee amount may be, in paise: ₹1 crore (1,00,00,000), far above any payment the app sees. */
const val MAX_AMOUNT_MINOR_RUPEES: Long = 1_000_000_000L

/**
 * The most a typed amount in any other currency may be, in its minor units: 999,999,999,999 (1.0.0, spec-G.md b2). One
 * rule, no list: rupiah, dong, rial and the like fit (IDR 12,450,000 is 1,245,000,000 sen); a typo of a few extra
 * digits is still caught.
 */
const val MAX_AMOUNT_MINOR_OTHER: Long = 999_999_999_999L

/** The most a typed amount in [currency] may be, in its minor units: [MAX_AMOUNT_MINOR_RUPEES] or [MAX_AMOUNT_MINOR_OTHER]. */
fun maxAmountMinor(currency: String): Long = if (currency == Expense.INR) MAX_AMOUNT_MINOR_RUPEES else MAX_AMOUNT_MINOR_OTHER

/** [n] grouped as [grouping] says. */
internal fun group(n: Long, grouping: Grouping): String = when (grouping) {
    Grouping.INDIAN -> groupIndian(n)
    Grouping.THREES -> groupThrees(n)
}

/** Indian grouping: the last three digits, then groups of two (12,34,567). */
internal fun groupIndian(n: Long): String {
    val s = n.toString()
    if (s.length <= 3) return s
    val head = s.dropLast(3)
    val tail = s.takeLast(3)
    val groups = ArrayList<String>()
    var i = head.length
    while (i > 0) {
        groups.add(head.substring(maxOf(0, i - 2), i))
        i -= 2
    }
    return groups.reversed().joinToString(",") + "," + tail
}

/** Groups of three (1,234,567), as every currency but the rupee is written. */
internal fun groupThrees(n: Long): String = n.toString().reversed().chunked(3).joinToString(",").reversed()
