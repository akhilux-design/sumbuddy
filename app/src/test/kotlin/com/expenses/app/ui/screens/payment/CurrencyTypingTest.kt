package com.expenses.app.ui.screens.payment

import com.expenses.app.lend.LendMath
import com.expenses.app.ui.format.MAX_AMOUNT_MINOR_OTHER
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.screens.lend.LoanForms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (build/keep/v1.0.0/spec-G.md b2): an amount is typed and read by its currency's decimals (none for yen,
 * three for Kuwaiti dinars), with its own cap; rupees read exactly as before. Robolectric for ICU.
 */
@RunWith(RobolectricTestRunner::class)
class CurrencyTypingTest {
    @Test fun dollarsTakeTwoDecimalsAndTheirMarkOrCode() {
        assertEquals(1_299L, parseAmountMinor("12.99", "USD"))
        assertEquals(1_299L, parseAmountMinor("\$12.99", "USD"))
        assertEquals(1_299L, parseAmountMinor("usd 12.99", "USD"))
        assertEquals(129_900L, parseAmountMinor("1,299", "USD"))
        assertEquals(50L, parseAmountMinor(".5", "USD"))
        assertNull(parseAmountMinor("12.999", "USD"))
        assertNull(parseAmountMinor("0", "USD"))
        assertNull(parseAmountMinor("12a", "USD"))
    }

    @Test fun aDecimalCommaOnlyOutsideRupees() {
        assertEquals(1_299L, parseAmountMinor("12,99", "EUR"))
        assertEquals(1_250L, parseAmountMinor("12,5", "EUR"))
        assertEquals(123_456L, parseAmountMinor("1,234.56", "EUR"))
        // Rupees as before: a comma groups.
        assertEquals(129_900L, parseAmountMinor("12,99"))
    }

    @Test fun yenTakeNoDecimalsAndDinarsThree() {
        assertEquals(4_500L, parseAmountMinor("4500", "JPY"))
        assertEquals(4_500L, parseAmountMinor("JP¥4,500", "JPY"))
        assertNull(parseAmountMinor("4500.5", "JPY"))
        assertEquals(1_234L, parseAmountMinor("1.234", "KWD"))
        assertEquals(1_200L, parseAmountMinor("1.2", "KWD"))
        assertNull(parseAmountMinor("1.2345", "KWD"))
    }

    @Test fun eachCurrencyHasItsCap() {
        assertEquals(MAX_AMOUNT_MINOR_OTHER, parseAmountMinor("9999999999.99", "USD"))
        assertNull(parseAmountMinor("10000000000", "USD"))
        assertEquals(MAX_AMOUNT_MINOR_OTHER, parseAmountMinor("999999999999", "JPY"))
        assertNull(parseAmountMinor("1000000000000", "JPY"))
        assertEquals(1_245_000_000L, parseAmountMinor("12,450,000", "IDR"))
        // ₹1 crore stays the rupee cap.
        assertEquals(1_000_000_000L, parseAmountMinor("10000000"))
        assertNull(parseAmountMinor("10000001"))
    }

    @Test fun fieldTextRoundTripsByDecimals() {
        assertEquals("12.99", amountFieldText(1_299, "USD"))
        assertEquals("45", amountFieldText(4_500, "USD"))
        assertEquals("0.05", amountFieldText(5, "USD"))
        assertEquals("4500", amountFieldText(4_500, "JPY"))
        assertEquals("1.250", amountFieldText(1_250, "KWD"))
        assertEquals("1200.50", amountFieldText(120_050))
        for ((minor, code) in listOf(1_299L to "USD", 4_500L to "JPY", 1_250L to "KWD", 7L to "KWD", 120_050L to "INR")) {
            assertEquals(minor, parseAmountMinor(amountFieldText(minor, code), code))
        }
    }

    @Test fun typingKeepsNoMoreDecimalsThanTheCurrencyHas() {
        assertEquals("12.99", cleanAmountText("12.999", "USD"))
        // Yen: the point and every digit after it go, never joining the whole part (45.5 is not 455).
        assertEquals("45", cleanAmountText("45.5", "JPY"))
        assertEquals("4,500", cleanAmountText("4,500.00", "JPY"))
        assertEquals(LoanForms.Result.Amount(4_500), LoanForms.read(cleanAmountText("4,500.00", "JPY"), "JPY"))
        assertEquals("12", cleanAmountText("12.", "JPY"))
        assertEquals("1.234", cleanAmountText("1.23456", "KWD"))
        assertEquals("1,2.3", cleanAmountText("1,2a.3.", "USD"))
        // Rupees as before 1.0.0: extra decimals are refused on save, not while typing.
        assertEquals("12.999", cleanAmountText("12.999"))
    }

    @Test fun theLongestAmountOfEveryKindFitsTheField() {
        for ((minor, code) in listOf(MAX_AMOUNT_MINOR_OTHER to "USD", MAX_AMOUNT_MINOR_OTHER to "JPY", MAX_AMOUNT_MINOR_OTHER to "KWD", 1_000_000_000L to "INR")) {
            val written = LoanForms.fieldText(minor, code)
            assertTrue("$code $written", written.length <= AMOUNT_TEXT_MAX)
            assertEquals(written, cleanAmountText(written, code))
            assertEquals(minor, parseAmountMinor(written, code))
        }
        assertEquals(16, "9,999,999,999.99".length)
    }

    @Test fun loanFormsReadInTheLoansCurrency() {
        assertEquals(LoanForms.Result.Amount(1_299), LoanForms.read("12.99", "USD"))
        assertEquals(LoanForms.Result.Amount(4_500), LoanForms.read("4,500", "JPY"))
        assertTrue(LoanForms.read("4,500.5", "JPY") is LoanForms.Result.Wrong)
        assertEquals("4500", LoanForms.fieldText(450_000))
        assertEquals("4500", LoanForms.fieldText(4_500, "JPY"))
        assertEquals("12.99", LoanForms.fieldText(1_299, "USD"))
        assertEquals("1234.567", LoanForms.fieldText(1_234_567, "KWD"))
    }

    /**
     * W11 review (BW11-10): an amount the app puts in a field loses its last digits as the person sees it: "12,000" less
     * its last 0 is 1,200, never 12.00, which "12,00" would be outside rupees.
     */
    @Test fun aFilledAmountLosesItsLastDigitsAsDrawn() {
        fun less(minor: Long, code: String, digits: Int) = parseAmountMinor(amountFieldText(minor, code).dropLast(digits), code)
        assertEquals(120_000L, less(1_200_000, "USD", 1))
        assertEquals(12_000L, less(1_200_000, "USD", 2))
        assertEquals(12_500L, less(125_000, "USD", 1))
        assertEquals(850_000L, less(8_500_000, "EUR", 1))
        assertEquals(125_000L, less(1_250_000, "KWD", 1))
        assertEquals(450L, less(4_500, "JPY", 1))
        assertEquals(120_000L, less(1_200_000, "INR", 1))
        for (code in listOf("USD", "EUR", "KWD", "JPY", "INR")) assertTrue(',' !in LoanForms.fieldText(123_456_789, code))
    }

    @Test fun loansAreCappedByCurrency() {
        assertEquals(LendMath.MAX_AMOUNT_MINOR, LendMath.maxAmountMinor("INR"))
        assertEquals(MAX_AMOUNT_MINOR_OTHER, LendMath.maxAmountMinor("JPY"))
    }

    @Test fun theYenDetailAmountIsWholeYen() = assertEquals("JP¥4,500", formatMoney(4_500, "JPY"))
}
