package com.expenses.app.photo

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Sets the lines of a photo straight, so a bill held askew keeps its rows: a label and its number stand far apart, and at 2
 * or 3 degrees the number is already level with the label of the next row.
 *
 * The turn is the one the reader measured on the lines ([PhotoLine.angle]). Without it, it is the turn at which the edges
 * of the bill's columns stand upright and its rows level.
 */
internal object PhotoTilt {
    /** A smaller turn moves nothing out of its row. */
    private const val STRAIGHT = 0.2f

    /** The widest turn looked for without an angle, and the steps it is looked for in, in degrees. */
    private const val WIDEST = 8f
    private const val STEP = 0.25f
    private const val FINE_STEP = 0.05f

    /** How much of a line's height two edges may be apart and still be one column's, or two middles one row's. */
    private const val NEAR = 0.2

    /** How much better than the photo as it is a turn must be, so a few lines that happen to be level turn nothing. */
    private const val BETTER = 1.5

    /** Near 45 degrees a box says nothing about the line in it. */
    private const val LEAST_LEANING = 0.3

    /** [lines] as they would stand in a photo held straight. */
    fun straight(lines: List<PhotoLine>): List<PhotoLine> {
        val turn = measured(lines) ?: lookedFor(lines)
        return if (abs(turn) < STRAIGHT) lines else lines.map { Turned(it, turn).asLine() }
    }

    /** The middle one of the reader's angles, where a long line counts for more than a short one. */
    private fun measured(lines: List<PhotoLine>): Float? {
        val known = lines.filter { it.angle != null }.sortedBy { it.angle }
        val half = known.sumOf { it.length } / 2
        var length = 0.0
        return known.firstOrNull { line ->
            length += line.length
            length >= half
        }?.angle
    }

    private val PhotoLine.length: Double get() = hypot((right - left).toDouble(), height.toDouble())

    private fun lookedFor(lines: List<PhotoLine>): Float {
        val now = evenness(lines, 0f)
        val near = (-steps(WIDEST, STEP)..steps(WIDEST, STEP)).map { it * STEP }.maxBy { evenness(lines, it) }
        val best = (-steps(STEP, FINE_STEP)..steps(STEP, FINE_STEP)).map { near + it * FINE_STEP }.maxBy { evenness(lines, it) }
        return if (evenness(lines, best) > now * BETTER) best else 0f
    }

    private fun steps(width: Float, step: Float): Int = (width / step).roundToInt()

    /** How many pairs of [lines] share a left edge, a right edge or a row when the photo is turned back by [turn]. */
    private fun evenness(lines: List<PhotoLine>, turn: Float): Double {
        val turned = lines.map { Turned(it, turn) }
        var even = 0.0
        for (i in turned.indices) for (j in 0 until i) {
            val a = turned[i]
            val b = turned[j]
            val near = NEAR * min(a.height, b.height)
            fun closeness(x: Double, y: Double) = (1 - abs(x - y) / near).coerceAtLeast(0.0)
            even += closeness(a.left, b.left) + closeness(a.right, b.right)
            if (a.right < b.left || b.right < a.left) even += closeness(a.middle, b.middle)
        }
        return even
    }

    /** The box of [line] when its photo is turned back by [turn] degrees (above 0 when its right side is lower). */
    private class Turned(private val line: PhotoLine, turn: Float) {
        private val sin = sin(Math.toRadians(turn.toDouble()))
        private val cos = cos(Math.toRadians(turn.toDouble()))
        private val center = (line.left + line.right) / 2.0 * cos + (line.top + line.bottom) / 2.0 * sin
        val middle = (line.top + line.bottom) / 2.0 * cos - (line.left + line.right) / 2.0 * sin

        // The box around a turned line is wider and higher than the line.
        private val leaning = cos * cos - sin * sin
        private val known = abs(leaning) >= LEAST_LEANING
        private val boxWidth = (line.right - line.left).toDouble()
        private val boxHeight = line.height.toDouble()
        val height = if (!known) boxHeight else {
            ((boxHeight * abs(cos) - boxWidth * abs(sin)) / leaning).coerceAtLeast(min(boxWidth, boxHeight) / 2)
        }
        private val width = if (!known) boxWidth else ((boxWidth * abs(cos) - boxHeight * abs(sin)) / leaning).coerceAtLeast(1.0)
        val left = center - width / 2
        val right = center + width / 2

        fun asLine(): PhotoLine = PhotoLine(
            line.text,
            left.roundToInt(),
            (middle - height / 2).roundToInt(),
            right.roundToInt(),
            (middle + height / 2).roundToInt(),
        )
    }
}
