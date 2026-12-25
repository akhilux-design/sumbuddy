package com.expenses.app.photo

import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reading rules of 1.0.0 part F (`spec-F.md` b8), with made-up text only: no real bill, shop receipt or photo is in
 * the repository. The sample day is 16 Nov 2026, as in the design.
 */
class ReceiptRulesTest {
    private val today = LocalDate.of(2026, 11, 16)

    /** Lays lines out top to bottom; [row] puts a label on the left and its value on the right of one row. */
    private class Sheet {
        val lines = mutableListOf<PhotoLine>()
        private var y = 0

        fun line(text: String, height: Int = 30) {
            lines += PhotoLine(text, 100, y, 100 + 18 * text.length, y + height)
            y += height + 20
        }

        fun row(label: String, value: String) {
            lines += PhotoLine(label, 100, y, 500, y + 30)
            lines += PhotoLine(value, 800, y + 2, 1000, y + 32)
            y += 50
        }

        /** One row of several columns, left to right. */
        fun cells(vararg cells: String) {
            cells.forEachIndexed { i, text ->
                val left = 100 + 400 * i
                lines += PhotoLine(text, left, y + i, left + 14 * text.length, y + 30 + i)
            }
            y += 50
        }
    }

    private fun photo(labels: List<PhotoLabel> = emptyList(), block: Sheet.() -> Unit): PhotoText =
        PhotoText(Sheet().apply(block).lines, labels)

    private suspend fun read(
        text: PhotoText,
        currency: String = "INR",
        ownChoice: suspend (String) -> CategoryChoice? = { null },
    ): PhotoRead = ReceiptRules.read(text, today, formCurrency = currency, ownChoice = ownChoice)

    private fun whatFor(read: PhotoRead): Any? = when (val w = read.whatFor) {
        is PhotoWhatFor.Read -> w.text
        is PhotoWhatFor.Word -> w.word
        null -> null
    }

    // ---- Amount ----

    @Test fun theDesignsSampleBillFillsEveryField() = runTest {
        val read = read(PhotoSamples.bill)
        assertEquals(61_240L, read.amountMinor)
        assertFalse(read.printedPrice)
        assertEquals("INR", read.billCurrency)
        assertEquals("Apollo Pharmacy", whatFor(read))
        assertEquals(CategoryChoice(Category.MEDICAL), read.category)
        assertEquals(LocalDate.of(2026, 11, 15), read.date)
        assertFalse(read.foundNothing)
    }

    @Test fun aGrandTotalIsTheAmountWhenTheBillLeadsToIt() = runTest {
        assertEquals(85_000L, billOf("Total" to "900.00", "Discount" to "50.00", "Grand Total" to "850.00"))
        assertEquals(85_000L, billOf("Discount" to "50.00", "Total" to "900.00", "Grand Total" to "850.00"))
        assertEquals(85_000L, billOf("Total" to "900.00", "Grand Total" to "850.00", "UPI" to "850.00"))
    }

    /** One of the two was misread, or a line between them was: words alone do not say which. */
    @Test fun surerWordsDoNotWinWhenNothingExplainsTheDifference() = runTest {
        for (surer in listOf("Grand Total", "Bill Amount", "Net Amount", "Net Total", "To Pay", "Net Payable", "Amount Due")) {
            assertNull(surer, billOf("Total" to "500.00", surer to "470.00"))
            assertEquals(surer, 47_000L, billOf("Total" to "500.00", "Discount" to "30.00", surer to "470.00"))
            assertEquals(surer, 47_000L, billOf("Total" to "500.00", surer to "470.00", "UPI" to "470.00"))
        }
        assertNull(billOf("Bill Amount" to "470.00", "Net Payable" to "460.00"))
        assertNull(billOf("Grand Total" to "470.00", "Total" to "448.00"))
        // The sum before tax, with the taxes it was worked out from told below.
        assertEquals(47_000L, billOf("Grand Total" to "470.00", "Total" to "447.62", "CGST" to "11.19", "SGST" to "11.19"))
    }

    /** Two sums that say the same and differ: nobody knows which was paid, unless the payment is one of them. */
    @Test fun sumsThatDoNotAgreeLeaveTheAmountEmpty() = runTest {
        assertNull(billOf("Total" to "420.00", "Total" to "380.00"))
        assertNull(billOf("Net Payable" to "420.00", "Amount Payable" to "380.00"))
        assertNull(billOf("Net Amount" to "420.00", "Total" to "480.00"))
        assertEquals(38_000L, billOf("Total" to "420.00", "Total" to "380.00", "UPI" to "380.00"))
        assertEquals(42_000L, billOf("Total" to "420.00", "Total" to "380.00", "Cash" to "500.00", "Change" to "80.00"))
        // A third one does not settle it, unless it is the two together.
        assertNull(billOf("Total" to "420.00", "Total" to "380.00", "Grand Total" to "400.00"))
        assertEquals(80_000L, billOf("Total" to "420.00", "Total" to "380.00", "Grand Total" to "800.00"))
    }

