package com.expenses.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.IconBubble
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/** How many lines a loan's title takes at most (design/spec/components/Loan-Row, C4: two). */
private const val LoanRowTitleLines = 2

/**
 * The narrowest the title and subtitle may be beside the amount and the status, in widths of the title's font size:
 * six, a little under the 101dp C 60 gives them at the phone's normal font size (16sp). With less (a large font
 * setting, a narrow phone), the status moves under the text.
 */
private const val LoanRowMinTextEms = 6f

/**
 * Loan Row (design/spec/components/Loan-Row): one loan in the LOANS list of a person's page (C 60, C 61). The 3D
 * cash icon in its bubble, the loan's note (or "Loan") over the day and how it was made, and at the end the amount over
 * the [LoanStatusPill], so the state is in words and an icon, never in colour alone. Padding 12, gap 12, radius 16 on
 * `color/bg/surface`, as Expense Row; the title wraps to two lines at most, the amount never wraps. A tap opens the loan;
 * a press lays the flat overlay over the row, as Balance Row and Expense Row. When the status beside the text would leave
 * the text too little room (a large font setting), it moves under the text ([LoanRowBody]).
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
    val spoken = spokenMoneyText(description)
    Row(
        modifier = modifier
            .flatRowSurface(AppTheme.colors.bgSurface)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = spoken
                if (onClick != null) role = Role.Button
            }
            .padding(Space.s12),
        horizontalArrangement = Arrangement.spacedBy(Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(icon = AppIcon.Cash)
        LoanRowBody(title = title, subtitle = subtitle, amount = amount, status = status, modifier = Modifier.weight(1f))
    }
}

/**
 * What a [LoanRow] holds beside its icon. As drawn (C 60): the title over the subtitle, and at the end, 12 away, the
 * amount over the status (gap 4, right aligned), both centred. When that leaves the text narrower than
 * [LoanRowMinTextEms] widths of the title's font size, the status goes under the text instead (8 below it, at the
 * start), so the note and the day stay readable and the status keeps its whole word; the amount stays at the end.
 */
@Composable
internal fun LoanRowBody(title: String, subtitle: String, amount: String, status: LoanStatus, modifier: Modifier = Modifier) {
    val titleSize = AppTheme.type.title.fontSize
    Layout(
        modifier = modifier,
        content = {
            Column(modifier = Modifier.layoutId(LoanRowPart.Text), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                AppText(
                    text = title,
                    style = AppTheme.type.title,
                    color = AppTheme.colors.textPrimary,
                    maxLines = LoanRowTitleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                AppText(text = subtitle, style = AppTheme.type.caption, color = AppTheme.colors.textSecondary)
            }
            AppText(
                text = amount,
                style = AppTheme.type.amountM,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.layoutId(LoanRowPart.Amount),
                maxLines = 1,
            )
            LoanStatusPill(status = status, modifier = Modifier.layoutId(LoanRowPart.Status))
        },
    ) { measurables, constraints ->
        val text = measurables.first { it.layoutId == LoanRowPart.Text }
        val amountPart = measurables.first { it.layoutId == LoanRowPart.Amount }
        val statusPart = measurables.first { it.layoutId == LoanRowPart.Status }
        val endGap = Space.s12.roundToPx()
        val amountNatural = amountPart.maxIntrinsicWidth(Constraints.Infinity)
        val statusNatural = statusPart.maxIntrinsicWidth(Constraints.Infinity)
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            text.maxIntrinsicWidth(Constraints.Infinity) + endGap + maxOf(amountNatural, statusNatural)
        }
        val amountWidth = amountNatural.coerceAtMost(width)
        val statusWidth = statusNatural.coerceAtMost(width)
        val beside = width - endGap - maxOf(amountWidth, statusWidth) >= (titleSize.toPx() * LoanRowMinTextEms).toInt()
        val endWidth = if (beside) maxOf(amountWidth, statusWidth) else amountWidth
        val textWidth = (width - endGap - endWidth).coerceAtLeast(0)
        val textPlaced = text.measure(Constraints(maxWidth = textWidth))
        val amountPlaced = amountPart.measure(Constraints(maxWidth = endWidth))
        val statusPlaced = statusPart.measure(Constraints(maxWidth = if (beside) endWidth else width))
        if (beside) {
            val endHeight = amountPlaced.height + Space.s4.roundToPx() + statusPlaced.height
            val height = maxOf(textPlaced.height, endHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(width, height) {
                textPlaced.placeRelative(0, (height - textPlaced.height) / 2)
                val endTop = (height - endHeight) / 2
                amountPlaced.placeRelative(width - amountPlaced.width, endTop)
                statusPlaced.placeRelative(width - statusPlaced.width, endTop + amountPlaced.height + Space.s4.roundToPx())
            }
        } else {
            val topHeight = maxOf(textPlaced.height, amountPlaced.height)
            val statusTop = topHeight + Space.s8.roundToPx()
            val height = (statusTop + statusPlaced.height).coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(width, height) {
                textPlaced.placeRelative(0, (topHeight - textPlaced.height) / 2)
                amountPlaced.placeRelative(width - amountPlaced.width, (topHeight - amountPlaced.height) / 2)
                statusPlaced.placeRelative(0, statusTop)
            }
        }
    }
}

/** The parts of a [LoanRowBody]. */
private enum class LoanRowPart { Text, Amount, Status }
