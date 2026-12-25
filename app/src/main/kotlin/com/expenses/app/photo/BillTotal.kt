package com.expenses.app.photo

import java.math.BigDecimal
import kotlin.math.abs

/** What a bill comes to: [value] in [currency] (null when the bill's lines name none). */
internal class BillSum(val value: BigDecimal, val currency: String?)

/**
 * The amount of a bill: the last sum it comes to, after discounts, taxes, wallets and credits.
 *
 * The bill is read top to bottom. A sum follows from the one above it when the lines between them explain the difference
 * (450.00, a discount of 50.00, 400.00), and then it is the bill's sum so far. A sum nothing explains counts only when its
 * words are surer ([SumRank]): "Grand Total" after "Total". What was paid counts too when the lines above explain it: a
 * total of 480.00, credits of 50.00 and 430.00 by UPI. A tax table's own totals, the money given and the change are never
 * the sum.
 *
 * The amount stays empty when the bill does not say which sum was paid: two sums of the same words that nothing explains
 * and no payment decides; a total with a wallet or a discount below it and no sum after; a last sum whose number could not
 * be read; less paid than the bill comes to.
 */
internal class BillTotal(private val entries: List<BillEntry>, private val formCurrency: String, billCurrency: String?) {
    /** An amount in thousandths, so every currency adds up in whole numbers. */
    private class Sum(val mils: Long, val entry: BillEntry, val rank: SumRank)

    /**
     * A line that changes the sum above it; [mils] is null when its number could not be read. [told] when it only says how
     * that sum came about, as the fees and taxes below a total that is printed first.
     */
    private class Change(val meaning: LineMeaning, val mils: Long?, val entry: BillEntry, val told: Boolean)

    /** One amount of a row, in thousandths. */
    private class Printed(val mils: Long, val money: PrintedMoney)

    /** The currency the bill's sums name, or null; [currency] is the one its unsigned numbers are in. */
    private val sumCurrency: String?
    private val currency: String

    /** True for a bill with sums in several currencies that does not say in which it was paid. */
    private val severalCurrencies: Boolean

    /** The bill's sum so far, and what changes it since. */
    private var sum: Sum? = null
    private val changes = mutableListOf<Change>()

    /** Sums that contradict each other. */
    private val rivals = mutableListOf<Long>()

    /** The numbers of a row that could each be its total: an old price beside the new one. */
    private var unsure: List<Long> = emptyList()

    /** How sure the words of a sum are whose number could not be read; null for none. */
    private var unread: SumRank? = null

    /** What was paid, line by line, what was given back, and the payment the lines above it explain. */
    private val paid = mutableListOf<Long>()
    private var back = 0L
    private var explainedPayment: Long? = null

    /** True when a balance says that a part was not paid, or not here. */
    private var partOwed = false

    /** True below the heading of a table of taxes, whose totals are not the bill's. */
    private var inTaxTable = false

    /** True below a sum of the items or a fare that stands under the total: the bill tells how its total came about. */
    private var inBreakdown = false

    init {
        val named = entries.filter { it.means(LineMeaning.SUM) || it.means(LineMeaning.BALANCE) }.currencies()
        // A total in two currencies: the form's, or the one it was paid in.
        sumCurrency = named.singleOrNull() ?: named.firstOrNull { it == formCurrency }
            ?: entries.filter { it.means(LineMeaning.PAID) }.currencies().singleOrNull()?.takeIf { it in named }
        severalCurrencies = named.size > 1 && sumCurrency == null
        currency = sumCurrency ?: billCurrency ?: formCurrency
    }

    private fun List<BillEntry>.currencies(): List<String> =
        flatMap { entry -> entry.amounts.mapNotNull { it.currency ?: entry.currencyNamed } }.distinct()

    /** The bill's sum, or null when its lines do not agree on one. */
    fun read(): BillSum? {
        if (severalCurrencies) return null
        entries.forEachIndexed(::take)
        return answer()?.let { BillSum(BigDecimal.valueOf(it, MIL_DIGITS).stripTrailingZeros(), sumCurrency) }
    }

