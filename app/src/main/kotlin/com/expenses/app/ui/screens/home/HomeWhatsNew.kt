package com.expenses.app.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.Banner
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.theme.Space

// Home's What's new (suggestion 5; v0.3.3 81, 82; flow lane 09, "Suggestion 5: what's new").

/**
 * "Updated to 0.3.3" / "See what's new" with a Secondary Medium "See" above the spent card (v0.3.3 81): the Banner with
 * the 3D sparkle on `color/accent/yellow-soft`. Screen readers read it out when it appears.
 *
 * @param whatsNew the notes the bar announces; its version is the one the phone now has.
 * @param onSee called by See: open the sheet.
 */
@Composable
internal fun WhatsNewBanner(whatsNew: WhatsNew, onSee: () -> Unit) {
    Banner(
        title = stringResource(R.string.whats_new_bar_title, whatsNew.versionName),
        subtitle = stringResource(R.string.whats_new_bar_body),
        icon = AppIcon.Sparkle,
    ) {
        AppButton(
            label = stringResource(R.string.whats_new_bar_see),
            onClick = onSee,
            style = ButtonStyle.Secondary,
            size = ButtonSize.Medium,
        )
    }
}

/**
 * The sheet "What's new in 0.3.3" over Home (v0.3.3 82): one Info Row per note, 16 apart, then a Primary Large "Got it"
 * across the sheet, 40 above its bottom edge as drawn. When the notes are taller than the room (1.0.0's seven, or a large
 * font size; design/spec/README.md D 76, G 229), the title and the notes scroll and "Got it" stays pinned. Got it, a tap on
 * the scrim and a swipe down call [onClose]; the caller handles Back. The notes ship inside the app, so the sheet has
 * no loading or error state.
 *
 * @param whatsNew the notes.
 * @param onClose called when the person closes the sheet.
 * @param overlay the [com.expenses.app.ui.motion.AnimatedOverlay] scope the sheet is shown in.
 */
@Composable
internal fun WhatsNewSheet(whatsNew: WhatsNew, onClose: () -> Unit, overlay: OverlayScope) {
    BottomSheet(
        title = stringResource(R.string.whats_new_sheet_title, whatsNew.versionName),
        onDismiss = onClose,
        overlay = overlay,
        bottomPadding = Space.s40,
        footer = {
            AppButton(
                label = stringResource(R.string.whats_new_got_it),
                onClick = overlay.guard(onClose),
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Primary,
                size = ButtonSize.Large,
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            whatsNew.notes.forEach { note ->
                InfoRow(title = stringResource(note.title), subtitle = stringResource(note.body), icon = note.icon)
            }
        }
    }
}
