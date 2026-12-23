package com.expenses.app.ui.screens.month

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityDate
import com.expenses.app.ui.screens.activity.ActivityDay
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.family.FamilyMonthEvent
import com.expenses.app.ui.screens.family.FamilyMonthScreen
import com.expenses.app.ui.screens.family.FamilySamples
import com.expenses.app.ui.theme.AppTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Swipe between months (v0.3.3 suggestion 6, 83-month-view-swiping-to-the-month-before; flow lane 01): the page under
 * the top bar follows the finger with the month before coming in, a swipe changes the month as Previous and Next do,
 * and it never goes past a flat ring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class MonthSwipeTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(MonthSamples.default)
    private var beside by mutableStateOf(MonthsBeside(before = MonthSamples.earlier))
    private val events = mutableListOf<MonthEvent>()

    /** Month view between October and November, moving as the ViewModel does. */
    private fun show(direction: LayoutDirection = LayoutDirection.Ltr, reducedMotion: Boolean = false) {
        compose.setContent {
            AppTheme(dark = true, reducedMotion = reducedMotion) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    MonthScreen(state = state, beside = beside, onEvent = ::onEvent)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun onEvent(event: MonthEvent) {
        events += event
        when {
            event == MonthEvent.PreviousMonth && state == MonthSamples.default -> {
                state = MonthSamples.earlier
                beside = MonthsBeside(after = MonthSamples.default)
            }
            event == MonthEvent.NextMonth && state == MonthSamples.earlier -> {
                state = MonthSamples.default
                beside = MonthsBeside(before = MonthSamples.earlier)
            }
        }
    }

    private fun dp(value: Dp): Float = with(compose.density) { value.toPx() }

    /** The left edges of the "SPENT" labels on screen, from left to right: one per month card drawn. */
    private fun spentLefts(): List<Float> = compose.onAllNodesWithText("SPENT", useUnmergedTree = true).fetchSemanticsNodes()
        .map { with(compose.density) { it.positionInRoot.x.toDp().value } }
        .sorted()

    private fun shownCount(text: String): Int = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    /** Puts a finger on the page and moves it [by] sideways, without letting go (83 draws the page 112 to the right). */
    private fun hold(by: Dp) {
        compose.onRoot().performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(viewConfiguration.touchSlop * if (by > 0.dp) 1 else -1, 0f), delayMillis = 50)
            moveBy(Offset(dp(by), 0f), delayMillis = 300)
        }
        compose.waitForIdle()
    }

    private fun letGo() {
        compose.onRoot().performTouchInput {
            moveBy(Offset.Zero, delayMillis = 300) // still: no fling speed
            up()
        }
        compose.waitForIdle()
    }

    @Test fun thePageFollowsTheFingerWithTheMonthBeforeComingIn83() {
        show()
        val rest = spentLefts().single()
        hold(by = 112.dp)
        // November moves with the finger; October comes in one page width to its left, as 83 draws it.
        val (october, november) = spentLefts()
        assertEquals(rest + 112f, november, 1f)
        assertEquals(november - 360f, october, 1f)
        assertEquals(1, shownCount("October 2026"))
        // The month coming in is hidden from screen readers.
        val coming = compose.onNodeWithText("October 2026", useUnmergedTree = true).fetchSemanticsNode()
        var node = coming.parent
        var hidden = false
        while (node != null && !hidden) {
            hidden = node.config.contains(SemanticsProperties.HideFromAccessibility)
            node = node.parent
        }
        assertTrue("the month coming in is read by screen readers", hidden)
        // Let go short of half the page and slowly: it springs back, the month stays.
        letGo()
        assertEquals(emptyList<MonthEvent>(), events)
        assertEquals(listOf(rest), spentLefts())
        assertEquals(0, shownCount("October 2026"))
    }

    /** Another currency was just opened and the month before is still the old one's (1.0.0 part G): it comes in empty. */
    @Test fun aMonthOfAnotherCurrencyNeverComesInBesideThisOne() {
        beside = MonthsBeside(before = MonthSamples.earlier.copy(currency = "USD"))
        show()
        hold(by = 112.dp)
        assertEquals(1, spentLefts().size)
        assertEquals(0, shownCount("October 2026"))
        // Read in the same one, it is there under the finger.
        beside = MonthsBeside(before = MonthSamples.earlier)
        compose.waitForIdle()
        assertEquals(1, shownCount("October 2026"))
    }

    /** The same for the month after. */
    @Test fun aMonthAfterOfAnotherCurrencyNeverComesInBesideThisOne() {
        state = MonthSamples.earlier
        beside = MonthsBeside(after = MonthSamples.default.copy(currency = "USD"))
        show()
        hold(by = (-112).dp)
        assertEquals(1, spentLefts().size)
        assertEquals(0, shownCount("November 2026"))
        beside = MonthsBeside(after = MonthSamples.default)
        compose.waitForIdle()
        assertEquals(1, shownCount("November 2026"))
    }

    /**
     * October, then November looked at in rupees, and dollars opened: until October is read in dollars it comes in empty,
     * though the page still has the rupee October it showed before this month.
     */
    @Test fun theMonthLookedAtBeforeNeverComesInInTheCurrencyBefore() {
        state = MonthSamples.earlier
        beside = MonthsBeside()
        show()
        state = MonthSamples.default
        compose.waitForIdle()
        state = MonthSamples.default.copy(currency = "USD")
        compose.waitForIdle()
        hold(by = 112.dp)
        assertEquals(1, spentLefts().size)
        assertEquals(0, shownCount("October 2026"))
        beside = MonthsBeside(before = MonthSamples.earlier.copy(currency = "USD"))
        compose.waitForIdle()
        assertEquals(1, shownCount("October 2026"))
    }

    @Test fun aSwipeToTheRightShowsTheMonthBeforeAsPreviousDoes() {
        show()
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
        // October is in place of November; nothing of November is left.
        assertEquals(0, shownCount("November 2026"))
        assertEquals(1, shownCount("October 2026"))
        // And back with a swipe to the left.
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth, MonthEvent.NextMonth), events)
        assertEquals(1, shownCount("November 2026"))
        assertEquals(0, shownCount("October 2026"))
    }

    @Test fun aLandedPageRestsWhereTheMonthRests() {
        show()
        val rest = spentLefts().single()
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(listOf(rest), spentLefts())
    }

    @Test fun aQuickFlickShorterThanHalfThePageStillChangesTheMonth() {
        show()
        // 60 dp in 60 ms: 1,000 dp/s.
        compose.onRoot().performTouchInput {
            swipe(start = center, end = center + Offset(viewConfiguration.touchSlop + dp(60.dp), 0f), durationMillis = 60)
        }
        compose.waitForIdle()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
    }

    @Test fun aSlowDragPastHalfThePageChangesTheMonth() {
        show()
        hold(by = 200.dp)
        letGo()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
        assertEquals(1, shownCount("October 2026"))
    }

    @Test fun theSwipeStopsAtTheNewestMonthWhereNextIsAFlatRing() {
        show()
        val rest = spentLefts()
        hold(by = (-150).dp)
        // The page does not move towards the ring.
        assertEquals(rest, spentLefts())
        letGo()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(emptyList<MonthEvent>(), events)
        assertEquals(1, shownCount("November 2026"))
    }

    @Test fun theSwipeStopsAtTheFirstMonthWherePreviousIsAFlatRing() {
        state = MonthSamples.first
        beside = MonthsBeside()
        show()
        val rest = spentLefts()
        hold(by = 150.dp)
        assertEquals(rest, spentLefts())
        letGo()
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(emptyList<MonthEvent>(), events)
    }

    @Test fun inRightToLeftTheMonthBeforeComesFromTheRight() {
        show(direction = LayoutDirection.Rtl)
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()
        // Towards the start (the right) is the month after: none from the newest month.
        assertEquals(emptyList<MonthEvent>(), events)
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
        assertEquals(1, shownCount("October 2026"))
    }

    @Test fun withRemoveAnimationsTheFingerStillMovesThePage() {
        show(reducedMotion = true)
        val rest = spentLefts().single()
        hold(by = 112.dp)
        assertEquals(rest + 112f, spentLefts().last(), 1f)
        letGo()
        assertEquals(listOf(rest), spentLefts())
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
        assertEquals(listOf(rest), spentLefts())
        assertEquals(1, shownCount("October 2026"))
    }

    @Test fun thePageComingInDoesNothingWhenTapped() {
        show()
        hold(by = 112.dp)
        // Two Previous buttons on screen: October's (coming in, on the left) and November's.
        val previous = compose.onAllNodesWithContentDescription("Previous month", useUnmergedTree = true)
        val nodes = previous.fetchSemanticsNodes()
        assertEquals(2, nodes.size)
        val october = nodes.indexOf(nodes.minBy { it.boundsInRoot.left })
        previous[october].performSemanticsAction(SemanticsActions.OnClick)
        letGo()
        assertEquals(emptyList<MonthEvent>(), events)
    }

    @Test fun previousAndNextStillWorkAfterASwipe() {
        show()
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Next month").performClick()
        compose.waitForIdle()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth, MonthEvent.NextMonth), events)
        assertEquals(1, shownCount("November 2026"))
        compose.onAllNodesWithText("October 2026", useUnmergedTree = true).assertCountEquals(0)
    }

    /**
     * On the phone the ViewModel shows the new month only after a database read, often after the page has landed. The
     * page stays put meanwhile, and once the month is shown the next swipe works.
     */
    @Test fun aMonthShownAfterThePageLandedLeavesTheNextSwipeWorking() {
        compose.setContent {
            AppTheme(dark = true, reducedMotion = false) {
                MonthScreen(state = state, beside = beside, onEvent = { events += it })
            }
        }
        compose.waitForIdle()
        val rest = spentLefts().single()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { swipeRight() }
        // The spring lands well within 600 ms; October, read ahead, is where November rested, November just off screen.
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
        assertEquals(listOf(rest, rest + 360f), spentLefts())
        // The read ends: October is shown.
        state = MonthSamples.earlier
        beside = MonthsBeside(after = MonthSamples.default)
        compose.mainClock.advanceTimeBy(100)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, shownCount("October 2026"))
        assertEquals(listOf(rest), spentLefts())
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth, MonthEvent.NextMonth), events)
    }

    /**
     * The month is shown in the middle of the page's spring: frame by frame the two pages stay one width apart and
     * October moves only towards its place, with no jump when November's page becomes the one beside it.
     */
    @Test fun thePageMovesOnSmoothlyWhenTheMonthIsShownMidSpring() {
        compose.setContent {
            AppTheme(dark = true, reducedMotion = false) {
                MonthScreen(state = state, beside = beside, onEvent = { events += it })
            }
        }
        compose.waitForIdle()
        val rest = spentLefts().single()
        compose.mainClock.autoAdvance = false
        // A flick of 120 dp: the spring carries October the other 240 dp.
        compose.onRoot().performTouchInput {
            swipe(start = center, end = center + Offset(viewConfiguration.touchSlop + dp(120.dp), 0f), durationMillis = 80)
        }
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
        var october = spentLefts().first()
        assertTrue("October is already in place: $october", october < rest - 150f)
        var moved = 0
        repeat(40) { frame ->
            if (frame == 4) {
                state = MonthSamples.earlier
                beside = MonthsBeside(after = MonthSamples.default)
            }
            compose.mainClock.advanceTimeByFrame()
            val lefts = spentLefts()
            if (lefts.size == 2) assertEquals("frame $frame: $lefts", 360f, lefts[1] - lefts[0], 1f)
            val now = lefts.first()
            assertTrue("frame $frame: October went back from $october to $now", now >= october - 1f)
            assertTrue("frame $frame: October jumped from $october to $now", now - october < 80f)
            assertTrue("frame $frame: October passed its place: $now", now <= rest + 1f)
            if (now > october + 1f) moved++
            october = now
        }
        // It moved over several frames, before and after November's page became the one beside it.
        assertTrue("moved in $moved frames", moved >= 6)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(listOf(rest), spentLefts())
        assertEquals(1, shownCount("October 2026"))
    }

    /**
     * A page scrolled down to its days slides out as it was: the month is shown just after the finger lifts, and from
     * then on November, beside October, still shows the rows it showed under the finger, never its month card.
     */
    @Test fun thePageLeavingKeepsItsScrollWhileItSlidesOut() {
        val november = MonthSamples.default.copy(
            days = (1..12).map { day ->
                val row = ActivityItem(
                    id = ActivityItemId.Expense(100L + day),
                    title = "Shop $day",
                    icon = AppIcon.Cart,
                    amountPaise = 10_000L * day,
                    detail = ActivityItemDetail.Personal(category = Category.GROCERIES, paidWith = PaidWithLabel.Method(PaidWith.UPI)),
                )
                ActivityDay(ActivityDate.Earlier(LocalDate.of(2026, 11, day), showYear = false), listOf(row))
            },
        )
        state = november
        compose.setContent {
            AppTheme(dark = true, reducedMotion = false) {
                MonthScreen(state = state, beside = beside, onEvent = { events += it })
            }
        }
        compose.waitForIdle()
        // Down to the days: November's card is off the top.
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(14)
        compose.waitForIdle()
        assertEquals(0, shownCount("November 2026"))
        val rows = compose.onAllNodes(hasText("Shop ", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        val top = rows.minBy { it.positionInRoot.y }
        val name = top.config[SemanticsProperties.Text].first().text
        val y = top.positionInRoot.y
        // Past half the page and let go still: the page springs on from there.
        hold(by = 190.dp)
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput {
            moveBy(Offset.Zero, delayMillis = 300)
            up()
        }
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
        var besideFrames = 0
        repeat(30) { frame ->
            if (frame == 2) {
                state = MonthSamples.earlier
                beside = MonthsBeside(after = november)
            }
            compose.mainClock.advanceTimeByFrame()
            assertEquals("frame $frame: November's card came back", 0, shownCount("November 2026"))
            val row = compose.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
            if (row != null && row.positionInRoot.x < dp(360.dp)) {
                assertEquals("frame $frame: $name moved up or down", y, row.positionInRoot.y, 1f)
                if (frame > 2) besideFrames++
            }
        }
        // November was on screen beside October for several frames after October was shown.
        assertTrue("beside in $besideFrames frames", besideFrames >= 3)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, shownCount("October 2026"))
    }

    @Test fun aSwipeIsSentEvenIfTheScreenGoesWhileThePageSettles() {
        var shownScreen by mutableStateOf(true)
        compose.setContent {
            AppTheme(dark = true, reducedMotion = false) {
                if (shownScreen) MonthScreen(state = state, beside = beside, onEvent = { events += it })
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { swipeRight() }
        compose.mainClock.advanceTimeBy(32)
        shownScreen = false
        compose.mainClock.advanceTimeBy(1_000)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
    }

    @Test fun familyMonthSwipesTheSameWay() {
        val family = mutableListOf<FamilyMonthEvent>()
        var shown by mutableStateOf(FamilySamples.month)
        compose.setContent {
            AppTheme(dark = true, reducedMotion = false) {
                FamilyMonthScreen(
                    state = shown,
                    beside = MonthsBeside(before = FamilySamples.monthEarlier),
                    onEvent = { event ->
                        family += event
                        if (event == FamilyMonthEvent.PreviousMonth) shown = FamilySamples.monthEarlier
                    },
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(emptyList<FamilyMonthEvent>(), family)
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(listOf<FamilyMonthEvent>(FamilyMonthEvent.PreviousMonth), family)
        assertEquals(1, shownCount("October 2026"))
        assertEquals(0, shownCount("November 2026"))
    }

    @Test fun whereALetGoPageSettles() {
        val width = 1080f
        val fast = 1200f
        // Slow: the side it shows more than half of.
        assertEquals(0, monthSwipeTarget(offset = 300f, velocity = 0f, width = width, commitSpeed = fast))
        assertEquals(1, monthSwipeTarget(offset = 600f, velocity = 0f, width = width, commitSpeed = fast))
        assertEquals(-1, monthSwipeTarget(offset = -600f, velocity = 0f, width = width, commitSpeed = fast))
        // Flung: the way it is flung, if the page was moved that way.
        assertEquals(1, monthSwipeTarget(offset = 100f, velocity = 2000f, width = width, commitSpeed = fast))
        assertEquals(-1, monthSwipeTarget(offset = -100f, velocity = -2000f, width = width, commitSpeed = fast))
        assertEquals(0, monthSwipeTarget(offset = 700f, velocity = -2000f, width = width, commitSpeed = fast))
        assertEquals(0, monthSwipeTarget(offset = -700f, velocity = 2000f, width = width, commitSpeed = fast))
        // Not measured yet: nowhere.
        assertEquals(0, monthSwipeTarget(offset = 100f, velocity = 2000f, width = 0f, commitSpeed = fast))
    }
}
