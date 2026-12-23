package com.expenses.app.ui.screens.currency

import android.content.res.Resources
import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.parser.Direction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * "Delete US dollars?" counts income typed by hand apart from the payments (1.0.0 part I, build/keep/v1.0.0/spec-I.md
 * b10; G 187): "6 payments, 1 income and 1 loan".
 */
@RunWith(RobolectricTestRunner::class)
class CurrencyDeleteCountTest {
    private val test = TestDatabase()
    private val resources: Resources = RuntimeEnvironment.getApplication().resources

    @After fun close() = test.close()

    private fun words(typed: Int = 0, income: Int = 0, loans: Int = 0, fromPhone: Int = 0) =
        deleteBody(resources, CurrencyDeleteAsk("USD", typed = typed, loans = loans, fromPhone = fromPhone, income = income))

    @Test fun theDialogCountsIncomeApart() {
        assertEquals(
            "6 payments, 1 income and 1 loan in US dollars are deleted. 3 card payments from your bank messages go back under " +
                "rupees, where they are not counted. This cannot be undone.",
            words(typed = 6, income = 1, loans = 1, fromPhone = 3),
        )
        assertEquals("1 income in US dollars is deleted. This cannot be undone.", words(income = 1))
        assertEquals("2 payments and 1 income in US dollars are deleted. This cannot be undone.", words(typed = 2, income = 1))
        assertEquals("1 income and 1 loan in US dollars are deleted. This cannot be undone.", words(income = 1, loans = 1))
        // Without income the words are as before.
        assertEquals("6 payments and 1 loan in US dollars are deleted. This cannot be undone.", words(typed = 6, loans = 1))
    }

    @Test fun theDatabaseCountsTypedIncomeAmongTheTypedRows() = runTest {
        test.expenses.addManual(1_250, "Coffee", Category.FOOD, nov(10), currency = "USD")
        test.expenses.addManual(2_000, "Book", Category.SHOPPING, nov(11), currency = "USD")
        test.expenses.addManual(120_000, "Harbor Labs", Category.OTHER_INCOME, nov(12), currency = "USD", direction = Direction.CREDIT)
        test.expenses.addManual(200_000, "Mom", Category.POCKET_MONEY, nov(12), direction = Direction.CREDIT)

        val dollars = test.db.currencyDao().observeRowCounts().first().single { it.currency == "USD" }
        assertEquals(3, dollars.typed)
        assertEquals(1, dollars.typedIncome)
    }
}
