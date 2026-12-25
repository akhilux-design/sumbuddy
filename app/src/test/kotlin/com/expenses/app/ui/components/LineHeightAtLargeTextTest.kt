package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The box of a text is as high as its lines are drawn at each text size (W14 review, BW14-12). From Android 14 large `sp`
 * values grow less than small ones; a box that grew so was shorter than its lines, and a dialog cut the last one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes and lines
class LineHeightAtLargeTextTest {
    @get:Rule
    val compose = createComposeRule()

    // The words of "Delete US dollars?" (G 187).
    private val body = "47 expenses in US dollars, 2 loans and $1,240 of income are deleted from this phone. " +
        "Bank messages stay. This cannot be undone. Your other currencies stay as they are."

    private fun dialog(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            AppTheme(dark = false) {
                ChoiceDialog(AppIcon.Trash, "Delete US dollars?", body, "Delete US dollars", "Cancel", onConfirm = {}, onDismiss = {})
            }
        }
        val words = compose.onNode(hasText(body) and hasAnyAncestor(isDialog()), useUnmergedTree = true).fetchSemanticsNode()
        assertTrue("many lines", words.textLines().lineCount > 3)
        words.assertLastLineShows()
    }

    @Test @Config(qualifiers = "w360dp-h1400dp-xhdpi") fun aDialogAt150() = dialog(1.5f)

    @Test @Config(qualifiers = "w360dp-h1400dp-xhdpi") fun aDialogAt200() = dialog(2f)

    @Test @Config(qualifiers = "w360dp-h1400dp-xxhdpi") fun aDialogAt150OnASharperScreen() = dialog(1.5f)

    @Test @Config(qualifiers = "w360dp-h1400dp-xxhdpi") fun aDialogAt200OnASharperScreen() = dialog(2f)

    /** Each style's box: as many lines as are drawn, each as high as it is drawn. */
    private fun boxes(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        val styles = { type: com.expenses.app.ui.theme.AppTypography ->
            listOf(type.displayL, type.headingL, type.headingM, type.title, type.bodyL, type.bodyM, type.caption, type.button, type.label)
        }
        compose.setContent {
            AppTheme(dark = false) {
                Column(Modifier.width(300.dp)) {
                    styles(AppTheme.type).forEachIndexed { i, style -> AppText(body, style, Modifier.testTag("text$i")) }
                }
            }
        }
        repeat(9) { i ->
            val node = compose.onNodeWithTag("text$i").fetchSemanticsNode()
            val lines = node.textLines()
            val step = lines.getLineBaseline(2) - lines.getLineBaseline(1)
            assertEquals("text$i at $fontScale", lines.lineCount * step, node.size.height.toFloat(), 1f)
        }
    }

    @Test @Config(qualifiers = "w360dp-h2400dp-xhdpi") fun everyStyleAt100() = boxes(1f)

    @Test @Config(qualifiers = "w360dp-h4800dp-xhdpi") fun everyStyleAt130() = boxes(1.3f)

    @Test @Config(qualifiers = "w360dp-h9600dp-xhdpi") fun everyStyleAt200() = boxes(2f)

    @Test @Config(qualifiers = "w360dp-h9600dp-xxhdpi") fun everyStyleAt180OnASharperScreen() = boxes(1.8f)
}
