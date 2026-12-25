package com.expenses.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.expenses.app.R
import com.expenses.app.ui.components.core.EdgeHeight
import com.expenses.app.ui.components.core.drawnLineHeight
import com.expenses.app.ui.icons.TintedIcon
import com.expenses.app.ui.motion.PressIndication
import com.expenses.app.ui.motion.rememberPressDrop
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.LocalReducedMotion
import com.expenses.app.ui.theme.Motion
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch

/** The five main places of the app, in the order the bottom navigation shows them (1.0.0 part J, spec-J.md R1). */
enum class MainTab {
    /** The month's spending, the latest payments and anything waiting for a decision. */
    Home,

    /** The groups and friends the user splits with, and what each owes. */
    Groups,

    /** The form that adds an expense or income by hand: the plus in the middle of the bar. */
    Add,

    /** Every payment, grouped by day, with filters. */
    Activity,

    /** The user's profile, tracking and privacy settings. */
    You,
}

/** Width of the border of the dock. The design counts it as part of the dock's inner spacing. */
private val BottomNavDockBorder = 1.5.dp

/** The space between the top of [BottomNav] and the top of its dock (the pill-shaped bar). */
private val BottomNavDockTop = Space.s16

/** The space beside the dock. A window too narrow for the five items gets less ([BottomNav], "A narrow window"). */
private val BottomNavDockSide = Space.s16

/** The space round the items in the dock, its border included. Beside them a very narrow window gets less, never under the border. */
private val BottomNavDockPadding = BottomNavDockBorder + Space.s8

/** Size of a tab that is not active. It is also its touch area. */
private val BottomNavTabSize = 48.dp

/** Size of the icon of a tab, active or not. */
private val BottomNavIconSize = 24.dp

/** Size of the plus's dark circle at rest, centred in its 48 dp slot. */
private val BottomNavAddFace = 40.dp

/** The pill's padding, on every side. */
private val BottomNavPillPadding = Space.s12

/** The names show only while the widest pill leaves this much of the room it has (spec-J.md R8), so items never touch. */
private val BottomNavNameSpare = 4.dp

/** The pill's progress stops within this of its target. */
private const val PILL_THRESHOLD = 0.001f

/**
 * Where the bottom-bar pill is and how fast it moves: how far each tab is selected (0 to 1, adding up to 1, a little
 * past while the pill overshoots), and the alpha of each tab's name. Each tab draws its own dock; in the app every dock
 * draws the one motion `TabMemory` keeps, so while one tab's screen replaces another's both docks show the same pill,
 * and a tap on another tab while the pill slides carries it on from where it is, at its speed (`docs/motion.md`, owner
 * rule 1).
 *
 * Read its values only while drawing or in effects. Make one with [at].
 */
@Stable
class BottomNavMotion private constructor(progress: FloatArray) {
    internal val pill: List<Animatable<Float, AnimationVector1D>> = progress.map { Animatable(it) }
    internal val names: List<Animatable<Float, AnimationVector1D>> = progress.map { Animatable(it) }

    /** The tab the pill is on, or on its way to. */
    var heading: MainTab = MainTab.entries[progress.indexOfFirst { it == 1f }.coerceAtLeast(0)]
        private set

    private var driving: Job? = null

    /**
     * Starts the pill toward [tab] in [scope] (see [moveTo]), unless it is already on its way there or there. Call it
     * from the tap itself: the pill then moves in the next frame, before the next tab's screen is drawn.
     */
    internal fun select(tab: MainTab, reduced: Boolean, scope: CoroutineScope) {
        if (heading == tab && (driving?.isActive == true || pill[tab.ordinal].value == 1f)) return
        heading = tab
        driving = scope.launch { moveTo(tab, reduced) }
    }

