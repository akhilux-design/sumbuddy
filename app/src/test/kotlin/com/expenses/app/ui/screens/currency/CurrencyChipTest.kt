package com.expenses.app.ui.screens.currency

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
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

    /** A row or column of a chip's picture is part of its circle when it holds this many pixels of the circle's colour. */
    private val CirclePixels = 8

    /** Pixels in a dp at this test's density (xxhdpi). */
    private val PxPerDp = 3

    /** A soft edge and rounding: what a measured side may be short by, in pixels. */
    private val Soft = 2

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

    @Test fun aDrawnSignSitsInTheSameCircleAsATypedOneInTheTextsColour() {
        val codes = listOf("USD", "AED", "SAR", "OMR", "CHF")
        val scales = listOf(0.85f, 1f, 2f)
        val themes = listOf(false, true)
        val circle = mutableMapOf<Boolean, Int>()
        val ink = mutableMapOf<Boolean, Int>()
        compose.setContent {
            Column {
                for (dark in themes) AppTheme(dark = dark, reducedMotion = true) {
                    circle[dark] = AppTheme.colors.bgOnRaised.toArgb()
                    ink[dark] = AppTheme.colors.textPrimary.toArgb()
                    for (scale in scales) CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                        for (code in codes) CurrencyChip(code, code, false, onClick = {}, modifier = Modifier.testTag("$code $scale $dark"))
                    }
                }
            }
        }
        for (scale in scales) {
            fun chip(code: String, dark: Boolean) = compose.onNodeWithTag("$code $scale $dark").captureToImage().asAndroidBitmap()
            // Measured in Light, where no other part of a chip has the circle's colour (in Dark the outline has it).
            val typed = chip("USD", false).boundsOf(circle.getValue(false), atLeast = CirclePixels)
            assertTrue("USD's circle at $scale: $typed", typed != null && typed.width() == typed.height())
            for (code in listOf("AED", "SAR", "OMR")) {
                val bounds = chip(code, false).boundsOf(circle.getValue(false), atLeast = CirclePixels)
                assertEquals("$code's circle at $scale", typed, bounds)
                // The sign itself: pixels of exactly color/text/primary, with a third of its height clear on every side
                // inside the circle, and (the dirham and the riyal) never under 12 high.
                for (dark in themes) {
                    val sign = requireNotNull(chip(code, dark).boundsOf(ink.getValue(dark), within = bounds!!)) { "$code's sign at $scale, dark $dark" }
                    val clear = sign.height() / 3 - Soft
                    val said = "$code's sign at $scale, dark $dark: $sign in $bounds"
                    assertTrue(said, sign.left - bounds.left >= clear && bounds.right - sign.right >= clear)
                    assertTrue(said, sign.top - bounds.top >= clear && bounds.bottom - sign.bottom >= clear)
                    if (code != "OMR") assertTrue(said, sign.height() >= 12 * PxPerDp - Soft)
                }
            }
            assertNull("CHF has no circle at $scale", chip("CHF", false).boundsOf(circle.getValue(false), atLeast = CirclePixels))
        }
    }

    @Config(qualifiers = "w411dp-h1600dp-420dpi")
    @Test fun aChipWithTheCodeAloneIsAsHighAsItsNeighboursToThePixel() {
        val scales = listOf(1f, 1.3f, 1.8f)
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                Column {
                    for (scale in scales) CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                        for (code in listOf("USD", "AED", "CHF")) CurrencyChip(code, code, false, onClick = {}, modifier = Modifier.testTag("$code $scale"))
                    }
                }
            }
        }
        fun height(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().size.height
        for (scale in scales) for (code in listOf("AED", "CHF")) assertEquals("$code at $scale", height("USD $scale"), height("$code $scale"))
    }

    @Test fun aTypedMarkOnTheTileStopsGrowingAtItsSidesAndIsNeverCutShort() {
        val codes = listOf("CHF", "CAD", "AUD")
        val scales = listOf(1f, 2f, 3f)
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                Column {
                    for (scale in scales) CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                        for (code in codes) CurrencyTile(code, onRaised = false, modifier = Modifier.testTag("$code $scale"))
                    }
                }
            }
        }
        for (code in codes) {
            fun ink(scale: Float): Rect {
                val tile = compose.onNodeWithTag("$code $scale").captureToImage().asAndroidBitmap()
                val ground = tile.getPixel(tile.width / 2, 4)
                val corner = tile.height * 12 / 40
                return requireNotNull(tile.boundsOf(within = Rect(0, corner, tile.width, tile.height - corner)) { it != ground }) { "$code at $scale" }
            }
            val design = ink(1f)
            val side = 120 * 4 / 40 - 2 // the tile is 120 px here: 4, less two pixels of rounding and soft edges
            for (scale in listOf(2f, 3f)) {
                val large = ink(scale)
                // As wide as the design's or wider (so not "C…"), and 4 clear at each side.
                assertTrue("$code at $scale is whole: $large against $design", large.width() >= design.width() - 1)
                assertTrue("$code at $scale keeps its sides: $large", large.left >= side && large.right <= 120 - side)
            }
            assertEquals("$code no longer grows", ink(2f).width().toFloat(), ink(3f).width().toFloat(), 2f)
        }
    }

    @Test fun aDrawnSignShowsOnTheTileAtEveryTextSizeWithItsClearSpace() {
        val scales = listOf(0.85f, 1f, 2f, 3f)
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
            val said = "${sign.code} at $scale"
            val inked = requireNotNull(tile.boundsOf(within = Rect(0, corner, tile.width, tile.height - corner)) { it != ground }) { "$said is drawn" }
            // A third of its height clear at each side, as the UAE's guide asks, at every size; and never under 12 high.
            val clear = inked.height() / 3 - Soft
            assertTrue("$said keeps its clear space: $inked", inked.left >= clear && tile.width - inked.right >= clear)
            assertTrue("$said keeps its clear space: $inked", inked.top >= clear && tile.height - inked.bottom >= clear)
            if (sign != DrawnCurrencySign.OmaniRial) assertTrue("$said is 12 high or more: $inked", inked.height() >= 12 * PxPerDp - Soft)
        }
    }

    /**
     * The box around the rows and columns of [within] (the whole picture) that hold [atLeast] or more pixels of [colour],
     * or of those [matches] takes. [atLeast] leaves out the odd pixel of a soft edge that happens to blend to [colour].
     */
    private fun Bitmap.boundsOf(
        colour: Int = 0,
        within: Rect = Rect(0, 0, width, height),
        atLeast: Int = 1,
        matches: (Int) -> Boolean = { it == colour },
    ): Rect? {
        val rows = IntArray(height)
        val columns = IntArray(width)
        for (y in within.top until within.bottom) for (x in within.left until within.right) {
            if (matches(getPixel(x, y))) {
                rows[y]++
                columns[x]++
            }
        }
        val ys = rows.indices.filter { rows[it] >= atLeast }
        val xs = columns.indices.filter { columns[it] >= atLeast }
        return if (ys.isEmpty() || xs.isEmpty()) null else Rect(xs.first(), ys.first(), xs.last() + 1, ys.last() + 1)
    }
}
