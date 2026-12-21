package com.expenses.app.ui.screens.activity

import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.CurrencyInfo
import java.util.Locale

/**
 * What the person typed in Activity's Search field (v0.3.3 suggestion 2, 72 to 75), ready to match payments against.
 * A payment matches by its payee, its note, its category's name or its amount.
 *
 * - Words are matched without regard to case, each anywhere in the payee, the note or the category ("swig" finds
 *   Swiggy). With more than one word, every word must be found ("swiggy 450" finds the ₹450 Swiggy payments).
 * - A number matches an amount in whole rupees: the whole payment, the person's share, or the whole bill of a split
 *   (75: "450" finds a ₹450 split whose share is ₹150). "₹", "Rs", commas and spaces are ignored, and so are paise
 *   on both sides: "1,200", "₹1200" and "1200.50" all find a ₹1,200.75 payment. A number is also looked for as text
 *   (a note "Room 302").
 * - 1.0.0 (build/keep/v1.0.0/spec-G.md b2): in another currency the number is in its whole units, with its mark or
 *   code before it allowed ("$54", "usd 54"), and a decimal comma after it ("54,10"); each payment's amounts are
 *   compared in its own currency's whole units (a yen payment has no decimals to drop).
 * - The SMS text is never searched: it stays on Expense detail.
 *
 * Use [parse]; a blank field gives no query, and every payment is listed.
 */
internal class ActivitySearchQuery private constructor(
    /** The words, lower case, in the order typed. */
    private val words: List<String>,
    /** The whole field read as an amount in whole units, or null when it is not one. */
    private val wholeAmount: Long?,
    /** The whole field, lower case, for the text match of an amount. */
    private val wholeText: String,
    /** The open currency, whose mark and code may come before a number. */
    private val currency: CurrencyInfo,
) {
    /**
     * True when a payment matches.
     *
     * @param texts what the payment can be found by as text: its payee, its note, its category's name (null for any
     * it does not have).
     * @param amountsPaise its amounts that a number finds, in minor units of [currency]: the whole payment, the person's
     * share, the whole bill of a split (null for any it does not have).
     * @param currency the payment's own currency (1.0.0); rupees when not given.
     */
    fun matches(texts: List<String?>, amountsPaise: List<Long?>, currency: String = Expense.INR): Boolean {
        val fields = texts.filterNotNull().map { it.lowercase(Locale.ROOT) }
        val perUnit = CurrencyInfo.of(currency).minorPerMajor
        val wholes = amountsPaise.filterNotNull().map { it / perUnit }
        if (wholeAmount != null) return wholeAmount in wholes || fields.any { wholeText in it }
        return words.all { word ->
            fields.any { word in it } || parseWhole(word, this.currency)?.let { it in wholes } == true
        }
    }

    /** Reading the field. */
    companion object {
        /** What may come before a rupee number: the rupee sign, "Rs", "Rs." or "INR". */
        private val RupeePrefix = Regex("^(${Regex.escape(CurrencyInfo.RUPEE_MARK)}|rs\\.?|inr)", RegexOption.IGNORE_CASE)

        /** Whole units, with decimals after a point that are then ignored. */
        private val Whole = Regex("^(\\d{1,13})(\\.\\d{0,3})?$")

        /** Whole rupees, with paise after a point that are then ignored. */
        private val Rupees = Regex("^(\\d{1,13})(\\.\\d{0,2})?$")

        /** A decimal comma at the end, outside rupees ("54,10"). */
        private val DecimalComma = Regex(",(\\d{1,2})$")

        private val Spaces = Regex("\\s+")

        /** The query for [field] while [currency] is open (rupees when not given), or null when it holds only spaces. */
        fun parse(field: String, currency: String = Expense.INR): ActivitySearchQuery? {
            val text = field.trim().replace(Spaces, " ")
            if (text.isEmpty()) return null
            val lower = text.lowercase(Locale.ROOT)
            val info = CurrencyInfo.of(currency)
            return ActivitySearchQuery(words = lower.split(' '), wholeAmount = parseWhole(lower, info), wholeText = lower, currency = info)
        }

        /** [text] as an amount in whole rupees ("₹1,200.50" is 1200), or null when it is not an amount. */
        internal fun parseRupees(text: String): Long? {
            val bare = text.replace(",", "").replace(Spaces, "").replace(RupeePrefix, "")
            return Rupees.matchEntire(bare)?.groupValues?.get(1)?.toLongOrNull()
        }

        /**
         * [text] as an amount in whole units of [currency], or null when it is not an amount: rupees as [parseRupees];
         * another currency with its mark or code allowed before it ("$1,200.50" is 1200) and a decimal comma at the end.
         */
        internal fun parseWhole(text: String, currency: CurrencyInfo): Long? {
            if (currency.isRupees) return parseRupees(text)
            var bare = text.replace(Spaces, "").replace("\u00A0", "")
            val mark = currency.mark.trim().lowercase(Locale.ROOT)
            val code = currency.code.lowercase(Locale.ROOT)
            bare = when {
                mark.isNotEmpty() && bare.startsWith(mark) -> bare.removePrefix(mark)
                bare.startsWith(code) -> bare.removePrefix(code)
                else -> bare
            }
            if ('.' !in bare) DecimalComma.find(bare)?.let { bare = bare.substring(0, it.range.first) + "." + it.groupValues[1] }
            return Whole.matchEntire(bare.replace(",", ""))?.groupValues?.get(1)?.toLongOrNull()
        }
    }
}
