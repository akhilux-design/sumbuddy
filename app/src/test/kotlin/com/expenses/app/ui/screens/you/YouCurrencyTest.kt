package com.expenses.app.ui.screens.you

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.currency.CurrencySheetEvent
import com.expenses.app.ui.screens.currency.CurrencySheetItem
import com.expenses.app.ui.screens.currency.CurrencySheetUiState
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * You's CURRENCY section and the Currency sheet over You (1.0.0 part G, step S16; build/keep/v1.0.0/spec-G.md (d);
 * design/spec/v1.0.0 G 180, G 181, G 182, H 240, H 242; plan-1.0.md 2.2, PL5).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class YouCurrencyTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<YouEvent>()
    private val sheetEvents = mutableListOf<CurrencySheetEvent>()
    private var state by mutableStateOf(YouSamples.default)
    private var sheet by mutableStateOf<CurrencySheetUiState?>(null)

    private fun show(shown: YouUiState, shownSheet: CurrencySheetUiState? = null, reducedMotion: Boolean = true) {
        state = shown
        sheet = shownSheet
        compose.setContent {
            AppTheme(dark = true, reducedMotion = reducedMotion) {
                MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
                    YouScreen(
                        state = state,
                        contentPadding = padding,
                        onEvent = { events += it },
                        currencySheet = sheet,
                        onCurrencySheetEvent = { sheetEvents += it },
                    )
                }
            }
        }
    }

    private val resources get() = compose.activity.resources

    /** G 180, G 181: the open currency's name for one and its mark; a currency whose mark is its code shows the code. */
    @Test fun theRowNamesTheOpenCurrencyAndItsMark() {
        assertEquals("Indian rupee (₹)", currencyRowSubtitle(resources, Expense.INR))
        assertEquals("US dollar ($)", currencyRowSubtitle(resources, "USD"))
        assertEquals("Euro (€)", currencyRowSubtitle(resources, "EUR"))
        assertEquals("UAE dirham (AED)", currencyRowSubtitle(resources, "AED"))
    }

    /** spec-G.md G 180: "Currency, Indian rupee, button", without the mark; a tap opens the sheet. */
    @Test fun theRowIsReadWithTheCurrencysNameAndOpensTheSheet() {
        show(YouSamples.default)
        compose.onNodeWithContentDescription("Currency, Indian rupee")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        assertEquals(listOf<YouEvent>(YouEvent.OpenCurrency), events)
    }

    /** G 181: with US dollars open the row names them; nothing else on the page changes. */
    @Test fun inUsDollarsTheRowNamesThem() {
        show(YouSamples.default.copy(currency = "USD"))
        compose.onNodeWithContentDescription("Currency, US dollar").assertExists()
        compose.onNodeWithContentDescription("Currency, Indian rupee").assertDoesNotExist()
        compose.onNodeWithText("TRACKING").assertExists()
    }

    /** H 240: CURRENCY right under the profile, above TRACKING. */
    @Test fun signedInCurrencyComesRightUnderTheProfileAboveTracking() {
        show(YouSamples.default)
        val profile = compose.onNodeWithText("Signed in with Google", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val label = compose.onNodeWithContentDescription("Currency").getUnclippedBoundsInRoot()
        val row = compose.onNodeWithContentDescription("Currency, Indian rupee").getUnclippedBoundsInRoot()
        val tracking = compose.onNodeWithContentDescription("Tracking").getUnclippedBoundsInRoot()
        assertTrue(profile.bottom < label.top)
        assertTrue(label.bottom <= row.top)
        assertTrue(row.bottom < tracking.top)
    }

    /** H 242 (plan-1.0.md PL5): signed out, the sign-in card stays with the profile and CURRENCY follows it. */
    @Test fun signedOutCurrencyComesAfterTheSignInCard() {
        show(YouSamples.signedOut)
        val signIn = compose.onNodeWithText("Sign in with Google", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val label = compose.onNodeWithContentDescription("Currency").getUnclippedBoundsInRoot()
        val tracking = compose.onNodeWithContentDescription("Tracking").getUnclippedBoundsInRoot()
        assertTrue(signIn.bottom < label.top)
        assertTrue(label.bottom < tracking.top)
    }

    /**
     * spec-G.md (d): the sheet is over You (G 182); "Add a currency" asks the host to open its screen, a row asks to
     * switch, and Back closes the sheet.
     */
    @Test fun theSheetOverYouSwitchesAddsAndClosesWithBack() {
        val rupees = CurrencySheetItem.Currency(Expense.INR, 1_824_000, selected = true, removable = false)
        val dollars = CurrencySheetItem.Currency("USD", 41_250, selected = false, removable = true)
        show(
            YouSamples.default.copy(currencySheetOpen = true),
            CurrencySheetUiState(YearMonth.of(2026, 11), Expense.INR, listOf(rupees, dollars)),
        )

        compose.onNode(hasText("US dollar", substring = false)).performClick()
        compose.onNodeWithText("Add a currency").performClick()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(
            listOf(CurrencySheetEvent.Choose("USD"), CurrencySheetEvent.AddCurrency, CurrencySheetEvent.Close),
            sheetEvents,
        )
    }

    /**
     * W8 review (BW8-2): a tap on "US dollar" closes the sheet; You then passes no sheet state (the sheet's own state is
     * read only while it is open), and the settings have the choice a moment later. While the sheet leaves, its tick
     * moves to US dollar, as the Theme sheet's tick moves to the theme just chosen; before, it stayed on Indian rupee. It
     * does not wait for the rows of You, which change once the loans are read in dollars.
     */
    @Test fun theLeavingSheetTicksTheCurrencyJustChosen() {
        val rupees = CurrencySheetItem.Currency(Expense.INR, 1_824_000, selected = true, removable = false)
        val dollars = CurrencySheetItem.Currency("USD", 41_250, selected = false, removable = true)
        show(
            YouSamples.default.copy(currencySheetOpen = true),
            CurrencySheetUiState(YearMonth.of(2026, 11), Expense.INR, listOf(rupees, dollars)),
            reducedMotion = false,
        )
        compose.onNode(hasText("US dollar", substring = false)).assertIsNotSelected()
        compose.onNode(hasText("Indian rupee", substring = false)).assertIsSelected()

        compose.mainClock.autoAdvance = false
        state = state.copy(currencySheetOpen = false)
        sheet = null
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeByFrame()
        state = state.copy(openCurrency = "USD")
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(32)

        // Still leaving: the rows it closed on, the tick on US dollar.
        compose.onNode(hasText("US dollar", substring = false)).assertIsSelected()
        compose.onNode(hasText("Indian rupee", substring = false)).assertIsNotSelected()

        compose.mainClock.advanceTimeBy(1_000)
        compose.onNode(hasText("US dollar", substring = false)).assertDoesNotExist()
    }
}
