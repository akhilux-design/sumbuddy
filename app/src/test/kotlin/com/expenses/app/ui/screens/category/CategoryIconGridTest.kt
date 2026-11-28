package com.expenses.app.ui.screens.category

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.expenses.app.data.category.CustomCategoryIcons
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Suggestion 10: four more icons end the New category grid (v0.3.3 94) and show on Categories (95). */
@RunWith(RobolectricTestRunner::class)
class CategoryIconGridTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<CategoryFormEvent>()

    @Test fun theGridEndsWithTheFourNewIconsAndThePawIsChosenForPets() {
        compose.setContent {
            AppTheme(dark = true) {
                CategoryFormScreen(state = CategorySamples.newCategoryMoreIcons, onEvent = { events += it })
            }
        }
        compose.onAllNodes(isSelectable()).assertCountEquals(CustomCategoryIcons.all.size)
        compose.onNodeWithContentDescription("Paw").performScrollTo().assertIsSelected()
        listOf("Gift", "Fuel pump", "Graduation cap", "Heart").forEach {
            compose.onNodeWithContentDescription(it).performScrollTo().assertIsNotSelected()
        }

        compose.onNodeWithContentDescription("Fuel pump").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Graduation cap").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Gift").performScrollTo().performClick()

        assertEquals(
            listOf(
                CategoryFormEvent.IconChosen("fuel"),
                CategoryFormEvent.IconChosen("school"),
                CategoryFormEvent.IconChosen("gift"),
            ),
            events,
        )
    }

    @Test fun eachIconHasOneTileNamedForScreenReaders() {
        compose.setContent {
            AppTheme(dark = false) { CategoryFormScreen(state = CategorySamples.newCategoryMoreIcons, onEvent = {}) }
        }
        listOf("Paw", "Gift", "Fuel pump", "Graduation cap").forEach {
            compose.onAllNodesWithContentDescription(it).assertCountEquals(1)
        }
    }

    @Test fun categoriesListsTheOwnOnesWithTheNewIcons() {
        compose.setContent {
            AppTheme(dark = true) { CategoriesScreen(state = CategorySamples.categoriesNewIcons, onEvent = {}) }
        }
        compose.onNodeWithText("Pets", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("12 expenses", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("School fees", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("3 expenses", useUnmergedTree = true).assertExists()
    }
}
