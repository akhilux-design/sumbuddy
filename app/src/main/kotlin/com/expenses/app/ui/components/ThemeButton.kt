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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.FadeThroughContent
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics

/** The button's touch area and place in the layout, as the component's frame. */
private val ThemeButtonTouchTarget = 48.dp

/** Diameter of the round face inside it. */
private val ThemeButtonCircle = 40.dp

/** Size of the line icon on the face. */
private val ThemeButtonIcon = 20.dp

/**
 * The round theme button at the end of the You profile row (v0.3.3, component Theme Button): a 40dp circle on
 * `color/bg/surface-raised` with a 20dp line icon in `color/text/primary`, centred in a 48dp touch area that is also
 * its place in the layout. It shows the theme a tap switches to: the sun while the Dark theme is on (Showing=Dark,
 * "Switch to light theme"), the moon while the Light theme is on (Showing=Light, "Switch to dark theme"). The icon's
 * shape and the spoken name tell the state, never the colour. A press shows the flat pressed overlay on the circle,
 * a tap plays `haptic/selection` (the theme is a choice, like Me | Family), and the new icon fades through
 * (`design/spec/motion.md`, "Fade-through").
 *
 * @param darkOn true while the Dark theme is on.
 * @param onSwitch called with the theme to switch to: true for Dark, false for Light.
 * @param modifier outer modifier.
 */
@Composable
fun ThemeButton(darkOn: Boolean, onSwitch: (toDark: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalAppHaptics.current
    val description = stringResource(if (darkOn) R.string.you_theme_to_light else R.string.you_theme_to_dark)
    Box(
        modifier = modifier
            .size(ThemeButtonTouchTarget)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) {
                haptics.selection()
                onSwitch(!darkOn)
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ThemeButtonCircle)
                .clip(CircleShape)
                .background(AppTheme.colors.bgSurfaceRaised)
                .indication(interactionSource, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            FadeThroughContent(targetState = darkOn, contentAlignment = Alignment.Center) { dark ->
                LineIcon(
                    icon = if (dark) AppIcon.Sun else AppIcon.Moon,
                    size = ThemeButtonIcon,
                    tint = AppTheme.colors.textPrimary,
                )
            }
        }
    }
}
