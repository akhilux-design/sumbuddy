package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.BuiltInNames
import com.expenses.app.data.repository.CustomCategoryRepository
import com.expenses.app.data.repository.CustomCategorySave
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_PRIYA
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.data.GroupExpenseDraft
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import com.expenses.splits.SplitMethod
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Change the others too (v0.3.3 76 to 78; flow lane 05, suggestion 3): after a category change on Expense detail, the
 * payee's older payments of the person's own are offered the new category; Move all, its bar and Undo; Only this one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChangeTheOthersTooTest {
    private val env = GroupsTestEnv()
    private val categories = CustomCategoryRepository(env.db.customCategoryDao(), env.db.categoryRuleDao(), env.transactions) {
        BuiltInNames
    }
    private val everyone = mapOf<String, Long?>(M_ME to null, M_RAHUL to null, M_PRIYA to null)

    /** The waits the bar's time limit asked for, and the gate that ends them. */
    private val slept = CopyOnWriteArrayList<Long>()
    private val timeUp = Channel<Unit>(Channel.UNLIMITED)

    private var nextSms = 1L

    /** Cleared before Main is reset, so no ViewModel's reads go on into the next test. */
    private val viewModels = ClearedViewModels()

    /**
     * Main is one thread that also runs the test, as in the app: with an unconfined Main each read goes on on the database's
     * thread that answered it, and what follows from it runs beside the test.
     */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
    }

    /** A payment of ₹620 to [payee] on [day] Nov; returns its id. */
    private suspend fun paid(
        day: Int,
        payee: String? = "Apollo Pharmacy",
        category: Category = Category.OTHER,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        direction: Direction = Direction.DEBIT,
        source: ExpenseSource = ExpenseSource.SMS,
        custom: Long? = null,
        vpa: String? = null,
    ): Long = env.expenses.insert(
        Expense(
            amountMinor = 62_000, direction = direction, counterparty = payee, counterpartyVpa = vpa, category = category,
            occurredAt = nov(day, 9, 12), source = source, status = status, smsId = nextSms++,
            smsReceivedAt = nov(day, 9, 12), customCategoryId = custom,
        ),
    )

    private suspend fun own(name: String, icon: String = "heart"): CustomCategory {
        val id = (categories.save(null, name, icon) as CustomCategorySave.Saved).id
        return categories.get(id)!!
    }

    private fun TestScope.detail(expenseId: Long, undoTimeout: Long? = 6_000): ExpenseDetailViewModel {
        val vm = viewModels.keep {
            ExpenseDetailViewModel(
                expenseId, env.expenses, env.groups, env.clock, SavedStateHandle(),
                customCategories = categories.observeAll(),
                undoTimeout = { undoTimeout },
                sleep = { millis ->
                    slept += millis
                    timeUp.receive()
                },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun ExpenseDetailViewModel.does(event: ExpenseDetailEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun ExpenseDetailViewModel.shown(check: (ExpenseDetailUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpenseDetailUiState.Shown && check(it) } as ExpenseDetailUiState.Shown

    private suspend fun ExpenseDetailViewModel.offer(): SamePayeeOffer = shown { it.samePayee != null }.samePayee!!

    /** True when no question comes in a short while of real time (Room answers on its own threads). */
    private suspend fun ExpenseDetailViewModel.asksNothing(): Boolean = withContext(Dispatchers.Default) {
        withTimeoutOrNull(QUIET_MILLIS) { state.first { (it as? ExpenseDetailUiState.Shown)?.samePayee != null } }
    } == null

    private suspend fun choiceOf(id: Long): CategoryChoice = env.expenses.get(id)!!.categoryChoice

    @Test fun aCategoryChangeAsksAboutTheOlderPaymentsOfTheSamePayee() = runTest {
        val older = listOf(paid(1), paid(3, payee = "APOLLO PHARMACY"), paid(5), paid(7, payee = "Apollo  Pharmacy."), paid(9))
        // Left out: a newer one, one that waits, one ignored, money in, another payee, and the same payee with no name.
        paid(20)
        paid(4, status = ExpenseStatus.DETECTED)
        paid(4, status = ExpenseStatus.IGNORED)
        paid(4, direction = Direction.CREDIT)
        paid(4, payee = "Apollo Hospital")
        paid(4, payee = null, vpa = "apollo@okicici")
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()

        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))

        val offer = vm.offer()
        assertEquals(
            SamePayeeOffer(
                payee = "Apollo Pharmacy",
                count = 5,
                target = CategoryChoice(Category.MEDICAL),
                now = CategoryChoice(Category.OTHER),
                still = true,
            ),
            offer,
        )
        assertEquals(CategoryChoice(Category.MEDICAL), choiceOf(payment))
        // Nothing else moved yet.
        older.forEach { assertEquals(CategoryChoice(Category.OTHER), choiceOf(it)) }
    }

    @Test fun choosingOnChooseCategoryAsksThroughTheCaller() = runTest {
        paid(2, category = Category.SHOPPING)
        val payment = paid(16)
        env.expenses.setCategory(payment, Category.MEDICAL)
        val vm = detail(payment)
        vm.shown()

        vm.does(ExpenseDetailEvent.CategoryChanged(from = CategoryChoice(Category.OTHER)))

        // One older payment, in a category other than the one this payment left (78).
        val offer = vm.offer()
        assertEquals(1, offer.count)
        assertEquals(CategoryChoice(Category.SHOPPING), offer.now)
        assertEquals(false, offer.still)
    }

    @Test fun moveAllMovesThemAndUndoPutsEachBackInItsOwnCategory() = runTest {
        val pets = own("Pets", "pet")
        val other = paid(1)
        val shopping = paid(2, category = Category.SHOPPING)
        val petsOne = paid(3, custom = pets.id)
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        val offer = vm.offer()
        // In several categories: no single one to name.
        assertEquals(3, offer.count)
        assertNull(offer.now)

        vm.does(ExpenseDetailEvent.MoveOthers)

        val moved = vm.shown { it.moved != null }
        assertEquals(MovedOthers(3, CategoryChoice(Category.MEDICAL)), moved.moved)
        assertNull(moved.samePayee)
        assertEquals(listOf(6_000L), slept)
        waitFor { listOf(other, shopping, petsOne).all { choiceOf(it) == CategoryChoice(Category.MEDICAL) } }

        vm.does(ExpenseDetailEvent.UndoMove)

        vm.shown { it.moved == null }
        waitFor { choiceOf(other) == CategoryChoice(Category.OTHER) }
        waitFor { choiceOf(shopping) == CategoryChoice(Category.SHOPPING) }
        waitFor { choiceOf(petsOne) == CategoryChoice.custom(pets.id) }
        // This payment keeps its new category.
        assertEquals(CategoryChoice(Category.MEDICAL), choiceOf(payment))
    }

    @Test fun onlyThisOneChangesNothingElseAndShowsNoBar() = runTest {
        val older = paid(1)
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        vm.offer()

        vm.does(ExpenseDetailEvent.OnlyThisOne)

        val shown = vm.shown { it.samePayee == null }
        assertNull(shown.moved)
        assertEquals(CategoryChoice(Category.OTHER), choiceOf(older))
        assertTrue(slept.isEmpty())
    }

    @Test fun theBarGoesWhenItsTimeIsUpAndThePaymentsStayMoved() = runTest {
        val older = paid(1)
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        vm.offer()
        vm.does(ExpenseDetailEvent.MoveOthers)
        vm.shown { it.moved != null }

        timeUp.send(Unit)

        vm.shown { it.moved == null }
        waitFor { choiceOf(older) == CategoryChoice(Category.MEDICAL) }
    }

    @Test fun withNoTimeLimitTheBarStaysUntilTheScreenIsLeft() = runTest {
        paid(1)
        val payment = paid(16)
        val vm = detail(payment, undoTimeout = null)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        vm.offer()
        vm.does(ExpenseDetailEvent.MoveOthers)
        vm.shown { it.moved != null }
        assertTrue(slept.isEmpty())

        vm.onLeft()

        vm.shown { it.moved == null }
    }

    @Test fun editTakesTheBarAway() = runTest {
        paid(1)
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        vm.offer()
        vm.does(ExpenseDetailEvent.MoveOthers)
        vm.shown { it.moved != null }

        vm.does(ExpenseDetailEvent.Edit)

        val editing = vm.shown { it.edit != null }
        assertNull(editing.moved)
    }

    @Test fun saveChangesWithANewCategoryAsksToo() = runTest {
        paid(1)
        paid(2)
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()

        vm.does(ExpenseDetailEvent.Edit)
        vm.shown { it.edit != null }
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        vm.does(ExpenseDetailEvent.SaveEdit)

        val offer = vm.offer()
        assertEquals(2, offer.count)
        assertNull(vm.shown().edit)
    }

    @Test fun saveChangesWithTheSameCategoryAsksNothing() = runTest {
        paid(1, category = Category.SHOPPING)
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()

        vm.does(ExpenseDetailEvent.Edit)
        vm.shown { it.edit != null }
        vm.does(ExpenseDetailEvent.NoteChanged("fever"))
        vm.does(ExpenseDetailEvent.SaveEdit)
        vm.shown { it.edit == null && it.details.note == "fever" }

        assertTrue(vm.asksNothing())
    }

    @Test fun noQuestionWhenTheOthersAreAlreadyThereOrThereAreNone() = runTest {
        paid(1, category = Category.MEDICAL)
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        vm.shown { it.details.category == Category.MEDICAL }
        assertTrue(vm.asksNothing())

        val alone = paid(17, payee = "Thyrocare")
        val other = detail(alone)
        other.shown()
        other.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        other.shown { it.details.category == Category.MEDICAL }
        assertTrue(other.asksNothing())
    }

    @Test fun noQuestionForMoneyIn() = runTest {
        paid(1, direction = Direction.CREDIT)
        val refund = paid(16, direction = Direction.CREDIT)
        val vm = detail(refund)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        vm.shown { it.details.category == Category.MEDICAL }
        assertTrue(vm.asksNothing())
    }

    @Test fun aFriendsSplitIsLeftOutAndOwnSplitsMoveThroughTheirGroup() = runTest {
        env.seedGroup()
        // Rahul paid Apollo Pharmacy for the flat: mirrored here, but not the person's own payment.
        env.groups.addGroupExpense(
            G1,
            GroupExpenseDraft("Apollo Pharmacy", Category.OTHER, 90_000, LocalDate.of(2026, 11, 2), M_RAHUL, SplitMethod.EQUAL, everyone),
        )
        val split = paid(3)
        val groupExpenseId = env.groups.splitPayment(split, G1, SplitMethod.EQUAL, everyone, rememberRule = false, auto = false)
        val payment = paid(16)
        val vm = detail(payment)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.MEDICAL))
        assertEquals(1, vm.offer().count)

        vm.does(ExpenseDetailEvent.MoveOthers)

        waitFor { choiceOf(split) == CategoryChoice(Category.MEDICAL) }
        val group = env.groups.observeGroup(G1).first()!!.expenses.single { it.expense.id == groupExpenseId }
        assertEquals(Category.MEDICAL, group.expense.category)
    }

    @Test fun forCardBillASplitStaysWhereItIs() = runTest {
        env.seedGroup()
        val split = paid(3, payee = "CRED")
        env.groups.splitPayment(split, G1, SplitMethod.EQUAL, everyone, rememberRule = false, auto = false)
        val plain = paid(4, payee = "CRED")
        val payment = paid(16, payee = "CRED")
        val vm = detail(payment)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.CARD_BILL))

        assertEquals(1, vm.offer().count)
        vm.does(ExpenseDetailEvent.MoveOthers)
        waitFor { choiceOf(plain) == CategoryChoice(Category.CARD_BILL) }
        assertEquals(CategoryChoice(Category.OTHER), choiceOf(split))
    }

    @Test fun ownCategoriesAreNamedAndMovedTo() = runTest {
        val pets = own("Pets", "pet")
        val older = paid(1, payee = "Supertails")
        val payment = paid(16, payee = "Supertails")
        val vm = detail(payment)
        vm.shown()
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.OTHER, pets.id))

        val offer = vm.offer()
        assertEquals(CategoryChoice.custom(pets.id), offer.target)
        assertEquals(pets, offer.targetCustom)
        assertEquals(true, offer.still)
        vm.does(ExpenseDetailEvent.MoveOthers)
        assertEquals(pets, vm.shown { it.moved != null }.moved!!.targetCustom)
        waitFor { choiceOf(older) == CategoryChoice.custom(pets.id) }
    }

    @Test fun olderToSamePayeeKeepsOnlyTheOwnAddedDebitsBeforeIt() = runTest {
        val first = paid(1)
        val sameMoment = paid(16)
        val payment = paid(16)
        paid(16, status = ExpenseStatus.DETECTED)
        paid(2, source = ExpenseSource.GROUP)
        paid(20)

        val found = env.expenses.olderToSamePayee(env.expenses.get(payment)!!)

        assertEquals(listOf(first, sameMoment), found.map { it.id })
    }

    @Test fun olderToSamePayeeMatchesAPayeeKnownByItsUpiId() = runTest {
        val older = paid(1, payee = null, vpa = "rahul.k@okaxis")
        val payment = paid(16, payee = null, vpa = "rahul.k@okaxis")
        paid(2, payee = null, vpa = "priya@okaxis")

        assertEquals(listOf(older), env.expenses.olderToSamePayee(env.expenses.get(payment)!!).map { it.id })
    }

    @Test fun setCategoriesWritesEachAndADeletedOwnCategoryAsOther() = runTest {
        val gone = own("Gone")
        categories.delete(gone.id)
        val a = paid(1)
        val b = paid(2)

        env.expenses.setCategories(mapOf(a to CategoryChoice(Category.MEDICAL), b to CategoryChoice.custom(gone.id)))

        assertEquals(CategoryChoice(Category.MEDICAL), choiceOf(a))
        assertEquals(CategoryChoice(Category.OTHER), choiceOf(b))
    }

    @Test fun chooseCategoryTellsWhatItReplaced() = runTest {
        val payment = paid(16)
        val vm = viewModels.keep { ChooseCategoryViewModel(payment, null, env.expenses, categories.observeAll()) }
        backgroundScope.launch { vm.state.collect {} }

        vm.onEvent(ChooseCategoryEvent.Chosen(CategoryChoice(Category.MEDICAL)))

        assertEquals(CategoryChoice(Category.OTHER), vm.state.first { it.done }.replaced)
    }

    @Test fun chooseCategoryTellsNothingForTheSameOneOrADraft() = runTest {
        val payment = paid(16)
        val same = viewModels.keep { ChooseCategoryViewModel(payment, null, env.expenses, categories.observeAll()) }
        backgroundScope.launch { same.state.collect {} }
        same.onEvent(ChooseCategoryEvent.Chosen(CategoryChoice(Category.OTHER)))
        assertNull(same.state.first { it.done }.replaced)

        val draft = viewModels.keep { ChooseCategoryViewModel(payment, CategoryChoice(Category.FOOD), env.expenses, categories.observeAll()) }
        backgroundScope.launch { draft.state.collect {} }
        draft.onEvent(ChooseCategoryEvent.Chosen(CategoryChoice(Category.MEDICAL)))
        assertNull(draft.state.first { it.done }.replaced)
        assertEquals(CategoryChoice(Category.OTHER), choiceOf(payment))
    }

    /** Waits in real time until [done] holds: the writes run on Room's threads. */
    private suspend fun waitFor(done: suspend () -> Boolean) = withContext(Dispatchers.Default) {
        val until = System.currentTimeMillis() + WAIT_MILLIS
        while (!done()) {
            check(System.currentTimeMillis() < until) { "not done in time" }
            Thread.sleep(POLL_MILLIS)
        }
    }

    private companion object {
        const val QUIET_MILLIS = 500L
        const val WAIT_MILLIS = 5_000L
        const val POLL_MILLIS = 10L
    }
}