    /** The entry's amounts in the bill's currency. */
    private fun BillEntry.printed(): List<Printed> = amounts
        .filter { (it.currency ?: currencyNamed ?: currency) == currency }
        .filter { it.minorIn(currency) != null && it.value < TOO_MUCH }
        .map { Printed(it.value.movePointRight(MIL_DIGITS).longValueExact(), it) }

    // ---- Line by line ----

    private fun take(index: Int, entry: BillEntry) {
        if (entry.amounts.isEmpty() && sum != null && BillWords.namesTaxes(entry.label)) inTaxTable = true
        val meaning = entry.meaning?.meaning
        val printed = entry.printed()
        if (meaning == LineMeaning.SUM) return takeSum(entry, printed, index)
        val last = printed.lastOrNull()
        // "Member offer -150.00" takes from the sum whatever its words are.
        if (last?.money?.negative == true && (meaning == null || meaning == LineMeaning.MORE)) {
            change(LineMeaning.LESS, last.mils, entry)
            return
        }
        when (meaning) {
            LineMeaning.MORE, LineMeaning.LESS -> change(meaning, last?.mils, entry)
            LineMeaning.ROUND -> last?.let { takeRounding(entry, it.mils) }
            LineMeaning.PAID -> last?.let { takePaid(entry, it) }
            // "Return" before anything was paid may be goods taken back, which lower the sum; else it is money given back.
            LineMeaning.CHANGE -> last?.let {
                val goods = paid.isEmpty() && BillWords.mayBeGoodsBack(entry.label)
                if (goods) change(LineMeaning.LESS, it.mils, entry) else back = it.mils
            }
            LineMeaning.BALANCE -> last?.let { takeBalance(entry, it.mils) }
            else -> Unit
        }
    }

    private fun change(meaning: LineMeaning, mils: Long?, entry: BillEntry) {
        if (mils == 0L) return // "Discount 0.00"
        changes += Change(meaning, mils, entry, told = inBreakdown || BillWords.isOnlyTold(entry.label))
    }

    private fun takeSum(entry: BillEntry, printed: List<Printed>, index: Int) {
        val rank = entry.meaning!!.rank
        val now = sum
        val row = if (isOnlyACount(printed, index)) emptyList() else printed.filterNot { it.money.negative || it.mils == 0L }
        if (row.isEmpty()) {
            val notRead = printed.none { it.mils == 0L } && !entry.heading && !entry.counted && BillWords.isBareSum(entry.label)
            if (notRead && rank >= SumRank.TOTAL && (now == null || rank >= now.rank)) unread = rank
            return
        }
        // The row of a tax table that adds up to the sum above ("Total 428.57 10.71 10.71" below 450.00) agrees with it.
        if (now != null && row.size > 1 && isAbout(row.sumOf { it.mils }, now.mils)) return
        val mils = totalOfRow(row)
        if (mils == null) {
            val options = row.map { it.mils } + row.sumOf { it.mils }
            if (now == null || now.rank == SumRank.STEP) unsure = options else if (now.mils !in options) rivals += options
            return
        }
        val next = Sum(mils, entry, rank)
        when {
            isTheTaxesAddedUp(mils) -> Unit
            now == null -> become(next)
            mils == now.mils -> {
                if (rank > now.rank) sum = next
                settled(rank)
            }
            explains(mils) -> become(next)
            isBeforeTax(now, mils, index) || (rank < SumRank.GROSS && now.rank >= SumRank.TOTAL) -> inBreakdown = true
            // Below the money given, only a bill that had no total yet still names one.
            paid.isNotEmpty() && now.rank >= SumRank.TOTAL -> Unit
            isRounded(now.mils, mils) -> become(next)
            inTaxTable && mils <= now.mils && rank <= SumRank.TOTAL -> Unit
            rank >= now.rank && goesTheRightWay(now.mils, mils) -> become(next)
            rank > now.rankBelow() -> become(next)
            rank < now.rankBelow() && mils < now.mils -> Unit
            else -> {
                rivals += if (rivals.isEmpty()) listOf(now.mils, mils) else listOf(mils)
                sum = next
                changes.clear()
            }
        }
    }

