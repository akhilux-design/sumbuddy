package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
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
 * Expense detail with a kept photo (1.0.0 part F4, build/keep/v1.0.0/spec-F.md b10, F 176; S15): the photo is shown
 * while its file is there, goes when it is removed or its file is gone, opens the photo, and Delete expense deletes it
 * from the phone. The "photos" are a few made-up bytes in a temporary folder.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExpenseDetailPhotoTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val keptDir: File = Files.createTempDirectory("expense-photos").toFile()
    private val deleted = mutableListOf<String>()

    /** The app's expenses on [env]'s database, deleting kept photos from [keptDir] as the app's do. */
    private val expenses = ExpenseRepository(
        env.db.expenseDao(), env.db.categoryRuleDao(), env.transactions, env.clock,
        personalChanges = { env.familyLinker },
        deleteKeptPhoto = { name ->
            deleted += name
            File(keptDir, name).delete()
        },
    )

    private val bill = "0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg"

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
        keptDir.deleteRecursively()
    }

    private fun TestScope.detail(expenseId: Long): ExpenseDetailViewModel {
        val vm = viewModels.keep {
            ExpenseDetailViewModel(
                expenseId, expenses, env.groups, env.clock, SavedStateHandle(),
                // As PaymentNav's: the file while it is there.
                keptPhoto = { name -> File(keptDir, name).takeIf(File::isFile) },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpenseDetailViewModel.shown(check: (ExpenseDetailUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpenseDetailUiState.Shown && check(it) } as ExpenseDetailUiState.Shown

    private suspend fun apollo(photo: String? = bill): Long {
        if (photo != null) File(keptDir, photo).writeBytes(byteArrayOf(1, 2, 3))
        return expenses.addManual(61_240, "Apollo Pharmacy", Category.MEDICAL, photoFile = photo)
    }

    @Test fun aKeptPhotoIsShownAndOpens() = runTest {
        val vm = detail(apollo())
        assertEquals(File(keptDir, bill), vm.shown { it.photo != null }.photo)
        // The card opens the photo: the route navigates (F 177).
        vm.onEvent(ExpenseDetailEvent.OpenPhoto)
        assertEquals(File(keptDir, bill), vm.shown().photo)
    }

    @Test fun anExpenseWithoutAPhotoShowsNone() = runTest {
        assertNull(detail(apollo(photo = null)).shown().photo)
    }

    @Test fun aPhotoWhoseFileIsGoneIsNotOffered() = runTest {
        val id = apollo()
        File(keptDir, bill).delete()
        assertNull(detail(id).shown().photo)
    }

    @Test fun removingThePhotoTakesTheSectionAway() = runTest {
        val id = apollo()
        val vm = detail(id)
        vm.shown { it.photo != null }
        // F 178's Remove photo, on the photo's page.
        assertTrue(expenses.removePhoto(id))
        val after = vm.shown { it.photo == null }
        assertNull(after.photo)
        assertFalse(File(keptDir, bill).exists())
    }

    @Test fun deleteExpenseDeletesItsPhotoFromThePhone() = runTest {
        val id = apollo()
        val vm = detail(id)
        vm.shown { it.photo != null }
        vm.onEvent(ExpenseDetailEvent.Delete)
        vm.onEvent(ExpenseDetailEvent.ConfirmDelete)
        vm.state.first { it is ExpenseDetailUiState.Removed }
        assertEquals(listOf(bill), deleted)
        assertFalse(File(keptDir, bill).exists())
        assertNull(expenses.get(id)!!.photoFile)
    }
}
