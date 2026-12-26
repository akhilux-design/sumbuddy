package com.expenses.app.photo

import java.math.BigDecimal
import kotlin.math.abs

/** What a bill comes to: [value] in [currency] (null when the bill's lines name none). */
internal class BillSum(val value: BigDecimal, val currency: String?)

/**
 * The amount of a bill: the last sum it comes to, after discounts, taxes, wallets and credits.
 *
 * The bill is read top to bottom, and it has to add up. A sum replaces the one above it only when the lines between them
 * lead from one to the other (450.00, a discount of 50.00, 400.00), or when all that stands above adds up to it. A sum they do
 * not lead to contradicts the one above, whatever its words are: one of the two was misread, or belongs to another bill.
 * Then only what was paid can tell which one it is.
 *
 * A number decides only as far as it is sure to be money of this bill. The 7 of "Exchange within 7 days" and the total of a
 * tax table may agree with a sum, never contradict it.
 *
 * The amount stays empty when the sums contradict each other and no payment decides; when lines below the last sum change it
 * and what it came to then is not printed; when a last sum could not be read; and when less was paid than the bill comes to.
 */
internal class BillTotal(entries: List<BillEntry>, formCurrency: String, billCurrency: String?) {
    /** One number of a line, in thousandths, so every currency adds up in whole numbers. */
    private class Printed(val mils: Long, val number: BillNumber) {
        val money: PrintedMoney get() = number.money
    }

    /** A label with its numbers in the bill's currency; [at] is its place in the bill. */
    private inner class Line(val entry: BillEntry, val at: Int) {
        val label: String get() = entry.label
        val numbers: List<Printed> = entry.numbers
            .filter { (it.money.currency ?: entry.currencyNamed ?: currency) == currency }
            .filter { it.money.minorIn(currency) != null && it.money.value < TOO_MUCH }
            .map { Printed(it.money.value.movePointRight(MIL_DIGITS).longValueExact(), it) }

        /** The number the line is about: its last, but never the 7 of "within 7 days". */
        private val printed: Printed? = numbers.filterNot { it.number.worded }.let { row ->
            // "Delivery fee 0.00 25.00": the old price beside the new one.
            row.firstOrNull { it.mils == 0L && it.money.looksLikeMoney && entry.means(LineMeaning.MORE) && !BillWords.namesTaxes(label) } ?: row.lastOrNull()
        }
        val mils: Long get() = printed?.mils ?: 0L
        val money: PrintedMoney? get() = printed?.money
        val isNegative: Boolean get() = money?.negative == true

        val meaning: LineMeaning? by lazy {
            when {
                // "Member offer -150.00" takes from the sum whatever its words are.
                isNegative && (entry.meaning == null || entry.means(LineMeaning.MORE) || (entry.means(LineMeaning.OTHER) && isSure)) -> LineMeaning.LESS
                BillWords.isBill(label) && money?.looksLikeMoney == true -> LineMeaning.SUM
                isAnItem -> null
                else -> entry.meaning?.meaning
            }
        }

        /**
         * True when the words of a bill are part of a thing's name: nothing is given back before anything was paid ("Oil Change
         * 1,200.00") nor paid before there was a sum ("Greeting Card"), nobody rounds by that much ("Round Neck Tee 399.00"), and
         * no balance is left of nothing ("Balance Bike").
         */
        private val isAnItem: Boolean
            get() = BillWords.hasOtherWords(label) && when (entry.meaning?.meaning) {
                LineMeaning.CHANGE -> paidBefore(this).isEmpty()
                LineMeaning.ROUND -> mils >= TEN * ONE
                LineMeaning.PAID -> !BillWords.saysPaid(label) && lines.take(at).none { it.meaning == LineMeaning.SUM } &&
                    lines.drop(at).any { it.entry.means(LineMeaning.SUM) }
                LineMeaning.BALANCE -> lines.take(at).none { it.meaning == LineMeaning.SUM || it.meaning == LineMeaning.PAID }
                else -> false
            }

        /** What the row's item costs: "2 x 40.00" is 80.00. */
        val cost: Long get() = printed?.let { it.mils * it.number.times } ?: 0L
        val rank: SumRank get() = if (entry.means(LineMeaning.SUM) || entry.means(LineMeaning.BALANCE)) entry.meaning!!.rank else SumRank.BILL

        /** True when the number is money of this bill: printed as its sums are, on a line that holds for every bill. */
        val isSure: Boolean get() = !BillWords.isACondition(label) && (money?.looksLikeMoney == true || !sumsHavePaise)

        /** True when a discount, fee or tax is only told: savings, what is in the total already, the total of all discounts. */
        val isTold: Boolean = BillWords.isOnlyTold(label) || entry.meaning?.ofAll == true || (BillWords.isCashback(label) && !isNegative)

        val isATax: Boolean get() = meaning == LineMeaning.MORE && BillWords.namesTaxes(label)

        /** True for money on a line whose words say nothing about the bill's sum: an item, or an extra nobody knows. */
        val isUnknown: Boolean get() = meaning == null && isSure && mils != 0L
    }

    /** What the bill comes to at a line: one value, or several when its row does not say which. */
    private class Sum(val values: List<Long>, val rank: SumRank, val from: Int, val last: Int, val row: Int, val isAside: Boolean) {
        val value: Long? get() = values.singleOrNull()
    }

    /** The currency the bill's sums name, or null; [currency] is the one its unsigned numbers are in. */
    private val sumCurrency: String?
    private val currency: String

    /** True for a bill with sums in several currencies that does not say in which it was paid. */
    private val severalCurrencies: Boolean

    /** True when the bill's sums are printed with paise: then a bare 7 is no money. */
    private val sumsHavePaise: Boolean
    private val lines: List<Line>

    /** The sums that stand so far: one, or several that contradict each other. */
    private var sums: List<Sum> = emptyList()

    /** How sure the words of a sum are whose number could not be read; null for none. */
    private var unread: SumRank? = null

    /** The line of that sum. */
    private var unreadAt = 0

    /** What was given back, and what a "Balance" below the money given may be: given back or still owed. */
    private var back = 0L
    private var maybeBack = 0L

    /** True when a balance says that a part was not paid, or not here. */
    private var partOwed = false

