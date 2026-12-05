package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home and lending (design/spec/v0.4.0 A 00, A 17): "Lent to a friend" on the payment card (not for a card bill
 * payment), the lent row in LATEST, and the month's spending not moving.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeLentTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val folder: File = Files.createTempDirectory("home-lent").toFile()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
        folder.deleteRecursively()
    }

    private fun TestScope.viewModel(): HomeViewModel {
        val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") })
        val vm = viewModels.keep {
            HomeViewModel(
                env.expenses, settings, env.clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
                MutableStateFlow(true), env.family, MutableStateFlow(HomeView.Me),
                lendLabels = loans.observePaymentLabels(),
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun HomeViewModel.tracking(predicate: (HomeContent.Tracking) -> Boolean = { true }): HomeContent.Tracking =
        state.first { (it?.content as? HomeContent.Tracking)?.let(predicate) == true }!!.content as HomeContent.Tracking

    @Test fun aWaitingPaymentOffersLentToAFriendButACardBillPaymentDoesNot() = runTest {
        val waiting = env.smsPayment(250_000, "Priya Nair")
        val vm = viewModel()
        assertTrue(vm.tracking { it.detected?.id == waiting }.detected!!.lendable)

        env.expenses.setCategory(waiting, Category.CARD_BILL)
        assertFalse(vm.tracking { it.detected?.lendable == false }.detected!!.lendable)
    }

    @Test fun aLentPaymentLeavesTheCardIsListedFirstInLatestAndSpentDoesNotMove() = runTest {
        env.smsPayment(45_000, "Swiggy", status = ExpenseStatus.ADDED)
        val payment = env.smsPayment(250_000, "Priya Nair")
        val vm = viewModel()
        vm.tracking { it.detected?.id == payment }
        val spentBefore = vm.state.first { it != null }!!.spentMinor

        loans.lendPayment(payment, PersonChoice.Typed("Priya"), null)

        val tracking = vm.tracking {
            it.detected == null && (it.latest.firstOrNull()?.detail as? ActivityItemDetail.Lent)?.friend != null
        }
        assertEquals(ActivityItemId.Expense(payment), tracking.latest.first().id)
        val row = tracking.latest.first()
        assertEquals(AppIcon.Cash, row.icon)
        assertEquals(250_000L, row.amountPaise)
        assertTrue(row.detail is ActivityItemDetail.Lent)
        assertEquals("Priya", (row.detail as ActivityItemDetail.Lent).friend)
        assertEquals(spentBefore, vm.state.first { it != null }!!.spentMinor)
        assertEquals(45_000L, spentBefore)
    }
}
