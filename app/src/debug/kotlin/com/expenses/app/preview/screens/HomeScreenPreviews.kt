package com.expenses.app.preview.screens

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeContent
import com.expenses.app.ui.screens.home.HomeIncomeSamples
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.shell.MainScaffold

/**
 * Previews of the Home tab, one per design state in `design/spec/screens/02-everyday/`:
 * "screen-home" (00-home), "screen-home-start-fresh" (01), "screen-home-manual" (02) and
 * "screen-home-offline" (03) and "screen-home-several-waiting" (33), and "groups-home-home-no-splits" (00 for
 * someone who splits with nobody: no split tiles and no "Last time you split" line). Each shows the screen inside the
 * main scaffold with Home active. 1.0.0's Homes are named after the design's numbers (design/spec/v1.0.0): "home-f150-..."
 * to "home-f157-..." of part F, and "home-i250-..." to "home-i265-..." of part I, the month's income on the spent card and
 * "Is this income?" (I 251 is beside H 231 in `LentAndBorrowedHomePreviews.kt`, I 257 and I 258 are in
 * `CurrencyTabsPreviews.kt`; I 260 is I 250 with the card held down).
 */
val homeScreenPreviews: List<PreviewEntry> = listOf(
    homePreview(name = "screen-home", state = HomeSamples.default),
    homePreview(name = "screen-home-start-fresh", state = HomeSamples.startFresh),
    homePreview(name = "screen-home-manual", state = HomeSamples.manualMode),
    homePreview(name = "screen-home-offline", state = HomeSamples.offline),
    homePreview(name = "screen-home-several-waiting", state = HomeSamples.severalWaiting),
    homePreview(name = "groups-home-home-no-splits", state = HomeSamples.noSplits),
    // 145: CARD BILLS between the spent card and Latest (docs/card-bills.md 2.4).
    homePreview(name = "screen-home-card-bills", state = HomeSamples.cardBills),
    // v0.3.3 17 without "Bill marked as paid": a Card bill payment in LATEST, "Not counted".
    homePreview(name = "screen-home-card-bill-payment", state = HomeSamples.cardBillPayment),
    // v0.3.3 17: the same with "Bill marked as paid" and Undo under the greeting.
    homePreview(name = "screen-home-card-bill-paid", state = HomeSamples.cardBillPaid),
    // Not drawn: UPI-ID payees shown whole, broken only after the "@", and ₹0 tiles in the neutral colour.
    homePreview(name = "screen-home-upi-payees", state = HomeSamples.upiPayees),
    // Not drawn: a card bill payment waits, so the card has Add and Ignore only.
    homePreview(name = "screen-home-card-bill-waiting", state = HomeSamples.cardBillWaiting),
    // v0.3.3 70: "Payment ignored" with Undo in the card's place.
    homePreview(name = "screen-home-undo-after-ignore", state = HomeSamples.ignored),
    // v0.3.3 71: the same with the next payment under it ("Review all 13").
    homePreview(name = "screen-home-undo-after-ignore-more-waiting", state = HomeSamples.ignoredMoreWaiting),
    // v0.3.3 81: "Updated to 0.3.3" with See above the spent card.
    homePreview(name = "screen-home-whats-new", state = HomeSamples.whatsNew),
    // v0.3.3 82: the sheet "What's new in 0.3.3" over it, the bottom navigation included.
    homePreview(name = "screen-home-whats-new-sheet", state = HomeSamples.whatsNewSheet),
    // The website's Home and Family month (`scripts/site-assets.mjs`) and store screenshots 1.png and 7.png
    // (docs/publishing.md): 02-everyday/00 and 06-family/02. Without a "Last time you split" line, LATEST stands clear of the bar.
    homePreview(name = "screen-home-payment-detected", state = HomeSamples.f150PaymentWaiting),
    homePreview(name = "screen-home-family-month", state = HomeSamples.familyMonth),
    // 1.0.0 step S7 (build/keep/v1.0.0/spec-F.md F1), without its floating button since part J: design/spec/v1.0.0 F 150 to
    // F 157.
    // F 157 is F 150 captured with Android's font size at its largest (`adb shell settings put system font_scale 2.0`).
    homePreview(name = "home-f150-home-payment-waiting", state = HomeSamples.f150PaymentWaiting),
    homePreview(name = "home-f151-home-manual-mode", state = HomeSamples.f151ManualMode),
    // F 152's scroll: the greeting is 210 above where it rests.
    homePreview(name = "home-f152-home-scrolled-two-adds", state = HomeSamples.f152ThreeLatest, scroll = HomeScroll.By(210.dp)),
    homePreview(name = "home-f153-home-end-of-the-list", state = HomeSamples.f152ThreeLatest, scroll = HomeScroll.ToEnd),
    homePreview(name = "home-f154-home-start-fresh", state = HomeSamples.startFresh),
    homePreview(name = "home-f155-family-month", state = HomeSamples.familyMonth),
    homePreview(name = "home-f156-home-family-side-without-a-family", state = HomeSamples.familyNoFamily),
    homePreview(name = "home-f157-home-at-the-largest-text", state = HomeSamples.f150PaymentWaiting, largestText = true),
    // F 157b: the same scrolled to the payment card, whose source stands under its tag at this text size.
    homePreview(
        name = "home-f157b-home-payment-card-at-the-largest-text",
        state = HomeSamples.f150PaymentWaiting,
        scroll = HomeScroll.By(470.dp),
        largestText = true,
    ),
    // Not drawn: the end of the list (8 above the bar, spec-J.md R43) of the longest Me side (CARD BILLS, LENT, five rows), of manual mode and of the family month.
    homePreview(name = "home-f153-longest-home-end-of-the-list", state = HomeSamples.f153LongestHome, scroll = HomeScroll.ToEnd),
    homePreview(name = "home-f153-manual-mode-end-of-the-list", state = HomeSamples.f151ManualMode, scroll = HomeScroll.ToEnd),
    homePreview(name = "home-f153-family-month-end-of-the-list", state = HomeSamples.familyMonth, scroll = HomeScroll.ToEnd),
    // Not drawn (W3 deep review, questions.md BW3-11): the Family side with no family and nothing marked Family yet, no
    // bare LATEST heading at the end of the list.
    homePreview(
        name = "home-family-side-nothing-marked-yet",
        state = HomeSamples.familyNoFamily.copy(content = (HomeSamples.familyNoFamily.content as HomeContent.Tracking).copy(latest = emptyList())),
        scroll = HomeScroll.ToEnd,
    ),
    // 1.0.0 step S23, part I (build/keep/v1.0.0/spec-I.md b3, b11): design/spec/v1.0.0 I 250 to I 265.
    homePreview(name = "home-i250-home-with-income", state = TogetherSamples.homeH230),
    homePreview(name = "home-i252-home-no-income-yet", state = TogetherSamples.homeH230.copy(incomeMinor = 0)),
    homePreview(name = "home-i253-home-manual-mode", state = HomeSamples.manualMode),
    homePreview(name = "home-i254-home-start-fresh", state = HomeSamples.startFresh),
    homePreview(name = "home-i255-home-family-side-without-a-family", state = HomeSamples.familyNoFamily),
    homePreview(name = "home-i256-family-month", state = HomeSamples.familyMonth),
    homePreview(name = "home-i259-home-at-the-largest-text", state = TogetherSamples.homeH235, largestText = true),
    homePreview(name = "home-i261-home-asks-is-this-income", state = HomeIncomeSamples.asks),
    homePreview(name = "home-i262-home-counted-from-the-question", state = HomeIncomeSamples.counted),
    homePreview(name = "home-i263-home-not-income-from-the-question", state = HomeIncomeSamples.kept),
    homePreview(name = "home-i264-home-two-waiting-to-be-asked", state = HomeIncomeSamples.asksTwo),
    homePreview(name = "home-i265-home-manual-mode-asks", state = HomeIncomeSamples.manualAsks),
    // Not drawn: money in of an earlier day ("••4521 · 15 Nov") with "2 more after this"; and I 258's long amounts in
    // rupees, "₹1,23,45,678" over "+₹2,00,00,000". The question at Android's largest font size is I 264b.
    homePreview(name = "home-i264-an-earlier-day-two-more", state = HomeIncomeSamples.asksAboutYesterday),
    homePreview(name = "home-i264-at-the-largest-text", state = HomeIncomeSamples.asksTwo, scroll = HomeScroll.By(470.dp), largestText = true),
    homePreview(
        name = "home-i258-long-amounts-in-rupees",
        state = HomeSamples.nothingWaiting.copy(spentMinor = 1_234_567_800, incomeMinor = 2_000_000_000),
    ),
)

/** How far a preview's list is scrolled before the capture. */
private sealed interface HomeScroll {
    /** Scrolled down by [distance] (F 152: the design's 160). */
    data class By(val distance: Dp) : HomeScroll

    /** Scrolled to the end of the list (F 153). */
    data object ToEnd : HomeScroll
}

/**
 * A full-screen preview of [state] inside the main scaffold with the Home tab active, scrolled as [scroll] says; at
 * Android's largest font size when [largestText].
 */
private fun homePreview(name: String, state: HomeUiState, scroll: HomeScroll? = null, largestText: Boolean = false): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) {
        FontScale(if (largestText) LARGEST_FONT_SCALE else null) {
            val list = rememberLazyListState()
            val density = LocalDensity.current
            if (scroll != null) {
                LaunchedEffect(list) {
                    // Once the list is laid out.
                    withFrameNanos { }
                    withFrameNanos { }
                    when (scroll) {
                        is HomeScroll.By -> list.scrollBy(with(density) { scroll.distance.toPx() })
                        // The last item at the top when it could be; the list stops at its end.
                        HomeScroll.ToEnd -> list.scrollToItem((list.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                    }
                }
            }
            MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                HomeScreen(state = state, contentPadding = padding, listState = list)
            }
        }
    }
