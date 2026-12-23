package com.expenses.app.ui.screens.activity

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What Activity draws and says for income (1.0.0 part I4, S24; I 275 to I 278): the chip, the tile, nothing yet, search. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h1000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so where the chips end is known
class ActivityIncomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<ActivityEvent>()

    private fun show(state: ActivityUiState) {
        compose.setContent {
            CompositionLocalProvider(LocalOpenCurrency provides state.currency) {
                AppTheme(dark = true) { ActivityScreen(state = state, onEvent = { events += it }) }
            }
        }
    }

    private val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test fun addIsReadAsWhatItAdds() {
        show(ActivitySamples.default)
        val add = compose.onNodeWithContentDescription("Add expense or income")
        add.assert(button).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf<ActivityEvent>(ActivityEvent.AddClicked), events)
        // Read by that name alone, not "+ Add" too.
        compose.onAllNodesWithText("+ Add").assertCountEquals(0)
    }

    /** I 275: after Splits; the row runs on to the edge of the screen, and scrolls to the rest. */
    @Test fun theIncomeChipIsCutAtTheScreensEdgeAndCanBeReached() {
        show(ActivitySamples.default)
        val left = compose.onNodeWithText("All").getUnclippedBoundsInRoot().left
        assertEquals(16f, left.value, 1f)
        compose.onNodeWithText("Income").assertIsDisplayed().performClick()
        assertEquals(listOf<ActivityEvent>(ActivityEvent.FilterSelected(ActivityFilter.Income)), events)
        compose.onNodeWithText("Splits").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 300.dp.toPx()) }
        compose.onNodeWithText("Ignored").assertIsDisplayed()
        val right = compose.onNodeWithText("Ignored").getUnclippedBoundsInRoot().right
        assertEquals(344f, right.value, 1f)
    }

    /** I 276: one tile across the width, read without "plus", that opens Your month; no spending tile beside it. */
    @Test fun incomeOnHasOneTileOfTheMonthsIncome() {
        show(ActivitySamples.incomeOn)
        val tile = compose.onNodeWithContentDescription("Income in November, ₹87,000")
        assertEquals(328f, tile.getUnclippedBoundsInRoot().width.value, 1f)
        tile.assert(button).performClick()
        assertEquals(listOf<ActivityEvent>(ActivityEvent.MonthClicked), events)
        compose.onAllNodesWithText("SPENT IN NOV", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithText("FROM SPLITS", useUnmergedTree = true).assertCountEquals(0)
    }

    /** Under any other chip the month's tiles are as they were, with no income in them. */
    @Test fun otherChipsKeepTheSpendingTiles() {
        show(ActivitySamples.default.copy(incomePaise = 8_700_000))
        compose.onAllNodesWithText("SPENT IN NOV", useUnmergedTree = true).onFirst().assertExists()
        compose.onAllNodesWithText("FROM SPLITS", useUnmergedTree = true).onFirst().assertExists()
        compose.onAllNodesWithText("₹87,000", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun nothingYetOffersToAddIncome() {
        show(ActivitySamples.incomeNothingYet)
        compose.onNodeWithText("No income yet").assertIsDisplayed()
        compose.onNodeWithText("Salary, pocket money or any money you count as income shows here.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Income in November, ₹0").assertExists()
        compose.onNodeWithText("Add income").performClick()
        assertEquals(listOf<ActivityEvent>(ActivityEvent.AddIncomeClicked), events)
    }

    /** I 277: named by its currency, and its tile read by its name. */
    @Test fun nothingYetInDollarsNamesThem() {
        show(ActivitySamples.incomeNothingYet.copy(currency = "USD"))
        compose.onNodeWithText("No income in US dollars yet").assertIsDisplayed()
        compose.onNodeWithContentDescription("Income in November, 0 US dollars").assertExists()
    }

    /** I 278: "1 income payment matches · +₹85,000 in all", read "plus ₹85,000". */
    @Test fun theCountLineUnderIncomeHasAPlus() {
        show(ActivitySamples.incomeSearch)
        compose.onNodeWithText("1 income payment matches · +₹85,000 in all", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("1 income payment matches · plus ₹85,000 in all").assertExists()
        // The search has the tile's place.
        compose.onNodeWithContentDescription("Income in November, ₹87,000").assertDoesNotExist()
    }

    @Test fun moreMatchesAreCountedInThePlural() {
        val search = ActivitySamples.incomeSearch.search!!.copy(found = ActivityFound(count = 2, countedPaise = 8_700_000, income = true))
        show(ActivitySamples.incomeSearch.copy(search = search))
        compose.onNodeWithText("2 income payments match · +₹87,000 in all", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun aSearchThatFindsNothingUnderIncomeNamesTheChip() {
        val none = ActivitySearch("rent", ActivityFound(count = 0, countedPaise = 0, income = true))
        show(ActivitySamples.incomeNothingYet.copy(search = none))
        compose.onNodeWithText("Nothing in Income matches \"rent\". Try a payee, a note, a category or an amount.").assertExists()
        compose.onAllNodes(hasText("No income yet")).assertCountEquals(0)
    }
}
