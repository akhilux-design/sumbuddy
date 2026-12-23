package com.expenses.app.ui.screens.income

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.payment.ChooseCategoryUiState
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.ExpenseDetails
import com.expenses.app.ui.screens.payment.ExpenseEdit
import com.expenses.app.ui.screens.payment.IncomeBar
import com.expenses.app.ui.screens.payment.IncomeInfo
import com.expenses.app.ui.screens.payment.IncomeReason
import com.expenses.app.ui.screens.payment.NotIncomeAsk
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * The sample data of 1.0.0 part I (build/keep/v1.0.0/spec-I.md, "Sample data"; design/spec/v1.0.0 I 250 to I 296), for
 * previews and tests: Monday 16 Nov 2026, Arjun. Every name, amount and message is made up.
 *
 * S21 keeps the money in ([MoneyIn]) and the month's income figures here, and the states of its own screens (money
 * in's page, the income page, the Count as income sheet, Choose category on an income). The steps after it (Add
 * income, Home, Month view and Activity) read the same money in and figures for their own states, so no two steps edit
 * one sample file.
 */
object IncomeSamples {
    /** Monday 16 Nov 2026, the design's today. */
    val today: LocalDate = LocalDate.of(2026, 11, 16)

    /** November 2026. */
    val november: YearMonth = YearMonth.of(2026, 11)

    /** "HDFC Bank ••4521", the savings account the sample's money comes into. */
    val hdfcBank = PaymentAccount(name = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null)

    /** Google Pay, whose notification told of Sunita's money (I 290). */
    val googlePay: PaymentApp = PaymentApps.of("com.google.android.apps.nbu.paisa.user")!!

    /** Gmail, whose notification of a bank's email told of Neha's money (I 295). */
    val gmail: PaymentApp = PaymentApps.of(PaymentApps.GMAIL)!!

    /**
     * One money in of the sample, as the spec's table gives it.
     *
     * @param id a stand-in id, different for each.
     * @param payer who it came from, as shown.
     * @param amountMinor the amount, in minor units of [currency].
     * @param currency its currency.
     * @param category the income category it counts in, or null for plain money in.
     * @param at when it came in.
     * @param account the account it came into, or null (typed, or read from a payment app's notification).
     * @param paidWith how it came in.
     * @param source read from the phone ([ExpenseSource.SMS], also for a notification) or typed ([ExpenseSource.MANUAL]).
     * @param app the listed app whose notification it was read from, or null.
     * @param message the bank's message it was read from (made up), or null.
     */
    data class MoneyIn(
        val id: Long,
        val payer: String,
        val amountMinor: Long,
        val currency: String = "INR",
        val category: Category? = null,
        val at: LocalDateTime,
        val account: PaymentAccount? = null,
        val paidWith: PaidWith = PaidWith.UPI,
        val source: ExpenseSource = ExpenseSource.SMS,
        val app: PaymentApp? = null,
        val message: String? = null,
    ) {
        /** The day it came in. */
        val day: LocalDate get() = at.toLocalDate()

        /** It as Expense detail shows it: an income when [category] is one, else plain money in (category Other). */
        fun details(status: ExpenseStatus = ExpenseStatus.ADDED): ExpenseDetails = ExpenseDetails(
            source = source,
            status = status,
            direction = Direction.CREDIT,
            merchant = payer,
            amountMinor = amountMinor,
            currency = currency,
            category = category ?: Category.OTHER,
            scope = ExpenseScope.ME,
            note = null,
            time = PaymentTime(at = at, today = today),
            account = account,
            paidWith = paidWith,
            originalMessage = message,
            month = YearMonth.from(at),
            app = app,
            readAt = at.takeIf { app != null },
        )
    }

    /** 1 Nov 10:02: ₹85,000 by NEFT, the bank's message says "SALARY NOV 2026": counted by itself as Salary. */
    val bluepeak = MoneyIn(
        id = 801,
        payer = "Bluepeak Software Pvt Ltd",
        amountMinor = 8_500_000,
        category = Category.SALARY,
        at = LocalDateTime.of(2026, 11, 1, 10, 2),
        account = hdfcBank,
        paidWith = PaidWith.BANK_TRANSFER,
        message = "Rs 85000.00 credited to A/c XX4521 by NEFT from BLUEPEAK SOFTWARE PVT LTD, SALARY NOV 2026, on 01-11-26. " +
            "Ref N305260011842",
    )

