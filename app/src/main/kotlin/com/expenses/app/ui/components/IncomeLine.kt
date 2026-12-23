package com.expenses.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.spokenMoneyIn
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** Where an [IncomeLine] is drawn, which decides its fill. */
enum class IncomeLineLook {
    /** Inside Home's card (design/spec/v1.0.0 I 250): `color/bg/surface` on the green face. */
    Home,

    /** Inside Your month's card (I 279): `color/bg/surface-raised` on the card's `color/bg/surface`. */
    Month,
}

/** The line is at least this high with its two texts side by side (I 250: 288 by 38). */
private val InlineHeight = 38.dp

/**
 * The Income line of Home's card and Your month's card (1.0.0 part I; build/keep/v1.0.0/spec-I.md b11, b12; design
 * I 250, I 252, I 259, I 279): "Income" (Body/M Strong, `color/text/secondary`) at the start and the month's income
 * at the end ("+₹85,000", Amount/M, `color/text/primary`), centred in a line 38 high with 12 at each side, radius 12.
 * With nothing counted the amount reads "₹0", never "+₹0".
 *
 * **Stacking** (I 259). When "Income" and the amount do not both fit with 12 between them (the largest text, a very
 * long amount), the line stacks: "Income" on top, the amount under it, both at the start, padding 8 / 12, and the line
 * hugs its texts.
 *
 * **Screen readers.** The line is never a stop of its own: it says "Income, ₹85,000" (never "plus") as part of the
 * card it is in, which merges its children. A card that writes its own words uses [incomeLineSpoken].
 *
 * @param amountMinor the month's income in [currency]'s minor units; 0 for none.
 * @param currency the open currency's code.
 * @param look where it is drawn.
 */
@Composable
fun IncomeLine(
    amountMinor: Long,
    modifier: Modifier = Modifier,
    currency: String = Expense.INR,
    look: IncomeLineLook = IncomeLineLook.Home,
) {
    val spoken = incomeLineSpoken(amountMinor, currency)
    val fill = when (look) {
        IncomeLineLook.Home -> AppTheme.colors.bgSurface
        IncomeLineLook.Month -> AppTheme.colors.bgSurfaceRaised
    }
    Layout(
        content = {
            AppText(
                text = stringResource(R.string.income_line_label),
                style = AppTheme.type.bodyMStrong,
                color = AppTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AppText(text = incomeLineAmount(amountMinor, currency), style = AppTheme.type.amountM, maxLines = 1)
        },
        modifier = modifier
            .clip(RoundedCornerShape(Radius.md))
            .background(fill)
            .clearAndSetSemantics { contentDescription = spoken },
    ) { measurables, constraints ->
        val side = Space.s12.roundToPx()
        val between = Space.s12.roundToPx()
        val stackedPadding = Space.s8.roundToPx()
        val bounded = constraints.hasBoundedWidth
        val inner = if (bounded) (constraints.maxWidth - side * 2).coerceAtLeast(0) else Constraints.Infinity
        val labelWidth = measurables[0].maxIntrinsicWidth(Constraints.Infinity)
        val amountWidth = measurables[1].maxIntrinsicWidth(Constraints.Infinity)
        val inline = !bounded || labelWidth + between + amountWidth <= inner
        if (inline) {
            val label = measurables[0].measure(Constraints())
            val amount = measurables[1].measure(Constraints())
            val width = if (bounded) constraints.maxWidth else side * 2 + label.width + between + amount.width
            val height = maxOf(InlineHeight.roundToPx(), label.height, amount.height).coerceAtLeast(constraints.minHeight)
            layout(width, height) {
                label.placeRelative(side, (height - label.height) / 2)
                amount.placeRelative(width - side - amount.width, (height - amount.height) / 2)
            }
        } else {
            val text = Constraints(maxWidth = inner)
            val label = measurables[0].measure(text)
            val amount = measurables[1].measure(text)
            val height = (stackedPadding * 2 + label.height + amount.height).coerceAtLeast(constraints.minHeight)
            layout(constraints.maxWidth, height) {
                label.placeRelative(side, stackedPadding)
                amount.placeRelative(side, stackedPadding + label.height)
            }
        }
    }
}

/** The amount an [IncomeLine] shows: "+₹85,000", or the plain "₹0" for nothing counted. */
@Composable
fun incomeLineAmount(amountMinor: Long, currency: String = Expense.INR): String {
    val amount = formatMoney(amountMinor, currency)
    return if (amountMinor > 0) stringResource(R.string.income_amount_plus, amount) else amount
}

/**
 * What a screen reader says for an [IncomeLine] inside its card: "Income, ₹85,000" (never "plus"), and another currency
 * by its name, "Income, 1,200 US dollars" (spec-G.md b2, as every other amount is read; W10 review, BW10-4).
 */
@Composable
fun incomeLineSpoken(amountMinor: Long, currency: String = Expense.INR): String {
    val text = stringResource(R.string.income_line_spoken, formatMoney(amountMinor, currency))
    return spokenMoneyIn(LocalResources.current, text, currency) ?: text
}
