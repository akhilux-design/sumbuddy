package com.expenses.app.ui.components.core

import android.icu.text.BreakIterator
import androidx.compose.ui.text.TextLayoutResult

/**
 * True when a line of this text ends inside a word, because the word is wider than the line. A line may end after a space
 * or a hyphen, and after the "@" of a UPI ID ([com.expenses.app.ui.format.upiIdLineBreaks]).
 */
internal fun TextLayoutResult.breaksAWord(): Boolean {
    if (lineCount < 2) return false
    val lineEnds = BreakIterator.getLineInstance().apply { setText(layoutInput.text.text) }
    return (0 until lineCount - 1).any { !lineEnds.isBoundary(getLineEnd(it)) }
}
