package com.expenses.app.ui.time

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager

/** How long a bar with Undo stays when nothing asks for longer: about 6 seconds (v0.3.3 flow, lane 10). */
const val UNDO_BAR_MILLIS = 6_000L

/**
 * How long a bar that offers Undo stays before it goes by itself, such as Home's "Payment ignored" (v0.3.3 70, 71):
 * [base], or longer when the person set a longer "Time to take action" in Android's accessibility settings (Android 10
 * and later); null for no time limit while TalkBack or another service that explores by touch is on, so the person can
 * reach Undo at their own pace.
 *
 * @param context any context; only Android's accessibility service is read.
 * @param base the time when no setting asks for more, in milliseconds.
 */
fun undoBarMillis(context: Context, base: Long = UNDO_BAR_MILLIS): Long? {
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return base
    if (manager.isTouchExplorationEnabled) return null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return base
    val content = AccessibilityManager.FLAG_CONTENT_ICONS or AccessibilityManager.FLAG_CONTENT_TEXT or
        AccessibilityManager.FLAG_CONTENT_CONTROLS
    val recommended = manager.getRecommendedTimeoutMillis(base.toInt(), content)
    return if (recommended == Int.MAX_VALUE) null else maxOf(recommended.toLong(), base)
}
