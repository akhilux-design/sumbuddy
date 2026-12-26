package com.expenses.app.preview.screens

import android.content.res.Configuration
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.PayBackFace
import com.expenses.app.notify.PaymentApps
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.ActivitySamples
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.home.DetectedPayment
import com.expenses.app.ui.screens.home.HomeContent
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.home.SeenAt
import com.expenses.app.ui.screens.home.SmsCutNoteSamples
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.paynotif.PayNotifStatus
import com.expenses.app.ui.screens.you.YouFamily
import com.expenses.app.ui.screens.you.YouScreen
import com.expenses.app.ui.screens.you.YouUiState
import com.expenses.app.ui.shell.MainScaffold

/**
 * 1.0.0 part E3, step S13b (spec-E.md b12; design/spec/README.md): Home's LENT AND BORROWED card and the
 * GROUPS label, and You's "Lent and borrowed", one entry per drawn state, named after its design number:
 * "home-e146-home-lent-and-borrowed-groups", "home-e147-home-only-borrowed-not-signed-in",
 * "you-e148-you-more-lent-and-borrowed", and the "1.0 together" frames of plan-1.0.md 2.8, "home-h230-..." to
 * "home-h236-..." and "you-h240-..." to "you-h242-..." (H 230, H 231 and H 233 were part A's previews until S13b gave
 * them their E rows; H 235 and H 236 draw the page at Android's largest font size, 200%, with the phone's own non-linear
 * scaling, so the capture needs no change to the phone's settings). Not drawn (not-drawn.md, "Build
 * S13b"): You's other second lines, "you-e148-only-borrowed-out", "you-e148-nothing-still-out" and
 * "you-e148-no-loan-yet"; "home-h236-lent-and-borrowed-at-the-largest-text", the card's two rows at 200%. The other frames that draw GROUPS (A 11, D 70, D 81, E 112, F 150 to F 157) keep their own
 * previews.
 */
val lentAndBorrowedHomePreviews: List<PreviewEntry> = listOf(
    home("home-e146-home-lent-and-borrowed-groups", LendSamples.homeE146),
    home("home-e147-home-only-borrowed-not-signed-in", LendSamples.homeE147),
    youAtMore("you-e148-you-more-lent-and-borrowed", LendSamples.youE148),
    youAtMore("you-e148-only-borrowed-out", LendSamples.youOnlyBorrowedOut),
    youAtMore("you-e148-nothing-still-out", LendSamples.youNothingStillOut),
    youAtMore("you-e148-no-loan-yet", LendSamples.youNoLoanYet),
    home("home-h230-home-the-day-after-the-update", TogetherSamples.homeH230),
    // H 231: H 230 scrolled until GROUPS is at the top (after the greeting, the bar, the note, the spent card, the payment).
    home("home-h231-home-scrolled", TogetherSamples.homeH230, scroll = ListScroll.ToItem(H230_GROUPS_INDEX)),
    // I 251 (part I): the same after Mom's ₹2,000 of income, the first row of LATEST.
    home("home-i251-home-scrolled-latest-with-income", TogetherSamples.homeI251, scroll = ListScroll.ToItem(H230_GROUPS_INDEX)),
    home("home-h232-home-end-of-the-list", TogetherSamples.homeH230, scroll = ListScroll.ToEnd),
    home("home-h233-home-manual-mode-the-note-and-a-payment-waiting", TogetherSamples.homeH233),
    // H 234: D 81 scrolled until the Family card is at the top (after the greeting, the note and the spent card).
    home("home-h234-home-family-side-without-a-family-scrolled", TogetherSamples.homeH234, scroll = ListScroll.ToItem(3)),
    // H 235 and H 236: D 77 (the note, no "Updated to 1.0.0") with H 230's parts, at Android's largest font size.
    home("home-h235-home-at-the-largest-text", TogetherSamples.homeH235, largestText = true),
    home(
        "home-h236-home-at-the-largest-text-scrolled",
        TogetherSamples.homeH235,
        scroll = ListScroll.ToItem(H235_GROUPS_INDEX),
        largestText = true,
    ),
    // H 236b: H 236 scrolled to LATEST. In Rahul's row "Borrowed" would break beside "Not spending".
    home(
        "home-h236b-home-s-latest-at-the-largest-text",
        TogetherSamples.homeH235,
        scroll = ListScroll.ToItem(H235_LATEST_INDEX),
        largestText = true,
    ),
    // Not drawn: H 236 scrolled on to LENT AND BORROWED, which the app's whole-page scaling puts below H 236's fold.
    home(
        "home-h236-lent-and-borrowed-at-the-largest-text",
        TogetherSamples.homeH235,
        scroll = ListScroll.ToItem(H235_GROUPS_INDEX + 4),
        largestText = true,
    ),
    PreviewEntry(name = "you-h240-you-signed-in", fullScreen = true) { You(TogetherSamples.youH240, atMore = false) },
    youAtMore("you-h241-you-more", TogetherSamples.youH240),
    PreviewEntry(name = "you-h242-you-signed-out", fullScreen = true) { You(TogetherSamples.youH242, atMore = false) },
)

