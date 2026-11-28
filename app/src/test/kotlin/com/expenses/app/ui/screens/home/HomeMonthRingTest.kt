package com.expenses.app.ui.screens.home

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The month ring on Home's spent card (v0.3.3 91 to 93; suggestion 9). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp")
class HomeMonthRingTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    private fun show(state: HomeUiState) {
        compose.setContent { AppTheme(dark = false) { HomeScreen(state = state, onEvent = { events += it }) } }
    }

    @Test fun theRingIsOneButtonThatOpensStatistics() {
        show(HomeSamples.monthRing)

        compose.onNodeWithContentDescription("Statistics for your month")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertWidthIsEqualTo(64.dp)
            .assertHeightIsEqualTo(64.dp)
            .performClick()
        compose.waitForIdle()

        // The ring opens Statistics only, not Month view under it.
        assertEquals(listOf<HomeEvent>(HomeEvent.StatisticsClicked), events)
    }

    @Test fun theCardAroundTheRingStillOpensTheMonth() {
        show(HomeSamples.monthRing)

        compose.onNodeWithText("₹18,240").performClick()
        compose.waitForIdle()

        assertEquals(listOf<HomeEvent>(HomeEvent.SpentClicked), events)
    }

    @Test fun onTheFamilySideItIsReadAsTheFamilyMonth() {
        show(HomeSamples.familyMonthRing)

        compose.onNodeWithContentDescription("Statistics for the family month").performClick()
        compose.waitForIdle()

        assertEquals(0, compose.onAllNodesWithContentDescription("Statistics for your month").fetchSemanticsNodes().size)
        assertEquals(listOf<HomeEvent>(HomeEvent.StatisticsClicked), events)
    }

    @Test fun nothingSpentNoRing() {
        show(HomeSamples.startFresh)

        compose.onNodeWithText("₹0").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithContentDescription("Statistics for your month").fetchSemanticsNodes().size)
    }
}
