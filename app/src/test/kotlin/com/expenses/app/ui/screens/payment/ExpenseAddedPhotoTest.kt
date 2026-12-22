package com.expenses.app.ui.screens.payment

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.theme.AppTheme
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Expense added after Keep this photo (1.0.0 part F4, build/keep/v1.0.0/spec-F.md b9, CL-4; S15; not drawn): a photo
 * that could not be kept is told under the row, with "this phone is full" when that is why.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class ExpenseAddedPhotoTest {
    @get:Rule
    val compose = createComposeRule()

    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private val apollo = ExpenseAddedUiState.Shown(
        expenseId = 1,
        merchant = "Apollo Pharmacy",
        payeeWording = PayeeWording.FOR,
        amountMinor = 61_240,
        category = Category.MEDICAL,
        account = null,
        paidWith = PaidWith.CASH,
        scope = ExpenseScope.ME,
        month = YearMonth.of(2026, 11),
        monthTotalMinor = 1_869_000,
    )

    private fun show(state: ExpenseAddedUiState) {
        compose.setContent { AppTheme(dark = false, reducedMotion = true) { ExpenseAddedScreen(state = state, onEvent = {}) } }
    }

    @Test fun theRouteFlagsReachTheScreenState() = runTest {
        val id = test.expenses.addManual(61_240, "Apollo Pharmacy", Category.MEDICAL)
        val full = viewModels.keep { ExpenseAddedViewModel(id, test.expenses, test.clock, photoNotKept = true, phoneFull = true) }
        backgroundScope.launch { full.state.collect {} }
        val shown = full.state.first { it is ExpenseAddedUiState.Shown } as ExpenseAddedUiState.Shown
        assertTrue(shown.photoNotKept)
        assertTrue(shown.phoneFull)

        val kept = viewModels.keep { ExpenseAddedViewModel(id, test.expenses, test.clock) }
        backgroundScope.launch { kept.state.collect {} }
        val plain = kept.state.first { it is ExpenseAddedUiState.Shown } as ExpenseAddedUiState.Shown
        assertFalse(plain.photoNotKept)
        assertFalse(plain.phoneFull)
    }

    @Test fun aFullPhoneIsNamed() {
        show(apollo.copy(photoNotKept = true, phoneFull = true))
        compose.onNodeWithText("The photo could not be kept: this phone is full.").assertExists()
    }

    @Test fun anyOtherReasonIsToldWithoutOne() {
        show(apollo.copy(photoNotKept = true))
        compose.onNodeWithText("The photo could not be kept.").assertExists()
        compose.onNodeWithText("The photo could not be kept: this phone is full.").assertDoesNotExist()
    }

    @Test fun aKeptPhotoOrNoneSaysNothing() {
        show(apollo)
        compose.onNodeWithText("The photo could not be kept.").assertDoesNotExist()
        compose.onNodeWithText("The photo could not be kept: this phone is full.").assertDoesNotExist()
    }
}
