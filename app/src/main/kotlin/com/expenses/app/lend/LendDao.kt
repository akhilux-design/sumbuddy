package com.expenses.app.lend

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.expenses.app.data.model.ExpenseWithAccount
import kotlinx.coroutines.flow.Flow

/**
 * Database access for loans, repayments and the people lent to or borrowed from (version 10; both directions and
 * currencies from version 11, 1.0.0). Use [LendRepository] instead.
 */
@Dao
interface LendDao {
    // ---- People ----

    /** Stores a new person and returns its id. Fails when the key is already stored. */
    @Insert
    suspend fun insertPerson(person: LendPerson): Long

    /** The person with this id, or null. */
    @Query("SELECT * FROM lend_people WHERE id = :id")
    suspend fun person(id: Long): LendPerson?

    /** The person with this key, or null. */
    @Query("SELECT * FROM lend_people WHERE personKey = :key")
    suspend fun personByKey(key: String): LendPerson?

    /** Every person, oldest first. */
    @Query("SELECT * FROM lend_people ORDER BY id")
    suspend fun people(): List<LendPerson>

    /** Every person, oldest first; emits again on every change. */
    @Query("SELECT * FROM lend_people ORDER BY id")
    fun observePeople(): Flow<List<LendPerson>>

    /** Removes the people who have no loan left. */
    @Query("DELETE FROM lend_people WHERE id NOT IN (SELECT personId FROM lend_loans)")
    suspend fun deleteUnusedPeople()

    // ---- Loans ----

    /** Stores a new loan and returns its id. */
    @Insert
    suspend fun insertLoan(loan: Loan): Long

    /** Replaces a loan. */
    @Update
    suspend fun updateLoan(loan: Loan)

    /** The loan with this id, or null. */
    @Query("SELECT * FROM lend_loans WHERE id = :id")
    suspend fun loan(id: Long): Loan?

    /** The loan made from payment [expenseId], or null. */
    @Query("SELECT * FROM lend_loans WHERE expenseId = :expenseId")
    suspend fun loanOfPayment(expenseId: Long): Loan?

    /**
     * The lent loan made from what paying-back payment [debitId] paid over ([Loan.fromDebitId]; 1.0.0, spec-E.md b8),
     * or null.
     */
    @Query("SELECT * FROM lend_loans WHERE fromDebitId = :debitId")
    suspend fun loanFromDebit(debitId: Long): Loan?

