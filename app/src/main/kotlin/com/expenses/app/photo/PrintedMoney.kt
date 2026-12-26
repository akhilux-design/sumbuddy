package com.expenses.app.photo

import com.expenses.parser.MoneySigns
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency

/**
 * One amount printed in a line of a photo, not yet in minor units (that needs its currency).
 *
 * @param value the number, never negative.
 * @param currency the currency its sign or code names, or null when none is printed with it.
 * @param start where the number itself starts in the line, and [end] where the amount with its signs ends.
 * @param negative true when a minus is printed right before it ("-₹50.00").
 * @param byCode true when its currency is a three-letter code of another one ("USD 12.50", "45.00 AED").
 * @param dashed true when it ends as whole rupees do ("720/-").
 * @param grouped true when its thousands are set apart ("1,250").
 * @param apart the last part of a signed amount with a space in it: "Rs. 12 720.00" is 12,720.00, or 12 things for 720.00. Null
 * without such a space.
 */
internal class PrintedMoney(
    val value: BigDecimal,
    val currency: String?,
    val start: Int,
    val end: Int,
    val negative: Boolean,
    val byCode: Boolean,
    val dashed: Boolean,
    val grouped: Boolean,
    val apart: BigDecimal? = null,
) {
    val signed: Boolean get() = currency != null

    /** A bare whole number of at most 3 digits, as the 3 in "Total  3  720.00": it may be how many things were bought. */
    val mayBeACount: Boolean get() = !signed && !negative && isShortAndWhole

    /** A whole number of at most 3 digits, with a sign or without: a price, a count, or the thousands of a number with a space in it. */
    val isShortAndWhole: Boolean get() = !dashed && value.scale() == 0 && value.precision() <= COUNT_DIGITS

    /** True when it is printed as an amount of money, not as a number of days, an id or litres: "₹50", "50/-", "1,250", "50.00". */
    val looksLikeMoney: Boolean get() = signed || dashed || grouped || value.scale() >= 2

    /** The amount in minor units of [currency] (ISO 4217's decimals), or null when it is printed with more decimals. */
    fun minorIn(currency: String): Long? = minorOf(value, currency)

    /** Reads amounts out of printed text. */
    companion object {
        private val THOUSAND = BigDecimal(1000)
        private const val GROUP_MARKS = ",'’"

        /** The most digits a number of things bought has. */
        private const val COUNT_DIGITS = 3

        /**
         * A currency token printed before a number: a sign glued to up to three capitals ("US$", "S$", "R$"), "$", "€", "£",
         * "¥", the rupee forms in any case, or three capitals (a code, or an ordinary word such as "MRP" that names none).
         */
        private const val TOKEN = "(?:[A-Z]{1,3}\\$|\\$|€|£|¥|₹|₨|(?i:rupees|inr|rs)|[A-Z]{3})"

        /**
         * A sign printed after a number, as most euro bills print it: "12,50 €", "12.50 US$", "420.00 Rs". Never one a number
         * follows, which is the next amount's: "12.00 $5.00", "2 Rs. 40".
         */
        private const val SIGN_AFTER = "(?:[A-Z]{1,3}\\$|[$€£¥₹₨]|(?i:rupees|rs)(?![\\p{L}]))(?!\\s?[.:]?\\s?\\p{N})"

        /** A number the reader put a space in, after its comma or its point: "1, 276.00", "1,24, 500.00", "276. 50". */
        private const val SPACED = "\\d{1,3}(?: ?, ?\\d{2})* ?, ?\\d{3}(?:\\. ?\\d{2})?(?!\\p{N})|\\d{2,}\\. \\d{2}(?!\\p{N})"

        /** Over a thousand as euro bills ("1.234,50", "1 234,50") and Swiss ones ("1'234.50") print it. */
        private const val GROUPED_ABROAD =
            "\\d{1,3}(?:\\.\\d{3})+,\\d{2}|\\d{1,3}(?:[ \\u00A0\\u202F]\\d{3})+,\\d{2}|\\d{1,3}(?:['’]\\d{3})+(?:\\.\\d{2})?"

        /**
         * An amount: an optional minus and token, a number, an optional code or sign after it. Never part of a longer
         * number, a word ("500g", "15s"), a date or a time, never a percentage, never after a dash that joins words.
         */
        private val AMOUNT = Regex(
            "(?<![\\p{L}\\p{N}.,+\\-−])(?<!\\p{N}[:/])([\\-−])?" +
                "(?:($TOKEN)\\s?[.:]?\\s?(?:/-\\s?)?)?([\\-−])?" +
                "(?<!\\p{N})(?<!\\p{N}[.,])($GROUPED_ABROAD|$SPACED|\\d(?:[\\d,]*\\d)?(?:\\.\\d{1,3})?)" +
                "(?:\\s?/-)?(?:\\s?($SIGN_AFTER|[A-Z]{3}(?![\\p{L}])))?" +
                "(?![\\p{N}\\p{L}])(?![.,:/\\-]\\p{N})(?!\\s?%)",
        )

        /** Three capitals: a currency code when [MoneySigns.currencyOf] knows it. */
        private val CODE = Regex("[A-Z]{3}")

        /** A token anywhere in a label: "Amount (Rs.)", "Total in USD". */
        private val LABEL_TOKEN = Regex("(?<![\\p{L}])($TOKEN)(?![\\p{L}])")

        /** Thousands grouped the Indian way ("1,23,456") or the Western way ("1,234,567"). */
        private val GROUPED = Regex("\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})*,\\d{3}")

        /** One comma with one or two digits after it and no point: a decimal comma ("45,00"; never a grouping). */
        private val DECIMAL_COMMA = Regex("\\d+,\\d{1,2}")
        private val ABROAD = Regex(GROUPED_ABROAD)
        private val NOT_DIGIT = Regex("\\D")

        /**
         * A signed amount with spaces where its commas were: "Rs. 1 250.00", "₹1,24 500.00"; without decimals only at the end of
         * its text ("₹20 100 g" is a price and a weight). A total may have the number of things there ([PrintedMoney.apart]).
         */
        private val SPACES_FOR_COMMAS = Regex(
            "(?<![\\p{L}])($TOKEN)(\\s?[.:]?\\s?)(\\d{1,3}(?:[ ,]\\d{3})+|\\d{1,2}(?:[ ,]\\d{2})*[ ,]\\d{3})(?=\\.\\d{2}(?!\\p{N})|\\s*(?:/-|$))",
        )

        /** A number of things and an amount, or one amount with a space in it: "12 720.00". */
        private val MAY_BE_TWO = Regex("\\d{1,3} ([1-9]\\d{2}(?:\\.\\d{2})?)")

        /** The amounts printed in [text], left to right. */
        fun allIn(text: String): List<PrintedMoney> = AMOUNT.findAll(withCommas(text)).mapNotNull { moneyOf(it, text) }.toList()

        /** [text], as long as before, with the commas of its signed amounts put back. */
        private fun withCommas(text: String): String = SPACES_FOR_COMMAS.replace(text) { match ->
            val (token, between, number) = match.destructured
            if (currencyOfToken(token) == null) match.value else token + between + number.replace(' ', ',')
        }

        /** The last currency the words of [label] (as printed) name, or null. */
        fun currencyNamedIn(label: String): String? =
            LABEL_TOKEN.findAll(label).mapNotNull { currencyOfToken(it.value) }.lastOrNull()

        /** The currency a printed token names: [MoneySigns.currencyOf], or "XXX" for a sign it does not read. */
        fun currencyOfToken(token: String): String? =
            MoneySigns.currencyOf(token) ?: ReceiptRules.UNKNOWN_CURRENCY.takeIf { '$' in token || '¥' in token }

        /** [value] in minor units of [currency], or null when it is printed with more decimals than those, or is too big. */
        fun minorOf(value: BigDecimal, currency: String): Long? {
            val digits = runCatching { Currency.getInstance(currency).defaultFractionDigits }.getOrDefault(2)
                .let { if (it < 0) 2 else it }
            // "45.000" is no amount of rupees or euros: some countries print thousands with a dot.
            if (value.scale() > maxOf(digits, 2)) return null
            return runCatching { value.movePointRight(digits).setScale(0, RoundingMode.UNNECESSARY).longValueExact() }.getOrNull()
        }

        private fun moneyOf(match: MatchResult, text: String): PrintedMoney? {
            val tokenBefore = match.groups[2]?.value
            val number = match.groups[4] ?: return null
            val tokenAfter = match.groups[5]?.value
            val value = decimalOf(if (ABROAD.matches(number.value)) number.value else number.value.replace(" ", "")) ?: return null
            val before = tokenBefore?.let(::currencyOfToken)
            val after = tokenAfter?.let(::currencyOfToken)
            // A code after the number that names no currency ("420.00 GST") stays in the next label.
            val end = if (tokenAfter != null && after == null) number.range.last + 1 else match.range.last + 1
            val currency = before ?: after
            val printed = if (before != null) tokenBefore else tokenAfter
            return PrintedMoney(
                value = value,
                currency = currency,
                start = number.range.first,
                end = end,
                negative = match.groups[1] != null || match.groups[3] != null,
                byCode = currency != null && currency != MoneySigns.INR && printed != null && CODE.matches(printed),
                dashed = match.value.substring(number.range.last + 1 - match.range.first).trimStart().startsWith("/-"),
                grouped = value >= THOUSAND && number.value.any { it in GROUP_MARKS },
                apart = MAY_BE_TWO.matchEntire(text.substring(number.range))?.let { BigDecimal(it.groupValues[1]) },
            )
        }

        /** The number as printed, or null when its commas are not a grouping or it looks like an id or a phone number. */
        private fun decimalOf(number: String): BigDecimal? {
            val whole: String
            val fraction: String?
            when {
                ABROAD.matches(number) -> {
                    val decimals = number.length > 3 && !number[number.length - 3].isDigit()
                    whole = NOT_DIGIT.replace(if (decimals) number.dropLast(3) else number, "")
                    fraction = if (decimals) number.takeLast(2) else null
                }
                '.' in number -> {
                    whole = number.substringBefore('.')
                    fraction = number.substringAfter('.')
                }
                DECIMAL_COMMA.matches(number) -> {
                    whole = number.substringBefore(',')
                    fraction = number.substringAfter(',')
                }
                else -> {
                    whole = number
                    fraction = null
                }
            }
            if (',' in whole && !GROUPED.matches(whole)) return null
            val digits = whole.replace(",", "")
            if (digits.length > 1 && digits.startsWith('0')) return null // "0482": a bill number
            if (fraction == null && digits.length >= 10) return null // a phone number or an id
            return runCatching { BigDecimal(if (fraction == null) digits else "$digits.$fraction") }.getOrNull()
        }
    }
}
