package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestZone
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.photo.FakePhotoFiles
import com.expenses.app.photo.FakePhotoReader
import com.expenses.app.photo.KeepResult
import com.expenses.app.photo.PhotoFiles
import com.expenses.app.photo.PhotoForms
import com.expenses.app.photo.PhotoReadResult
import com.expenses.app.photo.PhotoSamples
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.nav.AddRequest
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The draft of the Add tab (1.0.0 part J, S26; build/keep/v1.0.0/spec-J.md R17, R20, R21, R29 to R32, R34a): what the form
 * keeps each time the tab opens and when it is made fresh; the day, with the app brought to the front; its photo; and that
 * nothing is added twice, also when Android stops the app in the middle. The first day is Monday 16 Nov 2026, 15:30.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddTabDraftTest {
    /** The phone's clock, moved by the tests. */
    private class MovingClock(var at: LocalDateTime) : Clock() {
        override fun getZone(): ZoneId = TestZone
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = at.atZone(TestZone).toInstant()
    }

    private val clock = MovingClock(LocalDateTime.of(2026, 11, 16, 15, 30))
    private val env = GroupsTestEnv(clock)
    private val viewModels = ClearedViewModels()
    private val root: File = Files.createTempDirectory("add-tab").toFile()
    private val files = FakePhotoFiles(root)
    private val reader = FakePhotoReader()
    private val foregrounds = MutableStateFlow(1)
    private val photoForms = PhotoForms()
    private val currencies = MutableStateFlow(OpenCurrency.of(Expense.INR, setOf(Expense.INR, "USD", "EUR")))
    private val today = LocalDate.of(2026, 11, 16)
    private val tomorrow = today.plusDays(1)
    private var number = 0

    /** What the settings keep of the forms that were added: the moment, and the row. */
    private val addedForms = mutableMapOf<Long, Long>()

    /** Main is the test's own thread, as on a phone (AddIncomeViewModelTest). */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
        root.deleteRecursively()
    }

    private fun TestScope.form(
        saved: SavedStateHandle = SavedStateHandle(),
        groupId: String? = null,
        photoFiles: PhotoFiles = files,
    ): AddExpenseViewModel {
        val vm = viewModels.keep {
            AddExpenseViewModel(
                groupId, env.expenses, env.groups, clock, saved,
                openCurrency = currencies.value.code,
                photoTools = PhotoTools(
                    reader = reader,
                    files = photoFiles,
                    canTakePhoto = true,
                    cleanup = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                    work = Dispatchers.Unconfined,
                    words = { "Word $it" },
                    forms = photoForms,
                ),
                currencies = currencies,
                foregrounds = foregrounds,
                addedRow = { addedForms[it] },
                rememberAdded = { at, id -> addedForms[at] = id },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        testScheduler.runCurrent()
        return vm
    }

    /** The Add tab opens on this form, asked for as said; the state once it is ready. */
    private suspend fun AddExpenseViewModel.opens(
        from: MainTab = MainTab.Home,
        family: Boolean = false,
        income: Boolean = false,
    ): AddExpenseUiState {
        val request = AddRequest(++number, from, family, income)
        shown(request)
        return state.first { it.opened == request.number }
    }

    /** Does [events] in turn, and lets Main do what each one started before the next. */
    private fun AddExpenseViewModel.does(vararg events: AddExpenseEvent): AddExpenseUiState {
        events.forEach {
            onEvent(it)
            main.scheduler.runCurrent()
        }
        return state.value
    }

    /** Lunch, 450 rupees, as a person types it. */
    private fun AddExpenseViewModel.typesLunch() = does(AddExpenseEvent.AmountChanged("450"), AddExpenseEvent.WhatForChanged("Lunch"))

    /** Picks a photo of Apollo Pharmacy's bill and waits until it filled the form. */
    private suspend fun AddExpenseViewModel.pickBill(): AddExpenseUiState {
        reader.result = PhotoReadResult.Read(PhotoSamples.bill)
        val before = state.value.news?.id ?: 0
        onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1"))
        return state.first { (it.news?.id ?: 0) > before }
    }

    /** The app leaves the front and comes back at [at]. */
    private fun backToFront(at: LocalDateTime) {
        clock.at = at
        foregrounds.value += 1
        main.scheduler.runCurrent()
    }

    /** What Android has of the form when it stops the app now. */
    private fun SavedStateHandle.afterStop() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    private suspend fun rows() = env.expenses.observeAddedBetween(today.minusDays(30), tomorrow).first().map { it.expense }

    private fun cached(name: String) = files.cacheFile(name)!!.exists()

    private fun assertFresh(state: AddExpenseUiState, day: LocalDate = today) {
        assertEquals("", state.amountText)
        assertEquals("", state.whatFor)
        assertEquals(day, state.today)
        assertEquals(day, state.date)
        assertEquals(CategoryChoice(Category.OTHER), state.choice)
        assertNull(state.photoName)
        assertEquals(PhotoUi.Idle, state.photo)
        assertTrue(state.photoFilled.isEmpty())
        assertFalse(state.saving)
        assertNull(state.addedId)
        assertNull(state.sheet)
        assertFalse(state.splitThis)
    }

    // ---- Kept, or fresh (R29, R30) ----

    @Test fun aDraftIsKeptAsItWasLeft() = runTest {
        val vm = form()
        vm.opens()
        vm.does(AddExpenseEvent.OpenFocused)
        vm.typesLunch()
        vm.does(AddExpenseEvent.CategoryChosen(Category.FUN), AddExpenseEvent.PaidWithChosen(PaidWith.UPI))
        vm.does(AddExpenseEvent.PickDate, AddExpenseEvent.DatePicked(today.minusDays(3)))
        val left = vm.state.value

        val back = vm.opens(from = MainTab.You, family = true)
        assertEquals("nothing of it changes, whatever the way in asks", left.copy(opened = back.opened), back)
        assertEquals(ExpenseScope.ME, back.scope)
    }

    @Test fun onlyAWordKeepsTheDraftToo() = runTest {
        val vm = form()
        vm.opens()
        vm.does(AddExpenseEvent.WhatForChanged("Lunch"))
        val back = vm.opens()
        assertEquals("Lunch", back.whatFor)
        // The amount is still to be typed, so the keyboard comes up on it (R17).
        assertTrue(back.focusOnOpen)
    }

    @Test fun aSpaceIsNoWord() = runTest {
        val vm = form()
        vm.opens()
        vm.does(AddExpenseEvent.WhatForChanged("  "))
        assertFresh(vm.opens())
    }

    @Test fun onlyAPhotoKeepsTheDraftToo() = runTest {
        reader.result = PhotoReadResult.CouldNotRead
        val vm = form()
        vm.opens()
        vm.does(AddExpenseEvent.PhotoPicked("content://media/picker/0/1"))
        val name = vm.state.first { it.photo == PhotoUi.CouldNotRead }.photoName!!
        val back = vm.opens()
        assertEquals(name, back.photoName)
        assertTrue(cached(name))
    }

    /** R29: a switch, a chip or a date is nothing yet. */
    @Test fun aFormWithOnlyChoicesIsFreshOnTheNextOpening() = runTest {
        val vm = form()
        val first = vm.opens()
        vm.does(
            AddExpenseEvent.SideChosen(income = true),
            AddExpenseEvent.SideChosen(income = false),
            AddExpenseEvent.CategoryChosen(Category.FOOD),
            AddExpenseEvent.PaidWithChosen(PaidWith.CARD),
            AddExpenseEvent.ScopeChosen(ExpenseScope.FAMILY),
            AddExpenseEvent.CurrencyChosen("USD"),
            AddExpenseEvent.PickDate,
            AddExpenseEvent.DatePicked(today.minusDays(3)),
        )
        val back = vm.opens()
        assertFresh(back)
        assertEquals(PaidWith.CASH, back.paidWith)
        assertEquals(ExpenseScope.ME, back.scope)
        assertEquals(Expense.INR, back.currency)
        assertFalse(back.income)
        assertTrue("another form, scrolled to its top", back.formNumber > first.formNumber)
        // The category follows what it was for again: it was not chosen in this form.
        vm.does(AddExpenseEvent.WhatForChanged("Zomato"))
        assertEquals(Category.FOOD, vm.state.first { it.category != Category.OTHER }.category)
    }

    /** A turn of the phone, and coming back from the split pages, are no openings. */
    @Test fun theSameOpeningChangesNothing() = runTest {
        val vm = form()
        vm.opens()
        vm.does(AddExpenseEvent.SideChosen(income = true))
        val left = vm.state.value
        vm.shown(AddRequest(number, MainTab.Home))
        main.scheduler.runCurrent()
        assertEquals(left, vm.state.value)
    }

    /** Leaving the app and coming back the same day is no opening either (R29). */
    @Test fun backInTheAppTheSameDayChangesNothing() = runTest {
        val vm = form()
        vm.opens()
        vm.does(AddExpenseEvent.SideChosen(income = true))
        val left = vm.state.value
        backToFront(clock.at.plusHours(2))
        assertEquals(left, vm.state.value)
    }

    @Test fun aFreshFormIsInTheOpenCurrency() = runTest {
        val vm = form()
        vm.opens()
        currencies.value = OpenCurrency.of("USD", setOf(Expense.INR, "USD"))
        val back = vm.opens(family = true)
        assertEquals("USD", back.currency)
        assertEquals("Family is rupees only", ExpenseScope.ME, back.scope)
        assertEquals("a draft keeps its own", "USD", vm.typesLunch().currency)
        currencies.value = OpenCurrency.of(Expense.INR, setOf(Expense.INR, "USD"))
        val draft = vm.opens()
        assertEquals("USD", draft.currency)
        assertEquals("450", draft.amountText)
    }

    /** R31 (3): removed in You > Currency. */
    @Test fun aDraftInARemovedCurrencyEnds() = runTest {
        val vm = form()
        vm.opens()
        vm.does(AddExpenseEvent.CurrencyChosen("EUR"))
        vm.typesLunch()
        currencies.value = OpenCurrency.of(Expense.INR, setOf(Expense.INR, "USD"))
        val back = vm.opens()
        assertFresh(back)
        assertEquals(Expense.INR, back.currency)
    }

    @Test fun familyIsOnlyOfAFreshFormThatAsksForIt() = runTest {
        val vm = form()
        assertEquals(ExpenseScope.FAMILY, vm.opens(family = true).scope)
        assertEquals("the next one does not", ExpenseScope.ME, vm.opens(from = MainTab.Activity).scope)
        vm.typesLunch()
        assertEquals("never applied to a draft", ExpenseScope.ME, vm.opens(family = true).scope)
    }

    // ---- The keyboard (R17) ----

    @Test fun theAmountIsAskedForOnlyWhileItIsEmpty() = runTest {
        val vm = form()
        assertTrue(vm.opens().focusOnOpen)
        assertFalse("once", vm.does(AddExpenseEvent.OpenFocused).focusOnOpen)
        vm.typesLunch()
        assertFalse("a kept draft is seen whole", vm.opens().focusOnOpen)
    }

    // ---- "Add income" (R30) ----

    @Test fun anIncomeRequestOpensAFreshFormOnIncome() = runTest {
        val vm = form()
        assertTrue(vm.opens(from = MainTab.Activity, income = true).income)
        assertFalse("and the plus opens the next one on Expense", vm.opens().income)
    }

    @Test fun anIncomeRequestMovesADraftWithoutAPhoto() = runTest {
        val vm = form()
        vm.opens()
        vm.typesLunch()
        vm.does(AddExpenseEvent.PickDate, AddExpenseEvent.DatePicked(today.minusDays(3)))
        val back = vm.opens(from = MainTab.Activity, income = true)
        assertTrue(back.income)
        assertEquals("450", back.amountText)
        assertEquals("Lunch", back.whatFor)
        assertEquals(today.minusDays(3), back.date)
        assertTrue("another way in leaves it there", vm.opens().income)
    }

    @Test fun anIncomeRequestLeavesADraftWithAPhotoAlone() = runTest {
        val vm = form()
        vm.opens()
        val filled = vm.pickBill()
        val back = vm.opens(from = MainTab.Activity, income = true)
        assertFalse(back.income)
        assertEquals(filled.photoName, back.photoName)
        assertEquals(filled.amountText, back.amountText)
    }

    /** The photo's file is gone, what it filled is not: moving the switch would take it away. */
    @Test fun anIncomeRequestKeepsWhatALostPhotoFilled() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.opens()
        val filled = vm.pickBill()
        files.cacheFile(filled.photoName!!)!!.delete()
        val again = form(saved.afterStop())
        again.state.first { it.photoName == null }
        val back = again.opens(from = MainTab.Activity, income = true)
        assertFalse(back.income)
        assertEquals(filled.amountText, back.amountText)
    }

    // ---- The day (R31) ----

    @Test fun aDraftOfYesterdayIsGoneWhenTheTabOpens() = runTest {
        val vm = form()
        vm.opens()
        vm.typesLunch()
        val name = vm.pickBill().photoName!!
        clock.at = tomorrow.atTime(9, 0)
        val back = vm.opens(from = MainTab.Groups)
        assertFresh(back, tomorrow)
        assertFalse("and its photo", cached(name))
        // What the photo row tells and where a photo's date goes back to are of the new day.
        assertEquals(tomorrow, back.startDate)
    }

    /** Under another tab, or in view: it ends as the app comes to the front, with nobody opening it. */
    @Test fun aDraftOfYesterdayAndItsPhotoGoWhenTheAppComesToTheFront() = runTest {
        val vm = form()
        vm.opens()
        vm.typesLunch()
        val name = vm.pickBill().photoName!!
        backToFront(today.atTime(23, 50))
        assertEquals("still today", "450", vm.state.value.amountText)
        backToFront(tomorrow.atTime(0, 10))
        val fresh = vm.state.value
        assertFresh(fresh, tomorrow)
        assertFalse(cached(name))
        assertFalse("the keyboard does not come up by itself", fresh.focusOnOpen)
    }

    /** The clock moved back is another day too: "today" in the form would be tomorrow. */
    @Test fun theDayMovedBackEndsADraftToo() = runTest {
        val vm = form()
        vm.opens()
        vm.typesLunch()
        backToFront(today.minusDays(1).atTime(12, 0))
        assertFresh(vm.state.value, today.minusDays(1))
    }

    @Test fun nothingChangesInViewOverMidnight() = runTest {
        val vm = form()
        vm.opens()
        val left = vm.typesLunch()
        clock.at = tomorrow.atTime(0, 5)
        main.scheduler.advanceTimeBy(60_000)
        assertEquals(left, vm.state.value)
    }

    /** The form's own camera over midnight: the photo fills the form; the day is looked at the next time. */
    @Test fun theReturnFromTheCameraIsNotLookedAt() = runTest {
        val vm = form()
        vm.opens()
        vm.typesLunch()
        vm.does(AddExpenseEvent.PhotoRowTapped, AddExpenseEvent.TakePhoto)
        val launch = vm.state.first { it.launch != null }.launch as PhotoLaunch.Camera
        vm.does(AddExpenseEvent.PhotoLaunched)
        files.cacheFile(launch.uri.substringAfterLast('/'))!!.writeBytes(byteArrayOf(1, 2))
        backToFront(tomorrow.atTime(0, 5))
        assertEquals("450", vm.state.value.amountText)
        vm.does(AddExpenseEvent.PhotoTaken(true))
        val filled = vm.state.first { it.news != null }
        assertEquals("450", filled.amountText)
        assertNotNull(filled.photoName)

        backToFront(tomorrow.atTime(8, 0))
        assertFresh(vm.state.value, tomorrow)
        assertFalse(cached(filled.photoName!!))
    }

    /** The picker, whose answer comes before the app is said to be in front, or after it. */
    @Test fun theReturnFromThePickerIsNotLookedAtEither() = runTest {
        val vm = form()
        vm.opens()
        vm.typesLunch()
        vm.does(AddExpenseEvent.PhotoRowTapped, AddExpenseEvent.ChoosePhoto)
        assertEquals(PhotoLaunch.Picker, vm.state.value.launch)
        vm.does(AddExpenseEvent.PhotoLaunched)
        backToFront(tomorrow.atTime(0, 5))
        vm.does(AddExpenseEvent.PhotoPicked(null))
        assertEquals("nothing picked", "450", vm.state.value.amountText)
        backToFront(tomorrow.atTime(0, 6))
        assertFresh(vm.state.value, tomorrow)

        // The front and the answer in one go, as Android may give them: the form hears of the answer first.
        vm.typesLunch()
        vm.does(AddExpenseEvent.PhotoRowTapped, AddExpenseEvent.ChoosePhoto, AddExpenseEvent.PhotoLaunched)
        clock.at = tomorrow.plusDays(1).atTime(0, 5)
        foregrounds.value += 1
        vm.does(AddExpenseEvent.PhotoPicked(null))
        assertEquals("450", vm.state.value.amountText)
        backToFront(tomorrow.plusDays(1).atTime(0, 6))
        assertFresh(vm.state.value, tomorrow.plusDays(1))
    }

    /** W12 review, BW12-11: what the form tells the sweep of a new day: only its own camera, picker and save hold it back. */
    @Test fun aFormNeedsItsPhotoOnlyWhileItComesOrIsKept() = runTest {
        val slow = SlowFiles(files)
        val vm = form(photoFiles = slow)
        vm.opens()
        vm.typesLunch()
        assertFalse("typed only", photoForms.anyNeedsItsPhoto)
        vm.does(AddExpenseEvent.PhotoRowTapped, AddExpenseEvent.TakePhoto)
        vm.state.first { it.launch != null }
        vm.does(AddExpenseEvent.PhotoLaunched)
        assertTrue("the camera is open", photoForms.anyNeedsItsPhoto)
        vm.does(AddExpenseEvent.PhotoTaken(false))
        assertFalse("nothing was taken", photoForms.anyNeedsItsPhoto)
        vm.does(AddExpenseEvent.PhotoRowTapped, AddExpenseEvent.ChoosePhoto, AddExpenseEvent.PhotoLaunched)
        assertTrue("the picker is open", photoForms.anyNeedsItsPhoto)
        vm.pickBill()
        assertFalse("a photo in the form is the form's to delete on a new day", photoForms.anyNeedsItsPhoto)
        vm.does(AddExpenseEvent.Add)
        assertTrue("it is being kept", photoForms.anyNeedsItsPhoto)
        slow.keeping.complete(Unit)
        vm.state.first { it.addedId != null }
        assertFalse(photoForms.anyNeedsItsPhoto)

        val other = form()
        other.does(AddExpenseEvent.PhotoRowTapped, AddExpenseEvent.TakePhoto)
        other.state.first { it.launch != null }
        assertTrue(photoForms.anyNeedsItsPhoto)
        viewModels.clear(main.scheduler)
        assertFalse("a form that is gone needs nothing", photoForms.anyNeedsItsPhoto)
    }

    // ---- Android stopped the app (R32) ----

    @Test fun aDraftComesBackAfterAStop() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        val first = vm.opens()
        vm.typesLunch()
        val name = vm.pickBill().photoName!!
        val again = form(saved.afterStop())
        val back = again.opens()
        assertEquals("450", back.amountText)
        assertEquals("Lunch", back.whatFor)
        assertEquals(name, back.photoName)
        assertEquals("the same form, so its scroll is its own", first.formNumber, back.formNumber)
    }

    /**
     * Coming back after a stop is no opening (R32): a choice with nothing typed yet stays, and what the way in asked for
     * is not done a second time. The next opening is one.
     */
    @Test fun aStopIsNoOpening() = runTest {
        val saved = SavedStateHandle()
        val home = AddRequest(1, MainTab.Home, family = true)
        val vm = form(saved)
        vm.shown(home)
        main.scheduler.runCurrent()
        assertEquals(ExpenseScope.FAMILY, vm.state.value.scope)
        vm.does(AddExpenseEvent.ScopeChosen(ExpenseScope.ME))

        val again = saved.afterStop()
        val back = form(again)
        back.shown(home)
        assertEquals("Family is not chosen again", ExpenseScope.ME, back.state.first { it.opened == 1 }.scope)
        back.shown(home.copy(number = 2))
        assertEquals("a new opening asks again", ExpenseScope.FAMILY, back.state.first { it.opened == 2 }.scope)
        // "Add income" moved this draft to Income, and the person moved it back.
        back.does(AddExpenseEvent.AmountChanged("450"))
        val income = AddRequest(3, MainTab.Activity, income = true)
        back.shown(income)
        assertTrue(back.state.first { it.opened == 3 }.income)
        back.does(AddExpenseEvent.SideChosen(income = false))

        val last = form(again.afterStop())
        last.shown(income)
        assertFalse("the switch stays where the person left it", last.state.first { it.opened == 3 }.income)
    }

    @Test fun aDraftOfYesterdayIsEmptyAfterAStop() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.opens()
        vm.typesLunch()
        val name = vm.pickBill().photoName!!
        clock.at = tomorrow.atTime(9, 0)
        val again = form(saved.afterStop())
        assertFresh(again.opens(), tomorrow)
        assertFalse(cached(name))
        // The new form is kept as today's.
        again.typesLunch()
        assertEquals("450", again.opens().amountText)
    }

    /** Stopped while the camera was open, the same day: an empty form otherwise, but the photo comes in. */
    @Test fun aStopWhileTheCameraIsOpenKeepsThePhoto() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.opens()
        vm.does(AddExpenseEvent.PhotoRowTapped, AddExpenseEvent.TakePhoto)
        val launch = vm.state.first { it.launch != null }.launch as PhotoLaunch.Camera
        vm.does(AddExpenseEvent.PhotoLaunched)
        val name = launch.uri.substringAfterLast('/')

        val again = form(saved.afterStop())
        val back = again.opens()
        assertFalse("the camera's answer comes first", back.focusOnOpen)
        files.cacheFile(name)!!.writeBytes(byteArrayOf(1, 2))
        again.does(AddExpenseEvent.PhotoTaken(true))
        assertEquals(name, again.state.first { it.news != null }.photoName)
        assertTrue(cached(name))
    }

    /** The same over midnight: the form is fresh and that photo is gone (edge case 19). */
    @Test fun aStopWhileTheCameraIsOpenOverMidnightDropsThePhoto() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.opens()
        vm.typesLunch()
        vm.does(AddExpenseEvent.PhotoRowTapped, AddExpenseEvent.TakePhoto)
        val launch = vm.state.first { it.launch != null }.launch as PhotoLaunch.Camera
        vm.does(AddExpenseEvent.PhotoLaunched)
        val name = launch.uri.substringAfterLast('/')
        files.cacheFile(name)!!.writeBytes(byteArrayOf(1, 2))
        clock.at = tomorrow.atTime(0, 5)

        val again = form(saved.afterStop())
        val back = again.opens()
        assertFresh(back, tomorrow)
        assertFalse(cached(name))
        again.does(AddExpenseEvent.PhotoTaken(true))
        assertNull(again.state.value.photoName)
    }

    // ---- Added once (R34a) ----

    @Test fun nothingOfAnAddedFormIsKept() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.opens()
        val name = vm.pickBill().photoName!!
        vm.does(AddExpenseEvent.KeepPhotoChanged(false), AddExpenseEvent.Add)
        vm.state.first { it.addedId != null }
        main.scheduler.runCurrent()
        assertFalse("its photo", cached(name))
        assertEquals("and every field", setOf("form_number"), saved.keys().filterTo(mutableSetOf()) { saved.get<Any?>(it) != null })
        assertEquals(1, rows().size)
    }

    /** Add tapped, then another tab before the save ended: one row, and the next opening is a fresh form. */
    @Test fun leftWhileItIsAddedTheFormIsFresh() = runTest {
        val slow = SlowFiles(files)
        val vm = form(photoFiles = slow)
        vm.opens()
        vm.pickBill()
        vm.does(AddExpenseEvent.Add)
        assertTrue(vm.state.value.saving)
        slow.keeping.complete(Unit)
        vm.state.first { it.addedId != null }

        val back = vm.opens(from = MainTab.You)
        assertFresh(back)
        vm.does(AddExpenseEvent.Add)
        assertTrue("an empty form is refused", vm.state.value.amountError)
        assertEquals(1, rows().size)
    }

    /** Back on the tab before the save ended: Expense added shows as usual (edge case 28). */
    @Test fun backWhileItIsAddedItIsStillThatForm() = runTest {
        val slow = SlowFiles(files)
        val vm = form(photoFiles = slow)
        vm.opens()
        vm.pickBill()
        vm.does(AddExpenseEvent.Add)
        val back = vm.opens(from = MainTab.You)
        assertTrue(back.saving)
        assertFalse(back.focusOnOpen)
        slow.keeping.complete(Unit)
        val added = vm.state.first { it.addedId != null }
        assertEquals(number, added.opened)
        assertEquals(1, rows().size)
    }

    /** Stopped before the row was written: what was typed is there, and can be added. */
    @Test fun aStopBeforeTheRowKeepsWhatWasTyped() = runTest {
        val saved = SavedStateHandle()
        val slow = SlowFiles(files)
        val vm = form(saved, photoFiles = slow)
        vm.opens()
        vm.typesLunch()
        vm.pickBill()
        vm.does(AddExpenseEvent.Add)
        val again = form(saved.afterStop())
        val back = again.opens()
        assertFalse(back.saving)
        assertEquals("450", back.amountText)
        assertEquals(0, rows().size)
        again.does(AddExpenseEvent.Add)
        again.state.first { it.addedId != null }
        assertEquals(1, rows().size)
    }

    /** Stopped after the row was written, with what Android had from before: nothing to add a second time. */
    @Test fun aStopAfterTheRowIsAFreshForm() = runTest {
        for (income in listOf(false, true)) {
            val before = rows().size
            val saved = SavedStateHandle()
            val slow = SlowFiles(files)
            val vm = form(saved, photoFiles = slow)
            vm.opens(income = income)
            vm.typesLunch()
            if (!income) vm.pickBill()
            vm.onEvent(AddExpenseEvent.Add)
            // Android takes this as the person leaves, before the save ends, and stops the app after it.
            val kept = saved.afterStop()
            slow.keeping.complete(Unit)
            vm.state.first { it.addedId != null }
            assertEquals(before + 1, rows().size)

            val again = form(kept)
            assertFresh(again.opens())
            assertNull(kept.get<Long>("saving_at"))
            assertEquals("income $income", before + 1, rows().size)
        }
    }

    /** W12 review, BW12-7: the same, and the row was changed or taken away meanwhile. It was added all the same. */
    @Test fun aStopAfterTheRowWasChangedIsAFreshFormToo() = runTest {
        val changes = mapOf<String, suspend (Expense) -> Unit>(
            "its amount" to { env.expenses.update(it.copy(amountMinor = 54_000)) },
            "its date" to { env.expenses.update(it.copy(occurredAt = it.occurredAt.minusSeconds(3 * 86_400))) },
            "ignored" to { env.expenses.ignore(it.id) },
            "deleted" to { env.expenses.delete(it.id) },
        )
        for ((what, change) in changes) {
            val saved = SavedStateHandle()
            val slow = SlowFiles(files)
            val vm = form(saved, photoFiles = slow)
            vm.opens()
            vm.typesLunch()
            vm.pickBill()
            vm.onEvent(AddExpenseEvent.Add)
            val kept = saved.afterStop()
            slow.keeping.complete(Unit)
            val id = vm.state.first { it.addedId != null }.addedId!!
            main.scheduler.runCurrent()
            change(env.expenses.get(id)!!)
            clock.at = clock.at.plusMinutes(1)

            val again = form(kept)
            val back = again.opens()
            assertEquals(what, "", back.amountText)
            assertEquals(what, "", back.whatFor)
            assertFalse(what, back.saving)
            assertNull(what, back.addedId)
        }
    }

    /** The note could not be kept (a full phone): the expense is added, and its row is looked for as before. */
    @Test fun aNoteThatCannotBeKeptCostsNothing() = runTest {
        val broken = viewModels.keep {
            AddExpenseViewModel(
                null, env.expenses, env.groups, clock, SavedStateHandle(),
                currencies = currencies, foregrounds = foregrounds,
                addedRow = { throw java.io.IOException("no space") },
                rememberAdded = { _, _ -> throw java.io.IOException("no space") },
            )
        }
        backgroundScope.launch { broken.state.collect {} }
        testScheduler.runCurrent()
        broken.opens()
        broken.typesLunch()
        broken.does(AddExpenseEvent.Add)
        broken.state.first { it.addedId != null }
        main.scheduler.runCurrent()
        assertEquals(1, rows().size)
    }

    /** The same amount added a minute before is another expense: only the very row counts. */
    @Test fun anotherRowOfTheSameAmountIsNotTheOneBeingAdded() = runTest {
        val first = form()
        first.opens()
        first.typesLunch()
        first.does(AddExpenseEvent.Add)
        first.state.first { it.addedId != null }

        clock.at = clock.at.plusMinutes(1)
        val saved = SavedStateHandle()
        val vm = form(saved, photoFiles = SlowFiles(files))
        vm.opens()
        vm.typesLunch()
        vm.pickBill()
        vm.does(AddExpenseEvent.Add)
        val back = form(saved.afterStop()).opens()
        assertEquals("450", back.amountText)
        assertEquals("Lunch", back.whatFor)
    }

    // ---- A page of its own (R31, R38, R39) ----

    /** A group's form left open overnight: only the photo goes (edge case 34). */
    @Test fun aPageKeepsWhatWasTypedOnALaterDayButNotItsPhoto() = runTest {
        val vm = form(groupId = "aaaaaaaa-0000-4000-8000-000000000001")
        vm.does(AddExpenseEvent.SplitThisChanged(false))
        val filled = vm.pickBill()
        backToFront(today.atTime(22, 0))
        assertEquals("the same day it stays", filled.photoName, vm.state.value.photoName)
        backToFront(tomorrow.atTime(8, 0))
        val after = vm.state.value
        assertNull(after.photoName)
        assertFalse(cached(filled.photoName!!))
        assertEquals(PhotoUi.Idle, after.photo)
        assertEquals("what it filled stays", filled.amountText, after.amountText)
        assertEquals(filled.photoFilled, after.photoFilled)
        // A new photo is of the new day.
        val again = vm.pickBill()
        backToFront(tomorrow.atTime(20, 0))
        assertEquals(again.photoName, vm.state.value.photoName)
    }

    /** Stopped while it was being added: the page goes on to Expense added of that row. */
    @Test fun aPageStoppedAfterTheRowIsAdded() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.typesLunch()
        vm.onEvent(AddExpenseEvent.Add)
        val kept = saved.afterStop()
        val id = vm.state.first { it.addedId != null }.addedId
        assertEquals(id, form(kept).state.first { it.addedId != null }.addedId)
        assertEquals(1, rows().size)
    }

    /** Photo files whose keeping, before the row is written, waits for [keeping]. */
    private class SlowFiles(private val files: FakePhotoFiles) : PhotoFiles by files {
        val keeping = CompletableDeferred<Unit>()

        override suspend fun keep(name: String): KeepResult {
            keeping.await()
            return files.keep(name)
        }
    }
}
