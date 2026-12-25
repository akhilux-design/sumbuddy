package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.ChoiceDialog
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.ArtIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import kotlin.math.roundToInt

/** The tallest the sheet grows, as a part of the screen's height (G 185): past it the rows scroll and the title stays. */
private const val SheetMaxFraction = 0.8f

/** Space the sheet keeps around its body: 12 above the handle, the 4 high handle and 16 under it (BottomSheet). */
private val SheetTopParts = 12.dp + 4.dp + Space.s16

/** The sheet's own space under its body (BottomSheet's bottom padding), or more above the navigation bar. */
private val SheetBottomPadding = Space.s32

/** The rows keep at least this much room, so a short screen at the largest text still shows one and a half. */
private val RowsMinHeight = 96.dp

/** The tick at the end of the open currency's row. */
private val TickSize = 24.dp

/** The 3D plus of "Add a currency". */
private val AddIconSize = 40.dp

/** A row of the sheet: 64 high. */
private val RowHeight = 64.dp

/**
 * The Currency sheet (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b5, b6; design/spec/v1.0.0 G 182 to G 187), styled like
 * the Theme sheet: the title "Currency", the added currencies (rupees first) each with its Currency Tile, its name and
 * this month's total, the open one ticked, the others but rupees with Remove; "Add a currency"; the caption under them.
 * Each currency's row is a radio button read "US dollar, $412.50 in November, selected"; its amounts are read in its
 * own currency. Remove is its own button, read "Remove US dollar". Above 80% of the screen the rows scroll and the
 * title stays (G 185). A removed currency's row becomes an in-place line with Undo (G 186); "Delete US dollars?" (G 187)
 * shows over the sheet.
 *
 * A tap on a row that is not the open one plays `haptic/selection` (b5).
 *
 * @param state what the sheet shows.
 * @param onEvent gets every [CurrencySheetEvent].
 * @param overlay the [AnimatedOverlay] scope the sheet is shown in, or null for a sheet that only arrives.
 */
@Composable
fun CurrencySheet(state: CurrencySheetUiState, onEvent: (CurrencySheetEvent) -> Unit, overlay: OverlayScope?) {
    val title = stringResource(R.string.currency_sheet_title)
    val caption = if (state.open == Expense.INR) {
        stringResource(R.string.currency_sheet_caption)
    } else {
        stringResource(R.string.currency_sheet_caption_open, CurrencyInfo.of(state.open).nameSingular)
    }
    BottomSheet(
        title = title,
        onDismiss = { onEvent(CurrencySheetEvent.Close) },
        overlay = overlay,
        // The title is drawn by the body below, so it stays while the rows scroll.
        header = {},
    ) {
        SheetBody(title = title, caption = caption) {
            state.items.forEach { item -> SheetItem(item, state, onEvent, overlay) }
            AddCurrencyRow(onClick = guarded(overlay) { onEvent(CurrencySheetEvent.AddCurrency) })
        }
    }
    AnimatedOverlay(state.deleting) { ask -> DeleteCurrencyDialog(ask, onEvent, this) }
}

/** One currency's row, or the line it became. */
@Composable
private fun SheetItem(
    item: CurrencySheetItem,
    state: CurrencySheetUiState,
    onEvent: (CurrencySheetEvent) -> Unit,
    overlay: OverlayScope?,
) {
    val info = CurrencyInfo.of(item.code)
    when (item) {
        is CurrencySheetItem.Currency -> {
            val haptics = LocalAppHaptics.current
            val resources = LocalResources.current
            CurrencyRow(
                code = item.code,
                title = info.title,
                subtitle = sheetRowTotal(resources, item.code, item.monthTotalMinor, state.month, item.hasIncome),
                look = CurrencyRowLook.Sheet,
                interaction = Modifier.selectable(
                    selected = item.selected,
                    role = Role.RadioButton,
                    onClick = guarded(overlay) {
                        if (!item.selected) haptics.selection()
                        onEvent(CurrencySheetEvent.Choose(item.code))
                    },
                ),
                trailingMayGoUnder = !item.selected,
            ) {
                when {
                    item.selected -> LineIcon(icon = AppIcon.Check, size = TickSize, tint = AppTheme.colors.textPrimary)
                    item.removable -> {
                        val spoken = stringResource(R.string.currency_sheet_remove_spoken, info.nameSingular)
                        AppButton(
                            label = stringResource(R.string.currency_sheet_remove),
                            onClick = guarded(overlay) { onEvent(CurrencySheetEvent.Remove(item.code)) },
                            modifier = Modifier.semantics { contentDescription = spoken },
                            style = ButtonStyle.Ghost,
                            size = ButtonSize.Medium,
                        )
                    }
                }
            }
        }
        is CurrencySheetItem.Removed -> CurrencyLine(
            text = stringResource(R.string.currency_sheet_removed, info.title),
            undoLabel = stringResource(R.string.currency_sheet_undo),
            onUndo = guarded(overlay) { onEvent(CurrencySheetEvent.Undo(item.code)) },
        )
        is CurrencySheetItem.Deleted -> CurrencyLine(
            text = stringResource(R.string.currency_sheet_deleted, info.namePlural.replaceFirstChar { it.uppercase() }),
            undoLabel = null,
            onUndo = {},
        )
    }
}

