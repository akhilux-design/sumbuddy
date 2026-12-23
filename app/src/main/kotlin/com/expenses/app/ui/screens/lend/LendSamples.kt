package com.expenses.app.ui.screens.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.BorrowRefusal
import com.expenses.app.lend.CannotLend
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.MatchReason
import com.expenses.app.lend.Overall
import com.expenses.app.lend.PayBackFace
import com.expenses.app.lend.PayBackHint
import com.expenses.app.lend.PayBackRefusal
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
import com.expenses.app.ui.screens.home.LentEntry
import com.expenses.app.ui.screens.home.SeenAt
import com.expenses.app.ui.screens.home.WhatsNew040
import com.expenses.app.ui.screens.home.WhatsNewBar
import com.expenses.app.ui.screens.month.MonthLent
import com.expenses.app.ui.screens.month.MonthSamples
import com.expenses.app.ui.screens.month.MonthUiState
import com.expenses.app.ui.screens.payment.AddToExpensesUiState
import com.expenses.app.ui.screens.payment.BorrowedInfo
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.ExpenseDetails
import com.expenses.app.ui.screens.payment.GaveBackExtra
import com.expenses.app.ui.screens.payment.GaveBackInfo
import com.expenses.app.ui.screens.payment.LentInfo
import com.expenses.app.ui.screens.payment.PaidBackInfo
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.screens.review.ReviewPaymentsSamples
import com.expenses.app.ui.screens.review.ReviewPaymentsUiState
import com.expenses.app.ui.screens.split.CannotSplitReason
import com.expenses.app.ui.screens.settle.OwedFor
import com.expenses.app.ui.screens.split.SplitUiState
import com.expenses.app.ui.screens.you.YouLent
import com.expenses.app.ui.screens.you.YouSamples
import com.expenses.app.ui.screens.you.YouUiState
import com.expenses.app.ui.screens.you.YouUpdate
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * Sample states of money lent to friends, parts A to D (design/spec/README.md, "0.4.0 merged": A 00 to A 22, B 31 to B
 * 46, C 50 to C 80), with the design's data: Monday 16 Nov 2026, ₹2,500 paid by UPI to "Priya Nair" from HDFC Bank
 * ••4521 at 9:12; Rahul still owes ₹6,500 (₹5,000 Bike repair of 12 Nov, ₹1,500 Concert tickets of 14 Nov) and Kiran
 * has paid back everything; in part B Rahul's ₹2,000 arrives. 1.0.0 part E1 (build/keep/v1.0.0/spec-E.md E 100 to
 * E 111): Sneha Rao's ₹3,000 of 2 Nov 18:30 and Rahul Menon's ₹1,000 of today 8:15, marked as borrowed. Part E2 (E 115
 * to E 120): ₹3,000 paid to Sneha Rao today at 9:12 gives it back. For previews.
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
    val homeWaiting: HomeUiState = HomeSamples.default.let { home ->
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
            content = content.copy(latest = listOf(lentRow) + content.latest + uber),
        )
    }

    /** Rahul's ₹2,000 marked as paying back his loan, as Activity, Home and Month view list it (A 16, part B). */
    val paidBackRow: ActivityItem = ActivityItem(
        id = ActivityItemId.Expense(41),
        title = "Rahul Menon",
        icon = AppIcon.Cash,
        amountPaise = 200_000,
        detail = ActivityItemDetail.PaidBack(friend = "Rahul", paidWith = PaidWithLabel.Method(PaidWith.UPI)),
    )

    /** A 16 "Activity (lent and paid back rows)": the lent and the paid back rows first under TODAY; the tiles do not change. */
    val activityLent: ActivityUiState = ActivitySamples.default.let { activity ->
        val days = (activity.content as ActivityContent.Days).days
        activity.copy(
            content = ActivityContent.Days(
                selectedFilter = ActivityFilter.All,
                days = listOf(days.first().copy(items = listOf(lentRow, paidBackRow) + days.first().items)) + days.drop(1),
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

    // ---- Part B: money in marked as repaid (design/spec/README.md, "0.4.0 merged": B 31 to B 46). Rahul's ₹2,000
    // arrives on 16 Nov. ----

    private val nov12 = LocalDate.of(2026, 11, 12)
    private val nov14 = LocalDate.of(2026, 11, 14)

    private fun moneyIn(amountMinor: Long) = MoneyInHeader(
        amountMinor = amountMinor,
        accountName = "HDFC Bank",
        accountLast4 = "4521",
        minutesAgo = 0,
        today = today,
    )

    private val rahulBike = LoanFace(
        loanId = 11,
        friend = "Rahul",
        initial = "R",
        avatarColor = AvatarColor.Green,
        amountMinor = 500_000,
        lentOn = nov12,
        outMinor = 500_000,
        personId = 1,
    )

    /** B 31 "Money received (a loan, part)": ₹2,000 from Rahul Menon, his ₹5,000 of 12 Nov becomes Part repaid. */
    val repaidPart: RepaidMatchUiState.Shown = RepaidMatchUiState.Shown(
        header = moneyIn(200_000),
        step = RepaidStep.Question(rahulBike, MatchReason.SAME_NAME, "Rahul Menon", RepaidOutcome.StillOut(300_000)),
    )

    /** B 32 "Money received (a loan, in full)": ₹2,500, the amount Priya still owes; the name was unclear. */
    val repaidInFull: RepaidMatchUiState.Shown = RepaidMatchUiState.Shown(
        header = moneyIn(250_000),
        step = RepaidStep.Question(
            LoanFace(14, "Priya", "P", AvatarColor.Pink, 250_000, today, 250_000, personId = 3),
            MatchReason.SAME_AMOUNT,
            "PRIYA N",
            RepaidOutcome.InFull,
        ),
    )

    /** B 33 "Money received (more than the loan)": ₹6,000 from Rahul, ₹1,000 of it to his loan of 14 Nov. */
    val repaidSpread: RepaidMatchUiState.Shown = RepaidMatchUiState.Shown(
        header = moneyIn(600_000),
        step = RepaidStep.Question(
            rahulBike,
            MatchReason.SAME_NAME,
            "Rahul Menon",
            RepaidOutcome.Spread(listOf(PartFace(500_000, nov12), PartFace(100_000, nov14))),
        ),
    )

    /** B 34 "Money received (more than everything)": ₹7,000 from Rahul, who owed ₹6,500. */
    val repaidLeftOver: RepaidMatchUiState.Shown = RepaidMatchUiState.Shown(
        header = moneyIn(700_000),
        step = RepaidStep.Question(rahulBike, MatchReason.SAME_NAME, "Rahul Menon", RepaidOutcome.LeftOver("Rahul", 650_000, 50_000)),
    )

    /** B 35 "Money received (a loan or a group)": ₹1,200 from Rahul, who has a loan open and owes ₹1,200 in Flat 302. */
    val repaidLoanOrGroup: RepaidMatchUiState.Shown = RepaidMatchUiState.Shown(
        header = moneyIn(120_000),
        step = RepaidStep.LoanOrGroup(
            sameFriend = "Rahul",
            loanFriend = "Rahul",
            loanFriends = 1,
            loanOwedMinor = 650_000,
            groupFriend = "Rahul",
            groupOwedMinor = 120_000,
            owedFor = OwedFor.Group("Flat 302"),
            chosen = RepaidSide.LOAN,
            samePersonId = 1,
        ),
    )

    private val openLoans = listOf(
        LoanOption(11, "Rahul", 500_000, nov12, "Bike repair", 500_000),
        LoanOption(12, "Rahul", 150_000, nov14, "Concert tickets", 150_000),
        LoanOption(14, "Priya", 250_000, today, null, 250_000),
    )

    /** B 36 "Money received (who paid you back?)": ₹1,000, one card per open loan, Rahul's ₹5,000 chosen. */
    val repaidChoose: RepaidMatchUiState.Shown = RepaidMatchUiState.Shown(
        header = moneyIn(100_000),
        step = RepaidStep.Choose(openLoans, chosenLoanId = 11),
    )

    /** B 38 "Money received (who paid you back?, none chosen)": "Choose a loan." above the buttons. */
    val repaidChooseNone: RepaidMatchUiState.Shown = repaidChoose.copy(
        step = RepaidStep.Choose(openLoans, chosenLoanId = null, showError = true),
        refusedSubmits = 1,
    )

    /** B 37 "Money received (nothing to mark)". */
    val repaidNothing: RepaidMatchUiState = RepaidMatchUiState.NothingToMark

    /** B 39 "Paid back (result, in full)": Priya's ₹2,500 of 16 Nov. */
    val paidBackInFull: LoanRepaidUiState.Shown = LoanRepaidUiState.Shown(
        friend = "Priya",
        initial = "P",
        avatarColor = AvatarColor.Pink,
        placedMinor = 250_000,
        allRepaid = true,
        line = RepaidLine.InFull(250_000, today),
        leftoverMinor = 0,
        stillOutMinor = 0,
        today = today,
    )

    /** B 40 "Paid back (result, part)": ₹2,000 back from Rahul; he still owes ₹4,500. */
    val paidBackPart: LoanRepaidUiState.Shown = LoanRepaidUiState.Shown(
        friend = "Rahul",
        initial = "R",
        avatarColor = AvatarColor.Green,
        placedMinor = 200_000,
        allRepaid = false,
        line = RepaidLine.StillOut(300_000, 500_000, nov12),
        leftoverMinor = 0,
        stillOutMinor = 450_000,
        today = today,
    )

    /** B 44 "Paid back (result, two loans)": ₹6,000 back from Rahul over two loans; he still owes ₹500. */
    val paidBackTwoLoans: LoanRepaidUiState.Shown = paidBackPart.copy(
        placedMinor = 600_000,
        line = RepaidLine.Spread(listOf(PartFace(500_000, nov12), PartFace(100_000, nov14))),
        stillOutMinor = 50_000,
    )

    /** B 45 "Paid back (result, money left over)": ₹7,000 repays both of Rahul's loans; ₹500 stays as money in. */
    val paidBackLeftOver: LoanRepaidUiState.Shown = paidBackPart.copy(
        placedMinor = 650_000,
        allRepaid = true,
        line = RepaidLine.Spread(listOf(PartFace(500_000, nov12), PartFace(150_000, nov14))),
        leftoverMinor = 50_000,
        stillOutMinor = 0,
    )

    private val rahulMoneyIn = ExpenseDetails(
        source = ExpenseSource.SMS,
        status = ExpenseStatus.ADDED,
        direction = Direction.CREDIT,
        merchant = "Rahul Menon",
        amountMinor = 200_000,
        currency = "INR",
        category = Category.OTHER,
        scope = ExpenseScope.ME,
        note = null,
        time = nineTwelve,
        account = hdfcBank,
        paidWith = PaidWith.UPI,
        originalMessage = "Rs 2000.00 credited to A/c XX4521 from VPA rk.menon@okaxis on 16-11-26",
        month = november,
    )

    /** B 41 "Expense detail (money in, can be marked)": "Mark as repaid", then "Delete expense". */
    val detailMoneyInMarkable: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
        details = rahulMoneyIn,
        edit = null,
        confirmingDelete = false,
        canMarkRepaid = true,
    )

    /** B 42 "Expense detail (money in, a repayment)": "Rahul paid you back" / "₹2,000 of the ₹5,000 lent on 12 Nov". */
    val detailMoneyInRepayment: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
        details = rahulMoneyIn,
        edit = null,
        confirmingDelete = false,
        paidBack = PaidBackInfo(friend = "Rahul", personId = 1, placedMinor = 200_000, loans = 1, loanId = 11, loanMinor = 500_000, lentOn = nov12),
    )

    /** B 43 "Expense detail (not a repayment, asked)". */
    val detailNotRepaymentAsked: ExpenseDetailUiState.Shown = detailMoneyInRepayment.copy(confirmingNotRepayment = true)

    /** B 46 "Expense detail (money in, repays two loans)": ₹6,000 for 2 loans; the row opens Rahul's page. */
    val detailMoneyInTwoLoans: ExpenseDetailUiState.Shown = detailMoneyInRepayment.copy(
        details = rahulMoneyIn.copy(
            amountMinor = 600_000,
            originalMessage = "Rs 6000.00 credited to A/c XX4521 from VPA rk.menon@okaxis on 16-11-26",
        ),
        paidBack = detailMoneyInRepayment.paidBack?.copy(placedMinor = 600_000, loans = 2),
    )

    // ---- Part C: the Lent section (C 50 to C 66, C 80). Rahul (Green) owes ₹4,500 of ₹6,500; Priya (Pink) ₹2,500;
    // Kiran (Blue) paid back ₹3,000 on 1 Nov. Still to come back ₹7,000, lent in all ₹12,000, got back ₹5,000.

    /** The account as the loan pages print it, "HDFC Bank ••4521". */
    private val hdfcBankAccount = PaymentAccount(name = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null)

    private val oct20 = LocalDate.of(2026, 10, 20)
    private val nov1 = LocalDate.of(2026, 11, 1)

    private val rahulRow = LentRow(
        personId = 1, name = "Rahul", initial = "R", avatarColor = AvatarColor.Green,
        loanCount = 2, backMinor = 200_000, outMinor = 450_000, repaidOn = null,
    )
    private val priyaRow = LentRow(
        personId = 2, name = "Priya", initial = "P", avatarColor = AvatarColor.Pink,
        loanCount = 1, backMinor = 0, outMinor = 250_000, repaidOn = null,
    )
    private val kiranRow = LentRow(
        personId = 3, name = "Kiran", initial = "K", avatarColor = AvatarColor.Blue,
        loanCount = 1, backMinor = 300_000, outMinor = 0, repaidOn = nov1,
    )

    /** C 50 "Home (Lent card)": Home with CARD BILLS, then LENT "₹7,000 still to come back" / "From 2 people". */
    val homeLentCard: HomeUiState = HomeSamples.cardBills.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(
            content = content.copy(latest = content.latest.take(1)),
            lent = LentEntry(stillOutMinor = 700_000, people = 2, onlyName = null),
        )
    }

    /** C 52 "Home (Lent, not signed in)": no group tiles and no card bills, so LENT sits under the spent card. */
    val homeLentNotSignedIn: HomeUiState = homeLentCard.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(
            cardBills = emptyList(),
            content = content.copy(
                latest = HomeSamples.cardBills.content.let { (it as HomeContent.Tracking).latest } + ActivityItem(
                    id = ActivityItemId.Expense(23),
                    title = "Uber",
                    icon = AppIcon.Car,
                    amountPaise = 18_600,
                    detail = ActivityItemDetail.Personal(Category.TRAVEL, PaidWithLabel.Method(PaidWith.UPI)),
                ),
            ),
        )
    }

    /** C 54 "Lent": Open chosen; Rahul and Priya still owe. */
    val lentOpen: LentUiState.Shown = LentUiState.Shown(
        stillOutMinor = 700_000,
        openPeople = 2,
        onlyOpenName = null,
        lentInAllMinor = 1_200_000,
        gotBackMinor = 500_000,
        filter = LentFilter.Open,
        open = listOf(rahulRow, priyaRow),
        repaid = emptyList(),
        today = today,
    )

    /** C 55 "Lent (Repaid)": Kiran, "1 loan · repaid on 1 Nov", ₹0. */
    val lentRepaid: LentUiState.Shown = lentOpen.copy(filter = LentFilter.Repaid, open = emptyList(), repaid = listOf(kiranRow))

    /** C 56 "Lent (All)": STILL OWE YOU · 2, then PAID YOU BACK · 1. */
    val lentAll: LentUiState.Shown = lentOpen.copy(filter = LentFilter.All, repaid = listOf(kiranRow))

    /** C 57 "Lent (nothing still out)": everyone paid back; the grey card and "Nothing still out". */
    val lentNothingOut: LentUiState.Shown = lentOpen.copy(
        stillOutMinor = 0,
        openPeople = 0,
        gotBackMinor = 1_200_000,
        open = emptyList(),
    )

    /** Not drawn (C 57's note): Repaid chosen while nobody has paid back in full yet. */
    val lentNobodyRepaid: LentUiState.Shown = lentOpen.copy(filter = LentFilter.Repaid, open = emptyList())

    /** C 80 "Lent (long names, large amounts)": a name of two lines at most, "+₹1,25,000" on one line. */
    val lentLongNames: LentUiState.Shown = lentOpen.copy(
        stillOutMinor = 12_750_000,
        lentInAllMinor = 14_550_000,
        gotBackMinor = 1_800_000,
        open = listOf(
            rahulRow.copy(
                name = "Venkatesh Raghunathan Iyer Subramaniam",
                initial = "V",
                loanCount = 3,
                backMinor = 1_500_000,
                outMinor = 12_500_000,
            ),
            priyaRow,
        ),
    )

    private val bikeRepairPayment = LoanSource.Payment(
        expenseId = 12, payee = "Rahul Menon", payeeWording = PayeeWording.TO, account = hdfcBankAccount, paidWith = PaidWith.UPI,
    )

    /** C 60 "Person": Rahul still owes ₹4,500; Concert tickets (by hand, not repaid) and Bike repair (part repaid). */
    val personRahul: LentPersonUiState.Shown = LentPersonUiState.Shown(
        personId = 1,
        fullName = "Rahul Menon",
        shortName = "Rahul",
        lent = PersonSide(
            outMinor = 450_000,
            totalMinor = 650_000,
            backMinor = 200_000,
            loans = listOf(
                PersonLoan(11, "Concert tickets", 150_000, nov14, LoanStatus.NOT_REPAID, 150_000, LoanSource.ByHand),
                PersonLoan(10, "Bike repair", 500_000, nov12, LoanStatus.PART_REPAID, 300_000, bikeRepairPayment),
            ),
        ),
        today = today,
    )

    /** C 61 "Person (all repaid)": Kiran has paid back ₹3,000; no footer. */
    val personKiran: LentPersonUiState.Shown = LentPersonUiState.Shown(
        personId = 3,
        fullName = "Kiran",
        shortName = "Kiran",
        lent = PersonSide(
            outMinor = 0,
            totalMinor = 300_000,
            backMinor = 300_000,
            loans = listOf(PersonLoan(12, null, 300_000, oct20, LoanStatus.REPAID, 0, LoanSource.ByHand)),
        ),
        today = today,
    )

    /** C 62 "Loan (not repaid, from a payment)": Priya's ₹2,500 of 16 Nov, nothing back. */
    val loanPriya: LoanUiState.Shown = LoanUiState.Shown(
        loanId = 13,
        personId = 2,
        shortName = "Priya",
        initial = "P",
        avatarColor = AvatarColor.Pink,
        amountMinor = 250_000,
        status = LoanStatus.NOT_REPAID,
        outMinor = 250_000,
        backMinor = 0,
        lentOn = today,
        note = null,
        source = LoanSource.Payment(
            expenseId = 40, payee = "Priya Nair", payeeWording = PayeeWording.TO, account = hdfcBankAccount, paidWith = PaidWith.UPI,
        ),
        repaidOn = null,
        repayments = emptyList(),
        today = today,
    )

    /** C 63 "Loan (part repaid)": Rahul's Bike repair, ₹2,000 back from SMS on 16 Nov. */
    val loanRahulPart: LoanUiState.Shown = loanPriya.copy(
        loanId = 10,
        personId = 1,
        shortName = "Rahul",
        initial = "R",
        avatarColor = AvatarColor.Green,
        amountMinor = 500_000,
        status = LoanStatus.PART_REPAID,
        outMinor = 300_000,
        backMinor = 200_000,
        lentOn = nov12,
        note = "Bike repair",
        source = bikeRepairPayment,
        repayments = listOf(LoanRepaymentRow(repaymentId = 1, amountMinor = 200_000, paidOn = today, fromSms = true, account = hdfcBankAccount)),
    )

    /** C 64 "Loan (repaid)": Kiran's ₹3,000 by hand, paid back in full on 1 Nov; no footer. */
    val loanKiran: LoanUiState.Shown = loanPriya.copy(
        loanId = 12,
        personId = 3,
        shortName = "Kiran",
        initial = "K",
        avatarColor = AvatarColor.Blue,
        amountMinor = 300_000,
        status = LoanStatus.REPAID,
        outMinor = 0,
        backMinor = 300_000,
        lentOn = oct20,
        source = LoanSource.ByHand,
        repaidOn = nov1,
        repayments = listOf(LoanRepaymentRow(repaymentId = 2, amountMinor = 300_000, paidOn = nov1, fromSms = false, account = null)),
    )

    /** C 65 "Loan (by hand, not repaid)": Rahul's Concert tickets of 14 Nov. */
    val loanRahulByHand: LoanUiState.Shown = loanRahulPart.copy(
        loanId = 11,
        amountMinor = 150_000,
        status = LoanStatus.NOT_REPAID,
        outMinor = 150_000,
        backMinor = 0,
        lentOn = nov14,
        note = "Concert tickets",
        source = LoanSource.ByHand,
        repayments = emptyList(),
    )

    /** C 66 "Loan (payment no longer on this phone)": Priya's loan after its payment row was deleted. */
    val loanPaymentGone: LoanUiState.Shown = loanPriya.copy(source = LoanSource.PaymentGone)

    // Part D: by hand (C 67 to C 78).

    /** C 67 "Loan (mark as repaid, asked)": over Rahul's Bike repair, ₹3,000 still out. */
    val loanMarkRepaidAsked: LoanUiState.Shown = loanRahulPart.copy(asking = LoanQuestion.MarkRepaid)

    /** C 68 "Loan (add a repayment)": the sheet with what is still out, ₹3,000, and today. */
    val loanAddRepayment: LoanUiState.Shown = loanRahulPart.copy(sheet = LoanSheet.AddRepayment(amountText = "3000", date = today))

    /** C 69 "Loan (add a repayment, not valid)": ₹3,500 is more than the ₹3,000 still out. */
    val loanAddRepaymentTooMuch: LoanUiState.Shown = loanRahulPart.copy(
        sheet = LoanSheet.AddRepayment(amountText = "3500", date = today, error = AmountError.MoreThanOut(300_000), refusedSubmits = 1),
    )

    /** C 69's other words (not drawn): blank or 0, "Type an amount above ₹0.". */
    val loanAddRepaymentBlank: LoanUiState.Shown = loanRahulPart.copy(
        sheet = LoanSheet.AddRepayment(amountText = "", date = today, error = AmountError.AboveZero, refusedSubmits = 1),
    )

    /** C 70 "Loan (remove a repayment, asked)": the ₹2,000 from SMS. */
    val loanRemoveAsked: LoanUiState.Shown = loanRahulPart.copy(
        asking = LoanQuestion.RemoveRepayment(repaymentId = 1, amountMinor = 200_000, fromSms = true),
    )

    /** C 71 "Remind (one loan)": the reminder about the ₹5,000 of 12 Nov, ₹3,000 still out. */
    val loanRemind: LoanUiState.Shown = loanRahulPart.copy(sheet = LoanSheet.Remind)

    /** C 72 "Remind (a person, several loans)": Rahul owes ₹4,500 over two loans. */
    val personRemind: LentPersonUiState.Shown = personRahul.copy(reminding = true)

    private val rahulToPick = PickerRow(
        key = "p:1", name = "Rahul", initial = "R", avatarColor = AvatarColor.Green, line = PickerLine.StillOut(450_000), chosen = false,
    )
    private val priyaToPick = PickerRow(
        key = "p:2", name = "Priya", initial = "P", avatarColor = AvatarColor.Pink, line = PickerLine.StillOut(250_000), chosen = false,
    )
    private val kiranToPick = PickerRow(
        key = "p:3", name = "Kiran", initial = "K", avatarColor = AvatarColor.Blue, line = PickerLine.PaidBack, chosen = false,
    )
    private val nobodyChosen = PersonPickerState(query = "", rows = listOf(rahulToPick, priyaToPick, kiranToPick))
    private val rahulChosen = nobodyChosen.copy(rows = listOf(rahulToPick.copy(chosen = true), priyaToPick, kiranToPick))

    // 1.0.0 part E3 (E 142, E 144): at the merge Add a loan and Edit loan by hand have the toggle, Lent chosen.
    private val emptyLoanForm = LoanForm(amountText = "", picker = nobodyChosen, date = today, today = today, side = SideSwitch.Open)

    /** C 73 "Add a loan": nothing typed, nobody chosen, today. */
    val addLoan: AddLoanUiState.Form = AddLoanUiState.Form(emptyLoanForm)

    /** C 74 "Add a loan (filled)": ₹1,500 to Rahul on 14 Nov, "Concert tickets". */
    val addLoanFilled: AddLoanUiState.Form = AddLoanUiState.Form(
        emptyLoanForm.copy(amountText = "1500", picker = rahulChosen, date = nov14, note = "Concert tickets"),
    )

    /** C 75 "Add a loan (not valid)": no amount and nobody chosen. */
    val addLoanNotValid: AddLoanUiState.Form = AddLoanUiState.Form(
        emptyLoanForm.copy(amountError = AmountError.AboveZero, showPersonError = true, refusedSubmits = 1),
    )

    /** C 76 "Edit loan (from a payment)": Rahul's Bike repair; the amount and day are the payment's. */
    val editLoanFromPayment: EditLoanUiState.Form = EditLoanUiState.Form(
        form = emptyLoanForm.copy(amountText = "5000", picker = rahulChosen, date = nov12, note = "Bike repair", side = SideSwitch.Hidden),
        fromPayment = FromPayment(amountMinor = 500_000, lentOn = nov12, source = bikeRepairPayment),
    )

    /** C 77 "Edit loan (by hand)": Rahul's Concert tickets, every field of Add a loan, filled. */
    val editLoanByHand: EditLoanUiState.Form = EditLoanUiState.Form(form = addLoanFilled.form)

    /** C 77's error (not drawn): ₹1,500 is less than the ₹2,000 Rahul has already paid back on this loan. */
    val editLoanBelowBack: EditLoanUiState.Form = EditLoanUiState.Form(
        form = addLoanFilled.form.copy(amountError = AmountError.BelowBack("Rahul", 200_000), refusedSubmits = 1),
    )

    /** C 78 "Edit loan (delete, asked)": "Delete this loan?" for the ₹1,500 of 14 Nov. */
    val editLoanDeleteAsked: EditLoanUiState.Form = editLoanByHand.copy(
        deleting = DeleteQuestion.ByHand(friend = "Rahul", amountMinor = 150_000, lentOn = nov14, repayments = 0),
    )

    /** C 78 for a loan from a payment (A 15's question): the Bike repair payment goes back to Activity with its repayment. */
    val editLoanNotLentAsked: EditLoanUiState.Form = editLoanFromPayment.copy(
        deleting = DeleteQuestion.NotLent(friend = "Rahul", amountMinor = 500_000, month = november, before = ExpenseStatus.ADDED, repayments = 1),
    )

    /** C 53 "You (More, Lent to friends)": the first row of MORE, "₹7,000 still to come back"; App version 0.4.0. */
    val youMoreLent: YouUiState = YouSamples.default.copy(
        lent = YouLent.StillOut(700_000),
        update = YouUpdate(installedName = "0.4.0", newVersion = null, checksOn = true),
    )

    /**
     * C 79 "What's new in 0.4.0": the first open after the update to 0.4.0, with See tapped, so the sheet of 0.4.0's
     * three notes is open over Home ("Updated to 0.4.0" above the spent card), as 02-everyday/162 is for 0.3.3.
     */
    val homeWhatsNew040: HomeUiState = HomeSamples.whatsNewSheet.copy(
        whatsNew = WhatsNewBar(WhatsNew040, sheetOpen = true),
    )

    // ---- 1.0.0 part E1 (S11): money in marked as borrowed (spec-E.md E 100 to E 111). Sneha (Orange) sent ₹3,000 on
    // 2 Nov 18:30 (her UPI ID only on the SMS); Rahul Menon (Green) ₹1,000 today at 8:15. Vikram (Yellow) was given back
    // everything; Priya (Pink) and Kiran (Blue) were only lent to.

    private val twoNov = PaymentTime(at = LocalDateTime.of(2026, 11, 2, 18, 30), today = today)
    private val eightFifteen = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 8, 15), today = today)

    private const val SNEHA_SMS = "Rs 3000.00 credited to A/c XX4521 from VPA sneha.rao@okicici on 02-11-26. UPI Ref 630611872245"
    private const val RAHUL_SMS = "Rs 1000.00 credited to A/c XX4521 from VPA rk.menon@okaxis on 16-11-26. UPI Ref 632008154417"

    private val snehaMoneyIn = ExpenseDetails(
        source = ExpenseSource.SMS,
        status = ExpenseStatus.ADDED,
        direction = Direction.CREDIT,
        merchant = "Sneha Rao",
        amountMinor = 300_000,
        currency = "INR",
        category = Category.OTHER,
        scope = ExpenseScope.ME,
        note = null,
        time = twoNov,
        account = hdfcBankAccount,
        paidWith = PaidWith.UPI,
        originalMessage = SNEHA_SMS,
        month = november,
    )

    /**
     * E 100 "Expense detail (money in, can be borrowed)": "Borrowed from a friend" over "Delete expense". 1.0.0 part I
     * (S21): plain money in also shows the "Count as income" card after its rows (as E 101 and H 246, which copy this).
     */
    val detailCanBeBorrowed: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
        details = snehaMoneyIn,
        edit = null,
        confirmingDelete = false,
        borrowable = true,
        countable = true,
    )

    /** E 101 "... can be borrowed or marked as repaid": Rahul's ₹1,000 while a loan to him is open. */
    val detailCanBeBorrowedOrRepaid: ExpenseDetailUiState.Shown = detailCanBeBorrowed.copy(
        details = snehaMoneyIn.copy(merchant = "Rahul Menon", amountMinor = 100_000, time = eightFifteen, originalMessage = RAHUL_SMS),
        canMarkRepaid = true,
    )

    /** E 109 "Expense detail (money in, borrowed)": "Borrowed from Sneha" / "₹3,000 · not repaid"; "Not borrowed". */
    val detailBorrowed: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
        details = snehaMoneyIn,
        edit = null,
        confirmingDelete = false,
        borrowed = BorrowedInfo(loanId = 21, friend = "Sneha", status = LoanStatus.NOT_REPAID, amountMinor = 300_000, outMinor = 300_000),
    )

    /** E 109, part given back: "₹1,000 of ₹3,000 still out". Not drawn. */
    val detailBorrowedPartRepaid: ExpenseDetailUiState.Shown = detailBorrowed.copy(
        borrowed = detailBorrowed.borrowed?.copy(status = LoanStatus.PART_REPAID, outMinor = 100_000, payments = 1),
    )

    /** E 109 after "Delete expense": the row stays; "Count it again". Not drawn (spec-E.md names the variant). */
    val detailBorrowedDeleted: ExpenseDetailUiState.Shown = detailBorrowed.copy(details = snehaMoneyIn.copy(status = ExpenseStatus.IGNORED))

    /** E 110 "Expense detail (not borrowed, asked)". */
    val detailNotBorrowedAsked: ExpenseDetailUiState.Shown = detailBorrowed.copy(confirmingNotBorrowed = true)

    /** E 110 with a by-hand repayment and a payment that gave it back: both sentences. Not drawn. */
    val detailNotBorrowedAskedRepaid: ExpenseDetailUiState.Shown = detailBorrowedPartRepaid.copy(
        borrowed = detailBorrowedPartRepaid.borrowed?.copy(repayments = 1),
        confirmingNotBorrowed = true,
    )

    private val rahulHeader = BorrowHeader(
        amountMinor = 100_000,
        time = eightFifteen,
        account = hdfcBankAccount,
        paidWith = PaidWith.UPI,
        from = "Rahul Menon",
    )
    private val snehaHeader = rahulHeader.copy(amountMinor = 300_000, time = twoNov, from = "Sneha Rao")

    private val rahulLender = PickerRow("p:1", "Rahul", "R", AvatarColor.Green, PickerLine.MatchesMoneyIn, chosen = true)
    private val snehaLender = PickerRow("p:4", "Sneha", "S", AvatarColor.Orange, PickerLine.StillToGiveBack(300_000), chosen = false)
    private val vikramLender = PickerRow("p:5", "Vikram", "V", AvatarColor.Yellow, PickerLine.GaveBack, chosen = false)
    private val priyaLender = PickerRow("p:3", "Priya", "P", AvatarColor.Pink, PickerLine.LentBefore, chosen = false)
    private val kiranLender = PickerRow("p:2", "Kiran", "K", AvatarColor.Blue, PickerLine.LentBefore, chosen = false)

    /** E 102 "Borrowed from a friend (a known person matches)": Rahul chosen, then everyone else lent to or borrowed from. */
    val borrowMatches: BorrowPaymentUiState.Form = BorrowPaymentUiState.Form(
        header = rahulHeader,
        picker = PersonPickerState(query = "", rows = listOf(rahulLender, snehaLender, vikramLender, priyaLender, kiranLender)),
        note = "",
    )

    /** E 103 "... (name from the money in)": nobody matches; "Sneha Rao" typed in and added, chosen. */
    val borrowNameFromMoneyIn: BorrowPaymentUiState.Form = BorrowPaymentUiState.Form(
        header = snehaHeader,
        picker = PersonPickerState(query = "Sneha Rao", rows = emptyList(), newName = "Sneha Rao", newChosen = true, newFromMoneyIn = true),
        note = "",
    )

    /** E 104 "... (only a UPI ID)": the SMS printed only "sneha.rao@okicici"; nobody chosen, the Name field empty. */
    val borrowUpiOnly: BorrowPaymentUiState.Form = BorrowPaymentUiState.Form(
        header = snehaHeader.copy(from = "sneha.rao@okicici"),
        picker = PersonPickerState(query = "", rows = listOf(vikramLender, kiranLender)),
        note = "",
        upiOnly = true,
    )

    /** E 105 "... (two people match)": Rahul Menon and Rahul Shah both match "rahul22@okaxis"; nobody chosen. */
    val borrowTwoMatch: BorrowPaymentUiState.Form = BorrowPaymentUiState.Form(
        header = rahulHeader.copy(from = "rahul22@okaxis"),
        picker = PersonPickerState(
            query = "",
            rows = listOf(
                rahulLender.copy(name = "Rahul Menon", chosen = false),
                PickerRow("p:6", "Rahul Shah", "R", AvatarColor.Purple, PickerLine.MatchesMoneyIn, chosen = false),
                snehaLender,
                vikramLender,
                priyaLender,
            ),
        ),
        note = "",
        matching = 2,
    )

    /** E 106 "... (nobody chosen)": "Mark as borrowed" with nobody chosen. */
    val borrowNobodyChosen: BorrowPaymentUiState.Form = borrowUpiOnly.copy(showError = true, refusedSubmits = 1)

    /** E 106, nobody known yet (signed out, the first loan): no people to list. Not drawn. */
    val borrowNobodyYet: BorrowPaymentUiState.Form = borrowUpiOnly.copy(picker = PersonPickerState(query = "", rows = emptyList(), nobodyYet = true))

    /** E 107 "Nothing to mark here": already marked as borrowed. */
    val borrowCannot: BorrowPaymentUiState = BorrowPaymentUiState.Cannot(BorrowRefusal.ALREADY)

    /** E 108 "Borrowed (result)": "Borrowed from Sneha", You owe Sneha ₹3,000 still to give back. */
    val borrowedResult: LoanAddedUiState.Shown = LoanAddedUiState.Shown(
        name = "Sneha",
        initial = "S",
        avatarColor = AvatarColor.Orange,
        amountMinor = 300_000,
        month = november,
        stillOutMinor = 300_000,
        borrowed = true,
    )

    /** E 111 "Money received (Rahul lent me this)": ₹1,000 from Rahul Menon, who still owes ₹3,000 of his ₹5,000. */
    val repaidRahulLentMe: RepaidMatchUiState.Shown = RepaidMatchUiState.Shown(
        header = moneyIn(100_000),
        step = RepaidStep.Question(rahulBike.copy(outMinor = 300_000), MatchReason.SAME_NAME, "Rahul Menon", RepaidOutcome.StillOut(200_000)),
    )

    /** Sneha's ₹3,000 marked as borrowed, as Activity, Home and Month view list it. Not drawn. */
    val borrowedRow: ActivityItem = ActivityItem(
        id = ActivityItemId.Expense(42),
        title = "Sneha Rao",
        icon = AppIcon.Cash,
        amountPaise = 300_000,
        detail = ActivityItemDetail.Borrowed(friend = "Sneha", paidWith = PaidWithLabel.Method(PaidWith.UPI)),
    )

    /** Activity with the borrowed row first under TODAY: money in, "Not spending", the tiles unchanged. Not drawn. */
    val activityBorrowed: ActivityUiState = ActivitySamples.default.let { activity ->
        val days = (activity.content as ActivityContent.Days).days
        activity.copy(
            content = ActivityContent.Days(
                selectedFilter = ActivityFilter.All,
                days = listOf(days.first().copy(items = listOf(borrowedRow, paidBackRow) + days.first().items)) + days.drop(1),
            ),
        )
    }

    // ---- 1.0.0 part E2 (W4 lane 2): a payment paying back money borrowed (spec-E.md E 115 to E 120, E 107). Sneha
    // (Orange) lent the person ₹3,000 on 2 Nov (Rent share), Rahul (Green) ₹1,000 today; ₹3,000 goes to Sneha Rao from
    // HDFC Bank ••4521 today at 9:12. Its way in from Home, Review, Add to expenses and Expense detail: S12, at the end.

    private val nov2 = LocalDate.of(2026, 11, 2)
    private val nov10 = LocalDate.of(2026, 11, 10)

    private val payBackHeader = PayBackHeader(
        amountMinor = 300_000,
        time = nineTwelve,
        account = hdfcBankAccount,
        paidWith = PaidWith.UPI,
        payee = "Sneha Rao",
    )

    private val snehaMatch = PayBackMatch(
        personId = 4,
        friend = "Sneha",
        loanId = 21,
        loanMinor = 300_000,
        borrowedOn = nov2,
        lenderOutMinor = 300_000,
        lenderLoans = 1,
        reason = MatchReason.SAME_NAME,
        outcome = PayBackOutcome.InFull,
    )

    private val chooseMatch = PayBackStep.Choose(
        match = snehaMatch,
        owedMinor = 400_000,
        lenders = 2,
        onlyLender = null,
        chosen = PayBackSide.PAYING_BACK,
    )

    /** E 115 "Lent or paid back (a match)": "Paying Sneha back" chosen; it gives back the loan of 2 Nov in full. */
    val payBackMatch: PayBackUiState.Shown = PayBackUiState.Shown(header = payBackHeader, step = chooseMatch)

    /** E 115, same amount: the SMS printed only an unclear UPI ID. Not drawn (spec-E.md words). */
    val payBackSameAmount: PayBackUiState.Shown = payBackMatch.copy(
        header = payBackHeader.copy(payee = "sr1990@okicici"),
        step = chooseMatch.copy(match = snehaMatch.copy(reason = MatchReason.SAME_AMOUNT)),
    )

    /** E 115, less than the loan: ₹2,000 of the ₹3,000; ₹1,000 will still be out. Not drawn. */
    val payBackLess: PayBackUiState.Shown = payBackMatch.copy(
        header = payBackHeader.copy(amountMinor = 200_000),
        step = chooseMatch.copy(match = snehaMatch.copy(outcome = PayBackOutcome.StillOut(100_000))),
    )

    /** E 115 over two loans: ₹4,000 to Sneha, who lent ₹3,000 on 2 Nov and ₹1,000 on 10 Nov. Not drawn. */
    val payBackTwoLoans: PayBackUiState.Shown = payBackMatch.copy(
        header = payBackHeader.copy(amountMinor = 400_000),
        step = chooseMatch.copy(
            match = snehaMatch.copy(
                lenderOutMinor = 400_000,
                lenderLoans = 2,
                outcome = PayBackOutcome.Spread(listOf(PartFace(300_000, nov2), PartFace(100_000, nov10))),
            ),
            owedMinor = 500_000,
        ),
    )

    /** E 115 with "Lent to Sneha" chosen: no "Another loan or person", no pill and no line. Not drawn. */
    val payBackLentChosen: PayBackUiState.Shown = payBackMatch.copy(step = chooseMatch.copy(chosen = PayBackSide.LENT))

    /** E 115, more than everything owed to Sneha: ₹4,000; E 118 asks about the other ₹1,000 next. Not drawn. */
    val payBackMoreThanOwed: PayBackUiState.Shown = payBackMatch.copy(
        header = payBackHeader.copy(amountMinor = 400_000),
        step = chooseMatch.copy(match = snehaMatch.copy(outcome = PayBackOutcome.MoreThanOwed(listOf(PartFace(300_000, nov2)), 100_000))),
    )

    /** E 116 "Lent or paid back (no match)": ₹450 to Raj Kumar; "Lent to a friend" chosen; ₹4,000 to give back to 2. */
    val payBackNoMatch: PayBackUiState.Shown = PayBackUiState.Shown(
        header = payBackHeader.copy(amountMinor = 45_000, payee = "Raj Kumar"),
        step = PayBackStep.Choose(match = null, owedMinor = 400_000, lenders = 2, onlyLender = null, chosen = PayBackSide.LENT),
    )

    /** E 116 with one lender: "₹3,000 still to give back to Sneha". Not drawn. */
    val payBackNoMatchOneLender: PayBackUiState.Shown = payBackNoMatch.copy(
        step = PayBackStep.Choose(match = null, owedMinor = 300_000, lenders = 1, onlyLender = "Sneha", chosen = PayBackSide.LENT),
    )

    /** E 116 with several lenders matched: "Paying a friend back" chosen. Not drawn. */
    val payBackSeveralMatch: PayBackUiState.Shown = payBackNoMatch.copy(
        header = payBackHeader.copy(amountMinor = 100_000, payee = null),
        step = (payBackNoMatch.step as PayBackStep.Choose).copy(chosen = PayBackSide.PAYING_BACK),
    )

    private val payBackWho = PayBackStep.Who(
        loans = listOf(
            LoanOption(loanId = 21, friend = "Sneha", amountMinor = 300_000, lentOn = nov2, note = "Rent share", outMinor = 300_000),
            LoanOption(loanId = 22, friend = "Rahul", amountMinor = 100_000, lentOn = today, note = null, outMinor = 100_000),
        ),
        chosenLoanId = 21,
        outcome = PayBackOutcome.InFull,
    )

    /** E 117 "Who did you pay back?": Sneha's loan chosen, from "Another loan or person". */
    val payBackWhoChosen: PayBackUiState.Shown = PayBackUiState.Shown(header = payBackHeader, step = payBackWho, canStepBack = true)

    /** E 117 with none chosen and "Mark as repaid" tapped: "Choose a loan.". Not drawn (spec-E.md words). */
    val payBackWhoNone: PayBackUiState.Shown = payBackWhoChosen.copy(
        step = payBackWho.copy(chosenLoanId = null, outcome = null, error = WhoError.CHOOSE),
        refusedSubmits = 1,
    )

    /** E 117 after the loan chosen closed meanwhile: "That loan is not open any more. Choose a loan.". Not drawn. */
    val payBackWhoChanged: PayBackUiState.Shown = payBackWhoNone.copy(
        step = payBackWho.copy(loans = payBackWho.loans.drop(1), chosenLoanId = null, outcome = null, error = WhoError.CHANGED),
    )

    private val payBackExtra = PayBackStep.Extra(
        friend = "Sneha",
        owedMinor = 300_000,
        leftoverMinor = 100_000,
        parts = listOf(PartFace(300_000, nov2)),
        chosen = null,
    )

    /** E 118 "More than you owed": ₹4,000 to Sneha Rao, who was owed ₹3,000; nothing chosen. */
    val payBackMoreThanYouOwed: PayBackUiState.Shown = PayBackUiState.Shown(
        header = payBackHeader.copy(amountMinor = 400_000),
        step = payBackExtra,
        canStepBack = true,
    )

    /** E 118 with none chosen and "Mark as repaid" tapped: "Choose one.". Not drawn (spec-E.md words). */
    val payBackMoreThanYouOwedNone: PayBackUiState.Shown = payBackMoreThanYouOwed.copy(
        step = payBackExtra.copy(showError = true),
        refusedSubmits = 1,
    )

    /** E 107 "Nothing to mark here" for a payment: already marked as paying back a loan. */
    val payBackCannot: PayBackUiState = PayBackUiState.Cannot(PayBackRefusal.ALREADY)

    /** E 107 for a payment moved to US dollars: the currency's name. Not drawn. */
    val payBackCannotMoved: PayBackUiState = PayBackUiState.Cannot(PayBackRefusal.MOVED, movedTo = "USD")

    /** E 119 "Paid back (result, in full)": the ₹3,000 of 2 Nov given back; nothing still to give back to Sneha. */
    val gaveBackInFull: PaidBackUiState.Shown = PaidBackUiState.Shown(
        friend = "Sneha",
        initial = "S",
        avatarColor = AvatarColor.Orange,
        placedMinor = 300_000,
        allRepaid = true,
        line = RepaidLine.InFull(300_000, nov2),
        rest = null,
        stillToGiveMinor = 0,
        lentOutMinor = 0,
        paymentMinor = 300_000,
        month = november,
        today = today,
    )

    /** E 120 "Paid back (result, part)": ₹2,000 of the ₹3,000; ₹1,000 still to give back. */
    val gaveBackPart: PaidBackUiState.Shown = gaveBackInFull.copy(
        placedMinor = 200_000,
        allRepaid = false,
        line = RepaidLine.StillOut(100_000, 300_000, nov2),
        stillToGiveMinor = 100_000,
        paymentMinor = 200_000,
    )

    /** E 120 over two loans: ₹3,000 to 2 Nov's, ₹1,000 to 10 Nov's ₹2,000, which has ₹1,000 still out. Not drawn. */
    val gaveBackTwoLoans: PaidBackUiState.Shown = gaveBackPart.copy(
        placedMinor = 400_000,
        line = RepaidLine.Spread(listOf(PartFace(300_000, nov2), PartFace(100_000, nov10))),
        paymentMinor = 400_000,
    )

    /** E 120, more than owed with the rest lent: "The other ₹1,000 is now lent to Sneha."; Sneha owes ₹1,000. Not drawn. */
    val gaveBackRestLent: PaidBackUiState.Shown = gaveBackInFull.copy(
        rest = PaidBackRest.Lent(100_000),
        lentOutMinor = 100_000,
        paymentMinor = 400_000,
    )

    /** E 120, more than owed, "Not a loan": "The other ₹1,000 is not counted anywhere.". Not drawn. */
    val gaveBackRestNotCounted: PaidBackUiState.Shown = gaveBackInFull.copy(
        rest = PaidBackRest.NotCounted(100_000),
        paymentMinor = 400_000,
    )

    // ---- 1.0.0 part E2 wired in (S12): Lent or paid back's way in and the payment paying back on every list
    // (spec-E.md E 112 to E 114, E 121 to E 127). The same ₹3,000 to Sneha Rao today at 9:12; Sneha lent ₹3,000 on 2 Nov.

    /** The bank's SMS of the payment to Sneha, as E 121 prints it under ORIGINAL MESSAGE. */
    private const val SNEHA_PAID_SMS = "Rs 3,000.00 debited from A/c XX4521 to VPA sneha.rao@okicici on 16-11-26. UPI Ref 632011462210"

    /** b7's hint for one loan open with Sneha: "You borrowed ₹3,000 from Sneha on 2 Nov." */
    private val snehaHint = PayBackHint.BorrowedOn(amountMinor = 300_000, friend = "Sneha", on = nov2, today = today)

    /** E 112 "Home (a payment to someone you borrowed from)": the hint under the title, "Lent or paid back" under the three. */
    val homePayBack: HomeUiState = homeWaiting.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(
            content = content.copy(
                detected = content.detected?.copy(
                    id = 50,
                    merchant = "Sneha Rao",
                    amountMinor = 300_000,
                    payBack = PayBackFace(snehaHint),
                ),
            ),
        )
    }

    /** E 112 variant: "₹450 at Swiggy", nobody matches: no hint line, the same button. Not drawn. */
    val homePayBackNoMatch: HomeUiState = homeWaiting.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(
            content = content.copy(
                detected = content.detected?.copy(
                    id = 51,
                    merchant = "Swiggy",
                    payeeWording = PayeeWording.AT,
                    amountMinor = 45_000,
                    payBack = PayBackFace(),
                ),
            ),
        )
    }

    /** E 112 variant: Sneha has two loans open: "₹4,000 still to give back to Sneha." Not drawn. */
    val homePayBackTwoLoans: HomeUiState = homePayBack.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(
            content = content.copy(
                detected = content.detected?.copy(payBack = PayBackFace(PayBackHint.StillToGiveBack(outMinor = 400_000, friend = "Sneha"))),
            ),
        )
    }

    /** E 113 "Review payments (something borrowed open)": the hint under the payee; the footer still Ignore, Lent, Add. */
    val reviewPayBack: ReviewPaymentsUiState.Reviewing = reviewLendable.let { review ->
        review.copy(
            card = review.card.copy(
                id = 50,
                amountMinor = 300_000,
                payee = "Sneha Rao",
                account = hdfcBankAccount,
                payBack = PayBackFace(snehaHint),
            ),
        )
    }

    /** E 114 "Add to expenses (something borrowed open)": the hint under the account line; "Lent or paid back". */
    val addToExpensesPayBack: AddToExpensesUiState.Form = (addToExpenses as AddToExpensesUiState.Form).copy(
        amountMinor = 300_000,
        account = hdfcBankAccount,
        payee = "Sneha Rao",
        payBack = PayBackFace(snehaHint),
    )

    private val snehaPaid = ExpenseDetails(
        source = ExpenseSource.SMS,
        status = ExpenseStatus.GAVE_BACK,
        direction = Direction.DEBIT,
        merchant = "Sneha Rao",
        amountMinor = 300_000,
        currency = "INR",
        category = Category.OTHER,
        scope = ExpenseScope.ME,
        note = null,
        time = nineTwelve,
        account = hdfcBankAccount,
        paidWith = PaidWith.UPI,
        originalMessage = SNEHA_PAID_SMS,
        month = november,
    )

    private val snehaGaveBack = GaveBackInfo(
        friend = "Sneha",
        personId = 4,
        placedMinor = 300_000,
        loans = 1,
        loanId = 21,
        loanMinor = 300_000,
        borrowedOn = nov2,
    )

    /** E 121 "Expense detail (paid back)": no Edit; "Paid Sneha back" / "₹3,000 of the ₹3,000 borrowed on 2 Nov"; "Not a repayment". */
    val detailGaveBack: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
        details = snehaPaid,
        edit = null,
        confirmingDelete = false,
        gaveBack = snehaGaveBack,
    )

    /** E 121 over two loans: ₹4,000 to Sneha's loans of 2 Nov and 10 Nov: "₹4,000 for 2 loans", which opens her page. Not drawn. */
    val detailGaveBackTwoLoans: ExpenseDetailUiState.Shown = detailGaveBack.copy(
        details = snehaPaid.copy(amountMinor = 400_000),
        gaveBack = snehaGaveBack.copy(placedMinor = 400_000, loans = 2),
    )

    /** E 121 with the rest "Not a loan": "₹3,000 of the ₹3,000 borrowed on 2 Nov. The other ₹1,000 is not counted." Not drawn. */
    val detailGaveBackRestNotCounted: ExpenseDetailUiState.Shown = detailGaveBack.copy(
        details = snehaPaid.copy(amountMinor = 400_000),
        gaveBack = snehaGaveBack.copy(leftOutMinor = 100_000),
    )

    /** E 121 with the rest lent: one more row, "Lent to Sneha" / "₹1,000 · not repaid". Not drawn. */
    val detailGaveBackRestLent: ExpenseDetailUiState.Shown = detailGaveBack.copy(
        details = snehaPaid.copy(amountMinor = 400_000),
        gaveBack = snehaGaveBack.copy(
            extra = GaveBackExtra(loanId = 24, amountMinor = 100_000, outMinor = 100_000, status = LoanStatus.NOT_REPAID),
        ),
    )

    /** E 122 "Expense detail (not a repayment, asked)": it waited before, so it waits on Home again. */
    val detailNotGaveBackAsked: ExpenseDetailUiState.Shown = detailGaveBack.copy(confirmingNotGaveBack = true)

    /** E 122, added before: "… The payment counts in November again." Not drawn. */
    val detailNotGaveBackAskedAdded: ExpenseDetailUiState.Shown = detailNotGaveBackAsked.copy(
        gaveBack = snehaGaveBack.copy(before = ExpenseStatus.ADDED),
    )

    /** E 122, ignored before: "… The payment goes back to Ignored." Not drawn. */
    val detailNotGaveBackAskedIgnored: ExpenseDetailUiState.Shown = detailNotGaveBackAsked.copy(
        gaveBack = snehaGaveBack.copy(before = ExpenseStatus.IGNORED),
    )

    /** E 122 with the rest lent: "The ₹1,000 lent to Sneha from it is removed too." Not drawn. */
    val detailNotGaveBackAskedRestLent: ExpenseDetailUiState.Shown = detailGaveBackRestLent.copy(confirmingNotGaveBack = true)

    /** plan-1.0.md 2.4: an added payment that can be paying back: "Lent or paid back" beside "Delete expense". Not drawn. */
    val detailAddedPayBack: ExpenseDetailUiState.Shown = (detailAdded as ExpenseDetailUiState.Shown).copy(
        details = snehaPaid.copy(status = ExpenseStatus.ADDED),
        payBackable = true,
    )

    /** E 123 "Review payments (all sorted, one paid back)": Added 10, Ignored 2, Lent 1, Paid back 1. */
    val reviewSortedPaidBack: ReviewPaymentsUiState.Sorted =
        ReviewPaymentsSamples.sorted.copy(addedCount = 10, lentCount = 1, paidBackCount = 1)

    /** E 124 "Add to expenses (already sorted, paid back)". */
    val addToExpensesPaidBack: AddToExpensesUiState = AddToExpensesUiState.AlreadySorted(expenseId = 50, added = false, paidBack = true)

    /** E 125 "Split it (paid back)": "This payment gives back money you borrowed, so it is not split." */
    val splitPaidBack: SplitUiState = SplitUiState.CannotSplit(CannotSplitReason.PAID_BACK)

    /** The payment to Sneha marked as paying back, as Activity, Home and Month view list it (E 126). */
    val gaveBackRow: ActivityItem = ActivityItem(
        id = ActivityItemId.Expense(50),
        title = "Sneha Rao",
        icon = AppIcon.Cash,
        amountPaise = 300_000,
        detail = ActivityItemDetail.GaveBack(friend = "Sneha", paidWith = PaidWithLabel.Method(PaidWith.UPI)),
    )

    /** Rahul's ₹1,000 of today marked as borrowed (E 126). */
    private val rahulBorrowedRow: ActivityItem = borrowedRow.copy(
        id = ActivityItemId.Expense(43),
        title = "Rahul Menon",
        amountPaise = 100_000,
        detail = ActivityItemDetail.Borrowed(friend = "Rahul", paidWith = PaidWithLabel.Method(PaidWith.UPI)),
    )

    /** E 126 "Activity (borrowed and paid-back rows)": under TODAY first, then A 16's rows; the tiles unchanged. */
    val activityGaveBack: ActivityUiState = ActivitySamples.default.let { activity ->
        val days = (activity.content as ActivityContent.Days).days
        activity.copy(
            content = ActivityContent.Days(
                selectedFilter = ActivityFilter.All,
                days = listOf(days.first().copy(items = listOf(gaveBackRow, rahulBorrowedRow, lentRow, paidBackRow) + days.first().items)) +
                    days.drop(1),
            ),
        )
    }

    /** E 126 search (variant): "sneha" finds the payment that paid her back; it adds nothing to the total. Not drawn. */
    val activitySearchGaveBack: ActivityUiState = ActivitySamples.default.copy(
        content = ActivityContent.Days(
            selectedFilter = ActivityFilter.All,
            days = listOf(ActivityDay(ActivityDate.Today, listOf(gaveBackRow))),
        ),
        search = ActivitySearch(query = "sneha", found = ActivityFound(count = 1, countedPaise = 0)),
    )

    /** E 127 "Month view (paid back, not counted)": Card bill, Lent, then "Paid back · 2 payments · ₹4,500". */
    val monthPaidBack: MonthUiState = monthLent.copy(paidBack = MonthLent(count = 2, totalMinor = 450_000))

    /** E 127, Lent and Paid back, no card bill. Not drawn. */
    val monthPaidBackAndLent: MonthUiState = monthPaidBack.copy(notCounted = emptyList())

    /** E 127, Card bill and Paid back, nothing lent. Not drawn. */
    val monthPaidBackAndCardBill: MonthUiState = monthPaidBack.copy(lent = null)

    /** E 127, only Paid back. Not drawn. */
    val monthPaidBackOnly: MonthUiState = monthPaidBack.copy(notCounted = emptyList(), lent = null)

    // ---- 1.0.0 part E3 (S13a): Lent and borrowed, the person page, the loan page, Add a loan and Edit loan with a side
    // (spec-E.md E 128 to E 145, E 149). Borrowed: Sneha (Orange) ₹3,000 from her money in of 2 Nov, "Rent share";
    // Rahul (Green) ₹1,000 from his money in of 16 Nov; Vikram (Yellow) ₹1,500 by hand on 25 Oct, "Train tickets", given
    // back in full on 1 Nov by a payment. Borrowed ₹5,500, gave back ₹1,500, still to give back ₹4,000.

    private val oct25 = LocalDate.of(2026, 10, 25)

    private val snehaBorrowedRow = LentRow(
        personId = 4, name = "Sneha", initial = "S", avatarColor = AvatarColor.Orange,
        loanCount = 1, backMinor = 0, outMinor = 300_000, repaidOn = null,
    )
    private val rahulBorrowedLenderRow = LentRow(
        personId = 1, name = "Rahul", initial = "R", avatarColor = AvatarColor.Green,
        loanCount = 1, backMinor = 0, outMinor = 100_000, repaidOn = null,
    )
    private val vikramBorrowedRow = LentRow(
        personId = 5, name = "Vikram", initial = "V", avatarColor = AvatarColor.Yellow,
        loanCount = 1, backMinor = 150_000, outMinor = 0, repaidOn = nov1,
    )

    /** E 128 "Lent and borrowed (Lent side)": 0.4.0's Lent word for word (C 54), under the toggle. */
    val lentSideLent: LentUiState.Shown = lentOpen

    /** E 129 "Lent and borrowed (Borrowed side)": Sneha and Rahul are still to be given something back. */
    val borrowedOpen: LentUiState.Shown = LentUiState.Shown(
        stillOutMinor = 400_000,
        openPeople = 2,
        onlyOpenName = null,
        lentInAllMinor = 550_000,
        gotBackMinor = 150_000,
        filter = LentFilter.Open,
        open = listOf(snehaBorrowedRow, rahulBorrowedLenderRow),
        repaid = emptyList(),
        today = today,
        side = LoanDirection.BORROWED,
    )

    /** E 130 "Borrowed (All)": STILL TO GIVE BACK · 2, then GIVEN BACK · 1 (Vikram). */
    val borrowedAll: LentUiState.Shown = borrowedOpen.copy(filter = LentFilter.All, repaid = listOf(vikramBorrowedRow))

    /** E 130's Repaid (variant): only Vikram's row. */
    val borrowedRepaid: LentUiState.Shown = borrowedOpen.copy(filter = LentFilter.Repaid, open = emptyList(), repaid = listOf(vikramBorrowedRow))

    /** Not drawn: one lender still to be given something back, "to Sneha". */
    val borrowedOneLender: LentUiState.Shown = borrowedOpen.copy(
        stillOutMinor = 300_000,
        openPeople = 1,
        onlyOpenName = "Sneha",
        open = listOf(snehaBorrowedRow),
    )

    /** E 131 "Borrowed (nothing still to give back)": the grey card and "Nothing still to give back". */
    val borrowedNothingOut: LentUiState.Shown = borrowedOpen.copy(
        stillOutMinor = 0,
        openPeople = 0,
        gotBackMinor = 550_000,
        open = emptyList(),
    )

    /** E 131's variant: Repaid while nothing is given back in full: "Nothing given back yet". */
    val borrowedNobodyGivenBack: LentUiState.Shown = borrowedOpen.copy(filter = LentFilter.Repaid, open = emptyList())

    /** E 132 "Borrowed (nothing borrowed yet)": the empty card with "Add a loan". */
    val borrowedEmpty: LentUiState = LentUiState.Empty(LoanDirection.BORROWED)

    private val snehaMoneyInSource = LoanSource.Payment(
        expenseId = 41, payee = "Sneha Rao", payeeWording = PayeeWording.TO, account = hdfcBankAccount, paidWith = PaidWith.UPI,
    )
    private val rahulMoneyInSource = snehaMoneyInSource.copy(expenseId = 43, payee = "Rahul Menon")

    private val snehaRentShare = PersonLoan(20, "Rent share", 300_000, nov2, LoanStatus.NOT_REPAID, 300_000, snehaMoneyInSource)

    /** E 133 "Person (borrowed only)": Sneha Rao, "STILL TO GIVE BACK TO SNEHA" ₹3,000; no footer. */
    val personSneha: LentPersonUiState.Shown = LentPersonUiState.Shown(
        personId = 4,
        fullName = "Sneha Rao",
        shortName = "Sneha",
        lent = null,
        borrowed = PersonSide(outMinor = 300_000, totalMinor = 300_000, backMinor = 0, loans = listOf(snehaRentShare)),
        today = today,
    )

    /** E 133's other words (not drawn): ₹2,000 given back, "borrowed ₹3,000 · gave back ₹2,000". */
    val personSnehaPart: LentPersonUiState.Shown = personSneha.copy(
        borrowed = PersonSide(
            outMinor = 100_000,
            totalMinor = 300_000,
            backMinor = 200_000,
            loans = listOf(snehaRentShare.copy(status = LoanStatus.PART_REPAID, outMinor = 100_000)),
        ),
    )

    /** E 134 "Person (lent and borrowed)": to come back ₹4,500, to give back ₹1,000; "Overall, Rahul owes you ₹3,500". */
    val personRahulBothWays: LentPersonUiState.Shown = personRahul.copy(
        borrowed = PersonSide(
            outMinor = 100_000,
            totalMinor = 100_000,
            backMinor = 0,
            loans = listOf(PersonLoan(21, null, 100_000, today, LoanStatus.NOT_REPAID, 100_000, rahulMoneyInSource)),
        ),
        overall = Overall.TheyOwe(350_000),
    )

    /** E 134's other line (not drawn): more to give back than to come back, "Overall, ₹500 to give back to Rahul". */
    val personRahulMoreToGive: LentPersonUiState.Shown = personRahulBothWays.copy(
        borrowed = PersonSide(
            outMinor = 500_000,
            totalMinor = 500_000,
            backMinor = 0,
            loans = listOf(PersonLoan(21, null, 500_000, today, LoanStatus.NOT_REPAID, 500_000, rahulMoneyInSource)),
        ),
        overall = Overall.ToGiveBack(50_000),
    )

    /** E 134 while everything lent came back (not drawn): no overall line, TO COME BACK ₹0 in grey, and no Remind. */
    val personRahulLentBack: LentPersonUiState.Shown = personRahulBothWays.copy(
        lent = PersonSide(
            outMinor = 0,
            totalMinor = 150_000,
            backMinor = 150_000,
            loans = listOf(PersonLoan(11, "Concert tickets", 150_000, nov14, LoanStatus.REPAID, 0, LoanSource.ByHand)),
        ),
        overall = null,
    )

    /** E 135 "Person (all given back)": "YOU HAVE PAID VIKRAM BACK" ₹1,500; no footer. */
    val personVikram: LentPersonUiState.Shown = LentPersonUiState.Shown(
        personId = 5,
        fullName = "Vikram",
        shortName = "Vikram",
        lent = null,
        borrowed = PersonSide(
            outMinor = 0,
            totalMinor = 150_000,
            backMinor = 150_000,
            loans = listOf(PersonLoan(22, "Train tickets", 150_000, oct25, LoanStatus.REPAID, 0, LoanSource.ByHand)),
        ),
        today = today,
    )

    /** E 136 "Loan (borrowed, not repaid)": Sneha's ₹3,000 from her money in of 2 Nov, nothing given back. */
    val loanSneha: LoanUiState.Shown = loanPriya.copy(
        loanId = 20,
        personId = 4,
        shortName = "Sneha",
        initial = "S",
        avatarColor = AvatarColor.Orange,
        amountMinor = 300_000,
        outMinor = 300_000,
        lentOn = nov2,
        note = "Rent share",
        source = snehaMoneyInSource,
        direction = LoanDirection.BORROWED,
    )

    /** E 136's variant: the money in is no longer on this phone. */
    val loanSnehaMoneyInGone: LoanUiState.Shown = loanSneha.copy(source = LoanSource.PaymentGone)

    /** The ₹2,000 payment to Sneha Rao of 16 Nov, marked as paying back, which counted in November before. */
    private val snehaPayment = RepaymentPayment(paymentMinor = 200_000, payee = "Sneha Rao", month = november, before = ExpenseStatus.ADDED)

    /** E 137 "Loan (borrowed, part repaid by a payment)": ₹2,000 given back by the payment of 16 Nov. */
    val loanSnehaPart: LoanUiState.Shown = loanSneha.copy(
        status = LoanStatus.PART_REPAID,
        outMinor = 100_000,
        backMinor = 200_000,
        repayments = listOf(
            LoanRepaymentRow(repaymentId = 3, amountMinor = 200_000, paidOn = today, fromSms = true, account = hdfcBankAccount, payment = snehaPayment),
        ),
    )

    /** E 138 "Loan (borrowed by hand, given back)": Vikram's ₹1,500 of 25 Oct, given back by a payment on 1 Nov. */
    val loanVikram: LoanUiState.Shown = loanSneha.copy(
        loanId = 22,
        personId = 5,
        shortName = "Vikram",
        initial = "V",
        avatarColor = AvatarColor.Yellow,
        amountMinor = 150_000,
        status = LoanStatus.REPAID,
        outMinor = 0,
        backMinor = 150_000,
        lentOn = oct25,
        note = "Train tickets",
        source = LoanSource.ByHand,
        repaidOn = nov1,
        repayments = listOf(
            LoanRepaymentRow(
                repaymentId = 4, amountMinor = 150_000, paidOn = nov1, fromSms = true, account = hdfcBankAccount,
                payment = RepaymentPayment(paymentMinor = 150_000, payee = "Vikram Shah", month = november, before = ExpenseStatus.ADDED),
            ),
        ),
    )

    /** E 139 "Loan (mark as repaid, asked)": over E 136, with the warning to mark a bank payment instead. */
    val loanSnehaMarkRepaidAsked: LoanUiState.Shown = loanSneha.copy(asking = LoanQuestion.MarkRepaid)

    /** E 140 "Loan (add a repayment)": "Sneha · ₹3,000 still to give back", ₹3,000, today, and the warning. */
    val loanSnehaAddRepayment: LoanUiState.Shown = loanSneha.copy(sheet = LoanSheet.AddRepayment(amountText = "3000", date = today))

    /** E 140's error (variant): "That is more than the ₹3,000 still to give back." */
    val loanSnehaAddRepaymentTooMuch: LoanUiState.Shown = loanSneha.copy(
        sheet = LoanSheet.AddRepayment(
            amountText = "3500", date = today, error = AmountError.MoreThanOut(300_000, borrowed = true), refusedSubmits = 1,
        ),
    )

    /** E 141 "Loan (remove a repayment from a payment, asked)": the ₹2,000 payment to Sneha Rao counts in November again. */
    val loanSnehaRemoveAsked: LoanUiState.Shown = loanSnehaPart.copy(
        asking = LoanQuestion.RemoveRepayment(repaymentId = 3, amountMinor = 200_000, fromSms = true),
    )

    /**
     * E 141b, E 141's other words: the ₹5,000 payment of 16 Nov was waiting. It gave back this whole loan (so the page
     * behind says so, as E 138), then the ₹1,000 of 10 Nov, and the last ₹1,000 of it was lent to Sneha.
     */
    val loanSnehaRemoveAskedWaiting: LoanUiState.Shown = loanSneha.copy(
        status = LoanStatus.REPAID,
        outMinor = 0,
        backMinor = 300_000,
        repaidOn = today,
        repayments = listOf(
            LoanRepaymentRow(
                repaymentId = 3, amountMinor = 300_000, paidOn = today, fromSms = true, account = hdfcBankAccount,
                payment = snehaPayment.copy(
                    paymentMinor = 500_000, before = ExpenseStatus.DETECTED, otherLoanDays = listOf(nov10), restLentMinor = 100_000,
                ),
            ),
        ),
        asking = LoanQuestion.RemoveRepayment(repaymentId = 3, amountMinor = 300_000, fromSms = true),
    )

    /**
     * E 149 "Loan (lent: the extra of a paying-back payment)": ₹1,000 lent to Sneha from the ₹4,000 paid to her when ₹3,000
     * was owed; its fourth row opens that payment.
     */
    val loanRestLent: LoanUiState.Shown = loanPriya.copy(
        loanId = 23,
        personId = 4,
        shortName = "Sneha",
        initial = "S",
        avatarColor = AvatarColor.Orange,
        amountMinor = 100_000,
        outMinor = 100_000,
        lentOn = today,
        note = null,
        source = LoanSource.PaidBackRest(snehaMoneyInSource.copy(expenseId = 42), paymentMinor = 400_000),
    )

    private val snehaToGiveBack = snehaLender
    private val rahulToGiveBack = PickerRow("p:1", "Rahul", "R", AvatarColor.Green, PickerLine.StillToGiveBack(100_000), chosen = false)
    private val lenders = PersonPickerState(query = "", rows = listOf(snehaToGiveBack, rahulToGiveBack, vikramLender))

    private val moneyInToPick = listOf(
        MoneyInRow(50, "Ankit Jain", LocalDate.of(2026, 11, 15), 200_000, "INR", hdfcBankAccount, PaidWith.UPI),
        MoneyInRow(51, "Priya Nair", nov14, 80_000, "INR", hdfcBankAccount, PaidWith.UPI),
        // 1.0.0 part I (S21): a counted salary is never listed here, so the third row is a person's money in.
        MoneyInRow(52, "Kiran Patel", LocalDate.of(2026, 11, 9), 150_000, "INR", hdfcBankAccount, PaidWith.UPI),
    )

    /** E 142 "Add a loan (Borrowed)": the toggle on Borrowed, "Came into your bank?", the lenders. */
    val addLoanBorrowed: AddLoanUiState.Form = AddLoanUiState.Form(
        form = emptyLoanForm.copy(picker = lenders, direction = LoanDirection.BORROWED),
        moneyIn = moneyInToPick,
    )

    /** E 142's errors (variant): "Type an amount above ₹0." and "Choose who you borrowed it from." */
    val addLoanBorrowedNotValid: AddLoanUiState.Form = addLoanBorrowed.copy(
        form = addLoanBorrowed.form.copy(amountError = AmountError.AboveZero, showPersonError = true, refusedSubmits = 1),
    )

    /** E 142 with no money in to link (not drawn): no "Came into your bank?". */
    val addLoanBorrowedNoMoneyIn: AddLoanUiState.Form = addLoanBorrowed.copy(moneyIn = emptyList())

    /** E 143 "Add a loan (money in from your bank)": the sheet of the money in of the last 30 days. */
    val addLoanMoneyIn: AddLoanUiState.Form = addLoanBorrowed.copy(pickingMoneyIn = true)

    /** E 144 "Edit loan (by hand, either side)": Vikram's loan; a repayment from a payment locks the side. */
    val editLoanVikramLocked: EditLoanUiState.Form = EditLoanUiState.Form(
        form = emptyLoanForm.copy(
            amountText = "1500",
            picker = lenders.copy(rows = listOf(vikramLender.copy(chosen = true), snehaToGiveBack, rahulToGiveBack)),
            date = oct25,
            note = "Train tickets",
            direction = LoanDirection.BORROWED,
            side = SideSwitch.Locked,
        ),
    )

    /** E 144 by hand with nothing from a payment (not drawn): the toggle on Borrowed, enabled. */
    val editLoanVikramOpen: EditLoanUiState.Form = editLoanVikramLocked.copy(form = editLoanVikramLocked.form.copy(side = SideSwitch.Open))

    /** E 144's delete (variant of C 78): the payment it was given back with counts in November again. */
    val editLoanVikramDeleteAsked: EditLoanUiState.Form = editLoanVikramLocked.copy(
        deleting = DeleteQuestion.ByHand(
            friend = "Vikram",
            amountMinor = 150_000,
            lentOn = oct25,
            repayments = 1,
            borrowed = true,
            payment = RepaymentPayment(paymentMinor = 150_000, payee = "Vikram Shah", month = november, before = ExpenseStatus.ADDED),
            payments = 1,
        ),
    )

    /** E 145 "Edit loan (borrowed, from money in)": no toggle; the amount and date come from the money in. */
    val editLoanSnehaMoneyIn: EditLoanUiState.Form = EditLoanUiState.Form(
        form = emptyLoanForm.copy(
            amountText = "3000",
            picker = lenders.copy(rows = listOf(snehaToGiveBack.copy(chosen = true), rahulToGiveBack, vikramLender)),
            date = nov2,
            note = "Rent share",
            direction = LoanDirection.BORROWED,
            side = SideSwitch.Hidden,
        ),
        fromPayment = FromPayment(amountMinor = 300_000, lentOn = nov2, source = snehaMoneyInSource, borrowed = true),
    )

    /** E 145's "Delete loan": E 110's "Not borrowed after all?". */
    val editLoanSnehaNotBorrowedAsked: EditLoanUiState.Form = editLoanSnehaMoneyIn.copy(
        deleting = DeleteQuestion.NotBorrowed(friend = "Sneha", amountMinor = 300_000, repayments = 0, payments = 0),
    )

    /** E 149's Edit loan (not drawn): the amount and day read-only, no toggle, "It stays lent." */
    val editLoanRestLent: EditLoanUiState.Form = EditLoanUiState.Form(
        form = emptyLoanForm.copy(
            amountText = "1000",
            picker = PersonPickerState(query = "", rows = listOf(snehaToGiveBack.copy(line = PickerLine.StillOut(100_000), chosen = true), rahulToPick)),
            date = today,
            side = SideSwitch.Hidden,
        ),
        fromPayment = FromPayment(
            amountMinor = 100_000,
            lentOn = today,
            source = LoanSource.PaidBackRest(snehaMoneyInSource.copy(expenseId = 42), paymentMinor = 400_000),
            staysLentWith = "Sneha",
        ),
    )

    /** E 149's "Delete loan": the payment stays marked as paying back. */
    val editLoanRestLentDeleteAsked: EditLoanUiState.Form = editLoanRestLent.copy(
        deleting = DeleteQuestion.ByHand(friend = "Sneha", amountMinor = 100_000, lentOn = today, repayments = 0, paidBackRest = true),
    )

    // ---- 1.0.0 part E3, step S13b (spec-E.md b12; design/spec/v1.0.0 E 146 to E 148): Home's LENT AND BORROWED card,
    // GROUPS over the group tiles, and You's "Lent and borrowed". Monday 16 Nov 2026: ₹7,000 lent to 2 people (Rahul and
    // Priya) and ₹4,000 borrowed from 2 people (Sneha's ₹3,000 and Rahul's ₹1,000 of today).

    /** Both sides out: "₹7,000 still to come back" / "From 2 people" and "₹4,000 still to give back" / "To 2 people". */
    val lentAndBorrowedEntry: LentEntry = LentEntry(
        stillOutMinor = 700_000,
        people = 2,
        onlyName = null,
        toGiveBackMinor = 400_000,
        lenders = 2,
        onlyLenderName = null,
    )

    /**
     * E 146 "Home (lent and borrowed, GROUPS)": ₹18,240, GROUPS over OWED TO YOU ₹3,450 / YOU OWE ₹800, the
     * card with both rows, then LATEST with Rahul's ₹1,000 borrowed today first ("Borrowed from Rahul · UPI", "Not
     * spending") and Uber. Nothing waits.
     */
    val homeE146: HomeUiState = HomeSamples.default.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(
            content = content.copy(detected = null, latest = listOf(rahulBorrowedRow) + content.latest),
            lent = lentAndBorrowedEntry,
        )
    }

    /**
     * E 147 "Home (only borrowed, not signed in)": nothing lent is out, no tiles and no GROUPS; LENT AND BORROWED under the
     * spent card with one row, "₹3,000 still to give back" / "To Sneha"; Swiggy, Blinkit and Uber under LATEST.
     */
    val homeE147: HomeUiState = homeLentNotSignedIn.copy(
        lent = LentEntry(stillOutMinor = 0, people = 0, onlyName = null, toGiveBackMinor = 300_000, lenders = 1, onlyLenderName = "Sneha"),
    )

    /**
     * E 148 "You (More, Lent and borrowed)": B 34 with MORE's first row both ways, "₹7,000 to come back · ₹4,000 to give
     * back"; Quick add second; "1.0.0 · Up to date".
     */
    val youE148: YouUiState = YouSamples.quickAddRow.copy(lent = YouLent.StillOut(toComeBackMinor = 700_000, toGiveBackMinor = 400_000))

    /** Not drawn (spec-E.md b12): only borrowed money is out, "₹4,000 still to give back"; the row opens the Borrowed side. */
    val youOnlyBorrowedOut: YouUiState = youE148.copy(lent = YouLent.StillOut(toComeBackMinor = 0, toGiveBackMinor = 400_000))

    /** Not drawn (spec-E.md b12): loans either way, everything back: "Nothing still out". */
    val youNothingStillOut: YouUiState = youE148.copy(lent = YouLent.NothingOut)

    /** Not drawn (spec-E.md b12): no loan ever, either way: "Money you lent or borrowed". */
    val youNoLoanYet: YouUiState = youE148.copy(lent = YouLent.NoneYet)
}
