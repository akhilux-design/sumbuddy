package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.0 (build/keep/v1.0.0/plan-1.0.md 2.7; design/spec/v1.0.0 Top Bar with Tag, G 206, G 210): with another currency
 * open, a top bar with Back shows the code's Tag under its title and grows from 64 to 80; a tab's header shows it 8
 * after its title. Screen readers hear the title with the currency's name ("Your month, US dollars"). With rupees
 * open nothing changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-mdpi")
class CurrencyTagTest {
    @get:Rule
    val compose = createComposeRule()

    private fun bar(tag: String?) = compose.setContent {
        AppTheme(dark = false) {
            Box(Modifier.width(360.dp)) { TopBar(title = "Your month", onBack = {}, currencyTag = tag) }
        }
    }

    @Test fun withRupeesTheBarIsAsBefore() {
        bar(null)
        compose.onRoot().assertHeightIsEqualTo(64.dp)
        compose.onNodeWithText("Your month").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("USD").assertDoesNotExist()
    }

    @Test fun anotherCurrencyPutsItsTagUnderTheTitle() {
        bar("USD")
        // At least the design's 80 (Robolectric's fonts measure text and the Tag taller than a phone does; the
        // emulator's capture shows 80).
        compose.onRoot().assertHeightIsAtLeast(80.dp)
        compose.onNodeWithContentDescription("Your month, US dollars")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test fun aTabHeaderSaysItsCurrencyToo() {
        compose.setContent {
            AppTheme(dark = false) {
                Box(Modifier.width(360.dp)) { TabHeader(title = "Activity", actionLabel = "Add", onAction = {}, currencyTag = "JPY") }
            }
        }
        compose.onNodeWithContentDescription("Activity, Japanese yen").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test fun aTabHeaderWithRupeesHasNoTag() {
        compose.setContent {
            AppTheme(dark = false) {
                Box(Modifier.width(360.dp)) { TabHeader(title = "Activity", actionLabel = "Add", onAction = {}) }
            }
        }
        compose.onNodeWithText("Activity").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithContentDescription("Activity, Indian rupees").assertDoesNotExist()
    }
}
