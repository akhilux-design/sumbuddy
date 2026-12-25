package com.expenses.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.expenses.app.ui.components.core.EdgeHeight
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.FadingColorText
import com.expenses.app.ui.motion.fadingColor
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Motion
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import com.expenses.app.ui.theme.motion

/** Which option of a [SegmentedToggle] is chosen. The names are the options of the Figma property `Selected`. */
enum class SegmentedToggleSide {
    /** The first option, at the start of the track ("Me" in the design). */
    Left,

    /** The second option, at the end of the track ("Family" in the design). */
    Right,
}

private val ToggleTrackBorderWidth = 1.5.dp

/** How far an option's touch area reaches past it above and below: 4.5 + the 39dp option + 4.5 = 48. */
private val SegmentTouchOverhang = 4.5.dp

/** From the outer edge of the track to the options: 4 padding plus the 1.5 border, which Figma counts as layout. */
private val ToggleTrackInset = Space.s4 + ToggleTrackBorderWidth

/**
 * How much lower the label of the option that is not chosen sits: the track centres a 28dp segment against the
 * 33dp pill with its edge, so (33 - 28) / 2.
 */
private val UnselectedLabelDrop = EdgeHeight / 2

/** Where the two labels were placed, so the one pill can be drawn behind either, or between them while it slides. */
private class PillSlots {
    var track: LayoutCoordinates? = null
    var left: LayoutCoordinates? = null
    var right: LayoutCoordinates? = null
}

/**
 * A choice between two options inside one pill-shaped track, for example "Me" and "Family" on Home.
 *
 * The chosen option is a raised green pill with a darker edge under it; the other is plain grey text. The raised
 * shape shows the choice, so it does not depend on colour alone. The track is as wide as its two labels need and
 * the two options are not forced to the same width.
 *
 * Each option reacts to touches on its whole half of the track, padding included. The track is 44dp high as in
 * the design; each option's touch area reaches past it above and below to at least 48dp without moving anything.
 *
 * Motion (`design/spec/motion.md`, "Chip and toggle"): one raised pill is drawn behind both options. Choosing the
 * other option slides it there, its x and width following `motion/spring/pill` (a slight overshoot), keeping its
 * 5dp edge; the labels change colour over 150 ms. A tap mid-slide continues from where the pill is. Choosing the
 * other option plays `haptic/selection`; the chosen option does nothing, and does not press. While pressed, the
 * option that is not chosen shows the flat overlay on its label area.
 *
 * 1.0.0 part E3 (`Segmented Toggle (E)`, build/keep/v1.0.0/spec-E.md E 128 to E 132, E 142 to E 144): [fullWidth] makes
 * the track fill the width it is given, each option taking half while its label fits, its label centred (Lent | Borrowed). [locked] is the
 * State=Disabled variant (E 144): the chosen option is a flat face in `color/bg/on-raised` with no edge and the 16dp
 * line lock before its label, its words in `color/text/secondary` and the other's in `color/text/tertiary`; nothing
 * reacts to a tap, and screen readers hear only [locked]'s words ("Borrowed, selected, locked. …").
 *
 * @param left label of the first option. This is the Figma property `Left`.
 * @param right label of the second option. This is the Figma property `Right`.
 * @param selected the option that is chosen now.
 * @param onSelectedChange called with the other option when the user taps it. Tapping the option that is
 * already chosen does nothing.
 * @param modifier layout changes from the caller, applied to the track.
 * @param fullWidth 1.0.0: true fills the width given, the two options sharing it equally while both labels fit.
 * @param locked 1.0.0: what a screen reader says of the toggle while the side cannot change, which also draws it
 * State=Disabled; null for a toggle that can be used.
 * @param role 1.0.0 part I (S22): what each option is for screen readers: [Role.Tab] for a toggle that switches what the
 * screen lists, [Role.RadioButton] for one choice in a form (Expense | Income, whose caller names the group).
 */
