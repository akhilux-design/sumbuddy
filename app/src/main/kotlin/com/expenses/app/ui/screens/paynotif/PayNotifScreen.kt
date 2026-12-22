package com.expenses.app.ui.screens.paynotif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppSwitch
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.RaisedSurface
import com.expenses.app.ui.format.formatCount
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import com.expenses.parser.AppKind
import java.time.format.DateTimeFormatter

/** The app rows' gap (the design's Apps frame). */
private val AppRowGap = Space.s8

/** The intro's gap between the tag and its line (the design's Intro frame). */
private val IntroGap = Space.s8

/** The tip card's yellow outline: Figma counts it as layout, inside the 16 padding. */
private val TipBorderWidth = 2.dp

/** The app rows while the main switch is off: disabled, as every disabled control (A 07). */
private const val PausedAlpha = 0.5f

/**
 * Payment notifications' settings (design/spec/v1.0.0 A 05, A 06 at the end of the page, A 07 switched off, A 08 with
 * none of the listed apps on this phone, A 10 with the Outlook tip; build/keep/v1.0.0/spec.md b6). A push screen with
 * the top bar; everything under it scrolls.
 *
 * @param state what to show.
 * @param onEvent receives the switches, "Open Android's notification access" and the top bar's back.
 * @param modifier layout changes from the caller.
 * @param scrollState where the page is scrolled to; previews pass one at its end (A 06).
 */
@Composable
fun PayNotifScreen(
    state: PayNotifUiState,
    onEvent: (PayNotifEvent) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val appName = stringResource(R.string.app_name)
    PayNotifFrame(onBack = { onEvent(PayNotifEvent.Back) }, scrollState = scrollState, modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(IntroGap)) {
            Tag(label = stringResource(R.string.paynotif_experimental), tone = TagTone.Purple)
            AppText(
                text = stringResource(R.string.paynotif_intro_line),
                style = AppTheme.type.bodyM,
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.textSecondary,
            )
        }
        SettingRow(
            title = stringResource(R.string.paynotif_main_title),
            subtitle = mainSubtitle(state),
            icon = AppIcon.Bell,
            checked = state.on,
            onCheckedChange = { onEvent(PayNotifEvent.SetOn(it)) },
            trailing = { AppSwitch(checked = state.on, onCheckedChange = null) },
        )
        SectionLabel(text = stringResource(R.string.paynotif_apps_label))
        if (state.apps.isEmpty()) {
            EmptyState(
                icon = AppIcon.Phone,
                title = stringResource(R.string.paynotif_none_title),
                body = stringResource(R.string.paynotif_none_body, appName),
            )
        } else {
            if (!state.on) {
                AppText(
                    text = stringResource(R.string.paynotif_apps_paused),
                    style = AppTheme.type.bodyM,
                    modifier = Modifier.fillMaxWidth(),
                    color = AppTheme.colors.textSecondary,
                )
            }
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppRowGap)) {
                for (row in state.apps) AppRow(row = row, paused = !state.on, onEvent = onEvent)
            }
        }
        SectionLabel(text = stringResource(R.string.paynotif_so_far_label))
        SurfaceCard {
            InfoRow(title = soFarTitle(state.counts), subtitle = soFarSubtitle(state.counts, appName), icon = AppIcon.Receipt)
        }
        state.tip?.let { TipCard(tip = it, appName = appName) }
        Caption(text = stringResource(R.string.paynotif_kept))
        if (state.showsAlsoReads) {
            Caption(text = stringResource(R.string.paynotif_also_reads, appList(state.notFound.map { stringResource(it.name) })))
        }
        AppButton(
            label = stringResource(R.string.paynotif_open_android),
            onClick = { onEvent(PayNotifEvent.OpenAndroid) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
    }
}

/**
 * One listed app with its switch: a tap anywhere flips it, and screen readers read "Gmail, bank alert emails, on". While
 * the main switch is off the row keeps its switch but is disabled at half strength and reads "..., off while payment
 * notifications are off" (A 07).
 */
@Composable
private fun AppRow(row: PayNotifApp, paused: Boolean, onEvent: (PayNotifEvent) -> Unit) {
    val name = stringResource(row.app.name)
    val kind = stringResource(row.app.kindLabel)
    if (paused) {
        val description = stringResource(R.string.paynotif_app_paused_description, name, kind.lowercase(currentLocale()))
        SettingRow(
            title = name,
            subtitle = kind,
            modifier = Modifier.alpha(PausedAlpha).clearAndSetSemantics { contentDescription = description },
            icon = row.app.icon,
            trailing = { AppSwitch(checked = row.on, onCheckedChange = null) },
        )
    } else {
        SettingRow(
            title = name,
            subtitle = kind,
            icon = row.app.icon,
            checked = row.on,
            onCheckedChange = { onEvent(PayNotifEvent.SetAppOn(row.app.packageName, it)) },
            trailing = { AppSwitch(checked = row.on, onCheckedChange = null) },
        )
    }
}

/**
 * The email tip (the Notice Card of design/spec/v1.0.0 Group/01 with its rows and Got it off; A 06, A 10): Home's
 * yellow tip card, the Tag "Tip", the title in Heading/M and the steps in Body/M. Screen readers read it as one item.
 */
