package com.expenses.app.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.icons.TintedIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** The pill's outline, drawn inside it. */
private val PickerStrokeWidth = 1.5.dp

/** The icon at the start of the pill. */
private val PickerIconSize = 20.dp

/** The chevron's frame. */
private val PickerChevronSize = 24.dp

/** A label wider than this ends in "…" (v0.3.3 Scope Picker: "A name over 112 wide ends in …"). */
private val PickerLabelMaxWidth = 112.dp

/** How far the touch area reaches above and below the 40dp pill: 4 + 40 + 4 = 48. */
private val PickerTouchOverhang = 4.dp

/**
 * The v0.3.3 Scope Picker: who Statistics is for, in the Top Bar's Action slot ("Me", "Family", or a group's or friend's
 * name), opening "Show statistics for". A 40dp pill on `color/bg/surface-raised` with a 1.5 `color/border/subtle`
 * outline: the line icon (`user` for Me, `users` for anyone shared), the label in Body/M Strong, cut with "…" past
 * 112dp, and a down chevron in `color/text/secondary`. Its touch area reaches 48dp high; while pressed it shows the flat
 * overlay. Screen readers read it as a button with [description].
 *
 * @param label who it is for.
 * @param shared false for Me (the `user` icon), true for Family, a group or a friend (`users`).
 * @param description what screen readers say, for example "Statistics for Me. Change".
 * @param onClick opens the sheet.
 * @param modifier outer modifier.
 */
@Composable
fun ScopePickerButton(
    label: String,
    shared: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(Radius.full)
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .touchOverhang(horizontal = Space.s0, vertical = PickerTouchOverhang)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(vertical = PickerTouchOverhang)
            .clip(shape)
            .background(colors.bgSurfaceRaised)
            .border(PickerStrokeWidth, colors.borderSubtle, shape)
            .indication(source, LocalIndication.current)
            .padding(start = Space.s12, top = Space.s8, end = Space.s8, bottom = Space.s8),
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(icon = if (shared) AppIcon.Users else AppIcon.User, size = PickerIconSize, tint = colors.textPrimary)
        AppText(
            text = label,
            style = AppTheme.type.bodyMStrong,
            modifier = Modifier.widthIn(max = PickerLabelMaxWidth),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TintedIcon(id = R.drawable.ic_chevron_down, size = PickerChevronSize, tint = colors.textSecondary)
    }
}
