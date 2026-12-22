package com.expenses.app.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicInteger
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

        assertEquals(DeleteOutcome.Deleted, currencies.delete("USD"))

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

    /**
     * W7 review, CL-5: in the app Delete expense and Delete a currency delete photos with the same files
     * (`PhotoFiles.deleteKept`). Deleting a currency deletes its typed rows inside its own transaction, so a photo deleted
     * by the row's delete went before that transaction was stored, and once more after it. Each photo goes once, after.
     */
    @Test fun aDeletedCurrencysPhotosGoOnceAndOnlyAfterItsTransactionIsStored() = runTest {
        val runner = DepthCountingRunner(RoomTransactionRunner(test.db))
        // Where each photo was deleted: inside a transaction block (depth above 0) or after every one ended.
        val deletedAt = mutableListOf<Pair<String, Int>>()
        val delete: suspend (String) -> Unit = { deletedAt += it to runner.depth.get() }
        val expenses = ExpenseRepository(
            test.db.expenseDao(), test.db.categoryRuleDao(), runner, TestClock,
            afterDeleting = { test.db.lendDao().clearMissingPayments() }, deleteKeptPhoto = delete,
        )
        val loans = LendRepository(
            test.db.lendDao(), expenses, runner, TestClock, knownPeople = { test.knownPeople }, openCurrency = { test.openCurrency },
        )
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
        )
        val currencies = CurrencyRepository(settings, test.db.currencyDao(), expenses, loans, runner, deleteKeptPhoto = delete)
        settings.have("USD")
        val first = expenses.addManual(1_000, "Shop", Category.FOOD, occurredAt = nov(10), currency = "USD", photoFile = "bill-1.jpg")
        val second = expenses.addManual(2_000, "Cafe", Category.FOOD, occurredAt = nov(11), currency = "USD", photoFile = "bill-2.jpg")
        expenses.addManual(3_000, "Rent", Category.RENT_AND_BILLS, occurredAt = nov(12), currency = Expense.INR, photoFile = "bill-3.jpg")
        loans.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, "USD")

        assertEquals(DeleteOutcome.Deleted, currencies.delete("USD"))

        assertNull(expenses.get(first))
        assertNull(expenses.get(second))
        assertEquals(listOf("bill-1.jpg" to 0, "bill-2.jpg" to 0), deletedAt.sortedBy { it.first })
    }

    /**
     * W8 review (BW8-4): the delete takes what the person was told, nothing more. A payment read, a payment typed or a
     * loan made since the dialog's counts changes nothing and asks again; the same counts delete.
     */
    @Test fun aDeleteWithCountsThatChangedWritesNothing() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD")
        val row = typed("USD")
        val phone = fromPhone("USD", ExpenseStatus.ADDED)
        val loan = loanIn("USD")
        val told = CurrencyUse(typed = 1, fromPhone = 1, fromPhoneKept = 1, loans = 1)
        fromPhone("USD", ExpenseStatus.DETECTED, amount = 2_000)

        assertEquals(DeleteOutcome.Changed, currencies.delete("USD", told))
        assertNotNull(test.expenses.get(row))
        assertNotNull(test.db.lendDao().loan(loan))
        assertEquals(setOf("INR", "USD"), settings.openCurrency.first().added)

        assertEquals(DeleteOutcome.Deleted, currencies.delete("USD", told.copy(fromPhone = 2)))
        assertNull(test.expenses.get(row))
        assertNull(test.db.lendDao().loan(loan))
        assertNotNull(test.expenses.get(phone))
        assertEquals(setOf("INR"), settings.openCurrency.first().added)
    }

    /** W8 review (BW8-4): a currency that holds no data by the time the person agrees is removed, with Undo, as Remove does. */
    @Test fun aDeleteOfACurrencyThatHoldsNothingRemovesIt() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD")
        val phone = fromPhone("USD", ExpenseStatus.DETECTED)

        assertEquals(DeleteOutcome.Removed, currencies.delete("USD", CurrencyUse(loans = 1, fromPhone = 1)))
        assertEquals(setOf("INR"), settings.openCurrency.first().added)
        assertNotNull(test.expenses.get(phone))
        currencies.putBack("USD")
        assertEquals(setOf("INR", "USD"), settings.openCurrency.first().added)
    }

    @Test fun rupeesAndTheOpenCurrencyAreNeverDeleted() = runTest {
        val (currencies, settings) = repository()
        settings.have("USD", open = "USD")
        val row = typed("USD")
        val rupees = typed(Expense.INR)

        assertEquals(DeleteOutcome.NotDeletable, currencies.delete("USD"))
        assertEquals(DeleteOutcome.NotDeletable, currencies.delete(Expense.INR))
        assertEquals(DeleteOutcome.NotDeletable, currencies.delete("EUR"))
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

/**
 * Runs transactions through [inner] and counts how deep inside transaction blocks the code is now: above 0 inside one,
 * 0 once the outermost block has returned and Room has stored it.
 */
private class DepthCountingRunner(private val inner: TransactionRunner) : TransactionRunner {
    val depth = AtomicInteger(0)

    override suspend fun <T> run(block: suspend () -> T): T = inner.run {
        depth.incrementAndGet()
        try {
            block()
        } finally {
            depth.decrementAndGet()
        }
    }
}