    /** The line from which on the bill's total stands above a table of taxes, or above how it came about. */
    private var taxTableFrom = Int.MAX_VALUE
    private var breakdownFrom = Int.MAX_VALUE

    /** The last total of a list of fees or discounts below the bill's total: they are told there, not added to it. */
    private var listedUpTo = 0

    init {
        val named = entries.filter { it.means(LineMeaning.SUM) || it.means(LineMeaning.BALANCE) }
        val currencies = named.currencies()
        // A total in two currencies: the form's, or the one it was paid in.
        sumCurrency = currencies.singleOrNull() ?: currencies.firstOrNull { it == formCurrency }
            ?: entries.filter { it.means(LineMeaning.PAID) }.currencies().singleOrNull()?.takeIf { it in currencies }
        severalCurrencies = currencies.size > 1 && sumCurrency == null
        currency = sumCurrency ?: billCurrency ?: formCurrency
        // The total of the taxes may have paise on a bill in whole rupees.
        val single = named.filter { entry -> entry.amounts.isNotEmpty() && entry.amounts.count { !it.mayBeACount } <= 1 }
            .ifEmpty { entries.filter { it.numbers.size == 1 } }
        val amounts = single.flatMap { entry -> entry.amounts.map { it.value } }
        sumsHavePaise = amounts.any { it.scale() >= 2 && it * BigDecimal(SMALL_PART) >= amounts.max() }
        lines = entries.mapIndexed { i, entry -> Line(entry, i) }
    }

    private fun List<BillEntry>.currencies(): List<String> =
        flatMap { entry -> entry.amounts.mapNotNull { it.currency ?: entry.currencyNamed } }.distinct()

    /** The bill's sum, or null when its lines do not agree on one. */
    fun read(): BillSum? {
        if (severalCurrencies) return null
        lines.forEach(::take)
        return answer()?.let { BillSum(BigDecimal.valueOf(it, MIL_DIGITS).stripTrailingZeros(), sumCurrency) }
    }

    // ---- Line by line ----

    private fun take(line: Line) {
        if ((hasATotal() || unread != null) && line.entry.numbers.isEmpty()) {
            if (BillWords.headsATaxTable(line.label, inColumns = line.entry.heading)) taxTableFrom = minOf(taxTableFrom, line.at)
            if (BillWords.headsABreakdown(line.label)) breakdownFrom = minOf(breakdownFrom, line.at)
        }
        when (line.meaning) {
            LineMeaning.SUM -> takeSum(line)
            LineMeaning.BALANCE -> takeBalance(line)
            LineMeaning.ROUND -> takeRounded(line)
            LineMeaning.CHANGE -> if (line.isSure && line.mils > 0 && !isGoodsBack(line)) back = line.mils
            // "Refund" below the money given is the change.
            LineMeaning.LESS -> if (line.isSure && line.mils > 0 && BillWords.isRefund(line.label) && paidBefore(line).isNotEmpty()) back = line.mils
            null, LineMeaning.OTHER -> if (isWhatChangesLeave(line)) {
                sums = listOf(sumOf(listOf(line.mils), line, maxOf(sums.single().rank, SumRank.TOTAL)))
            }
            else -> Unit
        }
    }

    /**
     * "Bill Amount 1,240.00", "Discount 124.00", "Net Arnount 1,116.00": a line that is just what the bill comes to after what was
     * taken off and added above it is that sum, whatever its words are. So is one that a sum on the way or a fare comes to with all
     * that is printed below it ("Fare 500", "Reservation 40", "Tctal 540").
     */
    private fun isWhatChangesLeave(line: Line): Boolean {
        val now = sums.singleOrNull() ?: return false
        val changes = changesOf(linesBetween(now.last, line.at))
        val left = now.value?.plus(changes) ?: return false
        val extras = if (now.rank < SumRank.GROSS) linesBetween(now.last, line.at).filter { it.isUnknown }.sumOf { it.cost } else 0L
        return line.isSure && line.mils != 0L && listOf(changes to left, extras to left + extras)
            .any { (more, sum) -> more != 0L && (line.mils == sum || isRounded(sum, line.mils)) }
    }

    private fun hasATotal(): Boolean = sums.any { it.rank >= SumRank.GROSS }

    /** "Return" before anything was paid may be goods taken back, which lower the sum; else it is money given back. */
    private fun isGoodsBack(line: Line): Boolean = BillWords.mayBeGoodsBack(line.label) && paidBefore(line).isEmpty()

    private fun takeSum(line: Line) {
        val values = valuesOf(line)
        val value = values.singleOrNull() ?: values.filter { isBackedUp(it, line) }.distinct().singleOrNull()
        when {
            value != null -> takeSum(value, line)
            sums.singleOrNull()?.value.let { it != null && it in values } -> Unit
            values.isNotEmpty() -> if (hasATotal()) {
                breakdownFrom = minOf(breakdownFrom, line.at)
                noteUnread(line)
            } else {
                sums = sums + sumOf(values, line)
            }
            else -> noteUnread(line)
        }
    }

    private fun takeSum(value: Long, line: Line) {
        val now = sums.singleOrNull()
        when {
            hasATotal() && isWhatWasGiven(value, line) -> return
            !hasATotal() && isNetOfTaxes(value, line) -> return
            now != null && now.rank >= SumRank.GROSS && isATableRow(value, now, line) -> return
            now != null && value in now.values && now.rank == SumRank.STEP && isChangedBetween(now, value, line) -> sums = sums + sumOf(listOf(value), line)
            now != null && value in now.values ->
                sums = listOf(Sum(listOf(value), maxOf(now.rank, line.rank), now.from, line.at, line.entry.row, isAside = false))
            isInTaxTable(line) && (unread != null || !addsTaxesTo(value, line)) -> return
            leadsTo(value, line) -> sums = listOf(Sum(listOf(value), line.rank, line.at, line.at, line.entry.row, isAside = false))
            isALostPoint(value, line) || isACount(value, line) -> return noteUnread(line)
            isTotalOfChanges(value, line) -> {
                listedUpTo = line.at
                return
            }
            isToldBelow(value, line) -> return
            sums.all { (it.isAside && line.rank > SumRank.AMOUNT) || it.isACountBeside(line) } ->
                sums = listOf(sumOf(listOfNotNull(value, aDigitOff(value, line)), line))
            else -> sums = sums + sumOf(listOf(value), line)
        }
        if (unread.let { it != null && line.rank >= it }) unread = null
    }

