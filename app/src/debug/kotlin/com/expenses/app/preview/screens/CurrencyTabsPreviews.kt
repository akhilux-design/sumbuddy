package com.expenses.app.preview.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.LoanDirection
import com.expenses.app.notify.PaymentApps
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.LocalOpenCurrency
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
import com.expenses.app.ui.screens.activity.ActivityScreen
import com.expenses.app.ui.screens.activity.ActivitySearch
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.currency.SwitchedBar
import com.expenses.app.ui.screens.currency.SwitchedBy
import com.expenses.app.ui.screens.groups.GroupsSamples
import com.expenses.app.ui.screens.groups.GroupsScreen
import com.expenses.app.ui.screens.home.DetectedPayment
import com.expenses.app.ui.screens.home.HomeContent
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.home.LentEntry
import com.expenses.app.ui.screens.home.SeenAt
import com.expenses.app.ui.screens.home.WaitingElsewhere
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.lend.LentFilter
import com.expenses.app.ui.screens.lend.LentRow
import com.expenses.app.ui.screens.lend.LentScreen
import com.expenses.app.ui.screens.lend.LentUiState
import com.expenses.app.ui.screens.month.MonthLent
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.screens.review.ReviewPaymentsSamples
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.review.ReviewPaymentsUiState
import com.expenses.app.ui.screens.stats.ScopeChoice
import com.expenses.app.ui.screens.stats.StatsSamples
import com.expenses.app.ui.screens.stats.StatsScope
import com.expenses.app.ui.screens.stats.StatsScreen
import com.expenses.app.ui.screens.stats.StatsView
import com.expenses.app.ui.shell.MainScaffold
import java.time.LocalDate
import java.time.LocalDateTime

private const val IDR = "IDR"

/** [whole] units of [code] in its minor units ("IDR 12,450,000" whatever Android gives the rupiah as decimals). */
private fun minorOf(whole: Long, code: String): Long = (1..CurrencyInfo.of(code).scale).fold(whole) { minor, _ -> minor * 10 }

/** Home in [state] inside the main scaffold, with [open] as the open currency; at Android's largest font size when [largestText]. */
private fun home(name: String, state: HomeUiState, open: String = USD, largestText: Boolean = false): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) {
        FontScale(if (largestText) LARGEST_FONT_SCALE else null) {
            InCurrency(open) {
                MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                    HomeScreen(state = state, contentPadding = padding)
                }
            }
        }
    }

/** [content] with [code] open, as the app's root provides it (`AppRoot`). */
@Composable
private fun InCurrency(code: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOpenCurrency provides code, content = content)
}

/** The Activity tab in the main frame with the bottom navigation. */
@Composable
private fun Activity(state: ActivityUiState) {
    MainScaffold(active = MainTab.Activity, onSelect = {}) { padding ->
        ActivityScreen(state = state, contentPadding = padding)
    }
}

/** G 196's three rows under LATEST (G 206's first three). */
private val usdLatest: List<ActivityItem> = listOf(
    usdRow(1, "Starbucks", AppIcon.Food, 640, Category.FOOD, PaidWith.CARD),
    usdRow(2, "Whole Foods", AppIcon.Cart, 5_410, Category.GROCERIES, PaidWith.CARD),
    usdRow(3, "Uber", AppIcon.Car, 1_820, Category.TRAVEL, PaidWith.CARD),
)

/** G 196 and I 257: US dollars open, $412.50 and $1,200.00 of income in November, nothing waiting; no toggle, no GROUPS. */
private val G196: HomeUiState = HomeSamples.nothingWaiting.copy(
    spentMinor = 41_250,
    incomeMinor = IncomeSamples.DOLLAR_INCOME_MINOR,
    currency = USD,
    content = HomeContent.Tracking(detected = null, splitTotals = null, latest = usdLatest),
)

/** G 194: US dollars just added, nothing in them yet: $0, "nothing yet in US dollars" and the card of a new currency. */
private val G194: HomeUiState = G196.copy(spentMinor = 0, incomeMinor = 0, content = HomeContent.StartFresh)

