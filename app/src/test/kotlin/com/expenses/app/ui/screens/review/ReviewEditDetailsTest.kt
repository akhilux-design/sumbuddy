package com.expenses.app.ui.screens.review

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
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Edit details on Review payments (v0.3.3 design 08 to 11, `scope.md` item 7): the sheet edits a draft, Save writes it
 * without deciding the payment, an Add after Save adds the edited payment, Cancel changes nothing, Undo keeps edits,
 * and the sheet closes when its payment is decided elsewhere.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewEditDetailsTest {
    private val test = TestDatabase()
    private val repo = test.expenses
    private val folder: File = Files.createTempDirectory("review-edit").toFile()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** The database first: its last reads go on into Main, which must not be taken back meanwhile. */
    @After fun tearDown() {
        test.close()
        Dispatchers.resetMain()
        folder.deleteRecursively()
    }

    private fun TestScope.store() =
        ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })

    private fun TestScope.viewModel(
        savedState: SavedStateHandle = SavedStateHandle(),
        store: ReviewSessionStore = store(),
    ): ReviewPaymentsViewModel = ReviewPaymentsViewModel(repo, test.clock, store, backgroundScope, savedState)

    private fun debit(amountMinor: Long, at: Instant, payee: String? = "Swiggy", note: String? = null) = Expense(
        amountMinor = amountMinor,
        direction = Direction.DEBIT,
        counterparty = payee,
        category = Category.FOOD,
        occurredAt = at,
        source = ExpenseSource.SMS,
        status = ExpenseStatus.DETECTED,
        paidWith = PaidWith.UPI,
        smsReceivedAt = at,
        note = note,
    )

    private val ReviewPaymentsUiState.edit: ReviewEdit? get() = (this as? ReviewPaymentsUiState.Reviewing)?.edit

    private suspend fun ReviewPaymentsViewModel.awaitCard(match: (ReviewCard) -> Boolean): ReviewPaymentsUiState.Reviewing =
        state.first { it is ReviewPaymentsUiState.Reviewing && match(it.card) } as ReviewPaymentsUiState.Reviewing

    private suspend fun ReviewPaymentsViewModel.awaitSheet(): ReviewEdit = state.first { it.edit != null }.edit!!

    private suspend fun ReviewPaymentsViewModel.awaitNoSheet(): ReviewPaymentsUiState.Reviewing =
        state.first { it is ReviewPaymentsUiState.Reviewing && it.edit == null } as ReviewPaymentsUiState.Reviewing

    @Test fun theCardShowsFamilyAndTheNoteOnlyWhenSet() = runTest {
        val plain = repo.insert(debit(10_000, nov(9)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }

        val card = vm.awaitCard { it.id == plain }.card
        assertEquals(ExpenseScope.ME, card.scope)
        assertNull(card.note)

        // A "Do this every time" rule made it wait as Family, and it has a note: both show on the card.
        test.db.expenseDao().update(repo.get(plain)!!.copy(scope = ExpenseScope.FAMILY, note = "Friday dinner"))
        val shown = vm.awaitCard { it.id == plain && it.scope == ExpenseScope.FAMILY }.card
        assertEquals("Friday dinner", shown.note)
    }

    @Test fun saveEditsThePaymentWithoutDecidingIt() = runTest {
        val a = repo.insert(debit(45_000, nov(9)))
        val b = repo.insert(debit(20_000, nov(10)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitCard { it.id == a }

        vm.onEvent(ReviewPaymentsEvent.OpenEdit(a))
        val sheet = vm.awaitSheet()
        // The sheet starts from the payment as it is, with "Do this every time" off.
        assertEquals(a, sheet.card.id)
        assertEquals("Swiggy", sheet.payee)
        assertEquals(Category.FOOD, sheet.category)
        assertEquals(ExpenseScope.ME, sheet.scope)
        assertEquals("", sheet.note)
        assertFalse(sheet.alwaysThisCategory)

        vm.onEvent(ReviewPaymentsEvent.EditPayee("Swiggy Instamart"))
        vm.onEvent(ReviewPaymentsEvent.EditCategory(Category.GROCERIES))
        vm.onEvent(ReviewPaymentsEvent.EditScope(ExpenseScope.FAMILY))
        vm.onEvent(ReviewPaymentsEvent.EditNote("Friday dinner"))
        val edited = vm.state.first { it.edit?.note == "Friday dinner" }.edit!!
        assertEquals("Swiggy Instamart", edited.payee)
        assertEquals(Category.GROCERIES, edited.category)
        assertEquals(ExpenseScope.FAMILY, edited.scope)
        // Nothing is stored before Save.
        assertEquals(Category.FOOD, repo.get(a)!!.category)

        vm.onEvent(ReviewPaymentsEvent.SaveEdit)
        val card = vm.awaitCard { it.id == a && it.note == "Friday dinner" }
        assertNull(card.edit)
        assertEquals("Swiggy Instamart", card.card.payee)
        assertEquals(Category.GROCERIES, card.card.category)
        assertEquals(ExpenseScope.FAMILY, card.card.scope)
        // Still the same card, still waiting: Save does not add it, and the run did not move on.
        assertEquals(1, card.position)
        assertEquals(2, card.total)
        val row = repo.get(a)!!
        assertEquals(ExpenseStatus.DETECTED, row.status)
        assertEquals(45_000L, row.amountMinor)
        assertEquals(ExpenseStatus.DETECTED, repo.get(b)!!.status)
        // No rule was made: "Do this every time" was off.
        assertEquals(ExpenseScope.ME, repo.guessScope("Swiggy Instamart"))
    }

    @Test fun anAddRightAfterSaveAddsTheEditedPaymentAndUndoKeepsTheEdit() = runTest {
        val a = repo.insert(debit(45_000, nov(9)))
        val b = repo.insert(debit(20_000, nov(10)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitCard { it.id == a }

        vm.onEvent(ReviewPaymentsEvent.OpenEdit(a))
        vm.awaitSheet()
        vm.onEvent(ReviewPaymentsEvent.EditCategory(Category.TRAVEL))
        vm.onEvent(ReviewPaymentsEvent.EditScope(ExpenseScope.FAMILY))
        vm.onEvent(ReviewPaymentsEvent.SaveEdit)
        // Decided at once, before the edit's write is seen: the writes keep their order.
        vm.onEvent(ReviewPaymentsEvent.Decide(a, ReviewDecision.Add))
        vm.awaitCard { it.id == b }

        repo.observe(a).first { it?.expense?.status == ExpenseStatus.ADDED }
        val added = repo.get(a)!!
        assertEquals(Category.TRAVEL, added.category)
        assertEquals(ExpenseScope.FAMILY, added.scope)

        // Undo puts it back to waiting with the edit; it is not taken back. (The card shows at once from the copy taken
        // when it was decided, here before the edit was read back, then from the database.)
        vm.onEvent(ReviewPaymentsEvent.Undo)
        repo.observe(a).first { it?.expense?.status == ExpenseStatus.DETECTED }
        assertEquals(Category.TRAVEL, repo.get(a)!!.category)
        assertEquals(ExpenseScope.FAMILY, repo.get(a)!!.scope)
        val back = vm.awaitCard { it.id == a && it.category == Category.TRAVEL }.card
        assertEquals(ExpenseScope.FAMILY, back.scope)
    }

    @Test fun cancelChangesNothing() = runTest {
        val a = repo.insert(debit(45_000, nov(9), note = "Lunch"))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitCard { it.id == a }

        vm.onEvent(ReviewPaymentsEvent.OpenEdit(a))
        assertEquals("Lunch", vm.awaitSheet().note)
        vm.onEvent(ReviewPaymentsEvent.EditNote("Dinner"))
        vm.onEvent(ReviewPaymentsEvent.EditCategory(Category.FUN))
        vm.state.first { it.edit?.note == "Dinner" }
        vm.onEvent(ReviewPaymentsEvent.CancelEdit)

        val card = vm.awaitNoSheet().card
        assertEquals("Lunch", card.note)
        assertEquals(Category.FOOD, card.category)
        val row = repo.get(a)!!
        assertEquals("Lunch", row.note)
        assertEquals(Category.FOOD, row.category)

        // Opened again, it starts from the payment, not from the cancelled draft.
        vm.onEvent(ReviewPaymentsEvent.OpenEdit(a))
        assertEquals("Lunch", vm.awaitSheet().note)
    }

    @Test fun doThisEveryTimeRemembersTheCategoryAndFamily() = runTest {
        val a = repo.insert(debit(45_000, nov(9)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitCard { it.id == a }

        vm.onEvent(ReviewPaymentsEvent.OpenEdit(a))
        vm.awaitSheet()
        vm.onEvent(ReviewPaymentsEvent.EditCategory(Category.FUN))
        vm.onEvent(ReviewPaymentsEvent.EditScope(ExpenseScope.FAMILY))
        vm.onEvent(ReviewPaymentsEvent.EditAlways(true))
        vm.state.first { it.edit?.alwaysThisCategory == true }
        vm.onEvent(ReviewPaymentsEvent.SaveEdit)
        vm.awaitCard { it.id == a && it.category == Category.FUN }

        assertEquals(Category.FUN, repo.guessCategory("Swiggy"))
        assertEquals(ExpenseScope.FAMILY, repo.guessScope("Swiggy"))
        assertEquals(ExpenseStatus.DETECTED, repo.get(a)!!.status)
    }

    @Test fun theSheetClosesWhenItsPaymentIsAddedElsewhere() = runTest {
        val a = repo.insert(debit(45_000, nov(9)))
        val b = repo.insert(debit(20_000, nov(10)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitCard { it.id == a }
        vm.onEvent(ReviewPaymentsEvent.OpenEdit(a))
        vm.awaitSheet()
        vm.onEvent(ReviewPaymentsEvent.EditNote("Dinner"))

        // Added from its notification while the sheet is open.
        repo.addWaiting(listOf(a))

        val shown = vm.awaitCard { it.id == b }
        assertNull(shown.edit)
        // A Save that comes too late does nothing to the added payment.
        vm.onEvent(ReviewPaymentsEvent.SaveEdit)
        assertNull(repo.get(a)!!.note)
        assertEquals(ExpenseStatus.ADDED, repo.get(a)!!.status)
        // The card that took its place was not touched either.
        assertNull(repo.get(b)!!.note)
    }

    @Test fun anOpenSheetComesBackAfterAndroidStoppedTheApp() = runTest {
        val a = repo.insert(debit(45_000, nov(9)))
        val savedState = SavedStateHandle()
        val store = store()
        val first = viewModel(savedState, store)
        backgroundScope.launch { first.state.collect {} }
        first.awaitCard { it.id == a }
        first.onEvent(ReviewPaymentsEvent.OpenEdit(a))
        first.awaitSheet()
        first.onEvent(ReviewPaymentsEvent.EditNote("Friday dinner"))
        first.onEvent(ReviewPaymentsEvent.EditScope(ExpenseScope.FAMILY))
        first.state.first { it.edit?.scope == ExpenseScope.FAMILY }

        // A new ViewModel made from what was kept.
        val second = viewModel(SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) }), store)
        backgroundScope.launch { second.state.collect {} }
        val sheet = second.awaitSheet()
        assertEquals(a, sheet.card.id)
        assertEquals("Friday dinner", sheet.note)
        assertEquals(ExpenseScope.FAMILY, sheet.scope)
        assertTrue(sheet.payee == "Swiggy")
    }

    @Test fun anEditCannotOpenForAPaymentThatIsNotOnTheStack() = runTest {
        val a = repo.insert(debit(45_000, nov(9)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitCard { it.id == a }

        vm.onEvent(ReviewPaymentsEvent.OpenEdit(999))
        vm.onEvent(ReviewPaymentsEvent.EditNote("x"))

        assertNull(vm.state.value.edit)
    }
}