    /**
     * "VAT 5.25", "NET 26.25": what is left after a discount, or what the bill was before its taxes. Below a tax or below more money
     * than that, the rest of the bill has to say.
     */
    private fun isNetOfTaxes(value: Long, line: Line): Boolean = BillWords.isNetAlone(line.label) && !isBackedUp(value, line) &&
        lines.take(line.at).any { it.isSure && (it.mils > value || it.isATax && it.mils != 0L) }

    /** "Item total 522.00", "Offer -100.00", "Total 522.00": the same number twice, though something was taken off or added between. */
    private fun isChangedBetween(now: Sum, value: Long, line: Line): Boolean {
        val between = linesBetween(now.last, line.at)
        return changesOf(between) != 0L &&
            (isATaxOf(taxesOf(between), value) || between.any { it.meaning == LineMeaning.LESS && it.isNegative && it.isSure && !it.isTold })
    }

    /** What the items above [line] cost, with the taxes and discounts between, before any rounding. */
    private fun itemsAbove(line: Line, withCounts: Boolean = false): Long =
        itemRows(line).sumOf { (amountOfRow(it) ?: 0L) * if (withCounts) countOfRow(it) else 1 } + changesOf(lines.take(line.at))

    /** [itemsAbove] with the rows as things whose words may be a thing's name ("Leather Wallet 899.00"). */
    private fun thingsAbove(line: Line): Long = itemRows(line).sumOf { row -> amountOfRow(row) ?: thingOfRow(row) ?: changesOf(rows[row].orEmpty()) }

    private fun itemRows(line: Line): List<Int> = (0 until line.entry.row).filter { row -> sums.none { it.row == row } }

    /** What the discounts, taxes and fees of [lines] come to that are sure to be taken off or added. */
    private fun changesOf(lines: List<Line>): Long =
        lines.filter { isChange(it) && it.isSure && !it.isTold }.sumOf { if (it.meaning == LineMeaning.LESS) -it.mils else it.mils }

    /**
     * What the items come to when [value] is that but for one digit read wrongly, lost or put in: 450.00 for "Total 480.00" or
     * "Total 45.00" below 350.00 and 100.00. One was misread, unless the bill itself explains the difference: then null.
     */
    private fun aDigitOff(value: Long, line: Line): Long? {
        val items = itemsAbove(line)
        // "Room rent 4,000.00" may be a sum on the way as well as the first item.
        val all = listOfNotNull(items, thingsAbove(line), belowHeading(value, line)) + sums.filter { it.isAside }.mapNotNull { it.value }.map { it + items }
        if (all.any { isAbout(it, value) } || addsUpAbove(value, line.entry.row) || isAbout(itemsAbove(line, withCounts = true), value)) return null
        return all.firstOrNull { it > 0 && isADigitOff(value, it) && !isExplained(value - it, line) }
    }

    /** What all above [line] comes to without the small bare numbers at its top ("Class 8" above "Tuition fee 1,500"), or null without such. */
    private fun belowHeading(value: Long, line: Line): Long? {
        val above = lines.take(line.at)
            .filter { it.mils != 0L && it.isSure && it.meaning != LineMeaning.OTHER && it.meaning != LineMeaning.ROUND }
        val prices = above.dropWhile { it.money!!.mayBeACount && it.mils * TEN < value }
        return if (prices.size < above.size) prices.sumOf { if (it.meaning == LineMeaning.LESS) -it.mils else it.cost } else null
    }

    private fun isADigitOff(value: Long, worked: Long): Boolean {
        val rounded = (worked + ONE / 2) / ONE * ONE
        return abs(worked - value) > ONE && (BillWords.isOneOff("$value", "$worked") || BillWords.isOneOff("$value", "$rounded"))
    }

    /**
     * Whether [difference], between a total and its items, is printed too: in a row that seemed to be no item ("Late fee 100.00"),
     * as fees below the total, as a thing given free, or as goods taken back that seemed to be an item ("Oil return 200.00").
     */
    private fun isExplained(difference: Long, line: Line): Boolean = isSame(changesOf(linesBelow(line)), difference) || lines.take(line.at).any {
        val isNoItem = amountOfRow(it.entry.row) == null && !isChange(it) && it.money?.looksLikeMoney == true
        isNoItem && isSame(it.mils, abs(difference)) || BillWords.namesNoPrice(it.label) && isSame(-it.cost, difference) ||
            BillWords.mayBeGoodsBack(it.label) && isSame(-2 * it.cost, difference)
    }

    private fun sumOf(values: List<Long>, line: Line, rank: SumRank = line.rank): Sum =
        Sum(values, rank, line.at, line.at, line.entry.row, isAside = BillWords.isATaxBase(line.label))

    /** "Rounded off 211.00" below 211.20: the rounded sum, not what the rounding came to. */
    private fun takeRounded(line: Line) {
        val now = sums.singleOrNull()?.value
        val isTheSum = line.mils >= TEN * ONE || (now != null && isAbout(now, line.mils))
        if (isTheSum && line.isSure && !line.isNegative) takeSum(line.mils, line)
    }

    /** A last sum that is named and not read: "To Pay" with nothing beside it. Not a heading, nor "Total 3 items". */
    private fun noteUnread(line: Line) {
        val isASum = !line.entry.heading && !line.entry.counted && line.numbers.none { it.mils == 0L } && BillWords.isBareSum(line.label)
        val isLast = sums.none { it.rank > line.rank } || linesBetween(sums.last().last, line.at).any { it.mils != 0L && it.isSure && isChange(it) }
        if (isASum && line.rank >= SumRank.TOTAL && isLast && taxTableFrom > line.at) {
            unread = line.rank
            unreadAt = line.at
        }
    }

