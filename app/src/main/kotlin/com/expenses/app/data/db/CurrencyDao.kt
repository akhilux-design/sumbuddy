package com.expenses.app.data.db

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * What the payments of one currency are (1.0.0, build/keep/v1.0.0/spec-G.md b1 "holds data", b4, b6), counted over
 * every row of `expenses` in it. Rows in a currency the person did not add are listed under rupees, but they keep their
 * own currency here: these counts are by the row's own currency.
 *
 * @param currency the ISO 4217 code.
 * @param typed payments the person typed in it (by hand, quick add, a photo: source MANUAL), whatever their status.
 * Deleting the currency deletes them.
 * @param fromPhone payments read from the phone in it (bank SMS and payment notifications: source SMS), whatever their
 * status. Adding the currency moves them there; deleting it puts them back under rupees.
 * @param fromPhoneKept of [fromPhone], the ones the person added, marked lent or marked as paying back (debits ADDED,
 * and LENT or GAVE_BACK): with [typed] and the loans, what makes a currency hold data. Waiting and ignored ones do not,
 * nor does money in: the app lists every credit read as ADDED by itself, so ADDED on a credit never means the person
 * did anything (1.0.0 W4 review, questions.md BW4-7). Money in marked as borrowed or as paying back a loan counts
 * through its loan.
 * @param typedIncome of [typed], the money in (1.0.0 part I, build/keep/v1.0.0/spec-I.md G 187): an income typed by
 * hand, the only money in a person can type. "Delete US dollars?" counts it apart from the payments.
 */
data class CurrencyRowCounts(
    val currency: String,
    val typed: Int,
    val fromPhone: Int,
    val fromPhoneKept: Int,
    val typedIncome: Int = 0,
)

/**
 * How many loans one currency has (1.0.0, spec-G.md b1, b6), lent or borrowed.
 *
 * @param currency the ISO 4217 code.
 * @param loans the loans in it, either way.
 */
data class CurrencyLoanCount(val currency: String, val loans: Int)

/**
 * A payment typed in a currency that is being deleted: its id, and the photo kept with it (part F), if any.
 *
 * @param id the expense's id.
 * @param photoFile the kept photo's file name in `filesDir/expense-photos/`, or null.
 */
data class CurrencyTypedRow(val id: Long, val photoFile: String?)

/**
 * The reads of the currency screens (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b4, b6; design/spec/v1.0.0 G 182 to
 * G 192): what each currency holds, by count, and the rows and loans deleting a currency removes. Nothing here writes:
 * deleting goes through [com.expenses.app.data.repository.ExpenseRepository.delete] and
 * [com.expenses.app.lend.LendRepository.deleteLoan], as Delete expense and Delete loan do. Use
 * [com.expenses.app.data.repository.CurrencyRepository] instead.
 */
@Dao
interface CurrencyDao {
    /** Per currency that has any payment: how many were typed, read from the phone, and of those kept (see [CurrencyRowCounts]). */
    @Query(
        "SELECT currency, " +
            "SUM(CASE WHEN source = 'MANUAL' THEN 1 ELSE 0 END) AS typed, " +
            "SUM(CASE WHEN source = 'SMS' THEN 1 ELSE 0 END) AS fromPhone, " +
            "SUM(CASE WHEN source = 'SMS' AND ((status = 'ADDED' AND direction = 'DEBIT') OR status IN ('LENT', 'GAVE_BACK')) " +
            "THEN 1 ELSE 0 END) AS fromPhoneKept, " +
            "SUM(CASE WHEN source = 'MANUAL' AND direction = 'CREDIT' THEN 1 ELSE 0 END) AS typedIncome " +
            "FROM expenses GROUP BY currency",
    )
    fun observeRowCounts(): Flow<List<CurrencyRowCounts>>

    /** Per currency that has any loan: how many, lent or borrowed. */
    @Query("SELECT currency, COUNT(*) AS loans FROM lend_loans GROUP BY currency")
    fun observeLoanCounts(): Flow<List<CurrencyLoanCount>>

    /** The payments typed in [currency], with their kept photos. */
    @Query("SELECT id, photoFile FROM expenses WHERE source = 'MANUAL' AND currency = :currency")
    suspend fun typedRows(currency: String): List<CurrencyTypedRow>

    /** The ids of the loans in [currency], lent or borrowed. */
    @Query("SELECT id FROM lend_loans WHERE currency = :currency")
    suspend fun loanIds(currency: String): List<Long>
}