    /**
     * Moves the pill to [active] (`motion/spring/pill`, from the current value and speed) and fades the names (in over
     * 150 ms, out over 100 ms). The pill is already one frame along in the first frame it draws, so a tap moves it in
     * the next frame. A jump when [reduced].
     */
    internal suspend fun moveTo(active: MainTab, reduced: Boolean) {
        heading = active
        coroutineScope {
            MainTab.entries.forEach { tab ->
                val i = tab.ordinal
                val target = if (tab == active) 1f else 0f
                launch { if (reduced) pill[i].snapTo(target) else pill[i].springTo(target) }
                launch {
                    when {
                        reduced -> names[i].snapTo(target)
                        target == 1f -> names[i].animateTo(target, Motion.fade(Motion.RevealFade.InMillis))
                        else -> names[i].animateTo(target, Motion.fade(Motion.RevealFade.OutMillis))
                    }
                }
            }
        }
    }

    /** Holds the pill [done] of the way (0 to 1) from [from] to [to], the new name as far in: for previews and tests. */
    internal suspend fun holdBetween(from: MainTab, to: MainTab, done: Float) {
        heading = to
        MainTab.entries.forEach { tab ->
            val progress = when (tab) {
                from -> 1f - done
                to -> done
                else -> 0f
            }
            pill[tab.ordinal].snapTo(progress)
            names[tab.ordinal].snapTo(if (tab == to) done else if (tab == from && done == 0f) 1f else 0f)
        }
    }

    companion object {
        private val TAB_COUNT = MainTab.entries.size

        /** At rest on [tab]. */
        fun at(tab: MainTab): BottomNavMotion = BottomNavMotion(FloatArray(TAB_COUNT) { if (it == tab.ordinal) 1f else 0f })
    }
}

/**
 * Springs to [target] (`motion/spring/pill`) from the current value and speed. A spring has no memory, so it first
 * steps to where the same spring is one frame later and carries on from there: an animation's first frame otherwise
 * draws its start value again, and the pill would stand still for a frame after a tap.
 */
private suspend fun Animatable<Float, AnimationVector1D>.springTo(target: Float) {
    val spec = Motion.Spring.Pill.spec(PILL_THRESHOLD)
    val start = value
    val speed = velocity
    if (start == target && speed == 0f) return
    // The frame is counted in animation time, as the animator duration scale stretches it.
    val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
    val ahead = TargetBasedAnimation(spec, Float.VectorConverter, start, target, AnimationVector1D(speed))
    val frame = if (scale > 0f) (FRAME_NANOS / scale).toLong() else Long.MAX_VALUE
    if (ahead.isFinishedFromNanos(frame)) {
        snapTo(target)
        return
    }
    snapTo(ahead.getValueFromNanos(frame))
    animateTo(target, spec, initialVelocity = ahead.getVelocityVectorFromNanos(frame).value)
}

/** One frame at 60 Hz, in nanoseconds. */
private const val FRAME_NANOS = 16_666_667L

/**
 * The bottom navigation: a pill-shaped dock with the five main tabs. The active tab is a raised pill with its icon and
 * name; the others show only an icon, and the plus of Add stands in a dark circle (`color/bg/inverse`, 40). It does not
 * add space for the system navigation bar: the screen that holds it does.
 *
 * **Names** (build/keep/v1.0.0/spec-J.md R7, R8). The bar has one look at a time: with every tab's name in its pill, or,
 * when one of them does not fit (larger text, a narrow phone), icons alone whichever tab is active ([BottomNavItems]).
 * A name is never cut. Screen readers say the names in both looks.
 *
 * **Motion** (`design/spec/motion.md`, "Tab change"). One green pill slides from the tab it was on to [active]: its x
 * and width follow `motion/spring/pill` (slight overshoot), and an interrupted slide carries on from where it is. The
 * new tab widens as its name fades in, the old one narrows as its name fades out, and the other icons glide (space
 * between). The pill is a puck on the dock: it covers what it slides over, the plus's circle too, which never moves or
 * fades. No icon fades between two colours: what lies over the pill is `color/text/on-brand`, the rest keeps its own
 * colour, cut at the pill's edge; a name shows only where the pill lies. A tap on another tab plays `haptic/selection`.
 * The pill presses like a 3D face (`motion/spring/press`, no press haptic); the other tabs show the pressed overlay in
 * their 48 dp circle. With Remove animations on, it jumps.
 *
 * **A narrow window** (a small cover screen, a third of a split screen; W12 review, build/keep/v1.0.0/questions.md BW12-3).
 * Five items need a window 291 dp wide. In a narrower one the space beside the dock gives way first (to 259), then the
 * space beside the items in it (to 243), so every item stays 48 dp wide and none is cut.
 *
 * **Touches** (BW12-9). The dock takes every touch on it: one between two items, or on its rim, does nothing and never
 * reaches the page under it.
 *
 * @param active the tab whose screen is showing.
 * @param onSelect called with the tab that was tapped. It is also called when the active tab is tapped again.
 * @param modifier outer modifier. The bar always fills the width it is given.
 * @param motion where the pill is and how fast it moves: at rest on [active] by default; in the app (`MainScaffold`),
 * the one motion every dock draws, which `TabMemory` moves.
 * @param start true to slide the pill to [active] here; false when the caller moves [motion] itself
 * ([BottomNavMotion.select]).
 */