@Composable
private fun TipCard(tip: EmailTip, appName: String) {
    val (title, body) = when (tip) {
        EmailTip.Gmail -> stringResource(R.string.paynotif_tip_gmail_title) to stringResource(R.string.paynotif_tip_gmail_body, appName)
        EmailTip.Outlook -> stringResource(R.string.paynotif_tip_outlook_title) to stringResource(R.string.paynotif_tip_outlook_body)
    }
    RaisedSurface(
        faceColor = AppTheme.colors.bgSurfaceRaised,
        edgeColor = AppTheme.colors.accentYellowEdge,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        cornerRadius = Radius.xl,
        border = BorderStroke(TipBorderWidth, AppTheme.colors.accentYellow),
        contentAlignment = Alignment.TopStart,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Space.s16 + TipBorderWidth),
            verticalArrangement = Arrangement.spacedBy(Space.s12),
        ) {
            Tag(label = stringResource(R.string.paynotif_tip_tag), tone = TagTone.Yellow)
            Column(verticalArrangement = Arrangement.spacedBy(Space.s4)) {
                AppText(text = title, style = AppTheme.type.headingM, modifier = Modifier.fillMaxWidth(), color = AppTheme.colors.textPrimary)
                AppText(text = body, style = AppTheme.type.bodyM, modifier = Modifier.fillMaxWidth(), color = AppTheme.colors.textSecondary)
            }
        }
    }
}

/**
 * The frame of both Payment notifications screens, as the You detail screens draw it: the top bar "Payment
 * notifications" with Back, a body that scrolls (8 top and bottom, 16 at the sides, 12 between parts) and, when given,
 * a footer that stays at the bottom (16 top and at the sides, 8 bottom). It keeps clear of the system bars and the
 * keyboard.
 *
 * @param onBack called by the back button.
 * @param scrollState where the body is scrolled to.
 * @param modifier layout changes from the caller.
 * @param footer the buttons under the body, or null for none.
 * @param body the parts of the body, top to bottom.
 */
@Composable
internal fun PayNotifFrame(
    onBack: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        TopBar(title = stringResource(R.string.paynotif_top_bar), onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = Space.s16, vertical = Space.s8),
            verticalArrangement = Arrangement.spacedBy(Space.s12),
            content = body,
        )
        if (footer != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppTheme.colors.bgCanvas)
                    .padding(start = Space.s16, top = Space.s16, end = Space.s16, bottom = Space.s8),
                verticalArrangement = Arrangement.spacedBy(Space.s12),
                content = footer,
            )
        }
    }
}

/** A caption under the cards, `Caption` in `color/text/secondary`. */
@Composable
private fun Caption(text: String) {
    AppText(text = text, style = AppTheme.type.caption, modifier = Modifier.fillMaxWidth(), color = AppTheme.colors.textSecondary)
}

/** "On since 12 Nov" ("On since 12 Nov 2026" in another year), or "Off". */
@Composable
private fun mainSubtitle(state: PayNotifUiState): String {
    val since = state.since
    if (!state.on || since == null) return stringResource(R.string.paynotif_main_off)
    val locale = currentLocale()
    val pattern = if (since.year == state.today.year) "d MMM" else "d MMM yyyy"
    val day = remember(since, pattern, locale) { DateTimeFormatter.ofPattern(pattern, locale).format(since) }
    return stringResource(R.string.paynotif_main_on_since, day)
}

/** "5 payments found", or "Nothing found yet" when nothing was counted. */
@Composable
private fun soFarTitle(counts: PayNotifCounts): String =
    if (counts.nothing) {
        stringResource(R.string.paynotif_so_far_nothing_title)
    } else {
        pluralStringResource(R.plurals.paynotif_so_far_found, counts.found, formatCount(counts.found))
    }

/**
 * "3 were already in SumBuddy · 2 could not be read", each part only when it is not 0. With neither (or nothing at
 * all): "Payments show up in Review payments as they come."
 */
@Composable
private fun soFarSubtitle(counts: PayNotifCounts, appName: String): String {
    val parts = listOfNotNull(
        counts.already.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.paynotif_so_far_already, it, formatCount(it), appName) },
        counts.unreadable.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.paynotif_so_far_unreadable, it, formatCount(it)) },
    )
    return when (parts.size) {
        0 -> stringResource(R.string.paynotif_so_far_nothing_body)
        1 -> parts[0]
        else -> stringResource(R.string.paynotif_so_far_join, parts[0], parts[1])
    }
}

/** "Outlook, BHIM, Amazon and CRED": the names in order, the last two joined by "and". */
@Composable
private fun appList(names: List<String>): String {
    if (names.size <= 1) return names.firstOrNull().orEmpty()
    var head = names.first()
    for (name in names.subList(1, names.size - 1)) head = stringResource(R.string.paynotif_list_more, head, name)
    return stringResource(R.string.paynotif_list_two, head, names.last())
}

/** The phone's first language, for dates and lower case. */
@Composable
private fun currentLocale() = LocalConfiguration.current.locales[0]

/** The 3D icon of an app's row: mail for email, phone for payment apps, bank for a bank's app (spec.md b1). */
internal val PaymentApp.icon: AppIcon
    get() = when (kind) {
        AppKind.EMAIL -> AppIcon.Mail
        AppKind.PAYMENT_APP -> AppIcon.Phone
        AppKind.BANK_APP -> AppIcon.Bank
    }

/** What the app is, under its name: "Bank alert emails", "Payment app" or "Bank app". */
internal val PaymentApp.kindLabel: Int
    get() = when (kind) {
        AppKind.EMAIL -> R.string.paynotif_kind_email
        AppKind.PAYMENT_APP -> R.string.paynotif_kind_payment_app
        AppKind.BANK_APP -> R.string.paynotif_kind_bank_app
    }
