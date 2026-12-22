package com.expenses.app.ui.screens.lend

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeEvent
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.you.YouEvent
import com.expenses.app.ui.screens.you.YouScreen
import com.expenses.app.ui.screens.you.YouUiState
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
 * 1.0.0 part E3, step S13b (build/keep/v1.0.0/spec-E.md b12; design/spec/v1.0.0 E 146 to E 148): Home's LENT AND
 * BORROWED card and the GROUPS label, and You's "Lent and borrowed", on the samples the previews show, on a tall screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class LentAndBorrowedHomeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
    }

    private fun home(state: HomeUiState, events: MutableList<HomeEvent> = mutableListOf()) = show {
        MainScaffold(active = MainTab.Home, onSelect = {}) { padding -> HomeScreen(state = state, contentPadding = padding, onEvent = { events += it }) }
    }

    private fun you(state: YouUiState, events: MutableList<YouEvent> = mutableListOf()) = show {
        MainScaffold(active = MainTab.You, onSelect = {}) { padding -> YouScreen(state = state, contentPadding = padding, onEvent = { events += it }) }
    }

    /** GROUPS, the heading read "Groups" (not the bottom bar's Groups tab). */
    private val groupsHeading = isHeading() and hasContentDescription("Groups")

    @Test fun groupsSitsAboveTheGroupTilesAsAHeading() {
        home(LendSamples.homeE146)
        compose.onAllNodes(groupsHeading).assertCountEquals(1)
        val label = compose.onNode(groupsHeading).getUnclippedBoundsInRoot()
        val tile = compose.onAllNodesWithText("OWED TO YOU", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        assertTrue("GROUPS is above OWED TO YOU", label.bottom <= tile.top)
    }

    @Test fun groupsGoesWithTheTilesOnEveryHome() {
        // The main design's Home, with its tiles and a payment waiting: GROUPS too.
        home(HomeSamples.default)
        compose.onAllNodes(groupsHeading).assertCountEquals(1)
    }

    @Test fun noTilesNoGroups() {
        home(LendSamples.homeE147)
        compose.onAllNodes(groupsHeading).assertCountEquals(0)
        compose.onAllNodesWithText("GROUPS").assertCountEquals(0)
    }

    @Test fun bothRowsShowApartAndEachOpensItsSide() {
        val events = mutableListOf<HomeEvent>()
        home(LendSamples.homeE146, events)
        compose.onNode(isHeading() and hasContentDescription("Lent and borrowed")).assertExists()
        compose.onNodeWithText("LENT AND BORROWED").assertExists()
        // Each row is read as its two lines.
        compose.onNode(hasText("₹7,000 still to come back") and hasText("From 2 people")).assertExists()
        compose.onNode(hasText("₹4,000 still to give back") and hasText("To 2 people")).assertExists()

        compose.onNodeWithText("₹7,000 still to come back").performClick()
        compose.onNodeWithText("₹4,000 still to give back").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenLent(LoanDirection.LENT), HomeEvent.OpenLent(LoanDirection.BORROWED)), events)
    }

    @Test fun onlyBorrowedShowsTheSecondRowAloneAndOpensBorrowed() {
        val events = mutableListOf<HomeEvent>()
        home(LendSamples.homeE147, events)
        compose.onNode(hasText("₹3,000 still to give back") and hasText("To Sneha")).assertExists()
        compose.onAllNodesWithText("still to come back", substring = true).assertCountEquals(0)
        compose.onNodeWithText("₹3,000 still to give back").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenLent(LoanDirection.BORROWED)), events)
    }

    @Test fun youNamesBothSidesAndOpensLent() {
        val events = mutableListOf<YouEvent>()
        you(LendSamples.youE148, events)
        compose.onNodeWithText("₹7,000 to come back · ₹4,000 to give back").assertExists()
        compose.onAllNodesWithText("Lent to friends").assertCountEquals(0)
        compose.onNodeWithText("Lent and borrowed").performClick()
        assertEquals(listOf<YouEvent>(YouEvent.OpenLent(LoanDirection.LENT)), events)
    }

    @Test fun youWithOnlyBorrowedOutOpensBorrowed() {
        val events = mutableListOf<YouEvent>()
        you(LendSamples.youOnlyBorrowedOut, events)
        compose.onNodeWithText("₹4,000 still to give back").assertExists()
        compose.onNodeWithText("Lent and borrowed").performClick()
        assertEquals(listOf<YouEvent>(YouEvent.OpenLent(LoanDirection.BORROWED)), events)
    }

    @Test fun youSaysNothingStillOutOnceEverythingIsBack() {
        you(LendSamples.youNothingStillOut)
        compose.onNodeWithText("Nothing still out").assertExists()
    }

    @Test fun youSaysWhatTheRowIsForBeforeAnyLoan() {
        you(LendSamples.youNoLoanYet)
        compose.onNodeWithText("Money you lent or borrowed").assertExists()
    }
}
