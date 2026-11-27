package com.expenses.app.data.repository

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.parser.Direction
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Categories of the person's own (v0.3.3 group 05): names unique and never blank, deleting moves expenses to Other
 * and ends the rules, month totals rank them apart from Other, and a rule may give one.
 */
@RunWith(RobolectricTestRunner::class)
class CustomCategoryRepositoryTest {
    private val test = TestDatabase()
    private val categories = test.customCategories
    private val expenses = test.expenses
    private val november = YearMonth.of(2026, 11)

    @After fun close() = test.close()

    private suspend fun saved(name: String, icon: String = "heart"): Long =
        (categories.save(null, name, icon) as CustomCategorySave.Saved).id

    private fun payment(
        amountMinor: Long,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        counterparty: String? = "Supertails",
        at: Instant = nov(10),
    ) = Expense(
        amountMinor = amountMinor,
        direction = Direction.DEBIT,
        counterparty = counterparty,
        category = Category.FOOD,
        occurredAt = at,
        source = ExpenseSource.SMS,
        status = status,
        paidWith = PaidWith.UPI,
        smsReceivedAt = at,
    )

    @Test fun aNewCategoryIsStoredCleaned() = runTest {
        val id = saved("  Pets   and  vet ", icon = "heart")

        assertEquals(listOf(CustomCategory(id, "Pets and vet", "heart")), categories.observeAll().first())
    }

    @Test fun aBlankNameIsRefused() = runTest {
        assertEquals(CustomCategorySave.NameBlank, categories.save(null, "   ", "heart"))
        assertTrue(categories.observeAll().first().isEmpty())
    }

    @Test fun aNameUsedByABuiltInOrAnOwnCategoryIsRefused() = runTest {
        saved("Pets")

        assertEquals(CustomCategorySave.NameUsed("Food"), categories.save(null, " food ", "food"))
        assertEquals(CustomCategorySave.NameUsed("Card bill"), categories.save(null, "CardBill", "card"))
        assertEquals(CustomCategorySave.NameUsed("Pets"), categories.save(null, "PETS", "heart"))
        assertEquals(1, categories.observeAll().first().size)
    }

    @Test fun editingKeepsItsOwnNameAndRefusesAnother() = runTest {
        val pets = saved("Pets")
        saved("Gym", icon = "target")

        assertEquals(CustomCategorySave.Saved(pets), categories.save(pets, "pets", "sprout"))
        assertEquals(CustomCategory(pets, "pets", "sprout"), categories.get(pets))
        assertEquals(CustomCategorySave.NameUsed("Gym"), categories.save(pets, "gym", "sprout"))
    }

    @Test fun aCategoryDeletedMeanwhileIsGone() = runTest {
        val pets = saved("Pets")
        categories.delete(pets)

        assertEquals(CustomCategorySave.Gone, categories.save(pets, "Pets", "heart"))
        assertTrue(categories.observeAll().first().isEmpty())
    }

    @Test fun anUnknownIconIsStoredAsTheFirst() = runTest {
        val id = saved("Pets", icon = "unicorn")
        assertEquals("sparkle", categories.get(id)!!.icon)
    }

    @Test fun aNameLongerThanTheLimitIsCut() = runTest {
        val id = saved("A very long name for a category of mine")
        assertEquals("A very long name for a c", categories.get(id)!!.name)
    }

    @Test fun aNameIsNeverStoredWithHalfACharacter() = runTest {
        val id = saved("Weekend trips with dogs\uD83D\uDC15")
        assertEquals("Weekend trips with dogs", categories.get(id)!!.name)
    }