@Composable
fun BottomNav(
    active: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    motion: BottomNavMotion = remember { BottomNavMotion.at(active) },
    start: Boolean = true,
) {
    val colors = AppTheme.colors
    val haptics = LocalAppHaptics.current
    val reduced = LocalReducedMotion.current
    val dockShape = RoundedCornerShape(Radius.full)
    LaunchedEffect(motion, active, start, reduced) {
        if (start) motion.moveTo(active, reduced)
    }
    val pill: List<State<Float>> = motion.pill.map { it.asState() }
    val names: List<State<Float>> = motion.names.map { it.asState() }
    val sources = remember { MainTab.entries.map { MutableInteractionSource() } }
    // The pill presses from the active tab's own selectable (its whole slot), without the press haptic.
    val drop = rememberPressDrop(source = sources[active.ordinal], enabled = true, haptic = false)
    val labels = MainTab.entries.map { it.label() }
    val items = rememberBottomNavItems(labels)

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .paddingThatLeaves(
                room = { MainTab.entries.size * BottomNavTabSize.roundToPx() + 2 * BottomNavDockPadding.roundToPx() },
                side = BottomNavDockSide, top = BottomNavDockTop, bottom = Space.s8,
            )
            .clip(dockShape)
            .background(colors.bgSurfaceRaised)
            .border(BottomNavDockBorder, colors.borderSubtle, dockShape)
            // After the clip and inside the space beside the dock, so only the dock itself takes touches.
            .pointerInput(Unit) { detectTapGestures { } }
            .paddingThatLeaves(
                room = { MainTab.entries.size * BottomNavTabSize.roundToPx() },
                side = BottomNavDockPadding, leastSide = BottomNavDockBorder, top = BottomNavDockPadding, bottom = BottomNavDockPadding,
            )
            .selectableGroup(),
        content = {
            MainTab.entries.forEach { tab ->
                BottomNavSlot(
                    tab = tab,
                    label = labels[tab.ordinal],
                    selected = tab == active,
                    items = items,
                    progress = pill[tab.ordinal],
                    drop = if (tab == active) drop else null,
                    source = sources[tab.ordinal],
                    onClick = {
                        if (tab != active) haptics.selection()
                        onSelect(tab)
                    },
                )
            }
            BottomNavPill(items, active, pill, names, drop)
        },
    ) { measurables, constraints ->
        val places = items.at(constraints.maxWidth) { pill[it].value }
        val slots = measurables.dropLast(1).mapIndexed { i, slot -> slot.measure(Constraints.fixed(places.widths[i], places.height)) }
        val over = measurables.last().measure(Constraints.fixed(constraints.maxWidth, places.height))
        layout(constraints.maxWidth, places.height) {
            slots.forEachIndexed { i, slot -> slot.placeRelative(places.xs[i], 0) }
            over.placeRelative(0, 0)
        }
    }
}

