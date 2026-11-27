package com.expenses.app.ui.screens.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How Activity's Search field matches payments (v0.3.3 72 to 75). */
class ActivitySearchQueryTest {
    private fun query(text: String): ActivitySearchQuery = ActivitySearchQuery.parse(text)!!

    /** Swiggy, Food, a note, ₹450 whose share is ₹150. */
    private fun ActivitySearchQuery.findsSwiggy(): Boolean =
        matches(texts = listOf("Swiggy", "dinner with the team", "Food"), amountsPaise = listOf(45_000, 15_000, null))

    @Test fun aBlankFieldIsNoQuery() {
        assertNull(ActivitySearchQuery.parse(""))
        assertNull(ActivitySearchQuery.parse("   "))
    }

    @Test fun wordsMatchPayeeNoteOrCategoryInAnyCase() {
        assertTrue(query("swig").findsSwiggy())
        assertTrue(query("SWIGGY").findsSwiggy())
        assertTrue(query("the team").findsSwiggy())
        assertTrue(query("food").findsSwiggy())
        assertFalse(query("Zomato").findsSwiggy())
    }

    @Test fun everyWordMustBeFoundSomewhere() {
        assertTrue(query("swiggy  dinner").findsSwiggy())
        assertTrue(query(" swiggy 450 ").findsSwiggy())
        assertFalse(query("swiggy lunch").findsSwiggy())
        assertFalse(query("swiggy 300").findsSwiggy())
    }

    @Test fun aNumberMatchesTheWholePaymentOrTheShare() {
        assertTrue(query("450").findsSwiggy())
        assertTrue(query("150").findsSwiggy())
        assertFalse(query("45").findsSwiggy())
        assertFalse(query("300").findsSwiggy())
    }

    @Test fun aNumberMatchesASplitsWholeBill() {
        val share = query("558")
        assertTrue(share.matches(texts = listOf("Uber"), amountsPaise = listOf(18_600, 18_600, 55_800)))
    }

    @Test fun rupeeSignCommasAndPaiseAreIgnored() {
        val payment = listOf<Long?>(120_075)
        for (typed in listOf("1200", "1,200", "₹1,200", "₹ 1,200", "Rs 1200", "Rs.1,200", "INR 1200", "1200.50", "1,200.")) {
            assertTrue(typed, query(typed).matches(texts = listOf("Rent"), amountsPaise = payment))
        }
        assertFalse(query("1201").matches(texts = listOf("Rent"), amountsPaise = payment))
    }

    @Test fun aNumberIsAlsoFoundAsText() {
        assertTrue(query("302").matches(texts = listOf("Flat 302 dinner"), amountsPaise = listOf(10_000)))
    }

    @Test fun missingFieldsAreSkipped() {
        assertFalse(query("food").matches(texts = listOf(null, null, null), amountsPaise = listOf(null)))
        assertTrue(query("food").matches(texts = listOf(null, "Food"), amountsPaise = emptyList()))
    }

    @Test fun parseRupeesReadsOnlyAmounts() {
        assertEquals(1200L, ActivitySearchQuery.parseRupees("₹1,200.99"))
        assertEquals(450L, ActivitySearchQuery.parseRupees("rs450"))
        assertNull(ActivitySearchQuery.parseRupees("rent"))
        assertNull(ActivitySearchQuery.parseRupees("12.345"))
        assertNull(ActivitySearchQuery.parseRupees(".50"))
        assertNull(ActivitySearchQuery.parseRupees("₹"))
    }
}
