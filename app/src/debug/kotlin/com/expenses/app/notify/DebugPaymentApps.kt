package com.expenses.app.notify

import com.expenses.app.R
import com.expenses.parser.AppKind

/**
 * The shell, whose package posts `adb shell cmd notification post` (build/keep/v1.0.0/spec.md (e), "After the parts"):
 * debug builds only read it, as "Test (debug build)", a payment app, so made-up payment notifications can be posted on
 * the emulator. Release builds have none (`src/release`); the manifest's `<queries>` lists the shell in debug builds
 * only (`src/debug/AndroidManifest.xml`).
 */
internal val debugPaymentApps: List<PaymentApp> = listOf(
    PaymentApp(
        packageName = "com.android.shell",
        kind = AppKind.PAYMENT_APP,
        bankHint = null,
        name = R.string.paynotif_test_app,
        from = R.string.paynotif_test_from,
    ),
)
