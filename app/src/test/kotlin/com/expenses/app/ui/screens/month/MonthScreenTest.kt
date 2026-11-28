package com.expenses.app.ui.screens.month

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Month view (v0.3.3 group 01) after 0.3.3 items 4 and 5: the top bar "Your month", the month card (round Previous and
 * Next, the month and its hint, what was spent and how many expenses) and no last month's total beside it (Previous
 * shows that month), checked in both themes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class MonthScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var dark by mutableStateOf(false)
    private val events = mutableListOf<MonthEvent>()

    private fun show(state: MonthUiState) {
        compose.setContent { AppTheme(dark = dark) { MonthScreen(state = state, onEvent = { events += it }) } }
    }

    private fun exists(vararg texts: String) = texts.forEach {
        assertTrue("\"$it\" is not shown", compose.onAllNodesWithText(it, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    private fun absent(vararg texts: String) = texts.forEach {
        compose.onAllNodesWithText(it, substring = true, ignoreCase = true, useUnmergedTree = true).assertCountEquals(0)
    }

    /** In the light theme, then the dark one: [check] and every text at least 14sp. */
    private fun inBothThemes(check: () -> Unit) {
        for (theme in listOf(false, true)) {
            dark = theme
            compose.waitForIdle()
            check()
            val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
                .fetchSemanticsNodes()
            assertTrue(nodes.isNotEmpty())
            for (node in nodes) {
                val layouts = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                layouts.forEach { assertTrue("${it.layoutInput.text}", it.layoutInput.style.fontSize.value >= MIN_TEXT_SP) }
            }
        }
    }

    private fun previous() = compose.onNodeWithContentDescription("Previous month")

    private fun next() = compose.onNodeWithContentDescription("Next month")

    @Test fun theMonthCardAtTheNewestMonth00() {
        show(MonthSamples.default)
        inBothThemes {
            exists("Your month", "November 2026", "This month", "SPENT", "₹18,240", "42 expenses", "BY CATEGORY", "Rent and bills", "44%")
            exists("TODAY", "Swiggy", "Blinkit")
            // No last month's total, and no month in the top bar; "Statistics" at its right (v0.3.3 00).
            absent("Last month", "₹21,900", "Previous month", "Next month")
            exists("Statistics")
            compose.onAllNodesWithContentDescription("Last month", useUnmergedTree = true).assertCountEquals(0)
            compose.onNode(hasContentDescription("Spent")).assertExists()
        }
        // Next is a flat ring: disabled for screen readers and does nothing; Previous works.
        next().assertIsNotEnabled()
        next().performClick()
        previous().assertIsEnabled().performClick()
        compose.onNodeWithText("Statistics", useUnmergedTree = true).performClick()
        assertEquals(listOf(MonthEvent.PreviousMonth, MonthEvent.OpenStatistics), events)
    }

    @Test fun statisticsIsOneButtonTheChartIconAndTheWord00() {
        show(MonthSamples.default)
        inBothThemes {
            // Top Bar Action (icon), seventh export: one button, read as "Statistics" once (the icon says nothing).
            val buttons = compose.onAllNodes(hasText("Statistics") and hasClickAction())
            buttons.assertCountEquals(1)
            val config = buttons[0].fetchSemanticsNode().config
            assertEquals(listOf("Statistics"), config[SemanticsProperties.Text].map { it.text })
            assertTrue("the icon has a description", SemanticsProperties.ContentDescription !in config)
            assertEquals(Role.Button, config[SemanticsProperties.Role])
            // The 20 icon and a gap of 8 before the word; one touch area 12 past them on each side and 48 high (117 x 48
            // as drawn), so the word ends 16 from the edge and the touch area 4.
            val area = buttons[0].getBoundsInRoot()
            val word = compose.onNodeWithText("Statistics", useUnmergedTree = true).getBoundsInRoot()
            assertEquals(48f, (area.bottom - area.top).value, 0.5f)
            assertEquals(12f + 20f + 8f, (word.left - area.left).value, 0.5f)
            assertEquals(12f, (area.right - word.right).value, 0.5f)
            assertEquals(356f, area.right.value, 0.5f)
            assertEquals((area.top + area.bottom).value / 2, (word.top + word.bottom).value / 2, 0.5f)
        }
        compose.onNode(hasText("Statistics") and hasClickAction()).performClick()
        assertEquals(listOf<MonthEvent>(MonthEvent.OpenStatistics), events)
    }

    @Test fun anEarlierMonthCanGoBothWays01() {
        show(MonthSamples.earlier)
        inBothThemes {
            exists("October 2026", "Last month", "SPENT", "₹21,900", "51 expenses", "36%", "31 OCT")
            absent("This month")
        }
        previous().assertIsEnabled()
        next().assertIsEnabled().performClick()
        previous().performClick()
        assertEquals(listOf<MonthEvent>(MonthEvent.NextMonth, MonthEvent.PreviousMonth), events)
    }

    @Test fun theFirstMonthHasNoHintAndPreviousIsARing02() {
        show(MonthSamples.first)
        inBothThemes {
            exists("August 2026", "₹9,460", "23 expenses")
            absent("This month", "Last month")
        }
        previous().assertIsNotEnabled()
        previous().performClick()
        next().assertIsEnabled()
        assertTrue(events.isEmpty())
    }

    @Test fun theRoundButtonsHave48dpTargetsAroundTheir40dpCircles() {
        show(MonthSamples.earlier)
        for (button in listOf(previous(), next())) {
            button.assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        }
        // The month's name sits between them, centred: as far from Previous as from Next.
        val left = previous().getBoundsInRoot()
        val right = next().getBoundsInRoot()
        val name = compose.onNodeWithText("October 2026", useUnmergedTree = true).getBoundsInRoot()
        assertEquals((name.left - left.right).value, (right.left - name.right).value, 1f)
    }

    @Test fun anEmptyMonthSaysNothingAddedYet04() {
        show(MonthSamples.empty)
        inBothThemes {
            exists("September 2026", "SPENT", "₹0", "Nothing added yet", "Nothing added", "Payments you add in this month are counted here.")
            absent("Last month", "Statistics")
            // No hint (the body text says "this month" in passing).
            compose.onAllNodesWithText("This month", useUnmergedTree = true).assertCountEquals(0)
        }
        previous().assertIsEnabled()
        next().assertIsEnabled()
    }

    @Test fun aMonthWithOnlyACardBillPaymentCountsNoExpenses() {
        show(MonthSamples.cardBill.copy(categories = emptyList(), spentMinor = 0, days = MonthSamples.default.days))
        exists("₹0", "0 expenses")
        absent("Nothing added yet")
        // Rows are listed, so the Statistics action stays (v0.3.3 105).
        compose.onNode(hasText("Statistics") and hasClickAction()).assertExists()
    }

    @Test fun cardBillIsListedApartAsNotCountedInWords() {
        show(MonthSamples.cardBill)
        inBothThemes {
            exists("Medical", "3 expenses", "NOT COUNTED IN SPENDING", "Card bill", "1 payment", "₹24,300", "Not counted")
            exists("Left out of the month's total: what the card bought is already counted.")
        }
    }

    @Test fun noNotCountedHeadingWithoutACardBillPayment() {
        show(MonthSamples.default)
        absent("Not counted")
    }

    private companion object {
        const val MIN_TEXT_SP = 14f
    }
}
