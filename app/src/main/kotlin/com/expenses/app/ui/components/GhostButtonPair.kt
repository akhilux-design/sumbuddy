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
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.AppTheme

/** Height of the short line between the two buttons (the Swipe Card's "Actions"). */
private val PairDividerHeight = 20.dp

/** Height of a Ghost Medium button's face, which the line is centred on. */
private val PairFaceHeight = 44.dp

/**
 * Two Ghost Medium buttons side by side with the Swipe Card's short line between them (design/spec/v0.4.0 A 03, A 04:
 * "Split it instead" | "Lent to a friend", "Lent to a friend" | "Delete expense"). Each takes half the width; when a
 * label would not fit its half (a narrow phone, a large font), each gets its own width and an equal share of what is
 * left, and only when even that is too narrow do they wrap. In a right-to-left language the first sits at the right.
 *
 * @param first the first button's label.
 * @param onFirst called when the first button is tapped.
 * @param second the second button's label.
 * @param onSecond called when the second button is tapped.
 * @param modifier layout changes from the caller; the pair fills the width it is given.
 */
@Composable
fun GhostButtonPair(
    first: String,
    onFirst: () -> Unit,
    second: String,
    onSecond: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            AppButton(label = first, onClick = onFirst, style = ButtonStyle.Ghost, size = ButtonSize.Medium)
            Box(modifier = Modifier.width(1.dp).height(PairFaceHeight), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(PairDividerHeight)
                        .background(AppTheme.colors.borderSubtle),
                )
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