/**
 * Padding of [side] at the start and the end, but no more than leaves [room] pixels between them, and never less than
 * [leastSide]; [top] and [bottom] as they are. Where there is room it measures exactly as `padding` does.
 */
private fun Modifier.paddingThatLeaves(room: Density.() -> Int, side: Dp, leastSide: Dp = 0.dp, top: Dp, bottom: Dp): Modifier =
    layout { measurable, constraints ->
        val beside = ((constraints.maxWidth - room()) / 2).coerceIn(leastSide.roundToPx(), side.roundToPx())
        val above = top.roundToPx()
        val high = above + bottom.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = -2 * beside, vertical = -high))
        layout(constraints.constrainWidth(placeable.width + 2 * beside), constraints.constrainHeight(placeable.height + high)) {
            placeable.placeRelative(beside, above)
        }
    }

/** Below this total the pill's weights are not used (it never happens at rest: they add up to 1). */
private const val MIN_WEIGHT = 0.01f

/**
 * The sizes of the bar's items on this phone, in pixels, and where they go ([at]).
 *
 * @param names each tab's name on one line at the phone's text size, in the order of [MainTab].
 * @param nameHeight the height of one line of a name, as the design counts it.
 */
@Stable
internal class BottomNavItems(density: Density, val names: List<TextLayoutResult>, val nameHeight: Int) {
    /** A closed item, and the open one without its name. */
    val slot: Int = with(density) { BottomNavTabSize.roundToPx() }
    val icon: Int = with(density) { BottomNavIconSize.roundToPx() }
    private val edge = with(density) { EdgeHeight.roundToPx() }
    private val padding = with(density) { BottomNavPillPadding.roundToPx() }
    private val gap = with(density) { Space.s8.roundToPx() }
    private val spare = with(density) { BottomNavNameSpare.roundToPx() }

    /** Where a name starts in its tab: 12, the icon and 8. */
    val nameX: Int = padding + icon + gap

    /** Each tab's pill with its name in it: 12 + 24 + 8 + the name + 12. */
    val pillWidths: List<Int> = names.map { maxOf(slot, nameX + it.size.width + padding) }

    /**
     * Whether the names show in a dock [width] wide: only when every tab's pill is [BottomNavNameSpare] narrower than the
     * room it has beside the four closed items.
     */
    fun showsNames(width: Int): Boolean = pillWidths.max() <= width - (pillWidths.size - 1) * slot - spare

    /** Where everything goes in a dock [width] wide, with each tab selected as far as [progress] says (0 to 1). */
    fun at(width: Int, progress: (tab: Int) -> Float): BottomNavPlaces {
        val named = showsNames(width)
        val weights = List(pillWidths.size, progress)
        val widths = pillWidths.mapIndexed { i, full -> if (named) lerp(slot, full, weights[i].coerceIn(0f, 1f)) else slot }
        val space = ((width - widths.sum()) / (widths.size - 1)).coerceAtLeast(0)
        val xs = widths.runningFold(0) { x, w -> x + w + space }.dropLast(1)
        // The pill sits where the tabs' progress puts it: on one tab at rest, between two while it slides. The
        // progress values add up to 1 (springs superpose), so this is a weighted average of the tabs' places.
        val total = weights.sum().takeIf { it > MIN_WEIGHT } ?: 1f
        val pillX = weights.indices.sumOf { (weights[it] * xs[it]).toDouble() }.toFloat() / total
        val pillWidth = weights.indices.sumOf { (weights[it] * widths[it]).toDouble() }.toFloat() / total
        // The face: 12, the icon or one line of the name, 12. A larger text size makes it taller.
        val face = if (named) maxOf(slot, nameHeight + 2 * padding) else slot
        return BottomNavPlaces(xs, widths, pillX.roundToInt(), pillWidth.roundToInt().coerceAtLeast(0), face, face + edge, named)
    }

    /** The top of a tab's icon box ([slot] high) in a bar [height] high: centred in it, or on the pill's face when selected. */
    fun iconTop(height: Int, progress: Float): Int =
        lerp((height - slot) / 2, (height - edge - slot) / 2, progress.coerceIn(0f, 1f))
}