    /** The last sum is there, but its number could not be read: the one above it is not what was paid. */
    @Test fun aLastSumThatCouldNotBeReadLeavesTheAmountEmpty() = runTest {
        suspend fun lost(vararg rows: Pair<String, String>, last: String): Long? =
            read(photo { line("SHARMA STORES"); rows.forEach { (label, value) -> row(label, value) }; line(last) }).amountMinor
        assertNull(lost("Bill Total" to "480.00", last = "To Pay"))
        assertNull(lost("Total" to "500.00", "Discount" to "50.00", last = "Net Payable"))
        assertNull(lost("Total" to "500.00", "GST 5%" to "25.00", last = "Thank you"))
        assertNull(lost("Total" to "500.00", "Discount" to "50.00", last = "Thank you"))
        assertNull(lost("Bill Total" to "480.00", "Wallet" to "50.00", last = "Thank you"))
        // Only told: a tax in the total, savings, a sentence that names a sum, and a sum less sure than the one read.
        assertEquals(45_000L, lost("Total" to "450.00", "GST 5%" to "21.43", last = "Thank you"))
        assertEquals(45_000L, lost("Total" to "450.00", "You saved" to "50.00", last = "I agree to pay the above total amount"))
        assertEquals(45_000L, lost("Grand Total" to "450.00", last = "Total"))
        // What was paid settles it.
        assertEquals(48_000L, lost("Bill Total" to "480.00", "UPI" to "480.00", last = "To Pay"))
    }

    /** What was paid and what the bill comes to do not agree, and nothing on the bill says why. */
    @Test fun aPaymentThatContradictsTheBillLeavesTheAmountEmpty() = runTest {
        assertNull(billOf("Total" to "980.00", "UPI" to "900.00"))
        assertNull(billOf("Total" to "980.00", "Paid by card" to "1,080.00"))
        assertNull(billOf("Total" to "980.00", "Cash" to "1,000.00", "Change" to "120.00"))
        assertNull(billOf("Total" to "980.00", "Balance" to "480.00"))
        assertEquals(98_000L, billOf("Total" to "980.00", "Cash" to "1,000.00"))
        assertEquals(98_000L, billOf("Total" to "980.00", "VISA" to "4242"))
    }

    @Test fun aNumberTooLongForMoneyIsNoAmount() = runTest {
        assertNull(billOf("Total" to "123456789012345678901234567890.00"))
        assertEquals(45_000L, billOf("Total" to "99999999999999999.99", "Grand Total" to "450.00"))
    }

    @Test fun theNumberOnTheTotalLineItselfCounts() = runTest {
        val read = read(photo { line("SHARMA STORES"); line("Net Amount: Rs.1,234.50") })
        assertEquals(123_450L, read.amountMinor)
    }

    private suspend fun billOf(vararg rows: Pair<String, String>): Long? =
        read(photo { line("SHARMA STORES"); rows.forEach { (label, value) -> row(label, value) } }).amountMinor

    /** W14 review (BW14-9): after a discount the last total is the bill's, however it is called. */
    @Test fun aTotalAfterTheDiscountIsTheBillsNotTheOneBeforeIt() = runTest {
        assertEquals(95_000L, billOf("Gross Total" to "1,165.00", "Discount" to "215.00", "Net Total" to "950.00"))
        assertEquals(95_000L, billOf("Total" to "1,165.00", "Less: Discount" to "215.00", "Bill Total" to "950.00"))
        assertEquals(95_000L, billOf("Total" to "1,165.00", "Discount" to "215.00", "Final Total" to "950.00"))
        assertEquals(95_000L, billOf("Gross Total" to "1,165.00", "Discount" to "215.00", "Total" to "950.00"))
        assertEquals(116_500L, billOf("Gross Total" to "1,165.00"))
        // A net total before the tax, as bills abroad print it.
        assertEquals(1_200L, billOf("Net Total" to "10.00", "VAT" to "2.00", "Total" to "12.00"))
    }

    /** W14 review (BW14-9): the money given, an old balance and a weight have a "total" of their own. */
    @Test fun theMoneyGivenAnOldBalanceAndAWeightAreNotTheTotal() = runTest {
        assertEquals(45_000L, billOf("Total" to "450.00", "Total Outstanding Balance" to "12,450.00"))
        assertEquals(45_000L, billOf("TOTAL" to "450.00", "Total Paid" to "500.00", "Return" to "50.00"))
        assertEquals(45_000L, billOf("Total" to "450.00", "Total Received" to "500.00"))
        assertEquals(45_000L, billOf("Total" to "450.00", "Total Payment" to "500.00"))
        assertEquals(45_000L, billOf("Total Weight" to "1250", "Total" to "450.00"))
    }

    /** The same words on a bill's only total, or on what it asks for, still give the amount. */
    @Test fun aLoneTotalPaidAndABalanceToPayAreTheAmount() = runTest {
        assertEquals(32_000L, billOf("Total Paid" to "320.00"))
        assertEquals(124_000L, billOf("Total Outstanding" to "1,240.00"))
        assertEquals(70_000L, billOf("Total" to "1,000.00", "Advance" to "300.00", "Balance to pay" to "700.00"))
        assertEquals(145_000L, billOf("Previous Balance" to "500.00", "Total" to "950.00", "Total Amount Payable" to "1,450.00"))
        // Not a pack: the price of one thing on a bill whose total could not be read is never the amount.
        assertNull(read(photo { line("SHARMA STORES"); line("MRP 120.00"); line("Total Paid") }).amountMinor)
    }

