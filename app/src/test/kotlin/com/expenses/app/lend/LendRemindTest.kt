package com.expenses.app.lend

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.lend.LentPersonUiState
import com.expenses.app.ui.screens.lend.LentPersonViewModel
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
 * The reminder about money lent (design/spec/screens/03-getting-paid-back 62, 63; spec decision 16): its three messages
 * and the share sheet.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LendRemindTest {
    private val res = ApplicationProvider.getApplicationContext<Context>().resources
    private val today = LocalDate.of(2026, 11, 16)
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    /** 1.0.0 (build/keep/v1.0.0/spec-E.md R5): Remind sums lent loans only, never netted with or added to borrowed ones. */
    @Test fun remindSumsWhatWasLentNeverWhatWasBorrowed() = runTest {
        val first = test.loans.addLoan(PersonChoice.Typed("Rahul Menon"), 300_000, LocalDate.of(2026, 11, 10), null)!!
        val rahul = test.db.lendDao().loan(first)!!.personId
        test.loans.addLoan(PersonChoice.Existing(rahul), 150_000, LocalDate.of(2026, 11, 12), null)
        test.loans.addLoan(PersonChoice.Existing(rahul), 100_000, LocalDate.of(2026, 11, 14), null, LoanDirection.BORROWED)
        val vm = viewModels.keep { LentPersonViewModel(rahul, test.loans, test.clock) }
        backgroundScope.launch { vm.state.collect {} }

        val shown = vm.state.first { it is LentPersonUiState.Shown } as LentPersonUiState.Shown
        assertEquals(450_000L, shown.lent?.outMinor)
        assertEquals(LendReminder.Person("Rahul", 450_000), shown.reminder)
        assertEquals(
            "Hi Rahul, a reminder about the money I lent you. ₹4,500 is still to come back. Thanks!",
            shown.reminder!!.text(res),
        )
    }

    @Test fun oneLoanWithSomeBackSaysWhatIsStillOut() {
        val text = LendReminder.OneLoan("Rahul", 500_000, LocalDate.of(2026, 11, 12), 300_000, today).text(res)
        assertEquals("Hi Rahul, a reminder about the ₹5,000 I lent you on 12 Nov. ₹3,000 is still to come back. Thanks!", text)
    }

    @Test fun oneLoanWithNothingBackLeavesThatSentenceOut() {
        val text = LendReminder.OneLoan("Rahul", 150_000, LocalDate.of(2026, 11, 14), 150_000, today).text(res)
        assertEquals("Hi Rahul, a reminder about the ₹1,500 I lent you on 14 Nov. Thanks!", text)
    }

    @Test fun aPersonWithSeveralLoansIsRemindedOfEverythingStillOut() {
        val text = LendReminder.Person("Rahul", 450_000).text(res)
        assertEquals("Hi Rahul, a reminder about the money I lent you. ₹4,500 is still to come back. Thanks!", text)
    }

    @Test fun aDayOfAnotherYearCarriesItsYear() {
        val text = LendReminder.OneLoan("Kiran", 300_000, LocalDate.of(2025, 12, 20), 100_000, today).text(res)
        assertEquals("Hi Kiran, a reminder about the ₹3,000 I lent you on 20 Dec 2025. ₹1,000 is still to come back. Thanks!", text)
    }

    @Test fun aPersonWithOneOpenLoanGetsThatLoansMessage() {
        val open = listOf(LendReminder.OpenFace(150_000, LocalDate.of(2026, 11, 14), 150_000))
        assertEquals(LendReminder.OneLoan("Rahul", 150_000, LocalDate.of(2026, 11, 14), 150_000, today), LendReminder.forPerson("Rahul", open, today))
        val two = open + LendReminder.OpenFace(500_000, LocalDate.of(2026, 11, 12), 300_000)
        assertEquals(LendReminder.Person("Rahul", 450_000), LendReminder.forPerson("Rahul", two, today))
        assertNull(LendReminder.forPerson("Kiran", emptyList(), today))
    }

    @Test fun shareOpensTheChooserOverPlainText() {
        val chooser = LendRemindShare.intentFor("Hi Rahul")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertEquals("Hi Rahul", send.getStringExtra(Intent.EXTRA_TEXT))
        assertTrue(send.`package` == null)
    }
}
