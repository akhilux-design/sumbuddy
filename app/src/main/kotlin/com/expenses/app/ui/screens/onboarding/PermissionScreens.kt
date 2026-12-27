package com.expenses.app.ui.screens.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.StickerTile
import com.expenses.app.ui.components.StickerTone
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.SurfaceCardStyle
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.ArtIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/**
 * How far the Privacy promise headline may run into the body's 16dp end padding.
 *
 * The design sets "Your messages never leave this phone" in two lines in its 328dp text box, the first line 320dp
 * long. The box, the padding and the `Display/L` style are the same here, but Bricolage Grotesque as the phone gets it
 * from Google Fonts sets display text about 2.6% wider than Figma does (measured on the captures of 05 and 07: "Your
 * messages" 153dp against 149, "Know the moment" 280 against 273; DM Sans body text matches within half a percent).
 * The first line then needs about 330dp and "never" wrapped to a third line. 8dp more (336 ≈ 328 × 1.026) gives the
 * design's two lines without touching the text style.
 */
private val HeadlineOverhang = Space.s8

/**
 * Measures the content [extra] wider than the space it is given and lets it run that far past its end edge, into the
 * padding after it; the layout around it does not move.
 */
private fun Modifier.overhangEnd(extra: Dp): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }
    val extraPx = extra.roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extraPx))
    val width = constraints.constrainWidth(placeable.width)
    layout(width, placeable.height) {
        // placeRelative keeps the start edge in place: in right-to-left layouts the extra runs past the left edge.
        placeable.placeRelative(0, 0)
    }
}

/**
 * Privacy promise (design 01-onboarding/05-privacy-promise): what happens to the person's messages, shown before
 * Android's SMS dialog. Allow SMS access opens the real system dialog over this screen (the design's
 * 06-sms-permission-prompt is only a drawing of it).
 *
 * @param onAllow called by Allow SMS access.
 * @param onTypeByHand called by "Not now, I'll type them in".
 * @param modifier layout changes from the caller.
 */
@Composable
fun PrivacyPromiseScreen(onAllow: () -> Unit, onTypeByHand: () -> Unit, modifier: Modifier = Modifier) {
    // "Not now, I'll type them in" lies where Continue of Your name was, and ends set-up.
    val buttonsWork = buttonsWork(page = Unit)
    OnboardingFrame(
        modifier = modifier,
        bodyPadding = PaddingValues(Space.s16),
        footer = {
            AppButton(
                label = stringResource(R.string.onboarding_privacy_allow),
                onClick = { if (buttonsWork) onAllow() },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.onboarding_type_by_hand),
                onClick = { if (buttonsWork) onTypeByHand() },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        StickerTile(icon = AppIcon.Lock, tone = StickerTone.Brand)
        OnboardingHeadline(
            text = stringResource(R.string.onboarding_privacy_title),
            modifier = Modifier.overhangEnd(HeadlineOverhang),
        )
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            InfoRow(
                title = stringResource(R.string.onboarding_privacy_phone_title),
                subtitle = stringResource(R.string.onboarding_privacy_phone_body),
                icon = AppIcon.Phone,
            )
            InfoRow(
                title = stringResource(R.string.onboarding_privacy_bank_title),
                subtitle = stringResource(R.string.onboarding_privacy_bank_body),
                icon = AppIcon.Bank,
            )
            InfoRow(
                title = stringResource(R.string.onboarding_privacy_code_title),
                subtitle = stringResource(R.string.onboarding_privacy_code_body),
                icon = AppIcon.Eye,
            )
            // Not a link (D26): leaving onboarding for a browser is not wanted; You has See the code.
            InfoRow(
                title = stringResource(R.string.onboarding_privacy_source_title),
                subtitle = stringResource(R.string.onboarding_privacy_source_body),
                icon = AppIcon.Receipt,
            )
        }
        SurfaceCard(style = SurfaceCardStyle.Note) {
            AppText(
                text = stringResource(R.string.onboarding_privacy_note),
                style = AppTheme.type.caption,
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.textSecondary,
            )
        }
    }
}

