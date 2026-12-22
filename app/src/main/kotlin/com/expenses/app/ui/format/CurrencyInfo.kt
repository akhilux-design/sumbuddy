package com.expenses.app.ui.format

import android.icu.util.Currency
import android.icu.util.ULocale
import com.expenses.app.data.model.Expense
import java.util.concurrent.ConcurrentHashMap

/** How the digits of a whole amount are grouped. */
enum class Grouping {
    /** Rupees: the last three digits, then groups of two (12,34,567). */
    INDIAN,

    /** Every other currency: groups of three (1,234,567). */
    THREES,
}

/**
 * How one currency's money looks and is typed (1.0.0, build/keep/v1.0.0/spec-G.md b2). Get one with [of]; rupees are
 * written here in full, so nothing about rupees depends on the phone's currency data, and every other currency comes
 * from Android's `android.icu` data for English (India).
 *
 * @param code the ISO 4217 code, for example "USD".
 * @param scale the digits after the point: 2 for rupees and dollars, 0 for yen, 3 for the Kuwaiti dinar.
 * @param mark what goes before the number: the sign when it holds one that is not a letter ("₹", "$", "€", "CA$",
 * "JP¥"), else the code and a no-break space ("AED "), also for the new signs no font has yet ([markOf]). Never a flag.
 * @param grouping how the whole part is grouped: Indian for rupees, threes for the rest.
 * @param capMinor the largest amount that can be typed, in minor units: [MAX_AMOUNT_MINOR_RUPEES] (₹1 crore) for
 * rupees, [MAX_AMOUNT_MINOR_OTHER] for every other currency (one rule, no list; a typo is still caught).
 * @param nameSingular the name for one, lower case after the first word as the app writes: "US dollar", "Indian rupee".
 * @param namePlural the name for many: "US dollars", "Indian rupees". TalkBack reads it for the Tag ("Activity, US
 * dollars").
 */
class CurrencyInfo private constructor(
    val code: String,
    val scale: Int,
    val mark: String,
    val grouping: Grouping,
    val capMinor: Long,
    val nameSingular: String,
    val namePlural: String,
) {
    /** True for Indian rupees. */
    val isRupees: Boolean get() = code == Expense.INR

    /** Minor units in one major unit: 100 for rupees and dollars, 1 for yen, 1000 for the Kuwaiti dinar. */
    val minorPerMajor: Long = pow10(scale)

    override fun equals(other: Any?): Boolean = other is CurrencyInfo && other.code == code

    override fun hashCode(): Int = code.hashCode()

    override fun toString(): String = "CurrencyInfo($code)"

    /** The look of every currency, cached. */
    companion object {
        /** The rupee sign. The only place in the app's code, with `Money.kt`, that writes it (BuildRulesTest). */
        const val RUPEE_MARK: String = "₹"

        /**
         * The currency signs Unicode added from version 17 (September 2025) on: the Saudi riyal, the Maldivian rufiyaa, the
         * UAE dirham, the Omani rial and the places left in their block. Android's currency data can learn them before the
         * phone's and the app's fonts do, and they would then be empty boxes.
         */
        private val SignsWithoutFonts = '\u20C1'..'\u20CF'

        /** No-break space between a code mark and the number: "AED 1,240" never breaks between them. */
        private const val NO_BREAK_SPACE = '\u00A0'

        /** English as written in India: the app's words and Android's currency names and signs. */
        private val EN_IN: ULocale by lazy { ULocale("en", "IN") }

        /** Rupees, written in full. */
        val Rupees: CurrencyInfo = CurrencyInfo(
            code = Expense.INR,
            scale = 2,
            mark = RUPEE_MARK,
            grouping = Grouping.INDIAN,
            capMinor = MAX_AMOUNT_MINOR_RUPEES,
            nameSingular = "Indian rupee",
            namePlural = "Indian rupees",
        )

        private val cache = ConcurrentHashMap<String, CurrencyInfo>().apply { put(Expense.INR, Rupees) }

        /**
         * The look of the currency [code] (an ISO 4217 code, upper or lower case). A code Android does not know (a
         * typo in a message) gets 2 decimals, its code as the mark and as its names.
         */
        fun of(code: String): CurrencyInfo {
            val key = code.trim().uppercase(java.util.Locale.ROOT)
            return cache.getOrPut(key) { load(key) }
        }

        private fun load(code: String): CurrencyInfo {
            val currency = runCatching { Currency.getInstance(code) }.getOrNull()
            val scale = currency?.defaultFractionDigits?.takeIf { it in 0..4 } ?: 2
            return CurrencyInfo(
                code = code,
                scale = scale,
                mark = markOf(code, currency?.getSymbol(EN_IN).orEmpty()),
                grouping = Grouping.THREES,
                capMinor = MAX_AMOUNT_MINOR_OTHER,
                nameSingular = currency?.name(PLURAL_ONE) ?: code,
                namePlural = currency?.name(PLURAL_OTHER) ?: code,
            )
        }

        /**
         * What goes before the number for the currency [code] when Android's sign for it is [symbol]: the sign when it holds
         * one that is not a letter, else the code and a no-break space. A sign no font has yet counts as none, so amounts
         * stay "AED 1,240" on every phone; the currency tiles draw those (`DrawnCurrencySign`; owner, 23 Dec 2026).
         */
        internal fun markOf(code: String, symbol: String): String {
            val typed = symbol.any { !it.isLetter() && !it.isWhitespace() } && symbol.none { it in SignsWithoutFonts }
            return if (typed) symbol else "$code$NO_BREAK_SPACE"
        }

        private const val PLURAL_ONE = "one"
        private const val PLURAL_OTHER = "other"

        /** The plural form [count] of the currency's long name in English (India): "US dollar", "US dollars". */
        private fun Currency.name(count: String): String? =
            runCatching { getName(EN_IN, Currency.PLURAL_LONG_NAME, count, null) }.getOrNull()
                ?.takeIf { it.isNotBlank() && it != currencyCode }

        private fun pow10(n: Int): Long {
            var v = 1L
            repeat(n) { v *= 10 }
            return v
        }
    }
}

/**
 * The currency Tag a screen shows after or under its title (1.0.0, build/keep/v1.0.0/plan-1.0.md 2.7): the code of the
 * open [currency] ("USD") while it is not rupees; null in rupees, which show no Tag and look exactly as before.
 */
fun currencyTag(currency: String): String? = currency.takeUnless { it == Expense.INR }
