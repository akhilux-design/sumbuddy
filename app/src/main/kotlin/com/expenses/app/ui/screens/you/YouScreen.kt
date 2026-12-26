package com.expenses.app.ui.screens.you

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.settings.ThemeChoice
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppSwitch
import com.expenses.app.ui.components.Avatar
import com.expenses.app.ui.components.Banner
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.LocalSelfPhoto
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.ThemeButton
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.IconBubble
import com.expenses.app.ui.components.touchOverhang
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.formatCount
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.icons.TintedIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.screens.currency.CurrencySheet
import com.expenses.app.ui.screens.currency.CurrencySheetEvent
import com.expenses.app.ui.screens.currency.CurrencySheetUiState
import com.expenses.app.ui.screens.currency.openOn
import com.expenses.app.ui.screens.currency.title
import com.expenses.app.ui.screens.paynotif.PayNotifStatus
import com.expenses.app.ui.shell.TabOverlay
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Diameter of the avatar at the top of the You tab. */
private val ProfileAvatarSize = 56.dp

/**
 * The You tab (design 04-you/00-you; 06-you-not-signed-in; v0.3.3 32-you, 33, 34): the person's name and whether they
 * are signed in with the round theme button at the end of that row, then the tracking settings and what was read on
 * this phone. Signed in, the name opens Account; signed out, the "Sign in with Google" card under it opens Sign in.
 * Under PRIVACY, "See the code" opens the public repository in the browser; under MORE, "Quick add" opens the Quick add
 * sheet (design/spec/README.md B 34 to B 39), "Import from Splitwise" opens the import (04-you/00) and "App version"
 * opens App update (v0.3.3 58, 59). While a newer version is known, a banner
 * above the profile row says so (57). You has no THEME section: the round button opens the Theme sheet (85, 86, 157).
 * Plus is left out (docs/product.md).
 * 1.0.0 part G (design/spec/README.md G 180, G 181; plan-1.0.md 2.2): CURRENCY comes right under the profile, after the
 * sign-in card while signed out (PL5, H 242), above TRACKING; its one row names the open currency and opens the Currency
 * sheet (G 182 to G 187), whose "Add a currency" opens Add a currency with the sheet kept under it.
 * The page draws only what is between the status bar and the bottom navigation, and scrolls; the Theme sheet and its
 * scrim cover the whole tab, the dock included ([TabOverlay]), and Back closes the sheet; so do the Quick add sheet and
 * the Currency sheet.
 *
 * @param state what to show; see [YouUiState].
 * @param modifier layout changes from the caller, applied to the scrolling column.
 * @param contentPadding the space to keep clear of the status bar (top) and the bottom navigation (bottom), as
 * given by the main scaffold. The list scrolls under the bottom navigation and ends above it.
 * @param onEvent called with what the person tapped; see [YouEvent].
 * @param scrollState the page's scroll position; previews pass one scrolled to MORE, as the design draws its sheets.
 * @param currencySheet 1.0.0 part G: what the Currency sheet shows while it is open over You (its own ViewModel's
 * state, `CurrencyViewModel`), else null.
 * @param onCurrencySheetEvent 1.0.0 part G: what the person did on the Currency sheet.
 */
