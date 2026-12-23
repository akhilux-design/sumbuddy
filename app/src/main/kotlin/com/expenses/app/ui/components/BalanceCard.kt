package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.RaisedSurface
import com.expenses.app.ui.components.core.designLineHeight
import com.expenses.app.ui.format.spokenMoneyOrNull
import com.expenses.app.ui.motion.FadeThroughContent
import com.expenses.app.ui.theme.AppColors
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/**
 * The colour of a [BalanceCard] (Figma variant `Tone`). The card's label always says in words what the amount
 * means, so the tone is never the only signal.
 */
enum class BalanceCardTone {
    /** Green card: money the user is owed, or the month's total. The default. */
    Positive,

    /** Pink card: money the user owes. */
    Negative,

    /** Grey card: nothing owed either way. */
    Neutral,
}

/**
 * The month's income on Home's spent card (1.0.0 part I, build/keep/v1.0.0/spec-I.md b11; design/spec/v1.0.0 I 250).
 *
 * @param amountMinor the income in [currency]'s minor units; 0 reads "₹0".
 * @param currency the open currency's code.
 */
@Immutable
data class BalanceCardIncome(val amountMinor: Long, val currency: String = Expense.INR)

/**
 * The large summary card at the top of Home, Groups and a group's page: a small upper-case label,
 * one big amount and a line of detail under it, on a raised coloured face.
 *
 * The card fills the width it is given and grows taller when the label or caption wraps. The amount always
 * stays on one line and whole: if it is too long for the card at full size it is drawn smaller, never cut.
 *
 * @param label what the amount is, for example "Spent in November". Shown in upper case.
 * @param amount the amount as it should be shown, for example "₹18,240" (see `formatMoney`).
 * @param caption the detail under the amount, for example "from 4 friends".
 * @param modifier outer modifier. The 5dp band under the card is part of the card's height.
 * @param tone which of the three colours to use.
 * @param onClick called when the card is tapped, or null when the card does nothing on tap.
 * @param fadeKey what the card shows, for example Home's Me or Family view. When it changes, the label, amount, caption
 * and income fade through (`design/spec/motion.md`, "Fade-through") while the face stays; null (the default) swaps them
 * in place.
 * @param income the month's income, drawn as an [IncomeLine] under the caption (1.0.0 part I, I 250: the card is then
 * 195 high), so the caption describes the big amount only; null (the default) for none. It is part of the card: it is
 * not a button of its own and goes down with the face.
 * @param opens where a tap leads, said by screen readers after everything the card shows ("Opens your month"; I 250,
 * I 256), or null (the default) to say nothing more. Not drawn.
 */
@Composable
fun BalanceCard(
    label: String,
    amount: String,
    caption: String,
    modifier: Modifier = Modifier,
    tone: BalanceCardTone = BalanceCardTone.Positive,
    onClick: (() -> Unit)? = null,
    fadeKey: Any? = null,
    income: BalanceCardIncome? = null,
    opens: String? = null,
) {
    val colors = tone.colors(AppTheme.colors)
    // A tappable card is already read as one item. A card that is not tappable is grouped here,
    // so a screen reader says label, amount and caption together.
    val grouping = if (onClick == null) Modifier.semantics(mergeDescendants = true) {} else Modifier
    RaisedSurface(
        faceColor = colors.face,
        edgeColor = colors.edge,
        modifier = modifier.fillMaxWidth().then(grouping),
        cornerRadius = Radius.xl,
        onClick = onClick,
        role = Role.Button,
        contentAlignment = Alignment.TopStart,
    ) {
        val text = BalanceCardText(fadeKey, label, amount, caption, income, opens)
        if (fadeKey == null) {
            BalanceCardContent(text, colors.content)
        } else {
            FadeThroughContent(targetState = text, contentKey = { it.key }) { shown -> BalanceCardContent(shown, colors.content) }
        }
    }
}

/** What a [BalanceCard] says, with the key its fade-through follows. */
@Immutable
private data class BalanceCardText(
    val key: Any?,
    val label: String,
    val amount: String,
    val caption: String,
    val income: BalanceCardIncome?,
    val opens: String?,
)

/** The label, amount and caption on the card's face, and the Income line under them when there is one. */
@Composable
private fun BalanceCardContent(text: BalanceCardText, color: Color) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(Space.s20),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
    ) {
        AppText(
            text = text.label.uppercase(),
            style = AppTheme.type.label,
            color = color,
            // Screen readers get the label as it was written, not the capitals.
            modifier = Modifier.semantics { contentDescription = text.label },
        )
        BalanceAmount(amount = text.amount, color = color)
        // Where the card leads is said with the last thing it shows, so the card is read in one go.
        val captionSpoken = text.opens.takeIf { text.income == null }?.let { stringResource(R.string.home_spent_spoken, text.caption, it) }
        AppText(
            text = text.caption,
            style = AppTheme.type.bodyMStrong,
            color = color,
            modifier = if (captionSpoken == null) Modifier else Modifier.semantics { contentDescription = captionSpoken },
        )
        text.income?.let { income ->
            val line = incomeLineSpoken(income.amountMinor, income.currency)
            val spoken = text.opens?.let { stringResource(R.string.home_spent_spoken, line, it) } ?: line
            // 8 more than the 4 between the texts (I 250).
            Box(modifier = Modifier.padding(top = Space.s8).clearAndSetSemantics { contentDescription = spoken }) {
                IncomeLine(amountMinor = income.amountMinor, currency = income.currency)
            }
        }
    }
}

/**
 * The big amount in `Amount/XL`. It keeps to one line: when the amount is too wide for the card (a large sum,
 * or a large font size setting) the text is drawn smaller, down to the `Heading/L` size, so no digit is lost. As
 * `AppText`, an amount in another currency than rupees is read by its currency's name ("50 US dollars").
 */
@Composable
private fun BalanceAmount(amount: String, color: Color) {
    val type = AppTheme.type
    val spoken = spokenMoneyOrNull(amount)
    BasicText(
        text = amount,
        // The box is the 56dp Amount/XL line, as in the design, at every step of the size.
        modifier = (if (spoken == null) Modifier else Modifier.semantics { contentDescription = spoken })
            .designLineHeight(type.amountXL),
        style = type.amountXL.copy(color = color),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = type.headingL.fontSize,
            maxFontSize = type.amountXL.fontSize,
        ),
    )
}

/** The three colours one tone needs: the face, the band under it, and the text on the face. */
@Immutable
private class BalanceCardColors(val face: Color, val edge: Color, val content: Color)

private fun BalanceCardTone.colors(theme: AppColors): BalanceCardColors = when (this) {
    BalanceCardTone.Positive -> BalanceCardColors(theme.brandPrimary, theme.brandEdge, theme.textOnBrand)
    BalanceCardTone.Negative -> BalanceCardColors(theme.accentPink, theme.accentPinkEdge, theme.textOnBrand)
    BalanceCardTone.Neutral -> BalanceCardColors(theme.bgSurfaceRaised, theme.edgeNeutral, theme.textPrimary)
}
