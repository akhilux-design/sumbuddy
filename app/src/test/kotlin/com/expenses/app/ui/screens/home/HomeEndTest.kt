package com.expenses.app.ui.screens.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Home without a button of its own to add an expense (1.0.0 part J; build/keep/v1.0.0/spec-J.md R42, R43): no floating
 * button on any Home and none of the adds it once replaced, no LATEST label with nothing under it, the last row 8 above
 * the bottom bar as on the other tabs, and the greeting first for screen readers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class HomeEndTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(HomeSamples.f150PaymentWaiting)
    private lateinit var list: LazyListState

    /** [shown] at [fontScale], over a bottom bar [BAR] high. */
    private fun show(shown: HomeUiState, fontScale: Float = 1f) {
        state = shown
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(dark = false, reducedMotion = true) {
                    list = rememberLazyListState()
                    HomeScreen(state = state, contentPadding = PaddingValues(bottom = BAR.dp), listState = list)
                }
            }
        }
    }

    private fun scrollToTheEnd() {
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(compose.runOnIdle { list.layoutInfo.totalItemsCount - 1 })
        compose.waitForIdle()
    }

    /** Where the row that shows or says [row] ends, above the bottom of the screen. */
    private fun spaceUnder(row: String): Float {
        val bounds = compose.onNode(hasClickAction() and (hasText(row, substring = true) or hasContentDescription(row, substring = true)))
            .getUnclippedBoundsInRoot()
        return (compose.onRoot().getUnclippedBoundsInRoot().bottom - bounds.bottom).value
    }

    @Test fun noHomeHasAButtonToAddAnExpense() {
        show(HomeSamples.f150PaymentWaiting)
        val homes = listOf(
            HomeSamples.f150PaymentWaiting, HomeSamples.default, HomeSamples.f151ManualMode, HomeSamples.startFresh, HomeSamples.offline,
            HomeSamples.cardBills, HomeSamples.ignored, HomeSamples.whatsNew, HomeSamples.familyNoFamily, HomeSamples.familyMonth,
            HomeSamples.familyNothingYet, HomeSamples.familyLoading, HomeIncomeSamples.asks,
        )
        for (home in homes) {
            state = home
            compose.waitForIdle()
            for (index in 0 until compose.runOnIdle { list.layoutInfo.totalItemsCount }) {
                compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index)
                compose.onAllNodesWithText("Add expense", substring = true, useUnmergedTree = true).assertCountIs(0)
                compose.onAllNodesWithText("+ Add", useUnmergedTree = true).assertCountIs(0)
                compose.onAllNodesWithContentDescription("Add expense", substring = true, useUnmergedTree = true).assertCountIs(0)
            }
        }
    }

    /**
     * W3 deep review: LATEST shows only with rows under it, as in manual mode: not on the Family side with no family and
     * nothing marked Family yet, nor on the Me side with only a payment waiting.
     */
    @Test fun noLatestLabelWithNothingUnderIt() {
        val familySide = HomeSamples.familyNoFamily
        show(familySide.copy(content = (familySide.content as HomeContent.Tracking).copy(latest = emptyList())))
        compose.onAllNodesWithText("LATEST", ignoreCase = true).assertCountIs(0)

        val waitingOnly = HomeSamples.f150PaymentWaiting
        state = waitingOnly.copy(content = (waitingOnly.content as HomeContent.Tracking).copy(latest = emptyList()))
        compose.waitForIdle()
        compose.onAllNodesWithText("LATEST", ignoreCase = true).assertCountIs(0)

        state = waitingOnly
        compose.waitForIdle()
        scrollToTheEnd()
        compose.onAllNodesWithText("LATEST", ignoreCase = true).assertCountIs(1)
    }

    @Test fun scrolledToTheEndTheLastRowIsEightAboveTheBar() {
        show(HomeSamples.f152ThreeLatest)
        scrollToTheEnd()
        assertEquals(BAR + 8f, spaceUnder("Blinkit"), TOLERANCE)
    }

    @Test fun scrolledToTheEndTheLastRowIsEightAboveTheBarOnTheFamilyMonth() {
        show(HomeSamples.familyMonth)
        scrollToTheEnd()
        assertEquals(BAR + 8f, spaceUnder("Swiggy"), TOLERANCE)
    }

    @Test fun theEndHoldsWhenHomeComesBack() = assertTheEndHoldsWhenHomeComesBack(fontScale = 1f)

    @Test fun theEndHoldsWhenHomeComesBackAtTheLargestText() = assertTheEndHoldsWhenHomeComesBack(fontScale = 2f)

    /**
     * Scrolled to the end, then Home comes back from saved state: from a pushed screen, another tab, a new font size or
     * theme, or after Android stopped the app. The last row is where it was.
     */
    private fun assertTheEndHoldsWhenHomeComesBack(fontScale: Float) {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(dark = false, reducedMotion = true) {
                    HomeScreen(state = HomeSamples.f152ThreeLatest, contentPadding = PaddingValues(bottom = BAR.dp))
                }
            }
        }
        // Far past the end: the list stops at its end.
        compose.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, FAR) }
        compose.waitForIdle()
        assertEquals(BAR + 8f, spaceUnder("Blinkit"), TOLERANCE)

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertEquals("the row stays where it was", BAR + 8f, spaceUnder("Blinkit"), TOLERANCE)
    }

    /** Nothing is read before the page's own first line. */
    @Test fun screenReadersStartWithTheGreeting() {
        show(HomeSamples.f150PaymentWaiting)
        assertEquals("Hey Arjun", firstWords(compose.onRoot().fetchSemanticsNode()))
    }

    /** The words of the first node with any, in the order Compose gives them to screen readers. */
    private fun firstWords(node: SemanticsNode): String? {
        val words = node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            ?: node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        if (words != null) return words
        return node.children.sortedBy { it.config.getOrNull(SemanticsProperties.TraversalIndex) ?: 0f }.firstNotNullOfOrNull(::firstWords)
    }

    private fun SemanticsNodeInteractionCollection.assertCountIs(count: Int) = assertEquals(count, fetchSemanticsNodes().size)

    private companion object {
        const val BAR = 100
        const val TOLERANCE = 0.5f

        /** A scroll far longer than any Home, in pixels. */
        const val FAR = 100_000f
    }
}