    /**
     * What the numbers of a sum's row may say it is: one value mostly; several for an old price beside the new one, a gross
     * amount with its discount and what is left, or a taxable value with the tax that comes on top; none when it was not read.
     */
    private fun valuesOf(line: Line): List<Long> {
        val row = line.numbers.filterNot { it.money.negative || it.mils == 0L || (it.number.worded && it.money.mayBeACount) }
        val largest = row.maxOfOrNull { it.mils } ?: return emptyList()
        // "482.14 57.86 54000": the point of the largest was not read.
        val withPaise = row.filter { it.money.value.scale() >= 2 }
        val isLargestBare = row.any { it.mils == largest && !it.money.looksLikeMoney }
        if (isLargestBare && withPaise.isNotEmpty() && withPaise.all { it.mils * HUNDRED <= largest }) return emptyList()
        val last = row.last()
        last.number.joined?.let { return joinedOr(last.mils, it.movePointRight(MIL_DIGITS).longValueExact(), line) }
        last.money.apart?.let { return joinedOr(it.movePointRight(MIL_DIGITS).longValueExact(), last.mils, line) }
        // How many things were bought is no part of the sum.
        val others = row.filterNot { it.mils == largest || it.money.mayBeACount }.map { it.mils }
        val rest = others.sum()
        return when {
            others.isEmpty() -> listOf(largest)
            // Its parts and their sum. When the largest comes first and the next largest last, either may be what was paid.
            others.size > 1 && isAbout(rest, largest) ->
                if (last.mils == largest || last.mils != others.max()) listOf(largest) else listOf(largest, last.mils)
            others.all { it * SMALL_PART <= largest } && !isATaxOf(rest, largest) -> listOf(largest)
            else -> (row.map { it.mils } + (largest + rest)).distinct()
        }
    }

    /** "Total 1 276.00": [joined] (1,276.00) when the bill leads there, one thing for [mils] when what stands above comes to that. */
    private fun joinedOr(mils: Long, joined: Long, line: Line): List<Long> = when {
        isBackedUp(joined, line) -> listOf(joined)
        isAbout(itemsAbove(line), mils) || isAbout(thingsAbove(line), mils) -> listOf(mils)
        else -> listOf(mils, joined)
    }

    /** A sum below the bill's total that only tells how the total came about: a step on the way, the value before tax. */
    private fun isToldBelow(value: Long, line: Line): Boolean {
        val total = sums.singleOrNull()?.takeIf { it.rank >= SumRank.GROSS } ?: return false
        val isAStep = line.rank < SumRank.GROSS || (value < total.values.max() && isBeforeTax(value, total, line))
        if (isAStep) breakdownFrom = minOf(breakdownFrom, line.at)
        return isAStep
    }

    /**
     * "Total 121.16" below a bill's total and taxes of 32.38 and 88.78: what those taxes, fees or discounts come to, printed as
     * a list of their own. So it is when the bill's total is there and was not read. Not when it is what the bill would come to
     * with them but for a digit: then the last total was misread.
     */
    private fun isTotalOfChanges(value: Long, line: Line): Boolean {
        if (line.rank > SumRank.TOTAL) return false
        val total = sums.singleOrNull()?.value
        val from = if (total != null) sums.single().last else if (unread != null) unreadAt else return false
        val between = linesBetween(from, line.at).asReversed()
        return listOf(LineMeaning.MORE to 1, LineMeaning.LESS to -1).any { (meaning, sign) ->
            between.filter { it.meaning == meaning && it.isSure }.runningFold(0L) { added, it -> added + it.mils }.any { it != 0L && isSame(it, value) } &&
                (total == null || !BillWords.isOneOff("$value", "${total + sign * value}"))
        }
    }

    /** The total of a tax table below the bill's own. */
    private fun isInTaxTable(line: Line): Boolean = taxTableFrom < line.at && line.rank <= SumRank.TOTAL

    /** "Total 1,180.00" below a total of 1,000.00 and taxes of 90.00 and 90.00: the bill goes on after all. */
    private fun addsTaxesTo(value: Long, line: Line): Boolean {
        val total = sums.singleOrNull() ?: return false
        val taxes = linesBetween(total.last, line.at).filter { it.meaning == LineMeaning.MORE }.sumOf { it.mils }
        return taxes > 0 && total.values.any { isAbout(it + taxes, value) }
    }

    /** "Total 500.00" below cash of 500.00. */
    private fun isWhatWasGiven(value: Long, line: Line): Boolean = paidBefore(line).map { it.mils }.let { value in it || value == it.sum() }

    /** "Total 5,000.00 450.00 450.00 900.00" below a total of 5,900.00: the row has its own taxes, and they lead to that total. */
    private fun isATableRow(value: Long, total: Sum, line: Line): Boolean {
        val others = line.numbers.filter { it.mils != value && !it.money.mayBeACount }.map { it.mils }
        return (others + others.runningFold(0L, Long::plus)).any { it != 0L && value + it in total.values }
    }

    private fun isBeforeTax(value: Long, total: Sum, line: Line): Boolean =
        total.values.any { reaches(value, it, linesBetween(total.last, line.at)) || reaches(value, it, linesBelow(line)) }

    private fun isChange(line: Line): Boolean = line.meaning == LineMeaning.MORE || line.meaning == LineMeaning.LESS

    /** "Total 58800" below prices with paise that come to 588.00: more than ten times all that stands above. */
    private fun isALostPoint(value: Long, line: Line): Boolean {
        val items = (0 until line.entry.row).mapNotNull { amountOfRow(it) ?: thingOfRow(it) }
        val pricesHavePaise = lines.take(line.at).any { (it.meaning == null || BillWords.hasOtherWords(it.label)) && it.money?.value?.scale() == 2 }
        return line.money?.value?.scale() == 0 && pricesHavePaise && items.isNotEmpty() && value >= items.sum() * TEN &&
            !isAbout(itemsAbove(line, withCounts = true), value)
    }

    /**
     * "Total 3" below or beside a price of 240.00, or below one of 240: how many things were bought, and their cost was not read.
     * A "Return Fare 354" below 1,879 counts nothing.
     */
    private fun isACount(value: Long, line: Line): Boolean = line.rank > SumRank.AMOUNT && line.numbers.all { it.money.mayBeACount } && lines.any {
        val isAbove = it.at < line.at && it.meaning != LineMeaning.OTHER
        val isBeside = it.at > line.at && it.entry.row == line.entry.row
        it.mils > value && ((isAbove || isBeside) && it.money!!.looksLikeMoney || isAbove && value < TEN * ONE && it.mils > value * TEN)
    }

