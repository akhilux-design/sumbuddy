package com.expenses.app.groups

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.repository.BuiltInNames
import com.expenses.app.data.repository.CustomCategoryRepository
import com.expenses.app.data.repository.CustomCategorySave
import com.expenses.app.groups.api.ExpenseDto
import com.expenses.app.groups.sync.SyncOutcome
import com.expenses.splits.SplitMethod
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Categories of the person's own never leave the phone (v0.3.3, handoff "Reconciled", docs/server.md): a group, the
 * family month and the server see the fallback Other; the person's row keeps its own category while the shared one
 * says Other, and takes the shared one when someone changes it.
 */
@RunWith(RobolectricTestRunner::class)
class OwnCategoriesSharingTest {
    private val env = GroupsTestEnv()
    private val categories = CustomCategoryRepository(env.db.customCategoryDao(), env.db.categoryRuleDao(), env.transactions) {
        BuiltInNames
    }

    @After fun close() = env.close()

    private suspend fun pets(): Long = (categories.save(null, "Pets", "heart") as CustomCategorySave.Saved).id

    private fun field(body: String?, name: String): String =
        Json.parseToJsonElement(body!!).jsonObject.getValue(name).jsonPrimitive.content

    private suspend fun splitPets(): Triple<Long, Long, String> {
        env.seedGroup()
        val pets = pets()
        // No payee: the group's description falls back to the category's name, which must be Other's.
        val payment = env.smsPayment(54_000, counterparty = null)
        env.expenses.setCategory(payment, Category.OTHER, pets)
        val id = env.groups.splitPayment(payment, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null), rememberRule = false, auto = false)
        return Triple(pets, payment, id)
    }

    @Test fun aSplitGoesAsOtherAndTheRowKeepsItsOwnCategory() = runTest {
        val (pets, payment, id) = splitPets()

        val body = env.outbox.entries().single().bodyJson
        assertEquals("OTHER", field(body, "category"))
        assertEquals("Other", field(body, "description"))
        assertFalse(body!!.contains("Pets"))
        assertEquals(CategoryChoice.custom(pets), env.expenses.get(payment)!!.categoryChoice)

        // The server takes it as Other: the sync keeps the person's own category on their row.
        val accepted = expenseDto(id, M_ME, 54_000, mapOf(M_ME to 27_000, M_RAHUL to 27_000), version = 6, description = "Other")
            .copy(category = "OTHER")
        env.fake.on("PUT", "/v1/groups/$G1/expenses/$id", json(201, ExpenseDto.serializer(), accepted))
        assertEquals(SyncOutcome.DONE, env.engine.push())

        val row = env.expenses.get(payment)!!
        assertEquals(CategoryChoice.custom(pets), row.categoryChoice)
        assertEquals(27_000L, row.myShareMinor)
    }

    @Test fun someoneChangingTheSharedCategoryTakesTheOwnOneOff() = runTest {
        val (_, payment, id) = splitPets()

        // Rahul made it Food meanwhile: the server's answer says Food.
        val changed = expenseDto(id, M_ME, 54_000, mapOf(M_ME to 27_000, M_RAHUL to 27_000), version = 7, description = "Other")
        env.fake.on("PUT", "/v1/groups/$G1/expenses/$id", json(201, ExpenseDto.serializer(), changed))
        assertEquals(SyncOutcome.DONE, env.engine.push())

        val row = env.expenses.get(payment)!!
        assertEquals(Category.FOOD, row.category)
        assertNull(row.customCategoryId)
    }

    @Test fun theFamilyMonthGetsOther() = runTest {
        env.seedFamily()
        val pets = pets()
        val payment = env.smsPayment(54_000, counterparty = null)

        env.expenses.add(payment, Category.OTHER, ExpenseScope.FAMILY, customCategoryId = pets)

        val body = env.outbox.entries().single().bodyJson
        assertEquals("OTHER", field(body, "category"))
        assertFalse(body!!.contains("Pets"))
        assertEquals(CategoryChoice.custom(pets), env.expenses.get(payment)!!.categoryChoice)
    }
}
