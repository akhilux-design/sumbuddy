package com.expenses.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CardBill
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.FamilyLink
import com.expenses.app.data.model.OutcomeCount
import com.expenses.app.data.model.OwnPayment
import com.expenses.app.data.model.ReadNotification
import com.expenses.app.data.model.ReadOutcome
import com.expenses.app.data.model.ReadSms
import com.expenses.app.data.model.ReviewItem
import com.expenses.app.data.model.SmsKey
import com.expenses.app.groups.match.SettledUp
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * The list filter of build/keep/v1.0.0/spec-G.md b1 on `expenses e`: with [every] false, a row is listed when its
 * currency is the open one ([open]), or rupees are open and its currency is not among the added ones ([added], which
 * always holds INR); with [every] true, every currency (the background readers, R1). See
 * [com.expenses.app.data.model.OpenCurrency].
 */
private const val LISTED_E = "(:every OR e.currency = :open OR (:open = 'INR' AND e.currency NOT IN (:added)))"

/** [LISTED_E] on `expenses` without an alias. */
private const val LISTED = "(:every OR currency = :open OR (:open = 'INR' AND currency NOT IN (:added)))"

/**
 * The five income categories as SQL (1.0.0 part I, build/keep/v1.0.0/spec-I.md b1). A test checks that it names
 * exactly [Category.income].
 */
internal const val INCOME_IN = "('SALARY', 'POCKET_MONEY', 'GIFT', 'INTEREST', 'OTHER_INCOME')"

/**
 * **What income is** (spec-I.md b1, the one rule) on `expenses e LEFT JOIN accounts a ON a.id = e.accountId`: money in
 * that is ADDED, in one of the five income categories, in exactly `:currency` (never the lists' [LISTED_E], which lists
 * a row of a currency not added under rupees: $500 must never count as ₹500), listed (into no account or a tracked
 * one), and neither a borrowed loan's money in nor a repayment's. Every income figure and every "is this counted?"
 * read uses this one text.
 */
private const val COUNTED_INCOME_E =
    "e.direction = 'CREDIT' AND e.status = 'ADDED' AND e.category IN " + INCOME_IN + " AND e.currency = :currency " +
        "AND (a.id IS NULL OR a.tracked = 1) " +
        "AND e.id NOT IN (SELECT creditExpenseId FROM lend_repayments WHERE creditExpenseId IS NOT NULL) " +
        "AND e.id NOT IN (SELECT expenseId FROM lend_loans WHERE expenseId IS NOT NULL)"

/** Database access for [Account]. Use [com.expenses.app.data.repository.AccountRepository] instead. */
@Dao
interface AccountDao {
    /** Inserts an account and returns its id. */
    @Insert
    suspend fun insert(account: Account): Long

    /** Replaces an account. */
    @Update
    suspend fun update(account: Account)

    /** The account with this id, or null. */
    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun get(id: Long): Account?

    /** The account matching bank, type and last digits, comparing nulls as equal. */
    @Query("SELECT * FROM accounts WHERE bank IS :bank AND type = :type AND last4 IS :last4 LIMIT 1")
    suspend fun find(bank: String?, type: AccountType, last4: String?): Account?

    /** Every account of this bank (nulls compare as equal), oldest first. */
    @Query("SELECT * FROM accounts WHERE bank IS :bank ORDER BY firstSeenAt, id")
    suspend fun findByBank(bank: String?): List<Account>

    /** The credit cards whose last digits are [last4], oldest first. */
    @Query("SELECT * FROM accounts WHERE type = 'CREDIT_CARD' AND last4 = :last4 ORDER BY firstSeenAt, id")
    suspend fun findCreditCards(last4: String): List<Account>

    /** The account with this UPI ID, or null. */
    @Query("SELECT * FROM accounts WHERE upiId = :upiId LIMIT 1")
    suspend fun findByUpiId(upiId: String): Account?

    /** Every account, oldest first. */
    @Query("SELECT * FROM accounts ORDER BY firstSeenAt, id")
    fun observeAll(): Flow<List<Account>>

    /** The account with this id, or null. */
    @Query("SELECT * FROM accounts WHERE id = :id")
    fun observe(id: Long): Flow<Account?>

    /** Switches tracking on or off. */
    @Query("UPDATE accounts SET tracked = :tracked WHERE id = :id")
    suspend fun setTracked(id: Long, tracked: Boolean)

    /** Sets the person's name for the account; null shows the bank name. */
    @Query("UPDATE accounts SET displayName = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String?)

    /** Deletes the accounts that no payment and no card bill refers to. */
    @Query(
        "DELETE FROM accounts WHERE id NOT IN (SELECT accountId FROM expenses WHERE accountId IS NOT NULL) " +
            "AND id NOT IN (SELECT accountId FROM card_bills WHERE accountId IS NOT NULL)",
    )
    suspend fun deleteUnused()

    /**
     * Deletes account [id] when no payment and no card bill refers to it and the person never renamed it, switched it
     * off or gave it a UPI ID.
     */
    @Query(
        "DELETE FROM accounts WHERE id = :id AND displayName IS NULL AND upiId IS NULL AND tracked = 1 " +
            "AND id NOT IN (SELECT accountId FROM expenses WHERE accountId IS NOT NULL) " +
            "AND id NOT IN (SELECT accountId FROM card_bills WHERE accountId IS NOT NULL)",
    )
    suspend fun deleteIfUnusedAndUntouched(id: Long)
}

/** Database access for [Expense]. Use [com.expenses.app.data.repository.ExpenseRepository] instead. */
@Dao
interface ExpenseDao {
    /** Inserts an expense and returns its id. Fails when its smsId is already stored. */
    @Insert
    suspend fun insert(expense: Expense): Long

    /** Replaces an expense. */
    @Update
    suspend fun update(expense: Expense)

    /** Deletes the expense with this id. */
    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: Long)

    /** The expense with this id, or null. */
    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun get(id: Long): Expense?

    /** The expense with this id and its account, or null. */
    @Transaction
    @Query("SELECT * FROM expenses WHERE id = :id")
    fun observe(id: Long): Flow<ExpenseWithAccount?>

