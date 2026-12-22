package com.expenses.app.ui.format

import com.expenses.app.data.model.Expense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (build/keep/v1.0.0/spec-G.md, decision 14 and b2): every currency is written with its own mark, read
 * from Android's ICU in en-IN, its own decimals and its own grouping. Robolectric, as plain JUnit has no ICU; rupees
 * need none ([MoneyTest]).
 */
@RunWith(RobolectricTestRunner::class)
class CurrencyInfoTest {
    private val nbsp = "\u00A0"

    @Test fun aSymbolIsTheMarkAndACodeOfLettersIsFollowedByANoBreakSpace() {
        assertEquals("\$", CurrencyInfo.of("USD").mark)
        assertEquals("€", CurrencyInfo.of("EUR").mark)
        assertEquals("£", CurrencyInfo.of("GBP").mark)
        assertEquals("JP¥", CurrencyInfo.of("JPY").mark)
        assertEquals("CA\$", CurrencyInfo.of("CAD").mark)
        assertEquals("CHF$nbsp", CurrencyInfo.of("CHF").mark)
        assertEquals("AED$nbsp", CurrencyInfo.of("AED").mark)
        assertEquals("KWD$nbsp", CurrencyInfo.of("KWD").mark)
        assertEquals("₹", CurrencyInfo.of("INR").mark)
    }

    /** A sign newer than every font (AED U+20C3, SAR U+20C1, OMR U+20C4) would be an empty box in an amount (OW-4). */
    @Test fun aSignNoFontHasYetIsNotAMark() {
        assertEquals("AED$nbsp", CurrencyInfo.markOf("AED", "\u20C3"))
        assertEquals("SAR$nbsp", CurrencyInfo.markOf("SAR", "\u20C1"))
        assertEquals("OMR$nbsp", CurrencyInfo.markOf("OMR", "OMR\u20C4"))
        assertEquals("\u20BA", CurrencyInfo.markOf("TRY", "\u20BA"))
        assertEquals("QQQ$nbsp", CurrencyInfo.markOf("QQQ", ""))
    }

    @Test fun decimalsAreTheCurrencysOwn() {
        assertEquals(2, CurrencyInfo.of("USD").scale)
        assertEquals(0, CurrencyInfo.of("JPY").scale)
        assertEquals(3, CurrencyInfo.of("KWD").scale)
        assertEquals(1L, CurrencyInfo.of("JPY").minorPerMajor)
        assertEquals(1_000L, CurrencyInfo.of("KWD").minorPerMajor)
    }

    @Test fun namesAreTheSpokenOnesOfTheDesign() {
        assertEquals("US dollar", CurrencyInfo.of("USD").nameSingular)
        assertEquals("US dollars", CurrencyInfo.of("USD").namePlural)
        assertEquals("Japanese yen", CurrencyInfo.of("JPY").namePlural)
        assertEquals("Indian rupees", CurrencyInfo.of("INR").namePlural)
    }

    @Test fun aCodeIsReadInAnyCaseAndOnceOnly() {
        assertEquals("USD", CurrencyInfo.of(" usd ").code)
        assertSame(CurrencyInfo.of("USD"), CurrencyInfo.of("usd"))
        assertSame(CurrencyInfo.Rupees, CurrencyInfo.of("inr"))
    }

    @Test fun capsAreACroreOfRupeesAndTwelveDigitsElsewhere() {
        assertEquals(1_000_000_000L, CurrencyInfo.of("INR").capMinor)
        assertEquals(MAX_AMOUNT_MINOR_OTHER, CurrencyInfo.of("USD").capMinor)
        assertEquals(MAX_AMOUNT_MINOR_OTHER, CurrencyInfo.of("JPY").capMinor)
        assertEquals(MAX_AMOUNT_MINOR_RUPEES, maxAmountMinor(Expense.INR))
        assertEquals(MAX_AMOUNT_MINOR_OTHER, maxAmountMinor("EUR"))
    }

    @Test fun dollarsGroupInThreesAndShowCentsOnlyWhenThereAreSome() {
        assertEquals("\$12.99", formatMoney(1_299, "USD"))
        assertEquals("\$45", formatMoney(4_500, "USD"))
        assertEquals("\$45.00", formatMoney(4_500, "USD", alwaysShowMinor = true))
        assertEquals("\$0.05", formatMoney(5, "USD"))
        assertEquals("\$0", formatMoney(0, "USD"))
        assertEquals("-\$12", formatMoney(-1_200, "USD"))
        assertEquals("\$1,234,567.89", formatMoney(123_456_789, "USD"))
        assertEquals("\$9,999,999,999.99", formatMoney(MAX_AMOUNT_MINOR_OTHER, "USD"))
        assertEquals("€54.10", formatMoney(5_410, "EUR"))
        assertEquals("£1,000", formatMoney(100_000, "GBP"))
    }

    @Test fun yenHaveNoDecimals() {
        // The 0.4.0 bug: ¥4,500 was read as hundredths, "JPY 45".
        assertEquals("JP¥4,500", formatMoney(4_500, "JPY"))
        assertEquals("JP¥999,999,999,999", formatMoney(MAX_AMOUNT_MINOR_OTHER, "JPY"))
    }

    @Test fun dinarsHaveThreeDecimalsAndACodeMark() {
        assertEquals("KWD${nbsp}1.250", formatMoney(1_250, "KWD"))
        assertEquals("KWD${nbsp}12", formatMoney(12_000, "KWD"))
        assertEquals("-KWD${nbsp}4.500", formatMoney(-4_500, "KWD"))
        assertEquals("CHF${nbsp}1,240", formatMoney(124_000, "CHF"))
    }

    @Test fun rupiahFitUnderTheCap() = assertEquals("IDR${nbsp}12,450,000", formatMoney(1_245_000_000, "IDR"))

    @Test fun rupeesAreWrittenAsFormatRupeesWritesThem() {
        listOf(0L, 5L, 45_000L, 120_050L, 1_824_000L, 12_345_678L, 1_000_000_000L, -15_000L).forEach {
            assertEquals(formatRupees(it), formatMoney(it, Expense.INR))
            assertEquals(formatRupees(it, alwaysShowPaise = true), formatMoney(it, Expense.INR, alwaysShowMinor = true))
        }
    }

    @Test fun theTagShowsOnlyOutsideRupees() {
        assertNull(currencyTag(Expense.INR))
        assertEquals("USD", currencyTag("USD"))
    }
}
