package com.expenses.app.ui.screens.you

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.expenses.app.data.settings.ThemeChoice
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppHaptics
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Haptic
import com.expenses.app.ui.theme.LocalAppHaptics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Theme sheet the round button on You opens (v0.3.3 85, 86, 157; owner round two, 28 Nov): Light, Dark and Match
 * the phone, a tick on the chosen one, read as selected; a tap applies a choice and closes the sheet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class ThemeSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<YouEvent>()
    private val played = mutableListOf<Haptic>()
    private var state by mutableStateOf(YouSamples.themeSheet)

    private val recorder = object : AppHaptics {
        override fun play(haptic: Haptic) {
            played += haptic
        }
    }

    private fun show(shown: YouUiState, dark: Boolean = false) {
        state = shown
        compose.setContent {
            AppTheme(dark = dark, reducedMotion = true) {
                CompositionLocalProvider(LocalAppHaptics provides recorder) {
                    MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
                        YouScreen(state = state, contentPadding = padding, onEvent = { events += it })
                    }
                }
            }
        }
    }

    private fun choice(name: String) = compose.onNode(hasText(name) and isSelectable())

    /** 85: after the update Match the phone is ticked; the three lines are radio buttons 64 high, top to bottom. */
    @Test fun theSheetListsTheThreeChoicesWithMatchThePhoneChosen() {
        show(YouSamples.themeSheet, dark = true)

        compose.onNodeWithText("Theme").assertIsDisplayed()
        val tops = listOf("Light", "Dark", "Match the phone").map { name ->
            choice(name)
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assertHeightIsEqualTo(64.dp)
                .getUnclippedBoundsInRoot().top
        }
        assertEquals(tops.sorted(), tops)
        choice("Match the phone").assertIsSelected()
        choice("Light").assertIsNotSelected()
        choice("Dark").assertIsNotSelected()
    }

    /** 86 and 157: the tick follows the stored choice, signed in or out. */
    @Test fun theTickIsOnTheStoredChoice() {
        show(YouSamples.themeSheetLightChosen)
        choice("Light").assertIsSelected()
        choice("Match the phone").assertIsNotSelected()

        state = YouSamples.themeSheetDarkChosenSignedOut
        choice("Dark").assertIsSelected()
        choice("Light").assertIsNotSelected()
        compose.onNodeWithText("Not signed in", useUnmergedTree = true).assertExists()
    }

    /** A tap on another choice applies it (a selection tick plays); a tap on the chosen one only closes the sheet. */
    @Test fun aTapOnAnotherChoiceChoosesItAndOnTheChosenOneCloses() {
        show(YouSamples.themeSheet)

        choice("Dark").performClick()
        assertEquals(listOf<YouEvent>(YouEvent.ChooseTheme(ThemeChoice.DARK)), events)
        assertEquals(listOf(Haptic.Selection), compose.runOnIdle { played.toList() })

        events.clear()
        choice("Match the phone").performClick()
        assertEquals(listOf<YouEvent>(YouEvent.CloseTheme), events)
        assertEquals(listOf(Haptic.Selection), compose.runOnIdle { played.toList() })

        events.clear()
        choice("Light").performClick()
        assertEquals(listOf<YouEvent>(YouEvent.ChooseTheme(ThemeChoice.LIGHT)), events)
    }

    /** Opening the sheet from the round button plays no haptic (opening a sheet never does). */
    @Test fun theRoundButtonOpensTheSheetWithoutAHaptic() {
        show(YouSamples.default)
        compose.onNodeWithText("Theme").assertDoesNotExist()

        compose.onNodeWithContentDescription("Theme, Match the phone").performClick()

        assertEquals(listOf<YouEvent>(YouEvent.OpenTheme), events)
        assertEquals(emptyList<Haptic>(), compose.runOnIdle { played.toList() })
        state = YouSamples.themeSheet
        compose.onNodeWithText("Theme").assertIsDisplayed()
    }

    @Test fun backClosesTheSheet() {
        show(YouSamples.themeSheet)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(listOf<YouEvent>(YouEvent.CloseTheme), events)
    }

    /** The sheet and its scrim lie over the whole scaffold, the dock included, and the sheet ends at the bottom. */
    @Test fun theSheetCoversTheDock() {
        show(YouSamples.default)
        compose.onNodeWithContentDescription("Groups").assertIsDisplayed()

        state = YouSamples.themeSheet
        compose.waitForIdle()

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val last = choice("Match the phone").getUnclippedBoundsInRoot()
        assertTrue("the sheet reaches into the dock's place", last.bottom > root.bottom - 96.dp)
        // Screen readers see only the sheet.
        compose.onNodeWithContentDescription("Groups").assertDoesNotExist()
        compose.onNodeWithText("Signed in with Google").assertDoesNotExist()
    }
}