    /** "Total bags 3" above "Total 450.00": a sum that is no money beside one that is. */
    private fun Sum.isACountBeside(line: Line): Boolean =
        lines[last].numbers.all { it.money.mayBeACount && it.mils < ONE * HUNDRED } && line.money?.looksLikeMoney == true

    /**
     * A balance is what is left to pay after an advance, the bill's total (in America), or the change; when it is what was
     * not paid, or nothing says what was taken off, the amount is the person's to type.
     */
    private fun takeBalance(line: Line) {
        if (!line.isSure || line.numbers.isEmpty()) return noteUnread(line)
        if (line.mils == 0L) return
        val now = sums.singleOrNull()
        val paid = paidBefore(line).map { it.mils }
        when {
            now != null && line.mils in now.values -> sums = listOf(Sum(listOf(line.mils), SumRank.ASKED, now.from, line.at, line.entry.row, isAside = false))
            paid.isEmpty() && leadsTo(line.mils, line) -> sums = listOf(sumOf(listOf(line.mils), line, SumRank.ASKED))
            paid.isEmpty() && sums.isEmpty() && line.rank == SumRank.ASKED -> sums = listOf(sumOf(listOf(line.mils), line))
            now?.value != null && (paid + paid.sum()).any { isAbout(it - now.value!!, line.mils) } -> back = line.mils
            paid.isEmpty() || (hasATotal() && now?.value != null && line.mils < now.value!!) -> partOwed = true
            else -> maybeBack = line.mils
        }
    }

    // ---- What leads to a sum ----

    /** Whether the bill's lines above [line] lead from a sum above to [value]. */
    private fun leadsTo(value: Long, line: Line): Boolean {
        // A discount may be printed above the sum it is taken from.
        fun discountsAbove(sum: Int) =
            if (linesBetween(sum, line.at).any(::isChange)) 0L else lines.take(sum).filter { it.meaning == LineMeaning.LESS && it.isSure }.sumOf { it.mils }
        val starts = sums.flatMap { sum -> sum.values.map { it to sum.from } }
        val together = sums.takeIf { it.size > 1 && it.all { sum -> sum.value != null } }?.let { it.sumOf { sum -> sum.value!! } to it.first().from }
        return (starts + listOfNotNull(together)).any { (start, from) ->
            reaches(start, value, linesBetween(from, line.at)) || isSame(start - discountsAbove(from), value) ||
                (taxTableFrom > line.at && linesBetween(from, line.at).let {
                    reachesWithUnknown(start, value, it, lines.take(line.at)) || reachesWithout(start, value, it, line)
                })
        } || (sums.isNotEmpty() && addsUpAbove(value, line.entry.row))
    }

    private fun linesBetween(from: Int, to: Int): List<Line> = lines.subList(from + 1, to)

    private fun linesBelow(line: Line): List<Line> = lines.drop(line.at + 1).takeWhile { it.meaning != LineMeaning.SUM }

    /** Whether the discounts, fees, taxes and rounding of [between] make [to] of [from]. */
    private fun reaches(from: Long, to: Long, between: List<Line>): Boolean {
        val round = roundingOf(between)
        val isDown = between.any { it.meaning == LineMeaning.ROUND && it.isNegative }
        val less = amountsOf(LineMeaning.LESS, between)
        for (more in amountsOf(LineMeaning.MORE, between)) for (taken in less) for (off in setOf(0L, -round, if (isDown) 0L else round)) {
            // What the rounding came to is printed, or nobody rounded it.
            if (if (round == 0L) isAbout(from + more - taken, to) else isSame(from + more - taken + off, to)) return true
        }
        return false
    }

    /** "Round off 0.30"; not "Rounded to 943.00". */
    private fun roundingOf(between: List<Line>): Long = between.filter { it.meaning == LineMeaning.ROUND && it.mils < TEN * ONE }.sumOf { it.mils }

    /** What the lines of [meaning] may come to: the sure ones, all of them, or their printed total; nothing when they are only told. */
    private fun amountsOf(meaning: LineMeaning, between: List<Line>): Set<Long> {
        val changes = between.filter { line ->
            line.mils != 0L && (line.isSure || line.money!!.looksLikeMoney || !BillWords.isACondition(line.label)) &&
                (line.meaning == meaning || (meaning == LineMeaning.LESS && line.meaning == LineMeaning.CHANGE && isGoodsBack(line)))
        }
        val (totals, parts) = changes.partition { it.entry.meaning?.ofAll == true }
        val total = totals.sumOf { it.mils }
        val sure = parts.filter { it.isSure }.sumOf { it.mils }
        val all = setOf(sure, parts.sumOf { it.mils }, total, sure + total)
        return if (parts.any { it.isSure && !it.isTold }) all - 0L else all + 0L
    }

    /**
     * Whether [to] is [from] with all changes of [between] and what nobody knows there: all extras ("Reservation 40.00", "Catering
     * 185.00"), one of them, or an old debt, which may be printed anywhere [above].
     */
    private fun reachesWithUnknown(from: Long, to: Long, between: List<Line>, above: List<Line> = between): Boolean {
        val known = from + changesOf(between)
        val unknown = between.filter { it.isUnknown }.map { it.cost }
        val debts = above.filter { BillWords.isAnOldDebt(it.label) && it.mils != 0L }.map { it.mils }
        return (unknown + debts + unknown.sum()).any { it != 0L && isAbout(known + it, to) }
    }

    /**
     * Whether the sum [to] of [line] is [from] without one number of [between] that nobody knows ("Member benefit 50.00"). A "Total"
     * or "NET" may be what the bill was before its taxes, when that number is just the tax of [to]. And never for a payment: what is
     * missing from one may as well have been paid in another way.
     */
    private fun reachesWithout(from: Long, to: Long, between: List<Line>, line: Line): Boolean {
        val known = from + changesOf(between)
        val mayBeBeforeTax = line.rank <= SumRank.TOTAL || BillWords.isNetAlone(line.label)
        return between.any { it.isUnknown && isAbout(known - it.cost, to) && !(mayBeBeforeTax && isATaxOf(it.cost, to)) }
    }

