package com.expenses.app.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.TintedIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** Height of the row with the two round buttons and the month, with or without the hint, so the card never jumps. */
private val MonthStepperHeight = 44.dp

/** Diameter of the round Previous and Next buttons (the Top Bar's back button). */
private val MonthButtonCircle = 40.dp

/** Size of the chevron inside a round button. */
private val MonthButtonIcon = 20.dp

/** Smallest touch area of a round button. */
private val MonthButtonTouchTarget = 48.dp

/** How far a button's touch area reaches past its circle on each side: 4 + 40 + 4 = 48. */
private val MonthButtonOverhang = (MonthButtonTouchTarget - MonthButtonCircle) / 2

/** Width of the flat ring of a button that cannot be used. */
private val MonthRingWidth = 1.5.dp

/** Height of the line between the month and what was spent. */
private val MonthDividerHeight = 1.dp

/** The card's padding at the bottom; 16 on the other sides. */
private val MonthCardBottomPadding = Space.s20

/**
 * The month card at the top of Month view and Month view (Family) (v0.3.3, component Month Card): a round Previous
 * button, the month's name with a hint under it, and a round Next button; a line; then what was spent, the amount and
 * how many expenses. The card is flat on `color/bg/surface` and scrolls with the list under it.
 *
 * A button that can be used is a filled circle on `color/bg/surface-raised` with a `color/text/primary` chevron. One that
 * cannot (Next at the newest month, Previous at the first month with data) is a flat ring in `color/edge/neutral` with
 * a `color/text/tertiary` chevron: its shape changes, not only its colour, and screen readers hear it as disabled. The
 * four states of the design (Default, Newest month, First month, Only month) are the four pairs of [canGoPrevious] and
 * [canGoNext]. Both buttons keep a 48dp touch area around their 40dp circle; the chevrons mirror in right-to-left
 * languages. 1.0.0 part I (design/spec/README.md I 279): Month view's card also has the month's income under the count
 * ([income]); Month view (Family)'s has none.
 *
 * @param month the month's name, for example "November 2026".
 * @param hint the line under the name ("This month", "Last month"), or null for none: the row keeps its height.
 * @param label what the amount is, in normal writing ("Spent", "Family spent"). It is drawn in capitals; screen readers
 * get it as written here.
 * @param amount the amount, already formatted, for example "₹18,240".
 * @param count the line under the amount, for example "42 expenses" or "Nothing added yet".
 * @param canGoPrevious false at the first month with data: Previous is a flat ring and does nothing.
 * @param canGoNext false at the newest month: Next is a flat ring and does nothing.
 * @param onPrevious called when Previous is tapped (only when [canGoPrevious]).
 * @param onNext called when Next is tapped (only when [canGoNext]).
 * @param modifier outer modifier. The card fills the width it is given.
 * @param previousDescription what a screen reader says for Previous, which has no text of its own.
 * @param nextDescription what a screen reader says for Next.
 * @param income 1.0.0 part I: the [IncomeLine] across the card, 16 under [count], read with it as one item ("Spent,
 * ₹18,240, 42 expenses, Income, ₹87,000"); null for a card without one.
 */
@Composable
fun MonthCard(
    month: String,
    hint: String?,
    label: String,
    amount: String,
    count: String,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    previousDescription: String = stringResource(R.string.month_previous),
    nextDescription: String = stringResource(R.string.month_next),
    income: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.xl))
            .background(AppTheme.colors.bgSurface)
            .padding(start = Space.s16, top = Space.s16, end = Space.s16, bottom = MonthCardBottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.s16),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = MonthStepperHeight),
            horizontalArrangement = Arrangement.spacedBy(Space.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonthStepButton(description = previousDescription, enabled = canGoPrevious, pointsForward = false, onClick = onPrevious)
            Column(
                modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(Space.s2),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppText(
                    text = month,
                    style = AppTheme.type.headingM,
                    color = AppTheme.colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                if (hint != null) {
                    AppText(
                        text = hint,
                        style = AppTheme.type.caption,
                        color = AppTheme.colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            MonthStepButton(description = nextDescription, enabled = canGoNext, pointsForward = true, onClick = onNext)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(MonthDividerHeight)
                .background(AppTheme.colors.borderSubtle),
        )
        Column(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(Space.s16),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Space.s4),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppText(
                    text = label.uppercase(),
                    style = AppTheme.type.label,
                    modifier = Modifier.semantics { contentDescription = label },
                    color = AppTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                AppText(text = amount, style = AppTheme.type.amountL, color = AppTheme.colors.textPrimary, textAlign = TextAlign.Center)
                AppText(text = count, style = AppTheme.type.bodyM, color = AppTheme.colors.textSecondary, textAlign = TextAlign.Center)
            }
            if (income != null) income()
        }
    }
}

/**
 * Previous or Next: a 40dp circle with a chevron inside a 48dp touch area, like the Top Bar's back button. Not
 * [enabled], it is a flat ring that does nothing and is disabled for screen readers.
 *
 * @param description what a screen reader says for the button.
 * @param enabled whether the month it leads to can be shown.
 * @param pointsForward true for Next (the chevron points to the end), false for Previous (to the start).
 * @param onClick called when the button is tapped.
 */
@Composable
private fun MonthStepButton(description: String, enabled: Boolean, pointsForward: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = AppTheme.colors
    Box(
        modifier = Modifier
            .touchOverhang(horizontal = MonthButtonOverhang, vertical = MonthButtonOverhang)
            .clickable(interactionSource = interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(MonthButtonOverhang),
    ) {
        val face = Modifier
            .size(MonthButtonCircle)
            .clip(CircleShape)
        Box(
            modifier = if (enabled) {
                face.background(colors.bgSurfaceRaised).indication(interactionSource, LocalIndication.current)
            } else {
                face.border(MonthRingWidth, colors.edgeNeutral, CircleShape)
            },
            contentAlignment = Alignment.Center,
        ) {
            TintedIcon(
                id = R.drawable.ic_chevron_start,
                size = MonthButtonIcon,
                tint = if (enabled) colors.textPrimary else colors.textTertiary,
                modifier = if (pointsForward) Modifier.rotate(HALF_TURN) else Modifier,
            )
        }
    }
}

/** Turns the start-pointing chevron round for Next. */
private const val HALF_TURN = 180f
