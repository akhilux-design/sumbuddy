package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.AppTheme
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * An Expense Row at a larger text size (1.0.0; design/spec/README.md H 236b, E 127b): where a word would break in the middle
 * beside the amount, the amount stays beside the title and the small lines go under both; where a word of the title does
 * not fit beside it either, the amount goes under them. A row where no word breaks, and every row at the normal size,
 * keeps the amount at the end. 328 is the row on a phone 360 wide.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what fits and what breaks are known
class ExpenseRowLargerTextTest {
    @get:Rule
    val compose = createComposeRule()

    private data class Row(val title: String, val subtitle: String, val amount: String, val meta: String)

    private val rahul = Row("Rahul Menon", "Borrowed from Rahul · UPI", "+₹1,000", "Not spending")
    private val uber = Row("Uber", "Travel · your share of ₹558", "₹186", "Goa trip")

    private var row by mutableStateOf(rahul)
    private var width by mutableStateOf(328.dp)
    private var fontScale by mutableStateOf(2f)
    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private var kind by mutableStateOf(ExpenseRowKind.Personal)
    private var clicks = 0

    private fun show(first: Row = rahul, scale: Float = 2f) {
        row = first
        fontScale = scale
        compose.setContent {
            key(row, width, fontScale, direction, kind) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    LocalLayoutDirection provides direction,
                ) {
                    AppTheme(dark = false) {
                        Box(Modifier.width(width)) {
                            ExpenseRow(row.title, row.subtitle, row.amount, row.meta, Modifier.testTag("row"), kind = kind, onClick = { clicks++ })
                        }
                    }
                }
            }
        }
    }

    private fun box() = compose.onNodeWithTag("row").fetchSemanticsNode().boundsInRoot

    private fun part(text: String): SemanticsNode = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()

    private fun at(text: String) = part(text).boundsInRoot

    private fun lines(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val node = part(text)
        compose.runOnIdle { node.config[SemanticsActions.GetTextLayoutResult].action!!(results) }
        return results.single()
    }

    /** True when a line of [text] ends in the middle of a word. */
    private fun breaks(text: String): Boolean {
        val lines = lines(text)
        return (0 until lines.lineCount - 1).any { !text[lines.getLineEnd(it) - 1].isWhitespace() }
    }

    private fun px(dp: Dp) = with(compose.density) { dp.toPx() }

    /** Where the texts beside the icon start. */
    private fun textStart() = box().left + px(12.dp + 44.dp + 12.dp)

    private fun textEnd() = box().right - px(12.dp)

    private fun baseline(text: String) = at(text).top + lines(text).firstBaseline

    /** As the design draws the row: the amount and its note at the end, in the middle of the row's height. */
    private fun assertAtTheEnd() {
        compose.waitForIdle()
        val amount = at(row.amount)
        assertEquals("the amount ends the row", textEnd(), amount.right, 1f)
        if (row.meta.isNotEmpty()) {
            val note = at(row.meta)
            assertEquals("so does the note", textEnd(), note.right, 1f)
            assertTrue("the note is under the amount", note.top > amount.top)
            assertEquals("in the middle", box().center.y, (amount.top + note.bottom) / 2, px(3.dp))
        } else {
            assertEquals("in the middle", box().center.y, amount.center.y, px(3.dp))
        }
        assertTrue("the texts stay before it", at(row.title).right <= amount.left - px(12.dp) + 1f)
    }

    /** The small lines at the start, under everything that names the row, and no word broken anywhere. */
    private fun assertSmallLinesUnder() {
        val texts = listOf(row.title, row.subtitle, row.meta).filter(String::isNotEmpty)
        texts.forEach { assertEquals("$it starts beside the icon", textStart(), at(it).left, 1f) }
        texts.zipWithNext { above, below -> assertTrue("$below under $above", at(below).center.y > at(above).center.y) }
        (texts + row.amount).forEach { assertFalse("a word of $it breaks", breaks(it)) }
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
        val amount = at(row.amount)
        assertEquals("the amount starts beside the icon", textStart(), amount.left, 1f)
        val above = at(row.subtitle.ifEmpty { row.title })
        assertTrue("under the small line", amount.center.y > above.center.y)
        if (row.meta.isNotEmpty()) assertTrue("over its note", at(row.meta).center.y > amount.center.y)
    }

    /** H 236b: "Borrowed" would break beside "Not spending" in Rahul's row; in the others nothing does. */
    @Test fun onlyARowWhereAWordWouldBreakChanges() {
        show(rahul)
        assertBesideTheTitle()

        listOf(uber, Row("Chai Point", "Food · Google Pay", "₹60", "Just you"), Row("Swiggy", "Food · HDFC ••4521", "₹450", "Just you")).forEach {
            row = it
            assertAtTheEnd()
            assertFalse(breaks(it.title) || breaks(it.subtitle))
        }
    }

    /** E 127b: "payments" would break in Lent and in Paid back, not in Card bill with its one payment. */
    @Test fun yourMonthsRows() {
        show(Row("Lent", "2 payments", "₹7,500", "Not counted"))
        assertBesideTheTitle()

        row = Row("Paid back", "2 payments", "₹4,500", "Not counted")
        assertBesideTheTitle()

        row = Row("Card bill", "1 payment", "₹24,300", "Not counted")
        assertAtTheEnd()
    }

    /** At the normal size and smaller nothing moves, though a word breaks in a row this narrow. */
    @Test fun atTheNormalTextSizeTheAmountStaysAtTheEnd() {
        width = 200.dp
        show(rahul, scale = 1f)
        assertAtTheEnd()
        assertTrue("a word does break here", breaks(rahul.subtitle))

        fontScale = 0.85f
        assertAtTheEnd()

        // The same row with the text a little larger: no word breaks.
        fontScale = 1.15f
        assertUnderTheTitle()
    }

    /** The rule's edge: the amount stays at the end at exactly the width the longest word needs, and not a pixel under it. */
    @Test fun theAmountStaysAtTheEndWhileTheLongestWordFits() {
        val borrowed = Row("Rahul", "Borrowed · UPI", "₹100", "Just you")
        show(borrowed)
        assertAtTheEnd()
        val note = at("Just you").width
        row = Row("Rahul", "Borrowed", "₹100", "")
        compose.waitForIdle()
        val word = ceil(lines("Borrowed").multiParagraph.maxIntrinsicWidth)

        // 12, the icon's 44 and 12 before the word; 12, the note and 12 after it.
        val needed = px(12.dp + 44.dp + 12.dp) + word + px(12.dp) + note + px(12.dp)
        row = borrowed
        width = (needed / compose.density.density).dp
        assertAtTheEnd()
        assertFalse(breaks("Borrowed · UPI"))

        width = ((needed - 1) / compose.density.density).dp
        assertBesideTheTitle()
    }

    /** "Venkataraman" fits neither beside the note nor beside the amount alone: the amount goes under the small line. */
    @Test fun aNameThatDoesNotFitBesideTheAmount() {
        show(Row("Venkataraman Krishnan", "Lent to Venkat · UPI", "₹1,25,000", "Not spending"))
        assertUnderTheTitle()

        // Without the small lines the amount is right under the name.
        row = Row("Venkataraman Krishnan", "", "₹1,25,000", "")
        assertUnderTheTitle()
    }

    /** The note's own word counts too: a group's name that is one long word is not cut in two in its half of the row. */
    @Test fun aLongWordInTheNote() {
        show(Row("Uber", "Travel", "₹186", "Visakhapatnam"))
        assertBesideTheTitle()
        assertEquals(1, lines("Visakhapatnam").lineCount)
    }

    /** A row without a note (an income category in Your month) follows the same rule. */
    @Test fun withoutANote() {
        show(Row("Gift", "1 payment", "+₹500", ""))
        assertAtTheEnd()

        row = Row("Salary", "1 payment", "+₹85,000", "")
        assertBesideTheTitle()
    }

    /** A UPI ID may end a line after its "@": such a line breaks no word. A part of it that does not fit a line does. */
    @Test fun aUpiIdMayBreakAfterItsAt() {
        show(Row("rk.men@okaxis", "Food · UPI", "₹300", "Just you"), scale = 1.6f)
        assertAtTheEnd()
        val oneLine = at("₹300").height
        assertTrue("the ID takes two lines", at("rk.men@okaxis").height > 1.5f * oneLine)

        row = Row("arjun.mehta.payments@okaxis", "Food · UPI", "₹300", "Just you")
        compose.waitForIdle()
        assertEquals("the note goes under the ID", textStart(), at("Just you").left, 1f)
        assertTrue(at("Just you").top > at("arjun.mehta.payments@okaxis").bottom)
    }

    /** Screen readers read title, small line, amount and note in the same order wherever the amount stands. */
    @Test fun theOrderReadIsTheSameEverywhere() {
        show(uber)
        listOf(uber, rahul, Row("Venkataraman Krishnan", "Lent to Venkat · UPI", "₹1,25,000", "Not spending")).forEach {
            row = it
            compose.waitForIdle()
            val read = compose.onNodeWithTag("row").fetchSemanticsNode().config[SemanticsProperties.Text].map { text -> text.text }
            assertEquals(listOf(it.title, it.subtitle, it.amount, it.meta), read)
        }
    }

    /** The row is one button in every arrangement. */
    @Test fun aTapStillOpensTheRow() {
        show(rahul)
        compose.onNodeWithTag("row").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    /** The outline of a row to check pushes its content in, as at the normal size. */
    @Test fun aRowToCheckKeepsItsOutline() {
        kind = ExpenseRowKind.Review
        show(Row("Unknown merchant", "VM-HDFCBK · 15 Nov", "₹1,200", "Check this"))
        compose.waitForIdle()
        listOf(row.title, row.subtitle, row.meta).forEach { assertEquals(it, textStart() + px(1.5.dp), at(it).left, 1f) }
        assertEquals(textEnd() - px(1.5.dp), at(row.amount).right, 1f)
    }

    /** From right to left the row is the mirror of itself. */
    @Test fun fromRightToLeft() {
        direction = LayoutDirection.Rtl
        show(rahul)
        compose.waitForIdle()
        val start = box().right - px(12.dp + 44.dp + 12.dp)
        listOf(rahul.subtitle, rahul.meta).forEach { assertEquals(it, start, at(it).right, 1f) }
        assertEquals("the amount ends the row", box().left + px(12.dp), at(rahul.amount).left, 1f)
        assertEquals(baseline(rahul.title), baseline(rahul.amount), 1f)
    }
}
