package com.expenses.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.expenses.app.ui.components.core.EdgeHeight
import com.expenses.app.ui.motion.FadingColorText
import com.expenses.app.ui.motion.fadingColor
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Motion
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import com.expenses.app.ui.theme.motion
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private val TrackBorderWidth = 1.5.dp

/** How far an option's touch area reaches past it above and below: 4.5 + the 39dp option + 4.5 = 48. */
private val SegmentOverhang = 4.5.dp

/** From the outer edge of the track to the options: 4 padding plus the 1.5 border, which Figma counts as layout. */
private val TrackInset = Space.s4 + TrackBorderWidth

/** How much lower the label of an option that is not chosen sits: (33 - 28) / 2, as the track centres it. */
private val LabelDrop = EdgeHeight / 2

/** Where each option's pill area was placed, so the one pill can be drawn behind any of them, or between two. */
private class ThreeSlots {
    var track: LayoutCoordinates? = null
    val options = arrayOfNulls<LayoutCoordinates>(3)
}

/**
 * The v0.3.3 Segmented Toggle (three): three options in one pill-shaped track, each a third of its width (Statistics'
 * "Category | People | Time"). It is [SegmentedToggle] with three equal parts: the chosen option is a raised green pill
 * as wide as its third with a 5dp darker edge under it, the others plain grey text, so the choice never depends on
 * colour alone. The track is 44dp high and fills the width it is given; each option's touch area reaches 48dp. At a larger
 * text size, where a word no longer fits its third, each option is as wide as its word needs ([ThreeTrack]).
 *
 * Motion (`design/spec/motion.md`, "Chip and toggle"): one pill slides to the chosen option with
 * `motion/spring/pill`; the labels change colour over 150 ms. Choosing another option plays `haptic/selection`; the
 * chosen one does nothing. Screen readers read each option as a tab.
 *
 * @param labels the three labels, first to last (the Figma properties First, Second, Third).
 * @param selected the index of the chosen option, 0 to 2.
 * @param onSelect called with the index of another option when it is tapped.
 * @param modifier outer modifier, applied to the track.
 */
@Composable
fun SegmentedToggleThree(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    require(labels.size == OPTIONS) { "Three labels" }
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(Radius.full)
    val slots = remember { ThreeSlots() }
    val pill by animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = motion(Motion.Spring.Pill.spec()),
        label = "segmentPill3",
    )
    val faceColor = colors.brandPrimary
    val edgeColor = colors.brandEdge
    ThreeTrack(
        modifier = modifier
            .fillMaxWidth()
            .onPlaced { slots.track = it }
            .background(colors.bgSurfaceRaised, shape)
            .border(TrackBorderWidth, colors.borderSubtle, shape)
            .drawBehind {
                val track = slots.track ?: return@drawBehind
                val at = pill.coerceIn(0f, (OPTIONS - 1).toFloat())
                val lower = slots.options[floor(at).toInt()] ?: return@drawBehind
                val upper = slots.options[ceil(at).toInt()] ?: return@drawBehind
                if (!track.isAttached || !lower.isAttached || !upper.isAttached) return@drawBehind
                val from = track.localBoundingBoxOf(lower, clipBounds = false)
                val to = track.localBoundingBoxOf(upper, clipBounds = false)
                val t = at - floor(at)
                val x = lerp(from.left, to.left, t)
                val width = lerp(from.width, to.width, t)
                val face = Size(width, from.height)
                val radius = CornerRadius(from.height / 2f, from.height / 2f)
                drawRoundRect(edgeColor, Offset(x, from.top + EdgeHeight.toPx()), face, radius)
                drawRoundRect(faceColor, Offset(x, from.top), face, radius)
            }
            .padding(horizontal = TrackInset)
            .selectableGroup(),
    ) {
        labels.forEachIndexed { index, label ->
            ThirdSegment(
                label = label,
                selected = index == selected,
                onSelect = { onSelect(index) },
                onPlaced = { slots.options[index] = it },
                chosen = { (1f - abs(pill - index)).coerceIn(0f, 1f) },
            )
        }
    }
}

/**
 * The three options side by side over the whole track, a third each. When a word does not fit its third (Statistics at a
 * larger text size), each option takes what its word needs and a third of what is left, so no word is cut; where the three
 * need more than there is, each gets its part of it.
 */
@Composable
private fun ThreeTrack(modifier: Modifier, options: @Composable () -> Unit) {
    Layout(content = options, modifier = modifier) { measurables, constraints ->
        val track = constraints.maxWidth
        val needs = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val all = needs.sum()
        // Where each option ends, so the three always fill the track to the pixel.
        val ends = when {
            needs.all { it <= track / OPTIONS } -> List(OPTIONS) { track * (it + 1) / OPTIONS }
            all <= track -> List(OPTIONS) { needs.take(it + 1).sum() + (track - all) * (it + 1) / OPTIONS }
            else -> List(OPTIONS) { (track.toLong() * needs.take(it + 1).sum() / all).toInt() }
        }
        val starts = listOf(0) + ends
        val parts = measurables.mapIndexed { i, option ->
            val width = ends[i] - starts[i]
            option.measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = 0))
        }
        val height = constraints.constrainHeight(parts.maxOf { it.height })
        layout(track, height) {
            parts.forEachIndexed { i, part -> part.placeRelative(starts[i], Alignment.CenterVertically.align(part.height, height)) }
        }
    }
}

/**
 * One third with its share of the track's top and bottom padding, so touches there count too. The pill area (28dp
 * high, the label centred) keeps the 5dp edge space under it; a label that is not chosen sits 2.5dp lower and rises as
 * the pill arrives. As drawn the word is far from the ends of its third; the 8dp beside it are the least it has.
 *
 * @param chosen how far the pill is at this option, 0 to 1. Read only while placing.
 */
@Composable
private fun ThirdSegment(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onPlaced: (LayoutCoordinates) -> Unit,
    chosen: () -> Float,
) {
    val colors = AppTheme.colors
    val haptics = LocalAppHaptics.current
    val source = remember { MutableInteractionSource() }
    val labelColor = fadingColor(if (selected) colors.textOnBrand else colors.textSecondary, label = "segmentLabel3")
    Box(
        modifier = Modifier
            .touchOverhang(horizontal = Space.s0, vertical = SegmentOverhang)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.Tab,
                onClick = {
                    if (!selected) {
                        haptics.selection()
                        onSelect()
                    }
                },
            )
            .padding(vertical = SegmentOverhang)
            .padding(vertical = TrackInset),
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(bottom = EdgeHeight)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onPlaced(onPlaced)
                    .offset { IntOffset(0, (LabelDrop * (1f - chosen())).roundToPx()) }
                    .clip(RoundedCornerShape(Radius.full))
                    // The chosen option does not press; the others show the overlay on their pill area only.
                    .indication(source, if (selected) null else LocalIndication.current)
                    .padding(horizontal = Space.s8, vertical = Space.s4),
                contentAlignment = Alignment.Center,
            ) {
                FadingColorText(
                    text = label,
                    style = AppTheme.type.bodyMStrong,
                    color = labelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

private const val OPTIONS = 3
