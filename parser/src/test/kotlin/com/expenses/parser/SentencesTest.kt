package com.expenses.parser

import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a sentence ends ([Sentences]). */
class SentencesTest {
    private fun sentences(text: String): List<String> {
        val found = mutableListOf<String>()
        Sentences.without(text) { words, _ -> found += words.trim(); false }
        return found
    }

    @Test
    fun theStopOfRsBeforeANumberEndsNoSentence() {
        assertEquals(listOf("You paid Rs. 450 to Swiggy", "Rs. 20 cashback is pending"), sentences("You paid Rs. 450 to Swiggy. Rs. 20 cashback is pending"))
        assertEquals(listOf("Re. 1 debited", "rs. 45 paid"), sentences("Re. 1 debited! rs. 45 paid"))
        assertEquals(listOf("Amount in Rs", "Pay now"), sentences("Amount in Rs. Pay now"))
        assertEquals(listOf("Paid to S. Kumar on A/c no. 12", "Thanks"), sentences("Paid to S. Kumar on A/c no. 12. Thanks"))
    }
}