    @Test fun taxDiscountRoundOffChangeAndQuantityLinesAreLeftOut() = runTest {
        val read = read(
            photo {
                line("SHARMA STORES")
                row("Total Qty", "12")
                row("Total GST", "45.00")
                row("Total Discount", "1,500.00")
                row("Round off", "0.40")
                row("Total", "940.00")
                row("Change", "60.00")
            },
        )
        assertEquals(94_000L, read.amountMinor)
    }

    @Test fun aTotalThatIncludesTaxIsStillTheTotal() = runTest {
        val read = read(photo { line("SHARMA STORES"); row("Total (Incl. of all taxes)", "₹ 940") })
        assertEquals(94_000L, read.amountMinor)
    }

    /** The cash given has a total of its own on some bills. It says nothing about which of two sums above it is the bill's. */
    @Test fun theTotalOfTheCashGivenIsNotTheBills() = runTest {
        assertEquals(42_000L, billOf("Total" to "420.00", "Cash Tendered" to "500.00", "Total" to "500.00"))
        assertNull(billOf("Total" to "420.00", "Total" to "380.00", "Cash Tendered" to "500.00", "Total" to "500.00"))
    }

    @Test fun aLoneTotalAfterACashDiscountOrCounterLineIsStillTheTotal() = runTest {
        // b8's "not after Cash" chooses among several totals; one alone is the total, and "Cash Discount", "Cash
        // Counter 2" or "Cash/Card" are not cash given.
        val pharmacy = read(
            photo {
                line("SHARMA PHARMACY")
                row("Sub Total", "622.40")
                row("Cash Discount", "10.00")
                row("Grand Total", "612.40")
            },
        )
        assertEquals(61_240L, pharmacy.amountMinor)
        assertEquals(61_240L, read(photo { line("KUMAR STORES"); line("Cash Counter 2"); row("Total", "612.40") }).amountMinor)
        assertEquals(61_240L, read(photo { line("KUMAR STORES"); line("CASH/CARD 1"); row("Total", "612.40") }).amountMinor)
    }

    @Test fun aCashLineStillPassesOverTheTotalsAfterIt() = runTest {
        val read = read(
            photo {
                line("SHARMA STORES")
                row("Total", "420.00")
                row("Cash Received", "500.00")
                row("Total", "500.00")
            },
        )
        assertEquals(42_000L, read.amountMinor)
    }

    @Test fun theTotalMrpOfASupermarketBillIsNotTheTotal() = runTest {
        val read = read(
            photo {
                line("SHARMA SUPERMARKET")
                row("Total MRP", "1,200.00")
                row("You Saved", "150.00")
                row("Total", "1,050.00")
            },
        )
        assertEquals(105_000L, read.amountMinor)
    }

    // ---- W14 review, BW14a-10: how many things were bought is not what they cost ----

    /** The amount of a bill whose total row is [cells], left to right. */
    private suspend fun totalOf(vararg cells: String): Long? = read(photo { line("SHARMA STORES"); cells(*cells) }).amountMinor

    @Test fun aNumberOfThingsInTheTotalsRowIsNotTheTotal() = runTest {
        assertEquals(72_000L, totalOf("Total", "3", "720.00"))
        assertEquals(42_000L, totalOf("Total 3", "420.00"))
        assertEquals(42_000L, totalOf("Total", "3", "₹420"))
        // "3 420.00" may be 3,420.00 whose comma was read as a space: what stands above tells, or nothing does.
        assertNull(totalOf("Total", "3 420.00"))
        assertEquals(42_000L, billOf("Rice" to "300.00", "Dal" to "120.00", "Total" to "3 420.00"))
        assertEquals(342_000L, billOf("Rice" to "3,000.00", "Dal" to "420.00", "Total" to "3 420.00"))
        assertEquals(4_500L, totalOf("Total 3", "US$45.00"))
        assertEquals(4_500L, totalOf("Total 3 US$45.00"))
        assertEquals(4_000L, totalOf("Total 2 Rs. 40"))
        // A total printed without paise.
        assertEquals(42_000L, totalOf("Total", "3", "420"))
        assertEquals(125_000L, totalOf("Total", "3", "1,250"))
    }

    @Test fun aNumberThatSaysItCountsThingsIsNotTheTotal() = runTest {
        for (things in listOf("3 Items", "3 Item(s)", "(3 items)", "3 Nos.", "3 pcs", "Items 3", "Qty: 3")) {
            assertEquals(things, 42_000L, totalOf("Total", things, "420.00"))
        }
        for (things in listOf("3 Items", "(3 items)", "3 Nos.", "3 pcs", "3 Pieces", "3 Units", "3 Pkts", "3 products", "3 articles")) {
            assertEquals(things, 42_000L, totalOf("Total $things", "420.00"))
            assertEquals(things, 42_000L, totalOf("Total $things 420.00"))
        }
        // The count may come after the total.
        assertEquals(45_000L, totalOf("Total 450 Items 3"))
        assertEquals(45_000L, totalOf("Total 450.00 Items 3"))
        assertEquals(45_000L, totalOf("Total: 450", "Items: 3"))
        // Two amounts of money in the total's row, and nothing that says which was paid.
        assertNull(totalOf("Total 450.00 3 items", "500.00"))
    }