    /** The expense with this id and its account, or null, read once (1.0.0: lending's checks inside a transaction). */
    @Transaction
    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getWithAccount(id: Long): ExpenseWithAccount?

    /** Sets the status of one expense. */
    @Query("UPDATE expenses SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: ExpenseStatus)

    /**
     * Marks one expense IGNORED and drops the SMS text it was read from: a payment that is not an expense keeps none.
     * 1.0.0 (S15, spec-F.md b10): nor a kept photo, whose file the repository deletes once this is stored.
     */
    @Query("UPDATE expenses SET status = 'IGNORED', originalMessage = NULL, photoFile = NULL WHERE id = :id")
    suspend fun ignore(id: Long)

    /**
     * Sets the category of one expense: a built-in [category], or the person's own [customCategoryId] with the fallback
     * [Category.OTHER].
     */
    @Query("UPDATE expenses SET category = :category, customCategoryId = :customCategoryId WHERE id = :id")
    suspend fun setCategory(id: Long, category: Category, customCategoryId: Long?)

    /**
     * True while the person's own category [id] is stored. Nothing links `customCategoryId` to it in the database, so
     * the repository checks before it writes one (a screen may still hold a category deleted meanwhile).
     */
    @Query("SELECT EXISTS(SELECT 1 FROM custom_categories WHERE id = :id)")
    suspend fun customCategoryExists(id: Long): Boolean

    /** Adds an expense: sets its status to ADDED with the person's choices. */
    @Query(
        "UPDATE expenses SET status = 'ADDED', category = :category, customCategoryId = :customCategoryId, " +
            "scope = :scope, note = :note WHERE id = :id",
    )
    suspend fun add(id: Long, category: Category, customCategoryId: Long?, scope: ExpenseScope, note: String?)

    /**
     * Edits a payment that still waits for a decision (a DETECTED debit), leaving its status alone. Returns 1 when it
     * was edited, 0 when it no longer waits.
     */
    @Query(
        "UPDATE expenses SET counterparty = :counterparty, category = :category, customCategoryId = :customCategoryId, " +
            "scope = :scope, note = :note WHERE id = :id AND status = 'DETECTED' AND direction = 'DEBIT'",
    )
    suspend fun editWaiting(
        id: Long,
        counterparty: String?,
        category: Category,
        customCategoryId: Long?,
        scope: ExpenseScope,
        note: String?,
    ): Int

    /**
     * The person's share of ADDED debits in [currency] between [from] (included) and [to] (excluded), leaving out card
     * bill payments ([Category.countsAsSpending]).
     */
    @Query(
        "SELECT COALESCE(SUM(myShareMinor), 0) FROM expenses WHERE status = 'ADDED' AND direction = 'DEBIT' " +
            "AND category != 'CARD_BILL' AND currency = :currency AND occurredAt >= :from AND occurredAt < :to",
    )
    fun observeSpent(from: Instant, to: Instant, currency: String): Flow<Long>

    /**
     * ADDED expenses, debits and credits, between [from] and [to], newest first, listed in the open currency ([LISTED_E]).
     * Credits of an account the person switched off are left out; debits they added stay, as they count in the month.
     */
    @Transaction
    @Query(
        "SELECT e.* FROM expenses e LEFT JOIN accounts a ON a.id = e.accountId " +
            "WHERE e.status = 'ADDED' AND e.occurredAt >= :from AND e.occurredAt < :to " +
            "AND (e.direction = 'DEBIT' OR a.id IS NULL OR a.tracked = 1) AND " + LISTED_E + " " +
            "ORDER BY e.occurredAt DESC, e.id DESC",
    )
    fun observeAdded(from: Instant, to: Instant, every: Boolean = true, open: String = Expense.INR, added: List<String> = listOf(Expense.INR)): Flow<List<ExpenseWithAccount>>

    /**
     * When the earliest ADDED expense listed in the open currency happened (debit or credit; [LISTED]), or null when
     * nothing was added: the first month Month view's Previous reaches (v0.3.3 Month card, State=First month).
     */
    @Query("SELECT MIN(occurredAt) FROM expenses WHERE status = 'ADDED' AND " + LISTED)
    fun observeFirstAddedAt(every: Boolean = true, open: String = Expense.INR, added: List<String> = listOf(Expense.INR)): Flow<Instant?>

    /**
     * The newest ADDED expenses listed in the open currency ([LISTED_E]), debits and credits, leaving out credits of
     * accounts the person switched off.
     */
    @Transaction
    @Query(
        "SELECT e.* FROM expenses e LEFT JOIN accounts a ON a.id = e.accountId " +
            "WHERE e.status = 'ADDED' AND (e.direction = 'DEBIT' OR a.id IS NULL OR a.tracked = 1) AND " + LISTED_E + " " +
            "ORDER BY e.occurredAt DESC, e.id DESC LIMIT :limit",
    )
    fun observeLatest(limit: Int, every: Boolean = true, open: String = Expense.INR, added: List<String> = listOf(Expense.INR)): Flow<List<ExpenseWithAccount>>

    /**
     * The payments set aside, listed and never counted (build/keep/v1.0.0/plan-1.0.md 1.4): marked as lent (LENT, 0.4.0),
     * as paying back money borrowed (GAVE_BACK, 1.0.0) or as moved to another currency (MOVED, 1.0.0), between [from]
     * and [to], newest first, with their accounts, listed in the open currency ([LISTED]). The lists that show them merge
     * these with [observeAdded].
     */
    @Transaction
    @Query(
        "SELECT * FROM expenses WHERE status IN ('LENT', 'GAVE_BACK', 'MOVED') AND occurredAt >= :from " +
            "AND occurredAt < :to AND " + LISTED + " ORDER BY occurredAt DESC, id DESC",
    )
    fun observeSetAside(from: Instant, to: Instant, every: Boolean = true, open: String = Expense.INR, added: List<String> = listOf(Expense.INR)): Flow<List<ExpenseWithAccount>>

    /** The newest [limit] payments set aside, with their accounts (see [observeSetAside]). */
    @Transaction
    @Query(
        "SELECT * FROM expenses WHERE status IN ('LENT', 'GAVE_BACK', 'MOVED') AND " + LISTED + " " +
            "ORDER BY occurredAt DESC, id DESC LIMIT :limit",
    )
    fun observeLatestSetAside(limit: Int, every: Boolean = true, open: String = Expense.INR, added: List<String> = listOf(Expense.INR)): Flow<List<ExpenseWithAccount>>

    /**
     * Marks payment [id] as moved to currency [movedTo] (1.0.0, spec-G.md b9), keeping [prior], the status it had, for
     * "Not moved".
     */
    @Query("UPDATE expenses SET status = 'MOVED', movedTo = :movedTo, statusBeforeMove = :prior WHERE id = :id")
    suspend fun setMoved(id: Long, movedTo: String, prior: ExpenseStatus)

    /**
     * "Not moved": payment [id] goes back to [back] and forgets where it was moved, only while it is MOVED. Returns 1
     * when it was put back, else 0.
     */
    @Query(
        "UPDATE expenses SET status = :back, movedTo = NULL, statusBeforeMove = NULL WHERE id = :id AND status = 'MOVED'",
    )
    suspend fun clearMoved(id: Long, back: ExpenseStatus): Int

    /**
     * Every expense of account [accountId] with [occurredAt][Expense.occurredAt] from [from] (included) to [to]
     * (excluded), oldest first: every direction and status (the card bill view, docs/card-bills.md 2.1).
     */
    @Query(
        "SELECT * FROM expenses WHERE accountId = :accountId AND occurredAt >= :from AND occurredAt < :to " +
            "ORDER BY occurredAt, id",
    )
    fun observeOnAccount(accountId: Long, from: Instant, to: Instant): Flow<List<Expense>>

    /**
     * Every Card bill payment from [from] (included) to [to] (excluded), oldest first, with its account: rupee debits in
     * the Card bill category of every status, the person's own (not a friend's mirrored expense), not made on a credit
     * card (a card's own spend never pays a card). One read from a notification is among them only once it is added
     * (1.0.0). The rules decide which bill each one pays (docs/card-bills.md 2.2, Card bill payments).
     */
    @Transaction
    @Query(
        "SELECT * FROM expenses WHERE direction = 'DEBIT' AND category = 'CARD_BILL' AND currency = 'INR' " +
            "AND source != 'GROUP' AND (notificationApp IS NULL OR status = 'ADDED') AND occurredAt >= :from AND occurredAt < :to " +
            "AND (accountId IS NULL OR accountId NOT IN (SELECT id FROM accounts WHERE type = 'CREDIT_CARD')) " +
            "ORDER BY occurredAt, id",
    )
    fun observeCardBillPayments(from: Instant, to: Instant): Flow<List<ExpenseWithAccount>>

    /** Marks the payments [ids] as paying no card bill: the person undid their match (D29). Pass at most 900 ids. */
    @Query("UPDATE expenses SET billMatchUndone = 1 WHERE id IN (:ids)")
    suspend fun undoBillMatch(ids: List<Long>)

    /**
     * The person's own ADDED payments made before payment [id], which happened at [at] (earlier, or at the same moment
     * with a lower id), that name a payee: debits only, never a friend's expense mirrored here (source GROUP). Oldest
     * first. Only what "Change the others too?" needs (v0.3.3 76 to 78), never the SMS text.
     */
    @Query(
        "SELECT id, counterparty, counterpartyVpa, category, customCategoryId, groupExpenseId FROM expenses " +
            "WHERE status = 'ADDED' AND direction = 'DEBIT' AND source != 'GROUP' " +
            "AND (counterparty IS NOT NULL OR counterpartyVpa IS NOT NULL) " +
            "AND (occurredAt < :at OR (occurredAt = :at AND id < :id)) ORDER BY occurredAt, id",
    )
    suspend fun ownPaymentsBefore(id: Long, at: Instant): List<OwnPayment>

    /** The newest IGNORED payments listed in the open currency ([LISTED]). */
    @Transaction
    @Query("SELECT * FROM expenses WHERE status = 'IGNORED' AND " + LISTED + " ORDER BY occurredAt DESC, id DESC LIMIT :limit")
    fun observeIgnored(limit: Int, every: Boolean = true, open: String = Expense.INR, added: List<String> = listOf(Expense.INR)): Flow<List<ExpenseWithAccount>>

    /**
     * Per category, the count and the person's share of ADDED debits in [currency] between [from] and [to], leaving out
     * card bill payments ([observeNotCountedTotals]). Each of the person's own categories is a total of its own, with
     * its name and icon (an id whose category is gone counts as Other).
     */
    @Query(
        "SELECT e.category AS category, COUNT(*) AS count, SUM(e.myShareMinor) AS totalMinor, c.id AS custom_id, " +
            "c.name AS custom_name, c.icon AS custom_icon FROM expenses e " +
            "LEFT JOIN custom_categories c ON c.id = e.customCategoryId " +
            "WHERE e.status = 'ADDED' AND e.direction = 'DEBIT' AND e.category != 'CARD_BILL' " +
            "AND e.currency = :currency AND e.occurredAt >= :from AND e.occurredAt < :to " +
            "GROUP BY e.category, c.id ORDER BY totalMinor DESC, e.category, c.id",
    )
    fun observeCategoryTotals(from: Instant, to: Instant, currency: String): Flow<List<CategoryTotal>>

    /**
     * Like [observeCategoryTotals] for the categories that are not spending (card bill payments): listed under "Not
     * counted in spending" on Month view (v0.3.3 31). A card bill payment is never in one of the person's own.
     */
    @Query(
        "SELECT category, COUNT(*) AS count, SUM(myShareMinor) AS totalMinor, NULL AS custom_id, NULL AS custom_name, " +
            "NULL AS custom_icon FROM expenses " +
            "WHERE status = 'ADDED' AND direction = 'DEBIT' AND category = 'CARD_BILL' AND currency = :currency " +
            "AND occurredAt >= :from AND occurredAt < :to GROUP BY category ORDER BY totalMinor DESC, category",
    )
    fun observeNotCountedTotals(from: Instant, to: Instant, currency: String): Flow<List<CategoryTotal>>

    /**
     * The income in [currency] between [from] (included) and [to] (excluded), in minor units: the sum of the money in
     * the one rule counts ([COUNTED_INCOME_E], spec-I.md b1). Its whole amount counts; money in has no share. 0 for none.
     */
    @Query(
        "SELECT COALESCE(SUM(e.amountMinor), 0) FROM expenses e LEFT JOIN accounts a ON a.id = e.accountId " +
            "WHERE " + COUNTED_INCOME_E + " AND e.occurredAt >= :from AND e.occurredAt < :to",
    )
    fun observeIncome(from: Instant, to: Instant, currency: String): Flow<Long>

    /**
     * Per income category, the count and the sum of the income [observeIncome] counts, largest first: Month view's
     * INCOME section. An income is never in one of the person's own categories.
     */
    @Query(
        "SELECT e.category AS category, COUNT(*) AS count, SUM(e.amountMinor) AS totalMinor, NULL AS custom_id, " +
            "NULL AS custom_name, NULL AS custom_icon FROM expenses e LEFT JOIN accounts a ON a.id = e.accountId " +
            "WHERE " + COUNTED_INCOME_E + " AND e.occurredAt >= :from AND e.occurredAt < :to " +
            "GROUP BY e.category ORDER BY totalMinor DESC, e.category",
    )
    fun observeIncomeTotals(from: Instant, to: Instant, currency: String): Flow<List<CategoryTotal>>

    /**
     * The incomes typed by hand (MANUAL, ADDED, an income category) of exactly [amountMinor] in [currency] that happened
     * from [from] (included) to [to] (excluded), newest first: money in read from the bank within 3 days of one is the
     * bank's copy of money already typed, so it never counts by itself (spec-I.md b3 point 6, b6).
     */
    @Query(
        "SELECT * FROM expenses WHERE source = 'MANUAL' AND direction = 'CREDIT' AND status = 'ADDED' " +
            "AND category IN " + INCOME_IN + " AND amountMinor = :amountMinor AND currency = :currency " +
            "AND occurredAt >= :from AND occurredAt < :to ORDER BY occurredAt DESC, id DESC",
    )
    suspend fun typedIncomeNear(amountMinor: Long, currency: String, from: Instant, to: Instant): List<Expense>

    /**
     * The counted incomes ([COUNTED_INCOME_E]: typed or read) of exactly [amountMinor] in [currency] that happened from
     * [from] (included) to [to] (excluded), newest first: Add income's "already in your income" line (spec-I.md b5).
     */
    @Query(
        "SELECT e.* FROM expenses e LEFT JOIN accounts a ON a.id = e.accountId " +
            "WHERE " + COUNTED_INCOME_E + " AND e.amountMinor = :amountMinor " +
            "AND e.occurredAt >= :from AND e.occurredAt < :to ORDER BY e.occurredAt DESC, e.id DESC",
    )
    suspend fun countedIncomeNear(amountMinor: Long, currency: String, from: Instant, to: Instant): List<Expense>

    /**
     * True when expense [id] is income by the one rule ([COUNTED_INCOME_E]) in [currency]: what an income's page and
     * rows ask before they show the income look (spec-I.md b1, "the same rule decides the look").
     */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM expenses e LEFT JOIN accounts a ON a.id = e.accountId " +
            "WHERE e.id = :id AND " + COUNTED_INCOME_E + ")",
    )
    fun observeIsIncome(id: Long, currency: String): Flow<Boolean>

