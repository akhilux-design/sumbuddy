package com.expenses.app.ui.screens.paynotif

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.StickerTile
import com.expenses.app.ui.components.StickerTone
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.SurfaceCardStyle
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.screens.onboarding.OnboardingBody
import com.expenses.app.ui.screens.onboarding.OnboardingHeadline
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/** The alert icon at the start of A 09's line (Warning Line, Style=Line). */
private val WarningIconSize = Space.s20

/**
 * Payment notifications' intro (design/spec/v1.0.0 A 02, A 20 at the end of the page, A 21 from 1 January, A 09 with
 * access taken away; build/keep/v1.0.0/spec.md part A): what the feature reads and keeps, then Android's Notification
 * access. Built as the onboarding screens are: the top bar, the sticker, the Experimental tag, the headline, the body,
 * three Info Rows and the note box of Privacy promise; the buttons stay at the bottom while the body scrolls.
 *
 * @param state what to show.
 * @param onEvent receives "Allow notification access" and "Not now" (also the top bar's back).
 * @param modifier layout changes from the caller.
 * @param scrollState where the page is scrolled to; previews pass one at its end (A 20).
 */
@Composable
fun PayNotifIntroScreen(
    state: PayNotifIntroUiState,
    onEvent: (PayNotifIntroEvent) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val appName = stringResource(R.string.app_name)
    PayNotifFrame(
        onBack = { onEvent(PayNotifIntroEvent.NotNow) },
        scrollState = scrollState,
        modifier = modifier,
        footer = {
            if (state.accessOff) AccessOffLine(text = stringResource(R.string.paynotif_intro_access_off))
            AppButton(
                label = stringResource(R.string.paynotif_intro_allow),
                onClick = { onEvent(PayNotifIntroEvent.Allow) },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.paynotif_intro_not_now),
                onClick = { onEvent(PayNotifIntroEvent.NotNow) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        StickerTile(icon = AppIcon.Bell, tone = StickerTone.Brand)
        Tag(label = stringResource(R.string.paynotif_experimental), tone = TagTone.Purple)
        OnboardingHeadline(text = stringResource(R.string.paynotif_intro_title))
        val body = if (state.sinceJanuary) R.string.paynotif_intro_body_since_january else R.string.paynotif_intro_body_from_january
        OnboardingBody(text = stringResource(body, appName))
        InfoRow(
            title = stringResource(R.string.paynotif_intro_emails_title),
            subtitle = stringResource(R.string.paynotif_intro_emails_body),
            icon = AppIcon.Mail,
        )
        InfoRow(
            title = stringResource(R.string.paynotif_intro_apps_title),
            subtitle = stringResource(R.string.paynotif_intro_apps_body),
            icon = AppIcon.Phone,
        )
        InfoRow(
            title = stringResource(R.string.paynotif_intro_phone_title),
            subtitle = stringResource(R.string.paynotif_intro_phone_body),
            icon = AppIcon.Lock,
        )
        SurfaceCard(style = SurfaceCardStyle.Note) {
            AppText(
                text = stringResource(R.string.paynotif_intro_note, appName),
                style = AppTheme.type.caption,
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.textSecondary,
            )
        }
    }
}

/**
 * A 09's line above the buttons (Warning Line, Style=Line): the 20 alert icon and Body/M, both `color/text/warning`.
 * The words say it, not the colour. Screen readers read it when it appears.
 */
@Composable
private fun AccessOffLine(text: String) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        LineIcon(icon = AppIcon.Alert, size = WarningIconSize, tint = colors.textWarning)
        AppText(text = text, style = AppTheme.type.bodyM, modifier = Modifier.weight(1f), color = colors.textWarning)
    }
}
