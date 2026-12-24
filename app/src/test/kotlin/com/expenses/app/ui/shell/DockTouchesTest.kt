package com.expenses.app.ui.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * W12 review, BW12-9 (build/keep/v1.0.0/questions.md): the dock keeps every touch on it. A tap a little beside an item, in
 * the space between two or on the dock's rim, does nothing; before, it opened the row of the page that lies under the
 * dock. Beside and above the dock the page is touched as ever. At mdpi one px is one dp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-mdpi")
class DockTouchesTest {
    @get:Rule
    val compose = createComposeRule()

    private var page = 0
    private val tapped = mutableListOf<MainTab>()

    private fun show() = compose.setContent {
        AppTheme(dark = false, reducedMotion = true) {
            MainScaffold(active = MainTab.Home, onSelect = { tapped += it }) {
                Box(Modifier.fillMaxSize().clickable { page += 1 })
            }
        }
    }

    private fun items(): List<Rect> = compose
        .onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        .fetchSemanticsNodes().map { it.boundsInRoot }

    private fun tap(x: Float, y: Float) {
        compose.onRoot().performTouchInput { click(Offset(x, y)) }
        compose.waitForIdle()
    }

    @Test fun aTapBetweenTheItemsOrOnTheRimDoesNothing() {
        show()
        val items = items()
        val middle = items.first().center.y
        items.zipWithNext { a, b -> tap((a.right + b.left) / 2, middle) }
        tap(items.first().left - 5f, middle)
        tap(items.last().right + 5f, middle)
        tap(180f, items.first().top - 5f)
        tap(180f, items.first().bottom + 5f)
        assertEquals("the page under the dock", 0, page)
        assertEquals("no tab either", emptyList<MainTab>(), tapped)
    }

    @Test fun theItemsTakeTheirTaps() {
        show()
        items().forEach { tap(it.center.x, it.center.y) }
        assertEquals(MainTab.entries.toList(), tapped)
        assertEquals(0, page)
    }

    @Test fun besideAndAboveTheDockThePageIsTouched() {
        show()
        val items = items()
        // The dock begins 9.5 before its first item, and 9.5 above it.
        tap(items.first().left - 13f, items.first().center.y)
        tap(items.last().right + 13f, items.first().center.y)
        tap(180f, items.first().top - 13f)
        assertEquals(3, page)
        assertEquals(emptyList<MainTab>(), tapped)
    }
}
