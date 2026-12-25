package com.expenses.app.photo

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The amount a photo fills, on every one of [SampleBills], however the reader hands over its rows ([SampleLayout]). */
class SampleBillsTest {
    private val today = LocalDate.of(2026, 11, 16)

    /** "right", "empty" or the wrong amount that was read. */
    private suspend fun outcome(bill: SampleBill, layout: SampleLayout): String {
        val read = ReceiptRules.read(layout.lay(bill), today, formCurrency = bill.form)
        return when (read.amountMinor) {
            bill.rightMinor() -> "right"
            null -> "empty"
            else -> "wrong: ${read.amountMinor} ${read.billCurrency}"
        }
    }

    private fun SampleBill.rightMinor(): Long? {
        val digits = Currency.getInstance(currency ?: form).defaultFractionDigits.let { if (it < 0) 2 else it }
        return right?.let { BigDecimal(it.replace(",", "")).movePointRight(digits).longValueExact() }
    }

    private suspend fun failures(isFailure: (SampleBill, String) -> Boolean): List<String> =
        SampleLayout.entries.flatMap { layout ->
            SampleBills.all.mapNotNull { bill ->
                outcome(bill, layout).takeIf { isFailure(bill, it) }?.let { "$bill ($layout): $it, right is ${bill.right}" }
            }
        }

    @Test fun noBillFillsAWrongAmount() = runTest {
        val wrong = failures { _, outcome -> outcome.startsWith("wrong") }
        assertTrue("${wrong.size} wrong:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun anOrdinaryBillFillsItsAmount() = runTest {
        val empty = failures { bill, outcome -> outcome == "empty" && !bill.mayBeEmpty }
        assertTrue("${empty.size} empty:\n" + empty.joinToString("\n"), empty.isEmpty())
    }

    @Test fun theCurrencyAndThePrintedPriceAreRightToo() = runTest {
        for (layout in SampleLayout.entries) for (bill in SampleBills.all) {
            val read = ReceiptRules.read(layout.lay(bill), today, formCurrency = bill.form)
            if (read.amountMinor == null) continue
            assertEquals("$bill ($layout)", bill.printed, read.printedPrice)
            bill.currency?.let { assertEquals("$bill ($layout)", it, read.billCurrency) }
            assertEquals("$bill ($layout)", read.amountMinor, read.amountIn(bill.currency ?: bill.form))
        }
    }

    @Test fun everySampleHasItsOwnName() {
        assertEquals(SampleBills.all.size, SampleBills.all.map { it.name }.toSet().size)
    }
}