/**
 * SMS access blocked: shown instead of the system dialog when Android will not ask again. It sends the person to
 * the app's page in Settings; the route moves on by itself once access is on. Built from the Privacy promise
 * layout, since the design has no screen for this case.
 *
 * @param onOpenSettings called by Open Settings.
 * @param onTypeByHand called by "Not now, I'll type them in".
 * @param modifier layout changes from the caller.
 */
@Composable
fun SmsBlockedScreen(onOpenSettings: () -> Unit, onTypeByHand: () -> Unit, modifier: Modifier = Modifier) {
    OnboardingFrame(
        modifier = modifier,
        bodyPadding = PaddingValues(Space.s16),
        footer = {
            AppButton(
                label = stringResource(R.string.onboarding_sms_blocked_open_settings),
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.onboarding_type_by_hand),
                onClick = onTypeByHand,
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        StickerTile(icon = AppIcon.Message, tone = StickerTone.Brand)
        OnboardingHeadline(text = stringResource(R.string.onboarding_sms_blocked_title))
        OnboardingBody(text = stringResource(R.string.onboarding_sms_blocked_body))
    }
}

/**
 * Allow notifications (design 01-onboarding/07-allow-notifications), shown on Android 13 and later only. Allow
 * notifications opens the system dialog; either answer moves on.
 *
 * @param onAllow called by Allow notifications.
 * @param onNotNow called by Not now.
 * @param modifier layout changes from the caller.
 */
@Composable
fun AllowNotificationsScreen(onAllow: () -> Unit, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
    OnboardingFrame(
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.onboarding_notifications_allow),
                onClick = onAllow,
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.onboarding_not_now),
                onClick = onNotNow,
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        StickerTile(icon = AppIcon.Bell, tone = StickerTone.Brand)
        OnboardingHeadline(text = stringResource(R.string.onboarding_notifications_title))
        OnboardingBody(
            text = stringResource(R.string.onboarding_notifications_body, stringResource(R.string.app_name)),
        )
        InfoRow(
            title = stringResource(R.string.onboarding_notifications_payment_title),
            subtitle = stringResource(R.string.onboarding_notifications_payment_body),
            icon = AppIcon.Cash,
        )
        InfoRow(
            title = stringResource(R.string.onboarding_notifications_bills_title),
            subtitle = stringResource(R.string.onboarding_notifications_bills_body),
            icon = AppIcon.Clock,
        )
        InfoRow(
            title = stringResource(R.string.onboarding_notifications_nothing_title),
            subtitle = stringResource(R.string.onboarding_notifications_nothing_body),
            icon = AppIcon.BellOff,
        )
    }
}

/** The App info picture's rows: the page title with the three dots, and the menu item (C 50, 32 high each). */
private val AppInfoPictureRowHeight = Space.s32

/** The ring round the three dots in the App info picture, and its outline and the menu item's outline. */
private val AppInfoRingSize = Space.s32
private val AppInfoOutline = Space.s2

/** The three dots: 4 across, 7 apart from centre to centre (C 50's picture). */
private val AppInfoDotSize = Space.s4
private val AppInfoDotStep = 7.dp

/** The pointer at the end of the menu item. */
private val AppInfoPointerSize = Space.s20

/** The menu item's space before its words and after the pointer, as measured on C 50's picture (218 wide). */
private val AppInfoItemPaddingStart = 14.dp
private val AppInfoItemPaddingEnd = 10.dp

/** The alert icon at the start of C 52's warning line (Warning Line, Style=Line). */
private val WarningIconSize = Space.s20