@Composable
fun YouScreen(
    state: YouUiState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onEvent: (YouEvent) -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    currencySheet: CurrencySheetUiState? = null,
    onCurrencySheetEvent: (CurrencySheetEvent) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(
                start = Space.s16,
                end = Space.s16,
                top = contentPadding.calculateTopPadding() + Space.s8,
                bottom = contentPadding.calculateBottomPadding() + Space.s8,
            ),
        verticalArrangement = Arrangement.spacedBy(Space.s12),
    ) {
        state.update?.newVersion?.let { version ->
            UpdateBanner(version = version, onOpen = { onEvent(YouEvent.OpenAppUpdate) })
        }
        Profile(
            profile = state.profile,
            signedIn = state.signedIn,
            theme = state.theme,
            onOpenAccount = { onEvent(YouEvent.OpenAccount) },
            onOpenTheme = { onEvent(YouEvent.OpenTheme) },
        )
        if (!state.signedIn) {
            SurfaceCard {
                InfoRow(
                    title = stringResource(R.string.you_sign_in_title),
                    subtitle = stringResource(R.string.you_sign_in_body),
                    icon = AppIcon.User,
                    onClick = { onEvent(YouEvent.SignIn) },
                )
            }
        }
        // 1.0.0 part G (G 180, G 181, H 240, H 242): under the profile, after the sign-in card, above TRACKING.
        SectionLabel(text = stringResource(R.string.currency_you_section))
        CurrencySection(code = state.currency, onOpen = { onEvent(YouEvent.OpenCurrency) })
        SectionLabel(text = stringResource(R.string.you_section_tracking))
        TrackingSection(state = state, onEvent = onEvent)
        SectionLabel(text = stringResource(R.string.you_section_privacy))
        SurfaceCard {
            InfoRow(
                title = stringResource(R.string.you_what_we_read_title),
                subtitle = stringResource(
                    R.string.you_what_we_read_subtitle,
                    pluralStringResource(
                        R.plurals.you_what_we_read_messages,
                        state.messagesRead,
                        formatCount(state.messagesRead),
                    ),
                    state.messagesSent,
                ),
                icon = AppIcon.Eye,
                onClick = { onEvent(YouEvent.OpenWhatWeRead) },
            )
            InfoRow(
                title = stringResource(R.string.you_see_code_title),
                subtitle = stringResource(R.string.you_see_code_body),
                icon = AppIcon.Receipt,
                onClick = { onEvent(YouEvent.OpenSourceCode) },
            )
        }
        SectionLabel(text = stringResource(R.string.you_section_family))
        SurfaceCard {
            InfoRow(
                title = stringResource(R.string.you_family_title),
                subtitle = familySubtitle(state.family),
                icon = AppIcon.Users,
                onClick = { onEvent(YouEvent.OpenFamily) },
            )
        }
        SectionLabel(text = stringResource(R.string.you_section_more))
        SurfaceCard {
            // First in MORE, always there, signed in or not (design/spec/screens/04-you 24). 1.0.0 part E3 (spec-E.md b12,
            // E 148, H 241): "Lent and borrowed", both sides on its second line; it opens the side the line is about.
            InfoRow(
                title = stringResource(R.string.lend_you_title),
                subtitle = youLentLine(state.lent),
                icon = AppIcon.Cash,
                onClick = { onEvent(YouEvent.OpenLent(state.lent.opensOn)) },
            )
            // Second in MORE (design/spec/README.md B 34, B 39): opens the Quick add sheet. No chevron: no row here has one.
            InfoRow(
                title = stringResource(R.string.quickadd_title),
                subtitle = stringResource(
                    if (state.quickTileAdded) R.string.quickadd_you_subtitle_added else R.string.quickadd_you_subtitle,
                ),
                icon = AppIcon.Plus,
                onClick = { onEvent(YouEvent.OpenQuickAdd) },
            )
            InfoRow(
                title = stringResource(R.string.you_categories_title),
                subtitle = if (state.customCategoryCount == 0) {
                    stringResource(R.string.you_categories_body_none, Category.spending.size)
                } else {
                    stringResource(R.string.you_categories_body, Category.spending.size, state.customCategoryCount)
                },
                icon = AppIcon.Folder,
                onClick = { onEvent(YouEvent.OpenCategories) },
            )
            InfoRow(
                title = stringResource(R.string.you_import_title),
                subtitle = stringResource(R.string.you_import_body),
                icon = AppIcon.Repeat,
                onClick = { onEvent(YouEvent.OpenImport) },
            )
            state.update?.let { update ->
                InfoRow(
                    title = stringResource(R.string.update_you_version_title),
                    subtitle = when {
                        update.newVersion != null ->
                            stringResource(R.string.update_you_version_ready, update.installedName, update.newVersion)
                        !update.checksOn -> stringResource(R.string.update_you_version_not_checking, update.installedName)
                        !update.checked -> stringResource(R.string.update_you_version_not_checked, update.installedName)
                        else -> stringResource(R.string.update_you_version_up_to_date, update.installedName)
                    },
                    icon = AppIcon.Download,
                    onClick = { onEvent(YouEvent.OpenAppUpdate) },
                )
            }
        }
    }
    BackHandler(enabled = state.themeSheetOpen) { onEvent(YouEvent.CloseTheme) }
    BackHandler(enabled = state.quickAdd != null) { onEvent(YouEvent.CloseQuickAdd) }
    BackHandler(enabled = currencySheet != null) { onCurrencySheetEvent(CurrencySheetEvent.Close) }
    // One overlay per tab: the Theme sheet, the Quick add sheet (design/spec/README.md B 35 to B 38) and the Currency sheet
    // (G 182 to G 187) share it.
    TabOverlay(modal = state.themeSheetOpen || state.quickAdd != null || currencySheet != null) {
        // The tick reads the settings as they are now, so while the sheet leaves it moves to the choice just made.
        AnimatedOverlay(Unit.takeIf { state.themeSheetOpen }) {
            ThemeSheet(chosen = state.theme, onEvent = onEvent, overlay = this)
        }
        // The page it closed on stays drawn while it leaves.
        AnimatedOverlay(state.quickAdd) { page ->
            QuickAddSheet(page = page, onEvent = onEvent, overlay = this)
        }
        // The rows it closed on stay drawn while it leaves, and the tick follows the open currency as You reads it from
        // the settings (openCurrency, not the one its rows are read in), as the Theme sheet's does: it moves to the choice
        // just made once the settings have it (W8 review, BW8-2; the sheet's own state is read only while it is open).
        AnimatedOverlay(currencySheet) { sheet ->
            CurrencySheet(
                state = if (isLeaving) sheet.openOn(state.openCurrency) else sheet,
                onEvent = onCurrencySheetEvent,
                overlay = this,
            )
        }
    }
}

