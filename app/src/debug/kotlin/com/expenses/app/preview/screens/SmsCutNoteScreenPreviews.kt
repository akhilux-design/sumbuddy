package com.expenses.app.preview.screens

import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.home.SmsCutNoteSamples
import com.expenses.app.ui.shell.MainScaffold

/**
 * The note about the banks' SMS for small payments and What's new in 1.0.0 (design/spec/v1.0.0 D 70 to D 81, G 229),
 * one entry per state, named after the design's number. D 77, D 80 and G 229 are D 70, D 78 and D 76 captured with
 * Android's font size at its largest (`adb shell settings put system font_scale 2.0`); G 229 is then swiped up to the
 * sheet's end. The rest are states the design does not draw (build/keep/v1.0.0/not-drawn.md, "Build D" and "Build
 * S10"): the banner from 1 Jan on Home, the Family side in manual mode, the family month, and the tile steps over Home
 * (Android 12).
 */
val smsCutNoteScreenPreviews: List<PreviewEntry> = listOf(
    notePreview("note-d70-home-with-the-note", SmsCutNoteSamples.home),
    notePreview("note-d71-home-after-the-update", SmsCutNoteSamples.homeAfterUpdate),
    notePreview("note-d72-the-note-tile-added", SmsCutNoteSamples.sheetTileAdded),
    notePreview("note-d73-the-note-both-done", SmsCutNoteSamples.sheetBothDone),
    notePreview("note-d74-home-manual-mode-with-the-note", SmsCutNoteSamples.manual),
    notePreview("note-d75-the-note-from-1-jan", SmsCutNoteSamples.sheetSinceJanuary),
    notePreview("note-d76-what-s-new-in-1-0-0", SmsCutNoteSamples.whatsNewSheet),
    notePreview("note-d77-home-with-the-note-largest-text", SmsCutNoteSamples.home),
    notePreview("note-d78-the-note", SmsCutNoteSamples.sheet),
    notePreview("note-d79-the-note-manual-mode", SmsCutNoteSamples.manualSheet),
    notePreview("note-d80-the-note-largest-text", SmsCutNoteSamples.sheet),
    notePreview("note-d81-home-family-side-the-note", SmsCutNoteSamples.family),
    notePreview(
        "note-g229-what-s-new-in-1-0-0-largest-text-scrolled-to-its-end",
        SmsCutNoteSamples.whatsNewSheet,
    ),
    notePreview("note-home-since-january", SmsCutNoteSamples.homeSinceJanuary),
    notePreview("note-family-side-manual-mode", SmsCutNoteSamples.familyManual),
    notePreview("note-family-month", SmsCutNoteSamples.familyMonth),
    notePreview("note-tile-steps-android-12", SmsCutNoteSamples.tileSteps),
)

/** A full-screen preview of Home in [state] inside the main scaffold with the Home tab active. */
private fun notePreview(name: String, state: HomeUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
        HomeScreen(state = state, contentPadding = padding)
    }
}
