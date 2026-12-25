package com.expenses.app.photo

import androidx.annotation.StringRes
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.parser.MoneySigns
import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Currency
import kotlin.math.max
import kotlin.math.min

/** What "What was it for?" gets from a photo (`spec-F.md` b8). */
sealed interface PhotoWhatFor {
    /** Words read from the photo: a bill's shop or a pack's biggest words, cleaned, in Title Case. Never logged. */
    class Read(val text: String) : PhotoWhatFor {
        override fun equals(other: Any?): Boolean = other is Read && other.text == text

        override fun hashCode(): Int = text.hashCode()

        override fun toString(): String = "Read(${text.length} characters)"
    }

    /** One of the app's own words (`strings_photo.xml`): "Petrol", "Movie ticket", or an allow-listed label's "Coffee". */
    data class Word(@StringRes val word: Int) : PhotoWhatFor
}

/**
 * What a photo may fill in Add expense (`spec-F.md` b7, b8). Every value may be missing; the form fills only fields that
 * are empty or still hold an earlier photo's values. Kept in memory as typed values are; [toString] shows no text.
 *
 * @param amountMinor the amount in minor units of [billCurrency], or of the form's currency when the bill names none;
 * null when no amount was read, or it was 0 or above the form's maximum.
 * @param printedPrice true when the amount is a printed price (MRP, a tag), not a bill's total: the form says so.
 * @param billCurrency the currency the bill names (ISO 4217, "INR", "USD"; [ReceiptRules.UNKNOWN_CURRENCY] for a sign
 * the app does not read, such as "¥"), or null when it names none. The form fills the amount only when this is null or
 * its own currency ([amountIn]).
 * @param shopName the name read from the photo's text (a bill's shop, a pack's biggest words), for the category.
 * @param whatFor what "What was it for?" gets.
 * @param category the category, Other when nothing answered. Never Card bill.
 * @param date the bill's date, only within the last 31 days and never in the future.
 */
data class PhotoRead(
    val amountMinor: Long? = null,
    val printedPrice: Boolean = false,
    val billCurrency: String? = null,
    val shopName: String? = null,
    val whatFor: PhotoWhatFor? = null,
    val category: CategoryChoice = CategoryChoice(Category.OTHER),
    val date: LocalDate? = null,
) {
    /**
     * True when the photo gave nothing to fill: no amount, nothing for "What was it for?" and no category but Other
     * ("Could not read this photo", F 170). A date alone is not enough.
     */
    val foundNothing: Boolean
        get() = amountMinor == null && whatFor == null && category == CategoryChoice(Category.OTHER)

    /** True when the bill names a currency other than [currency]: the amount is left for the person (b8, F 173). */
    fun isInAnotherCurrency(currency: String): Boolean = billCurrency != null && billCurrency != currency

    /** The amount the form may fill when it is in [currency]: null when none was read or the bill is in another one. */
    fun amountIn(currency: String): Long? = amountMinor?.takeUnless { isInAnotherCurrency(currency) }

    override fun toString(): String =
        "PhotoRead(amount=${amountMinor != null}, printedPrice=$printedPrice, billCurrency=$billCurrency, " +
            "shopName=${shopName != null}, whatFor=$whatFor, category=$category, date=${date != null})"
}

/**
 * The reading rules of `spec-F.md` b8 (from `photo-read-ai.md` 7.3 to 7.5 with the Reviewer's changes): from the lines
 * and labels a [PhotoReader] found to the values of a [PhotoRead]. Pure Kotlin, no Android; tested with made-up text only.
 *
 * - **Amount of a bill:** the number on, or right of, the first total line in the order of trust of [BILL_KEYS]; lines
 *   about tax, discounts, savings, round off, change, quantities and the like are left out ([BILL_IGNORED]), and so are the
 *   money given and an old balance while the bill has another total ([OTHER_SUMS]; W14 review, BW14-9). Several of
 *   the same trust: the largest that is not below a "Tendered" or "Cash" line. How many things were bought, printed
 *   before what they cost ("Total  3  720.00", "Total 3 items  420.00"), is not the total, and neither is the tax after it
 *   ("Total  450  22.50"). A fuel slip also trusts "Amount" and "Sale", never "Rate" or "Volume".
 * - **Amount of a pack, tag or strip** (no total line at all): "MRP", then any amount with a money sign, but never the
 *   cash given or the change below it; marked [PhotoRead.printedPrice].
 * - **Numbers:** "₹1,234.50", "Rs.1,234/-", "1234.00", "12,50 €", Indian grouping "1,23,456", paise kept. Never a date,
 *   a time, a phone number, a GSTIN, a bill, invoice or batch number. Not filled when 0 or above the form's maximum.
 * - **Currency:** read through the parser's [MoneySigns.currencyOf], so a bill, an SMS and a notification name a
 *   currency the same way.
 * - **What was it for?**, **category** and **date**: see [read].
 */
object ReceiptRules {
    /** The most the form takes: ₹1 crore in paise, as Add expense's own limit. */
    const val MAX_AMOUNT_MINOR: Long = 1_000_000_000L

    /** ISO 4217's "no currency": a bill with a money sign the app does not read ("¥", "R$"). */
    const val UNKNOWN_CURRENCY: String = "XXX"

    /** A bill's date fills the form only this many days back, at most. */
    const val DATE_DAYS: Long = 31L

    /** The longest "What was it for?" a photo fills. */
    const val NAME_LIMIT: Int = 40

    private val TOTAL: List<String> = listOf("total")

