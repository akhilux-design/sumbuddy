package com.expenses.app.lend

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The reminder about money lent (design/spec/screens/03-getting-paid-back 62, 63; spec decision 16): its three messages
 * and the share sheet.
 */
@RunWith(RobolectricTestRunner::class)
class LendRemindTest {
    private val res = ApplicationProvider.getApplicationContext<Context>().resources
    private val today = LocalDate.of(2026, 11, 16)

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