/**
 * Where the bar's items are, in pixels inside the dock: each tab's start and width, the pill's, the height of the pill's
 * face and of the bar (the face and its edge), and whether the names show.
 */
@Immutable
internal class BottomNavPlaces(
    val xs: List<Int>,
    val widths: List<Int>,
    val pillX: Int,
    val pillWidth: Int,
    val face: Int,
    val height: Int,
    val named: Boolean,
)

/** The bar's [BottomNavItems] for the names [labels], measured again when the phone's text or display size changes. */
@Composable
internal fun rememberBottomNavItems(labels: List<String>): BottomNavItems {
    val measurer = rememberTextMeasurer(cacheSize = labels.size)
    val density = LocalDensity.current
    val style = AppTheme.type.bodyMStrong
    return remember(measurer, density, style, labels) {
        val names = labels.map { measurer.measure(it, style, softWrap = false, maxLines = 1) }
        // One line as the design counts it (AppText does the same): the style's line height, not the font's own.
        val line = density.drawnLineHeight(style)
        val drawn = names.maxOf { it.size.height }
        BottomNavItems(density, names, if (line in 1..drawn) line else drawn)
    }
}

/**
 * The green pill over the dock, and what lies on it: a face in `color/brand/primary` over its edge in `color/brand/edge`,
 * 5 dp under it (`DROP_SHADOW(0,5,0)`), then every icon and the names in `color/text/on-brand`, cut at the pill's edge.
 * The dock's own icons are drawn under it ([BottomNavSlot]). The face drops [drop] x 4 dp while pressed, leaving a 1 dp
 * lip, as a 3D face does, and the [active] tab's icon and name go down with it. Everything is read while drawing only.
 */
@Composable
private fun BottomNavPill(
    items: BottomNavItems,
    active: MainTab,
    pill: List<State<Float>>,
    names: List<State<Float>>,
    drop: State<Float>,
) {
    val colors = AppTheme.colors
    val icons = MainTab.entries.map { painterResource(it.iconRes) }
    val onBrand = remember(colors) { ColorFilter.tint(colors.textOnBrand) }
    val shape = remember { Path() }
    Box(
        modifier = Modifier.drawBehind {
            val places = items.at(size.width.roundToInt()) { pill[it].value }
            fun left(x: Int, width: Int): Float = if (layoutDirection == LayoutDirection.Rtl) size.width - x - width else x.toFloat()
            val down = drop.value * Motion.PressDistance.toPx()
            val face = Size(places.pillWidth.toFloat(), places.face.toFloat())
            val edgeAt = Offset(left(places.pillX, places.pillWidth), EdgeHeight.toPx())
            val faceAt = Offset(edgeAt.x, down)
            val corner = CornerRadius(minOf(face.height, face.width) / 2f)
            drawRoundRect(colors.brandEdge, topLeft = edgeAt, size = face, cornerRadius = corner)
            drawRoundRect(colors.brandPrimary, topLeft = faceAt, size = face, cornerRadius = corner)
            shape.rewind()
            shape.addRoundRect(RoundRect(Rect(edgeAt, face), corner))
            shape.addRoundRect(RoundRect(Rect(faceAt, face), corner))
            clipPath(shape) {
                MainTab.entries.forEachIndexed { i, tab ->
                    val top = items.iconTop(places.height, pill[i].value) + if (tab == active) down else 0f
                    val inset = (items.slot - items.icon) / 2
                    translate(left(places.xs[i] + inset, items.icon), top + inset) {
                        with(icons[i]) { draw(Size(items.icon.toFloat(), items.icon.toFloat()), colorFilter = onBrand) }
                    }
                    val alpha = names[i].value.coerceIn(0f, 1f)
                    if (places.named && alpha > 0f) {
                        val name = items.names[i]
                        val nameTop = (items.slot - items.nameHeight) / 2 + (items.nameHeight - name.size.height) / 2
                        val nameAt = Offset(left(places.xs[i] + items.nameX, name.size.width), top + nameTop)
                        drawText(name, color = colors.textOnBrand, topLeft = nameAt, alpha = alpha)
                    }
                }
            }
        },
    )
}

