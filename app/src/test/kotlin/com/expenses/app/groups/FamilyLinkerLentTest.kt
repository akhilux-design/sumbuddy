package com.expenses.app.groups

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.groups.api.ExpenseDto
import com.expenses.app.groups.api.ShareDto
import com.expenses.app.groups.data.OutboxOp
import com.expenses.app.groups.sync.SyncOutcome
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.PersonChoice
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A Family payment shared in the family month leaves it when it is marked as lent, and "Not lent" shares it again
 * (spec b1, g3): FamilyLinker unshares a row that is not ADDED.
 */
@RunWith(RobolectricTestRunner::class)
class FamilyLinkerLentTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)

    @After fun close() = env.close()

    private fun path(id: String) = "/v1/groups/$FAMILY/expenses/$id"

    private suspend fun row(id: Long) = env.expenses.get(id)!!

    @Test fun lendingASharedFamilyPaymentTakesItOutAndNotLentSharesItAgain() = runTest {
        env.seedFamily()
        val id = env.smsPayment(45_000)
        env.expenses.add(id, Category.FOOD, ExpenseScope.FAMILY)
        val first = env.familyExpenseId(1)
        val sent = ExpenseDto(
            id = first, groupId = FAMILY, version = 4, description = "Swiggy", category = "FOOD", amountPaise = 45_000,
            currency = "INR", occurredOn = "2026-11-10", paidByMemberId = M_FME, splitMethod = "EQUAL",
            shares = listOf(ShareDto(M_FME, 45_000, null)), createdByMemberId = M_FME, updatedByMemberId = M_FME, createdAt = 0, updatedAt = 0,
        )
        env.fake.on("PUT", path(first), json(201, ExpenseDto.serializer(), sent))
        assertEquals(SyncOutcome.DONE, env.engine.push())
        assertEquals(first, row(id).familyExpenseId)

        val loan = loans.lendPayment(id, PersonChoice.Typed("Priya"), null)!!

        assertEquals(ExpenseStatus.LENT, row(id).status)
        assertNull(row(id).familyExpenseId)
        // Who it counts for stays as it was, so "Not lent" can share it again.
        assertEquals(ExpenseScope.FAMILY, row(id).scope)
        assertTrue(env.outbox.entries().any { it.entityId == first && it.op == OutboxOp.DELETE })

        loans.deleteLoan(loan)

        val again = env.familyExpenseId(2)
        assertEquals(ExpenseStatus.ADDED, row(id).status)
        assertEquals(again, row(id).familyExpenseId)
        assertTrue(env.outbox.entries().any { it.entityId == again && it.op == OutboxOp.CREATE && it.groupId == FAMILY })
    }

    @Test fun aLentFamilyPaymentIsNeverShared() = runTest {
        env.seedFamily()
        val id = env.smsPayment(45_000)
        loans.lendPayment(id, PersonChoice.Typed("Priya"), null)
        env.expenses.update(row(id).copy(scope = ExpenseScope.FAMILY))
        assertNull(row(id).familyExpenseId)
        assertTrue(env.outbox.entries().isEmpty())
    }
}
