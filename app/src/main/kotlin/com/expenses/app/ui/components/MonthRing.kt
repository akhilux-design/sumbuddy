package com.expenses.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Diameter of the month ring, which is also its touch area (v0.3.3 91, 93: "64 round"). */
val MonthRingSize: Dp = 64.dp

/** Width of the ring's band: the design's slices run from radius 20 to 32 (inner circle 40 across). */
private val MonthRingBand = 12.dp

/**
 * What the month ring on a [BalanceCard] shows (v0.3.3 91, 93; suggestion 9).
 *
 * @param amounts what each category of the month adds up to, in paise, largest first ([MonthRingMath.parts] makes the
 * slices from them).
 * @param description what screen readers say for the ring, which is one button: "Statistics for your month".
 */
@Immutable
data class MonthRingData(val amounts: List<Long>, val description: String)

/**
 * One slice of the month ring: [startDegrees] clockwise from 12 o'clock, [sweepDegrees] long, clockwise.
 */
data class MonthRingArc(val startDegrees: Float, val sweepDegrees: Float)

/**
 * The shape of the month ring (v0.3.3 91 to 93), with no Android types so JVM tests cover it.
 *
 * The ring carries no numbers: it is a way into Statistics, where the amounts are. So it keeps to five slices, as
 * drawn: the four largest categories and then the rest together. Each slice is cut short by half a gap at both ends,
 * so slices are told apart by the gaps, not by colour; the first starts at 12 o'clock and they run clockwise, largest
 * first.
 */
object MonthRingMath {
    /** At most this many slices; with more categories the last slice holds the rest. */
    const val MAX_PARTS: Int = 5

    /** The gap between two slices, in degrees (measured on the design's 64 ring: about 4 degrees each, radial edges). */
    const val GAP_DEGREES: Float = 4f

    /** The least a slice is drawn, in degrees, so a category of a few rupees still shows as a slice. */
    const val MIN_SWEEP_DEGREES: Float = 2f

    private const val FULL_CIRCLE = 360f

    /**
     * The slices' amounts from [amounts]: amounts of 0 or less are left out, the rest largest first, and when there are
     * more than [MAX_PARTS] the four largest and then everything else added together.
     */
    fun parts(amounts: List<Long>): List<Long> {
        val positive = amounts.filter { it > 0 }.sortedDescending()
        if (positive.size <= MAX_PARTS) return positive
        return positive.take(MAX_PARTS - 1) + positive.drop(MAX_PARTS - 1).sum()
    }

    /**
     * The slices to draw for [amounts] (see [parts]): none when nothing was spent, one whole ring with no gap for one
     * category, and otherwise one arc a part, each its share of the circle less [GAP_DEGREES]. A part too small to show
     * is given [MIN_SWEEP_DEGREES], taken from the others in proportion.
     */
    fun arcs(amounts: List<Long>): List<MonthRingArc> {
        val parts = parts(amounts)
        if (parts.isEmpty()) return emptyList()
        if (parts.size == 1) return listOf(MonthRingArc(0f, FULL_CIRCLE))
        val slots = slots(parts)
        var start = 0f
        return slots.map { slot ->
            val arc = MonthRingArc(startDegrees = start + GAP_DEGREES / 2, sweepDegrees = slot - GAP_DEGREES)
            start += slot
            arc
        }
    }

    /**
     * Each part's share of the circle, in degrees, gap included: at least [GAP_DEGREES] + [MIN_SWEEP_DEGREES], what is
     * left shared by the others in proportion to their amounts. The slots add up to 360.
     */
    private fun slots(parts: List<Long>): List<Float> {
        val least = GAP_DEGREES + MIN_SWEEP_DEGREES
        val fixed = BooleanArray(parts.size)
        var slots: List<Float>
        do {
            val freeTotal = parts.filterIndexed { i, _ -> !fixed[i] }.sum().toDouble()
            val freeDegrees = FULL_CIRCLE - least * fixed.count { it }
            slots = parts.mapIndexed { i, amount ->
                if (fixed[i]) least else (amount / freeTotal * freeDegrees).toFloat()
            }
            val tooSmall = slots.indices.filter { !fixed[it] && slots[it] < least }
            tooSmall.forEach { fixed[it] = true }
        } while (tooSmall.isNotEmpty())
        return slots
    }
}

/**
 * The month ring on Home's spent card (v0.3.3 91, 93; suggestion 9): the month by category as slices of one colour
 * split by gaps, in [color] (`color/text/on-brand` on the green card), [MonthRingSize] round. It is one button that
 * opens Statistics; screen readers hear [description]. A press shows the flat pressed overlay on the circle, as on
 * the other round buttons.
 *
 * @param amounts what each category adds up to, largest first; see [MonthRingMath.arcs].
 * @param description what the button does, for screen readers ("Statistics for your month").
 * @param color the slices' colour.
 * @param onClick called when the ring is tapped.
 * @param modifier outer modifier.
 */
@Composable
fun MonthRing(amounts: List<Long>, description: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val arcs = remember(amounts) { MonthRingMath.arcs(amounts) }
    Canvas(
        modifier = modifier
            .size(MonthRingSize)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        val band = MonthRingBand.toPx()
        val inset = band / 2
        val box = Size(size.width - band, size.height - band)
        val stroke = Stroke(width = band, cap = StrokeCap.Butt)
        for (arc in arcs) {
            drawArc(
                color = color,
                // Compose counts from 3 o'clock; the ring starts at 12.
                startAngle = arc.startDegrees - QUARTER_TURN,
                sweepAngle = arc.sweepDegrees,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = box,
                style = stroke,
            )
        }
    }
}

/** A quarter of the circle, from 3 o'clock back to 12. */
private const val QUARTER_TURN = 90f
