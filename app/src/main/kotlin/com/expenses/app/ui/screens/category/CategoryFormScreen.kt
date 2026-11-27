package com.expenses.app.ui.screens.category

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.expenses.app.R
import com.expenses.app.data.category.CustomCategoryIcons
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.AppInputState
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.ChoiceDialog
import com.expenses.app.ui.components.IconTile
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.motion.shakeOn
import com.expenses.app.ui.screens.payment.PaymentPage
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Space

/**
 * New category and Edit category (v0.3.3 22 to 25, 29 and 30): the Name field (hint "Pets, gym, school"), the ICON
 * label and the grid of 3D icons ([IconTile], 56 tiles 12 apart, five a row on a 360 phone), with "Save category" at
 * the bottom and, on Edit, "Delete category" under it. A name that is blank or used says so under the field in text
 * and shakes it; Save stays enabled. Delete asks "Delete Pets?" with the number of expenses that move to Other.
 * Choosing another icon plays `haptic/selection`.
 *
 * @param state what to show; see [CategoryFormUiState].
 * @param onEvent called with what the person did; see [CategoryFormEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun CategoryFormScreen(
    state: CategoryFormUiState,
    onEvent: (CategoryFormEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalAppHaptics.current
    PaymentPage(
        title = stringResource(if (state.editing) R.string.category_edit_title else R.string.category_new_title),
        onBack = { onEvent(CategoryFormEvent.Back) },
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.category_save),
                onClick = { onEvent(CategoryFormEvent.Save) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.editing) {
                AppButton(
                    label = stringResource(R.string.category_delete),
                    onClick = { onEvent(CategoryFormEvent.Delete) },
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.Ghost,
                    size = ButtonSize.Medium,
                )
            }
        },
    ) {
        val error = state.error
        AppInput(
            value = state.name,
            onValueChange = { onEvent(CategoryFormEvent.NameChanged(it)) },
            label = stringResource(R.string.category_name_label),
            modifier = Modifier
                .fillMaxWidth()
                .shakeOn(state.refusedSaves),
            // The blank error says what to type, so the hint goes (v0.3.3 24 draws the field empty).
            placeholder = if (error == CategoryNameError.Blank) "" else stringResource(R.string.category_name_hint),
            helper = when (error) {
                CategoryNameError.Blank -> stringResource(R.string.category_error_blank)
                is CategoryNameError.Used -> stringResource(R.string.category_error_used, error.existing)
                null -> ""
            },
            state = if (error != null) AppInputState.Error else AppInputState.Default,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        SectionLabel(text = stringResource(R.string.category_icon_label))
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.s12),
            verticalArrangement = Arrangement.spacedBy(Space.s12),
        ) {
            CustomCategoryIcons.all.forEach { choice ->
                val selected = choice.key == state.icon
                IconTile(
                    icon = choice.icon,
                    label = stringResource(choice.label),
                    selected = selected,
                    onClick = {
                        if (!selected) haptics.selection()
                        onEvent(CategoryFormEvent.IconChosen(choice.key))
                    },
                )
            }
        }
    }
    AnimatedOverlay(state.deleting) { question ->
        ChoiceDialog(
            icon = AppIcon.Trash,
            title = stringResource(R.string.category_delete_title, question.name),
            body = if (question.expenseCount == 0) {
                stringResource(R.string.category_delete_body_none)
            } else {
                pluralStringResource(R.plurals.category_delete_body, question.expenseCount, question.expenseCount)
            },
            confirmLabel = stringResource(R.string.category_delete),
            dismissLabel = stringResource(R.string.category_delete_keep),
            onConfirm = { onEvent(CategoryFormEvent.ConfirmDelete) },
            onDismiss = { onEvent(CategoryFormEvent.DismissDelete) },
            overlay = this,
        )
    }
}
