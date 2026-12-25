package com.expenses.app.ui.components

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.text.TextLayoutResult
import com.expenses.app.ui.components.core.breaksAWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** The lines this text is drawn on. Real ones only with Robolectric's native graphics. */
internal fun SemanticsNode.textLines(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    config[SemanticsActions.GetTextLayoutResult].action!!(results)
    return results.single()
}

/** Asserts that every letter of this text is drawn: nothing cut with "…" or at a side, and no word broken in the middle. */
internal fun SemanticsNode.assertWhole() {
    val lines = textLines()
    val text = lines.layoutInput.text.text
    val cut = lines.multiParagraph.didExceedMaxLines ||
        (0 until lines.lineCount).any(lines::isLineEllipsized) ||
        (lines.lineCount == 1 && lines.multiParagraph.getLineWidth(0) > lines.size.width + 1)
    assertFalse("$text is cut", cut)
    assertEquals("$text ends early", text.length, lines.getLineEnd(lines.lineCount - 1))
    assertFalse("a word of $text breaks", lines.breaksAWord())
}

/** Asserts that this text's box ends no higher than its last line is drawn, so nothing around it clips the line. */
internal fun SemanticsNode.assertLastLineShows() {
    val lines = textLines()
    val baseline = positionInRoot.y + lines.getLineBaseline(lines.lineCount - 1)
    val tail = lines.layoutInput.density.run { lines.layoutInput.style.fontSize.toPx() } * TAIL_OF_A_LETTER
    assertTrue("the last line ends at ${baseline + tail}, its box at ${boundsInRoot.bottom}", baseline + tail <= boundsInRoot.bottom + 1f)
}

/** How far a "y" or "g" reaches under its line, in parts of the font size. */
private const val TAIL_OF_A_LETTER = 0.2f
