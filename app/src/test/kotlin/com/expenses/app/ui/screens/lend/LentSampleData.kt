package com.expenses.app.ui.screens.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * The ids of the design's Part C sample written to a database (design/spec/README.md, "0.4.0 merged", "Sample data").
 *
 * @param kiran Kiran's person id; [kiranLoan] his ₹3,000 by hand of 20 Oct, repaid by hand on 1 Nov.
 * @param rahul Rahul's person id; [bikeRepair] his ₹5,000 of 12 Nov from the payment [bikePayment] (₹2,000 back from
 * the money in [rahulCredit] on 16 Nov) and [concert] his ₹1,500 by hand of 14 Nov, "Concert tickets".
 * @param priya Priya's person id; [priyaLoan] her ₹2,500 of 16 Nov from the payment [priyaPayment], nothing back.
 */
internal data class LentSample(
    val kiran: Long,
    val kiranLoan: Long,
    val rahul: Long,
    val bikeRepair: Long,
    val bikePayment: Long,
    val rahulCredit: Long,
    val concert: Long,
    val priya: Long,
    val priyaLoan: Long,
    val priyaPayment: Long,
)

/** Writes the design's Part C sample: still to come back ₹7,000 from Rahul and Priya, lent ₹12,000, back ₹5,000. */
internal suspend fun TestDatabase.writeLentSample(): LentSample {
    val account = accounts.findOrCreate("HDFC Bank", AccountType.BANK_ACCOUNT, "4521").account.id
    val kiranLoan = loans.addLoan(PersonChoice.Typed("Kiran"), 300_000, LocalDate.of(2026, 10, 20), null)!!
    loans.addRepayment(kiranLoan, 300_000, LocalDate.of(2026, 11, 1))
    val bikePayment = smsMoney(500_000, Direction.DEBIT, "Rahul Menon", nov(12, 18), account, smsId = 501)
    val bikeRepair = loans.lendPayment(bikePayment, PersonChoice.Typed("Rahul Menon"), "Bike repair")!!
    val rahul = loans.observeLoan(bikeRepair).first()!!.person.id
    val concert = loans.addLoan(PersonChoice.Existing(rahul), 150_000, LocalDate.of(2026, 11, 14), "Concert tickets")!!
    val priyaPayment = smsMoney(250_000, Direction.DEBIT, "Priya Nair", nov(16, 9, 12), account, smsId = 502)
    val priyaLoan = loans.lendPayment(priyaPayment, PersonChoice.Typed("Priya Nair"), null)!!
    val rahulCredit = smsMoney(200_000, Direction.CREDIT, "RAHUL MENON", nov(16, 10), account, smsId = 503)
    loans.repayFromCredit(rahulCredit, bikeRepair)!!
    val kiran = loans.observeLoan(kiranLoan).first()!!.person.id
    val priya = loans.observeLoan(priyaLoan).first()!!.person.id
    return LentSample(kiran, kiranLoan, rahul, bikeRepair, bikePayment, rahulCredit, concert, priya, priyaLoan, priyaPayment)
}

/** A rupee payment ([Direction.DEBIT], waiting) or money in ([Direction.CREDIT], listed) read from an SMS. */
private suspend fun TestDatabase.smsMoney(
    amount: Long,
    direction: Direction,
    payee: String,
    at: Instant,
    accountId: Long,
    smsId: Long,
): Long = expenses.insert(
    Expense(
        amountMinor = amount, direction = direction, counterparty = payee, category = Category.OTHER, occurredAt = at,
        source = ExpenseSource.SMS, status = if (direction == Direction.DEBIT) ExpenseStatus.DETECTED else ExpenseStatus.ADDED,
        paidWith = PaidWith.UPI, accountId = accountId, smsId = smsId, smsReceivedAt = at, smsSender = "VM-HDFCBK",
        originalMessage = "Rs",
    ),
)
