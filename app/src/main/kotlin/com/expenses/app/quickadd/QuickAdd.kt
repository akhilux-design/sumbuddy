package com.expenses.app.quickadd

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.expenses.app.MainActivity
import com.expenses.app.R

/**
 * Quick add (spec b7; design/spec/README.md B 30 to B 40): two ways into Add expense from outside the app, the launcher
 * shortcut "Add expense" (touch and hold the app icon) and the Quick Settings tile "Add expense"
 * ([QuickAddTileService]). Both start [MainActivity] with [ACTION_ADD_EXPENSE], which opens the Add tab over Home (1.0.0
 * part J, S26) with the amount focused and the keyboard up once onboarding is done; a draft left there shows as it was,
 * with the keyboard down. Before that the app opens where it was.
 *
 * The action's name is the one string `quickadd_action_label`, so a later rename changes the shortcut, the tile and
 * every sentence that names them at once.
 */
object QuickAdd {
    /** The action the shortcut and the tile start [MainActivity] with: open Add expense (`AppLink.AddExpense`). */
    const val ACTION_ADD_EXPENSE: String = "com.expenses.app.action.ADD_EXPENSE"

    /**
     * The launcher shortcut's id. Not named after the label, so renaming the action keeps the shortcut a person pinned
     * to their home screen.
     */
    const val SHORTCUT_ID: String = "quick_add"

    /** Android's answers to the add-tile dialog that mean the tile is there ([StatusBarManager]'s results 1 and 2). */
    private const val RESULT_ALREADY_ADDED = 1
    private const val RESULT_ADDED = 2

    /**
     * The intent the shortcut and the tile start: [ACTION_ADD_EXPENSE] to [MainActivity], in the app's own task (a new
     * one when the app is not open), and delivered to the open activity (single top), also when another app's camera or
     * photo picker stands over it: that one closes (clear top), so there is never a second activity whose Back leads into
     * the camera (W14 review, BW14-33).
     */
    fun addExpenseIntent(context: Context): Intent =
        Intent(ACTION_ADD_EXPENSE)
            .setClass(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /**
     * Publishes the launcher shortcut "Add expense" (B 30), on every app start, as a dynamic shortcut: it then always
     * names this build's package (debug builds add `.debug`) and follows a change of the phone's language. Returns
     * false when Android refused it for now (rate limits for apps in the background); the one published before stays.
     */
    fun publishShortcut(context: Context): Boolean {
        val label = context.getString(R.string.quickadd_action_label)
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_add))
            .setIntent(addExpenseIntent(context))
            .build()
        return ShortcutManagerCompat.setDynamicShortcuts(context, listOf(shortcut))
    }

    /**
     * Whether this phone's Android has its own "add tile" dialog (Android 13 and later, B 32). On Android 12 and older
     * the Quick add sheet shows the steps to add the tile by hand (B 37).
     */
    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    fun canRequestTile(): Boolean = canRequestTileOn(Build.VERSION.SDK_INT)

    /** Whether Android [sdk] has the "add tile" dialog; see [canRequestTile]. */
    fun canRequestTileOn(sdk: Int): Boolean = sdk >= Build.VERSION_CODES.TIRAMISU

    /**
     * What Android's answer [result] to the add-tile dialog means: the tile is there after "added" (2) or "already
     * added" (1); every other answer, "not added" (0, the person said no or Android refused by itself) and the errors
     * (1000 and up), means it is not.
     */
    fun answerOf(result: Int): TileAnswer = when (result) {
        RESULT_ADDED, RESULT_ALREADY_ADDED -> TileAnswer.Added
        else -> TileAnswer.NotAdded
    }

    /**
     * Asks Android to add the tile "Add expense" to Quick Settings with its own dialog (B 32; only while the app is in
     * front), and calls [onAnswer] on the main thread with what came of it. When Android cannot ask (no status bar
     * service, or it refused the call), the answer is [TileAnswer.NotAdded] at once.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun requestTile(context: Context, onAnswer: (TileAnswer) -> Unit) {
        val statusBar = context.getSystemService(StatusBarManager::class.java)
        if (statusBar == null) {
            onAnswer(TileAnswer.NotAdded)
            return
        }
        try {
            statusBar.requestAddTileService(
                ComponentName(context, QuickAddTileService::class.java),
                context.getString(R.string.quickadd_action_label),
                Icon.createWithResource(context, R.drawable.ic_tile_add),
                ContextCompat.getMainExecutor(context),
            ) { result -> onAnswer(answerOf(result)) }
        } catch (_: RuntimeException) {
            onAnswer(TileAnswer.NotAdded)
        }
    }
}

/** What came of asking Android to add the Quick add tile. */
enum class TileAnswer {
    /** The tile is in Quick Settings: just added, or already there (B 36). */
    Added,

    /** It is not: the person said no, Android refused by itself, or the request failed (B 38). */
    NotAdded,
}
