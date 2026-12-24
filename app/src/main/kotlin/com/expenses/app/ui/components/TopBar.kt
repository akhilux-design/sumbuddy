package com.expenses.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.icons.TintedIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** Height of the bar in the design: 12 padding, the 40 back button, 12 padding. Kept when the button is hidden. */
private val TopBarMinHeight = 64.dp

/**
 * Height of the bar with a currency Tag under the title (1.0.0, `Top Bar with Tag`, build/keep/v1.0.0/plan-1.0.md 2.7):
 * 12 padding, the 24 title, 4, the 24 Tag, 12 padding is 76; the bar grows from 64 to 80.
 */
private val TopBarWithTagMinHeight = 80.dp

/** Diameter of the round back button. */
private val TopBarBackCircle = 40.dp

/** Size of the arrow inside the back button. */
private val TopBarBackIcon = 20.dp

/** Smallest touch area of the back button and of the action. */
private val TopBarTouchTarget = 48.dp

/** How far the touch area of the back button reaches past its circle on each side: 4 + 40 + 4 = 48. */
private val TopBarBackOverhang = (TopBarTouchTarget - TopBarBackCircle) / 2

/** How far the touch area of the action reaches past its text to the left and right. Equal to the gap to the title. */
private val TopBarActionOverhangX = Space.s12

/** How far the touch area of the action reaches past its text above and below: 14 + the 20 line + 14 = 48. */
private val TopBarActionOverhangY = 14.dp

/** Size of the line icon before the action's word (Top Bar Action (icon), v0.3.3 seventh export). */
private val TopBarActionIcon = 20.dp

/** Gap between the action's icon and its word. */
private val TopBarActionIconGap = Space.s8

/**
 * The header of a screen: a round back button on the left, the screen title, and one text action on the right.
 * The bar has no background, border or shadow of its own, so the screen colour shows through.
 *
 * @param title name of the screen. Screen readers announce it as a heading. A long title wraps onto a second line.
 * @param modifier outer modifier. The bar always fills the width it is given.
 * @param onBack called when the back button is tapped. Null hides the back button.
 * @param backDescription what a screen reader says for the back button, which has no text of its own. By default
 * the shared "Back" string resource.
 * @param actionLabel text of the action on the right, for example "Edit". Null hides the action.
 * @param onAction called when the action is tapped. Null hides the action.
 * @param actionIcon a line icon drawn before [actionLabel] in the same colour, for example `ic_chart_line` before
 * "Statistics" on Your month and Family month (v0.3.3 00, 03). It is decorative: screen readers say the label only.
 * Null for a text action.
 * @param trailing something else in the Action slot on the right, in place of a text action: Statistics' Scope Picker
 * (v0.3.3 40). It keeps its own touch area; null for none.
 * @param currencyTag 1.0.0: the code of the open currency ("USD") while it is not rupees, else null
 * ([com.expenses.app.ui.format.currencyTag]). It shows as a Neutral [Tag] under the title, 4 below it and left-aligned
 * with it, and the bar grows from 64 to 80 (`Top Bar with Tag`, build/keep/v1.0.0/plan-1.0.md 2.7: beside the title it
 * would not fit with "Add" or "Add all"). Screen readers read the title and the currency as one heading, "Lent and
 * borrowed, US dollars". Null draws the bar exactly as before.
 */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backDescription: String = stringResource(R.string.shell_back),
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    @DrawableRes actionIcon: Int? = null,
    trailing: (@Composable () -> Unit)? = null,
    currencyTag: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (currencyTag == null) TopBarMinHeight else TopBarWithTagMinHeight)
            .padding(horizontal = Space.s16, vertical = Space.s12),
        horizontalArrangement = Arrangement.spacedBy(Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            TopBarBackButton(description = backDescription, onClick = onBack)
        }
        if (currencyTag == null) {
            AppText(
                text = title,
                style = AppTheme.type.headingM,
                modifier = Modifier.weight(1f).semantics { heading() },
                color = AppTheme.colors.textPrimary,
                maxLines = 2,
            )
        } else {
            val titleWithCurrency = currencyHeading(title, currencyTag)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clearAndSetSemantics {
                        heading()
                        contentDescription = titleWithCurrency
                    },
                verticalArrangement = Arrangement.spacedBy(Space.s4),
            ) {
                AppText(text = title, style = AppTheme.type.headingM, color = AppTheme.colors.textPrimary, maxLines = 2)
                Tag(label = currencyTag, tone = TagTone.Neutral)
            }
        }
        if (actionLabel != null && onAction != null) {
            TopBarAction(label = actionLabel, icon = actionIcon, onClick = onAction)
        } else if (trailing != null) {
            trailing()
        }
    }
}