    /**
     * Writes what counting money in as income writes (spec-I.md b4): the income [category], no category of the person's
     * own, Just me. Only on money in ([Direction.CREDIT]); a payment is never changed. Returns the rows changed.
     */
    @Query(
        "UPDATE expenses SET category = :category, customCategoryId = NULL, scope = 'ME' " +
            "WHERE id = :id AND direction = 'CREDIT'",
    )
    suspend fun setIncome(id: Long, category: Category): Int

    /** True when money in [id] is a friend paying a lent loan back: a repayment was made from it (0.4.0). */
    @Query("SELECT EXISTS(SELECT 1 FROM lend_repayments WHERE creditExpenseId = :id)")
    suspend fun isRepaymentMoneyIn(id: Long): Boolean

    /** True when money in [id] is the money in of a borrowed loan (1.0.0 part E). */
    @Query("SELECT EXISTS(SELECT 1 FROM lend_loans WHERE expenseId = :id)")
    suspend fun isLoanMoneyIn(id: Long): Boolean

    /**
     * The settle-ups paid to the person that were matched from a message and are dated from [from] to [to] (both
     * included), with who paid each, undone ones too. A settle-up keeps no link to the money in it was matched from
     * (1.0.0), so this is how the reader knows that money it is about to rewrite may be a friend paying back.
     */
    @Query(
        "SELECT m.*, s.amountMinor AS settledMinor, s.occurredOn AS settledOn FROM grp_settlements s " +
            "JOIN grp_groups g ON g.id = s.groupId JOIN grp_members m ON m.id = s.fromMemberId " +
            "WHERE s.matchedFromSms = 1 AND s.toMemberId = g.myMemberId AND s.occurredOn >= :from AND s.occurredOn <= :to",
    )
    suspend fun settleUpsFromMessages(from: LocalDate, to: LocalDate): List<SettledUp>

