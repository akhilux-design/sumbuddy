package com.expenses.app.photo

import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * One number of a bill's row.
 *
 * @param joined what it is when the space before it stands for a lost comma or for nothing ("1 276.00" and "1,27 6.00" are
 * 1,276.00), or null when nothing before it may belong to it.
 * @param times how many of it were bought when the row says so: 2 for the 40.00 of "2 x 40.00".
 */
internal class BillNumber(val money: PrintedMoney, val joined: BigDecimal?, val times: Int = 1) {
    /** True for a bare small number that words follow: "2 Tickets", "7 days". It counts something. */
    var worded: Boolean = false
}

/** One label of a bill with the numbers printed after it, in its [row]: "Total" and 450.00. */
internal class BillEntry(val row: Int, val label: String, var currencyNamed: String?, val meaning: LabelMeaning?) {
    val numbers: MutableList<BillNumber> = mutableListOf()

    val amounts: List<PrintedMoney> get() = numbers.map { it.money }

    /** True when its only number says how many things or points there are: "Total 3 items". */
    var counted: Boolean = false

    /** True in a row of labels alone, as a table's heading is. */
    var heading: Boolean = false

    fun means(meaning: LineMeaning): Boolean = this.meaning?.meaning == meaning
}

/**
 * The lines of a photo as a bill's rows: each label with its numbers, top to bottom and left to right. A label and its
 * number may be two lines of text side by side, or one line, or the number may stand alone below its label ("AMOUNT" above
 * "Rs. 760.00").
 *
 * A number belongs to the last label before it in its row, and a label that waits for a sum keeps waiting past words it does
 * not know ("Total (2 Tickets)", "Total | in rupees"). Which of a row's numbers is its amount is [BillTotal]'s question.
 */
internal class BillRows(lines: List<PhotoLine>, private val fuel: Boolean) {
    /** Every label with its numbers, in the order a person reads them. */
    val entries: List<BillEntry>

    init {
        val rows = rowsOf(lines)
        val parsed = rows.mapIndexed { i, cells -> Row(i).read(cells) }
        takeFromBelow(rows, parsed)
        val suggested = parsed.filterIndexed { i, entries -> namesATipAndASum(entries) && rows[i].any { '%' in it.text } }
        entries = parsed.filterNot { it in suggested }.flatten()
    }

    /** The lines of one row each, by neighbours, so a creased bill keeps its rows. */
    private fun rowsOf(lines: List<PhotoLine>): List<List<PhotoLine>> {
        val rows = mutableListOf<MutableList<PhotoLine>>()
        for (line in lines.sortedWith(compareBy<PhotoLine> { it.left }.thenBy { it.top })) {
            val row = rows.filter { it.last().right - it.last().height <= line.left && sameRow(it.last(), line) }
                .minByOrNull { abs(it.last().centerY - line.centerY) }
            if (row == null) rows += mutableListOf(line) else row += line
        }
        return rows.sortedBy { it.first().centerY }
    }

    /** True when [a] and [b] overlap by at least half the smaller one's height. */
    private fun sameRow(a: PhotoLine, b: PhotoLine): Boolean {
        val smaller = min(a.height, b.height)
        return smaller > 0 && (min(a.bottom, b.bottom) - max(a.top, b.top)) * 2 >= smaller
    }

    /** "18%: (Tip $4.23 Total $29.95)": what the bill would come to with a tip, not what it is. */
    private fun namesATipAndASum(entries: List<BillEntry>): Boolean =
        entries.any { BillWords.isTip(it.label) } && entries.any { it.means(LineMeaning.SUM) }