    /** What is left after the discount, or, on some bills abroad, before the tax: then a larger total stands below it. */
    private const val NET_TOTAL = "net total"

    /** A total before the discount. */
    private const val GROSS_TOTAL = "gross total"

    /** The total lines, most trusted first; the words of one entry are the same trust. */
    private val BILL_KEYS: List<List<String>> = listOf(
        listOf("grand total"),
        listOf("net amount", "net amt", NET_TOTAL),
        listOf("net payable"),
        listOf("amount payable", "amt payable", "payable amount"),
        listOf("total amount", "total amt"),
        listOf("bill amount", "bill amt", "bill total", "final total"),
        listOf("to pay"),
        TOTAL,
        listOf(GROSS_TOTAL),
    )

    /** Every word of a total line: such a line is never a shop's name. */
    private val TOTAL_WORDS: List<String> = BILL_KEYS.flatten() + listOf("sub total", "subtotal")

    /** What a fuel slip's amount line says, less trusted than every total. */
    private val FUEL_KEYS: List<String> = listOf("amount", "amt", "sale")

    /** Words that keep a line's number from being the bill's amount. */
    private val BILL_IGNORED: List<String> = listOf(
        "gst", "cgst", "sgst", "igst", "utgst", "cess", "tax", "taxes", "vat", "discount", "disc", "savings", "saving",
        "saved", "you save", "round off", "roundoff", "rounding", "change", "tendered", "qty", "quantity", "item s",
        "items", "nos", "pcs", "sub total", "mrp", "points", "point", "pts", "reward", "rewards", "weight", "wt",
    )

    /**
     * Sums beside the bill's: the money given ("Total Paid 500.00" above "Return 50.00") and what was owed before ("Total
     * Outstanding Balance"). Such a line is the total only when the bill has no other.
     */
    private val OTHER_SUMS: List<String> =
        listOf("paid", "received", "payment", "outstanding", "balance", "previous", "due from")

    /** "Balance to pay" after an advance is what this bill asks for. */
    private val BALANCE_TO_PAY = Regex("\\bbalance\\b(?=\\s+(?:amount\\s+|amt\\s+)?(?:to pay|payable)\\b)")

    /** What a number of things bought is followed by: "3 items", "3 Item(s)", "12 pcs". */
    private const val THINGS = "items?(?: s)?|qty|quantity|nos|pcs|pieces?|units?|pkts?|packets?|products?|articles?"
    private val THINGS_FIRST = Regex("^(?:$THINGS)\\b\\s*")

    /** The same, or loyalty points: the number before is no money when the line has no other after it. */
    private val COUNTED_FIRST = Regex("^(?:$THINGS|points?|pts)\\b\\s*")

    /** On a fuel slip, also: the price of a litre and how many litres. */
    private val FUEL_IGNORED: List<String> = listOf("rate", "volume", "vol", "density", "price")

    /** A printed price on a pack, tag or medicine strip. */
    private val PRICE_KEYS: List<String> = listOf("mrp", "m r p", "maximum retail price", "max retail price", "retail price")

    /** Words that keep a pack's number from being its price (a unit price, a batch). */
    private val PRICE_IGNORED: List<String> = listOf("unit", "per", "batch", "mfg", "mfd", "exp", "lic")

    /** "Inclusive of all taxes" names a tax but is not a tax line. */
    private val INCLUSIVE = Regex("\\b(?:incl|inclusive|including|inc)\\b(?:\\s+of)?(?:\\s+all)?\\s+(?:gst|tax|taxes|vat)\\b")

    /** Lines whose numbers are never money: ids, phone numbers, licences, batches. */
    private val ID_LINE = Regex(
        "\\b(?:gstin|gst no|gst in|fssai|cin|pan|tin|batch|b no|mfg|mfd|lic|licence|license|d l no|txn|transaction id|" +
            "ref no|rrn|upi ref|tid|mid|terminal|approval|auth code|card no|a c no|account no|ph|phone|tel|mob|mobile|" +
            "contact|call|whatsapp|customer care|helpline)\\b|" +
            // "Bill 4821" is a bill's number; "Total Bill 612.40" is its total.
            "(?<!(?:total|net|grand) )\\b(?:bill|invoice|inv|receipt|order|token|kot|table|voucher|serial|sr)\\s+" +
            "(?:no\\s+|number\\s+|id\\s+)?\\d",
    )

    /**
     * A "Tendered" or "Cash" line: numbers below it are cash given and change, not the bill. "Cash" alone, or the cash
     * given ("Cash Paid", "Cash Received 500"); never "Cash Memo", "Cash Discount", "Cash Counter 2" or "Cash/Card".
     */
    private val TENDER_LINE = Regex(
        "\\btendered\\b|^cash(?:\\s+(?:tender|paid|received|recd|rcvd|given|amount|amt))?(?:\\s+(?:rs|inr|rupees))?(?:\\s+\\d|$)",
    )

    /** The same on a bill in another language ("Gegeben 20,00 €", "Contanti", "Espèces"), whose total line has no key here. */
    private val CASH_GIVEN_ABROAD = Regex("^(?:bar )?(?:gegeben|contanti|esp[eè]ces|efectivo|entregado)\\b")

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