    /**
     * True when the person's own payment [id] was linked to a split before, still there or undone meanwhile
     * (`grp_link_priors` keeps how it was before the first link).
     */
    @Query("SELECT EXISTS(SELECT 1 FROM grp_link_priors WHERE expenseId = :id)")
    suspend fun wasSplit(id: Long): Boolean

    /**
     * Every settle-up paid to the person that is not deleted and dated from [from] to [to] (both included), with who
     * paid it, matched from a message or marked by hand by either of the two (W10 review, BW10-10).
     */
    @Query(
        "SELECT m.*, s.amountMinor AS settledMinor, s.occurredOn AS settledOn FROM grp_settlements s " +
            "JOIN grp_groups g ON g.id = s.groupId JOIN grp_members m ON m.id = s.fromMemberId " +
            "WHERE s.deleted = 0 AND s.toMemberId = g.myMemberId AND s.occurredOn >= :from AND s.occurredOn <= :to",
    )
    suspend fun settleUpsToMe(from: LocalDate, to: LocalDate): List<SettledUp>

    /**
     * Money in read by the phone of exactly [amountMinor] in rupees that happened from [from] (included) to [to]
     * (excluded), in no income category and linked to neither a borrowed loan nor a repayment, whatever its status: what
     * a recorded settle-up may already have been paid with (W10 review, BW10-10).
     */
    @Query(
        "SELECT * FROM expenses WHERE source = 'SMS' AND direction = 'CREDIT' AND currency = 'INR' " +
            "AND amountMinor = :amountMinor AND category NOT IN " + INCOME_IN + " " +
            "AND occurredAt >= :from AND occurredAt < :to " +
            "AND id NOT IN (SELECT creditExpenseId FROM lend_repayments WHERE creditExpenseId IS NOT NULL) " +
            "AND id NOT IN (SELECT expenseId FROM lend_loans WHERE expenseId IS NOT NULL)",
    )
    suspend fun plainMoneyInNear(amountMinor: Long, from: Instant, to: Instant): List<Expense>

