package com.expenses.app.data.repository

import com.expenses.app.data.db.AppDatabase
import com.expenses.app.data.db.ExpenseDao
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.model.ExpenseWithAccount
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

/**
 * The expense reads of one currency, any one of which a test can hold back (1.0.0 part G): the database answers each query
 * on its own, so for a moment after another currency is opened a screen has some of its reads in it and some not yet.
 * [hold] keeps one read of one currency unanswered until [release]; [answered] says which reads have answered, so a test
 * looks at the screen once every other read did, however long the database took.
 */
internal class HeldReads(private val real: ExpenseDao) : ExpenseDao by real {
    private val held = MutableStateFlow<Pair<String, String>?>(null)
    private val answers = MutableStateFlow(emptySet<Pair<String, String>>())

    /** From now on [read] does not answer for [currency] until [release]; what answered before is forgotten. */
    fun hold(read: String, currency: String) {
        held.value = read to currency
        answers.value = emptySet()
    }

    /** The read held back answers. */
    fun release() {
        held.value = null
    }

    /** Waits until each of [reads] answered for [currency] since [hold], as far as the screen's own coroutines. */
    suspend fun answered(reads: Collection<String>, currency: String) {
        answers.first { all -> reads.all { it to currency in all } }
    }

    /** [flow], a read called [read] for [currency] (lending's come from another table), held back and noted as the ones here. */
    fun <T> of(read: String, currency: String, flow: Flow<T>): Flow<T> = flow {
        held.first { it != read to currency }
        flow.collect { value ->
            emit(value)
            answers.update { it + (read to currency) }
        }
    }

    /** The expenses of [db] reading through here. */
    fun repository(db: AppDatabase, clock: Clock = TestClock): ExpenseRepository =
        ExpenseRepository(this, db.categoryRuleDao(), RoomTransactionRunner(db), clock)

    /** A list read of [open], or one of every currency, which is never held. */
    private fun <T> list(read: String, every: Boolean, open: String, flow: Flow<T>): Flow<T> = of(read, if (every) EVERY else open, flow)

    override fun observeSpent(from: Instant, to: Instant, currency: String): Flow<Long> =
        of(SPENT, currency, real.observeSpent(from, to, currency))

    override fun observeIncome(from: Instant, to: Instant, currency: String): Flow<Long> =
        of(INCOME, currency, real.observeIncome(from, to, currency))

    override fun observeIncomeTotals(from: Instant, to: Instant, currency: String): Flow<List<CategoryTotal>> =
        of(INCOME_TOTALS, currency, real.observeIncomeTotals(from, to, currency))

    override fun observeCategoryTotals(from: Instant, to: Instant, currency: String): Flow<List<CategoryTotal>> =
        of(CATEGORIES, currency, real.observeCategoryTotals(from, to, currency))

    override fun observeNotCountedTotals(from: Instant, to: Instant, currency: String): Flow<List<CategoryTotal>> =
        of(NOT_COUNTED, currency, real.observeNotCountedTotals(from, to, currency))

    override fun observeFirstAddedAt(every: Boolean, open: String, added: List<String>): Flow<Instant?> =
        list(FIRST_DAY, every, open, real.observeFirstAddedAt(every, open, added))

    override fun observeAdded(from: Instant, to: Instant, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        list(ADDED, every, open, real.observeAdded(from, to, every, open, added))

    override fun observeSetAside(from: Instant, to: Instant, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        list(SET_ASIDE, every, open, real.observeSetAside(from, to, every, open, added))

    override fun observeLatest(limit: Int, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        list(LATEST, every, open, real.observeLatest(limit, every, open, added))

    override fun observeLatestSetAside(limit: Int, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        list(LATEST_SET_ASIDE, every, open, real.observeLatestSetAside(limit, every, open, added))

    override fun observeIgnored(limit: Int, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        list(IGNORED, every, open, real.observeIgnored(limit, every, open, added))

    override fun observeDetected(every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        list(WAITING, every, open, real.observeDetected(every, open, added))

    override fun observeWaitingDebits(every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        list(WAITING, every, open, real.observeWaitingDebits(every, open, added))

    companion object {
        const val SPENT = "the month's total"
        const val INCOME = "the month's income"
        const val INCOME_TOTALS = "the month's income by category"
        const val CATEGORIES = "the categories"
        const val NOT_COUNTED = "the categories not counted"
        const val FIRST_DAY = "the first day"
        const val ADDED = "the added payments"
        const val SET_ASIDE = "the payments set aside"
        const val LATEST = "the latest added payments"
        const val LATEST_SET_ASIDE = "the latest payments set aside"
        const val IGNORED = "the ignored payments"
        const val WAITING = "the waiting payments"

        private const val EVERY = "every currency"
    }
}