    /**
     * Whether the rows right above [row] add up to [value], items alone or with the discounts and taxes between them: two rows
     * or more, and every sum so far, as an item with "Total" in its name ("Total Care Toothpaste") or a price ("Onward Fare").
     */
    private fun addsUpAbove(value: Long, row: Int): Boolean {
        // Without and with the rows whose words may be a thing's name ("Leather Wallet 899.00") as things.
        val items = longArrayOf(0L, 0L)
        val changes = longArrayOf(0L, 0L)
        var count = 0
        val sumRows = sums.map { it.row }
        val sumsAreItems = sums.all { it.rank == SumRank.AMOUNT || BillWords.hasOtherWords(lines[it.from].label) }
        for (above in row - 1 downTo 0) {
            val item = amountOfRow(above)
            val change = changesOf(rows[above].orEmpty())
            val thing = item ?: thingOfRow(above)
            if (thing == null && change == 0L) continue
            count++
            items[0] += item ?: 0L
            changes[0] += change
            items[1] += thing ?: 0L
            if (thing == null || item != null) changes[1] += change
            if (count > 1 && sumRows.all { it >= above } &&
                (0..1).any { items[it] != 0L && (isSame(items[it], value) || (sumsAreItems && isSame(items[it] + changes[it], value))) }
            ) return true
        }
        return false
    }

    private val rows: Map<Int, List<Line>> by lazy { lines.groupBy { it.entry.row } }

    /** What the item of a row costs: its last number, when the row has no words of a bill but a sum's. */
    private fun amountOfRow(row: Int): Long? {
        val cells = rows[row].orEmpty()
        sums.firstOrNull { it.row == row }?.let { return it.value }
        return cells.lastOrNull { it.mils != 0L }?.takeIf { cells.all { cell -> cell.meaning == null } && it.isSure }?.cost
    }

    /** What a row's thing costs when the words of a bill in it may be a part of its name: "Leather Wallet", "Call Bell", "Rate Card". */
    private fun thingOfRow(row: Int): Long? = rows[row].orEmpty().singleOrNull { it.mils != 0L && !(it.label.isEmpty() && it.money!!.mayBeACount) }
        ?.takeIf { it.meaning != LineMeaning.MORE && !it.isNegative && it.money?.negative == false && BillWords.hasOtherWords(it.label) }?.cost

    /** How many things were bought in a row that prints a number of them and one price ("Idli | 2 | 40.00"); else 1. */
    private fun countOfRow(row: Int): Int {
        val (counts, prices) = rows[row].orEmpty().flatMap { it.numbers }.partition { it.money.mayBeACount }
        return if (prices.size == 1 && prices.single().number.times == 1) counts.singleOrNull()?.money?.value?.toInt() ?: 1 else 1
    }

    /** Whether something else on the bill says [value] too: the sums above, the items added up, a payment, the same number. */
    private fun isBackedUp(value: Long, line: Line): Boolean {
        val paid = lines.filter { it.meaning == LineMeaning.PAID && it.isSure }.map { it.mils }
        val printed = lines.filter { it.entry.row != line.entry.row && it.money?.looksLikeMoney == true }.map { it.mils }
        return sums.any { value in it.values } || leadsTo(value, line) || addsUpAbove(value, line.entry.row) || value in printed || value in paid
    }

    private fun taxesOf(lines: List<Line>): Long = lines.filter { it.isATax && !it.isTold }.sumOf { it.mils }

    /** Whether [tax] is [value] times one of the rates of tax, each of its parts rounded by itself. */
    private fun isATaxOf(tax: Long, value: Long): Boolean {
        val rounding = if (tax % ONE == 0L) ONE else 2 * SMALL_COIN
        return tax > 0 && TAX_PERCENTS.any { abs(tax - value * it / HUNDRED) <= rounding }
    }

    /** The same amount but for a paisa or two, or rounded to whole rupees. */
    private fun isAbout(worked: Long, printed: Long): Boolean = isSame(worked, printed) || isRounded(worked, printed)

    private fun isSame(worked: Long, printed: Long): Boolean = abs(worked - printed) <= SMALL_COIN

    private fun isRounded(from: Long, to: Long): Boolean = to % ONE == 0L && from != to && abs(from - to) * 2 <= ONE

    // ---- What was paid ----

    /** The money given above [line]; a card's last digits or a payment's number are none ("VISA **** 4242", "UPI 551203"). */
    private fun paidBefore(line: Line): List<Line> = lines.take(line.at).filter(::isPaid)

    private fun isPaid(line: Line): Boolean = line.meaning == LineMeaning.PAID && line.isSure && line.mils > 0 && !line.money!!.mayBeAnId(line)

    private fun PrintedMoney.mayBeAnId(line: Line): Boolean =
        !looksLikeMoney && value.precision() >= ID_DIGITS && BillWords.isByCard(line.label)

    /** What each payment, or all of them, came to without the money given back. */
    private fun netsOf(payments: List<Line>): List<Long> {
        val paid = payments.map { it.mils }
        return (paid + paid.sum()).map { it - maxOf(back, maybeBack) }.filter { it > 0 }.distinct()
    }

    // ---- The answer ----

    private fun answer(): Long? {
        val standing = sums.filterNot { it.isAside && sums.any { other -> other.rank >= SumRank.GROSS } }
        val now = standing.singleOrNull()?.takeIf { it.value != null && it.rank > SumRank.STEP }
        return when {
            partOwed -> null
            now == null -> paidAndPrinted(standing) ?: onlyPayment()
            else -> answerOf(now, now.value!!)
        }
    }

    private fun answerOf(now: Sum, value: Long): Long? {
        val below = lines.drop(now.last + 1)
        val payments = lines.filter(::isPaid)
        val paidBelow = payments.filter { it.at > now.from }
        val nets = netsOf(paidBelow)
        val open = below.filter { isOpen(it, now, value) }
        return when {
            value in nets -> value
            // What was paid, above the sum or below it, when the lines below the sum lead there.
            else -> nets.firstOrNull { isRounded(value, it) } ?: netsOf(payments).firstOrNull { reaches(value, it, below) }
                ?: nets.firstOrNull { isPaidWithExtras(it, now, value, paidBelow) }
                ?: when {
                    paidBelow.isNotEmpty() && !isMoreCash(paidBelow, now, value) -> null
                    unread != null -> null
                    addsUpAbove(value, now.row) && isInTwoParts(below, value) -> null
                    isMadeUpOf(below, value) -> value
                    open.isNotEmpty() -> below.firstOrNull { it.isUnknown && isWhatIsLeft(it.mils, value, open) }?.mils
                    now.rank == SumRank.AMOUNT && isAPart(now, value) || hasLostItsPoint(now, value) || isLessThanAThing(now, value) -> null
                    else -> roundedOff(value, below) ?: value
                }
        }
    }