    /** Today 9:05: ₹12,000 by IMPS; the message prints IMPS and the name only, so Home asks (I 261, I 283). */
    val lumen = MoneyIn(
        id = 802,
        payer = "Lumen Design Studio LLP",
        amountMinor = 1_200_000,
        at = LocalDateTime.of(2026, 11, 16, 9, 5),
        account = hdfcBank,
        paidWith = PaidWith.BANK_TRANSFER,
        message = "Rs 12000.00 credited to A/c XX4521 by IMPS from LUMEN DESIGN STUDIO LLP on 16-11-26. IMPS Ref 632009051207",
    )

    /** 14 Nov 19:05: ₹800 by UPI from a person: plain money in (I 285; E 143's row). */
    val priya = MoneyIn(
        id = 803,
        payer = "Priya Nair",
        amountMinor = 80_000,
        at = LocalDateTime.of(2026, 11, 14, 19, 5),
        account = hdfcBank,
        message = "Rs 800.00 credited to A/c XX4521 from VPA priya.nair@oksbi on 14-11-26. UPI Ref 631819052214",
    )

    /** 15 Nov 14:20: ₹1,499 the message calls a refund (I 287). */
    val amazon = MoneyIn(
        id = 804,
        payer = "Amazon",
        amountMinor = 149_900,
        at = LocalDateTime.of(2026, 11, 15, 14, 20),
        account = hdfcBank,
        message = "Rs 1499.00 credited to A/c XX4521 from VPA amazonrefunds@apl as refund for order 402-7781 on 15-11-26. " +
            "UPI Ref 631914220567",
    )

    /** 15 Nov 18:12: ₹5,000 read from a Gmail notification of a bank's email (I 295). */
    val neha = MoneyIn(
        id = 805,
        payer = "Neha Kapoor",
        amountMinor = 500_000,
        at = LocalDateTime.of(2026, 11, 15, 18, 12),
        account = hdfcBank,
        app = gmail,
    )

    /** 10 Nov 8:40: ₹3,000 "paid you" in a Google Pay notification, counted as Pocket money by the person's rule (I 290). */
    val sunita = MoneyIn(
        id = 806,
        payer = "Sunita Sharma",
        amountMinor = 300_000,
        category = Category.POCKET_MONEY,
        at = LocalDateTime.of(2026, 11, 10, 8, 40),
        app = googlePay,
    )

    /** Today 9:30: ₹2,000 typed, Pocket money, UPI (I 266 to I 274, I 291). */
    val momToday = MoneyIn(
        id = 807,
        payer = "Mom",
        amountMinor = 200_000,
        category = Category.POCKET_MONEY,
        at = LocalDateTime.of(2026, 11, 16, 9, 30),
        source = ExpenseSource.MANUAL,
    )

    /** 3 Nov: the same typed pocket money on the manual mode frames. */
    val momManual = momToday.copy(id = 808, at = LocalDateTime.of(2026, 11, 3, 9, 30))

    /** 12 Nov: $1,200.00 typed, Other income, Bank: the dollar frames' income. */
    val harborLabs = MoneyIn(
        id = 809,
        payer = "Harbor Labs",
        amountMinor = 120_000,
        currency = "USD",
        category = Category.OTHER_INCOME,
        at = LocalDateTime.of(2026, 11, 12, 11, 0),
        paidWith = PaidWith.BANK_TRANSFER,
        source = ExpenseSource.MANUAL,
    )

    /** November's income on every rupee frame: Bluepeak's salary, "+₹85,000". */
    const val NOVEMBER_INCOME_MINOR: Long = 8_500_000

    /** After "Add income" of Mom's ₹2,000 (I 274 on): "+₹87,000". */
    const val NOVEMBER_INCOME_AFTER_MOM_MINOR: Long = 8_700_000

    /** Manual mode's income: "+₹2,000". */
    const val MANUAL_INCOME_MINOR: Long = 200_000

    /** The dollar frames' income from 12 Nov: "+$1,200.00". */
    const val DOLLAR_INCOME_MINOR: Long = 120_000

    /** November's spending on the rupee frames, which income never changes: "₹18,240". */
    const val NOVEMBER_SPENT_MINOR: Long = 1_824_000

    // Money in's page and the income page (Expense detail).

    private fun page(details: ExpenseDetails) = ExpenseDetailUiState.Shown(details = details, edit = null, confirmingDelete = false)

    /** I 283 "Money in's page with Count as income": Lumen's ₹12,000, the card after the rows, E's buttons. */
    val detailCountable: ExpenseDetailUiState.Shown = page(lumen.details()).copy(borrowable = true, countable = true)

