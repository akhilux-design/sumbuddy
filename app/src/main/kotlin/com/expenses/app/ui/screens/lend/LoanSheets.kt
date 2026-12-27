package com.expenses.app.ui.screens.lend

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.lend.LendReminder
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.AppInputState
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.motion.Reveal
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.motion.shakeOn
import com.expenses.app.ui.screens.payment.GroupedAmountTransformation
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import java.time.LocalDate

/**
 * "Add a repayment" (design/spec/screens/03-getting-paid-back 55, 58), a bottom sheet over the loan's page: "Rahul ·
 * ₹3,000 still to come back" under the title; the Amount field, filled with what is still out (₹ drawn before it), and
 * under it, when "Add repayment" refused it, the alert icon and what is wrong; the date row ("Today, 16 Nov" / "Tap to
 * change the date"), which opens the phone's date picker (no day after today); "Add repayment" and "Cancel". The sheet
 * opens without the keyboard: what is still out is usually the answer, and a tap on the field puts the cursor where the
 * person wants it (focused at once, the cursor would sit before "₹3,000").
 *
 * 1.0.0, a borrowed loan (spec-E.md E 140): "Sneha · ₹3,000 still to give back", and above the buttons the caption to
 * mark a payment by UPI or from the bank instead.
 */
@Composable
internal fun AddRepaymentSheet(
    sheet: LoanSheet.AddRepayment,
    friend: String,
    outMinor: Long,
    today: LocalDate,
    onEvent: (LoanEvent) -> Unit,
    overlay: OverlayScope,
    currency: String = Expense.INR,
    borrowed: Boolean = false,
) {
    val errorText = sheet.error?.text(currency)
    // The last words stay while the line closes.
    var lastError by remember { mutableStateOf(errorText.orEmpty()) }
    if (errorText != null) lastError = errorText
    // The amount is filled in, and "Add repayment" passes "Add a repayment" of the page as the sheet rises.
    val buttonsWork = buttonsWork(page = Unit)
    BottomSheet(
        title = stringResource(R.string.lend_repayment_title),
        onDismiss = { onEvent(LoanEvent.CloseSheet) },
        overlay = overlay,
        subtitle = stringResource(
            if (borrowed) R.string.lend_repayment_subtitle_borrowed else R.string.lend_repayment_subtitle,
            friend,
            formatMoney(outMinor, currency),
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            AppInput(
                value = sheet.amountText,
                onValueChange = { onEvent(LoanEvent.RepaymentAmountChanged(it)) },
                label = stringResource(R.string.lend_repayment_amount),
                modifier = Modifier
                    .fillMaxWidth()
                    .shakeOn(sheet.refusedSubmits),
                state = if (errorText != null) AppInputState.Error else AppInputState.Default,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                visualTransformation = if (sheet.amountText.isEmpty()) VisualTransformation.None else GroupedAmountTransformation(currency),
                errorDescription = errorText,
            )
            Reveal(visible = errorText != null) {
                LendErrorLine(text = lastError, compact = true)
            }
            SettingRow(
                title = loanDayText(sheet.date, today),
                subtitle = stringResource(R.string.lend_form_date_change),
                icon = AppIcon.Calendar,
                onClick = { onEvent(LoanEvent.PickRepaymentDate) },
            )
        }
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            // 1.0.0 (E 140): a borrowed loan given back by UPI or from the bank is marked on that payment instead.
            if (borrowed) {
                AppText(
                    text = stringResource(R.string.lend_by_hand_bank_note),
                    style = AppTheme.type.caption,
                    modifier = Modifier.fillMaxWidth(),
                    color = AppTheme.colors.textSecondary,
                )
            }
            AppButton(
                label = stringResource(R.string.lend_repayment_add),
                onClick = overlay.guard { if (buttonsWork) onEvent(LoanEvent.SaveRepayment) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Primary,
                size = ButtonSize.Large,
                enabled = !sheet.saving,
            )
            AppButton(
                label = stringResource(R.string.lend_repayment_cancel),
                onClick = overlay.guard { onEvent(LoanEvent.CloseSheet) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        }
    }
}

/**
 * "Remind Rahul" (design/spec/screens/03-getting-paid-back 62, 63), a bottom sheet over the loan's or the person's
 * page: the message in a card (Body/M, 12/16 padding, radius 16), the caption that the person picks the app and nothing
 * goes through the app, "Share reminder" (Android's share sheet, by the caller) and "Cancel".
 */
@Composable
internal fun RemindSheet(reminder: LendReminder, onShare: (String) -> Unit, onDismiss: () -> Unit, overlay: OverlayScope) {
    val text = reminder.text(LocalResources.current)
    BottomSheet(
        title = stringResource(R.string.lend_remind_title, reminder.friend),
        onDismiss = onDismiss,
        overlay = overlay,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            AppText(
                text = text,
                style = AppTheme.type.bodyM,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppTheme.colors.bgSurfaceRaised, RoundedCornerShape(Radius.lg))
                    .padding(horizontal = Space.s16, vertical = Space.s12),
                color = AppTheme.colors.textPrimary,
            )
            AppText(
                text = stringResource(R.string.lend_remind_how, stringResource(R.string.app_name)),
                style = AppTheme.type.caption,
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.textSecondary,
            )
        }
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            AppButton(
                label = stringResource(R.string.lend_remind_share),
                onClick = overlay.guard { onShare(text) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Primary,
                size = ButtonSize.Large,
            )
            AppButton(
                label = stringResource(R.string.lend_remind_cancel),
                onClick = overlay.guard(onDismiss),
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        }
    }
}