    /**
     * "Total 1,240.00" of the things above it, and below it two numbers nobody knows that make it, 124.00 and 1,116.00: a discount
     * and what is left, or two payments. Then the bill does not say which.
     */
    private fun isInTwoParts(below: List<Line>, value: Long): Boolean =
        below.zipWithNext().any { (one, other) -> one.isUnknown && other.isUnknown && isSame(one.mils + other.mils, value) }

    /** Whether the prices right [below] a sum come to it, with their taxes and discounts: "Amount 790.00", "Base price 750.00", "GST 40.00". */
    private fun isMadeUpOf(below: List<Line>, value: Long): Boolean {
        val prices = below.takeWhile { it.meaning == null || it.meaning == LineMeaning.OTHER || isChange(it) }
            .filter { it.mils != 0L && it.isSure && !it.isTold && it.money?.looksLikeMoney == true }
        if (prices.all(::isChange)) return false
        return listOf(false, true).any { withCounts ->
            prices.runningFold(0L) { sum, it ->
                sum + if (isChange(it)) changesOf(listOf(it)) else it.cost * if (withCounts) countOfRow(it.entry.row) else 1
            }.drop(2).any { isSame(it, value) }
        }
    }

    /** "Total 52300" on a bill with 523.00 on it, or whose prices above come to that: its point was not read. */
    private fun hasLostItsPoint(now: Sum, value: Long): Boolean {
        val line = lines[now.last]
        val money = line.money ?: return false
        if (value == 0L || line.mils != value || money.value.scale() >= 2 || addsUpAbove(value, now.row)) return false
        if (isWorkedOut(value, now)) return false
        // "Rate 102.92", "Volume 9.72", "Amount 100038". Below another sum two numbers of the bill make it by chance only.
        if (lines.take(now.from).none { it.meaning == LineMeaning.SUM } && isWorkedOut(value / HUNDRED, now)) return true
        if (isAbout(itemsAbove(line, withCounts = true), value)) return false
        // A rate or litres are not what the bill comes to.
        val withPaise = lines.filter { it.entry.row != now.row && it.meaning != LineMeaning.OTHER && (it.money?.value?.scale() ?: 0) >= 2 }
        return withPaise.isNotEmpty() && (withPaise.map { it.mils } + itemsAbove(line) + thingsAbove(line)).any { it * HUNDRED == value }
    }

    /**
     * "Total 14.00" below a thing for 280.00, with nothing taken off: the number is another row's, or the total of something else
     * ("Combo 2 Pizza ₹299", "Total Fitness Bowl ₹249").
     */
    private fun isLessThanAThing(now: Sum, value: Long): Boolean {
        val above = lines.take(now.from)
        val isTheRest = above.any {
            it.meaning == LineMeaning.SUM || (it.meaning == LineMeaning.LESS || BillWords.mayBeGoodsBack(it.label)) && it.mils != 0L
        }
        return !isTheRest && !addsUpAbove(value, now.row) &&
            above.any { it.isUnknown && it.cost > value + ONE && isPrintedAs(it, lines[now.from]) && it.money!!.apart == null }
    }

    /** Whether both are printed as money, with paise or without. */
    private fun isPrintedAs(line: Line, other: Line): Boolean =
        line.money!!.looksLikeMoney && (line.money!!.value.scale() >= 2) == (other.money!!.value.scale() >= 2)

    /** Whether two numbers of the slip make [value]: a rate and how much of it ("Rate 76.59", "Gas Kg 8.00", "Amount 612.72"). */
    private fun isWorkedOut(value: Long, now: Sum): Boolean {
        val numbers = lines.filter { it.entry.row != now.row && it.numbers.size == 1 }.map { it.mils }.filter { it > ONE }
        return numbers.indices.any { i -> numbers.drop(i + 1).any { abs(numbers[i] * it - value * ONE) <= maxOf(numbers[i], it) * SMALL_COIN } }
    }

    /**
     * "Fare 500.00" with other prices around it, or a payment that was not read below them: the fare alone is not what the ticket
     * comes to. A pump's meters are no prices.
     */
    private fun isAPart(now: Sum, value: Long): Boolean {
        val line = lines[now.from]
        if (addsUpAbove(value, now.row) || isAbout(itemsAbove(line), value) || isAbout(itemsAbove(line, withCounts = true), value)) return false
        if (isWorkedOut(value, now)) return false
        return lines.any {
            val isAFee = it.at < now.from && it.meaning == LineMeaning.MORE && it.isSure && !it.isATax && !it.isTold && it.mils != 0L
            // "Seat 14" and "Coach 1145" are no prices, and neither is "VER 8.50" beside "Rs. 1499.00".
            val isAPrice = it.isUnknown && it.mils < value * TEN && it.money!!.looksLikeMoney && it.money!!.signed == line.money!!.signed
            it.entry.row != now.row && it.mils != value && (isAFee || isAPrice)
        }
    }

    /** The lines between the sum [now] and the first of [paid] below it. */
    private fun beforePayment(now: Sum, paid: List<Line>): List<Line> = paid.firstOrNull { it.at > now.last }?.let { linesBetween(now.last, it.at) }.orEmpty()

    /**
     * Whether [net] is the sum [now] with the extras printed between it and the payment ("Ticket Fare", "Reservation", "Total
     * Paid"). Cash given for a bill's total is more than the total for its own reason, unless the extras are printed as money.
     */
    private fun isPaidWithExtras(net: Long, now: Sum, value: Long, paid: List<Line>): Boolean =
        (now.rank < SumRank.GROSS || paid.none { BillWords.isCash(it.label) } || beforePayment(now, paid).all { !it.isUnknown || it.money!!.looksLikeMoney }) &&
            reachesWithUnknown(value, net, beforePayment(now, paid)) ||
            (now.rank < SumRank.GROSS && addsUpAbove(net, paid.first().entry.row))