    /**
     * An amount: an optional token, a number, an optional code or sign after it. Never part of a longer number, a word
     * ("500g", "15s"), a date or a time, never a percentage, never after a minus.
     */
    private val AMOUNT = Regex(
        "(?<![\\p{L}\\p{N}.,+\\-−])(?<!\\p{N}[:/])" +
            "(?:($TOKEN)\\s?[.:]?\\s?(?:/-\\s?)?)?" +
            "(?<!\\p{N})(?<!\\p{N}[.,])(\\d(?:[\\d,]*\\d)?(?:\\.\\d{1,3})?)" +
            "(?:\\s?/-)?(?:\\s?($SIGN_AFTER|[A-Z]{3}(?![\\p{L}])))?" +
            "(?![\\p{N}\\p{L}])(?![.,:/\\-]\\p{N})(?!\\s?%)",
    )

    /** "US$", "S$": the letters are the sign's, not a word of the label. */
    private val LETTERS_DOLLAR = Regex("(?<![\\p{L}])[A-Z]{1,3}\\$")

    /** Three capitals: a currency code when [MoneySigns.currencyOf] knows it. */
    private val CODE = Regex("[A-Z]{3}")

    /** A token anywhere in a label: "Amount (Rs.)", "Total in USD". */
    private val LABEL_TOKEN = Regex("(?<![\\p{L}])($TOKEN)(?![\\p{L}])")

    /** Thousands grouped the Indian way ("1,23,456") or the Western way ("1,234,567"). */
    private val GROUPED = Regex("\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})*,\\d{3}")

    /** One comma with one or two digits after it and no point: a decimal comma ("45,00"; never a grouping). */
    private val DECIMAL_COMMA = Regex("\\d+,\\d{1,2}")

    private val NUMERIC_DATE = Regex("(?<![\\p{N}.,/\\-])(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4}|\\d{2})(?![\\p{N}])")
    private val ISO_DATE = Regex("(?<![\\p{N}.,/\\-])(\\d{4})-(\\d{2})-(\\d{2})(?![\\p{N}])")
    private val NAMED_DATE = Regex(
        "(?<![\\p{N}])(\\d{1,2})(?:st|nd|rd|th)?[\\s\\-./,]*" +
            "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?[\\s\\-./,']*(\\d{4}|\\d{2})(?![\\p{N}])",
        RegexOption.IGNORE_CASE,
    )
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** Dates that are not the day of buying: a pack's dates, a bill's due date. */
    private val OTHER_DATE_LINE = Regex(
        "\\b(?:due|valid|validity|expiry|exp|best before|use by|use before|mfg|mfd|pkd|packed|manufactured|batch|" +
            "next|renewal)\\b",
    )

    private val FUEL = Regex("\\b(?:petrol|diesel|hsd|cng|nozzle)\\b")
    private val MOTOR_SPIRIT = Regex("\\bms\\b")
    private val LITRES = Regex("\\b(?:litre|litres|liter|liters|ltr|ltrs)\\b")
    private val PETROL = Regex("\\b(?:petrol|speed|power|xtra premium)\\b")
    private val DIESEL = Regex("\\b(?:diesel|hsd)\\b")
    private val CINEMA = Regex("\\b(?:cinema|cinemas|pvr|inox|cinepolis|movie|movies|film)\\b")
    private val SCREENING = Regex("\\b(?:seat|seats|screen|audi|show|showtime)\\b")

    /** Headings that are not a shop's name. */
    private val TITLE = Regex(
        "^(?:(?:tax|retail|gst|sales|cash|credit|payment|duplicate|original)\\s+)*" +
            "(?:invoice|bill|receipt|memo|estimate|quotation)(?:\\s+(?:cum\\s+)?bill\\s+of\\s+supply)?(?:\\s+copy)?$|" +
            "^bill of supply$|^(?:customer|merchant|duplicate|original)\\s+copy$|^(?:welcome|thank you|thanks|kot|order|token)\\b.*",
    )
    private val ADDRESS = Regex(
        "\\b(?:road|rd|street|marg|nagar|colony|sector|floor|flr|near|opp|opposite|layout|cross|phase|block|plot|bldg|" +
            "building|lane|chowk|highway|dist|district|pin|pincode)\\b",
    )
    private val PIN_CODE = Regex("(?<!\\d)\\d{3}\\s?\\d{3}(?!\\d)")
    private val PACK_WORDS = Regex(
        "\\b(?:incl|inclusive|including|taxes|net|wt|weight|qty|quantity|mfg|mfd|manufactured|marketed|packed|pkd|exp|" +
            "expiry|best|before|use|batch|lic|fssai|customer|care|helpline|email|www|http|https|com|contains|ingredients|" +
            "store|storage|keep|mrp|price|retail|unit|per|veg|nutrition|nutritional|information|energy|kcal|protein|" +
            "carbohydrate|fat|sodium|size|colour|color|style|article|code|ean|made|country|origin|imported|importer)\\b",
    )

    private val WELCOME = Regex("(?i)^\\s*welcome\\s+to\\s+")
    private val GSTIN_TAIL = Regex("(?i)\\b(?:gstin|gst\\s*no|gst\\s*in)\\b.*$")
    private val PHONE = Regex("(?i)(?:\\b(?:ph|phone|tel|mob|mobile|contact|call)\\b\\.?\\s*:?\\s*)?\\+?\\d[\\d\\s\\-]{8,}\\d")
    private val COMPANY = Regex("(?i)\\b(?:pvt\\.?\\s*ltd\\.?|private\\s+limited|p\\.?\\s*ltd\\.?|ltd\\.?|limited|llp|inc\\.?)(?![\\p{L}])")
    private val BRACKETS = Regex("\\([^)]*\\)?|\\[[^]]*]?")
    private val BRANCH = Regex(
        "(?i)#\\s*\\w*\\d\\w*|\\b(?:store|branch|br|outlet|shop|unit)\\b\\.?\\s*(?:no\\.?|code|id)?\\s*[:#\\-]?\\s*\\w*\\d\\w*",
    )
    private val SPACES = Regex("\\s+")
    private val EDGES = Regex("^[\\s.,:;|*_\\-–—'\"]+|[\\s.,:;|*_\\-–—'\"]+$")
    private val SMALL_WORDS = setOf("of", "and", "the", "for", "in", "at", "by", "on")
    private const val VOWELS = "aeiouy"

