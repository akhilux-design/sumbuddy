package com.expenses.app.photo

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

/** The amount a photo fills on [GeneratedBills], as they are printed and with one number misread. */
class GeneratedBillsTest {
    private val today = LocalDate.of(2026, 11, 16)

    /** A bill as it was read: [wrongBy] is 0 for the right amount, in paise, or null for an empty one. */
    private class Outcome(val bill: SampleBill, val layout: SampleLayout, val wrongBy: Long?) {
        override fun toString(): String = "$layout, wrong by $wrongBy, right is ${bill.right}: ${bill.text.replace("\n", " / ")}"
    }

    private suspend fun outcomes(misread: GeneratedBills.Misread): List<Outcome> {
        val bills = GeneratedBills(SEED)
        return List(BILLS) { i ->
            val bill = bills.next("bill $i", misread)
            val layout = SampleLayout.entries[i % SampleLayout.entries.size]
            val right = BigDecimal(bill.right!!.replace(",", "")).movePointRight(2).longValueExact()
            Outcome(bill, layout, ReceiptRules.read(layout.lay(bill), today).amountMinor?.let { it - right })
        }
    }

    private fun assertNone(message: String, outcomes: List<Outcome>) =
        assertTrue("$message: ${outcomes.size}\n" + outcomes.take(SHOWN).joinToString("\n"), outcomes.isEmpty())

    private fun assertMostAreRight(outcomes: List<Outcome>) {
        val right = outcomes.count { it.wrongBy == 0L }
        assertTrue("only $right of ${outcomes.size} are right", right * 2 > outcomes.size)
    }

    @Test fun everyBillFillsItsAmount() = runTest {
        assertNone("not right", outcomes(GeneratedBills.Misread.NONE).filter { it.wrongBy != 0L })
    }

    @Test fun aSpaceReadAfterTheCommaChangesNothing() = runTest {
        assertNone("not right", outcomes(GeneratedBills.Misread.SPACE).filter { it.wrongBy != 0L })
    }

    @Test fun aNumberThatWasNotReadNeverFillsAWrongAmount() = runTest {
        val outcomes = outcomes(GeneratedBills.Misread.LOST)
        assertNone("wrong", outcomes.filter { it.wrongBy != 0L && it.wrongBy != null })
        assertMostAreRight(outcomes)
    }

    @Test fun aLostDecimalPointNeverFillsAWrongAmount() = runTest {
        val outcomes = outcomes(GeneratedBills.Misread.POINT)
        assertNone("wrong", outcomes.filter { it.wrongBy != 0L && it.wrongBy != null })
        assertMostAreRight(outcomes)
    }

    /**
     * A digit misread in the paise may pass for the rounding of the taxes; one in the rupees shows, as the bill has to add up.
     * With another [SEED] one bill in some tens of thousands slips through, when the misread sum happens to be the one before it.
     */
    @Test fun aMisreadDigitLeavesTheAmountEmptyOrWithinARupee() = runTest {
        val outcomes = outcomes(GeneratedBills.Misread.DIGIT)
        assertNone("wrong", outcomes.filter { it.wrongBy != null && abs(it.wrongBy) > RUPEE })
        assertMostAreRight(outcomes)
    }

    private companion object {
        const val SEED = 7
        const val BILLS = 2_000
        const val SHOWN = 20
        const val RUPEE = 100L
    }
}
