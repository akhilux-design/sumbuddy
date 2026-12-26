package com.expenses.app.ui.screens.you

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * The Quick add sheet over You (design/spec/README.md B 35 to B 38; spec b7), opened by MORE's Quick add row: what Quick
 * add is, the two ways in (the Quick Settings tile and the app icon's shortcut), then what fits the [page]:
 * - [QuickAddPage.Offer] (B 35): Primary Large "Add tile to Quick Settings", which asks Android with its own dialog
 *   (B 32), and Ghost "Close".
 * - [QuickAddPage.Added] (B 36): the first row reads "Tile added" with the tick; Primary Large "Done" only.
 * - [QuickAddPage.Steps] (B 37, Android 12 and older): TO ADD THE TILE and three steps; Primary Large "Done".
 * - [QuickAddPage.NotAdded] (B 38): "Android did not add the tile. You can add it yourself:", the steps, Primary
 *   "Try again" (asks once more) and Ghost "Close".
 * The rows only inform. Close, Done, a tap on the scrim and a drag down send [YouEvent.CloseQuickAdd]; the caller
 * handles Back. The app's and the action's names come from `app_name` and `quickadd_action_label`.
 *
 * @param page what the sheet shows.
 * @param onEvent gets [YouEvent.AddQuickTile] or [YouEvent.CloseQuickAdd].
 * @param overlay the [com.expenses.app.ui.motion.AnimatedOverlay] scope the sheet is shown in.
 */
@Composable
internal fun QuickAddSheet(page: QuickAddPage, onEvent: (YouEvent) -> Unit, overlay: OverlayScope) {
    val appName = stringResource(R.string.app_name)
    val action = stringResource(R.string.quickadd_action_label)
    val close = overlay.guard { onEvent(YouEvent.CloseQuickAdd) }
    BottomSheet(title = stringResource(R.string.quickadd_title), onDismiss = close, overlay = overlay) {
        AppText(
            text = stringResource(R.string.quickadd_sheet_body, appName),
            style = AppTheme.type.bodyM,
            color = AppTheme.colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            val added = page == QuickAddPage.Added
            InfoRow(
                title = stringResource(if (added) R.string.quickadd_tile_added_title else R.string.quickadd_tile_title),
                subtitle = stringResource(R.string.quickadd_tile_body, action),
                icon = if (added) AppIcon.CheckCircle else AppIcon.Plus,
            )
            InfoRow(
                title = stringResource(R.string.quickadd_icon_title),
                subtitle = stringResource(R.string.quickadd_icon_body, appName, action),
                icon = AppIcon.Pointer,
            )
        }
        if (page == QuickAddPage.Steps || page == QuickAddPage.NotAdded) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                if (page == QuickAddPage.NotAdded) {
                    AppText(
                        text = stringResource(R.string.quickadd_not_added),
                        style = AppTheme.type.bodyM,
                        color = AppTheme.colors.textPrimary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SectionLabel(text = stringResource(R.string.quickadd_steps_label))
                InfoRow(
                    title = stringResource(R.string.quickadd_step_open_title),
                    subtitle = stringResource(R.string.quickadd_step_open_body),
                    icon = AppIcon.Pointer,
                )
                InfoRow(
                    title = stringResource(R.string.quickadd_step_edit_title),
                    subtitle = stringResource(R.string.quickadd_step_edit_body),
                    icon = AppIcon.Edit,
                )
                InfoRow(
                    title = stringResource(R.string.quickadd_step_drag_title, action),
                    subtitle = stringResource(R.string.quickadd_step_drag_body),
                    icon = AppIcon.Plus,
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            when (page) {
                QuickAddPage.Offer, QuickAddPage.NotAdded -> {
                    AppButton(
                        label = stringResource(
                            if (page == QuickAddPage.Offer) R.string.quickadd_add_tile else R.string.quickadd_try_again,
                        ),
                        onClick = overlay.guard { onEvent(YouEvent.AddQuickTile) },
                        modifier = Modifier.fillMaxWidth(),
                        style = ButtonStyle.Primary,
                        size = ButtonSize.Large,
                    )
                    AppButton(
                        label = stringResource(R.string.quickadd_close),
                        onClick = close,
                        modifier = Modifier.fillMaxWidth(),
                        style = ButtonStyle.Ghost,
                        size = ButtonSize.Medium,
                    )
                }
                // The sheet's one closing action is Primary, as the note's Got it (D 78): a face the colour of the
                // sheet reads as disabled.
                QuickAddPage.Added, QuickAddPage.Steps -> AppButton(
                    label = stringResource(R.string.quickadd_done),
                    onClick = close,
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.Primary,
                    size = ButtonSize.Large,
                )
            }
        }
    }
}
