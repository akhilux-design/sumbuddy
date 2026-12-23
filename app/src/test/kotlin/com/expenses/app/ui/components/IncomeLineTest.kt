package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Income line of Home's and Your month's cards (1.0.0 part I; I 250, I 252, I 259): its height, stacking and words. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what does not fit is known
class IncomeLineTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(amountMinor: Long, currency: String = "INR", width: Dp = 288.dp, fontScale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(dark = false) {
                    Box(Modifier.width(width)) { IncomeLine(amountMinor, Modifier.testTag("line"), currency) }
                }
            }
        }
    }

    private fun line() = compose.onNodeWithTag("line")

    @Test fun oneLineOf38WithTheAmountSaidWithoutPlus() {
        show(8_500_000)
        line().assertContentDescriptionEquals("Income, ₹85,000")
        assertEquals(38f, line().getUnclippedBoundsInRoot().height.value, 0.5f)
    }

    @Test fun nothingCountedIsPlainZero() {
        show(0)
        line().assertContentDescriptionEquals("Income, ₹0")
    }

    @Test fun anotherCurrencyHasItsOwnMark() {
        show(120_000, currency = "USD")
        line().assertContentDescriptionEquals("Income, 1,200 US dollars")
    }

    /** Said by its name with its cents, and nothing counted too (W10 review, BW10-4). */
    @Test fun centsAreSaid() {
        show(120_050, currency = "USD")
        line().assertContentDescriptionEquals("Income, 1,200 US dollars 50 cents")
    }

    @Test fun nothingCountedInDollarsIsSaid() {
        show(0, currency = "USD")
        line().assertContentDescriptionEquals("Income, 0 US dollars")
    }

    @Test fun whatDoesNotFitStacksInsteadOfBeingCut() {
        show(1_23_45_67_890_00L, width = 160.dp, fontScale = 1.3f)
        assertTrue("${line().getUnclippedBoundsInRoot().height}", line().getUnclippedBoundsInRoot().height > 50.dp)
    }
}