    /** Puts back the category and scope money in had before it was counted as income (Undo, spec-I.md b4). */
    @Query(
        "UPDATE expenses SET category = :category, customCategoryId = :customCategoryId, scope = :scope " +
            "WHERE id = :id AND direction = 'CREDIT'",
    )
    suspend fun setCategoryAndScope(id: Long, category: Category, customCategoryId: Long?, scope: ExpenseScope): Int

    /** DETECTED expenses whose account is tracked (or unknown), newest first, listed in the open currency ([LISTED_E]). */
    @Transaction
    @Query(
        "SELECT e.* FROM expenses e LEFT JOIN accounts a ON a.id = e.accountId " +
            "WHERE e.status = 'DETECTED' AND (a.id IS NULL OR a.tracked = 1) AND " + LISTED_E + " " +
            "ORDER BY e.occurredAt DESC, e.id DESC",
    )
    fun observeDetected(every: Boolean = true, open: String = Expense.INR, added: List<String> = listOf(Expense.INR)): Flow<List<ExpenseWithAccount>>

    /**
     * DETECTED debits whose account is tracked (or unknown), oldest first, listed in the open currency ([LISTED_E]): the
     * Review payments stack.
     */
    @Transaction
    @Query(
        "SELECT e.* FROM expenses e LEFT JOIN accounts a ON a.id = e.accountId " +
            "WHERE e.status = 'DETECTED' AND e.direction = 'DEBIT' AND (a.id IS NULL OR a.tracked = 1) AND " + LISTED_E + " " +
            "ORDER BY e.occurredAt ASC, e.id ASC",
    )
    fun observeWaitingDebits(every: Boolean = true, open: String = Expense.INR, added: List<String> = listOf(Expense.INR)): Flow<List<ExpenseWithAccount>>

    /** Of the expenses [ids], those that are DETECTED debits. Pass at most 900 ids. */
    @Query("SELECT id FROM expenses WHERE id IN (:ids) AND status = 'DETECTED' AND direction = 'DEBIT'")
    suspend fun waitingDebitsAmong(ids: List<Long>): List<Long>

    /** Of the expenses [ids], those read from SMS that are ADDED or IGNORED. Pass at most 900 ids. */
    @Query("SELECT id FROM expenses WHERE id IN (:ids) AND source = 'SMS' AND status IN ('ADDED', 'IGNORED')")
    suspend fun decidedSmsAmong(ids: List<Long>): List<Long>

    /** Sets the status of the expenses [ids]. Pass at most 900 ids. */
    @Query("UPDATE expenses SET status = :status WHERE id IN (:ids)")
    suspend fun setStatusAll(ids: List<Long>, status: ExpenseStatus)

    /** Marks the expenses [ids] IGNORED and drops their SMS text. Pass at most 900 ids. */
    @Query("UPDATE expenses SET status = 'IGNORED', originalMessage = NULL WHERE id IN (:ids)")
    suspend fun ignoreAll(ids: List<Long>)

    /**
     * Stored payments that may be the same payment as a new SMS: same direction, amount and currency, and either the
     * same reference or an SMS received between [from] and [to].
     */
    @Query(
        "SELECT * FROM expenses WHERE direction = :direction AND amountMinor = :amountMinor AND currency = :currency " +
            "AND ((referenceId IS NOT NULL AND referenceId = :referenceId) OR (smsReceivedAt >= :from AND smsReceivedAt <= :to))",
    )
    suspend fun findPossibleCopies(
        direction: Direction,
        amountMinor: Long,
        currency: String,
        referenceId: String?,
        from: Instant,
        to: Instant,
    ): List<Expense>

    /** Deletes the payments read from SMS that arrived before [before]. */
    @Query("DELETE FROM expenses WHERE source = 'SMS' AND smsReceivedAt < :before")
    suspend fun deleteSmsBefore(before: Instant)

    /**
     * Money in read from SMS, with its SMS text, as it was stored (CREDIT and ADDED: listed, never counted) and not acted
     * on: no note, not split, not in Family or a group, not a repayment of a loan (0.4.0), not the money in of a borrowed
     * loan (1.0.0, spec-E.md b14), not in an income category (1.0.0 part I: income is never removed). Only these rows
     * can be removed by [com.expenses.app.sms.ParserRulesCleanup].
     */
    @Query(
        "SELECT * FROM expenses WHERE source = 'SMS' AND originalMessage IS NOT NULL AND smsSender IS NOT NULL " +
            "AND groupExpenseId IS NULL AND scope = 'ME' AND note IS NULL AND myShareMinor = amountMinor " +
            "AND direction = 'CREDIT' AND status = 'ADDED' AND category NOT IN " + INCOME_IN + " " +
            "AND id NOT IN (SELECT creditExpenseId FROM lend_repayments WHERE creditExpenseId IS NOT NULL) " +
            "AND id NOT IN (SELECT expenseId FROM lend_loans WHERE expenseId IS NOT NULL)",
    )
    suspend fun untouchedSmsMoneyIn(): List<Expense>

