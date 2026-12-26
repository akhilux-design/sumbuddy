package com.expenses.app.data.repository

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.app.data.category.IncomeRules
import com.expenses.app.data.category.TypedWords
import com.expenses.app.data.db.CategoryRuleDao
import com.expenses.app.data.db.ExpenseDao
import com.expenses.app.data.income.IncomeBefore
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.model.DayExpenses
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.OwnPayment
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.payee
import com.expenses.app.groups.match.CreditMatching
import com.expenses.app.lend.IncomeRefusal
import com.expenses.app.lend.LendMath
import com.expenses.parser.Banks
import com.expenses.parser.Direction
import com.expenses.parser.Duplicates
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Expenses and payments: what the person spent, what waits for a decision, and every change they make.
 *
 * Reads are [Flow]s that emit again whenever the data changes; writes are main-safe suspend functions. Months and
 * days are in the time zone of [clock].
 *
 * Month rule: a month's spending is the sum of [Expense.myShareMinor] over expenses that are ADDED, DEBIT and in
 * the open currency (rupees until part G), whose [Expense.occurredAt] falls in the month. DETECTED and IGNORED payments
 * never count. Credits (refunds, cashback, money received) are listed but never count as spending, and never reduce
 * the total. Payments of a card bill (category Card bill) are listed but never count: what the card bought is already
 * counted. Both scopes count: a FAMILY expense also counts in the payer's own month.
 *
 * Income (1.0.0 part I, spec-I.md b1): a month's income in a currency is the sum of
 * [Expense.amountMinor] over money in (CREDIT) that is ADDED, in one of the five income categories
 * ([Category.isIncome]), in exactly that currency, listed (into no account or a tracked one), whose
 * [Expense.occurredAt] falls in the month, and linked to neither a borrowed loan nor a repayment
 * ([observeMonthIncome], [observeIncomeTotals]). Income is never spending: no spending total reads a credit, and an
 * income category is only ever written on money in, Just me, by [countAsIncome], [addManual] with
 * [Direction.CREDIT], the SMS reader after its guards, and an income's own Edit and Choose category. Every other
 * write refuses one ([add], [setCategory], [setCategories], [update], [rememberCategory]), and [guessChoice] never
 * gives one. The payer rules ("Every time from …", "Don't count … by itself") are rows of the category rules under
 * [IncomeRules]' own keys, read only by [incomeRuleFor] and [incomeRuleOf].
 *
 * Currencies (1.0.0, spec-G.md b1): every per-currency list and total takes an [OpenCurrency], which
 * only ViewModels pass (rupees until part G). A list given null reads every currency: what the background readers use
 * (the "Payment detected" notifications, What we've read, onboarding's scan), so a switch never changes them. A total
 * given none counts rupees, as before 1.0.0. A row in a currency not added is listed under rupees and never counted.
 *
 * Categories of the person's own: every write checks, in its own transaction, that the one it is given still exists
 * ([live]); one deleted meanwhile (a screen still held it in a draft) is written as its fallback, Other, "Do this
 * every time" with it ends the payee's rule ([rememberCategory]), and a rule that still names one is not followed
 * ([ruleFor]). Nothing in the database links the two.
 *
 * Sharing (docs/family.md 7.4): every write that can change whether a payment is shared in the family month, or what
 * is shared of it, tells [personalChanges] inside its own transaction ([PersonalChangeListener.onChanged]), and
 * [delete] and [deleteSmsBefore] tell it before rows go ([PersonalChangeListener.onDeleting]).
 *
 * Set aside (plan-1.0.md 1.4): a payment marked as lent (0.4.0) has the status [ExpenseStatus.LENT],
 * one marked as paying back money borrowed (1.0.0) [ExpenseStatus.GAVE_BACK], and a rupee payment moved to another
 * currency (1.0.0) [ExpenseStatus.MOVED]. Every total and list above asks for ADDED (or DETECTED, or IGNORED), so none
 * of them is in any and none ever counts; the lists that show them read [observeSetAsideMonth] and
 * [observeLatestSetAside]. [markLent], [unmarkLent], [markGaveBack] and [unmarkGaveBack] are called by
 * [com.expenses.app.lend.LendRepository] inside its transaction; [markMoved] and [unmarkMoved] by part G's screens.
 *
 * Kept photos (1.0.0 part F4, spec-F.md b9, b10): a photo kept with a typed expense
 * ([Expense.photoFile]) goes with the row. [delete], [ignore] (Delete expense on Expense detail) and [removePhoto]
 * ("Remove photo") take the name off the row first and delete the file only once that is stored, so no row is ever left
 * naming a file that is gone; a file left behind (the app stopped in between) is the daily sweep's ([keptPhotoNames],
 * [forgetPhotos]). Called inside a caller's own transaction, the file goes when this call's part returns, before the
 * caller's commit; a caller that then rolls back leaves a row naming a file that is gone, which Expense detail does not
 * show and the sweep clears. A caller with a transaction of its own that deletes rows uses [deleteLeavingPhoto] and
 * deletes the files after its commit (deleting a currency, 1.0.0 CL-5). A photo is never sent anywhere: nothing here
 * tells [personalChanges] about one.
 *
 * @param personalChanges the listener, read on each write (the app's is made after this repository).
 * @param afterDeleting runs inside the transaction of [delete] and [deleteSmsBefore], after the rows are gone: the app
 * clears the ids loans and repayments keep of them ([com.expenses.app.lend.LendDao.clearMissingPayments]).
 * @param deleteKeptPhoto deletes the kept photo of that file name (`PhotoFiles.deleteKept`), once its row no longer
 * names it.
 */
class ExpenseRepository(
    private val expenses: ExpenseDao,
    private val rules: CategoryRuleDao,
    private val transactions: TransactionRunner,
    private val clock: Clock,
    private val personalChanges: () -> PersonalChangeListener = { PersonalChangeListener.None },
    private val afterDeleting: suspend () -> Unit = {},
    private val deleteKeptPhoto: suspend (String) -> Unit = {},
) {
    /** What the person spent in [month] in the open [currency], in its minor units (see the month rule above). */
    fun observeMonthTotal(month: YearMonth, currency: OpenCurrency = OpenCurrency.Rupees): Flow<Long> {
        val (from, to) = bounds(month)
        return expenses.observeSpent(from, to, currency.code)
    }

    /** Every ADDED expense of [month] listed in [currency] (null: every currency), debits and credits, newest first. */
    fun observeMonth(month: YearMonth, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>> {
        val (from, to) = bounds(month)
        return listed(currency) { every, open, added -> expenses.observeAdded(from, to, every, open, added) }
    }

    /**
     * Every ADDED expense from [from] to [to], both days included (days in the time zone of the clock), debits and
     * credits, newest first: what Statistics counts with the month rule (v0.3.3 item 9). A month read here gives the
     * same rows as [observeMonth].
     */
    fun observeAddedBetween(
        from: LocalDate,
        to: LocalDate,
        currency: OpenCurrency? = null,
    ): Flow<List<ExpenseWithAccount>> {
        val (start, end) = bounds(from, to)
        return listed(currency) { every, open, added -> expenses.observeAdded(start, end, every, open, added) }
    }

    /**
     * The day (in the time zone of the clock) of the earliest ADDED expense listed in [currency] (null: every
     * currency), or null when nothing was added: the first day Statistics' Choose dates offers, with the tracking start.
     */
    fun observeFirstAddedDay(currency: OpenCurrency? = null): Flow<LocalDate?> =
        listed(currency) { every, open, added -> expenses.observeFirstAddedAt(every, open, added) }
            .map { first -> first?.atZone(clock.zone)?.toLocalDate() }

    /**
     * The month (in the time zone of the clock) of the earliest ADDED expense listed in [currency] (null: every
     * currency), or null when nothing was added: with the tracking start, the first month Month view goes back to.
     */
    fun observeFirstAddedMonth(currency: OpenCurrency? = null): Flow<YearMonth?> =
        listed(currency) { every, open, added -> expenses.observeFirstAddedAt(every, open, added) }
            .map { first -> first?.let { YearMonth.from(it.atZone(clock.zone)) } }

    /**
     * The ADDED expenses of [month] listed in [currency] grouped by day, newest day first; days with no expense are
     * left out. A day's spending counts the open currency only (rupees with none given).
     */
    fun observeByDay(month: YearMonth, currency: OpenCurrency? = null): Flow<List<DayExpenses>> =
        observeMonth(month, currency).map { list ->
            val counted = currency?.code ?: Expense.INR
            list.groupBy { it.expense.occurredAt.atZone(clock.zone).toLocalDate() }
                .map { (date, items) -> DayExpenses(date, items, items.sumOf { spentShare(it.expense, counted) }) }
        }

    /**
     * The counted spending of [month] in the open [currency] per category, largest first. Categories with nothing spent
     * are left out, and so are card bill payments ([observeNotCountedTotals]).
     */
    fun observeCategoryTotals(month: YearMonth, currency: OpenCurrency = OpenCurrency.Rupees): Flow<List<CategoryTotal>> {
        val (from, to) = bounds(month)
        return expenses.observeCategoryTotals(from, to, currency.code)
    }

    /**
     * The ADDED debits of [month] in the open [currency] in categories that are not spending (Card bill,
     * [Category.countsAsSpending]), per category, largest first: Month view lists them under "Not counted in spending".
     */
    fun observeNotCountedTotals(month: YearMonth, currency: OpenCurrency = OpenCurrency.Rupees): Flow<List<CategoryTotal>> {
        val (from, to) = bounds(month)
        return expenses.observeNotCountedTotals(from, to, currency.code)
    }

    /**
     * The income of [month] in the open [currency], in its minor units (the income rule above; spec-I.md b1): Home's
     * card, Month view's card, Activity's tile and Expense added's tile. 0 for none; never the lists' filter, so a
     * dollar income is never rupee income.
     */
    fun observeMonthIncome(month: YearMonth, currency: OpenCurrency = OpenCurrency.Rupees): Flow<Long> {
        val (from, to) = bounds(month)
        return expenses.observeIncome(from, to, currency.code)
    }

    /**
     * The income of [month] in the open [currency] per income category, largest first, each with how many payments it
     * has: Month view's INCOME section. Categories with no income are left out.
     */
    fun observeIncomeTotals(month: YearMonth, currency: OpenCurrency = OpenCurrency.Rupees): Flow<List<CategoryTotal>> {
        val (from, to) = bounds(month)
        return expenses.observeIncomeTotals(from, to, currency.code)
    }

    /**
     * Whether expense [id] is income by the one rule, in its own [currency] (spec-I.md b1, "the same rule decides the
     * look"): what a page asks before it shows the income look. A caller that lists one currency passes that one, so an
     * income in another currency does not look like income there.
     */
    fun observeIsIncome(id: Long, currency: String): Flow<Boolean> = expenses.observeIsIncome(id, currency)

    /** The newest [limit] ADDED expenses listed in [currency] (null: every currency), debits and credits. */
    fun observeLatest(limit: Int, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>> =
        listed(currency) { every, open, added -> expenses.observeLatest(limit, every, open, added) }

    /**
     * Every expense of account [accountId] that happened from [from] (included) to [to] (excluded), oldest first, of
     * every direction and status: the card payments and card credits of a card bill (docs/card-bills.md 2.1).
     */
    fun observeOnAccount(accountId: Long, from: Instant, to: Instant): Flow<List<Expense>> =
        expenses.observeOnAccount(accountId, from, to)

    /**
     * Every Card bill payment that happened from [from] (included) to [to] (excluded), oldest first, with its account:
     * rupee debits in the Card bill category, of every status, not made on a credit card, and of those read from a
     * notification only the added ones (docs/card-bills.md 2.2, Card bill payments).
     */
    fun observeCardBillPayments(from: Instant, to: Instant): Flow<List<ExpenseWithAccount>> =
        expenses.observeCardBillPayments(from, to)

    /**
     * The person said the payments [ids] did not pay the bill they were matched to ("Undo" on Home's "Bill marked as
     * paid", D29): from now on they pay no bill, and the bill is open again unless something else paid it.
     */
    suspend fun undoBillMatch(ids: Collection<Long>) = transactions.run {
        ids.distinct().chunked(MAX_IDS_PER_QUERY).forEach { expenses.undoBillMatch(it) }
    }

    /** The newest [limit] payments the person ignored, listed in [currency] (null: every currency). */
    fun observeIgnored(limit: Int, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>> =
        listed(currency) { every, open, added -> expenses.observeIgnored(limit, every, open, added) }

    /**
     * Payments read from SMS that wait for Add, Split or Ignore, newest first, listed in [currency] (null: every
     * currency, as the "Payment detected" notifications read them). Payments from an account the person switched off
     * are left out (and come back if it is switched on again).
     */
    fun observeDetected(currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>> =
        listed(currency) { every, open, added -> expenses.observeDetected(every, open, added) }

    /**
     * The Review payments stack: debits read from SMS that wait for a decision, oldest first, listed in [currency]
     * (null: every currency). Like [observeDetected], payments of an account the person switched off are left out;
     * money in is never in it.
     */
    fun observeWaiting(currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>> =
        listed(currency) { every, open, added -> expenses.observeWaitingDebits(every, open, added) }

    /**
     * Adds the waiting payments [ids] to the person's expenses in one transaction, each with the category it has now
     * (the suggested one, or the one the person chose on the card). Ids that are no longer waiting debits (added or
     * ignored elsewhere meanwhile, deleted, or money in) are left alone.
     *
     * @return the ids that were added; pass them to [backToWaiting] to undo.
     */
    suspend fun addWaiting(ids: Collection<Long>): List<Long> = transactions.run {
        val waiting = ids.distinct().chunked(MAX_IDS_PER_QUERY).flatMap { expenses.waitingDebitsAmong(it) }
        waiting.chunked(MAX_IDS_PER_QUERY).forEach { expenses.setStatusAll(it, ExpenseStatus.ADDED) }
        changed(waiting)
        waiting
    }

    /**
     * Ignores the waiting payments [ids] in one transaction, dropping their SMS text as [ignore] does. Ids that are
     * no longer waiting debits are left alone.
     *
     * @return the ids that were ignored; pass them to [backToWaiting] to undo.
     */
    suspend fun ignoreWaiting(ids: Collection<Long>): List<Long> = transactions.run {
        val waiting = ids.distinct().chunked(MAX_IDS_PER_QUERY).flatMap { expenses.waitingDebitsAmong(it) }
        waiting.chunked(MAX_IDS_PER_QUERY).forEach { expenses.ignoreAll(it) }
        changed(waiting)
        waiting
    }

    /**
     * Undo on Review payments: the payments [ids] read from SMS that were added or ignored are DETECTED again, with
     * the category they had. Their notification does not come back. An ignored payment comes back without its SMS
     * text: it was dropped when it was ignored and is not kept anywhere for an undo.
     *
     * @return the ids that are waiting again.
     */
    suspend fun backToWaiting(ids: Collection<Long>): List<Long> = transactions.run {
        val decided = ids.distinct().chunked(MAX_IDS_PER_QUERY).flatMap { expenses.decidedSmsAmong(it) }
        decided.chunked(MAX_IDS_PER_QUERY).forEach { expenses.setStatusAll(it, ExpenseStatus.DETECTED) }
        changed(decided)
        decided
    }

    /** One expense with its account; emits null once it is deleted or when the id is unknown. */
    fun observe(id: Long): Flow<ExpenseWithAccount?> = expenses.observe(id)

    /** One expense, or null. */
    suspend fun get(id: Long): Expense? = expenses.get(id)

    /** One expense and its account, or null, read once. */
    suspend fun getWithAccount(id: Long): ExpenseWithAccount? = expenses.getWithAccount(id)

    /**
     * The personal row linked to group expense [groupExpenseId] (the person's own payment, or the mirror of their
     * share when someone else paid), or null when the person has no row for it (they neither paid nor have a share).
     * The Group page opens Expense detail of this row.
     */
    suspend fun findByGroupExpense(groupExpenseId: String): Expense? = expenses.findByGroupExpense(groupExpenseId)

    /**
     * Stores a new expense as given and returns its id. Used by the SMS reader for detected payments. Throws
     * [android.database.sqlite.SQLiteConstraintException] when an expense from the same SMS is already stored.
     */
    suspend fun insert(expense: Expense): Long =
        if (expense.customCategoryId == null) expenses.insert(expense) else transactions.run { expenses.insert(live(expense)) }

    /**
     * Adds a detected payment to the person's expenses with their choices from Add to expenses. When
     * [alwaysThisCategory] is true and the payment names a payee (a name, or else its UPI ID, as the screen shows it),
     * later payments to that payee get [category] and wait with [scope] pre-selected ("Swiggy is always Food · Family",
     * docs/family.md 8.5).
     *
     * A payment in another currency than rupees is added Just me whatever [scope] says, and so is its rule (1.0.0, W9
     * review BW9-2; spec-G.md decision 7, R12): Family is rupees only, as [addManual] and the SMS reader already keep it.
     * An income category (1.0.0 part I) is written only on money in, Just me, and is Other on a payment.
     *
     * @param customCategoryId the person's own category, with [category] its fallback Other; null for a built-in one.
     */
    suspend fun add(
        id: Long,
        category: Category,
        scope: ExpenseScope = ExpenseScope.ME,
        note: String? = null,
        alwaysThisCategory: Boolean = false,
        customCategoryId: Long? = null,
    ) {
        val asked = CategoryChoice(category, customCategoryId)
        transactions.run {
            val row = expenses.get(id)
            // 1.0.0 part I: an income category only on money in, Just me ("Count it again" on a deleted income).
            val choice = live(asked).onlyOn(row?.direction)
            val counted = if (choice.category.isIncome) ExpenseScope.ME else row?.let { scopeIn(it.currency, scope) } ?: scope
            expenses.add(id, choice.category, choice.customId, counted, note?.takeIf { it.isNotBlank() })
            if (alwaysThisCategory) {
                row?.payee?.let { rememberCategory(it, asked, counted) }
            }
            changed(listOf(id))
        }
    }

    /**
     * Marks a payment as not an expense. The row is kept, so the same SMS is not offered again, but its SMS text is
     * dropped: only expenses keep their original message. Delete expense on Expense detail does this too, so a photo
     * kept with it is deleted from the phone once the row no longer names it (1.0.0, spec-F.md b10).
     */
    suspend fun ignore(id: Long) {
        val photo = transactions.run {
            val photo = expenses.get(id)?.photoFile
            expenses.ignore(id)
            changed(listOf(id))
            photo
        }
        photo?.let { deleteKeptPhoto(it) }
    }

    /** Takes back Add (the Undo on Expense added): the payment is DETECTED again and waits for a decision. */
    suspend fun undoAdd(id: Long) = transactions.run {
        expenses.setStatus(id, ExpenseStatus.DETECTED)
        changed(listOf(id))
    }

    /**
     * Edit details on Review payments: changes a payment that still waits without deciding it. It stays DETECTED, and
     * its amount, date and account stay as the SMS gave them. With [alwaysThisCategory] and a payee, later payments to
     * that merchant get [category] and wait with [scope], as "Do this every time" on Add to expenses does. The rule is
     * kept for the payee the payment shows after the edit: its name, else its UPI ID.
     *
     * @param payee the payee typed, or null to keep the one the payment has. A blank one clears the name, so the
     * payment shows its UPI ID again, as on Add to expenses. An untouched payee known only by its UPI ID stays so: it
     * is not turned into a name.
     * @param note the note, or null or blank for none.
     * @param customCategoryId the person's own category, with [category] its fallback Other; null for a built-in one.
     * @return true when the payment was edited; false when it no longer waits (added, ignored or deleted elsewhere).
     */
    suspend fun editWaiting(
        id: Long,
        payee: String?,
        category: Category,
        scope: ExpenseScope,
        note: String?,
        alwaysThisCategory: Boolean,
        customCategoryId: Long? = null,
    ): Boolean = transactions.run {
        val asked = CategoryChoice(category, customCategoryId)
        val choice = live(asked)
        val row = expenses.get(id)
        val counterparty = if (payee == null) row?.counterparty else payee.trim().ifEmpty { null }
        // Family is rupees only (W9 review, BW9-2): a payment in another currency waits Just me, and so is its rule.
        val counted = row?.let { scopeIn(it.currency, scope) } ?: scope
        val edited = row != null &&
            expenses.editWaiting(id, counterparty, choice.category, choice.customId, counted, note?.trim()?.ifEmpty { null }) > 0
        if (edited) {
            val shownPayee = counterparty ?: row?.counterpartyVpa
            if (alwaysThisCategory && shownPayee != null) rememberCategory(shownPayee, asked, counted)
            markEdited(row)
            changed(listOf(id))
        }
        edited
    }

    /**
     * Changes the category of one expense: a built-in [category], or the person's own [customCategoryId] with the
     * fallback Other in [category].
     *
     * Income (1.0.0 part I, spec-I.md b4, c2): the choice is checked against the row. An income keeps to the income
     * categories (Choose category on an income; "Not income" is the way out, [notIncome]), and nothing else takes one:
     * not a payment, and not plain money in ("Count as income" is the one door, [countAsIncome]). A choice that fails
     * changes nothing.
     */
    suspend fun setCategory(id: Long, category: Category, customCategoryId: Long? = null) {
        val asked = CategoryChoice(category, customCategoryId)
        transactions.run {
            val choice = live(asked)
            val row = expenses.get(id)
            if (!mayTake(row, choice)) return@run
            expenses.setCategory(id, choice.category, choice.customId)
            markEdited(row)
            changed(listOf(id))
        }
    }

    /**
     * Puts each expense of [changes] in its category, in one transaction: "Move all" on Expense detail and its Undo
     * (v0.3.3 77). One of the person's own categories deleted meanwhile is written as its fallback, Other. The group
     * expense of a split is not changed here: `CategoryWriter.storeAll` changes it first.
     */
    suspend fun setCategories(changes: Map<Long, CategoryChoice>) {
        if (changes.isEmpty()) return
        transactions.run {
            changes.forEach { (id, asked) ->
                val choice = live(asked)
                // 1.0.0 part I: as [setCategory], never an income category by this door and never off an income.
                if (mayTake(expenses.get(id), choice)) expenses.setCategory(id, choice.category, choice.customId)
            }
            changed(changes.keys)
        }
    }

    /**
     * The person's own added payments to the payee of [expense] made before it, oldest first, for "Change the others
     * too?" on Expense detail (v0.3.3 76 to 78): debits whose payee, as the app shows it (the name, else the UPI ID),
     * is the same after [CategoryGuesser.merchantKey], whatever category they are in now. A friend's expense mirrored
     * here, payments that wait or were ignored, and money in are left out. Empty when [expense] names no payee.
     */
    suspend fun olderToSamePayee(expense: Expense): List<OwnPayment> {
        val key = expense.payee?.let(CategoryGuesser::merchantKey)?.takeIf { it.isNotEmpty() } ?: return emptyList()
        return expenses.ownPaymentsBefore(expense.id, expense.occurredAt)
            .filter { other -> other.payee?.let(CategoryGuesser::merchantKey) == key }
    }

    /**
     * Replaces an expense with an edited copy (same id). One in another currency than rupees is kept Just me (1.0.0, W9
     * review BW9-2): Family is rupees only. An income category (1.0.0 part I) is kept only on money in, Just me and
     * without a category of the person's own; on a payment it is written as Other.
     */
    suspend fun update(expense: Expense) = transactions.run {
        expenses.update(live(incomeChecked(expense).let { it.copy(scope = scopeIn(it.currency, it.scope)) }))
        changed(listOf(expense.id))
    }

    /**
     * [update] with what the person saved in Edit. When they change "From" on money in read by the phone, the payer as it
     * was read is kept beside it, once and in the lower-case form the payer rules have ([IncomeRules.readPayerKey]; W10
     * review, BW10-7): the bank and the payment apps go on sending that name, so a payer rule made on the page needs it,
     * and the text of a notification, or of a message whose payment was deleted, is not there to read again.
     */
    suspend fun updateEdited(expense: Expense) = transactions.run {
        val before = expenses.get(expense.id)
        if (before != null && before.direction == Direction.CREDIT && before.source == ExpenseSource.SMS) {
            val read = IncomeRules.readPayerKey(before.id, before.counterparty)
            if (read != null && read != IncomeRules.readPayerKey(before.id, expense.counterparty) && keptPayers(before.id).isEmpty()) {
                rules.upsert(CategoryRule(read, Category.OTHER))
            }
        }
        update(expense)
        markEdited(before)
    }

    /** Remembers [wasEdited] for [row] while a later report of it could still do something: it waits, or it is money in. */
    private suspend fun markEdited(row: Expense?) {
        if (row == null || row.source != ExpenseSource.SMS) return
        if (row.direction == Direction.CREDIT || row.status == ExpenseStatus.DETECTED) rules.upsert(CategoryRule(IncomeRules.editedKey(row.id), Category.OTHER))
    }

    /** Whether the person edited payment [id] or chose its category, also when what they saved is what the app guesses now. */
    suspend fun wasEdited(id: Long): Boolean = rules.get(IncomeRules.editedKey(id)) != null

    /**
     * Deletes an expense. A Family payment shared in the family month leaves it (docs/family.md 7.3). A loan made from
     * it stays without its payment, and so does a repayment made from it (spec b11). A photo kept with it is deleted
     * from the phone after the row is (1.0.0, spec-F.md b10: Undo on Expense added, a currency deleted).
     */
    suspend fun delete(id: Long) {
        deleteLeavingPhoto(id)?.let { deleteKeptPhoto(it) }
    }

    /**
     * [delete] without deleting the kept photo's file: the row goes as [delete] takes it, and the name of the photo it
     * kept comes back (null for none) for the caller to delete once its own transaction is stored. For a caller that
     * runs this inside a transaction of its own ([CurrencyRepository.delete], 1.0.0 W7 review CL-5): a file deleted
     * here would go before that transaction commits, and with [delete] the caller's own after-commit delete was a second
     * one.
     */
    suspend fun deleteLeavingPhoto(id: Long): String? = transactions.run {
        val row = expenses.get(id)
        row?.let { personalChanges().onDeleting(listOf(it)) }
        expenses.delete(id)
        afterDeleting()
        row?.photoFile
    }

    /**
     * "Remove photo" (1.0.0, spec-F.md b10, F 178): takes the kept photo off expense [id], then deletes its file. The
     * rest of the expense stays as it is, and nothing is sent: a photo was never part of what groups or Family get.
     * False, and nothing changes, when the expense is gone or keeps no photo.
     */
    suspend fun removePhoto(id: Long): Boolean {
        val photo = transactions.run {
            expenses.get(id)?.photoFile?.takeIf { expenses.clearPhoto(id) > 0 }
        } ?: return false
        deleteKeptPhoto(photo)
        return true
    }

    /** The file names of the photos kept with expenses, for the daily sweep (spec-F.md b10). */
    suspend fun keptPhotoNames(): Set<String> = expenses.photoFiles().toSet()

    /** Forgets the kept photos [names] wherever an expense names one: the sweep found their files gone (b10). */
    suspend fun forgetPhotos(names: Set<String>) {
        if (names.isEmpty()) return
        transactions.run { names.chunked(MAX_IDS_PER_QUERY).forEach { expenses.forgetPhotos(it) } }
    }

    /**
     * Stores what the person typed in, ADDED straight away, with source MANUAL, and returns its id: an expense (a debit,
     * the default), or with [direction] [Direction.CREDIT] an income (1.0.0 part I, spec-I.md b5).
     *
     * @param amountMinor the amount in minor units of [currency], more than 0.
     * @param counterparty what it was for or who was paid, or null.
     * @param category its category.
     * @param occurredAt when it happened; now when not given.
     * @param paidWith how it was paid.
     * @param note the person's note, or null.
     * @param scope who it counts for. Outside rupees it is always Just me (1.0.0, spec-G.md b1 and R12): Family is
     * rupees only.
     * @param customCategoryId the person's own category, with [category] its fallback Other; null for a built-in one.
     * @param currency 1.0.0 (part G): the currency chosen on Add expense, an ISO 4217 code; rupees when not given.
     * @param photoFile 1.0.0 (part F): the file name of the photo kept with it in `filesDir/expense-photos/`, or null.
     * @param direction 1.0.0 (part I): [Direction.CREDIT] for an income typed by hand, which must have an income
     * [category] and is stored Just me, with no category of the person's own and no photo, whatever was given. A debit
     * must not have an income category. Either mistake throws [IllegalArgumentException] and stores nothing.
     */
    suspend fun addManual(
        amountMinor: Long,
        counterparty: String?,
        category: Category,
        occurredAt: Instant = clock.instant(),
        paidWith: PaidWith = PaidWith.CASH,
        note: String? = null,
        scope: ExpenseScope = ExpenseScope.ME,
        customCategoryId: Long? = null,
        currency: String = Expense.INR,
        photoFile: String? = null,
        direction: Direction = Direction.DEBIT,
    ): Long {
        val income = direction == Direction.CREDIT
        val asked = CategoryChoice(category, customCategoryId.takeUnless { income })
        require(amountMinor > 0) { "amountMinor must be more than 0" }
        require(category.isIncome == income) { "an income category goes with money in, and only with it" }
        return transactions.run {
            val choice = live(asked)
            val id = expenses.insert(
                Expense(
                    amountMinor = amountMinor,
                    direction = direction,
                    counterparty = counterparty?.trim()?.takeIf { it.isNotEmpty() },
                    category = choice.category,
                    customCategoryId = choice.customId,
                    occurredAt = occurredAt,
                    source = ExpenseSource.MANUAL,
                    status = ExpenseStatus.ADDED,
                    paidWith = paidWith,
                    note = note?.takeIf { it.isNotBlank() },
                    scope = if (currency == Expense.INR && !income) scope else ExpenseScope.ME,
                    currency = currency,
                    photoFile = photoFile.takeUnless { income },
                ),
            )
            changed(listOf(id))
            id
        }
    }

    /**
     * The id of the row typed by hand for [amountMinor] in [currency] at exactly [at] (to the millisecond, as rows are
     * stored), or null: whether Add expense's save, which Android stopped the app in the middle of, was written (1.0.0 part
     * J, spec-J.md R34a).
     */
    suspend fun typedAt(at: Instant, amountMinor: Long, currency: String): Long? {
        val day = at.atZone(clock.zone).toLocalDate()
        return observeAddedBetween(day, day).first().map { it.expense }
            .firstOrNull {
                it.source == ExpenseSource.MANUAL && it.amountMinor == amountMinor && it.currency == currency &&
                    it.occurredAt.toEpochMilli() == at.toEpochMilli()
            }?.id
    }

    // ---- 1.0.0 part I: income (spec-I.md b3, b4, b10) ----

    /**
     * The payer rule for money in from [name] with the UPI ID [vpa] (spec-I.md c1): an income category ("Every time
     * from …"), [Category.OTHER] ("never count or ask by itself"), or null for none. The name's rule first, then the
     * UPI ID's. The only reader of the payer rules ([IncomeRules]).
     */
    suspend fun incomeRuleFor(name: String?, vpa: String? = null): Category? = IncomeRules.incomeRuleFor(rules, name, vpa)

    /**
     * The payer rule that holds for the stored money in [row]: [incomeRuleFor] with every name its payer is known by
     * ([payerKeys]), so a row whose "From" the person changed still finds the rule of the payer it was read from.
     *
     * @param readPayer the payer its kept SMS names, read again (`MoneyInHints.payer`), or null.
     */
    suspend fun incomeRuleOf(row: Expense, readPayer: String? = null): Category? =
        payerKeys(row, readPayer).firstNotNullOfOrNull { rules.get(it) }?.category

    /**
     * The keys the payer rules of money in [row] are kept under (W10 review, BW10-7): the payer as the bank sends it (from
     * its kept SMS, [readPayer], and as it was when the person changed it, [updateEdited]), then as the page shows it,
     * then the UPI ID. The name read comes first: it is the one later money comes under.
     */
    private suspend fun payerKeys(row: Expense, readPayer: String?): List<String> =
        (IncomeRules.incomeKeys(readPayer, null) + keptPayers(row.id) + IncomeRules.incomeKeys(row.counterparty, row.counterpartyVpa))
            .distinct()

    /** The payer rule's key of the payer money in [id] was read from, when the person changed it since; else none. */
    private suspend fun keptPayers(id: Long): List<String> {
        val prefix = IncomeRules.readPayerPrefix(id)
        return rules.keysStartingWith(prefix).map { IncomeRules.PREFIX + it.removePrefix(prefix) }
    }

    /**
     * The newest income typed by hand of exactly [amountMinor] in [currency] dated within 3 days of [at] (the days
     * before and after, in the time zone of the clock), or null: money in read from the bank beside one is the bank's
     * copy of money already typed, so it is not counted by itself and not asked about (spec-I.md b3 point 6).
     */
    suspend fun typedIncomeNear(amountMinor: Long, currency: String, at: Instant): Expense? {
        val (from, to) = near(at.atZone(clock.zone).toLocalDate())
        return expenses.typedIncomeNear(amountMinor, currency, from, to).firstOrNull()
    }

    /**
     * The newest counted income (typed or read) of exactly [amountMinor] in [currency] within 3 days of [day], or
     * null: Add income's "already in your income" line (spec-I.md b5). It never blocks.
     */
    suspend fun countedIncomeNear(amountMinor: Long, currency: String, day: LocalDate): Expense? {
        val (from, to) = near(day)
        return expenses.countedIncomeNear(amountMinor, currency, from, to).firstOrNull()
    }

    /**
     * Whether a Salary (typed or read) of exactly [amountMinor] in [currency] is counted within 3 days of [at]: money in
     * that counts by its salary words only is then another report of it, and stays plain money in (W10 review, BW10-11).
     */
    suspend fun hasSalaryNear(amountMinor: Long, currency: String, at: Instant): Boolean {
        val (from, to) = near(at.atZone(clock.zone).toLocalDate())
        return expenses.countedIncomeNear(amountMinor, currency, from, to).any { it.category == Category.SALARY }
    }

    /**
     * Whether rupee money in of [amountMinor] from [payer] (UPI ID [vpa]), which happened at [at], is a friend's
     * settle-up that is recorded already ([CreditMatching.isSettledAlready], with the settle-ups and the other money in
     * within a day of it; W10 review, BW10-10).
     *
     * @param except the stored row that is this very money in, when it is being read again; null for a new one.
     */
    suspend fun settledAlready(amountMinor: Long, payer: String?, vpa: String?, at: Instant, except: Long? = null): Boolean {
        val day = at.atZone(clock.zone).toLocalDate()
        val settled = expenses.settleUpsToMe(day.minusDays(1), day.plusDays(1))
        if (settled.isEmpty()) return false
        val (from, to) = bounds(day.minusDays(1), day.plusDays(1))
        val earlier = expenses.plainMoneyInNear(amountMinor, from, to).filter { it.id != except }
        return CreditMatching.isSettledAlready(amountMinor, payer, vpa, settled, earlier)
    }

    /**
     * Whether money in [id] was taken out of income ("Not income", a settle-up; [IncomeRules.takenOutKey]): no later report of it,
     * the bank's SMS or an app's alert, counts it or puts it before Home's question.
     */
    suspend fun wasTakenOut(id: Long): Boolean = rules.get(IncomeRules.takenOutKey(id)) != null

    /**
     * "No, something else" on Money received (W14 review, BW14a-13): money in [id] is no friend paying back a group
     * balance. Kept for every row the phone read: another report of the same money, when it comes, would settle the balance
     * by itself ([IncomeRules.notPaidBackKey]).
     */
    suspend fun answerNotPaidBack(id: Long) = transactions.run {
        val row = expenses.get(id)
        if (row != null && row.direction == Direction.CREDIT && row.source == ExpenseSource.SMS) {
            rules.upsert(CategoryRule(IncomeRules.notPaidBackKey(id), Category.OTHER))
        }
    }

    /** Whether the person said money in [id] is no friend paying back ([answerNotPaidBack]). */
    suspend fun saidNotPaidBack(id: Long): Boolean = rules.get(IncomeRules.notPaidBackKey(id)) != null

    /** Whether money in [id] is used by a loan already: borrowed with it, or a friend paid a loan back with it. */
    suspend fun isMoneyInOfALoan(id: Long): Boolean = expenses.isRepaymentMoneyIn(id) || expenses.isLoanMoneyIn(id)

    /** Whether payment [id] was split before, by a rule or by hand, even when that split was undone: no rule splits it again. */
    suspend fun wasSplit(id: Long): Boolean = expenses.wasSplit(id)

    /** The key of [wasTakenOut] for [row], in a list; none for a row typed by hand, which is no report's. */
    private fun takenOutKeys(row: Expense): List<String> =
        if (row.source == ExpenseSource.SMS) listOf(IncomeRules.takenOutKey(row.id)) else emptyList()

    /**
     * Why money in [id] cannot be counted as income now ([LendMath.whyNotIncome]), or null when "Count as income" is
     * offered. [added] is the currencies the person added (rupees always count as added).
     */
    suspend fun incomeRefusal(id: Long, added: Set<String> = setOf(Expense.INR)): IncomeRefusal? =
        transactions.run { incomeRefusalNow(id, added) }

    private suspend fun incomeRefusalNow(id: Long, added: Set<String>): IncomeRefusal? {
        val row = expenses.getWithAccount(id)
        return LendMath.whyNotIncome(
            credit = row?.expense,
            accountType = row?.account?.type,
            isRepayment = row != null && expenses.isRepaymentMoneyIn(id),
            isBorrowed = row != null && expenses.isLoanMoneyIn(id),
            added = added,
        )
    }

    /**
     * Whether Home's question about money in [id] still stands: it can still be counted ([incomeRefusal] null), it is
     * still listed (its account not switched off), its payer still has no payer rule either way, and within 3 days of it no
     * income of its amount was typed and no salary of its amount counted (a bank app's alert is asked about, and the
     * bank's SMS of the same salary may come too late to be read as one payment). One that fails is dropped from the list.
     */
    suspend fun incomeAskStands(id: Long, added: Set<String> = setOf(Expense.INR)): Boolean = transactions.run {
        val row = expenses.getWithAccount(id)
        row != null && incomeRefusalNow(id, added) == null && row.account?.tracked != false &&
            incomeRuleOf(row.expense) == null &&
            typedIncomeNear(row.expense.amountMinor, row.expense.currency, row.expense.occurredAt) == null &&
            !hasSalaryNear(row.expense.amountMinor, row.expense.currency, row.expense.occurredAt)
    }

    /**
     * Whether money in [credit] may be what a friend's settle-up was matched from: one read from a message and dated
     * within a day of it, with the same friend or of its amount ([CreditMatching.mayHaveSettled]). The settle-up keeps no
     * link to the money in, so the SMS reader asks this before it lets the bank's SMS settle, count, or ask about, a row
     * it already stored from another report; [countAsIncome] by a tap does not.
     */
    suspend fun mayHaveSettledUp(credit: Expense): Boolean {
        val day = (credit.smsReceivedAt ?: credit.occurredAt).atZone(clock.zone).toLocalDate()
        val settled = expenses.settleUpsFromMessages(day.minusDays(1), day.plusDays(1))
        return CreditMatching.mayHaveSettled(credit.amountMinor, credit.counterparty, credit.counterpartyVpa, settled)
    }

    /**
     * "Count as income" (spec-I.md b4), in one transaction with its check: money in [id] gets the income [category],
     * Just me and no category of the person's own; with [everyTime] the payer rule is written under every name the payer
     * is known by and the UPI ID ([payerKeys]), replacing a rule that was there (a "never by itself" too). Nothing is
     * written, and null comes back, when it cannot be counted now ([incomeRefusal]: linked, deleted or gone meanwhile, a
     * refund, a currency not [added], income already).
     *
     * @param readPayer the payer its kept SMS names, read again (`MoneyInHints.payer`), or null.
     * @return what was there before, for Undo ([undoIncome]); null when nothing was written.
     */
    suspend fun countAsIncome(
        id: Long,
        category: Category,
        everyTime: Boolean,
        added: Set<String> = setOf(Expense.INR),
        readPayer: String? = null,
    ): IncomeBefore? {
        require(category.isIncome) { "not an income category" }
        return transactions.run {
            val row = expenses.get(id)
            if (row == null || incomeRefusalNow(id, added) != null) return@run null
            val keys = if (everyTime) payerKeys(row, readPayer) else emptyList()
            // Counted again: it is not taken out of income any more, unless Undo takes this back.
            val mark = takenOutKeys(row).filter { rules.get(it) != null }
            val before = IncomeBefore(id, row.category, row.customCategoryId, row.scope, rulesNow(keys + mark))
            mark.forEach { rules.delete(it) }
            expenses.setIncome(id, category)
            keys.forEach { rules.upsert(CategoryRule(it, category)) }
            changed(listOf(id))
            before
        }
    }

    /**
     * "Not income" on an income's page (spec-I.md b4), in one transaction: money in [id] goes back to its plain guess
     * (the payee's category rule or the guess, never an income category) and stays Just me; with [dontCountByItself]
     * the payer rule becomes [Category.OTHER] under every name the payer is known by and the UPI ID ([payerKeys]), so
     * later money from that payer is neither counted nor asked about by itself. It is
     * marked as taken out, so no other report of it ever counts it again ([wasTakenOut]). Null, and nothing written, when [id] is not
     * money in in an income category any more.
     *
     * @param readPayer the payer its kept SMS names, read again (`MoneyInHints.payer`), or null.
     * @return what was there before, for Undo ([undoIncome]).
     */
    suspend fun notIncome(id: Long, dontCountByItself: Boolean, readPayer: String? = null): IncomeBefore? = transactions.run {
        val row = expenses.get(id)
        if (row == null || row.direction != Direction.CREDIT || !row.category.isIncome) return@run null
        val keys = takenOutKeys(row) + if (dontCountByItself) payerKeys(row, readPayer) else emptyList()
        val before = IncomeBefore(id, row.category, row.customCategoryId, row.scope, rulesNow(keys))
        clearIncomeNow(row)
        keys.forEach { rules.upsert(CategoryRule(it, Category.OTHER)) }
        changed(listOf(id))
        before
    }

    /**
     * "Not income" on Home's question (spec-I.md b3): the payer of money in [id] gets the payer rule [Category.OTHER]
     * under every name it is known by and its UPI ID ([payerKeys]), so it is not asked about and not counted by itself
     * again. The money in itself is not touched (it was never counted), only marked as [notIncome] marks it: the bank's
     * SMS of it may print another name for the payer. Null when [id] is gone or names no payer.
     *
     * @return the rules that were there before, for Undo ([undoIncome]).
     */
    suspend fun answerNotIncome(id: Long): IncomeBefore? = transactions.run {
        val row = expenses.get(id) ?: return@run null
        val keys = payerKeys(row, readPayer = null).ifEmpty { return@run null } + takenOutKeys(row)
        val before = IncomeBefore(id, category = null, customCategoryId = null, scope = null, rules = rulesNow(keys))
        keys.forEach { rules.upsert(CategoryRule(it, Category.OTHER)) }
        before
    }

    /**
     * Undo of [countAsIncome], [notIncome] or [answerNotIncome], in one transaction: the money in gets back the category
     * and scope it had ([IncomeBefore.category]; one of the person's own that is gone meanwhile is Other), and each
     * payer rule the action wrote goes back to what it was: removed when there was none, the older rule when there was
     * one. A rule the action did not write is never touched. A row that is gone or no longer money in is left alone.
     */
    suspend fun undoIncome(before: IncomeBefore) = transactions.run {
        val category = before.category
        val row = expenses.get(before.expenseId)
        if (category != null && row != null && row.direction == Direction.CREDIT) {
            val choice = live(CategoryChoice(category, before.customCategoryId))
            val scope = if (choice.category.isIncome) ExpenseScope.ME else scopeIn(row.currency, before.scope ?: row.scope)
            expenses.setCategoryAndScope(before.expenseId, choice.category, choice.customId, scope)
            changed(listOf(before.expenseId))
        }
        before.rules.forEach { (key, was) ->
            // Only the income rules' own keys are ever written or removed here, whatever the token says.
            if (!key.startsWith(IncomeRules.PREFIX)) return@forEach
            if (was == null) rules.delete(key) else rules.upsert(CategoryRule(key, was))
        }
    }

    /** Undo of [countAsIncome] for money in [id], as spec-I.md (c) names it: [undoIncome]. */
    suspend fun undoCountAsIncome(id: Long, before: IncomeBefore) {
        if (before.expenseId == id) undoIncome(before)
    }

    /**
     * Takes money in [id] out of income for good when something else claims it: a settle-up it settled (spec-I.md b10).
     * It goes back to its plain guess and is marked as taken out, as after "Not income" ([notIncome]), and no payer rule
     * changes. Nothing happens to a row that is not money in in an income category.
     *
     * @return true when it was income and is not any more.
     */
    suspend fun clearIncome(id: Long): Boolean = transactions.run {
        val row = expenses.get(id)
        if (row == null || row.direction != Direction.CREDIT || !row.category.isIncome) return@run false
        clearIncomeNow(row)
        takenOutKeys(row).forEach { rules.upsert(CategoryRule(it, Category.OTHER)) }
        changed(listOf(id))
        true
    }

    /** Writes [row]'s plain guess on it (never an income category), Just me. Inside the caller's transaction. */
    private suspend fun clearIncomeNow(row: Expense) {
        val plain = guessChoice(row.counterparty, row.counterpartyVpa)
        expenses.setCategoryAndScope(row.id, plain.category, plain.customId, ExpenseScope.ME)
    }

    /** The payer rules (and marks) stored under [keys] now, by key: its category, or null for none. */
    private suspend fun rulesNow(keys: List<String>): Map<String, Category?> = keys.associateWith { rules.get(it)?.category }

    /** From the start of the third day before [day] to the end of the third day after it, in the clock's time zone. */
    private fun near(day: LocalDate): Pair<Instant, Instant> = bounds(day.minusDays(INCOME_NEAR_DAYS), day.plusDays(INCOME_NEAR_DAYS))

    /**
     * Whether the stored [row] may take [choice] through [setCategory] (1.0.0 part I): an income keeps to the income
     * categories, and nothing else takes one.
     */
    private fun mayTake(row: Expense?, choice: CategoryChoice): Boolean {
        val isIncome = row != null && row.direction == Direction.CREDIT && row.category.isIncome
        return choice.category.isIncome == isIncome
    }

    /** [this] choice as it may be written on a row of [direction]: an income category only on money in, else Other. */
    private fun CategoryChoice.onlyOn(direction: Direction?): CategoryChoice =
        if (category.isIncome && direction != Direction.CREDIT) CategoryChoice(Category.OTHER) else this

    /** [expense] with an income category kept only on money in, Just me, without a category of the person's own. */
    private fun incomeChecked(expense: Expense): Expense = when {
        !expense.category.isIncome -> expense
        expense.direction != Direction.CREDIT -> expense.copy(category = Category.OTHER)
        else -> expense.copy(scope = ExpenseScope.ME, customCategoryId = null)
    }

    /**
     * Stored payments that may be the same payment as a newly read SMS: same direction, amount and currency, and
     * either the same [referenceId] or an SMS received within [window] of [receivedAt]. The SMS reader decides with
     * the same rules as [Duplicates.keepBankCopies] which one to keep.
     */
    suspend fun findPossibleCopies(
        direction: Direction,
        amountMinor: Long,
        currency: String,
        receivedAt: Instant,
        referenceId: String?,
        window: Duration = Duration.ofMillis(Duplicates.DEFAULT_WINDOW_MILLIS),
    ): List<Expense> = expenses.findPossibleCopies(
        direction = direction,
        amountMinor = amountMinor,
        currency = currency,
        referenceId = referenceId,
        from = receivedAt.minus(window),
        to = receivedAt.plus(window),
    )

    /**
     * Deletes the payments read from SMS that arrived before [before], whatever the person decided about them. Those
     * shared in the family month leave it (docs/family.md 7.3). Loans and repayments made from them stay, without
     * their payment (spec b11).
     */
    suspend fun deleteSmsBefore(before: Instant) = transactions.run {
        val shared = expenses.familyIdsOfSmsBefore(before).mapNotNull { expenses.get(it) }
        if (shared.isNotEmpty()) personalChanges().onDeleting(shared)
        expenses.deleteSmsBefore(before)
        afterDeleting()
    }

    /**
     * Marks payment [id] as lent (spec b3), inside the caller's transaction or its own: when [LendMath.canLend] allows
     * it, its status becomes LENT and nothing else of it changes (category, scope, note, payee and SMS text stay). A
     * Family payment shared in the family month leaves it.
     *
     * @return the status it had before, for "Not lent"; null when it cannot be lent (gone, split, a card bill
     * payment, money in, already lent, another currency), and then nothing is written.
     */
    suspend fun markLent(id: Long, added: Set<String> = setOf(Expense.INR)): ExpenseStatus? = transactions.run {
        val row = expenses.get(id)
        if (row == null || !LendMath.canLend(row, added)) {
            null
        } else {
            expenses.setStatus(id, ExpenseStatus.LENT)
            changed(listOf(id))
            row.status
        }
    }

    /**
     * "Not lent" (spec b4): payment [id] goes back to [prior] (DETECTED, ADDED or IGNORED), only while it is still
     * LENT. An added Family payment is shared in the family month again.
     *
     * @return true when it was put back.
     */
    suspend fun unmarkLent(id: Long, prior: ExpenseStatus): Boolean = transactions.run {
        val back = if (prior in SET_ASIDE) ExpenseStatus.DETECTED else prior
        if (expenses.get(id)?.status != ExpenseStatus.LENT) {
            false
        } else {
            expenses.setStatus(id, back)
            changed(listOf(id))
            true
        }
    }

    /**
     * "Paying back" (1.0.0, spec-E.md b8 step 5), inside the caller's transaction or its own: when
     * [LendMath.whyNotPayBack] allows it (the caller has checked that a borrowed loan is open), payment [id] becomes
     * GAVE_BACK and nothing else of it changes (category, scope, note, payee and SMS text stay). A Family payment shared
     * in the family month leaves it.
     *
     * @param added the currencies the person added (part G; rupees until then).
     * @return the status it had before, for "Not a repayment"; null when it cannot pay back (gone, split, a card bill
     * payment, money in, lent, moved, already paying back, not in [added]), and then nothing is written.
     */
    suspend fun markGaveBack(id: Long, added: Set<String> = setOf(Expense.INR)): ExpenseStatus? = transactions.run {
        val row = expenses.get(id)
        if (row == null || LendMath.whyNotPayBack(row, openBorrowedInCurrency = true, added = added) != null) {
            null
        } else {
            expenses.setStatus(id, ExpenseStatus.GAVE_BACK)
            changed(listOf(id))
            row.status
        }
    }

    /**
     * "Not a repayment" on a paying-back payment (1.0.0, spec-E.md b9): payment [id] goes back to [prior] (DETECTED,
     * ADDED or IGNORED), only while it is still GAVE_BACK. An added Family payment is shared in the family month again.
     *
     * @return true when it was put back.
     */
    suspend fun unmarkGaveBack(id: Long, prior: ExpenseStatus): Boolean = transactions.run {
        val back = if (prior in SET_ASIDE) ExpenseStatus.DETECTED else prior
        if (expenses.get(id)?.status != ExpenseStatus.GAVE_BACK) {
            false
        } else {
            expenses.setStatus(id, back)
            changed(listOf(id))
            true
        }
    }

    /**
     * "Moved to US dollars" (1.0.0, spec-G.md b9): when [canMove] allows it, rupee payment [id] becomes MOVED to
     * currency [to], keeping the status it had; nothing else of it changes. Never counted anywhere. A Family payment
     * shared in the family month leaves it.
     *
     * @return the status it had before; null when it cannot be moved (or [to] is rupees), and then nothing is written.
     */
    suspend fun markMoved(id: Long, to: String): ExpenseStatus? = transactions.run {
        val row = expenses.get(id)
        if (row == null || !canMove(row) || to == Expense.INR || to.isBlank()) {
            null
        } else {
            expenses.setMoved(id, to, row.status)
            changed(listOf(id))
            row.status
        }
    }

    /**
     * "Not moved" (1.0.0, spec-G.md b9): payment [id] goes back to the status it had before it was moved (DETECTED when
     * none is kept) and forgets the currency, only while it is MOVED. An added Family payment is shared again.
     *
     * @return true when it was put back.
     */
    suspend fun unmarkMoved(id: Long): Boolean = transactions.run {
        val row = expenses.get(id)
        if (row?.status != ExpenseStatus.MOVED) {
            false
        } else {
            val back = row.statusBeforeMove?.takeIf { it !in SET_ASIDE } ?: ExpenseStatus.DETECTED
            val put = expenses.clearMoved(id, back) > 0
            if (put) changed(listOf(id))
            put
        }
    }

    /**
     * The payments of [month] set aside (lent, paying back or moved; plan-1.0.md 1.4), listed in [currency] (null:
     * every currency), newest first, with their accounts: Month view's day lists and its "Not counted in spending"
     * lines (A 18). Never counted in any total.
     */
    fun observeSetAsideMonth(month: YearMonth, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>> {
        val (from, to) = bounds(month)
        return listed(currency) { every, open, added -> expenses.observeSetAside(from, to, every, open, added) }
    }

    /**
     * The newest [limit] payments set aside (lent, paying back or moved), listed in [currency] (null: every currency),
     * with their accounts: Home's Latest and Activity (A 16, A 17).
     */
    fun observeLatestSetAside(limit: Int, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>> =
        listed(currency) { every, open, added -> expenses.observeLatestSetAside(limit, every, open, added) }

    /**
     * The built-in category for a payment to [counterparty] (UPI address [vpa]): the person's "always this category"
     * choice for that merchant when there is one ([ruleFor]; Other for one of their own), otherwise
     * [CategoryGuesser]'s guess. [guessChoice] gives their own category too.
     */
    suspend fun guessCategory(counterparty: String?, vpa: String? = null): Category = guessChoice(counterparty, vpa).category

    /**
     * The category for a payment to [counterparty] (UPI address [vpa]): the person's "always this category" choice
     * for that merchant when there is one ([ruleFor]), one of their own included, otherwise [CategoryGuesser]'s guess.
     *
     * Never an income category, for a payment or for money in (1.0.0 part I, spec-I.md c3): it never reads a payer
     * rule ([IncomeRules]' keys hold ":", which no merchant key does), [rememberCategory] keeps none under a plain key,
     * and [ruleFor] does not follow one that names an income category. Only [incomeRuleFor] reads the payer rules, after
     * the reader's guards.
     */
    suspend fun guessChoice(counterparty: String?, vpa: String? = null): CategoryChoice =
        ruleFor(counterparty, vpa)?.let { CategoryChoice(it.category, it.customCategoryId) }
            ?: CategoryChoice(CategoryGuesser.guess(counterparty, vpa))

    /** Like [guessChoice], for [text] the person typed in Add expense: everyday words count too ([TypedWords]). */
    suspend fun guessTyped(text: String): CategoryChoice =
        ruleFor(text, vpa = null)?.let { CategoryChoice(it.category, it.customCategoryId) } ?: CategoryChoice(TypedWords.guess(text))

    /**
     * Remembers that payments to [counterparty] always get [category] and, when [scope] is given, wait with that scope
     * pre-selected ("Do this every time", docs/family.md 8.5). With no [scope], a scope the rule already had stays.
     * [counterparty] is the payee as the app shows it: a name, or a UPI ID when the SMS gave no name.
     */
    suspend fun rememberCategory(counterparty: String, category: Category, scope: ExpenseScope? = null) =
        rememberCategory(counterparty, CategoryChoice(category), scope)

    /**
     * Like the other [rememberCategory], for a [choice] that may be one of the person's own categories. One deleted
     * meanwhile ends the payee's rule instead, as if it had been kept just before and ended with the category: the
     * payee is guessed again. An income category is refused: nothing is kept (1.0.0 part I).
     */
    suspend fun rememberCategory(counterparty: String, choice: CategoryChoice, scope: ExpenseScope? = null) {
        val key = CategoryGuesser.merchantKey(counterparty)
        // 1.0.0 part I: an income category is never kept under a payee's plain key (the payer rules have their own).
        if (key.isEmpty() || choice.category.isIncome) return
        transactions.run {
            if (live(choice) != choice) {
                rules.delete(key)
            } else {
                rules.upsert(CategoryRule(key, choice.category, scope ?: rules.get(key)?.scope, choice.customId))
            }
        }
    }

    /**
     * Who a new payment to [counterparty] (UPI address [vpa]) counts for while it waits: the scope of the person's "Do
     * this every time" rule for that merchant ([ruleFor]), else [ExpenseScope.ME] (docs/family.md 8.5). It is only
     * pre-selected: a payment is never added without a tap.
     */
    suspend fun guessScope(counterparty: String?, vpa: String? = null): ExpenseScope =
        ruleFor(counterparty, vpa)?.scope ?: ExpenseScope.ME

    /** Who a payment in [currency] counts for when [scope] is asked: Family only in rupees (spec-G.md decision 7, R12). */
    private fun scopeIn(currency: String, scope: ExpenseScope): ExpenseScope =
        if (currency == Expense.INR) scope else ExpenseScope.ME

    /**
     * The person's "Do this every time" rule for a payment to [counterparty] at UPI address [vpa]: the rule kept for
     * the name, else the one kept for the UPI ID (made on a payment the SMS named only by its UPI ID), else null. A
     * rule naming one of the person's own categories that is gone has ended, as deleting the category ends its rules.
     */
    private suspend fun ruleFor(counterparty: String?, vpa: String?): CategoryRule? =
        listOf(counterparty, vpa).firstNotNullOfOrNull { payee ->
            payee?.let(CategoryGuesser::merchantKey)?.takeIf { it.isNotEmpty() }?.let { rules.get(it) }
                ?.takeIf { rule -> rule.customCategoryId?.let { expenses.customCategoryExists(it) } != false }
                // 1.0.0 part I: a plain key never gives an income category (none is ever kept under one).
                ?.takeUnless { rule -> rule.category.isIncome }
        }

    /**
     * [choice] as it may be written now: one of the person's own categories deleted meanwhile is its fallback, Other.
     * Called inside the write's transaction, so a delete cannot come between the check and the write.
     */
    private suspend fun live(choice: CategoryChoice): CategoryChoice {
        val id = choice.customId ?: return choice
        return if (expenses.customCategoryExists(id)) choice else CategoryChoice(Category.OTHER)
    }

    /** [expense] as it may be written now: an own category deleted meanwhile is taken off, leaving its fallback. */
    private suspend fun live(expense: Expense): Expense {
        val id = expense.customCategoryId ?: return expense
        return if (expenses.customCategoryExists(id)) expense else expense.copy(customCategoryId = null)
    }

    /** Tells the listener that rows [ids] changed (inside the caller's transaction). */
    private suspend fun changed(ids: Collection<Long>) {
        if (ids.isNotEmpty()) personalChanges().onChanged(ids)
    }

    private fun spentShare(expense: Expense, currency: String): Long =
        if (expense.status == ExpenseStatus.ADDED && expense.direction == Direction.DEBIT && expense.currency == currency &&
            expense.category.countsAsSpending
        ) {
            expense.myShareMinor
        } else {
            0
        }

    /** Reads a per-currency list with [currency]'s filter, or every currency for null ([OpenCurrency]). */
    private fun <T> listed(currency: OpenCurrency?, read: (every: Boolean, open: String, added: List<String>) -> T): T {
        val open = currency ?: OpenCurrency.Rupees
        return read(currency == null, open.code, open.added.sorted())
    }

    private fun bounds(month: YearMonth): Pair<Instant, Instant> = bounds(month.atDay(1), month.atEndOfMonth())

    /** From the start of [from] to the start of the day after [to], in the time zone of the clock: one rule for months and ranges. */
    private fun bounds(from: LocalDate, to: LocalDate): Pair<Instant, Instant> {
        val zone = clock.zone
        return from.atStartOfDay(zone).toInstant() to to.plusDays(1).atStartOfDay(zone).toInstant()
    }

    /** Constants and the rules of moving a payment to another currency. */
    companion object {
        /** SQLite allows 999 bound values per statement; ids are passed in chunks below that. */
        private const val MAX_IDS_PER_QUERY = 900

        /** How many days before and after a day "within 3 days" reaches (spec-I.md b3 point 6, b5). */
        private const val INCOME_NEAR_DAYS = 3L

        /** The statuses of payments set aside: listed, never counted (plan-1.0.md 1.4). */
        val SET_ASIDE: Set<ExpenseStatus> = setOf(ExpenseStatus.LENT, ExpenseStatus.GAVE_BACK, ExpenseStatus.MOVED)

        /**
         * True when [row] was read from a bank's own SMS. Never for a payment notification's row, whatever its `smsSender`
         * holds (the app's package; spec.md b4). The bank's SMS takes over any other report of the same payment.
         */
        fun isBankSms(row: Expense): Boolean {
            val sender = row.smsSender ?: return false
            return row.notificationApp == null && Banks.fromSender(sender) != null
        }

        /**
         * Whether [expense] can be marked "Moved to …" (1.0.0, spec-G.md b9): a rupee debit of the person's own (read or
         * typed), waiting, added or ignored, not split and not a Card bill payment. The screen offers it only while two
         * or more currencies are added.
         */
        fun canMove(expense: Expense): Boolean =
            expense.direction == Direction.DEBIT && expense.source != ExpenseSource.GROUP &&
                expense.currency == Expense.INR && expense.groupExpenseId == null &&
                expense.category != Category.CARD_BILL &&
                expense.status in setOf(ExpenseStatus.DETECTED, ExpenseStatus.ADDED, ExpenseStatus.IGNORED)
    }
}
