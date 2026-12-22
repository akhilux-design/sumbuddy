package com.expenses.app.ui.screens.stats

import com.expenses.app.data.category.Category
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (S18; build/keep/v1.0.0/spec-G.md b12): amounts in the file use their currency's decimals ("54.10",
 * "4500" yen, "1.250" dinar) and every line ends with its currency's code. Robolectric for ICU.
 */
@RunWith(RobolectricTestRunner::class)
class StatsExportScaleTest {
    private val words = object : StatsCsvWords {
        override val header = listOf("Date", "Payee", "Category", "Amount", "Your share", "Account", "Whose", "Note", "Currency")

        override fun category(category: Category): String = category.name

        override fun account(account: com.expenses.app.ui.screens.onboarding.AccountItem): String = account.bank.orEmpty()

        override fun whose(whose: BiggestMeta): String = "Just you"
    }

    @Test fun amountsUseTheirCurrencysDecimals() {
        assertEquals("54.10", StatsCsv.amount(5_410, "USD"))
        assertEquals("4500", StatsCsv.amount(4_500, "JPY"))
        assertEquals("1.250", StatsCsv.amount(1_250, "KWD"))
        assertEquals("-0.005", StatsCsv.amount(-5, "KWD"))
        assertEquals("1240.50", StatsCsv.amount(124_050, "INR"))
    }

    @Test fun eachLineEndsWithItsCode() {
        val row = StatsExportRow(
            date = LocalDate.of(2026, 11, 12), payee = "Ramen bar", category = Category.FOOD, custom = null, amountMinor = 4_500,
            shareMinor = 4_500, account = null, whose = BiggestMeta.JustYou, note = null, currency = "JPY",
        )
        assertEquals(
            "\uFEFFDate,Payee,Category,Amount,Your share,Account,Whose,Note,Currency\r\n" +
                "2026-11-12,Ramen bar,FOOD,4500,4500,,Just you,,JPY\r\n",
            StatsCsv.text(listOf(row), words),
        )
    }
}