@Composable
fun SegmentedToggle(
    left: String,
    right: String,
    selected: SegmentedToggleSide,
    onSelectedChange: (SegmentedToggleSide) -> Unit,
    modifier: Modifier = Modifier,
    fullWidth: Boolean = false,
    locked: String? = null,
    role: Role = Role.Tab,
) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(Radius.full)
    val slots = remember { PillSlots() }
    // 0 is the pill at the first option, 1 at the second. It is read only while drawing and placing.
    val pill by animateFloatAsState(
        targetValue = if (selected == SegmentedToggleSide.Right) 1f else 0f,
        animationSpec = motion(Motion.Spring.Pill.spec()),
        label = "segmentPill",
    )
    val isLocked = locked != null
    // Locked, the face is flat and centred on the labels, which both sit where an option that is not chosen sits.
    val faceColor = if (isLocked) colors.bgOnRaised else colors.brandPrimary
    val edgeColor = colors.brandEdge
    SegmentTrack(
        fullWidth = fullWidth,
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .then(if (locked != null) Modifier.clearAndSetSemantics { contentDescription = locked } else Modifier)
            .onPlaced { slots.track = it }
            .background(colors.bgSurfaceRaised, shape)
            .border(ToggleTrackBorderWidth, colors.borderSubtle, shape)
            .drawBehind {
                val track = slots.track ?: return@drawBehind
                val left = slots.left ?: return@drawBehind
                val right = slots.right ?: return@drawBehind
                if (!track.isAttached || !left.isAttached || !right.isAttached) return@drawBehind
                val from = track.localBoundingBoxOf(left, clipBounds = false)
                val to = track.localBoundingBoxOf(right, clipBounds = false)
                val x = lerp(from.left, to.left, pill)
                val width = lerp(from.width, to.width, pill)
                val face = Size(width, from.height)
                val radius = CornerRadius(from.height / 2f, from.height / 2f)
                if (isLocked) {
                    drawRoundRect(faceColor, Offset(x, from.top + UnselectedLabelDrop.toPx()), face, radius)
                } else {
                    drawRoundRect(edgeColor, Offset(x, from.top + EdgeHeight.toPx()), face, radius)
                    drawRoundRect(faceColor, Offset(x, from.top), face, radius)
                }
            }
            .selectableGroup(),
    ) {
        Segment(
            label = left,
            selected = selected == SegmentedToggleSide.Left,
            onSelect = { onSelectedChange(SegmentedToggleSide.Left) },
            trackPadding = PaddingValues(start = ToggleTrackInset, top = ToggleTrackInset, bottom = ToggleTrackInset),
            onLabelPlaced = { slots.left = it },
            chosen = { if (isLocked) 0f else (1f - pill).coerceIn(0f, 1f) },
            fullWidth = fullWidth,
            locked = isLocked,
            role = role,
        )
        Segment(
            label = right,
            selected = selected == SegmentedToggleSide.Right,
            onSelect = { onSelectedChange(SegmentedToggleSide.Right) },
            trackPadding = PaddingValues(top = ToggleTrackInset, end = ToggleTrackInset, bottom = ToggleTrackInset),
            onLabelPlaced = { slots.right = it },
            chosen = { if (isLocked) 0f else pill.coerceIn(0f, 1f) },
            fullWidth = fullWidth,
            locked = isLocked,
            role = role,
        )
    }
}

/**
 * The two options side by side, each as wide as its label needs; or, [fullWidth], over the whole track in equal halves. When
 * a label does not fit its half ("Borrowed" with its lock at the largest text), that option takes what it needs and the
 * other the rest, so neither word is cut (W14 review, BW14-31); where both need more than there is, each gets its part of it.
 */