/**
 * "One more step" (design/spec/README.md C 50 to C 56; spec.md b8): Android locked SMS access or
 * notification access because the app was installed from a downloaded file, and the person must allow restricted
 * settings in App info once. A small picture of App info beside the sticker tile shows where the three dots and the
 * menu item are (the screen reader skips it: the steps say the same); then the headline, the body and three steps.
 * The first step opens App info too.
 *
 * The main button follows [step]: "Open App info" ([RestrictedHelpStep.Steps]); back from App info it asks again,
 * "Allow SMS access" or "Allow notification access" ([RestrictedHelpStep.BackFromAppInfo]); after a second no it is
 * "Open App info" again under the warning line ([RestrictedHelpStep.StillOff], C 52), and the warning takes the
 * body's place, so the three steps show whole above it.
 *
 * @param kind SMS in onboarding (no top bar, "Not now, I'll type them in"), SMS later (Top Bar "SMS auto-tracking"),
 * or notification access (Top Bar "Payment notifications").
 * @param step where the person is in the steps.
 * @param onOpenAppInfo called by "Open App info" and by the first step: opens the app's page in Settings.
 * @param onAllow called by the main button back from App info: asks Android again.
 * @param onNotNow called by the Ghost button.
 * @param modifier layout changes from the caller.
 * @param onBack called by the top bar's back button; not used in onboarding, which has no top bar.
 */
@Composable
fun RestrictedHelpScreen(
    kind: RestrictedHelpKind,
    step: RestrictedHelpStep,
    onOpenAppInfo: () -> Unit,
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val sms = kind != RestrictedHelpKind.NotificationAccess
    val appName = stringResource(R.string.app_name)
    val menuItem = stringResource(R.string.restricted_menu_item)
    val openAppInfo = stringResource(R.string.restricted_open_app_info)
    val allow = stringResource(if (sms) R.string.onboarding_privacy_allow else R.string.restricted_notification_allow)
    val asksAgain = step == RestrictedHelpStep.BackFromAppInfo
    val topBarTitle = when (kind) {
        RestrictedHelpKind.SmsOnboarding -> null
        RestrictedHelpKind.SmsLater -> R.string.you_sms_tracking_title
        RestrictedHelpKind.NotificationAccess -> R.string.restricted_notification_top_bar
    }
    OnboardingFrame(
        modifier = modifier,
        topBar = topBarTitle?.let { title -> { TopBar(title = stringResource(title), onBack = onBack) } },
        // Under a top bar the body starts 8 below it (C 53, C 55); without one, 16 below the status bar (C 50).
        bodyPadding = if (topBarTitle == null) {
            PaddingValues(Space.s16)
        } else {
            PaddingValues(start = Space.s16, top = Space.s8, end = Space.s16, bottom = Space.s16)
        },
        footer = {
            if (step == RestrictedHelpStep.StillOff) {
                WarningLine(text = stringResource(R.string.restricted_sms_still_off, menuItem))
            }
            AppButton(
                label = if (asksAgain) allow else openAppInfo,
                onClick = if (asksAgain) onAllow else onOpenAppInfo,
                modifier = Modifier.fillMaxWidth(),
            )
            val notNow = if (kind == RestrictedHelpKind.SmsOnboarding) {
                R.string.onboarding_type_by_hand
            } else {
                R.string.onboarding_not_now
            }
            AppButton(
                label = stringResource(notNow),
                onClick = onNotNow,
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s12)) {
            StickerTile(icon = if (sms) AppIcon.Message else AppIcon.Bell, tone = StickerTone.Brand)
            AppInfoPicture(
                pageTitle = stringResource(R.string.restricted_app_info),
                menuItem = menuItem,
                modifier = Modifier.weight(1f),
            )
        }
        OnboardingHeadline(
            text = stringResource(if (sms) R.string.restricted_sms_title else R.string.restricted_notification_title),
        )
        // C 52: after a second no the warning above the buttons takes the paragraph's place (read twice by now), so
        // all three steps show at rest.
        if (step != RestrictedHelpStep.StillOff) {
            OnboardingBody(
                text = stringResource(if (sms) R.string.restricted_sms_body else R.string.restricted_notification_body),
            )
        }
        InfoRow(
            title = openAppInfo,
            subtitle = if (sms) {
                stringResource(R.string.restricted_sms_step_open_body, appName)
            } else {
                stringResource(R.string.restricted_notification_step_open_body)
            },
            icon = AppIcon.Pointer,
            onClick = onOpenAppInfo,
            opens = true,
        )
        InfoRow(
            title = stringResource(R.string.restricted_step_menu_title, menuItem),
            subtitle = if (sms) {
                stringResource(R.string.restricted_sms_step_menu_body)
            } else {
                stringResource(R.string.restricted_notification_step_menu_body, appName)
            },
            icon = AppIcon.Lock,
        )
        InfoRow(
            title = stringResource(R.string.restricted_step_back_title, allow),
            subtitle = if (sms) {
                stringResource(R.string.restricted_sms_step_back_body)
            } else {
                stringResource(R.string.restricted_notification_step_back_body, appName)
            },
            icon = AppIcon.CheckCircle,
        )
    }
}

