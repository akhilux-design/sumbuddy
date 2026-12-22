package com.expenses.app.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The currencies the person added (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b1, b4 to b6): what each holds, add,
 * open, remove with Undo and delete. Today is Monday 16 Nov 2026 (TestClock).
 */
@RunWith(RobolectricTestRunner::class)
class CurrencyRepositoryTest {
    private val test = TestDatabase()
    private val folder: File = Files.createTempDirectory("currencies").toFile()
    private val deletedPhotos = mutableListOf<String>()
    private var nextSms = 500L

    @After fun close() {
        test.close()
        folder.deleteRecursively()
    }

    private fun TestScope.repository(): Pair<CurrencyRepository, SettingsRepository> {
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
        )
        val repository = CurrencyRepository(
            settings, test.db.currencyDao(), test.expenses, test.loans, RoomTransactionRunner(test.db),
            deleteKeptPhoto = { deletedPhotos += it },
        )
        return repository to settings
    }

    /** Adds [codes] as the added currencies, with [open] open; the lending code reads the same. */
    private suspend fun SettingsRepository.have(vararg codes: String, open: String = Expense.INR) {
        setCurrencies(codes.toSet())
        setCurrentCurrency(open)
        test.openCurrency.value = OpenCurrency(open, codes.toSet() + Expense.INR)
    }

    private suspend fun typed(currency: String, amount: Long = 1_000, photo: String? = null): Long =
        test.expenses.addManual(amount, "Shop", Category.FOOD, occurredAt = nov(10), currency = currency, photoFile = photo)

    private suspend fun fromPhone(
        currency: String,
        status: ExpenseStatus,
        amount: Long = 1_299,
        at: Instant = nov(9),
        direction: Direction = Direction.DEBIT,
    ): Long =
        test.expenses.insert(
            Expense(
                amountMinor = amount, currency = currency, direction = direction, counterparty = "Netflix",
                category = Category.FUN, occurredAt = at, source = ExpenseSource.SMS, status = status, paidWith = PaidWith.CARD,
                smsId = nextSms++, smsReceivedAt = at, smsSender = "VM-ICICIB", originalMessage = "Spent",
            ),
        )

    private suspend fun loanIn(currency: String): Long =
        test.loans.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, currency)!!

    @Test fun useCountsEachCurrencysTypedPhoneKeptAndLoanRows() = runTest {
        val (currencies, _) = repository()
        typed("USD")
        typed("USD")
        fromPhone("USD", ExpenseStatus.ADDED)
        fromPhone("USD", ExpenseStatus.DETECTED)
        fromPhone("USD", ExpenseStatus.IGNORED)
        fromPhone("AED", ExpenseStatus.DETECTED)
        loanIn("USD")
        loanIn("EUR")

        val use = currencies.observeUse().first()
        assertEquals(CurrencyUse(typed = 2, fromPhone = 3, fromPhoneKept = 1, loans = 1), use["USD"])
        assertEquals(CurrencyUse(fromPhone = 1), use["AED"])
        assertEquals(CurrencyUse(loans = 1), use["EUR"])
        assertNull(use["GBP"])
    }

    @Test fun onlyTypedKeptPhoneRowsAndLoansHoldData() {
        assertFalse(CurrencyUse.None.holdsData)
        // Waiting and ignored rows read from the phone do not count (b1).
        assertFalse(CurrencyUse(fromPhone = 4, fromPhoneKept = 0).holdsData)
        assertTrue(CurrencyUse(typed = 1).holdsData)
        assertTrue(CurrencyUse(fromPhone = 1, fromPhoneKept = 1).holdsData)
        assertTrue(CurrencyUse(loans = 1).holdsData)
    }

    @Test fun addingACurrencyAddsItAndOpensIt() = runTest {
        val (currencies, settings) = repository()
        assertTrue(currencies.add("usd"))
        assertEquals(OpenCurrency("USD", setOf("INR", "USD")), settings.openCurrency.first())
    }

    @Test fun rupeesAndWhatIsNotACodeAreNeverAdded() = runTest {
        val (currencies, settings) = repository()
        assertFalse(currencies.add("INR"))
        assertFalse(currencies.add("US"))
        assertFalse(currencies.add("U5D"))
        assertEquals(OpenCurrency.Rupees, settings.openCurrency.first())
    }

    @Test fun openingTakesOnlyAnAddedCurrency() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD")
        assertFalse(currencies.open("EUR"))
        assertEquals(Expense.INR, settings.openCurrency.first().code)
        assertTrue(currencies.open("USD"))
        assertEquals("USD", settings.openCurrency.first().code)
    }

    @Test fun anEmptyCurrencyIsRemovedAtOnceAndUndoPutsItBackWithItsRows() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD", "AED")
        val waiting = fromPhone("AED", ExpenseStatus.DETECTED)
        fromPhone("AED", ExpenseStatus.IGNORED)

        assertEquals(RemoveOutcome.Removed, currencies.remove("AED"))
        assertEquals(setOf("INR", "USD"), settings.openCurrency.first().added)
        // Nothing is written to the rows: they are listed under rupees by the settings alone.
        assertEquals(ExpenseStatus.DETECTED, test.expenses.get(waiting)!!.status)
        assertEquals("AED", test.expenses.get(waiting)!!.currency)

        currencies.putBack("AED")
        assertEquals(OpenCurrency("INR", setOf("INR", "USD", "AED")), settings.openCurrency.first())
    }

    @Test fun rupeesTheOpenCurrencyAndOneThatHoldsDataAreNotRemoved() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD", "EUR", "GBP", open = "EUR")
        typed("USD")
        loanIn("GBP")

        assertEquals(RemoveOutcome.NotRemovable, currencies.remove("INR"))
        assertEquals(RemoveOutcome.NotRemovable, currencies.remove("JPY"))
        assertEquals(RemoveOutcome.Open, currencies.remove("EUR"))
        assertEquals(RemoveOutcome.HoldsData, currencies.remove("USD"))
        assertEquals(RemoveOutcome.HoldsData, currencies.remove("GBP"))
        assertEquals(setOf("INR", "USD", "EUR", "GBP"), settings.openCurrency.first().added)
    }

    @Test fun aCurrencyWithAnAddedPhoneRowHoldsDataAndIsNotRemovedAtOnce() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD")
        fromPhone("USD", ExpenseStatus.ADDED)
        assertEquals(RemoveOutcome.HoldsData, currencies.remove("USD"))
        assertTrue("USD" in settings.openCurrency.first().added)
    }

    /**
     * W4 review (BW4-7): "USD 12.99 refund credited to card" is read and listed as money in (ADDED) by the app itself;
     * the person did nothing in dollars, so US dollars holds no data and goes at once, with Undo (G 186), not G 187.
     */
    @Test fun moneyInReadFromThePhoneNeverHoldsData() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD")
        fromPhone("USD", ExpenseStatus.ADDED, direction = Direction.CREDIT)

        assertEquals(CurrencyUse(fromPhone = 1, fromPhoneKept = 0), currencies.observeUse().first()["USD"])
        assertEquals(RemoveOutcome.Removed, currencies.remove("USD"))
        assertEquals(setOf("INR"), settings.openCurrency.first().added)
    }

    @Test fun deletingRemovesTypedRowsTheirPhotosAndLoansAndKeepsPhoneRows() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD")
        val withPhoto = typed("USD", photo = "bill-1.jpg")
        val plain = typed("USD")
        val rupeeTyped = typed(Expense.INR, photo = "bill-2.jpg")
        val added = fromPhone("USD", ExpenseStatus.ADDED)
        val lent = fromPhone("USD", ExpenseStatus.DETECTED, amount = 5_000)
        val lentLoan = test.loans.lendPayment(lent, PersonChoice.Typed("Sam Carter"), null)
        assertNotNull(lentLoan)
        assertEquals(ExpenseStatus.LENT, test.expenses.get(lent)!!.status)
        val byHand = loanIn("USD")
        val rupeeLoan = loanIn(Expense.INR)

        assertTrue(currencies.delete("USD"))

        assertNull(test.expenses.get(withPhoto))
        assertNull(test.expenses.get(plain))
        assertEquals(listOf("bill-1.jpg"), deletedPhotos)
        assertNull(test.db.lendDao().loan(lentLoan!!))
        assertNull(test.db.lendDao().loan(byHand))
        // The phone rows stay, the lent one back to what it was, as Delete loan does; other currencies are untouched.
        assertEquals(ExpenseStatus.ADDED, test.expenses.get(added)!!.status)
        assertEquals(ExpenseStatus.DETECTED, test.expenses.get(lent)!!.status)
        assertNotNull(test.expenses.get(rupeeTyped))
        assertNotNull(test.db.lendDao().loan(rupeeLoan))
        assertEquals(OpenCurrency.Rupees, settings.openCurrency.first())
        assertEquals(CurrencyUse(fromPhone = 2, fromPhoneKept = 1), currencies.observeUse().first()["USD"])
    }

    @Test fun rupeesAndTheOpenCurrencyAreNeverDeleted() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD", open = "USD")
        val row = typed("USD")
        val rupees = typed(Expense.INR)

        assertFalse(currencies.delete("USD"))
        assertFalse(currencies.delete(Expense.INR))
        assertFalse(currencies.delete("EUR"))
        assertNotNull(test.expenses.get(row))
        assertNotNull(test.expenses.get(rupees))
        assertEquals(setOf("INR", "USD"), settings.openCurrency.first().added)
    }

    @Test fun theMonthTotalIsTheShareOfAddedDebitsInThatCurrencyOnly() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD")
        typed("USD", amount = 640)
        typed("USD", amount = 5_410)
        fromPhone("USD", ExpenseStatus.DETECTED, amount = 1_299)
        typed(Expense.INR, amount = 45_000)

        val november = YearMonth.of(2026, 11)
        val added = settings.openCurrency.first().added
        assertEquals(6_050L, currencies.observeMonthTotal(november, "USD", added).first())
        assertEquals(45_000L, currencies.observeMonthTotal(november, Expense.INR, added).first())
        assertEquals(0L, currencies.observeMonthTotal(november, "EUR", added).first())
    }
}
