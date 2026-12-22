package com.expenses.app.preview.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.PaidWith
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityContent
import com.expenses.app.ui.screens.activity.ActivityDate
import com.expenses.app.ui.screens.activity.ActivityDay
import com.expenses.app.ui.screens.activity.ActivityFilter
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.ActivitySamples
import com.expenses.app.ui.screens.activity.ActivityScreen
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.lend.LentFilter
import com.expenses.app.ui.screens.lend.LentRow
import com.expenses.app.ui.screens.lend.LentScreen
import com.expenses.app.ui.screens.lend.LentUiState
import com.expenses.app.ui.screens.month.MonthCategory
import com.expenses.app.ui.screens.month.MonthSamples
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.PaymentSamples
import com.expenses.app.ui.screens.review.ReviewPaymentsSamples
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.review.ReviewPaymentsUiState
import com.expenses.app.ui.screens.stats.StatsSamples
import com.expenses.app.ui.screens.stats.StatsScreen
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate
import java.time.YearMonth

/**
 * 1.0.0 part G step 1 (S5, the money look), with a fake open currency, to compare with design/spec/v1.0.0:
 * "currency-activity-usd" (G 206: the Tag 8 after "Activity", dollar rows), "currency-month-usd" (G 210: the Tag under
 * "Your month"), "currency-stats-usd" (G 211), "currency-lent-usd" (G 213's Tag and amounts on today's Lent screen),
 * "currency-review-usd" (G 215: the Tag under "Review payments" and a dollar card), "currency-expense-detail-usd"
 * (G 220's amount), "currency-expense-detail-jpy" (the yen bug fixed: "JP¥4,500", was "JPY 45"),
 * "currency-activity-foreign-row" (G 222: a yen row in the rupee list keeps its own mark), "currency-review-loading-usd"
 * and "currency-lent-loading-usd" (the loading frames with the Tag), "currency-review-add-all-other-currency" (not
 * drawn: Add all says a card in another currency is not counted), "currency-top-bar" (the
 * Top Bar with Tag under the plain one) and "currency-marks" (what Android's ICU gives in en-IN for each kind of
 * currency: mark, decimals, names, the cap).
 */
val currencyPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "currency-activity-usd", fullScreen = true) { InUsd { ActivityTab(UsdActivity) } },
    PreviewEntry(name = "currency-activity-foreign-row", fullScreen = true) { ActivityTab(ForeignRowActivity) },
    PreviewEntry(name = "currency-month-usd", fullScreen = true) { InUsd { MonthScreen(state = UsdMonth) } },
    PreviewEntry(name = "currency-stats-usd", fullScreen = true) {
        InUsd {
            StatsScreen(state = StatsSamples.default.copy(currency = USD, content = StatsSamples.default.content?.copy(currency = USD)))
        }
    },
    PreviewEntry(name = "currency-lent-usd", fullScreen = true) { InUsd { LentScreen(state = UsdLent, onEvent = {}, currency = USD) } },
    PreviewEntry(name = "currency-review-usd", fullScreen = true) {
        InUsd {
            val sample = ReviewPaymentsSamples.reviewing
            ReviewPaymentsScreen(
                state = sample.copy(
                    currency = USD,
                    card = sample.card.copy(amountMinor = 5_410, payee = "Whole Foods", category = Category.GROCERIES, currency = USD),
                ),
                onEvent = {},
                reduceMotion = false,
            )
        }
    },
    // W2 review fixes: the frames before the first read already carry the open currency's Tag (G 213, G 215), so the
    // Top Bar is 80 from the start.
    PreviewEntry(name = "currency-review-loading-usd", fullScreen = true) {
        InUsd {
            ReviewPaymentsScreen(state = ReviewPaymentsUiState.Loading, onEvent = {}, reduceMotion = false, currency = USD)
        }
    },
    PreviewEntry(name = "currency-lent-loading-usd", fullScreen = true) {
        InUsd {
            LentScreen(state = LentUiState.Loading, onEvent = {}, currency = USD)
        }
    },
    // Not drawn: Add all with rupees open and one card in dollars: added, not in the Total (build/keep/v1.0.0/not-drawn.md).
    PreviewEntry(name = "currency-review-add-all-other-currency", fullScreen = true) {
        val sample = ReviewPaymentsSamples.addAll
        ReviewPaymentsScreen(
            state = sample.copy(addAll = sample.addAll?.copy(count = 15, otherCurrencyCount = 1)),
            onEvent = {},
            reduceMotion = false,
        )
    },
    PreviewEntry(name = "currency-expense-detail-usd", fullScreen = true) {
        ExpenseDetailScreen(state = detailIn(USD, 5_410, "Whole Foods"), onEvent = {})
    },
    PreviewEntry(name = "currency-expense-detail-jpy", fullScreen = true) {
        ExpenseDetailScreen(state = detailIn("JPY", 4_500, "Lawson"), onEvent = {})
    },
    PreviewEntry(name = "currency-top-bar") {
        val month = stringResource(R.string.month_title)
        val lent = stringResource(R.string.lend_lent_title)
        val add = stringResource(R.string.lend_lent_add)
        Column(verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            TopBar(title = month, onBack = {})
            TopBar(title = month, onBack = {}, currencyTag = USD)
            TopBar(title = lent, onBack = {}, actionLabel = add, onAction = {}, currencyTag = "JPY")
        }
    },
    PreviewEntry(name = "currency-marks") { Marks() },
)

internal const val USD = "USD"

/**
 * [content] with dollars open, as the app's root provides it (`AppRoot`): screen readers then say the open currency's
 * amounts by name ("$54.10" as "54 US dollars 10 cents").
 */
@Composable
internal fun InUsd(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOpenCurrency provides USD, content = content)
}