/**
 * The card under CURRENCY (1.0.0 part G, design/spec/README.md G 180, G 181, G 193): the 3D coins, "Currency" and the open
 * currency's name and mark, "Indian rupee (₹)" or "US dollar ($)", ending in a chevron, as it opens the Currency sheet.
 * At the largest text the title and the name wrap and the chevron stays centred on them (G 193). Screen readers hear
 * "Currency, Indian rupee, button": the name without its mark.
 *
 * @param code the open currency's ISO 4217 code.
 * @param onOpen opens the Currency sheet.
 */
@Composable
private fun CurrencySection(code: String, onOpen: () -> Unit) {
    val title = stringResource(R.string.currency_you_title)
    val spoken = stringResource(R.string.currency_you_spoken, title, CurrencyInfo.of(code).title)
    SurfaceCard {
        InfoRow(
            title = title,
            subtitle = currencyRowSubtitle(LocalResources.current, code),
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick {
                    onOpen()
                    true
                }
            },
            icon = AppIcon.Coins,
            onClick = onOpen,
            opens = true,
        )
    }
}

/**
 * The banner at the top of You while a newer version is known (v0.3.3 57): "Update available" / "SumBuddy 0.3.4" on
 * `color/accent/yellow-soft`, with a Secondary Medium "Update". The banner and its button both open App update; nothing
 * downloads from here. It has no close button: it goes when the update is installed or the check is turned off.
 */