    /** A total in whole rupees beside its tax, which is printed with paise: the tax is not the total (second look). */
    @Test fun aTaxBesideAWholeRupeeTotalIsNotTheTotal() = runTest {
        assertEquals(45_000L, totalOf("Total", "450", "21.43"))
        assertEquals(45_000L, totalOf("Total 450", "21.43"))
        assertEquals(45_000L, totalOf("Total", "450", "10.71", "10.72"))
        // 22.50 is 5% of 450: a tax on top of it, so the bill comes to more.
        assertNull(totalOf("Total", "450", "22.50"))
        assertNull(totalOf("Total", "428.57", "10.71", "10.71"))
        assertEquals(47_250L, totalOf("Total", "450", "11.25", "11.25", "472.50"))
        assertEquals(45_000L, totalOf("Total", "3", "21.43", "450"))
        assertEquals(45_000L, totalOf("Total", "450", "0.00"))
        assertEquals(72_000L, totalOf("Total", "720/-", "12.00"))
        assertEquals(72_000L, totalOf("Total 720/-", "34.29"))
        assertEquals(72_000L, totalOf("Total ₹", "720", "12.00"))
        // 720.00 with 34.29 of tax in it, or less 34.29: the bill looks the same.
        assertNull(totalOf("Total", "720", "34.29", "685.71"))
        assertEquals(75_000L, totalOf("Total", "750", "45.00"))
        // "/-" ends an amount of money: what is right of it is another column's.
        assertEquals(72_000L, totalOf("Total 720/-", "1250"))
    }

    @Test fun theOtherColumnsOfTheTotalsRowAreRead() = runTest {
        // Taxes with their name are passed over; without one, the largest is the total, as in one line.
        assertEquals(44_100L, totalOf("Total", "GST 21.00", "441.00"))
        assertEquals(42_000L, totalOf("Total", "2", "400.00", "10.00", "10.00", "420.00"))
        assertEquals(42_000L, totalOf("Total", ":", "420.00"))
        // The next field of the row is not the total's.
        assertEquals(42_000L, totalOf("Total", "420.00", "Cash", "500.00"))
        assertEquals(42_000L, totalOf("Total", "420", "Cash 500"))
        assertEquals(42_000L, totalOf("Total 420", "Cash 500"))
        assertEquals(42_000L, totalOf("Total 420 paid", "500"))
        assertNull(totalOf("Total", "3 items", "Cash 500.00"))
        // A sign in a column of its own is the currency of the number after it.
        val dollars = read(photo { line("CORNER DELI"); cells("Total", "$", "12.50") })
        assertEquals("USD", dollars.billCurrency)
        assertEquals(1_250L, dollars.amountMinor)
    }

    /** In a slanted photo two values of one column can both touch the total's row: the nearest is read, as before. */
    @Test fun twoValuesOfOneColumnAreNotTwoColumns() = runTest {
        val slanted = PhotoText(
            listOf(
                PhotoLine("SHARMA STORES", 100, 0, 400, 30),
                PhotoLine("Total", 100, 100, 200, 150),
                PhotoLine("420.00", 800, 90, 900, 125),
                PhotoLine("500.00", 802, 124, 902, 159),
            ),
            emptyList(),
        )
        assertEquals(42_000L, read(slanted).amountMinor)
    }

    /** A count alone is no amount: the person types it, and nothing else on the bill stands for the total. */
    @Test fun aCountAloneFillsNoAmount() = runTest {
        assertNull(totalOf("Total 3 Items"))
        assertNull(totalOf("Total", "12 pcs"))
        assertNull(read(photo { line("SHARMA STORES"); row("Sugar 1 kg", "₹45.00"); line("Total 1 item") }).amountMinor)
    }

    @Test fun loyaltyPointsAreNotTheTotal() = runTest {
        for (points in listOf("Total Points", "Total Reward Points", "Total Pts", "Total Rewards")) {
            val read = read(photo { line("SHARMA STORES"); row("Total", "945.00"); row(points, "1,250") })
            assertEquals(points, 94_500L, read.amountMinor)
        }
        assertEquals(94_500L, read(photo { line("SHARMA STORES"); row("Total", "945.00"); line("Total 960 points") }).amountMinor)
        assertEquals(45_000L, totalOf("Total 450 Points 1250"))
    }

    @Test fun aTotalOfAFewRupeesIsStillRead() = runTest {
        assertEquals(42_000L, totalOf("Total", "420"))
        assertEquals(42_000L, totalOf("Total 420"))
        assertEquals(42_000L, totalOf("Total", "420 only"))
        assertEquals(42_000L, totalOf("Total", "Rs. 420"))
        assertEquals(42_000L, totalOf("Total", "420 (incl. GST)"))
        assertEquals(42_000L, totalOf("Total", "Incl. GST 420"))
        assertEquals(118_000L, totalOf("Total", "Rs. 1,180.00 (Tax incl.)"))
    }

