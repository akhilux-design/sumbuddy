package com.expenses.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * App follow-up 1 (v0.3.3 16, 18, 98, 99): an Info Row that opens something ends in a chevron, 24 wide at the end of
 * the line (8 after the text), on the left in right-to-left languages, and a tap on it opens what the row opens. Rows
 * without [InfoRow]'s `opens` (or with nothing to open) draw none. At mdpi one px is one dp; the row is 328 wide, as in
 * a list card on a 360 phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-mdpi")
class InfoRowChevronTest {
    @get:Rule
    val compose = createComposeRule()

    private var canvas = Color.Unspecified
    private var taps = 0

    private fun show(opens: Boolean, tappable: Boolean = true, direction: LayoutDirection = LayoutDirection.Ltr) {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                AppTheme(dark = false) {
                    canvas = AppTheme.colors.bgCanvas
                    Box(Modifier.width(ROW_WIDTH.dp).background(AppTheme.colors.bgCanvas)) {
                        InfoRow(
                            title = "Pays",
                            subtitle = "Bill",
                            icon = AppIcon.CheckCircle,
                            onClick = if (tappable) ({ taps++ }) else null,
                            opens = opens,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** How many pixels in the columns [from] until [until] are not the canvas. */
    private fun drawnBetween(from: Int, until: Int): Int {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        var drawn = 0
        for (x in from until until) for (y in 0 until pixels.height) if (pixels[x, y] != canvas) drawn++
        return drawn
    }

    @Test fun aRowThatOpensSomethingEndsInAChevron() {
        show(opens = true)
        assertTrue(drawnBetween(ROW_WIDTH - CHEVRON, ROW_WIDTH) > 0)
    }

    @Test fun otherRowsDrawNothingAtTheEnd() {
        show(opens = false)
        assertEquals(0, drawnBetween(ROW_WIDTH - CHEVRON, ROW_WIDTH))
    }

    @Test fun aRowWithNothingToOpenHasNoChevron() {
        show(opens = true, tappable = false)
        assertEquals(0, drawnBetween(ROW_WIDTH - CHEVRON, ROW_WIDTH))
    }

    @Test fun inRightToLeftTheChevronIsOnTheLeft() {
        show(opens = true, direction = LayoutDirection.Rtl)
        assertTrue(drawnBetween(0, CHEVRON) > 0)
    }

    @Test fun inRightToLeftOtherRowsDrawNothingOnTheLeft() {
        show(opens = false, direction = LayoutDirection.Rtl)
        assertEquals(0, drawnBetween(0, CHEVRON))
    }

    @Test fun aTapOnTheChevronOpensIt() {
        show(opens = true)
        compose.onNodeWithText("Pays", substring = true).performTouchInput {
            click(Offset(width - (CHEVRON / 2).dp.toPx(), centerY))
        }
        assertEquals(1, taps)
    }

    private companion object {
        const val ROW_WIDTH = 328
        const val CHEVRON = 24
    }
}
