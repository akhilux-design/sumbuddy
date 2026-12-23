package com.expenses.app.data.income

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.nov
import com.expenses.parser.Direction
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.flow.first

/**
 * Rows for the income tests (1.0.0 part I), shared so the steps after S21 (Add income, Home, Month view and Activity)
 * store the same money in without editing one another's files. Every name and message is made up.
 */
internal object IncomeFixtures {
    val november: YearMonth = YearMonth.of(2026, 11)

    /** Rupees open with US dollars added too. */
    val rupeesWithDollars = OpenCurrency("INR", setOf("INR", "USD"))

    /** US dollars open. */
    val dollars = OpenCurrency("USD", setOf("INR", "USD"))

    /** A bank's SMS that says salary (the SBI format of the parser's samples), ₹62,450 by NEFT from Bluepeak. */
    const val SALARY_SENDER = "BZ-CBSSBI"

    /** [SALARY_SENDER]'s message of [amount] ("62,450.00") dated [date] ("31/10/2026") from [payer]. */
    fun salarySms(amount: String = "85,000.00", date: String = "01/11/2026", payer: String = "BLUEPEAK SOFTWARE PVT LTD") =
        "Dear Customer, INR $amount credited to your A/c No XX7788 on $date through NEFT with UTR HDFCN26304987654 by " +
            "$payer, INFO: SALARY NOV 2026-SBI"

    /** A bank's SMS of a company's NEFT that does not say salary (the ICICI format): Home asks about it. */
    const val NEFT_SENDER = "VM-ICICIB"

    /** [NEFT_SENDER]'s message of [amount] dated [date] ("16-Nov-26") from [payer]. */
    fun neftSms(amount: String = "12,000.00", date: String = "16-Nov-26", payer: String = "ORBIT LOGISTICS") =
        "ICICI Bank Account XX521 credited:Rs. $amount on $date. Info NEFT-AXISN26305123456-$payer. " +
            "Available Balance is Rs. 1,48,912.40."

    /** An HR team's message that says salary: no bank, low confidence. */
    const val HR_SENDER = "VM-ACMEHR"

    /** [HR_SENDER]'s message. */
    const val HR_SMS = "Dear Rahul, your salary of Rs.72,500.00 for the month of November has been credited to your bank account. - ACME HR Team"

    /** Stores money in as the readers do, and gives its id. */
    suspend fun ExpenseRepository.moneyIn(
        amountMinor: Long,
        at: Instant = nov(1, 10, 2),
        payer: String? = "Bluepeak Software Pvt Ltd",
        category: Category = Category.OTHER,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        source: ExpenseSource = ExpenseSource.SMS,
        currency: String = Expense.INR,
        accountId: Long? = null,
        paidWith: PaidWith = PaidWith.BANK_TRANSFER,
        vpa: String? = null,
        direction: Direction = Direction.CREDIT,
        scope: ExpenseScope = ExpenseScope.ME,
        app: String? = null,
    ): Long = insert(
        Expense(
            amountMinor = amountMinor, currency = currency, direction = direction, counterparty = payer, counterpartyVpa = vpa,
            category = category, occurredAt = at, source = source, status = status, paidWith = paidWith, accountId = accountId,
            scope = scope, notificationApp = app,
            smsReceivedAt = at.takeIf { source == ExpenseSource.SMS },
            smsSender = (app ?: "VM-HDFCBK").takeIf { source == ExpenseSource.SMS },
        ),
    )

    /** A payment (money out) of [amountMinor], added, in Food. */
    suspend fun ExpenseRepository.spent(
        amountMinor: Long,
        at: Instant = nov(10),
        category: Category = Category.FOOD,
        scope: ExpenseScope = ExpenseScope.ME,
        currency: String = Expense.INR,
    ): Long = moneyIn(
        amountMinor, at, payer = "Swiggy", category = category, currency = currency, paidWith = PaidWith.UPI,
        direction = Direction.DEBIT, scope = scope,
    )

    /** November's income in [currency]. */
    suspend fun ExpenseRepository.income(currency: OpenCurrency = OpenCurrency.Rupees, month: YearMonth = november): Long =
        observeMonthIncome(month, currency).first()
}
