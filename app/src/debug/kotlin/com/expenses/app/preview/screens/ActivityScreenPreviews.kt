package com.expenses.app.preview.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.activity.ActivitySamples
import com.expenses.app.ui.screens.activity.ActivityScreen
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.month.MonthEvent
import com.expenses.app.ui.screens.month.MonthSamples
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.screens.month.MonthsBeside
import com.expenses.app.ui.shell.MainScaffold

/**
 * The Activity tab in each design state, inside the main frame with the bottom navigation:
 * "screen-activity" is design/spec/screens/02-everyday/16-activity and "screen-activity-empty" is 17-activity-empty.
 * "groups-home-activity-splits" is the Splits filter and "groups-home-activity-money-in" money in that names nobody.
 * Search (v0.3.3 suggestion 2): "screen-activity-search-button" is 73 (the same as "screen-activity", which now has
 * the search button), "screen-activity-search" 72, "screen-activity-search-nothing-found" 74,
 * "screen-activity-search-by-amount" 75 and "screen-activity-search-blank" the open field with nothing typed (not drawn).
 * Month view, opened from Activity, is "screen-month" (02-everyday/18-month-view) and, by their v0.3.3 numbers,
 * "screen-month-earlier" (01), "screen-month-first" (02) and "screen-month-empty" (04). "screen-month-swiping" is 83 before the
 * finger moves: November with October read beside it, to drag on the emulator (`adb shell input motionevent`).
 */
val activityScreenPreviews: List<PreviewEntry> = listOf(
    activityPreview(name = "screen-activity", state = ActivitySamples.default),
    activityPreview(name = "screen-activity-empty", state = ActivitySamples.empty),
    activityPreview(name = "groups-home-activity-splits", state = ActivitySamples.splits),
    activityPreview(name = "groups-home-activity-money-in", state = ActivitySamples.moneyIn),
    activityPreview(name = "screen-activity-search-button", state = ActivitySamples.default),
    activityPreview(name = "screen-activity-search", state = ActivitySamples.search),
    activityPreview(name = "screen-activity-search-nothing-found", state = ActivitySamples.searchNothingFound),
    activityPreview(name = "screen-activity-search-by-amount", state = ActivitySamples.searchByAmount),
    activityPreview(name = "screen-activity-search-blank", state = ActivitySamples.searchBlank),
    // 02-everyday/18: the same ₹85,000 of income as on Home. The website's Month and store screenshot 5.png.
    PreviewEntry(name = "screen-month", fullScreen = true) {
        MonthScreen(state = MonthSamples.default.copy(income = MonthSamples.novemberSalary))
    },
    // v0.3.3 01 and 02: an earlier month (both buttons filled) and the first month with data (Previous a flat ring).
    PreviewEntry(name = "screen-month-earlier", fullScreen = true) { MonthScreen(state = MonthSamples.earlier) },
    PreviewEntry(name = "screen-month-first", fullScreen = true) { MonthScreen(state = MonthSamples.first) },
    PreviewEntry(name = "screen-month-empty", fullScreen = true) { MonthScreen(state = MonthSamples.empty) },
    // v0.3.3 31: Medical, and Card bill under "Not counted in spending".
    PreviewEntry(name = "screen-month-card-bill", fullScreen = true) { MonthScreen(state = MonthSamples.cardBill) },
    // v0.3.3 83: swipe the page to the right and October comes in.
    PreviewEntry(name = "screen-month-swiping", fullScreen = true) {
        var shown by remember { mutableStateOf(MonthSamples.default) }
        MonthScreen(
            state = shown,
            beside = if (shown == MonthSamples.default) MonthsBeside(before = MonthSamples.earlier) else MonthsBeside(after = MonthSamples.default),
            onEvent = { event ->
                when (event) {
                    MonthEvent.PreviousMonth -> shown = MonthSamples.earlier
                    MonthEvent.NextMonth -> shown = MonthSamples.default
                    else -> Unit
                }
            },
        )
    },
)

private fun activityPreview(name: String, state: ActivityUiState): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) {
        MainScaffold(active = MainTab.Activity, onSelect = {}) { padding ->
            ActivityScreen(state = state, contentPadding = padding)
        }
    }
