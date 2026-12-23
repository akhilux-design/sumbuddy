package com.expenses.app.ui.screens.payment

import androidx.compose.ui.text.AnnotatedString
import com.expenses.app.data.category.Category
import com.expenses.app.ui.format.CurrencyInfo
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Add income's small rules (1.0.0 part I, S22): the words of the guess, the grouped amount, which income is near. */
class AddIncomeRulesTest {
    @Test fun theWordsNameTheCategory() {
        val expected = mapOf(
            Category.SALARY to listOf("Salary", "november PAYROLL", "Stipend, Nov"),
            Category.POCKET_MONEY to
                listOf("Mom", "mum", "Mummy", "My mother", "dad", "Papa", "father", "Pocket money", "pocket-money", "Mom's gift"),
            Category.GIFT to listOf("A gift from Nani", "Birthday", "shagun"),
            Category.INTEREST to listOf("FD interest"),
            Category.OTHER_INCOME to listOf("", "  ", "Harbor Labs", "Mumbai Traders", "Dadar rent", "Pocket", "Interesting Ltd", "Giftwala", "माँ"),
        )
        expected.forEach { (category, texts) -> texts.forEach { assertEquals(it, category, IncomeWords.guess(it)) } }
    }

    private fun shown(text: String, currency: String = "INR") = GroupedAmountTransformation(currency).filter(AnnotatedString(text))

    @Test fun theAmountIsDrawnGroupedWithItsMark() {
        mapOf(
            "2" to "₹2", "200" to "₹200", "2000" to "₹2,000", "85000" to "₹85,000", "1234567" to "₹12,34,567", "10000000" to "₹1,00,00,000",
            "2000." to "₹2,000.", "1234.5" to "₹1,234.5", ".5" to "₹.5",
            // Commas the person typed stay as they are.
            "85,000" to "₹85,000", "1,2" to "₹1,2",
        ).forEach { (typed, drawn) -> assertEquals(drawn, shown(typed).text.text) }
        // The mark is the currency's own, as the JVM's or the phone's locale data gives it.
        assertEquals(CurrencyInfo.of("USD").mark + "1,234,567.50", shown("1234567.50", "USD").text.text)
        assertEquals(CurrencyInfo.of("JPY").mark + "4,500", shown("4500", "JPY").text.text)
    }

    /** Every place of the cursor in the typed amount is drawn beside its own digit and comes back to itself. */
    @Test fun theCursorStaysBesideItsDigit() {
        listOf("7", "2000", "1234567", "85000.25", "85,000").forEach { typed ->
            val transformed = shown(typed)
            val drawn = transformed.text.text
            (0..typed.length).forEach { at ->
                val place = transformed.offsetMapping.originalToTransformed(at)
                assertEquals("$typed at $at", at, transformed.offsetMapping.transformedToOriginal(place))
                if (at > 0) assertEquals("$typed before $at", typed[at - 1], drawn[place - 1])
            }
            // Any touch in what is drawn, the mark and the commas too, is a place in what is typed, in order.
            val touched = (0..drawn.length).map { transformed.offsetMapping.transformedToOriginal(it) }
            assertTrue(typed, touched.all { it in 0..typed.length })
            assertEquals(typed, touched.sorted(), touched)
        }
    }

    @Test fun anIncomeIsAboutTheSameAmountWithinThreeDays() {
        val first = LocalDate.of(2026, 11, 1)
        val income = AlreadyIncome(8_500_000, "INR", "Bluepeak", first)
        assertTrue(income.isAbout(8_500_000, "INR", first))
        assertTrue(income.isAbout(8_500_000, "INR", first.plusDays(3)))
        assertTrue(income.isAbout(8_500_000, "INR", first.minusDays(3)))
        assertFalse(income.isAbout(8_500_000, "INR", first.plusDays(4)))
        assertFalse(income.isAbout(8_500_000, "INR", first.minusDays(4)))
        assertFalse(income.isAbout(8_500_001, "INR", first))
        assertFalse(income.isAbout(null, "INR", first))
        assertFalse(income.isAbout(8_500_000, "USD", first))
    }
}
