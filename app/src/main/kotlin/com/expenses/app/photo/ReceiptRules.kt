package com.expenses.app.photo

import androidx.annotation.StringRes
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.parser.MoneySigns
import java.time.DateTimeException
import java.time.LocalDate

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
 * - **Amount of a bill:** the last sum it comes to, after discounts, taxes, wallets and credits ([BillTotal]); empty when
 *   its lines do not agree on one. What the words of a line mean is in [BillWords].
 * - **Amount of a pack, tag or strip** (no total line at all): "MRP", then the one amount with a money sign, never on a photo
 *   with a bill's lines or other amounts; marked [PhotoRead.printedPrice].
 * - **Numbers** ([PrintedMoney]): "₹1,234.50", "Rs.1,234/-", "1234.00", "12,50 €", Indian grouping "1,23,456", paise
 *   kept. Never a date, a time, a phone number, a GSTIN, a bill, invoice or batch number. Not filled when 0 or above the
 *   form's maximum.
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

    /** A printed price on a pack, tag or medicine strip. */
    private val PRICE_KEYS: List<String> = listOf("mrp", "m r p", "maximum retail price", "max retail price", "retail price")

    /** Lines whose money is never what the photo's thing cost. */
    private val LESS_THAN_A_PRICE = listOf(LineMeaning.LESS, LineMeaning.ROUND, LineMeaning.CHANGE, LineMeaning.BALANCE)

    /** Words that keep a pack's number from being its price (a unit price, a batch). */
    private val PRICE_IGNORED: List<String> = listOf("unit", "usp", "per", "batch", "mfg", "mfd", "exp", "lic")

    /** Lines whose numbers are never money: ids, phone numbers, licences, batches. */
    private val ID_LINE = Regex(
        "\\b(?:${BillWords.ID_WORDS})\\b|" +
            // "Bill 4821" is a bill's number; "Total Bill 612.40" is its total.
            "(?<!(?:total|net|grand) )\\b(?:${BillWords.NUMBERED_WORDS}) (?:no |number |id )?\\d",
    )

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

    private val FUEL = Regex("\\b(?:petrol|diesel|hsd|cng|nozzle|nozl)\\b")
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
        val lines = PhotoTilt.straight(text.lines.filter { it.text.isNotBlank() }).sortedWith(compareBy<PhotoLine> { it.top }.thenBy { it.left })
        val infos = lines.map(::LineInfo)
        val allText = PhotoWords.normalised(lines.joinToString("\n") { it.text })
        val fuel = FUEL.containsMatchIn(allText) || (MOTOR_SPIRIT.containsMatchIn(allText) && LITRES.containsMatchIn(allText))
        val movie = CINEMA.containsMatchIn(allText) && SCREENING.containsMatchIn(allText)

        val billWide = billWideCurrency(infos)
        val entries = BillRows(lines, fuel).entries
        val totalLineExists = infos.any { BillWords.isTotalLine(it.normalised) }
        val bill = BillTotal(entries, formCurrency, billWide).read()
        val chosen = bill ?: if (totalLineExists) null else packAmount(entries)
        val billCurrency = chosen?.currency ?: billWide
        val amountMinor = chosen?.let { PrintedMoney.minorOf(it.value, billCurrency ?: formCurrency) }?.takeIf { it in 1..maxMinor }

        val isBill = totalLineExists || bill != null || fuel || movie
        val name = if (isBill) shopName(infos) else packName(infos)
        val whatFor: PhotoWhatFor? = slipWord(allText, fuel, movie)?.let { PhotoWhatFor.Word(it) }
            ?: name?.let { PhotoWhatFor.Read(it) }
            ?: PhotoLabels.wordOf(text.labels)?.let { PhotoWhatFor.Word(it) }

        return PhotoRead(
            amountMinor = amountMinor,
            printedPrice = amountMinor != null && bill == null && entries.none { it.means(LineMeaning.PAID) || it.isAFeeOf(chosen) },
            billCurrency = billCurrency,
            shopName = name,
            whatFor = whatFor,
            category = categoryOf(name, lines.map { it.text }, text.labels, ownChoice),
            date = dateOf(infos, today),
        )
    }

    // ---- Amount ----

    /** "Entry fee Rs. 50.00": [paid] is what a slip came to, not a price on a pack. */
    private fun BillEntry.isAFeeOf(paid: BillSum): Boolean = means(LineMeaning.MORE) && amounts.any { it.value.compareTo(paid.value) == 0 }

    /** A line of the photo with the amounts printed in it. */
    private class LineInfo(val line: PhotoLine) {
        val normalised: String = PhotoWords.normalised(line.text)
        val amounts: List<PrintedMoney> = PrintedMoney.allIn(line.text)
        val isId: Boolean = ID_LINE.containsMatchIn(normalised) || line.text.contains("+91")
    }

    /**
     * A pack's printed price: what it calls the price, its largest "MRP", else the one amount with a money sign. Not on a bill
     * whose total could not be read: there the one sign may stand beside a fee, a tax or what was saved. So a photo with other
     * amounts of money in it, or with another line of a bill, gives no price, and neither does a line that is only ever a part of a
     * bill. A fee or a payment that is all there is to read is what was paid ("Entry fee Rs. 50.00", "Received with thanks Rs.
     * 500.00"), but not cash given, which may be more.
     */
    private fun packAmount(entries: List<BillEntry>): BillSum? {
        val prices = entries.filterNot { BillWords.mentions(it.label, PRICE_IGNORED) || BillWords.isOnlyTold(it.label) || it.amounts.isEmpty() }
        // "1 250 paid", "Amount Rs. 1 250.00": one thing, or 1,250 whose comma was read as a space.
        if (prices.any { entry -> entry.numbers.any { it.joined != null || (it.money.apart != null && entry.means(LineMeaning.SUM)) } }) return null
        priceOf(prices, entries)?.let { return it }
        if (entries.none { it.means(LineMeaning.PAID) && it.amounts.isNotEmpty() }) {
            prices.filter { BillWords.mentions(it.label, PRICE_KEYS) }
                .map { entry -> entry.amounts.first().let { BillSum(it.value, it.currency ?: entry.currencyNamed) } }
                .maxByOrNull { it.value }?.let { return it }
        }
        val money = prices.filterNot { it.means(LineMeaning.OTHER) && !BillWords.namesAPrice(it.label) }
            .flatMap { entry -> entry.amounts.filter { it.looksLikeMoney && it.value.signum() > 0 }.map { entry to it } }
        val alone = money.map { (entry, _) -> entry }.distinct()
        if (entries.any { it !in alone && BillWords.isAPartFee(it.label) }) return null
        if (alone.any { it.means(LineMeaning.MORE) || it.means(LineMeaning.PAID) }) {
            val others = entries.filter { it !in alone && it.amounts.none { money -> money.value.signum() == 0 } }
            if (others.any { it.meaning != null && !it.means(LineMeaning.OTHER) && !it.means(LineMeaning.PAID) }) return null
            if (alone.any { BillWords.isAlwaysAPart(it.label) || BillWords.isCash(it.label) }) return null
        }
        // A rate or a price of something else keeps another amount from being the price, and is none itself.
        if (alone.any { entry -> LESS_THAN_A_PRICE.any(entry::means) || entry.means(LineMeaning.OTHER) }) return null
        return money.map { (_, it) -> it }.distinctBy { it.value.stripTrailingZeros() to it.currency }.singleOrNull()
            ?.takeIf { it.signed && !it.negative }?.let { BillSum(it.value, it.currency) }
    }

    /**
     * What a tag calls the price, before anything else it says ("EMI from ₹1,250/month", "2 Year Warranty Rs. 499") and before the
     * MRP: null when it calls several amounts so, when a line of a bill says that something is added, taken off or paid, and when
     * more is printed without a word for it ("Ticket price ₹250", "₹500"), or a second amount beside it.
     */
    private fun priceOf(prices: List<BillEntry>, entries: List<BillEntry>): BillSum? {
        val ofABill = entries.filter { it.meaning != null && !it.means(LineMeaning.OTHER) && !BillWords.isOnlyTold(it.label) }
        if (ofABill.any { entry -> entry.amounts.any { it.value.signum() > 0 } || BillWords.isAPartFee(entry.label) }) return null
        val named = prices.filter { BillWords.isThePrice(it.label) }
        val price = named
            .flatMap { entry -> entry.amounts.filter { it.looksLikeMoney && !it.negative }.map { BillSum(it.value, it.currency ?: entry.currencyNamed) } }
            .distinctBy { it.value.stripTrailingZeros() to it.currency }.singleOrNull() ?: return null
        val isOneOfTwo = prices.any { entry ->
            entry.meaning == null && entry.amounts.any { it.looksLikeMoney && (it.value > price.value || named.any { price -> price.row == entry.row }) }
        }
        return price.takeUnless { isOneOfTwo }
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
                    info.amounts.none { it.value.scale() > 0 } && !BillWords.isTotalLine(normalised)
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
                !BillWords.mentions(info.normalised, PRICE_KEYS) && !PACK_WORDS.containsMatchIn(info.normalised) &&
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
