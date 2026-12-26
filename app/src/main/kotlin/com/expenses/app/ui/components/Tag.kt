package com.expenses.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.constrainWidth
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.theme.AppColors
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import kotlin.math.ceil
import kotlin.math.floor

/** Colour scheme of a [Tag]. One entry per Figma `Tone` variant. The label, not the tone, carries the meaning. */
enum class TagTone {
    /** Dark green badge with green text, for things the app did by itself ("Auto"). */
    Brand,

    /** Solid yellow badge with dark text, for things that want attention ("Payment detected", "Check this"). */
    Yellow,

    /** Solid purple badge with dark text. */
    Purple,

    /** Soft blue badge with blue text, for where something came from ("From SMS"). */
    Blue,

    /** Soft red badge with red text, for problems. */
    Negative,

    /** Grey badge with grey text, for plain facts such as a group name. */
    Neutral,
}

/**
 * A small badge with a short label in capital letters. It only informs and cannot be tapped.
 *
 * The badge is as wide as its label plus padding, 24dp high at the standard font size, and grows with the
 * phone's font size. It has the same size in every tone.
 *
 * @param label text of the badge, for example "Auto". Write it in normal case: the tag shows it in capitals.
 * One line, or up to [maxLines].
 * @param modifier layout changes from the caller, applied to the badge.
 * @param tone colour scheme; see [TagTone].
 * @param maxLines how many lines the label may take where it does not fit on one; the badge stays as wide as its widest
 * line. Two on Home's payment card at the largest text sizes (1.0.0, design/spec/README.md F 157b), and by the same rule where
 * a payment's tag stands over its amount ("From a notification": Review payments, Expense detail, Money received, Paying
 * back and the pages like them), so it is never cut.
 */
@Composable
fun Tag(
    label: String,
    modifier: Modifier = Modifier,
    tone: TagTone = TagTone.Brand,
    maxLines: Int = 1,
) {
    val colors = AppTheme.colors
    val style = AppTheme.type.label
    val lines = if (maxLines > 1) remember { LabelLines() } else null
    Box(
        modifier = modifier
            .background(colors.fillFor(tone), RoundedCornerShape(Radius.sm))
            .padding(horizontal = Space.s8, vertical = Space.s4),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = label.uppercase(),
            style = style,
            // The box is the 16dp Label line, so the badge is 24dp high. Screen readers get the label as written,
            // not the capitals.
            modifier = Modifier
                .semantics { contentDescription = label }
                .then(lines?.let { Modifier.asWideAs(it) } ?: Modifier),
            color = colors.labelFor(tone),
            maxLines = maxLines,
            onTextLayout = lines?.let { { result -> it.read(result) } },
        )
    }
}

/** Where the widest line of a wrapped label starts and ends, in pixels; not state, as it is read right after measuring. */
private class LabelLines {
    var left = 0
    var right = 0

    fun read(result: TextLayoutResult) {
        left = floor((0 until result.lineCount).minOf(result::getLineLeft)).toInt()
        right = ceil((0 until result.lineCount).maxOf(result::getLineRight)).toInt()
    }
}

/** Text that wraps takes all the width it may have. This gives it the width of its widest line only. */
private fun Modifier.asWideAs(lines: LabelLines): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(constraints.constrainWidth(lines.right - lines.left), placeable.height) { placeable.place(-lines.left, 0) }
}

/** Background colour of the badge for each tone. */
private fun AppColors.fillFor(tone: TagTone): Color = when (tone) {
    TagTone.Brand -> brandSoft
    TagTone.Yellow -> accentYellow
    TagTone.Purple -> accentPurple
    TagTone.Blue -> accentBlueSoft
    TagTone.Negative -> statusNegativeSoft
    TagTone.Neutral -> bgSurfaceRaised
}

/** Colour of the label for each tone. */
private fun AppColors.labelFor(tone: TagTone): Color = when (tone) {
    TagTone.Brand -> textBrand
    TagTone.Yellow -> textOnBrand
    TagTone.Purple -> textOnBrand
    TagTone.Blue -> textInfo
    TagTone.Negative -> statusNegative
    TagTone.Neutral -> textSecondary
}