    /** The most digits a number of things bought has. */
    private const val COUNT_DIGITS = 3

    /**
     * Reads [text] into the values a photo may fill (b8).
     *
     * - **What was it for?** A bill: its shop's name, the largest of its first three lines that are mostly letters
     *   (headings such as "Tax Invoice" and addresses skipped), cleaned of "Pvt Ltd", "LLP", GSTIN, addresses, phone
     *   numbers and branch codes, in Title Case, at most [NAME_LIMIT] characters. A fuel slip says "Petrol" or "Diesel", a
     *   cinema ticket "Movie ticket". A pack, tag or strip: its biggest line that is a word, not a number. No useful
     *   text: an allow-listed label ([PhotoLabels]).
     * - **Category**, the first that answers: (1) the person's own choice for the name read ([ownChoice]); (2)
     *   [CategoryGuesser] on that name only; (3) the words of the whole photo ([PhotoWords]); (4) the labels
     *   ([PhotoLabels]); (5) Other. Never Card bill. A category of the person's own comes only from (1).
     * - **Date:** read day first ("15/11/26", "15-11-2026", "15.11.26", "15 Nov 2026", "15-Nov-26", and "2026-11-15");
     *   the first in the last [DATE_DAYS] days, never in the future. A pack's dates and a due date are not read.
     *
     * @param today the form's today, in India time.
     * @param formCurrency the form's currency: the amount of a bill that names none is in it.
     * @param maxMinor the form's largest amount, in minor units.
     * @param ownChoice the person's own category for a name ("Do this every time"; Add expense passes
     * `ExpenseRepository.guessChoice`), or null. Other and Card bill count as no answer.
     */
    suspend fun read(
        text: PhotoText,
        today: LocalDate,
        formCurrency: String = MoneySigns.INR,
        maxMinor: Long = MAX_AMOUNT_MINOR,
        ownChoice: suspend (name: String) -> CategoryChoice? = { null },
    ): PhotoRead {
        val lines = text.lines.filter { it.text.isNotBlank() }.sortedWith(compareBy<PhotoLine> { it.top }.thenBy { it.left })
        val infos = lines.mapIndexed { index, line -> LineInfo.of(index, line) }
        val allText = PhotoWords.normalised(lines.joinToString("\n") { it.text })
        val fuel = FUEL.containsMatchIn(allText) || (MOTOR_SPIRIT.containsMatchIn(allText) && LITRES.containsMatchIn(allText))
        val movie = CINEMA.containsMatchIn(allText) && SCREENING.containsMatchIn(allText)

        val bill = billAmount(infos, fuel)
        val pack = if (bill.totalLineExists) null else packAmount(infos)
        val chosen = bill.amount ?: pack
        val billWide = billWideCurrency(infos)
        val billCurrency = chosen?.currency ?: billWide
        val amountMinor = chosen?.let { minorOf(it.value, billCurrency ?: formCurrency) }?.takeIf { it in 1..maxMinor }

        val isBill = bill.totalLineExists || fuel || movie
        val name = if (isBill) shopName(infos) else packName(infos)
        val whatFor: PhotoWhatFor? = slipWord(allText, fuel, movie)?.let { PhotoWhatFor.Word(it) }
            ?: name?.let { PhotoWhatFor.Read(it) }
            ?: PhotoLabels.wordOf(text.labels)?.let { PhotoWhatFor.Word(it) }

        return PhotoRead(
            amountMinor = amountMinor,
            printedPrice = amountMinor != null && bill.amount == null,
            billCurrency = billCurrency,
            shopName = name,
            whatFor = whatFor,
            category = categoryOf(name, lines.map { it.text }, text.labels, ownChoice),
            date = dateOf(infos, today),
        )
    }

    // ---- Amount ----

    /**
     * One amount printed in a line, not yet in minor units (that needs its currency).
     *
     * @param signed true when a money sign or code is printed with it.
     * @param byCode true when that is a three-letter code of another currency ("USD 12.50", "45.00 AED").
     * @param dashed true when it ends as whole rupees do ("720/-").
     */
    private class Money(
        val value: BigDecimal,
        val currency: String?,
        val numberStart: Int,
        val end: Int,
        val signed: Boolean,
        val byCode: Boolean,
        val dashed: Boolean,
    ) {
        /** A bare whole number of at most 3 digits, as the 3 in "Total  3  720.00": it may be how many things were bought. */
        val mayBeACount: Boolean get() = !signed && !dashed && value.scale() == 0 && value.precision() <= COUNT_DIGITS
    }