@Composable
private fun UpdateBanner(version: String, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(Radius.lg)
    Banner(
        title = stringResource(R.string.update_banner_title),
        subtitle = stringResource(R.string.update_app_version, stringResource(R.string.app_name), version),
        icon = AppIcon.Download,
        modifier = Modifier.clip(shape).clickable(role = Role.Button, onClick = onOpen),
        action = {
            AppButton(
                label = stringResource(R.string.update_banner_action),
                onClick = onOpen,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        },
    )
}

/**
 * The profile row (v0.3.3, 32-you): the avatar with the name next to it and, under the name, "Signed in with Google" or
 * "Not signed in", then the round theme button at the end, 12dp after the name. Signed in, the avatar and the name open
 * Account (56dp tall, above the 48dp touch target); the theme button is outside that part and has its own touch area.
 * Without a name the avatar is left out and the name reads "You". A long name wraps to two lines (34-you-long-name) and
 * the button keeps its size, centred on the row.
 *
 * The button shows the theme in effect ([AppTheme]'s colours): the sun while Dark is on, the moon while Light is on. It
 * opens the Theme sheet and is read as "Theme" with the [theme] chosen there.
 */
@Composable
private fun Profile(
    profile: YouProfile,
    signedIn: Boolean,
    theme: ThemeChoice,
    onOpenAccount: () -> Unit,
    onOpenTheme: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val open = if (signedIn) Modifier.clickable(role = Role.Button, onClick = onOpenAccount) else Modifier
        Row(
            modifier = Modifier.weight(1f).then(open).semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(Space.s16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val name = profile.name
            if (name != null) {
                Avatar(
                    initial = name.take(1).uppercase(),
                    color = profile.avatarColor,
                    size = ProfileAvatarSize,
                    // The Google picture while signed in (35-you-picture); the initial otherwise (33, 38).
                    photo = if (signedIn) LocalSelfPhoto.current else null,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s0)) {
                AppText(
                    text = name ?: stringResource(R.string.you_profile_no_name),
                    style = AppTheme.type.headingL,
                    color = AppTheme.colors.textPrimary,
                    maxLines = PROFILE_NAME_LINES,
                )
                AppText(
                    text = stringResource(
                        if (signedIn) R.string.you_profile_signed_in else R.string.you_profile_signed_out,
                    ),
                    style = AppTheme.type.caption,
                    color = AppTheme.colors.textSecondary,
                )
            }
        }
        ThemeButton(darkOn = AppTheme.colors.isDark, chosen = stringResource(theme.label), onClick = onOpenTheme)
    }
}

/**
 * The Currency row's subtitle (G 180, G 181): the open currency's name for one and its mark, "Indian rupee (₹)", "US
 * dollar ($)"; a currency whose mark is its code shows the code, "UAE dirham (AED)".
 */
internal fun currencyRowSubtitle(resources: Resources, code: String): String {
    val info = CurrencyInfo.of(code)
    return resources.getString(R.string.currency_you_subtitle, info.title, info.mark.trim())
}

/** At most this many lines of the name; a longer one ends in an ellipsis, so the button and the row keep their place. */
private const val PROFILE_NAME_LINES = 2

/**
 * The rows under TRACKING, 8dp apart: SMS auto-tracking (the row opens Accounts and cards, its switch turns tracking on
 * or off), Payment notifications (1.0.0 part A: A 00, A 01, A 19; it opens its screen), Automatic reminders (the whole
 * row is the switch) and the tracking start date.
 */
@Composable
private fun TrackingSection(state: YouUiState, onEvent: (YouEvent) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        val smsTitle = stringResource(R.string.you_sms_tracking_title)
        SettingRow(
            title = smsTitle,
            subtitle = pluralStringResource(
                R.plurals.you_sms_tracking_subtitle,
                state.trackedAccountCount,
                state.trackedAccountCount,
            ),
            icon = AppIcon.Mail,
            onClick = { onEvent(YouEvent.OpenAccountsAndCards) },
            trailing = {
                AppSwitch(
                    checked = state.smsTrackingOn,
                    onCheckedChange = { onEvent(YouEvent.SetSmsTracking(it)) },
                    contentDescription = smsTitle,
                )
            },
        )
        PaymentNotificationsRow(state.paymentNotifications, onClick = { onEvent(YouEvent.OpenPaymentNotifications) })
        SettingRow(
            title = stringResource(R.string.you_reminders_title),
            subtitle = pluralStringResource(
                R.plurals.you_reminders_subtitle,
                state.reminderDaysBefore,
                state.reminderDaysBefore,
            ),
            icon = AppIcon.Clock,
            checked = state.remindersOn,
            onCheckedChange = { onEvent(YouEvent.SetReminders(it)) },
            trailing = { AppSwitch(checked = state.remindersOn, onCheckedChange = null) },
        )
        SurfaceCard {
            InfoRow(
                title = stringResource(R.string.you_start_date_title),
                subtitle = state.trackingStartDate?.let { formatDate(it) }
                    ?: stringResource(R.string.you_start_date_not_set),
                icon = AppIcon.Calendar,
                onClick = { onEvent(YouEvent.OpenTrackingStartDate) },
            )
        }
    }
}

/**
 * 1.0.0 part A's row under TRACKING (design/spec/README.md A 00, A 01, A 19), on its own card as the rows around it: the
 * 3D bell, "Payment notifications" and the feature's state in a few words ([payNotifStatusText]), with a chevron, as it
 * opens its screen. With Android's access taken away the state is a warning: the alert icon and "Needs access in
 * Android" in `color/text/warning` (A 19); the words say it, not the colour.
 */
@Composable
private fun PaymentNotificationsRow(status: PayNotifStatus, onClick: () -> Unit) {
    val title = stringResource(R.string.paynotif_top_bar)
    SurfaceCard {
        if (status == PayNotifStatus.NeedsAccess) {
            NeedsAccessRow(title = title, onClick = onClick)
        } else {
            InfoRow(title = title, subtitle = payNotifStatusText(status), icon = AppIcon.Bell, onClick = onClick, opens = true)
        }
    }
}