    /** Reads one row, cell by cell. */
    private inner class Row(private val index: Int) {
        private val entries = mutableListOf<BillEntry>()

        /** The last label of the row: the next number is its. */
        private var open: BillEntry? = null
        private var labels = 0

        fun read(cells: List<PhotoLine>): List<BillEntry> {
            cells.forEach { readCell(BillWords.withoutDates(MINUS.replace(NIL.replace(it.text, "0.00"), "-"))) }
            if (labels > 1 && entries.all { it.numbers.isEmpty() }) entries.forEach { it.heading = true }
            return entries
        }

        private fun readCell(text: String) {
            var before: BillNumber? = null
            var end = 0
            for (money in PrintedMoney.allIn(text)) {
                val between = text.substring(end.coerceAtMost(money.start), money.start)
                readWords(between, before, numberFollows = true)
                before = BillNumber(money, joined(before, between, money) ?: rejoined(before, between, money, text), timesOf(before, between)).also(::take)
                end = money.end
            }
            readWords(text.substring(end.coerceAtMost(text.length)), before, numberFollows = false)
        }

        /** "2 x 40.00", "2 @ 40.00": how many. */
        private fun timesOf(before: BillNumber?, between: String): Int =
            before?.money?.takeIf { it.mayBeACount && between.trim().lowercase() in TIMES }?.value?.toInt()?.takeIf { it > 0 } ?: 1

        /** "1 276.00": 1,276.00 whose comma was read as a space, or one thing for 276.00. "Rs. 1 276.00" is sure ([PrintedMoney]). */
        private fun joined(before: BillNumber?, between: String, money: PrintedMoney): BigDecimal? {
            val thousands = before?.money?.takeIf { it.isShortAndWhole && !it.negative && between == " " } ?: return null
            if (money.signed || money.negative || money.value.precision() - money.value.scale() != 3) return null
            return BigDecimal("${thousands.value}${money.value}")
        }

        /** "1,27 6.00": 1,276.00 with a space in it, when the two halves make a number whose commas are right. */
        private fun rejoined(before: BillNumber?, between: String, money: PrintedMoney, text: String): BigDecimal? {
            val start = before?.money?.takeIf { between == " " && !money.signed } ?: return null
            val half = text.substring(start.start, start.end)
            return PrintedMoney.allIn(half + text.substring(money.start, money.end)).singleOrNull()?.takeIf { ',' in half && it.grouped }?.value
        }

        /**
         * True when the next number of the row is a price that is not asked for: "Delivery fee | FREE | 25.00". With a minus it may be
         * taken off a fee that is on the bill ("Free Delivery -40.00").
         */
        private var isWaived = false

        /** "FREE" beside a price, before it or after it, in the same text line or in one of its own. */
        private fun waive() {
            val price = open?.numbers?.lastOrNull()
            if (price == null) isWaived = true else forget(price)
        }

        private fun take(number: BillNumber) {
            val entry = open?.takeUnless(::isDone) ?: BillEntry(index, "", null, null).also { entries += it }
            if (isWaived) {
                isWaived = false
                if (!number.money.negative) {
                    entry.counted = true
                    return
                }
            }
            entry.numbers += number
            open = entry
        }

        /** True when the next number of the row is not [entry]'s: "720/-" ends an amount, and "Items: 3" says all it has to. */
        private fun isDone(entry: BillEntry): Boolean =
            entry.numbers.isNotEmpty() && (entry.means(LineMeaning.OTHER) || entry.amounts.last().dashed)

        /** The words between two numbers of a cell, or after its last one. */
        private fun readWords(raw: String, before: BillNumber?, numberFollows: Boolean) {
            var words = wordsOf(raw)
            if (before != null) {
                val things = if (!before.money.mayBeACount) null else if (numberFollows) BillWords.withoutThings(words) else BillWords.withoutCounted(words)
                val rest = things ?: BillWords.withoutMeasure(words, ofMoney = before.money.looksLikeMoney)
                if (rest != null) {
                    words = rest
                    if (things == null || !numberFollows) forget(before)
                }
            }
            if (!hasLabel(words)) {
                // A sign in a column of its own ("Total" | "$" | "12.50").
                PrintedMoney.currencyNamedIn(raw)?.let { sign -> open?.takeIf { it.numbers.isEmpty() }?.currencyNamed = sign }
                return
            }
            // "2 nos 2,500.00 nos 5,000.00": what the price before is for.
            if (BillWords.isAUnit(words) && open?.numbers?.isNotEmpty() == true) return
            val meaning = BillWords.meaningOf(words, fuel)
            if (BillWords.isWaived(words)) return waive()
            if (before?.money?.mayBeACount == true && meaning == null && !BillWords.endsASum(words)) {
                before.worded = true
                return
            }
            startLabel(BillEntry(index, words, PrintedMoney.currencyNamedIn(raw), meaning))
            if (meaning?.meaning == LineMeaning.MORE && BillWords.namesNoPrice(words)) isWaived = true
        }

        private fun startLabel(next: BillEntry) {
            labels++
            val waiting = open?.takeIf { it.numbers.isEmpty() && it.meaning != null }
            if (waiting != null && (next.meaning == null || (waiting.means(LineMeaning.SUM) && !endsTheRow(next)))) return
            entries += next
            open = next
        }

        /** [number] is no amount: it says how many things there are, or what is not asked for. */
        private fun forget(number: BillNumber) {
            open?.let { entry ->
                entry.numbers.remove(number)
                if (entry.numbers.isEmpty()) entry.counted = true
            }
        }
    }

