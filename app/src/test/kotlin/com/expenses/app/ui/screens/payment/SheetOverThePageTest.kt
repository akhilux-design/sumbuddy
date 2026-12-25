package com.expenses.app.ui.screens.payment

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.expenses.app.ui.screens.lend.AddLoanScreen
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.stats.StatsSamples
import com.expenses.app.ui.screens.stats.StatsScreen
import com.expenses.app.ui.theme.AppTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * While a sheet is open over a page, Back closes it (W14 review, BW14-28) and screen readers see only the sheet (BW14-29): not
 * the page under its scrim, whose buttons a tap does not reach.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp")
class SheetOverThePageTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) =
        compose.setContent { AppTheme(dark = false, reducedMotion = true) { content() } }

    /** As a screen reader finds them: the merged tree, where what is hidden from it is not. */
    private fun assertReads(sheet: String, never: List<String>) {
        compose.onNode(hasText(sheet) and !hasAnyDescendant(hasText(sheet))).assertExists()
        never.forEach { compose.onNode(hasText(it)).assertDoesNotExist() }
    }

    private val events = mutableListOf<ExpenseDetailEvent>()
    private val forex = (PaymentSamples.expenseDetail as ExpenseDetailUiState.Shown).copy(moveTo = listOf("USD", "EUR"))

    @Test fun backClosesMovedToWhichCurrency() {
        show { ExpenseDetailScreen(state = forex.copy(choosingMoveTo = true), onEvent = { events += it }) }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.DismissMoveTo), events)
        assertFalse("the page stays", compose.activity.isFinishing)
    }

    @Test fun withNoSheetBackIsThePages() {
        show { ExpenseDetailScreen(state = forex, onEvent = { events += it }) }
        assertFalse(compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
        compose.onNode(hasText("Edit")).assertExists()
    }

    @Test fun movedToWhichCurrency() {
        show { ExpenseDetailScreen(state = forex.copy(choosingMoveTo = true), onEvent = {}) }
        assertReads("Moved to which currency?", never = listOf("Edit", "Moved to another currency", "Swiggy"))
    }

    @Test fun cameIntoYourBank() {
        show { AddLoanScreen(state = LendSamples.addLoanMoneyIn, onEvent = {}, focusAmount = false) }
        assertReads("Money in of the last 30 days, not yet linked to a loan.", never = listOf("Add loan", "Add a loan", "Borrowed"))
    }

    @Test fun fillInFromAPhotoOverAddExpense() {
        val form = AddExpenseUiState.empty(LocalDate.of(2026, 11, 16)).copy(canTakePhoto = true, sheet = PhotoSheetKind.Choose)
        show { AddExpenseScreen(state = form, onEvent = {}, focusAmount = false) }
        assertReads("Take a photo", never = listOf("Add expense", "Add to November", "Split this"))
    }

    @Test fun theSheetsOfStatistics() {
        show { StatsScreen(state = StatsSamples.exportSheet) }
        assertReads("Save to Downloads", never = listOf("Statistics", "This month"))
    }
}