/** Where GROUPS is in H 230's list: greeting, "Updated to 1.0.0", the note, the spent card, the payment, then GROUPS. */
private const val H230_GROUPS_INDEX = 5

/**
 * Where GROUPS is in H 235's list: greeting, the note, the spent card, the payment, then GROUPS; then the tiles, CARD
 * BILLS and its card, and LENT AND BORROWED.
 */
private const val H235_GROUPS_INDEX = 4

/** Where LATEST is in H 235's list, after LENT AND BORROWED and its card. */
private const val H235_LATEST_INDEX = H235_GROUPS_INDEX + 6

/** Android's largest font size (also You at the largest text, G 193). */
internal const val LARGEST_FONT_SCALE = 2f

/** The "1.0 together" frames' sample (plan-1.0.md 2.8): Monday 16 Nov 2026, ₹18,240 in November. */
internal object TogetherSamples {
    private val gmail = PaymentApps.of(PaymentApps.GMAIL)!!
    private val googlePay = PaymentApps.of("com.google.android.apps.nbu.paisa.user")!!

    /**
     * A 11's ₹180 at Swiggy, read from a Gmail notification; something borrowed is open, so its friend button reads "Lent
     * or paid back", with no hint line, as Swiggy is no one the person borrowed from.
     */
    private val swiggyFromGmail = DetectedPayment(
        id = 2,
        merchant = "Swiggy",
        amountMinor = 18_000,
        accountLast4 = "8890",
        seenAt = SeenAt.Now,
        lastSplitWith = null,
        othersWaiting = 0,
        app = gmail,
        payBack = PayBackFace(),
    )

    private val tracking = HomeSamples.default.content as HomeContent.Tracking
    private val cardBillRows = (HomeSamples.cardBills.content as HomeContent.Tracking).latest

    /** H 231's LATEST: Rahul's ₹1,000 borrowed, Chai Point read from Google Pay, then the main design's Uber, Swiggy, Blinkit. */
    private val latest = listOf(
        ActivityItem(
            id = ActivityItemId.Expense(43),
            title = "Rahul Menon",
            icon = AppIcon.Cash,
            amountPaise = 100_000,
            detail = ActivityItemDetail.Borrowed(friend = "Rahul", paidWith = PaidWithLabel.Method(PaidWith.UPI)),
        ),
        ActivityItem(
            id = ActivityItemId.Expense(31),
            title = "Chai Point",
            icon = AppIcon.Food,
            amountPaise = 6_000,
            detail = ActivityItemDetail.Personal(Category.FOOD, PaidWithLabel.App(googlePay.name)),
        ),
    ) + tracking.latest + cardBillRows

    /**
     * H 230: D 71 ("Updated to 1.0.0", the note) with A 11's payment, then GROUPS and the tiles, CARD BILLS, LENT AND
     * BORROWED with both rows and LATEST (H 231, H 232 scroll down to them).
     */
    val homeH230: HomeUiState = SmsCutNoteSamples.homeAfterUpdate.let { home ->
        home.copy(
            content = (home.content as HomeContent.Tracking).copy(detected = swiggyFromGmail, latest = latest),
            cardBills = HomeSamples.cardBills.cardBills,
            lent = LendSamples.lentAndBorrowedEntry,
        )
    }

