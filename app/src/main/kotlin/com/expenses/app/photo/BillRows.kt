package com.expenses.app.photo

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One label of a bill with the amounts printed after it: "Total" and 450.00. */
internal class BillEntry(val label: String, var currencyNamed: String?, val meaning: LabelMeaning?) {
    val amounts: MutableList<PrintedMoney> = mutableListOf()

    /** True when its only number says how many things or points there are: "Total 3 items". */
    var counted: Boolean = false

    /** True in a row of labels alone, as a table's heading is. */
    var heading: Boolean = false

    fun means(meaning: LineMeaning): Boolean = this.meaning?.meaning == meaning
}

/**
 * The lines of a photo as a bill's rows: each label with its amounts, top to bottom and left to right. A label and its
 * number may be two lines of text side by side, or one line, or the number may stand alone below its label ("AMOUNT" above
 * "Rs. 760.00").
 *
 * How many things were bought, printed before what they cost ("Total 3 items 420.00"), is no amount.
 */
internal class BillRows(lines: List<PhotoLine>, private val fuel: Boolean) {
    /** Every label with its amounts, in the order a person reads them. */
    val entries: List<BillEntry>

    init {
        val rows = rowsOf(lines)
        val parsed = rows.map { Row().read(it) }
        for (i in 0 until rows.lastIndex) takeFromBelow(rows[i], parsed[i], rows[i + 1], parsed[i + 1])
        entries = parsed.flatten()
    }

    /** The lines of one row each, by neighbours, so a photo held a little askew keeps its rows. */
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

    /** Reads one row, cell by cell. */
    private inner class Row {
        val entries = mutableListOf<BillEntry>()

        /** The label whose number is still to come, in a column to its right. */
        private var open: BillEntry? = null

        fun read(cells: List<PhotoLine>): List<BillEntry> {
            cells.forEach { readCell(it.text) }
            if (entries.size > 1 && entries.all { it.amounts.isEmpty() }) entries.forEach { it.heading = true }
            return entries
        }

        private fun readCell(text: String) {
            var own: BillEntry? = null // the label of the amount before, in this cell
            var before: PrintedMoney? = null
            for (money in PrintedMoney.allIn(text)) {
                val raw = text.substring((before?.end ?: 0).coerceAtMost(money.start), money.start)
                val words = wordsOf(raw).let { words -> before.countOf(words, BillWords::withoutThings) ?: words }
                // Tax that is in the number ("Incl. GST 420") is no label, and neither is a currency's name.
                val entry = if (hasLabel(words)) add(words, raw) else own ?: open ?: countBefore() ?: add("", raw)
                entry.amounts += money
                if (entry !== open) {
                    own = entry
                    if (endsTheRow(entry)) open = null
                }
                before = money
            }
            readRest(text.substring((before?.end ?: 0).coerceAtMost(text.length)), before, own)
        }

        /** The words after a cell's last number: a label whose number is in the next cell, or what the number counts. */
        private fun readRest(raw: String, before: PrintedMoney?, own: BillEntry?) {
            var words = wordsOf(raw)
            val counted = before.countOf(words, BillWords::withoutCounted) ?: before?.let { BillWords.withoutMeasure(words) }
            if (counted != null) {
                words = counted
                (own ?: open)?.let { entry ->
                    entry.amounts.remove(before)
                    if (entry.amounts.isEmpty()) {
                        entry.counted = true
                        open = entry
                    }
                }
            }
            if (!hasWords(words)) {
                // A sign in a column of its own ("Total" | "$" | "12.50").
                PrintedMoney.currencyNamedIn(raw)?.let { open?.currencyNamed = it }
                return
            }
            val next = newEntry(words, raw)
            val waiting = open?.takeIf { it.amounts.isEmpty() && it.meaning != null }
            if (waiting != null && (next.meaning == null || (waiting.means(LineMeaning.SUM) && !endsTheRow(next)))) return
            entries += next
            open = next
        }

        /** [words] without what this amount counts, by [without]; null when it counts nothing. */
        private fun PrintedMoney?.countOf(words: String, without: (String) -> String?): String? =
            if (this?.mayBeACount == true) without(words) else null

        /** The label before, when its number may be how many things were bought ("Total 3" | "420.00"). */
        private fun countBefore(): BillEntry? =
            entries.lastOrNull()?.takeIf { entry -> entry.amounts.isNotEmpty() && entry.amounts.all { it.mayBeACount } }

        private fun add(words: String, raw: String): BillEntry = newEntry(words, raw).also { entries += it }
    }

    /** True when [entry] is the row's next field, not a part of the total's: "Cash 500.00", never "GST 21.00" or "Items 3". */
    private fun endsTheRow(entry: BillEntry): Boolean = when (entry.meaning?.meaning) {
        null, LineMeaning.MORE, LineMeaning.LESS, LineMeaning.OTHER -> false
        else -> true
    }

    /** "AMOUNT" with nothing beside it takes the one number that stands alone in the row right below. */
    private fun takeFromBelow(row: List<PhotoLine>, entries: List<BillEntry>, below: List<PhotoLine>, entriesBelow: List<BillEntry>) {
        val cell = row.singleOrNull() ?: return
        val cellBelow = below.singleOrNull()?.takeIf { it.top - cell.bottom <= 2 * cell.height } ?: return
        val label = entries.singleOrNull()?.takeIf { it.amounts.isEmpty() && it.means(LineMeaning.SUM) } ?: return
        val number = entriesBelow.singleOrNull()?.takeIf { it.label.isEmpty() && it.amounts.size == 1 } ?: return
        if (cellBelow.left < cell.right && cell.left < cellBelow.right) label.amounts += number.amounts
    }

    private fun newEntry(words: String, raw: String): BillEntry =
        BillEntry(words, PrintedMoney.currencyNamedIn(raw), BillWords.meaningOf(words, fuel))

    /** [raw] normalised, without the letters of a sign ("US$"). */
    private fun wordsOf(raw: String): String = PhotoWords.normalised(LETTERS_DOLLAR.replace(raw, " "))

    /** True when [words] hold a word that is no currency's: "cash", never "rs" or "usd". */
    private fun hasWords(words: String): Boolean =
        words.split(' ').any { word -> word.any(Char::isLetter) && PrintedMoney.currencyOfToken(word.uppercase()) == null }

    private fun hasLabel(words: String): Boolean = hasWords(BillWords.withoutPassing(words))

    private companion object {
        /** "US$", "S$": the letters are the sign's, not a word of the label. */
        val LETTERS_DOLLAR = Regex("(?<![\\p{L}])[A-Z]{1,3}\\$")
    }
}
