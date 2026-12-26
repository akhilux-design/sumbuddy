package com.expenses.app.quickadd

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.expenses.app.ExpensesApplication
import com.expenses.app.R
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/**
 * The Quick Settings tile "Add expense" / "SumBuddy" (spec b7; design/spec/README.md B 31, B 40): an action, not a switch,
 * so it always shows Android's inactive look. A tap opens Add expense with the amount focused ([QuickAdd]); on a locked
 * phone Android asks to unlock first and opens it after (nothing happens when the person cancels).
 *
 * Whether the tile is in Quick Settings is kept for You > More ([com.expenses.app.data.settings.AppSettings.quickTileAdded]):
 * true when Android adds it and whenever Quick Settings shows it (so it is right again after the app's data was
 * cleared), false when the person removes it.
 */
class QuickAddTileService : TileService() {
    override fun onTileAdded() {
        super.onTileAdded()
        remember(added = true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        remember(added = false)
    }

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let { tile ->
            tile.state = Tile.STATE_INACTIVE
            tile.label = getString(R.string.quickadd_action_label)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = getString(R.string.app_name)
            tile.updateTile()
        }
        remember(added = true)
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { open() } else open()
    }

    /** Opens Add expense and closes the shade. */
    @SuppressLint("StartActivityAndCollapseDeprecated") // Only before Android 14, where the other form does not exist.
    private fun open() {
        val intent = QuickAdd.addExpenseIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // From Android 14 the Intent form throws for apps that target 34 or later.
            val pending = PendingIntent.getActivity(
                this, REQUEST_OPEN, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    /** Keeps whether the tile is in Quick Settings, off the main thread; the store skips a write that changes nothing. */
    private fun remember(added: Boolean) {
        val container = (application as? ExpensesApplication)?.container ?: return
        container.appScope.launch {
            try {
                container.settings.setQuickTileAdded(added)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A broken settings store must not crash Quick Settings; the next showing writes it again.
            }
        }
    }

    private companion object {
        const val REQUEST_OPEN = 0
    }
}