    /**
     * Whether [paid] is more than the bill comes to and its change was not read. Less, or more by card, contradicts the bill, and so
     * does more than a fare with extras below it that do not lead there.
     */
    private fun isMoreCash(paid: List<Line>, now: Sum, value: Long): Boolean {
        if (back != 0L || paid.sumOf { it.mils } <= value || paid.any { BillWords.isByCard(it.label) }) return false
        val isCash = paid.all { BillWords.isCash(it.label) }
        if (now.rank < SumRank.GROSS) return isCash && beforePayment(now, paid).isEmpty()
        return isCash || beforePayment(now, paid).none { it.isUnknown } && paid.none { !BillWords.isCash(it.label) && isMisreadFor(it.mils, value) }
    }

    private fun isMisreadFor(paid: Long, value: Long): Boolean = "$paid".length == "$value".length && BillWords.isOneOff("$paid", "$value")

    /** Whether [line], below the last sum, changes it: then the bill comes to something that is not printed, or not read. */
    private fun isOpen(line: Line, now: Sum, value: Long): Boolean {
        // "Total Discounts -50.00" says with its minus that it is taken off.
        val isTold = line.isTold && !(line.isNegative && line.entry.meaning?.ofAll == true)
        if (isTold || !line.isSure || line.mils == 0L || line.at > breakdownFrom) return false
        if (line.mils >= value && now.rank > SumRank.AMOUNT) return false
        if (line.at < listedUpTo && !line.isATax) return false
        val isLess = line.meaning == LineMeaning.LESS
        // What the sum was before, or without this line, is printed above: it is in the sum already.
        val befores = listOf(line.mils, lines.drop(now.last + 1).filter { it.meaning == line.meaning && it.isSure && !it.isTold }.sumOf { it.mils })
            .map { if (isLess) value + it else value - it }
        val isInTheSum = befores.any { before ->
            lines.take(now.last).any { isSame(it.mils, before) && it.money?.looksLikeMoney == true } || addsUpAbove(before, now.row)
        }
        return when {
            // Below a fare a tax is added to it, unless it is just what the fare has in it.
            line.isATax -> taxesOf(lines.drop(now.last + 1)).let { if (now.rank > SumRank.AMOUNT) isATaxOf(it, value) else !isATaxOf(it, value - it) }
            line.meaning == LineMeaning.MORE -> !isInTheSum
            // Below a "Grand Total" a discount is told as often as it is taken off.
            isLess -> !isInTheSum && (now.rank <= SumRank.TOTAL || line.isNegative || BillWords.isPartPayment(line.label) || addsUpAbove(value, now.row))
            else -> false
        }
    }

    private fun isWhatIsLeft(mils: Long, value: Long, open: List<Line>): Boolean =
        isSame(value + open.sumOf { if (it.meaning == LineMeaning.LESS) -it.mils else it.mils }, mils)

    /** 449.30 with "Round off -0.30" below it and no sum after: 449.00, when that is what makes it whole. */
    private fun roundedOff(value: Long, below: List<Line>): Long? {
        val off = below.singleOrNull { it.meaning == LineMeaning.ROUND && it.mils != 0L }?.mils ?: return null
        return listOf(value - off, value + off).singleOrNull { off < ONE && value % ONE != 0L && it % ONE == 0L }
    }

    /** The one payment that agrees with a number the bill prints, when its sums do not say what it comes to. */
    private fun paidAndPrinted(standing: List<Sum>): Long? {
        val end = lines.lastOrNull()?.entry?.row ?: return null
        val paidFrom = lines.firstOrNull(::isPaid)?.entry?.row ?: return null
        return netsOf(lines.filter(::isPaid)).filter { net ->
            standing.any { sum -> sum.values.any { isAbout(it, net) || reaches(it, net, lines.drop(sum.last + 1)) } } ||
                standing.singleOrNull()?.let { isPaidWithExtras(net, it, it.value ?: 0L, lines.filter(::isPaid)) } == true ||
                addsUpAbove(net, paidFrom) ||
                (standing.isEmpty() && (lines.any { it.meaning == null && it.isSure && isAbout(it.cost, net) } || addsUpAnywhere(net, end)))
        }.singleOrNull()
    }

    private fun addsUpAnywhere(value: Long, end: Int): Boolean = (1..end + 1).any { addsUpAbove(value, it) }

    /**
     * "Total Paid" on a bill with no sum, no money given back and nothing that costs more; or "Total Outstanding" with no
     * older debt in it.
     */
    private fun onlyPayment(): Long? {
        if (sums.any { !it.isAside } || unread != null || back > 0 || maybeBack > 0) return null
        val payments = lines.filter { it.entry.meaning?.ofAll == true && isPaid(it) && !BillWords.isCash(it.label) }.map { it.mils }.distinct()
        val most = lines.filter { it.meaning == null && it.isSure }.maxOfOrNull { it.cost } ?: 0L
        if (payments.isNotEmpty()) return payments.singleOrNull()?.takeIf { it >= most && aDigitOff(it, lines.last()) == null }
        val owed = lines.filter { it.meaning == LineMeaning.OTHER && it.entry.meaning!!.ofAll && it.mils > 0 }.map { it.mils }.distinct()
        return owed.singleOrNull()?.takeIf { lines.none { BillWords.isAnOldDebt(it.label) } }
    }

    private companion object {
        const val MIL_DIGITS = 3

        /** No bill comes to this; a longer number is an id. */
        val TOO_MUCH: BigDecimal = BigDecimal.TEN.pow(10)

        /** One rupee, euro or dollar, in thousandths. */
        const val ONE = 1000L
        const val TEN = 10L
        const val HUNDRED = 100L

        /** What rounding each tax by itself may add up to, in thousandths. */
        const val SMALL_COIN = 20L

        /** Beside a total, a number of a quarter of it or less may be its tax. */
        const val SMALL_PART = 4L
        const val ID_DIGITS = 4

        /** The rates of tax a bill is likely to show. */
        val TAX_PERCENTS = listOf(3L, 5L, 7L, 8L, 9L, 10L, 12L, 15L, 18L, 19L, 20L, 28L, 40L)
    }
}
