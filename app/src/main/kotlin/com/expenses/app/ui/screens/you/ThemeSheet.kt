package com.expenses.app.ui.screens.you

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.data.settings.ThemeChoice
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.ArtIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** A choice of the Theme sheet: 64 high (v0.3.3 85). */
private val ChoiceHeight = 64.dp

/** The 3D icon at the start of a choice. */
private val ChoiceIconSize = 40.dp

/** The tick at the end of the chosen line. */
private val ChoiceTickSize = 24.dp

/** The choices in the order the sheet lists them (v0.3.3 85): Light, Dark, Match the phone. */
internal val ThemeSheetChoices: List<ThemeChoice> = listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.SYSTEM)

/** The name of this choice in the Theme sheet, also read with the round button: "Light", "Dark", "Match the phone". */
@get:StringRes
internal val ThemeChoice.label: Int
    get() = when (this) {
        ThemeChoice.LIGHT -> R.string.you_theme_light
        ThemeChoice.DARK -> R.string.you_theme_dark
        ThemeChoice.SYSTEM -> R.string.you_theme_match_phone
    }

/** The 3D icon of this choice: the sun, the moon, the phone. */
private val ThemeChoice.icon: AppIcon
    get() = when (this) {
        ThemeChoice.LIGHT -> AppIcon.Sun
        ThemeChoice.DARK -> AppIcon.Moon
        ThemeChoice.SYSTEM -> AppIcon.Phone
    }

/**
 * The Theme sheet the round button on You opens (v0.3.3 85, 86, 157; owner round two, 28 Nov), styled like "Show
 * statistics for": Light, Dark and Match the phone, each with its 3D icon, 4 apart, and a tick on the [chosen] one. The
 * tick is not the only sign: each line is a radio button, read as selected or not. A tap on another choice plays
 * `haptic/selection`, applies it at once (the app recomposes in the new theme in place) and closes the sheet; a tap on
 * the chosen one only closes it. The sheet is the same signed in or out.
 *
 * @param chosen the choice in the settings now; Match the phone after the update and on a new install.
 * @param onEvent gets [YouEvent.ChooseTheme] or [YouEvent.CloseTheme].
 * @param overlay the [com.expenses.app.ui.motion.AnimatedOverlay] scope the sheet is shown in.
 */
@Composable
internal fun ThemeSheet(chosen: ThemeChoice, onEvent: (YouEvent) -> Unit, overlay: OverlayScope) {
    val haptics = LocalAppHaptics.current
    BottomSheet(
        title = stringResource(R.string.you_theme_sheet_title),
        onDismiss = { onEvent(YouEvent.CloseTheme) },
        overlay = overlay,
    ) {
        Column(modifier = Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.s4)) {
            ThemeSheetChoices.forEach { choice ->
                val selected = choice == chosen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ChoiceHeight)
                        .clip(RoundedCornerShape(Radius.lg))
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = overlay.guard {
                                if (!selected) haptics.selection()
                                onEvent(if (selected) YouEvent.CloseTheme else YouEvent.ChooseTheme(choice))
                            },
                        )
                        .padding(horizontal = Space.s12, vertical = Space.s8),
                    horizontalArrangement = Arrangement.spacedBy(Space.s16),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtIcon(icon = choice.icon, size = ChoiceIconSize)
                    AppText(
                        text = stringResource(choice.label),
                        style = AppTheme.type.bodyL,
                        color = AppTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                    if (selected) LineIcon(icon = AppIcon.Check, size = ChoiceTickSize, tint = AppTheme.colors.textPrimary)
                }
            }
        }
    }
}