    /**
     * Money in read from SMS whose text was kept, ADDED, not in an income category yet and linked to neither a borrowed
     * loan nor a repayment: what the update pass of [com.expenses.app.sms.ParserRulesCleanup] re-reads once for salary
     * words (1.0.0 part I, spec-I.md b3, SI16). Unlike [untouchedSmsMoneyIn], a note or a scope the person set does not
     * leave a row out: the pass checks itself that the category is still the plain guess.
     */
    @Transaction
    @Query(
        "SELECT * FROM expenses WHERE source = 'SMS' AND originalMessage IS NOT NULL AND smsSender IS NOT NULL " +
            "AND groupExpenseId IS NULL AND direction = 'CREDIT' AND status = 'ADDED' " +
            "AND category NOT IN " + INCOME_IN + " " +
            "AND id NOT IN (SELECT creditExpenseId FROM lend_repayments WHERE creditExpenseId IS NOT NULL) " +
            "AND id NOT IN (SELECT expenseId FROM lend_loans WHERE expenseId IS NOT NULL)",
    )
    suspend fun keptSmsMoneyIn(): List<ExpenseWithAccount>

    /** The personal row linked to a group expense, or null. */
    @Query("SELECT * FROM expenses WHERE groupExpenseId = :groupExpenseId")
    suspend fun findByGroupExpense(groupExpenseId: String): Expense?

    /**
     * Payments that may be the person's own payment of a group or family expense restored from the server: SMS or
     * typed rupee debits of [amountMinor] between [from] and [to], waiting or added, and linked to neither a group
     * expense nor a family expense.
     */
    @Query(
        "SELECT * FROM expenses WHERE source IN ('SMS', 'MANUAL') AND direction = 'DEBIT' AND currency = 'INR' " +
            "AND status IN ('DETECTED', 'ADDED') AND groupExpenseId IS NULL AND familyExpenseId IS NULL " +
            "AND amountMinor = :amountMinor AND occurredAt >= :from AND occurredAt < :to",
    )
    suspend fun findUnlinkedPayments(amountMinor: Long, from: Instant, to: Instant): List<Expense>

    // ---- Family (version 6, docs/family.md 6.2) ----

    /** The personal row shared as family expense [familyExpenseId], or null. */
    @Query("SELECT * FROM expenses WHERE familyExpenseId = :familyExpenseId")
    suspend fun findByFamilyExpense(familyExpenseId: String): Expense?

    /** Every row tagged Family or shared as a family expense: what [com.expenses.app.groups.data.FamilyLinker] looks at. */
    @Query("SELECT * FROM expenses WHERE scope = 'FAMILY' OR familyExpenseId IS NOT NULL ORDER BY occurredAt, id")
    suspend fun familyCandidates(): List<Expense>

    /** Unlinks the rows shared as the family expenses [familyExpenseIds]. Pass at most 900 ids. */
    @Query("UPDATE expenses SET familyExpenseId = NULL WHERE familyExpenseId IN (:familyExpenseIds)")
    suspend fun unlinkFamily(familyExpenseIds: List<String>)

    /** Unlinks every row from its family expense (a different account signed in). Scopes stay as they are. */
    @Query("UPDATE expenses SET familyExpenseId = NULL WHERE familyExpenseId IS NOT NULL")
    suspend fun unlinkAllFamily()

    /** The ids of the rows read from SMS that arrived before [before] and are shared as a family expense. */
    @Query("SELECT id FROM expenses WHERE source = 'SMS' AND smsReceivedAt < :before AND familyExpenseId IS NOT NULL")
    suspend fun familyIdsOfSmsBefore(before: Instant): List<Long>

    /**
     * How many rows would be shared once a family exists and are not shared yet (docs/family.md 7.1): FAMILY, ADDED,
     * rupee debits, not a card bill payment, not split, not linked, not a mirror of group data, of 1 to [maxMinor] paise, between [from]
     * (included) and [to] (excluded). Emits again on every change.
     */
    @Query(
        "SELECT COUNT(*) FROM expenses WHERE scope = 'FAMILY' AND status = 'ADDED' AND direction = 'DEBIT' " +
            "AND category != 'CARD_BILL' " +
            "AND currency = 'INR' AND groupExpenseId IS NULL AND familyExpenseId IS NULL AND source != 'GROUP' " +
            "AND amountMinor >= 1 AND amountMinor <= :maxMinor AND occurredAt >= :from AND occurredAt < :to",
    )
    fun observeShareableFamilyCount(maxMinor: Long, from: Instant, to: Instant): Flow<Int>

    /** Every row shared as a family expense, as (row id, family expense id); emits again on every change. */
    @Query("SELECT id, familyExpenseId FROM expenses WHERE familyExpenseId IS NOT NULL")
    fun observeFamilyLinks(): Flow<List<FamilyLink>>

    /** Deletes every mirror of a group expense someone else paid (a different account signed in). */
    @Query("DELETE FROM expenses WHERE source = 'GROUP'")
    suspend fun deleteGroupMirrors()

    /** Unlinks every personal payment from its group expense. */
    @Query("UPDATE expenses SET groupExpenseId = NULL WHERE groupExpenseId IS NOT NULL")
    suspend fun unlinkAllGroupExpenses()

    // ---- 1.0.0 part F4, kept photos (S15, build/keep/v1.0.0/spec-F.md b10) ----

    /** Takes the kept photo off expense [id] (its file is the repository's to delete); how many rows changed. */
    @Query("UPDATE expenses SET photoFile = NULL WHERE id = :id AND photoFile IS NOT NULL")
    suspend fun clearPhoto(id: Long): Int

    /** The file name of every kept photo an expense names, for the daily sweep. */
    @Query("SELECT DISTINCT photoFile FROM expenses WHERE photoFile IS NOT NULL")
    suspend fun photoFiles(): List<String>