    /** The page behind I 284b: the same money in from a message that names nobody, so its From row says "No name". */
    val detailNoPayer: ExpenseDetailUiState.Shown = detailCountable.copy(
        details = detailCountable.details.copy(
            merchant = null,
            originalMessage = "Rs 12000.00 credited to A/c XX4521 by IMPS on 16-11-26. IMPS Ref 631984027755",
        ),
    )

    /** I 288 "Counted: the page as income": after I 284, the bar with Undo, "You chose every time from …". */
    val detailCounted: ExpenseDetailUiState.Shown = page(lumen.copy(category = Category.SALARY).details()).copy(
        income = IncomeInfo(IncomeReason.PAYER_RULE, canStop = true),
        incomeBar = IncomeBar(counted = true, everyTime = true),
    )

    /** I 288 without Every time (not drawn): "+₹12,000 is in November's income." and "Counted as income." */
    val detailCountedOnce: ExpenseDetailUiState.Shown = detailCounted.copy(
        income = IncomeInfo(IncomeReason.COUNTED, canStop = true),
        incomeBar = IncomeBar(counted = true, everyTime = false),
    )

    /** I 289 "Income's page, counted by itself": Bluepeak's salary, "The bank's message says salary." */
    val detailCountedByItself: ExpenseDetailUiState.Shown =
        page(bluepeak.details()).copy(income = IncomeInfo(IncomeReason.SALARY_WORDS, canStop = true))

    /** I 290 "Income's page from a notification, by your rule": Sunita's ₹3,000; INCOME wins over FROM A NOTIFICATION. */
    val detailFromNotification: ExpenseDetailUiState.Shown =
        page(sunita.details()).copy(income = IncomeInfo(IncomeReason.PAYER_RULE, canStop = true))

    /** I 291 "Income's page, typed by hand": Mom's ₹2,000; "Delete income" alone. */
    val detailTyped: ExpenseDetailUiState.Shown =
        page(momToday.details()).copy(income = IncomeInfo(IncomeReason.TYPED, canStop = false))

    /** I 291c "Income's page, no name": the same income typed without "From": the From row says "No name". */
    val detailTypedNoName: ExpenseDetailUiState.Shown = detailTyped.copy(details = detailTyped.details.copy(merchant = null))

    /** I 292 "Not income? (asked)": over Bluepeak's page, the switch off. */
    val detailNotIncomeAsked: ExpenseDetailUiState.Shown =
        detailCountedByItself.copy(notIncome = NotIncomeAsk(canStop = true, stop = false))

    /** I 292 with the switch on (not drawn). */
    val detailNotIncomeAskedStop: ExpenseDetailUiState.Shown =
        detailCountedByItself.copy(notIncome = NotIncomeAsk(canStop = true, stop = true))

    /** I 292 for a typed income's shape of question (not drawn: no payer to stop; only reached for a read income from an email). */
    val detailNotIncomeAskedNoSwitch: ExpenseDetailUiState.Shown = page(neha.copy(category = Category.GIFT).details()).copy(
        income = IncomeInfo(IncomeReason.COUNTED, canStop = false),
        notIncome = NotIncomeAsk(canStop = false),
    )

    /** After "Not income" (I 292's result, not drawn as a frame): plain money in again, "Not counted as income" with Undo. */
    val detailNotCounted: ExpenseDetailUiState.Shown = page(bluepeak.copy(category = null).details()).copy(
        borrowable = true,
        countable = true,
        incomeBar = IncomeBar(counted = false),
    )

    /** I 293 "Income's page in edit (typed)": Mom's ₹2,000, the amount, "Where did it come from?", the five chips. */
    val detailEditTyped: ExpenseDetailUiState.Shown = detailTyped.copy(
        edit = ExpenseEdit(
            amountText = "2000",
            amountError = false,
            payee = "Mom",
            note = "",
            scope = ExpenseScope.ME,
            category = Category.POCKET_MONEY,
            saving = false,
        ),
    )

    /** I 293 for a read income (not drawn): the amount is the bank's and is not a field. */
    val detailEditRead: ExpenseDetailUiState.Shown = detailCountedByItself.copy(
        edit = ExpenseEdit(
            amountText = null,
            amountError = false,
            payee = bluepeak.payer,
            note = "",
            scope = ExpenseScope.ME,
            category = Category.SALARY,
            saving = false,
        ),
    )

    /** I 294 "Delete this income? (asked)": over Mom's page. */
    val detailDeleteAsked: ExpenseDetailUiState.Shown = detailTyped.copy(confirmingDelete = true)

