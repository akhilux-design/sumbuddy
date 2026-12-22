package com.expenses.app.groups

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseScope
import com.expenses.splits.SplitMethod
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A kept photo never leaves the phone (1.0.0 part F4, build/keep/v1.0.0/spec-F.md b10, F 176's "Never sent to groups or
 * Family."; S15): neither a split's body to its group nor the family month's body names the photo or its file.
 */
@RunWith(RobolectricTestRunner::class)
class KeptPhotoPrivacyTest {
    private val env = GroupsTestEnv()

    /** A made-up kept photo's name. */
    private val bill = "0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg"

    @After fun tearDown() = env.close()

    /** Every body queued for the server, each checked for the photo. */
    private suspend fun assertNoPhotoIn(bodies: List<String>) {
        assertTrue(bodies.isNotEmpty())
        for (body in bodies) {
            assertFalse(body, body.contains(bill))
            assertFalse(body, body.contains(bill.removeSuffix(".jpg")))
            assertFalse(body, body.contains("photo", ignoreCase = true))
            assertFalse(body, body.contains(".jpg"))
        }
    }

    @Test fun theGroupPayloadOfASplitRowWithAPhotoHasNoPhoto() = runTest {
        env.seedGroup()
        val id = env.expenses.addManual(61_240, "Apollo Pharmacy", Category.MEDICAL, photoFile = bill)
        val everyone = mapOf<String, Long?>(M_ME to null, M_RAHUL to null, M_PRIYA to null)

        env.groups.splitPayment(id, G1, SplitMethod.EQUAL, everyone, rememberRule = false, auto = false)

        val bodies = env.outbox.entries().filter { it.groupId == G1 }.mapNotNull { it.bodyJson }
        assertNoPhotoIn(bodies)
        // The row keeps its photo on this phone.
        assertEquals(bill, env.expenses.get(id)!!.photoFile)
        // No field of the body holds it either.
        for (body in bodies) assertFalse(Json.parseToJsonElement(body).jsonObject.keys.any { it.contains("photo", ignoreCase = true) })
    }

    @Test fun familyLinkerSharesNoPhoto() = runTest {
        env.seedFamily()

        val id = env.expenses.addManual(61_240, "Apollo Pharmacy", Category.MEDICAL, scope = ExpenseScope.FAMILY, photoFile = bill)

        val bodies = env.outbox.entries().filter { it.groupId == FAMILY }.mapNotNull { it.bodyJson }
        assertNoPhotoIn(bodies)
        assertEquals(bill, env.expenses.get(id)!!.photoFile)
    }
}
