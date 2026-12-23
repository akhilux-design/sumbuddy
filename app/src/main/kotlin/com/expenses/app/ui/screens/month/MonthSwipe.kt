package com.expenses.app.ui.screens.month

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.LocalReducedMotion
import com.expenses.app.ui.theme.Motion
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The months on either side of the one shown, read ahead so the page a swipe brings in already has its numbers
 * (v0.3.3 83-month-view-swiping-to-the-month-before).
 *
 * @param before the month before, while Previous leads there; null at the first month with data or until it is read.
 * @param after the month after, while Next leads there; null at the newest month or until it is read.
 */
@Immutable
data class MonthsBeside<out S>(val before: S? = null, val after: S? = null)

/**
 * The page under the top bar of Month view and Month view (Family): the month shown, which a sideways swipe changes as
 * Previous and Next do (v0.3.3 suggestion 6, 83-month-view-swiping-to-the-month-before; flow lane 01, "Suggestion 6").
 *
 * The page follows the finger, the month card and its list together, with the month before coming in from the start
 * side (a swipe to the right in left-to-right languages) and the month after from the end side. Let go past half the
 * width, or flung faster than [CommitSpeed] that way, the month changes at once ([onPrevious] or [onNext]) and the new
 * page settles in with `motion/spring/screen` from the finger's speed, never passing its place; otherwise the page
 * springs back. The page does
 * not move towards a flat ring: past the newest month, or before the first month with data. With Remove animations
 * on, the page still follows the finger and lands with no spring. No haptic (none for scrolling).
 *
 * A tap on Previous or Next still changes the month with the fade-through of [monthMove]; a month a swipe brought in
 * is already where the finger left it, so it has no second motion, and the month a swipe leaves slides out as it was,
 * scrolled where the person left it ([MonthPages]). The month leaving and the months beside are hidden
 * from screen readers and do nothing when tapped: screen readers use Previous and Next.
 *
 * @param shown the month shown.
 * @param beside the months on either side, for the swipe; a side that is not read yet comes in empty.
 * @param month the month of a page's state.
 * @param canGoPrevious false at the first month with data: no swipe towards the month before.
 * @param canGoNext false at the newest month: no swipe towards the month after.
 * @param onPrevious shows the month before, as Previous does.
 * @param onNext shows the month after, as Next does.
 * @param label the label of the month's AnimatedContent, for tooling.
 * @param modifier outer modifier. The page fills the space it is given.
 * @param goesBeside whether a month's state may be drawn beside [shown]'s: one of another currency, for a moment after a
 * switch (1.0.0 part G), may not and comes in empty, as one not read yet. It is asked of the months in [beside] and of
 * the month shown before this one.
 * @param page one month's page: its state, and whether it is the one shown (false for the months beside and the
 * month leaving, which must not react to taps).
 */
@Composable
internal fun <S : Any> MonthSwipe(
    shown: S,
    beside: MonthsBeside<S>,
    month: (S) -> YearMonth,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    goesBeside: (other: S, shown: S) -> Boolean = { _, _ -> true },
    page: @Composable (state: S, active: Boolean) -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val axis = with(density) { Motion.AxisDistance.roundToPx() }
    val commitSpeed = with(density) { CommitSpeed.toPx() }
    val scope = rememberCoroutineScope()
    val swipe = remember(scope) { MonthSwipeState(scope) }
    swipe.reducedMotion = reduced
    val shownMonth = month(shown)
    val current by rememberUpdatedState(shownMonth)
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val ends by rememberUpdatedState(canGoPrevious to canGoNext)
    // The month shown before this one: after a swipe it is still sliding out beside the new one.
    val kept = remember { KeptMonth<S>() }
    kept.update(shown, shownMonth, month)
    LaunchedEffect(swipe, shownMonth) { swipe.shownChanged(shownMonth) }
    // Each month's page moves, with its scroll, between the middle and the side instead of being drawn anew there.
    val currentPage = rememberUpdatedState(page)
    val pages = remember { MonthPages(currentPage) }
    SideEffect { pages.keepNear(shownMonth) }

    // Towards the end of the line (to the right in left-to-right languages) is towards the month before.
    fun towardsEnd(shift: Float): Float = if (rtl) -shift else shift
    val dragState = rememberDraggableState { delta ->
        swipe.dragBy(delta, current, canGoPrevious = ends.first, canGoNext = ends.second)
    }
    val showBefore by remember(swipe) { derivedStateOf { swipe.shift(current) > 0f } }
    val showAfter by remember(swipe) { derivedStateOf { swipe.shift(current) < 0f } }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { swipe.width = it.width }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                enabled = !swipe.pending,
                reverseDirection = rtl,
                // The finger takes the page from wherever a spring has it.
                onDragStarted = { swipe.stop(current) },
                onDragStopped = { velocity ->
                    swipe.release(velocity, current, commitSpeed, isShown = { current }, onPrevious = { previous() }, onNext = { next() })
                },
            ),
    ) {
        Box(modifier = Modifier.fillMaxSize().graphicsLayer { translationX = towardsEnd(swipe.shift(current)) }) {
            AnimatedContent(
                targetState = shown,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    // A swipe has already put the new month in place.
                    if (reduced || month(targetState) == swipe.arrived) {
                        noMonthMove()
                    } else {
                        monthMove(forward = month(targetState) > month(initialState), axis)
                    }
                },
                contentKey = { month(it) },
                label = label,
            ) { state ->
                // The month leaving is hidden from screen readers, so they read only the new one. After a swipe it is
                // drawn beside the new month instead, sliding out: the same page, moved there where it was scrolled to.
                val leaving = transition.targetState != EnterExitState.Visible
                if (!(leaving && swipe.arrived == current)) {
                    Box(modifier = Modifier.fillMaxSize().then(if (leaving) Modifier.semantics { hideFromAccessibility() } else Modifier)) {
                        pages.of(month(state))(state, !leaving)
                    }
                }
            }
        }
        val near = listOfNotNull(beside.before, beside.after, kept.previous).filter { goesBeside(it, shown) }
        val before = near.firstOrNull { month(it) == shownMonth.minusMonths(1) }?.takeIf { showBefore }
        if (before != null) {
            BesidePage(offset = { towardsEnd(swipe.shift(current) - swipe.width) }) { pages.of(month(before))(before, false) }
        }
        val after = near.firstOrNull { month(it) == shownMonth.plusMonths(1) }?.takeIf { showAfter }
        if (after != null) {
            BesidePage(offset = { towardsEnd(swipe.shift(current) + swipe.width) }) { pages.of(month(after))(after, false) }
        }
    }
}

