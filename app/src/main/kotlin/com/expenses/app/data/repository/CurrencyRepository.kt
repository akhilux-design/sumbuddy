package com.expenses.app.data.repository

import com.expenses.app.data.db.CurrencyDao
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.lend.LendRepository
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What one currency holds (1.0.0, build/keep/v1.0.0/spec-G.md b1, b4, b6), by the rows' own currency.
 *
 * @param typed payments typed in it (by hand, quick add, a photo), whatever their status: deleted with the currency.
 * @param fromPhone payments read from the phone in it (bank SMS, payment notifications), whatever their status: they
 * move to the currency when it is added ("3 card payments … move here", G 192) and go back under rupees when it is
 * deleted (G 187).
 * @param fromPhoneKept of [fromPhone], the payments out added, and the ones marked lent or marked as paying back; never
 * money in, which the app lists as added by itself (W4 review, questions.md BW4-7).
 * @param loans its loans, lent or borrowed: deleted with the currency, as Delete loan does.
 * @param typedIncome of [typed], the income typed by hand (1.0.0 part I, spec-I.md G 187): deleted with the other typed
 * rows, and counted apart in "Delete US dollars?" ("6 payments, 1 income and 1 loan").
 */
data class CurrencyUse(
    val typed: Int = 0,
    val fromPhone: Int = 0,
    val fromPhoneKept: Int = 0,
    val loans: Int = 0,
    val typedIncome: Int = 0,
) {
    /**
     * Whether the currency "holds data" (b1): a typed payment, a payment read from the phone that the person added,
     * marked lent or marked as paying back, or a loan. Waiting and ignored payments read from the phone do not count,
     * nor does money in read from the phone (a refund in dollars), which was never the person's doing (BW4-7):
     * such a currency is removed at once, with Undo (G 186); one that holds data asks first (G 187).
     */
    val holdsData: Boolean get() = typed > 0 || fromPhoneKept > 0 || loans > 0

    /** Nothing at all. */
    companion object {
        /** A currency with no payment and no loan. */
        val None: CurrencyUse = CurrencyUse()
    }
}

/** What [CurrencyRepository.remove] did. */
enum class RemoveOutcome {
    /** Removed from the added currencies; [CurrencyRepository.putBack] adds it back (Undo, G 186). */
    Removed,

    /** Not removed: it holds data, so it can only be deleted after the person agrees (G 187). */
    HoldsData,

    /** Not removed: it is the open currency (switch first, G 184). */
    Open,

    /** Not removed: rupees, which are always there, or a currency that is not added. */
    NotRemovable,
}

/** What [CurrencyRepository.delete] did. */
enum class DeleteOutcome {
    /** Deleted with what it held, as the person agreed (G 187); there is no Undo. */
    Deleted,

    /**
     * Not deleted: it holds no data any more, so it was removed as Remove does, and [CurrencyRepository.putBack] adds it
     * back (Undo, G 186).
     */
    Removed,

    /**
     * Nothing written: what it holds is not what the person was told (a payment read, typed or a loan made meanwhile),
     * so "Delete US dollars?" asks again with the counts as they are now (W8 review, BW8-4).
     */
    Changed,

    /** Nothing written: rupees, the open currency or one that is not added. */
    NotDeletable,
}

/**
 * The currencies the person added and the one that is open (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b3 to b6;
 * design/spec/v1.0.0 G 182 to G 192), for the Currency sheet and Add a currency. The settings keep which ones
 * (`currencies`, `current_currency`); the rows keep their own currency, so adding or removing a currency changes no
 * row: the lists follow it ([OpenCurrency]). Only deleting a currency that holds data writes rows, as Delete loan and
 * Delete expense do.
 *
 * Nothing here posts, cancels or changes a notification (b1, R1), and nothing leaves the phone.
 *
 * @param settings where the added currencies and the open one are kept.
 * @param dao what each currency holds.
 * @param expenses deletes typed payments as Delete expense does.
 * @param loans deletes loans as Delete loan does: a payment marked lent goes back to what it was ("Not lent"), one
 * marked as paying back too ("Not a repayment").
 * @param transactions the database writes of a delete as one transaction.
 * @param deleteKeptPhoto deletes a photo kept with a typed payment (part F, `PhotoFiles.deleteKept`), after its row is
 * gone (plan-1.0.md PL8).
 */
