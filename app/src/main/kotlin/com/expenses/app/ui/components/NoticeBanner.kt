package com.expenses.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.core.RaisedSurface
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.TintedIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** Width of the yellow outline. Figma counts it as layout, inside the 12 padding. */
private val NoticeBorderWidth = 2.dp

/** The chevron's frame at the end ("Chevron right", 24). */
private val NoticeChevronSize = 24.dp

/**
 * The Notice Banner (design/spec/README.md Group/01, `1178:120691`; D 70, D 71, D 74, D 75, D 77): the look of Home's
 * yellow note cards (radius 24, `color/bg/surface-raised` with the 2 `color/accent/yellow` outline and the yellow edge
 * under it) in one row: an Info Row with a 3D icon, the [title] and the [subtitle], and a chevron 8 after it, inside 12
 * padding. The whole banner is one button that opens what it announces; it presses like the app's other raised
 * surfaces. At a large font size the words wrap and the icon and the chevron stay centred.
 *
 * Screen readers read it as one button with [description] (the note's "Heads up. Fewer SMS for small payments. ₹500 or
 * less, from January.").
 *
 * @param title the first line, in Title.
 * @param subtitle the line under it, in Body/M.
 * @param icon the 3D icon at the start.
 * @param description what screen readers say for the whole banner.
 * @param onClick called by a tap anywhere on the banner.
 * @param modifier layout changes from the caller.
 */
@Composable
fun NoticeBanner(
    title: String,
    subtitle: String,
    icon: AppIcon,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RaisedSurface(
        faceColor = AppTheme.colors.bgSurfaceRaised,
        edgeColor = AppTheme.colors.accentYellowEdge,
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    onClick()
                    true
                }
            },
        cornerRadius = Radius.xl,
        border = BorderStroke(NoticeBorderWidth, AppTheme.colors.accentYellow),
        onClick = onClick,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Space.s12 + NoticeBorderWidth),
            horizontalArrangement = Arrangement.spacedBy(Space.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InfoRow(title = title, subtitle = subtitle, icon = icon, modifier = Modifier.weight(1f))
            TintedIcon(id = R.drawable.ic_chevron_end, size = NoticeChevronSize, tint = AppTheme.colors.textSecondary)
        }
    }
}