    private fun become(next: Sum) {
        sum = next
        rivals.clear()
        settled(next.rank)
    }

    /** The sum so far has everything above in it. */
    private fun settled(rank: SumRank) {
        changes.clear()
        inBreakdown = false
        unsure = emptyList()
        if (unread.let { it != null && rank >= it }) unread = null
    }

    /** A net amount may stand before the tax, so a total below it is as sure. */
    private fun Sum.rankBelow(): SumRank = if (rank == SumRank.BILL && BillWords.isNet(entry.label)) SumRank.TOTAL else rank

    /** "Rounded to 943.00" below 942.82 is the sum itself; "Round off 0.18" is what changes it. */
    private fun takeRounding(entry: BillEntry, mils: Long) {
        val now = sum
        val isTheSum = now != null && isRounded(now.mils, mils)
        if (isTheSum) become(Sum(mils, entry, now!!.rank)) else change(LineMeaning.ROUND, mils, entry)
    }

    private fun takePaid(entry: BillEntry, printed: Printed) {
        if ((sum == null && unsure.isEmpty()) || printed.mils == 0L) return
        if (printed.mils != sum?.mils && printed.money.mayBeAnId(entry)) return
        if (paid.isEmpty() && explains(printed.mils)) explainedPayment = printed.mils
        paid += printed.mils
    }

    /** "VISA **** 4242", "UPI 551203": the last digits of the card or a reference, not what it paid. */
    private fun PrintedMoney.mayBeAnId(entry: BillEntry): Boolean =
        !signed && value.scale() == 0 && value.precision() >= ID_DIGITS && BillWords.isByCard(entry.label)

    /**
     * A balance is what is left to pay after an advance, the bill's total (in America), or the change; when it is what was
     * not paid, or nothing says what was taken off, the amount is the person's to type.
     */
    private fun takeBalance(entry: BillEntry, mils: Long) {
        val now = sum
        val asked = Sum(mils, entry, SumRank.ASKED)
        when {
            mils == 0L -> Unit
            now == null -> if (entry.meaning!!.rank == SumRank.ASKED) {
                val paidBefore = entries.takeWhile { it !== entry }.any { it.means(LineMeaning.PAID) && it.amounts.isNotEmpty() }
                if (paidBefore) partOwed = true else become(asked)
            }
            mils == now.mils -> settled(SumRank.ASKED)
            paid.isEmpty() -> if (explains(mils) || now.rank < SumRank.GROSS) become(asked) else partOwed = true
            (paid + paid.sum()).any { isAbout(it - now.mils, mils) } -> back = mils
            mils < now.mils -> partOwed = true
        }
    }

    // ---- What explains a sum ----

    /** Whether the changes since the sum above, or since the sums above added up, make it [mils]. */
    private fun explains(mils: Long): Boolean {
        val now = sum ?: return false
        val round = changes.filter { it.meaning == LineMeaning.ROUND }.sumOf { it.mils ?: 0L }
        val less = amountsOf(LineMeaning.LESS)
        for (more in amountsOf(LineMeaning.MORE)) for (taken in less) for (off in setOf(0L, round, -round)) {
            val change = more - taken + off
            if (change != 0L && isAbout(now.mils + change, mils)) return true
            if (rivals.isNotEmpty() && isAbout(rivals.sum() + change, mils)) return true
        }
        return false
    }

    /** What the changes of [meaning] may come to: nothing (they are only told), all of them, their printed total, or one. */
    private fun amountsOf(meaning: LineMeaning): Set<Long> {
        val (totals, parts) = changes.filter { it.meaning == meaning && it.mils != null }.partition { it.entry.meaning?.ofAll == true }
        return setOf(0L, parts.sumOf { it.mils!! }, totals.sumOf { it.mils!! }, (parts + totals).sumOf { it.mils!! }) +
            (parts + totals).map { it.mils!! }
    }

