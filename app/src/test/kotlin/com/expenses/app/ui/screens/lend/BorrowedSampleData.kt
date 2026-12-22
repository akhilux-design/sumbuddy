package com.expenses.app.ui.screens.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PayBackResult
import com.expenses.app.lend.PersonChoice
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * The ids of the design's part E3 sample written to a database (build/keep/v1.0.0/spec-E.md E 128 to E 145), on top of
 * [writeLentSample]'s Part C.
 *
 * @param sneha Sneha Rao's person id; [snehaLoan] her ₹3,000 from the money in [snehaMoneyIn] of 2 Nov, "Rent share",
 * nothing given back.
 * @param rahulBorrowed the ₹1,000 borrowed by hand from Rahul (lent to as well) on 16 Nov.
 * @param vikram Vikram Shah's person id; [vikramLoan] his ₹1,500 by hand of 25 Oct, "Train tickets", given back in full
 * by the payment [vikramPayment] of 1 Nov, which counted in November before.
 */
internal data class BorrowedSample(
    val lent: LentSample,
    val sneha: Long,
    val snehaLoan: Long,
    val snehaMoneyIn: Long,
    val rahulBorrowed: Long,
    val vikram: Long,
    val vikramLoan: Long,
    val vikramPayment: Long,
)

/** Writes Part C and then E3's borrowed side: still to give back ₹4,000 to Sneha and Rahul, borrowed ₹5,500, gave back ₹1,500. */
internal suspend fun TestDatabase.writeBorrowedSample(): BorrowedSample {
    val lent = writeLentSample()
    val account = accounts.findOrCreate("HDFC Bank", AccountType.BANK_ACCOUNT, "4521").account.id
    val snehaMoneyIn = smsLine(300_000, Direction.CREDIT, "Sneha Rao", nov(2, 18, 30), account, ExpenseStatus.ADDED, smsId = 601)
    val snehaLoan = loans.borrowPayment(snehaMoneyIn, PersonChoice.Typed("Sneha Rao"), "Rent share")!!
    val sneha = loans.observeLoan(snehaLoan).first()!!.person.id
    val rahulBorrowed = loans.addLoan(PersonChoice.Existing(lent.rahul), 100_000, LocalDate.of(2026, 11, 16), null, LoanDirection.BORROWED)!!
    val vikramLoan = loans.addLoan(PersonChoice.Typed("Vikram Shah"), 150_000, LocalDate.of(2026, 10, 25), "Train tickets", LoanDirection.BORROWED)!!
    val vikram = loans.observeLoan(vikramLoan).first()!!.person.id
    val vikramPayment = smsLine(150_000, Direction.DEBIT, "Vikram Shah", nov(1, 9), account, ExpenseStatus.ADDED, smsId = 602)
    check(loans.repayFromDebit(vikramPayment, vikramLoan, null) is PayBackResult.Done)
    return BorrowedSample(lent, sneha, snehaLoan, snehaMoneyIn, rahulBorrowed, vikram, vikramLoan, vikramPayment)
}

/**
 * Pays Sneha [amountMinor] by a payment of 16 Nov ([status] before) against [loanId]; what is over goes as [extra] says.
 *
 * @return the payment's id.
 */
internal suspend fun TestDatabase.paySneha(
    amountMinor: Long,
    loanId: Long,
    extra: ExtraAnswer? = null,
    status: ExpenseStatus = ExpenseStatus.ADDED,
    smsId: Long = 610,
): Long {
    val account = accounts.findOrCreate("HDFC Bank", AccountType.BANK_ACCOUNT, "4521").account.id
    val payment = smsLine(amountMinor, Direction.DEBIT, "Sneha Rao", nov(16, 9, 12), account, status, smsId)
    check(loans.repayFromDebit(payment, loanId, extra) is PayBackResult.Done)
    return payment
}

/** A rupee payment or money in read from an SMS, with [status]. */
internal suspend fun TestDatabase.smsLine(
    amount: Long,
    direction: Direction,
    payee: String,
    at: Instant,
    accountId: Long?,
    status: ExpenseStatus,
    smsId: Long,
): Long = expenses.insert(
    Expense(
        amountMinor = amount, direction = direction, counterparty = payee, category = Category.OTHER, occurredAt = at,
        source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, accountId = accountId, smsId = smsId,
        smsReceivedAt = at, smsSender = "VM-HDFCBK", originalMessage = "Rs",
    ),
)