/** G 195: three card payments moved to dollars when they were added (G 192): $46.39, and $12.99 at Netflix waits; no Split. */
private val G195: HomeUiState = G196.copy(
    spentMinor = 4_639,
    incomeMinor = 0,
    content = HomeContent.Tracking(
        detected = DetectedPayment(
            id = 7,
            merchant = "Netflix",
            amountMinor = 1_299,
            accountLast4 = "4521",
            seenAt = SeenAt.Now,
            lastSplitWith = null,
            othersWaiting = 0,
            splittable = false,
            currency = USD,
        ),
        splitTotals = null,
        latest = listOf(
            usdRow(4, "Trader Joe's", AppIcon.Cart, 3_275, Category.GROCERIES, PaidWith.CARD),
            usdRow(6, "Walgreens", AppIcon.Medical, 1_364, Category.MEDICAL, PaidWith.CARD),
        ),
    ),
)

/** G 197: G 196 with two rupee payments waiting: the line under the spent card. */
private val G197: HomeUiState = G196.copy(waitingElsewhere = WaitingElsewhere(count = 2, currency = Expense.INR))

/** G 198: rupees open (F 150, ₹2,500 to Priya Nair waits) with one dollar payment waiting. */
private val G198: HomeUiState = HomeSamples.f150PaymentWaiting.copy(waitingElsewhere = WaitingElsewhere(count = 1, currency = USD))

/** G 199: G 198 after a notification of a rupee payment switched from US dollars: "Showing rupees" on top. */
private val G199: HomeUiState = G198.copy(switched = SwitchedBar(shown = Expense.INR, previous = USD, by = SwitchedBy.Payment))

/** G 200: G 196 with $50 lent to Sam Carter: LENT AND BORROWED in dollars. */
private val G200: HomeUiState = G196.copy(lent = LentEntry(stillOutMinor = 5_000, people = 1, onlyName = "Sam Carter", currency = USD))

/** G 201: G 196 in manual mode: "added by hand in US dollars"; no tip (it offers rupee SMS). */
private val G201: HomeUiState = G196.copy(content = HomeContent.Manual(showTrackingTip = false, latest = usdLatest))

/** G 202: Indonesian rupiahs open: the code as the mark, IDR 12,450,000; no income in them yet. */
private val G202: HomeUiState = G196.copy(
    spentMinor = minorOf(12_450_000, IDR),
    incomeMinor = 0,
    currency = IDR,
    content = HomeContent.Tracking(
        detected = null,
        splitTotals = null,
        latest = listOf(
            rowIn(IDR, 1, "Kopi Kenangan", AppIcon.Food, minorOf(45_000, IDR), Category.FOOD),
            rowIn(IDR, 2, "Indomaret", AppIcon.Cart, minorOf(152_300, IDR), Category.GROCERIES),
            rowIn(IDR, 3, "Grab", AppIcon.Car, minorOf(87_500, IDR), Category.TRAVEL),
        ),
    ),
)

/** A card payment in [code], "Food · Card", "Just you". */
private fun rowIn(code: String, id: Long, title: String, icon: AppIcon, minor: Long, category: Category) = ActivityItem(
    id = ActivityItemId.Expense(id),
    title = title,
    icon = icon,
    amountPaise = minor,
    detail = ActivityItemDetail.Personal(category = category, paidWith = PaidWithLabel.Method(PaidWith.CARD)),
    currency = code,
)

/** G 207: nothing in US dollars yet in November. */
private val G207: ActivityUiState = UsdActivity.copy(spentPaise = 0, content = ActivityContent.Empty)

/** G 208: search for "uber" finds nothing in US dollars. */
private val G208: ActivityUiState = UsdActivity.copy(
    content = ActivityContent.Days(selectedFilter = ActivityFilter.All, days = emptyList()),
    search = ActivitySearch(query = "uber", found = ActivityFound(count = 0, countedPaise = 0)),
)

