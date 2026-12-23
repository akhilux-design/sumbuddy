package com.expenses.app.data.repository

import com.expenses.app.data.category.Category
import com.expenses.app.data.db.AppDatabase
import com.expenses.app.data.db.ExpenseDao
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.parser.Direction
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The expense reads with the lists a screen joins handed out by the test, one list at a time (questions.md CL-9): the
 * database answers each query on its own, so a payment that moves between two lists is, for a moment, in the new answer
 * of one and the old answer of the other. A test calls [addedAnswers], [setAsideAnswers] and [waitingAnswers] in the
 * order it wants to check; every other read is the database's own (empty here).
 *
 * Each answer also lists one payment only that list has (Swiggy among the added, Rahul Menon among the lent, Blinkit
 * among the waiting), dated 1 November so it comes last, whose amount is [answered]: [TICK_MINOR] and the number of
 * answers so far. The other reads of a screen (the database, the settings) answer when they like, so a test waits until
 * the screen shows a row of that amount before it looks: then the screen has drawn this answer, also when the answer
 * changes nothing else.
 */
internal class SteppedLists(real: ExpenseDao) : ExpenseDao by real {
    private val added = MutableStateFlow(listOf(tick(ADDED_TICK_ID, ExpenseStatus.ADDED, "Swiggy", TICK_MINOR)))
    private val setAside = MutableStateFlow(listOf(tick(SET_ASIDE_TICK_ID, ExpenseStatus.LENT, "Rahul Menon", TICK_MINOR)))
    private val waiting = MutableStateFlow(listOf(tick(WAITING_TICK_ID, ExpenseStatus.DETECTED, "Blinkit", TICK_MINOR)))

    /** The amount only the newest answer lists; wait for a row of it. */
    var answered: Long = TICK_MINOR
        private set

    /** The ADDED reads (the month's and the newest) answer [rows], newest first, and Swiggy. */
    fun addedAnswers(vararg rows: ExpenseWithAccount) {
        added.value = rows.toList() + tick(ADDED_TICK_ID, ExpenseStatus.ADDED, "Swiggy", ++answered)
    }

    /** The set-aside reads (lent, paying back, moved: the month's and the newest) answer [rows] and Rahul Menon, lent. */
    fun setAsideAnswers(vararg rows: ExpenseWithAccount) {
        setAside.value = rows.toList() + tick(SET_ASIDE_TICK_ID, ExpenseStatus.LENT, "Rahul Menon", ++answered)
    }

    /** The read of the waiting payments answers [rows] and Blinkit. */
    fun waitingAnswers(vararg rows: ExpenseWithAccount) {
        waiting.value = rows.toList() + tick(WAITING_TICK_ID, ExpenseStatus.DETECTED, "Blinkit", ++answered)
    }

    override fun observeAdded(from: Instant, to: Instant, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        this.added

    override fun observeLatest(limit: Int, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> = this.added

    override fun observeSetAside(from: Instant, to: Instant, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> =
        setAside

    override fun observeLatestSetAside(limit: Int, every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> = setAside

    override fun observeDetected(every: Boolean, open: String, added: List<String>): Flow<List<ExpenseWithAccount>> = waiting

    /** The expenses of [db] reading the lists from here. */
    fun repository(db: AppDatabase, clock: Clock = TestClock): ExpenseRepository =
        ExpenseRepository(this, db.categoryRuleDao(), RoomTransactionRunner(db), clock)

    private fun tick(id: Long, status: ExpenseStatus, payee: String, amountMinor: Long) = listedPayment(id, status, payee, amountMinor, nov(1))

    companion object {
        /** The amount of each list's own payment before any answer; each answer adds one paisa. */
        const val TICK_MINOR = 77_700L

        /** Swiggy, which only the added list has. */
        const val ADDED_TICK_ID = 901L

        /** Rahul Menon, lent, which only the set-aside list has. */
        const val SET_ASIDE_TICK_ID = 902L

        /** Blinkit, which only the waiting list has. */
        const val WAITING_TICK_ID = 903L
    }
}

/** Payment [id] as a list read gives it: a UPI payment read from a bank SMS, with [status] at the moment of the read. */
internal fun listedPayment(
    id: Long,
    status: ExpenseStatus,
    payee: String,
    amountMinor: Long,
    at: Instant,
    movedTo: String? = null,
): ExpenseWithAccount = ExpenseWithAccount(
    expense = Expense(
        id = id, amountMinor = amountMinor, direction = Direction.DEBIT, counterparty = payee, category = Category.OTHER,
        occurredAt = at, source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsReceivedAt = at,
        movedTo = movedTo.takeIf { status == ExpenseStatus.MOVED },
    ),
    account = null,
)