@Composable
private fun SegmentTrack(fullWidth: Boolean, modifier: Modifier, options: @Composable () -> Unit) {
    if (!fullWidth) {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) { options() }
        return
    }
    Layout(content = options, modifier = modifier) { (left, right), constraints ->
        val track = constraints.maxWidth
        val leftNeeds = left.maxIntrinsicWidth(Constraints.Infinity)
        val rightNeeds = right.maxIntrinsicWidth(Constraints.Infinity)
        val half = track / 2
        val leftWidth = when {
            leftNeeds <= half && rightNeeds <= track - half -> half
            leftNeeds + rightNeeds > track -> (track.toLong() * leftNeeds / (leftNeeds + rightNeeds)).toInt()
            leftNeeds > half -> leftNeeds
            else -> track - rightNeeds
        }
        val parts = listOf(left to leftWidth, right to track - leftWidth)
            .map { (option, width) -> option.measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = 0)) }
        val height = constraints.constrainHeight(parts.maxOf { it.height })
        layout(track, height) {
            parts[0].placeRelative(0, Alignment.CenterVertically.align(parts[0].height, height))
            parts[1].placeRelative(leftWidth, Alignment.CenterVertically.align(parts[1].height, height))
        }
    }
}

/**
 * One option together with its share of the track's padding, so that touches on the padding count too. Every
 * option keeps the pill's 5dp edge space under its label, so the track does not change when the pill moves. The
 * label of the option that is not chosen sits 2.5dp lower, as the design centres it; it rises as the pill arrives.
 *
 * @param onLabelPlaced gets the label area's place (before the drop), where the pill is drawn.
 * @param chosen how far the pill is at this option, 0 to 1. Read only while placing.
 * @param fullWidth 1.0.0: the option is as wide as the track gives it ([SegmentTrack]) and its label is centred in it.
 * @param locked 1.0.0: State=Disabled: no tap; the chosen label in `color/text/secondary` after the lock, the other in
 * `color/text/tertiary`.
 * @param role 1.0.0 part I: what the option is for screen readers.
 */
@Composable
private fun Segment(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    trackPadding: PaddingValues,
    onLabelPlaced: (LayoutCoordinates) -> Unit,
    chosen: () -> Float,
    fullWidth: Boolean,
    locked: Boolean,
    role: Role,
) {
    val colors = AppTheme.colors
    val haptics = LocalAppHaptics.current
    val source = remember { MutableInteractionSource() }
    val wordColor = when {
        locked && selected -> colors.textSecondary
        locked -> colors.textTertiary
        selected -> colors.textOnBrand
        else -> colors.textSecondary
    }
    val labelColor = fadingColor(wordColor, label = "segmentLabel")
    val touch = if (locked) {
        Modifier
    } else {
        Modifier
            .touchOverhang(horizontal = Space.s0, vertical = SegmentTouchOverhang)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = role,
                onClick = {
                    if (!selected) {
                        haptics.selection()
                        onSelect()
                    }
                },
            )
            .padding(vertical = SegmentTouchOverhang)
    }
    Box(modifier = touch.padding(trackPadding)) {
        Box(modifier = Modifier.padding(bottom = EdgeHeight)) {
            // The label with the padding of the pill around it (4 above and below, 12 at the sides).
            Row(
                modifier = Modifier
                    .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                    .onPlaced(onLabelPlaced)
                    .offset { IntOffset(0, (UnselectedLabelDrop * (1f - chosen())).roundToPx()) }
                    .clip(RoundedCornerShape(Radius.full))
                    // The chosen option does not press; the other shows the overlay on its label area only.
                    .indication(source, if (selected || locked) null else LocalIndication.current)
                    .padding(horizontal = Space.s12, vertical = Space.s4),
                horizontalArrangement = Arrangement.spacedBy(Space.s4, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (locked && selected) LineIcon(icon = AppIcon.Lock, size = Space.s16, tint = colors.textSecondary)
                FadingColorText(
                    text = label,
                    style = AppTheme.type.bodyMStrong,
                    color = labelColor,
                    textAlign = if (fullWidth) TextAlign.Center else TextAlign.Unspecified,
                    maxLines = 1,
                )
            }
        }
    }
}