    @Test fun aPacksPriceIsReadFromTheNearestColumnOnly() = runTest {
        val read = read(photo { line("AMUL BUTTER", height = 60); cells("MRP", "45", "500 g") })
        assertEquals(4_500L, read.amountMinor)
        assertTrue(read.printedPrice)
        assertEquals(4_500L, read(photo { line("AMUL BUTTER", height = 60); cells("MRP 45", "12.50") }).amountMinor)
    }

    // ---- W14 review, BW14a-9: a sign printed after the number ----

    @Test fun aSignAfterTheNumberIsRead() = runTest {
        for (printed in listOf("12,50 €", "12,50€", "12.50 €", "€ 12,50")) {
            val read = read(photo { line("CAFE LUX"); row("Total", printed) })
            assertEquals(printed, "EUR", read.billCurrency)
            assertEquals(printed, 1_250L, read.amountMinor)
        }
        assertEquals("USD", read(photo { line("CAFE LUX"); line("Total 12.50 US$") }).billCurrency)
        assertEquals("GBP", read(photo { line("CAFE LUX"); line("Total 12.50£") }).billCurrency)
        // A rupee bill in another form's currency is a rupee bill.
        assertEquals("INR", read(photo { line("SHARMA STORES"); line("Total 420.00 Rs") }, currency = "USD").billCurrency)
    }

    /** A whole euro bill in the rupee form: 12,50 € was filled as ₹12.50. */
    @Test fun aEuroBillWithItsSignsAfterTheNumbersIsNotRupees() = runTest {
        val read = read(
            photo {
                line("BÄCKEREI SONNE", height = 60)
                row("2 x Kaffee", "7,80 €")
                row("Brezel", "4,70 €")
                row("MwSt 7%", "0,82 €")
                row("Total", "12,50 €")
            },
        )
        assertEquals("EUR", read.billCurrency)
        assertEquals(1_250L, read.amountMinor)
    }

    /** A bill whose total has another word than "Total": the cash given and the change are no price (second look). */
    @Test fun cashGivenIsNeverAPrice() = runTest {
        val sum = read(
            photo {
                line("BÄCKEREI SONNE", height = 60)
                row("Brot", "4,70 €")
                row("Summe", "12,50 €")
                row("Gegeben", "20,00 €")
                row("Rückgeld", "7,50 €")
            },
            currency = "EUR",
        )
        assertEquals(1_250L, sum.amountMinor)
        for (cash in listOf("Contanti", "Espèces", "Efectivo", "Bar gegeben", "Cash", "Cash Tendered")) {
            val change = read(photo { line("BAR ROMA"); row("Totale", "3,50 €"); row(cash, "20,00 €"); row("Resto", "16,50 €") }, currency = "EUR")
            assertEquals(cash, 350L, change.amountMinor)
        }
        assertNull(read(photo { line("SHARMA STORES"); row("Cash Paid", "₹500") }).amountMinor)
    }

    /** The sign before the next number is that number's, not the one before it. */
    @Test fun aSignBetweenTwoNumbersBelongsToTheSecond() = runTest {
        assertEquals("USD", read(photo { line("CORNER DELI"); line("Total 12.00 $5.00") }).billCurrency)
        val read = read(photo { line("SHARMA STORES"); line("Total 2 Rs. 40.00") })
        assertEquals(4_000L, read.amountMinor)
        assertEquals("INR", read.billCurrency)
        assertEquals(1_250L, read(photo { line("CAFE LUX"); line("Total 3 €12,50") }).amountMinor)
    }

    @Test fun indianGroupingAndPaiseAreRead() = runTest {
        assertEquals(12_345_650L, read(photo { line("SHARMA MOTORS"); row("Grand Total", "₹1,23,456.50") }).amountMinor)
        assertEquals(123_400L, read(photo { line("SHARMA STORES"); row("Total", "Rs.1,234/-") }).amountMinor)
        assertEquals(123_400L, read(photo { line("SHARMA STORES"); row("Total", "1234.00") }).amountMinor)
        assertEquals(4_250L, read(photo { line("SHARMA STORES"); row("Total", "42,50") }).amountMinor)
    }

    @Test fun phoneGstinBillNumbersAndDatesAreNeverTheAmount() = runTest {
        val read = read(
            photo {
                line("SHARMA STORES")
                line("Ph: 98765 43210")
                line("GSTIN 27ABCDE1234F1Z5")
                line("Bill No 4821 Total items 3")
                row("Total", "15/11/2026")
            },
        )
        assertNull(read.amountMinor)
    }

    @Test fun aTotalBillLineIsTheTotalNotABillNumber() = runTest {
        assertEquals(61_240L, read(photo { line("SHARMA SWEETS"); line("Kaju Katli 500.00"); line("Total Bill: 612.40") }).amountMinor)
        assertEquals(61_240L, read(photo { line("SHARMA SWEETS"); line("Kaju Katli 500.00"); line("Total Bill ₹612.40") }).amountMinor)
        // A bill's own number is still never its amount.
        val numbered = read(photo { line("SHARMA SWEETS"); line("Bill No 4821"); row("Total", "612.40") })
        assertEquals(61_240L, numbered.amountMinor)
        assertNull(read(photo { line("SHARMA SWEETS"); line("Bill 4821") }).amountMinor)
    }

