package com.expenses.app.ui.screens.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.CannotLend
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityContent
import com.expenses.app.ui.screens.activity.ActivityDate
import com.expenses.app.ui.screens.activity.ActivityDay
import com.expenses.app.ui.screens.activity.ActivityFilter
import com.expenses.app.ui.screens.activity.ActivityFound
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.ActivitySamples
import com.expenses.app.ui.screens.activity.ActivitySearch
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.home.DetectedPayment
import com.expenses.app.ui.screens.home.HomeContent
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.home.SeenAt
import com.expenses.app.ui.screens.month.MonthLent
import com.expenses.app.ui.screens.month.MonthSamples
import com.expenses.app.ui.screens.month.MonthUiState
import com.expenses.app.ui.screens.payment.AddToExpensesUiState
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.ExpenseDetails
import com.expenses.app.ui.screens.payment.LentInfo
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.screens.review.ReviewPaymentsSamples
import com.expenses.app.ui.screens.review.ReviewPaymentsUiState
import com.expenses.app.ui.screens.split.CannotSplitReason
import com.expenses.app.ui.screens.split.SplitUiState
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * Sample states of money lent to friends, part A (design/spec/v0.4.0 A 00 to A 22), with the design's data: Monday 16
 * Nov 2026, ₹2,500 paid by UPI to "Priya Nair" from HDFC Bank ••4521 at 9:12; Rahul still owes ₹6,500 and Kiran has
 * paid back everything. For previews.
 */
