package com.expenses.app.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/** Android's text size as the phone comes, 100%. Up to it the top of a card is always one row. */
private const val NORMAL_FONT_SCALE = 1f

/** The two passes of [TagAndSource]: the unplaced copy that gives the width both need on one line, then what is shown. */
private enum class TagAndSourceSlot { Probe, Shown }

/**
 * The top of a card on Home about one payment: its [Tag], and where the payment was read with when ("••4521 · now",
 * "Gmail · now", "HDFC Bank · 9:05").
 *
 * At a larger text size (1.0.0; design/spec/v1.0.0 F 157b, I 264b) the two share a line while both fit on it with 8
 * between them, the source at the end. When they do not, the source goes under the tag, 8 below it and at the start,
 * where it has the whole width and wraps between its words; beside a wide tag it was squeezed to a piece of a word a
 * line. At the normal text size and smaller the source stays at the end, as drawn; a long one takes a second line there.
 *
 * @param tag label of the tag, in normal case.
 * @param tone colours of the tag.
 * @param source where the payment was read, and when.
 * @param modifier layout and semantics from the caller.
 * @param tagLines how many lines the tag may take when it alone is wider than the card (F 157b: "Payment detected" two).
 */
@Composable
internal fun TagAndSource(tag: String, tone: TagTone, source: String, modifier: Modifier = Modifier, tagLines: Int = 1) {
    if (LocalDensity.current.fontScale <= NORMAL_FONT_SCALE) {
        SourceAtTheEnd(tag, tone, source, modifier)
        return
    }
    SubcomposeLayout(modifier = modifier.fillMaxWidth()) { constraints ->
        // A copy of both at their natural width, measured only to choose the arrangement, as EqualActions does. It is
        // never placed, and screen readers and tests never see it.
        val natural = subcompose(TagAndSourceSlot.Probe) {
            Row(modifier = Modifier.clearAndSetSemantics {}) {
                Tag(label = tag, tone = tone)
                SourceText(source, Modifier.padding(start = Space.s8))
            }
        }.maxOf { it.measure(Constraints()).width }
        val fits = natural <= constraints.maxWidth
        val shown = subcompose(TagAndSourceSlot.Shown) {
            if (fits) SourceAtTheEnd(tag, tone, source) else SourceUnder(tag, tone, source, tagLines)
        }.map { it.measure(constraints.copy(minHeight = 0)) }
        layout(constraints.maxWidth, shown.maxOf { it.height }) { shown.forEach { it.placeRelative(0, 0) } }
    }
}

/** The tag at the start and the source at the end of one row. */
@Composable
private fun SourceAtTheEnd(tag: String, tone: TagTone, source: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Tag(label = tag, tone = tone)
        // Pushed to the end; the start padding keeps it clear of the tag when the source is long.
        SourceText(source, Modifier.weight(1f).padding(start = Space.s8), TextAlign.End)
    }
}

/** The source under the tag, both at the start. */
@Composable
private fun SourceUnder(tag: String, tone: TagTone, source: String, tagLines: Int) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        Tag(label = tag, tone = tone, maxLines = tagLines)
        SourceText(source)
    }
}

@Composable
private fun SourceText(source: String, modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Unspecified) {
    AppText(
        text = source,
        style = AppTheme.type.caption,
        modifier = modifier,
        color = AppTheme.colors.textSecondary,
        textAlign = textAlign,
    )
}
