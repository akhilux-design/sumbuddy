package com.expenses.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.breaksAWord
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/** Height of the short line between the two buttons (the Swipe Card's "Actions"). */
private val PairDividerHeight = 20.dp

/** Height of a Ghost Medium button's face, which the line is centred on. */
private val PairFaceHeight = 44.dp

/** Space left and right of a Ghost Medium button's label, and the most lines it has ([AppButton]). */
private val PairLabelPadding = Space.s16
private const val PairLabelLines = 2

/**
 * Two Ghost Medium buttons side by side with the Swipe Card's short line between them (design/spec/screens/02-everyday
 * 05, 08: "Split it instead" | "Lent to a friend", "Lent to a friend" | "Delete expense"). Each takes half the width;
 * when a label would not fit its half (a narrow phone, a large font), each gets its own width and an equal share of
 * what is left, and only when even that is too narrow do they wrap. A label that would not be whole on two lines, or whose
 * word would break ("Not borrowed" beside "Delete expense" at the largest text), puts the first above the second instead,
 * each across the whole width and with no line between them (W14 review, BW14-15; not drawn in the design). In a
 * right-to-left language the first sits at the right.
 *
 * @param first the first button's label.
 * @param onFirst called when the first button is tapped.
 * @param second the second button's label.
 * @param onSecond called when the second button is tapped.
 * @param modifier layout changes from the caller; the pair fills the width it is given.
 * @param divider false for two buttons 12dp apart with no line between them (a loan's footer,
 * design/spec/screens/03-getting-paid-back 47: "Add a repayment" and "Remind").
 */
@Composable
fun GhostButtonPair(
    first: String,
    onFirst: () -> Unit,
    second: String,
    onSecond: () -> Unit,
    modifier: Modifier = Modifier,
    divider: Boolean = true,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = AppTheme.type.button
    Layout(
        content = {
            AppButton(label = first, onClick = onFirst, style = ButtonStyle.Ghost, size = ButtonSize.Medium)
            Box(modifier = Modifier.width(if (divider) 1.dp else Space.s12).height(PairFaceHeight), contentAlignment = Alignment.Center) {
                if (divider) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(PairDividerHeight)
                            .background(AppTheme.colors.borderSubtle),
                    )
                }
            }
            AppButton(label = second, onClick = onSecond, style = ButtonStyle.Ghost, size = ButtonSize.Medium)
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val (start, line, end) = measurables
        val lineWidth = line.maxIntrinsicWidth(constraints.maxHeight)
        val room = (constraints.maxWidth - lineWidth).coerceAtLeast(0)
        val half = room / 2
        val startWants = start.maxIntrinsicWidth(constraints.maxHeight)
        val endWants = end.maxIntrinsicWidth(constraints.maxHeight)
        val startWidth = when {
            startWants <= half && endWants <= room - half -> half
            startWants + endWants <= room -> startWants + (room - startWants - endWants) / 2
            else -> half
        }
        val endWidth = room - startWidth
        fun isWhole(label: String, width: Int): Boolean {
            val words = measurer.measure(label, labelStyle, constraints = Constraints(maxWidth = (width - PairLabelPadding.roundToPx() * 2).coerceAtLeast(0)))
            return words.lineCount <= PairLabelLines && !words.breaksAWord()
        }
        if (!isWhole(first, startWidth) || !isWhole(second, endWidth)) {
            val across = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
            val above = start.measure(across)
            val below = end.measure(across)
            return@Layout layout(constraints.maxWidth, above.height + below.height) {
                above.placeRelative(0, 0)
                below.placeRelative(0, above.height)
            }
        }
        val startPlaced = start.measure(constraints.copy(minWidth = startWidth, maxWidth = startWidth))
        val endPlaced = end.measure(constraints.copy(minWidth = endWidth, maxWidth = endWidth))
        val linePlaced = line.measure(constraints.copy(minWidth = 0))
        val height = maxOf(startPlaced.height, endPlaced.height)
        layout(constraints.maxWidth, height) {
            startPlaced.placeRelative(0, 0)
            linePlaced.placeRelative(startWidth, 0)
            endPlaced.placeRelative(startWidth + lineWidth, 0)
        }
    }
}