    /**
     * A line, its amounts, for each amount the words before it (the label it belongs to), and the words after the last.
     *
     * How many things were bought is not what they cost (W14 review, BW14a-10). In "Total 3 items" the 3 is no amount, and
     * the line is a total's with its number still to come. In "Total 3 items 420.00" both numbers have the label "total",
     * as in "Total  3  420.00"; [billAmount] takes the largest. The same goes for "Total 450 Items 3".
     */
    private class LineInfo(
        val index: Int,
        val line: PhotoLine,
        val normalised: String,
        val amounts: List<Money>,
        val labels: List<String>,
        val rest: String,
        val isId: Boolean,
    ) {
        companion object {
            fun of(index: Int, line: PhotoLine): LineInfo {
                val text = line.text
                val amounts = AMOUNT.findAll(text).mapNotNull(::moneyOf).toMutableList()
                val labels = mutableListOf<String>()
                var previous: Money? = null
                for (money in amounts) {
                    var own = labelOf(text, previous, money.numberStart)
                    if (previous?.mayBeACount == true) own = THINGS_FIRST.replace(own, "")
                    // A label with no words is the next column of the label before ("Total  3  420.00", "Total 2 Rs. 40").
                    labels += if (hasWords(own) || labels.isEmpty()) own else labels.last()
                    previous = money
                }
                var rest = labelOf(text, previous, text.length)
                if (previous?.mayBeACount == true && COUNTED_FIRST.containsMatchIn(rest)) {
                    val label = labels.removeAt(labels.lastIndex)
                    amounts.removeAt(amounts.lastIndex)
                    rest = COUNTED_FIRST.replace(rest, "")
                    // The label's number is still to come, unless the line has it already ("Total 420.00  3 items").
                    if (labels.lastOrNull() != label) rest = "$label $rest".trim()
                }
                val normalised = PhotoWords.normalised(text)
                val isId = ID_LINE.containsMatchIn(normalised) || text.contains("+91")
                return LineInfo(index, line, normalised, amounts, labels, rest, isId)
            }

            /** The words of [text] between [previous] and [end], without the letters of a sign ("US$"). */
            private fun labelOf(text: String, previous: Money?, end: Int): String =
                PhotoWords.normalised(LETTERS_DOLLAR.replace(text.substring((previous?.end ?: 0).coerceAtMost(end), end), " "))
        }
    }

    private fun moneyOf(match: MatchResult): Money? {
        val tokenBefore = match.groups[1]?.value
        val number = match.groups[2] ?: return null
        val tokenAfter = match.groups[3]?.value
        val value = decimalOf(number.value) ?: return null
        val before = tokenBefore?.let(::currencyOfToken)
        val after = tokenAfter?.let(::currencyOfToken)
        // A code after the number that names no currency ("420.00 GST") stays in the next label.
        val end = if (tokenAfter != null && after == null) number.range.last + 1 else match.range.last + 1
        val currency = before ?: after
        val printed = if (before != null) tokenBefore else tokenAfter
        val byCode = currency != null && currency != MoneySigns.INR && printed != null && CODE.matches(printed)
        val dashed = match.value.substring(number.range.last + 1 - match.range.first).trimStart().startsWith("/-")
        return Money(value, currency, number.range.first, end, signed = currency != null, byCode = byCode, dashed = dashed)
    }

    /** The currency a printed token names: [MoneySigns.currencyOf], or [UNKNOWN_CURRENCY] for a sign it does not read. */
    private fun currencyOfToken(token: String): String? =
        MoneySigns.currencyOf(token) ?: UNKNOWN_CURRENCY.takeIf { '$' in token || '¥' in token }

