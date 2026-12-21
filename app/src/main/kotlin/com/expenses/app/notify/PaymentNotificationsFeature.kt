package com.expenses.app.notify

/**
 * Whether payment notifications (build/keep/v1.0.0/spec.md part A: payments read from bank emails and payment apps'
 * notifications) are in this build. Part A waits for the shared 1.0 data step, so until it is built everything that
 * offers or announces it stays out:
 * - the Home note's second row, "Try payment notifications" (design/spec/v1.0.0 D 78; "Payment notifications are on",
 *   D 73), and
 * - What's new in 1.0.0's note "Payment notifications" (D 76).
 *
 * Part A turns this on in the commit that adds the feature, and gives Home the feature's state and the screen the row
 * opens (`HomeEvent.TryPaymentNotifications`).
 */
object PaymentNotificationsFeature {
    /** True once part A is in this build. */
    const val BUILT: Boolean = false
}
