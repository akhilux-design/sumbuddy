package com.expenses.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.drawnLineHeight
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.LocalReducedMotion
import com.expenses.app.ui.theme.Motion
import com.expenses.app.ui.theme.Space
import kotlin.math.roundToInt

/** The plot: the chosen bar's label and leader above the 110dp bars (v0.3.3 Bar Chart, Plot 148). */
private val PlotHeight = 148.dp

/** Where the bars' tracks start: under the label (20), a 3 gap and the 12 leader, and 3 more. */
private val TrackTop = 38.dp
private val LabelHeight = 20.dp

/** Where the leader line starts and how long it is. */
private val LeaderTop = 23.dp
private val LeaderLength = 12.dp
private val LeaderWidth = 1.5.dp

/** The axis labels under the plot: 6 below it, 18 high, or higher at a larger text size. */
private val AxisGap = 6.dp
private val AxisHeight = 18.dp

/** Bars are 6 wide for days and 16 for weeks and months, by the room each has; 5 is kept between bars. */
private val NarrowestBar = 6.dp
private val WidestBar = 16.dp
private val BarGap = 5.dp

/** The dashed average line: 1.5 wide, 4 on and 4 off. */
private val AverageWidth = 1.5.dp
private val AverageDash = 4.dp

/** Between the chosen bar's amount and its date. */
private val LabelGap = 6.dp

/**
 * The v0.3.3 Bar Chart (Statistics, Time view): a bar for each day, week or month, drawn in Compose with theme tokens
 * only. Each bar is `color/brand/primary` on a full-height `color/bg/surface-raised` track (radius half its width; a bar
 * with anything in it is at least a round dot), and the dashed `color/text/primary` line is the average a bar. One bar
 * is chosen and labelled above it with its amount (Body/M Strong) and its date (Caption), with a short leader line
 * (`color/border/strong`): the bar is marked by the label, never by colour alone. Under the plot the first, middle and
 * last bars are named in Caption (or each bar, when [axisLabels] names each).
 *
 * A tap or a drag across the chart chooses the bar under the finger: the whole width is split into one slot a bar, so
 * the touch area is not the thin bar (`haptic/selection` on each change). Screen readers read each bar as its date and
 * amount ([descriptions]) and can choose it. The bars grow from the bottom with `motion/spring/default` when shown and
 * when the values change; at once with Remove animations on.
 *
 * @param values each bar's amount in paise, oldest first.
 * @param chosen the bar labelled, or -1 for none (nothing spent).
 * @param onChoose called with another bar's index when it is tapped or dragged to.
 * @param amounts each bar's amount as written ("₹6,240").
 * @param whens each bar's date as written for the label ("Sun 1 Nov", "26 Oct to 1 Nov", "October").
 * @param descriptions what screen readers say for each bar ("Sun 1 Nov, ₹6,240").
 * @param axisLabels the name under each bar, or null for none: the first, middle and last for days and weeks, one
 * letter a month for months.
 * @param averageMinor the average a bar, in paise, for the dashed line; 0 draws none.
 * @param modifier outer modifier. The chart fills the width it is given and is 172dp high, and higher at a larger text
 * size: the label and the axis labels show whole, and the bars keep their height.
 */
@Composable
fun BarChart(
    values: List<Long>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    amounts: List<String>,
    whens: List<String>,
    descriptions: List<String>,
    axisLabels: List<String?>,
    averageMinor: Long,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val haptics = LocalAppHaptics.current
    val reduced = LocalReducedMotion.current
    val choose by rememberUpdatedState { index: Int ->
        if (index != chosen && index in values.indices) {
            haptics.selection()
            onChoose(index)
        }
    }
    // The bars grow from 0 when shown and again when the values change.
    val grow = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(values) {
        if (reduced) {
            grow.snapTo(1f)
        } else {
            grow.snapTo(0f)
            grow.animateTo(1f, Motion.Spring.Default.spec(GROW_THRESHOLD))
        }
    }
    val max = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    // An amount outside rupees is read by its currency's name (1.0.0, spec-G.md "Accessibility names").
    val spoken = descriptions.map { spokenMoneyText(it) }
    // How much higher the label is at a larger text size: what is under it moves down by as much.
    val labelStyle = AppTheme.type.bodyMStrong
    val grown = with(LocalDensity.current) { (drawnLineHeight(labelStyle) - LabelHeight.roundToPx()).coerceAtLeast(0).toDp() }
    val plotHeight = PlotHeight + grown
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AxisGap)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(plotHeight)) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val geometry = remember(values.size, widthPx, density) { BarGeometry.of(values.size, widthPx, with(density) { barWidthFor(values.size, maxWidth).toPx() }) }
            val trackColor = colors.bgSurfaceRaised
            val barColor = colors.brandPrimary
            val lineColor = colors.textPrimary
            val leaderColor = colors.borderStrong
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(geometry) {
                        detectTapGestures { choose(geometry.indexAt(it.x)) }
                    }
                    .pointerInput(geometry) {
                        detectHorizontalDragGestures { change, _ -> choose(geometry.indexAt(change.position.x)) }
                    },
            ) {
                val top = (TrackTop + grown).toPx()
                val trackHeight = size.height - top
                val radius = CornerRadius(geometry.barWidth / 2f, geometry.barWidth / 2f)
                for (i in values.indices) {
                    val x = geometry.left(i)
                    drawRoundRect(trackColor, Offset(x, top), Size(geometry.barWidth, trackHeight), radius)
                    val value = values[i]
                    if (value > 0) {
                        val full = (value.toDouble() / max * trackHeight).toFloat().coerceAtLeast(geometry.barWidth)
                        val h = full * grow.value
                        if (h > 0f) drawRoundRect(barColor, Offset(x, size.height - h), Size(geometry.barWidth, h), radius)
                    }
                }
                if (averageMinor > 0) {
                    val y = size.height - (averageMinor.toDouble() / max * trackHeight).toFloat().coerceAtMost(trackHeight)
                    val dash = AverageDash.toPx()
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = AverageWidth.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                    )
                }
                if (chosen in values.indices) {
                    val centre = geometry.centre(chosen)
                    val w = LeaderWidth.toPx()
                    drawRoundRect(
                        leaderColor,
                        Offset(centre - w / 2f, (LeaderTop + grown).toPx()),
                        Size(w, LeaderLength.toPx()),
                        CornerRadius(w / 2f, w / 2f),
                    )
                }
            }
            if (chosen in values.indices) {
                ChosenLabel(
                    amount = amounts[chosen],
                    whenText = whens[chosen],
                    centre = geometry.centre(chosen),
                    widthPx = widthPx,
                )
            }
            // One node a bar for screen readers, at the bar's slot; touches go to the chart under them.
            values.indices.forEach { i ->
                val slot = with(density) { geometry.slot.toDp() }
                Box(
                    modifier = Modifier
                        .offset { IntOffset((geometry.centre(i) - geometry.slot / 2f).roundToInt(), 0) }
                        .size(width = slot, height = plotHeight)
                        .clearAndSetSemantics {
                            contentDescription = spoken[i]
                            role = Role.Button
                            selected = i == chosen
                            onClick { choose(i); true }
                        },
                )
            }
        }
        Axis(labels = axisLabels, count = values.size)
    }
}

