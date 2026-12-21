package com.expenses.app.preview.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.you.YouSamples
import com.expenses.app.ui.screens.you.YouScreen
import com.expenses.app.ui.screens.you.YouUiState
import com.expenses.app.ui.shell.MainScaffold

/**
 * Quick add (design/spec/v1.0.0 B 30 to B 40), one entry per state the app draws, named after the design's number:
 * You > More with the Quick add row, "quickadd-b34-you-more-quick-add" and "quickadd-b39-you-more-tile-added"; the
 * sheet over it, "quickadd-b35-quick-add-sheet", "quickadd-b36-quick-add-tile-added",
 * "quickadd-b37-quick-add-android-12-or-older" and "quickadd-b38-quick-add-android-did-not-add-it". Each shows You
 * scrolled to its end, as drawn. B 30 to B 32 are Android's own screens and B 33 is Add expense with the keyboard up
 * (captured from the app itself, `build/keep/v1.0.0/build-shots/B/`); B 40 is the icons.
 */
val quickAddScreenPreviews: List<PreviewEntry> = listOf(
    youAtMore("quickadd-b34-you-more-quick-add", YouSamples.quickAddRow),
    youAtMore("quickadd-b35-quick-add-sheet", YouSamples.quickAddSheet),
    youAtMore("quickadd-b36-quick-add-tile-added", YouSamples.quickAddTileAdded),
    youAtMore("quickadd-b37-quick-add-android-12-or-older", YouSamples.quickAddSteps),
    youAtMore("quickadd-b38-quick-add-android-did-not-add-it", YouSamples.quickAddNotAdded),
    youAtMore("quickadd-b39-you-more-tile-added", YouSamples.quickAddRowTileAdded),
)

/** The You tab in [state], scrolled to its end (MORE), inside the main scaffold. */
private fun youAtMore(name: String, state: YouUiState) = PreviewEntry(name = name, fullScreen = true) { YouAtMore(state) }

@Composable
private fun YouAtMore(state: YouUiState) {
    val scroll = rememberScrollState()
    // Once the page is measured its end is known; scroll there before the capture.
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
        YouScreen(state = state, contentPadding = padding, scrollState = scroll)
    }
}
