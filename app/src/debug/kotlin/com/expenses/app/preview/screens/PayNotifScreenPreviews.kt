package com.expenses.app.preview.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.screens.paynotif.PayNotifApp
import com.expenses.app.ui.screens.paynotif.PayNotifCounts
import com.expenses.app.ui.screens.paynotif.PayNotifIntroScreen
import com.expenses.app.ui.screens.paynotif.PayNotifIntroUiState
import com.expenses.app.ui.screens.paynotif.PayNotifScreen
import com.expenses.app.ui.screens.paynotif.PayNotifUiState
import java.time.LocalDate

/**
 * Payment notifications (design/spec/v1.0.0 A 02 to A 10, 1.0.0 part A), one entry per state these screens draw, named
 * after the design's number: "paynotif-a02-payment-notifications-intro", "paynotif-a20-...-intro-end-of-the-page",
 * "paynotif-a21-...-intro-from-1-jan", "paynotif-a09-...-access-taken-away", "paynotif-a05-payment-notifications-on",
 * "paynotif-a06-...-on-end-of-the-page", "paynotif-a07-...-switched-off", "paynotif-a08-...-no-listed-apps" and
 * "paynotif-a10-...-outlook-tip". The design's sample: today is Monday 16 Nov 2026, on since 12 Nov, Gmail, Google Pay,
 * PhonePe, Paytm and ICICI iMobile on this phone, 5 payments found, 3 already in SumBuddy, 2 not read. Not drawn
 * (build/keep/v1.0.0/not-drawn.md, "Build S6"): "paynotif-a06-only-payments-found" and "paynotif-a05-all-apps-off".
 * A 03, A 04 and A 13 are Android's own screens; C 55 and C 56 are "restricted-c55-..." and "restricted-c56-...".
 */
val payNotifScreenPreviews: List<PreviewEntry> = listOf(
    intro("paynotif-a02-payment-notifications-intro", PayNotifIntroUiState(sinceJanuary = false, accessOff = false)),
    intro("paynotif-a20-payment-notifications-intro-end-of-the-page", PayNotifIntroUiState(false, false), atEnd = true),
    intro("paynotif-a21-payment-notifications-intro-from-1-jan", PayNotifIntroUiState(sinceJanuary = true, accessOff = false)),
    intro("paynotif-a09-payment-notifications-access-taken-away", PayNotifIntroUiState(sinceJanuary = false, accessOff = true)),
    settings("paynotif-a05-payment-notifications-on", PayNotifSamples.on),
    settings("paynotif-a06-payment-notifications-on-end-of-the-page", PayNotifSamples.on, atEnd = true),
    settings("paynotif-a07-payment-notifications-switched-off", PayNotifSamples.on.copy(on = false)),
    settings("paynotif-a08-payment-notifications-no-listed-apps", PayNotifSamples.noApps),
    settings("paynotif-a10-payment-notifications-outlook-tip", PayNotifSamples.outlook, atEnd = true),
    settings("paynotif-a06-only-payments-found", PayNotifSamples.on.copy(counts = PayNotifCounts(found = 2)), atEnd = true),
    settings("paynotif-a05-all-apps-off", PayNotifSamples.on.copy(apps = PayNotifSamples.on.apps.map { it.copy(on = false) })),
)

/** The design's sample states. */
private object PayNotifSamples {
    private val today: LocalDate = LocalDate.of(2026, 11, 16)
    private val since: LocalDate = LocalDate.of(2026, 11, 12)
    private const val OUTLOOK = PaymentApps.OUTLOOK

    private fun found(vararg packages: String): List<PaymentApp> = PaymentApps.ALL.filter { it.packageName in packages }

    private fun state(found: List<PaymentApp>, counts: PayNotifCounts) = PayNotifUiState(
        on = true,
        since = since,
        today = today,
        apps = found.map { PayNotifApp(it, on = true) },
        notFound = PaymentApps.ALL.filterNot { it in found },
        counts = counts,
    )

    private val usual = arrayOf(
        PaymentApps.GMAIL,
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "com.csam.icici.bank.imobile",
    )

    /** A 05, A 06: five apps found, all on. */
    val on = state(found(*usual), PayNotifCounts(found = 5, already = 3, unreadable = 2))

    /** A 08: none of the listed apps on this phone, nothing found yet. */
    val noApps = state(emptyList(), PayNotifCounts())

    /** A 10: Outlook in place of Gmail. */
    val outlook = state(found(OUTLOOK, *usual.drop(1).toTypedArray()), PayNotifCounts(found = 5, already = 3, unreadable = 2))
}

private fun intro(name: String, state: PayNotifIntroUiState, atEnd: Boolean = false) =
    PreviewEntry(name = name, fullScreen = true) { Intro(state, atEnd) }

private fun settings(name: String, state: PayNotifUiState, atEnd: Boolean = false) =
    PreviewEntry(name = name, fullScreen = true) { Settings(state, atEnd) }

@Composable
private fun Intro(state: PayNotifIntroUiState, atEnd: Boolean) {
    val scroll = rememberScrollState()
    // Once the page is measured its end is known; scroll there before the capture.
    if (atEnd) LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    PayNotifIntroScreen(state = state, onEvent = {}, scrollState = scroll)
}

@Composable
private fun Settings(state: PayNotifUiState, atEnd: Boolean) {
    val scroll = rememberScrollState()
    if (atEnd) LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    PayNotifScreen(state = state, onEvent = {}, scrollState = scroll)
}