    /** I 251 (part I): H 230 after Mom's ₹2,000 was added as income (I 274): "+₹87,000" on the card and her row first in LATEST. */
    val homeI251: HomeUiState = homeH230.copy(
        content = (homeH230.content as HomeContent.Tracking).copy(latest = listOf(ActivitySamples.incomeRow(IncomeSamples.momToday)) + latest),
        incomeMinor = IncomeSamples.NOVEMBER_INCOME_AFTER_MOM_MINOR,
    )

    /**
     * H 235 (and H 236 scrolled): D 77, the Home with the note (no "Updated to 1.0.0"), with H 230's payment, GROUPS,
     * CARD BILLS, LENT AND BORROWED and LATEST.
     */
    val homeH235: HomeUiState = SmsCutNoteSamples.home.let { home ->
        home.copy(
            content = (home.content as HomeContent.Tracking).copy(detected = swiggyFromGmail, latest = latest),
            cardBills = HomeSamples.cardBills.cardBills,
            lent = LendSamples.lentAndBorrowedEntry,
        )
    }

    /** H 233: D 74 (manual mode with the note; no tip) with A 17's payment, "Lent or paid back", and LENT AND BORROWED. */
    val homeH233: HomeUiState = SmsCutNoteSamples.manual.copy(
        content = (SmsCutNoteSamples.manual.content as HomeContent.Manual).copy(detected = swiggyFromGmail),
        lent = LendSamples.lentAndBorrowedEntry,
    )

    /**
     * H 234: D 81 (the Family side without a family, the note) whose ₹450 at Swiggy reads "Lent or paid back"; GROUPS
     * over the tiles; no LENT AND BORROWED (Me only).
     */
    val homeH234: HomeUiState = SmsCutNoteSamples.family.let { home ->
        val content = home.content as HomeContent.Tracking
        home.copy(content = content.copy(detected = content.detected?.copy(payBack = PayBackFace())))
    }

    /** H 240: You signed in, payment notifications on with 5 apps, and both sides out under MORE (H 241). */
    val youH240: YouUiState = LendSamples.youE148.copy(paymentNotifications = PayNotifStatus.On(apps = 5))

    /** H 242: H 240 signed out: the sign-in card under the profile; Family asks to set up. */
    val youH242: YouUiState = youH240.copy(signedIn = false, family = YouFamily.None)
}

/** How far a Home preview's list is scrolled before the capture. */
private sealed interface ListScroll {
    /** The item at [index] at the top of the list, under its top padding (H 231, H 234, H 236, I 251). */
    data class ToItem(val index: Int) : ListScroll

    /** Scrolled to the end of the list (H 232). */
    data object ToEnd : ListScroll
}

/**
 * Home in [state] inside the main scaffold, scrolled as [scroll] says; at Android's largest font size when
 * [largestText].
 */
private fun home(name: String, state: HomeUiState, scroll: ListScroll? = null, largestText: Boolean = false): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) {
        FontScale(if (largestText) LARGEST_FONT_SCALE else null) {
            val list = rememberLazyListState()
            if (scroll != null) {
                LaunchedEffect(list) {
                    // Once the list is laid out.
                    withFrameNanos { }
                    withFrameNanos { }
                    when (scroll) {
                        is ListScroll.ToItem -> list.scrollToItem(scroll.index)
                        ListScroll.ToEnd -> list.scrollToItem((list.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                    }
                }
            }
            MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                HomeScreen(state = state, contentPadding = padding, listState = list)
            }
        }
    }

/** You in [state], scrolled to its end (MORE), inside the main scaffold. */
private fun youAtMore(name: String, state: YouUiState): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) { You(state, atMore = true) }

@Composable
private fun You(state: YouUiState, atMore: Boolean) {
    val scroll = rememberScrollState()
    // Once the page is measured its end is known; scroll there before the capture.
    if (atMore) LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
        YouScreen(state = state, contentPadding = padding, scrollState = scroll)
    }
}

/**
 * [content] with the text at [scale] of its size, as Android's font size setting makes it (the phone's own non-linear
 * scaling above 130%), or as the phone has it when [scale] is null.
 */
@Composable
internal fun FontScale(scale: Float?, content: @Composable () -> Unit) {
    if (scale == null) return content()
    val context = LocalContext.current
    val phone = LocalConfiguration.current
    val density = remember(context, phone, scale) {
        val configuration = Configuration(phone).apply { fontScale = scale }
        Density(context.createConfigurationContext(configuration))
    }
    CompositionLocalProvider(LocalDensity provides density, content = content)
}
