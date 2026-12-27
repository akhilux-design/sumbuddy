package com.expenses.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Statistics, Time at a larger text size: the dates under the bars were cut in a row 18 high, and the line under the chosen
 * bar's label ran into it. Made-up sums only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes and pixels
class BarChartLargerTextTest {
    @get:Rule
    val compose = createComposeRule()

    /** December, a bar a day with the 11th chosen, in the width of the card on a 360 wide phone. */
    private fun check(fontScale: Float, height: Int? = null) {
        RuntimeEnvironment.setFontScale(fontScale)
        val days = 31
        val values = List(days) { if (it == CHOSEN) 100_000L else 20_000L }
        var leader = Color.Unspecified
        compose.setContent {
            AppTheme(dark = false) {
                leader = AppTheme.colors.borderStrong
                Box(Modifier.width(296.dp).background(AppTheme.colors.bgSurface).testTag("chart")) {
                    BarChart(
                        values = values,
                        chosen = CHOSEN,
                        onChoose = {},
                        amounts = values.map { "₹${it / 100}" },
                        whens = List(days) { "${it + 1} Dec" },
                        descriptions = List(days) { "${it + 1} Dec, ₹${values[it] / 100}" },
                        axisLabels = List(days) { if (it == 0 || it == 15 || it == 30) "${it + 1} Dec" else null },
                        averageMinor = 0,
                    )
                }
            }
        }
        compose.waitForIdle()
        for (date in listOf("1 Dec", "16 Dec", "31 Dec")) {
            val text = compose.onNode(hasText(date), useUnmergedTree = true).fetchSemanticsNode()
            assertFalse("$date is cut at $fontScale", text.textLines().didOverflowHeight)
            text.assertLastLineShows()
        }
        val chart = compose.onNodeWithTag("chart")
        val label = compose.onNode(hasText("₹1000"), useUnmergedTree = true).fetchSemanticsNode()
        val pixels = chart.captureToImage().toPixelMap()
        val density = compose.density.density
        // The line stands over the middle of the chosen bar.
        val x = ((6f / 2 + CHOSEN * (296f - 6f) / (days - 1)) * density).toInt()
        val line = (0 until pixels.height).filter { y -> pixels[x, y] == leader }
        assertTrue("the line is drawn at $fontScale", line.isNotEmpty())
        assertTrue("the line starts at ${line.first()}, the label ends at ${label.boundsInRoot.bottom}", line.first() > label.boundsInRoot.bottom)
        if (height != null) assertEquals("as drawn at $fontScale", height * density, chart.fetchSemanticsNode().size.height.toFloat(), 1f)
    }

    @Test fun at100() = check(1f, height = 172)

    @Test fun at130() = check(1.3f)

    @Test fun at150() = check(1.5f)

    @Test fun at200() = check(2f)

    private companion object {
        const val CHOSEN = 10
    }
}