    /** Forgets kept photos [names] wherever an expense names one: their files are gone. */
    @Query("UPDATE expenses SET photoFile = NULL WHERE photoFile IN (:names)")
    suspend fun forgetPhotos(names: List<String>)
}

/** Database access for [CardBill]. Use [com.expenses.app.data.repository.CardBillRepository] instead. */
@Dao
interface CardBillDao {
    /** Inserts or replaces a bill by id and returns its id. */
    @Upsert
    suspend fun upsert(bill: CardBill): Long

    /** The bill of this card (bank and last digits, nulls equal) with this due date, or null. */
    @Query("SELECT * FROM card_bills WHERE bank IS :bank AND cardLast4 IS :cardLast4 AND dueDate = :dueDate LIMIT 1")
    suspend fun find(bank: String?, cardLast4: String?, dueDate: LocalDate): CardBill?

    /** Deletes the bills whose SMS arrived before [before]. */
    @Query("DELETE FROM card_bills WHERE receivedAt < :before")
    suspend fun deleteBefore(before: Instant)

    /** Every bill, the latest due date first. */
    @Query("SELECT * FROM card_bills ORDER BY dueDate DESC, receivedAt DESC")
    fun observeAll(): Flow<List<CardBill>>

    /** Bills due on or after [from], soonest first. */
    @Query("SELECT * FROM card_bills WHERE dueDate >= :from ORDER BY dueDate, id")
    fun observeDueFrom(from: LocalDate): Flow<List<CardBill>>

    /** Bills of one card account, the latest due date first. */
    @Query("SELECT * FROM card_bills WHERE accountId = :accountId ORDER BY dueDate DESC, receivedAt DESC")
    fun observeForAccount(accountId: Long): Flow<List<CardBill>>

    /** The bill with this id, or null. */
    @Query("SELECT * FROM card_bills WHERE id = :id")
    suspend fun get(id: Long): CardBill?

    /** The bill with this id, or null once it is gone; emits again on every change of the table. */
    @Query("SELECT * FROM card_bills WHERE id = :id")
    fun observe(id: Long): Flow<CardBill?>

    /** Every bill, the latest due date first. */
    @Query("SELECT * FROM card_bills ORDER BY dueDate DESC, receivedAt DESC")
    suspend fun all(): List<CardBill>

    /** Records when the automatic reminder of bill [id] was posted. */
    @Query("UPDATE card_bills SET remindedAt = :at WHERE id = :id")
    suspend fun setRemindedAt(id: Long, at: Instant?)

    /** Sets or clears the day the person marked bill [id] as paid (D28). */
    @Query("UPDATE card_bills SET markedPaidOn = :on WHERE id = :id")
    suspend fun setMarkedPaid(id: Long, on: LocalDate?)
}

/** Database access for [ReviewItem]. Use [com.expenses.app.data.repository.ReviewRepository] instead. */
@Dao
interface ReviewDao {
    /** Inserts an item and returns its id. */
    @Insert
    suspend fun insert(item: ReviewItem): Long

    /** The item with this id, or null. */
    @Query("SELECT * FROM review_items WHERE id = :id")
    suspend fun get(id: Long): ReviewItem?

    /** Open items, newest first. */
    @Query("SELECT * FROM review_items WHERE resolved = 0 ORDER BY receivedAt DESC, id DESC")
    fun observeOpen(): Flow<List<ReviewItem>>

    /** How many items are open. */
    @Query("SELECT COUNT(*) FROM review_items WHERE resolved = 0")
    fun observeOpenCount(): Flow<Int>

    /** Marks an item resolved and clears its SMS text. */
    @Query("UPDATE review_items SET resolved = 1, body = '' WHERE id = :id")
    suspend fun resolve(id: Long)

    /** Deletes the items whose SMS arrived before [before]. */
    @Query("DELETE FROM review_items WHERE receivedAt < :before")
    suspend fun deleteBefore(before: Instant)
}

/** Database access for [ReadSms]. Use [com.expenses.app.data.repository.ReadSmsRepository] instead. */
@Dao
interface ReadSmsDao {
    /** Records messages as read. A message already recorded keeps its first outcome. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entries: List<ReadSms>)

    /** The messages already read among those with the provider ids [ids]. Pass at most 900 ids. */
    @Query("SELECT smsId, receivedAt, sender FROM read_sms WHERE smsId IN (:ids)")
    suspend fun readAmong(ids: List<Long>): List<SmsKey>

    /** Forgets the messages that arrived before [before], so a later scan of that period reads them again. */
    @Query("DELETE FROM read_sms WHERE receivedAt < :before")
    suspend fun deleteBefore(before: Instant)

    /** How many messages were read, per outcome. */
    @Query("SELECT outcome, COUNT(*) AS count FROM read_sms GROUP BY outcome")
    fun observeCounts(): Flow<List<OutcomeCount>>

    /** Changes the recorded outcome of one message already read. */
    @Query("UPDATE read_sms SET outcome = :outcome WHERE smsId = :smsId AND receivedAt = :receivedAt AND sender = :sender")
    suspend fun setOutcome(smsId: Long, receivedAt: Instant, sender: String, outcome: ReadOutcome)
}

/** Database access for [CategoryRule]. Use [com.expenses.app.data.repository.ExpenseRepository] instead. */
@Dao
interface CategoryRuleDao {
    /** Stores or replaces the rule for a merchant. */
    @Upsert
    suspend fun upsert(rule: CategoryRule)

    /** The rule for this merchant key, or null. */
    @Query("SELECT * FROM category_rules WHERE merchantKey = :merchantKey")
    suspend fun get(merchantKey: String): CategoryRule?

    /** The keys that start with [prefix], which must hold no "%" or "_" (the marks of `IncomeRules`, 1.0.0 part I). */
    @Query("SELECT merchantKey FROM category_rules WHERE merchantKey LIKE :prefix || '%'")
    suspend fun keysStartingWith(prefix: String): List<String>

    /** Ends the rule for this merchant key, if there is one. */
    @Query("DELETE FROM category_rules WHERE merchantKey = :merchantKey")
    suspend fun delete(merchantKey: String)

