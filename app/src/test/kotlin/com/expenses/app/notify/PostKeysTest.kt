package com.expenses.app.notify

import com.expenses.parser.Channel
import com.expenses.parser.Confidence
import com.expenses.parser.Direction
import com.expenses.parser.InstrumentType
import com.expenses.parser.ParseResult
import com.expenses.parser.ParsedPayment
import com.expenses.parser.SkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keys a read notification is remembered by (spec.md (c)): hashes only, stable for the same post. Made-up values. */
class PostKeysTest {
    private val key = "0|com.google.android.gm|7|arjun.mail@example.com|10123"

    @Test fun keysAreShortHexAndNeverHoldTheirInput() {
        val facts = PostKeys.factsKey(ParseResult.Payment(payment()))!!
        val keys = listOf(PostKeys.postKey(key, 1_000L, facts), PostKeys.slotKey(key), facts)

        for (value in keys) {
            assertTrue(value, Regex("[0-9a-f]{32}").matches(value))
            assertFalse("arjun" in value || "Swiggy" in value || "632045671234" in value)
        }
    }

    @Test fun theSamePostGivesTheSameKeys() {
        val facts = PostKeys.factsKey(ParseResult.Payment(payment()))
        assertEquals(facts, PostKeys.factsKey(ParseResult.Payment(payment())))
        assertEquals(PostKeys.postKey(key, 1_000L, facts), PostKeys.postKey(key, 1_000L, facts))
        assertEquals(PostKeys.slotKey(key), PostKeys.slotKey(key))
    }

    @Test fun anotherPostInTheSamePlaceHasItsOwnPostKeyButTheSameSlot() {
        val facts = PostKeys.factsKey(ParseResult.Payment(payment()))
        assertNotEquals(PostKeys.postKey(key, 1_000L, facts), PostKeys.postKey(key, 2_000L, facts))
        val otherFacts = PostKeys.factsKey(ParseResult.Payment(payment(amountMinor = 6_000)))
        assertNotEquals(PostKeys.postKey(key, 1_000L, facts), PostKeys.postKey(key, 1_000L, otherFacts))
        assertNotEquals(PostKeys.postKey(key, 1_000L, facts), PostKeys.postKey(key, 1_000L, facts, plain = true))
        assertNotEquals(PostKeys.slotKey(key), PostKeys.slotKey("$key-2"))
    }

    @Test fun eachFactChangesTheFactsKey() {
        val base = PostKeys.factsKey(ParseResult.Payment(payment()))
        val changed = listOf(
            payment(direction = Direction.CREDIT),
            payment(amountMinor = 18_001),
            payment(currency = "USD"),
            payment(referenceId = "632045670000"),
            payment(counterparty = "Zomato"),
        ).map { PostKeys.factsKey(ParseResult.Payment(it)) }

        assertTrue(changed.none { it == base })
        assertEquals(changed.size, changed.toSet().size)
    }

    @Test fun nothingReadGivesNoFacts() {
        assertNull(PostKeys.factsKey(ParseResult.Unreadable(null)))
        assertNull(PostKeys.factsKey(ParseResult.Skipped(SkipReason.PROMOTION)))
    }

    @Test fun joinedValuesCannotRunTogether() {
        assertNotEquals(PostKeys.postKey("a1", 23L, null), PostKeys.postKey("a", 123L, null))
    }

    private fun payment(
        direction: Direction = Direction.DEBIT,
        amountMinor: Long = 18_000,
        currency: String = "INR",
        referenceId: String? = "632045671234",
        counterparty: String? = "Swiggy",
    ) = ParsedPayment(
        direction = direction,
        amountMinor = amountMinor,
        currency = currency,
        counterparty = counterparty,
        vpa = null,
        bank = null,
        instrumentType = InstrumentType.UNKNOWN,
        instrumentLast4 = null,
        channel = Channel.UPI,
        referenceId = referenceId,
        balanceMinor = null,
        occurredAtMillis = 0L,
        confidence = Confidence.HIGH,
    )
}
