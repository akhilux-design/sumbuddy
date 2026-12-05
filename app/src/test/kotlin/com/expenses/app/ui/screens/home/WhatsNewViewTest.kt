package com.expenses.app.ui.screens.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Updated to 0.3.3" with See on Home (v0.3.3 81) and the sheet "What's new in 0.3.3" over the whole scaffold (82). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class WhatsNewViewTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<HomeEvent>()
    private val tabs = mutableListOf<MainTab>()
    private var state by mutableStateOf(HomeSamples.whatsNew)

    private fun show(shown: HomeUiState) {
        state = shown
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                MainScaffold(active = MainTab.Home, onSelect = { tabs += it }) { padding ->
                    HomeScreen(state = state, contentPadding = padding, onEvent = { events += it })
                }
            }
        }
    }

    @Test fun theBarSaysWhichVersionAndSeeOpensTheSheet() {
        show(HomeSamples.whatsNew)

        compose.onNodeWithText("Updated to 0.3.3").assertIsDisplayed()
        compose.onNodeWithText("See what's new").assertIsDisplayed()
        compose.onNodeWithText("See").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.SeeWhatsNew), events)
        assertEquals(0, compose.onAllNodesWithText("What's new in 0.3.3").fetchSemanticsNodes().size)
    }

    @Test fun theBarIsRightAboveTheSpentCard() {
        show(HomeSamples.whatsNew)

        val bar = compose.onNodeWithText("Updated to 0.3.3").getUnclippedBoundsInRoot()
        val spent = compose.onNodeWithText("SPENT IN NOVEMBER", ignoreCase = true).getUnclippedBoundsInRoot()
        val greeting = compose.onNodeWithText("Hey Arjun").getUnclippedBoundsInRoot()
        assertTrue("bar under the greeting", bar.top > greeting.bottom)
        assertTrue("bar above the spent card", bar.bottom < spent.top)
    }

    @Test fun theSheetListsTheNotesAndGotItClosesIt() {
        show(HomeSamples.whatsNewSheet)

        compose.onNodeWithText("What's new in 0.3.3").assertIsDisplayed()
        listOf(
            "Statistics", "By category, people and time.",
            "Light or dark", "Switch with the round button on You.",
            "Card bills marked as paid", "By the payment, or with one tap.",
        ).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Got it").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.CloseWhatsNew), events)
    }

    /** design/spec/screens/02-everyday 162: the bar and the sheet name 0.4.0 and list money lent to friends first. */
    @Test fun theSheetOf040ListsTheLentNotes() {
        show(LendSamples.homeWhatsNew040)

        compose.onNodeWithText("What's new in 0.4.0").assertIsDisplayed()
        val lines = listOf(
            "Lent to a friend", "Mark a payment as lent. It stays out of your spending.",
            "Paid back", "When the money comes in, mark it as repaid.",
            "Who still owes you", "Your Lent list, on Home and under You.",
        )
        lines.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        val tops = lines.filterIndexed { i, _ -> i % 2 == 0 }.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals("the notes in C 79's order", tops.sorted(), tops)
        compose.onNodeWithText("Got it").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.CloseWhatsNew), events)

        state = LendSamples.homeWhatsNew040.copy(whatsNew = WhatsNewBar(WhatsNew040))
        compose.waitForIdle()
        compose.onNodeWithText("Updated to 0.4.0").assertIsDisplayed()
    }

    @Test fun backClosesTheSheet() {
        show(HomeSamples.whatsNewSheet)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(listOf<HomeEvent>(HomeEvent.CloseWhatsNew), events)
    }

    @Test fun theSheetCoversTheBottomNavigation() {
        show(HomeSamples.whatsNew)
        val groups = compose.onNodeWithContentDescription("Groups").getUnclippedBoundsInRoot()

        state = HomeSamples.whatsNewSheet
        compose.waitForIdle()
        // Screen readers see only the sheet; the dock under it takes no tap.
        assertEquals(0, compose.onAllNodesWithContentDescription("Groups").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Hey Arjun").fetchSemanticsNodes().size)
        compose.onRoot().performTouchInput { click(groups.centerPx(density)) }

        assertTrue("the dock took the tap: $tabs", tabs.isEmpty())
    }

    @Test fun closingTheSheetGivesTheScreenBackToScreenReaders() {
        show(HomeSamples.whatsNewSheet)

        state = HomeSamples.whatsNew.copy(whatsNew = null)
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Groups").assertIsDisplayed()
        compose.onNodeWithText("Hey Arjun").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("What's new in 0.3.3").fetchSemanticsNodes().size)
    }

    private fun DpRect.centerPx(density: Float): Offset =
        Offset((left.value + right.value) / 2f * density, (top.value + bottom.value) / 2f * density)
}
