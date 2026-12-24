package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.income.IncomeFixtures.dollars
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.november
import com.expenses.app.data.income.IncomeFixtures.spent
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.photo.FakePhotoFiles
import com.expenses.app.photo.FakePhotoReader
import com.expenses.app.photo.PhotoFiles
import com.expenses.app.photo.PhotoReadResult
import com.expenses.app.photo.PhotoReader
import com.expenses.app.photo.PhotoSamples
import com.expenses.app.ui.nav.AddRequest
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
 * Add income (1.0.0 part I, build/keep/v1.0.0/spec-I.md b5, S22; design/spec/v1.0.0 I 266 to I 273): what "Add income"
 * stores and that it never moves a spending figure; the switch, what it keeps and what it drops; the guess; the line
 * about an income counted already; a past month's day; Android stopping the app. Today is Monday 16 Nov 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddIncomeViewModelTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val root: File = Files.createTempDirectory("add-income").toFile()
    private val files = FakePhotoFiles(root)
    private val reader = FakePhotoReader()
    private val today = LocalDate.of(2026, 11, 16)

    /**
     * Main is one thread, as on a phone: the test's own. With an unconfined Main, what a database thread answers goes on
     * on that thread, beside the test: a guess could be written over the category tapped after it, and the state read
     * after an event could be the one before it.
     */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
        root.deleteRecursively()
    }

    private fun TestScope.form(
        income: Boolean = false,
        groupId: String? = null,
        family: Boolean = false,
        open: String = Expense.INR,
        added: Set<String> = setOf(open),
        day: LocalDate? = null,
        saved: SavedStateHandle = SavedStateHandle(),
        photoFiles: PhotoFiles = files,
        photoReader: PhotoReader = reader,
        custom: List<CustomCategory> = emptyList(),
    ): AddExpenseViewModel {
        val vm = viewModels.keep {
            AddExpenseViewModel(
                groupId, env.expenses, env.groups, env.clock, saved,
                customCategories = flowOf(custom),
                openCurrency = open,
                photoTools = PhotoTools(
                    reader = photoReader,
                    files = photoFiles,
                    canTakePhoto = true,
                    cleanup = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                    work = Dispatchers.Unconfined,
                    words = { "Word $it" },
                ),
                currencies = flowOf(OpenCurrency.of(open, added)),
                income = income,
                day = day?.toEpochDay(),
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        testScheduler.runCurrent()
        // As the Add tab opens from Home's Family side (part J).
        if (family) {
            vm.shown(AddRequest(number = 1, family = true))
            main.scheduler.runCurrent()
        }
        return vm
    }

    /** Does [events] in turn, and lets Main do what each one started before the next. */
    private fun AddExpenseViewModel.does(vararg events: AddExpenseEvent) = events.forEach {
        onEvent(it)
        main.scheduler.runCurrent()
    }

    private suspend fun AddExpenseViewModel.added(): Expense {
        onEvent(AddExpenseEvent.Add)
        return env.expenses.get(state.first { it.addedId != null }.addedId!!)!!
    }

    /** Picks a photo of Apollo Pharmacy's bill and waits until it filled the form. */
    private suspend fun AddExpenseViewModel.pickBill(): AddExpenseUiState {
        reader.result = PhotoReadResult.Read(PhotoSamples.bill)
        onEvent(AddExpenseEvent.PhotoPicked(PICKED))
        return state.first { it.news != null }
    }

    private fun Expense.day(): LocalDate = occurredAt.atZone(TestZone).toLocalDate()

    // ---- What "Add income" stores ----

    @Test fun addIncomeStoresMoneyInThatIsThePersonsOwn() = runTest {
        val vm = form(income = true)
        assertTrue(vm.state.value.income)
        assertEquals(Category.OTHER_INCOME, vm.state.value.incomeCategory)
        assertEquals(PaidWith.CASH, vm.state.value.cameInAs)
        vm.does(
            AddExpenseEvent.AmountChanged("2,000"),
            AddExpenseEvent.WhatForChanged("Mom"),
            AddExpenseEvent.CameInAsChosen(PaidWith.UPI),
            AddExpenseEvent.CategoryChosen(Category.GIFT),
        )
        val row = vm.added()

        assertEquals(Direction.CREDIT, row.direction)
        assertEquals(ExpenseSource.MANUAL, row.source)
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(ExpenseScope.ME, row.scope)
        assertEquals(200_000L, row.amountMinor)
        assertEquals(Expense.INR, row.currency)
        assertEquals(Category.GIFT, row.category)
        assertNull(row.customCategoryId)
        assertEquals("Mom", row.counterparty)
        assertEquals(PaidWith.UPI, row.paidWith)
        assertNull(row.photoFile)
        assertEquals(row.amountMinor, row.myShareMinor)
        assertEquals(today, row.day())
        assertFalse(row.occurredAt.isAfter(env.clock.instant()))
    }

    /** Money typed as income is in no spending figure, and it is in the month's income. */
    @Test fun anIncomeNeverMovesASpendingFigure() = runTest {
        env.expenses.spent(45_000)
        env.expenses.spent(20_000, category = Category.CARD_BILL)
        val total = env.expenses.observeMonthTotal(november).first()
        val categories = env.expenses.observeCategoryTotals(november).first()
        val notCounted = env.expenses.observeNotCountedTotals(november).first()
        assertEquals(45_000L, total)

        // Family was chosen and Split this was on before the switch moved: neither may take the income with it.
        val vm = form(family = true)
        vm.does(
            AddExpenseEvent.AmountChanged("85000"),
            AddExpenseEvent.CategoryChosen(Category.FOOD),
            AddExpenseEvent.SplitThisChanged(true),
            AddExpenseEvent.SideChosen(income = true),
            AddExpenseEvent.CategoryChosen(Category.SALARY),
        )
        assertNull(vm.splitDraft())
        val row = vm.added()

        assertEquals(ExpenseScope.ME, row.scope)
        assertEquals(total, env.expenses.observeMonthTotal(november).first())
        assertEquals(categories, env.expenses.observeCategoryTotals(november).first())
        assertEquals(notCounted, env.expenses.observeNotCountedTotals(november).first())
        assertEquals(8_500_000L, env.expenses.income())
    }

    @Test fun anIncomeTakesTheFormsCurrency() = runTest {
        val vm = form(income = true, open = "USD", added = setOf(Expense.INR, "USD"))
        vm.does(AddExpenseEvent.CameInAsChosen(PaidWith.UPI), AddExpenseEvent.AmountChanged("1200.00"))
        // UPI is rupees only: the chip is not there and a tap on it does nothing.
        assertEquals(PaidWith.CASH, vm.state.value.cameInAs)
        assertEquals(listOf(PaidWith.CASH, PaidWith.BANK_TRANSFER), cameInAsWays("USD"))
        vm.does(AddExpenseEvent.CameInAsChosen(PaidWith.BANK_TRANSFER))
        val row = vm.added()
        assertEquals("USD", row.currency)
        assertEquals(120_000L, row.amountMinor)
        assertEquals(PaidWith.BANK_TRANSFER, row.paidWith)
        assertEquals(120_000L, env.expenses.income(dollars))
        assertEquals(0L, env.expenses.income())
    }

    @Test fun theAmountCapAndTheDecimalsAreTheCurrencys() = runTest {
        val rupees = form(income = true)
        listOf("", "0", "0.00", "12.505", "1,00,00,000.01").forEach { wrong ->
            rupees.does(AddExpenseEvent.AmountChanged(wrong), AddExpenseEvent.Add)
            assertTrue("₹$wrong is refused", rupees.state.value.amountError)
            assertNull(rupees.state.value.addedId)
        }
        assertEquals(5, rupees.state.value.refusedSubmits)
        rupees.does(AddExpenseEvent.AmountChanged("1,00,00,000"))
        assertFalse(rupees.state.value.amountError)
        assertEquals(1_000_000_000L, rupees.added().amountMinor)

        val yen = form(income = true, open = "JPY", added = setOf(Expense.INR, "JPY"))
        yen.does(AddExpenseEvent.AmountChanged("4500.75"))
        assertEquals("4500", yen.state.value.amountText)
        assertEquals(4_500L, yen.added().amountMinor)
    }

    @Test fun aDoubleTapOnAddIncomeAddsOne() = runTest {
        val vm = form(income = true)
        vm.does(AddExpenseEvent.AmountChanged("2000"), AddExpenseEvent.Add, AddExpenseEvent.Add)
        vm.state.first { it.addedId != null }
        vm.does(AddExpenseEvent.Add, AddExpenseEvent.SideChosen(income = false), AddExpenseEvent.Add)
        assertTrue(vm.state.value.income)
        assertEquals(1, env.expenses.observeLatest(10).first().size)
        assertEquals(200_000L, env.expenses.income())
    }

    // ---- The switch ----

    @Test fun aGroupsFormHasNoSwitchAndCannotBecomeIncome() = runTest {
        env.seedGroup()
        val vm = form(groupId = G1, income = true)
        assertFalse(vm.state.value.showsSides)
        assertFalse(vm.state.value.income)
        vm.does(AddExpenseEvent.SideChosen(income = true), AddExpenseEvent.AmountChanged("500"))
        // The group is read on another thread: what the taps gave is waited for.
        val after = vm.state.first { it.amountText == "500" }
        assertFalse(after.income)
        assertTrue(after.splitThis)
    }

    @Test fun theSwitchShowsWithFamilyChosenAndTheIncomeIsThePersonsOwn() = runTest {
        val vm = form(family = true)
        val opened = vm.state.first { it.opened == 1 }
        assertTrue(opened.showsSides)
        assertEquals(ExpenseScope.FAMILY, opened.scope)
        vm.does(AddExpenseEvent.SideChosen(income = true), AddExpenseEvent.AmountChanged("500"))
        assertEquals(ExpenseScope.ME, vm.added().scope)
        // The expense side still counts in Family when the switch goes back.
        val back = form(family = true)
        back.does(AddExpenseEvent.SideChosen(true), AddExpenseEvent.SideChosen(false), AddExpenseEvent.AmountChanged("500"))
        assertEquals(ExpenseScope.FAMILY, back.added().scope)
    }

    @Test fun movingKeepsWhatIsTypedAndEachSidesOwnChoices() = runTest {
        val vm = form(custom = listOf(CustomCategory(id = 7, name = "Pets", icon = "sparkle")))
        val day = LocalDate.of(2026, 11, 3)
        vm.does(
            AddExpenseEvent.AmountChanged("1,250.50"),
            AddExpenseEvent.WhatForChanged("Vet"),
            AddExpenseEvent.CategoryChosen(Category.OTHER, customId = 7),
            AddExpenseEvent.PaidWithChosen(PaidWith.CARD),
            AddExpenseEvent.ScopeChosen(ExpenseScope.FAMILY),
            AddExpenseEvent.DatePicked(day),
        )
        val expense = vm.state.value
        vm.does(
            AddExpenseEvent.SideChosen(income = true),
            AddExpenseEvent.CategoryChosen(Category.INTEREST),
            AddExpenseEvent.CameInAsChosen(PaidWith.BANK_TRANSFER),
        )
        val income = vm.state.value
        assertEquals("1,250.50", income.amountText)
        assertEquals("Vet", income.whatFor)
        assertEquals(day, income.date)

        vm.does(AddExpenseEvent.SideChosen(income = false))
        assertEquals(expense, vm.state.value.copy(incomeCategory = expense.incomeCategory, cameInAs = expense.cameInAs))
        vm.does(AddExpenseEvent.SideChosen(income = true))
        assertEquals(income, vm.state.value)

        // Only the side shown is saved: nothing of the expense side goes with the income.
        val row = vm.added()
        assertEquals(Category.INTEREST, row.category)
        assertNull(row.customCategoryId)
        assertEquals(PaidWith.BANK_TRANSFER, row.paidWith)
        assertEquals(ExpenseScope.ME, row.scope)
        assertEquals(day, row.day())
    }

    @Test fun onlyTheExpenseSideIsSavedFromTheExpenseSide() = runTest {
        val vm = form(income = true)
        vm.does(
            AddExpenseEvent.AmountChanged("300"),
            AddExpenseEvent.CategoryChosen(Category.SALARY),
            AddExpenseEvent.CameInAsChosen(PaidWith.BANK_TRANSFER),
            AddExpenseEvent.SideChosen(income = false),
        )
        val row = vm.added()
        assertEquals(Direction.DEBIT, row.direction)
        assertEquals(Category.OTHER, row.category)
        assertEquals(PaidWith.CASH, row.paidWith)
        assertEquals(0L, env.expenses.income())
        assertEquals(30_000L, env.expenses.observeMonthTotal(november).first())
    }

    /** A chip of the side the switch just left can still be under a finger as it closes. */
    @Test fun aChipOfTheOtherSideIsIgnored() = runTest {
        val vm = form(income = true)
        vm.does(AddExpenseEvent.CategoryChosen(Category.FOOD))
        assertEquals(Category.OTHER_INCOME, vm.state.value.incomeCategory)
        vm.does(AddExpenseEvent.SideChosen(income = false), AddExpenseEvent.CategoryChosen(Category.SALARY))
        assertEquals(Category.OTHER, vm.state.value.category)
    }

    @Test fun aRupeeChipGivesUpiBack() = runTest {
        val vm = form(income = true, added = setOf(Expense.INR, "USD"))
        vm.does(AddExpenseEvent.CameInAsChosen(PaidWith.UPI), AddExpenseEvent.CurrencyChosen("USD"))
        assertEquals(PaidWith.CASH, vm.state.value.cameInAs)
        vm.does(AddExpenseEvent.CurrencyChosen(Expense.INR))
        assertEquals(PaidWith.UPI, vm.state.value.cameInAs)
        // Bank is there in every currency.
        vm.does(AddExpenseEvent.CameInAsChosen(PaidWith.BANK_TRANSFER), AddExpenseEvent.CurrencyChosen("USD"))
        assertEquals(PaidWith.BANK_TRANSFER, vm.state.value.cameInAs)
        vm.does(AddExpenseEvent.CurrencyChosen(Expense.INR))
        assertEquals(PaidWith.BANK_TRANSFER, vm.state.value.cameInAs)
    }

    // ---- A photo ----

    @Test fun movingToIncomeDropsThePhotoAndWhatItFilled() = runTest {
        val vm = form()
        vm.does(AddExpenseEvent.PaidWithChosen(PaidWith.CARD))
        val photo = vm.pickBill().photoName!!
        vm.does(AddExpenseEvent.SideChosen(income = true))

        val state = vm.state.first { it.income && it.photoName == null }
        assertEquals("", state.amountText)
        assertEquals("", state.whatFor)
        assertEquals(today, state.date)
        assertTrue(state.photoFilled.isEmpty())
        assertEquals(PhotoUi.Idle, state.photo)
        assertEquals(Category.OTHER_INCOME, state.incomeCategory)
        assertEquals(listOf(photo), files.deletedFromCache)

        // Moving back does not bring it back; what the person chose there is still there.
        vm.does(AddExpenseEvent.SideChosen(income = false))
        val back = vm.state.first { !it.income }
        assertNull(back.photoName)
        assertFalse(back.keepPhoto)
        assertEquals(Category.OTHER, back.category)
        assertEquals(PaidWith.CARD, back.paidWith)
    }

    /** What the person typed over the photo's values is theirs, and stays. */
    @Test fun movingToIncomeKeepsWhatThePersonTypedOverThePhoto() = runTest {
        val vm = form()
        vm.pickBill()
        vm.does(AddExpenseEvent.AmountChanged("700"), AddExpenseEvent.SideChosen(income = true))
        val state = vm.state.first { it.income && it.photoName == null }
        assertEquals("700", state.amountText)
        assertEquals("", state.whatFor)
        val row = vm.added()
        assertEquals(70_000L, row.amountMinor)
        assertNull(row.photoFile)
        assertTrue(files.keptNames.isEmpty())
    }

    @Test fun movingWhileAPhotoIsReadOrCopiedCancelsIt() = runTest {
        // Being read: its answer comes later and fills nothing.
        val reads = CompletableDeferred<Unit>()
        var asked = false
        val slowReader = object : PhotoReader by reader {
            override suspend fun read(file: File): PhotoReadResult {
                asked = true
                reads.await()
                return PhotoReadResult.Read(PhotoSamples.bill)
            }
        }
        val vm = form(photoReader = slowReader)
        vm.does(AddExpenseEvent.PhotoPicked(PICKED))
        vm.state.first { it.photoName != null }
        assertTrue(asked)
        vm.does(AddExpenseEvent.SideChosen(income = true))
        reads.complete(Unit)
        advanceTimeBy(1_000)
        assertEquals("", vm.state.value.amountText)
        assertNull(vm.state.value.photoName)
        assertNull(vm.state.value.news)

        // Still being copied (a cloud photo): the copy ends and the photo never comes in.
        val gate = CompletableDeferred<Unit>()
        var givenUp = false
        val slow = object : PhotoFiles by files {
            override suspend fun copyIntoCache(uri: String): String? {
                try {
                    gate.await()
                } catch (e: CancellationException) {
                    givenUp = true
                    throw e
                }
                return files.copyIntoCache(uri)
            }
        }
        val other = form(photoFiles = slow)
        other.does(AddExpenseEvent.PhotoPicked(PICKED), AddExpenseEvent.SideChosen(income = true), AddExpenseEvent.SideChosen(income = false))
        assertTrue(givenUp)
        gate.complete(Unit)
        advanceTimeBy(1_000)
        assertNull(other.state.value.photoName)
        assertEquals(PhotoUi.Idle, other.state.value.photo)
    }

    @Test fun noPhotoComesInOnTheIncomeSide() = runTest {
        val vm = form(income = true)
        vm.does(AddExpenseEvent.PhotoPicked(PICKED))
        advanceTimeBy(1_000)
        assertNull(vm.state.value.photoName)
        assertEquals(PhotoUi.Idle, vm.state.value.photo)

        // The camera's answer to a form that is on Income meanwhile.
        val saved = SavedStateHandle()
        val camera = form(saved = saved)
        camera.does(AddExpenseEvent.TakePhoto)
        val taken = saved.get<String>("photo_pending")!!
        files.cacheFile(taken)!!.writeBytes(byteArrayOf(1, 2, 3))
        camera.does(AddExpenseEvent.SideChosen(income = true), AddExpenseEvent.PhotoTaken(true))
        advanceTimeBy(1_000)
        assertNull(camera.state.value.photoName)
        assertTrue(taken in files.deletedFromCache)
    }

    /** F 172: the row says it needs Google Play services from the start, and still does after the switch (BW11-2). */
    @Test fun withoutPlayServicesThePhotoRowStillSaysSoAfterTheSwitch() = runTest {
        val vm = form(photoReader = FakePhotoReader(playServices = false))
        assertEquals(PhotoUi.NeedsPlayServices, vm.state.value.photo)
        vm.does(AddExpenseEvent.SideChosen(income = true), AddExpenseEvent.SideChosen(income = false))
        assertEquals(PhotoUi.NeedsPlayServices, vm.state.value.photo)
        assertFalse(PhotoUi.canTap(vm.state.value.photo))

        // With them the row offers a photo again.
        val other = form()
        other.does(AddExpenseEvent.SideChosen(income = true), AddExpenseEvent.SideChosen(income = false))
        assertEquals(PhotoUi.Idle, other.state.value.photo)
    }

    // ---- The guess ----

    /**
     * BW11-3: a tap on the category the guess chose already is the person's choice too. It changes nothing in the form,
     * and must still hold after Android stopped the app straight after it, on either side.
     */
    @Test fun aTapOnTheGuessedCategoryHoldsAfterAndroidStoppedTheApp() = runTest {
        val saved = SavedStateHandle()
        val income = form(income = true, saved = saved)
        income.does(AddExpenseEvent.AmountChanged("2000"), AddExpenseEvent.WhatForChanged("Mom"))
        income.state.first { it.incomeCategory == Category.POCKET_MONEY }
        income.onEvent(AddExpenseEvent.CategoryChosen(Category.POCKET_MONEY))
        assertEquals(true, saved.get<Boolean>("income_category_by_hand"))
        val incomeBack = form(income = true, saved = saved.copied())
        incomeBack.onEvent(AddExpenseEvent.WhatForChanged("Mom gave me interest and salary"))
        // The guess reads the database on another thread: a second form with no tap shows when it is done.
        val untouchedIncome = form(income = true)
        untouchedIncome.onEvent(AddExpenseEvent.WhatForChanged("Mom gave me interest and salary"))
        untouchedIncome.state.first { it.incomeCategory == Category.SALARY }
        advanceTimeBy(1_000)
        assertEquals(Category.POCKET_MONEY, incomeBack.state.value.incomeCategory)

        val saved2 = SavedStateHandle()
        val expense = form(saved = saved2)
        expense.does(AddExpenseEvent.AmountChanged("300"), AddExpenseEvent.WhatForChanged("Uber"))
        expense.state.first { it.category == Category.TRAVEL }
        expense.onEvent(AddExpenseEvent.CategoryChosen(Category.TRAVEL))
        assertEquals(true, saved2.get<Boolean>("category_by_hand"))
        val expenseBack = form(saved = saved2.copied())
        expenseBack.onEvent(AddExpenseEvent.WhatForChanged("Swiggy"))
        val untouched = form()
        untouched.onEvent(AddExpenseEvent.WhatForChanged("Swiggy"))
        untouched.state.first { it.category == Category.FOOD }
        advanceTimeBy(1_000)
        assertEquals(Category.TRAVEL, expenseBack.state.value.category)
    }

    @Test fun theCategoryIsGuessedFromWhoItCameFromUntilAChipIsTapped() = runTest {
        val vm = form(income = true)
        vm.does(AddExpenseEvent.WhatForChanged("November salary"))
        vm.state.first { it.incomeCategory == Category.SALARY }
        vm.does(AddExpenseEvent.WhatForChanged("Harbor Labs"))
        vm.state.first { it.incomeCategory == Category.OTHER_INCOME }
        vm.does(AddExpenseEvent.CategoryChosen(Category.INTEREST))
        vm.does(AddExpenseEvent.WhatForChanged("Mom"))
        // Only the income's own guess stopped: the expense side still guesses from the same text.
        vm.does(AddExpenseEvent.SideChosen(income = false), AddExpenseEvent.WhatForChanged("Swiggy"))
        vm.state.first { it.category == Category.FOOD }
        vm.does(AddExpenseEvent.SideChosen(income = true))
        advanceTimeBy(1_000)
        assertEquals(Category.INTEREST, vm.state.value.incomeCategory)
    }

    /** The first field is one for both sides, so the side shown guesses from the text as it is now. */
    @Test fun movingGuessesFromTheTextTypedOnTheOtherSide() = runTest {
        val vm = form()
        vm.does(AddExpenseEvent.WhatForChanged("Mom"), AddExpenseEvent.SideChosen(income = true))
        vm.state.first { it.incomeCategory == Category.POCKET_MONEY }
        vm.does(AddExpenseEvent.WhatForChanged("Uber"), AddExpenseEvent.SideChosen(income = false))
        vm.state.first { it.category == Category.TRAVEL }
    }

    @Test fun thePayersRuleComesBeforeTheWords() = runTest {
        env.db.categoryRuleDao().upsert(CategoryRule("income:mom", Category.GIFT))
        env.db.categoryRuleDao().upsert(CategoryRule("income:dad", Category.OTHER))
        val vm = form(income = true)
        vm.does(AddExpenseEvent.WhatForChanged("MOM"))
        vm.state.first { it.incomeCategory == Category.GIFT }
        // "Never count Dad's money by itself" names no category: his words do.
        vm.does(AddExpenseEvent.WhatForChanged("Dad"))
        vm.state.first { it.incomeCategory == Category.POCKET_MONEY }
    }

    // ---- Already in your income ----

    @Test fun anIncomeLikeItIsToldAndNeverBlocks() = runTest {
        env.expenses.moneyIn(8_500_000, at = nov(1, 10, 2), category = Category.SALARY)
        val vm = form(income = true)
        vm.does(AddExpenseEvent.AmountChanged("85000"), AddExpenseEvent.DatePicked(LocalDate.of(2026, 11, 4)))
        val told = vm.state.first { it.alreadyIncome != null }.alreadyIncome!!
        assertEquals(AlreadyIncome(8_500_000, Expense.INR, "Bluepeak Software Pvt Ltd", LocalDate.of(2026, 11, 1)), told)

        // It is about this amount near this day only, and goes at once when either is another.
        vm.does(AddExpenseEvent.AmountChanged("850000"))
        assertNull(vm.state.value.alreadyIncome)
        vm.does(AddExpenseEvent.AmountChanged("85,000"))
        vm.state.first { it.alreadyIncome != null }
        vm.does(AddExpenseEvent.DatePicked(LocalDate.of(2026, 11, 5)))
        assertNull(vm.state.value.alreadyIncome)
        advanceTimeBy(1_000)
        assertNull(vm.state.value.alreadyIncome)

        vm.does(AddExpenseEvent.DatePicked(LocalDate.of(2026, 11, 2)))
        vm.state.first { it.alreadyIncome != null }
        vm.added()
        assertEquals(17_000_000L, env.expenses.income())
    }

    @Test fun onlyACountedIncomeInTheSameCurrencyIsToldAndOnlyOnTheIncomeSide() = runTest {
        env.expenses.moneyIn(200_000, at = nov(16, 9), category = Category.OTHER) // plain money in
        env.expenses.moneyIn(200_000, at = nov(16, 9), category = Category.GIFT, currency = "USD")
        env.expenses.spent(200_000, at = nov(16, 9))
        val vm = form(income = true)
        vm.does(AddExpenseEvent.AmountChanged("2000"))
        advanceTimeBy(1_000)
        assertNull(vm.state.value.alreadyIncome)

        env.expenses.moneyIn(300_000, at = nov(16, 9), payer = "Mom", category = Category.GIFT)
        vm.does(AddExpenseEvent.AmountChanged("3000"))
        vm.state.first { it.alreadyIncome != null }
        vm.does(AddExpenseEvent.SideChosen(income = false))
        assertNull(vm.state.value.alreadyIncome)
        advanceTimeBy(1_000)
        assertNull(vm.state.value.alreadyIncome)
    }

    /** Added within the moment it rests: the row just stored is never told as one that was there already. */
    @Test fun anIncomeNeverFindsItself() = runTest {
        val vm = form(income = true)
        vm.does(AddExpenseEvent.AmountChanged("2000"))
        vm.added()
        advanceTimeBy(1_000)
        assertNull(vm.state.value.alreadyIncome)
    }

    // ---- The day ----

    @Test fun fromAPastMonthTheDateStartsOnItsLastDay() = runTest {
        val october = LocalDate.of(2026, 10, 31)
        val vm = form(income = true, day = october)
        assertEquals(october, vm.state.value.date)
        vm.does(AddExpenseEvent.AmountChanged("2000"))
        assertEquals(october, vm.added().day())
        assertEquals(0L, env.expenses.income())
        assertEquals(200_000L, env.expenses.income(month = YearMonth.of(2026, 10)))
    }

    @Test fun theDateIsNeverAfterToday() = runTest {
        val vm = form(income = true, day = today.plusDays(14))
        assertEquals(today, vm.state.value.date)
        vm.does(AddExpenseEvent.AmountChanged("10"), AddExpenseEvent.DatePicked(today.plusDays(1)))
        assertEquals(today, vm.state.value.date)
        assertEquals(today, vm.added().day())
    }

    /** A photo filled its date on the expense side; dropped with it, the date is the day the form was opened on again. */
    @Test fun aDroppedPhotosDateGoesBackToTheDayTheFormStartedOn() = runTest {
        val october = LocalDate.of(2026, 10, 31)
        val vm = form(income = true, day = october)
        vm.does(AddExpenseEvent.SideChosen(income = false))
        assertEquals(LocalDate.of(2026, 11, 15), vm.pickBill().date)
        vm.does(AddExpenseEvent.SideChosen(income = true))
        assertEquals(october, vm.state.first { it.income && it.photoName == null }.date)
    }

    // ---- Android stops the app ----

    @Test fun eitherSideComesBackAfterAndroidStoppedTheApp() = runTest {
        // As the route fills it: opened from Your month's October.
        val october = LocalDate.of(2026, 10, 31)
        val saved = SavedStateHandle(mapOf("income" to true, "day" to october.toEpochDay()))
        val vm = form(income = true, day = october, saved = saved, added = setOf(Expense.INR, "USD"))
        vm.does(
            AddExpenseEvent.AmountChanged("2000"),
            AddExpenseEvent.WhatForChanged("Mom"),
            AddExpenseEvent.CategoryChosen(Category.GIFT),
            AddExpenseEvent.CameInAsChosen(PaidWith.UPI),
            AddExpenseEvent.CurrencyChosen("USD"),
            AddExpenseEvent.DatePicked(LocalDate.of(2026, 10, 12)),
        )
        val before = vm.state.value
        val back = form(income = true, day = october, saved = saved.copied(), added = setOf(Expense.INR, "USD"))
        assertEquals(before, back.state.value)
        // Its own category still holds, and rupees still give UPI back.
        assertEquals(true, saved.get<Boolean>("income_category_by_hand"))
        back.does(AddExpenseEvent.WhatForChanged("November salary"), AddExpenseEvent.CurrencyChosen(Expense.INR))
        advanceTimeBy(1_000)
        assertEquals(Category.GIFT, back.state.value.incomeCategory)
        assertEquals(PaidWith.UPI, back.state.value.cameInAs)

        // Moved to Expense on a form that opened on Income: it comes back on Expense.
        val saved2 = SavedStateHandle(mapOf("income" to true))
        val moved = form(income = true, saved = saved2)
        moved.does(AddExpenseEvent.CameInAsChosen(PaidWith.BANK_TRANSFER), AddExpenseEvent.SideChosen(income = false))
        val movedBack = form(income = true, saved = saved2.copied()).state.value
        assertFalse(movedBack.income)
        assertEquals(PaidWith.BANK_TRANSFER, movedBack.cameInAs)
        // And the route's own values stay the route's: `toRoute` reads them from the same saved state.
        assertEquals(october.toEpochDay(), saved.get<Long>("day"))
        assertEquals(true, saved2.get<Boolean>("income"))
    }

    private fun SavedStateHandle.copied() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    private companion object {
        const val PICKED = "content://media/picker/0/7"
    }
}
