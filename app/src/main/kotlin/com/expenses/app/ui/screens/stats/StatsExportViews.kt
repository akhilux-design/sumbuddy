package com.expenses.app.ui.screens.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.Banner
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

// Export as CSV on Statistics (suggestion 8; v0.3.3 87 to 90; flow lane 08, "Suggestion 8: export as CSV").

/**
 * The end of every view (v0.3.3 87): a Secondary Large "Export as CSV" across the width, and 8 under it the caption "42
 * expenses from 1 to 27 Nov 2026, as a file to save or share." in Body/M, `color/text/secondary`.
 */
@Composable
internal fun ExportBlock(state: StatsUiState, content: StatsContent, onEvent: (StatsEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        AppButton(
            label = stringResource(R.string.stats_export_button),
            onClick = { onEvent(StatsEvent.OpenExport) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Secondary,
            size = ButtonSize.Large,
        )
        AppText(
            text = pluralStringResource(
                R.plurals.stats_export_caption,
                content.count,
                content.count,
                datesText(state.range.from, state.countedTo),
            ),
            style = AppTheme.type.bodyM,
            color = AppTheme.colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The bar above "Export as CSV" (v0.3.3 89, 90), the Banner on `color/accent/yellow-soft`: "Saved to Downloads" with the
 * file's name and Open (left out when no app on the phone opens CSV files), or "Could not save" with why and Try again.
 * Screen readers read it out when it appears.
 */
@Composable
internal fun ExportMessageBar(message: StatsExportMessage, onEvent: (StatsEvent) -> Unit, modifier: Modifier = Modifier) {
    when (message) {
        is StatsExportMessage.Saved -> Banner(
            title = stringResource(if (message.inDownloads) R.string.stats_export_saved_title else R.string.stats_export_saved_elsewhere_title),
            subtitle = message.fileName,
            icon = AppIcon.CheckCircle,
            modifier = modifier,
            action = if (message.canOpen) {
                {
                    AppButton(
                        label = stringResource(R.string.stats_export_open),
                        onClick = { onEvent(StatsEvent.OpenSaved) },
                        style = ButtonStyle.Secondary,
                        size = ButtonSize.Medium,
                    )
                }
            } else {
                null
            },
        )
        is StatsExportMessage.Failed -> Banner(
            title = stringResource(
                when (message.action) {
                    StatsExportAction.SAVE -> R.string.stats_export_failed_save_title
                    StatsExportAction.SHARE -> R.string.stats_export_failed_share_title
                },
            ),
            subtitle = stringResource(if (message.storageFull) R.string.stats_export_failed_full else R.string.stats_export_failed_other),
            icon = AppIcon.Alert,
            modifier = modifier,
        ) {
            AppButton(
                label = stringResource(R.string.stats_export_try_again),
                onClick = { onEvent(StatsEvent.RetryExport) },
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        }
    }
}

/**
 * "Export as CSV" (v0.3.3 88), 40 above the sheet's bottom edge: three Info Rows 16 apart (the dates, whose expenses,
 * "42 expenses" / "One row each"), what each row holds, then a Primary Large "Share" and a Secondary Large "Save to
 * Downloads" across the sheet. A tap on the scrim, a swipe down or Back closes it.
 */
@Composable
internal fun ExportSheet(state: StatsUiState, onEvent: (StatsEvent) -> Unit, overlay: OverlayScope) {
    val count = state.content?.count ?: 0
    BottomSheet(
        title = stringResource(R.string.stats_export_sheet_title),
        onDismiss = { onEvent(StatsEvent.CloseSheet) },
        overlay = overlay,
        bottomPadding = Space.s40,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            InfoRow(
                title = datesText(state.range.from, state.countedTo),
                subtitle = stringResource(R.string.stats_export_dates),
                icon = AppIcon.Calendar,
            )
            InfoRow(
                title = scopeLabel(state),
                subtitle = stringResource(R.string.stats_export_whose),
                icon = if (state.scope == StatsScope.Me) AppIcon.User else AppIcon.Users,
            )
            InfoRow(
                title = pluralStringResource(R.plurals.stats_expense_count, count, count),
                subtitle = stringResource(R.string.stats_export_rows),
                icon = AppIcon.File,
            )
        }
        AppText(
            text = stringResource(
                when (state.scope) {
                    StatsScope.Me -> R.string.stats_export_what_me
                    StatsScope.Family -> R.string.stats_export_what_family
                    is StatsScope.Group -> R.string.stats_export_what_group
                },
            ),
            style = AppTheme.type.bodyM,
            color = AppTheme.colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
        AppButton(
            label = stringResource(R.string.stats_export_share),
            onClick = overlay.guard { onEvent(StatsEvent.ShareExport) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Primary,
            size = ButtonSize.Large,
        )
        AppButton(
            label = stringResource(R.string.stats_export_save),
            onClick = overlay.guard { onEvent(StatsEvent.SaveExport) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Secondary,
            size = ButtonSize.Large,
        )
    }
}