    /** "Total 21.42" below CGST 10.71 and SGST 10.71. */
    private fun isTheTaxesAddedUp(mils: Long): Boolean {
        val taxes = changes.filter { it.mils != null && BillWords.namesTaxes(it.entry.label) }
        return taxes.size > 1 && isAbout(taxes.sumOf { it.mils!! }, mils)
    }

    /** A sum that the taxes beside it, above or below, lead back up to [now]: the taxable value in the total. */
    private fun isBeforeTax(now: Sum, mils: Long, index: Int): Boolean {
        val above = amountsOf(LineMeaning.MORE)
        val below = entries.drop(index + 1).takeWhile { !it.means(LineMeaning.SUM) }.filter { it.means(LineMeaning.MORE) }
            .sumOf { it.printed().lastOrNull()?.mils ?: 0L }
        return (above + below + (above.max() + below)).any { it != 0L && isAbout(mils + it, now.mils) }
    }

    /** Whether a line between two sums says why the second is more, or less: its number may not have been read. */
    private fun goesTheRightWay(from: Long, to: Long): Boolean =
        changes.any { it.meaning == if (to > from) LineMeaning.MORE else LineMeaning.LESS }

    /**
     * The total of a row of several numbers: the largest, when the others are how many things were bought, the taxes in it,
     * or what it is made of. Null when another could be the total as well: an old price beside the new one, a gross amount
     * with its discount and what is left, or a taxable value with the tax that comes on top of it.
     */
    private fun totalOfRow(row: List<Printed>): Long? {
        val largest = row.maxOf { it.mils }
        val others = row.filterNot { it.mils == largest || it.money.mayBeACount }.map { it.mils }
        if (others.isEmpty()) return largest
        if (others.size > 1 && isAbout(others.sum(), largest)) {
            // Of a taxable value and its tax, the tax is one of the rates there are; a discount of a gross amount is not.
            val rest = others.max()
            return largest.takeIf { it == row.last().mils || rest != row.last().mils || isATaxOf(largest - rest, rest) }
        }
        return largest.takeIf { others.all { it * SMALL_PART <= largest } && !isATaxOf(others.sum(), largest) }
    }

    /** "Total 3" right below a price of 240.00: how many things were bought, and what they cost was not read. */
    private fun isOnlyACount(printed: List<Printed>, index: Int): Boolean {
        val most = printed.maxOfOrNull { it.mils } ?: return false
        return printed.all { it.money.mayBeACount } && changes.isEmpty() && entries.take(index).any { above ->
            !above.means(LineMeaning.OTHER) && above.printed().any { it.money.value.scale() > 0 && it.mils > most }
        }
    }

    /** Whether [tax] is [value] times one of the rates of tax. */
    private fun isATaxOf(tax: Long, value: Long): Boolean = TAX_PERCENTS.any { abs(tax * 100 - value * it) * 20 <= value }

    /** The same amount, but for a coin nobody has, or rounded to whole rupees. */
    private fun isAbout(worked: Long, printed: Long): Boolean = abs(worked - printed) <= SMALL_COIN || isRounded(worked, printed)

    private fun isRounded(from: Long, to: Long): Boolean = to % ONE == 0L && abs(from - to) < ONE

    // ---- The answer ----

    private fun answer(): Long? {
        val now = sum
        // What was really paid: a payment, or all of them, without the money given back.
        val nets = (paid + paid.sum()).map { it - back }.filter { it > 0 }
        return when {
            partOwed -> null
            now == null || now.rank == SumRank.STEP || unsure.isNotEmpty() ->
                unsure.distinct().singleOrNull { it in nets } ?: explainedPayment?.takeIf { unsure.isEmpty() } ?: lonePayment()
            rivals.isNotEmpty() -> rivals.distinct().singleOrNull { it in nets }
            now.mils in nets -> now.mils
            paid.isNotEmpty() -> paidFor(now, nets)
            unread != null || isLeftOpen(now) -> null
            else -> roundedOff(now) ?: now.mils
        }
    }