    @Test fun deletingMovesItsExpensesToOtherAndEndsItsRules() = runTest {
        val pets = saved("Pets")
        val gym = saved("Gym", icon = "target")
        val added = expenses.insert(payment(54_000))
        val waiting = expenses.insert(payment(20_000, status = ExpenseStatus.DETECTED))
        val ignored = expenses.insert(payment(10_000, status = ExpenseStatus.IGNORED))
        val atGym = expenses.insert(payment(99_900, counterparty = "Cult"))
        listOf(added, waiting, ignored).forEach { expenses.setCategory(it, Category.OTHER, pets) }
        expenses.setCategory(atGym, Category.OTHER, gym)
        expenses.rememberCategory("Supertails", CategoryChoice.custom(pets), ExpenseScope.FAMILY)
        expenses.rememberCategory("Cult", CategoryChoice.custom(gym))
        assertEquals(mapOf(pets to 2, gym to 1), categories.observeExpenseCounts().first())
        assertEquals(2, categories.expenseCount(pets))

        // Added and waiting payments move; the ignored one moves too, but is not an expense to count.
        assertEquals(2, categories.delete(pets))

        listOf(added, waiting, ignored).forEach {
            val row = expenses.get(it)!!
            assertEquals(Category.OTHER, row.category)
            assertNull(row.customCategoryId)
        }
        assertEquals(gym, expenses.get(atGym)!!.customCategoryId)
        assertEquals(listOf("Gym"), categories.observeAll().first().map { it.name })
        // The rule for Pets ended, so the payee is guessed again; Gym's rule stays.
        assertEquals(CategoryChoice(Category.OTHER), expenses.guessChoice("Supertails"))
        assertEquals(ExpenseScope.ME, expenses.guessScope("Supertails"))
        assertEquals(CategoryChoice.custom(gym), expenses.guessChoice("Cult"))
        assertEquals(mapOf(gym to 1), categories.observeExpenseCounts().first())
    }

    @Test fun aCategoryDeletedWhileAScreenHeldItIsWrittenAsOtherAndEndsTheRule() = runTest {
        val pets = saved("Pets")
        val waiting = expenses.insert(payment(20_000, status = ExpenseStatus.DETECTED, counterparty = "Swiggy"))
        val added = expenses.insert(payment(54_000, counterparty = "Vet"))
        // An older rule for the payee; then Pets is deleted while Review's Edit payment sheet and Expense detail's edit
        // still hold it (kept across a tab switch), and both are saved.
        expenses.rememberCategory("Swiggy", Category.SHOPPING, ExpenseScope.FAMILY)
        categories.delete(pets)

        assertTrue(
            expenses.editWaiting(
                waiting, payee = null, category = Category.OTHER, scope = ExpenseScope.ME, note = null,
                alwaysThisCategory = true, customCategoryId = pets,
            ),
        )
        expenses.update(expenses.get(added)!!.withChoice(CategoryChoice.custom(pets)))

        for (id in listOf(waiting, added)) {
            val row = expenses.get(id)!!
            assertEquals(Category.OTHER, row.category)
            assertNull(row.customCategoryId)
        }
        // As if the rule had been kept just before the delete, which ended it: the payee is guessed again.
        assertNull(test.db.categoryRuleDao().get(CategoryGuesser.merchantKey("Swiggy")))
        assertEquals(CategoryChoice(Category.FOOD), expenses.guessChoice("Swiggy"))
        assertEquals(ExpenseScope.ME, expenses.guessScope("Swiggy"))
        assertEquals(emptyMap<Long, Int>(), categories.observeExpenseCounts().first())
    }

    @Test fun everyWriteOfACategoryThatIsGoneStoresOther() = runTest {
        val gone = saved("Pets").also { categories.delete(it) }
        val detected = expenses.insert(payment(10_000, status = ExpenseStatus.DETECTED, counterparty = "Swiggy"))
        val other = expenses.insert(payment(12_000, counterparty = "Shop"))

        expenses.add(detected, Category.OTHER, alwaysThisCategory = true, customCategoryId = gone)
        expenses.setCategory(other, Category.OTHER, gone)
        val typed = expenses.addManual(30_000, "Vet", Category.OTHER, customCategoryId = gone)
        val read = expenses.insert(payment(9_000, counterparty = "Petsy").copy(category = Category.OTHER, customCategoryId = gone))

        for (id in listOf(detected, other, typed, read)) {
            assertNull(expenses.get(id)!!.customCategoryId)
            assertEquals(Category.OTHER, expenses.get(id)!!.category)
        }
        assertEquals(CategoryChoice(Category.FOOD), expenses.guessChoice("Swiggy"))
    }

    @Test fun aRuleThatStillNamesACategoryThatIsGoneIsNotFollowed() = runTest {
        val gone = saved("Pets").also { categories.delete(it) }
        // Written before this check existed.
        test.db.categoryRuleDao().upsert(CategoryRule(CategoryGuesser.merchantKey("Swiggy"), Category.OTHER, ExpenseScope.FAMILY, gone))

        assertEquals(CategoryChoice(Category.FOOD), expenses.guessChoice("Swiggy"))
        assertEquals(ExpenseScope.ME, expenses.guessScope("Swiggy"))
    }

