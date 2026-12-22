package com.expenses.app.preview.screens

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.home.DetectedPayment
import com.expenses.app.ui.screens.home.HomeContent
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.home.SeenAt
import com.expenses.app.ui.screens.home.SmsCutNoteSamples
import com.expenses.app.ui.screens.lend.LendPaymentScreen
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.payment.AddToExpensesScreen
import com.expenses.app.ui.screens.payment.AddToExpensesUiState
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.ExpenseDetails
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentSamples
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.screens.paynotif.PayNotifStatus
import com.expenses.app.ui.screens.review.ReviewPaymentsSamples
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.you.WhatWeReadScreen
import com.expenses.app.ui.screens.you.YouSamples
import com.expenses.app.ui.screens.you.YouScreen
import com.expenses.app.ui.screens.you.YouUiState
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * Part A wired into the app (1.0.0, S8; design/spec/v1.0.0 A 00 to A 19 and the H frames that show it), one entry per
 * drawn state, named after the design's number: "you-a00-you-payment-notifications-off", "you-a01-...-on",
 * "you-a19-you-needs-access-in-android", "home-a11-home-a-payment-from-a-notification", "home-a17-home-manual-mode-a-
 * payment-waiting", "review-a12-review-payments-from-a-notification", "payment-a14-expense-detail-from-a-notification",
 * "payment-a15-expense-detail-money-in-from-a-notification", "payment-a16-add-to-expenses-from-a-notification",
 * "you-a18-what-we-ve-read-payment-notifications-on", "home-h230-...", "home-h231-home-scrolled" (drawn scrolled to
 * LATEST, whose "Chai Point" row reads "Food · Google Pay"), "home-h233-..." and "payment-h246-...". Not drawn (build/keep/v1.0.0/not-drawn.md, "Build S8"): "you-a00-on-no-apps-found",
 * "you-a00-on-all-apps-off", "review-a12-no-account", "lend-a16-lent-to-a-friend-from-a-notification" and
 * "you-a18-feature-off-notifications-read". The design's sample: Monday 16 Nov 2026, ₹180 at Swiggy read from a Gmail
 * notification at 9:12 on ICICI Amazon Pay ••8890, ₹200 in from Rahul Menon read from a Google Pay notification at
 * 8:40.
 */
val payNotifWiringPreviews: List<PreviewEntry> = listOf(
    you("you-a00-you-payment-notifications-off", PayNotifStatus.Off),
    you("you-a01-you-payment-notifications-on", PayNotifStatus.On(apps = 5)),
    you("you-a19-you-needs-access-in-android", PayNotifStatus.NeedsAccess),
    you("you-a00-on-no-apps-found", PayNotifStatus.NoAppsFound),
    you("you-a00-on-all-apps-off", PayNotifStatus.AllAppsOff),
    home("home-a11-home-a-payment-from-a-notification", PayNotifWiringSamples.homeA11),
    home("home-a17-home-manual-mode-a-payment-waiting", PayNotifWiringSamples.homeA17),
    home("home-h230-home-the-day-after-the-update", PayNotifWiringSamples.homeH230),
    home("home-h231-home-scrolled", PayNotifWiringSamples.homeH231),
    home("home-h233-home-manual-mode-the-note-and-a-payment-waiting", PayNotifWiringSamples.homeH233),
    PreviewEntry(name = "review-a12-review-payments-from-a-notification", fullScreen = true) {
        ReviewPaymentsScreen(state = PayNotifWiringSamples.reviewA12, onEvent = {}, reduceMotion = false)
    },
    PreviewEntry(name = "review-a12-no-account", fullScreen = true) {
        ReviewPaymentsScreen(state = PayNotifWiringSamples.reviewNoAccount, onEvent = {}, reduceMotion = false)
    },
    PreviewEntry(name = "payment-a14-expense-detail-from-a-notification", fullScreen = true) {
        ExpenseDetailScreen(state = PayNotifWiringSamples.detailA14, onEvent = {})
    },
    PreviewEntry(name = "payment-a15-expense-detail-money-in-from-a-notification", fullScreen = true) {
        ExpenseDetailScreen(state = PayNotifWiringSamples.detailA15, onEvent = {})
    },
    PreviewEntry(name = "payment-h246-expense-detail-money-in-from-a-notification", fullScreen = true) {
        ExpenseDetailScreen(state = PayNotifWiringSamples.detailH246, onEvent = {}, canOpenLoan = true)
    },
    PreviewEntry(name = "payment-a16-add-to-expenses-from-a-notification", fullScreen = true) {
        AddToExpensesScreen(state = PayNotifWiringSamples.addA16, onEvent = {})
    },
    PreviewEntry(name = "lend-a16-lent-to-a-friend-from-a-notification", fullScreen = true) {
        LendPaymentScreen(state = PayNotifWiringSamples.lendA16, onEvent = {})
    },
    PreviewEntry(name = "you-a18-what-we-ve-read-payment-notifications-on", fullScreen = true) {
        WhatWeReadScreen(state = YouSamples.whatWeRead.copy(paymentNotificationsFound = 5))
    },
    PreviewEntry(name = "you-a18-feature-off-notifications-read", fullScreen = true) {
        WhatWeReadScreen(state = YouSamples.whatWeRead.copy(paymentNotificationsFound = 0))
    },
)

