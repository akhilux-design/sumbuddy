package com.expenses.app.ui.screens.payment

import androidx.compose.ui.graphics.ImageBitmap
import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.groups.auth.PhotoDecoder
import com.expenses.app.photo.DevicePhotoFiles
import com.expenses.app.photo.PhotoFiles
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The photo viewer (1.0.0 part F, build/keep/v1.0.0/spec-F.md b10, F 177, F 178): it shows the photo kept with an
 * expense and reads it with the expense's payee and amount; "Remove photo" asks first, then clears `photoFile` before it
 * deletes the file, and changes nothing else. Photos here are a few made-up bytes and a stand-in decoder, never real ones.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExpensePhotoViewModelTest {
    // Kept photos are deleted through the repository, as the app's are (S15: ExpenseRepository.removePhoto).
    private val test: TestDatabase = TestDatabase(deleteKeptPhoto = { files.deleteKept(it) })
    private val viewModels = ClearedViewModels()
    private val root: File = Files.createTempDirectory("expense-photos").toFile()
    private val device = DevicePhotoFiles(
        cacheRoot = File(root, "cache"),
        filesRoot = File(root, "files"),
        io = Dispatchers.Unconfined,
        clock = Clock.fixed(Instant.parse("2026-11-16T10:00:00Z"), ZoneOffset.UTC),
        open = { null },
        uriOf = { file -> "content://test.photos/photos/${file.name}" },
    )

    /** What each delete found: the file name, and the `photoFile` its expense still named at that moment. */
    private val deletes = mutableListOf<Pair<String, String?>>()
    private var watchedExpense = 0L

    /** The kept photos' folder, noting what the expense named when a file was deleted. */
    private val files: PhotoFiles = object : PhotoFiles by device {
        override suspend fun deleteKept(fileName: String) {
            deletes += fileName to test.expenses.get(watchedExpense)?.photoFile
            device.deleteKept(fileName)
        }
    }

    /** The decoded photo, the same each time; a file holding [UNREADABLE] cannot be decoded. */
    private val drawn = ImageBitmap(4, 3)
    private val decoder = PhotoDecoder { file -> if (file.readText() == UNREADABLE) null else drawn }

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
        root.deleteRecursively()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun ExpensePhotoViewModel.does(event: ExpensePhotoEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    /** A photo kept in the folder under a name of ours, holding [content]. */
    private fun keptPhoto(content: String = "a drawn bill"): String {
        val name = UUID.randomUUID().toString() + ".jpg"
        device.keptDir.mkdirs()
        File(device.keptDir, name).writeText(content)
        return name
    }

    /** ₹612.40 at Apollo Pharmacy, Medical, with [photo] kept with it. */
    private suspend fun apollo(photo: String?, payee: String? = "Apollo Pharmacy", currency: String = "INR"): Long =
        test.expenses.addManual(61_240, payee, Category.MEDICAL, currency = currency, photoFile = photo).also {
            watchedExpense = it
        }

    private fun TestScope.viewer(expenseId: Long): ExpensePhotoViewModel {
        val vm = viewModels.keep {
            ExpensePhotoViewModel(
                expenseId = expenseId,
                expenses = test.expenses,
                files = files,
                decoder = decoder,
                io = Dispatchers.Unconfined,
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpensePhotoViewModel.shown(check: (ExpensePhotoUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpensePhotoUiState.Shown && check(it) } as ExpensePhotoUiState.Shown

    @Test fun itShowsTheKeptPhotoWithWhatTheExpenseWasForAndItsAmount() = runTest {
        val id = apollo(keptPhoto())
        val shown = viewer(id).shown()
        assertSame(drawn, shown.photo)
        assertEquals("Apollo Pharmacy", shown.payee)
        assertEquals(61_240L, shown.amountMinor)
        assertEquals("INR", shown.currency)
        assertFalse(shown.confirmingRemove)
    }

    @Test fun anExpenseInAnotherCurrencyIsReadInIt() = runTest {
        val id = apollo(keptPhoto(), currency = "USD")
        assertEquals("USD", viewer(id).shown().currency)
    }

    @Test fun anExpenseWithNoPhotoIsGone() = runTest {
        val id = apollo(photo = null)
        assertEquals(ExpensePhotoUiState.Gone, viewer(id).state.first { it != ExpensePhotoUiState.Loading })
    }

    @Test fun anExpenseThatIsNoMoreIsGone() = runTest {
        assertEquals(ExpensePhotoUiState.Gone, viewer(404).state.first { it != ExpensePhotoUiState.Loading })
    }

    @Test fun anExpenseDeletedWhileItsPhotoIsOpenIsGone() = runTest {
        val id = apollo(keptPhoto())
        val vm = viewer(id)
        vm.shown()
        test.expenses.delete(id)
        assertEquals(ExpensePhotoUiState.Gone, vm.state.first { it == ExpensePhotoUiState.Gone })
    }

    @Test fun aPhotoWhoseFileIsGoneStillShowsTheScreenWithoutIt() = runTest {
        val name = keptPhoto()
        val id = apollo(name)
        File(device.keptDir, name).delete()
        val shown = viewer(id).shown()
        assertNull(shown.photo)
        assertEquals("Apollo Pharmacy", shown.payee)
    }

    @Test fun aPhotoThatCannotBeDecodedShowsTheScreenWithoutIt() = runTest {
        val id = apollo(keptPhoto(UNREADABLE))
        assertNull(viewer(id).shown().photo)
    }

    @Test fun removePhotoAsksFirstAndChangesNothing() = runTest {
        val name = keptPhoto()
        val id = apollo(name)
        val vm = viewer(id)
        vm.shown()
        vm.does(ExpensePhotoEvent.Remove)
        assertTrue(vm.shown().confirmingRemove)
        assertEquals(name, test.expenses.get(id)?.photoFile)
        assertNotNull(device.kept(name))
        assertTrue(deletes.isEmpty())
    }

    @Test fun keepItClosesTheQuestionAndChangesNothing() = runTest {
        val name = keptPhoto()
        val id = apollo(name)
        val vm = viewer(id)
        vm.shown()
        vm.does(ExpensePhotoEvent.Remove)
        vm.shown { it.confirmingRemove }
        vm.does(ExpensePhotoEvent.KeepPhoto)
        assertFalse(vm.shown().confirmingRemove)
        assertEquals(name, test.expenses.get(id)?.photoFile)
        assertNotNull(device.kept(name))
    }

    @Test fun aConfirmWithoutTheQuestionDoesNothing() = runTest {
        val name = keptPhoto()
        val id = apollo(name)
        val vm = viewer(id)
        vm.shown()
        vm.does(ExpensePhotoEvent.ConfirmRemove)
        assertEquals(name, test.expenses.get(id)?.photoFile)
        assertTrue(deletes.isEmpty())
    }

    @Test fun removingClearsThePhotoFromTheExpenseBeforeItDeletesTheFile() = runTest {
        val name = keptPhoto()
        val id = apollo(name)
        val vm = viewer(id)
        vm.shown()
        vm.does(ExpensePhotoEvent.Remove)
        vm.does(ExpensePhotoEvent.ConfirmRemove)
        vm.state.first { it == ExpensePhotoUiState.Removed }
        // When the file went, the expense already named none.
        assertEquals(listOf(name to null), deletes)
        assertNull(test.expenses.get(id)?.photoFile)
        assertNull(device.kept(name))
        assertFalse(File(device.keptDir, name).exists())
    }

    @Test fun removingEndsRemovedNotGoneSoTheConfirmHapticPlays() = runTest {
        val id = apollo(keptPhoto())
        val vm = viewer(id)
        vm.shown()
        vm.does(ExpensePhotoEvent.Remove)
        vm.does(ExpensePhotoEvent.ConfirmRemove)
        assertEquals(ExpensePhotoUiState.Removed, vm.state.first { it != ExpensePhotoUiState.Loading && it !is ExpensePhotoUiState.Shown })
    }

    @Test fun removingLeavesTheRestOfTheExpenseAsItWas() = runTest {
        val id = apollo(keptPhoto())
        val before = test.expenses.get(id)!!
        val vm = viewer(id)
        vm.shown()
        vm.does(ExpensePhotoEvent.Remove)
        vm.does(ExpensePhotoEvent.ConfirmRemove)
        vm.state.first { it == ExpensePhotoUiState.Removed }
        assertEquals(before.copy(photoFile = null), test.expenses.get(id))
    }

    @Test fun aSecondConfirmRemovesOnce() = runTest {
        val id = apollo(keptPhoto())
        val vm = viewer(id)
        vm.shown()
        vm.does(ExpensePhotoEvent.Remove)
        vm.does(ExpensePhotoEvent.ConfirmRemove)
        vm.does(ExpensePhotoEvent.ConfirmRemove)
        vm.state.first { it == ExpensePhotoUiState.Removed }
        assertEquals(1, deletes.size)
    }

    @Test fun removingLeavesAnExpenseWithNoPhotoAlone() = runTest {
        val id = apollo(photo = null)
        val before = test.expenses.get(id)
        assertFalse(test.expenses.removePhoto(id))
        assertFalse(test.expenses.removePhoto(404))
        assertEquals(before, test.expenses.get(id))
        assertTrue(deletes.isEmpty())
    }

    private companion object {
        const val UNREADABLE = "not a photo"
    }
}
