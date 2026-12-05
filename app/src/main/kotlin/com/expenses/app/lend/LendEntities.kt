package com.expenses.app.lend

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.expenses.app.data.model.ExpenseStatus
import java.time.Instant
import java.time.LocalDate

/**
 * Someone the person lent money to (0.4.0, Room version 10). Kept on this phone only: never sent to the server, kept
 * on sign-out, gone with "Delete account and data" or an uninstall. A person is removed once they have no loan left
 * ([LendDao.deleteUnusedPeople]), so the picker remembers a typed name only while it has a loan.
 *
 * @param id row id, 0 before the row is inserted.
 * @param name the name as typed, or copied from the group friend; 1 to [LendMath.MAX_NAME] characters.
 * @param personKey who this is across the app: the group friend's key ([com.expenses.app.groups.data.personKeyOf]:
 * user id, else phone) or, for a typed name, [LendMath.personKeyOfTyped]. Unique.
 * @param createdAt when the person was first lent to; their avatar colour follows this order.
 */
@Entity(tableName = "lend_people", indices = [Index(value = ["personKey"], unique = true)])
data class LendPerson(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val personKey: String,
    val createdAt: Instant,
)

/**
 * One amount lent to one person: from a payment the person marked as lent, or added by hand. Never SMS text, the SMS
 * sender or the payee's UPI ID: matching reads the payee from `expenses` when it needs it.
 *
 * @param id row id, 0 before the row is inserted.
 * @param personId the [LendPerson] it was lent to. A person with a loan cannot be deleted.
 * @param amountMinor the amount in paise, from 1 to [LendMath.MAX_AMOUNT_MINOR]. For a loan from a payment it is the
 * payment's whole amount.
 * @param lentOn the day it was lent, in India time: the payment's day, or the day the person picked.
 * @param note the person's note, or null.
 * @param expenseId the payment it came from (status [ExpenseStatus.LENT]); null for one added by hand, or once that
 * payment row is gone ([LendDao.clearMissingPayments]). No foreign key, so `expenses` is never rebuilt. Unique.
 * @param priorStatus the status the payment had before it was lent (DETECTED, ADDED or IGNORED), which "Not lent"
 * puts back; null only for a loan added by hand. It stays when the payment row is gone, so the loan page can say so.
 * @param createdAt when it was stored.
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
)

/**
 * Money that came back for one [Loan]: from money in the person marked as a repayment, or typed by hand. The
 * repayments of a loan never add up to more than the loan ([LendRepository] refuses).
 *
 * @param id row id, 0 before the row is inserted.
 * @param loanId the loan; its repayments go with it.
 * @param amountMinor the amount in paise, above 0.
 * @param paidOn the day it came back, in India time.
 * @param creditExpenseId the money in it came from; null by hand or once that row is gone. One credit may pay several
 * loans of one friend (one row each).
 * @param createdAt when it was stored.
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
)