    @Test fun monthTotalsRankEachOwnCategoryApartFromOther() = runTest {
        val pets = saved("Pets")
        val gym = saved("Gym", icon = "target")
        val p1 = expenses.insert(payment(30_000))
        val p2 = expenses.insert(payment(24_000))
        val g = expenses.insert(payment(99_900, counterparty = "Cult"))
        val other = expenses.insert(payment(5_000, counterparty = "Shop"))
        expenses.insert(payment(45_000, counterparty = "Swiggy"))
        listOf(p1, p2).forEach { expenses.setCategory(it, Category.OTHER, pets) }
        expenses.setCategory(g, Category.OTHER, gym)
        expenses.setCategory(other, Category.OTHER)

        val totals = expenses.observeCategoryTotals(november).first()

        assertEquals(
            listOf("Gym" to 99_900L, "Pets" to 54_000L, null to 45_000L, null to 5_000L),
            totals.map { it.custom?.name to it.totalMinor },
        )
        assertEquals(listOf(Category.OTHER, Category.OTHER, Category.FOOD, Category.OTHER), totals.map { it.category })
        assertEquals(2, totals[1].count)
        // The month's total counts them all once.
        assertEquals(203_900L, expenses.observeMonthTotal(november).first())
    }

    @Test fun anIdWhoseCategoryIsGoneCountsAsOther() = runTest {
        expenses.insert(payment(5_000).copy(category = Category.OTHER, customCategoryId = 999))
        expenses.insert(payment(1_000).copy(category = Category.OTHER))

        val totals = expenses.observeCategoryTotals(november).first()

        assertEquals(1, totals.size)
        assertNull(totals.single().custom)
        assertEquals(6_000L, totals.single().totalMinor)
        assertNull(expenses.observeMonth(november).first().first().customCategory)
    }

    @Test fun rowsCarryTheirOwnCategoryAndFollowARename() = runTest {
        val pets = saved("Pets")
        val id = expenses.insert(payment(54_000))
        expenses.setCategory(id, Category.OTHER, pets)

        assertEquals("Pets", expenses.observeMonth(november).first().single().customCategory?.name)
        categories.save(pets, "Pet care", "heart")
        assertEquals("Pet care", expenses.observeMonth(november).first().single().customCategory?.name)

        // A built-in category takes the own one off.
        expenses.setCategory(id, Category.FOOD)
        val row = expenses.observe(id).first()!!
        assertNull(row.customCategory)
        assertEquals(Category.FOOD, row.expense.category)
    }

    @Test fun doThisEveryTimeRemembersAnOwnCategory() = runTest {
        val pets = saved("Pets")
        val id = expenses.insert(payment(54_000, status = ExpenseStatus.DETECTED))

        expenses.add(id, Category.OTHER, alwaysThisCategory = true, customCategoryId = pets)

        assertEquals(CategoryChoice.custom(pets), expenses.get(id)!!.categoryChoice)
        assertEquals(CategoryChoice.custom(pets), expenses.guessChoice("SUPERTAILS"))
        // Anything that asks for the built-in category alone gets the fallback.
        assertEquals(Category.OTHER, expenses.guessCategory("Supertails"))
    }

    @Test fun aWaitingPaymentEditedIntoAnOwnCategoryKeepsItAndItsRule() = runTest {
        val gym = saved("Gym", icon = "target")
        val id = expenses.insert(payment(99_900, status = ExpenseStatus.DETECTED, counterparty = "Cult"))

        assertTrue(expenses.editWaiting(id, null, Category.OTHER, ExpenseScope.ME, null, alwaysThisCategory = true, gym))

        assertEquals(CategoryChoice.custom(gym), expenses.get(id)!!.categoryChoice)
        assertEquals(CategoryChoice.custom(gym), expenses.guessChoice("Cult"))
    }

    @Test fun aTypedExpenseTakesAnOwnCategory() = runTest {
        val pets = saved("Pets")
        val id = expenses.addManual(54_000, "Vet", Category.OTHER, customCategoryId = pets)
        assertEquals(CategoryChoice.custom(pets), expenses.get(id)!!.categoryChoice)
    }
}