/** The design's sample states of part A on the shared screens. */
private object PayNotifWiringSamples {
    private val today = LocalDate.of(2026, 11, 16)
    private val gmail: PaymentApp = PaymentApps.of(PaymentApps.GMAIL)!!
    private val googlePay: PaymentApp = PaymentApps.of("com.google.android.apps.nbu.paisa.user")!!
    private val nineTwelve = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 9, 12), today = today)
    private val eightForty = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 8, 40), today = today)

    /** "ICICI Amazon Pay ••8890", as A 12, A 14 and A 16 write it. */
    private val amazonPayCard = PaymentAccount(name = "ICICI Amazon Pay", type = AccountType.WALLET, last4 = "8890", upiId = null)

    /** A 11's card: ₹180 at Swiggy, "Gmail · now". */
    private val swiggyFromGmail = DetectedPayment(
        id = 2,
        merchant = "Swiggy",
        amountMinor = 18_000,
        accountLast4 = "8890",
        seenAt = SeenAt.Now,
        lastSplitWith = null,
        othersWaiting = 0,
        app = gmail,
    )

    private val tracking = HomeSamples.default.content as HomeContent.Tracking

    /** A 11: the main design's Home (with the month's ring) and the payment from a Gmail notification. */
    val homeA11: HomeUiState = HomeSamples.detectedWithRing.copy(content = tracking.copy(detected = swiggyFromGmail))

    /** A 17: manual mode (02-everyday/02) with A 11's card between the spent card and the tip. */
    val homeA17: HomeUiState = HomeSamples.manualMode.copy(
        content = (HomeSamples.manualMode.content as HomeContent.Manual).copy(detected = swiggyFromGmail),
    )

    /** H 230: D 71 (Updated to 1.0.0 and the note) with A 11's payment. */
    val homeH230: HomeUiState = SmsCutNoteSamples.homeAfterUpdate.let { home ->
        home.copy(content = (home.content as HomeContent.Tracking).copy(detected = swiggyFromGmail.copy(lendable = true)))
    }

    /** H 231's LATEST: "Chai Point" ₹60 "Food · Google Pay", a payment read from a Google Pay notification. */
    val homeH231: HomeUiState = HomeSamples.default.copy(
        content = tracking.copy(
            detected = null,
            latest = listOf(
                ActivityItem(
                    id = ActivityItemId.Expense(31),
                    title = "Chai Point",
                    icon = AppIcon.Food,
                    amountPaise = 6_000,
                    detail = ActivityItemDetail.Personal(Category.FOOD, PaidWithLabel.App(googlePay.name)),
                ),
            ) + tracking.latest,
        ),
    )

    /** H 233: D 74 (manual mode with the note; no tip) with A 17's payment under the spent card. */
    val homeH233: HomeUiState = SmsCutNoteSamples.manual.copy(
        content = (SmsCutNoteSamples.manual.content as HomeContent.Manual).copy(detected = swiggyFromGmail),
    )

    private val reviewCard = ReviewPaymentsSamples.reviewing.card.copy(
        amountMinor = 18_000,
        time = nineTwelve,
        account = amazonPayCard,
        app = gmail,
    )

    /** A 12: the card of 02-everyday/34 read from a Gmail notification, with "Read from" / "Gmail notification". */
    val reviewA12 = ReviewPaymentsSamples.reviewing.copy(card = reviewCard)

    /** Not drawn as a frame (spec.md A 12): from Google Pay, no account: no Account row, "Google Pay notification". */
    val reviewNoAccount = ReviewPaymentsSamples.reviewing.copy(
        card = reviewCard.copy(payee = "Chai Point", amountMinor = 6_000, account = null, paidWith = PaidWith.UPI, app = googlePay),
    )

    private val swiggyDetails = ExpenseDetails(
        source = ExpenseSource.SMS,
        status = ExpenseStatus.ADDED,
        direction = Direction.DEBIT,
        merchant = "Swiggy",
        amountMinor = 18_000,
        currency = "INR",
        category = Category.FOOD,
        scope = ExpenseScope.ME,
        note = null,
        time = nineTwelve,
        account = amazonPayCard,
        paidWith = PaidWith.CARD,
        originalMessage = null,
        month = YearMonth.of(2026, 11),
        app = gmail,
        readAt = LocalDateTime.of(2026, 11, 16, 9, 12),
    )

    /** A 14: 02-everyday/08 read from a Gmail notification: WHERE IT CAME FROM in place of ORIGINAL MESSAGE. */
    val detailA14 = ExpenseDetailUiState.Shown(details = swiggyDetails, edit = null, confirmingDelete = false, lendable = true)

    private val rahulFromGooglePay = swiggyDetails.copy(
        direction = Direction.CREDIT,
        merchant = "Rahul Menon",
        amountMinor = 20_000,
        category = Category.OTHER,
        time = eightForty,
        account = null,
        paidWith = PaidWith.UPI,
        app = googlePay,
        readAt = LocalDateTime.of(2026, 11, 16, 8, 40),
    )

    /** A 15: 02-everyday/64, ₹200 in from Rahul Menon read from a Google Pay notification; Delete expense only. */
    val detailA15 = ExpenseDetailUiState.Shown(details = rahulFromGooglePay, edit = null, confirmingDelete = false)

    /** H 246: A 15 with part E's footer while a loan to Rahul is open (E 101). */
    val detailH246 = LendSamples.detailCanBeBorrowedOrRepaid.copy(details = rahulFromGooglePay)

    /** A 16: 02-everyday/05 read from a Gmail notification, "Today 9:12 · ICICI Amazon Pay ••8890 · Gmail". */
    val addA16 = (PaymentSamples.addToExpenses as AddToExpensesUiState.Form).copy(
        amountMinor = 18_000,
        account = amazonPayCard,
        note = "",
        app = gmail,
    )

    /** Not drawn (A 16, text only): Lent to a friend over the same payment. */
    val lendA16 = LendSamples.lendForm.copy(
        header = LendSamples.lendForm.header.copy(time = nineTwelve, account = amazonPayCard, app = gmail),
    )
}

/** You in the main scaffold with TRACKING's Payment notifications row saying [status]. */
private fun you(name: String, status: PayNotifStatus): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
        YouScreen(state = youState(status), contentPadding = padding)
    }
}

private fun youState(status: PayNotifStatus): YouUiState = YouSamples.default.copy(paymentNotifications = status)

/** Home in the main scaffold, as the Home previews show it. */
private fun home(name: String, state: HomeUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
        HomeScreen(state = state, contentPadding = padding)
    }
}
