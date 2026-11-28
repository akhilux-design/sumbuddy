package com.expenses.app.preview.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.expenses.app.groups.auth.devPictureBitmap
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.LocalSelfPhoto
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.split.SplitSamples
import com.expenses.app.ui.screens.split.SplitScreen
import com.expenses.app.ui.screens.you.YouAccountScreen
import com.expenses.app.ui.screens.you.YouSamples
import com.expenses.app.ui.screens.you.YouScreen
import com.expenses.app.ui.shell.MainScaffold

/**
 * The Google profile picture (design/spec/screens), with the debug build's made-up portrait standing in for the
 * picture, as the design's Avatar Type=Photo does: "picture-you" (04-you/23-you-picture), "picture-home"
 * (02-everyday/148-home-picture), "picture-account" (04-you/32-account-picture) and "picture-home-family-month"
 * (06-family/31-home-family-month-picture). 04-you/00-you is "screen-you": no picture, the initial. Not drawn:
 * "picture-split", the person's own rows in Split with the picture.
 */
val profilePictureScreenPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "picture-you", fullScreen = true) {
        WithPicture {
            MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
                YouScreen(state = YouSamples.default, contentPadding = padding)
            }
        }
    },
    PreviewEntry(name = "picture-home", fullScreen = true) {
        WithPicture {
            MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                HomeScreen(state = HomeSamples.detectedWithRing, contentPadding = padding)
            }
        }
    },
    PreviewEntry(name = "picture-account", fullScreen = true) {
        WithPicture { YouAccountScreen(state = YouSamples.account, onEvent = {}) }
    },
    PreviewEntry(name = "picture-home-family-month", fullScreen = true) {
        WithPicture {
            MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                HomeScreen(state = HomeSamples.familyMonthRing, contentPadding = padding)
            }
        }
    },
    PreviewEntry(name = "picture-split", fullScreen = true) {
        WithPicture { SplitScreen(state = SplitSamples.equally, onEvent = {}) }
    },
)

/** [content] with the made-up portrait as the person's own picture. */
@Composable
private fun WithPicture(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val photo: ImageBitmap = remember(context) { devPictureBitmap(context).asImageBitmap() }
    CompositionLocalProvider(LocalSelfPhoto provides photo, content = content)
}