/** The words of payment notifications' state on You's row (spec.md b6): "Off", "On · 5 apps", "On · no apps found"... */
@Composable
internal fun payNotifStatusText(status: PayNotifStatus): String = when (status) {
    PayNotifStatus.Off -> stringResource(R.string.paynotif_status_off)
    is PayNotifStatus.On -> pluralStringResource(R.plurals.paynotif_status_on, status.apps, formatCount(status.apps))
    PayNotifStatus.NoAppsFound -> stringResource(R.string.paynotif_status_no_apps)
    PayNotifStatus.AllAppsOff -> stringResource(R.string.paynotif_status_all_off)
    PayNotifStatus.NeedsAccess -> stringResource(R.string.paynotif_status_needs_access)
}

/**
 * The row of A 19: an Info Row whose subtitle is the Warning Line (Style=Subtitle: the 16 alert line icon, 4 apart,
 * then Caption, both `color/text/warning`). As every Info Row that opens something, its touch area reaches 2 past the
 * 44 line above and below (48) and it ends in the 24 chevron.
 */
@Composable
private fun NeedsAccessRow(title: String, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .touchOverhang(horizontal = Space.s0, vertical = RowTouchOverhang)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = RowTouchOverhang)
            .indication(interactionSource, LocalIndication.current),
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Space.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBubble(icon = AppIcon.Bell)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                AppText(text = title, style = AppTheme.type.title, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s4)) {
                    LineIcon(icon = AppIcon.Alert, size = WarningSubtitleIconSize, tint = colors.textWarning)
                    AppText(
                        text = stringResource(R.string.paynotif_status_needs_access),
                        style = AppTheme.type.caption,
                        modifier = Modifier.weight(1f),
                        color = colors.textWarning,
                    )
                }
            }
        }
        TintedIcon(id = R.drawable.ic_chevron_end, size = ChevronSize, tint = colors.textSecondary)
    }
}

/** How far the row's touch area reaches past its 44 line above and below: 2 + 44 + 2 = 48, as an Info Row's. */
private val RowTouchOverhang = 2.dp

/** The alert icon of the Warning Line, Style=Subtitle (A 19). */
private val WarningSubtitleIconSize = 16.dp

/** The chevron at the end of a row that opens something (24). */
private val ChevronSize = 24.dp

/**
 * The FAMILY row's subtitle (04-you/00 and 06): "Share a monthly total with your partner", "Home · Arjun and Meera",
 * "Home · waiting for your partner" or "Home · just you".
 */
@Composable
private fun familySubtitle(family: YouFamily): String = when (family) {
    YouFamily.None -> stringResource(R.string.you_family_none)
    is YouFamily.Together -> stringResource(R.string.you_family_two, family.name, family.me, family.partner)
    is YouFamily.Waiting -> stringResource(R.string.you_family_waiting, family.name)
    is YouFamily.Alone -> stringResource(R.string.you_family_alone, family.name)
}

/**
 * MORE's "Lent and borrowed" second line (1.0.0 part E3, spec-E.md b12; design/spec/README.md E 148, H 241): "₹7,000 to
 * come back · ₹4,000 to give back" with both sides out, "₹7,000 still to come back" or "₹4,000 still to give back" with
 * one, "Nothing still out" once everything is back, "Money you lent or borrowed" before any loan. Amounts in the open
 * currency, with its mark.
 */
@Composable
private fun youLentLine(lent: YouLent): String = when (lent) {
    YouLent.NoneYet -> stringResource(R.string.lend_you_none_yet)
    YouLent.NothingOut -> stringResource(R.string.lend_you_nothing_out)
    is YouLent.StillOut -> when {
        lent.toComeBackMinor > 0 && lent.toGiveBackMinor > 0 -> stringResource(
            R.string.lend_you_both_out,
            formatMoney(lent.toComeBackMinor, lent.currency),
            formatMoney(lent.toGiveBackMinor, lent.currency),
        )
        lent.toGiveBackMinor > 0 -> stringResource(R.string.lend_you_still_to_give_back, formatMoney(lent.toGiveBackMinor, lent.currency))
        else -> stringResource(R.string.lend_you_still_out, formatMoney(lent.toComeBackMinor, lent.currency))
    }
}

/** A date as the design writes it, for example "1 Nov 2026", with month names in the phone's language. */
@Composable
internal fun formatDate(date: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }
    return date.format(formatter)
}