/** The chosen bar's amount and date, centred over it and kept inside the chart. */
@Composable
private fun ChosenLabel(amount: String, whenText: String, centre: Float, widthPx: Float) {
    Row(
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0))
                val x = (centre - placeable.width / 2f).coerceIn(0f, (widthPx - placeable.width).coerceAtLeast(0f))
                layout(constraints.maxWidth, placeable.height) { placeable.place(x.roundToInt(), 0) }
            }
            // The chosen bar says the same (it is selected), so the label is not read twice.
            .clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(LabelGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(text = amount, style = AppTheme.type.bodyMStrong, color = AppTheme.colors.textPrimary, maxLines = 1)
        AppText(text = whenText, style = AppTheme.type.caption, color = AppTheme.colors.textSecondary, maxLines = 1)
    }
}

/**
 * The names under the bars: each under its bar's centre, the first kept to the left edge and the last to the right,
 * as drawn. Screen readers skip them (each bar says its own date).
 */
@Composable
private fun Axis(labels: List<String?>, count: Int) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().heightIn(min = AxisHeight).clearAndSetSemantics { }) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val geometry = BarGeometry.of(count, widthPx, with(density) { barWidthFor(count, maxWidth).toPx() })
        val everyBar = labels.isNotEmpty() && labels.all { it != null }
        labels.forEachIndexed { i, label ->
            if (label == null) return@forEachIndexed
            AppText(
                text = label,
                style = AppTheme.type.caption,
                color = AppTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minWidth = 0))
                    val centred = geometry.centre(i) - placeable.width / 2f
                    val x = when {
                        everyBar -> centred
                        i == 0 -> 0f
                        i == count - 1 -> widthPx - placeable.width
                        else -> centred
                    }.coerceIn(0f, (widthPx - placeable.width).coerceAtLeast(0f))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(x.roundToInt(), 0) }
                },
            )
        }
    }
}

/** The bar width for [count] bars across [width]: the room each has less the gap, from 6 to 16. */
private fun barWidthFor(count: Int, width: Dp): Dp {
    if (count <= 0) return WidestBar
    val room = width / count - BarGap
    return room.coerceIn(NarrowestBar, WidestBar)
}

/**
 * Where [count] bars of [barWidth] sit across [width] (pixels): the first at the left edge, the last at the right, the
 * rest evenly between; one bar sits in the middle. [slot] is the width of the touch slot of each bar.
 */
private class BarGeometry(private val count: Int, private val width: Float, val barWidth: Float) {
    private val pitch: Float = if (count > 1) (width - barWidth) / (count - 1) else 0f

    /** The touch slot of each bar. */
    val slot: Float = if (count > 0) width / count else width

    /** The left edge of bar [i]. */
    fun left(i: Int): Float = if (count > 1) i * pitch else (width - barWidth) / 2f

    /** The centre of bar [i]. */
    fun centre(i: Int): Float = left(i) + barWidth / 2f

    /** The bar nearest [x]. */
    fun indexAt(x: Float): Int = if (count <= 1) 0 else ((x - barWidth / 2f) / pitch).roundToInt().coerceIn(0, count - 1)

    companion object {
        fun of(count: Int, width: Float, barWidth: Float) = BarGeometry(count, width, barWidth)
    }
}

/** The bars stop growing within this fraction of their height. */
private const val GROW_THRESHOLD = 0.001f