object LendSamples {
    private val today = LocalDate.of(2026, 11, 16)
    private val november = YearMonth.of(2026, 11)
    private val nineTwelve = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 9, 12), today = today)
    private val hdfcBank = PaymentAccount(name = "HDFC", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null)

    /** The bank's SMS of the sample payment, as the design prints it under ORIGINAL MESSAGE. */
    private const val PRIYA_SMS = "Rs 2,500.00 debited from A/c XX4521 to VPA priyanair@okaxis on 16-11-26. UPI Ref 632011458821"

    private val header = LendHeader(
        amountMinor = 250_000,
        time = nineTwelve,
        account = hdfcBank,
        paidWith = PaidWith.UPI,
        payee = "Priya Nair",
    )

    private val priya = PickerRow(
        key = "k:priya",
        name = "Priya",
        initial = "P",
        avatarColor = AvatarColor.Pink,
        line = PickerLine.MatchesPayment,
        chosen = true,
    )
    private val rahul = PickerRow(
        key = "p:1",
        name = "Rahul",
        initial = "R",
        avatarColor = AvatarColor.Green,
        line = PickerLine.StillOut(650_000),
        chosen = false,
    )
    private val kiran = PickerRow(
        key = "p:2",
        name = "Kiran",
        initial = "K",
        avatarColor = AvatarColor.Blue,
        line = PickerLine.PaidBack,
        chosen = false,
    )

    /** A 06 "Lent to a friend": Priya, whom the payment names, chosen; Rahul and Kiran lent to before. */
    val lendForm: LendPaymentUiState.Form = LendPaymentUiState.Form(
        header = header,
        picker = PersonPickerState(query = "", rows = listOf(priya, rahul, kiran)),
        note = "",
    )

    /** A 07 "Lent to a friend (typing a new name)": "Sneha", nobody has it, so "Add “Sneha”" is first and chosen. */
    val lendTypingNewName: LendPaymentUiState.Form = lendForm.copy(
        picker = PersonPickerState(query = "Sneha", rows = emptyList(), newName = "Sneha", newChosen = true),
    )

    /** A 08 "Lent to a friend (nobody known yet)": signed out, the first loan: no people to list. */
    val lendNobodyYet: LendPaymentUiState.Form = lendForm.copy(
        picker = PersonPickerState(query = "", rows = emptyList(), nobodyYet = true),
    )

    /** A 09 "Lent to a friend (nobody chosen)": Priya is a friend from the groups, so nobody was chosen first. */
    val lendNobodyChosen: LendPaymentUiState.Form = lendForm.copy(
        picker = PersonPickerState(
            query = "",
            rows = listOf(priya.copy(line = PickerLine.FromGroups, chosen = false), rahul, kiran),
        ),
        showError = true,
        refusedSubmits = 1,
    )

    /** A 10 "Lent to a friend (note typed)": Rahul chosen, the note "For the trip". */
    val lendNoteTyped: LendPaymentUiState.Form = lendForm.copy(
        picker = PersonPickerState(query = "", rows = listOf(priya.copy(chosen = false), rahul.copy(chosen = true), kiran)),
        note = "For the trip",
    )

    /** A 12 "Nothing to mark here": the payment was split meanwhile. */
    val lendCannot: LendPaymentUiState = LendPaymentUiState.Cannot(CannotLend.SPLIT)

    /** A 13 "Lent (result)": "Lent to Priya", ₹2,500 left out of November, Priya's row "+₹2,500". */
    val loanAdded: LoanAddedUiState = LoanAddedUiState.Shown(
        name = "Priya",
        initial = "P",
        avatarColor = AvatarColor.Pink,
        amountMinor = 250_000,
        month = november,
        stillOutMinor = 250_000,
    )

    private val priyaDetails = ExpenseDetails(
        source = ExpenseSource.SMS,
        status = ExpenseStatus.ADDED,
        direction = Direction.DEBIT,
        merchant = "Priya Nair",
        amountMinor = 250_000,
        currency = "INR",
        category = Category.OTHER,
        scope = ExpenseScope.ME,
        note = null,
        time = nineTwelve,
        account = hdfcBank,
        paidWith = PaidWith.UPI,
        originalMessage = PRIYA_SMS,
        month = november,
    )

    /** A 04 "Expense detail (added, Lent to a friend)": "Lent to a friend" beside "Delete expense". */
    val detailAdded: ExpenseDetailUiState = ExpenseDetailUiState.Shown(
        details = priyaDetails,
        edit = null,
        confirmingDelete = false,
        lendable = true,
    )

    /** A 05 "Expense detail (ignored, Lent to a friend)": under "Count it again". */
    val detailIgnored: ExpenseDetailUiState = ExpenseDetailUiState.Shown(
        details = priyaDetails.copy(status = ExpenseStatus.IGNORED),
        edit = null,
        confirmingDelete = false,
        lendable = true,
    )

    private val priyaLoan = LentInfo(
        loanId = 4,
        friend = "Priya",
        status = LoanStatus.NOT_REPAID,
        amountMinor = 250_000,
        outMinor = 250_000,
        before = ExpenseStatus.DETECTED,
        repayments = 0,
    )

    /** A 14 "Expense detail (lent)": no Edit, the loan's row, "Not lent". */
    val detailLent: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
        details = priyaDetails.copy(status = ExpenseStatus.LENT),
        edit = null,
        confirmingDelete = false,
        lent = priyaLoan,
    )

    /** Not drawn: A 14 for Rahul's ₹5,000 of 12 Nov, ₹2,000 back ("₹3,000 of ₹5,000 still out"). */
    val detailLentPartRepaid: ExpenseDetailUiState.Shown = detailLent.copy(
        details = priyaDetails.copy(status = ExpenseStatus.LENT, merchant = "Rahul Menon", amountMinor = 500_000, note = "Bike repair"),
        lent = priyaLoan.copy(friend = "Rahul", status = LoanStatus.PART_REPAID, amountMinor = 500_000, outMinor = 300_000, repayments = 1),
    )

    /** A 15 "Expense detail (not lent, asked)": the waiting text. */
    val detailNotLentAsked: ExpenseDetailUiState = detailLent.copy(confirmingNotLent = true)

    /** Not drawn: A 15 for an added payment with one repayment ("...counts in November again. Its 1 repayment..."). */
    val detailNotLentAskedAdded: ExpenseDetailUiState = detailLentPartRepaid.copy(
        lent = detailLentPartRepaid.lent?.copy(before = ExpenseStatus.ADDED),
        confirmingNotLent = true,
    )

    /** The lent payment's row, as Activity, Home and Month view list it (A 16). */
    val lentRow: ActivityItem = ActivityItem(
        id = ActivityItemId.Expense(40),
        title = "Priya Nair",
        icon = AppIcon.Cash,
        amountPaise = 250_000,
        detail = ActivityItemDetail.Lent(friend = "Priya", paidWith = PaidWithLabel.Method(PaidWith.UPI)),
    )

    /** A 00 "Home (payment waiting)": "₹2,500 to Priya Nair" with "Lent to a friend" under Add, Split and Ignore. */
    val homeWaiting: HomeUiState = HomeSamples.detectedWithRing.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(
            content = content.copy(
                detected = DetectedPayment(
                    id = 40,
                    merchant = "Priya Nair",
                    payeeWording = PayeeWording.TO,
                    amountMinor = 250_000,
                    accountLast4 = "4521",
                    seenAt = SeenAt.Now,
                    lastSplitWith = null,
                    othersWaiting = 0,
                ),
            ),
        )
    }

    /** A 01 "Home (several waiting)": the same with "Review all 14" under it. */
    val homeSeveralWaiting: HomeUiState = homeWaiting.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(content = content.copy(detected = content.detected?.copy(othersWaiting = 13)))
    }

    /** A 17 "Home (Latest with a lent row)": nothing waits; the lent row first under LATEST. */
    val homeLatestLent: HomeUiState = HomeSamples.cardBills.let { home ->
        val content = home.content as HomeContent.Tracking
        val uber = ActivityItem(
            id = ActivityItemId.Expense(23),
            title = "Uber",
            icon = AppIcon.Car,
            amountPaise = 18_600,
            detail = ActivityItemDetail.Personal(Category.TRAVEL, PaidWithLabel.Method(PaidWith.UPI)),
        )
        home.copy(
            cardBills = emptyList(),
            ringAmounts = HomeSamples.monthRing.ringAmounts,
            content = content.copy(latest = listOf(lentRow) + content.latest + uber),
        )
    }

    /** A 16 "Activity (lent and paid back rows)": the lent row first under TODAY; the tiles do not change. */
    val activityLent: ActivityUiState = ActivitySamples.default.let { activity ->
        val days = (activity.content as ActivityContent.Days).days
        activity.copy(
            content = ActivityContent.Days(
                selectedFilter = ActivityFilter.All,
                days = listOf(days.first().copy(items = listOf(lentRow) + days.first().items)) + days.drop(1),
            ),
        )
    }

    /** A 21 "Activity search (a lent payment found)": "priya" finds the lent row, which adds nothing to the total. */
    val activitySearchLent: ActivityUiState = ActivitySamples.default.copy(
        content = ActivityContent.Days(
            selectedFilter = ActivityFilter.All,
            days = listOf(ActivityDay(ActivityDate.Today, listOf(lentRow))),
        ),
        search = ActivitySearch(query = "priya", found = ActivityFound(count = 1, countedPaise = 0)),
    )

    /** A 18 "Month view (lent, not counted)": Card bill, then "Lent · 2 payments · ₹7,500", the lent row in Today. */
    val monthLent: MonthUiState = MonthSamples.cardBill.let { month ->
        month.copy(
            lent = MonthLent(count = 2, totalMinor = 750_000),
            days = month.days.map { if (it.date == ActivityDate.Today) it.copy(items = listOf(lentRow) + it.items) else it },
        )
    }

    /** A 19 "Review payments (all sorted, one lent)": Added 11, Ignored 2, Lent 1. */
    val reviewSortedLent: ReviewPaymentsUiState.Sorted = ReviewPaymentsSamples.sorted.copy(addedCount = 11, lentCount = 1)

    /** A 02 "Review payments (Lent in the footer)": the Priya Nair payment on the stack, Ignore, Lent and Add. */
    val reviewLendable: ReviewPaymentsUiState.Reviewing = ReviewPaymentsSamples.reviewing.let { review ->
        review.copy(
            card = review.card.copy(
                id = 40,
                amountMinor = 250_000,
                payee = "Priya Nair",
                time = nineTwelve,
                account = hdfcBank,
                paidWith = PaidWith.UPI,
                category = Category.OTHER,
                lendable = true,
            ),
        )
    }

    /** A 03 "Add to expenses (Lent to a friend)": the Priya Nair payment, Other, Just me, no note. */
    val addToExpenses: AddToExpensesUiState = AddToExpensesUiState.Form(
        amountMinor = 250_000,
        time = nineTwelve,
        account = hdfcBank,
        paidWith = PaidWith.UPI,
        payee = "Priya Nair",
        category = Category.OTHER,
        scope = ExpenseScope.ME,
        note = "",
        alwaysThisCategory = false,
        month = november,
        saving = false,
    )

    /** A 22 "Split it (lent payment)": "This payment is marked as lent, so it is not split." */
    val splitLent: SplitUiState = SplitUiState.CannotSplit(CannotSplitReason.LENT)

    /** A 20 "Add to expenses (already sorted, lent)". */
    val addToExpensesLent: AddToExpensesUiState = AddToExpensesUiState.AlreadySorted(expenseId = 40, added = false, lent = true)
}