/** "Add a currency" with the 3D plus (G 182): opens Add a currency. */
@Composable
private fun AddCurrencyRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .clip(RoundedCornerShape(Radius.lg))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s12, vertical = Space.s4),
        horizontalArrangement = Arrangement.spacedBy(Space.s16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtIcon(icon = AppIcon.Plus, size = AddIconSize)
        AppText(
            text = stringResource(R.string.currency_sheet_add),
            style = AppTheme.type.bodyL,
            color = AppTheme.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * The sheet's title (Heading/L), its rows (4 apart) and its caption (Body/M, `color/text/secondary`), 16 apart. The
 * rows take what is left of 80% of the screen once the title, the caption and the sheet's own space are in, and scroll
 * past it; the title and the caption stay.
 */
@Composable
private fun SheetBody(title: String, caption: String, rows: @Composable () -> Unit) {
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val navigationBar = WindowInsets.navigationBars
    val rowsScroll = rememberScrollState()
    Layout(
        contents = listOf(
            {
                AppText(
                    text = title,
                    style = AppTheme.type.headingL,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
            },
            {
                Column(
                    modifier = Modifier.verticalScroll(rowsScroll).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(Space.s4),
                ) { rows() }
            },
            {
                AppText(text = caption, style = AppTheme.type.bodyM, color = AppTheme.colors.textSecondary)
            },
        ),
    ) { (titlePart, rowsPart, captionPart), constraints ->
        val width = constraints.maxWidth
        val across = Constraints(minWidth = width, maxWidth = width)
        val gap = Space.s16.roundToPx()
        val titlePlaced = titlePart.first().measure(across)
        val captionPlaced = captionPart.first().measure(across)
        val bottom = maxOf(SheetBottomPadding.roundToPx(), navigationBar.getBottom(this) + Space.s8.roundToPx())
        val room = (windowHeight * SheetMaxFraction).roundToInt() - SheetTopParts.roundToPx() - bottom -
            titlePlaced.height - captionPlaced.height - 2 * gap
        val rowsPlaced = rowsPart.first().measure(across.copy(maxHeight = maxOf(room, RowsMinHeight.roundToPx())))
        val height = titlePlaced.height + gap + rowsPlaced.height + gap + captionPlaced.height
        layout(width, height) {
            titlePlaced.placeRelative(0, 0)
            rowsPlaced.placeRelative(0, titlePlaced.height + gap)
            captionPlaced.placeRelative(0, titlePlaced.height + gap + rowsPlaced.height + gap)
        }
    }
}

/**
 * "Delete US dollars?" (G 187): the app's confirm dialog with the 3D trash (DG2), the body from the counts, "Delete US
 * dollars" and "Cancel".
 */
@Composable
private fun DeleteCurrencyDialog(ask: CurrencyDeleteAsk, onEvent: (CurrencySheetEvent) -> Unit, overlay: OverlayScope) {
    val plural = CurrencyInfo.of(ask.code).namePlural
    ChoiceDialog(
        icon = AppIcon.Trash,
        title = stringResource(R.string.currency_delete_title, plural),
        body = deleteBody(LocalResources.current, ask),
        confirmLabel = stringResource(R.string.currency_delete_confirm, plural),
        dismissLabel = stringResource(R.string.currency_cancel),
        // The counts this dialog says go with it: a change since then asks again (W8 review, BW8-4).
        onConfirm = { onEvent(CurrencySheetEvent.ConfirmDelete(ask)) },
        onDismiss = { onEvent(CurrencySheetEvent.CancelDelete) },
        overlay = overlay,
    )
}

/** [action], except while [overlay] is leaving. */
private fun guarded(overlay: OverlayScope?, action: () -> Unit): () -> Unit = overlay?.guard(action) ?: action
