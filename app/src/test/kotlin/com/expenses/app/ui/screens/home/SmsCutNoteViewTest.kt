package com.expenses.app.ui.screens.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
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
import org.robolectric.annotation.GraphicsMode

/**
 * The note about the banks' SMS on Home (design/spec/README.md D 70 to D 80): the banner above the spent card, its words,
 * the sheet with its rows and Got it, and Back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class SmsCutNoteViewTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<HomeEvent>()
    private var state by mutableStateOf(SmsCutNoteSamples.home)

    private fun show(shown: HomeUiState, fontScale: Float = 1f) {
        state = shown
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(dark = false, reducedMotion = true) {
                    MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                        HomeScreen(state = state, contentPadding = padding, onEvent = { events += it })
                    }
                }
            }
        }
    }

    /** From the bottom of the scrolling words and rows to the top of Got it, in dp. */
    private fun spaceAboveGotIt(): Float {
        val scrolling = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .getUnclippedBoundsInRoot()
        val gotIt = compose.onNode(hasText("Got it") and hasClickAction()).getUnclippedBoundsInRoot()
        return (gotIt.top - scrolling.bottom).value
    }

    private val bannerDescription = "Heads up. Fewer SMS for small payments. ₹500 or less, from January."

    /** D 70: one button with the tag, title and line in words, between the greeting and the spent card. */
    @Test fun theBannerSitsAboveTheSpentCardAndOpensTheNote() {
        show(SmsCutNoteSamples.home)

        val banner = compose.onNodeWithContentDescription(bannerDescription).assertIsDisplayed().getUnclippedBoundsInRoot()
        val greeting = compose.onNodeWithText("Hey Arjun").getUnclippedBoundsInRoot()
        val spent = compose.onNodeWithText("SPENT IN NOVEMBER", ignoreCase = true).getUnclippedBoundsInRoot()
        assertTrue("banner under the greeting", banner.top > greeting.bottom)
        assertTrue("banner above the spent card", banner.bottom < spent.top)

        compose.onNodeWithContentDescription(bannerDescription).performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenNote), events)
    }

    /** D 71: under "Updated to 1.0.0". */
    @Test fun afterAnUpdateTheBannerIsUnderWhatsNew() {
        show(SmsCutNoteSamples.homeAfterUpdate)

        val bar = compose.onNodeWithText("Updated to 1.0.0").getUnclippedBoundsInRoot()
        val banner = compose.onNodeWithContentDescription(bannerDescription).getUnclippedBoundsInRoot()
        assertTrue(bar.bottom < banner.top)
    }

    /** Not drawn: the banner from 1 Jan says "since January". */
    @Test fun fromJanuaryTheBannerSaysSince() {
        show(SmsCutNoteSamples.homeSinceJanuary)

        compose.onNodeWithContentDescription("Heads up. Fewer SMS for small payments. ₹500 or less, since January.")
            .assertIsDisplayed()
    }

    /** D 78: the words in SMS mode, both rows, and Got it ends the note. */
    @Test fun theSheetSaysWhatChangesAndGotItEndsTheNote() {
        show(SmsCutNoteSamples.sheet)

        compose.onNodeWithText("HEADS UP").assertIsDisplayed()
        compose.onNodeWithText(
            "From January, some banks stop sending an SMS for payments of ₹500 or less. SumBuddy still reads every " +
                "SMS that comes, so some small payments may not show up.",
        ).assertIsDisplayed()
        compose.onNodeWithText("Add an expense in two taps").assertIsDisplayed()
        compose.onNodeWithText("Put Add expense in your Quick Settings.").assertIsDisplayed()
        compose.onNodeWithText("Try payment notifications").assertIsDisplayed()

        compose.onNodeWithText("Add an expense in two taps").performClick()
        compose.onNodeWithText("Try payment notifications").performClick()
        compose.onNodeWithText("Got it").performClick()

        assertEquals(
            listOf(HomeEvent.NoteAddTile, HomeEvent.TryPaymentNotifications, HomeEvent.NoteGotIt),
            events,
        )
    }

    /** D 79: manual mode does not say the app reads SMS. */
    @Test fun inManualModeTheSheetOffersQuickerWays() {
        show(SmsCutNoteSamples.manualSheet)

        compose.onNodeWithText(
            "From January, some banks stop sending an SMS for payments of ₹500 or less. These make adding small " +
                "payments quicker:",
        ).assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("SumBuddy still reads", substring = true).fetchSemanticsNodes().size)
    }

    /** D 75: from 1 Jan the words say the change has happened. */
    @Test fun fromJanuaryTheSheetSaysSince() {
        show(SmsCutNoteSamples.sheetSinceJanuary)

        compose.onNodeWithText(
            "Since January, some banks no longer send an SMS for payments of ₹500 or less. SumBuddy still reads every " +
                "SMS that comes, so some small payments may not show up.",
        ).assertIsDisplayed()
    }

    /** Not drawn: the manual mode's words from 1 Jan. */
    @Test fun fromJanuaryTheManualSheetSaysSince() {
        val since = checkNotNull(SmsCutNoteSamples.manualSheet.note).copy(date = NoteDate.SinceJanuary)
        show(SmsCutNoteSamples.manualSheet.copy(note = since))

        compose.onNodeWithText(
            "Since January, some banks no longer send an SMS for payments of ₹500 or less. These make adding small " +
                "payments quicker:",
        ).assertIsDisplayed()
    }

    /** D 72 and D 73: the tick rows say "Done" in words; the tile's has nothing to tap, payment notifications' opens. */
    @Test fun doneRowsSayDoneInWords() {
        show(SmsCutNoteSamples.sheetBothDone)

        compose.onNodeWithContentDescription(
            "Done: Quick Settings tile added. Swipe down from the top to find Add expense.",
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription("Done: Payment notifications are on. Reading 5 apps").performClick()
        assertEquals(0, compose.onAllNodesWithText("Add an expense in two taps").fetchSemanticsNodes().size)

        assertEquals(listOf<HomeEvent>(HomeEvent.TryPaymentNotifications), events)
    }

    @Test fun backClosesTheSheetAndKeepsTheNote() {
        show(SmsCutNoteSamples.sheet)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(listOf<HomeEvent>(HomeEvent.CloseNote), events)
    }

    /** The sheet covers the dock and Home: screen readers see only the note. */
    @Test fun theSheetCoversHome() {
        show(SmsCutNoteSamples.sheet)

        assertEquals(0, compose.onAllNodesWithContentDescription("Groups").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Hey Arjun").fetchSemanticsNodes().size)
    }

    /** Not drawn (B 37 over Home): Android 12's steps; Done closes them. */
    @Test fun theTileStepsCloseWithDone() {
        show(SmsCutNoteSamples.tileSteps)

        compose.onNodeWithText("Done").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.CloseNote), events)
    }

    /** D 80 (the largest text) as a short screen: the words and rows scroll and Got it stays on screen. */
    @Config(qualifiers = "w360dp-h280dp")
    @Test fun aTallNoteScrollsAndGotItStaysPinned() {
        show(SmsCutNoteSamples.sheet)

        compose.onNodeWithText("Got it").assertIsDisplayed()
        compose.onNodeWithText("Try payment notifications").assertIsNotDisplayed()
        // A swipe, as a finger does it. (Robolectric never settles after a semantics scroll on any sheet.)
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performTouchInput { swipeUp() }
        compose.onNodeWithText("Try payment notifications").assertIsDisplayed()
        compose.onNodeWithText("Got it").assertIsDisplayed()
    }

    /**
     * D 80, Android's largest font size (200 %): the words and rows are cut, so a hairline runs across the footer's top
     * and Got it sits 24 under it: 16 + 1 + 24 under the scrolling part.
     */
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so the words wrap as on a phone
    @Test fun atTheLargestTextGotItSitsUnderTheHairline() {
        show(SmsCutNoteSamples.sheet, fontScale = 2f)

        compose.onNodeWithText("Got it").assertIsDisplayed()
        assertEquals(16f + 1f + 24f, spaceAboveGotIt(), 0.5f)
    }

    /** D 78: everything fits, so there is no line and Got it sits 16 under the rows. */
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun whenTheNoteFitsGotItSitsRightUnderTheRows() {
        show(SmsCutNoteSamples.sheet)

        assertEquals(16f, spaceAboveGotIt(), 0.5f)
    }

    /** A drag that starts on the pinned Got it scrolls the words too, and taps nothing. */
    @Config(qualifiers = "w360dp-h280dp")
    @Test fun aDragOnTheFooterScrollsTheNote() {
        show(SmsCutNoteSamples.sheet)

        // Two drags, each as long as the button is high: the hairline and the 24 under it leave less room above.
        repeat(2) { compose.onNodeWithText("Got it").performTouchInput { swipeUp() } }

        compose.onNodeWithText("Try payment notifications").assertIsDisplayed()
        assertTrue("the drag tapped: $events", events.isEmpty())
    }

    /**
     * D 70, D 74, D 81 and the family month: wherever the banner shows, Me or Family, SMS or manual mode, it sits
     * between the greeting and the spent card.
     */
    @Test fun theBannerIsOnEveryHome() {
        show(SmsCutNoteSamples.home)
        val homes = mapOf(
            "home" to SmsCutNoteSamples.home,
            "manual" to SmsCutNoteSamples.manual,
            "family" to SmsCutNoteSamples.family,
            "familyManual" to SmsCutNoteSamples.familyManual,
            "familyMonth" to SmsCutNoteSamples.familyMonth,
        )
        for ((name, home) in homes) {
            state = home
            compose.waitForIdle()
            val banner = compose.onNodeWithContentDescription(bannerDescription).assertIsDisplayed().getUnclippedBoundsInRoot()
            val greeting = compose.onNodeWithText("Hey Arjun").getUnclippedBoundsInRoot()
            // "Spent in November", or the family month's "Family spent in November".
            val spent = compose.onNodeWithText("spent in November", substring = true, ignoreCase = true).getUnclippedBoundsInRoot()
            assertTrue("$name: banner under the greeting", banner.top > greeting.bottom)
            assertTrue("$name: banner above the spent card", banner.bottom < spent.top)
        }
    }

    /**
     * D 81: the banner opens the note on the Family side too. "Add one by hand" there opens Add expense with Family
     * chosen (HomeUiState.addsToFamily).
     */
    @Test fun onTheFamilySideTheBannerOpensTheNote() {
        show(SmsCutNoteSamples.family)

        compose.onNodeWithContentDescription(bannerDescription).performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.OpenNote), events)
        assertTrue(SmsCutNoteSamples.family.addsToFamily)
    }
}
