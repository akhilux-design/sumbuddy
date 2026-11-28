package com.expenses.app.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A tab's overlay is drawn over its whole [MainScaffold], the dock included, and leaves no trace when it goes. */
@RunWith(RobolectricTestRunner::class)
class TabOverlayTest {
    @get:Rule
    val compose = createComposeRule()

    private var overlay by mutableStateOf(true)
    private var modal by mutableStateOf(true)

    private fun show() {
        compose.setContent {
            AppTheme(dark = false) {
                MainScaffold(active = MainTab.Home, onSelect = {}) {
                    Text("Page")
                    if (overlay) {
                        TabOverlay(modal = modal) {
                            Box(Modifier.fillMaxSize()) { Text("Sheet") }
                        }
                    }
                }
            }
        }
    }

    @Test fun aModalOverlayHidesThePageAndTheDockFromScreenReaders() {
        show()

        compose.onNodeWithText("Sheet").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("Page").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithContentDescription("Groups").fetchSemanticsNodes().size)
    }

    @Test fun anOverlayThatIsNotModalLeavesThemReadable() {
        modal = false
        show()

        compose.onNodeWithText("Sheet").assertIsDisplayed()
        compose.onNodeWithText("Page").assertIsDisplayed()
        compose.onNodeWithContentDescription("Groups").assertIsDisplayed()
    }

    @Test fun theOverlayGoesWithTheScreenThatSetIt() {
        show()

        overlay = false
        compose.waitForIdle()

        assertEquals(0, compose.onAllNodesWithText("Sheet").fetchSemanticsNodes().size)
        compose.onNodeWithText("Page").assertIsDisplayed()
        compose.onNodeWithContentDescription("Groups").assertIsDisplayed()
    }
}
