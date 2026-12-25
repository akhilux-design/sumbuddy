package com.expenses.app.sms

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which names of two reports are one payee ([PayeeNames]). */
class PayeeNamesTest {
    @Test fun oneNameWrittenTwoWays() {
        for ((a, b) in listOf(
            "Swiggy" to "SWIGGY", "Uber" to "UBER INDIA", "Rahul Menon" to "RAHUL SURESH MENON", "R Menon" to "Rahul Menon",
            "Rahul M" to "MENON RAHUL", "Mr. Rahul Menon" to "Rahul Menon", "Sureshkumar" to "SURESH KUMAR", "Rahul" to "RAHUL MENO",
        )) {
            assertTrue("$a, $b", PayeeNames.same(a, b) && PayeeNames.same(b, a))
        }
    }

    @Test fun twoNames() {
        for ((a, b) in listOf(
            "Rahul Menon" to "Priya Nair", "Rahul Menon" to "Suresh Menon", "R M" to "Rahul Menon", "Al" to "Balaji", "Rahul Nair" to "Rahul Menon",
            "R Nair" to "P Nair", "" to "Rahul", null to "Rahul", "₹" to "Rahul",
        )) {
            assertFalse("$a, $b", PayeeNames.same(a, b) || PayeeNames.same(b, a))
        }
    }

    @Test fun aWordInCommon() {
        assertTrue(PayeeNames.shareAWord(listOf("Rahul Menon", null), listOf("SURESH MENON")))
        assertTrue(PayeeNames.shareAWord(listOf("Rahul Menon"), listOf(null, "rahul.m@okhdfc")))
        // The bank after the "@" and an initial say nothing of who it is.
        assertFalse(PayeeNames.shareAWord(listOf("priya@okhdfc"), listOf("rahul@okhdfc")))
        assertFalse(PayeeNames.shareAWord(listOf("R Menon"), listOf("R Nair")))
        assertFalse(PayeeNames.shareAWord(listOf(null), listOf(null)))
    }
}