internal val november: YearMonth = YearMonth.of(2026, 11)

/** One dollar row as G 206 draws it: "Food · Card", "Just you". */
internal fun usdRow(id: Long, title: String, icon: AppIcon, cents: Long, category: Category, paidWith: PaidWith) = ActivityItem(
    id = ActivityItemId.Expense(id),
    title = title,
    icon = icon,
    amountPaise = cents,
    detail = ActivityItemDetail.Personal(category = category, paidWith = PaidWithLabel.Method(paidWith)),
    currency = USD,
)

/** G 206: US dollars open, $412.50 spent in November, five dollar payments over two days. */
internal val UsdActivity: ActivityUiState = ActivityUiState(
    month = november,
    spentPaise = 41_250,
    fromSplitsPaise = 0,
    currency = USD,
    content = ActivityContent.Days(
        selectedFilter = ActivityFilter.All,
        days = listOf(
            ActivityDay(
                date = ActivityDate.Today,
                items = listOf(
                    usdRow(1, "Starbucks", AppIcon.Food, 640, Category.FOOD, PaidWith.CARD),
                    usdRow(2, "Whole Foods", AppIcon.Cart, 5_410, Category.GROCERIES, PaidWith.CARD),
                    usdRow(3, "Uber", AppIcon.Car, 1_820, Category.TRAVEL, PaidWith.CARD),
                ),
            ),
            ActivityDay(
                date = ActivityDate.Yesterday,
                items = listOf(
                    usdRow(4, "Trader Joe's", AppIcon.Cart, 3_275, Category.GROCERIES, PaidWith.CASH),
                    usdRow(5, "Netflix", AppIcon.Film, 1_549, Category.FUN, PaidWith.CARD),
                ),
            ),
        ),
    ),
)

/** G 222: rupees open, and a payment in yen among the rupee rows, with its own mark. */
private val ForeignRowActivity: ActivityUiState = run {
    val days = (ActivitySamples.default.content as ActivityContent.Days).days
    val yen = ActivityItem(
        id = ActivityItemId.Expense(9),
        title = "Lawson",
        icon = AppIcon.Food,
        amountPaise = 4_500,
        detail = ActivityItemDetail.Personal(category = Category.FOOD, paidWith = PaidWithLabel.Method(PaidWith.CARD)),
        currency = "JPY",
    )
    ActivitySamples.default.copy(
        content = ActivityContent.Days(
            selectedFilter = ActivityFilter.All,
            days = listOf(days.first().copy(items = listOf(yen) + days.first().items)) + days.drop(1),
        ),
    )
}

/** G 210: November in US dollars, by category. */
internal val UsdMonth = MonthSamples.default.copy(
    spentMinor = 41_250,
    currency = USD,
    categories = listOf(
        MonthCategory(Category.SHOPPING, count = 1, totalMinor = 28_556, percent = 69),
        MonthCategory(Category.GROCERIES, count = 2, totalMinor = 8_685, percent = 21),
        MonthCategory(Category.TRAVEL, count = 1, totalMinor = 1_820, percent = 4),
        MonthCategory(Category.FUN, count = 1, totalMinor = 1_549, percent = 4),
        MonthCategory(Category.FOOD, count = 1, totalMinor = 640, percent = 2),
    ),
    days = emptyList(),
)

/** G 213's figures: $50 lent to Sam Carter, nothing back. */
internal val UsdLent = LentUiState.Shown(
    stillOutMinor = 5_000,
    openPeople = 1,
    onlyOpenName = "Sam Carter",
    lentInAllMinor = 5_000,
    gotBackMinor = 0,
    filter = LentFilter.Open,
    open = listOf(
        LentRow(
            personId = 1, name = "Sam Carter", initial = "S", avatarColor = AvatarColor.Blue,
            loanCount = 1, backMinor = 0, outMinor = 5_000, repaidOn = null,
        ),
    ),
    repaid = emptyList(),
    today = LocalDate.of(2026, 11, 16),
    currency = USD,
)

/** Expense detail (design 08) with the payment in [currency]: [minor] of its minor units, paid to [merchant]. */
private fun detailIn(currency: String, minor: Long, merchant: String): ExpenseDetailUiState {
    val shown = PaymentSamples.expenseDetail as ExpenseDetailUiState.Shown
    return shown.copy(
        details = shown.details.copy(
            merchant = merchant,
            amountMinor = minor,
            currency = currency,
            category = Category.GROCERIES,
        ),
    )
}

/** Codes of each kind: rupees, symbols, a code mark (CHF), no decimals (JPY, IDR), three decimals (KWD). */
private val MarkCodes = listOf("INR", "USD", "EUR", "GBP", "CAD", "AUD", "SGD", "AED", "CHF", "JPY", "IDR", "KWD")

/** Each currency of [MarkCodes]: its mark, an amount, a whole one, a negative one, its names and its cap. */
@Composable
private fun Marks() {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        MarkCodes.forEach { code ->
            val info = CurrencyInfo.of(code)
            val unit = info.minorPerMajor
            AppText(
                text = "$code · ${formatMoney(1_234_567L * unit / 100, info)} · ${formatMoney(45 * unit, info)} · " +
                    "${formatMoney(-12 * unit, info)} · ${info.nameSingular} / ${info.namePlural} · " +
                    "cap ${formatMoney(info.capMinor, info)}",
                style = AppTheme.type.bodyM,
            )
        }
    }
}

/** The Activity tab in the main frame with the bottom navigation, as "screen-activity". */
@Composable
private fun ActivityTab(state: ActivityUiState) {
    MainScaffold(active = MainTab.Activity, onSelect = {}) { padding ->
        ActivityScreen(state = state, contentPadding = padding)
    }
}
