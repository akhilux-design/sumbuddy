package com.expenses.app.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.theme.AppTheme

/** The button's touch area and place in the layout (the design's 48 frame). */
private val RoundIconButtonTouchTarget = 48.dp

/** Diameter of the round face inside it. */
private val RoundIconButtonCircle = 40.dp

/** Size of the line icon on the face. */
private val RoundIconButtonIcon = 20.dp

/**
 * A round button with a line icon, as the search button beside "+ Add" on Activity (v0.3.3 73, "Search payments"):
 * a 40dp circle on `color/bg/surface-raised` with a 20dp line icon in `color/text/primary`, centred in a 48dp touch
 * area that is also its place in the layout. A press shows the flat pressed overlay on the circle. It has no text, so
 * [description] is what screen readers say.
 *
 * @param icon the line icon on the face.
 * @param description what the button does, for screen readers ("Search payments").
 * @param onClick called when the button is tapped.
 * @param modifier outer modifier.
 */
@Composable
fun RoundIconButton(icon: AppIcon, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(RoundIconButtonTouchTarget)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(RoundIconButtonCircle)
                .clip(CircleShape)
                .background(AppTheme.colors.bgSurfaceRaised)
                .indication(interactionSource, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(icon = icon, size = RoundIconButtonIcon, tint = AppTheme.colors.textPrimary)
        }
    }
}
