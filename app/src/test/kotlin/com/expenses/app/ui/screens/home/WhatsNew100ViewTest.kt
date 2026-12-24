package com.expenses.app.ui.screens.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
 * What's new in 1.0.0 over Home (design/spec/v1.0.0 D 76 at its top, G 229 at the largest text scrolled to its end):
 * the seven notes of build/keep/v1.0.0/plan-1.0.md 2.6 in order, Income first. They are taller than the sheet, so the
 * heading and notes scroll above a pinned "Got it" under a hairline, at the default size as at Android's largest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so the notes wrap as on a phone
class WhatsNew100ViewTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<HomeEvent>()

    private val titles = listOf(
        "Income",
        "Money you borrowed",
        "Other currencies",
        "Fill in from a photo",
        "Quick add",
        "Payment notifications",
        "Help when Android blocks access",
    )

    private fun show(fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(dark = false, reducedMotion = true) {
                    MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                        HomeScreen(state = SmsCutNoteSamples.whatsNewSheet, contentPadding = padding, onEvent = { events += it })
                    }
                }
            }
        }
    }

    private fun scrolling() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))

    private fun gotIt() = compose.onNode(hasText("Got it") and hasClickAction())

    /** From the bottom of the scrolling heading and notes to the top of Got it, in dp. */
    private fun spaceAboveGotIt(): Float = (gotIt().getUnclippedBoundsInRoot().top - scrolling().getUnclippedBoundsInRoot().bottom).value

    /**
     * D 76: the heading, then the notes in the plan's order, Income first. The list is cut above Got it, so a hairline
     * runs across Got it's top with 24 under it; the last note comes with a swipe, and Got it closes the sheet. The
     * window is a phone's 800 without its status bar (46), under which the sheet ends; Robolectric has none.
     */
    @Config(qualifiers = "w360dp-h754dp")
    @Test fun atTheDefaultSizeTheSevenNotesStartWithIncomeAndScroll() {
        show()

        compose.onNodeWithText("What's new in 1.0.0").assertIsDisplayed()
        val tops = titles.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals("the notes in plan-1.0.md 2.6's order", tops.sorted(), tops)
        compose.onNodeWithText("Income").assertIsDisplayed()
        compose.onNodeWithText("Add salary or pocket money with the plus in the bar. Home shows it beside what you spent.")
            .assertIsDisplayed()
        compose.onNodeWithText("Payment notifications").assertIsDisplayed()
        assertEquals(16f + 1f + 24f, spaceAboveGotIt(), 0.5f)
        val last = compose.onNodeWithText("Clear steps for SMS and notification access.")
        assertTrue("the last note is cut", last.getUnclippedBoundsInRoot().bottom > scrolling().getUnclippedBoundsInRoot().bottom)

        repeat(2) { scrolling().performTouchInput { swipeUp() } }
        last.assertIsDisplayed()
        assertTrue("the last note ends above Got it", last.getUnclippedBoundsInRoot().bottom <= gotIt().getUnclippedBoundsInRoot().top)
        assertTrue("the swipes tapped: $events", events.isEmpty())

        gotIt().performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.CloseWhatsNew), events)
    }

    /**
     * G 229: at Android's largest font size the notes do not fit, so a hairline runs across Got it's top with 24 under
     * it; swiped to the end, the last notes are in view, the heading has scrolled away and Got it is still there.
     */
    @Test fun atTheLargestTextTheNotesScrollUnderAPinnedGotIt() {
        show(fontScale = 2f)

        gotIt().assertIsDisplayed()
        assertEquals(16f + 1f + 24f, spaceAboveGotIt(), 0.5f)
        compose.onNodeWithText("Help when Android blocks access").assertIsNotDisplayed()

        // A swipe, as a finger does it (Robolectric never settles after a semantics scroll on a sheet: BD9).
        repeat(4) { scrolling().performTouchInput { swipeUp() } }

        compose.onNodeWithText("Help when Android blocks access").assertIsDisplayed()
        compose.onNodeWithText("Clear steps for SMS and notification access.").assertIsDisplayed()
        compose.onNodeWithText("Payment notifications").assertIsDisplayed()
        compose.onNodeWithText("What's new in 1.0.0").assertIsNotDisplayed()
        gotIt().assertIsDisplayed()
        val last = compose.onNodeWithText("Clear steps for SMS and notification access.").getUnclippedBoundsInRoot()
        assertTrue("the last note ends above Got it", last.bottom <= gotIt().getUnclippedBoundsInRoot().top)
        assertTrue("the swipes tapped: $events", events.isEmpty())
    }
}