/**
 * The header of the Add tab (1.0.0 part J, `Top Bar (J)`, build/keep/v1.0.0/spec-J.md 2.9): the title alone, with no Back
 * and no action. It hugs its title: 48 high at the usual text size (12, the title, 12), taller with larger text. Screen
 * readers announce it as a heading, as [TopBar]'s.
 *
 * @param title name of the screen, on one line.
 * @param modifier outer modifier. The bar always fills the width it is given.
 * @param spoken what screen readers say for [title] when it is more than what is written.
 */
@Composable
fun TitleBar(title: String, modifier: Modifier = Modifier, spoken: String = title) {
    AppText(
        text = title,
        style = AppTheme.type.headingM,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Space.s16, vertical = Space.s12)
            .semantics {
                heading()
                if (spoken != title) contentDescription = spoken
            },
        color = AppTheme.colors.textPrimary,
        maxLines = 1,
    )
}

/**
 * What a screen reader says for a title with a currency Tag (1.0.0, spec-G.md "Accessibility names"): "Activity, US
 * dollars" for [title] "Activity" and [currencyTag] "USD".
 */
@Composable
internal fun currencyHeading(title: String, currencyTag: String): String =
    stringResource(R.string.currency_title_with_tag, title, CurrencyInfo.of(currencyTag).namePlural)

/**
 * The round back button: a 40dp circle with the arrow, inside a 48dp touch area.
 *
 * @param description what a screen reader says for the button.
 * @param onClick called when the button is tapped.
 */
@Composable
private fun TopBarBackButton(description: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .touchOverhang(horizontal = TopBarBackOverhang, vertical = TopBarBackOverhang)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(TopBarBackOverhang),
    ) {
        Box(
            modifier = Modifier
                .size(TopBarBackCircle)
                .clip(CircleShape)
                .background(AppTheme.colors.bgSurfaceRaised)
                .indication(interactionSource, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            TintedIcon(id = R.drawable.ic_back, size = TopBarBackIcon, tint = AppTheme.colors.textPrimary)
        }
    }
}

/**
 * The action on the right of the bar: its word, or a line icon, a gap of 8 and the word (Top Bar Action (icon)),
 * both `color/text/brand`. The content sits where the design puts it; one touch area around it is at least 48dp in
 * both directions (117 x 48 for "Statistics" with its icon), and a press lays the flat overlay over that area as a
 * pill. The icon has no description, so screen readers read the word once.
 *
 * @param label text of the action.
 * @param icon line icon before the text; null for none.
 * @param onClick called when the action is tapped.
 */
@Composable
private fun TopBarAction(label: String, @DrawableRes icon: Int?, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .touchOverhang(horizontal = TopBarActionOverhangX, vertical = TopBarActionOverhangY)
            .defaultMinSize(minWidth = TopBarTouchTarget, minHeight = TopBarTouchTarget)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .clip(RoundedCornerShape(Radius.full))
            .indication(interactionSource, LocalIndication.current)
            .padding(horizontal = TopBarActionOverhangX, vertical = TopBarActionOverhangY),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(TopBarActionIconGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                TintedIcon(id = icon, size = TopBarActionIcon, tint = AppTheme.colors.textBrand)
            }
            AppText(
                text = label,
                style = AppTheme.type.bodyMStrong,
                color = AppTheme.colors.textBrand,
                maxLines = 1,
            )
        }
    }
}
