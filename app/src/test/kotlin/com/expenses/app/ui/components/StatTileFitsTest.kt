package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.AppText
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
 * Two tiles beside each other (W14 review, BW14-11 and BW14-30): a number is never cut and a word of a label never breaks.
 * A number too wide for its half is drawn smaller; where that is not enough, or a label's word does not fit, the two stand
 * under each other. 328 and 288 are the pair on a phone 360 and 320 wide.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what fits is known
class StatTileFitsTest {
    @get:Rule
    val compose = createComposeRule()

    private data class Pair(val width: Dp, val labels: List<String>, val values: List<String>)

    private val spent = listOf("Spent in Nov", "Owed to you")
    private val lent = listOf("Lent", "Borrowed")
    private var pair by mutableStateOf(Pair(328.dp, spent, listOf("₹18,240", "₹1,860")))

    private fun show(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            AppTheme(dark = false) {
                Column(Modifier.padding(top = 400.dp)) {
                    listOf("₹18,240", "₹1,860", "AED 12,345.50").forEach { AppText(it, AppTheme.type.headingL, Modifier.testTag("24 $it")) }
                }
                key(pair) {
                    Box(Modifier.width(pair.width)) {
                        StatTilePair(
                            first = { StatTile(pair.labels[0], pair.values[0]) },
                            second = { StatTile(pair.labels[1], pair.values[1]) },
                        )
                    }
                }
            }
        }
    }

    private fun widthOf(text: String) = node(text).textLines().multiParagraph.getLineWidth(0)

    /** How wide [text] is in Heading/L: the hidden copy of it below the pair. */
    private fun widthAt24(text: String): Float =
        compose.onNodeWithTag("24 $text").fetchSemanticsNode().textLines().multiParagraph.getLineWidth(0)

    /** The text as it is drawn: the pair also measures its tiles once without placing them. */
    private fun node(text: String): SemanticsNode =
        compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes()
            .single { it.layoutInfo.isPlaced && SemanticsProperties.TestTag !in it.config }

    private fun parts() = pair.labels.map { it.uppercase() } + pair.values

    private fun assertBeside() {
        val (first, second) = pair.labels.map { node(it.uppercase()).boundsInRoot }
        assertEquals("$pair: beside", first.top, second.top, 0.5f)
        assertTrue(first.right < second.left)
    }

    private fun assertUnder() {
        val (first, second) = pair.labels.map { node(it.uppercase()).boundsInRoot }
        assertEquals("$pair: under", first.left, second.left, 0.5f)
        assertTrue(second.top > node(pair.values[0]).boundsInRoot.bottom)
    }

    private fun check(pairs: List<Pair>) = pairs.forEach {
        pair = it
        compose.waitForIdle()
        parts().forEach { text -> node(text).assertWhole() }
    }

    private val wide = listOf(listOf("AED 12,345.50", "AED 1,860"), listOf("IDR 12,450,000", "IDR 24,300,000"), listOf("₹1,24,500", "₹24,300"))

    @Test fun nothingIsCutAtTheNormalSize() {
        show(1f)
        check(wide.flatMap { listOf(Pair(328.dp, spent, it), Pair(288.dp, spent, it), Pair(288.dp, lent, it)) })
    }

    @Test fun norAtTheLargest() {
        show(2f)
        check(wide.flatMap { listOf(Pair(328.dp, spent, it), Pair(288.dp, spent, it), Pair(328.dp, lent, it), Pair(288.dp, lent, it)) })
    }

    /** As the design draws them: an ordinary amount in Heading/L, 24, the two tiles beside each other. */
    @Test fun anOrdinaryAmountLooksAsDrawn() {
        show(1f)
        assertBeside()
        assertEquals("₹18,240 in 24", widthAt24("₹18,240"), widthOf("₹18,240"), 0.5f)
        check(listOf(pair.copy(values = listOf("AED 12,345.50", "₹1,860"))))
        assertBeside()
        val drawn = widthOf("AED 12,345.50") / widthAt24("AED 12,345.50")
        assertTrue("drawn at $drawn of its size", drawn in 16f / 24f..<1f)
        assertEquals("its neighbour in 24", widthAt24("₹1,860"), widthOf("₹1,860"), 0.5f)
    }

    /** "BORROWED" is wider than its half at 200%: the tiles stand under each other, each over the whole width, 12 apart. */
    @Test fun aWordTooWideForItsHalfPutsThemUnderEachOther() {
        show(2f)
        check(listOf(Pair(328.dp, lent, listOf("₹24,300", "₹3,000"))))
        assertUnder()
        val first = node("LENT").boundsInRoot
        val gap = node("BORROWED").boundsInRoot.top - node("₹24,300").boundsInRoot.bottom
        assertTrue("12 between the tiles and their 12 padding: $gap", gap in compose.density.run { 30.dp.toPx()..42.dp.toPx() })
        assertEquals(compose.density.run { 16.dp.toPx() }, first.left, 1f)
        // The largest text alone changes nothing where both fit.
        check(listOf(Pair(328.dp, listOf("Lent", "Paid"), listOf("₹300", "₹30"))))
        assertBeside()
    }
}