/** A month beside the one shown, coming in under the finger: moved by [offset] (px), hidden from screen readers. */
@Composable
private fun BesidePage(offset: () -> Float, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationX = offset() }
            .semantics { hideFromAccessibility() },
    ) {
        content()
    }
}

/**
 * One page per month, movable ([movableContentOf]): a page that leaves the middle and is drawn beside it in the same
 * frame (the month a swipe leaves, the month a swipe brings in) keeps what it holds, its list's scroll first, instead of
 * starting again at its top. A page drawn nowhere for a frame is gone, so a month shown again later (Previous, Next or
 * another swipe) starts at its top as before. Not snapshot state: read and written in composition.
 *
 * @param page the caller's page, read when a page is drawn.
 */
private class MonthPages<S>(private val page: State<@Composable (S, Boolean) -> Unit>) {
    private val pages = mutableMapOf<YearMonth, @Composable (S, Boolean) -> Unit>()

    /** The page of [month]: its state, and whether it is the one shown. */
    fun of(month: YearMonth): @Composable (S, Boolean) -> Unit = pages.getOrPut(month) {
        movableContentOf { state: S, active: Boolean -> page.value(state, active) }
    }

    /**
     * Forgets the pages of months more than [PAGES_KEPT_AROUND] from [shown]. Pages are drawn for the month shown, the
     * months beside it and a month on its way out; one fading out after quick taps on Previous may be farther, and is
     * then drawn anew at its top, where a tap on its month card left it.
     */
    fun keepNear(shown: YearMonth) {
        pages.keys.removeAll { abs(ChronoUnit.MONTHS.between(it, shown)) > PAGES_KEPT_AROUND }
    }
}

/** The state of the month shown last, kept while another one is shown. Not snapshot state: written in composition. */
private class KeptMonth<S> {
    private var shown: S? = null
    private var shownMonth: YearMonth? = null

    /** The month shown before the current one, or null on the first. */
    var previous: S? = null
        private set

    fun update(state: S, month: YearMonth, monthOf: (S) -> YearMonth) {
        if (shownMonth != null && shownMonth != month) previous = shown
        shown = state
        shownMonth = month
        if (previous?.let(monthOf) == month) previous = null
    }
}

/**
 * Where a page let go settles: 1 for the month before, -1 for the month after, 0 back in place. [offset] is how far
 * the page was moved towards the end of the line (the month before showing), [velocity] its speed that way, both in
 * px. A fling faster than [commitSpeed] goes the way it is flung, if the page was moved that way; otherwise the page
 * goes to the side it shows more than half of.
 */
internal fun monthSwipeTarget(offset: Float, velocity: Float, width: Float, commitSpeed: Float): Int = when {
    width <= 0f -> 0
    velocity > commitSpeed -> if (offset > 0f) 1 else 0
    velocity < -commitSpeed -> if (offset < 0f) -1 else 0
    offset > width * COMMIT_FRACTION -> 1
    offset < -width * COMMIT_FRACTION -> -1
    else -> 0
}

/**
 * The swipe's state: how far the page is moved and where it settles. [offset] is measured from where the page of
 * [offsetMonth] rests; the month a swipe brought in ([arrived]) is drawn one width from it, so the page moves on
 * smoothly when the new month is shown in the middle of its spring. A month shown any other way (Previous or Next
 * tapped) is in place at once.
 */
@Stable
internal class MonthSwipeState(private val scope: CoroutineScope) {
    /** How far the page of [offsetMonth] is moved towards the end of the line, in px: positive shows the month before. */
    private var offset by mutableFloatStateOf(0f)

