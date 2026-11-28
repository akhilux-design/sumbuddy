package com.expenses.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expenses.app.data.settings.ThemeChoice
import kotlinx.coroutines.flow.Flow

/**
 * [AppTheme] in the theme the person chose (v0.3.3, Theme switch): the phone's dark mode setting until the first tap on
 * You's round theme button, then Light or Dark, and the phone's again when "Match the phone" is turned on. A change of [stored] recomposes [content] in the new token set in place:
 * nothing is recreated, so an open sheet, a form being filled in or a Review run stay as they are.
 *
 * @param stored the choice as the settings store it; emits again when it changes.
 * @param kept the choice to show until [stored] gives its first value (the copy kept for the first frame).
 * @param onStored called with every value read from [stored], to keep a copy for the next start.
 * @param onLook called with whether the Dark theme is on, to set the system bars and the window colour: at first, in
 * the same frame as the content whenever the theme changes, and again after every configuration change. The last is
 * needed because androidx's edge to edge setup puts the bars back to the look the activity started with whenever the
 * configuration changes (it does so from a view of its own, before the next frame), and on Android 12 and later the
 * app's own night mode changes the configuration right after a switch.
 * @param content the app.
 */
@Composable
fun ChosenTheme(
    stored: Flow<ThemeChoice>,
    kept: ThemeChoice,
    onStored: (ThemeChoice) -> Unit,
    onLook: (dark: Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val choice by stored.collectAsStateWithLifecycle<ThemeChoice?>(initialValue = null)
    val keep by rememberUpdatedState(onStored)
    val look by rememberUpdatedState(onLook)
    // Only a value read from the settings is kept, so a stale copy never overwrites the stored choice.
    LaunchedEffect(choice) { choice?.let(keep) }
    val dark = (choice ?: kept).isDark(phoneDark = isSystemInDarkTheme())
    DisposableEffect(dark, LocalConfiguration.current) {
        look(dark)
        onDispose {}
    }
    AppTheme(dark = dark, content = content)
}
