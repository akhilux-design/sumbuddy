package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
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
 * Parts beside each other at a large text size (W14 review): two text buttons (BW14-15, BW14-19), the two sides of the Lent |
 * Borrowed toggle (BW14-31), Statistics' three tabs, and a banner with its Undo (BW14-32). No label is cut and no word breaks: the buttons stack, the
 * wider side takes what it needs, and the action goes under the words. At the normal size all is as drawn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what fits is known
class LargerTextBesideTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(width: Dp, fontScale: Float, content: @androidx.compose.runtime.Composable () -> Unit) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent { AppTheme(dark = false) { Box(Modifier.width(width).testTag("box")) { content() } } }
    }

    private fun part(text: String): SemanticsNode = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()

    private fun at(text: String) = part(text).boundsInRoot

    private fun px(dp: Dp) = with(compose.density) { dp.toPx() }

    // ---- Two text buttons ----

    private fun buttons(first: String, second: String, fontScale: Float) =
        show(328.dp, fontScale) { GhostButtonPair(first, {}, second, {}) }

    private fun assertStacked(first: String, second: String) {
        listOf(first, second).forEach { part(it).assertWhole() }
        assertTrue("$second is under $first", at(second).top >= at(first).bottom)
        val middle = compose.onNodeWithTag("box").fetchSemanticsNode().boundsInRoot.center.x
        listOf(first, second).forEach { assertEquals("$it in the middle", middle, at(it).center.x, 1.5f) }
    }

    @Test fun buttonsAsDrawn() {
        buttons("Not borrowed", "Delete expense", 1f)
        assertEquals("beside each other", at("Not borrowed").center.y, at("Delete expense").center.y, 1f)
        listOf("Not borrowed", "Delete expense").forEach { part(it).assertWhole() }
    }

    @Test fun notBorrowedAndDeleteAt200() {
        buttons("Not borrowed", "Delete expense", 2f)
        assertStacked("Not borrowed", "Delete expense")
    }

    @Test fun splitOrLentAt200() {
        buttons("Split it instead", "Lent or paid back", 2f)
        assertStacked("Split it instead", "Lent or paid back")
    }

    @Test fun repaymentAndRemindAt200() {
        buttons("Add a repayment", "Remind", 2f)
        listOf("Add a repayment", "Remind").forEach { part(it).assertWhole() }
    }

    /** Short ones stay beside each other at every size. */
    @Test fun shortOnesStayBesideAt200() {
        buttons("Edit", "Delete", 2f)
        assertEquals(at("Edit").center.y, at("Delete").center.y, 1f)
        assertTrue(at("Edit").right < at("Delete").left)
    }

    // ---- Lent | Borrowed ----

    private fun toggle(width: Dp, fontScale: Float, locked: Boolean) = show(width, fontScale) {
        SegmentedToggle(
            left = "Lent",
            right = "Borrowed",
            selected = SegmentedToggleSide.Right,
            onSelectedChange = {},
            fullWidth = true,
            locked = "Borrowed, this can't be changed".takeIf { locked },
        )
    }

    private fun assertBothWhole() {
        // Locked, the toggle is one node to a screen reader; its words are drawn all the same.
        listOf("Lent", "Borrowed").forEach { part(it).assertWhole() }
        assertTrue(at("Lent").right < at("Borrowed").left)
    }

    @Test fun theToggleAsDrawn() {
        toggle(328.dp, 1f, locked = false)
        assertBothWhole()
        val quarter = px(328.dp) / 4
        assertEquals("in the middle of its half", quarter, at("Lent").center.x, px(4.dp))
        assertEquals("in the middle of its half", quarter * 3, at("Borrowed").center.x, px(4.dp))
    }

    @Test fun theLockedToggleAt200() {
        toggle(328.dp, 2f, locked = true)
        assertBothWhole()
    }

    @Test fun theToggleOnANarrowPhoneAt200() {
        toggle(288.dp, 2f, locked = false)
        assertBothWhole()
    }

    // ---- Category | People | Time ----

    private val views = listOf("Category", "People", "Time")

    private fun three(width: Dp, fontScale: Float) =
        show(width, fontScale) { SegmentedToggleThree(labels = views, selected = 0, onSelect = {}) }

    private fun assertAllThreeWhole(width: Dp) {
        views.forEach { part(it).assertWhole() }
        views.zipWithNext().forEach { (one, next) -> assertTrue("$one is before $next", at(one).right < at(next).left) }
        assertTrue("inside the track", at("Category").left > 0 && at("Time").right < px(width))
    }

    @Test fun theThreeTabsAsDrawn() {
        three(328.dp, 1f)
        assertAllThreeWhole(328.dp)
        val sixth = px(328.dp - 11.dp) / 6
        views.forEachIndexed { i, view -> assertEquals("$view in the middle of its third", px(5.5.dp) + sixth * (2 * i + 1), at(view).center.x, 2f) }
    }

    /** Statistics on a phone 360 wide: "Category" was cut from 130% on, and "People" too at 200%. */
    @Test fun theThreeTabsAt130() {
        three(328.dp, 1.3f)
        assertAllThreeWhole(328.dp)
    }

    @Test fun theThreeTabsAt150() {
        three(328.dp, 1.5f)
        assertAllThreeWhole(328.dp)
    }

    @Test fun theThreeTabsAt180() {
        three(328.dp, 1.8f)
        assertAllThreeWhole(328.dp)
    }

    @Test fun theThreeTabsAt200() {
        three(328.dp, 2f)
        assertAllThreeWhole(328.dp)
    }

    /** On a phone 411 wide. */
    @Test fun theThreeTabsOnAWidePhoneAt200() {
        three(379.dp, 2f)
        assertAllThreeWhole(379.dp)
    }

    // ---- A banner with Undo ----

    private val title = "Counted as income"
    private val subtitle = "₹1,24,500 is in November's income now."

    private fun banner(width: Dp, fontScale: Float) = show(width, fontScale) {
        Banner(title = title, subtitle = subtitle, icon = AppIcon.CheckCircle, tone = BannerTone.Plain) {
            AppButton(label = "Undo", onClick = {}, style = ButtonStyle.Secondary, size = ButtonSize.Medium)
        }
    }

    @Test fun theBannerAsDrawn() {
        banner(328.dp, 1f)
        listOf(title, subtitle, "Undo").forEach { part(it).assertWhole() }
        assertTrue("Undo at the end", at("Undo").left > at(title).right)
        assertEquals("in the middle", compose.onNodeWithTag("box").fetchSemanticsNode().boundsInRoot.center.y, at("Undo").center.y, px(4.dp))
    }

    private fun assertUndoUnder() {
        listOf(title, subtitle, "Undo").forEach { part(it).assertWhole() }
        assertTrue("Undo under the words", at("Undo").top > at(subtitle).bottom)
    }

    @Test fun theBannerAt200() {
        banner(328.dp, 2f)
        assertUndoUnder()
    }

    @Test fun theBannerOnANarrowPhoneAt200() {
        banner(288.dp, 2f)
        assertUndoUnder()
    }
}
