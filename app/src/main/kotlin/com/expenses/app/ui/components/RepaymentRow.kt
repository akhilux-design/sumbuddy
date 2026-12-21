package com.expenses.app.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.IconBubble
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** The text action's fixed touch height (design/spec/components/Repayment-Row: "a fixed 48 high touch target"). */
private val RepaymentActionHeight = 48.dp

/**
 * Repayment Row (design/spec/components/Repayment-Row): one repayment under PAID BACK on a loan's page (C 63,
 * C 64). The 3D cash icon in its bubble, the amount over the day and where it came from ("16 Nov · from SMS · HDFC Bank
 * ••4521", "1 Nov · by hand"), and at the end the text action "Remove" (`Button` style in `color/text/brand`, 12 at its
 * sides, 48 high). Padding 12 top, bottom and start, none at the end, so the action's touch area reaches the row's edge.
 * Screen readers read the row as one item ([description]) and the action as [actionDescription].
 *
 * @param amount the repayment, formatted ("₹2,000").
 * @param subtitle the day and where it came from.
 * @param description what screen readers say for the row ("₹2,000, 16 Nov, from SMS").
 * @param actionLabel the action's word ("Remove").
 * @param actionDescription what screen readers say for the action ("Remove this repayment").
 * @param onAction called when the action is tapped.
 * @param modifier layout changes from the caller, applied to the whole row.
 */
@Composable
fun RepaymentRow(
    amount: String,
    subtitle: String,
    description: String,
    actionLabel: String,
    actionDescription: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spoken = spokenMoneyText(description)
    Row(
        modifier = modifier
            .flatRowSurface(AppTheme.colors.bgSurface)
            .padding(start = Space.s12, top = Space.s12, bottom = Space.s12),
        horizontalArrangement = Arrangement.spacedBy(Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken },
            horizontalArrangement = Arrangement.spacedBy(Space.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBubble(icon = AppIcon.Cash)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                AppText(text = amount, style = AppTheme.type.amountM, color = AppTheme.colors.textPrimary, maxLines = 1)
                AppText(text = subtitle, style = AppTheme.type.caption, color = AppTheme.colors.textSecondary)
            }
        }
        RowTextAction(label = actionLabel, description = actionDescription, onClick = onAction)
    }
}

/** The word at the end of a row that acts on it ("Remove"): brand-coloured `Button` text, 12 at its sides, 48 high. */
@Composable
private fun RowTextAction(label: String, description: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .heightIn(min = RepaymentActionHeight)
            .clip(RoundedCornerShape(Radius.full))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .indication(interactionSource, LocalIndication.current)
            .semantics {
                contentDescription = description
                role = Role.Button
            }
            .padding(horizontal = Space.s12),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = label,
            style = AppTheme.type.button,
            color = AppTheme.colors.textBrand,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
