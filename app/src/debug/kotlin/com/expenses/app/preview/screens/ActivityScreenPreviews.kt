package com.expenses.app.preview.screens

import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.activity.ActivitySamples
import com.expenses.app.ui.screens.activity.ActivityScreen
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.month.MonthSamples
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.shell.MainScaffold

/**
 * The Activity tab in each design state, inside the main frame with the bottom navigation:
 * "screen-activity" is design/spec/screens/02-everyday/16-activity and "screen-activity-empty" is 17-activity-empty.
 * "groups-home-activity-splits" is the Splits filter and "groups-home-activity-money-in" money in that names nobody.
 * Month view, opened from Activity, is "screen-month" (v0.3.3 00-month-view), "screen-month-earlier" (01),
 * "screen-month-first" (02) and "screen-month-empty" (04).
 */
val activityScreenPreviews: List<PreviewEntry> = listOf(
    activityPreview(name = "screen-activity", state = ActivitySamples.default),
    activityPreview(name = "screen-activity-empty", state = ActivitySamples.empty),
    activityPreview(name = "groups-home-activity-splits", state = ActivitySamples.splits),
    activityPreview(name = "groups-home-activity-money-in", state = ActivitySamples.moneyIn),
    PreviewEntry(name = "screen-month", fullScreen = true) { MonthScreen(state = MonthSamples.default) },
    // v0.3.3 01 and 02: an earlier month (both buttons filled) and the first month with data (Previous a flat ring).
    PreviewEntry(name = "screen-month-earlier", fullScreen = true) { MonthScreen(state = MonthSamples.earlier) },
    PreviewEntry(name = "screen-month-first", fullScreen = true) { MonthScreen(state = MonthSamples.first) },
    PreviewEntry(name = "screen-month-empty", fullScreen = true) { MonthScreen(state = MonthSamples.empty) },
    // v0.3.3 31: Medical, and Card bill under "Not counted in spending".
    PreviewEntry(name = "screen-month-card-bill", fullScreen = true) { MonthScreen(state = MonthSamples.cardBill) },
)

private fun activityPreview(name: String, state: ActivityUiState): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) {
        MainScaffold(active = MainTab.Activity, onSelect = {}) { padding ->
            ActivityScreen(state = state, contentPadding = padding)
        }
    }
