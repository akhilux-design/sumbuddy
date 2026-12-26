package com.expenses.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MoneySigns.currencyOf], the one currency reader of the app (plan-1.0.md 1.5 item 4), and the amounts the parser reads
 * with the same table (spec-G.md b8). Made-up messages only.
 */
class MoneySignsTest {
    private val parser = SmsParser()
    private val nov16 = 1_794_800_000_000L

    @Test
    fun theDollarSignsNameTheirCurrencies() {
        val expected = mapOf(
            "$" to "USD", "US$" to "USD", "S$" to "SGD", "A$" to "AUD", "AU$" to "AUD", "C$" to "CAD", "CA$" to "CAD",
            "HK$" to "HKD", "NZ$" to "NZD",
        )
        for ((token, code) in expected) assertEquals(token, code, MoneySigns.currencyOf(token))
    }

    @Test
    fun euroAndPoundSigns() {
        assertEquals("EUR", MoneySigns.currencyOf("€"))
        assertEquals("GBP", MoneySigns.currencyOf("£"))
    }

    @Test
    fun theYenSignIsNotReadButTheCodesAre() {
        assertNull(MoneySigns.currencyOf("¥"))
        assertEquals("JPY", MoneySigns.currencyOf("JPY"))
        assertEquals("CNY", MoneySigns.currencyOf("CNY"))
    }

    @Test
    fun rupeesInEveryForm() {
        for (token in listOf("₹", "₨", "Rs", "Rs.", "RS", "rs", "INR", "inr", "INR:", "Rupees", "RUPEES")) {
            assertEquals(token, "INR", MoneySigns.currencyOf(token))
        }
    }

    @Test
    fun everyForeignCodeInCapitalsIsItself() {
        assertTrue(MoneySigns.FOREIGN_CODES.containsAll(listOf("USD", "EUR", "GBP", "AED", "SGD", "JPY", "THB")))
        for (code in MoneySigns.FOREIGN_CODES) assertEquals(code, MoneySigns.currencyOf(code))
    }

    @Test
    fun wordsAndUnknownSignsAreNotMoney() {
        for (token in listOf("", " ", "try", "usd", "Usd", "php", "R$", "MX$", "us$", "s$", "XYZ", "INRS", "Rs 50", "¥", "₩", "dollar")) {
            assertNull(token, MoneySigns.currencyOf(token))
        }
    }

    @Test
    fun spacesAndAClosingDotAreIgnored() {
        assertEquals("USD", MoneySigns.currencyOf(" USD "))
        assertEquals("INR", MoneySigns.currencyOf(" Rs. "))
        assertEquals("AED", MoneySigns.currencyOf("AED:"))
    }

    /** The parser reads the currency of an SMS amount with the same table: what a bill or a notification would name. */
    @Test
    fun anSmsAmountTakesTheCurrencyTheTableGivesItsToken() {
        val tokens = listOf("$", "US$", "S$", "A$", "AU$", "C$", "CA$", "HK$", "NZ$", "€", "£", "Rs", "INR", "₹") +
            MoneySigns.FOREIGN_CODES.filter { it != "JPY" && it != "KRW" && it != "VND" && it != "IDR" && it != "CLP" && it != "ISK" && it != "UGX" }
        val wrong = tokens.mapNotNull { token ->
            val result = parser.parse(SmsMessage("VM-HDFCBK", "$token 12.50 spent on HDFC Bank Card XX4521 at SHOP on 16-11-26.", nov16))
            val currency = (result as? ParseResult.Payment)?.payment?.currency
            if (currency == MoneySigns.currencyOf(token)) null else "$token read as $currency"
        }
        assertTrue("$wrong", wrong.isEmpty())
    }

    @Test
    fun aCodeAfterTheAmountIsReadForForeignCodesOnly() {
        assertEquals("USD" to 1250L, first("12.50 USD spent"))
        assertEquals("EUR" to 4500L, first("45,00 EUR spent"))
        assertEquals("OMR" to 4125L, first("4.125 OMR spent"))
        // "Rs" and "INR" after an amount are not read, as before 1.0.0.
        assertNull(first("450 Rs spent"))
        assertNull(first("450 INR spent"))
    }

    /** SBI prints "debited by 320.0" for rupees; with a code after it, it is that currency's amount, with decimals or without. */
    @Test
    fun anAmountAfterDebitedByWithForWithItsCodeIsInThatCurrency() {
        val bodies = mapOf(
            "Your HDFC Bank Forex Card XX1234 has been debited with 45.50 USD at AMAZON on 16-11-26. Avl bal USD 210.00" to ("USD" to 4550L),
            "Your HDFC Bank Forex Card XX1234 has been debited for 45.50 AED at CARREFOUR on 16-11-26. Avl bal AED 210.00" to ("AED" to 4550L),
            "Your HDFC Bank Forex Card XX1234 has been debited by 45.50 USD at AMAZON on 16-11-26. Avl bal USD 210.00" to ("USD" to 4550L),
            "Your HDFC Bank Forex Card XX1234 has been debited with 45 USD at AMAZON on 16-11-26. Avl bal USD 210.00" to ("USD" to 4500L),
            "Your HDFC Bank Forex Card XX1234 has been credited with 500.00 USD on 16-11-26. Avl bal USD 710.00" to ("USD" to 50_000L),
            // No code of its own: rupees, whatever is printed further on.
            "Dear UPI user A/C X4521 debited by 320.50 on date 16Nov26 trf to THE USD 5 STORE Refno 632012340001. -SBI" to ("INR" to 32_050L),
            "Dear UPI user A/C X4521 debited by 320.50 trf to THE 100 NOK CAFE Refno 632012340001. -SBI" to ("INR" to 32_050L),
            "Dear UPI user A/C X4521 debited by 320.50 USD 5 STORE Refno 632012340001. -SBI" to ("INR" to 32_050L),
        )
        for ((body, amount) in bodies) {
            val payment = (parser.parse(SmsMessage("VM-HDFCBK", body, nov16)) as ParseResult.Payment).payment
            assertEquals(body, amount, payment.currency to payment.amountMinor)
        }
    }

    @Test
    fun aDecimalCommaIsReadOnlyInAnotherCurrency() {
        assertEquals("EUR" to 1250L, first("EUR 12,50 spent"))
        assertEquals("EUR" to 1250L, first("€12,5 spent"))
        assertEquals("USD" to 150_000L, first("$1,500 spent"))
        assertEquals("EUR" to 12_345_600L, first("EUR 1,234,56 spent"))
        // Rupees exactly as before: "Rs 12,50" is 1,250 rupees.
        assertEquals("INR" to 125_000L, first("Rs 12,50 spent"))
    }

    @Test
    fun aDateTimeOrNumberBeforeACodeIsNotAnAmount() {
        assertEquals("USD" to 1250L, first("on 16-11-2026 USD 12.50 spent"))
        assertEquals("USD" to 1250L, first("on 16 Nov 2026 USD 12.50 spent"))
        assertNull(first("at 10:15 USD"))
        assertNull(first("card XX4521 USD"))
        assertNull(first("ref 16/11/26 EUR"))
    }

    @Test
    fun aSignGluedToAWordIsNotRead() {
        assertNull(first("R$50.00 spent"))
        assertNull(first("MX$50.00 spent"))
        assertNull(first("a$5 spent"))
        assertEquals("USD" to 500L, first("a $5 spent"))
    }

    private fun first(text: String): Pair<String, Long>? = Amounts.all(text).firstOrNull()?.let { it.currency to it.minor }
}
