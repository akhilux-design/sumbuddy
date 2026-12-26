package com.expenses.app.ui.screens.you

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Quick add on You (design/spec/README.md B 34 to B 39; spec b7): MORE's row, and the sheet it opens with the offer, "Tile
 * added", the steps for Android 12 and older, and the steps with "Try again" after Android said no.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class QuickAddSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<YouEvent>()
    private var state by mutableStateOf(YouSamples.quickAddRow)

    private fun show(shown: YouUiState) {
        state = shown
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) {
                MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
                    YouScreen(state = state, contentPadding = padding, onEvent = { events += it })
                }
            }
        }
    }

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun shows(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }

    private fun hides(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist() }

    /** B 34 and B 39: the row's second line says whether the tile is there; a tap opens the sheet. */
    @Test fun theRowOpensTheSheet() {
        show(YouSamples.quickAddRow)
        shows("Add an expense from Quick Settings")

        // A row lower down first: scrolled to alone, the row would lie under the bar, whose Add takes the tap.
        compose.onNodeWithText("Import from Splitwise").performScrollTo()
        compose.onNodeWithText("Quick add").assertIsDisplayed().performClick()
        assertEquals(listOf<YouEvent>(YouEvent.OpenQuickAdd), events)

        state = YouSamples.quickAddRowTileAdded
        shows("Tile added to Quick Settings")
        hides("Add an expense from Quick Settings")
    }

    /** B 35: the two ways in, "Add tile to Quick Settings" and Close. */
    @Test fun theOfferAsksAndroidOrCloses() {
        show(YouSamples.quickAddSheet)
        shows(
            "Add an expense in two taps, without opening SumBuddy first.",
            "Quick Settings tile",
            "Swipe down from the top and tap Add expense.",
            "From the app icon",
            "Touch and hold the SumBuddy icon, then tap Add expense.",
        )
        hides("TO ADD THE TILE", "Done", "Try again", "Tile added")

        button("Add tile to Quick Settings").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf<YouEvent>(YouEvent.AddQuickTile), events)

        events.clear()
        button("Close").performScrollTo().performClick()
        assertEquals(listOf<YouEvent>(YouEvent.CloseQuickAdd), events)
    }

    /** B 36: "Tile added" with the tick, and Done only. */
    @Test fun tileAddedHasDoneOnly() {
        show(YouSamples.quickAddTileAdded)
        shows("Tile added", "Swipe down from the top and tap Add expense.")
        hides("Quick Settings tile", "Add tile to Quick Settings", "Close", "TO ADD THE TILE")

        button("Done").performScrollTo().performClick()
        assertEquals(listOf<YouEvent>(YouEvent.CloseQuickAdd), events)
    }

    /** B 37: Android 12 or older: TO ADD THE TILE, its three steps, and Done. */
    @Test fun withoutTheDialogTheStepsShow() {
        show(YouSamples.quickAddSteps)
        shows(
            "TO ADD THE TILE",
            "Swipe down twice from the top", "All your tiles open.",
            "Tap the pencil", "On some phones, under the three dots.",
            "Drag Add expense into your tiles", "Then tap Done or go back.",
        )
        hides("Android did not add the tile. You can add it yourself:", "Add tile to Quick Settings", "Try again")

        button("Done").performScrollTo().performClick()
        assertEquals(listOf<YouEvent>(YouEvent.CloseQuickAdd), events)
    }

    /** B 38: Android did not add it: the line above the steps, "Try again" (asks once more) and Close. */
    @Test fun afterANoTheStepsAndTryAgainShow() {
        show(YouSamples.quickAddNotAdded)
        shows("Android did not add the tile. You can add it yourself:", "TO ADD THE TILE", "Drag Add expense into your tiles")
        hides("Done", "Add tile to Quick Settings")

        button("Try again").performScrollTo().performClick()
        assertEquals(listOf<YouEvent>(YouEvent.AddQuickTile), events)
    }

    /** Back closes the sheet; screen readers see only the sheet while it is open. */
    @Test fun backClosesTheSheet() {
        show(YouSamples.quickAddSheet)
        compose.onNodeWithContentDescription("Groups").assertDoesNotExist()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(listOf<YouEvent>(YouEvent.CloseQuickAdd), events)
    }
}
