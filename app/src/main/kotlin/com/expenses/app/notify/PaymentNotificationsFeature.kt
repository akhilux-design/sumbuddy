package com.expenses.app.notify

/**
 * Whether payment notifications (build/keep/v1.0.0/spec.md part A: payments read from bank emails and payment apps'
 * notifications) are in this build. Part A is wired in (1.0.0, S8), so what offers or announces it shows:
 * - the Home note's second row, "Try payment notifications" (design/spec/v1.0.0 D 78; "Payment notifications are on",
 *   D 73), which opens the intro or the settings screen (`HomeEvent.TryPaymentNotifications`), and
 * - What's new in 1.0.0's note "Payment notifications" (D 76).
 */
object PaymentNotificationsFeature {
    /** True: part A is in this build. */
    const val BUILT: Boolean = true
}
