@file:OptIn(ExperimentalLayoutApi::class)

package com.expenses.app.ui.screens.income

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppChip
import com.expenses.app.ui.components.AppSwitch
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.ReadAmountsIn
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.motion.shakeOn
import com.expenses.app.ui.screens.payment.dayText
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Space

/** The line icon before a line of the sheet (alert, help): 20, at the first line of its text. */
private val LineIconSize = Space.s20

/**
 * The Count as income sheet (1.0.0 part I, build/keep/v1.0.0/spec-I.md b4; design/spec/v1.0.0 I 284 to I 287, I 295):
 * "Count as income", then "+₹12,000 from Lumen Design Studio LLP · Today" (Body/M, `color/text/secondary`), CATEGORY
 * with the five income chips, the Setting Row "Every time from <payer>" / "Later money from them counts by itself."
 * with its switch (not for an email or money in that names nobody), the warning lines that apply, the line that is
 * always there ("Refunds, cashback and money a friend gives back are not income."), and "Count as income" over
 * "Cancel".
 *
 * With nothing chosen, "Count as income" shows "Choose what kind of income it is." under the chips (not drawn: the
 * look of a field's error, `color/status/negative` with the alert icon), read out once, and plays the reject haptic.
 *
 * Draw it last over the screen it belongs to, or alone in a dialog destination ([CountAsIncomeRoute]). A tap on the
 * scrim and a drag down are Cancel.
 *
 * @param state what to show.
 * @param onEvent called with what the person did.
 * @param overlay the [AnimatedOverlay][com.expenses.app.ui.motion.AnimatedOverlay] scope it is shown in, or null.
 */
@Composable
fun CountAsIncomeSheet(state: CountAsIncomeUiState.Shown, onEvent: (CountAsIncomeEvent) -> Unit, overlay: OverlayScope? = null) {
    val haptics = LocalAppHaptics.current
    // A refused "Count as income" (nothing chosen): `haptic/reject`, once per refusal.
    LaunchedEffect(state.refused) { if (state.refused > 0) haptics.reject() }
    val guarded: (CountAsIncomeEvent) -> Unit = { event -> if (overlay?.isLeaving != true) onEvent(event) }
    ReadAmountsIn(state.currency) {
        BottomSheet(
            title = stringResource(R.string.income_sheet_title),
            onDismiss = { onEvent(CountAsIncomeEvent.Cancel) },
            overlay = overlay,
        ) {
            Subtitle(state)
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                SectionLabel(text = stringResource(R.string.income_sheet_category))
                FlowRow(
                    modifier = Modifier.fillMaxWidth().selectableGroup().shakeOn(state.refused),
                    horizontalArrangement = Arrangement.spacedBy(Space.s8),
                    verticalArrangement = Arrangement.spacedBy(Space.s12),
                ) {
                    Category.income.forEach { category ->
                        AppChip(
                            label = stringResource(category.label),
                            selected = category == state.category,
                            onClick = { guarded(CountAsIncomeEvent.CategoryChosen(category)) },
                        )
                    }
                }
                if (state.error) {
                    SheetLine(
                        text = stringResource(R.string.income_sheet_error),
                        icon = AppIcon.Alert,
                        color = AppTheme.colors.statusNegative,
                        announced = true,
                    )
                }
            }
            val payer = state.payer
            if (state.showsEveryTime && payer != null) {
                SettingRow(
                    title = stringResource(R.string.income_sheet_every_time, payer),
                    subtitle = stringResource(R.string.income_sheet_every_time_body),
                    icon = AppIcon.Repeat,
                    checked = state.everyTime,
                    onCheckedChange = { on -> guarded(CountAsIncomeEvent.EveryTimeChanged(on)) },
                    trailing = { AppSwitch(checked = state.everyTime, onCheckedChange = null) },
                )
            }
            state.lines.forEach { line ->
                SheetLine(text = lineText(line, state), icon = AppIcon.Alert, color = AppTheme.colors.textWarning)
            }
            SheetLine(
                text = stringResource(R.string.income_sheet_line_always),
                icon = AppIcon.Help,
                color = AppTheme.colors.textSecondary,
            )
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                AppButton(
                    label = stringResource(R.string.income_sheet_confirm),
                    onClick = { guarded(CountAsIncomeEvent.Count) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.counting,
                )
                AppButton(
                    label = stringResource(R.string.income_sheet_cancel),
                    onClick = { guarded(CountAsIncomeEvent.Cancel) },
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.Ghost,
                    size = ButtonSize.Medium,
                )
            }
        }
    }
}

/**
 * "+₹12,000 from Lumen Design Studio LLP · Today" under the title, or "+₹12,000 · Today" for money in that names nobody.
 * Screen readers say the signed amount as "plus ₹12,000".
 */
@Composable
private fun Subtitle(state: CountAsIncomeUiState.Shown) {
    val amount = formatMoney(state.amountMinor, state.currency)
    val day = dayText(state.day, state.today)
    val written = subtitleText(stringResource(R.string.income_amount_plus, amount), state.payer, day)
    val spoken = subtitleText(stringResource(R.string.income_amount_spoken, spokenMoneyText(amount)), state.payer, day)
    AppText(
        text = written,
        style = AppTheme.type.bodyM,
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        color = AppTheme.colors.textSecondary,
    )
}

@Composable
private fun subtitleText(amount: String, payer: String?, day: String): String =
    if (payer != null) {
        stringResource(R.string.income_sheet_subtitle, amount, payer, day)
    } else {
        stringResource(R.string.income_sheet_subtitle_no_payer, amount, day)
    }

/** The words of a warning line. */
@Composable
private fun lineText(line: IncomeSheetLine, state: CountAsIncomeUiState.Shown): String = when (line) {
    is IncomeSheetLine.TypedAlready ->
        stringResource(R.string.income_sheet_line_typed, formatMoney(line.amountMinor, line.currency), shortDate(line.day, state.today))
    IncomeSheetLine.Refund -> stringResource(R.string.income_sheet_line_refund)
    IncomeSheetLine.OwnAccount -> stringResource(R.string.income_sheet_line_own)
    IncomeSheetLine.Email -> stringResource(R.string.income_sheet_line_email)
}

/**
 * One line of the sheet with a 20 line icon before it, 8 apart, the icon at the text's first line (the design's
 * "Warning Line" and "Not income line"): Body/M in [color], wrapping. Never by colour alone: the icon and the words
 * say what it is. [announced] reads it out once when it appears.
 */
@Composable
private fun SheetLine(text: String, icon: AppIcon, color: Color, announced: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { if (announced) liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        LineIcon(icon = icon, size = LineIconSize, tint = color)
        AppText(text = text, style = AppTheme.type.bodyM, modifier = Modifier.weight(1f), color = color)
    }
}
