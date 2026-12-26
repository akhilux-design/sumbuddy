package com.expenses.app.ui.screens.review

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * App follow-up 2 on Review payments: the Edit payment sheet of a card bill payment (not drawn; 97's card) has no Count
 * it in, its chips stay on one line, "Do this every time" names no Family, and Save keeps the payment and its rule Just
 * me; the card of a card bill payment never says "Count it in · Family". On a 360dp phone, with real fonts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h2000dp")
class ReviewCardBillEditTest {
    @get:Rule
    val compose = createComposeRule()

    private val test = TestDatabase()
    private val repo = test.expenses
    private val folder: File = Files.createTempDirectory("review-card-bill").toFile()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** The database first: its last reads go on into Main, which must not be taken back meanwhile. */
    @After fun tearDown() {
        test.close()
        Dispatchers.resetMain()
        folder.deleteRecursively()
    }

    private fun show(state: ReviewPaymentsUiState) {
        compose.setContent { AppTheme(dark = false) { ReviewPaymentsScreen(state = state, onEvent = {}, reduceMotion = true) } }
    }

    private fun top(text: String): Float = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top.value

    @Test fun theSheetHasNoCountItInOrFamilyAndKeepsTheChipsOnOneLine() {
        show(ReviewPaymentsSamples.editCardBillPayment)
        compose.onAllNodesWithContentDescription("Count it in").assertCountEquals(0)
        compose.onAllNodesWithText("Just me").assertCountEquals(0)
        compose.onAllNodesWithText("Family").assertCountEquals(0)
        compose.onNodeWithText("HDFC Millennia ••2217 is always Card bill").assertIsDisplayed()
        listOf("Card bill", "Food", "More").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        assertEquals(top("Card bill"), top("More"), 0.5f)
    }

    @Test fun theCardOfACardBillPaymentNeverSaysFamily() {
        show(ReviewPaymentsSamples.editCardBillPayment.copy(edit = null))
        compose.onNodeWithText("Edit details").assertIsDisplayed()
        compose.onAllNodesWithText("Count it in", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("Family").assertCountEquals(0)
    }

    @Test fun theEditPaymentSheetSavesACardBillPaymentJustMe() = runTest {
        val id = waiting(Category.CARD_BILL, "HDFC Millennia ••2217")
        val store = ReviewSessionStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") },
        )
        val vm = ReviewPaymentsViewModel(repo, test.clock, store, backgroundScope, SavedStateHandle())
        backgroundScope.launch { vm.state.collect {} }
        vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.card?.id == id }

        vm.onEvent(ReviewPaymentsEvent.OpenEdit(id))
        vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.edit != null }
        vm.onEvent(ReviewPaymentsEvent.EditAlways(true))
        vm.onEvent(ReviewPaymentsEvent.EditNote("October bill"))
        vm.onEvent(ReviewPaymentsEvent.SaveEdit)
        vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.let { r -> r.edit == null && r.card.note == "October bill" } == true }

        val row = repo.get(id)!!
        assertEquals(ExpenseStatus.DETECTED, row.status)
        assertEquals(ExpenseScope.ME, row.scope)
        assertEquals(ExpenseScope.ME, repo.guessScope("HDFC Millennia ••2217"))
    }

    /** A payment waiting in [category] as Family, as a "Do this every time" rule with Family leaves one. */
    private suspend fun waiting(category: Category, payee: String): Long = repo.insert(
        Expense(
            amountMinor = 2_430_000,
            direction = Direction.DEBIT,
            counterparty = payee,
            category = category,
            scope = ExpenseScope.FAMILY,
            occurredAt = nov(18),
            source = ExpenseSource.SMS,
            status = ExpenseStatus.DETECTED,
            paidWith = PaidWith.BANK_TRANSFER,
            smsReceivedAt = nov(18),
        ),
    )
}
