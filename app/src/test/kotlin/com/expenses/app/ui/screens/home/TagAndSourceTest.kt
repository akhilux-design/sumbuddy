package com.expenses.app.ui.screens.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The top of Home's payment card and of its question "Is this income?" (1.0.0; design/spec/README.md A 11b, F 157b, I 264b):
 * at every text size the source stays beside the tag while both fit with 8 between them, else it goes under the tag at the
 * start. 292 and 252 are the insides of the card on a phone 360 and 320 wide.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what fits and what wraps are known
class TagAndSourceTest {
    @get:Rule
    val compose = createComposeRule()

    private var width by mutableStateOf(292.dp)
    private var fontScale by mutableStateOf(1f)
    private var source by mutableStateOf("••4521 · now")
    private var direction by mutableStateOf(LayoutDirection.Ltr)

    private fun show(tagLines: Int = 2) = compose.setContent {
        key(fontScale) {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                AppTheme(dark = false) {
                    Box(Modifier.testTag("card").width(width)) {
                        TagAndSource("Payment detected", TagTone.Yellow, source, tagLines = tagLines)
                    }
                }
            }
        }
    }

    private fun showHome(state: HomeUiState) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            AppTheme(dark = false) { Box(Modifier.testTag("card")) { HomeScreen(state = state, onEvent = {}) } }
        }
    }

    /** Every node under the card that is on the screen: the copy measured to choose is never placed. */
    private fun placed(test: (SemanticsNode) -> Boolean): SemanticsNode {
        compose.waitForIdle()
        val found = mutableListOf<SemanticsNode>()
        fun walk(node: SemanticsNode) {
            if (node.layoutInfo.isPlaced) {
                if (test(node)) found += node
                node.children.forEach(::walk)
            }
        }
        walk(compose.onNodeWithTag("card", useUnmergedTree = true).fetchSemanticsNode())
        return found.single()
    }

    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }

    private fun labelNode() = placed { it.words() == "PAYMENT DETECTED" }

    private fun sourceNode() = placed { it.words() == source }

    private fun SemanticsNode.lines(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.runOnIdle { config[SemanticsActions.GetTextLayoutResult].action!!(results) }
        return results.single()
    }

    private val Rect.middle get() = (top + bottom) / 2

    private fun px(dp: Int) = with(compose.density) { dp.dp.toPx() }

    private fun card() = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot

    private fun assertSameLine() {
        val label = labelNode().boundsInRoot
        val source = sourceNode().boundsInRoot
        assertEquals("one line", label.middle, source.middle, 1.5f)
        assertEquals("the source ends at the card's edge", card().right, source.right, 1f)
        assertTrue("8 between them", source.left - (label.right + px(8)) >= px(8) - 1f)
    }

    private fun assertUnder() {
        val label = labelNode().boundsInRoot
        val source = sourceNode().boundsInRoot
        // The glyphs stand in the middle of their line boxes, which the layout counts (designLineHeight); the tag has 4
        // under its label.
        val lines = sourceNode().lines()
        val style = lines.layoutInput.style
        // A larger text is drawn on lines as much higher as its letters are (AppText; W14 review, BW14-12).
        val line = with(lines.layoutInput.density) {
            if (fontScale > 1f) ceil(style.fontSize.toPx() * style.lineHeight.value / style.fontSize.value) else style.lineHeight.toPx()
        }
        val height = lines.lineCount * line
        assertEquals("8 under the tag", label.bottom + px(4) + px(8), source.middle - height / 2, 1.5f)
        assertEquals("both start at the card's edge", card().left, source.left, 1f)
        assertEquals("both start at the card's edge", card().left + px(8), label.left, 1f)
    }

    @Test fun aLittleLargerBothStillFitOnOneLine() {
        fontScale = 1.15f
        show()
        assertSameLine()
    }

    @Test fun theSourceGoesUnderTheTagWhenTheyDoNotFit() {
        fontScale = 1.3f
        show()
        assertUnder()
        assertEquals("the tag alone fits on one line", 1, labelNode().lines().lineCount)

        width = 252.dp
        assertUnder()
        assertEquals(1, labelNode().lines().lineCount)
    }

    /** The rule's edge: the tag, 8 and the source on one line at exactly the width they need, and not a pixel under it. */
    @Test fun theyShareALineAtExactlyTheWidthTheyNeed() {
        width = 360.dp
        fontScale = 1.3f
        show()
        assertSameLine()
        val tag = labelNode().boundsInRoot.width + 2 * px(8)
        val needed = tag + px(8) + ceil(sourceNode().lines().multiParagraph.maxIntrinsicWidth)
        val density = compose.density.density

        width = (needed / density).dp
        assertSameLine()
        assertEquals("on one line", 1, sourceNode().lines().lineCount)

        width = ((needed - 1) / density).dp
        assertUnder()
    }

    @Test fun theTagTakesTwoLinesOnlyWhenItAloneIsWiderThanTheCard() {
        fontScale = 1.6f
        show()
        assertEquals("292 holds it", 1, labelNode().lines().lineCount)

        width = 252.dp
        assertUnder()
        val narrow = labelNode()
        assertEquals("252 does not", 2, narrow.lines().lineCount)
        assertHugsItsLines(narrow)

        width = 292.dp
        fontScale = 2f
        assertUnder()
        val largest = labelNode()
        assertEquals(2, largest.lines().lineCount)
        assertHugsItsLines(largest)
        // F 157b: the tag is 159 wide and 64 high at 200%.
        assertEquals(159f, largest.boundsInRoot.width / px(1) + 16f, 4f)
        assertEquals(64f, largest.boundsInRoot.height / px(1) + 8f, 4f)
    }

    /** Neither word is broken or cut, and the badge is as wide as "DETECTED", not as the card. */
    private fun assertHugsItsLines(label: SemanticsNode) {
        val lines = label.lines()
        assertEquals("PAYMENT ".length, lines.getLineEnd(0))
        assertTrue("nothing is cut", (0 until lines.lineCount).none(lines::isLineEllipsized))
        val widest = (0 until lines.lineCount).maxOf { lines.getLineRight(it) - lines.getLineLeft(it) }
        assertEquals(widest, label.boundsInRoot.width, 2f)
    }

    /** The question's tag is short and keeps one line, as every other tag of the app. */
    @Test fun withoutASecondLineTheTagStaysOnOne() {
        width = 252.dp
        fontScale = 2f
        show(tagLines = 1)
        assertEquals(1, labelNode().lines().lineCount)
    }

    @Test fun aLongSourceWrapsBetweenItsWords() {
        width = 252.dp
        fontScale = 2f
        source = "Kotak Mobile Banking · 12 min ago"
        show()
        assertUnder()
        val lines = sourceNode().lines()
        assertTrue("wraps", lines.lineCount > 1)
        for (line in 0 until lines.lineCount - 1) {
            val end = lines.getLineEnd(line)
            assertEquals("line $line ends between two words", ' ', source[end - 1])
        }
    }

    /** A 11b: the same rule at the normal text size and smaller. A short source stays beside the tag, a long one goes under. */
    @Test fun atTheNormalTextSizeOnlyALongSourceGoesUnder() {
        show()
        listOf("••4521 · now", "Gmail · now", "PhonePe · now").forEach {
            source = it
            assertSameLine()
            assertEquals(1, sourceNode().lines().lineCount)
        }
        listOf("••4521 · 12 min ago", "Google Pay · 12 min ago").forEach {
            source = it
            assertUnder()
            assertEquals("on a line of its own", 1, sourceNode().lines().lineCount)
            assertEquals(1, labelNode().lines().lineCount)
        }

        // A narrower phone leaves less room beside the tag.
        width = 252.dp
        source = "••4521 · now"
        assertUnder()

        width = 292.dp
        fontScale = 0.85f
        source = "Google Pay · 12 min ago"
        assertSameLine()
    }

    /** A 11b on Home at the normal text size: one item for screen readers, which reads the same words as with a short source. */
    @Test fun homesPaymentCardWithALongSource() {
        val waiting = HomeSamples.f150PaymentWaiting
        val content = waiting.content as HomeContent.Tracking
        source = "••4521 · 12 min ago"
        showHome(waiting.copy(content = content.copy(detected = content.detected?.copy(seenAt = SeenAt.MinutesAgo(12)))))

        assertTrue("under the tag", sourceNode().boundsInRoot.top >= labelNode().boundsInRoot.bottom)
        val said = compose.onNode(hasText(source)).fetchSemanticsNode().config
        assertEquals(listOf("PAYMENT DETECTED", source, "₹2,500 to Priya Nair"), said[SemanticsProperties.Text].map { it.text })
    }

    /** I 264 on Home at the normal text size: "Money in" is short, so the account and the time fit beside it. */
    @Test fun homesQuestionAtTheNormalTextSize() {
        showHome(HomeIncomeSamples.asksTwo)

        val label = placed { it.words() == "MONEY IN" }.boundsInRoot
        val source = placed { it.words()?.startsWith("••4521 · 9:05") == true }.boundsInRoot
        assertEquals("one line", label.middle, source.middle, 1.5f)
        assertTrue(source.left > label.right)
    }

    /** F 157b on Home: the tag on two lines, the source under it, and one item for screen readers that says each once. */
    @Test fun homesPaymentCardAtTheLargestText() {
        fontScale = 2f
        showHome(HomeSamples.f150PaymentWaiting)

        val label = labelNode()
        assertEquals(2, label.lines().lineCount)
        val source = sourceNode()
        assertTrue("under the tag", source.boundsInRoot.top >= label.boundsInRoot.bottom)
        assertEquals("both start at the same edge", label.boundsInRoot.left - px(8), source.boundsInRoot.left, 1f)

        val said = compose.onNode(hasText("••4521 · now")).fetchSemanticsNode().config
        assertEquals(listOf("Payment detected"), said[SemanticsProperties.ContentDescription])
        assertEquals(listOf("PAYMENT DETECTED", "••4521 · now", "₹2,500 to Priya Nair"), said[SemanticsProperties.Text].map { it.text })
    }

    /** I 264b on Home: the question's card by the same rule, its tag on one line. */
    @Test fun homesQuestionAtTheLargestText() {
        fontScale = 2f
        showHome(HomeIncomeSamples.asksTwo)

        val label = placed { it.words() == "MONEY IN" }
        assertEquals(1, label.lines().lineCount)
        val source = placed { it.words()?.startsWith("••4521 · 9:05") == true }
        assertTrue("under the tag", source.boundsInRoot.top >= label.boundsInRoot.bottom)
        assertEquals("both start at the same edge", label.boundsInRoot.left - px(8), source.boundsInRoot.left, 1f)
    }

    /** From right to left both start at the right edge, and the two lines of the tag stay inside its badge. */
    @Test fun fromRightToLeftBothStartAtTheRight() {
        direction = LayoutDirection.Rtl
        fontScale = 2f
        show()
        val label = labelNode()
        assertEquals(card().right - px(8), label.boundsInRoot.right, 1.5f)
        assertEquals(card().right, sourceNode().boundsInRoot.right, 1.5f)
        val lines = label.lines()
        val widest = (0 until lines.lineCount).maxOf { lines.getLineRight(it) - lines.getLineLeft(it) }
        assertTrue(abs(widest - label.boundsInRoot.width) <= 2f)
    }
}