/**
 * One tab as the dock shows it, under the pill: its icon, in `color/text/tertiary`, or for the plus its 40 dp circle in
 * `color/bg/inverse` with the plus in `color/text/inverse`. As wide as the bar places it ([BottomNavItems.at]). Read out
 * as the tab's name, with its selected state.
 *
 * Pressed while another tab is active, it shows `state/pressed` in its 48 dp circle; the plus shows it behind its circle,
 * as a ring, and `color/text/inverse` at 10% on the circle itself (R12). The active tab presses as the pill.
 *
 * @param progress how far this tab is selected, 0 to 1.
 * @param drop the pill's press, for the active tab: its icon goes down with the face.
 * @param source the interactions of this tab's `selectable`; the pill presses from the active tab's.
 */
@Composable
private fun BottomNavSlot(
    tab: MainTab,
    label: String,
    selected: Boolean,
    items: BottomNavItems,
    progress: State<Float>,
    drop: State<Float>?,
    source: MutableInteractionSource,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    val add = tab == MainTab.Add
    // The active tab presses as a 3D face (the pill), so it gets no overlay; the others show it in their circle.
    val pressed = if (selected) null else LocalIndication.current
    val pressedFace = if (selected) null else PressIndication(colors.textInverse.copy(alpha = Motion.PressedOverlayAlpha))
    Layout(
        content = {
            // What stays in its place: the plus's circle, and the ring its press shows behind it.
            Box(modifier = Modifier.size(BottomNavTabSize), contentAlignment = Alignment.Center) {
                if (add) {
                    Box(Modifier.matchParentSize().clip(CircleShape).indication(source, pressed))
                    Box(Modifier.size(BottomNavAddFace).clip(CircleShape).background(colors.bgInverse).indication(source, pressedFace))
                }
            }
            Box(
                modifier = Modifier
                    .size(BottomNavTabSize)
                    .clip(CircleShape)
                    .indication(source, if (add) null else pressed),
                contentAlignment = Alignment.Center,
            ) {
                TintedIcon(id = tab.iconRes, size = BottomNavIconSize, tint = if (add) colors.textInverse else colors.textTertiary)
            }
        },
        modifier = Modifier
            .selectable(selected = selected, interactionSource = source, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label },
    ) { measurables, constraints ->
        val height = constraints.maxHeight
        val (still, icon) = measurables.map { it.measure(Constraints.fixed(items.slot, items.slot)) }
        layout(constraints.maxWidth, height) {
            still.placeRelative(0, items.iconTop(height, 0f))
            icon.placeRelativeWithLayer(0, items.iconTop(height, progress.value)) {
                translationY = (drop?.value ?: 0f) * Motion.PressDistance.toPx()
            }
        }
    }
}

/** [start] to [stop] by [fraction], rounded. */
private fun lerp(start: Int, stop: Int, fraction: Float): Int = (start + (stop - start) * fraction).roundToInt()

/** Name of the tab as the design writes it. Shown in the active pill and read out for every tab. */
@Composable
private fun MainTab.label(): String = stringResource(
    when (this) {
        MainTab.Home -> R.string.shell_tab_home
        MainTab.Groups -> R.string.shell_tab_groups
        MainTab.Add -> R.string.shell_tab_add
        MainTab.Activity -> R.string.shell_tab_activity
        MainTab.You -> R.string.shell_tab_you
    },
)

/** Outline icon of the tab. The same drawing is used in both states; only its colour changes. */
private val MainTab.iconRes: Int
    @DrawableRes get() = when (this) {
        MainTab.Home -> R.drawable.ic_nav_home
        MainTab.Groups -> R.drawable.ic_nav_groups
        MainTab.Add -> R.drawable.ic_plus_line
        MainTab.Activity -> R.drawable.ic_nav_activity
        MainTab.You -> R.drawable.ic_nav_you
    }
