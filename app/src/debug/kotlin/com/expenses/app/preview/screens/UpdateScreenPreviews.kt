package com.expenses.app.preview.screens

import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.update.UpdateSamples
import com.expenses.app.ui.screens.update.UpdateScreen
import com.expenses.app.ui.screens.you.YouSamples
import com.expenses.app.ui.screens.you.YouScreen
import com.expenses.app.ui.shell.MainScaffold

/**
 * App update, v0.3.3 group 09: "update" (60), "update-downloading" (61), "update-ready" (62), "update-allow" (63),
 * "update-could-not-download" (64), "update-did-not-match" (65), "update-offline" (66), "update-up-to-date" (67) and
 * "update-checking-off" (68); You with the banner "you-update-available" (57; scrolled to its end it is 58) and
 * "you-up-to-date" scrolled to its end (59). Not drawn: "update-not-checked-yet", "update-checking", "update-check-offline",
 * "update-could-not-install" and "you-not-checking". The notifications (54 to 56) are Android's, seen on the emulator.
 */
val updateScreenPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "update", fullScreen = true) { UpdateScreen(state = UpdateSamples.available, onEvent = {}) },
    PreviewEntry(name = "update-downloading", fullScreen = true) { UpdateScreen(state = UpdateSamples.downloading, onEvent = {}) },
    PreviewEntry(name = "update-ready", fullScreen = true) { UpdateScreen(state = UpdateSamples.ready, onEvent = {}) },
    PreviewEntry(name = "update-allow", fullScreen = true) { UpdateScreen(state = UpdateSamples.allowInstalls, onEvent = {}) },
    PreviewEntry(name = "update-could-not-download", fullScreen = true) {
        UpdateScreen(state = UpdateSamples.couldNotDownload, onEvent = {})
    },
    PreviewEntry(name = "update-did-not-match", fullScreen = true) { UpdateScreen(state = UpdateSamples.didNotMatch, onEvent = {}) },
    PreviewEntry(name = "update-offline", fullScreen = true) { UpdateScreen(state = UpdateSamples.offline, onEvent = {}) },
    PreviewEntry(name = "update-up-to-date", fullScreen = true) { UpdateScreen(state = UpdateSamples.upToDate, onEvent = {}) },
    PreviewEntry(name = "update-checking-off", fullScreen = true) { UpdateScreen(state = UpdateSamples.checkingOff, onEvent = {}) },
    PreviewEntry(name = "update-not-checked-yet", fullScreen = true) {
        UpdateScreen(state = UpdateSamples.notCheckedYet, onEvent = {})
    },
    PreviewEntry(name = "update-checking", fullScreen = true) { UpdateScreen(state = UpdateSamples.checking, onEvent = {}) },
    PreviewEntry(name = "update-check-offline", fullScreen = true) { UpdateScreen(state = UpdateSamples.checkOffline, onEvent = {}) },
    PreviewEntry(name = "update-could-not-install", fullScreen = true) {
        UpdateScreen(state = UpdateSamples.couldNotInstall, onEvent = {})
    },
    PreviewEntry(name = "you-update-available", fullScreen = true) {
        MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
            YouScreen(state = YouSamples.updateAvailable, contentPadding = padding)
        }
    },
    PreviewEntry(name = "you-up-to-date", fullScreen = true) {
        MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
            YouScreen(state = YouSamples.upToDate, contentPadding = padding)
        }
    },
    PreviewEntry(name = "you-not-checking", fullScreen = true) {
        MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
            YouScreen(state = YouSamples.notChecking, contentPadding = padding)
        }
    },
)
