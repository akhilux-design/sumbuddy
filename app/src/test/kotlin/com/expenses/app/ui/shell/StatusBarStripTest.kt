package com.expenses.app.ui.shell

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Device check (0.3.3, item 8): on the four tabs, rows scrolled up showed through behind the clock and the status icons.
 * The design (`design/spec/screens/02-everyday/149-home-scrolled`) keeps the status bar on `color/bg/canvas` and cuts
 * the rows off at its lower edge. [MainScaffold] draws a canvas strip the status bar's height over the page; the
 * content keeps the status bar as its top padding, so at rest nothing moves.
 *
 * Each case stands for a list scrolled up: a solid row from the very top of the screen. At mdpi one px is one dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-mdpi")
class StatusBarStripTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var view: View
    private var canvas = Color.Unspecified
    private var padding: PaddingValues? = null

    private fun host(dark: Boolean = false) {
        compose.setContent {
            AppTheme(dark = dark) {
                view = LocalView.current
                canvas = AppTheme.colors.bgCanvas
                MainScaffold(active = MainTab.Home, onSelect = {}) { contentPadding ->
                    padding = contentPadding
                    Box(Modifier.fillMaxWidth().height(ROW_HEIGHT.dp).background(ROW))
                }
            }
        }
        compose.waitForIdle()
    }

    /** The phone reports a status bar [top] px high, as a real window does after it is laid out. */
    private fun statusBar(top: Int) {
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, top, 0, 0))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        compose.waitForIdle()
    }

    private fun colorAt(y: Int): Color {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        return pixels[pixels.width / 2, y]
    }

    private fun assertColor(what: String, expected: Color, shown: Color) {
        val diff = abs(shown.red - expected.red) + abs(shown.green - expected.green) + abs(shown.blue - expected.blue)
        assertTrue("$what: expected $expected, shown $shown", diff < TOLERANCE)
    }

    @Test fun rowsScrolledUpAreCutOffUnderTheStatusBar() {
        host()
        statusBar(STATUS)
        assertColor("behind the clock", canvas, colorAt(STATUS / 2))
        assertColor("the strip's last line", canvas, colorAt(STATUS - 1))
        assertColor("just under the status bar", ROW, colorAt(STATUS + 1))
    }

    @Test fun theStripIsTheCanvasInDarkToo() {
        host(dark = true)
        statusBar(STATUS)
        assertColor("behind the clock", canvas, colorAt(STATUS / 2))
        assertColor("just under the status bar", ROW, colorAt(STATUS + 1))
    }

    @Test fun theStripFollowsTheRealInsetNotAFixedHeight() {
        host()
        statusBar(TALL_STATUS)
        assertColor("behind a tall status bar", canvas, colorAt(TALL_STATUS - 1))
        assertColor("just under it", ROW, colorAt(TALL_STATUS + 1))
    }

    @Test fun withoutAStatusBarNothingIsCovered() {
        host()
        statusBar(0)
        assertColor("the top line", ROW, colorAt(0))
    }

    @Test fun theContentStillKeepsClearOfTheStatusBar() {
        host()
        statusBar(STATUS)
        // The resting layout of every tab is unchanged: the status bar is still the content's top padding.
        assertEquals(STATUS.dp, padding?.calculateTopPadding())
    }

    private companion object {
        /** A plain status bar, in px (dp at mdpi). */
        const val STATUS = 24

        /** A status bar around a tall camera cutout. */
        const val TALL_STATUS = 52

        const val ROW_HEIGHT = 200

        /** A colour no theme token uses. */
        val ROW = Color(0xFFE0115F)

        const val TOLERANCE = 0.05f
    }
}