    /** The number as printed, or null when its commas are not a grouping or it looks like an id or a phone number. */
    private fun decimalOf(number: String): BigDecimal? {
        val whole: String
        val fraction: String?
        when {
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

    /** [value] in minor units of [currency] (ISO 4217's decimals), or null when it has more decimals than those. */
    private fun minorOf(value: BigDecimal, currency: String): Long? {
        val digits = runCatching { Currency.getInstance(currency).defaultFractionDigits }.getOrDefault(2)
            .let { if (it < 0) 2 else it }
        return runCatching { value.movePointRight(digits).setScale(0, java.math.RoundingMode.UNNECESSARY).longValueExact() }
            .getOrNull()
    }

    /** An amount found for a total, with where it is and its currency: the one printed with it or named by its label. */
    private class Candidate(val line: Int, val money: Money, val currency: String?) {
        val value: BigDecimal get() = money.value
    }

    private class BillAmount(val amount: Candidate?, val totalLineExists: Boolean)

    /** The bill's amount by the order of trust, and whether any total line exists at all (if not, a pack's price is read). */
    private fun billAmount(infos: List<LineInfo>, fuel: Boolean): BillAmount {
        val levels = if (fuel) BILL_KEYS + listOf(FUEL_KEYS) else BILL_KEYS
        val ignored = if (fuel) BILL_IGNORED + FUEL_IGNORED else BILL_IGNORED
        val tender = cashLine(infos, TENDER_LINE)?.index
        var totalLineExists = false
        for (left in listOf(ignored + OTHER_SUMS, ignored)) for (keys in levels) {
            var found = totals(infos, keys, if (keys === TOTAL) left + GROSS_TOTAL else left)
            if (NET_TOTAL in keys) found = found.filterNot { net -> isBeforeTax(net, infos, left) }
            if (found.isEmpty()) continue
            totalLineExists = true
            // Of several of the same trust, none after the cash given (b8); one alone is the total wherever it is.
            val usable = if (found.size > 1) found.filter { tender == null || it.line <= tender } else found
            usable.maxByOrNull { it.value }?.let { return BillAmount(it, totalLineExists = true) }
        }
        return BillAmount(null, totalLineExists || infos.any { info -> !info.isId && hasKey(info.rest, levels.flatten(), ignored) })
    }

    /** Whether [net] is a "Net Total" that a larger "Total" follows ("Net Total 10.00", "VAT 2.00", "Total 12.00"). */
    private fun isBeforeTax(net: Candidate, infos: List<LineInfo>, ignored: List<String>): Boolean =
        mentions(infos[net.line].normalised, listOf(NET_TOTAL)) &&
            totals(infos, TOTAL, ignored + listOf(NET_TOTAL, GROSS_TOTAL)).any { it.line > net.line && it.value > net.value }

    /** The first line that [words] say is cash given, with its amount on it or right of it, or null. */
    private fun cashLine(infos: List<LineInfo>, vararg words: Regex): LineInfo? = infos.firstOrNull { info ->
        words.any { it.containsMatchIn(info.normalised) } &&
            (info.amounts.isNotEmpty() || columnsRightOf(infos, info).firstOrNull()?.amounts?.isNotEmpty() == true)
    }

    /**
     * A pack's printed price: an "MRP" amount, else any amount with a money sign; the largest. A bill whose total line has
     * no key comes here too ("Summe 12,50 €"): the cash given, and the change below it, are no price (W14 review, BW14a-9).
     */
    private fun packAmount(infos: List<LineInfo>): Candidate? {
        val priced = prices(infos)
        if (priced.isNotEmpty()) return priced.maxBy { it.value }
        val cash = cashLine(infos, TENDER_LINE, CASH_GIVEN_ABROAD)
        val row = cash?.let { columnsRightOf(infos, it) }.orEmpty()
        return infos.filterNot { it.isId || (cash != null && it.index >= cash.index) || it in row }
            .flatMap { info ->
                info.amounts.indices.filter { info.amounts[it].signed && !mentions(info.labels[it], PRICE_IGNORED) }
                    .map { Candidate(info.index, info.amounts[it], info.amounts[it].currency) }
            }
            .maxByOrNull { it.value }
    }

    /** A pack's "MRP" amounts: on the key's line, or the first of the nearest line to its right when it has none after it. */
    private fun prices(infos: List<LineInfo>): List<Candidate> = infos.filterNot { it.isId }.flatMap { info ->
        val right = if (hasKey(info.rest, PRICE_KEYS, PRICE_IGNORED)) columnsRightOf(infos, info).firstOrNull() else null
        amountsOnTheLine(info, PRICE_KEYS, PRICE_IGNORED) +
            listOfNotNull(right?.takeUnless { it.isId }?.let { columnAmounts(info, it, restCurrency(info)).firstOrNull() })
    }

    /**
     * A bill's amounts that belong to one of [keys] and none of [ignored]: on the key's line, and in the columns to its
     * right ([amountsRightOf]) when the key's line has no number after the key, or nothing but one that may be how many
     * things were bought. Of one row's amounts the largest is the total ([billAmount]), as in one line: a number of things
     * is below what they cost, and a tax is below the total it is part of (W14 review, BW14a-10).
     */
    private fun totals(infos: List<LineInfo>, keys: List<String>, ignored: List<String>): List<Candidate> =
        infos.filterNot { it.isId }.flatMap { info ->
            val own = amountsOnTheLine(info, keys, ignored)
            val mayGoOn = own.isNotEmpty() && own.all { it.money.mayBeACount } && hasKey(info.labels.last(), keys, ignored) &&
                !hasWords(info.rest)
            when {
                hasKey(info.rest, keys, ignored) -> own + amountsRightOf(infos, info, ignored, keyOnly = own.isEmpty())
                mayGoOn -> own + amountsRightOf(infos, info, ignored, keyOnly = false)
                else -> own
            }
        }

    /** The amounts of [info] whose own label holds one of [keys] and none of [ignored]. */
    private fun amountsOnTheLine(info: LineInfo, keys: List<String>, ignored: List<String>): List<Candidate> =
        info.amounts.indices.filter { hasKey(info.labels[it], keys, ignored) }
            .map { Candidate(info.index, info.amounts[it], info.amounts[it].currency ?: labelCurrency(info, it)) }

    /**
     * The amounts in the columns to the right of [info], whose key they are ("Total" | "3" | "720.00"): those of every
     * column of numbers alone. A column that names a tax, a discount or how many things there are ("GST 21.00", "Items 3")
     * is passed over. One with other words is the next field and ends the row, but while [keyOnly] holds and nothing was
     * found, its number is still the total when it comes first ("720.00 only") or in the nearest column ("Incl. GST 420").
     */
    private fun amountsRightOf(infos: List<LineInfo>, info: LineInfo, ignored: List<String>, keyOnly: Boolean): List<Candidate> {
        val found = mutableListOf<Candidate>()
        // A bare number in a column takes the currency its key names ("Total Amount (AED)" | "10.24"), or a column before it.
        var named = restCurrency(info)
        columnsRightOf(infos, info).forEachIndexed { i, column ->
            if (column.isId) return found
            if (column.amounts.isNotEmpty() && mentions(INCLUSIVE.replace(column.labels.first(), " "), ignored)) return@forEachIndexed
            val amounts = columnAmounts(info, column, named)
            if ((column.labels + column.rest).any(::hasWords)) {
                val first = column.labels.takeWhile { !hasWords(it) }.size
                if (keyOnly && found.isEmpty()) found += amounts.take(if (i == 0) first.coerceAtLeast(1) else first)
                return found
            }
            found += amounts
            named = restCurrency(column) ?: named
        }
        return found
    }

    /** The amounts of [column], to the right of [info] whose key they are; one with no sign is in [named], if any. */
    private fun columnAmounts(info: LineInfo, column: LineInfo, named: String?): List<Candidate> =
        column.amounts.mapIndexed { i, money -> Candidate(info.index, money, money.currency ?: labelCurrency(column, i) ?: named) }

    /** True when [text] (normalised) holds a word that is no currency's: "cash", never "rs" or "usd". */
    private fun hasWords(text: String): Boolean =
        text.split(' ').any { word -> word.any(Char::isLetter) && currencyOfToken(word.uppercase()) == null }

    /** True when [label] (normalised) holds one of [keys] as whole words and none of [ignored]. */
    private fun hasKey(label: String, keys: List<String>, ignored: List<String>): Boolean {
        if (label.isEmpty() || !mentions(label, keys)) return false
        return !mentions(BALANCE_TO_PAY.replace(INCLUSIVE.replace(label, " "), " "), ignored)
    }

    /** True when [text] (normalised) holds one of [words] as whole words. */
    private fun mentions(text: String, words: List<String>): Boolean {
        val padded = " $text "
        return words.any { padded.contains(" $it ") }
    }

    /** The currency the words before amount [i] of [info] name ("Amount (Rs.)"), or null. */
    private fun labelCurrency(info: LineInfo, i: Int): String? {
        val money = info.amounts.getOrNull(i) ?: return null
        val start = if (i == 0) 0 else info.amounts[i - 1].end
        val raw = info.line.text.substring(start.coerceAtMost(money.numberStart), money.numberStart)
        return LABEL_TOKEN.findAll(raw).mapNotNull { currencyOfToken(it.value) }.lastOrNull()
    }

    /**
     * The currency the words after the last amount of [info] name: a total's label whose number is in the next column
     * ("Total Amount (AED)", "Grand Total (Rs.)"), or null.
     */
    private fun restCurrency(info: LineInfo): String? {
        val text = info.line.text
        val raw = text.substring((info.amounts.lastOrNull()?.end ?: 0).coerceAtMost(text.length))
        return LABEL_TOKEN.findAll(raw).mapNotNull { currencyOfToken(it.value) }.lastOrNull()
    }

    /** The lines to the right of [info] in its row, nearest first, each one right of the one before. */
    private fun columnsRightOf(infos: List<LineInfo>, info: LineInfo): List<LineInfo> {
        val columns = mutableListOf<LineInfo>()
        var last = info.line
        for (other in infos.sortedBy { it.line.left }) {
            if (other === info || other.line.left < last.right - last.height || !sameRow(info.line, other.line)) continue
            columns += other
            last = other.line
        }
        return columns
    }

    /** True when [a] and [b] overlap by at least half the smaller one's height. */
    private fun sameRow(a: PhotoLine, b: PhotoLine): Boolean {
        val smaller = min(a.height, b.height)
        if (smaller <= 0) return false
        val overlap = min(a.bottom, b.bottom) - max(a.top, b.top)
        return overlap * 2 >= smaller
    }

    /**
     * The currency the bill names when its amount has no sign: the one most of its amounts carry. A sign counts each
     * time; a three-letter code only when it is on two amounts or more, so a word such as "PEN" before one price does
     * not make a bill Peruvian.
     */
    private fun billWideCurrency(infos: List<LineInfo>): String? {
        val printed = infos.filterNot { it.isId }.flatMap { it.amounts }.filter { it.currency != null }
        val codes = printed.filter { it.byCode }.groupingBy { it.currency }.eachCount()
        val counted = printed.filter { !it.byCode || (codes[it.currency] ?: 0) >= 2 }.mapNotNull { it.currency }
        if (counted.isEmpty()) return null
        val most = counted.groupingBy { it }.eachCount()
        val top = most.values.max()
        return counted.first { most[it] == top }
    }

    // ---- What was it for? ----

    /** The word of a slip that holds one thing: a fuel slip's "Petrol" or "Diesel", a cinema's "Movie ticket". */
    @StringRes
    private fun slipWord(allText: String, fuel: Boolean, movie: Boolean): Int? {
        if (fuel) {
            val petrol = PETROL.containsMatchIn(allText) || (MOTOR_SPIRIT.containsMatchIn(allText) && LITRES.containsMatchIn(allText))
            val diesel = DIESEL.containsMatchIn(allText)
            return when {
                petrol && !diesel -> R.string.photo_word_petrol
                diesel && !petrol -> R.string.photo_word_diesel
                else -> null
            }
        }
        return R.string.photo_word_movie_ticket.takeIf { movie }
    }

    /** A bill's shop: the largest of its first three lines that are mostly letters and not a heading or an address. */
    private fun shopName(infos: List<LineInfo>): String? {
        val firstThree = infos.asSequence()
            .filter { info ->
                val text = WELCOME.replace(info.line.text, "")
                val normalised = PhotoWords.normalised(text)
                !info.isId && mostlyLetters(text) && !TITLE.matches(normalised) && !isAddress(info.line.text, normalised) &&
                    info.amounts.none { it.value.scale() > 0 } && !mentions(normalised, TOTAL_WORDS)
            }
            .take(3)
            .toList()
        return firstThree.sortedByDescending { it.line.height }.firstNotNullOfOrNull { cleanName(it.line.text) }
    }

    /** A pack's, tag's or strip's name: its biggest line that is a word, not a number, nor a price, date or fine print. */
    private fun packName(infos: List<LineInfo>): String? = infos
        .filter { info ->
            val text = info.line.text
            val letters = text.count(Char::isLetter)
            val digits = text.count(Char::isDigit)
            !info.isId && letters >= 3 && letters >= digits && info.amounts.none { it.signed } &&
                !mentions(info.normalised, PRICE_KEYS) && !PACK_WORDS.containsMatchIn(info.normalised) &&
                !TITLE.matches(info.normalised) && !NUMERIC_DATE.containsMatchIn(text) && !NAMED_DATE.containsMatchIn(text)
        }
        .sortedByDescending { it.line.height }
        .firstNotNullOfOrNull { cleanName(it.line.text) }

    private fun mostlyLetters(text: String): Boolean {
        val chars = text.filterNot(Char::isWhitespace)
        val letters = chars.count(Char::isLetter)
        return letters >= 3 && letters * 10 >= chars.length * 6
    }

    private fun isAddress(text: String, normalised: String): Boolean =
        ADDRESS.containsMatchIn(normalised) || PIN_CODE.containsMatchIn(text) || text.count { it == ',' } >= 2

    /**
     * [raw] cleaned for "What was it for?": no "Welcome to", GSTIN, phone numbers, brackets, branch codes, company
     * words or address after a comma; in Title Case; at most [NAME_LIMIT] characters, cut between words. Null when
     * fewer than three letters are left.
     */
    internal fun cleanName(raw: String): String? {
        var name = WELCOME.replace(raw, "")
        name = GSTIN_TAIL.replace(name, "")
        name = PHONE.replace(name, " ")
        name = BRACKETS.replace(name, " ")
        name = BRANCH.replace(name, " ")
        name = COMPANY.replace(name, " ")
        name = name.substringBefore(',')
        name = SPACES.replace(name, " ")
        name = EDGES.replace(name, "")
        if (name.count(Char::isLetter) < 3) return null
        return limit(titleCase(name))
    }

    /**
     * Title Case for words printed all in capitals or all in small letters ("APOLLO PHARMACY" is "Apollo Pharmacy");
     * words in mixed case stay as printed ("McDonald's"), short words with no vowel stay in capitals ("KFC"), and "of",
     * "and" and the like stay small after the first word.
     */
    internal fun titleCase(text: String): String = text.split(' ').filter { it.isNotEmpty() }.mapIndexed { i, word ->
        val letters = word.filter(Char::isLetter)
        when {
            letters.isEmpty() -> word
            letters.any(Char::isUpperCase) && letters.any(Char::isLowerCase) -> word
            letters.length <= 4 && letters.none { it.lowercaseChar() in VOWELS } -> word.uppercase()
            i > 0 && word.lowercase() in SMALL_WORDS -> word.lowercase()
            else -> {
                val lower = word.lowercase()
                val first = lower.indexOfFirst(Char::isLetter)
                lower.substring(0, first) + lower[first].titlecaseChar() + lower.substring(first + 1)
            }
        }
    }.joinToString(" ")

    private fun limit(name: String): String {
        if (name.length <= NAME_LIMIT) return name
        val cut = name.substring(0, NAME_LIMIT + 1).substringBeforeLast(' ').ifEmpty { name.substring(0, NAME_LIMIT) }
        return EDGES.replace(cut, "")
    }

    // ---- Category ----

    private suspend fun categoryOf(
        name: String?,
        lines: List<String>,
        labels: List<PhotoLabel>,
        ownChoice: suspend (String) -> CategoryChoice?,
    ): CategoryChoice {
        if (name != null) {
            ownChoice(name)?.takeIf { it.isCustom || (it.category != Category.OTHER && it.category != Category.CARD_BILL) }
                ?.let { return it }
            CategoryGuesser.guess(name).takeIf { it != Category.OTHER && it != Category.CARD_BILL }
                ?.let { return CategoryChoice(it) }
        }
        PhotoWords.categoryOf(lines)?.let { return CategoryChoice(it) }
        PhotoLabels.categoryOf(labels)?.takeIf { it != Category.CARD_BILL }?.let { return CategoryChoice(it) }
        return CategoryChoice(Category.OTHER)
    }

    // ---- Date ----

    /** The first date in the bill's lines that is in the last [DATE_DAYS] days, read day first. */
    private fun dateOf(infos: List<LineInfo>, today: LocalDate): LocalDate? {
        val earliest = today.minusDays(DATE_DAYS)
        for (info in infos) {
            if (OTHER_DATE_LINE.containsMatchIn(info.normalised)) continue
            for (date in datesIn(info.line.text)) {
                if (!date.isBefore(earliest) && !date.isAfter(today)) return date
            }
        }
        return null
    }

    private fun datesIn(text: String): List<LocalDate> {
        val found = mutableListOf<Pair<Int, LocalDate>>()
        NUMERIC_DATE.findAll(text).forEach { m ->
            dateOrNull(year(m.groupValues[3]), m.groupValues[2].toInt(), m.groupValues[1].toInt())?.let { found += m.range.first to it }
        }
        ISO_DATE.findAll(text).forEach { m ->
            dateOrNull(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { found += m.range.first to it }
        }
        NAMED_DATE.findAll(text).forEach { m ->
            val month = MONTHS.indexOf(m.groupValues[2].lowercase()) + 1
            dateOrNull(year(m.groupValues[3]), month, m.groupValues[1].toInt())?.let { found += m.range.first to it }
        }
        return found.sortedBy { it.first }.map { it.second }
    }

    private fun year(text: String): Int = text.toInt().let { if (text.length == 2) 2000 + it else it }

    private fun dateOrNull(year: Int, month: Int, day: Int): LocalDate? = try {
        LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        null
    }
}