    /** True when [entry] is the row's next field, not a part of the total's: "Cash 500.00", never "GST 21.00" or "Items 3". */
    private fun endsTheRow(entry: BillEntry): Boolean = when (entry.meaning?.meaning) {
        null, LineMeaning.MORE, LineMeaning.LESS, LineMeaning.OTHER -> false
        else -> true
    }

    /**
     * "AMOUNT" with nothing beside it takes the one number that stands alone in the row right below, unless one stands alone
     * right above it too: some screens print a value above its name, and nothing here says which way round this one is.
     */
    private fun takeFromBelow(rows: List<List<PhotoLine>>, parsed: List<List<BillEntry>>) {
        val taken = mutableSetOf<Int>()
        fun loneNumber(row: Int): BillEntry? = parsed.getOrNull(row)?.singleOrNull()
            ?.takeIf { rows[row].size == 1 && row !in taken && it.label.isEmpty() && it.numbers.size == 1 }
        for (i in rows.indices) {
            val label = parsed[i].singleOrNull()?.takeIf { rows[i].size == 1 && it.numbers.isEmpty() && !it.counted } ?: continue
            if (!namesAnAmount(label) || BillWords.headsATaxTable(label.label, inColumns = false)) continue
            val number = loneNumber(i + 1)?.takeIf { areClose(rows[i].single(), rows[i + 1].single()) } ?: continue
            if (loneNumber(i - 1) != null && areClose(rows[i - 1].single(), rows[i].single())) continue
            label.numbers += number.numbers
            number.numbers.clear()
            taken += i + 1
        }
    }

    private fun namesAnAmount(label: BillEntry): Boolean = when (label.meaning?.meaning) {
        LineMeaning.SUM, LineMeaning.MORE, LineMeaning.LESS, LineMeaning.ROUND -> true
        LineMeaning.PAID -> label.meaning.ofAll
        else -> false
    }

    private fun areClose(above: PhotoLine, below: PhotoLine): Boolean =
        below.top - above.bottom <= 2 * above.height && below.left < above.right && above.left < below.right

    /** [raw] normalised, without the letters of a sign ("US$"). */
    private fun wordsOf(raw: String): String = BillWords.repaired(PhotoWords.normalised(LETTERS_DOLLAR.replace(raw, " ")))

    /** True when [words] name something: a tax in the number ("Incl. GST 420"), a currency and a stray letter do not. */
    private fun hasLabel(words: String): Boolean = BillWords.withoutPassing(words).split(' ')
        .filter { PrintedMoney.currencyOfToken(it.uppercase()) == null }.sumOf { it.count(Char::isLetter) } >= 2

    private companion object {
        /** What stands between a number of things and the price of one. */
        val TIMES = setOf("x", "×", "*", "@")

        /** "Balance due: Nil": nothing, in words. */
        val NIL = Regex("(?i)(?<=^|[:|\\-.\\s])nil(?:/-)?\\s*\\.?$")

        /** "(-)244.00", as invoices print a minus. */
        val MINUS = Regex("\\(\\s*[-−]\\s*\\)\\s*")

        /** "US$", "S$": the letters are the sign's, not a word of the label. */
        val LETTERS_DOLLAR = Regex("(?<![\\p{L}])[A-Z]{1,3}\\$")
    }
}
