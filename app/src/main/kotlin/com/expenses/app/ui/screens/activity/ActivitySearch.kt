package com.expenses.app.ui.screens.activity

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
 * - The SMS text is never searched: it stays on Expense detail.
 *
 * Use [parse]; a blank field gives no query, and every payment is listed.
 */
internal class ActivitySearchQuery private constructor(
    /** The words, lower case, in the order typed. */
    private val words: List<String>,
    /** The whole field read as an amount in whole rupees, or null when it is not one. */
    private val wholeAmount: Long?,
    /** The whole field, lower case, for the text match of an amount. */
    private val wholeText: String,
) {
    /**
     * True when a payment matches.
     *
     * @param texts what the payment can be found by as text: its payee, its note, its category's name (null for any
     * it does not have).
     * @param amountsPaise its amounts that a number finds, in paise: the whole payment, the person's share, the whole
     * bill of a split (null for any it does not have).
     */
    fun matches(texts: List<String?>, amountsPaise: List<Long?>): Boolean {
        val fields = texts.filterNotNull().map { it.lowercase(Locale.ROOT) }
        val rupees = amountsPaise.filterNotNull().map { it / PAISE_PER_RUPEE }
        if (wholeAmount != null) return wholeAmount in rupees || fields.any { wholeText in it }
        return words.all { word ->
            fields.any { word in it } || parseRupees(word)?.let { it in rupees } == true
        }
    }

    /** Reading the field. */
    companion object {
        private const val PAISE_PER_RUPEE = 100L

        /** What may come before the number: the rupee sign, "Rs", "Rs." or "INR". */
        private val CurrencyPrefix = Regex("^(₹|rs\\.?|inr)", RegexOption.IGNORE_CASE)

        /** Whole rupees, with paise after a point that are then ignored. */
        private val Rupees = Regex("^(\\d{1,13})(\\.\\d{0,2})?$")

        private val Spaces = Regex("\\s+")

        /** The query for [field], or null when it holds nothing but spaces. */
        fun parse(field: String): ActivitySearchQuery? {
            val text = field.trim().replace(Spaces, " ")
            if (text.isEmpty()) return null
            val lower = text.lowercase(Locale.ROOT)
            return ActivitySearchQuery(words = lower.split(' '), wholeAmount = parseRupees(lower), wholeText = lower)
        }

        /** [text] as an amount in whole rupees ("₹1,200.50" is 1200), or null when it is not an amount. */
        internal fun parseRupees(text: String): Long? {
            val bare = text.replace(",", "").replace(Spaces, "").replace(CurrencyPrefix, "")
            return Rupees.matchEntire(bare)?.groupValues?.get(1)?.toLongOrNull()
        }
    }
}
