package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Currency Chip as the owner asked for it on 23 Dec 2026 (build/keep/v1.0.0/questions.md OW-1 to OW-3): no tick, so a
 * chip is as wide chosen as not, and a currency with no sign of its own says its code once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class CurrencyChipTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun aCurrencyWithNoSignOfItsOwnSaysItsCodeOnce() {
        assertNull(currencyChipSign("AED"))
        assertNull(currencyChipSign("CHF"))
        assertEquals("₹", currencyChipSign("INR"))
        assertEquals("$", currencyChipSign("USD"))
        assertEquals("CA$", currencyChipSign("CAD"))
    }

    @Test fun aChipIsAsWideChosenAsNot() {
        val codes = listOf("INR", "USD", "CAD", "AED")
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                Column {
                    for (code in codes) for (selected in listOf(true, false)) {
                        CurrencyChip(code, code, selected, onClick = {}, modifier = Modifier.testTag("$code $selected"))
                    }
                }
            }
        }
        fun size(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().size
        codes.forEach { assertEquals(it, size("$it true"), size("$it false")) }
        // The code alone is narrower than a sign and a code.
        assertTrue(size("AED true").width < size("USD true").width)
    }
}
