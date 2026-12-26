package com.expenses.app.data.repository

import com.expenses.app.data.db.ReadNotificationDao
import com.expenses.app.data.model.ReadNotification
import com.expenses.app.data.model.ReadOutcome
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Which payment notifications were already read (1.0.0, part A; build/keep/v1.0.0/spec.md b5 and (c)), so each post is
 * handled exactly once and the same alert posted again is not a second payment. Holds hashed keys and outcomes, never
 * the notification's text.
 */
class ReadNotificationRepository(private val dao: ReadNotificationDao) {
    /** True when post [postKey] of app [packageName] was read before (step 1 of spec.md b5). */
    suspend fun wasRead(packageName: String, postKey: String): Boolean = dao.exists(packageName, postKey)

    /**
     * True when the post of [packageName] in slot [slotKey] posted at [postedAt] was read before, however its text was
     * read then: the read-once check that does not hang on the parser, so a newer parser reading a post still in the
     * shade differently after an update does not make it a second payment (W3 deep review).
     */
    suspend fun wasReadAt(packageName: String, slotKey: String, postedAt: Instant): Boolean =
        dao.existsAt(packageName, slotKey, postedAt)

    /**
     * The notification of [packageName] read in slot [slotKey] with the same facts [factsKey] and posted at [after] or
     * later (step 2 of spec.md b5: the same alert again), or null.
     */
    suspend fun repostOf(packageName: String, slotKey: String, factsKey: String?, after: Instant): ReadNotification? =
        dao.repostOf(packageName, slotKey, factsKey, after)

    /**
     * The facts (`PostKeys.factsKey`) of the payments read from [packageName]'s notifications posted at [postedAt]: what
     * a payment stored from one said when it was read, so a payee the person changed since can be told (W14 review).
     */
    suspend fun paymentFactsAt(packageName: String, postedAt: Instant): List<String> = dao.paymentFactsAt(packageName, postedAt)

    /**
     * True when a notification of any listed app posted from [from] to [to] said one of [facts] (`PostKeys.factsKey`): so the
     * payer or payee a payment has now is one an app named, though the bank's SMS of it names nobody.
     */
    suspend fun wasSaidBetween(facts: List<String>, from: Instant, to: Instant): Boolean = dao.wasSaidBetween(facts, from, to)

    /**
     * True when the payment stored from [packageName]'s notification posted at [postedAt] may only ask
     * ([ReadOutcome.PAYMENT_UNSURE]): a later report of it that is sure then does what this one could not.
     */
    suspend fun isUnsureAt(packageName: String, postedAt: Instant): Boolean = dao.isUnsureAt(packageName, postedAt)

    /** Records one notification as read with its outcome (step 6). Fails when that post is already recorded. */
    suspend fun record(row: ReadNotification) = dao.insert(row)

    /** How many notifications were read, by outcome, for the settings screen's counts; outcomes never seen are left out. */
    fun observeCounts(): Flow<Map<ReadOutcome, Int>> = dao.observeCounts().map { rows -> rows.associate { it.outcome to it.count } }
}
