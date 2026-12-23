package com.expenses.app.ui.screens.onboarding

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import com.expenses.app.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Welcome's app icon (1.0.0; owner, 23 Dec 2026, build/keep/v1.0.0/questions.md OW-7; design/spec/v1.0.0 H 239): the
 * launcher icon in a circle of 64 where the pink rupee coin was, with both of its layers, at 22, -2 in the illustration,
 * which is a fixed picture: the same on a phone that reads from right to left.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xxhdpi")
class WelcomeAppIconTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun theAppIconIsACircleOfSixtyFourWithTheTileThePocketAndTheCoin() {
        val ground = Color.Magenta
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                Box(modifier = Modifier.background(ground).testTag("icon")) { RoundAppIcon() }
            }
        }
        val icon = compose.onNodeWithTag("icon").captureToImage().asAndroidBitmap()
        val side = 64 * PX_PER_DP
        assertEquals(side, icon.width)
        assertEquals(side, icon.height)
        val last = side - 1 - INSET
        // A circle: its box's corners show what is behind it.
        for ((x, y) in listOf(INSET to INSET, last to INSET, INSET to last, last to last)) {
            assertEquals("corner $x, $y", ground.toArgb(), icon.getPixel(x, y))
        }
        // A circle and not a rounded square (the owner: "circle icon, not square"): on the diagonals the ground still
        // shows 5 px outside the circle, where a square with corners of up to 27 would be filled, and the icon shows
        // just inside it.
        for ((x, y) in listOf(OUTSIDE to OUTSIDE, side - 1 - OUTSIDE to OUTSIDE, OUTSIDE to side - 1 - OUTSIDE, side - 1 - OUTSIDE to side - 1 - OUTSIDE)) {
            assertEquals("outside the circle at $x, $y", ground.toArgb(), icon.getPixel(x, y))
        }
        for ((x, y) in listOf(INSIDE to INSIDE, side - 1 - INSIDE to INSIDE, INSIDE to side - 1 - INSIDE, side - 1 - INSIDE to side - 1 - INSIDE)) {
            assertNotEquals("inside the circle at $x, $y", ground.toArgb(), icon.getPixel(x, y))
        }
        // The tile (the launcher icon's background layer) fills the circle to the middle of each side.
        for ((x, y) in listOf(INSET to side / 2, last to side / 2, side / 2 to INSET, side / 2 to last)) {
            val pixel = icon.getPixel(x, y)
            assertTrue("the tile at $x, $y", AndroidColor.green(pixel) > AndroidColor.red(pixel) + 20 && AndroidColor.green(pixel) > AndroidColor.blue(pixel) + 20)
        }
        // The foreground layer: the bright pocket and the gold coin above it.
        var pocket = 0
        var coin = 0
        var pocketLeft = side
        var pocketRight = -1
        for (y in 0 until side) for (x in 0 until side) {
            val pixel = icon.getPixel(x, y)
            val red = AndroidColor.red(pixel)
            val green = AndroidColor.green(pixel)
            val blue = AndroidColor.blue(pixel)
            if (green > 190 && red < 140) {
                pocket++
                pocketLeft = minOf(pocketLeft, x)
                pocketRight = maxOf(pocketRight, x)
            }
            if (y < side / 2 && red > 220 && green > 170 && blue < 110) coin++
        }
        assertTrue("the pocket: $pocket", pocket > 2_000)
        assertTrue("the coin: $coin", coin > 500)
        // The layers are drawn 96 across, so the circle shows their middle 72 of 108 as a round launcher does: drawn 64
        // across the pocket would be two thirds as wide in a wide green ring, and drawn larger it would be cut.
        val pocketWidth = pocketRight - pocketLeft + 1
        assertEquals("the pocket's width, $pocketLeft to $pocketRight", POCKET_WIDTH.toFloat(), pocketWidth.toFloat(), 10f)
    }

    /**
     * The illustration 360 wide, as [direction] lays it out, on a ground no part of it has. Tagged [tag], and cut at its
     * own box, as a picture of it is: its cards and badge reach past it.
     */
    @Composable
    private fun Hero(tag: String, direction: LayoutDirection) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Box(modifier = Modifier.clipToBounds().background(Color.Magenta).testTag(tag)) { WelcomeHero() }
        }
    }

    /**
     * The app icon is in [hero] where design H 239 has it: a circle of 64 at 22, -2, so its centre is at 54, 30 (162, 90
     * in pixels here) and its top 2 above the illustration.
     */
    private fun assertTheIconIsInItsPlace(said: String, hero: Bitmap) {
        assertEquals(360 * PX_PER_DP, hero.width)
        // Just inside the circle at its left, right and bottom, and at the illustration's top edge: the icon's green tile.
        for ((x, y) in listOf(69 to 90, 255 to 90, 162 to 182, 162 to 0)) {
            val pixel = hero.getPixel(x, y)
            assertTrue("$said: the icon at $x, $y", AndroidColor.green(pixel) > AndroidColor.red(pixel) + 20 && AndroidColor.green(pixel) > AndroidColor.blue(pixel) + 20)
        }
        // Just outside it: the ground. The first card is 7 below the circle and the badge starts at 177.
        for ((x, y) in listOf(60 to 90, 264 to 90, 162 to 192)) {
            assertEquals("$said: beside the icon at $x, $y", Color.Magenta.toArgb(), hero.getPixel(x, y))
        }
    }

    @Test fun theAppIconSitsInTheIllustrationWhereTheDesignHasIt() {
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) { Hero("hero", LayoutDirection.Ltr) }
        }
        assertTheIconIsInItsPlace("Welcome", compose.onNodeWithTag("hero").captureToImage().asAndroidBitmap())
    }

    @Test fun theIllustrationIsTheSamePictureOnAPhoneThatReadsFromRightToLeft() {
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                Column {
                    Hero("ltr", LayoutDirection.Ltr)
                    Hero("rtl", LayoutDirection.Rtl)
                }
            }
        }
        val rtl = compose.onNodeWithTag("rtl").captureToImage().asAndroidBitmap()
        // Arabic, Urdu, Hebrew, Persian: the icon is still at the left, clear of the first card, not mirrored on to it.
        assertTheIconIsInItsPlace("right to left", rtl)
        // The same picture as left to right, to the pixel but for the drawing's own noise (2 of 255 here).
        val ltr = compose.onNodeWithTag("ltr").captureToImage().asAndroidBitmap()
        var furthest = 0
        for (y in 0 until rtl.height) for (x in 0 until rtl.width) {
            val one = rtl.getPixel(x, y)
            val other = ltr.getPixel(x, y)
            if (one != other) {
                furthest = maxOf(
                    furthest,
                    abs(AndroidColor.red(one) - AndroidColor.red(other)),
                    abs(AndroidColor.green(one) - AndroidColor.green(other)),
                    abs(AndroidColor.blue(one) - AndroidColor.blue(other)),
                )
            }
        }
        assertTrue("the same picture as left to right: a pixel differs by $furthest of 255", furthest <= SAME_PIXEL)
    }

    private companion object {
        const val PX_PER_DP = 3
        const val INSET = 3

        /** On a diagonal of the 192 px box: 5 px outside the circle, and inside a rounded square of any radius under 27. */
        const val OUTSIDE = 24

        /** On a diagonal: inside the circle. */
        const val INSIDE = 32

        /** How wide the pocket's bright green is in the circle, in px, with the layers 96 across (measured: 28 to 162). */
        const val POCKET_WIDTH = 135

        /** Two drawings of one picture differ by no more than this in a pixel's red, green or blue, of 255. */
        const val SAME_PIXEL = 8
    }
}
