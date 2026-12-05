package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Loan Row on a 360dp phone (design/spec/screens/03-getting-paid-back 42): its text, beside the icon, is 248dp wide
 * (328 less padding 12 on each side, the 44dp icon and a gap of 12). At the normal font size the amount and the status
 * sit at the end, as drawn; at a large font size the status goes under the text, so the note and the day keep their
 * room. Text is measured with the real fonts (native graphics).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h2000dp")
class LoanRowTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(fontScale: Float, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(dark = false) { content() }
            }
        }
    }

    /** The text beside the icon of a row 328dp wide. */
    private fun showBody(fontScale: Float) = show(fontScale) {
        Box(Modifier.width(248.dp)) {
            LoanRowBody(title = "Concert tickets", subtitle = "12 Nov · ₹3,000 still out", amount = "₹5,000", status = LoanStatus.PART_REPAID)
        }
    }

    private fun boundsOfText(text: String): DpRect = compose.onNodeWithText(text).getUnclippedBoundsInRoot()

    private fun boundsOfStatus(words: String): DpRect = compose.onNodeWithContentDescription(words).getUnclippedBoundsInRoot()

    @Test fun atTheNormalFontSizeTheStatusSitsUnderTheAmountAsDrawn() {
        showBody(fontScale = 1f)
        val status = boundsOfStatus("Part repaid")
        val amount = boundsOfText("₹5,000")
        val subtitle = boundsOfText("12 Nov · ₹3,000 still out")
        assertTrue("status at the end, right of the text", status.left >= subtitle.right)
        assertTrue("status under the amount", status.top >= amount.bottom)
        assertTrue("both end at the row's end", status.right == amount.right)
    }

    @Test fun at130PercentTheStatusGoesUnderTheText() = assertStatusUnderTheText(1.3f)

    @Test fun at200PercentTheStatusGoesUnderTheText() = assertStatusUnderTheText(2f)

    private fun assertStatusUnderTheText(scale: Float) {
        showBody(scale)
        val status = boundsOfStatus("Part repaid")
        val title = boundsOfText("Concert tickets")
        val subtitle = boundsOfText("12 Nov · ₹3,000 still out")
        val amount = boundsOfText("₹5,000")
        assertTrue("status under the text", status.top >= subtitle.bottom)
        assertTrue("status at the start", status.left == title.left)
        assertTrue("amount at the end", amount.left >= subtitle.right)
        // The text has what the amount leaves, not the one or two letters the status left it.
        assertTrue("text room ${subtitle.right - subtitle.left}", subtitle.right - subtitle.left >= 96.dp)
    }

    @Test fun aWholeRowAt200PercentStaysReadable() {
        show(fontScale = 2f) {
            Box(Modifier.width(328.dp)) {
                LoanRow(
                    title = "Concert tickets",
                    subtitle = "12 Nov · ₹3,000 still out",
                    amount = "₹5,000",
                    status = LoanStatus.PART_REPAID,
                    description = "Concert tickets, 12 Nov, ₹5,000, ₹3,000 still out",
                )
            }
        }
        val row = compose.onNodeWithContentDescription("Concert tickets, 12 Nov, ₹5,000, ₹3,000 still out").getUnclippedBoundsInRoot()
        // Squeezed by the status, the day line fell apart one or two letters a line (well over 400dp).
        assertTrue("row height ${row.bottom - row.top}", row.bottom - row.top <= 360.dp)
    }
}
