package com.expenses.app.ui.screens.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 (build/keep/v1.0.0/spec-G.md b2): Activity's Search reads a number in the open currency's whole units, with its
 * mark or code allowed before it and a decimal comma after it, and compares each payment in its own currency's units.
 */
@RunWith(RobolectricTestRunner::class)
class ActivitySearchCurrencyTest {
    /** Whole Foods, $54.10. */
    private fun ActivitySearchQuery.findsWholeFoods(): Boolean =
        matches(texts = listOf("Whole Foods", null, "Groceries"), amountsPaise = listOf(5_410), currency = "USD")

    @Test fun dollarsAreFoundInWholeDollars() {
        assertTrue(ActivitySearchQuery.parse("54", "USD")!!.findsWholeFoods())
        assertTrue(ActivitySearchQuery.parse("\$54.10", "USD")!!.findsWholeFoods())
        assertTrue(ActivitySearchQuery.parse("usd 54", "USD")!!.findsWholeFoods())
        assertTrue(ActivitySearchQuery.parse("54,10", "USD")!!.findsWholeFoods())
        assertTrue(ActivitySearchQuery.parse("whole 54", "USD")!!.findsWholeFoods())
        assertFalse(ActivitySearchQuery.parse("5410", "USD")!!.findsWholeFoods())
    }

    @Test fun yenHaveNoCentsToDrop() {
        val lawson = { query: ActivitySearchQuery -> query.matches(listOf("Lawson"), listOf(4_500L), currency = "JPY") }
        assertTrue(lawson(ActivitySearchQuery.parse("4500", "JPY")!!))
        assertTrue(lawson(ActivitySearchQuery.parse("JP¥4,500", "JPY")!!))
        assertFalse(lawson(ActivitySearchQuery.parse("45", "JPY")!!))
    }

    @Test fun wholeUnitsByCurrency() {
        assertEquals(1_200L, ActivitySearchQuery.parseWhole("\$1,200.50", com.expenses.app.ui.format.CurrencyInfo.of("USD")))
        assertEquals(12L, ActivitySearchQuery.parseWhole("12,50", com.expenses.app.ui.format.CurrencyInfo.of("EUR")))
        assertEquals(1L, ActivitySearchQuery.parseWhole("1.250", com.expenses.app.ui.format.CurrencyInfo.of("KWD")))
        assertNull(ActivitySearchQuery.parseWhole("abc", com.expenses.app.ui.format.CurrencyInfo.of("USD")))
        // Rupees as before: "12,50" is 1250 rupees, a comma groups.
        assertEquals(1_250L, ActivitySearchQuery.parseWhole("12,50", com.expenses.app.ui.format.CurrencyInfo.Rupees))
    }
}
