package com.expenses.app.preview.screens

import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.screens.onboarding.RestrictedHelpScreen
import com.expenses.app.ui.screens.onboarding.RestrictedHelpKind as Kind
import com.expenses.app.ui.screens.onboarding.RestrictedHelpStep as Step

/**
 * "Allow restricted settings" help (design/spec/v1.0.0 C 50 to C 59), one entry per state the app draws, named after
 * the design's number: "restricted-c50-one-more-step-for-sms-onboarding", "restricted-c51-...-back-from-app-info",
 * "restricted-c52-...-still-off", "restricted-c53-...-turning-sms-on-later",
 * "restricted-c55-one-more-step-for-notification-access" and "restricted-c56-...-back". C 54 and C 57 to C 59 are
 * Android's own screens (captured from the emulator, `build/keep/v1.0.0/build-shots/C/`). Not drawn
 * (build/keep/v1.0.0/not-drawn.md, "Build C"): "restricted-c52-still-off-later", C 52 under C 53's top bar.
 */
val restrictedScreenPreviews: List<PreviewEntry> = listOf(
    help("restricted-c50-one-more-step-for-sms-onboarding", Kind.SmsOnboarding, Step.Steps),
    help("restricted-c51-one-more-step-for-sms-back-from-app-info", Kind.SmsOnboarding, Step.BackFromAppInfo),
    help("restricted-c52-one-more-step-for-sms-still-off", Kind.SmsOnboarding, Step.StillOff),
    help("restricted-c53-one-more-step-for-sms-turning-sms-on-later", Kind.SmsLater, Step.Steps),
    help("restricted-c52-still-off-later", Kind.SmsLater, Step.StillOff),
    help("restricted-c55-one-more-step-for-notification-access", Kind.NotificationAccess, Step.Steps),
    help("restricted-c56-one-more-step-for-notification-access-back", Kind.NotificationAccess, Step.BackFromAppInfo),
)

private fun help(name: String, kind: Kind, step: Step) = PreviewEntry(name = name, fullScreen = true) {
    RestrictedHelpScreen(kind = kind, step = step, onOpenAppInfo = {}, onAllow = {}, onNotNow = {}, onBack = {})
}
