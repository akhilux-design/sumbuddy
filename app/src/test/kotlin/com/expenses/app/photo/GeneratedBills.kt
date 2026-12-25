package com.expenses.app.photo

import java.util.Locale
import kotlin.random.Random

/**
 * Made-up bills put together at random from the parts bills are made of, each with what it comes to. They are written by
 * hand nowhere, so the rules cannot be fitted to them one by one.
 */
class GeneratedBills(seed: Int) {
    private val random = Random(seed)

    /** How a bill prints its amounts. */
    private class Style(val sign: String, val whole: Boolean, val signsOnTotalsOnly: Boolean)

    /** A bill row with its numbers still to be printed, so one of them can be misread. */
    private class Row(val label: String, val paise: List<Long>, val counts: String? = null, val isTotal: Boolean = false, val minus: Boolean = false)

    /** How one number of a bill is misread. */
    enum class Misread { NONE, DIGIT, POINT, SPACE, LOST }

    private fun <T> any(vararg options: T): T = options[random.nextInt(options.size)]

    private fun chance(percent: Int): Boolean = random.nextInt(100) < percent

    /** One bill; with [misread] one of its numbers is not what was printed. */
    fun next(name: String, misread: Misread = Misread.NONE): SampleBill {
        val style = Style(any("", "", "₹", "Rs. "), whole = chance(20), signsOnTotalsOnly = chance(50))
        val step = if (style.whole) 100L else any(1L, 25L, 50L, 100L)
        val rows = mutableListOf<Row>()
        var sum = 0L
        val count = random.nextInt(1, 8)
        repeat(count) { i ->
            val rate = random.nextLong(1_000, if (chance(20)) 250_000 else 60_000) / step * step
            val quantity = if (chance(70)) 1 else random.nextInt(2, 6)
            sum += rate * quantity
            rows += when (random.nextInt(4)) {
                0 -> Row(ITEMS[(i + count) % ITEMS.size], listOf(rate * quantity))
                1 -> Row(ITEMS[(i + count) % ITEMS.size], listOf(rate * quantity), counts = "$quantity")
                else -> Row(ITEMS[(i + count) % ITEMS.size], listOf(rate, rate * quantity), counts = "$quantity")
            }
        }
        fun tenth(percent: Long) = sum * percent / 100 / step * step
        val hasTax = chance(55)
        val hasDiscount = chance(35)
        if (chance(25)) rows += Row(any("Total Qty", "Items", "Total Items"), emptyList(), counts = "$count")
        if (hasTax || hasDiscount || chance(20)) if (chance(80)) rows += Row(any("Sub Total", "Subtotal", "Sub-Total", "Item Total", "Total"), listOf(sum), isTotal = true)
        val before = sum
        if (hasDiscount) {
            val off = tenth(any(5, 10, 15, 20)).coerceAtLeast(step)
            rows += Row(any("Discount", "Less: Discount", "Discount 10%", "Coupon", "Member discount", "Offer"), listOf(off), minus = chance(40))
            sum -= off
            if (hasTax && chance(40)) rows += Row(any("Taxable Value", "Taxable Amount", "Net Total"), listOf(sum), isTotal = true)
        }
        if (hasTax) {
            val rate = any(5L, 12L, 18L)
            val half = sum * rate / 200 / step * step
            val percent = any("%", "%", "")
            if (chance(75)) {
                rows += Row("CGST ${rate / 2.0}$percent", listOf(half))
                rows += Row("SGST ${rate / 2.0}$percent", listOf(half))
                sum += 2 * half
            } else {
                rows += Row("${any("IGST", "GST", "VAT")} $rate$percent", listOf(2 * half))
                sum += 2 * half
            }
        }
        repeat(if (chance(25)) random.nextInt(1, 3) else 0) { i ->
            val fee = random.nextLong(5, 60) * 100
            rows += Row(listOf("Delivery fee", "Packing charges")[i], listOf(fee))
            sum += fee
        }
        val rounded = (sum + 50) / 100 * 100
        if (rounded != sum && chance(60)) {
            val says = chance(70)
            if (chance(40)) rows += Row("Total", listOf(sum), isTotal = true)
            if (says) rows += Row(any("Round Off", "R/Off", "Rounding"), listOf(kotlin.math.abs(rounded - sum)), minus = rounded < sum)
            sum = rounded
        }
        val asksMore = before != sum || rows.any { it.isTotal }
        rows += Row(
            if (asksMore) any("Grand Total", "Net Amount", "Net Payable", "Bill Amount", "Amount Payable", "To Pay", "Total", "TOTAL AMOUNT", "Grand Total (Rs.)", "Total (Incl. of taxes)")
            else any("Total", "TOTAL", "Grand Total", "Total Amount", "Net Amount", "Bill Total", "Total (2 Tickets)", "Total for 2 nights"),
            listOf(sum),
            counts = if (chance(10)) "$count" else null,
            isTotal = true,
        )
        if (chance(12)) {
            val part = (sum * any(10, 25, 40) / 100 / step * step).coerceAtLeast(step)
            rows += Row(any("Wallet", "Advance paid", "Gift card", "Credits used", "Less advance"), listOf(part), minus = chance(40))
            sum -= part
            rows += Row(any("To Pay", "Balance Due", "Net Payable", "Amount Payable", "Balance to pay"), listOf(sum), isTotal = true)
        }
        val end = rows.size
        when (random.nextInt(6)) {
            0 -> rows += Row(any("UPI", "Paid by UPI", "Card", "Visa", "Amount Paid", "GPay"), listOf(sum))
            1 -> {
                val given = (sum / 50_000 + 1) * 50_000
                rows += Row(any("Cash", "Cash Received", "Amount Received", "Tendered"), listOf(given))
                if (given > sum) rows += Row(any("Change", "Balance", "Return", "Refund"), listOf(given - sum))
            }
        }
        val text = print(rows, end, style, misread) + table(sum, style)
        return SampleBill(name, printed(sum, "", whole = style.whole), text)
    }

