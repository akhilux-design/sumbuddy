package com.expenses.app.ui.format

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (build/keep/v1.0.0/spec-G.md "Accessibility names"): an amount outside rupees is read with its
 * currency's name, "$54.10" as "54 US dollars 10 cents", "AED 1,240" as "1,240 UAE dirhams"; rupees are read as
 * written. Robolectric, for ICU's names and the app's words.
 */
@RunWith(RobolectricTestRunner::class)
class SpokenMoneyTest {
    private val resources: Resources = ApplicationProvider.getApplicationContext<Context>().resources

    private fun spoken(minor: Long, currency: String) = spokenMoney(resources, minor, currency)

    @Test fun theSpecsTwoReadings() {
        assertEquals("54 US dollars 10 cents", spoken(5_410, "USD"))
        assertEquals("1,240 UAE dirhams", spoken(124_000, "AED"))
    }

    @Test fun wholeAmountsAndOne() {
        assertEquals("4,500 Japanese yen", spoken(4_500, "JPY"))
        assertEquals("1 US dollar", spoken(100, "USD"))
        assertEquals("1 US dollar 50 cents", spoken(150, "USD"))
        assertEquals("0 US dollars 1 cent", spoken(1, "USD"))
        assertEquals("15 euros", spoken(1_500, "EUR"))
    }

    @Test fun minorUnitsHaveTheirOwnWordWhereKnown() {
        assertEquals("1 Kuwaiti dinar 250 fils", spoken(1_250, "KWD"))
        assertEquals("12 British pounds 5 pence", spoken(1_205, "GBP"))
        assertEquals("12 British pounds 1 penny", spoken(1_201, "GBP"))
        assertEquals("3 UAE dirhams 50 fils", spoken(350, "AED"))
    }

    @Test fun otherwiseTheDecimalsComeBeforeTheName() {
        assertEquals("12.50 Swiss francs", spoken(1_250, "CHF"))
        assertEquals("12 Swiss francs", spoken(1_200, "CHF"))
    }

    @Test fun aNegativeAmountStartsWithMinus() = assertEquals("minus 12 US dollars 50 cents", spoken(-1_250, "USD"))

    @Test fun rupeesAreReadAsWritten() {
        assertNull(spoken(45_000, "INR"))
        assertNull(spokenMoneyIn(resources, "You lent ₹450 to Ravi", "INR"))
    }

    @Test fun amountsInATextAreReadByName() {
        assertEquals("You lent 4,500 Japanese yen to Ravi", spokenMoneyIn(resources, "You lent JP¥4,500 to Ravi", "JPY"))
        assertEquals("+12 US dollars 50 cents", spokenMoneyIn(resources, "+\$12.50", "USD"))
        assertEquals(
            "Rahul, still owes you 45 US dollars, 2 loans, 20 US dollars back",
            spokenMoneyIn(resources, "Rahul, still owes you \$45, 2 loans, \$20 back", "USD"),
        )
        assertEquals("1,240 UAE dirhams", spokenMoneyIn(resources, "AED\u00A01,240", "AED"))
        assertEquals("minus 1 Kuwaiti dinar 250 fils", spokenMoneyIn(resources, "-KWD\u00A01.250", "KWD"))
    }

    @Test fun onlyTheCurrencysOwnAmountsAreRead() {
        // A Canadian amount is not read as US dollars, a rupee amount stays rupees, and a text with none is left alone.
        assertNull(spokenMoneyIn(resources, "CA\$12.50", "USD"))
        assertNull(spokenMoneyIn(resources, "Your share ₹150", "USD"))
        assertNull(spokenMoneyIn(resources, "Activity", "USD"))
    }

    @Test fun everyWrittenAmountReadsAsItsSpokenOne() {
        val amounts = listOf(1L, 99L, 100L, 5_410L, 123_456_789L, -1_250L, MAX_AMOUNT_MINOR_OTHER)
        for (code in listOf("USD", "EUR", "GBP", "JPY", "KWD", "AED", "CHF", "CAD", "SGD", "IDR")) {
            for (minor in amounts) {
                assertEquals("$code $minor", spoken(minor, code), spokenMoneyIn(resources, formatMoney(minor, code), code))
            }
        }
    }
}
