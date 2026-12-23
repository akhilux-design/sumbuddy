package com.expenses.app.data.category

import com.expenses.app.data.db.INCOME_IN
import com.expenses.app.data.repository.CustomCategorySave
import com.expenses.app.data.repository.TestDatabase
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The five income categories (1.0.0 part I, build/keep/v1.0.0/spec-I.md c1, c3): never a payment's, never spending,
 * never sent to a server, and never offered where a payment's category is chosen.
 */
@RunWith(RobolectricTestRunner::class)
class CategoryIncomeTest {
    private val test = TestDatabase()

    @After fun close() = test.close()

    @Test fun theFiveComeAfterOtherAndAreNeverAmongThePaymentCategories() {
        assertEquals(
            listOf("SALARY", "POCKET_MONEY", "GIFT", "INTEREST", "OTHER_INCOME"),
            Category.income.map { it.name },
        )
        assertEquals(Category.spending + Category.income, Category.entries.toList())
        assertTrue(Category.spending.none { it.isIncome })
        assertTrue(Category.income.all { it.isIncome })
        assertEquals(Category.OTHER, Category.spending.last())
    }

    @Test fun anIncomeIsNeverSpendingAndAGroupNeverHasOne() {
        Category.income.forEach { income ->
            assertFalse("$income", income.countsAsSpending)
            assertEquals("$income", Category.OTHER, income.forGroups)
        }
    }

    @Test fun theSqlListNamesExactlyTheFive() {
        val named = Regex("'([A-Z_]+)'").findAll(INCOME_IN).map { it.groupValues[1] }.toList()
        assertEquals(Category.income.map { it.name }, named)
    }

    /** `server/src/validate.ts` CATEGORIES: every name a payment can have, and no income name. */
    @Test fun everyPaymentCategoryIsInTheServersListAndNoIncomeIs() {
        val source = File("../server/src/validate.ts").readText()
        val list = Regex("""CATEGORIES\s*=\s*\[(.*?)]""", RegexOption.DOT_MATCHES_ALL).find(source)!!.groupValues[1]
        val server = Regex("\"([A-Z_]+)\"").findAll(list).map { it.groupValues[1] }.toSet()
        assertEquals(Category.spending.map { it.name }.toSet(), server)
        assertTrue(Category.income.none { it.name in server })
    }

    /**
     * `Category.entries` lists income too, so a new use of it may offer an income category for a payment. It stays only
     * where every stored name must be read back (c3); every chooser uses `Category.spending` or `Category.income`.
     */
    @Test fun categoryEntriesIsUsedOnlyWhereEveryStoredNameIsRead() {
        val allowed = setOf(
            "com/expenses/app/data/category/Category.kt",
            "com/expenses/app/data/category/CategoryChoice.kt",
            "com/expenses/app/groups/data/Mappers.kt",
            "com/expenses/app/ui/screens/activity/ActivityViewModel.kt",
            "com/expenses/app/ui/screens/payment/PaymentSamples.kt",
            "com/expenses/app/ui/screens/stats/StatsNav.kt",
        )
        val root = File("src/main/kotlin")
        val used = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && Regex("""\bCategory\.entries\b""").containsMatchIn(it.readText()) }
            .map { it.relativeTo(root).path.replace(File.separatorChar, '/') }
            .toSet()
        assertTrue("no source found from ${File(".").absolutePath}", used.isNotEmpty())
        assertEquals(emptySet<String>(), used - allowed)
    }

    @Test fun anOwnCategoryCanStillBeCalledGiftOrInterest() = runTest {
        assertTrue(test.customCategories.save(null, "Gift", "gift") is CustomCategorySave.Saved)
        assertTrue(test.customCategories.save(null, "Interest", "heart") is CustomCategorySave.Saved)
        // A payment category's name is still taken.
        assertTrue(test.customCategories.save(null, "Food", "heart") is CustomCategorySave.NameUsed)
    }
}
