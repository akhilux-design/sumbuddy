package com.expenses.app.ui.theme

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.expenses.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The launcher icon is the Pocket Pal logo's soft 3D (clay) app icon (design/brand): the clay pocket and coin, rendered
 * by Figma per density, on the tile gradient through the token `color/brand/edge` of the light theme, and the
 * one-colour mark as the themed (monochrome) layer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherIconTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val px = (108 * app.resources.displayMetrics.density).toInt()

    @Test fun theTileRunsThroughTheBrandEdgeTokenOfTheLightTheme() {
        assertEquals(LightColors.brandEdge.toArgb(), ContextCompat.getColor(app, R.color.ic_launcher_background))
    }

    @Test fun bothLauncherIconsAreAdaptiveWithAMonochromeLayer() {
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val icon = ContextCompat.getDrawable(app, id)
            assertTrue(icon is AdaptiveIconDrawable)
            assertNotNull((icon as AdaptiveIconDrawable).monochrome)
            assertTrue("the foreground is the clay picture", icon.foreground is BitmapDrawable)
        }
    }

    @Test fun theTileAndTheMonochromeLayerAre108dpVectors() {
        for (id in listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_monochrome)) {
            val layer = ContextCompat.getDrawable(app, id)!!
            assertEquals(px, layer.intrinsicWidth)
            assertEquals(px, layer.intrinsicHeight)
        }
    }

    @Test fun theClayForegroundIs108dpAndTransparentOutsideThePocket() {
        val bitmap = (ContextCompat.getDrawable(app, R.mipmap.ic_launcher_foreground) as BitmapDrawable).bitmap
        assertEquals(px, bitmap.width)
        assertEquals(px, bitmap.height)
        for ((x, y) in listOf(0 to 0, px - 1 to 0, 0 to px - 1, px - 1 to px - 1)) {
            assertEquals("corner ($x, $y)", 0, Color.alpha(bitmap.getPixel(x, y)))
        }
        assertEquals("the pocket's middle is solid", 255, Color.alpha(bitmap.getPixel(px / 2, px / 2)))
    }
}
