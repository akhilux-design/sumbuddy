package com.expenses.app.ui.screens.currency

import android.icu.util.Currency
import com.expenses.app.data.model.Expense
import java.text.Collator
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Which currencies can be added, their order, and the search of Add a currency (1.0.0 part G1,
 * build/keep/v1.0.0/spec-G.md b3; design/spec/v1.0.0 G 185, G 188 to G 190). Android's currency data needs Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
class CurrencySearchTest {
    private val codes = CurrencyCatalog.currentCodes()
    private val all = CurrencyCatalog.entries(codes)

    private fun found(query: String): List<String> = CurrencySearch.search(all, query).map { it.code }

    @Test fun everyCurrentCurrencyButRupeesCanBeAdded() {
        listOf("USD", "AED", "GBP", "EUR", "JPY", "KWD", "XAF", "XOF", "XPF", "XCD").forEach { assertTrue(it, it in codes) }
        assertFalse(Expense.INR in codes)
    }

    @Test fun currenciesNoLongerInUseAreNotOffered() {
        // Android still knows them, but they are not money anywhere today.
        val gone = listOf("DEM", "FRF", "ITL", "ESP")
        assertTrue(gone.all { code -> Currency.getAvailableCurrencies().any { it.currencyCode == code } })
        gone.forEach { assertFalse(it, it in codes) }
    }

    @Test fun metalsFundsAndTestCodesAreLeftOutThoughAndroidListsThem() {
        val today = Date()
        val listedByAndroid = CurrencyCatalog.NotMoney.filter { Currency.isAvailable(it, today, null) }
        assertTrue("Android lists some of them as current", listedByAndroid.isNotEmpty())
        listedByAndroid.forEach { assertFalse(it, it in codes) }
    }

    @Test fun allCurrenciesAreAToZByTheirNameWithACapital() {
        val names = all.map { it.name }
        assertEquals("Afghan afghani", names.first())
        val english = Collator.getInstance(Locale.ENGLISH).apply { strength = Collator.PRIMARY }
        assertEquals(names.sortedWith(english), names)
        assertTrue(names.indexOf("Albanian lek") < names.indexOf("Euro"))
        assertEquals("Euro", all.first { it.code == "EUR" }.name)
        assertEquals("US dollar", all.first { it.code == "USD" }.name)
    }

    @Test fun suggestedStartsWithTheRegionsCurrencyThenTheFixedOrderLeavingOutAddedOnes() {
        val available = codes
        assertEquals(
            listOf("USD", "AED", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD"),
            CurrencyCatalog.suggested(region = null, available = available, added = setOf(Expense.INR)),
        )
        assertEquals(
            listOf("JPY", "USD", "AED", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD"),
            CurrencyCatalog.suggested(region = "JPY", available = available, added = setOf(Expense.INR)),
        )
        // Rupees as the region add nothing; the region's currency once only; added ones are left out.
        assertEquals(
            listOf("USD", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD"),
            CurrencyCatalog.suggested(region = Expense.INR, available = available, added = setOf(Expense.INR, "AED")),
        )
        assertEquals(
            listOf("AED", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD"),
            CurrencyCatalog.suggested(region = "AED", available = available, added = setOf(Expense.INR, "USD")),
        )
    }

    @Test fun theSheetListsRupeesThenTheSuggestedOrderThenAToZ() {
        assertEquals(
            listOf("INR", "USD", "AED", "EUR", "AFN", "JPY", "CHF"),
            CurrencyCatalog.sheetOrder(listOf("JPY", "EUR", "INR", "CHF", "AED", "USD", "AFN")),
        )
    }

    @Test fun theRegionCurrencyComesFromThePhonesRegion() {
        assertEquals("AED", CurrencyCatalog.regionCurrency(Locale("en", "AE")))
        assertEquals("INR", CurrencyCatalog.regionCurrency(Locale("en", "IN")))
        assertNull(CurrencyCatalog.regionCurrency(Locale("en")))
    }

    @Test fun theStartOfAnyWordOfTheNameFindsIt() {
        val dollars = found("dol")
        listOf("USD", "CAD", "AUD", "SGD", "NZD", "HKD").forEach { assertTrue(it, it in dollars) }
        assertFalse("EUR" in dollars)
        // Inside a word is not the start of one.
        assertEquals(emptyList<String>(), found("ollar"))
        assertEquals(listOf("MAD", "AED"), found("dir"))
        assertEquals(listOf("USD"), found("us dol"))
    }

    @Test fun theCodeFindsIt() {
        assertEquals(listOf("USD"), found("usd"))
        assertEquals(listOf("KWD"), found("KWD"))
    }

    @Test fun countriesAndCitiesFindTheirCurrency() {
        assertEquals(listOf("AED"), found("Dubai"))
        assertEquals(listOf("AED"), found("emirates"))
        assertTrue("EUR" in found("germany"))
        assertTrue("SAR" in found("riyadh"))
        assertTrue("THB" in found("bangkok"))
    }

    @Test fun caseAccentsAndSpacesAreIgnored() {
        assertEquals(listOf("CHF"), found("  ZÜRICH "))
        assertEquals(found("dubai"), found("DUBAI"))
        assertTrue("EUR" in found("ÉURO"))
    }

    @Test fun nothingTypedListsEveryCurrencyAndNonsenseFindsNothing() {
        assertEquals(all, CurrencySearch.search(all, "   "))
        assertEquals(emptyList<String>(), found("xyz"))
    }

    @Test fun addCurrencyBrowsesSuggestedThenTheRestAndTagsAddedOnes() {
        val list = addCurrencyList(all, setOf(Expense.INR, "AED"), "", region = null) as AddCurrencyList.Browse
        assertEquals(listOf("USD", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD"), list.suggested.map { it.code })
        // A suggested currency already added is listed with the rest, tagged; nothing is listed twice.
        assertTrue(list.all.single { it.code == "AED" }.added)
        assertTrue(list.all.none { it.code in list.suggested.map { row -> row.code } })
        assertEquals(codes.size, list.suggested.size + list.all.size)
        assertFalse(list.suggested.any { it.added })
    }

    @Test fun addCurrencySearchesWithoutLabelsOrSaysNothingMatches() {
        val found = addCurrencyList(all, setOf(Expense.INR, "AED"), "dir", region = null) as AddCurrencyList.Found
        assertEquals(
            listOf(AddCurrencyRow("MAD", "Moroccan dirham", added = false), AddCurrencyRow("AED", "UAE dirham", added = true)),
            found.rows,
        )
        assertEquals(AddCurrencyList.NoMatch("xyz"), addCurrencyList(all, setOf(Expense.INR), " xyz ", region = null))
    }
}