    @Test fun aNumberThatIsADateOrTimeIsNotRead() = runTest {
        val read = read(photo { line("SHARMA STORES"); line("Total 16-11-26 10:15") })
        assertNull(read.amountMinor)
    }

    @Test fun aFuelSlipReadsAmountNeverRateOrVolume() = runTest {
        val read = read(
            photo {
                line("SHARMA FUELS")
                line("Product: Petrol")
                row("Rate", "102.50")
                row("Volume", "4.88 L")
                row("Amount", "500.00")
            },
        )
        assertEquals(50_000L, read.amountMinor)
        assertEquals(R.string.photo_word_petrol, whatFor(read))
        assertEquals(CategoryChoice(Category.TRAVEL), read.category)
    }

    @Test fun anMrpMarksAPrintedPrice() = runTest {
        val read = read(PhotoSamples.priceTag)
        assertEquals(129_900L, read.amountMinor)
        assertTrue(read.printedPrice)
        assertEquals("Zudio", whatFor(read))
        assertEquals(CategoryChoice(Category.SHOPPING), read.category)
    }

    @Test fun aMedicineStripReadsItsMrpAndItsName() = runTest {
        val read = read(
            photo {
                line("Dolo 650", height = 60)
                line("Paracetamol Tablets IP 650 mg")
                line("M.R.P. Rs.30.50 per strip of 15 tablets")
                line("Batch No. DL24051 Mfg. 09/2026")
            },
        )
        assertEquals(3_050L, read.amountMinor)
        assertTrue(read.printedPrice)
        assertEquals("Dolo 650", whatFor(read))
        assertEquals(CategoryChoice(Category.MEDICAL), read.category)
    }

    @Test fun aBillAlwaysUsesItsTotalNeverAPrice() = runTest {
        // A total line exists but cannot be read: the bill's sign amounts are not taken as a printed price.
        val read = read(photo { line("SHARMA STORES"); row("Rice 5 kg", "₹ 450.00"); line("Total") })
        assertNull(read.amountMinor)
        assertFalse(read.printedPrice)
    }

    @Test fun zeroAndAmountsAboveTheMaximumAreNotFilled() = runTest {
        assertNull(read(photo { line("SHARMA STORES"); row("Total", "0.00") }).amountMinor)
        assertNull(read(photo { line("SHARMA STORES"); row("Total", "99,99,99,999.00") }).amountMinor)
    }

    // ---- Currency ----

    @Test fun aBillInAnotherCurrencyLeavesTheAmountToThePerson() = runTest {
        val read = read(PhotoSamples.dollarBill)
        assertEquals("USD", read.billCurrency)
        assertEquals(1_275L, read.amountMinor)
        assertTrue(read.isInAnotherCurrency("INR"))
        assertNull(read.amountIn("INR"))
        assertEquals(1_275L, read.amountIn("USD"))
        assertEquals("Harbour Cafe", whatFor(read))
    }

    @Test fun currencyIsReadThroughTheParsersMoneySigns() = runTest {
        assertEquals("EUR", read(photo { line("CAFE ROMA"); row("Total", "€45,00") }).billCurrency)
        assertEquals("GBP", read(photo { line("CORNER SHOP"); row("Total", "£12.40") }).billCurrency)
        assertEquals("AED", read(photo { line("DESERT MART"); row("Total", "AED 45.00") }).billCurrency)
        assertEquals("SGD", read(photo { line("LION CAFE"); row("Total", "S$8.20") }).billCurrency)
        assertEquals("INR", read(photo { line("SHARMA STORES"); row("Total", "INR 450") }).billCurrency)
    }

    @Test fun aSignTheAppDoesNotReadIsNotTheFormsCurrency() = runTest {
        val read = read(photo { line("TOKYO RAMEN"); row("Total", "¥1,200") })
        assertEquals(ReceiptRules.UNKNOWN_CURRENCY, read.billCurrency)
        assertNull(read.amountIn("INR"))
    }

    @Test fun aTotalsColumnTakesTheCurrencyItsLabelNames() = runTest {
        // ML Kit gives a label and its number as two lines of one row: the label's "(AED)" is the number's currency.
        val dirhams = read(
            photo {
                line("CARREFOUR")
                row("Water 1.5L", "3.50")
                row("VAT 5%", "0.49")
                row("Total Amount (AED)", "10.24")
            },
        )
        assertEquals("AED", dirhams.billCurrency)
        assertNull(dirhams.amountIn("INR"))
        assertEquals(1_024L, dirhams.amountIn("AED"))
        // And the other way: a rupee bill on a dollar form is never filled as dollars.
        val rupees = read(photo { line("SHARMA STORES"); row("Grand Total (Rs.)", "612.40") }, currency = "USD")
        assertEquals("INR", rupees.billCurrency)
        assertNull(rupees.amountIn("USD"))
    }

