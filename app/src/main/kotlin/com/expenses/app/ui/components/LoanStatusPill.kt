package com.expenses.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.expenses.app.R
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.theme.AppColors
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/**
 * Loan Status (design/spec/v0.4.0 components/Loan-Status): where one loan stands, in words and an icon on a pill, in
 * place of a Tag wherever a loan's state shows (Money received B 31 to B 34, the loan page and Loan Row of part C).
 * Not repaid: the clock on `color/accent/yellow` with `color/text/on-brand`; Part repaid: the half-filled circle on
 * `color/accent/blue-soft` with `color/text/info`; Repaid: the tick on `color/brand/soft` with `color/text/brand`.
 * 4dp above and below, 8 before the icon, 12 after the word, 4 between them, radius 8; a 16dp line icon and the Label
 * style in capitals, so the pill is 24dp high at the standard font size. The word carries the state; screen readers
 * read it as written ("Part repaid").
 *
 * @param status the loan's state.
 * @param modifier layout changes from the caller, applied to the pill.
 */
@Composable
fun LoanStatusPill(status: LoanStatus, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val label = stringResource(status.label)
    Row(
        modifier = modifier
            .clearAndSetSemantics { contentDescription = label }
            .background(colors.fillFor(status), RoundedCornerShape(Radius.sm))
            .padding(start = Space.s8, top = Space.s4, end = Space.s12, bottom = Space.s4),
        horizontalArrangement = Arrangement.spacedBy(Space.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = colors.inkFor(status)
        LineIcon(icon = status.icon, size = Space.s16, tint = ink)
        AppText(text = label.uppercase(), style = AppTheme.type.label, color = ink, maxLines = 1)
    }
}

/** The word of each state. */
private val LoanStatus.label: Int
    get() = when (this) {
        LoanStatus.NOT_REPAID -> R.string.lend_status_not_repaid
        LoanStatus.PART_REPAID -> R.string.lend_status_part_repaid
        LoanStatus.REPAID -> R.string.lend_status_repaid
    }

/** The icon of each state. */
private val LoanStatus.icon: AppIcon
    get() = when (this) {
        LoanStatus.NOT_REPAID -> AppIcon.Clock
        LoanStatus.PART_REPAID -> AppIcon.Half
        LoanStatus.REPAID -> AppIcon.CheckCircle
    }

/** The pill's colour for each state. */
private fun AppColors.fillFor(status: LoanStatus): Color = when (status) {
    LoanStatus.NOT_REPAID -> accentYellow
    LoanStatus.PART_REPAID -> accentBlueSoft
    LoanStatus.REPAID -> brandSoft
}

/** The colour of the icon and the word for each state. */
private fun AppColors.inkFor(status: LoanStatus): Color = when (status) {
    LoanStatus.NOT_REPAID -> textOnBrand
    LoanStatus.PART_REPAID -> textInfo
    LoanStatus.REPAID -> textBrand
}