/** G 222: rupees open; Netflix's $15.49, read while US dollars is not added, is listed first, "Not counted". */
private val G222: ActivityUiState = run {
    val days = (ActivitySamples.default.content as ActivityContent.Days).days
    val netflix = ActivityItem(
        id = ActivityItemId.Expense(9),
        title = "Netflix",
        icon = AppIcon.Film,
        amountPaise = 1_549,
        detail = ActivityItemDetail.InAnotherCurrency(PaidWithLabel.Account(name = "ICICI card", last4 = "4521")),
        currency = USD,
    )
    ActivitySamples.default.copy(
        content = ActivityContent.Days(
            selectedFilter = ActivityFilter.All,
            days = listOf(days.first().copy(items = listOf(netflix) + days.first().items)) + days.drop(1),
        ),
    )
}

/** G 210: November in dollars with today's two rows. */
private val G210 = UsdMonth.copy(days = listOf(ActivityDay(ActivityDate.Today, usdLatest.take(2))))

/** G 226: rupees, E 127's month with a forex load moved to US dollars: "Moved to other currencies · 1 payment". */
private val G226 = LendSamples.monthPaidBack.copy(moved = MonthLent(count = 1, totalMinor = 4_000_000))

/** G 211: Statistics in dollars: Me only (no picker), Category and Time, $412.50 and $26 a day. */
private val G211 = StatsSamples.default.let { stats ->
    stats.copy(
        choices = listOf(ScopeChoice(StatsScope.Me)),
        currency = USD,
        view = StatsView.CATEGORY,
        content = stats.content?.copy(
            totalMinor = 41_250,
            count = 6,
            perDayMinor = 2_600,
            categories = UsdMonth.categories,
            currency = USD,
        ),
    )
}

/** G 215's card: $12.99 at Netflix from the ICICI card ••4521, today 9:12 am, Fun; the only one. */
private val netflixCard = ReviewPaymentsSamples.reviewing.card.copy(
    id = 7,
    amountMinor = 1_299,
    payee = "Netflix",
    time = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 9, 12), today = LocalDate.of(2026, 11, 16)),
    account = PaymentAccount(name = "ICICI", type = AccountType.CREDIT_CARD, last4 = "4521", upiId = null),
    paidWith = PaidWith.CARD,
    category = Category.FUN,
    currency = USD,
)

/** G 215: Review payments in dollars, 1 of 1: Edit details alone (no Split it instead). */
private val G215: ReviewPaymentsUiState.Reviewing =
    ReviewPaymentsSamples.reviewing.copy(card = netflixCard, cardsBehind = 0, position = 1, total = 1, currency = USD)

/** H 249: G 215's card read from a Gmail notification. */
private val H249: ReviewPaymentsUiState.Reviewing = G215.copy(card = netflixCard.copy(app = PaymentApps.of(PaymentApps.GMAIL)))

/** H 248: the Borrowed side in dollars: $40 still to give back to Neha Kapoor. */
private val H248 = LentUiState.Shown(
    stillOutMinor = 4_000,
    openPeople = 1,
    onlyOpenName = "Neha Kapoor",
    lentInAllMinor = 4_000,
    gotBackMinor = 0,
    filter = LentFilter.Open,
    open = listOf(
        LentRow(
            personId = 2, name = "Neha Kapoor", initial = "N", avatarColor = AvatarColor.Blue,
            loanCount = 1, backMinor = 0, outMinor = 4_000, repaidOn = null,
        ),
    ),
    repaid = emptyList(),
    today = LocalDate.of(2026, 11, 16),
    side = LoanDirection.BORROWED,
    currency = USD,
)

/**
 * 1.0.0 part G5, step S17 (build/keep/v1.0.0/spec-G.md b7; the approved export build/keep/v1.0.0/spec-snapshot-pre-I):
 * Home and the tabs in the open currency, one entry per drawn state, named after its design number: "home-g194-..." to
 * "home-g203-...", "activity-g206-...", "activity-g207-...", "activity-g208-...", "groups-g209-...", "month-g210-...",
 * "stats-g211-...", "lend-g213-...", "lend-g214-...", "review-g215-...", "activity-g222-...", "month-g226-...", and the
 * "1.0 together" frames "lend-h248-..." and "review-h249-...". Not drawn (build/keep/v1.0.0/not-drawn.md, "Build S17"):
 * "home-g197-other-currencies-waiting" (payments wait in two currencies that are not open) and
 * "lend-g214-borrowed-side" (the Borrowed side's words).
 */