    @Test fun aBillWithNoSignIsInTheFormsCurrency() = runTest {
        val read = read(photo { line("SHARMA STORES"); row("Total", "450.00") }, currency = "USD")
        assertNull(read.billCurrency)
        assertEquals(45_000L, read.amountIn("USD"))
    }

    @Test fun anUnsignedTotalTakesTheCurrencyOfTheBillsOtherAmounts() = runTest {
        val read = read(photo { line("HARBOUR CAFE"); row("Tea", "$3.00"); row("Scone", "$4.00"); row("Total", "7.00") })
        assertEquals("USD", read.billCurrency)
    }

    @Test fun oneThreeLetterWordBeforeAPriceDoesNotMakeABillForeign() = runTest {
        val read = read(photo { line("SHARMA STATIONERY"); line("PEN 10.00"); row("Total", "10.00") })
        assertNull(read.billCurrency)
        assertEquals(1_000L, read.amountIn("INR"))
    }

    // ---- What was it for? ----

    @Test fun theShopNameIsCleanedAndInTitleCase() = runTest {
        val read = read(
            photo {
                line("TAX INVOICE")
                line("SHARMA GENERAL STORES PVT LTD (BR-12)", height = 50)
                line("12, MG Road, Pune 411001")
                row("Total", "450.00")
            },
        )
        assertEquals("Sharma General Stores", whatFor(read))
        assertEquals("Sharma General Stores", read.shopName)
    }

    @Test fun theLargestOfTheFirstThreeLinesIsTheShop() = runTest {
        val read = read(
            photo {
                line("Welcome to", height = 20)
                line("CHAI POINT", height = 60)
                line("A unit of Mountain Trail Foods", height = 24)
                row("Total", "120.00")
            },
        )
        assertEquals("Chai Point", whatFor(read))
    }

    @Test fun gstinPhoneAndBranchCodesAreCutFromTheName() {
        assertEquals("Green Leaf Cafe", ReceiptRules.cleanName("GREEN LEAF CAFE GSTIN 29ABCDE1234F1Z5"))
        assertEquals("Green Leaf Cafe", ReceiptRules.cleanName("Green Leaf Cafe Ph: +91 98765 43210"))
        assertEquals("Green Leaf Cafe", ReceiptRules.cleanName("GREEN LEAF CAFE Store No 0042"))
        assertEquals("Green Leaf Cafe", ReceiptRules.cleanName("Green Leaf Cafe LLP, Koramangala"))
        assertEquals("KFC", ReceiptRules.cleanName("KFC"))
        assertEquals("McDonald's", ReceiptRules.cleanName("McDonald's"))
        assertEquals("House of Snacks", ReceiptRules.cleanName("HOUSE OF SNACKS"))
    }

    @Test fun aLongNameIsCutBetweenWordsAtFortyCharacters() {
        val name = ReceiptRules.cleanName("THE VERY LONG NAMED NEIGHBOURHOOD GENERAL PROVISION STORE")!!
        assertTrue(name.length <= ReceiptRules.NAME_LIMIT)
        assertEquals("The Very Long Named Neighbourhood", name)
    }

    @Test fun aCinemaTicketIsAMovieTicket() = runTest {
        val read = read(photo { line("PVR CINEMAS"); line("Screen 3 Seat F12"); row("Total", "₹350.00") })
        assertEquals(R.string.photo_word_movie_ticket, whatFor(read))
        assertEquals(CategoryChoice(Category.FUN), read.category)
    }

    @Test fun aDieselSlipSaysDiesel() = runTest {
        val read = read(photo { line("SHARMA FUELS"); line("HSD"); row("Sale", "2,000.00") })
        assertEquals(R.string.photo_word_diesel, whatFor(read))
        assertEquals(200_000L, read.amountMinor)
    }

    @Test fun aPhotoWithNoTextNamesWhatItShowsFromTheAllowList() = runTest {
        val read = read(PhotoSamples.coffee)
        assertEquals(R.string.photo_word_coffee, whatFor(read))
        assertEquals(CategoryChoice(Category.FOOD), read.category)
        assertNull(read.amountMinor)
    }

    @Test fun labelsOffTheAllowListLeaveWhatItWasForEmpty() = runTest {
        val read = read(PhotoText(emptyList(), listOf(PhotoLabel("Car", 0.9f))))
        assertNull(read.whatFor)
        assertEquals(CategoryChoice(Category.TRAVEL), read.category)
    }

    @Test fun allowListWordsArePlainWords() = runTest {
        assertEquals(R.string.photo_word_auto_ride, whatFor(read(PhotoText(emptyList(), listOf(PhotoLabel("Rickshaw", 0.8f))))))
        assertEquals(R.string.photo_word_shoes, whatFor(read(PhotoText(emptyList(), listOf(PhotoLabel("Sneakers", 0.8f))))))
        assertEquals(R.string.photo_word_ice_cream, whatFor(read(PhotoText(emptyList(), listOf(PhotoLabel("Gelato", 0.8f))))))
    }

