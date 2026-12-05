package com.expenses.app.ui.theme

import android.app.Application
import android.graphics.drawable.AdaptiveIconDrawable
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

/**
 * The launcher icon is the Pocket Pal logo's adaptive icon (design/brand): the mark on the deep-green tile, whose colour
 * is the token `color/brand/edge` of the light theme, and the one-colour mark as the themed (monochrome) layer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LauncherIconTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Test fun theTileIsTheBrandEdgeTokenOfTheLightTheme() {
        assertEquals(LightColors.brandEdge.toArgb(), ContextCompat.getColor(app, R.color.ic_launcher_background))
    }

    @Test fun bothLauncherIconsAreAdaptiveWithAMonochromeLayer() {
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val icon = ContextCompat.getDrawable(app, id)
            assertTrue(icon is AdaptiveIconDrawable)
            assertNotNull((icon as AdaptiveIconDrawable).monochrome)
        }
    }

    @Test fun theLayersAre108dpVectors() {
        val px = (108 * app.resources.displayMetrics.density).toInt()
        for (id in listOf(R.drawable.ic_launcher_foreground, R.drawable.ic_launcher_monochrome)) {
            val layer = ContextCompat.getDrawable(app, id)!!
            assertEquals(px, layer.intrinsicWidth)
            assertEquals(px, layer.intrinsicHeight)
        }
    }
}
