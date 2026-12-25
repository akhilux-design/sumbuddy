package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Delete this expense?" says that the bank message stays on the phone only for a payment read from a bank's SMS (W14 review,
 * BW14-18, BW14-22): one read from a notification has none, as a typed one, on the person's own month and in the family's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class DeleteQuestionWordsTest {
    @get:Rule
    val compose = createComposeRule()

    private val swiggy = (PaymentSamples.expenseDetail as ExpenseDetailUiState.Shown).copy(confirmingDelete = true)
    private var state by mutableStateOf(swiggy)

    private fun assertAsks(body: String) {
        compose.waitForIdle()
        compose.onNode(hasText(body) and hasAnyAncestor(isDialog()), useUnmergedTree = true).assertExists()
    }

    @Test fun onlyABankSmsStaysOnThePhone() {
        compose.setContent { AppTheme(dark = false, reducedMotion = true) { ExpenseDetailScreen(state = state, onEvent = {}) } }
        val sms = swiggy.details.copy(source = ExpenseSource.SMS, app = null)
        val sources = listOf(
            "a bank SMS" to sms,
            "Gmail" to sms.copy(app = PaymentApps.of(PaymentApps.GMAIL)),
            "Google Pay" to sms.copy(app = PaymentApps.of("com.google.android.apps.nbu.paisa.user")),
            "typed" to sms.copy(source = ExpenseSource.MANUAL),
        )
        for ((name, details) in sources) {
            val stays = if (name == "a bank SMS") " The bank message stays on your phone." else ""
            state = swiggy.copy(details = details.copy(inFamilyMonth = false))
            assertAsks("It will not count in November any more.$stays")
            state = swiggy.copy(details = details.copy(inFamilyMonth = true))
            assertAsks("It will not count in November or in the family month any more.$stays")
        }
    }
}
