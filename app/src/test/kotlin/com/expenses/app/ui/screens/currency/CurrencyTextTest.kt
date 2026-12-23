package com.expenses.app.ui.screens.currency

import android.content.res.Resources
import com.expenses.app.data.model.Expense
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The words of the currency screens (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b3, b4, b6; G 182 to G 192). */
@RunWith(RobolectricTestRunner::class)
class CurrencyTextTest {
    private val resources: Resources = RuntimeEnvironment.getApplication().resources
    private val november = YearMonth.of(2026, 11)

    private fun delete(typed: Int = 0, loans: Int = 0, fromPhone: Int = 0) =
        deleteBody(resources, CurrencyDeleteAsk("USD", typed = typed, loans = loans, fromPhone = fromPhone))

    @Test fun theDeleteDialogSaysWhatGoesAndWhatStaysFromTheCounts() {
        assertEquals(
            "6 payments and 1 loan in US dollars are deleted. 3 card payments from your bank messages go back under " +
                "rupees, where they are not counted. This cannot be undone.",
            delete(typed = 6, loans = 1, fromPhone = 3),
        )
    }

    @Test fun eachPartOfTheDeleteDialogIsThereOnlyAboveZeroAndInTheRightNumber() {
        assertEquals("1 payment in US dollars is deleted. This cannot be undone.", delete(typed = 1))
        assertEquals("2 payments in US dollars are deleted. This cannot be undone.", delete(typed = 2))
        assertEquals("1 loan in US dollars is deleted. This cannot be undone.", delete(loans = 1))
        assertEquals("1 payment and 2 loans in US dollars are deleted. This cannot be undone.", delete(typed = 1, loans = 2))
        assertEquals(
            "1 card payment from your bank messages goes back under rupees, where it is not counted. This cannot be undone.",
            delete(fromPhone = 1),
        )
    }

    @Test fun keepApartSaysWhatMovesOnlyWhenPhoneRowsMove() {
        val first = "Payments and loans in US dollars stay separate from your rupees. Nothing is converted. Bank messages " +
            "in rupees stay in rupees."
        assertEquals(first, keepApartBody(resources, "USD", moving = 0))
        assertEquals("$first\n\n3 card payments in US dollars from your bank messages move here.", keepApartBody(resources, "USD", 3))
        assertEquals("$first\n\n1 card payment in US dollars from your bank messages moves here.", keepApartBody(resources, "USD", 1))
    }

    @Test fun eachAddRowShowsTheCodeAndHow1234Point5LooksInIt() {
        assertEquals("USD · $1,234.50", addRowDetail(resources, "USD"))
        assertEquals("AED · AED\u00A01,234.50", addRowDetail(resources, "AED"))
        assertEquals("CAD · CA$1,234.50", addRowDetail(resources, "CAD"))
        assertEquals("JPY · JP¥1,234", addRowDetail(resources, "JPY"))
        assertEquals("KWD · KWD\u00A01,234.500", addRowDetail(resources, "KWD"))
    }

    @Test fun aSheetRowSaysThisMonthsSpendingInItsOwnCurrencyOrNothing() {
        assertEquals("₹18,240 in November", sheetRowTotal(resources, Expense.INR, 1_824_000, november))
        assertEquals("$412.50 in November", sheetRowTotal(resources, "USD", 41_250, november))
        assertEquals("€86 in November", sheetRowTotal(resources, "EUR", 8_600, november))
        assertEquals("Nothing in November", sheetRowTotal(resources, "AED", 0, november))
    }

    /** W11 review (BW11-7): a month with income in it is never said to have nothing. */
    @Test fun aSheetRowWithOnlyIncomeSaysNothingWasSpent() {
        assertEquals("Nothing spent in November", sheetRowTotal(resources, "USD", 0, november, hasIncome = true))
        assertEquals("$412.50 in November", sheetRowTotal(resources, "USD", 41_250, november, hasIncome = true))
    }
}
