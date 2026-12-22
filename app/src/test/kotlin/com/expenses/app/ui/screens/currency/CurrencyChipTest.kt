package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Currency Chip and the Currency Tile as the owner asked for them on 23 Dec 2026 (build/keep/v1.0.0/questions.md OW-1
 * to OW-4): no tick, so a chip is as wide chosen as not; a currency with no sign of its own says its code once; and the
 * new signs of the UAE dirham, the Saudi riyal and the Omani rial are drawn on both, while amounts keep the code.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h1600dp-xxhdpi")
class CurrencyChipTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun onlyACurrencyWithNoSignOfItsOwnIsItsCodeAlone() {
        listOf("INR", "USD", "CAD", "AED", "SAR", "OMR").forEach { assertTrue(it, hasCurrencySign(it)) }
        listOf("CHF", "KWD", "QQQ").forEach { assertFalse(it, hasCurrencySign(it)) }
    }

    @Test fun theDrawnSignsAreForTilesOnlyAndAmountsKeepTheCode() {
        assertEquals(listOf("AED", "SAR", "OMR"), DrawnCurrencySign.entries.map { it.code })
        DrawnCurrencySign.entries.forEach { assertEquals("${it.code}\u00A0", CurrencyInfo.of(it.code).mark) }
        assertNull(DrawnCurrencySign.of("INR"))
        assertEquals(DrawnCurrencySign.UaeDirham, DrawnCurrencySign.of(" aed "))
        assertFalse(hasCurrencySign("chf"))
    }

    @Test fun aChipIsAsWideChosenAsNotAndHasACircleOnlyForASign() {
        val codes = listOf("INR", "USD", "CAD", "AED", "SAR", "OMR", "CHF")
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
        // A drawn sign sits in the same 32 circle as a typed one: only the code's own width differs.
        assertTrue(size("CHF true").width < size("AED true").width - 60)
        assertEquals(size("USD true").height, size("AED true").height)
    }

    @Test fun aDrawnSignsCircleGrowsWithTheTextAsATypedSignsDoes() {
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Column {
                        listOf("USD", "AED", "SAR", "OMR").forEach { CurrencyChip(it, it, false, onClick = {}, modifier = Modifier.testTag(it)) }
                    }
                }
            }
        }
        val typed = compose.onNodeWithTag("USD").fetchSemanticsNode().size.height
        // At 100% the chip is 40 and its touch area 48; here a typed sign's line of text is higher than the 32 circle.
        assertTrue("$typed", typed > 48 * 3)
        listOf("AED", "SAR", "OMR").forEach { assertEquals(it, typed, compose.onNodeWithTag(it).fetchSemanticsNode().size.height) }
    }

    @Test fun aDrawnSignShowsOnTheTileAtEveryTextSizeWithRoomAroundIt() {
        val scales = listOf(1f, 2f)
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                Column {
                    for (scale in scales) CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                        for (sign in DrawnCurrencySign.entries) CurrencyTile(sign.code, onRaised = false, modifier = Modifier.testTag("${sign.code} $scale"))
                    }
                }
            }
        }
        for (scale in scales) for (sign in DrawnCurrencySign.entries) {
            val tile = compose.onNodeWithTag("${sign.code} $scale").captureToImage().asAndroidBitmap()
            val ground = tile.getPixel(tile.width / 2, 4)
            // The rows between the tile's round corners (radius md, 12), so every other colour is the sign.
            val corner = tile.height * 12 / 40
            val inked = (0 until tile.width).filter { x -> (corner until tile.height - corner).any { y -> tile.getPixel(x, y) != ground } }
            assertTrue("${sign.code} at $scale is drawn", inked.isNotEmpty())
            val side = tile.width * 4 / 40 - 1 // 4, less a pixel of rounding
            assertTrue("${sign.code} at $scale keeps 4 at each side: $inked", inked.first() >= side && inked.last() < tile.width - side)
        }
    }
}
