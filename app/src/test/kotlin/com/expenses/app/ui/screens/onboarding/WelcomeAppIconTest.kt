package com.expenses.app.ui.screens.onboarding

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
 * Welcome's app icon (1.0.0; owner, 23 Dec 2026, build/keep/v1.0.0/questions.md OW-7; design/spec/v1.0.0 H 239): the
 * launcher icon in a circle of 64 where the pink rupee coin was, with both of its layers.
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
        // The tile (the launcher icon's background layer) fills the circle to the middle of each side.
        for ((x, y) in listOf(INSET to side / 2, last to side / 2, side / 2 to INSET, side / 2 to last)) {
            val pixel = icon.getPixel(x, y)
            assertTrue("the tile at $x, $y", AndroidColor.green(pixel) > AndroidColor.red(pixel) + 20 && AndroidColor.green(pixel) > AndroidColor.blue(pixel) + 20)
        }
        // The foreground layer: the bright pocket and the gold coin above it.
        var pocket = 0
        var coin = 0
        for (y in 0 until side) for (x in 0 until side) {
            val pixel = icon.getPixel(x, y)
            val red = AndroidColor.red(pixel)
            val green = AndroidColor.green(pixel)
            val blue = AndroidColor.blue(pixel)
            if (green > 190 && red < 140) pocket++
            if (y < side / 2 && red > 220 && green > 170 && blue < 110) coin++
        }
        assertTrue("the pocket: $pocket", pocket > 2_000)
        assertTrue("the coin: $coin", coin > 500)
    }

    private companion object {
        const val PX_PER_DP = 3
        const val INSET = 3
    }
}