/**
 * The small picture of App info beside the sticker tile (component "App Info Picture", C 50): the page title, the three
 * dots ringed at the top right, and the menu item outlined with the pointer at its end. It only shows where to tap, so
 * the screen reader skips it. At large font sizes the menu item wraps.
 *
 * @param pageTitle "App info", as Android names the page.
 * @param menuItem "Allow restricted settings", as Android names the item.
 * @param modifier layout changes from the caller.
 */
@Composable
private fun AppInfoPicture(pageTitle: String, menuItem: String, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val itemShape = RoundedCornerShape(Radius.md)
    Column(
        modifier = modifier
            .clearAndSetSemantics {}
            .background(colors.bgSurfaceRaised, RoundedCornerShape(Radius.lg))
            .padding(horizontal = Space.s8, vertical = Space.s4),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = AppInfoPictureRowHeight),
            horizontalArrangement = Arrangement.spacedBy(Space.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppText(
                text = pageTitle,
                style = AppTheme.type.bodyMStrong,
                modifier = Modifier.weight(1f).padding(start = Space.s8),
                color = colors.textPrimary,
            )
            ThreeDotsRing()
        }
        Row(
            modifier = Modifier.align(Alignment.End)
                .background(colors.bgOnRaised, itemShape)
                .border(AppInfoOutline, colors.brandPrimary, itemShape)
                .heightIn(min = AppInfoPictureRowHeight)
                .padding(start = AppInfoItemPaddingStart, top = Space.s4, end = AppInfoItemPaddingEnd, bottom = Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppText(
                text = menuItem,
                style = AppTheme.type.bodyMStrong,
                modifier = Modifier.weight(1f, fill = false),
                color = colors.textPrimary,
            )
            ArtIcon(icon = AppIcon.Pointer, size = AppInfoPointerSize)
        }
    }
}

/** Android's three dots (More) in a ring, as the App info picture draws them. */
@Composable
private fun ThreeDotsRing() {
    val colors = AppTheme.colors
    val dotColor = colors.textPrimary
    Box(
        modifier = Modifier
            .size(AppInfoRingSize)
            .background(colors.brandSoft, CircleShape)
            .border(AppInfoOutline, colors.brandPrimary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = AppInfoDotSize, height = AppInfoDotSize + AppInfoDotStep * 2)) {
            val radius = AppInfoDotSize.toPx() / 2
            val step = AppInfoDotStep.toPx()
            repeat(3) { index ->
                drawCircle(color = dotColor, radius = radius, center = Offset(size.width / 2, radius + step * index))
            }
        }
    }
}

/**
 * A warning in words with the alert icon before it, in `color/text/warning` (component "Warning Line", Style=Line):
 * `Body/M`, wrapping, the icon at the first line. Read out when it appears.
 *
 * @param text the warning.
 * @param modifier layout changes from the caller.
 */
@Composable
private fun WarningLine(text: String, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        LineIcon(icon = AppIcon.Alert, size = WarningIconSize, tint = colors.textWarning)
        AppText(text = text, style = AppTheme.type.bodyM, modifier = Modifier.weight(1f), color = colors.textWarning)
    }
}
