package com.expenses.app.ui.screens.payment

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.ui.theme.AppTheme
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * F 159 (design/spec/README.md, W3 deep review): at the end of Add expense, COUNT IT IN sits over its Just me and Family
 * chips, 12 above them, as the design draws it; never drawn under them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class AddExpenseCountItInTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun countItInSitsOverItsChips() {
        val state = AddExpenseUiState.empty(LocalDate.of(2026, 11, 16)).copy(scope = ExpenseScope.FAMILY)
        compose.setContent { AppTheme(dark = false) { AddExpenseScreen(state = state, onEvent = {}, focusAmount = false) } }

        val label = compose.onNodeWithText("COUNT IT IN", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val justMe = compose.onNode(hasText("Just me") and hasClickAction()).getUnclippedBoundsInRoot()
        val family = compose.onNode(hasText("Family") and hasClickAction()).getUnclippedBoundsInRoot()

        assertTrue("the label ends at ${label.bottom}, Just me starts at ${justMe.top}", label.bottom <= justMe.top + TOLERANCE)
        assertTrue("the label ends at ${label.bottom}, Family starts at ${family.top}", label.bottom <= family.top + TOLERANCE)
    }

    private companion object {
        val TOLERANCE: Dp = 1.dp
    }
}
