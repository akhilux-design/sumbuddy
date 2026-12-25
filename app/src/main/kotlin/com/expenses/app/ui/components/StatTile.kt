package com.expenses.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.designLineHeight
import com.expenses.app.ui.format.spokenMoneyOrNull
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import kotlin.math.ceil

/** What the number in a [StatTile] means. It only sets the colour of the number. */
enum class StatTileTone {
    /** Just a number, for example what was spent this month. The number is in the normal text colour. */
    Neutral,

    /** Money coming to the user, for example "Owed to you". The number is green. */
    Positive,

    /** Money the user has to pay, for example "You owe". The number is red. */
    Negative,
}

/**
 * A small tile that shows one number with a short label above it, for example "SPENT IN NOV" over "₹18,240".
 * The tile is flat (no raised edge) and only as wide as its text unless the caller sizes it: give it
 * `Modifier.fillMaxWidth()` when it stands alone, or put two in a [StatTilePair]. It grows taller when the label wraps.
 * The number keeps to one line: one too wide for the tile ("AED 12,345.50" on a narrow phone, a large text size) is drawn
 * smaller, down to `Title`'s size, so no digit is lost, as on the Balance Card.
 *
 * The tone changes only the colour of the number, so the label must say what the number means
 * ("Owed to you", "You owe").
 *
 * @param label what the number is, in normal writing ("Spent in Nov"). It is drawn in capitals; screen readers
 * get it as written here.
 * @param value the number, already formatted, for example "₹18,240".
 * @param modifier layout changes from the caller, applied to the whole tile.
 * @param tone neutral, positive or negative; see [StatTileTone].
 */
@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tone: StatTileTone = StatTileTone.Neutral,
) {
    val needs = tileNeeds(label, value)
    Column(
        modifier = modifier
            .then(StatTileNeeds(needs))
            .background(AppTheme.colors.bgSurface, RoundedCornerShape(Radius.lg))
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = StatTilePadding, vertical = Space.s12),
        verticalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        val type = AppTheme.type
        AppText(
            text = label.uppercase(),
            style = type.label,
            modifier = Modifier
                .semantics { contentDescription = label },
            color = AppTheme.colors.textSecondary,
        )
        val spoken = spokenMoneyOrNull(value)
        BasicText(
            text = value,
            modifier = (if (spoken == null) Modifier else Modifier.semantics { contentDescription = spoken })
                // The box is the 28dp Heading/L line, as in the design, at every step of the size.
                .designLineHeight(type.headingL),
            style = type.headingL.copy(color = valueColor(tone)),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = type.title.fontSize, maxFontSize = type.headingL.fontSize),
        )
    }
}

/** Space left and right of a tile's texts. */
private val StatTilePadding = Space.s16

/** The narrowest a [StatTile] may be, in pixels, for the [StatTilePair] it stands in. */
private class StatTileNeeds(val width: Int) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@StatTileNeeds
}

/** The width a tile needs so that no word of [label] breaks and [value], at its smallest size, is whole on one line. */
@Composable
private fun tileNeeds(label: String, value: String): Int {
    val measurer = rememberTextMeasurer()
    val type = AppTheme.type
    val word = measurer.measure(label.uppercase(), type.label).multiParagraph.minIntrinsicWidth
    val number = measurer.measure(value, type.headingL.copy(fontSize = type.title.fontSize), softWrap = false, maxLines = 1).size.width
    // One pixel more than the number: its size is rounded, and the text must fit inside.
    return maxOf(ceil(word).toInt(), number + 1) + with(LocalDensity.current) { StatTilePadding.roundToPx() * 2 }
}

/** Measure passes of [StatTilePair]: each tile is measured at its own height, then laid out at the taller one. */
private enum class StatTilePairSlot { FirstNatural, SecondNatural, First, Second }

/**
 * Two [StatTile]s side by side in equal widths, 12dp apart, both as tall as the taller one, as on Home and Activity.
 * When one label wraps at a large font size the other tile grows with it. Unlike a row sized from intrinsic
 * heights, it measures each tile at its real height, so no text is squeezed into a box shorter than it needs.
 *
 * When half the width is not enough for one of them (a word of the label would break, "BORROWED" at 200%, or the number is
 * too wide even at its smallest size), the two stand under each other instead, each across the whole width, 12dp apart (W14
 * review, BW14-11; not drawn in the design).
 *
 * @param first the tile on the left (on the right in right-to-left languages). Do not size it: the pair does.
 * @param second the other tile. Do not size it either.
 * @param modifier outer modifier. The pair fills the width it is given.
 */
@Composable
fun StatTilePair(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier = modifier.fillMaxWidth()) { constraints ->
        val gap = Space.s12.roundToPx()
        val firstWidth = ((constraints.maxWidth - gap) / 2).coerceAtLeast(0)
        val secondWidth = (constraints.maxWidth - gap - firstWidth).coerceAtLeast(0)
        val firstNatural = subcompose(StatTilePairSlot.FirstNatural, first)
        val secondNatural = subcompose(StatTilePairSlot.SecondNatural, second)
        if ((firstNatural + secondNatural).any { tile -> ((tile.parentData as? StatTileNeeds)?.width ?: 0) > firstWidth }) {
            val across = Constraints.fixedWidth(constraints.maxWidth)
            val tiles = (firstNatural + secondNatural).map { it.measure(across) }
            val height = tiles.sumOf { it.height } + gap * (tiles.size - 1).coerceAtLeast(0)
            return@SubcomposeLayout layout(constraints.maxWidth, height) {
                var top = 0
                tiles.forEach { tile ->
                    tile.placeRelative(0, top)
                    top += tile.height + gap
                }
            }
        }
        fun tallest(tiles: List<Measurable>, width: Int): Int =
            tiles.maxOfOrNull { it.measure(Constraints.fixedWidth(width)).height } ?: 0
        val height = maxOf(tallest(firstNatural, firstWidth), tallest(secondNatural, secondWidth))
        val firstPlaceables = subcompose(StatTilePairSlot.First, first)
            .map { it.measure(Constraints.fixed(firstWidth, height)) }
        val secondPlaceables = subcompose(StatTilePairSlot.Second, second)
            .map { it.measure(Constraints.fixed(secondWidth, height)) }
        layout(constraints.maxWidth, height) {
            firstPlaceables.forEach { it.placeRelative(0, 0) }
            secondPlaceables.forEach { it.placeRelative(firstWidth + gap, 0) }
        }
    }
}

/** Colour of the number for each tone. */
@Composable
private fun valueColor(tone: StatTileTone): Color = when (tone) {
    StatTileTone.Neutral -> AppTheme.colors.textPrimary
    StatTileTone.Positive -> AppTheme.colors.statusPositive
    StatTileTone.Negative -> AppTheme.colors.statusNegative
}