    /** True when the person with key [personKey] has any loan, either way (1.0.0, spec-E.md R11). */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM lend_loans l JOIN lend_people p ON p.id = l.personId WHERE p.personKey = :personKey)",
    )
    suspend fun hasLoansWith(personKey: String): Boolean

    /** Every loan of person [personId], oldest first (day, then id). */
    @Query("SELECT * FROM lend_loans WHERE personId = :personId ORDER BY lentOn, id")
    suspend fun loansOf(personId: Long): List<Loan>

    /** Every loan, oldest first (day, then id). */
    @Query("SELECT * FROM lend_loans ORDER BY lentOn, id")
    suspend fun loans(): List<Loan>

    /** Every loan, oldest first (day, then id); emits again on every change. */
    @Query("SELECT * FROM lend_loans ORDER BY lentOn, id")
    fun observeLoans(): Flow<List<Loan>>

    /** Deletes the loan with this id; its repayments go with it. */
    @Query("DELETE FROM lend_loans WHERE id = :id")
    suspend fun deleteLoan(id: Long)

    // ---- Repayments ----

    /** Stores a new repayment and returns its id. */
    @Insert
    suspend fun insertRepayment(repayment: LoanRepayment): Long

    /** The repayment with this id, or null. */
    @Query("SELECT * FROM lend_repayments WHERE id = :id")
    suspend fun repayment(id: Long): LoanRepayment?

    /** The repayments of loan [loanId], oldest first. */
    @Query("SELECT * FROM lend_repayments WHERE loanId = :loanId ORDER BY paidOn, id")
    suspend fun repaymentsOf(loanId: Long): List<LoanRepayment>

    /** The repayments made from money in [creditExpenseId], oldest first. */
    @Query("SELECT * FROM lend_repayments WHERE creditExpenseId = :creditExpenseId ORDER BY id")
    suspend fun repaymentsOfCredit(creditExpenseId: Long): List<LoanRepayment>

    /** Every repayment, oldest first. */
    @Query("SELECT * FROM lend_repayments ORDER BY paidOn, id")
    suspend fun repayments(): List<LoanRepayment>

    /** Every repayment, oldest first; emits again on every change. */
    @Query("SELECT * FROM lend_repayments ORDER BY paidOn, id")
    fun observeRepayments(): Flow<List<LoanRepayment>>

    /** Deletes the repayment with this id. */
    @Query("DELETE FROM lend_repayments WHERE id = :id")
    suspend fun deleteRepayment(id: Long)

    /** Deletes every repayment of loan [loanId]. */
    @Query("DELETE FROM lend_repayments WHERE loanId = :loanId")
    suspend fun deleteRepaymentsOf(loanId: Long)

    /** Deletes every repayment made from money in [creditExpenseId]. */
    @Query("DELETE FROM lend_repayments WHERE creditExpenseId = :creditExpenseId")
    suspend fun deleteRepaymentsOfCredit(creditExpenseId: Long)

    // ---- The payments behind them ----

    /**
     * The payments loans were made from (a payment lent, money in borrowed, a paying-back payment's rest) and the
     * payments repayments came from (money in, or a paying-back payment), with their accounts; emits again on every
     * change. What the loan page, the person page and the lists' labels show of them.
     */
    @Transaction
    @Query(
        "SELECT * FROM expenses WHERE id IN (SELECT expenseId FROM lend_loans WHERE expenseId IS NOT NULL) " +
            "OR id IN (SELECT fromDebitId FROM lend_loans WHERE fromDebitId IS NOT NULL) " +
            "OR id IN (SELECT creditExpenseId FROM lend_repayments WHERE creditExpenseId IS NOT NULL)",
    )
    fun observeLinkedPayments(): Flow<List<ExpenseWithAccount>>

    /**
     * Clears the ids of payments that are no longer stored (a tracking start moved later, a delete): the loan stays
     * without a payment (b11). Its [Loan.priorStatus] stays, so the loan page can still say it came from a payment
     * that is gone (C 66); with no payment it is never put back.
     */
    @Query(
        "UPDATE lend_loans SET expenseId = NULL " +
            "WHERE expenseId IS NOT NULL AND expenseId NOT IN (SELECT id FROM expenses)",
    )
    suspend fun clearMissingLoanPayments()

    /**
     * Clears [Loan.fromDebitId] of lent loans whose paying-back payment is no longer stored (1.0.0, spec-E.md b14): the
     * loan stays.
     */
    @Query(
        "UPDATE lend_loans SET fromDebitId = NULL " +
            "WHERE fromDebitId IS NOT NULL AND fromDebitId NOT IN (SELECT id FROM expenses)",
    )
    suspend fun clearMissingFromDebits()

    /**
     * Clears the ids of money in (or, 1.0.0, of a paying-back payment) that is no longer stored: the repayment stays,
     * made by no payment, and loses the status that payment had ([LoanRepayment.priorStatus]).
     */
    @Query(
        "UPDATE lend_repayments SET creditExpenseId = NULL, priorStatus = NULL " +
            "WHERE creditExpenseId IS NOT NULL AND creditExpenseId NOT IN (SELECT id FROM expenses)",
    )
    suspend fun clearMissingCredits()

    /** Every clear, for [com.expenses.app.data.repository.ExpenseRepository]'s deletes (call inside their transaction). */
    @Transaction
    suspend fun clearMissingPayments() {
        clearMissingLoanPayments()
        clearMissingFromDebits()
        clearMissingCredits()
    }
}