    /** What stands below: a tax table, savings, the shop's notes. */
    private fun table(sum: Long, style: Style): String {
        val lines = mutableListOf<String>()
        if (chance(25)) {
            val taxable = sum * 100 / 105 + random.nextLong(-40, 40)
            val half = taxable * 25 / 1000
            fun plain(paise: Long) = printed(paise, "", whole = false).replace(",", "")
            val cells = listOf(taxable, half, half, taxable + 2 * half).joinToString(" | ", transform = ::plain)
            lines += any("GST Details", "GST SUMMARY", "Tax summary")
            lines += "GST% | Taxable | CGST | SGST | Total"
            lines += "5 | $cells"
            lines += "Total | $cells"
        }
        if (chance(20)) lines += any("You saved", "Total Savings", "YOUR SAVING") + " | " + printed(random.nextLong(10, 300) * 100, style.sign, style.whole)
        repeat(random.nextInt(3)) { lines += HardBills.notes[random.nextInt(HardBills.notes.size)] }
        return lines.joinToString("") { "\n$it" }
    }

    private fun print(rows: List<Row>, end: Int, style: Style, misread: Misread): String {
        val numbers = rows.flatMapIndexed { i, row -> row.paise.indices.map { i to it } }
        // The last sum more often than its share: it is what the form is filled with.
        val wrong = if (chance(40)) end - 1 to 0 else numbers[random.nextInt(numbers.size)]
        return "MADE UP STORES\n" + rows.mapIndexed { i, row ->
            val cells = row.paise.mapIndexed { j, paise ->
                val sign = if (style.signsOnTotalsOnly && !row.isTotal) "" else style.sign
                val right = (if (row.minus) "-" else "") + printed(paise, sign, style.whole)
                if (i to j == wrong) misreadAs(right, misread) else right
            }
            (listOfNotNull(row.label, row.counts) + cells).filter { it.isNotEmpty() }.joinToString(" | ")
        }.joinToString("\n")
    }

    private fun misreadAs(text: String, misread: Misread): String = when (misread) {
        Misread.NONE -> text
        Misread.LOST -> ""
        Misread.POINT -> text.replace(".", "").replace("Rs ", "Rs. ")
        Misread.SPACE -> text.replace(",", ", ")
        Misread.DIGIT -> {
            val places = text.indices.filter { text[it].isDigit() }
            val at = places[random.nextInt(places.size)]
            val digit = ('0'..'9').filter { it != text[at] && !(it == '0' && at == places.first()) }
            text.replaceRange(at, at + 1, digit[random.nextInt(digit.size)].toString())
        }
    }

    private fun printed(paise: Long, sign: String, whole: Boolean): String =
        sign + if (whole) String.format(Locale.US, "%,d", paise / 100) else String.format(Locale.US, "%,d.%02d", paise / 100, paise % 100)

    private companion object {
        val ITEMS = listOf("Rice 5kg", "Toor Dal", "Masala Dosa", "Paneer Tikka", "Cotton Kurta", "Notebook", "Dolo 650", "Sunflower Oil 1L", "Filter Coffee", "Steel Bucket")
    }
}
