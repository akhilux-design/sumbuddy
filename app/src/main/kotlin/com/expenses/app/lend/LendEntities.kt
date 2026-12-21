package com.expenses.app.lend

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import java.time.Instant
import java.time.LocalDate

/**
 * Someone the person lent money to (0.4.0, Room version 10), or borrowed from (1.0.0): one person, one key and one
 * colour whichever way the money went. Kept on this phone only: never sent to the server, kept on sign-out, gone with
 * "Delete account and data" or an uninstall. A person is removed once they have no loan left
 * ([LendDao.deleteUnusedPeople]), so the picker remembers a typed name only while it has a loan.
 *
 * @param id row id, 0 before the row is inserted.
 * @param name the name as typed, or copied from the group friend; 1 to [LendMath.MAX_NAME] characters.
 * @param personKey who this is across the app: the group friend's key ([com.expenses.app.groups.data.personKeyOf]:
 * user id, else phone) or, for a typed name, [LendMath.personKeyOfTyped]. Unique.
 * @param createdAt when the person first had a loan, either way; their avatar colour follows this order.
 */
@Entity(tableName = "lend_people", indices = [Index(value = ["personKey"], unique = true)])
data class LendPerson(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val personKey: String,
    val createdAt: Instant,
)

/**
 * Which way a loan's money went (1.0.0, version 11; build/keep/v1.0.0/spec-E.md decision 1). Stored by name. Every read
 * of loans takes a direction, so a borrowed loan never changes a lent total, row, suggestion or message (b11).
 */
enum class LoanDirection {
    /** The person lent it to a friend (every 0.4.0 loan). */
    LENT,

    /** A friend lent it to the person: money they still give back. */
    BORROWED,
}

/**
 * One amount lent to one person, or (1.0.0) borrowed from one: from a payment the person marked as lent, money in
 * marked as borrowed, or added by hand. Never SMS text, the SMS sender or the payee's UPI ID: matching reads the payee
 * from `expenses` when it needs it.
 *
 * @param id row id, 0 before the row is inserted.
 * @param personId the [LendPerson] it was lent to, or borrowed from. A person with a loan cannot be deleted.
 * @param amountMinor the amount in minor units of [currency], from 1 to [LendMath.MAX_AMOUNT_MINOR]. For a loan from a
 * payment it is the payment's whole amount.
 * @param lentOn the day the money moved, either way, in India time: the payment's day, or the day the person picked.
 * The name stays from 0.4.0 (a rename would rebuild the table).
 * @param note the person's note, or null.
 * @param expenseId the payment it came from: a debit marked as lent (status [ExpenseStatus.LENT]) for a [LoanDirection.LENT]
 * loan, money in marked as borrowed (status ADDED, unchanged) for a [LoanDirection.BORROWED] one; null for one added by
 * hand, or once that payment row is gone ([LendDao.clearMissingPayments]). No foreign key, so `expenses` is never
 * rebuilt. Unique.
 * @param priorStatus the status the payment had before it was lent (DETECTED, ADDED or IGNORED), which "Not lent"
 * puts back; ADDED for a loan borrowed from money in; null for a loan added by hand or one from what a paying-back
 * payment paid over ([fromDebitId]). It stays when the payment row is gone, so the loan page can say so.
 * @param createdAt when it was stored.
 * @param direction 1.0.0 (version 11): which way the money went. Every 0.4.0 loan is [LoanDirection.LENT].
 * @param currency 1.0.0 (version 11, part G): the loan's currency, an ISO 4217 code; a loan from a payment takes the
 * payment's, a typed one the open currency. Every 0.4.0 loan is INR.
 * @param fromDebitId 1.0.0 (version 11): for a [LoanDirection.LENT] loan made from what a paying-back payment paid over
 * (spec-E.md b8 step 3), that payment's id, so "Not a repayment" takes this loan back too; else null. Cleared once the
 * payment row is gone. Not indexed: an index added to this table would make Room rebuild it in the migration.
 */
@Entity(
    tableName = "lend_loans",
    foreignKeys = [
        ForeignKey(entity = LendPerson::class, parentColumns = ["id"], childColumns = ["personId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("personId"), Index(value = ["expenseId"], unique = true)],
)
data class Loan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val amountMinor: Long,
    val lentOn: LocalDate,
    val note: String? = null,
    val expenseId: Long? = null,
    val priorStatus: ExpenseStatus? = null,
    val createdAt: Instant,
    @ColumnInfo(defaultValue = "LENT") val direction: LoanDirection = LoanDirection.LENT,
    @ColumnInfo(defaultValue = "INR") val currency: String = Expense.INR,
    val fromDebitId: Long? = null,
)

/**
 * Money that came back for one [Loan]: from money in the person marked as a repayment, or typed by hand; for a
 * borrowed loan (1.0.0), money the person gave back: a payment out marked as paying back, or typed by hand. The
 * repayments of a loan never add up to more than the loan ([LendRepository] refuses).
 *
 * @param id row id, 0 before the row is inserted.
 * @param loanId the loan; its repayments go with it.
 * @param amountMinor the amount in minor units of the loan's currency, above 0.
 * @param paidOn the day it came back, in India time.
 * @param creditExpenseId the payment it came from: money in for a lent loan, a payment out (status
 * [ExpenseStatus.GAVE_BACK]) for a borrowed one; null by hand or once that row is gone. One payment may pay several
 * loans of one friend (one row each). The name stays from 0.4.0.
 * @param createdAt when it was stored.
 * @param priorStatus 1.0.0 (version 11): for a part paid by a payment out, that payment's status before it became
 * [ExpenseStatus.GAVE_BACK] (DETECTED, ADDED or IGNORED), which "Not a repayment" puts back; else null. Cleared once the
 * payment row is gone.
 */
@Entity(
    tableName = "lend_repayments",
    foreignKeys = [
        ForeignKey(entity = Loan::class, parentColumns = ["id"], childColumns = ["loanId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("loanId"), Index("creditExpenseId")],
)
data class LoanRepayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val loanId: Long,
    val amountMinor: Long,
    val paidOn: LocalDate,
    val creditExpenseId: Long? = null,
    val createdAt: Instant,
    val priorStatus: ExpenseStatus? = null,
)
