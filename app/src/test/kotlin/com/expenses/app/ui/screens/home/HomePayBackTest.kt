package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_PRIYA
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PayBackHint
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.splits.SplitMethod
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home's payment card and money borrowed (1.0.0 part E2, build/keep/v1.0.0/spec-E.md b6, b7, E 112; step S12): "Lent or
 * paid back" while something borrowed is open, b7's hint in place of "Last time you split …", and nothing paid back by
 * itself (BW3-6).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomePayBackTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val folder: File = Files.createTempDirectory("home-pay-back").toFile()
    private val viewModels = ClearedViewModels()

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
                MutableStateFlow(true), env.family,
                lendLabels = loans.observePaymentLabels(),
                lendSummary = loans::observeLendSummary,
                borrowedOpen = loans::observeBorrowedOpen,
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun HomeViewModel.detected(predicate: (DetectedPayment) -> Boolean): DetectedPayment =
        (state.first { (it?.content as? HomeContent.Tracking)?.detected?.let(predicate) == true }!!.content as HomeContent.Tracking).detected!!

    private suspend fun borrowFromSneha(amountMinor: Long = 300_000): Long =
        loans.addLoan(PersonChoice.Typed("Sneha Rao"), amountMinor, LocalDate.of(2026, 11, 2), null, LoanDirection.BORROWED)!!

    @Test fun lentOrPaidBackIsOfferedOnlyWhileSomethingBorrowedIsOpen() = runTest {
        val payment = env.smsPayment(300_000, "Sneha Rao")
        val vm = viewModel()
        val before = vm.detected { it.id == payment }
        assertTrue(before.lendable)
        assertNull(before.payBack)

        val loan = borrowFromSneha()
        val face = vm.detected { it.payBack?.hint != null }.payBack!!
        val hint = face.hint as PayBackHint.BorrowedOn
        assertEquals(300_000L, hint.amountMinor)
        assertEquals("Sneha", hint.friend)
        assertEquals(LocalDate.of(2026, 11, 2), hint.on)

        loans.deleteLoan(loan)
        assertTrue(vm.detected { it.payBack == null }.lendable)
    }

    @Test fun theHintTakesThePlaceOfTheLastSplitLine() = runTest {
        // Sneha Rao was paid before and split with Flat 302, so the next payment to her names the group (0.2.0).
        env.seedGroup(G1)
        val earlier = env.smsPayment(45_000, "Sneha Rao")
        env.groups.splitPayment(
            earlier, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null, M_PRIYA to null), rememberRule = true, auto = false,
        )
        env.smsPayment(30_000, "Sneha Rao")
        val vm = viewModel()
        assertEquals("Flat 302", vm.detected { it.lastSplitWith != null }.lastSplitWith)

        borrowFromSneha()
        val detected = vm.detected { it.payBack?.hint != null }
        // b7: one line only; the hint wins.
        assertNull(detected.lastSplitWith)
        assertTrue(detected.splittable)
    }

    @Test fun nothingIsPaidBackByItself() = runTest {
        val payment = env.smsPayment(300_000, "Sneha Rao")
        borrowFromSneha()
        val vm = viewModel()
        vm.detected { it.id == payment && it.payBack?.hint != null }

        // BW3-6: a match only asks; the payment still waits, nothing is given back and nothing is counted.
        assertEquals(ExpenseStatus.DETECTED, env.expenses.get(payment)!!.status)
        assertTrue(env.db.lendDao().repayments().isEmpty())
        assertEquals(0L, vm.state.first { it != null }!!.spentMinor)
    }
}
