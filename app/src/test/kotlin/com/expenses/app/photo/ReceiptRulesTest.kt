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

    @Test fun aGrandTotalIsTrustedBeforeATotal() = runTest {
        val read = read(
            photo {
                line("SHARMA STORES")
                row("Total", "900.00")
                row("Grand Total", "850.00")
            },
        )
        assertEquals(85_000L, read.amountMinor)
    }

    @Test fun theOrderOfTrustRunsFromGrandTotalToTotal() = runTest {
        val read = read(
            photo {
                line("SHARMA STORES")
                row("Total", "500.00")
                row("To Pay", "480.00")
                row("Bill Amount", "470.00")
                row("Net Payable", "460.00")
            },
        )
        assertEquals(46_000L, read.amountMinor)
    }

    @Test fun theNumberOnTheTotalLineItselfCounts() = runTest {
        val read = read(photo { line("SHARMA STORES"); line("Net Amount: Rs.1,234.50") })
        assertEquals(123_450L, read.amountMinor)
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

    @Test fun ofTwoTotalsTheLargestThatIsNotAfterCashWins() = runTest {
        val read = read(
            photo {
                line("SHARMA STORES")
                row("Total", "420.00")
                row("Total", "380.00")
                row("Cash Tendered", "500.00")
                row("Total", "500.00")
            },
        )
        assertEquals(42_000L, read.amountMinor)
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
