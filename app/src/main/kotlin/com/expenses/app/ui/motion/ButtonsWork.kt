package com.expenses.app.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * How long a page, or a card in a stack, is there before the buttons that took the place of others work: longer than a
 * double tap, whose second tap was meant for what was there before, and too short to notice for someone who goes through
 * quickly.
 */
private const val ButtonsAfterMillis = 500L

/**
 * Whether the buttons of [page] work: at once, or, when they took the place of other buttons ([inPlace]), after
 * [ButtonsAfterMillis]. A new [page] starts the wait again.
 */
@Composable
fun buttonsWork(page: Any, inPlace: Boolean = true): Boolean {
    var work by remember(page) { mutableStateOf(!inPlace) }
    LaunchedEffect(page) {
        delay(ButtonsAfterMillis)
        work = true
    }
    return work
}