    /** 449.30 with "Round off -0.30" below it and no sum after: 449.00, when that is what makes it whole. */
    private fun roundedOff(now: Sum): Long? {
        val off = changes.singleOrNull { it.meaning == LineMeaning.ROUND }?.mils ?: return null
        return listOf(now.mils - off, now.mils + off).singleOrNull { off < ONE && now.mils % ONE != 0L && it % ONE == 0L }
    }

    /** The amount when what was paid is not the sum itself. */
    private fun paidFor(now: Sum, nets: List<Long>): Long? {
        nets.firstOrNull { isRounded(now.mils, it) }?.let { return it }
        if (back > 0) return nets.firstOrNull(::explains)
        explainedPayment?.let { return it }
        if (now.rank < SumRank.TOTAL) return lonePayment()
        // More was given than the bill comes to: cash, whose change was not read. Less, or more by card, contradicts it.
        val byCard = entries.filter { it.means(LineMeaning.PAID) && it.amounts.isNotEmpty() }.all { BillWords.isByCard(it.label) }
        return now.mils.takeIf { paid.sum() > now.mils && !byCard && unread == null }
    }

    /** Whether the lines below the last sum change it, and what it came to then could not be read. */
    private fun isLeftOpen(now: Sum): Boolean {
        val after = changes.filter { it.mils != null && it.mils < now.mils && !it.told && it.meaning != LineMeaning.ROUND }
        val (taxes, others) = after.partition { BillWords.namesTaxes(it.entry.label) }
        // A tax that is in the sum is told below it; one that comes on top is a rate of the sum itself.
        if (isATaxOf(taxes.sumOf { it.mils!! }, now.mils)) return true
        return when {
            now.rank <= SumRank.TOTAL -> others.isNotEmpty()
            // Below a "Grand Total" a discount is told as often as it is taken off.
            else -> others.any {
                it.meaning == LineMeaning.MORE || BillWords.isPartPayment(it.entry.label) || it.entry.amounts.last().negative
            }
        }
    }

    /** "Total Paid" on a bill with no other sum, less the change; or "Total Outstanding" with no older debt in it. */
    private fun lonePayment(): Long? {
        fun amountsOf(meaning: LineMeaning, which: (BillEntry) -> Boolean) =
            entries.filter { it.means(meaning) && which(it) }.mapNotNull { it.printed().lastOrNull()?.mils }.distinct()
        val payments = amountsOf(LineMeaning.PAID) { it.meaning!!.ofAll && !BillWords.isCash(it.label) }
        if (payments.isNotEmpty()) {
            val change = amountsOf(LineMeaning.CHANGE) { true }.singleOrNull() ?: 0L
            return payments.singleOrNull()?.minus(change)?.takeIf { it > 0 }
        }
        val owed = amountsOf(LineMeaning.OTHER) { it.meaning!!.ofAll }
        return owed.singleOrNull()?.takeIf { entries.none { BillWords.isAnOldDebt(it.label) } }
    }

    private companion object {
        const val MIL_DIGITS = 3

        /** No bill comes to this; a longer number is an id. */
        val TOO_MUCH: BigDecimal = BigDecimal.TEN.pow(10)

        /** One rupee, euro or dollar, in thousandths. */
        const val ONE = 1000L

        /** The smallest coin some countries still use, in thousandths. */
        const val SMALL_COIN = 50L

        /** Beside a total, a number of a quarter of it or less may be its tax. */
        const val SMALL_PART = 4L
        const val ID_DIGITS = 4

        /** The rates of tax a bill is likely to show. */
        val TAX_PERCENTS = listOf(3L, 5L, 7L, 8L, 9L, 10L, 12L, 15L, 18L, 19L, 28L, 40L)
    }
}
