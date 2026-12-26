package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.db.CategoryRuleDao
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.Expense
import com.expenses.app.data.repository.BuiltInNames
import com.expenses.app.data.repository.CustomCategoryRepository
import com.expenses.app.data.repository.CustomCategorySave
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.photo.FakePhotoFiles
import com.expenses.app.photo.FakePhotoReader
import com.expenses.app.photo.KeepResult
import com.expenses.app.photo.PhotoFiles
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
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
 * camera's answer and Android stopping the app. Keep this photo is on whenever a photo is in, unless the person turned
 * it off in this form (owner, 23 Dec, questions.md OW-6). Photos are made-up readings ([PhotoSamples]) and a few bytes,
 * never a real bill. Today is Monday 16 Nov 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddExpensePhotoTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val root: File = Files.createTempDirectory("add-expense-photo").toFile()
    private val files = FakePhotoFiles(root)
    private val categories = CustomCategoryRepository(env.db.customCategoryDao(), env.db.categoryRuleDao(), env.transactions) {
        BuiltInNames
    }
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

    private fun tools(files: PhotoFiles): PhotoTools = PhotoTools(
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
        photoFiles: PhotoFiles = files,
        customCategories: Flow<List<CustomCategory>> = flowOf(emptyList()),
    ): AddExpenseViewModel {
        val vm = viewModels.keep {
            AddExpenseViewModel(null, expenses, env.groups, env.clock, saved, customCategories, photoTools = tools(photoFiles))
        }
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

    /**
     * Does [event] and gives the first state [done] holds for. A read that just ended may still be handing its state on
     * from the thread it ran on, so what [event] gives is waited for, not read at once.
     */
    private suspend fun AddExpenseViewModel.after(
        event: AddExpenseEvent,
        done: (AddExpenseUiState) -> Boolean,
    ): AddExpenseUiState {
        onEvent(event)
        return state.first(done)
    }

    /** The person's tap on Keep this photo's switch. */
    private suspend fun AddExpenseViewModel.turnKeep(on: Boolean): AddExpenseUiState =
        after(AddExpenseEvent.KeepPhotoChanged(on)) { it.keepPhotoChoice == on }

    /** Split this turned on or off. */
    private suspend fun AddExpenseViewModel.turnSplit(on: Boolean): AddExpenseUiState =
        after(AddExpenseEvent.SplitThisChanged(on)) { it.splitThis == on }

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
        // Never filled: Paid with, Split this, Count it in.
        val empty = AddExpenseUiState.empty(today)
        assertEquals(empty.paidWith, state.paidWith)
        assertEquals(empty.scope, state.scope)
        assertFalse(state.splitThis)
        // Keep this photo is on with the photo (OW-6).
        assertTrue(state.keepPhoto)
        assertNotNull(state.photoName)
        // The amount was filled, so the keyboard stays down.
        assertFalse(state.focusAmount)
        assertEquals(PhotoNews(state.photoFilled, state.news!!.id), state.news)
    }

    @Test fun aTypedFieldIsNeverChangedByAPhoto() = runTest {
        val vm = form()
        // The chip first, so no guess starts: with this unconfined Main its answer could be written over the chip.
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.FOOD))
        vm.onEvent(AddExpenseEvent.WhatForChanged("Medicines for mum"))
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
        val typed = vm.after(AddExpenseEvent.WhatForChanged("Mum's medicines")) { it.whatFor == "Mum's medicines" }
        assertFalse(PhotoField.WHAT_FOR in typed.photoFilled)

        val second = vm.pick(PhotoSamples.priceTag)
        // The first photo's amount and category give way to the second's; its date, which the second has none of,
        // goes back to today; what was typed stays. The amount is plain digits, drawn "₹1,299" (F 168, BW11-10).
        assertEquals("1299", second.amountText)
        assertTrue(second.printedPrice)
        assertTrue(second.showsPrintedPrice)
        assertEquals(Category.SHOPPING, second.category)
        assertEquals(today, second.date)
        assertEquals("Mum's medicines", second.whatFor)
        assertEquals(setOf(PhotoField.AMOUNT, PhotoField.CATEGORY), second.photoFilled)
        // One photo at a time: the first one's file goes as the second comes in.
        assertTrue(second.photoName != firstPhoto)
        assertTrue(firstPhoto in files.deletedFromCache)
        assertFalse(second.photoName in files.deletedFromCache)
    }

    /** The reader is still being downloaded: the first photo does not wait for that, as only this form knows its file. */
    @Test fun theFirstPhotoGoesAsTheSecondComesInAlsoBeforeEitherIsRead() = runTest {
        reader.readyOnPrepare = false
        val vm = form()
        val first = vm.after(AddExpenseEvent.PhotoPicked("content://media/picker/0/1")) { it.photoName != null }.photoName!!
        val second = vm.after(AddExpenseEvent.PhotoPicked("content://media/picker/0/2")) { it.photoName != first }.photoName!!
        assertEquals(PhotoUi.GettingReady(null), vm.state.value.photo)
        assertFalse(files.cacheFile(first)!!.exists())
        assertTrue(files.cacheFile(second)!!.exists())
        assertEquals(second, vm.photoForSplit())
    }

    /** A photo that would come into the form under Split it is given up; the form keeps the one it has. */
    @Test fun goingOnToSplitItGivesUpAPhotoStillBeingCopied() = runTest {
        val slow = SlowCopies(files)
        slow.release("content://media/picker/0/1")
        val vm = form(photoFiles = slow)
        val filled = vm.pick(PhotoSamples.bill)
        vm.after(AddExpenseEvent.PhotoPicked(PICKED)) { it.photo == PhotoUi.Reading }

        assertEquals(filled.photoName, vm.photoForSplit())
        slow.release(PICKED)
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(PICKED), slow.givenUp)
        assertEquals(filled.photoName, vm.state.value.photoName)
        assertEquals(filled.photo, vm.state.value.photo)
        assertTrue(files.cacheFile(filled.photoName!!)!!.exists())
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
        assertTrue(filled.keepPhoto)

        assertEquals(PhotoSheetKind.AfterPhoto, vm.after(AddExpenseEvent.PhotoRowTapped) { it.sheet != null }.sheet)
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

    /** OW-6: no photo, nothing to keep; a photo in, Keep this photo is on, read or not, and before the read ends. */
    @Test fun keepThisPhotoIsOnWheneverAPhotoIsIn() = runTest {
        val vm = form()
        assertFalse(vm.state.value.keepPhoto)

        // A photo that cannot be read is still the record the person took: kept unless they turn it off.
        reader.result = PhotoReadResult.CouldNotRead
        val unread = vm.afterRead { vm.onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1")) }
        assertEquals(PhotoUi.CouldNotRead, unread.photo)
        assertTrue(unread.keepPhoto)

        // While the reader is still getting ready the photo is in, and the switch already on.
        reader.state.value = PhotoReadiness.Downloading(null)
        reader.readyOnPrepare = false
        vm.onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/2"))
        val waiting = vm.state.first { it.photo is PhotoUi.GettingReady }
        assertNotNull(waiting.photoName)
        assertTrue(waiting.keepPhoto)
    }

    /** OW-6 (BS14-6): the person's Off holds for this form, also through another photo; On again holds too. */
    @Test fun keepThisPhotoTurnedOffStaysOffThroughASecondPhoto() = runTest {
        val vm = form()
        assertTrue(vm.pick(PhotoSamples.bill).keepPhoto)
        assertFalse(vm.turnKeep(false).keepPhoto)

        val second = vm.pick(PhotoSamples.priceTag)
        assertEquals("1299", second.amountText)
        assertFalse(second.keepPhoto)

        assertTrue(vm.turnKeep(true).keepPhoto)
        assertTrue(vm.pick(PhotoSamples.bill).keepPhoto)
    }

    /** OW-6: Clear takes the photo and its Keep row away; a new photo is kept again, unless the person had turned it off. */
    @Test fun aPhotoAfterClearIsKeptUnlessThePersonTurnedItOff() = runTest {
        val vm = form()
        vm.pick(PhotoSamples.bill)
        assertFalse(vm.after(AddExpenseEvent.ClearPhoto) { it.photoName == null }.keepPhoto)
        assertTrue(vm.pick(PhotoSamples.priceTag).keepPhoto)

        vm.turnKeep(false)
        vm.after(AddExpenseEvent.ClearPhoto) { it.photoName == null }
        assertFalse(vm.pick(PhotoSamples.bill).keepPhoto)
    }

    /** F12, F 175: a split never keeps its photo. OW-6: Split this off gives back the switch, on. */
    @Test fun aSplitNeverKeepsThePhoto() = runTest {
        val vm = form()
        assertTrue(vm.pick(PhotoSamples.bill).keepPhoto)

        assertFalse(vm.turnSplit(true).keepPhoto)
        // The row has no switch then; an event for it changes nothing.
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(true))
        vm.onEvent(AddExpenseEvent.KeepPhotoChanged(false))
        assertNotNull(vm.splitDraft())
        // A split goes on to Split it; Add keeps nothing.
        vm.onEvent(AddExpenseEvent.Add)
        assertTrue(files.keptNames.isEmpty())

        // Split this off brings the switch back, on: the person never turned it off.
        val back = vm.turnSplit(false)
        assertTrue(back.keepPhoto)
        assertNull(back.keepPhotoChoice)
    }

    /** OW-6: a photo taken while Split this is on is not kept; with Split this off it is, as any photo. */
    @Test fun aPhotoTakenForASplitIsKeptOnceSplitThisIsOff() = runTest {
        val vm = form()
        vm.turnSplit(true)
        assertFalse(vm.pick(PhotoSamples.bill).keepPhoto)
        assertTrue(vm.turnSplit(false).keepPhoto)

        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertNotNull(env.expenses.get(added.addedId!!)!!.photoFile)
    }

    /** OW-6: Split this off gives back the person's choice: off when they had turned it off. */
    @Test fun splitThisOffGivesBackKeepThisPhotoTurnedOff() = runTest {
        val vm = form()
        assertTrue(vm.pick(PhotoSamples.bill).keepPhoto)
        vm.turnKeep(false)
        vm.turnSplit(true)
        assertFalse(vm.turnSplit(false).keepPhoto)
        // Still theirs to turn on.
        assertTrue(vm.turnKeep(true).keepPhoto)
    }

    /** OW-6: with nothing touched, "Add to November" keeps the photo with the expense. */
    @Test fun aPhotoIsKeptWithTheExpenseByDefault() = runTest {
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        val kept = env.expenses.get(added.addedId!!)!!.photoFile
        assertNotNull(kept)
        assertEquals(setOf(kept), files.keptNames)
        assertFalse(added.photoNotKept)
    }

    /** K2: a photo that filled nothing is still the record the person took, so it is kept with what they typed. */
    @Test fun aPhotoThatCouldNotBeReadIsKeptToo() = runTest {
        reader.result = PhotoReadResult.CouldNotRead
        val vm = form()
        vm.afterRead { vm.onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1")) }
        vm.onEvent(AddExpenseEvent.AmountChanged("80"))
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertEquals(files.keptNames.single(), env.expenses.get(added.addedId!!)!!.photoFile)
    }

    /** b9, F34, with OW-6: the default keeps the photo, so a full phone is told without the person asking for anything. */
    @Test fun aFullPhoneAddsTheExpenseWithoutItsPhoto() = runTest {
        files.keepResult = KeepResult.NoSpace
        val vm = form()
        vm.pick(PhotoSamples.bill)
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
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertNull(env.expenses.get(added.addedId!!)!!.photoFile)
        assertTrue(added.photoNotKept)
        assertFalse(added.photoPhoneFull)
    }

    /**
     * OW-6: keeping is the default now, so nothing that goes wrong while keeping may cost the expense: an error thrown
     * there is "could not be kept", the expense is added and Expense added says so.
     */
    @Test fun keepingThatThrowsStillAddsTheExpense() = runTest {
        val throwing = object : PhotoFiles by files {
            override suspend fun keep(name: String): KeepResult = throw IllegalStateException("made up")
        }
        val vm = form(photoFiles = throwing)
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        val row = env.expenses.get(added.addedId!!)!!
        assertEquals(61_240L, row.amountMinor)
        assertNull(row.photoFile)
        assertTrue(added.photoNotKept)
        assertFalse(added.photoPhoneFull)
        assertFalse(added.saving)
    }

    /**
     * OW-6: every photo is copied before its expense is stored now, so Back right after "Add to November" must not lose
     * the expense, nor delete the form's photo under the copy being made.
     */
    @Test fun leavingWhileThePhotoIsBeingKeptStillAddsTheExpense() = runTest {
        val keeping = CompletableDeferred<Unit>()
        val mayGoOn = CompletableDeferred<Unit>()
        var photoWasThere = false
        val slow = object : PhotoFiles by files {
            override suspend fun keep(name: String): KeepResult {
                keeping.complete(Unit)
                mayGoOn.await()
                photoWasThere = files.hasPhoto(name)
                return files.keep(name)
            }
        }
        val vm = form(photoFiles = slow)
        val photo = vm.pick(PhotoSamples.bill).photoName!!
        vm.onEvent(AddExpenseEvent.Add)
        keeping.await()

        viewModels.leave() // Back: the form is gone
        assertTrue(files.deletedFromCache.isEmpty())
        mayGoOn.complete(Unit)
        viewModels.clear()
        cleanup.coroutineContext.job.children.forEach { it.join() }

        assertTrue(photoWasThere)
        val row = env.expenses.observeLatest(limit = 5).first().single().expense
        assertEquals(61_240L, row.amountMinor)
        assertEquals(files.keptNames.single(), row.photoFile)
        assertEquals(listOf(photo), files.deletedFromCache)
    }

    /** A picker whose photo is copied only once [release]d (a cloud photo), then as [real] copies it. */
    private class SlowCopies(private val real: PhotoFiles) : PhotoFiles by real {
        private val gates = mutableMapOf<String, CompletableDeferred<Unit>>()

        /** The addresses whose copy was given up. */
        val givenUp = mutableListOf<String>()

        private fun gate(uri: String) = gates.getOrPut(uri) { CompletableDeferred() }

        fun release(uri: String) = gate(uri).complete(Unit)

        override suspend fun copyIntoCache(uri: String): String? {
            try {
                gate(uri).await()
            } catch (e: CancellationException) {
                givenUp += uri
                throw e
            }
            return real.copyIntoCache(uri)
        }
    }

    private suspend fun photoOf(added: AddExpenseUiState): String? = env.expenses.get(added.addedId!!)!!.photoFile

    /** W10 review, BW10-5: Add while the picked photo is still being copied waits for it, and nothing is read from it. */
    @Test fun addWhileThePhotoIsBeingCopiedKeepsIt() = runTest {
        val slow = SlowCopies(files)
        val vm = form(photoFiles = slow)
        reader.result = PhotoReadResult.Read(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.AmountChanged("250"))
        // The row says so at once, before there is a photo in the form.
        val copying = vm.after(AddExpenseEvent.PhotoPicked(PICKED)) { it.photo == PhotoUi.Reading }
        assertNull(copying.photoName)

        vm.onEvent(AddExpenseEvent.Add)
        assertTrue(vm.state.first { it.saving }.addedId == null)
        slow.release(PICKED)
        val added = vm.state.first { it.addedId != null }

        assertEquals(files.keptNames.single(), photoOf(added))
        assertFalse(added.photoNotKept)
        // What was added is what the form said at the tap: the photo filled nothing.
        assertEquals("", added.whatFor)
        assertNull(env.expenses.get(added.addedId!!)!!.counterparty)
        assertNull(added.news)
    }

    @Test fun aCopyThatNeverEndsAddsTheExpenseAndSaysThePhotoWasNotKept() = runTest {
        val slow = SlowCopies(files)
        val vm = form(photoFiles = slow)
        vm.onEvent(AddExpenseEvent.AmountChanged("250"))
        vm.after(AddExpenseEvent.PhotoPicked(PICKED)) { it.photo == PhotoUi.Reading }
        vm.onEvent(AddExpenseEvent.Add)

        val added = vm.state.first { it.addedId != null } // the time limit passes on the test's clock

        assertNull(photoOf(added))
        assertTrue(added.photoNotKept)
        assertEquals(25_000L, env.expenses.get(added.addedId!!)!!.amountMinor)
        assertEquals(listOf(PICKED), slow.givenUp)
        assertTrue(files.keptNames.isEmpty())
    }

    @Test fun aSecondPhotoStillBeingCopiedIsKeptAndNeverTheFirst() = runTest {
        val kept = mutableListOf<String>()
        val slow = SlowCopies(object : PhotoFiles by files {
            override suspend fun keep(name: String): KeepResult = files.keep(name).also { kept += name }
        })
        val vm = form(photoFiles = slow)
        slow.release("content://media/picker/0/1")
        val first = vm.pick(PhotoSamples.bill).photoName!!

        vm.after(AddExpenseEvent.PhotoPicked(PICKED)) { it.photo == PhotoUi.Reading }
        vm.onEvent(AddExpenseEvent.Add)
        slow.release(PICKED)
        val added = vm.state.first { it.addedId != null }

        assertEquals(1, kept.size)
        assertTrue(kept.single() != first)
        assertEquals(files.keptNames.single(), photoOf(added))
        // And when the second does not come, the first is not kept in its place.
        val other = form(photoFiles = slow)
        other.pick(PhotoSamples.bill)
        other.after(AddExpenseEvent.PhotoPicked("content://media/picker/0/9")) { it.photo == PhotoUi.Reading }
        other.onEvent(AddExpenseEvent.Add)
        val without = other.state.first { it.addedId != null }
        assertNull(photoOf(without))
        assertTrue(without.photoNotKept)
        assertEquals(1, kept.size)
    }

    @Test fun aPhotoTakenWhileAPickedOneIsBeingCopiedIsTheOneKept() = runTest {
        val slow = SlowCopies(files)
        val saved = SavedStateHandle()
        val vm = form(saved, photoFiles = slow)
        vm.after(AddExpenseEvent.PhotoPicked(PICKED)) { it.photo == PhotoUi.Reading }
        vm.onEvent(AddExpenseEvent.TakePhoto)
        vm.onEvent(AddExpenseEvent.PhotoLaunched)
        val taken = saved.get<String>("photo_pending")!!
        files.cacheFile(taken)!!.writeBytes(byteArrayOf(1, 2, 3))

        val state = vm.afterRead { vm.onEvent(AddExpenseEvent.PhotoTaken(true)) }

        assertEquals(taken, state.photoName)
        assertEquals(listOf(PICKED), slow.givenUp)
    }

    @Test fun keepTurnedOffDoesNotWaitForThePhotoBeingCopied() = runTest {
        val slow = SlowCopies(files)
        slow.release("content://media/picker/0/1")
        val vm = form(photoFiles = slow)
        vm.pick(PhotoSamples.bill)
        vm.turnKeep(false)
        vm.after(AddExpenseEvent.PhotoPicked(PICKED)) { it.photo == PhotoUi.Reading }
        val was = testScheduler.currentTime
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertEquals(was, testScheduler.currentTime)
        assertNull(photoOf(added))
        assertFalse(added.photoNotKept)
        assertEquals(listOf(PICKED), slow.givenUp)
    }

    @Test fun aPickThatGivesNoPhotoLeavesTheRowAsItWas() = runTest {
        val slow = SlowCopies(files)
        slow.release("content://media/picker/0/1")
        val vm = form(photoFiles = slow)
        val filled = vm.pick(PhotoSamples.bill)
        files.pickedBytes = null
        vm.after(AddExpenseEvent.PhotoPicked(PICKED)) { it.photo == PhotoUi.Reading }
        slow.release(PICKED)
        val after = vm.state.first { it.photo != PhotoUi.Reading }
        assertEquals(filled.photo, after.photo)
        assertEquals(filled.photoName, after.photoName)
        assertEquals("612.40", after.amountText)
    }

    /** Back while the photo is being copied gives it up; Back right after Add does not (the expense has it). */
    @Test fun leavingGivesTheCopyUpUnlessTheExpenseIsBeingAdded() = runTest {
        val slow = SlowCopies(files)
        form(photoFiles = slow).after(AddExpenseEvent.PhotoPicked("content://media/picker/0/7")) { it.photo == PhotoUi.Reading }
        viewModels.leave()
        cleanup.coroutineContext.job.children.forEach { it.join() }
        assertEquals(listOf("content://media/picker/0/7"), slow.givenUp)

        val vm = form(photoFiles = slow)
        vm.onEvent(AddExpenseEvent.AmountChanged("250"))
        vm.after(AddExpenseEvent.PhotoPicked(PICKED)) { it.photo == PhotoUi.Reading }
        vm.onEvent(AddExpenseEvent.Add)
        viewModels.leave()
        slow.release(PICKED)
        cleanup.coroutineContext.job.children.forEach { it.join() }

        val row = env.expenses.observeLatest(limit = 5).first().single().expense
        assertEquals(files.keptNames.single(), row.photoFile)
        // Nothing is left in the cache once the form is gone.
        assertTrue(File(root, "photos").listFiles().orEmpty().isEmpty())
    }

    // ---- W10 review, BW10-14: a chip tapped while the photo is being kept ----

    /** [PhotoFiles.keep] that waits, so something can be tapped while the expense is being added. */
    private class HeldKeep(private val real: PhotoFiles) : PhotoFiles by real {
        val keeping = CompletableDeferred<Unit>()
        val mayGoOn = CompletableDeferred<Unit>()

        override suspend fun keep(name: String): KeepResult {
            keeping.complete(Unit)
            mayGoOn.await()
            return real.keep(name)
        }
    }

    @Test fun aChipTappedWhileThePhotoIsKeptDoesNotChangeTheExpenseBeingAdded() = runTest {
        val own = (categories.save(null, "Garden", "heart") as CustomCategorySave.Saved).id
        suspend fun addedWith(first: AddExpenseEvent.CategoryChosen, then: AddExpenseEvent.CategoryChosen): Expense {
            val held = HeldKeep(files)
            val vm = form(photoFiles = held, customCategories = categories.observeAll())
            vm.state.first { it.customCategories.isNotEmpty() }
            vm.pick(PhotoSamples.bill)
            vm.after(first) { it.category == first.category && it.customCategoryId == first.customId }
            vm.onEvent(AddExpenseEvent.Add)
            held.keeping.await()
            vm.onEvent(then)
            held.mayGoOn.complete(Unit)
            return env.expenses.get(vm.state.first { it.addedId != null }.addedId!!)!!
        }

        // A built-in one at Add, then one of the person's own.
        val builtIn = addedWith(AddExpenseEvent.CategoryChosen(Category.FOOD), then = AddExpenseEvent.CategoryChosen(Category.OTHER, own))
        assertEquals(CategoryChoice(Category.FOOD), builtIn.categoryChoice)
        // One of their own at Add, then a built-in one.
        val theirs = addedWith(AddExpenseEvent.CategoryChosen(Category.OTHER, own), then = AddExpenseEvent.CategoryChosen(Category.FOOD))
        assertEquals(CategoryChoice.custom(own), theirs.categoryChoice)
    }

    @Test fun aKeptPhotoIsNotToldAsNotKept() = runTest {
        files.keepResult = KeepResult.Kept("0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg")
        val vm = form()
        vm.pick(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertEquals("0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg", env.expenses.get(added.addedId!!)!!.photoFile)
        assertFalse(added.photoNotKept)
        assertFalse(added.photoPhoneFull)
    }

    /** With Keep this photo turned off the expense has no photo, and nothing is said about one, even on a full phone. */
    @Test fun turnedOffTheExpenseHasNoPhotoAndNothingIsSaid() = runTest {
        files.keepResult = KeepResult.NoSpace
        val vm = form()
        assertTrue(vm.pick(PhotoSamples.bill).keepPhoto)
        vm.turnKeep(false)
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }
        assertNull(env.expenses.get(added.addedId!!)!!.photoFile)
        assertTrue(files.keptNames.isEmpty())
        assertFalse(added.photoNotKept)
        assertFalse(added.photoPhoneFull)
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

    /**
     * OW-6: what saved state holds for Keep this photo after Android stopped the app. Nothing kept means on; true is on;
     * only false, the person's own Off, is off.
     */
    @Test fun aRestoredFormKeepsThePhotoUnlessItWasTurnedOff() = runTest {
        val saved = SavedStateHandle()
        form(saved).pick(PhotoSamples.bill)
        val kept = saved.keys().associateWith { saved.get<Any?>(it) }
        assertNotNull(kept["photo_file"])
        // Not touched: nothing is saved as the person's choice, although the switch shows on.
        assertNull(kept["photo_keep_choice"])

        assertTrue(form(SavedStateHandle(kept - "photo_keep_choice")).state.value.keepPhoto)
        assertTrue(form(SavedStateHandle(kept + ("photo_keep_choice" to true))).state.value.keepPhoto)
        assertFalse(form(SavedStateHandle(kept + ("photo_keep_choice" to false))).state.value.keepPhoto)
    }

    /** OW-6: the person's Off comes back with the form, holds for its next photo, and is still theirs to turn on. */
    @Test fun keepThisPhotoTurnedOffComesBackOffAfterProcessDeath() = runTest {
        val saved = SavedStateHandle()
        val before = form(saved)
        assertTrue(before.pick(PhotoSamples.bill).keepPhoto)
        before.turnKeep(false)
        val restored = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })

        val after = form(restored)
        assertNotNull(after.state.value.photoName)
        assertFalse(after.state.value.keepPhoto)
        assertFalse(after.pick(PhotoSamples.priceTag).keepPhoto)
        assertTrue(after.turnKeep(true).keepPhoto)
    }

    /** OW-6: a form stopped with Split this on comes back without the switch; Split this off gives it back, on. */
    @Test fun aRestoredSplitGivesTheSwitchBackOnWhenSplitThisGoesOff() = runTest {
        val saved = SavedStateHandle()
        val before = form(saved)
        before.pick(PhotoSamples.bill)
        before.turnSplit(true)
        val restored = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })

        val after = form(restored)
        assertTrue(after.state.value.splitThis)
        assertFalse(after.state.value.keepPhoto)
        assertTrue(after.turnSplit(false).keepPhoto)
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
        vm.state.first { !it.focusAmount && it.news == null }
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
        assertEquals(PhotoSheetKind.Choose, vm.after(AddExpenseEvent.PhotoRowTapped) { it.sheet != null }.sheet)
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
        val tapped = vm.after(AddExpenseEvent.CategoryChosen(Category.MEDICAL)) { PhotoField.CATEGORY !in it.photoFilled }
        assertEquals(setOf(PhotoField.AMOUNT, PhotoField.WHAT_FOR, PhotoField.DATE), tapped.photoFilled)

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
        vm.after(AddExpenseEvent.PickDate) { it.pickingDate }
        val closed = vm.after(AddExpenseEvent.DatePickerClosed) { !it.pickingDate }
        assertEquals(LocalDate.of(2026, 10, 30), closed.date)
        assertTrue(PhotoField.DATE in closed.photoFilled)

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
        val edited = vm.after(AddExpenseEvent.DatePicked(today)) { PhotoField.DATE !in it.photoFilled }
        assertEquals(setOf(PhotoField.WHAT_FOR), edited.photoFilled)
        assertTrue(vm.after(AddExpenseEvent.WhatForChanged("Apollo")) { it.whatFor == "Apollo" }.photoFilled.isEmpty())
    }
}

/** The address of the photo picked while a test holds its copy. */
private const val PICKED = "content://media/picker/0/2"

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
