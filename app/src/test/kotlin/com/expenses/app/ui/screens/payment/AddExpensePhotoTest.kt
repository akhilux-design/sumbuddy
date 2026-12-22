package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.app.data.db.CategoryRuleDao
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.photo.FakePhotoFiles
import com.expenses.app.photo.FakePhotoReader
import com.expenses.app.photo.KeepResult
import com.expenses.app.photo.PhotoReadResult
import com.expenses.app.photo.PhotoReadiness
import com.expenses.app.photo.PhotoSamples
import com.expenses.app.photo.PhotoText
import com.expenses.app.photo.billOn
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Add expense filled in from a photo (1.0.0 part F, build/keep/v1.0.0/spec-F.md b4 to b9, F3): what a photo fills and
 * never fills, a second photo, the one handler of a read, Clear, the bill's month, Keep this photo and a split, the
 * camera's answer and Android stopping the app. Photos are made-up readings ([PhotoSamples]) and a few bytes, never a
 * real bill. Today is Monday 16 Nov 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddExpensePhotoTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val root: File = Files.createTempDirectory("add-expense-photo").toFile()
    private val files = FakePhotoFiles(root)
    private val reader = FakePhotoReader()
    private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val today = LocalDate.of(2026, 11, 16)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
        root.deleteRecursively()
    }

    private fun tools(): PhotoTools = PhotoTools(
        reader = reader,
        files = files,
        canTakePhoto = true,
        cleanup = cleanup,
        work = Dispatchers.Unconfined,
        words = { "Word $it" },
    )

    private fun TestScope.form(
        saved: SavedStateHandle = SavedStateHandle(),
        expenses: ExpenseRepository = env.expenses,
    ): AddExpenseViewModel {
        val vm = viewModels.keep { AddExpenseViewModel(null, expenses, env.groups, env.clock, saved, photoTools = tools()) }
        backgroundScope.launch { vm.state.collect {} }
        testScheduler.runCurrent() // the screen is watching: state follows the form from here on
        return vm
    }

    /** Picks a photo that reads [text] and waits until its read ended. */
    private suspend fun AddExpenseViewModel.pick(text: PhotoText): AddExpenseUiState {
        reader.result = PhotoReadResult.Read(text)
        return afterRead { onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1")) }
    }

    /** Does [action] and waits until the read it starts ended (the outcome is told). */
    private suspend fun AddExpenseViewModel.afterRead(action: () -> Unit): AddExpenseUiState {
        val before = state.value.news?.id ?: 0
        action()
        return state.first { (it.news?.id ?: 0) > before }
    }

    @Test fun aPhotoFillsOnlyEmptyFields() = runTest {
        val vm = form()
        vm.onEvent(AddExpenseEvent.AmountChanged("250"))
        val state = vm.pick(PhotoSamples.bill)

        assertEquals(PhotoUi.Filled(FilledNote.ALL), state.photo)
        // The amount typed stays and says nothing of the photo; the empty fields are filled and say so.
        assertEquals("250", state.amountText)
        assertEquals("Apollo Pharmacy", state.whatFor)
        assertEquals(Category.MEDICAL, state.category)
        assertEquals(LocalDate.of(2026, 11, 15), state.date)
        assertEquals(setOf(PhotoField.WHAT_FOR, PhotoField.CATEGORY, PhotoField.DATE), state.photoFilled)
        // Never filled: Paid with, Split this, Count it in, Keep this photo.
        val empty = AddExpenseUiState.empty(today)
        assertEquals(empty.paidWith, state.paidWith)
        assertEquals(empty.scope, state.scope)
        assertFalse(state.splitThis)
        assertFalse(state.keepPhoto)
        assertNotNull(state.photoName)
        // The amount was filled, so the keyboard stays down.
        assertFalse(state.focusAmount)
        assertEquals(PhotoNews(state.photoFilled, state.news!!.id), state.news)
    }

    @Test fun aTypedFieldIsNeverChangedByAPhoto() = runTest {
        val vm = form()
        vm.onEvent(AddExpenseEvent.WhatForChanged("Medicines for mum"))
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.FOOD))
        vm.onEvent(AddExpenseEvent.PickDate)
        vm.onEvent(AddExpenseEvent.DatePicked(LocalDate.of(2026, 11, 10)))
        val state = vm.pick(PhotoSamples.bill)

        assertEquals("Medicines for mum", state.whatFor)
        assertEquals(Category.FOOD, state.category)
        assertEquals(LocalDate.of(2026, 11, 10), state.date)
        assertEquals("612.40", state.amountText)
        assertEquals(setOf(PhotoField.AMOUNT), state.photoFilled)
    }

    @Test fun openingTheDatePickerAloneKeepsThePhotoOffTheDate() = runTest {
        val vm = form()
        vm.onEvent(AddExpenseEvent.PickDate)
        vm.onEvent(AddExpenseEvent.DatePickerClosed)
        val state = vm.pick(PhotoSamples.bill)
        assertEquals(today, state.date)
        assertFalse(PhotoField.DATE in state.photoFilled)
    }

    @Test fun aSecondPhotoReplacesOnlyTheFirstPhotosValues() = runTest {
        val vm = form()
        val first = vm.pick(PhotoSamples.bill)
        val firstPhoto = first.photoName!!
        // The person changes what it was for: it is theirs now.
        vm.onEvent(AddExpenseEvent.WhatForChanged("Mum's medicines"))
        assertFalse(PhotoField.WHAT_FOR in vm.state.value.photoFilled)

        val second = vm.pick(PhotoSamples.priceTag)
        // The first photo's amount and category give way to the second's; its date, which the second has none of,
        // goes back to today; what was typed stays. The amount is grouped as F 168 writes it, "₹1,299" (BW6-5).
        assertEquals("1,299", second.amountText)
        assertTrue(second.printedPrice)
        assertTrue(second.showsPrintedPrice)
        assertEquals(Category.SHOPPING, second.category)
        assertEquals(today, second.date)
        assertEquals("Mum's medicines", second.whatFor)
        assertEquals(setOf(PhotoField.AMOUNT, PhotoField.CATEGORY), second.photoFilled)
        // One photo at a time: the first one's file goes once the second is read.
        assertTrue(second.photoName != firstPhoto)
        assertTrue(firstPhoto in files.deletedFromCache)
        assertFalse(second.photoName in files.deletedFromCache)
    }

    @Test fun aLateGuessDoesNotOverwriteThePhotosCategory() = runTest {
        // The person's own rule for "Gift for mum" is Shopping; its lookup is held until the photo has been read.
        val rules = HeldRules(env.db.categoryRuleDao(), CategoryRule(CategoryGuesser.merchantKey("Gift for mum"), Category.SHOPPING))
        val expenses = ExpenseRepository(env.db.expenseDao(), rules, env.transactions, env.clock)
        val vm = form(expenses = expenses)

        vm.onEvent(AddExpenseEvent.WhatForChanged("Gift for mum")) // the guess starts and waits for the rule
        val state = vm.pick(PhotoSamples.bill)
        assertEquals(Category.MEDICAL, state.category)
        assertTrue(PhotoField.CATEGORY in state.photoFilled)

        rules.release() // the guess's answer arrives late
        assertEquals(Category.MEDICAL, vm.state.value.category)
        assertTrue(PhotoField.CATEGORY in vm.state.value.photoFilled)
    }

    @Test fun clearWhatThePhotoFilledKeepsTypedFields() = runTest {
        val vm = form()
        vm.onEvent(AddExpenseEvent.AmountChanged("250"))
        vm.onEvent(AddExpenseEvent.PaidWithChosen(com.expenses.app.data.model.PaidWith.UPI))
        val filled = vm.pick(PhotoSamples.bill)
        val photo = filled.photoName!!
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(true))

        vm.onEvent(AddExpenseEvent.PhotoRowTapped)
        assertEquals(PhotoSheetKind.AfterPhoto, vm.state.value.sheet)
        vm.onEvent(AddExpenseEvent.ClearPhoto)
        val state = vm.state.first { it.photoName == null }

        assertEquals("250", state.amountText)
        assertEquals(com.expenses.app.data.model.PaidWith.UPI, state.paidWith)
        assertEquals("", state.whatFor)
        assertEquals(Category.OTHER, state.category)
        assertEquals(today, state.date)
        assertTrue(state.photoFilled.isEmpty())
        assertEquals(PhotoUi.Idle, state.photo)
        assertFalse(state.keepPhoto)
        assertNull(state.sheet)
        assertTrue(photo in files.deletedFromCache)
    }

    @Test fun theBillsDateInOctoberMakesTheFooterOctober() = runTest {
        val vm = form()
        val state = vm.pick(billOn(LocalDate.of(2026, 10, 30)))
        assertEquals(LocalDate.of(2026, 10, 30), state.date)
        assertEquals(YearMonth.of(2026, 10), state.month)
        assertEquals(YearMonth.of(2026, 10), state.otherMonth)

        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }.addedId!!
        val row = env.expenses.get(added)!!
        assertEquals(LocalDate.of(2026, 10, 30), row.occurredAt.atZone(env.clock.zone).toLocalDate())
    }

    @Test fun aSplitNeverKeepsThePhoto() = runTest {
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(true))
        assertTrue(vm.state.value.keepPhoto)

        vm.onEvent(AddExpenseEvent.SplitThisChanged(true))
        assertFalse(vm.state.value.keepPhoto)
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(true))
        assertFalse(vm.state.value.keepPhoto)
        assertNotNull(vm.splitDraft())
        assertTrue(files.keptNames.isEmpty())

        // Split this off brings the switch back, off.
        vm.onEvent(AddExpenseEvent.SplitThisChanged(false))
        assertFalse(vm.state.value.keepPhoto)
    }

    @Test fun keepThisPhotoAddsThePhotoWithTheExpense() = runTest {
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(true))
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        val kept = env.expenses.get(added.addedId!!)!!.photoFile
        assertNotNull(kept)
        assertEquals(setOf(kept), files.keptNames)
        assertFalse(added.photoNotKept)
    }

    @Test fun aFullPhoneAddsTheExpenseWithoutItsPhoto() = runTest {
        files.keepResult = KeepResult.NoSpace
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(true))
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertNull(env.expenses.get(added.addedId!!)!!.photoFile)
        assertTrue(added.photoNotKept)
        // S15: Expense added names the reason.
        assertTrue(added.photoPhoneFull)
    }

    /** CL-4 (S15): a photo that could not be kept for any other reason is told too, without "this phone is full". */
    @Test fun aPhotoThatCouldNotBeKeptIsToldOnExpenseAdded() = runTest {
        files.keepResult = KeepResult.Failed
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(true))
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertNull(env.expenses.get(added.addedId!!)!!.photoFile)
        assertTrue(added.photoNotKept)
        assertFalse(added.photoPhoneFull)
    }

    @Test fun aKeptPhotoIsNotToldAsNotKept() = runTest {
        files.keepResult = KeepResult.Kept("0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg")
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(true))
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertEquals("0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg", env.expenses.get(added.addedId!!)!!.photoFile)
        assertFalse(added.photoNotKept)
        assertFalse(added.photoPhoneFull)
    }

    @Test fun withoutKeepTheExpenseHasNoPhoto() = runTest {
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertNull(env.expenses.get(added.addedId!!)!!.photoFile)
        assertTrue(files.keptNames.isEmpty())
    }

    @Test fun anEmptyCameraFileIsACancel() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.onEvent(AddExpenseEvent.PhotoRowTapped)
        vm.state.first { it.sheet == PhotoSheetKind.Choose }
        vm.onEvent(AddExpenseEvent.TakePhoto)
        val opened = vm.state.first { it.launch != null }
        assertTrue(opened.launch is PhotoLaunch.Camera)
        assertNull(opened.sheet)
        vm.onEvent(AddExpenseEvent.PhotoLaunched)
        val pending = saved.get<String>("photo_pending")!!

        vm.onEvent(AddExpenseEvent.PhotoTaken(true)) // the camera app said yes but wrote nothing
        val state = vm.state.first { it.launch == null }
        assertNull(state.photoName)
        assertEquals(PhotoUi.Idle, state.photo)
        assertTrue(reader.readFiles.isEmpty())
        assertTrue(pending in files.deletedFromCache)
        assertNull(saved.get<String>("photo_pending"))
    }

    @Test fun aCameraFileWithBytesIsReadEvenWhenTheResultWasFalse() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.onEvent(AddExpenseEvent.TakePhoto)
        vm.onEvent(AddExpenseEvent.PhotoLaunched)
        val pending = saved.get<String>("photo_pending")!!
        files.cacheFile(pending)!!.writeBytes(byteArrayOf(1, 2, 3))

        val state = vm.afterRead { vm.onEvent(AddExpenseEvent.PhotoTaken(false)) }
        assertEquals(pending, state.photoName)
        assertEquals(PhotoUi.Filled(FilledNote.ALL), state.photo)
        assertEquals(listOf(pending), reader.readFiles.map { it.name })
    }

    @Test fun noCameraAppOpensThePickerInstead() = runTest {
        val saved = SavedStateHandle()
        val vm = form(saved)
        vm.onEvent(AddExpenseEvent.TakePhoto)
        vm.onEvent(AddExpenseEvent.PhotoLaunched)
        val pending = saved.get<String>("photo_pending")!!
        vm.onEvent(AddExpenseEvent.CameraNotFound)
        vm.state.first { it.launch == PhotoLaunch.Picker }
        assertTrue(pending in files.deletedFromCache)
    }

    @Test fun processDeathKeepsThePendingPhoto() = runTest {
        val saved = SavedStateHandle()
        val before = form(saved)
        before.onEvent(AddExpenseEvent.AmountChanged("80"))
        before.onEvent(AddExpenseEvent.TakePhoto)
        before.onEvent(AddExpenseEvent.PhotoLaunched)
        val pending = saved.get<String>("photo_pending")!!
        // The camera app writes the photo while Android stops the app; the form comes back from saved state.
        files.cacheFile(pending)!!.writeBytes(byteArrayOf(1, 2, 3))
        val restored = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })

        val after = form(restored)
        assertEquals("80", after.state.value.amountText)
        val state = after.afterRead { after.onEvent(AddExpenseEvent.PhotoTaken(true)) }
        assertEquals(pending, state.photoName)
        assertEquals("80", state.amountText)
        assertEquals("Apollo Pharmacy", state.whatFor)
    }

    @Test fun aRestoredFormKeepsWhatThePhotoFilled() = runTest {
        val saved = SavedStateHandle()
        val before = form(saved)
        val filled = before.pick(PhotoSamples.priceTag)
        before.onEvent(AddExpenseEvent.KeepPhotoChanged(true))
        val restored = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
        val reads = reader.readFiles.size

        val state = form(restored).state.value
        assertEquals(filled.photoName, state.photoName)
        assertEquals(PhotoUi.Filled(FilledNote.ALL), state.photo)
        assertEquals(filled.photoFilled, state.photoFilled)
        assertTrue(state.showsPrintedPrice)
        assertTrue(state.keepPhoto)
        // A read that ended is not read again.
        assertEquals(reads, reader.readFiles.size)
        // Nothing read from the photo is in saved state: only the values filled, as typed values are.
        assertFalse(saved.keys().any { saved.get<Any?>(it).toString().contains("Thank you") })
    }

    @Test fun theFormsPhotoIsDeletedOnceTheFormIsGone() = runTest {
        val vm = form()
        val photo = vm.pick(PhotoSamples.bill).photoName!!
        viewModels.clear()
        assertTrue(photo in files.deletedFromCache)
    }

    @Test fun aPhotoWithoutAPriceFocusesTheAmount() = runTest {
        val vm = form()
        val state = vm.pick(PhotoSamples.coffee)
        assertEquals(PhotoUi.Filled(FilledNote.NO_AMOUNT), state.photo)
        assertEquals("", state.amountText)
        assertEquals("Word ${com.expenses.app.R.string.photo_word_coffee}", state.whatFor)
        assertTrue(state.focusAmount)
        // The screen focuses it once and says so; the outcome is told once too.
        vm.onEvent(AddExpenseEvent.AmountFocused)
        vm.onEvent(AddExpenseEvent.NewsTold)
        val after = vm.state.first { !it.focusAmount }
        assertNull(after.news)
    }

    @Test fun aBillInAnotherCurrencyLeavesTheAmountAndNamesIt() = runTest {
        val vm = form()
        val state = vm.pick(PhotoSamples.dollarBill)
        assertEquals("", state.amountText)
        assertEquals("USD", state.billCurrency)
        assertFalse(PhotoField.AMOUNT in state.photoFilled)
        assertEquals("Harbour Cafe", state.whatFor)
        assertTrue(state.focusAmount)
    }

    @Test fun aPhotoWithNothingToReadSaysSo() = runTest {
        val vm = form()
        vm.onEvent(AddExpenseEvent.WhatForChanged("Lunch"))
        val state = vm.pick(PhotoSamples.nothing)
        assertEquals(PhotoUi.CouldNotRead, state.photo)
        assertEquals(PhotoNews(null, state.news!!.id), state.news)
        assertEquals("Lunch", state.whatFor)
        assertTrue(state.photoFilled.isEmpty())
        // The photo stays in the form, so it can be kept.
        assertNotNull(state.photoName)
        vm.onEvent(AddExpenseEvent.PhotoRowTapped)
        assertEquals(PhotoSheetKind.Choose, vm.state.value.sheet)
    }

    @Test fun theRowShowsTheReaderGettingReadyThenReads() = runTest {
        reader.readyOnPrepare = false
        val vm = form()
        vm.onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1"))
        vm.state.first { it.photo == PhotoUi.GettingReady(null) }
        reader.state.value = PhotoReadiness.Downloading(42)
        vm.state.first { it.photo == PhotoUi.GettingReady(42) }
        reader.state.value = PhotoReadiness.Failed
        vm.state.first { it.photo == PhotoUi.SetupFailed }

        // A tap tries again and reads the same photo once ready.
        val photo = vm.state.value.photoName!!
        reader.readyOnPrepare = true
        val state = vm.afterRead { vm.onEvent(AddExpenseEvent.PhotoRowTapped) }
        assertEquals(PhotoUi.Filled(FilledNote.ALL), state.photo)
        assertEquals(photo, state.photoName)
        assertEquals(listOf(photo), reader.readFiles.map { it.name })
    }

    @Test fun offlineSaysTheReaderNeedsInternet() = runTest {
        reader.readyOnPrepare = false
        val vm = form()
        vm.onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1"))
        vm.state.first { it.photo == PhotoUi.GettingReady(null) }
        reader.state.value = PhotoReadiness.Offline
        assertEquals(PhotoUi.Offline, vm.state.first { it.photo !is PhotoUi.GettingReady }.photo)
    }

    @Test fun withoutPlayServicesTheRowIsNotAButton() = runTest {
        reader.playServices = false
        val vm = form()
        assertEquals(PhotoUi.NeedsPlayServices, vm.state.value.photo)
        assertFalse(PhotoUi.canTap(vm.state.value.photo))
        vm.onEvent(AddExpenseEvent.PhotoRowTapped)
        assertNull(vm.state.value.sheet)
    }

    @Test fun theFirstTapGetsTheReaderReady() = runTest {
        val vm = form()
        assertEquals(0, reader.prepared)
        vm.onEvent(AddExpenseEvent.PhotoRowTapped)
        assertEquals(1, reader.prepared)
        vm.onEvent(AddExpenseEvent.SheetClosed)
        assertNull(vm.state.value.sheet)
        assertNull(vm.state.value.photoName)
    }

    /** W6 review (BW6-1): a tap on the chip the photo chose makes it the person's, so no later photo or Clear moves it. */
    @Test fun tappingThePhotosChipKeepsItThroughASecondPhotoAndClear() = runTest {
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.MEDICAL))
        assertEquals(setOf(PhotoField.AMOUNT, PhotoField.WHAT_FOR, PhotoField.DATE), vm.state.value.photoFilled)

        val again = vm.pick(PhotoSamples.bill)
        assertEquals(Category.MEDICAL, again.category)
        assertFalse(PhotoField.CATEGORY in again.photoFilled)
        val priceTag = vm.pick(PhotoSamples.priceTag)
        assertEquals(Category.MEDICAL, priceTag.category)
        assertFalse(PhotoField.CATEGORY in priceTag.photoFilled)

        vm.onEvent(AddExpenseEvent.ClearPhoto)
        val cleared = vm.state.first { it.photoName == null }
        assertEquals(Category.MEDICAL, cleared.category)
    }

    /**
     * W6 review (BW6-1): opening the date picker on the photo's date and cancelling it leaves the date the photo's, with
     * its words, so the next photo's date replaces it; the form never falls back to today without saying so.
     */
    @Test fun aCancelledDatePickerLeavesThePhotosDateToTheNextPhoto() = runTest {
        val vm = form()
        vm.pick(billOn(LocalDate.of(2026, 10, 30)))
        vm.onEvent(AddExpenseEvent.PickDate)
        vm.onEvent(AddExpenseEvent.DatePickerClosed)
        assertEquals(LocalDate.of(2026, 10, 30), vm.state.value.date)
        assertTrue(PhotoField.DATE in vm.state.value.photoFilled)

        val same = vm.pick(billOn(LocalDate.of(2026, 10, 30)))
        assertEquals(LocalDate.of(2026, 10, 30), same.date)
        assertTrue(PhotoField.DATE in same.photoFilled)
        assertEquals(YearMonth.of(2026, 10), same.month)

        val other = vm.pick(billOn(LocalDate.of(2026, 10, 28)))
        assertEquals(LocalDate.of(2026, 10, 28), other.date)
        assertTrue(PhotoField.DATE in other.photoFilled)

        // A date picked is the person's: no photo changes it after that.
        vm.onEvent(AddExpenseEvent.PickDate)
        vm.onEvent(AddExpenseEvent.DatePicked(LocalDate.of(2026, 11, 2)))
        val picked = vm.pick(billOn(LocalDate.of(2026, 10, 30)))
        assertEquals(LocalDate.of(2026, 11, 2), picked.date)
        assertFalse(PhotoField.DATE in picked.photoFilled)
    }

    /** W6 review (BW6-1): what is the person's keeps its value even if its tag was somehow left; only the tag goes. */
    @Test fun clearingThePhotosValuesKeepsACategoryAndDateThatAreThePersons() {
        val form = AddExpenseUiState.empty(today).copy(
            amountText = "612.40",
            category = Category.MEDICAL,
            date = LocalDate.of(2026, 10, 30),
            photoFilled = setOf(PhotoField.AMOUNT, PhotoField.CATEGORY, PhotoField.DATE),
        )
        val kept = form.withoutPhotoValues(keepCategory = true, keepDate = true)
        assertEquals("", kept.amountText)
        assertEquals(Category.MEDICAL, kept.category)
        assertEquals(LocalDate.of(2026, 10, 30), kept.date)
        assertTrue(kept.photoFilled.isEmpty())

        val cleared = form.withoutPhotoValues()
        assertEquals(Category.OTHER, cleared.category)
        assertEquals(today, cleared.date)
    }

    @Test fun editingAFieldTakesItsWordsAway() = runTest {
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.AmountChanged("600"))
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.FOOD))
        vm.onEvent(AddExpenseEvent.DatePicked(today))
        assertEquals(setOf(PhotoField.WHAT_FOR), vm.state.value.photoFilled)
        vm.onEvent(AddExpenseEvent.WhatForChanged("Apollo"))
        assertTrue(vm.state.value.photoFilled.isEmpty())
    }
}

/**
 * The person's category rules with one more, [held], whose lookup waits until [release] and then answers at once (no
 * database), so what the lookup's caller does next has happened when [release] returns.
 */
private class HeldRules(private val real: CategoryRuleDao, private val held: CategoryRule) : CategoryRuleDao by real {
    private val gate = CompletableDeferred<Unit>()

    fun release() {
        gate.complete(Unit)
    }

    override suspend fun get(merchantKey: String): CategoryRule? {
        if (merchantKey != held.merchantKey) return real.get(merchantKey)
        gate.await()
        return held
    }
}
