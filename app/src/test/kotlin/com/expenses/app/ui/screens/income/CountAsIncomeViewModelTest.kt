package com.expenses.app.ui.screens.income

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.IncomeRules
import com.expenses.app.data.income.IncomeBefore
import com.expenses.app.data.income.IncomeFixtures.NEFT_SENDER
import com.expenses.app.data.income.IncomeFixtures.SALARY_SENDER
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.neftSms
import com.expenses.app.data.income.IncomeFixtures.salarySms
import com.expenses.app.data.income.MoneyInHints
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import com.expenses.parser.SmsParser
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
 * The Count as income sheet (1.0.0 part I, build/keep/v1.0.0/spec-I.md b4; I 284 to I 287, I 295): where it starts,
 * the "Every time" switch, its warning lines, what counting writes, and that it closes on money in that cannot be
 * counted. Every name and message is made up.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CountAsIncomeViewModelTest {
    private val test = TestDatabase()
    private val expenses get() = test.expenses
    private val parser = SmsParser()
    private val viewModels = ClearedViewModels()
    private val forgotten = ArrayList<Long>()
    private var nextSms = 1L

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private suspend fun money(
        amount: Long = 200_000,
        payer: String? = "Sunita Sharma",
        vpa: String? = null,
        at: Instant = nov(12),
        paidWith: PaidWith = PaidWith.UPI,
        sender: String = "VM-HDFCBK",
        message: String? = null,
        app: String? = null,
        category: Category = Category.OTHER,
        scope: ExpenseScope = ExpenseScope.ME,
        currency: String = Expense.INR,
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, currency = currency, direction = Direction.CREDIT, counterparty = payer, counterpartyVpa = vpa, category = category,
            occurredAt = at, source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = paidWith, scope = scope,
            smsId = nextSms++.takeIf { app == null }, smsReceivedAt = at, smsSender = app ?: sender, originalMessage = message, notificationApp = app,
        ),
    )

    private fun sheet(
        id: Long,
        saved: SavedStateHandle = SavedStateHandle(),
        added: Set<String> = setOf(Expense.INR),
        name: String? = "Arjun",
        askedAt: Instant? = null,
    ) = viewModels.keep {
        CountAsIncomeViewModel(
            expenseId = id, expenses = expenses, clock = test.clock, savedState = saved, added = { added },
            hintOf = { MoneyInHints.of(it, parser) }, payerOf = { MoneyInHints.payer(it, parser) }, firstName = { name }, askedAt = { askedAt }, forgetAsk = { forgotten += it },
        )
    }

    private suspend fun CountAsIncomeViewModel.shown(): CountAsIncomeUiState.Shown =
        state.first { it is CountAsIncomeUiState.Shown } as CountAsIncomeUiState.Shown

    private suspend fun CountAsIncomeViewModel.countedBefore(): IncomeBefore =
        IncomeBefore.decode((state.first { it is CountAsIncomeUiState.Counted } as CountAsIncomeUiState.Counted).token)!!

    // ---- where it starts ----

    @Test fun salaryWordsAndACompanysTransferStartOnSalaryWithEveryTimeOn() = runTest {
        val worded = money(8_500_000, "Bluepeak Software Pvt Ltd", paidWith = PaidWith.BANK_TRANSFER, sender = SALARY_SENDER, message = salarySms())
        val company = money(1_200_000, "Orbit Logistics", paidWith = PaidWith.BANK_TRANSFER, sender = NEFT_SENDER, message = neftSms())
        for (id in listOf(worded, company)) {
            val shown = sheet(id).shown()
            assertEquals(Category.SALARY, shown.category)
            assertTrue(shown.showsEveryTime)
            assertTrue(shown.everyTime)
            assertTrue(shown.lines.isEmpty())
        }
    }

    @Test fun interestWordsStartOnInterestAndAPersonOnNothing() = runTest {
        val interest = money(
            31_800, payer = null, paidWith = PaidWith.OTHER, at = nov(1),
            message = "Update! INR 318.00 deposited in HDFC Bank A/c XX4521 on 01-NOV-26 for Int.Pd:01-08-2026 to 31-10-2026.Avl bal INR 46,118.00.",
        )
        val shown = sheet(interest).shown()
        assertEquals(Category.INTEREST, shown.category)
        assertNull(shown.payer)
        // No payer and no UPI ID: there is nothing to keep a rule under.
        assertFalse(shown.showsEveryTime)
        assertFalse(shown.everyTime)

        val person = sheet(money()).shown()
        assertNull(person.category)
        assertTrue(person.showsEveryTime)
        assertFalse(person.everyTime)
        assertEquals("Sunita Sharma", person.payer)
        assertEquals(LocalDate.of(2026, 11, 12), person.day)
        assertEquals(LocalDate.of(2026, 11, 16), person.today)
        // A company by UPI, and a bank by transfer, are not that shape.
        assertNull(sheet(money(payer = "Orbit Logistics")).shown().category)
        assertNull(sheet(money(payer = "HDFC Bank", paidWith = PaidWith.BANK_TRANSFER)).shown().category)
    }

    // ---- Every time ----

    @Test fun everyTimeFollowsTheChipUntilThePersonTouchesIt() = runTest {
        val vm = sheet(money())
        // Drawn first: a chip can only be tapped once the sheet shows.
        vm.shown()
        suspend fun after(category: Category): Boolean {
            vm.onEvent(CountAsIncomeEvent.CategoryChosen(category))
            return vm.shown().also { assertEquals(category, it.category) }.everyTime
        }
        assertTrue(after(Category.SALARY))
        assertFalse(after(Category.GIFT))
        assertTrue(after(Category.POCKET_MONEY))
        assertFalse(after(Category.INTEREST))
        assertFalse(after(Category.OTHER_INCOME))

        vm.onEvent(CountAsIncomeEvent.EveryTimeChanged(true))
        assertTrue(after(Category.GIFT))
        vm.onEvent(CountAsIncomeEvent.EveryTimeChanged(false))
        assertFalse(after(Category.SALARY))
        // A payment's category is never taken.
        vm.onEvent(CountAsIncomeEvent.CategoryChosen(Category.FOOD))
        assertEquals(Category.SALARY, vm.shown().category)
    }

    @Test fun theChosenChipAndTheSwitchOutliveTheApp() = runTest {
        val id = money()
        val saved = SavedStateHandle()
        sheet(id, saved).apply {
            shown()
            onEvent(CountAsIncomeEvent.CategoryChosen(Category.POCKET_MONEY))
            onEvent(CountAsIncomeEvent.EveryTimeChanged(false))
        }
        val again = sheet(id, saved)
        assertEquals(Category.POCKET_MONEY, again.shown().category)
        assertFalse(again.shown().everyTime)
        again.onEvent(CountAsIncomeEvent.CategoryChosen(Category.SALARY))
        assertFalse(again.shown().everyTime)
    }

    @Test fun moneyReadFromAnEmailHasNoEveryTimeAndSaysWhy() = runTest {
        val id = money(500_000, "Neha Kapoor", app = "com.google.android.gm", paidWith = PaidWith.BANK_TRANSFER)
        val vm = sheet(id)
        val shown = vm.shown()
        assertFalse(shown.showsEveryTime)
        assertEquals(listOf(IncomeSheetLine.Email), shown.lines)

        vm.onEvent(CountAsIncomeEvent.CategoryChosen(Category.POCKET_MONEY))
        assertFalse(vm.shown().everyTime)
        vm.onEvent(CountAsIncomeEvent.EveryTimeChanged(true))
        vm.onEvent(CountAsIncomeEvent.Count)
        assertFalse(vm.countedBefore().wroteRule)
        assertNull(expenses.incomeRuleFor("Neha Kapoor"))
        assertEquals(500_000L, expenses.income())
        // A company's transfer in an email starts on nothing: an email never says enough.
        assertNull(sheet(money(900_000, "Orbit Logistics", app = "com.google.android.gm", paidWith = PaidWith.BANK_TRANSFER)).shown().category)
    }

    // ---- the lines ----

    @Test fun eachLineShowsOnlyWhenItApplies() = runTest {
        // Typed by hand two days before.
        expenses.addManual(200_000, "Mom", Category.POCKET_MONEY, nov(10), direction = Direction.CREDIT)
        assertEquals(
            listOf(IncomeSheetLine.TypedAlready(200_000, "INR", LocalDate.of(2026, 11, 10))),
            sheet(money()).shown().lines,
        )
        val refund = money(
            349_000, "Zomato", at = nov(13), sender = "VM-INDUSB",
            message = "Refund of Rs 3,490.00 from ZOMATO credited to your IndusInd Bank A/c XX3307 on 13/11/26. Ref No 631756781234.",
        )
        val shown = sheet(refund).shown()
        assertEquals(listOf(IncomeSheetLine.Refund), shown.lines)
        assertNull(shown.category)
        // The person's own name, as a whole word.
        assertEquals(listOf(IncomeSheetLine.OwnAccount), sheet(money(payer = "ARJUN SHARMA", amount = 1)).shown().lines)
        assertTrue(sheet(money(payer = "Arjunan Stores", amount = 2)).shown().lines.isEmpty())
        assertTrue(sheet(money(payer = "ARJUN SHARMA", amount = 3), name = null).shown().lines.isEmpty())
        // A company that holds the name is not the person (W10 review, BW10-9).
        assertTrue(sheet(money(payer = "ARJUN INFOTECH PVT LTD", amount = 4)).shown().lines.isEmpty())
    }

    // ---- counting ----

    /** W10 review, BW10-7: a rename before 1.0.0 kept no trace, so the payer comes from the kept SMS, read again. */
    @Test fun everyTimeIsKeptUnderTheNameTheKeptSmsGives() = runTest {
        val id = money(8_500_000, "Office", paidWith = PaidWith.BANK_TRANSFER, sender = SALARY_SENDER, message = salarySms())
        val vm = sheet(id)
        assertTrue(vm.shown().everyTime)

        vm.onEvent(CountAsIncomeEvent.Count)
        val before = vm.countedBefore()

        assertEquals(Category.SALARY, expenses.incomeRuleFor("BLUEPEAK SOFTWARE PVT LTD"))
        assertEquals(Category.SALARY, expenses.incomeRuleFor("Office"))
        expenses.undoIncome(before)
        assertNull(expenses.incomeRuleFor("Bluepeak Software Pvt Ltd"))
        assertNull(expenses.incomeRuleFor("Office"))
    }

    @Test fun withNothingChosenItSaysSoAndWritesNothing() = runTest {
        val id = money()
        val was = expenses.get(id)
        val vm = sheet(id)
        vm.shown()

        vm.onEvent(CountAsIncomeEvent.Count)
        assertTrue(vm.shown().error)
        assertEquals(1, vm.shown().refused)
        vm.onEvent(CountAsIncomeEvent.Count)
        assertEquals(2, vm.shown().refused)
        assertEquals(was, expenses.get(id))
        assertTrue(forgotten.isEmpty())

        vm.onEvent(CountAsIncomeEvent.CategoryChosen(Category.GIFT))
        assertFalse(vm.shown().error)
    }

    @Test fun countingWritesJustMeAndTheRuleAndLeavesTheQuestionList() = runTest {
        val id = money(vpa = "sunita@okaxis", scope = ExpenseScope.FAMILY, category = Category.SHOPPING)
        val was = expenses.get(id)!!
        val asked = nov(12, 9, 0)
        val vm = sheet(id, askedAt = asked)
        vm.shown()
        vm.onEvent(CountAsIncomeEvent.CategoryChosen(Category.POCKET_MONEY))
        vm.onEvent(CountAsIncomeEvent.Count)

        val before = vm.countedBefore()
        val row = expenses.get(id)!!
        assertEquals(Category.POCKET_MONEY, row.category)
        assertEquals(ExpenseScope.ME, row.scope)
        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor("Sunita Sharma"))
        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor(null, "sunita@okaxis"))
        assertEquals(listOf(id), forgotten)
        // Undo has all it needs: the old category and scope, that there was no rule, and since when Home was asking.
        assertEquals(asked, before.askedAt)
        expenses.undoIncome(before)
        assertEquals(was, expenses.get(id))
        assertNull(expenses.incomeRuleFor("Sunita Sharma"))
    }

    @Test fun countingOnceWritesNoRuleAndUndoLeavesTheRuleThatWasThere() = runTest {
        test.db.categoryRuleDao().upsert(CategoryRule(IncomeRules.incomeKeys("Sunita Sharma", null).single(), Category.OTHER))
        val vm = sheet(money())
        vm.shown()
        vm.onEvent(CountAsIncomeEvent.CategoryChosen(Category.GIFT))
        vm.onEvent(CountAsIncomeEvent.Count)

        val before = vm.countedBefore()
        assertFalse(before.wroteRule)
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Sunita Sharma"))
        expenses.undoIncome(before)
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Sunita Sharma"))
    }

    @Test fun moneyInLinkedOrDeletedWhileTheSheetIsOpenClosesItAndWritesNothing() = runTest {
        val linked = money()
        val deleted = money(300_000)
        for (id in listOf(linked, deleted)) {
            val vm = sheet(id)
            vm.shown()
            vm.onEvent(CountAsIncomeEvent.CategoryChosen(Category.POCKET_MONEY))
            if (id == linked) assertNotNull(test.loans.borrowPayment(id, PersonChoice.Typed("Sunita Sharma"), null)) else expenses.ignore(id)
            val was = expenses.get(id)

            vm.onEvent(CountAsIncomeEvent.Count)

            assertEquals(CountAsIncomeUiState.Closed, vm.state.first { it !is CountAsIncomeUiState.Shown })
            assertEquals(was, expenses.get(id))
        }
        assertNull(expenses.incomeRuleFor("Sunita Sharma"))
        assertTrue(forgotten.isEmpty())
        assertEquals(0L, expenses.income())
    }

    @Test fun itNeverOpensOnMoneyInThatCannotBeCounted() = runTest {
        val card = money(paidWith = PaidWith.CARD)
        val counted = money(category = Category.GIFT)
        val dollars = money(currency = "USD")
        for (id in listOf(card, counted, dollars, 9_999L)) {
            assertEquals("$id", CountAsIncomeUiState.Closed, sheet(id).state.first { it != CountAsIncomeUiState.Loading })
        }
        // Dollars, once added, can be counted.
        assertEquals("USD", sheet(dollars, added = setOf("INR", "USD")).shown().currency)
    }
}
