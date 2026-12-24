package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home and lending (design/spec/screens/02-everyday 00, 246, 248): "Lent to a friend" on the payment card (not for a
 * card bill payment), the lent row in LATEST, the month's spending not moving, and the LENT card on the Me side while
 * something is still to come back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeLentTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val folder: File = Files.createTempDirectory("home-lent").toFile()
    private val viewModels = ClearedViewModels()
    private val homeView = MutableStateFlow(HomeView.Me)

    /** One thread, as a phone's Main is: the test's own, so what the lists answer is drawn there, never beside the test. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
        folder.deleteRecursively()
    }

    private fun TestScope.viewModel(): HomeViewModel {
        val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") })
        val vm = viewModels.keep {
            HomeViewModel(
                env.expenses, settings, env.clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
                MutableStateFlow(true), env.family, homeView,
                lendLabels = loans.observePaymentLabels(),
                lendSummary = loans::observeLendSummary,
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

    @Test fun theLentCardShowsWhileSomethingIsOutAndGoesOnceEverythingIsBack() = runTest {
        env.smsPayment(45_000, "Swiggy", status = ExpenseStatus.ADDED)
        val vm = viewModel()
        assertNull(vm.state.first { it != null }!!.lent)

        val rahul = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 150_000, LocalDate.of(2026, 11, 14), null)!!
        // The repository joins people, loans and repayments from separate tables, so wait for the person's name too.
        assertEquals(LentEntry(stillOutMinor = 150_000, people = 1, onlyName = "Rahul"), vm.state.first { it?.lent?.onlyName != null }!!.lent)

        val priya = loans.addLoan(PersonChoice.Typed("Priya"), 250_000, LocalDate.of(2026, 11, 16), null)!!
        assertEquals(LentEntry(stillOutMinor = 400_000, people = 2, onlyName = null), vm.state.first { it?.lent?.people == 2 }!!.lent)

        loans.markRepaid(rahul)
        assertEquals(LentEntry(stillOutMinor = 250_000, people = 1, onlyName = "Priya"), vm.state.first { it?.lent?.onlyName == "Priya" }!!.lent)
        // Everything back: loans remain, but nothing is out, so Home has no LENT card.
        loans.markRepaid(priya)
        assertNull(vm.state.first { it != null && it.lent == null }!!.lent)
    }

    @Test fun theLentCardIsNotOnTheFamilySide() = runTest {
        env.smsPayment(45_000, "Swiggy", status = ExpenseStatus.ADDED)
        loans.addLoan(PersonChoice.Typed("Rahul"), 150_000, LocalDate.of(2026, 11, 14), null)
        val vm = viewModel()
        assertTrue(vm.state.first { it?.lent != null }!!.lent!!.stillOutMinor > 0)
        homeView.value = HomeView.Family
        assertNull(vm.state.first { it?.view == HomeView.Family }!!.lent)
    }

    /**
     * 1.0.0 part E3 (S13b; spec-E.md b12, E 146, E 147): LENT AND BORROWED shows while something is out either way, with
     * a row for each side that is out, the two amounts apart; it goes once nothing is out on either side.
     */
    @Test fun theCardShowsWhatIsStillToGiveBackBesideWhatIsStillToComeBack() = runTest {
        env.smsPayment(45_000, "Swiggy", status = ExpenseStatus.ADDED)
        val vm = viewModel()
        assertNull(vm.state.first { it != null }!!.lent)

        // Only borrowed money is out (E 147): the card with its second row alone, "To Sneha".
        val sneha = loans.addLoan(PersonChoice.Typed("Sneha Rao"), 300_000, LocalDate.of(2026, 11, 2), null, LoanDirection.BORROWED)!!
        assertEquals(
            LentEntry(stillOutMinor = 0, people = 0, onlyName = null, toGiveBackMinor = 300_000, lenders = 1, onlyLenderName = "Sneha"),
            vm.state.first { it?.lent?.onlyLenderName != null }!!.lent,
        )

        // Both ways (E 146): ₹7,000 from 2 people, ₹4,000 to 2 people, never netted.
        loans.addLoan(PersonChoice.Typed("Rahul Menon"), 450_000, LocalDate.of(2026, 11, 10), null)
        loans.addLoan(PersonChoice.Typed("Priya"), 250_000, LocalDate.of(2026, 11, 12), null)
        val kiran = loans.addLoan(PersonChoice.Typed("Kiran"), 100_000, LocalDate.of(2026, 11, 16), null, LoanDirection.BORROWED)!!
        assertEquals(
            LentEntry(stillOutMinor = 700_000, people = 2, onlyName = null, toGiveBackMinor = 400_000, lenders = 2, onlyLenderName = null),
            vm.state.first { it?.lent?.lenders == 2 && it.lent.people == 2 }!!.lent,
        )

        // Everything borrowed given back: the second row goes, the first stays.
        loans.markRepaid(sneha)
        loans.markRepaid(kiran)
        assertEquals(
            LentEntry(stillOutMinor = 700_000, people = 2, onlyName = null),
            vm.state.first { it?.lent?.toGiveBackMinor == 0L }!!.lent,
        )
    }

    /** 1.0.0 part E3: borrowed money is the person's own too, so the card stays off the Family side (spec-E.md b12). */
    @Test fun aBorrowedOnlyCardIsNotOnTheFamilySide() = runTest {
        env.smsPayment(45_000, "Swiggy", status = ExpenseStatus.ADDED)
        loans.addLoan(PersonChoice.Typed("Sneha"), 300_000, LocalDate.of(2026, 11, 2), null, LoanDirection.BORROWED)
        val vm = viewModel()
        assertEquals(300_000L, vm.state.first { it?.lent != null }!!.lent!!.toGiveBackMinor)
        homeView.value = HomeView.Family
        assertNull(vm.state.first { it?.view == HomeView.Family }!!.lent)
    }
}
