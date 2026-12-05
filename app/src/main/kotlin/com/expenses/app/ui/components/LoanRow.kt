package com.expenses.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.IconBubble
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/** How many lines a loan's title takes at most (design/spec/v0.4.0 components/Loan-Row, C4: two). */
private const val LoanRowTitleLines = 2

/**
 * Loan Row (design/spec/v0.4.0 components/Loan-Row): one loan in the LOANS list of a person's page (C 60, C 61). The 3D
 * cash icon in its bubble, the loan's note (or "Loan") over the day and how it was made, and at the end the amount over
 * the [LoanStatusPill], so the state is in words and an icon, never in colour alone. Padding 12, gap 12, radius 16 on
 * `color/bg/surface`, as Expense Row; the title wraps to two lines at most, the amount never wraps. A tap opens the loan;
 * a press lays the flat overlay over the row, as Balance Row and Expense Row.
 *
 * @param title the loan's note, or "Loan" when it has none.
 * @param subtitle the day, then "by hand", the account, or what is still out ("12 Nov · ₹3,000 still out").
 * @param amount the loan's amount, formatted ("₹5,000").
 * @param status where the loan stands.
 * @param description what screen readers say for the whole row ("Bike repair, 12 Nov, ₹5,000, ₹3,000 still out").
 * @param modifier layout changes from the caller, applied to the whole row.
 * @param onClick called when the row is tapped; null for a row that only shows.
 */
@Composable
fun LoanRow(
    title: String,
    subtitle: String,
    amount: String,
    status: LoanStatus,
    description: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .flatRowSurface(AppTheme.colors.bgSurface)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                if (onClick != null) role = Role.Button
            }
            .padding(Space.s12),
        horizontalArrangement = Arrangement.spacedBy(Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(icon = AppIcon.Cash)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            AppText(
                text = title,
                style = AppTheme.type.title,
                color = AppTheme.colors.textPrimary,
                maxLines = LoanRowTitleLines,
                overflow = TextOverflow.Ellipsis,
            )
            AppText(text = subtitle, style = AppTheme.type.caption, color = AppTheme.colors.textSecondary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.s4), horizontalAlignment = Alignment.End) {
            AppText(text = amount, style = AppTheme.type.amountM, color = AppTheme.colors.textPrimary, maxLines = 1)
            LoanStatusPill(status = status)
        }
    }
}