val currencyTabsPreviews: List<PreviewEntry> = listOf(
    home("home-g194-home-us-dollars-just-added", G194),
    home("home-g195-home-us-dollars-card-payments-moved", G195),
    home("home-g196-home-us-dollars", G196),
    home("home-g197-home-us-dollars-rupees-waiting", G197),
    home("home-g197-other-currencies-waiting", G196.copy(waitingElsewhere = WaitingElsewhere(count = 3, currency = null))),
    home("home-g198-home-rupees-a-dollar-payment-waiting", G198, open = Expense.INR),
    home("home-g199-home-switched-by-a-notification", G199, open = Expense.INR),
    home("home-g200-home-us-dollars-with-loans", G200),
    home("home-g201-home-us-dollars-manual-mode", G201),
    home("home-g202-home-indonesian-rupiah", G202, open = IDR),
    home("home-g203-home-us-dollars-largest-text", G196, largestText = true),
    // 1.0.0 part I, S23: G 196 and G 202 with income (spec-I.md b8, b11); I 258's IDR 3,500,000 stays on one line.
    home("home-i257-home-in-us-dollars", G196),
    home("home-i258-home-long-amounts", G202.copy(incomeMinor = minorOf(3_500_000, IDR)), open = IDR),
    PreviewEntry(name = "activity-g206-activity-us-dollars", fullScreen = true) { InUsd { Activity(UsdActivity) } },
    PreviewEntry(name = "activity-g207-activity-us-dollars-empty", fullScreen = true) { InUsd { Activity(G207) } },
    PreviewEntry(name = "activity-g208-activity-search-nothing-found", fullScreen = true) { InUsd { Activity(G208) } },
    PreviewEntry(name = "groups-g209-groups-us-dollars", fullScreen = true) {
        InUsd {
            MainScaffold(active = MainTab.Groups, onSelect = {}) { padding ->
                GroupsScreen(state = GroupsSamples.default, contentPadding = padding, currency = USD)
            }
        }
    },
    PreviewEntry(name = "month-g210-your-month-us-dollars", fullScreen = true) { InUsd { MonthScreen(state = G210) } },
    PreviewEntry(name = "stats-g211-statistics-us-dollars", fullScreen = true) { InUsd { StatsScreen(state = G211) } },
    PreviewEntry(name = "month-g226-your-month-rupees-moved-money", fullScreen = true) { MonthScreen(state = G226) },
    PreviewEntry(name = "lend-g213-lent-and-borrowed-us-dollars", fullScreen = true) {
        InUsd { LentScreen(state = UsdLent, onEvent = {}, currency = USD) }
    },
    PreviewEntry(name = "lend-g214-lent-and-borrowed-us-dollars-nothing-yet", fullScreen = true) {
        InUsd { LentScreen(state = LentUiState.Empty(LoanDirection.LENT), onEvent = {}, currency = USD) }
    },
    PreviewEntry(name = "lend-g214-borrowed-side", fullScreen = true) {
        InUsd { LentScreen(state = LentUiState.Empty(LoanDirection.BORROWED), onEvent = {}, currency = USD) }
    },
    PreviewEntry(name = "review-g215-review-payments-us-dollars", fullScreen = true) {
        InUsd { ReviewPaymentsScreen(state = G215, onEvent = {}, reduceMotion = false, currency = USD) }
    },
    PreviewEntry(name = "activity-g222-activity-rupees-a-row-in-a-currency-not-added", fullScreen = true) { Activity(G222) },
    PreviewEntry(name = "lend-h248-lent-and-borrowed-borrowed-side-us-dollars", fullScreen = true) {
        InUsd { LentScreen(state = H248, onEvent = {}, currency = USD) }
    },
    PreviewEntry(name = "review-h249-review-payments-us-dollars-from-a-notification", fullScreen = true) {
        InUsd { ReviewPaymentsScreen(state = H249, onEvent = {}, reduceMotion = false, currency = USD) }
    },
)
