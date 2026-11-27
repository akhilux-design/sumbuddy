package com.expenses.app.groups

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.api.ExpenseDto
import com.expenses.app.groups.data.GroupExpenseDraft
import com.expenses.app.groups.data.OutboxOp
import com.expenses.app.groups.sync.SyncOutcome
import com.expenses.splits.SplitMethod
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The categories of 0.3.3 in groups and the family month (docs/product.md "Categories", docs/server.md "Build notes,
 * categories"): a card bill payment is never shared or split, and Medical reaches the server, or, on a server not yet
 * deployed with it, goes again as Other.
 */
@RunWith(RobolectricTestRunner::class)
class NewCategoriesTest {
    private val env = GroupsTestEnv()
    private val dao = env.db.groupDao()

    @After fun close() = env.close()

    private fun expensePath(id: String) = "/v1/groups/$G1/expenses/$id"

    private fun familyPath(id: String) = "/v1/groups/$FAMILY/expenses/$id"

    private fun draft(category: Category, paidBy: String = M_RAHUL) =
        GroupExpenseDraft("Pharmacy", category, 30_000, LocalDate.of(2026, 11, 12), paidBy, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null))

    private fun categorySent(body: String?): String = Json.parseToJsonElement(body!!).jsonObject.getValue("category").jsonPrimitive.content

    @Test fun aCardBillPaymentTaggedFamilyIsNeverShared() = runTest {
        env.seedFamily()
        val id = env.smsPayment(2_430_000, counterparty = "CRED")
        env.expenses.add(id, Category.CARD_BILL, ExpenseScope.FAMILY)

        assertTrue(env.outbox.entries().isEmpty())
        assertNull(env.expenses.get(id)!!.familyExpenseId)
        assertEquals(0, env.db.expenseDao().observeShareableFamilyCount(10_000_000, nov(1), nov(30)).first())
    }

    @Test fun aSharedPaymentChangedToCardBillLeavesTheFamilyMonth() = runTest {
        env.seedFamily()
        val id = env.smsPayment(45_000)
        env.expenses.add(id, Category.FOOD, ExpenseScope.FAMILY)
        assertEquals(listOf(OutboxOp.CREATE), env.outbox.entries().map { it.op })

        env.expenses.setCategory(id, Category.CARD_BILL)

        // Never sent: the create and the delete cancel out, and the server hears nothing.
        assertEquals(SyncOutcome.DONE, env.engine.push())
        assertTrue(env.fake.requestsTo("PUT", familyPath(env.familyExpenseId(1))).isEmpty())
        assertNull(env.expenses.get(id)!!.familyExpenseId)
    }

    @Test fun aCardBillPaymentCannotBeSplit() = runTest {
        env.seedGroup()
        val payment = env.smsPayment(2_430_000, counterparty = "CRED")
        env.expenses.setCategory(payment, Category.CARD_BILL)

        val refused = runCatching {
            env.groups.splitPayment(payment, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null), rememberRule = false, auto = false)
        }.exceptionOrNull()
        assertTrue("$refused", refused is IllegalArgumentException)
        val row = env.expenses.get(payment)!!
        assertEquals(ExpenseStatus.DETECTED, row.status)
        assertNull(row.groupExpenseId)
        assertTrue(env.outbox.entries().isEmpty())
    }

    @Test fun aGroupExpenseTypedAsCardBillIsOther() = runTest {
        env.seedGroup()
        val id = env.groups.addGroupExpense(G1, draft(Category.CARD_BILL, paidBy = M_ME))

        assertEquals(Category.OTHER, dao.getExpense(id)!!.category)
        assertEquals("OTHER", categorySent(env.outbox.entries().single().bodyJson))
        // The person's own row of it counts their share, as Other.
        val own = env.db.expenseDao().findByGroupExpense(id)!!
        assertEquals(Category.OTHER, own.category)
        assertEquals(15_000L, own.myShareMinor)
    }

    @Test fun medicalGoesToTheServerAsMedical() = runTest {
        env.seedGroup()
        val id = env.groups.addGroupExpense(G1, draft(Category.MEDICAL))
        val accepted = expenseDto(id, M_RAHUL, 30_000, mapOf(M_ME to 15_000, M_RAHUL to 15_000), version = 6).copy(category = "MEDICAL")
        env.fake.on("PUT", expensePath(id), json(201, ExpenseDto.serializer(), accepted))

        assertEquals(SyncOutcome.DONE, env.engine.push())

        val sent = env.fake.requestsTo("PUT", expensePath(id))
        assertEquals(listOf("MEDICAL"), sent.map { categorySent(it.body.readUtf8()) })
        assertEquals(Category.MEDICAL, dao.getExpense(id)!!.category)
    }

    @Test fun aServerNotYetDeployedWithMedicalGetsTheSameChangeAgainAsOther() = runTest {
        env.seedGroup()
        val id = env.groups.addGroupExpense(G1, draft(Category.MEDICAL))
        val accepted = expenseDto(id, M_RAHUL, 30_000, mapOf(M_ME to 15_000, M_RAHUL to 15_000), version = 6).copy(category = "OTHER")
        env.fake.on(
            "PUT", expensePath(id),
            json(400, """{"error":{"code":"bad_request","message":"Expected one of the categories.","field":"category"}}"""),
            json(201, ExpenseDto.serializer(), accepted),
        )

        assertEquals(SyncOutcome.DONE, env.engine.push())

        val sent = env.fake.requestsTo("PUT", expensePath(id))
        assertEquals(listOf("MEDICAL", "OTHER"), sent.map { categorySent(it.body.readUtf8()) })
        // The same change: the same key (a refused request stores none on the server).
        assertEquals(sent[0].getHeader("Idempotency-Key"), sent[1].getHeader("Idempotency-Key"))
        assertTrue(env.outbox.entries().isEmpty())
        assertEquals(Category.OTHER, dao.getExpense(id)!!.category)
        assertTrue(dao.observeRejected(G1).first().isEmpty())
    }

    @Test fun anotherRefusedFieldIsNotSentAgain() = runTest {
        env.seedGroup()
        val id = env.groups.addGroupExpense(G1, draft(Category.MEDICAL))
        env.fake.on("PUT", expensePath(id), json(400, """{"error":{"code":"bad_request","message":"x","field":"description"}}"""))

        assertEquals(SyncOutcome.DONE, env.engine.push())

        assertEquals(1, env.fake.requestsTo("PUT", expensePath(id)).size)
        assertTrue(env.outbox.entries().isEmpty())
    }
}