class CurrencyRepository(
    private val settings: SettingsRepository,
    private val dao: CurrencyDao,
    private val expenses: ExpenseRepository,
    private val loans: LendRepository,
    private val transactions: TransactionRunner,
    private val deleteKeptPhoto: suspend (String) -> Unit = {},
) {
    /** Changes to the added currencies run one at a time, so a quick Remove then Undo never loses one. */
    private val writes = Mutex()

    /** The open currency and the added ones; emits again when either changes. */
    val open: Flow<OpenCurrency> get() = settings.openCurrency

    /** What every currency with a payment or a loan holds, by code; a code that is missing holds nothing. */
    fun observeUse(): Flow<Map<String, CurrencyUse>> =
        combine(dao.observeRowCounts(), dao.observeLoanCounts()) { rows, loanCounts ->
            val byRows = rows.associate {
                it.currency to CurrencyUse(it.typed, it.fromPhone, it.fromPhoneKept, typedIncome = it.typedIncome)
            }
            val byLoans = loanCounts.associate { it.currency to it.loans }
            (byRows.keys + byLoans.keys).associateWith { code ->
                (byRows[code] ?: CurrencyUse.None).copy(loans = byLoans[code] ?: 0)
            }
        }

    /**
     * What the person spent in [month] in currency [code] (their share of added debits in it), as its spent card and
     * the Currency sheet's "₹18,240 in November" say; [added] are the added currencies.
     */
    fun observeMonthTotal(month: YearMonth, code: String, added: Set<String>): Flow<Long> =
        expenses.observeMonthTotal(month, OpenCurrency(code, added + code + Expense.INR))

    /** The person's income of [month] in currency [code] (1.0.0 part I), as its Income line says; [added] as above. */
    fun observeMonthIncome(month: YearMonth, code: String, added: Set<String>): Flow<Long> =
        expenses.observeMonthIncome(month, OpenCurrency(code, added + code + Expense.INR))

    /**
     * Opens currency [code] (b5: a tap on a row of the Currency sheet). Returns false, and changes nothing, when [code]
     * is not added.
     */
    suspend fun open(code: String): Boolean = writes.withLock {
        val now = settings.openCurrency.first()
        when {
            code !in now.added -> false
            code == now.code -> true
            else -> {
                settings.setCurrentCurrency(code)
                true
            }
        }
    }

    /**
     * Adds currency [code] and opens it (b4 step 3, "Add US dollars"): payments in it already read from the phone move
     * to it at once, as the lists follow the added currencies. Returns false for rupees (always there) and for anything
     * that is not a three-letter code.
     */
    suspend fun add(code: String): Boolean = writes.withLock {
        val key = code.trim().uppercase(Locale.ROOT)
        if (key == Expense.INR || !CODE.matches(key)) return@withLock false
        val now = settings.openCurrency.first()
        if (key !in now.added) settings.setCurrencies(now.added + key)
        settings.setCurrentCurrency(key)
        true
    }

    /**
     * Removes currency [code] at once (b6, G 186) when it is not rupees, not open and holds no data. Its waiting and
     * ignored payments read from the phone go back under rupees, listed and not counted; nothing is written to them.
     */
    suspend fun remove(code: String): RemoveOutcome = writes.withLock {
        val now = settings.openCurrency.first()
        when {
            code == Expense.INR || code !in now.added -> RemoveOutcome.NotRemovable
            code == now.code -> RemoveOutcome.Open
            useOf(code).holdsData -> RemoveOutcome.HoldsData
            else -> {
                settings.setCurrencies(now.added - code)
                RemoveOutcome.Removed
            }
        }
    }

    /** Undo of [remove] (G 186): adds [code] back, with the same rows, without opening it. */
    suspend fun putBack(code: String) {
        writes.withLock {
            val now = settings.openCurrency.first()
            if (code != Expense.INR && CODE.matches(code) && code !in now.added) settings.setCurrencies(now.added + code)
        }
    }

    /**
     * Deletes currency [code] and what it holds (b6, G 187, plan-1.0.md PL8), after the person agreed: each of its loans,
     * lent or borrowed, as Delete loan does (a payment marked lent, or marked as paying back, goes back to the status it
     * had), then every payment typed in it, then the photos kept with those, then the currency itself. Payments read
     * from the phone stay, whatever their status, and go back under rupees, where they are not counted; rupee payments
     * marked as moved to it stay moved (b9).
     *
     * [told] is what "Delete US dollars?" said it holds (its typed payments, loans and payments read from the phone);
     * when [code] holds anything else now, nothing is written and the answer is [DeleteOutcome.Changed], so the person is
     * asked again (W8 review, BW8-4: the dialog can stay up while the app is away, and data can come meanwhile). Null
     * deletes whatever it holds. A currency that holds no data any more is removed as [remove] does
     * ([DeleteOutcome.Removed], with Undo). Rupees, the open currency and one that is not added are never touched
     * ([DeleteOutcome.NotDeletable]).
     *
     * The photo files go only once the whole transaction is stored, each once (W7 review, CL-5): the rows are deleted with
     * [ExpenseRepository.deleteLeavingPhoto], which leaves the files to this, so a delete that rolls back never takes a
     * photo whose row is still there.
     */
    suspend fun delete(code: String, told: CurrencyUse? = null): DeleteOutcome = writes.withLock {
        val now = settings.openCurrency.first()
        if (code == Expense.INR || code == now.code || code !in now.added) return@withLock DeleteOutcome.NotDeletable
        val use = useOf(code)
        when {
            !use.holdsData -> {
                settings.setCurrencies(now.added - code)
                return@withLock DeleteOutcome.Removed
            }
            told != null && !use.sameAsTold(told) -> return@withLock DeleteOutcome.Changed
        }
        val photos = transactions.run {
            dao.loanIds(code).forEach { loans.deleteLoan(it) }
            dao.typedRows(code).mapNotNull { expenses.deleteLeavingPhoto(it.id) }
        }
        settings.setCurrencies(now.added - code)
        photos.distinct().forEach { deleteKeptPhoto(it) }
        DeleteOutcome.Deleted
    }

    /**
     * Whether this is what "Delete US dollars?" told the person ([told]): the same typed payments and income, loans and
     * phone rows.
     */
    private fun CurrencyUse.sameAsTold(told: CurrencyUse): Boolean =
        typed == told.typed && typedIncome == told.typedIncome && loans == told.loans && fromPhone == told.fromPhone

    /** What [code] holds now. */
    private suspend fun useOf(code: String): CurrencyUse = observeUse().first()[code] ?: CurrencyUse.None

    private companion object {
        /** An ISO 4217 code: three capital letters. */
        val CODE = Regex("[A-Z]{3}")
    }
}