    /** Ends every rule that gives the person's own category [customCategoryId]. */
    @Query("DELETE FROM category_rules WHERE customCategoryId = :customCategoryId")
    suspend fun deleteForCustom(customCategoryId: Long)
}

/**
 * Database access for the person's own categories ([CustomCategory]) and the expenses in them. Use
 * [com.expenses.app.data.repository.CustomCategoryRepository] instead.
 */
@Dao
interface CustomCategoryDao {
    /** Every category of the person's own, oldest first; emits again on every change. */
    @Query("SELECT * FROM custom_categories ORDER BY id")
    fun observeAll(): Flow<List<CustomCategory>>

    /** Every category of the person's own, oldest first. */
    @Query("SELECT * FROM custom_categories ORDER BY id")
    suspend fun all(): List<CustomCategory>

    /** The category with this id, or null. */
    @Query("SELECT * FROM custom_categories WHERE id = :id")
    suspend fun get(id: Long): CustomCategory?

    /** The category with this id, or null once it is deleted; emits again on every change. */
    @Query("SELECT * FROM custom_categories WHERE id = :id")
    fun observe(id: Long): Flow<CustomCategory?>

    /** Stores a new category and returns its id. */
    @Insert
    suspend fun insert(category: CustomCategory): Long

    /** Changes a category's name and icon. */
    @Update
    suspend fun update(category: CustomCategory)

    /** Deletes the category with this id. */
    @Query("DELETE FROM custom_categories WHERE id = :id")
    suspend fun delete(id: Long)

    /**
     * Per category of the person's own, how many expenses are in it (added or waiting; ignored payments are not
     * expenses), as (category id, count). Categories with none are left out. Emits again on every change.
     */
    @Query(
        "SELECT customCategoryId AS id, COUNT(*) AS count FROM expenses " +
            "WHERE customCategoryId IS NOT NULL AND status != 'IGNORED' GROUP BY customCategoryId",
    )
    fun observeExpenseCounts(): Flow<List<CustomCategoryCount>>

    /** How many expenses are in [id] (added or waiting), as [observeExpenseCounts] counts them. */
    @Query("SELECT COUNT(*) FROM expenses WHERE customCategoryId = :id AND status != 'IGNORED'")
    suspend fun expenseCount(id: Long): Int

    /**
     * Moves every row in [id] to its fallback (Other, which `expenses.category` already holds): the own category is
     * taken off them, ignored ones too.
     */
    @Query("UPDATE expenses SET customCategoryId = NULL WHERE customCategoryId = :id")
    suspend fun clearFromExpenses(id: Long)
}

/**
 * How many expenses one category of the person's own has ([CustomCategoryDao.observeExpenseCounts]).
 *
 * @param id the category.
 * @param count its expenses.
 */
data class CustomCategoryCount(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "count") val count: Int,
)

/**
 * Database access for [ReadNotification] (1.0.0, payment notifications; build/keep/v1.0.0/spec.md (c)): hashes and
 * outcomes of the notifications read, never text. Use [com.expenses.app.data.repository.ReadNotificationRepository]
 * instead.
 */
@Dao
interface ReadNotificationDao {
    /** Records one notification as read. Fails when the same post ([ReadNotification.postKey]) of the app is stored. */
    @Insert
    suspend fun insert(row: ReadNotification)

    /** True when post [postKey] of [packageName] was read before. */
    @Query("SELECT EXISTS(SELECT 1 FROM read_notifications WHERE packageName = :packageName AND postKey = :postKey)")
    suspend fun exists(packageName: String, postKey: String): Boolean

    /**
     * True when a notification of [packageName] in slot [slotKey] posted at exactly [postedAt] was read: that very post,
     * whatever its text was read as then (W3 deep review). Android gives every post and every update a new post time.
     */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM read_notifications WHERE packageName = :packageName AND slotKey = :slotKey " +
            "AND postedAt = :postedAt)",
    )
    suspend fun existsAt(packageName: String, slotKey: String, postedAt: Instant): Boolean

    /**
     * The latest notification of [packageName] read in slot [slotKey] with the same facts [factsKey] (nulls equal),
     * posted at [after] or later, or null: the same alert posted again (spec.md b5 step 2).
     */
    @Query(
        "SELECT * FROM read_notifications WHERE packageName = :packageName AND slotKey = :slotKey " +
            "AND factsKey IS :factsKey AND postedAt >= :after ORDER BY postedAt DESC LIMIT 1",
    )
    suspend fun repostOf(packageName: String, slotKey: String, factsKey: String?, after: Instant): ReadNotification?

    /**
     * The facts ([ReadNotification.factsKey]) of the payments the posts of [packageName] at exactly [postedAt] said: one
     * stored as a payment, or a copy that took a stored payment over from an alert that could only ask.
     */
    @Query(
        "SELECT factsKey FROM read_notifications WHERE packageName = :packageName AND postedAt = :postedAt " +
            "AND outcome IN ('PAYMENT', 'PAYMENT_UNSURE', 'DUPLICATE') AND factsKey IS NOT NULL",
    )
    suspend fun paymentFactsAt(packageName: String, postedAt: Instant): List<String>

    /** True when a post of any app from [from] to [to] said one of [facts]: a payment, or a copy of one. */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM read_notifications WHERE factsKey IN (:facts) AND postedAt BETWEEN :from AND :to " +
            "AND outcome IN ('PAYMENT', 'PAYMENT_UNSURE', 'DUPLICATE'))",
    )
    suspend fun wasSaidBetween(facts: List<String>, from: Instant, to: Instant): Boolean

    /** True when a post of [packageName] at exactly [postedAt] gave a payment that may only ask ([ReadOutcome.PAYMENT_UNSURE]). */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM read_notifications WHERE packageName = :packageName AND postedAt = :postedAt " +
            "AND outcome = 'PAYMENT_UNSURE')",
    )
    suspend fun isUnsureAt(packageName: String, postedAt: Instant): Boolean

    /** How many notifications were read, per outcome; emits again on every change. */
    @Query("SELECT outcome, COUNT(*) AS count FROM read_notifications GROUP BY outcome")
    fun observeCounts(): Flow<List<OutcomeCount>>
}