    /** The month [offset] belongs to. */
    private var offsetMonth: YearMonth? by mutableStateOf(null)

    /** The page's width in px: the farthest it moves. */
    var width by mutableIntStateOf(0)

    /** The month the last swipe brought in, while it is the one shown or about to be: no fade-through for it. */
    var arrived: YearMonth? by mutableStateOf(null)
        private set

    /** True from a swipe's let-go until its month is shown: no new drag meanwhile. */
    var pending by mutableStateOf(false)
        private set

    /** Remove animations: the page lands with no spring. */
    var reducedMotion = false

    private var settling: Job? = null

    /** How far the page of [shown] is moved now, in px towards the end of the line. */
    fun shift(shown: YearMonth): Float {
        val from = offsetMonth ?: return 0f
        return when (shown) {
            from -> offset
            // One month before [from] lay one width towards the start, one month after one width towards the end.
            arrived -> offset - width * ChronoUnit.MONTHS.between(shown, from)
            else -> 0f
        }
    }

    /** The finger moved the page by [delta] px towards the end; it never moves towards a flat ring. */
    fun dragBy(delta: Float, shown: YearMonth, canGoPrevious: Boolean, canGoNext: Boolean) {
        if (pending) return
        if (offsetMonth != shown) settleOn(shown)
        val reach = width.toFloat()
        offset = (offset + delta).coerceIn(if (canGoNext) -reach else 0f, if (canGoPrevious) reach else 0f)
    }

    /** The finger caught the page: a spring moving it stops where it is. */
    fun stop(shown: YearMonth) {
        if (pending) return
        settling?.cancel()
        settleOn(shown)
    }

    /**
     * The finger let go at [velocity] px/s towards the end: the page goes to the month before, the month after or back
     * in place ([monthSwipeTarget]). For a new month, [onPrevious] or [onNext] is called at once and the page then
     * settles; if that month is not shown soon after (refused), the page springs back.
     */
    fun release(
        velocity: Float,
        shown: YearMonth,
        commitSpeed: Float,
        isShown: () -> YearMonth,
        onPrevious: () -> Unit,
        onNext: () -> Unit,
    ) {
        if (pending) return
        settling?.cancel()
        settleOn(shown)
        val target = monthSwipeTarget(offset, velocity, width.toFloat(), commitSpeed)
        val brought = when (target) {
            1 -> shown.minusMonths(1)
            -1 -> shown.plusMonths(1)
            else -> null
        }
        if (brought != null) {
            arrived = brought
            pending = true
            if (target > 0) onPrevious() else onNext()
        }
        settling = scope.launch {
            moveTo(target * width.toFloat(), velocity)
            if (brought == null) return@launch
            val landed = withTimeoutOrNull(LANDING_TIMEOUT_MILLIS) { snapshotFlow { isShown() }.first { it == brought } }
            pending = false
            if (landed == null) {
                arrived = null
                moveTo(0f, 0f)
            } else {
                settleOn(brought)
            }
        }
    }

    /**
     * Another month is shown. The one a swipe brought in keeps its place beside the page it came from until its spring
     * ends (the spring may have ended and moved [offsetMonth] to it already); any other is in place at once and fades
     * through.
     */
    fun shownChanged(shown: YearMonth) {
        when {
            offsetMonth == null -> offsetMonth = shown
            shown == arrived -> pending = false
            shown == offsetMonth -> Unit
            else -> {
                settling?.cancel()
                arrived = null
                pending = false
                offsetMonth = shown
                offset = 0f
            }
        }
    }

    /** Measures [offset] from [shown]'s page from now on, without moving anything. */
    private fun settleOn(shown: YearMonth) {
        offset = shift(shown)
        offsetMonth = shown
    }

    /**
     * Springs the page to [target] from the finger's [velocity] with `motion/spring/screen`. It never passes where it
     * lands (nor where it starts): a fast fling would otherwise carry the page past its place and show the canvas beside
     * it.
     */
    private suspend fun moveTo(target: Float, velocity: Float) {
        if (reducedMotion) {
            offset = target
            return
        }
        val low = minOf(offset, target)
        val high = maxOf(offset, target)
        animate(offset, target, velocity, Motion.Spring.Screen.spec(OFFSET_THRESHOLD)) { value, _ -> offset = value.coerceIn(low, high) }
    }
}

/**
 * A fling faster than this goes to the month it is flung towards (Compose's HorizontalPager uses the same speed).
 * Not a design token: the build's default, in `build/keep/v0.3.3/questions.md`.
 */
private val CommitSpeed = 400.dp

/** How many months on either side of the one shown keep their page ([MonthPages]). */
private const val PAGES_KEPT_AROUND = 2L

/** Let go slower, the page goes to the month it shows more than this fraction of. */
private const val COMMIT_FRACTION = 0.5f

/** How long a swipe's page waits for its month to be shown before springing back. */
private const val LANDING_TIMEOUT_MILLIS = 1_000L

/** The page's offset stops within half a pixel. */
private const val OFFSET_THRESHOLD = 0.5f