    /** I 294 for a read income (not drawn): "… The bank message stays on your phone." */
    val detailDeleteAskedRead: ExpenseDetailUiState.Shown = detailCountedByItself.copy(confirmingDelete = true)

    /** I 294, after (not drawn as a frame): "Not counted" / "Deleted. It is listed under Ignored in Activity."; "Count it again". */
    val detailDeleted: ExpenseDetailUiState.Shown = page(momToday.details(status = ExpenseStatus.IGNORED))

    /** I 295's page under the sheet: Neha's ₹5,000 read from a Gmail notification; "Delete expense" only. */
    val detailFromEmail: ExpenseDetailUiState.Shown = page(neha.details()).copy(countable = true)

    /** A dollar income's page (not drawn): Harbor Labs' $1,200.00, typed. */
    val detailDollars: ExpenseDetailUiState.Shown =
        page(harborLabs.details()).copy(income = IncomeInfo(IncomeReason.TYPED, canStop = false))

    // The Count as income sheet.

    private fun sheet(moneyIn: MoneyIn, category: Category?, everyTime: Boolean, vararg lines: IncomeSheetLine) =
        CountAsIncomeUiState.Shown(
            amountMinor = moneyIn.amountMinor,
            currency = moneyIn.currency,
            payer = moneyIn.payer,
            day = moneyIn.day,
            today = today,
            category = category,
            showsEveryTime = true,
            everyTime = everyTime,
            lines = lines.toList(),
        )

    /** I 284 "Count as income: Salary, Every time on": Lumen's ₹12,000. */
    val sheetSalary: CountAsIncomeUiState.Shown = sheet(lumen, Category.SALARY, everyTime = true)

    /** I 285 "Count as income: a person, Gift": Priya's ₹800 after Gift was tapped; Every time off. */
    val sheetGift: CountAsIncomeUiState.Shown = sheet(priya, Category.GIFT, everyTime = false)

    /** I 285's variant (not drawn): nothing chosen and "Count as income" tapped. */
    val sheetNothingChosen: CountAsIncomeUiState.Shown = sheet(priya, category = null, everyTime = false).copy(error = true)

    /** I 286 "Count as income: typed already": Bluepeak's ₹85,000 while ₹85,000 was typed by hand on 1 Nov. */
    val sheetTypedAlready: CountAsIncomeUiState.Shown = sheet(
        bluepeak,
        Category.SALARY,
        everyTime = true,
        IncomeSheetLine.TypedAlready(amountMinor = 8_500_000, currency = "INR", day = LocalDate.of(2026, 11, 1)),
    )

    /** I 287 "Count as income: looks like a refund": Amazon's ₹1,499, nothing chosen. */
    val sheetRefund: CountAsIncomeUiState.Shown = sheet(amazon, category = null, everyTime = false, IncomeSheetLine.Refund)

    /** I 295 "Count as income from an email": Neha's ₹5,000; no Every time row. */
    val sheetEmail: CountAsIncomeUiState.Shown =
        sheet(neha, category = null, everyTime = false, IncomeSheetLine.Email).copy(showsEveryTime = false)

    /** The own-account line (not drawn): money from "Arjun Sharma" while the person is Arjun. */
    val sheetOwnAccount: CountAsIncomeUiState.Shown = sheet(
        lumen.copy(payer = "Arjun Sharma", amountMinor = 2_500_000),
        category = null,
        everyTime = false,
        IncomeSheetLine.OwnAccount,
    )

    /**
     * I 284b, money in that names nobody: "+₹12,000 · Today", no Every time row, and nothing chosen, as no name tells a
     * salary. It is over [detailNoPayer].
     */
    val sheetNoPayer: CountAsIncomeUiState.Shown =
        sheet(lumen, category = null, everyTime = false).copy(payer = null, showsEveryTime = false)

    /** A dollar money in (not drawn): "+$1,200.00 from Harbor Labs · 12 Nov". */
    val sheetDollars: CountAsIncomeUiState.Shown = sheet(harborLabs, Category.OTHER_INCOME, everyTime = false)

    // Choose category on an income.

    /** I 296 "Choose category on an income": the five income categories, Salary current, the line under them. */
    val chooseCategory = ChooseCategoryUiState(
        current = CategoryChoice(Category.SALARY),
        choices = Category.income,
        income = true,
        canBeNotIncome = true,
    )

    /** The same for an income typed by hand (not drawn): its page has no "Not income", so no line under the list. */
    val chooseCategoryTyped = chooseCategory.copy(current = CategoryChoice(Category.POCKET_MONEY), canBeNotIncome = false)
}
