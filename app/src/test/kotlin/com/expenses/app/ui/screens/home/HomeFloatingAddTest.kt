package com.expenses.app.ui.screens.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Home's floating "+ Add expense" (build/keep/v1.0.0/spec-F.md b1; design/spec/v1.0.0 F 150 to F 157): on every Home,
 * 12 above the bottom bar's dock at the right, one name for screen readers (the Family side's says where it counts),
 * first in reading order, and every Home list ends with room so its last row scrolls clear of it, also when Home comes
 * back from saved state at the end of its list. LATEST has no "+ Add" and manual mode no "Add expense" at the end of its
 * list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class HomeFloatingAddTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<HomeEvent>()
    private var state by mutableStateOf(HomeSamples.f150PaymentWaiting)
    private lateinit var list: LazyListState

    /** [shown] in the main scaffold with Home active, at [fontScale]. */
    private fun show(shown: HomeUiState, fontScale: Float = 1f) {
        state = shown
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(dark = false, reducedMotion = true) {
                    list = rememberLazyListState()
                    MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                        HomeScreen(state = state, contentPadding = padding, listState = list, onEvent = { events += it })
                    }
                }
            }
        }
    }

    private fun floatingAdd(name: String = ADD): SemanticsNodeInteraction = compose.onNodeWithContentDescription(name)

    private fun SemanticsNodeInteraction.bounds(): Rect {
        val box = getUnclippedBoundsInRoot()
        return Rect(box.left.value, box.top.value, box.right.value, box.bottom.value)
    }

    /** F 153: scrolled to the end of the list, the last row ends at least 12 above the button (the design: exactly 12). */
    private fun assertTheLastRowClearsTheButton(lastRow: String, name: String = ADD) {
        val last = compose.runOnIdle { list.layoutInfo.totalItemsCount - 1 }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(last)
        compose.waitForIdle()
        assertTheRowClearsTheButton(lastRow, name)
    }

    /** Where it is now, [row] ends at least 12 above the button; gives the row's bounds. */
    private fun assertTheRowClearsTheButton(row: String, name: String = ADD): Rect {
        val bounds = rowBounds(row)
        val button = floatingAdd(name).bounds()
        assertTrue(
            "the row ends at ${bounds.bottom}, the button starts at ${button.top}",
            bounds.bottom <= button.top - GAP.value + TOLERANCE,
        )
        return bounds
    }

    private fun rowBounds(row: String): Rect =
        compose.onNode(hasClickAction() and (hasText(row, substring = true) or hasContentDescription(row, substring = true))).bounds()

    /**
     * Home's own list position (the default, kept with the screen), scrolled to the end, then Home comes back from saved
     * state: back from a pushed screen, from another tab, a recreation for a new font size or theme, or after Android
     * stopped the app. The last row is where it was, 12 above the button (F 153), not under it.
     */
    private fun assertTheEndRoomHoldsWhenHomeComesBack(fontScale: Float) {
        state = HomeSamples.f152ThreeLatest
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(dark = false, reducedMotion = true) {
                    MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                        HomeScreen(state = state, contentPadding = padding, onEvent = { events += it })
                    }
                }
            }
        }
        // Far past the end: the list stops at its end.
        compose.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, FAR) }
        compose.waitForIdle()
        val before = assertTheRowClearsTheButton("Blinkit")
        assertEquals("F 153 draws exactly 12", floatingAdd().bounds().top - GAP.value, before.bottom, TOLERANCE)

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        val after = assertTheRowClearsTheButton("Blinkit")
        assertEquals("the row stays where it was", before.bottom, after.bottom, TOLERANCE)
    }

    /** F 150: at the right, 16 from the edge as every card, its bottom 12 above the bottom bar's dock. */
    @Test fun theButtonSitsTwelveAboveTheDockAtTheRight() {
        // No scaffold: a bottom of 100 stands for the bottom bar, whose dock starts 16 below its top.
        state = HomeSamples.f150PaymentWaiting
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                HomeScreen(state = state, contentPadding = PaddingValues(bottom = 100.dp), onEvent = { events += it })
            }
        }
        val root = compose.onRoot().bounds()
        val button = floatingAdd().assertIsDisplayed().bounds()
        assertEquals(root.right - 16f, button.right, TOLERANCE)
        assertEquals(root.bottom - (100f - 16f) - 12f, button.bottom, TOLERANCE)
        assertTrue("${button.height} tall", button.height >= MIN_TOUCH.value)
    }

    @Test fun everyHomeHasTheButton() {
        show(HomeSamples.f150PaymentWaiting)
        val homes = listOf(
            HomeSamples.default to ADD,
            HomeSamples.f151ManualMode to ADD,
            HomeSamples.startFresh to ADD,
            HomeSamples.offline to ADD,
            HomeSamples.cardBills to ADD,
            HomeSamples.ignored to ADD,
            HomeSamples.whatsNew to ADD,
            HomeSamples.familyNoFamily to ADD_FAMILY,
            HomeSamples.familyMonthRing to ADD_FAMILY,
            HomeSamples.familyNothingYet to ADD_FAMILY,
            HomeSamples.familyLoading to ADD_FAMILY,
        )
        for ((home, name) in homes) {
            state = home
            compose.waitForIdle()
            assertEquals(name, 1, compose.onAllNodesWithContentDescription(name).fetchSemanticsNodes().size)
        }
    }

    /** One name, read as a button; on the Family side it says where the expense counts. A tap asks to add one. */
    @Test fun oneClearNameAndATapAddsAnExpense() {
        show(HomeSamples.f150PaymentWaiting)
        val node = floatingAdd().assertIsDisplayed().fetchSemanticsNode()
        assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        assertEquals(listOf(ADD), node.config.getOrNull(SemanticsProperties.ContentDescription))
        // Its words are inside the one name, not read again.
        assertEquals(0, compose.onAllNodesWithText("+ Add expense").fetchSemanticsNodes().size)
        floatingAdd().performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.AddExpense), events)

        state = HomeSamples.familyNoFamily
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithContentDescription(ADD).fetchSemanticsNodes().size)
        floatingAdd(ADD_FAMILY).assertIsDisplayed().performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.AddExpense, HomeEvent.AddExpense), events)
    }

    /** Drawn last over the list, but read first: Home's main action before the cards. */
    @Test fun screenReadersReachItFirst() {
        show(HomeSamples.f150PaymentWaiting)
        val node = floatingAdd().fetchSemanticsNode()
        assertEquals(-1f, node.config.getOrNull(SemanticsProperties.TraversalIndex))
        var parent = node.parent
        while (parent != null && parent.config.getOrNull(SemanticsProperties.IsTraversalGroup) != true) parent = parent.parent
        assertTrue("its group holds the list too", parent != null && parent.children.size > 1)
    }

    /** F 150 and F 151: LATEST has no "+ Add", and manual mode's list does not end with "Add expense". */
    @Test fun theOldAddsAreGone() {
        show(HomeSamples.f150PaymentWaiting)
        compose.onAllNodesWithText("+ Add", useUnmergedTree = true).assertCountIs(0)
        compose.onAllNodesWithText("LATEST", ignoreCase = true).assertCountIs(1)

        state = HomeSamples.f151ManualMode
        compose.waitForIdle()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(compose.runOnIdle { list.layoutInfo.totalItemsCount - 1 })
        compose.onAllNodesWithText("Add expense", useUnmergedTree = true).assertCountIs(0)
        assertEquals(1, compose.onAllNodesWithContentDescription(ADD).fetchSemanticsNodes().size)
    }

    /**
     * W3 deep review: LATEST shows only with rows under it, as in manual mode: not on the Family side with no family and
     * nothing marked Family yet, nor on the Me side with only a payment waiting. The floating Add is still there.
     */
    @Test fun noLatestLabelWithNothingUnderIt() {
        val familySide = HomeSamples.familyNoFamily
        show(familySide.copy(content = (familySide.content as HomeContent.Tracking).copy(latest = emptyList())))
        compose.onAllNodesWithText("LATEST", ignoreCase = true).assertCountIs(0)
        floatingAdd(ADD_FAMILY).assertIsDisplayed()

        val waitingOnly = HomeSamples.f150PaymentWaiting
        state = waitingOnly.copy(content = (waitingOnly.content as HomeContent.Tracking).copy(latest = emptyList()))
        compose.waitForIdle()
        compose.onAllNodesWithText("LATEST", ignoreCase = true).assertCountIs(0)
        floatingAdd().assertIsDisplayed()

        state = waitingOnly
        compose.waitForIdle()
        compose.onAllNodesWithText("LATEST", ignoreCase = true).assertCountIs(1)
    }

    @Test fun theListEndsWithRoomOnTheMeSide() {
        show(HomeSamples.f152ThreeLatest)
        assertTheLastRowClearsTheButton("Blinkit")
    }

    @Test fun theListEndsWithRoomInManualMode() {
        show(HomeSamples.f151ManualMode)
        assertTheLastRowClearsTheButton("Dinner at Truffles")
    }

    @Test fun theListEndsWithRoomOnTheFamilyMonth() {
        show(HomeSamples.familyMonthRing)
        assertTheLastRowClearsTheButton("Swiggy", ADD_FAMILY)
    }

    /** Start fresh's last thing is its card, with "Add one by hand"; it clears the button too. */
    @Test fun startFreshEndsWithRoom() {
        show(HomeSamples.startFresh)
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(compose.runOnIdle { list.layoutInfo.totalItemsCount - 1 })
        val byHand = compose.onNode(hasText("Add one by hand") and hasClickAction()).bounds()
        assertTrue(byHand.bottom <= floatingAdd().bounds().top - GAP.value + TOLERANCE)
    }

    @Test fun theEndRoomHoldsWhenHomeComesBack() = assertTheEndRoomHoldsWhenHomeComesBack(fontScale = 1f)

    @Test fun theEndRoomHoldsWhenHomeComesBackAtTheLargestText() = assertTheEndRoomHoldsWhenHomeComesBack(fontScale = 2f)

    /** F 157: at the largest text the button grows (at most 328 wide), and the list still ends with room. */
    @Test fun atTheLargestTextTheButtonGrowsAndTheListStillEndsWithRoom() {
        show(HomeSamples.f152ThreeLatest, fontScale = 2f)
        val button = floatingAdd().bounds()
        assertTrue("${button.width} wide", button.width <= MAX_WIDTH.value + TOLERANCE)
        assertTrue("${button.height} tall", button.height >= MIN_TOUCH.value)
        assertTheLastRowClearsTheButton("Blinkit")
    }

    private fun SemanticsNodeInteractionCollection.assertCountIs(count: Int) =
        assertEquals(count, fetchSemanticsNodes().size)

    private companion object {
        const val ADD = "Add expense"
        const val ADD_FAMILY = "Add expense, counts in Family"
        const val TOLERANCE = 0.5f

        /** A scroll far longer than any Home, in pixels. */
        const val FAR = 100_000f
        val GAP: Dp = 12.dp
        val MIN_TOUCH: Dp = 48.dp

        /** F 157: the screen less its two 16 margins. */
        val MAX_WIDTH: Dp = 328.dp
    }
}