    @Test fun labelsUnderSixtyPercentAreNotUsed() = runTest {
        val read = read(PhotoText(emptyList(), listOf(PhotoLabel("Coffee", 0.55f))))
        assertNull(read.whatFor)
        assertTrue(read.foundNothing)
    }

    @Test fun aPhotoOfNothingFoundNothing() = runTest {
        val read = read(PhotoSamples.nothing)
        assertTrue(read.foundNothing)
    }

    // ---- Category ----

    @Test fun thePersonsOwnRuleComesFirst() = runTest {
        val own = CategoryChoice.custom(7)
        val read = read(PhotoSamples.bill, ownChoice = { name -> own.takeIf { name == "Apollo Pharmacy" } })
        assertEquals(own, read.category)
    }

    @Test fun theGuesserOnTheShopNameComesBeforeTheWords() = runTest {
        // "Zomato" is food to the guesser, though the bill's words ("rice", "dal", "kg") point to groceries.
        val read = read(photo { line("ZOMATO"); line("Rice 1 kg"); line("Dal 1 kg"); row("Total", "300.00") })
        assertEquals(CategoryChoice(Category.FOOD), read.category)
    }

    @Test fun theWordsOfThePhotoComeBeforeItsLabels() = runTest {
        val read = read(
            photo(labels = listOf(PhotoLabel("Food", 0.9f))) { line("RAMESH"); line("Atta 5 kg"); line("Sugar 1 kg"); row("Total", "400") },
        )
        assertEquals(CategoryChoice(Category.GROCERIES), read.category)
    }

    @Test fun moreWordsWinAndATieFollowsTheGuessersOrder() {
        assertEquals(Category.FOOD, PhotoWords.categoryOf(listOf("Biryani", "Thali", "Rice")))
        // One grocery word and one food word: Groceries comes first.
        assertEquals(Category.GROCERIES, PhotoWords.categoryOf(listOf("Milk", "Coffee")))
        // One medical word and one shopping word: Medical comes first.
        assertEquals(Category.MEDICAL, PhotoWords.categoryOf(listOf("Syrup", "Warranty")))
        assertNull(PhotoWords.categoryOf(listOf("Hello")))
    }

    @Test fun wordsThatNeedCompanyCountOnlyWithIt() {
        assertNull(PhotoWords.categoryOf(listOf("Mango juice 500 ml")))
        assertEquals(Category.TRAVEL, PhotoWords.categoryOf(listOf("Train ticket")))
        assertNull(PhotoWords.categoryOf(listOf("Thank you, see you for more")))
        assertEquals(Category.GROCERIES, PhotoWords.categoryOf(listOf("MORE", "Bill")))
    }

    @Test fun aPhotoNeverGivesCardBill() = runTest {
        val read = read(
            photo { line("SBI CARD"); row("Total", "1,000.00") },
            ownChoice = { CategoryChoice(Category.CARD_BILL) },
        )
        assertEquals(CategoryChoice(Category.OTHER), read.category)
    }

    @Test fun anOwnRuleOfOtherIsNoAnswer() = runTest {
        val read = read(PhotoSamples.bill, ownChoice = { CategoryChoice(Category.OTHER) })
        assertEquals(CategoryChoice(Category.MEDICAL), read.category)
    }

    // ---- Date ----

    @Test fun datesAreReadDayFirstInEveryForm() = runTest {
        val nov15 = LocalDate.of(2026, 11, 15)
        for (printed in listOf("15/11/26", "15-11-2026", "15.11.26", "15 Nov 2026", "15-Nov-26", "2026-11-15")) {
            assertEquals(printed, nov15, read(photo { line("SHARMA STORES"); line("Date: $printed"); row("Total", "10") }).date)
        }
        // 03/11 is 3 November, not 11 March.
        assertEquals(LocalDate.of(2026, 11, 3), read(photo { line("SHARMA STORES"); line("03/11/2026") }).date)
    }

    @Test fun onlyDatesInTheLast31DaysAndNotInTheFutureAreFilled() = runTest {
        assertEquals(LocalDate.of(2026, 10, 16), read(photo { line("SHARMA STORES"); line("16/10/2026") }).date)
        assertNull(read(photo { line("SHARMA STORES"); line("15/10/2026") }).date)
        assertNull(read(photo { line("SHARMA STORES"); line("17/11/2026") }).date)
        assertNull(read(photo { line("SHARMA STORES"); line("31/02/2026") }).date)
    }

    @Test fun aDueDateOrAPacksDateIsNotTheDayOfBuying() = runTest {
        val read = read(photo { line("CITY POWER"); line("Due Date 20/11/2026"); line("Mfg 10/11/2026"); line("Bill date 12/11/2026") })
        assertEquals(LocalDate.of(2026, 11, 12), read.date)
    }

    // ---- Privacy ----

    @Test fun nothingReadShowsInAStringOfItself() = runTest {
        val read = read(PhotoSamples.bill)
        assertFalse(read.toString().contains("Apollo"))
        assertFalse(PhotoSamples.bill.toString().contains("Apollo"))
        assertFalse(PhotoSamples.bill.lines.first().toString().contains("APOLLO"))
        assertFalse(PhotoReadResult.Read(PhotoSamples.bill).toString().contains("APOLLO"))
    }
}
