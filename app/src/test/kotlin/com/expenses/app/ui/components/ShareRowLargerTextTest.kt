package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.breaksAWord
import com.expenses.app.ui.icons.AppIcon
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
 * A Share Row (Statistics) at a larger text size follows an Expense Row's rule ([ExpenseRowLargerTextTest]): where a word
 * would break in the middle beside the amount, the amount stays beside the title and the small lines go under both; where
 * a word of the title does not fit beside it either, the amount goes under them. A row where no word breaks, and every
 * row at the normal size, keeps the amount at the end. The bar is always under all of it. 328 is the row on a phone 360
 * wide.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what fits and what breaks are known
class ShareRowLargerTextTest {
    @get:Rule
    val compose = createComposeRule()

    private data class Row(
        val title: String,
        val subtitle: String,
        val amount: String,
        val percent: String,
        val leading: ShareRowLeading = ShareRowLeading.Icon(AppIcon.Receipt),
    )

    private val food = Row("Food", "3 expenses", "₹1,24,500", "44%")
    private val fits = Row("Fun", "1 expense", "₹900", "4%")

    private var row by mutableStateOf(food)
    private var width by mutableStateOf(328.dp)
    private var fontScale by mutableStateOf(2f)
    private var clicks = 0

    private fun show(first: Row = food, scale: Float = 2f) {
        row = first
        fontScale = scale
        compose.setContent {
            key(row, width, fontScale) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    AppTheme(dark = false) {
                        Box(Modifier.width(width)) {
                            ShareRow(
                                row.title, row.subtitle, row.amount, row.percent, amountMinor = 44, totalMinor = 100, leading = row.leading,
                                modifier = Modifier.testTag("row"), onClick = { clicks++ },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun box() = compose.onNodeWithTag("row").fetchSemanticsNode().boundsInRoot

    private fun part(text: String): SemanticsNode = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()

    private fun at(text: String) = part(text).boundsInRoot

    private fun bar() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo), useUnmergedTree = true)
        .fetchSemanticsNode().boundsInRoot

    private fun px(dp: Dp) = with(compose.density) { dp.toPx() }

    /** Where the texts beside the icon start. */
    private fun textStart() = box().left + px(12.dp + 44.dp + 12.dp)

    private fun textEnd() = box().right - px(12.dp)

    private fun baseline(text: String) = at(text).top + part(text).textLines().firstBaseline

    private fun texts() = listOf(row.title, row.subtitle, row.amount, row.percent)

    /** The bar under everything, 8 below it, over the row's whole width. */
    private fun assertTheBarIsUnder() {
        val lowest = maxOf(texts().maxOf { at(it).bottom }, box().top + px(12.dp + 44.dp))
        assertEquals("8 above the bar", lowest + px(8.dp), bar().top, 1.5f)
        assertEquals(box().left + px(12.dp), bar().left, 1f)
        assertEquals(textEnd(), bar().right, 1f)
    }

    /** As the design draws the row: the amount and the percent at the end, in the middle of the row's height. */
    private fun assertAtTheEnd() {
        compose.waitForIdle()
        val amount = at(row.amount)
        val percent = at(row.percent)
        assertEquals("the amount ends the row", textEnd(), amount.right, 1f)
        assertEquals("so does the percent", textEnd(), percent.right, 1f)
        assertTrue("the percent is under the amount", percent.top > amount.top)
        assertEquals("in the middle", (box().top + px(12.dp) + bar().top - px(8.dp)) / 2, (amount.top + percent.bottom) / 2, px(1.dp))
        assertTrue("the texts stay before it", at(row.title).right <= amount.left - px(12.dp) + 1f)
        assertTheBarIsUnder()
    }

    /** The small lines at the start, under everything that names the row, and no word broken anywhere. */
    private fun assertSmallLinesUnder() {
        texts().forEach { part(it).assertWhole() }
        val small = listOf(row.title, row.subtitle, row.percent)
        small.forEach { assertEquals("$it starts beside the icon", textStart(), at(it).left, 1f) }
        small.zipWithNext { above, below -> assertTrue("$below under $above", at(below).center.y > at(above).center.y) }
        assertTheBarIsUnder()
    }

    private fun assertBesideTheTitle() {
        compose.waitForIdle()
        assertSmallLinesUnder()
        assertEquals("the amount ends the row", textEnd(), at(row.amount).right, 1f)
        assertEquals("on the title's first line", baseline(row.title), baseline(row.amount), 1f)
        assertTrue("12 between them", at(row.title).right <= at(row.amount).left - px(12.dp) + 1f)
    }

    private fun assertUnderTheTitle() {
        compose.waitForIdle()
        assertSmallLinesUnder()
        assertEquals("the amount starts beside the icon", textStart(), at(row.amount).left, 1f)
        assertTrue("under the small line", at(row.amount).center.y > at(row.subtitle).center.y)
        assertTrue("over the percent", at(row.percent).center.y > at(row.amount).center.y)
    }

    /** Statistics by category: "3 expenses" was drawn "3 expense" / "s" beside ₹1,24,500. */
    @Test fun expensesIsNotBrokenBesideTheAmount() {
        show(food)
        assertBesideTheTitle()

        // Where it fits nothing changes.
        row = fits
        assertAtTheEnd()
        texts().forEach { part(it).assertWhole() }
    }

    /** By account and What each of you paid: a long name goes over the amount. */
    @Test fun aNameThatDoesNotFitBesideTheAmount() {
        show(Row("Venkataraman (you)", "Paid ₹3,200", "₹1,24,500", "100%", ShareRowLeading.Avatar("V", AvatarColor.Green)))
        assertUnderTheTitle()
    }

    /**
     * A name that is a UPI ID may end a line after its "@", as in an Expense Row, and nowhere else: beside the amount it was
     * drawn "ravi@okhdfcba" / "nk". A UPI ID gives screen readers its plain text and not its lines, so the picture is
     * compared with that of the same name with the line ended there by hand.
     */
    @Test fun aUpiIdBreaksOnlyAfterItsAt() {
        show(fits)
        for ((scale, bank) in listOf(1.5f to "okhdfcbank", 2f to "okhdfc")) {
            val id = Row("ravi@$bank", "Paid ₹900", "₹900", "4%", ShareRowLeading.Avatar("R", AvatarColor.Green))
            fontScale = scale
            row = id.copy(title = "ravi@\n$bank")
            val byHand = titleEnds()
            row = id
            val drawn = titleEnds()
            assertEquals("as high at $scale", byHand.size, drawn.size)
            byHand.zip(drawn).forEachIndexed { y, (end, at) -> assertEquals("ends at $scale, $y from its top", end.toFloat(), at.toFloat(), px(1.dp)) }
            assertAtTheEnd()
        }
    }

    /** Where the letters of the title end at the right, for every line of pixels from its top; -1 where nothing is drawn. */
    private fun titleEnds(): List<Int> {
        compose.waitForIdle()
        val pixels = compose.onNode(hasText(row.title), useUnmergedTree = true).captureToImage().toPixelMap()
        val behind = pixels[pixels.width - 1, 0]
        return (0 until pixels.height).map { y -> (0 until pixels.width).indexOfLast { x -> pixels[x, y] != behind } }
    }

    /** At the normal size and smaller nothing moves, though a word breaks in a row this narrow. */
    @Test fun atTheNormalTextSizeTheAmountStaysAtTheEnd() {
        width = 190.dp
        show(food, scale = 1f)
        assertAtTheEnd()
        assertTrue("a word does break here", part(food.subtitle).textLines().breaksAWord())

        fontScale = 0.85f
        assertAtTheEnd()

        width = 328.dp
        fontScale = 1f
        assertAtTheEnd()
        texts().forEach { part(it).assertWhole() }
    }

    /** Screen readers read title, small line, amount and percent in the same order wherever the amount stands; one button. */
    @Test fun theOrderReadIsTheSameEverywhere() {
        show(food)
        listOf(food, fits, Row("Venkataraman (you)", "Paid ₹3,200", "₹1,24,500", "100%")).forEach {
            row = it
            compose.waitForIdle()
            val read = compose.onNodeWithTag("row").fetchSemanticsNode().config[SemanticsProperties.Text].map { text -> text.text }
            assertEquals(texts(), read)
        }
        compose.onNodeWithTag("row").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }
}
