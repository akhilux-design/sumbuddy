package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.IconBubbleSize
import com.expenses.app.ui.components.core.breaksAWord
import com.expenses.app.ui.format.upiIdLineBreaks
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/** Android's text size as the phone comes, 100%. Up to it a row with an amount is always drawn as the design has it. */
internal const val NormalFontScale = 1f

/** Where the amount of an [ExpenseRow] or a [ShareRow] stands. */
internal enum class AmountPlace {
    /** At the end, with the note under it, both in the middle of the row's height, as the design draws the row. */
    AtTheEnd,

    /** Beside the title, on its first line; the subtitle and the note go under both (design/spec/README.md H 236b, E 127b). */
    BesideTheTitle,

    /** Under the title and the subtitle, with the note under it. */
    UnderTheTitle,
}

/**
 * The row where a word would break beside an amount at the end: the title, the subtitle and the note under each other, 2
 * apart, over the whole width beside the icon. The amount is at the end of the title's first line, on its baseline and 12
 * from it, when [beside]; else under the subtitle, 8 below it, at the start.
 *
 * @param leading the icon or avatar at the start.
 * @param note the small line that goes with the amount; it draws nothing for none.
 */
@Composable
internal fun AmountWithTheTitle(
    title: String,
    subtitle: String,
    amount: String,
    beside: Boolean,
    leading: @Composable () -> Unit,
    note: @Composable () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s12), verticalAlignment = Alignment.CenterVertically) {
        leading()
        // One layout, not a row in a column: screen readers read the texts in the order they are listed here, which is
        // the order of the row as drawn, with the subtitle before the amount.
        Layout(
            contents = listOf(
                { FlatRowTitle(title) },
                { if (subtitle.isNotEmpty()) FlatRowSubtitle(subtitle) },
                { RowAmount(amount) },
                note,
            ),
            modifier = Modifier.weight(1f),
        ) { (titles, subtitles, amounts, notes), constraints ->
            val width = constraints.maxWidth
            val line = Constraints(maxWidth = width)
            val amountPart = amounts.single().measure(line)
            val besideAmount = (width - Space.s12.roundToPx() - amountPart.width).coerceAtLeast(0)
            val titlePart = titles.single().measure(if (beside) Constraints(maxWidth = besideAmount) else line)
            val subtitlePart = subtitles.firstOrNull()?.measure(line)
            val notePart = notes.firstOrNull()?.measure(line)

            val gap = Space.s2.roundToPx()
            var titleTop = 0
            var amountTop = 0
            var bottom = titlePart.height
            if (beside) {
                val baseline = maxOf(titlePart[FirstBaseline], amountPart[FirstBaseline])
                titleTop = baseline - titlePart[FirstBaseline]
                amountTop = baseline - amountPart[FirstBaseline]
                bottom = maxOf(titleTop + titlePart.height, amountTop + amountPart.height)
            }
            val subtitleTop = bottom + gap
            if (subtitlePart != null) bottom = subtitleTop + subtitlePart.height
            if (!beside) {
                amountTop = bottom + Space.s8.roundToPx()
                bottom = amountTop + amountPart.height
            }
            val noteTop = bottom + gap
            if (notePart != null) bottom = noteTop + notePart.height
            layout(width, bottom) {
                titlePart.placeRelative(0, titleTop)
                subtitlePart?.placeRelative(0, subtitleTop)
                amountPart.placeRelative(if (beside) width - amountPart.width else 0, amountTop)
                notePart?.placeRelative(0, noteTop)
            }
        }
    }
}

/** The amount of a row, whole on one line. */
@Composable
internal fun RowAmount(amount: String) {
    AppText(text = amount, style = AppTheme.type.amountM, color = AppTheme.colors.textPrimary, maxLines = 1)
}

/**
 * Where the amount stands in a row as wide as this box, with a leading part as wide as the icon's bubble: at the end
 * unless that leaves a word of the title or the subtitle, or of the note ([meta]) in half the width beside the icon, less
 * room than it needs; then beside the title, or under it when a word of the title does not fit beside the amount either.
 * The widths are those [FlatRow] gives its texts.
 */
@Composable
internal fun BoxWithConstraintsScope.amountPlace(title: String, subtitle: String, amount: String, meta: String): AmountPlace {
    val measurer = rememberTextMeasurer()
    val type = AppTheme.type
    val shownTitle = upiIdLineBreaks(title)
    fun lay(text: String, style: TextStyle, width: Int) = measurer.measure(text, style, constraints = Constraints(maxWidth = width))
    fun breaksAWord(text: String, style: TextStyle, width: Int) = width <= 0 || lay(text, style, width).breaksAWord()

    val density = LocalDensity.current
    val gap = with(density) { Space.s12.roundToPx() }
    val besideIcon = constraints.maxWidth - with(density) { IconBubbleSize.roundToPx() } - gap
    val amountWidth = lay(amount, type.amountM, besideIcon).size.width
    val noteWidth = if (meta.isEmpty()) 0 else lay(meta, type.caption, besideIcon / 2).size.width
    val textWidth = besideIcon - gap - maxOf(amountWidth, noteWidth)
    return when {
        !breaksAWord(shownTitle, type.title, textWidth) &&
            !breaksAWord(subtitle, type.caption, textWidth) &&
            !breaksAWord(meta, type.caption, besideIcon / 2) -> AmountPlace.AtTheEnd
        !breaksAWord(shownTitle, type.title, besideIcon - gap - amountWidth) -> AmountPlace.BesideTheTitle
        else -> AmountPlace.UnderTheTitle
    }
}
