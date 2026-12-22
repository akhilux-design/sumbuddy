package com.expenses.app.notify

/**
 * Release builds read only the listed apps of spec.md b1 ([PaymentApps.ALL]): no test app. Debug builds read the
 * shell's test notifications too (`src/debug`).
 */
internal val debugPaymentApps: List<PaymentApp> = emptyList()
