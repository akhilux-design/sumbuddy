package com.expenses.app.preview.screens

import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.shell.MainScaffold

/**
 * Previews of the Home tab, one per design state in `design/spec/screens/02-everyday/`:
 * "screen-home" (00-home), "screen-home-start-fresh" (01), "screen-home-manual" (02) and
 * "screen-home-offline" (03) and "screen-home-several-waiting" (33), and "groups-home-home-no-splits" (00 for
 * someone who splits with nobody: no split tiles and no "Last time you split" line). Each shows the screen inside the
 * main scaffold with Home active.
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
    // v0.3.3 91: the month ring on the spent card.
    homePreview(name = "screen-home-month-ring", state = HomeSamples.monthRing),
    // v0.3.3 36 with the initial (38): "screen-home" with the month ring, as 0.3.3 shows it. Store screenshot 1.png.
    homePreview(name = "screen-home-month-ring-payment-detected", state = HomeSamples.detectedWithRing),
    // v0.3.3 92: nothing spent yet, so no ring (the start fresh state).
    homePreview(name = "screen-home-month-ring-nothing-yet", state = HomeSamples.startFresh),
    // v0.3.3 93: the family's month ring on the Family side.
    homePreview(name = "screen-home-family-month-ring", state = HomeSamples.familyMonthRing),
    // Not drawn: the same in September, the longest label, still on one line beside the ring.
    homePreview(name = "screen-home-family-month-ring-long-label", state = HomeSamples.familyMonthRingLongLabel),
)

/** A full-screen preview of [state] inside the main scaffold with the Home tab active. */
private fun homePreview(name: String, state: HomeUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
        HomeScreen(state = state, contentPadding = padding)
    }
}
