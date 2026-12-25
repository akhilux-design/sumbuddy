package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.payment.CategoryPicker
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A tag beside a text (W14 review): a tab's title with the open currency's code (BW14-13, BW14-21) and CATEGORY with FROM
 * PHOTO (BW14-17). Beside each other while both fit on the line whole; else the tag goes under the text, at its start.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what fits is known
class TextWithTagFitsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun node(tag: String): SemanticsNode = compose.onNodeWithTag(tag).fetchSemanticsNode()

    private fun px(dp: Dp) = with(compose.density) { dp.toPx() }

    // ---- "Activity" and USD, beside search and "+ Add" ----

    /** Activity's header on a phone [phone] wide, with copies of its title and its tag to know their sizes by. */
    private fun activity(phone: Dp, fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            AppTheme(dark = false) {
                Column(Modifier.width(phone).padding(horizontal = Space.s16)) {
                    TabHeader(
                        title = "Activity",
                        actionLabel = "+ Add",
                        onAction = {},
                        currencyTag = "USD",
                        extraAction = { RoundIconButton(AppIcon.Search, "Search", onClick = {}) },
                    )
                    AppText("Activity", AppTheme.type.displayL, Modifier.testTag("title"))
                    Tag("USD", Modifier.testTag("tag"))
                }
            }
        }
    }

    private fun header(): SemanticsNode = compose.onNode(hasContentDescription("Activity, US dollars")).fetchSemanticsNode()

    private fun assertTagUnderTheWholeTitle() {
        assertTrue("the title itself fits", node("title").size.width <= header().size.width)
        assertEquals(
            "one line of the title, 4, the tag", node("title").size.height + px(4.dp) + node("tag").size.height, header().size.height.toFloat(), 1.5f,
        )
    }

    @Test fun activityAsDrawn() {
        activity(360.dp, 1f)
        assertEquals("one line", maxOf(node("title").size.height, node("tag").size.height), header().size.height)
        assertTrue(node("title").size.width + px(8.dp) + node("tag").size.width <= header().size.width + 1)
    }

    @Test fun activityOnANarrowPhone() {
        activity(320.dp, 1f)
        assertTagUnderTheWholeTitle()
    }

    @Test fun activityAt150() {
        activity(360.dp, 1.5f)
        assertTagUnderTheWholeTitle()
    }

    @Test fun activityAt180() {
        activity(360.dp, 1.8f)
        assertTagUnderTheWholeTitle()
    }

    @Test fun activityAt200() {
        activity(360.dp, 2f)
        assertTagUnderTheWholeTitle()
    }

    // ---- "CATEGORY" and "FROM PHOTO" ----

    private fun category(width: Dp, fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            AppTheme(dark = false) {
                Box(Modifier.width(width)) {
                    // 12 between the parts, as on the pages it is on.
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                        Tag("From photo", Modifier.testTag("tag"))
                        CategoryPicker(CategoryChoice(Category.FOOD), onSelect = {}, onMore = null, tag = "From photo")
                    }
                }
            }
        }
    }

    private fun drawn(text: String) = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()

    /** The tag is hidden from screen readers (the chosen chip says it), so its place is told by the first chip's. */
    private fun firstChipUnder(label: SemanticsNode): Float =
        compose.onNode(hasText("Food")).fetchSemanticsNode().boundsInRoot.top - label.boundsInRoot.bottom

    @Test fun categoryAsDrawn() {
        category(328.dp, 1f)
        drawn("CATEGORY").assertWhole()
        assertTrue("the chips come right under the line", firstChipUnder(drawn("CATEGORY")) < px(12.dp) + node("tag").size.height / 2f)
    }

    @Test fun categoryAt200() {
        category(328.dp, 2f)
        val label = drawn("CATEGORY")
        label.assertWhole()
        assertTrue("both on one line are too wide", label.size.width + px(8.dp) + node("tag").size.width > px(328.dp))
        assertTrue("the tag has a line of its own", firstChipUnder(label) > px(8.dp) + node("tag").size.height)
    }
}
